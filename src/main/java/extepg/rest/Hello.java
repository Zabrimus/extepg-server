package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import java.time.ZoneId;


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

    @GET
    @RunOnVirtualThread
    public RestResponse<Void> getHello(@RestQuery String machineName, @RestQuery String host, @RestQuery String port,
                                       @RestQuery String tz, @RestQuery String version) {
        Log.tracef("received hello from %s,%s:%s,%s,%s", machineName, host, port, tz, version);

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
        return db.callForResponse("update_vdr", "call update_vdr(?,?,?,?,?)", false, cs -> {
            cs.setString(1, machineName);
            cs.setString(2, host);
            cs.setString(3, port);
            cs.setString(4, tz);
            cs.setString(5, pluginVersion);
        });
    }
}