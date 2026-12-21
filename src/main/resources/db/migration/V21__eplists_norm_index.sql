-- Index für die Suche in eplists ohne Anführungszeichen (merge: Kurztexte mit angehängten Angaben des Senders,
-- "Der Fall `Dax'" zu "Der Fall 'Dax'", Titel "Serie - Folge"). Ohne ihn müsste merge alle Folgen einer Serie
-- normalisieren und vergleichen, bei Soaps mit Tausenden Folgen in jedem Lauf.
--
-- eplist_norm gehört eigentlich nach R__1_functions.sql, das aber erst nach den V-Skripten läuft. Deshalb wird sie
-- hier schon angelegt, mit genau derselben Definition wie dort.
CREATE OR REPLACE FUNCTION eplist_norm(p text) RETURNS text AS $$
    SELECT translate(p, '`''"„“”‚‘’´«»‹›', '')
$$ LANGUAGE sql IMMUTABLE PARALLEL SAFE;

CREATE INDEX IF NOT EXISTS i_eplists_title_norm ON eplists (title, eplist_norm(short_text));

ANALYZE eplists;
