package extepg.model;

/**
 * Ein VDR aus der Tabelle vdrs für die GUI-Ansicht "VDRs".
 *
 * @param lastSeen      letzte Anmeldung (hello) in Epoch-Sekunden; wird höchstens alle 5 Minuten fortgeschrieben
 * @param pluginVersion Version des Plugins, null bei älteren Plugins ohne Versionsangabe
 */
public record VdrInfoModel(String name, String host, String port, String tz, long lastSeen,
                           Integer marginStart, Integer marginStop, String pluginVersion) {
}
