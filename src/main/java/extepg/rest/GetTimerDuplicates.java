package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/gettimerduplicates")
public class GetTimerDuplicates {

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    public RestResponse<String> getTimerDuplicates() {
        Log.trace("getTimerDuplicates called");

        return db.queryForResponse("get_timer_duplicate_done", "select get_timer_duplicate_done()", ps -> {
        });
    }
}
