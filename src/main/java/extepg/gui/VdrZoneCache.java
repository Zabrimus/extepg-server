package extepg.gui;

import extepg.dao.GuiDao;

import java.time.ZoneId;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

class VdrZoneCache {
    private final GuiDao guiDao;
    private final Map<String, ZoneId> zones = new ConcurrentHashMap<>();

    VdrZoneCache(GuiDao guiDao) {
        this.guiDao = guiDao;
    }

    ZoneId get(String vdrName) {
        if (vdrName == null) {
            return ZoneId.systemDefault();
        }

        return zones.computeIfAbsent(vdrName, guiDao::getVdrZone);
    }

    ZoneId getForDisplay(String vdrName) {
        try {
            return get(vdrName);
        } catch (IllegalStateException e) {
            return ZoneId.systemDefault();
        }
    }

    void reload(Collection<String> vdrNames) {
        Map<String, ZoneId> loaded;
        try {
            loaded = guiDao.getVdrZones();
        } catch (IllegalStateException e) {
            return;
        }

        for (String vdrName : vdrNames) {
            if (vdrName != null) {
                zones.put(vdrName, loaded.getOrDefault(vdrName, ZoneId.systemDefault()));
            }
        }
    }

    void clear() {
        zones.clear();
    }
}
