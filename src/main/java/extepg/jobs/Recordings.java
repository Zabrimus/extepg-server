package extepg.jobs;

import extepg.common.ShutdownState;
import extepg.json.Mapper;
import extepg.recordings.Recording;
import extepg.recordings.RecordingReader;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Liest regelmäßig die Aufnahmen aus {@code recording.dir} und speichert sie in der Tabelle {@code recordings}.
 * Ohne {@code recording.dir} läuft der Job nicht.
 */
@ApplicationScoped
public class Recordings {

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("recordings-job").daemon(true).factory());

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @Inject
    RecordingReader reader;

    @ConfigProperty(name = "recording.waittime", defaultValue = "30")
    long waitTime;

    void startup(@Observes @Priority(20) StartupEvent event) {
        if (!reader.isConfigured()) {
            Log.info("recording.dir is not set, recordings are not read");
            return;
        }
        scheduler.scheduleWithFixedDelay(this::run, 20, TimeUnit.MINUTES.toSeconds(waitTime), TimeUnit.SECONDS);
    }

    void shutdown(@Observes ShutdownEvent event) {
        scheduler.shutdownNow();
    }

    public boolean isConfigured() {
        return reader.isConfigured();
    }

    private void run() {
        if (ShutdownState.isStopping()) {
            return;
        }
        try {
            scan();
        } catch (Throwable t) {
            ShutdownState.logError("Error in recordings job", t);
        }
    }

    /**
     * Liest das Aufnahmeverzeichnis neu ein und gleicht die Tabelle ab.
     *
     * @return Anzahl der gefundenen Aufnahmen
     * @throws IllegalStateException wenn kein Verzeichnis konfiguriert ist oder es nicht gelesen werden kann.
     *                               Die Tabelle bleibt dann unverändert.
     */
    public synchronized int scan() throws IOException, SQLException {
        Path root = reader.recordingDir().orElseThrow(() -> new IllegalStateException("recording.dir is not set"));
        // fehlt das Verzeichnis (z.B. Netzlaufwerk nicht eingehängt), bleiben die gespeicherten Aufnahmen stehen
        if (!Files.isDirectory(root)) {
            throw new IllegalStateException("recording.dir = " + root + " is not a directory");
        }

        long started = System.currentTimeMillis();
        List<Recording> recordings = RecordingReader.readAll(root);
        Path base = root.toAbsolutePath().normalize();
        List<Map<String, Object>> rows = new ArrayList<>(recordings.size());
        for (Recording r : recordings) {
            rows.add(toRow(base, r));
        }

        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call update_recordings(?)")) {
            cs.setString(1, Mapper.toJson(rows));
            cs.execute();
        }

        Log.infof("Read %d recordings from %s in %d ms", recordings.size(), root, System.currentTimeMillis() - started);
        return recordings.size();
    }

    // Spaltennamen wie in update_recordings
    private static Map<String, Object> toRow(Path base, Recording r) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("path", base.relativize(r.directory().toAbsolutePath().normalize()).toString());
        row.put("name", r.name());
        row.put("folder", r.folder());
        row.put("title", r.title());
        row.put("edited", r.edited());
        row.put("pes", r.pesRecording());
        row.put("start_time", r.start().toString());
        row.put("channel_number", r.channelNumber());
        row.put("resume_id", r.resumeId());
        row.put("priority", r.priority());
        row.put("lifetime", r.lifetime());

        Recording.Info i = r.info();
        row.put("has_info", i != null);
        if (i != null) {
            row.put("channel_id", i.channelId());
            row.put("channel_name", i.channelName());
            row.put("event_id", i.eventId());
            row.put("event_start", i.eventStart() != null ? i.eventStart().getEpochSecond() : null);
            row.put("event_duration", i.eventDuration() != null ? i.eventDuration().toSeconds() : null);
            row.put("table_id", i.tableId());
            row.put("version", i.version());
            row.put("info_title", i.title());
            row.put("short_text", i.shortText());
            row.put("description", i.description());
            row.put("genres", i.genres());
            row.put("parental_rating", i.parentalRating());
            List<Map<String, Object>> components = new ArrayList<>();
            for (Recording.Component c : i.components()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("stream", c.stream());
                m.put("type", c.type());
                m.put("language", c.language());
                m.put("description", c.description());
                components.add(m);
            }
            row.put("components", components);
            row.put("vps", i.vps() != null ? i.vps().getEpochSecond() : null);
            row.put("fps", i.framesPerSecond());
            row.put("frame_parameters", i.frameParameters());
            row.put("errors", i.errors());
            row.put("aux", i.aux());
            Map<String, Object> unknown = new LinkedHashMap<>();
            i.unknown().forEach((k, v) -> unknown.put(String.valueOf(k), v));
            row.put("info_unknown", unknown.isEmpty() ? null : unknown);
        }

        row.put("video_files", r.videoFiles());
        row.put("video_size", r.videoSize());
        row.put("frames", r.frames());
        row.put("length", r.length() != null ? r.length().toSeconds() : null);
        row.put("resume_frame", r.resumeFrame());
        List<Map<String, Object>> marks = new ArrayList<>();
        for (Recording.Mark mark : r.marks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("position", mark.position());
            m.put("offset", mark.offset().toMillis() / 1000.0);
            m.put("comment", mark.comment());
            marks.add(m);
        }
        row.put("marks", marks);
        row.put("recording", r.recording());
        row.put("other_files", r.otherFiles());
        return row;
    }
}
