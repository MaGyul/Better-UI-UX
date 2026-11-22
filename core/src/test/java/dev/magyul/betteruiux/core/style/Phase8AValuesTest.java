package dev.magyul.betteruiux.core.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiKey;
import dev.magyul.betteruiux.core.layout.Colors;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8A: 단위, 색 함수, @media 확장, 선택자. */
class Phase8AValuesTest {
    @AfterEach
    void reset() {
        MediaQuery.setGuiScale(null);
        MediaQuery.setReducedMotion(null);
    }

    // ---- 단위 ----

    @Test
    void newUnits() {
        CssMath.Env env = new CssMath.Env(400, 200);
        assertEquals("12", CssMath.resolve("2ch", env), "ch = 6px");
        assertEquals("10", CssMath.resolve("2ex", env), "ex = 5px");
        assertEquals("40", CssMath.resolve("10svw", env));
        assertEquals("20", CssMath.resolve("10dvh", env));
        assertEquals("40", CssMath.resolve("10lvw", env));
        assertEquals("96", CssMath.resolve("1in", env));
        assertEquals("16", CssMath.resolve("1pc", env));
        assertEquals("30", CssMath.resolve("calc(2ch + 3ex + 3px)", env));
        assertNull(Stylesheet.lint("width", "3ch"));
        assertNull(Stylesheet.lint("height", "50dvh"));
    }

    // ---- 색 ----

    private static void near(int expected, int actual, int tolerance, String what) {
        for (int shift = 0; shift <= 24; shift += 8) {
            int e = expected >> shift & 255, a = actual >> shift & 255;
            assertTrue(Math.abs(e - a) <= tolerance, what + ": expected #" + Integer.toHexString(expected) + " but was #" + Integer.toHexString(actual));
        }
    }

    @Test
    void labFamilies() {
        near(0xFFFFFFFF, Colors.parse("lab(100 0 0)", 0), 1, "lab white");
        near(0xFF000000, Colors.parse("lab(0 0 0)", 0), 1, "lab black");
        near(0xFFFF0000, Colors.parse("lab(54.29 80.8 69.89)", 0), 3, "lab red");
        near(0xFF008000, Colors.parse("lch(46.28 67.98 134.38)", 0), 3, "lch green");
        near(0xFFFF0000, Colors.parse("oklab(0.628 0.2249 0.1258)", 0), 2, "oklab red");
        near(0xFF0000FF, Colors.parse("oklch(0.452 0.3132 264.05)", 0), 2, "oklch blue");
        near(0xFFFFFFFF, Colors.parse("oklch(100% 0 0)", 0), 1, "oklch white");
        near(0x80FF0000, Colors.parse("oklab(0.628 0.2249 0.1258 / 50%)", 0), 2, "알파");
        assertEquals(0x12345678, Colors.parse("lab(50 nope 0)", 0x12345678), "잘못된 값은 예비값");
    }

    @Test
    void colorMixAndLightDark() {
        assertEquals(0xFF800080, Colors.parse("color-mix(in srgb, red, blue)", 0));
        assertEquals(0xFFBF0040, Colors.parse("color-mix(in srgb, red 75%, blue)", 0));
        assertEquals(0xFFBF0040, Colors.parse("color-mix(in srgb, red, blue 25%)", 0));
        assertEquals(0xFF808080, Colors.parse("color-mix(in oklab, #000000 50%, #FFFFFF 50%)", 0), "색 공간 이름과 무관하게 sRGB 로 섞는다");
        assertEquals(0x80FF0000, Colors.parse("color-mix(in srgb, red 50%, transparent)", 0), "투명과 섞으면 색은 그대로, 알파만 준다");
        assertEquals(0xFF800080, Colors.parse("color-mix(in srgb, rgb(255, 0, 0), color-mix(in srgb, blue, blue))", 0), "중첩");
        assertEquals(0xFF112233, Colors.parse("light-dark(#FFFFFF, #112233)", 0), "어두운 테마 쪽");
        assertEquals(7, Colors.parse("color-mix(red, blue)", 7), "'in 색공간' 이 없으면 색이 아니다");
        assertNull(Stylesheet.lint("background-color", "color-mix(in srgb, red 30%, #00F)"));
    }

