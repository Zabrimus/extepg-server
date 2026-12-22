-- Prüfsumme der Eingaben, aus denen merge die Beschreibung einer ergänzten Sendung gebaut hat (Zeile, XMLTV-Sendungen,
-- eplists-Eintrag, Fassung von description_change & Co.). Ist sie beim nächsten Merge gleich, übernimmt merge die
-- vorhandene Beschreibung, statt description_change erneut aufzurufen. Das war der größte Teil der Rechenzeit: Eine
-- einzige geänderte Sendung ließ bisher die Beschreibungen des ganzen Kanals neu bauen.
-- NULL (z.B. bei allen vorhandenen Zeilen nach diesem Skript): beim nächsten Merge neu bauen.
ALTER TABLE epg_merge ADD COLUMN IF NOT EXISTS description_hash text;
