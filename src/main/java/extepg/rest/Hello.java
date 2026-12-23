package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import java.time.ZoneId;
import java.util.Locale;


@Path("/hello")
public class Hello {

    @Inject
    RestDb db;

    private static boolean isValidTimeZone(String tz) {
        return tz != null && ZoneId.getAvailableZoneIds().contains(tz);
    }

    private static boolean isValidPort(String port) {
        if (port == null || !port.matches("\\d{1,5}")) {
            return false;
        }
        int value = Integer.parseInt(port);

        return value >= 1 && value <= 65535;
    }

    /**
     * Plugin-Version, wie sie in der GUI angezeigt wird. Ungültige Werte werden verworfen statt die Anmeldung
     * abzulehnen; ältere Plugins schicken gar keine Version.
     */
    static String pluginVersion(String version) {
        if (version == null || version.isBlank()) {
            return null;
        }
        if (!version.matches("[A-Za-z0-9._+~-]{1,32}")) {
            Log.warnf("ignored invalid plugin version in hello: %s", version);
            return null;
        }
        return version;
    }

    /**
     * MAC-Adresse der Netzwerkkarte des VDR, normiert auf aa:bb:cc:dd:ee:ff (für Wake-on-LAN). Wie bei der Version
     * werden ungültige Werte verworfen statt die Anmeldung abzulehnen; ältere Plugins schicken keine MAC.
     */
    static String macAddress(String mac) {
        if (mac == null || mac.isBlank()) {
            return null;
        }
        String normalized = mac.trim().toLowerCase(Locale.ROOT).replace('-', ':');
        if (!normalized.matches("[0-9a-f]{2}(:[0-9a-f]{2}){5}")) {
            Log.warnf("ignored invalid MAC address in hello: %s", mac);
            return null;
        }
        // 00:00:00:00:00:00 (z.B. Loopback) und Multicast-Adressen (niedrigstes Bit im ersten Byte) taugen nicht zum Wecken
        if (normalized.equals("00:00:00:00:00:00") || (Integer.parseInt(normalized.substring(0, 2), 16) & 1) != 0) {
            Log.warnf("ignored unusable MAC address in hello: %s", mac);
            return null;
        }
        return normalized;
    }

    /**
     * Wake-on-LAN an der Netzwerkkarte des VDR, wie das Plugin ihn ermittelt: "on", "off" oder "unsupported". Andere
     * Werte werden verworfen (unbekannt); ältere Plugins schicken keinen.
     */
    static String wolState(String wol) {
        if (wol == null || wol.isBlank()) {
            return null;
        }
        String state = wol.trim().toLowerCase(Locale.ROOT);
        if (!state.equals("on") && !state.equals("off") && !state.equals("unsupported")) {
            Log.warnf("ignored invalid Wake-on-LAN state in hello: %s", wol);
            return null;
        }
        return state;
    }

    /**
     * Führt das Plugin Umschalttimer aus (Option -s)? "1" = ja; fehlt der Parameter (ältere Plugins oder ohne -s) oder
     * hat er einen anderen Wert, nein.
     */
    static boolean switchTimers(String value) {
        return value != null && value.trim().equals("1");
    }

    @GET
    @RunOnVirtualThread
    public RestResponse<Void> getHello(@RestQuery String machineName, @RestQuery String host, @RestQuery String port,
                                       @RestQuery String tz, @RestQuery String version, @RestQuery String mac,
                                       @RestQuery String wol, @RestQuery("switch") String switchTimers) {
        Log.tracef("received hello from %s,%s:%s,%s,%s,%s,%s,%s", machineName, host, port, tz, version, mac, wol,
                switchTimers);

        if (machineName == null || machineName.isBlank()) {
            Log.warn("rejected hello without machineName");
            return RestResponse.status(400);
        }

        if (host == null || !host.matches("[A-Za-z0-9.-]+") || !isValidPort(port)) {
            Log.warnf("rejected hello with invalid host or port: %s:%s", host, port);
            return RestResponse.status(400);
        }

        if (!isValidTimeZone(tz)) {
            Log.warnf("rejected hello with invalid time zone: %s", tz);
            return RestResponse.status(400);
        }

        String pluginVersion = pluginVersion(version);
        String macAddress = macAddress(mac);
        String wolState = wolState(wol);
        boolean switchEnabled = switchTimers(switchTimers);
        return db.callForResponse("update_vdr", "call update_vdr(?,?,?,?,?,?,?,?)", false, cs -> {
            cs.setString(1, machineName);
            cs.setString(2, host);
            cs.setString(3, port);
            cs.setString(4, tz);
            cs.setString(5, pluginVersion);
            cs.setString(6, macAddress);
            cs.setString(7, wolState);
            cs.setBoolean(8, switchEnabled);
        });
    }
}