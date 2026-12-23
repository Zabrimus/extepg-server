package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * Wartende Umschalttimer eines VDR für das Plugin (Option -s): JSON-Liste mit id, channel_id, start_time und title,
 * die Zeiten wie die Sendung jetzt im EPG steht.
 */
@Path("/getswitchtimers")
public class GetSwitchTimers {

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    public RestResponse<String> getSwitchTimers(@RestQuery String vdr) {
        Log.tracef("getswitchtimers vdr=%s", vdr);

        if (vdr == null || vdr.isBlank()) {
            return RestResponse.status(400);
        }

        return db.queryForResponse("get_vdr_switch_timers", "select get_vdr_switch_timers(?)",
                ps -> ps.setString(1, vdr));
    }
}
