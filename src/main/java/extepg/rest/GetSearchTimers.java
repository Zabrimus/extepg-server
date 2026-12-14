package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/getsearchtimers")
public class GetSearchTimers {

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    public RestResponse<String> getSearchTimers() {
        Log.trace("getSearchTimers called");

        return db.queryForResponse("get_searchtimer", "select timers res from get_searchtimer() timers", ps -> {
        });
    }
}
