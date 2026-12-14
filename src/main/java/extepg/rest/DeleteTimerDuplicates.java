package extepg.rest;

import extepg.json.Mapper;
import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.apache.commons.lang3.StringUtils;
import org.jboss.resteasy.reactive.RestResponse;

@Path("/deletetimerduplicates")
public class DeleteTimerDuplicates {

    @Inject
    RestDb db;

    @POST
    @RunOnVirtualThread
    public RestResponse<String> deleteTimerDuplicates(String body) {
        Log.tracef("deleteTimerDuplicates called: %s", body);

        Integer[] ids = Mapper.toIntegerArray(body);
        if (ids == null) {
            Log.warnf("rejected deletetimerduplicates, body is not a JSON array of integers: %s",
                    StringUtils.abbreviate(body, 200));
            return RestResponse.status(400);
        }

        return db.queryForResponse("delete timer_duplicate_done", """
                with deleted as (delete from timer_duplicate_done where id = any(?) returning 1)
                select count(*) from deleted
                """, ps -> ps.setArray(1, ps.getConnection().createArrayOf("integer", ids)));
    }
}
