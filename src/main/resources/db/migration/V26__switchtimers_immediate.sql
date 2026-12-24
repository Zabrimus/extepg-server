-- Umschalttimer, die für eine schon laufende Sendung angelegt wurden: das Plugin schaltet sofort um, ohne im OSD zu
-- fragen. Ein vor Beginn angelegter Umschalttimer fragt weiter, auch wenn der VDR erst während der Sendung läuft.
ALTER TABLE switchtimers ADD COLUMN IF NOT EXISTS immediate boolean NOT NULL DEFAULT false;
