-- Titel der Sendung, für die ein Suchtimer den Timer angelegt oder übernommen hat. adjust_searchtimer_timers führt die
-- Zeiten nur nach, solange die Sendung zur Event-ID des Timers noch diesen Titel hat. Der VDR ordnet einem Timer nach
-- einer Programmänderung die Sendung zu, die seine Zeit am meisten überdeckt; ohne diese Prüfung würde der Timer dann
-- auf eine fremde Sendung verschoben.
ALTER TABLE timers ADD COLUMN IF NOT EXISTS event_title text;

-- vorhandene Suchtimer-Timer: Titel der Sendung zur Event-ID, wenn sie ganz im Timer liegt (Timer und EPG passen
-- zusammen). Die übrigen bleiben leer; adjust_searchtimer_timers lernt den Titel nach, sobald beides wieder passt.
UPDATE timers t
   SET event_title = (SELECT e.title
                        FROM epg_merge e
                       WHERE e.channel_id = t.channel_id
                         AND (e.vdr_event_id = t.event_id OR e.xmltv_event_id = t.event_id)
                         AND e.start_time >= t.start_time
                         AND coalesce(e.stop_time, e.start_time) <= t.stop_time
                       ORDER BY e.start_time
                       LIMIT 1)
 WHERE t.searchtimer_id IS NOT NULL
   AND t.event_title IS NULL;
