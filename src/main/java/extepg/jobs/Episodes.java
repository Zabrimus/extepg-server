package extepg.jobs;

import extepg.common.DbLock;
import extepg.common.ShutdownState;
import extepg.grabber.epg.HttpClients;
import extepg.i18n.LocalizedException;
import extepg.json.Mapper;
import io.agroal.api.AgroalDataSource;
import io.github.compress4j.archivers.ArchiveExtractor;
import io.github.compress4j.archivers.tar.TarGzArchiveExtractor;
import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

@ApplicationScoped
public class Episodes {

    private static final URI EPLIST_URI = URI.create("https://www.eplists.de/eplists_full_utf8.cgi?action=dutf");
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(20);
    private static final long RETRY_HOURS = 1;
    private static final int MAX_PARALLEL_FILES = 4;
    private static final long CHECK_INTERVAL_MINUTES = 10;

    /**
     * Teil des gespeicherten Hashs: bei einer Änderung an Parser oder insert_episodes erhöhen,
     * dann werden alle Serien einmal neu importiert, auch wenn sich die Dateien nicht geändert haben.
     */
    private static final int IMPORT_VERSION = 2;
    private static final String UPSERT_FILE_HASH = """
            insert into eplist_files(serie, hash) values (?, ?)
            on conflict (serie) do update set hash = excluded.hash
            """;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("episodes-job").daemon(true).factory());

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @Inject
    JobSettings settings;

    /**
     * Zeitpunkte in Epoch-Millisekunden. Nach dem Serverstart wird einmal geprüft, danach im Abstand der Wartezeit
     * (aus settings, damit eine Änderung in der GUI sofort gilt); nach einem Fehler nach RETRY_HOURS.
     */
    private volatile long firstRunAt;
    private volatile long lastRunAt;
    private volatile long lastSuccessAt;
    private volatile boolean lastRunFailed;
    private volatile boolean running;
    private final AtomicBoolean queued = new AtomicBoolean();

    public Episodes() {
    }

    /**
     * Zustand für die GUI. Zeiten in Epoch-Millisekunden, 0 = seit dem Serverstart noch nicht gelaufen.
     * archiveDate: Stand (Last-Modified) des zuletzt importierten Archivs von eplists.de.
     */
    public record Status(long waitDays, long lastRun, boolean lastRunFailed, long nextRun, long archiveDate,
                         boolean running, boolean queued, boolean overridden) {
    }

    private static HttpClient newHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    void startup(@Observes @Priority(10) StartupEvent event) {
        firstRunAt = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(30);
        scheduler.scheduleWithFixedDelay(this::runIfDue, 30, TimeUnit.MINUTES.toSeconds(CHECK_INTERVAL_MINUTES), TimeUnit.SECONDS);
    }

    private long nextRunAt() {
        if (lastRunFailed) {
            return lastRunAt + TimeUnit.HOURS.toMillis(RETRY_HOURS);
        }
        if (lastSuccessAt == 0) {
            return firstRunAt;
        }
        return lastSuccessAt + TimeUnit.DAYS.toMillis(settings.eplistWaitDays());
    }

    private void runIfDue() {
        if (ShutdownState.isStopping() || System.currentTimeMillis() < nextRunAt()) {
            return;
        }
        run();
    }

    private void run() {
        running = true;
        boolean success = false;
        try {
            success = loadFullEpisodes();
        } catch (Throwable t) {
            ShutdownState.logError("Error in episodes job", t);
        } finally {
            running = false;
        }

        lastRunAt = System.currentTimeMillis();
        lastRunFailed = !success;
        if (success) {
            lastSuccessAt = lastRunAt;
        } else {
            Log.infof("Episodes import failed, retrying in %s hour(s)", RETRY_HOURS);
        }
    }

    /**
     * Startet den Import sofort, ohne die Wartezeit abzuwarten. Wie beim regulären Lauf wird das Archiv nur geladen,
     * wenn eplists.de ein neueres anbietet.
     *
     * @return false, wenn der Import schon läuft oder auf den Start wartet
     */
    public boolean startNow() {
        if (running || !queued.compareAndSet(false, true)) {
            return false;
        }
        Log.info("Episodes import started manually");
        scheduler.execute(() -> {
            queued.set(false);
            if (!ShutdownState.isStopping()) {
                run();
            }
        });
        return true;
    }

    public void setWaitDays(long days) {
        settings.setEplistWaitDays(days);
    }

    /**
     * Prüfintervall wieder aus /etc/extepg/extepg.properties
     */
    public void resetToFile() {
        settings.resetEplist();
    }

    public Status status() {
        long archiveDate = 0;
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select value from status where key = 'last_eplist'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                archiveDate = Long.parseLong(rs.getString(1));
            }
        } catch (SQLException | NumberFormatException e) {
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
        return new Status(settings.eplistWaitDays(), lastRunAt, lastRunFailed, nextRunAt(), archiveDate,
                running, queued.get(), settings.hasEplistOverride());
    }

    void shutdown(@Observes ShutdownEvent event) {
        scheduler.shutdownNow();
    }

    public boolean loadFullEpisodes() {
        long lastEplistVersion = 0;
        long lastModified;

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select key, value from status where key = 'last_eplist'")) {

            ResultSet result = ps.executeQuery();
            while (result.next()) {
                if (result.getString("key").equalsIgnoreCase("last_eplist")) {
                    lastEplistVersion = Long.parseLong(result.getString("value"));
                }
            }
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
        }

        // get header of eplist archive
        try (HttpClient client = newHttpClient()) {
            var request = HttpRequest.newBuilder(EPLIST_URI)
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .timeout(Duration.ofSeconds(60))
                    .build();

            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != 200) {
                Log.errorf("eplists.de answered HTTP %s to HEAD request", response.statusCode());
                return false;
            }

            lastModified = getLastModified(response.headers());

            Log.debugf("Last modified: %s", new Date(lastModified));
            Log.debugf("Last version: %s", new Date(lastEplistVersion));

            if (lastModified == 0) {
                Log.warn("eplists.de sent no usable Last-Modified header, downloading anyway");
            } else if (lastModified <= lastEplistVersion && !hasOutdatedImports()) {
                Log.info("No new episodes available");
                return true;
            }
        } catch (Exception e) {
            ShutdownState.logError("Error executing HTTP request", e);
            return false;
        }

        Path tempDirectory = null;

        try {
            tempDirectory = Files.createTempDirectory("episodes_");

            Path path = Paths.get(tempDirectory + File.separator + "episodes.tar.gz");
            download(EPLIST_URI, path);

            extract(path);

            AtomicInteger failures = new AtomicInteger();
            Map<String, String> knownHashes = loadFileHashes();
            List<Thread> converters = processEpisodes(path.getParent(), knownHashes, failures);
            awaitAll(converters);

            if (failures.get() > 0) {
                Log.warnf("%s episode files could not be imported, eplist version not updated", failures.get());
                return false;
            }

            try (Connection con = dataSource.getConnection();
                 CallableStatement cs = con.prepareCall("call update_lastmodified_eplist(?)")) {

                cs.setLong(1, lastModified);
                cs.executeUpdate();
            } catch (Exception e) {
                ShutdownState.logError("Error executing SQL statement", e);
                return false;
            }
            return true;
        } catch (Exception e) {
            ShutdownState.logError("Error downloading and extracting episodes", e);
            return false;
        } finally {
            if (tempDirectory != null) {
                deleteDirectory(tempDirectory);
            }
        }
    }

    private void download(URI url, Path outputPath) throws IOException, InterruptedException {
        try (HttpClient client = newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(url)
                    .timeout(Duration.ofMinutes(10))
                    .build();

            HttpResponse<Path> response = HttpClients.send(client, request, HttpResponse.BodyHandlers.ofFile(outputPath),
                    DOWNLOAD_TIMEOUT);
            if (response.statusCode() != 200) {
                throw new IOException("eplists.de answered HTTP " + response.statusCode() + " to download request");
            }
        }
    }

    private void extract(Path archiveFile) throws IOException {
        try (TarGzArchiveExtractor tarGzExtractor = TarGzArchiveExtractor.builder(archiveFile)
                .filter(entry -> !entry.name().startsWith("bad"))
                .errorHandler((entry, exception) -> {
                    ShutdownState.logError("Skipping broken archive entry: " + entry.name(), exception);
                    return ArchiveExtractor.ErrorHandlerChoice.SKIP;
                })
                .escapingSymlinkPolicy(ArchiveExtractor.EscapingSymlinkPolicy.DISALLOW)
                .postProcessor((entry, exception) -> {
                })
                .stripComponents(1)
                .overwrite(true)
                .build()) {

            tarGzExtractor.extract(archiveFile.getParent());
        }
    }

    private List<Thread> processEpisodes(Path directory, Map<String, String> knownHashes, AtomicInteger failures) throws IOException {
        List<Thread> threads = new ArrayList<>();
        Semaphore permits = new Semaphore(MAX_PARALLEL_FILES);
        try (Stream<Path> stream = Files.list(directory)) {
            stream.filter(file -> file.getFileName().toString().endsWith(".episodes"))
                    .forEach(file -> threads.add(Thread.ofVirtual().start(() -> {
                        try {
                            permits.acquire();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            failures.incrementAndGet();
                            return;
                        }
                        try {
                            convertEpisodeToJson(file, knownHashes, failures);
                        } finally {
                            permits.release();
                        }
                    })));
        }
        return threads;
    }

    private void awaitAll(List<Thread> threads) throws InterruptedException {
        for (Thread thread : threads) {
            thread.join();
        }
    }

    private void convertEpisodeToJson(Path file, Map<String, String> knownHashes, AtomicInteger failures) {
        if (ShutdownState.isStopping()) {
            failures.incrementAndGet();
            return;
        }

        String serieName = file.getFileName().toString().replace(".episodes", "");
        byte[] bytes;
        String[] content;

        try {
            bytes = Files.readAllBytes(file);
            content = new String(bytes, StandardCharsets.UTF_8).split("\n");
        } catch (IOException e) {
            Log.errorf("Error reading file: %s, %s", file.getFileName(), e.getMessage());
            failures.incrementAndGet();
            return;
        }

        String hash = IMPORT_VERSION + ":" + sha256(bytes);
        if (hash.equals(knownHashes.get(serieName))) {
            Log.tracef("Episodes unchanged: %s", serieName);
            return;
        }

        Log.tracef("Processing episode: %s -> %d", file.getFileName(), content.length);

        List<String> fields = new ArrayList<>();
        List<Map<String, String>> episodes = new ArrayList<>();

        for (String rawLine : content) {
            String line = rawLine.endsWith("\r") ? rawLine.substring(0, rawLine.length() - 1) : rawLine;

            if (line.isBlank()) {
                continue;
            }

            if (line.startsWith("#SE")) {
                String[] header = line.split("\t"); // #SE	EP	No.	Title
                if (header.length >= 4) {
                    fields.clear();
                    for (String h : header) {
                        fields.add(switch (h) {
                            case "#SE" -> "staffel";
                            case "EP" -> "episode";
                            case "No." -> "nummer";
                            default -> h;
                        });
                    }
                }
            } else if (!line.startsWith("#")) {
                // set default if fields are not filled
                if (fields.isEmpty()) {
                    fields.addAll(List.of("staffel", "episode", "nummer", "Title"));
                }

                String[] data = line.split("\t");
                Map<String, String> episode = new LinkedHashMap<>();
                for (int i = 0; i < Math.min(fields.size(), data.length); i++) {
                    episode.put(fields.get(i), data[i]);
                }
                episodes.add(episode);
            }
        }

        if (episodes.isEmpty()) {
            Log.warnf("Could not find information in file: %s", file.getFileName());
            try (Connection con = dataSource.getConnection();
                 PreparedStatement ps = con.prepareStatement(UPSERT_FILE_HASH)) {
                ps.setString(1, serieName);
                ps.setString(2, hash);
                ps.executeUpdate();
            } catch (Exception e) {
                ShutdownState.logError("Error storing hash of " + file.getFileName(), e);
            }
            return;
        }

        Map<String, Object> serie = new LinkedHashMap<>();
        serie.put("serie", serieName);
        serie.put("episodes", episodes);
        String json = Mapper.toJson(serie);

        DbLock.lock.lock();
        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call insert_episodes(?)");
             PreparedStatement ps = con.prepareStatement(UPSERT_FILE_HASH)) {

            cs.setString(1, json);
            cs.executeUpdate();

            ps.setString(1, serieName);
            ps.setString(2, hash);
            ps.executeUpdate();
        } catch (Exception e) {
            ShutdownState.logError("Error importing episodes of " + file.getFileName(), e);
            failures.incrementAndGet();
        } finally {
            DbLock.lock.unlock();
        }
    }

    /**
     * Gibt es Serien, die mit einer älteren IMPORT_VERSION importiert wurden? Dann auch ohne neues Archiv laden.
     */
    private boolean hasOutdatedImports() {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select exists (select 1 from eplist_files where hash not like ?)")) {

            ps.setString(1, IMPORT_VERSION + ":%");
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        } catch (SQLException e) {
            ShutdownState.logError("Error reading eplist_files", e);
            return false;
        }
    }

    private Map<String, String> loadFileHashes() {
        Map<String, String> hashes = new HashMap<>();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select serie, hash from eplist_files");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                hashes.put(rs.getString(1), rs.getString(2));
            }
        } catch (SQLException e) {
            ShutdownState.logError("Error reading eplist_files, importing all series", e);
            hashes.clear();
        }
        return hashes;
    }

    private void deleteDirectory(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        } catch (IOException e) {
            ShutdownState.logError("Error deleting directory " + directory, e);
        }
    }

    private long getLastModified(HttpHeaders headers) {
        Optional<String> lastModified = headers.firstValue("last-modified");
        if (lastModified.isEmpty()) {
            return 0;
        }

        try {
            return ZonedDateTime.parse(lastModified.get(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            Log.warnf("Invalid Last-Modified header: %s", lastModified.get());
            return 0;
        }
    }
}
