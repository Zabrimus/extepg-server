package extepg.dao;

import extepg.i18n.LocalizedException;
import io.agroal.api.AgroalDataSource;
import io.quarkus.agroal.DataSource;
import io.quarkus.arc.Unremovable;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Führt die Diagnose-Abfragen der Oberfläche aus. Jede Abfrage läuft in einer eigenen, nur lesenden Transaktion mit
 * Zeitlimit und wird danach zurückgerollt.
 */
@ApplicationScoped
@Unremovable // nur über CDI.current() aus der Oberfläche geholt
public class DiagnosisDao {

    static final int TIMEOUT_SECONDS = 60;

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    @DataSource("gui")
    AgroalDataSource dataSource;

    /**
     * Ergebnis einer Abfrage; Werte als Text, {@code null} bleibt {@code null}
     */
    public record Result(List<String> columns, List<String[]> rows, boolean truncated, long millis) {
    }

    /**
     * Vordefinierte Abfrage mit Bind-Variablen (String, Long oder {@code null})
     */
    public Result run(String sql, List<Object> params, int maxRows) {
        return execute(con -> {
            PreparedStatement ps = con.prepareStatement(sql);
            ps.setMaxRows(maxRows + 1);
            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p == null) {
                    ps.setNull(i + 1, Types.VARCHAR);
                } else if (p instanceof Long l) {
                    ps.setLong(i + 1, l);
                } else {
                    ps.setString(i + 1, p.toString());
                }
            }
            return new Execution(ps, ps::execute);
        }, maxRows);
    }

    /**
     * Frei eingegebene Abfrage. Erlaubt ist genau eine Anweisung: Der JDBC-Treiber führt durch {@code ;} getrennte
     * Anweisungen nacheinander aus, ein {@code COMMIT; ...} käme sonst aus der nur lesenden Transaktion heraus.
     */
    public Result runCustom(String sql, int maxRows) {
        String statement;
        try {
            statement = SqlStatements.single(sql);
        } catch (IllegalArgumentException e) {
            throw new LocalizedException(e.getMessage(), e);
        }
        if (statement.length() > MAX_CUSTOM_SQL) {
            throw new LocalizedException("diagnosis.custom.toolong", null, MAX_CUSTOM_SQL);
        }

        Log.infof("Diagnosis custom SQL: %s", statement);
        return execute(con -> {
            // ohne Bind-Variablen: ein ? (z. B. jsonb-Operator) bleibt Teil des SQL
            Statement st = con.createStatement();
            st.setEscapeProcessing(false);
            st.setMaxRows(maxRows + 1);
            return new Execution(st, () -> st.execute(statement));
        }, maxRows);
    }

    static final int MAX_CUSTOM_SQL = 20_000;

    @FunctionalInterface
    private interface SqlExecute {
        boolean execute() throws SQLException;
    }

    /**
     * Vorbereitete Anweisung und wie sie ausgeführt wird; execute liefert {@code true}, wenn es ein Ergebnis gibt
     */
    private record Execution(Statement statement, SqlExecute execute) {
    }

    @FunctionalInterface
    private interface StatementFactory {
        Execution create(Connection con) throws SQLException;
    }

    private Result execute(StatementFactory factory, int maxRows) {
        long start = System.nanoTime();
        try (Connection con = dataSource.getConnection()) {
            boolean autoCommit = con.getAutoCommit();
            con.setAutoCommit(false);
            try {
                try (Statement st = con.createStatement()) {
                    st.execute("SET TRANSACTION READ ONLY");
                    st.execute("SET LOCAL statement_timeout = '" + TIMEOUT_SECONDS + "s'");
                }

                Execution execution = factory.create(con);
                try (Statement st = execution.statement()) {
                    if (!execution.execute().execute()) {
                        // z. B. SET: kein Ergebnis, nur die Anzahl betroffener Zeilen
                        List<String[]> rows = new ArrayList<>();
                        rows.add(new String[]{String.valueOf(st.getUpdateCount())});
                        return new Result(List.of("update_count"), rows, false,
                                (System.nanoTime() - start) / 1_000_000);
                    }

                    try (ResultSet rs = st.getResultSet()) {
                        ResultSetMetaData md = rs.getMetaData();
                        List<String> columns = new ArrayList<>();
                        for (int c = 1; c <= md.getColumnCount(); c++) {
                            columns.add(md.getColumnLabel(c));
                        }

                        List<String[]> rows = new ArrayList<>();
                        boolean truncated = false;
                        while (rs.next()) {
                            if (rows.size() >= maxRows) {
                                truncated = true;
                                break;
                            }
                            String[] row = new String[columns.size()];
                            for (int c = 0; c < row.length; c++) {
                                row[c] = rs.getString(c + 1);
                            }
                            rows.add(row);
                        }
                        return new Result(columns, rows, truncated, (System.nanoTime() - start) / 1_000_000);
                    }
                }
            } finally {
                con.rollback(); // nur gelesen
                con.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            Log.warnf("Diagnosis query failed: %s", e.getMessage());
            throw new LocalizedException("diagnosis.failed", e, e.getMessage());
        }
    }

    /**
     * Versionen von Datenbank und Schema für den Kopf des Berichts
     */
    public String databaseInfo() {
        try (Connection con = dataSource.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("""
                     select current_setting('server_version'),
                            current_setting('search_path'),
                            (select string_agg(version, ', ' order by installed_rank desc)
                               from (select version, installed_rank from flyway_schema_history
                                      where version is not null and success
                                      order by installed_rank desc limit 1) f)
                     """)) {
            if (rs.next()) {
                return "PostgreSQL " + rs.getString(1) + ", search_path " + rs.getString(2)
                        + ", migration V" + rs.getString(3);
            }
            return "";
        } catch (SQLException e) {
            Log.warnf("Reading database info failed: %s", e.getMessage());
            return "?";
        }
    }
}
