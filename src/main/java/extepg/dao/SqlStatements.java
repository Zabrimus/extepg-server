package extepg.dao;

/**
 * Prüft, dass ein SQL-Text genau eine Anweisung enthält. Ein {@code ;} zählt nur außerhalb von Strings
 * ({@code '...'}, {@code E'...'}, {@code $tag$...$tag$}), Bezeichnern in Anführungszeichen und Kommentaren
 * ({@code --}, verschachteltes {@code /* *}{@code /}).
 */
final class SqlStatements {

    private SqlStatements() {
    }

    /**
     * Liefert die Anweisung ohne abschließendes {@code ;}. Wirft {@link IllegalArgumentException} mit dem
     * Übersetzungsschlüssel als Meldung, wenn der Text leer ist oder mehr als eine Anweisung enthält.
     */
    static String single(String sql) {
        if (sql == null) {
            throw new IllegalArgumentException("diagnosis.custom.empty");
        }

        int n = sql.length();
        int i = 0;
        int end = -1;        // Position des ersten ; auf oberster Ebene
        boolean content = false;
        while (i < n) {
            char c = sql.charAt(i);
            char next = i + 1 < n ? sql.charAt(i + 1) : 0;
            if (c == '-' && next == '-') {
                i = skipLineComment(sql, i);
                continue;
            }
            if (c == '/' && next == '*') {
                i = skipBlockComment(sql, i);
                continue;
            }
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }

            if (end >= 0) {
                // nach dem ; steht noch etwas anderes als Leerraum oder Kommentar
                throw new IllegalArgumentException("diagnosis.custom.multiple");
            }

            if (c == ';') {
                end = i;
                i++;
                continue;
            }

            content = true;
            if (c == '\'') {
                boolean backslash = i > 0 && (sql.charAt(i - 1) == 'E' || sql.charAt(i - 1) == 'e')
                        && (i < 2 || !isIdentifierPart(sql.charAt(i - 2)));
                i = skipQuoted(sql, i, '\'', backslash);
            } else if (c == '"') {
                i = skipQuoted(sql, i, '"', false);
            } else if (c == '$' && (i == 0 || !isIdentifierPart(sql.charAt(i - 1)))) {
                i = skipDollarQuoted(sql, i);
            } else {
                i++;
            }
        }

        if (!content) {
            throw new IllegalArgumentException("diagnosis.custom.empty");
        }
        return (end >= 0 ? sql.substring(0, end) : sql).strip();
    }

    private static boolean isIdentifierPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    private static int skipLineComment(String sql, int i) {
        int nl = sql.indexOf('\n', i);
        return nl < 0 ? sql.length() : nl + 1;
    }

    private static int skipBlockComment(String sql, int i) {
        int depth = 0;
        int n = sql.length();
        while (i < n) {
            if (sql.startsWith("/*", i)) {
                depth++;
                i += 2;
            } else if (sql.startsWith("*/", i)) {
                depth--;
                i += 2;
                if (depth == 0) {
                    return i;
                }
            } else {
                i++;
            }
        }
        return n; // nicht beendet: Rest ist Kommentar, PostgreSQL meldet den Fehler
    }

    private static int skipQuoted(String sql, int i, char quote, boolean backslashEscapes) {
        int n = sql.length();
        i++;
        while (i < n) {
            char c = sql.charAt(i);
            if (backslashEscapes && c == '\\') {
                i += 2;
            } else if (c == quote) {
                if (i + 1 < n && sql.charAt(i + 1) == quote) {
                    i += 2; // verdoppeltes Anführungszeichen
                } else {
                    return i + 1;
                }
            } else {
                i++;
            }
        }
        return n; // nicht beendet: Rest gehört zum String, PostgreSQL meldet den Fehler
    }

    private static int skipDollarQuoted(String sql, int i) {
        int n = sql.length();
        int j = i + 1;
        if (j < n && (Character.isLetter(sql.charAt(j)) || sql.charAt(j) == '_')) {
            while (j < n && (Character.isLetterOrDigit(sql.charAt(j)) || sql.charAt(j) == '_')) {
                j++;
            }
        }
        if (j >= n || sql.charAt(j) != '$') {
            return i + 1; // kein Dollar-Quoting, z. B. Parameter $1
        }

        String tag = sql.substring(i, j + 1);
        int close = sql.indexOf(tag, j + 1);
        return close < 0 ? n : close + tag.length();
    }
}
