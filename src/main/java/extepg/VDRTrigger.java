package extepg;

import extepg.common.ShutdownState;
import extepg.json.Mapper;
import extepg.model.VDR;
import extepg.rest.TriggerClient;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.List;

@ApplicationScoped
public class VDRTrigger {

    private static final Duration JOIN_TIMEOUT = Duration.ofSeconds(30);
    @Inject
    AgroalDataSource dataSource;
    @Inject
    TriggerClient triggerCLient;

    public void triggerEpgCache() {
        List<VDR> vdrs;

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select json_agg(v.*) from vdrs v")) {

            ResultSet result = ps.executeQuery();
            if (!result.next()) {
                return;
            }

            vdrs = Mapper.toVDRList(result.getString(1));
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
            return;
        }

        List<Thread> threads = vdrs.stream()
                .map(vdr -> Thread.ofVirtual().start(() -> triggerCLient.trigger("epgcache", vdr.getHost(), vdr.getPort())))
                .toList();

        long deadline = System.nanoTime() + JOIN_TIMEOUT.toNanos();
        for (Thread thread : threads) {
            try {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0 || !thread.join(Duration.ofNanos(remaining))) {
                    Log.warnf("triggerEpgCache: not all VDRs answered within %s s", JOIN_TIMEOUT.toSeconds());
                    threads.forEach(Thread::interrupt);
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
