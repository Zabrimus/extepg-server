package extepg.common;

import io.agroal.api.AgroalDataSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.locks.ReentrantLock;

@ApplicationScoped
public class AllEpgCache {

    private final ReentrantLock refreshLock = new ReentrantLock();

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @Inject
    EpgMergeVersion epgMergeVersion;

    private volatile Cached cache;
    private volatile long lastAccessNanos;

    public byte[] get(boolean forceRenew) {
        lastAccessNanos = System.nanoTime();
        Cached cached = cache;
        if (!forceRenew && cached != null && cached.version() == epgMergeVersion.get()) {
            return cached.epg();
        }

        long seenGeneration = cached == null ? -1 : cached.generation();
        refreshLock.lock();
        try {
            long currentVersion = epgMergeVersion.get();
            cached = cache;
            if (cached != null && cached.version() == currentVersion
                    && (!forceRenew || cached.generation() != seenGeneration)) {
                return cached.epg();
            }

            long sequence = epgMergeVersion.writeSequence();
            byte[] epg = load();
            if (epgMergeVersion.isStable(sequence)) {
                cache = new Cached(currentVersion, cached == null ? 0 : cached.generation() + 1, epg);
            }
            return epg;
        } finally {
            refreshLock.unlock();
        }
    }

    /**
     * Gibt den Speicher des kompletten EPG frei, wenn er länger nicht abgerufen wurde
     * (getallepg wird nur selten benutzt, das EPG ist aber mehrere MB groß).
     */
    public void expireIfIdle(Duration idle) {
        if (cache != null && System.nanoTime() - lastAccessNanos > idle.toNanos() && refreshLock.tryLock()) {
            try {
                cache = null;
            } finally {
                refreshLock.unlock();
            }
        }
    }

    private byte[] load() {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_all_epg_data()");
             ResultSet result = ps.executeQuery()) {

            String epg = result.next() ? result.getString(1) : null;
            return epg == null ? new byte[0] : epg.getBytes(StandardCharsets.UTF_8);
        } catch (SQLException e) {
            ShutdownState.logError("Error executing SQL statement", e);
            throw new IllegalStateException("EPG could not be read: " + e.getMessage(), e);
        }
    }

    private record Cached(long version, long generation, byte[] epg) {
    }
}
