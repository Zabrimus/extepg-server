package extepg.recordings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecordingReaderTest {

    private static final String INFO = """
            C S19.2E-1-1019-10301 Das Erste HD
            E 12345 1700000000 5400 4E 1F
            T Tatort
            S Der Fall
            D Erste Zeile|Zweite Zeile
            G 10 14
            R 12
            X 5 0B deu HD-Video
            X 2 03 deu stereo
            X 4 44 deu Dolby Digital 2.0
            V 1700000100
            e
            F 50
            P 50
            L 99
            O 3
            @ <epgsearch><searchtimer>Tatort</searchtimer></epgsearch>
            Z neu
            """;

    @Test
    void readsRecordingsWithMetadata(@TempDir Path root) throws IOException {
        Path rec = root.resolve("Serien/%Tatort_~_Der_Fall/2023-11-14.22.13.10-0.rec");
        Files.createDirectories(rec);
        Files.writeString(rec.resolve("info"), INFO, StandardCharsets.UTF_8);
        Files.write(rec.resolve("00001.ts"), new byte[1000]);
        Files.write(rec.resolve("00002.ts"), new byte[500]);
        Files.write(rec.resolve("index"), new byte[8 * 100]);
        Files.writeString(rec.resolve("marks"), "0:00:01.26 Start\n0:01:00.01\n");
        Files.writeString(rec.resolve("resume"), "I 42\n");
        Files.writeString(rec.resolve(".timer"), "1@vdr\n");
        Files.writeString(rec.resolve("size"), "1500\n");

        // gelöschte Aufnahme und fremde Verzeichnisse werden ignoriert
        Files.createDirectories(root.resolve("Alt/2020-01-01.20.15.1-0.del"));
        Files.createDirectories(root.resolve("Fremd/kein-vdr.rec"));

        // altes PES-Format ohne info
        Path pes = root.resolve("Film/2008-01-31.20:15.50.99.rec");
        Files.createDirectories(pes);
        Files.write(pes.resolve("001.vdr"), new byte[10]);

        List<Recording> all = RecordingReader.readAll(root);
        assertEquals(2, all.size());

        Recording old = all.get(0);
        assertTrue(old.pesRecording());
        assertEquals("Film", old.name());
        assertEquals(50, old.priority());
        assertEquals(99, old.lifetime());
        assertNull(old.info());
        assertNull(old.channelNumber());

        Recording r = all.get(1);
        assertEquals("Serien~%Tatort / Der Fall", r.name());
        assertEquals("Serien", r.folder());
        assertEquals("Tatort / Der Fall", r.title());
        assertTrue(r.edited());
        assertFalse(r.pesRecording());
        assertEquals(LocalDateTime.of(2023, 11, 14, 22, 13), r.start());
        assertEquals(10, r.channelNumber());
        assertEquals(0, r.resumeId());
        assertEquals(2, r.videoFiles());
        assertEquals(1500, r.videoSize());
        assertEquals(100, r.frames());
        assertEquals(Duration.ofSeconds(2), r.length());
        assertEquals(42, r.resumeFrame());
        assertTrue(r.recording());
        assertEquals(1, r.otherFiles().size());
        assertTrue(r.otherFiles().containsKey("size"));

        assertEquals(2, r.marks().size());
        assertEquals("0:00:01.26", r.marks().get(0).position());
        assertEquals(Duration.ofMillis(1500), r.marks().get(0).offset());
        assertEquals("Start", r.marks().get(0).comment());
        assertEquals(Duration.ofSeconds(60), r.marks().get(1).offset());

        Recording.Info info = r.info();
        assertEquals("S19.2E-1-1019-10301", info.channelId());
        assertEquals("Das Erste HD", info.channelName());
        assertEquals(12345L, info.eventId());
        assertEquals(Instant.ofEpochSecond(1700000000), info.eventStart());
        assertEquals(Duration.ofMinutes(90), info.eventDuration());
        assertEquals(0x4E, info.tableId());
        assertEquals(0x1F, info.version());
        assertEquals("Tatort", info.title());
        assertEquals("Der Fall", info.shortText());
        assertEquals("Erste Zeile\nZweite Zeile", info.description());
        assertEquals(List.of(0x10, 0x14), info.genres());
        assertEquals(12, info.parentalRating());
        assertEquals(3, info.components().size());
        assertEquals(new Recording.Component(4, 0x44, "deu", "Dolby Digital 2.0"), info.components().get(2));
        assertEquals(Instant.ofEpochSecond(1700000100), info.vps());
        assertEquals(50.0, info.framesPerSecond());
        assertEquals(50, info.priority());
        assertEquals(99, info.lifetime());
        assertEquals(3, info.errors());
        assertTrue(info.aux().startsWith("<epgsearch>"));
        assertEquals(List.of("neu"), info.unknown().get('Z'));
    }

    @Test
    void decodesDirectoryNames() {
        assertEquals("Wer bin ich?", RecordingReader.decodeName("Wer_bin_ich#3F"));
        assertEquals("AC/DC: Live", RecordingReader.decodeName("AC~DC#3A_Live"));
        assertEquals("Größe", RecordingReader.decodeName("Größe"));
    }

    @Test
    void framesWithParametersFromVdr27() {
        Recording.Info info = RecordingReader.parseInfo("F 25 1920 1080 i 3\n");
        assertEquals(25.0, info.framesPerSecond());
        assertEquals("1920 1080 i 3", info.frameParameters());
    }
}
