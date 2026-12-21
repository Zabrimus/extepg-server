package extepg.dao;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SqlStatementsTest {

    @Test
    void singleStatementWithoutSemicolon() {
        assertEquals("select 1", SqlStatements.single("  select 1 \n"));
    }

    @Test
    void trailingSemicolonAndCommentsAreRemoved() {
        assertEquals("select 1", SqlStatements.single("select 1;  -- fertig\n /* ende */ "));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select ';' as a",
            "select 'it''s; ok'",
            "select E'a\\'; b'",
            "select \"a;b\" from t",
            "select $$ ; $$",
            "select $tag$ ; $x$ ; $tag$",
            "select 1 -- ; kommentar\n from t",
            "select 1 /* ; /* verschachtelt ; */ ; */ from t",
            "select a$b from t where x = $1",
            "select '{\"a\":1}'::jsonb ? 'a'"
    })
    void semicolonsInsideStringsAndCommentsDoNotCount(String sql) {
        assertEquals(sql, SqlStatements.single(sql));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "commit; delete from timers",
            "select 1; select 2",
            "select 'a'; select 'b'",
            "select $$x$$; set role postgres",
            "select 1;; ",
            "select e'\\\\'; delete from t"
    })
    void multipleStatementsAreRejected(String sql) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> SqlStatements.single(sql));
        assertEquals("diagnosis.custom.multiple", e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", ";", "-- nur Kommentar", "/* x */ ;"})
    void emptyIsRejected(String sql) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> SqlStatements.single(sql));
        assertEquals("diagnosis.custom.empty", e.getMessage());
    }
}
