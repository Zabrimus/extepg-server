package extepg.jobs;

import extepg.common.DbLock;
import extepg.common.ShutdownState;
import extepg.grabber.epg.HttpClients;
import extepg.grabber.epg.Sample1;
import extepg.grabber.epg.WebMagentatvDE;
import extepg.i18n.LocalizedException;
import extepg.json.Mapper;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.net.http.HttpClient;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

@ApplicationScoped
public class Grabber {
    private static final DateTimeFormatter LOG_TIME_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss z");
    private static final long CHECK_INTERVAL_SECONDS = 10 * 60;
    private static final List<Definition> DEFINITIONS = List.of(
            new Definition(1, JobSettings.MAGENTATV, "last_grab_internal1", "insert_epg_internalgrabber1", "playbilllist"),
            new Definition(2, JobSettings.SAMPLE1, "last_grab_internal2", "insert_epg_internalgrabber2", "all"));

    private final HttpClient httpClient = HttpClients.create();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("grabber").daemon(true).factory());
    private final Map<String, Long> reportedSkips = new ConcurrentHashMap<>();
    private final Set<String> queued = ConcurrentHashMap.newKeySet();
    private volatile String running;
    private volatile long nextCheckAt;

    @Inject
    AgroalDataSource dataSource;

    @Inject
    JobSettings settings;

    @ConfigProperty(name = "grabber.debug", defaultValue = "false")
    boolean grabberDebug;

    public Grabber() {
    }

    /**
     * Ein interner Grabber: Nummer (internalN), Name (= source), Schlüssel des letzten Laufs in status,
     * Prozedur zum Einfügen und das Feld im JSON, das die Sendungen enthält
     */
    private record Definition(int number, String name, String lastGrabKey, String insertProc, String dataField) {
        String debugName() {
            return "internal" + number;
        }
    }

    /**
     * Zustand eines Grabbers für die GUI. lastRun und nextRun in Epoch-Sekunden, 0 = noch nie gelaufen bzw. beim
     * nächsten Durchlauf.
     */
    public record Status(String name, boolean enabled, long waitHours, long lastRun, long nextRun,
                         boolean running, boolean queued, boolean overridden) {
    }

    private static String formatEpoch(long epochSeconds) {
        return Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).format(LOG_TIME_FORMAT);
    }

    private static Definition definition(String name) {
        return DEFINITIONS.stream()
                .filter(d -> d.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown grabber " + name));
    }

    void startup(@Observes @Priority(10) StartupEvent event) {
        if (!grabberDebug) {
            deleteDebugInput();
        }

        for (Definition d : DEFINITIONS) {
            if (!settings.isGrabberEnabled(d.name())) {
                Log.infof("Grabber %s disabled. Cleanup channels and EPG.", d.name());
                cleanupGrabber(d);
            }
        }

        nextCheckAt = System.currentTimeMillis() + 10_000;
        scheduler.scheduleWithFixedDelay(this::runDueGrabbers, 10, CHECK_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    void shutdown(@Observes ShutdownEvent event) {
        scheduler.shutdownNow();
        httpClient.shutdownNow();
    }

    private void runDueGrabbers() {
        for (Definition d : DEFINITIONS) {
            if (!settings.isGrabberEnabled(d.name())) {
                Log.debugf("Grabber %s disabled. Internal grabber will not be executed", d.name());
                continue;
            }
            if (allowedToStartGrab(d)) {
                run(d);
            }
        }
        nextCheckAt = System.currentTimeMillis() + CHECK_INTERVAL_SECONDS * 1000;
    }

    private void run(Definition d) {
        running = d.name();
        try {
            switch (d.name()) {
                case JobSettings.MAGENTATV -> {
                    WebMagentatvDE grabber = new WebMagentatvDE(httpClient);
                    runGrabber(d, grabber::getChannels, siteId -> grabber.getEpg(LocalDate.now(), siteId));
                }
                case JobSettings.SAMPLE1 -> {
                    Sample1 grabber = new Sample1(httpClient);
                    runGrabber(d, grabber::getChannels, grabber::getEpg);
                }
                default -> throw new IllegalArgumentException("Unknown grabber " + d.name());
            }
        } catch (Throwable t) {
            ShutdownState.logError("Error in grabber " + d.name(), t);
        } finally {
            running = null;
        }
    }

    // ---- Steuerung aus der GUI ----

    public List<Status> status() {
        Map<String, Long> lastGrabs = readLastGrabs();
        String current = running;
        List<Status> result = new ArrayList<>();
        for (Definition d : DEFINITIONS) {
            boolean enabled = settings.isGrabberEnabled(d.name());
            long waitHours = settings.grabberWaitHours(d.name());
            long lastRun = lastGrabs.getOrDefault(d.lastGrabKey(), 0L);
            // geprüft wird nur alle 10 Minuten: frühestens beim nächsten Durchlauf
            long nextRun = Math.max(lastRun + waitHours * 3600, nextCheckAt / 1000);
            result.add(new Status(d.name(), enabled, waitHours, lastRun, enabled ? nextRun : 0,
                    d.name().equals(current), queued.contains(d.name()), settings.hasGrabberOverride(d.name())));
        }
        return result;
    }

    /**
     * Startet den Grabber sofort, ohne die Wartezeit abzuwarten. Läuft gerade ein anderer Grabber, startet er danach.
     *
     * @return false, wenn der Grabber ausgeschaltet ist oder schon auf den Start wartet
     */
    public boolean startNow(String name) {
        Definition d = definition(name);
        if (!settings.isGrabberEnabled(name) || name.equals(running) || !queued.add(name)) {
            return false;
        }
        Log.infof("Grabber %s started manually", name);
        scheduler.execute(() -> {
            queued.remove(name);
            if (settings.isGrabberEnabled(name)) {
                run(d);
            }
        });
        return true;
    }

    /**
     * Ausschalten löscht wie beim Start mit ausgeschaltetem Grabber dessen Kanäle und EPG; die Kanalzuordnungen bleiben.
     */
    public void setEnabled(String name, boolean enabled) {
        Definition d = definition(name);
        settings.setGrabberEnabled(name, enabled);
        if (!enabled) {
            scheduleCleanup(d);
        }
    }

    /**
     * Setzt Schalter und Wartezeit auf die Werte aus /etc/extepg/extepg.properties zurück. Ist der Grabber danach
     * ausgeschaltet, wird wie beim Ausschalten aufgeräumt.
     */
    public void resetToFile(String name) {
        Definition d = definition(name);
        boolean wasEnabled = settings.isGrabberEnabled(name);
        settings.resetGrabber(name);
        if (wasEnabled && !settings.isGrabberEnabled(name)) {
            scheduleCleanup(d);
        }
    }

    // im Grabber-Thread: ein laufender Grab bricht beim nächsten Kanal ab, danach wird aufgeräumt
    private void scheduleCleanup(Definition d) {
        scheduler.execute(() -> {
            if (!settings.isGrabberEnabled(d.name())) {
                Log.infof("Grabber %s disabled. Cleanup channels and EPG.", d.name());
                cleanupGrabber(d);
            }
        });
    }

    public void setWaitHours(String name, long hours) {
        definition(name);
        settings.setGrabberWaitHours(name, hours);
    }

    private Map<String, Long> readLastGrabs() {
        Map<String, Long> result = new HashMap<>();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select key, value from status where key like 'last_grab_internal%'");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    result.put(rs.getString(1), Long.parseLong(rs.getString(2)));
                } catch (NumberFormatException e) {
                    // ignorieren: gilt als noch nie gelaufen
                }
            }
        } catch (SQLException e) {
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
        return result;
    }

    // ---- Ablauf ----

    private boolean allowedToStartGrab(Definition d) {
        long waitHours = settings.grabberWaitHours(d.name());
        long lastGrab = 0;

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT value FROM status WHERE key = ?")) {

            ps.setString(1, d.lastGrabKey());
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                lastGrab = Long.parseLong(rs.getString("value"));
            }
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
        }

        long nextGrab = lastGrab + 60 * 60L * waitHours;
        if (nextGrab < System.currentTimeMillis() / 1000L) {
            return true;
        }

        String message = "Grabber " + d.name() + " skipped: last run " + formatEpoch(lastGrab)
                + ", wait time " + waitHours + " h, next run after " + formatEpoch(nextGrab);

        Long reported = reportedSkips.put(d.name(), lastGrab);
        if (reported == null || reported != lastGrab) {
            Log.info(message);
        } else {
            Log.debug(message);
        }

        return false;
    }

    private void updateLastGrab(String grabberWaitTime) {
        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call update_lastgrab(?, ?)")) {

            cs.setString(1, grabberWaitTime);
            cs.setLong(2, System.currentTimeMillis() / 1000L);
            cs.executeUpdate();
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
        }
    }

    private void runGrabber(Definition d, Supplier<String> channels, Function<String, String> epg) {
        int number = d.number();
        String name = "Internal Grabber " + number + " (" + d.name() + ")";
        Log.infof("Start %s", name);

        Instant start = Instant.now();

        String channelList = channels.get();
        if (channelList == null) {
            Log.errorf("Channel list is null, %s will not be executed", name);
            return;
        }

        DbLock.lock.lock();
        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call extractChannelFromInternalGrabber(?, ?::jsonb)")) {

            cs.setInt(1, number);
            cs.setString(2, channelList);
            cs.executeUpdate();
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
        } finally {
            DbLock.lock.unlock();
        }

        List<Pair<String, String>> grabList = readGrabList(d.name());
        if (grabList == null) {
            Log.warnf("%s: grab list could not be read, will retry with the next cycle", name);
            return;
        }
        int successCount = 0;

        for (Pair<String, String> pair : grabList) {
            if (ShutdownState.isStopping() || Thread.currentThread().isInterrupted()) {
                Log.infof("%s: shutting down, grab aborted", name);
                return;
            }
            if (!settings.isGrabberEnabled(d.name())) {
                Log.infof("%s: disabled, grab aborted", name);
                return;
            }

            Log.infof("Grabbing EPG for channel (%s): %s", name, pair.getRight());

            String epgJson = epg.apply(pair.getLeft());

            if (!Mapper.hasNonEmptyArray(epgJson, d.dataField())) {
                Log.warnf("No valid EPG data for channel (%s) %s, keeping existing data", name, pair.getRight());
                continue;
            }

            DbLock.lock.lock();
            try (Connection con = dataSource.getConnection();
                 CallableStatement cs = con.prepareCall("call " + d.insertProc() + "(?, ?::jsonb)")) {

                if (grabberDebug) {
                    saveDebugInput(con, d.debugName(), epgJson);
                }

                cs.setString(1, pair.getLeft());
                cs.setString(2, epgJson);
                cs.executeUpdate();
                successCount++;
            } catch (Exception e) {
                ShutdownState.logError("Error executing SQL statement", e);
            } finally {
                DbLock.lock.unlock();
            }
        }

        long duration = Duration.between(start, Instant.now()).toMillis();

        if (grabList.isEmpty() || successCount > 0) {
            updateLastGrab(d.lastGrabKey());
        } else {
            Log.warnf("%s: no channel could be grabbed, will retry with the next cycle", name);
        }

        Log.infof("%s finished in %s ms", name, duration);
    }

    private List<Pair<String, String>> readGrabList(String source) {
        List<Pair<String, String>> grabList = new ArrayList<>();

        String sql = """
                SELECT xc.ext_id,
                       string_agg(DISTINCT coalesce(cm.channel_name, cm.channel_id), ', ' ORDER BY coalesce(cm.channel_name, cm.channel_id))
                FROM channel_mapping cm
                JOIN xmltv_channel xc ON cm.ext_id = xc.ext_id AND cm.source = xc.source
                WHERE cm.source = ?
                GROUP BY xc.ext_id
                """;

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, source);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    grabList.add(new ImmutablePair<>(rs.getString(1), rs.getString(2)));
                }
            }
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
            return null;
        }

        return grabList;
    }

    // letzte Eingabe eines internen Grabbers zur Fehlersuche, nur mit grabber.debug = enabled
    private void saveDebugInput(Connection con, String debugName, String input) {
        try (PreparedStatement del = con.prepareStatement("delete from debug_grabber_xml where grabber = ?");
             PreparedStatement ins = con.prepareStatement("insert into debug_grabber_xml (grabber, value) values (?, ?)")) {
            del.setString(1, debugName);
            del.executeUpdate();
            ins.setString(1, debugName);
            ins.setString(2, input);
            ins.executeUpdate();
        } catch (Exception e) {
            ShutdownState.logError("Error saving debug input of " + debugName, e);
        }
    }

    private void deleteDebugInput() {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("delete from debug_grabber_xml")) {
            ps.executeUpdate();
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
        }
    }

    /**
     * Löscht Kanäle und EPG des Grabbers. Auch den Zeitpunkt des letzten Laufs: nach dem Einschalten holt der Grabber
     * die Daten sofort wieder, statt die Wartezeit abzuwarten.
     */
    private void cleanupGrabber(Definition d) {
        DbLock.lock.lock();
        try {
            try (Connection con = dataSource.getConnection();
                 PreparedStatement cs1 = con.prepareStatement("delete from xmltv_epg where xmltv_channel_id in (select id from xmltv_channel xc where xc.source = ?)");
                 PreparedStatement cs2 = con.prepareStatement("delete from xmltv_channel where source = ?");
                 PreparedStatement cs3 = con.prepareStatement("delete from debug_grabber_xml where grabber = ?");
                 PreparedStatement cs4 = con.prepareStatement("delete from status where key = ?")) {

                cs1.setString(1, d.name());
                cs1.executeUpdate();

                cs2.setString(1, d.name());
                cs2.executeUpdate();

                cs3.setString(1, d.debugName());
                cs3.executeUpdate();

                cs4.setString(1, d.lastGrabKey());
                cs4.executeUpdate();
            } catch (Exception e) {
                ShutdownState.logError("Error executing SQL statement", e);
            }
        } finally {
            DbLock.lock.unlock();
        }
    }
}
