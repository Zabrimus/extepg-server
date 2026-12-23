package extepg.gui;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vordefinierte Diagnose-Abfragen. Platzhalter im SQL:
 * <ul>
 *     <li>{@code ${name}}: Parameter, wird als Bind-Variable übergeben</li>
 *     <li>{@code @T(ausdruck)}: Epoch-Sekunden als lesbare Zeit in der Zeitzone des Servers</li>
 * </ul>
 * Titel und Beschreibung stehen in den Übersetzungen unter {@code diagnosis.<key>.title} und
 * {@code diagnosis.<key>.description}.
 */
enum Diagnosis {

    CHANNEL_SOURCES("channel_sources", EnumSet.of(Param.CHANNEL), EnumSet.of(Param.CHANNEL), """
            SELECT 'channel_mapping' AS what, cm.source, cm.ext_id, cm.merge, cm.channel_name,
                   xc.id AS xmltv_channel_id, xc.configured, count(xe.id) AS events,
                   @T(min(xe.start_time)) AS first_start, @T(max(xe.stop_time)) AS last_stop
              FROM channel_mapping cm
              LEFT JOIN xmltv_channel xc ON xc.ext_id = cm.ext_id AND xc.source = cm.source
              LEFT JOIN xmltv_epg xe ON xe.xmltv_channel_id = xc.id
             WHERE cm.channel_id = ${channel}
             GROUP BY cm.source, cm.ext_id, cm.merge, cm.channel_name, xc.id, xc.configured
            UNION ALL
            SELECT 'vdr_epg', NULL, NULL, NULL, NULL, NULL, NULL, count(*),
                   @T(min(start_time)), @T(max(stop_time))
              FROM vdr_epg
             WHERE channel_id = ${channel}
            UNION ALL
            SELECT 'epg_merge', NULL, NULL, NULL, NULL, NULL, NULL, count(*),
                   @T(min(start_time)), @T(max(stop_time))
              FROM epg_merge
             WHERE channel_id = ${channel}
            UNION ALL
            SELECT 'epg_merge_pending', NULL, NULL, NULL, NULL, NULL, NULL, count(*), NULL, NULL
              FROM epg_merge_pending
             WHERE channel_id = ${channel}
            """),

    MERGE_ORIGIN("merge_origin", EnumSet.of(Param.CHANNEL), EnumSet.noneOf(Param.class), """
            SELECT m.channel_id,
                   m.vdr_event_id IS NOT NULL   AS from_vdr,
                   m.xmltv_event_id IS NOT NULL AS from_xmltv,
                   m.eplist_id IS NOT NULL      AS eplist,
                   m.enhanced,
                   count(*)                     AS row_count,
                   @T(min(m.start_time))        AS first_start,
                   @T(max(m.stop_time))         AS last_stop
              FROM epg_merge m
             WHERE ${channel}::text IS NULL OR m.channel_id = ${channel}
             GROUP BY 1, 2, 3, 4, 5
             ORDER BY 1, 2 DESC, 3 DESC, 4 DESC, 5 DESC
            """),

    TITLE_AIRINGS("title_airings", EnumSet.of(Param.TITLE, Param.CHANNEL), EnumSet.of(Param.TITLE), """
            SELECT m.channel_id,
                   @T(m.start_time)                AS start,
                   (m.stop_time - m.start_time) / 60 AS minutes,
                   m.vdr_event_id, m.xmltv_event_id, xc.source AS xmltv_source,
                   m.enhanced, m.status, m.season, m.episode, m.eplist_id,
                   ve.title       AS vdr_title,
                   xe.title       AS xmltv_title,
                   m.title        AS merge_title,
                   ve.short_text  AS vdr_short_text,
                   xe.short_text  AS xmltv_short_text,
                   m.short_text   AS merge_short_text,
                   length(ve.description) AS vdr_description_len,
                   length(m.description)  AS merge_description_len
              FROM epg_merge m
              LEFT JOIN LATERAL (SELECT v.title, v.short_text, v.description
                                   FROM vdr_epg v
                                  WHERE v.channel_id = m.channel_id
                                    AND v.event_id = m.vdr_event_id
                                  ORDER BY abs(v.start_time - m.start_time), v.table_id
                                  LIMIT 1) ve ON true
              LEFT JOIN xmltv_epg xe ON xe.id = m.xmltv_event_id
              LEFT JOIN xmltv_channel xc ON xc.id = xe.xmltv_channel_id
             WHERE (m.title ILIKE '%' || ${title} || '%'
                    OR ve.title ILIKE '%' || ${title} || '%'
                    OR xe.title ILIKE '%' || ${title} || '%')
               AND (${channel}::text IS NULL OR m.channel_id = ${channel})
             ORDER BY m.channel_id, m.start_time
            """),

