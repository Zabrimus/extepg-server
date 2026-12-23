package extepg.dao;

import extepg.common.AfterCommitPublisher;
import extepg.i18n.LocalizedException;
import extepg.json.Mapper;
import extepg.model.*;
import io.agroal.api.AgroalDataSource;
import io.quarkus.agroal.DataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.Startup;
import io.vertx.core.eventbus.EventBus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;

import static jakarta.transaction.Transactional.TxType.REQUIRED;

@ApplicationScoped
@Startup
public class GuiDao {

    private static final String INVALID_REGULAR_EXPRESSION = "2201B";
    private static final long LOOKUP_TTL_MILLIS = 30_000;
    private static final String KEEP_PENDING_STATUS = "CASE WHEN status IN ('A', 'D') THEN status ELSE 'U' END";
    private final java.util.concurrent.atomic.AtomicLong cacheGeneration = new java.util.concurrent.atomic.AtomicLong();
    private final Map<String, CachedLookup> lookupCache = new java.util.concurrent.ConcurrentHashMap<>();

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    @DataSource("gui")
    AgroalDataSource dataSource;

    @Inject
    EventBus bus;

    @Inject
    AfterCommitPublisher afterCommitPublisher;

    private volatile CachedChannels channelCache;

    public GuiDao() {
    }

    public List<TimerModel> readAllTimer() {
        return readJsonList("select get_timer()", Mapper::toTimerModelList);
    }

