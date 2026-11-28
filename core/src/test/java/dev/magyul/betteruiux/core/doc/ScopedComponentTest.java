package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 컴포넌트의 {@code <style scoped>} 와 {@code <script>}. */
class ScopedComponentTest {
    @TempDir Path dir;

    @Test
    void rewritesSelectorsIntoTwoBranches() {
        assertEquals(".s .title, .title.s", ScopedCss.selectors(".title", ".s"));
        assertEquals(".s .card > .x, .card.s > .x", ScopedCss.selectors(".card > .x", ".s"));
        assertEquals(".s a::before, a.s::before", ScopedCss.selectors("a::before", ".s"));
        assertEquals(".s a:not(.b c), a:not(.b c).s", ScopedCss.selectors("a:not(.b c)", ".s"));
        assertEquals(".s a, a.s, .s b:hover, b:hover.s", ScopedCss.selectors("a, b:hover", ".s"));
    }

    @Test
    void keepsAtRulesAndBodies() {
        String css = "/* c */ .a { color: red; &:hover { color: blue; } }\n@media (max-width: 100px) { .b { x: 1 } }\n"
                + "@keyframes k { from { opacity: 0 } to { opacity: 1 } }";
        String out = ScopedCss.scope(css, "s");
        assertTrue(out.contains(".s .a, .a.s { color: red; &:hover { color: blue; } }"), out);
        assertTrue(out.contains("@media (max-width: 100px) {"), out);
        assertTrue(out.contains(".s .b, .b.s { x: 1 }"), out);
        assertTrue(out.contains("@keyframes k { from { opacity: 0 } to { opacity: 1 } }"), out);
    }

    @Test
    void scopedStylesOnlyReachTheComponentsInstances() throws Exception {
        Files.writeString(dir.resolve("badge.uiml"), """
            <component text="?">
              <style scoped="true">label { color: #FF0000; } .badge { padding: 3; }</style>
              <script>var badgeLoaded = true;</script>
              <stack class="badge"><label text="${text}"/></stack>
            </component>""");
        Files.writeString(dir.resolve("main.uiml"), """
            <screen>
              <import src="badge.uiml" as="ui-badge"/>
              <column><ui-badge text="a"/><ui-badge text="b"/><label id="outside" text="o"/></column>
            </screen>""");
        UiDocument d = UiDocumentLoader.load(dir, "main", new FixedMetrics());
        d.layout(300, 200);
        assertEquals("#FF0000", d.queryAll(".badge label").get(0).style("color"), "인스턴스 안의 label");
        assertEquals("#FF0000", d.queryAll(".badge label").get(1).style("color"));
        assertTrue(!"#FF0000".equals(d.query("#outside").style("color")), "밖의 label 에는 걸리지 않는다");
        assertEquals("badge uiux-c-ui-badge", d.queryAll(".badge").get(0).attr("class"), "뿌리에 범위 클래스");
        assertEquals("3", d.queryAll(".badge").get(0).style("padding"), "뿌리 자체를 고르는 선택자(.badge)도 맞는다");
        assertEquals(1, d.queryAll("script").size(), "컴포넌트의 script 는 문서로 한 번 옮겨진다");
        assertTrue(d.query("script").node().text().contains("badgeLoaded"));
    }
}
