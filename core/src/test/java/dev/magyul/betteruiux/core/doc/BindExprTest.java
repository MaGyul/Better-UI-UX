package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BindExprTest {
    private static final Map<String, Object> VALUES = Map.of(
            "player.health", 5.0, "player.maxHealth", 20L, "name", "Steve", "quests", List.of(Map.of("name", "나무", "done", true)),
            "empty", List.of(), "zero", 0.0, "count", "12");

    private static Object eval(String src) {
        return BindExpr.parse(src).eval(p -> {
            if (VALUES.containsKey(p)) return VALUES.get(p);
            int dot = p.indexOf('.');
            return dot < 0 || !VALUES.containsKey(p.substring(0, dot)) ? null : UiDocument.walk(VALUES.get(p.substring(0, dot)), p.substring(dot + 1));
        });
    }

    @Test
    void arithmeticAndPrecedence() {
        assertEquals(7.0, eval("1 + 2 * 3"));
        assertEquals(9.0, eval("(1 + 2) * 3"));
        assertEquals(25.0, eval("player.health / player.maxHealth * 100"), "long 도 수로 본다");
        assertEquals(-3.0, eval("-(1 + 2)"));
        assertEquals(1.0, eval("7 % 3"));
        assertNull(eval("1 / zero"), "0 으로 나누면 null");
    }

    @Test
    void comparisonsLogicAndTernary() {
        assertEquals(true, eval("player.health < 6"));
        assertEquals(true, eval("{player.health} <= 5 && name == 'Steve'"), "중괄호로 감싼 경로");
        assertEquals("low", eval("player.health < 6 ? 'low' : 'ok'"));
        assertEquals(true, eval("count > 9"), "수 모양 글자는 수로 비교");
        assertEquals(true, eval("'b' > 'a'"));
        assertEquals(true, eval("!missing"));
        assertEquals("Steve", eval("missing || name"));
        assertEquals(true, eval("quests.0.done === true"));
        assertEquals(1.0, eval("quests.length"));
        assertEquals("나무!", eval("quests.0.name + '!'"));
    }

    @Test
    void truthiness() {
        assertFalse(BindExpr.truthy(List.of()), "빈 목록은 거짓");
        assertFalse(BindExpr.truthy(Map.of()));
        assertFalse(BindExpr.truthy(""));
        assertFalse(BindExpr.truthy(0.0));
        assertTrue(BindExpr.truthy("false"), "글자 'false' 는 참(JS 와 같다)");
        assertTrue(BindExpr.truthy(List.of(1)));
    }

    @Test
    void rewriteReplacesPathsOnly() {
        BindExpr e = BindExpr.parse("q.done && {q.name} != 'q.x' ? i : other");
        assertEquals(List.of("q.done", "q.name", "i", "other"), e.paths());
        assertEquals("A.done && A.name != 'q.x' ? Ai : other",
                e.rewrite(p -> p.startsWith("q.") ? "A" + p.substring(1) : p.equals("i") ? "Ai" : null));
        assertEquals("quests", BindExpr.parse("{quests}").singlePath());
        assertNull(BindExpr.parse("a + b").singlePath());
    }

    @Test
    void rejectsNonExpressions() {
        assertThrows(IllegalArgumentException.class, () -> BindExpr.parse("\"text\":\"Hi\""));
        assertThrows(IllegalArgumentException.class, () -> BindExpr.parse("a ="));
        assertThrows(IllegalArgumentException.class, () -> BindExpr.parse("f(1)"));
        assertNull(BindExpr.tryParse("t:shop.title"));
    }
}
