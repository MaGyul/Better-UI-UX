package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** document.data: 스크립트가 문서의 {이름} 바인딩에 값을 준다. */
class DocumentDataTest {
    Harness h;

    @BeforeEach
    void open() throws Exception {
        h = new Harness("<screen><label id=\"a\" text=\"{coins} {quests.0.name}\"/></screen>");
        h.start();
    }

    @AfterEach
    void close() { h.close(); }

    @Test
    void assignmentReachesTheDocument() throws Exception {
        h.load("function t() { document.data.coins = 120; document.data.quests = [{name: '나무', progress: 40}]; }");
        h.call("t");
        assertEquals(120.0, h.doc.data("coins"));
        assertEquals("나무", h.doc.data("quests.0.name"));
        assertEquals(1.0, h.doc.data("quests.length"));
        assertEquals(Map.of("name", "나무", "progress", 40.0), ((List<?>) h.doc.data("quests")).get(0));
    }

    @Test
    void readsBackAFrozenCopy() throws Exception {
        assertEquals("120|true|true|TypeError", h.eval("(function () { 'use strict';"
                + " var q = [{name: 'a'}]; document.data.coins = 120; document.data.quests = q;"
                + " q[0].name = 'changed';"                                   // 원본을 고쳐도 문서 값은 그대로
                + " var err = ''; try { document.data.quests.push({}); } catch (e) { err = e.name; }"
                + " return [document.data.coins, Object.isFrozen(document.data.quests), document.data.has('quests'), err].join('|'); })()"));
        assertEquals("a", h.doc.data("quests.0.name"));
    }

    @Test
    void methodsDeleteAndKeys() throws Exception {
        assertEquals("true|1|shop.open|false", h.eval("(function () {"
                + " document.data.set('shop.open', true); var a = document.data.get('shop.open');"
                + " var n = document.data.keys().length, k = document.data.keys()[0];"
                + " delete document.data['shop.open'];"
                + " return [a, n, k, document.data.has('shop.open')].join('|'); })()"));
        assertNull(h.doc.data("shop.open"));
    }

    @Test
    void badNamesAndValuesThrow() throws Exception {
        assertEquals("SyntaxError|TypeError", h.eval("(function () { var out = [];"
                + " try { document.data['a b'] = 1; } catch (e) { out.push(e.name); }"
                + " try { document.data.f = function () {}; } catch (e) { out.push(e.name); }"
                + " return out.join('|'); })()"));
    }

    @Test
    void dataDrivesForLoopsOnTheNextLayout() throws Exception {
        try (Harness f = new Harness("<screen><column id=\"c\"><for each=\"rows\" as=\"r\"><label class=\"row\" text=\"{r.name}\"/></for></column></screen>")) {
            f.start();
            f.load("function t() { document.data.rows = [{name: 'a'}, {name: 'b'}]; }");
            f.call("t");
            f.doc.layout(400, 300);                                   // 렌더 스레드의 다음 레이아웃에서 펼친다
            assertEquals("2|SecurityError", f.eval("(function () { var n = document.querySelectorAll('#c > .row').length, e = '';"
                    + " try { document.createElement('for'); } catch (x) { e = x.name; } return n + '|' + e; })()"));
        }
    }

    @Test
    void twoWayWritesAreVisibleToScripts() throws Exception {
        try (Harness f = new Harness("<screen><textfield id=\"t\" value=\"{=draft}\"/></screen>")) {
            f.start();
            f.load("function t() { document.data.draft = 'a'; }");
            f.call("t");
            f.doc.layout(400, 300);
            f.doc.query("#t").setAttr("value", "typed");               // 위젯이 사용자 입력을 쓴 것처럼
            assertEquals("typed|true|draft", f.eval("[document.data.draft, document.data.draft === document.data.get('draft'),"
                    + " Object.keys(document.data).join(',')].join('|')"));
        }
    }

    @Test
    void javaBindingsWin() throws Exception {
        h.doc.bind("player.health", () -> 18);
        assertEquals("false|true", h.eval("(function () { var ok = document.data.set('player.health', 999);"
                + " return [ok, document.data.get('player.health') === undefined].join('|'); })()"));
        assertTrue(h.doc.warnings().stream().anyMatch(w -> w.contains("document.data.player.health")), h.doc.warnings().toString());
    }
}
