package extepg.recordings;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Eine VDR-Aufnahme, also ein Verzeichnis {@code YYYY-MM-DD.hh.mm.<Kanal>-<ResumeId>.rec}
 * (bzw. im alten Format {@code YYYY-MM-DD.hh.mm.<Priorität>.<Lebensdauer>.rec}).
 *
 * @param directory      absoluter Pfad des .rec-Verzeichnisses
 * @param name           Name der Aufnahme wie im VDR, Ordner durch {@code ~} getrennt, z.B. {@code Serien~Tatort~Folge 1}
 * @param folder         Ordner ohne den letzten Namensteil, leer bei Aufnahmen direkt im Wurzelverzeichnis
 * @param title          letzter Namensteil (ohne führendes {@code %} geschnittener Aufnahmen)
 * @param edited         geschnittene Aufnahme (letzter Namensteil beginnt mit {@code %})
 * @param pesRecording   altes Format (VDR &lt; 1.7, {@code *.vdr}-Dateien)
 * @param start          Startzeit laut Verzeichnisname (lokale Zeit des VDR)
 * @param channelNumber  Kanalnummer laut Verzeichnisname (nur neues Format, sonst {@code null})
 * @param resumeId       Resume-ID laut Verzeichnisname (nur neues Format, sonst {@code null})
 * @param priority       Priorität: aus der info-Datei, im alten Format aus dem Verzeichnisnamen
 * @param lifetime       Lebensdauer: aus der info-Datei, im alten Format aus dem Verzeichnisnamen
 * @param info           Inhalt der info-Datei, {@code null} wenn keine vorhanden oder lesbar ist
 * @param videoFiles     Anzahl der Videodateien ({@code 00001.ts} bzw. {@code 001.vdr})
 * @param videoSize      Größe aller Videodateien in Bytes
 * @param frames         Anzahl Frames laut index-Datei, {@code null} ohne index
 * @param length         Länge aus index und Framerate, {@code null} ohne index
 * @param resumeFrame    Wiedergabeposition aus der resume-Datei, {@code null} wenn nicht vorhanden
 * @param marks          Schnittmarken aus der marks-Datei
 * @param recording      Aufnahme läuft gerade (Datei {@code .timer} vorhanden)
 * @param otherFiles     alle übrigen Dateien im Verzeichnis mit ihrer Größe
 */
public record Recording(
        Path directory,
        String name,
        String folder,
        String title,
        boolean edited,
        boolean pesRecording,
        LocalDateTime start,
        Integer channelNumber,
        Integer resumeId,
        Integer priority,
        Integer lifetime,
        Info info,
        int videoFiles,
        long videoSize,
        Long frames,
        Duration length,
        Long resumeFrame,
        List<Mark> marks,
        boolean recording,
        Map<String, Long> otherFiles) {

    /**
     * Inhalt der info-Datei (siehe VDR {@code cRecordingInfo::Read}).
     *
     * @param channelId       {@code C}: Kanal-ID, z.B. {@code S19.2E-1-1019-10301}
     * @param channelName     {@code C}: Kanalname
     * @param eventId         {@code E}: Event-ID
     * @param eventStart      {@code E}: Beginn der Sendung
     * @param eventDuration   {@code E}: Dauer der Sendung
     * @param tableId         {@code E}: Table-ID
     * @param version         {@code E}: Version
     * @param title           {@code T}
     * @param shortText       {@code S}
     * @param description     {@code D}, {@code |} durch Zeilenumbrüche ersetzt
     * @param genres          {@code G}: Content-Descriptoren (DVB-Genre-Bytes)
     * @param parentalRating  {@code R}
     * @param components      {@code X}: Audio-, Video- und Untertitelspuren
     * @param vps             {@code V}: VPS-Zeit
     * @param framesPerSecond {@code F}: erster Wert
     * @param frameParameters {@code F}: alle weiteren Werte (VDR 2.7: Breite, Höhe, Scan-Typ, Seitenverhältnis)
     * @param priority        {@code P}
     * @param lifetime        {@code L}
     * @param errors          {@code O}: Anzahl der Fehler bei der Aufnahme
     * @param aux             {@code @}: Zusatzdaten von Plugins (z.B. epgsearch), meist XML
     * @param unknown         alle übrigen Zeilen, nach Kennbuchstabe
     */
    public record Info(
            String channelId,
            String channelName,
            Long eventId,
            Instant eventStart,
            Duration eventDuration,
            Integer tableId,
            Integer version,
            String title,
            String shortText,
            String description,
            List<Integer> genres,
            Integer parentalRating,
            List<Component> components,
            Instant vps,
            Double framesPerSecond,
            String frameParameters,
            Integer priority,
            Integer lifetime,
            Integer errors,
            String aux,
            Map<Character, List<String>> unknown) {
    }

    /**
     * Eine Spur aus einer {@code X}-Zeile.
     *
     * @param stream      Stream-Typ (1 = Video MPEG-2, 2 = Audio, 3 = Untertitel, 4 = AC3, 5 = Video H.264, 6 = HE-AAC, 9 = Video H.265 …)
     * @param type        Komponententyp
     * @param language    Sprache, z.B. {@code deu}
     * @param description Beschreibung, kann leer sein
     */
    public record Component(int stream, int type, String language, String description) {
    }

    /**
     * Eine Schnittmarke aus der marks-Datei.
     *
     * @param position Position wie in der Datei, z.B. {@code 0:12:34.05}
     * @param offset   Position als Dauer (aus Position und Framerate)
     * @param comment  Kommentar hinter der Position, kann leer sein
     */
    public record Mark(String position, Duration offset, String comment) {
    }
}
