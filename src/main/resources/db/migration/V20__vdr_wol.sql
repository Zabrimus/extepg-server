-- Wake-on-LAN: letzter Weckversuch je VDR (für die GUI) und bis zu welchem Timer schon geweckt wurde
-- (damit dieselben Timer auch nach einem Serverneustart nicht noch einmal wecken)
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS wol_attempt_at bigint;   -- Epoch-Sekunden
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS wol_timers     integer;  -- Anzahl neuer Timer beim Versuch
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS wol_error      text;     -- NULL = Paket gesendet
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS wol_timer_id   integer;  -- höchste timers.id, für die geweckt wurde