    /**
     * Kanalgruppen in der Reihenfolge der channels.conf des VDR (erster Kanal der Gruppe), danach Gruppen, die nur
     * andere VDRs haben, alphabetisch. Ohne VDR alle Gruppen alphabetisch.
     */
    public List<String> getChannelGroups(String vdr) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     select g
                       from (select vc.channel_group g, min(vc.channel_number) n, 0 k
                               from vdr_channels vc
                              where vc.vdr = ? and coalesce(vc.channel_group, '') <> ''
                              group by vc.channel_group
                             union all
                             select cm.channel_group, null, 1
                               from channel_mapping cm
                              where coalesce(cm.channel_group, '') <> ''
                                and not exists (select 1 from vdr_channels vc
                                                 where vc.vdr = ? and vc.channel_group = cm.channel_group)
                              group by cm.channel_group) x
                      order by k, n, upper(g), g
                     """)) {

            ps.setString(1, vdr);
            ps.setString(2, vdr);

            List<String> groups = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    groups.add(rs.getString(1));
                }
            }
            return groups;
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    /**
     * Kanal-IDs eines VDR in der Reihenfolge seiner channels.conf.
     */
    public List<String> getVdrChannelIds(String vdr) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "select channel_id from vdr_channels where vdr = ? order by channel_number, channel_id")) {

            ps.setString(1, vdr);

            List<String> ids = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
            return ids;
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    public List<String> getCategories() {
        return cachedLookup("select distinct category from categories order by category");
    }

    public Map<String, String> getChannelNamesById() {
        long now = System.currentTimeMillis();
        long generation = cacheGeneration.get();

        CachedChannels cached = channelCache;
        if (cached != null && cached.generation() == generation && now - cached.loadedAt() < LOOKUP_TTL_MILLIS) {
            return cached.channels();
        }

        Map<String, String> result = new LinkedHashMap<>();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     select channel_id, max(channel_name)
                     from vdr_channels
                     where channel_name is not null
                     group by channel_id
                     order by min(channel_number), channel_id
                     """);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                result.put(rs.getString(1), rs.getString(2));
            }
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.channels.read", e, e.getMessage());
        }

        Map<String, String> unmodifiable = Collections.unmodifiableMap(result);
        channelCache = new CachedChannels(now, generation, unmodifiable);
        return unmodifiable;
    }

    /**
     * Programmübersicht: Kanäle mit ihren Sendungen im Zeitfenster [from, to) (siehe get_epg_overview).
     */
    public List<EpgGridModel.Channel> getEpgOverview(String vdr, String group, long from, long to) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_epg_overview(?, ?, ?, ?)")) {

            ps.setString(1, vdr);
            ps.setString(2, group);
            ps.setLong(3, from);
            ps.setLong(4, to);

            try (ResultSet result = ps.executeQuery()) {
                String json = result.next() ? result.getString(1) : null;
                return json == null ? new ArrayList<>() : Mapper.toEpgGridChannelList(json);
            }
        } catch (SQLException | RuntimeException e) {
            Log.error("Error reading epg overview", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    /**
     * Programmübersicht: Treffer der Filter über den ganzen EPG-Zeitraum (siehe get_epg_overview_hits).
     * mode "list" (Sendungen, die nach from enden, mit Gesamtzahl), "next" (ab from) oder "prev" (vor from, rückwärts).
     */
    public EpgGridModel.HitResult getEpgOverviewHits(String vdr, String group, Collection<String> categories,
                                                     int minStars, boolean timerOnly, int minFsk,
                                                     long from, String mode, int limit) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "select get_epg_overview_hits(?, ?, ?, ?, ?, ?, ?, ?, ?)")) {

            ps.setString(1, vdr);
            ps.setString(2, group);
            ps.setArray(3, con.createArrayOf("text", categories.toArray()));
            ps.setInt(4, minStars);
            ps.setBoolean(5, timerOnly);
            ps.setInt(6, minFsk);
            ps.setLong(7, from);
            ps.setString(8, mode);
            ps.setInt(9, limit);

            try (ResultSet result = ps.executeQuery()) {
                String json = result.next() ? result.getString(1) : null;
                return json == null ? new EpgGridModel.HitResult(0L, List.of()) : Mapper.toEpgGridHitResult(json);
            }
        } catch (SQLException | RuntimeException e) {
            Log.error("Error reading epg overview hits", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    /**
     * Eine Sendung der Programmübersicht für den Dialog mit der Beschreibung; null, wenn es sie nicht mehr gibt.
     */
    public EpgModel getEpgOverviewEntry(String channelId, long startTime, String vdr) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_epg_overview_entry(?, ?, ?)")) {

            ps.setString(1, channelId);
            ps.setLong(2, startTime);
            ps.setString(3, vdr);

            try (ResultSet result = ps.executeQuery()) {
                String json = result.next() ? result.getString(1) : null;
                return json == null ? null : Mapper.toEpgModel(json);
            }
        } catch (SQLException | RuntimeException e) {
            Log.error("Error reading epg entry", e);
            throw new LocalizedException("error.epgdata.read", e, e.getMessage());
        }
    }

    /**
     * VDRs, die Timer oder Umschalttimer verarbeiten, mit dem wartenden Umschalttimer für die Sendung.
     */
    public List<EpgActionVdr> getEpgActionVdrs(String channelId, long startTime) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_epg_action_vdrs(?, ?)")) {

            ps.setString(1, channelId);
            ps.setLong(2, startTime);

            try (ResultSet result = ps.executeQuery()) {
                return Mapper.toEpgActionVdrList(result.next() ? result.getString(1) : null);
            }
        } catch (SQLException | RuntimeException e) {
            Log.error("Error reading vdrs", e);
            throw new LocalizedException("error.vdrs.read", e, e.getMessage());
        }
    }

    /**
     * Umschalttimer für eine Sendung anlegen.
     *
     * @return id des Umschalttimers, null wenn die Sendung schon begonnen hat, nicht mehr existiert oder der VDR keine
     * Umschalttimer ausführt
     */
    public Integer addSwitchTimer(String vdr, String channelId, long startTime) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select add_switch_timer(?, ?, ?)")) {

            ps.setString(1, vdr);
            ps.setString(2, channelId);
            ps.setLong(3, startTime);

            try (ResultSet result = ps.executeQuery()) {
                return result.next() ? result.getObject(1, Integer.class) : null;
            }
        } catch (SQLException | RuntimeException e) {
            Log.error("Error adding switch timer", e);
            throw new LocalizedException("error.switchtimer.add", e, e.getMessage());
        }
    }

    public void deleteSwitchTimers(Collection<Integer> ids) {
        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call delete_switch_timers(?)")) {

            cs.setArray(1, con.createArrayOf("integer", ids.toArray()));
            cs.execute();
        } catch (SQLException | RuntimeException e) {
            Log.error("Error deleting switch timers", e);
            throw new LocalizedException("error.switchtimer.delete", e, e.getMessage());
        }
    }

    public List<SwitchTimerModel> getSwitchTimers() {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_switch_timers()");
             ResultSet result = ps.executeQuery()) {

            return Mapper.toSwitchTimerModelList(result.next() ? result.getString(1) : null);
        } catch (SQLException | RuntimeException e) {
            Log.error("Error reading switch timers", e);
            throw new LocalizedException("error.switchtimer.read", e, e.getMessage());
        }
    }

    /**
     * Timervorschlag für eine Sendung auf einem VDR (Vor-/Nachlauf, Tag und Uhrzeiten in dessen Zeitzone), null wenn
     * die Sendung oder der VDR nicht mehr existiert.
     */
    public TimerModel getEpgTimerProposal(String channelId, long startTime, String vdr) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_epg_timer_proposal(?, ?, ?)")) {

            ps.setString(1, channelId);
            ps.setLong(2, startTime);
            ps.setString(3, vdr);

            try (ResultSet result = ps.executeQuery()) {
                return Mapper.toTimerModel(result.next() ? result.getString(1) : null);
            }
        } catch (SQLException | RuntimeException e) {
            Log.error("Error reading timer proposal", e);
            throw new LocalizedException("error.epgdata.read", e, e.getMessage());
        }
    }

    public void invalidateLookups() {
        cacheGeneration.incrementAndGet();
        lookupCache.clear();
        channelCache = null;
    }

    public boolean isValidRegexp(String pattern) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select '' ~ ?")) {

            ps.setString(1, pattern);
            ps.executeQuery().close();
            return true;
        } catch (SQLException e) {
            if (INVALID_REGULAR_EXPRESSION.equals(e.getSQLState())) {
                Log.debugf("Invalid regexp '%s': %s", pattern, e.getMessage());
                return false;
            }
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.regexp.check", e, e.getMessage());
        }
    }

    public List<String> getVdrs() {
        return cachedLookup("select name from vdrs group by name order by upper(name)");
    }

    /**
     * Was beim Löschen eines VDR mit entfernt würde; searchTimers sind die Namen der Suchtimer, die das Löschen
     * verhindern.
     */
    public record VdrDeleteInfo(int timers, int duplicates, int channels, List<String> searchTimers) {
    }

    public VdrDeleteInfo getVdrDeleteInfo(String name) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     select (select count(*) from timers t where t.vdr_id = v.id),
                            (select count(*) from timer_duplicate_done d where d.vdr_id = v.id),
                            (select count(*) from vdr_channels c where c.vdr = v.name),
                            (select coalesce(array_agg(s.name order by upper(s.name)), '{}')
                               from searchtimer s where s.vdr_id = v.id)
                       from vdrs v
                      where v.name = ?
                     """)) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                List<String> searchTimers = List.of((String[]) rs.getArray(4).getArray());
                return new VdrDeleteInfo(rs.getInt(1), rs.getInt(2), rs.getInt(3), searchTimers);
            }
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    /**
     * Löscht den VDR mit Timern, Timer-Duplikaten und Kanalliste (delete_vdr). Verweisen Suchtimer auf ihn, wird
     * nichts gelöscht.
     */
    @Transactional(REQUIRED)
    public void deleteVdr(String name) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select delete_vdr(?)")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Log.infof("VDR %s deleted from the GUI, %s timers removed", name, rs.getObject(1));
            }
        } catch (SQLException e) {
            if ("23503".equals(e.getSQLState())
                    && e instanceof org.postgresql.util.PSQLException pe && pe.getServerErrorMessage() != null) {
                throw new LocalizedException("error.vdr.delete.searchtimer", e, name,
                        pe.getServerErrorMessage().getDetail());
            }
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.vdr.delete", e, e.getMessage());
        }

        invalidateLookups();
        afterCommitPublisher.publish("TimerUpdate", "Delete");
    }

    private List<String> cachedLookup(String sql) {
        long now = System.currentTimeMillis();
        long generation = cacheGeneration.get();

        CachedLookup cached = lookupCache.get(sql);
        if (cached != null && cached.generation() == generation && now - cached.loadedAt() < LOOKUP_TTL_MILLIS) {
            return cached.values();
        }

        List<String> values = new ArrayList<>();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet result = ps.executeQuery()) {

            while (result.next()) {
                values.add(result.getString(1));
            }
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.lookup.read", e, e.getMessage());
        }

        List<String> unmodifiable = Collections.unmodifiableList(values);
        lookupCache.put(sql, new CachedLookup(now, generation, unmodifiable));
        return unmodifiable;
    }

    @Transactional(REQUIRED)
    public void updateTimer(TimerModel timer) {
        String json = Mapper.toJson(timer);

        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call update_timer_gui(?)")) {

            Instant start = Instant.now();

            cs.setString(1, json);

            cs.executeUpdate();

            Instant finish = Instant.now();
            long duration = Duration.between(start, finish).toMillis();

            Log.tracef("Update Timer finished in %s ms", duration);
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.timer.save", e, e.getMessage());
        }

        afterCommitPublisher.publish("TimerUpdate", "Edit");
    }

    public ZoneId getVdrZone(String vdrName) {
        if (vdrName != null) {
            try (Connection con = dataSource.getConnection();
                 PreparedStatement ps = con.prepareStatement("select tz from vdrs where name = ?")) {

                ps.setString(1, vdrName);

                ResultSet result = ps.executeQuery();
                if (result.next() && result.getString(1) != null) {
                    return ZoneId.of(result.getString(1));
                }
            } catch (SQLException e) {
                Log.errorf(e, "Unable to determine time zone of VDR %s", vdrName);
                throw new LocalizedException("error.vdr.timezone", e, vdrName, e.getMessage());
            } catch (DateTimeException e) {
                Log.errorf(e, "Invalid time zone of VDR %s", vdrName);
            }
        }

        return ZoneId.systemDefault();
    }

    public Map<String, ZoneId> getVdrZones() {
        Map<String, ZoneId> result = new java.util.HashMap<>();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select name, tz from vdrs where tz is not null");
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                try {
                    result.put(rs.getString(1), ZoneId.of(rs.getString(2)));
                } catch (DateTimeException e) {
                    Log.errorf(e, "Invalid time zone of VDR %s", rs.getString(1));
                }
            }
        } catch (SQLException e) {
            Log.error("Unable to determine time zones of the VDRs", e);
            throw new LocalizedException("error.vdr.timezones", e, e.getMessage());
        }
        return result;
    }

    public List<SearchTimerModel> readAllSearchTimer() {
        return readJsonList("select get_searchtimer()", Mapper::toSearchTimerModelList);
    }

    @Transactional(REQUIRED)
    public void updateSearchTimer(SearchTimerModel timer) {
        String json = Mapper.toJson(timer);

        Log.tracef("SearchTimer:%n%s", json);

        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call update_searchtimer(?)")) {

            Instant start = Instant.now();

            cs.setString(1, json);

            cs.executeUpdate();

            Instant finish = Instant.now();
            long duration = Duration.between(start, finish).toMillis();

            Log.tracef("Update SearchTimer finished in %s ms", duration);
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.searchtimer.save", e, e.getMessage());
        }

        afterCommitPublisher.publish("SearchTimerUpdate", "Edit");
    }

    @Transactional(REQUIRED)
    public void setSearchTimerEnabled(int id, boolean enabled) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("update searchtimer set enabled = ? where id = ?")) {

            ps.setBoolean(1, enabled);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.searchtimer.update", e, e.getMessage());
        }

        afterCommitPublisher.publish("SearchTimerUpdate", "Enabled");
    }

    public void setSearchTimerActive(int id, boolean active) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("update searchtimer set active = ? where id = ?")) {

            ps.setBoolean(1, active);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.searchtimer.update", e, e.getMessage());
        }

        afterCommitPublisher.publish("SearchTimerUpdate", "Active");
    }

    @Transactional(REQUIRED)
    public void deleteSearchTimer(int id) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("delete from searchtimer where id = ?")) {

            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.searchtimer.delete", e, e.getMessage());
        }

        afterCommitPublisher.publish("SearchTimerUpdate", "Delete");
    }

    @Transactional(REQUIRED)
    public void deleteTimers(Set<Integer> sel) {
        updateTimerStatus(sel,
                "DELETE FROM timers WHERE id = ? AND status = 'A' AND sent_at IS NULL",
                "UPDATE timers SET status = 'D' WHERE id = ?");
    }

    @Transactional(REQUIRED)
    public void activateTimers(Set<Integer> sel) {
        updateTimerStatus(sel, "UPDATE timers SET flags = flags | 1, status = " + KEEP_PENDING_STATUS + " WHERE id = ?");
    }

    @Transactional(REQUIRED)
    public void deactivateTimers(Set<Integer> sel) {
        updateTimerStatus(sel, "UPDATE timers SET flags = flags & ~1, status = " + KEEP_PENDING_STATUS + " WHERE id = ?");
    }

    /**
     * Führt die Statements (Parameter: Timer-ID) für alle ausgewählten Timer aus, in der angegebenen Reihenfolge.
     */
    private void updateTimerStatus(Set<Integer> sel, String... statements) {
        if (sel.isEmpty()) {
            return;
        }

        try (Connection con = dataSource.getConnection()) {
            for (String sql : statements) {
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    for (Integer s : sel) {
                        ps.setInt(1, s);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
            }
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.timer.update", e);
        }

        afterCommitPublisher.publish("TimerUpdate", "Edit");
    }

    public EpgModel getEpg(int id) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select * from get_epg_data(?)")) {
            ps.setInt(1, id);

            try (ResultSet result = ps.executeQuery()) {
                String json = result.next() ? result.getString(1) : null;
                return json == null ? null : Mapper.toEpgModel(json);
            }
        } catch (Exception e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.epgdata.read", e, e.getMessage());
        }
    }

    public List<VdrChannelWithMappingsModel> getVdrChannelXmltvMapping() {
        return readJsonList("select * from get_vdrchannel_xmltv_mapping()", Mapper::toVdrChannelWithMappingsModel);
    }

    public List<XmltvChannelModel> getXmltvChannelModel() {
        return readJsonList("WITH cte as (select xc.ext_id, xc.source, xc.display_name, xc.icon from xmltv_channel xc order by xc.source, xc.display_name) SELECT json_agg(cte.*) from cte",
                Mapper::toXmltvChannelModel);
    }

    public void saveNewChannelMapping(String map1, String map2) {
        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call update_channel_mapping(?,?)")) {

            cs.setString(1, map1);
            cs.setString(2, map2);
            cs.executeUpdate();
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.channelmapping.save", e, e.getMessage());
        }

        invalidateLookups();
        afterCommitPublisher.publish("ChannelMappingUpdate", "Edit");
    }

    public void exportEpg(OutputStream out) throws IOException {
        try (Connection con = dataSource.getConnection()) {
            boolean autoCommit = con.getAutoCommit();
            con.setAutoCommit(false);
            try (PreparedStatement ps = con.prepareStatement("""
                    select get_epg_data_channelid(channel_id)
                    from (select distinct channel_id from channel_mapping) c
                    order by channel_id
                    """)) {
                ps.setFetchSize(10);

                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String channelEpg = rs.getString(1);
                        if (channelEpg != null && !channelEpg.isEmpty()) {
                            out.write(channelEpg.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                }
            } finally {
                con.rollback(); // nur gelesen
                con.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.epg.read", e, e.getMessage());
        }
    }

    public List<DryRunSearchTimerModel> dryRunSearchTimer(String timerJson) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select dry_run_searchtimer(?::text)")) {

            ps.setString(1, timerJson);

            ResultSet result = ps.executeQuery();
            if (result.next()) {
                return Mapper.toDryRunSearchTimerModelList(result.getString(1));
            }

            return Collections.emptyList();
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.dryrun", e, e.getMessage());
        } catch (RuntimeException e) {
            Log.error("Error converting dry run result", e);
            throw new LocalizedException("error.dryrun.result", e, e.getMessage());
        }
    }

    public String getVdrTimezone(String timerJson) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     select tz from vdrs
                      where name = (?::jsonb ->> 'vdr_name')
                         or (?::jsonb ->> 'vdr_name' is null and id = (?::jsonb ->> 'vdr_id')::int)
                      limit 1
                     """)) {

            ps.setString(1, timerJson);
            ps.setString(2, timerJson);
            ps.setString(3, timerJson);

            ResultSet result = ps.executeQuery();
            if (result.next()) {
                return result.getString("tz");
            }

            return null;
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.vdr.timezone.determine", e, e.getMessage());
        }
    }

    /** Alle VDRs, die sich schon einmal beim Server angemeldet haben. */
    public List<VdrInfoModel> getVdrInfos() {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     select name, host, port, tz, last_seen, margin_start, margin_stop, plugin_version, mac,
                            wol_attempt_at, wol_timers, wol_error, wol_state
                       from vdrs
                      order by upper(name)
                     """);
             ResultSet rs = ps.executeQuery()) {

            List<VdrInfoModel> vdrs = new ArrayList<>();
            while (rs.next()) {
                vdrs.add(new VdrInfoModel(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getLong(5), rs.getObject(6, Integer.class), rs.getObject(7, Integer.class),
                        rs.getString(8), rs.getString(9), rs.getObject(10, Long.class), rs.getObject(11, Integer.class),
                        rs.getString(12), rs.getString(13)));
            }
            return vdrs;
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    public List<TimerDuplicateDoneModel> getTimerDuplicateDone() {
        return readJsonList("select get_timer_duplicate_done()", Mapper::toTimerDuplicateDoneModelList);
    }

    @Transactional(REQUIRED)
    public void deleteTimerDuplicateDone(Set<Integer> ids) {
        if (ids.isEmpty()) {
            return;
        }

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("delete from timer_duplicate_done where id = ?")) {

            for (Integer id : ids) {
                ps.setInt(1, id);
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.duplicates.delete", e);
        }
    }

    public String exportTimer() {
        // timers.raw_data
        return "Timer";
    }

    public String exportChannels() {
        return "Channels";
    }

    public String exportChannelMapping() {
        return readString("select * from get_channel_mapping_export()");
    }

    private <T> List<T> readJsonList(String sql, Function<String, List<T>> mapper) {
        String json = readString(sql);
        if (json == null) {
            return new ArrayList<>();
        }

        try {
            return new ArrayList<>(mapper.apply(json));
        } catch (Exception e) {
            Log.errorf(e, "Error mapping result of %s", sql);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    /**
     * IDs der Timer, die nicht mehr zu ihrem Such-Timer passen (siehe get_searchtimer_mismatch_timers).
     */
    public Set<Integer> getSearchTimerMismatchIds() {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select get_searchtimer_mismatch_timers()");
             ResultSet result = ps.executeQuery()) {

            Set<Integer> ids = new HashSet<>();
            if (result.next() && result.getArray(1) != null) {
                for (Object id : (Object[]) result.getArray(1).getArray()) {
                    ids.add(((Number) id).intValue());
                }
            }
            return ids;
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    private String readString(String sql) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet result = ps.executeQuery()) {

            return result.next() ? result.getString(1) : null;
        } catch (SQLException e) {
            Log.error("Error executing SQL statement", e);
            throw new LocalizedException("error.data.read", e, e.getMessage());
        }
    }

    private record CachedChannels(long loadedAt, long generation, Map<String, String> channels) {
    }

    private record CachedLookup(long loadedAt, long generation, List<String> values) {
    }
}
