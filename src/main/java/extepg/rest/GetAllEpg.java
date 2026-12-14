package extepg.rest;

import extepg.common.AllEpgCache;
import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/getallepg")
@RunOnVirtualThread
public class GetAllEpg {

    @Inject
    AllEpgCache allEpgCache;

    @GET
    @RunOnVirtualThread
    @Produces(GetEpgCache.TEXT_UTF8)
    public RestResponse<byte[]> getEpg(@RestQuery String renew) {
        Log.debugf("getallepg: renew=%s", renew);

        try {
            return RestResponse.ok(allEpgCache.get("true".equals(renew)));
        } catch (IllegalStateException e) {
            return RestResponse.serverError();
        }
    }
}
