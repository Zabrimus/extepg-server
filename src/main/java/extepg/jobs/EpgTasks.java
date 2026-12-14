package extepg.jobs;

import extepg.VDRTrigger;
import extepg.common.*;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@ApplicationScoped
public class EpgTasks {
    private static final Duration ALL_EPG_CACHE_IDLE = Duration.ofMinutes(30);
    private static final Duration TRIGGER_INTERVAL = Duration.ofMinutes(30);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("epg-tasks").daemon(true).factory());

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @Inject
    VDRTrigger vdrTrigger;

    @Inject
    EpgMergeVersion epgMergeVersion;

    @Inject
    AfterCommitPublisher afterCommitPublisher;

    @Inject
    AllEpgCache allEpgCache;

    private String lastFingerprint;
    private Instant lastEpgCacheTrigger;

    public EpgTasks() {
    }

    void startup(@Observes @Priority(10) StartupEvent event) {
        Runnable epgTasks = () -> {
            epgMergeVersion.beginWrite();
            boolean changed = true;
            try {
                runEpgCycle();
                changed = epgMergeChanged();
            } finally {
                epgMergeVersion.endWrite(changed);
            }

            boolean servedDuringWrite = epgMergeVersion.consumeServedDuringWrite();
            Instant now = Instant.now();
            if (changed || servedDuringWrite || lastEpgCacheTrigger == null
                    || !now.isBefore(lastEpgCacheTrigger.plus(TRIGGER_INTERVAL))) {
                lastEpgCacheTrigger = now;
                runSafely("triggerEpgCache", vdrTrigger::triggerEpgCache);
            }

            allEpgCache.expireIfIdle(ALL_EPG_CACHE_IDLE);
        };

        scheduler.scheduleWithFixedDelay(epgTasks, 0, 3, TimeUnit.MINUTES);
    }

    private void runEpgCycle() {
        runSafely("epgCleanup", EpgTasks.this::epgCleanup);
        runSafely("epgMergeAll", EpgTasks.this::epgMergeAll);
        runSafely("fillCategories", EpgTasks.this::fillCategories);
        runSafely("executeFindOtherXmlId", EpgTasks.this::executeFindOtherXmlId);
        runSafely("enhanceDescription", EpgTasks.this::enhanceDescription);
        runSafely("updateParentalRating", EpgTasks.this::updateParentalRating);
        runSafely("executeSearchTimer", EpgTasks.this::executeSearchTimer);
    }

    void shutdown(@Observes ShutdownEvent event) {
        scheduler.shutdownNow();
    }

    public void epgCleanup() {
        callLocked("epg cleanup", "call delete_outdated_epg()");
    }

    public void epgMergeAll() {
        callLockedPerChannel("epg mergeall", "call merge(?)");
    }

    public void fillCategories() {
        callLocked("fill categories", "call fill_categories()");
    }

    private boolean epgMergeChanged() {
        String fingerprint = null;
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select epg_merge_fingerprint()");
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                fingerprint = rs.getString(1);
            }
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement epg_merge_fingerprint", e);
        }

        boolean changed = fingerprint == null || !fingerprint.equals(lastFingerprint);
        lastFingerprint = fingerprint;
        Log.debugf("epg_merge %s", (changed ? "changed" : "unchanged"));
        return changed;
    }

    public void executeSearchTimer() {
        callLocked("execute searchtimer", "call execute_all_searchtimer()");

        afterCommitPublisher.publish("TimerUpdate", "SearchTimer");
        afterCommitPublisher.publish("SearchTimerUpdate", "SearchTimer");
    }

    public void executeFindOtherXmlId() {
        callLocked("fill_other_xmltv_id", "call fill_other_xmltv_id()");
    }

    public void updateParentalRating() {
        callLocked("update_parental_rating", "call update_parental_rating()");
    }

    public void enhanceDescription() {
        callLockedPerChannel("enhance_description", "call enhance_description(?)");
    }

    private void callLocked(String name, String sql) {
        DbLock.lock.lock();
        try {
            Instant start = Instant.now();

            try (Connection con = dataSource.getConnection();
                 CallableStatement cs = con.prepareCall(sql)) {
                cs.executeUpdate();
            } catch (Exception e) {
                ShutdownState.logError("Error executing SQL statement " + name, e);
            }

            Log.debugf("%s finished in %s ms", name, Duration.between(start, Instant.now()).toMillis());
        } finally {
            DbLock.lock.unlock();
        }
    }

    private void callLockedPerChannel(String name, String sql) {
        List<String> channelIds = getChannelIds();
        List<Thread> threads = new ArrayList<>();

        DbLock.lock.lock();
        try {
            Instant start = Instant.now();

            for (String cid : channelIds) {
                threads.add(Thread.ofVirtual().start(() -> {
                    try (Connection con = dataSource.getConnection();
                         CallableStatement cs = con.prepareCall(sql)) {

                        cs.setString(1, cid);
                        cs.executeUpdate();
                    } catch (Exception e) {
                        ShutdownState.logError("Error executing SQL statement " + name + " for channel " + cid, e);
                    }
                }));
            }

            for (Thread th : threads) {
                try {
                    th.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            Log.debugf("%s finished in %s ms", name, Duration.between(start, Instant.now()).toMillis());
        } finally {
            DbLock.lock.unlock();
        }
    }

    private void runSafely(String name, Runnable job) {
        if (ShutdownState.isStopping()) {
            return;
        }

        try {
            job.run();
        } catch (Throwable t) {
            ShutdownState.logError("Error in timer job " + name, t);
        }
    }

    private List<String> getChannelIds() {
        List<String> channelIds = new ArrayList<>();

        // get all channel ids
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT DISTINCT channel_id cid FROM channel_mapping")) {

            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                channelIds.add(rs.getString("cid"));
            }
        } catch (Exception e) {
            ShutdownState.logError("Error executing SQL statement", e);
            return Collections.emptyList();
        }

        return channelIds;
    }
}

