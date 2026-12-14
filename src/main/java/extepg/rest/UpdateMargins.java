package extepg.rest;

import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/updatemargins")
public class UpdateMargins {

    @Inject
    RestDb db;

    private static Integer parseMinutes(String value) {
        if (value == null || !value.trim().matches("\\d{1,4}")) {
            return null;
        }
        int minutes = Integer.parseInt(value.trim());
        return minutes <= 1440 ? minutes : null;
    }

    @GET
    @RunOnVirtualThread
    public RestResponse<Void> getUpdateMargins(@RestQuery String machineName, @RestQuery String marginStart, @RestQuery String marginEnd) {
        Log.debugf("received updatemargins from %s,%s,%s", machineName, marginStart, marginEnd);

        Integer start = parseMinutes(marginStart);
        Integer end = parseMinutes(marginEnd);
        if (machineName == null || machineName.isBlank() || start == null || end == null) {
            return RestResponse.status(400);
        }

        return db.callForResponse("update_margins", "call update_margins(?,?,?)", false, cs -> {
            cs.setString(1, machineName);
            cs.setInt(2, start);
            cs.setInt(3, end);
        });
    }
}
