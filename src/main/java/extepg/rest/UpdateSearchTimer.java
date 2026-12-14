package extepg.rest;

import extepg.common.AfterCommitPublisher;
import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/updatesearchtimer")
public class UpdateSearchTimer {

    @Inject
    RestDb db;

    @Inject
    AfterCommitPublisher afterCommitPublisher;

    @POST
    @RunOnVirtualThread
    public RestResponse<Void> updateSearchTimer(String body) {
        Log.trace("updateSearchtimer called");

        boolean ok = db.call("update_searchtimer", "call update_searchtimer(?)", false, cs -> cs.setString(1, body));
        if (!ok) {
            return RestResponse.serverError();
        }

        afterCommitPublisher.publish("SearchTimerUpdate", "VDR");
        return RestResponse.ok();
    }
}
