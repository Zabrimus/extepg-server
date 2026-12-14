CREATE OR REPLACE FUNCTION epg_merge_xmltv_details_by_ids(p_xmltv_event_id integer, p_other_xmltv_event_id integer[])
RETURNS TABLE (
    director        text[],
    writer          text[],
    adapter         text[],
    producer        text[],
    composer        text[],
    editor          text[],
    presenter       text[],
    commentator     text[],
    guest           text[],
    actor           actor_type[],
    country         text,
    created_at      timestamp,
    video           video_type,
    audio           audio_type,
    star_rating     rating_type[],
    review          review_type[]
) AS $$
BEGIN
    RETURN QUERY
    WITH event_ids AS (
        SELECT p_xmltv_event_id AS id
        WHERE p_xmltv_event_id IS NOT NULL
        UNION
        SELECT unnest(p_other_xmltv_event_id) AS id
    ),
    events AS (
        SELECT e.*
        FROM xmltv_epg e
        JOIN event_ids ei ON ei.id = e.id
    )
    SELECT
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.director) AS x) AS director,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.writer) AS x) AS writer,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.adapter) AS x) AS adapter,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.producer) AS x) AS producer,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.composer) AS x) AS composer,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.editor) AS x) AS editor,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.presenter) AS x) AS presenter,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.commentator) AS x) AS commentator,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.guest) AS x) AS guest,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.actor) AS x) AS actor,
        (SELECT string_agg(DISTINCT ev.country, ', ') FROM events ev) AS country,
        (SELECT max(ev.created_at) FROM events ev) AS created_at,
        (SELECT ROW(
            bool_or((ev.video).dolby),
            bool_or((ev.video).f16zu9),
            bool_or((ev.video).hdtv),
            bool_or((ev.video).schwarzweiss),
            bool_or((ev.video).untertitel),
            bool_or((ev.video).wiederholung),
            bool_or((ev.video).film),
            bool_or((ev.video).series_premiere),
            bool_or((ev.video).series_finale),
            bool_or((ev.video).season_premiere),
            bool_or((ev.video).season_finale),
            bool_or((ev.video).live)
        )::video_type FROM events ev) AS video,
        (SELECT ROW(
            bool_or((ev.audio).stereo),
            bool_or((ev.audio).zweikanal),
            bool_or((ev.audio).dolbydigital),
            bool_or((ev.audio).dolbysurround),
            bool_or((ev.audio).audiodescription)
        )::audio_type FROM events ev) AS audio,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.star_rating) AS x) AS star_rating,
        ARRAY(SELECT DISTINCT x FROM events ev, unnest(ev.review) AS x) AS review;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION epg_merge_xmltv_details(p_channel_id text, p_start_time bigint)
RETURNS TABLE (
    director        text[],
    writer          text[],
    adapter         text[],
    producer        text[],
    composer        text[],
    editor          text[],
    presenter       text[],
    commentator     text[],
    guest           text[],
    actor           actor_type[],
    country         text,
    created_at      timestamp,
    video           video_type,
    audio           audio_type,
    star_rating     rating_type[],
    review          review_type[]
) AS $$
    SELECT d.*
      FROM epg_merge m,
           epg_merge_xmltv_details_by_ids(m.xmltv_event_id, m.other_xmltv_event_id) d
     WHERE m.channel_id = p_channel_id
       AND m.start_time = p_start_time;
$$ LANGUAGE sql STABLE;

CREATE OR REPLACE FUNCTION epg_merge_xmltv_descriptions(p_channel_id text, p_start_time bigint)
    RETURNS TABLE (
                      source          text,
                      description     text
                  ) AS $$
BEGIN
    RETURN QUERY
        WITH merge_entry AS (
            SELECT m.channel_id, m.vdr_event_id, m.start_time, m.xmltv_event_id, m.other_xmltv_event_id
            FROM epg_merge m
            WHERE m.channel_id = p_channel_id
              AND m.start_time = p_start_time
        ),
             event_ids AS (
                 SELECT me.xmltv_event_id AS id
                 FROM merge_entry me
                 WHERE me.xmltv_event_id IS NOT NULL
                 UNION
                 SELECT unnest(me.other_xmltv_event_id) AS id
                 FROM merge_entry me
                 WHERE me.other_xmltv_event_id IS NOT NULL
             ),
             xmltv_desc AS (
                 SELECT c.source AS source, e.description AS description, e.start_time AS start_time
                 FROM xmltv_epg e
                          JOIN event_ids ei ON ei.id = e.id
                          LEFT JOIN xmltv_channel c ON c.id = e.xmltv_channel_id
                 WHERE e.description IS NOT NULL
             ),
             vdr_desc AS (
                 SELECT 'VDR'::text AS source, v.description AS description, v.start_time AS start_time
                 FROM merge_entry me
                          JOIN vdr_epg v ON v.channel_id = me.channel_id
                     AND v.event_id = me.vdr_event_id
                     AND v.start_time = me.start_time
                 WHERE v.description IS NOT NULL
             )
        SELECT x.source, x.description
        FROM (
                 SELECT xd.source, xd.description, xd.start_time FROM xmltv_desc xd
                 UNION ALL
                 SELECT vd.source, vd.description, vd.start_time FROM vdr_desc vd
             ) x
        ORDER BY x.start_time;
END;
$$ LANGUAGE plpgsql;
