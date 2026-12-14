package extepg.rest;

import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/dropoutdated")
public class DropOutdated {

    @Inject
    RestDb db;

    @GET
    @RunOnVirtualThread
    public RestResponse<Void> dropOutdated(@RestQuery String channelid, @RestQuery String segmentstart, @RestQuery String segmentend, @RestQuery String tableid, @RestQuery String version) {
        if (channelid == null || channelid.isBlank()) {
            return RestResponse.status(400);
        }

        long segStart;
        long segEnd;
        int table;
        int vers;
        try {
            segStart = Long.parseLong(segmentstart);
            segEnd = Long.parseLong(segmentend);
            table = Integer.parseInt(tableid);
            vers = Integer.parseInt(version);
        } catch (NumberFormatException e) {
            // fehlende (null) oder nicht numerische Parameter
            return RestResponse.status(400);
        }

        return db.callForResponse("drop_outdated_segments", "call drop_outdated_segments(?,?,?,?,?)", false, cs -> {
            cs.setString(1, channelid);
            cs.setLong(2, segStart);
            cs.setLong(3, segEnd);
            cs.setInt(4, table);
            cs.setInt(5, vers);
        });
    }
}
