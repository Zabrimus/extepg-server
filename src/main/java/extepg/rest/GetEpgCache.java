package extepg.rest;

import extepg.common.EpgMergeVersion;
import extepg.common.ShutdownState;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import org.jboss.resteasy.reactive.RestResponse;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.locks.ReentrantLock;

@Path("/getepgcache")
@RunOnVirtualThread
@Singleton
public class GetEpgCache {

    static final String TEXT_UTF8 = "text/plain; charset=UTF-8";

    private static final String SQL = """
            SELECT coalesce(json_object_agg(em.channel_id || '.' || coalesce(em.vdr_event_id, em.xmltv_event_id),
                                            json_build_object('title', em.title,
                                                              'short_text', coalesce(em.short_text, ''),
                                                              'description', coalesce(em.description, ''))),
                            '{}'::json) AS json_object
            FROM epg_merge em
            WHERE em.title IS NOT NULL
              AND coalesce(em.vdr_event_id, em.xmltv_event_id) IS NOT NULL
            """;

    private final ReentrantLock refreshLock = new ReentrantLock();
    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @Inject
    EpgMergeVersion epgMergeVersion;

    private volatile Cached cache;

    @GET
    @RunOnVirtualThread
    @Produces(TEXT_UTF8)
    public RestResponse<byte[]> getEpgCache() {
        Log.trace("getepgcache");

        Cached cached = cache;
        if (cached != null && cached.version() == epgMergeVersion.get()) {
            return RestResponse.ok(cached.json());
        }

        refreshLock.lock();
        try {
            long currentVersion = epgMergeVersion.get();
            cached = cache;
            if (cached != null && cached.version() == currentVersion) {
                return RestResponse.ok(cached.json());
            }

            long sequence = epgMergeVersion.writeSequence();
            try (Connection con = dataSource.getConnection();
                 PreparedStatement ps = con.prepareStatement(SQL);
                 ResultSet result = ps.executeQuery()) {

                String text = result.next() ? result.getString("json_object") : null;
                byte[] json = text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);

                if (epgMergeVersion.isStable(sequence)) {
                    cache = new Cached(currentVersion, json);
                } else {
                    epgMergeVersion.markServedDuringWrite();
                }

                return RestResponse.ok(json);
            } catch (Exception e) {
                ShutdownState.logError("Error executing SQL statement", e);
                return RestResponse.serverError();
            }
        } finally {
            refreshLock.unlock();
        }
    }

    private record Cached(long version, byte[] json) {
    }
}