    TITLE_MATCHING("title_matching", EnumSet.of(Param.CHANNEL, Param.TITLE), EnumSet.of(Param.CHANNEL, Param.TITLE), """
            WITH v AS (
                SELECT DISTINCT ON (start_time) channel_id, event_id, start_time, stop_time, title, short_text
                  FROM vdr_epg
                 WHERE channel_id = ${channel}
                   AND title ILIKE '%' || ${title} || '%'
                 ORDER BY start_time, table_id
            )
            SELECT @T(v.start_time)                      AS vdr_start,
                   (v.stop_time - v.start_time) / 60     AS vdr_minutes,
                   v.event_id                            AS vdr_event_id,
                   v.title                               AS vdr_title,
                   v.short_text                          AS vdr_short_text,
                   m.xmltv_event_id                      AS merged_xmltv_id,
                   m.enhanced,
                   x.source                              AS xmltv_source,
                   x.merge,
                   x.id                                  AS xmltv_id,
                   @T(x.start_time)                      AS xmltv_start,
                   (x.stop_time - x.start_time) / 60     AS xmltv_minutes,
                   x.start_time - v.start_time           AS start_diff_s,
                   x.stop_time - v.stop_time             AS stop_diff_s,
                   round(public.similarity(x.title, v.title)::numeric, 2) AS title_sim,
                   x.title                               AS xmltv_title,
                   -- Zeitfenster von merge(): Start +-899 s, Ende < 900 s (oder ohne Ende)
                   abs(x.start_time - v.start_time) <= 899
                       AND (x.stop_time IS NULL OR abs(x.stop_time - v.stop_time) < 900) AS ok_window,
                   -- im Zeitfenster: Titel-Ähnlichkeit > 0.8
                   public.similarity(x.title, v.title) > 0.8 AS ok_title,
                   -- oder Start und Ende höchstens 180 s verschieden
                   abs(x.start_time - v.start_time) <= 180
                       AND x.stop_time IS NOT NULL AND abs(x.stop_time - v.stop_time) <= 180 AS ok_time
              FROM v
              LEFT JOIN epg_merge m ON m.channel_id = v.channel_id AND m.start_time = v.start_time
              LEFT JOIN LATERAL (
                    SELECT xc.source, cm.merge, xe.id, xe.start_time, xe.stop_time, xe.title
                      FROM channel_mapping cm
                      JOIN xmltv_channel xc ON xc.ext_id = cm.ext_id AND xc.source = cm.source
                      JOIN xmltv_epg xe ON xe.xmltv_channel_id = xc.id
                     WHERE cm.channel_id = v.channel_id
                       AND cm.merge >= 1
                       AND xe.start_time BETWEEN v.start_time - 3600 AND v.start_time + 3600
                     ORDER BY cm.merge, abs(xe.start_time - v.start_time)
                     LIMIT 6) x ON true
             ORDER BY v.start_time, x.merge, abs(x.start_time - v.start_time)
            """),

    XMLTV_ONLY("xmltv_only", EnumSet.of(Param.CHANNEL), EnumSet.noneOf(Param.class), """
            WITH vdr_range AS (
                SELECT channel_id, max(stop_time) AS vdr_until
                  FROM vdr_epg
                 WHERE ${channel}::text IS NULL OR channel_id = ${channel}
                 GROUP BY channel_id
            )
            SELECT m.channel_id,
                   @T(m.start_time)                        AS xmltv_start,
                   (m.stop_time - m.start_time) / 60       AS minutes,
                   m.xmltv_event_id,
                   m.title                                 AS xmltv_title,
                   @T(v.start_time)                        AS vdr_start,
                   v.event_id                              AS vdr_event_id,
                   v.title                                 AS vdr_title,
                   v.start_time - m.start_time             AS start_diff_s,
                   v.stop_time - m.stop_time               AS stop_diff_s,
                   round(public.similarity(m.title, v.title)::numeric, 2) AS title_sim,
                   EXISTS (SELECT 1 FROM epg_merge m2
                            WHERE m2.channel_id = m.channel_id
                              AND m2.vdr_event_id = v.event_id) AS vdr_event_merged_elsewhere,
                   @T(r.vdr_until)                         AS vdr_data_until
              FROM epg_merge m
              JOIN vdr_range r ON r.channel_id = m.channel_id
              LEFT JOIN vdr_epg v
                     ON v.channel_id = m.channel_id
                    AND v.start_time < m.stop_time
                    AND v.stop_time > m.start_time
             WHERE m.vdr_event_id IS NULL
               AND m.xmltv_event_id IS NOT NULL
               AND m.stop_time <= r.vdr_until
               AND m.stop_time > extract(epoch FROM now())
             ORDER BY m.channel_id, m.start_time, v.start_time
            """),

