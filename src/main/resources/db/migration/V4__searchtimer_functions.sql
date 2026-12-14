CREATE OR REPLACE FUNCTION is_nonempty_array(x jsonb) RETURNS boolean AS $$
    SELECT CASE WHEN jsonb_typeof(x) = 'array' THEN jsonb_array_length(x) > 0 ELSE false END;
$$ LANGUAGE sql IMMUTABLE;

CREATE OR REPLACE FUNCTION epg_search_comparator(type integer, exclude boolean, match_case boolean) RETURNS text AS $$
BEGIN
    CASE type
        WHEN 1 THEN
            RETURN CASE WHEN exclude THEN '<>' ELSE '=' END;
        WHEN 2 THEN
            RETURN CASE WHEN exclude THEN 'NOT LIKE' ELSE 'LIKE' END;
        WHEN 3 THEN
            IF match_case THEN
                RETURN CASE WHEN exclude THEN '!~' ELSE '~' END;
            END IF;
            RETURN CASE WHEN exclude THEN '!~*' ELSE '~*' END;
        ELSE
            RETURN '';
    END CASE;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_part(field text, str text, str_type integer, match_case boolean, exclude boolean) RETURNS text AS $$
BEGIN
    IF coalesce(str, '') = '' THEN
        RETURN '';
    END IF;

    IF str_type = 2 THEN
        str := '%' || replace(replace(replace(str, '\', '\\'), '%', '\%'), '_', '\_') || '%';
    END IF;

    IF coalesce(match_case, false) OR str_type = 3 THEN
        RETURN format(' AND coalesce(%s, '''') %s %L' || chr(10),
                      field,
                      epg_search_comparator(str_type, exclude, coalesce(match_case, false)),
                      str);
    END IF;

    RETURN format(' AND coalesce(upper(%s), '''') %s upper(%L)' || chr(10),
                  field,
                  epg_search_comparator(str_type, exclude, false),
                  str);
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_condition(field text, str text, str_exclude text, str_type integer, str_exclude_type integer, str_case boolean, str_exclude_case boolean) RETURNS text AS $$
BEGIN
    RETURN epg_text_search_part(field, str, str_type, str_case, false)
        || epg_text_search_part(field, str_exclude, str_exclude_type, str_exclude_case, true);
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_season(season_text text, episode_text text) RETURNS text AS $$
DECLARE
    result text := '';

    season_from text;
    season_to text;
    episode_from text;
    episode_to text;
BEGIN
    SELECT trim(SPLIT_PART(season_text, '-',1)),
           trim(SPLIT_PART(season_text, '-',2)),
           trim(SPLIT_PART(episode_text, '-',1)),
           trim(SPLIT_PART(episode_text, '-',2))
    INTO season_from, season_to, episode_from, episode_to;

    IF length(season_from) > 0 AND length(season_to) = 0 AND strpos(season_text, '-') = 0 THEN
        result := result || format(' AND season = %s', season_from::integer) || chr(10);
    END IF;

    IF length(season_from) > 0 AND length(season_to) = 0 AND strpos(season_text, '-') > 0 THEN
        result := result || format(' AND season >= %s', season_from::integer) || chr(10);
    END IF;

    IF length(season_from) = 0 AND length(season_to) > 0 AND strpos(season_text, '-') > 0 THEN
        result := result || format(' AND season <= %s', season_to::integer) || chr(10);
    END IF;

    IF length(season_from) > 0 AND length(season_to) > 0 AND strpos(season_text, '-') > 0 THEN
        result := result || format(' AND season >= %s', season_from::integer)
                         || format(' AND season <= %s', season_to::integer) || chr(10);
    END IF;

    IF length(episode_from) > 0 AND length(episode_to) = 0 AND strpos(episode_text, '-') = 0 THEN
        result := result || format(' AND episode = %s', episode_from::integer) || chr(10);
    END IF;

    IF length(episode_from) > 0 AND length(episode_to) = 0 AND strpos(episode_text, '-') > 0 THEN
        result := result || format(' AND episode >= %s', episode_from::integer) || chr(10);
    END IF;

    IF length(episode_from) = 0 AND length(episode_to) > 0 AND strpos(episode_text, '-') > 0 THEN
        result := result || format(' AND episode <= %s', episode_to::integer) || chr(10);
    END IF;

    IF length(episode_from) > 0 AND length(episode_to) > 0 AND strpos(episode_text, '-') > 0 THEN
        result := result || format(' AND episode >= %s', episode_from::integer)
                      || format(' AND episode <= %s', episode_to::integer) || chr(10);
    END IF;

    return result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_day_time(day jsonb, time_from_from time, time_from_to time, time_to_from time, time_to_to time, vdrtz text) RETURNS text AS $$
DECLARE
    result text := '';
BEGIN
    IF is_nonempty_array(day) THEN
        result := result || format(' AND %L::jsonb ? to_char(to_timestamp(start_time) at time zone %L, ''dy'')', day, vdrtz) || chr(10);
    END IF;

    -- start
    IF time_from_from IS NOT NULL OR time_from_to IS NOT NULL THEN
        result := result || 'AND (';

        IF time_from_from IS NOT NULL THEN
            result := result || format('(to_timestamp(start_time) at time zone %L)::time >= %L::time', vdrtz, time_from_from);

            IF time_from_to IS NOT NULL THEN
                IF time_from_from <= time_from_to THEN
                    result := result || ' AND ';
                ELSE
                    result := result || ' OR ';
                END IF;
            END IF;
        END IF;

        IF time_from_to IS NOT NULL THEN
            result := result || format('(to_timestamp(start_time) at time zone %L)::time <= %L::time', vdrtz, time_from_to);
        END IF;

        result := result || ')' || chr(10);
    END IF;

    -- stop
    IF time_to_from IS NOT NULL OR time_to_to IS NOT NULL THEN
        result := result || 'AND (';

        IF time_to_from IS NOT NULL THEN
            result := result || format('(to_timestamp(stop_time) at time zone %L)::time >= %L::time', vdrtz, time_to_from);

            IF time_to_to IS NOT NULL THEN
                IF time_to_from <= time_to_to THEN
                    result := result || ' AND ';
                ELSE
                    result := result || ' OR ';
                END IF;
            END IF;
        END IF;

        IF time_to_to IS NOT NULL THEN
            result := result || format('(to_timestamp(stop_time) at time zone %L)::time <= %L::time', vdrtz, time_to_to);
        END IF;

        result := result || ')' || chr(10);
    END IF;

    return result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_channel(channel jsonb, channel_exclude jsonb) RETURNS text AS $$
DECLARE
    result text := '';
BEGIN
    IF is_nonempty_array(channel) THEN
        result := result || format(' AND %L::jsonb ? channel_id', channel) || chr(10);
    END IF;

    IF is_nonempty_array(channel_exclude) THEN
        result := result || format(' AND NOT %L::jsonb ? channel_id', channel_exclude) || chr(10);
    END IF;

    return result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_channel_group(channel_group jsonb, channel_group_exclude jsonb) RETURNS text AS $$
DECLARE
    result text := '';
BEGIN
    IF is_nonempty_array(channel_group) THEN
        result := result || format(' AND %L::jsonb ? channel_group', channel_group) || chr(10);
    END IF;

    IF is_nonempty_array(channel_group_exclude) THEN
        result := result || format(' AND (channel_group IS NULL OR NOT %L::jsonb ? channel_group)', channel_group_exclude) || chr(10);
    END IF;

    return result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_text_search_category(cat jsonb, cat_exclude jsonb, cat_all bool, cat_exclude_all bool) RETURNS text AS $$
DECLARE
    result text := '';
BEGIN
    IF is_nonempty_array(cat) THEN
        IF cat_all THEN
            result := result || format(' AND cardinality(category) > 0 AND %L::jsonb ?& category::text[]', cat) || chr(10);
        ELSE
            result := result || format(' AND %L::jsonb ?| category::text[]', cat) || chr(10);
        END IF;
    END IF;

    IF is_nonempty_array(cat_exclude) THEN
        IF cat_exclude_all THEN
            result := result || format(' AND (coalesce(cardinality(category), 0) = 0 OR NOT %L::jsonb ?& category::text[])', cat_exclude) || chr(10);
        ELSE
            result := result || format(' AND (category IS NULL OR NOT %L::jsonb ?| category::text[])', cat_exclude) || chr(10);
        END IF;
    END IF;

    return result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_search_compile(search record) RETURNS text AS $$
DECLARE
    result text := null;
    vdrtz text;
BEGIN
    -- get vdr time zone
    SELECT tz INTO vdrtz FROM vdrs where id = search.vdr_id;

    -- title
    result := 'SELECT * FROM epg_merge WHERE stop_time > extract(epoch from now())' || chr(10);
    result := result || epg_text_search_condition('title', search.title, search.title_exclude, search.title_type, search.title_exclude_type, search.title_case, search.title_exclude_case);

    -- short_text
    result := result || epg_text_search_condition('short_text', search.shorttext, search.shorttext_exclude, search.shorttext_type, search.shorttext_exclude_type, search.shorttext_case, search.shorttext_exclude_case);

    -- description
    result := result || epg_text_search_condition('description', search.description, search.description_exclude, search.description_type, search.description_exclude_type, search.description_case, search.description_exclude_case);

    -- season/episode
    result := result || epg_text_search_season(search.search_season, search.search_episode);

    -- keine Serie: weder Staffel noch Folge
    IF coalesce(search.no_series, false) THEN
        result := result || ' AND season IS NULL AND episode IS NULL' || chr(10);
    END IF;

    -- FSK ab: nur Sendungen mit mindestens dieser Altersfreigabe (ohne Freigabe: kein Treffer)
    IF search.fsk IS NOT NULL AND search.fsk > 0 THEN
        result := result || format(' AND parental_rating >= %s', search.fsk::integer) || chr(10);
    END IF;

    -- date/time
    result := result || epg_text_search_day_time(search.search_days, search.search_time_from_from, search.search_time_from_to, search.search_time_to_from, search.search_time_to_to, vdrtz);

    -- channel
    result := result || epg_text_search_channel(search.channel_id, search.channel_exclude);

    -- channel group
    result := result || epg_text_search_channel_group(search.channel_group, search.channel_group_exclude);

    -- category
    result := result || epg_text_search_category(search.search_category, search.search_category_exclude, search.search_category_all, search.search_category_exclude_all);

    -- only VDR EPG
    IF search.only_vdr IS NOT NULL AND search.only_vdr THEN
        result := result || ' AND vdr_event_id IS NOT NULL' || chr(10);
    END IF;

    return result;
END;
$$ LANGUAGE plpgsql;


CREATE OR REPLACE FUNCTION search_condition_compiler() RETURNS trigger AS $$
BEGIN
    NEW.compiled := epg_search_compile(NEW);

    IF (TG_OP = 'INSERT' OR NEW.compiled IS DISTINCT FROM OLD.compiled)
       AND current_setting('extepg.dry_run', true) IS DISTINCT FROM 'on' THEN
        NEW.hits := searchtimer_hits(NEW.compiled);
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE TRIGGER search_condition_compiler
    BEFORE INSERT OR UPDATE ON searchtimer
    FOR EACH ROW
EXECUTE FUNCTION search_condition_compiler();

CREATE OR REPLACE FUNCTION searchtimer_hits(compiled text) RETURNS bigint AS $$
BEGIN
    IF compiled IS NULL THEN
        RETURN 0;
    END IF;

    RETURN (SELECT count(*) FROM guard_dynamic_select_epg_merge(compiled));
EXCEPTION WHEN others THEN
    RAISE WARNING 'searchtimer_hits: %', SQLERRM;
    RETURN -1;
END;
$$ LANGUAGE plpgsql;

-- Timer eines Such-Timers, die nicht mehr zu ihm passen (z.B. nach einer Änderung der Suchkriterien):
-- - der Such-Timer gehört inzwischen zu einem anderen VDR, oder
-- - die Sendung des Timers (timer_epg_merge) ist kein Treffer der Suche mehr.
-- Nur künftige Einzeltimer, die nicht gerade gelöscht werden. Timer ohne gefundene Sendung lassen sich nicht prüfen
-- und zählen nicht. Die Suche jedes Such-Timers läuft dafür einmal, ein ungültiger Suchausdruck wird übersprungen.
CREATE OR REPLACE FUNCTION get_searchtimer_mismatch_timers() RETURNS integer[] AS $$
DECLARE
    s       record;
    hits    text[];
    ids     integer[];
    result  integer[] := '{}';
BEGIN
    FOR s IN SELECT st.id, st.vdr_id, st.compiled
               FROM searchtimer st
              WHERE EXISTS (SELECT 1 FROM timers t
                             WHERE t.searchtimer_id = st.id
                               AND t.status <> 'D'
                               AND coalesce(t.weekdays, 0) = 0
                               AND t.stop_time >= extract(epoch from now()))
    LOOP
        BEGIN
            hits := '{}';
            IF s.compiled IS NOT NULL THEN
                SELECT coalesce(array_agg(r.channel_id || '|' || r.start_time), '{}') INTO hits
                  FROM guard_dynamic_select_epg_merge(s.compiled) r;
            END IF;

            SELECT array_agg(t.id) INTO ids
              FROM timers t
              LEFT JOIN LATERAL (SELECT e.channel_id, e.start_time
                                   FROM timer_epg_merge(t.channel_id, t.event_id, t.start_time, t.stop_time) e) em ON true
             WHERE t.searchtimer_id = s.id
               AND t.status <> 'D'
               AND coalesce(t.weekdays, 0) = 0
               AND t.stop_time >= extract(epoch from now())
               AND (t.vdr_id IS DISTINCT FROM s.vdr_id
                    OR (em.channel_id IS NOT NULL AND NOT (em.channel_id || '|' || em.start_time) = ANY (hits)));

            result := result || coalesce(ids, '{}');
        EXCEPTION WHEN others THEN
            RAISE WARNING 'get_searchtimer_mismatch_timers: search timer %: %', s.id, SQLERRM;
        END;
    END LOOP;

    RETURN result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION get_searchtimer() RETURNS text AS $$
DECLARE
    result text;
BEGIN
    select json_agg(t) from (
            select id,
                   name,

                   channel_id,
                   channel_exclude,
                   channel_group,
                   channel_group_exclude,

                   title,
                   title_type,
                   title_case,
                   title_exclude,
                   title_exclude_type,
                   title_exclude_case,

                   shorttext,
                   shorttext_type,
                   shorttext_case,
                   shorttext_exclude,
                   shorttext_exclude_type,
                   shorttext_exclude_case,

                   description,
                   description_type,         -- exact, contains, regex
                   description_case,
                   description_exclude,
                   description_exclude_type, -- exact, contains, regex
                   description_exclude_case,

                   search_season,
                   search_episode,
                   fsk,

                   search_days,
                   search_time_from_from,
                   search_time_from_to,
                   search_time_to_from,
                   search_time_to_to,

                   check_dups_title,
                   check_dups_short_text,
                   check_dups_season,
                   check_dups_episode,

                   search_category,
                   search_category_exclude,
                   search_category_all,
                   search_category_exclude_all,

                   enabled,
                   active,
                   vps,
                   only_vdr,
                   no_series,
                   priority,
                   lifetime,

                   vdr_id,
                   (select name from vdrs where id = vdr_id) vdr_name,
                   coalesce(hits, 0) hits
            from searchtimer
        ) t
    into result;

    return result;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE procedure update_searchtimer(timer text) AS $$
DECLARE
    newValues record;

BEGIN
    SELECT id, name, vdr_id, vdr_name, channel_id, channel_exclude, channel_group, channel_group_exclude,
            title, title_type, title_case, title_exclude,  title_exclude_type, title_exclude_case,
            shorttext, shorttext_type, shorttext_case, shorttext_exclude, shorttext_exclude_type, shorttext_exclude_case,
            description, description_type, description_case, description_exclude, description_exclude_type, description_exclude_case,
            search_season, search_episode, fsk, search_days, search_time_from_from, search_time_from_to, search_time_to_from, search_time_to_to,
            check_dups_title, check_dups_short_text, check_dups_season, check_dups_episode,
            enabled, active, vps, only_vdr, no_series, priority, lifetime, search_category, search_category_exclude, search_category_all, search_category_exclude_all
    INTO newvalues
    FROM json_table(timer, '$[*]'
        COLUMNS (
            id                          INT     PATH '$.id',
            name                        TEXT    PATH '$.name',
            vdr_id                      INT     PATH '$.vdr_id',
            vdr_name                    TEXT    PATH '$.vdr_name',
            channel_id                  JSONB   PATH '$.channel_id',
            channel_exclude             JSONB   PATH '$.channel_exclude',
            channel_group               JSONB   PATH '$.channel_group',
            channel_group_exclude       JSONB   PATH '$.channel_group_exclude',
            title                       TEXT    PATH '$.title',
            title_type                  INT     PATH '$.title_type',
            title_case                  BOOL    PATH '$.title_case',
            title_exclude               TEXT    PATH '$.title_exclude',
            title_exclude_type          INT     PATH '$.title_exclude_type',
            title_exclude_case          BOOL    PATH '$.title_exclude_case',
            shorttext                   TEXT    PATH '$.shorttext',
            shorttext_type              INT     PATH '$.shorttext_type',
            shorttext_case              BOOL    PATH '$.shorttext_case',
            shorttext_exclude           TEXT    PATH '$.shorttext_exclude',
            shorttext_exclude_type      INT     PATH '$.shorttext_exclude_type',
            shorttext_exclude_case      BOOL    PATH '$.shorttext_exclude_case',
            description                 TEXT    PATH '$.description',
            description_type            INT     PATH '$.description_type',
            description_case            BOOL    PATH '$.description_case',
            description_exclude         TEXT    PATH '$.description_exclude',
            description_exclude_type    INT     PATH '$.description_exclude_type',
            description_exclude_case    BOOL    PATH '$.description_exclude_case',
            search_season               TEXT    PATH '$.search_season',
            search_episode              TEXT    PATH '$.search_episode',
            fsk                         INT     PATH '$.fsk',
            search_days                 JSONB   PATH '$.search_days',
            search_time_from_from       TIME    PATH '$.search_time_from_from',
            search_time_from_to         TIME    PATH '$.search_time_from_to',
            search_time_to_from         TIME    PATH '$.search_time_to_from',
            search_time_to_to           TIME    PATH '$.search_time_to_to',
            check_dups_title            BOOL    PATH '$.check_dups_title',
            check_dups_short_text       BOOL    PATH '$.check_dups_short_text',
            check_dups_season           BOOL    PATH '$.check_dups_season',
            check_dups_episode          BOOL    PATH '$.check_dups_episode',
            enabled                     BOOL    PATH '$.enabled',
            active                      BOOL    PATH '$.active',
            vps                         BOOL    PATH '$.vps',
            only_vdr                    BOOL    PATH '$.only_vdr',
            no_series                   BOOL    PATH '$.no_series',
            priority                    INT     PATH '$.priority',
            lifetime                    INT     PATH '$.lifetime',
            search_category             JSONB   PATH '$.search_category',
            search_category_exclude     JSONB   PATH '$.search_category_exclude',
            search_category_all         BOOL    PATH '$.search_category_all',
            search_category_exclude_ALL BOOL    PATH '$.search_category_exclude_all'
        )
    );

    IF newValues.id > 0 THEN
        UPDATE searchtimer
        SET name = newValues.name,
            vdr_id = coalesce((select id from vdrs where name = newValues.vdr_name), newValues.vdr_id),
            channel_id = newValues.channel_id,
            channel_exclude = newValues.channel_exclude,
            channel_group = newValues.channel_group,
            channel_group_exclude = newValues.channel_group_exclude,
            title = newValues.title,
            title_type = newValues.title_type,
            title_case = newValues.title_case,
            title_exclude = newValues.title_exclude,
            title_exclude_type = newValues.title_exclude_type,
            title_exclude_case = newValues.title_exclude_case,
            shorttext = newValues.shorttext,
            shorttext_type = newValues.shorttext_type,
            shorttext_case = newValues.shorttext_case,
            shorttext_exclude = newValues.shorttext_exclude,
            shorttext_exclude_type = newValues.shorttext_exclude_type,
            shorttext_exclude_case = newValues.shorttext_exclude_case,
            description = newValues.description,
            description_type = newValues.description_type,
            description_case = newValues.description_case,
            description_exclude = newValues.description_exclude,
            description_exclude_type = newValues.description_exclude_type,
            description_exclude_case = newValues.description_exclude_case,
            search_season = newValues.search_season,
            search_episode = newValues.search_episode,
            fsk = newValues.fsk,
            search_days = newValues.search_days,
            search_time_from_from = newValues.search_time_from_from,
            search_time_from_to = newValues.search_time_from_to,
            search_time_to_from = newValues.search_time_to_from,
            search_time_to_to = newValues.search_time_to_to,
            check_dups_title = newValues.check_dups_title,
            check_dups_short_text = newValues.check_dups_short_text,
            check_dups_season = newValues.check_dups_season,
            check_dups_episode = newValues.check_dups_episode,
            enabled = coalesce(newValues.enabled, enabled),
            active = newValues.active,
            vps = newValues.vps,
            only_vdr = newValues.only_vdr,
            no_series = coalesce(newValues.no_series, false),
            priority = newValues.priority,
            lifetime = newValues.lifetime,
            search_category = newValues.search_category,
            search_category_exclude = newValues.search_category_exclude,
            search_category_all = newValues.search_category_all,
            search_category_exclude_all = newValues.search_category_exclude_all
        WHERE id = newValues.id;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'update_searchtimer: unknown searchtimer %', newValues.id;
        END IF;
    ELSE
        INSERT INTO searchtimer (name, channel_id, channel_exclude, channel_group, channel_group_exclude,
                                        title, title_type, title_case,
                                        title_exclude, title_exclude_type, title_exclude_case,
                                        shorttext, shorttext_type, shorttext_case,
                                        shorttext_exclude, shorttext_exclude_type, shorttext_exclude_case,
                                        description, description_type, description_case,
                                        description_exclude, description_exclude_type, description_exclude_case,
                                        search_season, search_episode, fsk, search_days,
                                        search_time_from_from, search_time_from_to, search_time_to_from, search_time_to_to,
                                        check_dups_title, check_dups_short_text, check_dups_season, check_dups_episode,
                                        enabled, active, vps, only_vdr, no_series, priority, lifetime,
                                        vdr_id, search_category, search_category_exclude,
                                        search_category_all, search_category_exclude_all
                                        )
        VALUES (newValues.name, newValues.channel_id, newValues.channel_exclude, newValues.channel_group, newValues.channel_group_exclude,
                newValues.title,newValues.title_type, newValues.title_case,
                newValues.title_exclude, newValues.title_exclude_type, newValues.title_exclude_case,
                newValues.shorttext, newValues.shorttext_type, newValues.shorttext_case,
                newValues.shorttext_exclude, newValues.shorttext_exclude_type, newValues.shorttext_exclude_case,
                newValues.description, newValues.description_type, newValues.description_case,
                newValues.description_exclude, newValues.description_exclude_type, newValues.description_exclude_case,
                newValues.search_season, newValues.search_episode, newValues.fsk, newValues.search_days,
                newValues.search_time_from_from, newValues.search_time_from_to,
                newValues.search_time_to_from, newValues.search_time_to_to,
                newValues.check_dups_title,newValues.check_dups_short_text,newValues.check_dups_season, newValues.check_dups_episode,
                coalesce(newValues.enabled, true), newValues.active, newValues.vps, newValues.only_vdr,
                coalesce(newValues.no_series, false), newValues.priority, newValues.lifetime,
                (select id from vdrs where name = newValues.vdr_name),
                newValues.search_category, newValues.search_category_exclude,
                newValues.search_category_all, newValues.search_category_exclude_all
               );
    END IF;
END;
$$ LANGUAGE plpgsql;

-- Wert für die Duplikatprüfung: leerer Text gilt als fehlend
CREATE OR REPLACE FUNCTION dup_text(t text) RETURNS text AS $$
    SELECT nullif(btrim(t), '');
$$ LANGUAGE sql IMMUTABLE;

-- Duplikatprüfung: die angekreuzten Felder müssen übereinstimmen. Ein fehlendes Feld (z.B. kein Kurztext, keine
-- Staffel) stimmt nur mit einem ebenfalls fehlenden Feld überein. Mindestens eines der angekreuzten Felder muss
-- einen Wert haben, sonst wäre jede Sendung ohne diese Angaben ein Duplikat jeder anderen.
CREATE OR REPLACE FUNCTION is_timer_duplicate(ti text, sh text, se integer, ep integer,
                                              chk_ti boolean, chk_sh boolean, chk_se boolean, chk_ep boolean) RETURNS boolean AS $$
BEGIN
    chk_ti := coalesce(chk_ti, false);
    chk_sh := coalesce(chk_sh, false);
    chk_se := coalesce(chk_se, false);
    chk_ep := coalesce(chk_ep, false);

    ti := dup_text(ti);
    sh := dup_text(sh);

    RAISE DEBUG 'title %, short_text %, season %, episode %', ti, sh, se, ep;

    IF NOT ((chk_ti AND ti IS NOT NULL) OR (chk_sh AND sh IS NOT NULL)
            OR (chk_se AND se IS NOT NULL) OR (chk_ep AND ep IS NOT NULL)) THEN
        RETURN false;
    END IF;

    RETURN EXISTS (SELECT 1 FROM timer_duplicate_done
                    WHERE (NOT chk_ti OR dup_text(title) IS NOT DISTINCT FROM ti)
                      AND (NOT chk_sh OR dup_text(short_text) IS NOT DISTINCT FROM sh)
                      AND (NOT chk_se OR season IS NOT DISTINCT FROM se)
                      AND (NOT chk_ep OR episode IS NOT DISTINCT FROM ep));
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE procedure execute_searchtimer(sid integer) AS $$
DECLARE
    stimer searchtimer%rowtype;
    epg epg_merge%rowtype;
    filename text;
    vdr_epg record;
    xml_epg record;
    tid integer;
    adopted integer;
    count integer;
    hit_count integer := 0;
    tflags integer;
    tt record;
    v_vps bigint;
    vdrname text;
    has_channels boolean;
BEGIN
    SELECT * INTO stimer FROM searchtimer WHERE id = sid;

    SELECT name INTO vdrname FROM vdrs WHERE id = stimer.vdr_id;
    has_channels := EXISTS (SELECT 1 FROM vdr_channels WHERE vdr = vdrname);

    FOR epg IN select * from guard_dynamic_select_epg_merge(stimer.compiled) ORDER BY start_time, channel_id
    LOOP
        hit_count := hit_count + 1;

        IF has_channels AND NOT EXISTS (SELECT 1 FROM vdr_channels vc
                                         WHERE vc.vdr = vdrname AND vc.channel_id = epg.channel_id) THEN
            RAISE DEBUG 'channel % not on vdr %', epg.channel_id, vdrname;
            CONTINUE;
        END IF;

        -- first duplicate check
        IF is_timer_duplicate(epg.title, epg.short_text, epg.season, epg.episode,
                              stimer.check_dups_title, stimer.check_dups_short_text,
                              stimer.check_dups_season, stimer.check_dups_episode)
        THEN
            RAISE DEBUG 'is_timer_duplicate';
            CONTINUE;
        END IF;

        -- Second duplicate check
        SELECT count(*) INTO count
        FROM timer_duplicate_done
        WHERE channel_id = epg.channel_id
          AND vdr_id = stimer.vdr_id
          AND (xmltv_event_id = epg.xmltv_event_id
               OR (vdr_event_id = epg.vdr_event_id AND abs(start_time - epg.start_time) < 43200));

        IF count > 0 THEN
            RAISE DEBUG 'count > 0';
            CONTINUE;
        END IF;

        UPDATE timers et
           SET searchtimer_id = sid,
               times_fixed = true
         WHERE et.id = (SELECT t2.id FROM timers t2
                         WHERE t2.vdr_id = stimer.vdr_id
                           AND t2.channel_id = epg.channel_id
                           AND t2.searchtimer_id IS NULL
                           AND coalesce(t2.weekdays, 0) = 0
                           AND t2.status NOT IN ('D', 'X')
                           AND abs(t2.start_time - epg.start_time) < 43200
                           -- Event-ID passt, oder die Sendung liegt ganz im Timer-Zeitraum (fremde Event-ID,
                           -- z.B. von epgd/epg2vdr)
                           AND (t2.event_id = epg.vdr_event_id OR t2.event_id = epg.xmltv_event_id
                                OR (t2.start_time <= epg.start_time
                                    AND t2.stop_time >= coalesce(epg.stop_time, epg.start_time)))
                         ORDER BY coalesce(t2.event_id = epg.vdr_event_id OR t2.event_id = epg.xmltv_event_id, false) DESC,
                                  abs(t2.start_time - epg.start_time)
                         LIMIT 1)
        RETURNING et.id INTO adopted;

        IF adopted IS NOT NULL THEN
            RAISE DEBUG 'adopted timer % for searchtimer %', adopted, sid;
            INSERT INTO timer_duplicate_done(vdr_id, channel_id, xmltv_event_id, vdr_event_id, searchtimer_id,
                                             start_time, stop_time, title, short_text, season, episode)
            VALUES (stimer.vdr_id, epg.channel_id, epg.xmltv_event_id, epg.vdr_event_id, sid,
                    extract(epoch from date_trunc('minutes', to_timestamp(epg.start_time))),
                    extract(epoch from date_trunc('minutes', to_timestamp(epg.stop_time))),
                    epg.title, epg.short_text, epg.season, epg.episode);
            CONTINUE;
        END IF;

        SELECT id INTO tid from timers et
        WHERE et.channel_id = epg.channel_id
          AND et.vdr_id = stimer.vdr_id
          AND et.start_time <= epg.start_time
          AND et.stop_time >= coalesce(epg.stop_time, epg.start_time)
        LIMIT 1;

        RAISE DEBUG 'TID is %, channel_id %, epg.start_time %', tid, epg.channel_id, epg.start_time;

        IF tid IS NULL THEN
            vdr_epg := NULL;
            xml_epg := NULL;
            v_vps := NULL;
            IF epg.vdr_event_id IS NOT NULL THEN
                SELECT * INTO vdr_epg FROM vdr_epg ve
                WHERE ve.channel_id = epg.channel_id
                  AND ve.event_id = epg.vdr_event_id
                ORDER BY abs(ve.start_time - epg.start_time)
                LIMIT 1;
                v_vps := vdr_epg.vps;
            END IF;

            IF epg.xmltv_event_id IS NOT NULL THEN
                SELECT * INTO xml_epg FROM xmltv_epg WHERE id = epg.xmltv_event_id;
            END IF;

            -- create filename
            filename := create_searchtimer_filename(epg, vdr_epg, xml_epg);

            tflags := case when stimer.active then 1 else 0 end + case when stimer.vps then 4 else 0 end;
            SELECT * INTO tt FROM timer_event_times(stimer.vdr_id, tflags, 0, epg.start_time, epg.stop_time, v_vps);

            BEGIN
                INSERT INTO timers (flags,
                                           vdr_id,
                                           filename,
                                           channel_id,
                                           searchtimer_id,
                                           day,
                                           start,
                                           stop,
                                           start_time,
                                           stop_time,
                                           first_day,
                                           weekdays,
                                           priority,
                                           lifetime,
                                           status,
                                           event_id) values (
                     tflags,
                     stimer.vdr_id,
                     filename,
                     epg.channel_id,
                     sid,
                     tt.day,  -- Tagesbeginn beim VDR, wie ihn der VDR meldet
                     tt.start,
                     tt.stop,
                     tt.start_time,
                     tt.stop_time,
                     null,
                     0,
                     stimer.priority,
                     stimer.lifetime,
                     'A',
                     coalesce(epg.vdr_event_id, epg.xmltv_event_id)
                     );

                -- timer_duplicate_done füllen
                INSERT INTO timer_duplicate_done(vdr_id,
                                                       channel_id,
                                                       xmltv_event_id,
                                                       vdr_event_id,
                                                       searchtimer_id,
                                                       start_time,
                                                       stop_time,
                                                       title,
                                                       short_text,
                                                       season,
                                                       episode
                                                   )
                                        VALUES (stimer.vdr_id,
                                                epg.channel_id,
                                                epg.xmltv_event_id,
                                                epg.vdr_event_id,
                                                sid,
                                                extract(epoch from date_trunc('minutes', to_timestamp(epg.start_time))),
                                                extract(epoch from date_trunc('minutes', to_timestamp(epg.stop_time))),
                                                epg.title,
                                                epg.short_text,
                                                epg.season,
                                                epg.episode);
            EXCEPTION WHEN unique_violation THEN
                -- don't allow multiple timers for the same event
                null;
            END;
        END IF;
    END LOOP;

    UPDATE searchtimer SET hits = hit_count WHERE id = sid AND hits IS DISTINCT FROM hit_count;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE procedure adjust_searchtimer_timers() AS $$
DECLARE
    t record;
    tt record;
BEGIN
    FOR t IN SELECT tm.id, tm.vdr_id, tm.flags, tm.start_time, tm.stop_time, em.start_time ev_start, em.stop_time ev_stop, ve.vps
               FROM timers tm
               JOIN LATERAL (SELECT e.start_time, e.stop_time, e.vdr_event_id
                               FROM epg_merge e
                              WHERE e.channel_id = tm.channel_id
                                AND (e.vdr_event_id = tm.event_id OR e.xmltv_event_id = tm.event_id)
                                AND abs(e.start_time - tm.start_time) < 43200
                              ORDER BY abs(e.start_time - tm.start_time)
                              LIMIT 1) em ON true
               LEFT JOIN LATERAL (SELECT v.vps FROM vdr_epg v
                                   WHERE v.channel_id = tm.channel_id AND v.event_id = em.vdr_event_id
                                   ORDER BY abs(v.start_time - em.start_time)
                                   LIMIT 1) ve ON true
              WHERE tm.searchtimer_id IS NOT NULL
                AND NOT tm.times_fixed
                AND tm.status IN ('A', 'U', 'V')
                AND coalesce(tm.weekdays, 0) = 0
                AND tm.start_time > extract(epoch from now())
    LOOP
        SELECT * INTO tt FROM timer_event_times(t.vdr_id, t.flags, 0, t.ev_start, t.ev_stop, t.vps);

        IF tt.start_time / 60 IS DISTINCT FROM t.start_time / 60 OR tt.stop_time / 60 IS DISTINCT FROM t.stop_time / 60 THEN
            BEGIN
                UPDATE timers
                   SET start_time = tt.start_time,
                       stop_time = tt.stop_time,
                       day = tt.day,
                       start = tt.start,
                       stop = tt.stop,
                       status = CASE WHEN status = 'A' THEN 'A' ELSE 'U' END
                 WHERE id = t.id;
            EXCEPTION WHEN unique_violation THEN
                RAISE DEBUG 'adjust_searchtimer_timers: timer % collides with an existing timer', t.id;
            END;
        END IF;
    END LOOP;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE procedure execute_all_searchtimer() AS $$
DECLARE
    stimer integer;
BEGIN
    BEGIN
        call adjust_searchtimer_timers();
    EXCEPTION WHEN others THEN
        RAISE WARNING 'adjust_searchtimer_timers failed: %', SQLERRM;
    END;

    FOR stimer IN SELECT id FROM searchtimer WHERE enabled LOOP
        BEGIN
            call execute_searchtimer(stimer);
        EXCEPTION WHEN others THEN
            RAISE WARNING 'execute_searchtimer(%) failed: %', stimer, SQLERRM;
        END;
    END LOOP;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION dry_run_searchtimer(timer text) RETURNS jsonb AS $$
DECLARE
    stimer          searchtimer%rowtype;
    tflags          integer;
    result_json     text;
    v_detail        text;
BEGIN
    BEGIN
        PERFORM set_config('extepg.dry_run', 'on', true);
        CALL update_searchtimer(timer);

        SELECT * INTO stimer
        FROM searchtimer
        WHERE name = (jsonb_path_query_first(timer::jsonb, 'lax $.name') #>> '{}');

        IF stimer.compiled IS NULL THEN
            result_json := '[]';
        ELSE
            tflags := case when stimer.active then 1 else 0 end + case when stimer.vps then 4 else 0 end;
            SELECT coalesce(jsonb_agg(to_jsonb(r) || jsonb_build_object(
                       'event_id',         coalesce(r.vdr_event_id, r.xmltv_event_id),
                       'timer_flags',      tflags,
                       'timer_start_time', tt.start_time,
                       'timer_stop_time',  tt.stop_time,
                       'timer_priority',   stimer.priority,
                       'timer_lifetime',   stimer.lifetime)), '[]'::jsonb)::text INTO result_json
            FROM guard_dynamic_select_epg_merge(stimer.compiled) r
            LEFT JOIN LATERAL (SELECT ve.vps FROM vdr_epg ve
                                WHERE ve.channel_id = r.channel_id AND ve.event_id = r.vdr_event_id
                                ORDER BY abs(ve.start_time - r.start_time)
                                LIMIT 1) ve ON true
            CROSS JOIN LATERAL timer_event_times(stimer.vdr_id, tflags, 0, r.start_time, r.stop_time, ve.vps) tt
            WHERE NOT EXISTS (SELECT 1 FROM vdr_channels vc JOIN vdrs v ON v.name = vc.vdr WHERE v.id = stimer.vdr_id)
               OR EXISTS (SELECT 1 FROM vdr_channels vc JOIN vdrs v ON v.name = vc.vdr
                           WHERE v.id = stimer.vdr_id AND vc.channel_id = r.channel_id);
        END IF;

        RAISE EXCEPTION 'extepg_dry_run_rollback' USING DETAIL = result_json;
    EXCEPTION WHEN raise_exception THEN
        GET STACKED DIAGNOSTICS v_detail = PG_EXCEPTION_DETAIL;
        IF SQLERRM <> 'extepg_dry_run_rollback' THEN
            RAISE;
        END IF;
        RETURN (
            SELECT coalesce(jsonb_agg(
                                    (r - 'aux' - 'eplist_id' - 'difference' - 'enhanced' - 'vdr_event_id' - 'other_xmltv_event_id' - 'xmltv_event_id' - 'status')
                                        || jsonb_build_object(
                                            'category', (
                                                SELECT string_agg(c, ', ')
                                                FROM jsonb_array_elements_text(
                                                             CASE WHEN jsonb_typeof(r -> 'category') = 'array' THEN r -> 'category' ELSE '[]'::jsonb END
                                                     ) c
                                            ),
                                            'channel_name', cm.channel_name,
                                            'channel_group', cm.channel_group)
                            ), '[]'::jsonb)
            FROM jsonb_array_elements(v_detail::jsonb) r
                     LEFT JOIN LATERAL (
                SELECT m.channel_name, m.channel_group
                FROM channel_mapping m
                WHERE m.channel_id = r ->> 'channel_id'
                ORDER BY m.merge
                LIMIT 1
                ) cm ON true
        );
    END;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION get_timer_duplicate_done() RETURNS text AS $$
DECLARE
    result text;
BEGIN
    select json_agg(t) from (
                                select tdd.id,
                                       (select name from vdrs where id = tdd.vdr_id) vdr_name,
                                       tdd.channel_id,
                                       (select cm.channel_name from channel_mapping cm
                                        where cm.channel_id = tdd.channel_id
                                          and cm.channel_name is not null
                                        order by cm.merge limit 1) channel_name,
                                       tdd.start_time,
                                       tdd.stop_time,
                                       tdd.title,
                                       tdd.short_text,
                                       tdd.season,
                                       tdd.episode,
                                       tdd.searchtimer_id,
                                       tdd.done
                                from timer_duplicate_done tdd
                                order by tdd.start_time desc nulls last
                            ) t
    into result;

    return result;
END;
$$ LANGUAGE plpgsql;