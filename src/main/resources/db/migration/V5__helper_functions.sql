DO $$ BEGIN
    CREATE TABLE epg_merge_overlaps
    (
        channel_id               text,
        previous_start_time      bigint,
        previous_stop_time       bigint,
        previous_title           text,
        start_time               bigint,
        stop_time                bigint,
        title                    text,
        overlap_seconds          integer,
        previous_start_timestamp timestamp,
        previous_stop_timestamp  timestamp,
        start_timestamp          timestamp,
        stop_timestamp           timestamp
    );
EXCEPTION
    WHEN duplicate_table THEN null;
END $$;

DO $$ BEGIN
    CREATE TABLE epg_merge_gaps
    (
        channel_id              text,
        previous_start_time     bigint,
        previous_stop_time      bigint,
        previous_title          text,
        next_start_time         bigint,
        next_stop_time          bigint,
        next_title              text,
        gap_start_time          bigint,
        gap_stop_time           bigint,
        gap_duration_seconds    integer,
        previous_start_timestamp timestamp,
        previous_stop_timestamp  timestamp,
        next_start_timestamp     timestamp,
        next_stop_timestamp      timestamp,
        gap_start_timestamp      timestamp,
        gap_stop_timestamp       timestamp
    );
EXCEPTION
    WHEN duplicate_table THEN null;
END $$;

CREATE OR REPLACE PROCEDURE epg_merge_find_overlap() AS $$
BEGIN
    DELETE FROM epg_merge_overlaps;

    INSERT INTO epg_merge_overlaps (
        channel_id,
        previous_start_time,
        previous_stop_time,
        previous_title,
        start_time,
        stop_time,
        title,
        overlap_seconds,
        previous_start_timestamp,
        previous_stop_timestamp,
        start_timestamp,
        stop_timestamp
    )
    WITH ordered_epg AS (
        SELECT
            channel_id,
            start_time,
            stop_time,
            title,
            LAG(start_time) OVER (
                PARTITION BY channel_id
                ORDER BY start_time, stop_time
                ) AS previous_start_time,
            LAG(stop_time) OVER (
                PARTITION BY channel_id
                ORDER BY start_time, stop_time
                ) AS previous_stop_time,
            LAG(title) OVER (
                PARTITION BY channel_id
                ORDER BY start_time, stop_time
                ) AS previous_title
        FROM epg_merge
        WHERE start_time IS NOT NULL
          AND stop_time IS NOT NULL
    )
    SELECT
        channel_id,
        previous_start_time,
        previous_stop_time,
        previous_title,
        start_time,
        stop_time,
        title,
        (previous_stop_time - start_time)::integer AS overlap_seconds,
        to_timestamp(previous_start_time)::timestamp AS previous_start_timestamp,
        to_timestamp(previous_stop_time)::timestamp AS previous_stop_timestamp,
        to_timestamp(start_time)::timestamp AS start_timestamp,
        to_timestamp(stop_time)::timestamp AS stop_timestamp
    FROM ordered_epg
    WHERE previous_stop_time IS NOT NULL
      AND previous_stop_time - start_time >= 10
    ORDER BY
        channel_id,
        start_time;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE PROCEDURE epg_merge_find_gaps() AS $$
BEGIN
    DELETE FROM epg_merge_gaps;

    INSERT INTO epg_merge_gaps (
        channel_id,

        previous_start_time,
        previous_stop_time,
        previous_title,

        next_start_time,
        next_stop_time,
        next_title,

        gap_start_time,
        gap_stop_time,
        gap_duration_seconds,

        previous_start_timestamp,
        previous_stop_timestamp,
        next_start_timestamp,
        next_stop_timestamp,
        gap_start_timestamp,
        gap_stop_timestamp
    )
    WITH ordered_epg AS (
        SELECT
            channel_id,
            start_time,
            stop_time,
            title,

            LEAD(start_time) OVER (
                PARTITION BY channel_id
                ORDER BY start_time, stop_time
                ) AS next_start_time,

            LEAD(stop_time) OVER (
                PARTITION BY channel_id
                ORDER BY start_time, stop_time
                ) AS next_stop_time,

            LEAD(title) OVER (
                PARTITION BY channel_id
                ORDER BY start_time, stop_time
                ) AS next_title
        FROM epg_merge
        WHERE start_time IS NOT NULL
          AND stop_time IS NOT NULL
    )
    SELECT
        channel_id,

        start_time AS previous_start_time,
        stop_time AS previous_stop_time,
        title AS previous_title,

        next_start_time,
        next_stop_time,
        next_title,

        stop_time AS gap_start_time,
        next_start_time AS gap_stop_time,
        (next_start_time - stop_time)::integer AS gap_duration_seconds,

        to_timestamp(start_time)::timestamp AS previous_start_timestamp,
        to_timestamp(stop_time)::timestamp AS previous_stop_timestamp,
        to_timestamp(next_start_time)::timestamp AS next_start_timestamp,
        to_timestamp(next_stop_time)::timestamp AS next_stop_timestamp,
        to_timestamp(stop_time)::timestamp AS gap_start_timestamp,
        to_timestamp(next_start_time)::timestamp AS gap_stop_timestamp
    FROM ordered_epg
    WHERE next_start_time IS NOT NULL
      AND next_start_time > stop_time
    ORDER BY
        channel_id,
        gap_start_time;
END;
$$ LANGUAGE plpgsql;