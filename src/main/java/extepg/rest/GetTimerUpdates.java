package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/gettimerupdates")
public class GetTimerUpdates {

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    public RestResponse<String> getTimerUpdates(@RestQuery String vdr, @RestQuery String type) {
        Log.tracef("gettimerupdates vdr=%s, type=%s", vdr, type);

        if (vdr == null || vdr.isBlank() || type == null || type.isBlank()) {
            // request is incomplete
            return RestResponse.status(400);
        }

        return db.queryForResponse("get_timer_update", "select * from get_timer_update(?, ?) upds", ps -> {
            ps.setString(1, vdr);
            ps.setString(2, type);
        });
    }
}
