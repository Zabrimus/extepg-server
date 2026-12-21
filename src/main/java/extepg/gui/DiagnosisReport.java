package extepg.gui;

import extepg.dao.DiagnosisDao;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Gesammelte Diagnose-Ergebnisse einer Sitzung, als Markdown zum Weitergeben an den Entwickler.
 */
final class DiagnosisReport {

    static final int MAX_ENTRIES = 20;
    private static final int MAX_CELL = 300;

    record Entry(ZonedDateTime at, String title, String params, String sql, DiagnosisDao.Result result,
                 String error) {
    }

    private final List<Entry> entries = new ArrayList<>();

    synchronized void add(Entry entry) {
        entries.add(entry);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeFirst();
        }
    }

    synchronized int size() {
        return entries.size();
    }

    synchronized void clear() {
        entries.clear();
    }

    synchronized String toMarkdown(String serverVersion, String databaseInfo) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        StringBuilder sb = new StringBuilder();
        sb.append("# ExtEPG diagnosis\n\n");
        sb.append("- created: ").append(fmt.format(ZonedDateTime.now())).append('\n');
        sb.append("- server: ").append(serverVersion).append('\n');
        sb.append("- database: ").append(databaseInfo).append('\n');
        sb.append("- time zone: ").append(ZoneId.systemDefault().getId()).append('\n');

        int n = 1;
        for (Entry e : entries) {
            sb.append("\n## ").append(n++).append(". ").append(e.title()).append("\n\n");
            sb.append("- executed: ").append(fmt.format(e.at())).append('\n');
            if (!e.params().isEmpty()) {
                sb.append("- parameters: ").append(e.params()).append('\n');
            }
            sb.append("\n```sql\n").append(e.sql().strip()).append("\n```\n\n");

            if (e.error() != null) {
                sb.append("**Error:** ").append(e.error()).append('\n');
                continue;
            }

            DiagnosisDao.Result r = e.result();
            sb.append(r.rows().size()).append(" rows").append(r.truncated() ? " (truncated)" : "")
                    .append(", ").append(r.millis()).append(" ms\n\n");
            if (r.rows().isEmpty()) {
                continue;
            }

            sb.append('|');
            r.columns().forEach(c -> sb.append(' ').append(cell(c)).append(" |"));
            sb.append("\n|");
            r.columns().forEach(c -> sb.append("---|"));
            sb.append('\n');
            for (String[] row : r.rows()) {
                sb.append('|');
                for (String v : row) {
                    sb.append(' ').append(v == null ? "NULL" : cell(v)).append(" |");
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    private static String cell(String value) {
        String s = value.replace("\r", "").replace("\n", " ⏎ ").replace("|", "\\|");
        return s.length() > MAX_CELL ? s.substring(0, MAX_CELL) + "…" : s;
    }
}
