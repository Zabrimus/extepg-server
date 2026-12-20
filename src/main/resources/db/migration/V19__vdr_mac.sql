-- MAC-Adresse des VDR (Netzwerkkarte, über die das Plugin den Server erreicht), vom Plugin mit hello gemeldet.
-- Grundlage, um den VDR per Wake-on-LAN zu wecken.
ALTER TABLE vdrs ADD COLUMN IF NOT EXISTS mac text;
