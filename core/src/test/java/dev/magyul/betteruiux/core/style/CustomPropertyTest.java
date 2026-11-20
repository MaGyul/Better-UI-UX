package dev.magyul.betteruiux.core.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** {@code --변수} 와 {@code var()}: 순환·길이·깊이·예산 상한(8.4-1), 이름 대소문자(8.4-2). */
class CustomPropertyTest {
    private static UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.layout(320, 240);
        return d;
    }

    private static String prop(UiDocument d, String id, String key) {
        return d.findById(id).style.get(key);
    }

    @Test
    void selfReferenceIsInvalidAndUsesFallback() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                :root { --a: var(--a) var(--a); --d: 1 }
                panel { --d: calc(var(--d) + 1); width: var(--d, 5) }
                label { color: var(--a, white) }
              </style>
              <panel id='p1'><panel id='p2'><panel id='p3'><label id='l' text='x'/></panel></panel></panel>
            </screen>""");
        assertNull(prop(d, "l", "--a"), "자기 참조 변수는 무효");
        assertEquals("white", prop(d, "l", "color"));
        assertNull(prop(d, "p3", "--d"), "자기 값 +1 도 순환이라 무효");
        assertEquals("5", prop(d, "p3", "width"));
    }

    @Test
    void deepSelfReferenceDoesNotExplode() {
        StringBuilder open = new StringBuilder(), close = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            open.append("<panel>");
            close.append("</panel>");
        }
        String xml = "<screen><style>:root { --a: var(--a) var(--a) } panel { --d: calc(var(--d) + 1); --a: var(--a) var(--a) }</style>"
                + open + "<label id='l' text='x'/>" + close + "</screen>";
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> doc(xml));
        assertNull(prop(d, "l", "--a"));
        assertNull(prop(d, "l", "--d"));
    }

    @Test
    void mutualCycleInvalidatesEveryMember() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                :root { --a: var(--b); --b: var(--c); --c: var(--a); --ok: var(--a, red) }
                label { color: var(--ok); background: var(--b, #00F) }
              </style>
              <label id='l' text='x'/>
            </screen>""");
        assertNull(prop(d, "l", "--a"));
        assertNull(prop(d, "l", "--b"));
        assertNull(prop(d, "l", "--c"));
        assertEquals("red", prop(d, "l", "--ok"), "고리 밖에서 고리를 부르면 fallback");
        assertEquals("red", prop(d, "l", "color"));
        assertEquals("#00F", prop(d, "l", "background"));
    }

    @Test
    void doublingChainIsCappedByLength() throws Exception {
        StringBuilder css = new StringBuilder(":root { --v0: 0123456789;");
        for (int i = 1; i <= 24; i++) css.append(" --v").append(i).append(": var(--v").append(i - 1).append(") var(--v").append(i - 1).append(");");
        css.append(" } label { color: var(--v24, white); width: var(--v3) }");
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> doc("<screen><style>" + css + "</style><label id='l' text='x'/></screen>"));
        assertNull(prop(d, "l", "--v24"), "너무 긴 값은 무효");
        assertEquals("white", prop(d, "l", "color"));
        String v5 = prop(d, "l", "--v5");
        assertNotNull(v5);
        assertEquals(32 * 10 + 31, v5.length());
        assertTrue(prop(d, "l", "--v20") == null || prop(d, "l", "--v20").length() <= StyleResolver.MAX_VAR_LENGTH);
    }

    @Test
    void deeplyNestedFallbacksAreInvalidInsteadOfOverflowingTheStack() throws Exception {
        String deep = "var(--n, ".repeat(20000) + "3" + ")".repeat(20000);
        String ok = "var(--n, ".repeat(StyleResolver.MAX_VAR_FALLBACK_DEPTH) + "var(--m, 3" + ")".repeat(StyleResolver.MAX_VAR_FALLBACK_DEPTH + 1);
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> doc("<screen><style>#a { width: " + deep + " } #b { width: " + ok + "; --c: " + deep + " }</style>"
                        + "<label id='a' text='x'/><label id='b' text='y'/></screen>"));
        assertNull(prop(d, "a", "width"), "너무 깊이 겹친 fallback 은 무효");
        assertNull(prop(d, "b", "--c"));
        assertEquals("3", prop(d, "b", "width"), "상한까지 겹친 fallback 은 푼다");
    }

    @Test
    void longChainKeepsShallowMembersValidWhateverTheOrder() throws Exception {
        StringBuilder css = new StringBuilder(":root { --v0: 7;");
        for (int i = 1; i <= 40; i++) css.append(" --v").append(i).append(": var(--v").append(i - 1).append(");");
        css.append(" } #a { width: var(--v40, 1) } #b { width: var(--v5, 1) }");
        UiDocument d = doc("<screen><style>" + css + "</style><label id='a' text='x'/><label id='b' text='y'/></screen>");
        for (int i = 0; i <= StyleResolver.MAX_VAR_DEPTH; i++) assertEquals("7", prop(d, "a", "--v" + i), "--v" + i);
        for (int i = StyleResolver.MAX_VAR_DEPTH + 1; i <= 40; i++) assertNull(prop(d, "a", "--v" + i), "--v" + i);
        assertEquals("1", prop(d, "a", "width"));
        assertEquals("7", prop(d, "b", "width"));
    }

    @Test
    void manyElementsCannotEachCopyALargeValue() throws Exception {
        StringBuilder css = new StringBuilder(":root { --b0: 0123456789;");
        for (int i = 1; i <= 10; i++) css.append(" --b").append(i).append(": var(--b").append(i - 1).append(") var(--b").append(i - 1).append(");");
        css.append(" } panel { --x: var(--b10);");
        for (int i = 0; i < 20; i++) css.append(" --y").append(i).append(": var(--b10) a;");
        css.append(" }");
        StringBuilder xml = new StringBuilder("<screen><style>").append(css).append("</style>");
        for (int i = 0; i < 50; i++) xml.append("<panel id='p").append(i).append("'/>");
        UiDocument d = doc(xml.append("</screen>").toString());
        String big = prop(d, "p0", "--x");
        assertEquals(1024 * 10 + 1023, big.length());
        assertTrue(big == prop(d, "p49", "--x"), "값 전체가 var() 하나면 복사하지 않고 같은 문자열을 쓴다");
        assertEquals(big + " a", prop(d, "p0", "--y0"));
        long total = 0;
        for (int i = 0; i < 50; i++) {
            for (int k = 0; k < 20; k++) {
                String v = prop(d, "p" + i, "--y" + k);
                if (v != null) total += v.length();
            }
        }
        assertTrue(total <= StyleResolver.MAX_VAR_TOTAL, "레이아웃 한 번의 치환 글자 수는 예산 안: " + total);
        d.layout(320, 240);
        assertEquals(big + " a", prop(d, "p0", "--y0"), "예산은 레이아웃마다 되돌린다");
    }

    @Test
    void manyElementsShareALargeLiteralFallback() throws Exception {
        String lit = "x".repeat(16000);
        StringBuilder css = new StringBuilder("panel {");
        for (int i = 0; i < 20; i++) css.append(" --f").append(i).append(": var(--undef, ").append(lit).append(");");
        css.append(" --g: var(--u, var(--u2, ").append(lit).append(")); width: var(--undef, ").append(lit).append(") }");
        StringBuilder xml = new StringBuilder("<screen><style>").append(css).append("</style>");
        int n = 100;
        for (int i = 0; i < n; i++) xml.append("<panel id='p").append(i).append("'/>");
        UiDocument d = doc(xml.append("</screen>").toString());
        java.util.Set<String> distinct = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int i = 0; i < n; i++) {
            for (String key : new String[] {"--f0", "--f19", "--g", "width"}) {
                String v = prop(d, "p" + i, key);
                assertEquals(lit, v, "p" + i + " " + key);
                distinct.add(v);
            }
            for (int k = 0; k < 20; k++) distinct.add(prop(d, "p" + i, "--f" + k));
        }
        long total = 0;
        for (String v : distinct) total += v.length();
        assertTrue(total <= StyleResolver.MAX_VAR_TOTAL, "fallback 글을 요소마다 복사하지 않는다: " + total);
        assertTrue(prop(d, "p0", "--f0") == prop(d, "p" + (n - 1), "--f0"), "같은 선언의 fallback 은 같은 문자열");
        d.layout(320, 240);
        assertEquals(lit, prop(d, "p0", "--g"), "다음 레이아웃에서도 푼다");
    }

    @Test
    void undefinedReferenceWithoutFallbackMakesCustomPropertyInvalid() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                :root { --x: var(--nope); --y: var(--nope, var(--z, 4)) }
                label { color: var(--x, white); gap: var(--y) }
              </style>
              <label id='l' text='x'/>
            </screen>""");
        assertNull(prop(d, "l", "--x"));
        assertEquals("white", prop(d, "l", "color"));
        assertEquals("4", prop(d, "l", "gap"), "fallback 안의 var() 도 푼다");
    }

    @Test
    void customPropertyNamesAreCaseSensitive() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                :root { --mainColor: red; --maincolor: blue }
                #a { color: var(--mainColor) }
                #b { color: var(--maincolor) }
              </style>
              <label id='a' text='x'/>
              <label id='b' text='y'/>
              <label id='c' text='z' style='--Gap: 3; gap: var(--Gap); COLOR: #0F0'/>
            </screen>""");
        assertEquals("red", prop(d, "a", "color"));
        assertEquals("blue", prop(d, "b", "color"));
        assertEquals("3", prop(d, "c", "gap"), "인라인 style 의 --변수도 철자 그대로");
        assertEquals("#0F0", prop(d, "c", "color"), "일반 속성 이름은 그대로 대소문자 무시");
    }

    @Test
    void elementAndDocumentSettersKeepCustomPropertyCase() throws Exception {
        UiDocument d = doc("<screen><style>label { color: var(--Tint, white) }</style><label id='l' text='x'/></screen>");
        UiElement el = d.query("#l");
        el.setStyle("--Tint", "#123");
        d.layout(320, 240);
        assertEquals("#123", el.inlineStyle("--Tint"));
        assertNull(el.inlineStyle("--tint"));
        assertEquals("#123", prop(d, "l", "color"));
        el.setStyle("--Tint", null);
        d.setVariable("Tint", "#456");
        d.layout(320, 240);
        assertEquals("#456", d.variable("--Tint"));
        assertEquals("#456", prop(d, "l", "color"));
    }

    @Test
    void styleBindingKeepsCustomPropertyCase() throws Exception {
        UiDocument d = doc("<screen><style>panel { width: var(--Size, 1) }</style><panel id='p' style.--Size='{w}'/></screen>");
        d.setScriptData("w", 42.0);
        d.layout(320, 240);
        assertEquals("42", prop(d, "p", "width"));
    }
}
