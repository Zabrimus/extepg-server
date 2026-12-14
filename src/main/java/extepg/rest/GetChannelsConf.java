package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/getchannelsconf")
public class GetChannelsConf {

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    @Produces(GetEpgCache.TEXT_UTF8)
    public RestResponse<String> getChannelsConf(@RestQuery String vdr) {
        Log.tracef("getChannelsConf called: %s", vdr);

        if (vdr == null || vdr.isBlank()) {
            return RestResponse.status(400);
        }

        return db.queryForResponse("get_vdr_channels_conf", "select get_vdr_channels_conf(?)", ps -> ps.setString(1, vdr));
    }
}
