-- Version des extepg-Plugins, mit der sich ein VDR zuletzt angemeldet hat (REST hello, Parameter version).
-- NULL bei älteren Plugins, die die Version noch nicht mitschicken. Angezeigt in der GUI unter "VDRs".
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS plugin_version text;
