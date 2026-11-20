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

/** {@code --변수} 와 {@code var()}: 순환·길이 상한(8.4-1), 이름 대소문자(8.4-2). */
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
