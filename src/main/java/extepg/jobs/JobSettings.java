package extepg.jobs;

import extepg.common.ShutdownState;
import extepg.i18n.LocalizedException;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Einstellungen der internen Grabber und des Eplist-Imports.
 * <p>
 * Was in der GUI geändert wurde, steht in der Tabelle status unter "setting.&lt;Property&gt;" und hat Vorrang vor
 * /etc/extepg/extepg.properties. Ohne Eintrag in der DB gilt weiter der Wert aus der Datei; resetGrabber/resetEplist
 * löschen die Einträge wieder.
 */
@ApplicationScoped
public class JobSettings {

    public static final String MAGENTATV = "web.magentatv.de";
    public static final String SAMPLE1 = "sample1";

    public static final long GRABBER_MIN_WAIT_HOURS = 6;
    public static final long GRABBER_MAX_WAIT_HOURS = 24 * 30;
    public static final long EPLIST_MIN_WAIT_DAYS = 3;
    public static final long EPLIST_MAX_WAIT_DAYS = 365;

    private static final String KEY_PREFIX = "setting.";
    private static final String EPLIST_WAITTIME = "eplist.waittime";
    private static final String UPSERT = """
            insert into status (key, value) values (?, ?)
            on conflict (key) do update set value = excluded.value
            """;

    @Inject
    AgroalDataSource dataSource;

    @ConfigProperty(name = "grabber.web.magentatv.de")
    boolean magentatvEnabled;

    @ConfigProperty(name = "grabber.web.magentatv.de.waittime")
    long magentatvWaitTime;

    @ConfigProperty(name = "grabber.sample1")
    boolean sample1Enabled;

    @ConfigProperty(name = "grabber.sample1.waittime")
    long sample1WaitTime;

    @ConfigProperty(name = "eplist.waittime")
    long eplistWaitTime;

    private final Map<String, String> overrides = new ConcurrentHashMap<>();
    private volatile boolean loaded;

    private static String enabledKey(String grabber) {
        return "grabber." + grabber;
    }

    private static String waitTimeKey(String grabber) {
        return "grabber." + grabber + ".waittime";
    }

    public boolean isGrabberEnabled(String grabber) {
        String value = override(enabledKey(grabber));
        if (value != null) {
            return Boolean.parseBoolean(value);
        }
        return isGrabberEnabledInFile(grabber);
    }

    /**
     * Wartezeit in Stunden zwischen zwei Läufen des Grabbers
     */
    public long grabberWaitHours(String grabber) {
        return number(waitTimeKey(grabber), grabberWaitHoursInFile(grabber), GRABBER_MIN_WAIT_HOURS, GRABBER_MAX_WAIT_HOURS);
    }

    /**
     * Prüfintervall für eplists.de in Tagen
     */
    public long eplistWaitDays() {
        return number(EPLIST_WAITTIME, eplistWaitDaysInFile(), EPLIST_MIN_WAIT_DAYS, EPLIST_MAX_WAIT_DAYS);
    }

    // ---- Werte aus /etc/extepg/extepg.properties ----

    public boolean isGrabberEnabledInFile(String grabber) {
        return switch (grabber) {
            case MAGENTATV -> magentatvEnabled;
            case SAMPLE1 -> sample1Enabled;
            default -> false;
        };
    }

    public long grabberWaitHoursInFile(String grabber) {
        return switch (grabber) {
            case MAGENTATV -> magentatvWaitTime;
            case SAMPLE1 -> sample1WaitTime;
            default -> 24;
        };
    }

    public long eplistWaitDaysInFile() {
        return eplistWaitTime;
    }

    /**
     * Gibt es für den Grabber in der DB gespeicherte Einstellungen?
     */
    public boolean hasGrabberOverride(String grabber) {
        return override(enabledKey(grabber)) != null || override(waitTimeKey(grabber)) != null;
    }

    public boolean hasEplistOverride() {
        return override(EPLIST_WAITTIME) != null;
    }

    /**
     * Löscht die gespeicherten Einstellungen des Grabbers: danach gelten wieder die Werte aus der Datei.
     */
    public void resetGrabber(String grabber) {
        delete(enabledKey(grabber), waitTimeKey(grabber));
    }

    public void resetEplist() {
        delete(EPLIST_WAITTIME);
    }

    public void setGrabberEnabled(String grabber, boolean enabled) {
        save(enabledKey(grabber), String.valueOf(enabled));
    }

    public void setGrabberWaitHours(String grabber, long hours) {
        check(hours, GRABBER_MIN_WAIT_HOURS, GRABBER_MAX_WAIT_HOURS);
        save(waitTimeKey(grabber), String.valueOf(hours));
    }

    public void setEplistWaitDays(long days) {
        check(days, EPLIST_MIN_WAIT_DAYS, EPLIST_MAX_WAIT_DAYS);
        save(EPLIST_WAITTIME, String.valueOf(days));
    }

    private static void check(long value, long min, long max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(value + " is outside of " + min + ".." + max);
        }
    }

    private long number(String key, long fromFile, long min, long max) {
        String value = override(key);
        if (value == null) {
            return fromFile;
        }
        try {
            long parsed = Long.parseLong(value);
            if (parsed >= min && parsed <= max) {
                return parsed;
            }
        } catch (NumberFormatException e) {
            // unten: Wert aus der Datei
        }
        Log.warnf("Invalid setting %s = '%s' in table status, using %s", KEY_PREFIX + key, value, fromFile);
        return fromFile;
    }

    private String override(String key) {
        if (!loaded) {
            load();
        }
        return overrides.get(key);
    }

    private synchronized void load() {
        if (loaded) {
            return;
        }
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select key, value from status where key like ?")) {
            ps.setString(1, KEY_PREFIX + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getString(2) != null) {
                        overrides.put(rs.getString(1).substring(KEY_PREFIX.length()), rs.getString(2));
                    }
                }
            }
            loaded = true;
        } catch (SQLException e) {
            // beim nächsten Zugriff erneut versuchen, bis dahin gelten die Werte aus der Datei
            ShutdownState.logError("Error reading settings from table status", e);
        }
    }

    private synchronized void save(String key, String value) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(UPSERT)) {
            ps.setString(1, KEY_PREFIX + key);
            ps.setString(2, value);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new LocalizedException("error.settings.save", e, e.getMessage());
        }
        overrides.put(key, value);
        Log.infof("Setting %s changed to %s", key, value);
    }

    private synchronized void delete(String... keys) {
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("delete from status where key = any (?)")) {
            String[] dbKeys = new String[keys.length];
            for (int i = 0; i < keys.length; i++) {
                dbKeys[i] = KEY_PREFIX + keys[i];
            }
            ps.setArray(1, con.createArrayOf("text", dbKeys));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new LocalizedException("error.settings.save", e, e.getMessage());
        }
        for (String key : keys) {
            overrides.remove(key);
        }
        Log.infof("Settings %s reset to the values of the configuration file", String.join(", ", keys));
    }
}
