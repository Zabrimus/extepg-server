package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import java.util.Set;

/**
 * Ergebnis eines Umschalttimers vom Plugin: S = umgeschaltet, D = nicht umgeschaltet, F = nicht möglich.
 */
@Path("/markswitchtimer")
public class MarkSwitchTimer {

    private static final Set<String> VALID_STATES = Set.of("S", "D", "F");

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    public RestResponse<Void> markSwitchTimer(@RestQuery String vdr, @RestQuery String id, @RestQuery String status) {
        Log.debugf("markswitchtimer vdr=%s, id=%s, status=%s", vdr, id, status);

        if (vdr == null || vdr.isBlank() || id == null || !id.matches("\\d{1,9}") || !VALID_STATES.contains(status)) {
            Log.warnf("rejected markswitchtimer with invalid parameters: %s, %s, %s", vdr, id, status);
            return RestResponse.status(400);
        }

        return db.callForResponse("mark_switch_timer", "call mark_switch_timer(?,?,?)", false, cs -> {
            cs.setString(1, vdr);
            cs.setInt(2, Integer.parseInt(id));
            cs.setString(3, status);
        });
    }
}