    TIME_WINDOW("time_window", EnumSet.of(Param.CHANNEL, Param.FROM, Param.HOURS),
            EnumSet.of(Param.CHANNEL, Param.FROM, Param.HOURS), """
            SELECT u.src, u.merge, u.id, @T(u.s) AS start, @T(u.e) AS stop, (u.e - u.s) / 60 AS minutes,
                   u.title, u.short_text, u.info
              FROM (SELECT 'vdr_epg' AS src, NULL::integer AS merge, v.event_id::bigint AS id,
                           v.start_time AS s, v.stop_time AS e, v.title, v.short_text,
                           'table_id 0x' || to_hex(v.table_id) || ', version ' || v.version AS info
                      FROM vdr_epg v
                     WHERE v.channel_id = ${channel}
                       AND v.stop_time > ${from} AND v.start_time < ${to}
                    UNION ALL
                    SELECT 'xmltv ' || xc.source, cm.merge, xe.id::bigint, xe.start_time, xe.stop_time,
                           xe.title, xe.short_text, NULL
                      FROM channel_mapping cm
                      JOIN xmltv_channel xc ON xc.ext_id = cm.ext_id AND xc.source = cm.source
                      JOIN xmltv_epg xe ON xe.xmltv_channel_id = xc.id
                     WHERE cm.channel_id = ${channel}
                       AND cm.merge >= 1
                       AND coalesce(xe.stop_time, xe.start_time + 1) > ${from} AND xe.start_time < ${to}
                    UNION ALL
                    SELECT 'epg_merge', NULL, NULL, m.start_time, m.stop_time, m.title, m.short_text,
                           'vdr ' || coalesce(m.vdr_event_id::text, '-')
                               || ', xmltv ' || coalesce(m.xmltv_event_id::text, '-')
                               || ', enhanced ' || coalesce(m.enhanced::text, '-')
                               || ', status ' || coalesce(m.status::text, '-')
                      FROM epg_merge m
                     WHERE m.channel_id = ${channel}
                       AND m.stop_time > ${from} AND m.start_time < ${to}) u
             ORDER BY u.s, u.src
            """),

    EPLIST("eplist", EnumSet.of(Param.TITLE), EnumSet.of(Param.TITLE), """
            SELECT e.id, e.title, e.short_text, e.season, e.episode, e.nummer,
                   (SELECT count(*) FROM epg_merge m WHERE m.eplist_id = e.id) AS merged_rows
              FROM eplists e
             WHERE e.title ILIKE '%' || ${title} || '%'
             ORDER BY e.title, e.season, e.episode
            """),

    VDRS("vdrs", EnumSet.noneOf(Param.class), EnumSet.noneOf(Param.class), """
            SELECT v.id, v.name, v.host, v.port, v.tz, v.plugin_version,
                   @T(v.last_seen) AS last_seen, v.mac, v.margin_start, v.margin_stop,
                   @T(v.wol_attempt_at) AS wol_attempt, v.wol_timers, v.wol_error, v.wol_timer_id, v.wol_state, v.switch_timers,
                   (SELECT count(*) FROM vdr_channels c WHERE c.vdr = v.name) AS channels,
                   (SELECT string_agg(s.status || ':' || s.n, ' ' ORDER BY s.status)
                      FROM (SELECT t.status, count(*) AS n FROM timers t
                             WHERE t.vdr_id = v.id GROUP BY t.status) s) AS timers_by_status
              FROM vdrs v
             ORDER BY v.name
            """),

    TIMERS("timers", EnumSet.of(Param.TITLE, Param.CHANNEL), EnumSet.noneOf(Param.class), """
            SELECT t.id, v.name AS vdr, t.timer_id, t.status, t.flags, t.channel_id,
                   @T(t.start_time) AS start, @T(t.stop_time) AS stop, t.filename,
                   t.searchtimer_id, t.event_id, t.version, t.sent_version, t.sent_at, t.times_fixed,
                   t.raw_data, t.sent_data
              FROM timers t
              LEFT JOIN vdrs v ON v.id = t.vdr_id
             WHERE (${title}::text IS NULL OR t.filename ILIKE '%' || ${title} || '%')
               AND (${channel}::text IS NULL OR t.channel_id = ${channel})
             ORDER BY t.start_time, t.id
            """),