    // ---- @media ----

    @Test
    void mediaFeatures() {
        assertTrue(MediaQuery.parse("(hover: hover)").matches(100, 100));
        assertFalse(MediaQuery.parse("(hover: none)").matches(100, 100));
        assertTrue(MediaQuery.parse("(hover) and (pointer: fine)").matches(100, 100));
        assertFalse(MediaQuery.parse("(pointer: coarse)").matches(100, 100));
        assertTrue(MediaQuery.parse("(prefers-color-scheme: dark)").matches(100, 100));
        assertFalse(MediaQuery.parse("(prefers-reduced-motion: reduce)").matches(100, 100));
        assertTrue(MediaQuery.parse("(prefers-reduced-motion: no-preference)").matches(100, 100));
        MediaQuery.setReducedMotion(() -> true);
        assertTrue(MediaQuery.parse("(prefers-reduced-motion)").matches(100, 100));
        MediaQuery.setGuiScale(() -> 3);
        assertTrue(MediaQuery.parse("(min-gui-scale: 3)").matches(100, 100));
        assertFalse(MediaQuery.parse("(min-gui-scale: 4)").matches(100, 100));
        assertTrue(MediaQuery.parse("(max-gui-scale: 3) and (gui-scale: 3)").matches(100, 100));
        assertTrue(MediaQuery.parse("(gui-scale >= 2)").matches(100, 100));
        assertFalse(MediaQuery.parse("(made-up: yes)").matches(100, 100), "모르는 특성은 거짓");
    }

    @Test
    void mediaGuiScaleSwitchesRules() throws Exception {
        MediaQuery.setGuiScale(() -> 2);
        String xml = "<screen><style>#a { width: 10 } @media (min-gui-scale: 3) { #a { width: 30 } }</style><panel id='a' height='5'/></screen>";
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.layout(200, 100);
        assertEquals(10, d.findById("a").w);
        MediaQuery.setGuiScale(() -> 4);
        d.layout(200, 100);
        assertEquals(30, d.findById("a").w);
    }

    // ---- 선택자 ----

    private static List<String> ids(String xml, String selector) throws Exception {
        UiNode root = UiParser.parse(xml);
        Selector s = Selector.parse(selector);
        List<String> out = new ArrayList<>();
        collect(root, s, out);
        return out;
    }

    private static void collect(UiNode n, Selector s, List<String> out) {
        if (s.matches(n)) out.add(n.attr("id"));
        for (UiNode c : n.children()) collect(c, s, out);
    }

    @Test
    void nthChildOfSelector() throws Exception {
        String xml = "<row><panel id='a' class='x'/><label id='b'/><panel id='c' class='x'/><panel id='d'/><panel id='e' class='x'/><panel id='f' class='x'/></row>";
        assertEquals(List.of("a", "e"), ids(xml, ":nth-child(odd of .x)"));
        assertEquals(List.of("c"), ids(xml, "panel:nth-child(2 of .x)"));
        assertEquals(List.of("f"), ids(xml, ":nth-last-child(1 of .x)"));
        assertEquals(List.of("a", "c"), ids(xml, ":nth-child(-n+2 of .x)"));
        assertEquals(List.of("a", "c", "e"), ids(xml, "row > :nth-child(odd)"), "of 가 없으면 예전과 같다");
        assertThrows(IllegalArgumentException.class, () -> Selector.parse(":nth-child(2 of )"));
    }

