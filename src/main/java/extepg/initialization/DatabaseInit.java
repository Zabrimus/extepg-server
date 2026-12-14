package extepg.initialization;

import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@ApplicationScoped
public class DatabaseInit {

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    public DatabaseInit() {
    }

    void startup(@Observes @Priority(1) StartupEvent event) {
        checkReadOnlyRole();

        // eigene Prozeduren für Beschreibung und Dateinamen, falls vorhanden
        applyCustomProcedure(Path.of("/etc/extepg/change_description.sql"));
        applyCustomProcedure(Path.of("/etc/extepg/autotimer_filename.sql"));
    }

    /*
     * Die Suchtimer führen ihre dynamisch erzeugte Abfrage mit SET ROLE read_only aus (guard_dynamic_select_epg_merge).
     * Ohne Mitgliedschaft in read_only schlagen Suchtimer-Läufe, Trefferzählung und Testlauf fehl: deutlich melden.
     */
    private void checkReadOnlyRole() {
        try (Connection con = dataSource.getConnection();
             Statement stmt = con.createStatement();
             ResultSet rs = stmt.executeQuery("select current_user, pg_has_role(current_user, 'read_only', 'SET')")) {

            if (rs.next() && !rs.getBoolean(2)) {
                Log.errorf("Database user %s may not switch to role read_only, search timers will fail. "
                        + "Fix as superuser: GRANT read_only TO %s;", rs.getString(1), rs.getString(1));
            }
        } catch (SQLException e) {
            Log.errorf("Role read_only could not be checked (%s), search timers will fail. "
                    + "Create it as superuser: CREATE ROLE read_only; GRANT read_only TO <db user>;", e.getMessage());
        }
    }

    private void applyCustomProcedure(Path file) {
        if (!Files.exists(file)) {
            Log.infof("File %s does not exist, the default procedure will be used.", file);
            return;
        }

        String sql;
        try {
            sql = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.errorf("File %s cannot be read (%s), the default procedure will be used.", file, e.getMessage());
            return;
        }

        try (Connection con = dataSource.getConnection();
             Statement stmt = con.createStatement()) {

            stmt.execute(sql);
            Log.infof("Custom procedure from %s installed.", file);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot execute " + file + " in the database: " + e.getMessage() + ". Exiting.", e);
        }
    }
}
