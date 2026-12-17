package extepg.rest;

import extepg.common.ShutdownState;
import extepg.json.Mapper;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@Path("/collectedepg")
public class CollectedEpg {

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @Inject
    TriggerClient triggerClient;

    @POST
    @RunOnVirtualThread
    public RestResponse<Void> getCollectedEpgs(@RestQuery String vdr, String body) {
        Log.debugf("received collectedepg from %s", vdr);

        if (vdr == null || vdr.isBlank() || !Mapper.isJsonObject(body)) {
            return RestResponse.status(400);
        }

        String host;
        String port;

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select host, port from vdrs where name = ?")) {

            ps.setString(1, vdr);
            ResultSet rs = ps.executeQuery();
            if (!rs.next()) {
                Log.warnf("collectedepg from unknown VDR %s", vdr);
                return RestResponse.notFound();
            }

            host = rs.getString("host");
            port = rs.getString("port");
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
            return RestResponse.serverError();
        }

        Thread.ofVirtual().start(() -> {
            String result;
            try (Connection con = dataSource.getConnection();
                 // alle vier Listen leer: nichts an den VDR senden (NULL)
                 PreparedStatement ps = con.prepareStatement("""
                         select case when a.epg_new_xmltv = '{}' and a.epg_unknown_xmltv = '{}'
                                      and a.epg_xmltv_vdr = '{}' and a.epg_new_vdr = '{}'
                                     then null
                                     else to_json(a) end rs
                           from classify_event_ids(?::jsonb) a
                         """)) {

                ps.setString(1, RestDb.withoutNul(body));

                try (ResultSet rs = ps.executeQuery()) {
                    result = rs.next() ? rs.getString("rs") : null;
                }
            } catch (Exception e) {
                ShutdownState.logError("Error executing SQL statement", e);
                return;
            }

            if (result != null) {
                triggerClient.triggerPost("epgupdate", result, host, port);
            } else {
                Log.debugf("collectedepg from %s: nothing to update", vdr);
            }
        });

        return RestResponse.ok();
    }
}