    @Test
    void inputStatePseudoClasses() throws Exception {
        String xml = "<column><textfield id='a' placeholder='name'/><textfield id='b' placeholder='name' value='bo'/><textfield id='c' readonly='true'/>"
                + "<textfield id='d' required='true' enabled='false'/><checkbox id='e'/><label id='f'/></column>";
        assertEquals(List.of("a"), ids(xml, ":placeholder-shown"));
        assertEquals(List.of("a", "b"), ids(xml, ":read-write"));
        assertEquals(List.of("c", "d"), ids(xml, "textfield:read-only"));
        assertEquals(List.of("d"), ids(xml, ":required"));
        assertEquals(List.of("a", "b", "c", "e"), ids(xml, ":optional"));
    }

    /** {@code readonly}·{@code checked} 는 위젯과 같은 HTML 식으로 읽는다(결정 D9): {@code readonly=""}·{@code "readonly"} 도 참, textarea 도 글자 칸. */
    @Test
    void readOnlyAndCheckedUseTheHtmlRule() throws Exception {
        String xml = "<column><textfield id='a' readonly=''/><textfield id='b' readonly='readonly'/><textfield id='c' readonly='false'/>"
                + "<textarea id='d'/><textarea id='e' readonly='true'/></column>";
        assertEquals(List.of("c", "d"), ids(xml, ":read-write"));
        assertEquals(List.of("a", "b", "e"), ids(xml, ":is(textfield, textarea):read-only"));
        String boxes = "<column><checkbox id='a' checked=''/><checkbox id='b' checked='yes'/><checkbox id='c' checked=' FALSE '/><checkbox id='d'/></column>";
        assertEquals(List.of("a", "b"), ids(boxes, ":checked"));
        // required 도 폼 검사처럼 HTML 식이다: 전에는 required="" 인 칸을 폼은 필수로, :required 는 선택(:optional)으로 봤다
        String req = "<column><select id='a' required=''/><checkbox id='b' required='required'/><textfield id='c' required='FALSE'/><slider id='d'/></column>";
        assertEquals(List.of("a", "b"), ids(req, ":required"));
        assertEquals(List.of("c", "d"), ids(req, ":optional"));
    }

    /** 선택자는 실제 속성만 본다: 한쪽 바인딩({@code readonly="{locked}"}, {@code checked="{x}"})은 풀리지 않은 값이라 꺼짐이다(D9 + D11). 전에는 켜짐으로 셌다. */
    @Test
    void oneWayBoundFlagsAreOffForSelectors() throws Exception {
        String xml = "<column><textfield id='a' readonly='{locked}'/><textarea id='b' readonly='{t.x}'/><checkbox id='c' checked='{opt.on}'/></column>";
        assertEquals(List.of("a", "b"), ids(xml, ":read-write"));
        assertEquals(List.of(), ids(xml, ":checked"));
    }

    @Test
    void focusVisibleFollowsKeyboardFocusOnly() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>button { background: #000000 } button:focus-visible { background: #FF0000 } button:focus { color: #00FF00 }</style>"
                + "<column><button id='a' text='a' width='40' height='20'/><button id='b' text='b' width='40' height='20'/></column></screen>", new FixedMetrics());
        d.layout(200, 100);
        assertEquals(List.of(), d.warnings());
        var a = d.findById("a");
        java.util.function.Supplier<Boolean> red = () -> {
            dev.magyul.betteruiux.api.DrawList l = new dev.magyul.betteruiux.api.DrawList();
            d.paint(l, -1, -1);
            return l.commands().stream().anyMatch(c -> c instanceof dev.magyul.betteruiux.api.DrawCommand.FillRect r && r.argb() == 0xFFFF0000);
        };
        assertFalse(red.get());
        d.keyPressed(UiKey.TAB, false, false);
        assertTrue(red.get(), "Tab 으로 옮긴 포커스는 보인다");
        d.focus(null);
        d.focus(d.query("#a"));
        assertTrue(red.get(), "코드로 준 포커스는 직전 방식(키보드)을 따른다");
        d.mousePressed(a.x + 2, a.y + 2, 0);
        d.mouseReleased(a.x + 2, a.y + 2, 0);
        assertFalse(red.get(), "마우스로 누른 뒤에는 :focus-visible 이 아니다");
    }
}
