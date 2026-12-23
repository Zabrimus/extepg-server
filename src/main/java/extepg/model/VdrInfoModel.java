package extepg.model;

/**
 * Ein VDR aus der Tabelle vdrs für die GUI-Ansicht "VDRs".
 *
 * @param lastSeen      letzte Anmeldung (hello) in Epoch-Sekunden; wird höchstens alle 5 Minuten fortgeschrieben
 * @param pluginVersion Version des Plugins, null bei älteren Plugins ohne Versionsangabe
 * @param mac           MAC-Adresse (aa:bb:cc:dd:ee:ff) für Wake-on-LAN, null wenn das Plugin keine gemeldet hat
 * @param wolAttemptAt  letzter Weckversuch in Epoch-Sekunden, null wenn noch nie geweckt wurde
 * @param wolTimers     Anzahl der neuen Timer beim letzten Weckversuch
 * @param wolError      Fehlermeldung des letzten Weckversuchs, null wenn das Paket gesendet wurde
 * @param wolState      Wake-on-LAN an der Netzwerkkarte laut Plugin: "on", "off", "unsupported", null = unbekannt
 */
public record VdrInfoModel(String name, String host, String port, String tz, long lastSeen,
                           Integer marginStart, Integer marginStop, String pluginVersion, String mac,
                           Long wolAttemptAt, Integer wolTimers, String wolError, String wolState) {
}
