-- Wake-on-LAN-Zustand der Netzwerkkarte des VDR, vom Plugin mit hello gemeldet: 'on', 'off', 'unsupported',
-- NULL = unbekannt (älteres Plugin oder nicht ermittelbar). Nur zur Anzeige, das Wecken hängt nicht davon ab.
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS wol_state text;
