package extepg.recordings;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest alle Aufnahmen aus dem Verzeichnis {@code recording.dir} (siehe {@code /etc/extepg/extepg.properties}).
 * Ist kein Verzeichnis konfiguriert, liefert {@link #readAll()} eine leere Liste.
 *
 * <p>Gelöschte Aufnahmen ({@code *.del}) werden übersprungen. Symbolische Links werden verfolgt,
 * damit über mehrere Platten verteilte Videoverzeichnisse funktionieren.</p>
 */
@ApplicationScoped
public class RecordingReader {

    /** Trennzeichen der Ordner im Aufnahmenamen, wie im VDR (FOLDERDELIMCHAR). */
    public static final char FOLDER_DELIMITER = '~';

    private static final double DEFAULT_FPS = 25.0;
    private static final int INDEX_ENTRY_SIZE = 8;

    /** Neues Format (TS, VDR ab 1.7): 2024-01-31.20.15.12-0.rec */
    private static final Pattern TS_DIR = Pattern.compile(
            "(\\d{4})-(\\d{2})-(\\d{2})\\.(\\d{2})\\.(\\d{2})\\.(\\d+)-(\\d+)\\.rec");
    /** Altes Format (PES, VDR bis 1.6): 2008-01-31.20:15.50.99.rec bzw. 2008-01-31.20.15.50.99.rec */
    private static final Pattern PES_DIR = Pattern.compile(
            "(\\d{4})-(\\d{2})-(\\d{2})\\.(\\d{2})[.:](\\d{2})\\.(\\d+)\\.(\\d+)\\.rec");
    private static final Pattern TS_FILE = Pattern.compile("\\d{5}\\.ts");
    private static final Pattern PES_FILE = Pattern.compile("\\d{3}\\.vdr");
    private static final Pattern MARK = Pattern.compile("(\\d+):(\\d{1,2}):(\\d{1,2})(?:\\.(\\d+))?\\s*(.*)");

    @ConfigProperty(name = "recording.dir")
    Optional<String> recordingDir;

    /** Konfiguriertes Aufnahmeverzeichnis, leer wenn keins gesetzt ist. */
    public Optional<Path> recordingDir() {
        return recordingDir.filter(s -> !s.isBlank()).map(Path::of);
    }

    public boolean isConfigured() {
        return recordingDir().isPresent();
    }

    /**
     * Liest alle Aufnahmen im konfigurierten Verzeichnis, sortiert nach Startzeit und Name.
     * Ohne Konfiguration oder wenn das Verzeichnis fehlt, wird eine leere Liste geliefert.
     */
    public List<Recording> readAll() {
        Optional<Path> dir = recordingDir();
        if (dir.isEmpty()) {
            return List.of();
        }
        if (!Files.isDirectory(dir.get())) {
            Log.warnf("recording.dir = %s is not a directory", dir.get());
            return List.of();
        }
        try {
            return readAll(dir.get());
        } catch (IOException e) {
            Log.errorf(e, "Could not read recordings in %s", dir.get());
            return List.of();
        }
    }

    /** Liest alle Aufnahmen unterhalb von {@code root}. */
    public static List<Recording> readAll(Path root) throws IOException {
        Path base = root.toAbsolutePath().normalize();
        List<Recording> result = new ArrayList<>();

        Files.walkFileTree(base, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                String fileName = dir.equals(base) ? "" : dir.getFileName().toString();
                if (fileName.endsWith(".del")) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                if (fileName.endsWith(".rec")) {
                    try {
                        Recording recording = readRecording(base, dir);
                        if (recording != null) {
                            result.add(recording);
                        }
                    } catch (IOException | RuntimeException e) {
                        Log.warnf("Could not read recording %s: %s", dir, e.toString());
                    }
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) {
                // z.B. fehlende Rechte oder eine Link-Schleife (FileSystemLoopException)
                Log.warnf("Skipping %s: %s", file, e.toString());
                return FileVisitResult.CONTINUE;
            }
        });

        result.sort(Comparator.comparing(Recording::start).thenComparing(Recording::name));
        return result;
    }

    /**
     * Liest ein einzelnes .rec-Verzeichnis. Liefert {@code null}, wenn der Verzeichnisname
     * nicht dem VDR-Format entspricht.
     */
    public static Recording readRecording(Path root, Path dir) throws IOException {
        String dirName = dir.getFileName().toString();
        Matcher ts = TS_DIR.matcher(dirName);
        Matcher pes = PES_DIR.matcher(dirName);
        boolean isTs = ts.matches();
        if (!isTs && !pes.matches()) {
            Log.debugf("Not a VDR recording directory: %s", dir);
            return null;
        }
        Matcher m = isTs ? ts : pes;
        LocalDateTime start = LocalDateTime.of(
                Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)));
        int first = Integer.parseInt(m.group(6));
        int second = Integer.parseInt(m.group(7));

        // Name aus den Verzeichnissen zwischen Wurzel und .rec-Verzeichnis
        List<String> parts = new ArrayList<>();
        Path relative = root.toAbsolutePath().normalize().relativize(dir.toAbsolutePath().normalize()).getParent();
        if (relative != null) {
            for (Path p : relative) {
                parts.add(decodeName(p.toString()));
            }
        }
        String name = String.join(String.valueOf(FOLDER_DELIMITER), parts);
        String last = parts.isEmpty() ? "" : parts.getLast();
        boolean edited = last.startsWith("%");
        String title = edited ? last.substring(1) : last;
        String folder = parts.size() > 1
                ? String.join(String.valueOf(FOLDER_DELIMITER), parts.subList(0, parts.size() - 1))
                : "";

        // Dateien im Verzeichnis
        Path infoFile = null;
        Path indexFile = null;
        Path marksFile = null;
        Path resumeFile = null;
        boolean recording = false;
        int videoFiles = 0;
        long videoSize = 0;
        Map<String, Long> otherFiles = new TreeMap<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
            for (Path f : files) {
                if (!Files.isRegularFile(f)) {
                    continue;
                }
                String n = f.getFileName().toString();
                long size = Files.size(f);
                if (isTs ? TS_FILE.matcher(n).matches() : PES_FILE.matcher(n).matches()) {
                    videoFiles++;
                    videoSize += size;
                } else if (n.equals(isTs ? "info" : "info.vdr")) {
                    infoFile = f;
                } else if (n.equals(isTs ? "index" : "index.vdr")) {
                    indexFile = f;
                } else if (n.equals(isTs ? "marks" : "marks.vdr")) {
                    marksFile = f;
                } else if (n.equals(isTs ? "resume" : "resume.vdr")) {
                    resumeFile = f;
                } else if (n.equals(".timer")) {
                    recording = true;
                } else {
                    otherFiles.put(n, size);
                }
            }
        }

        Recording.Info info = null;
        if (infoFile != null) {
            try {
                info = parseInfo(readText(infoFile));
            } catch (IOException | RuntimeException e) {
                Log.warnf("Could not read %s: %s", infoFile, e.toString());
            }
        }
        double fps = info != null && info.framesPerSecond() != null && info.framesPerSecond() > 0
                ? info.framesPerSecond() : DEFAULT_FPS;

        Long frames = indexFile != null ? Files.size(indexFile) / INDEX_ENTRY_SIZE : null;
        Duration length = frames != null ? framesToDuration(frames, fps) : null;

        Long resumeFrame = null;
        if (resumeFile != null) {
            resumeFrame = isTs ? parseResume(readText(resumeFile)) : parsePesResume(Files.readAllBytes(resumeFile));
        }

        List<Recording.Mark> marks = marksFile != null ? parseMarks(readText(marksFile), fps) : List.of();

        Integer priority = info != null && info.priority() != null ? info.priority() : (isTs ? null : first);
        Integer lifetime = info != null && info.lifetime() != null ? info.lifetime() : (isTs ? null : second);

        return new Recording(
                dir.toAbsolutePath(),
                name,
                folder,
                title,
                edited,
                !isTs,
                start,
                isTs ? first : null,
                isTs ? second : null,
                priority,
                lifetime,
                info,
                videoFiles,
                videoSize,
                frames,
                length,
                resumeFrame,
                marks,
                recording,
                Collections.unmodifiableMap(otherFiles));
    }

    /**
     * Wandelt einen Verzeichnisnamen in den Namen wie im VDR um (VDR {@code ExchangeChars}):
     * {@code _} wird zu Leerzeichen, {@code ~} zu {@code /}, {@code #XX} (Option --dirnames) zum Zeichen,
     * die alten Steuerzeichen 0x01–0x03 zu {@code ' / :}.
     */
    public static String decodeName(String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        ByteBuffer out = ByteBuffer.allocate(bytes.length);
        for (int i = 0; i < bytes.length; i++) {
            byte b = bytes[i];
            switch (b) {
                case '_' -> out.put((byte) ' ');
                case '~' -> out.put((byte) '/');
                case 0x01 -> out.put((byte) '\'');
                case 0x02 -> out.put((byte) '/');
                case 0x03 -> out.put((byte) ':');
                case '#' -> {
                    if (i + 2 < bytes.length && isHex(bytes[i + 1]) && isHex(bytes[i + 2])) {
                        int c = Integer.parseInt(new String(bytes, i + 1, 2, StandardCharsets.US_ASCII), 16);
                        if (c != 0) {
                            out.put((byte) c);
                            i += 2;
                            break;
                        }
                    }
                    out.put(b);
                }
                default -> out.put(b);
            }
        }
        return decode(Arrays.copyOf(out.array(), out.position()));
    }

    private static boolean isHex(byte b) {
        return (b >= '0' && b <= '9') || (b >= 'a' && b <= 'f') || (b >= 'A' && b <= 'F');
    }

    /** Liest die info-Datei (Format siehe VDR {@code cRecordingInfo::Read} und {@code cEvent::Read}). */
    public static Recording.Info parseInfo(String text) {
        String channelId = null;
        String channelName = null;
        Long eventId = null;
        Instant eventStart = null;
        Duration eventDuration = null;
        Integer tableId = null;
        Integer version = null;
        String title = null;
        String shortText = null;
        String description = null;
        List<Integer> genres = new ArrayList<>();
        Integer parentalRating = null;
        List<Recording.Component> components = new ArrayList<>();
        Instant vps = null;
        Double fps = null;
        String frameParameters = null;
        Integer priority = null;
        Integer lifetime = null;
        Integer errors = null;
        String aux = null;
        Map<Character, List<String>> unknown = new LinkedHashMap<>();

        for (String line : text.split("\\R")) {
            if (line.isEmpty()) {
                continue;
            }
            char key = line.charAt(0);
            String value = line.length() > 2 ? line.substring(2) : "";
            switch (key) {
                case 'C' -> {
                    String[] p = value.split(" ", 2);
                    channelId = p[0];
                    channelName = p.length > 1 ? p[1].trim() : null;
                }
                case 'E' -> {
                    String[] p = value.trim().split("\\s+");
                    eventId = p.length > 0 ? parseLong(p[0]) : null;
                    Long s = p.length > 1 ? parseLong(p[1]) : null;
                    eventStart = s != null ? Instant.ofEpochSecond(s) : null;
                    Long d = p.length > 2 ? parseLong(p[2]) : null;
                    eventDuration = d != null ? Duration.ofSeconds(d) : null;
                    tableId = p.length > 3 ? parseHex(p[3]) : null;
                    version = p.length > 4 ? parseHex(p[4]) : null;
                }
                case 'T' -> title = value;
                case 'S' -> shortText = value;
                case 'D' -> description = value.replace('|', '\n');
                case 'G' -> {
                    for (String g : value.trim().split("\\s+")) {
                        Integer v = parseHex(g);
                        if (v != null) {
                            genres.add(v);
                        }
                    }
                }
                case 'R' -> parentalRating = parseInt(value.trim());
                case 'X' -> {
                    String[] p = value.split(" ", 4);
                    Integer stream = p.length > 0 ? parseHex(p[0]) : null;
                    Integer type = p.length > 1 ? parseHex(p[1]) : null;
                    if (stream != null && type != null) {
                        components.add(new Recording.Component(stream, type,
                                p.length > 2 ? p[2] : "", p.length > 3 ? p[3] : ""));
                    }
                }
                case 'V' -> {
                    Long v = parseLong(value.trim());
                    vps = v != null && v > 0 ? Instant.ofEpochSecond(v) : null;
                }
                case 'F' -> {
                    String[] p = value.trim().split("\\s+", 2);
                    fps = parseDouble(p[0]);
                    frameParameters = p.length > 1 ? p[1] : null;
                }
                case 'P' -> priority = parseInt(value.trim());
                case 'L' -> lifetime = parseInt(value.trim());
                case 'O' -> errors = parseInt(value.trim());
                case '@' -> aux = value;
                case 'e' -> {
                    // Ende des Event-Blocks
                }
                default -> unknown.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
            }
        }

        return new Recording.Info(channelId, channelName, eventId, eventStart, eventDuration, tableId, version,
                title, shortText, description, List.copyOf(genres), parentalRating, List.copyOf(components), vps,
                fps, frameParameters, priority, lifetime, errors, aux, Collections.unmodifiableMap(unknown));
    }

    /** marks-Datei: je Zeile {@code h:mm:ss.ff Kommentar}, die Frame-Angabe ist 1-basiert. */
    public static List<Recording.Mark> parseMarks(String text, double fps) {
        List<Recording.Mark> marks = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String l = line.trim();
            Matcher m = MARK.matcher(l);
            if (!m.matches()) {
                continue;
            }
            long seconds = Long.parseLong(m.group(1)) * 3600 + Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3));
            long frame = m.group(4) != null ? Math.max(0, Long.parseLong(m.group(4)) - 1) : 0;
            Duration offset = Duration.ofSeconds(seconds).plus(framesToDuration(frame, fps));
            String position = m.group(4) != null
                    ? l.substring(0, m.end(4))
                    : l.substring(0, m.end(3));
            marks.add(new Recording.Mark(position, offset, m.group(5).trim()));
        }
        return List.copyOf(marks);
    }

    /** resume-Datei (TS): {@code I <Frame>}. */
    static Long parseResume(String text) {
        for (String line : text.split("\\R")) {
            if (line.startsWith("I ")) {
                return parseLong(line.substring(2).trim());
            }
        }
        return null;
    }

    /** resume.vdr (PES): binärer int in Maschinen-Byte-Reihenfolge (x86: little endian). */
    static Long parsePesResume(byte[] bytes) {
        if (bytes.length < 4) {
            return null;
        }
        return (long) ByteBuffer.wrap(bytes, 0, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static Duration framesToDuration(long frames, double fps) {
        return Duration.ofMillis(Math.round(frames * 1000.0 / fps));
    }

    private static String readText(Path file) throws IOException {
        return decode(Files.readAllBytes(file));
    }

    /** UTF-8, bei ungültigen Bytes ISO-8859-1 (ältere VDR-Installationen). */
    private static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }

    private static Long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer parseHex(String s) {
        try {
            return Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double parseDouble(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