    SERVER_STATUS("server_status", EnumSet.noneOf(Param.class), EnumSet.noneOf(Param.class), """
            SELECT 'status' AS area, s.key, s.value
              FROM status s
            UNION ALL
            SELECT 'epg_merge_pending', 'channels', count(*)::text
              FROM epg_merge_pending
            UNION ALL
            SELECT 'flyway', coalesce(f.version, 'R') || ' ' || f.description,
                   f.installed_on::text || CASE WHEN f.success THEN '' ELSE ' FAILED' END
              FROM (SELECT * FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 15) f
            UNION ALL
            SELECT 'database', 'server_version', current_setting('server_version')
            UNION ALL
            SELECT 'database', 'size', pg_size_pretty(pg_database_size(current_database()))
            UNION ALL
            SELECT 'database', 'timezone', current_setting('TimeZone')
            """),

    TABLE_STATS("table_stats", EnumSet.noneOf(Param.class), EnumSet.noneOf(Param.class), """
            SELECT s.relname,
                   pg_size_pretty(pg_total_relation_size(s.relid)) AS size,
                   s.n_live_tup, s.n_dead_tup, s.n_tup_ins, s.n_tup_upd, s.n_tup_hot_upd, s.n_tup_del,
                   round((s.n_tup_ins + s.n_tup_upd + s.n_tup_del)
                         / greatest(extract(epoch FROM now() - coalesce(d.stats_reset, pg_postmaster_start_time()))
                                    / 3600, 0.01)) AS writes_per_hour,
                   date_trunc('second', now() - coalesce(d.stats_reset, pg_postmaster_start_time())) AS since_reset,
                   s.last_autovacuum, s.last_autoanalyze
              FROM pg_stat_user_tables s
              JOIN pg_stat_database d ON d.datname = current_database()
             WHERE s.schemaname = current_schema()
             ORDER BY pg_total_relation_size(s.relid) DESC
            """),

    /**
     * frei eingegebenes SQL, siehe {@link extepg.dao.DiagnosisDao#runCustom}
     */
    CUSTOM("custom", EnumSet.noneOf(Param.class), EnumSet.noneOf(Param.class), "");

    /**
     * Eingaben der Ansicht. {@link #FROM} und {@link #HOURS} ergeben zusammen die Platzhalter {@code from} und
     * {@code to}.
     */
    enum Param {CHANNEL, TITLE, FROM, HOURS}

    /**
     * SQL mit Bind-Variablen, die Werte dazu und dasselbe SQL mit eingesetzten Werten (für den Bericht)
     */
    record Bound(String sql, List<Object> params, String literalSql) {
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{(\\w+)}");
    private static final Pattern TIME = Pattern.compile("@T\\(((?:[^()]|\\([^()]*\\))+)\\)");

    final String key;
    final Set<Param> params;
    final Set<Param> required;
    private final String sql;

    Diagnosis(String key, Set<Param> params, Set<Param> required, String sql) {
        this.key = key;
        this.params = params;
        this.required = required;
        this.sql = sql;
    }

    /**
     * Setzt die Werte ein; values enthält je Platzhalter einen String, Long oder {@code null}
     */
    Bound bind(Map<String, Object> values) {
        String expanded = TIME.matcher(sql).replaceAll(
                m -> Matcher.quoteReplacement("to_char(to_timestamp(" + m.group(1)
                        + ") AT TIME ZONE ${tz}, 'DD.MM.YY HH24:MI')"));

        List<Object> params = new ArrayList<>();
        StringBuilder jdbc = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        Matcher m = PLACEHOLDER.matcher(expanded);
        int last = 0;
        while (m.find()) {
            String name = m.group(1);
            if (!values.containsKey(name)) {
                throw new IllegalArgumentException("No value for placeholder " + name + " in " + key);
            }
            Object value = values.get(name);
            jdbc.append(expanded, last, m.start()).append('?');
            literal.append(expanded, last, m.start()).append(literal(value));
            params.add(value);
            last = m.end();
        }
        jdbc.append(expanded.substring(last));
        literal.append(expanded.substring(last));
        return new Bound(jdbc.toString(), params, literal.toString());
    }

    private static String literal(Object value) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof Long) {
            return value.toString();
        }
        return "'" + value.toString().replace("'", "''") + "'";
    }
}
