package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8A: 작은 것 모음(pointer-events, visibility, 롱핸드, font 숏핸드, 글자, accent-color, 스크롤 막대 …). */
class Phase8ATest {
    private long now;

    private UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        assertEquals(List.of(), d.warnings(), "경고 없이 읽혀야 한다");
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l.commands();
    }

    private static boolean fills(List<DrawCommand> c, int argb) {
        return c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == argb);
    }

    private static List<DrawCommand.DrawText> texts(List<DrawCommand> c) {
        return c.stream().filter(x -> x instanceof DrawCommand.DrawText).map(x -> (DrawCommand.DrawText) x).toList();
    }

    // ---- pointer-events / visibility ----

    @Test
    void pointerEventsNoneLetsClicksThroughToWhatIsBelow() throws Exception {
        UiDocument d = doc("<screen><style>#over { position: absolute; left: 0; top: 0; width: 100; height: 100; pointer-events: none; background: #FF000040 }"
                + " #k { pointer-events: auto; width: 10; height: 10 }</style>"
                + "<button id='b' text='go' width='60' height='20'/><panel id='over'><panel id='k' x='80' y='80'/></panel></screen>");
        assertEquals("b", d.hitTest(5, 5).id(), "겹친 장식 요소가 클릭을 막지 않는다");
        assertEquals("k", d.hitTest(85, 85).id(), "자식은 pointer-events: auto 로 되돌릴 수 있다");
        assertTrue(fills(paint(d), 0x40FF0000), "그리기는 그대로");
    }

    @Test
    void visibilityHiddenKeepsSpaceButDoesNotPaintOrReceiveInput() throws Exception {
        UiDocument d = doc("<screen><style>#h { visibility: hidden; background: #FF0000; width: 40; height: 20 } #v { visibility: visible; background: #00FF00; width: 5; height: 5 }"
                + " #n { background: #0000FF; width: 40; height: 20 }</style><row><panel id='h'><label text='hidden text'/><panel id='v'/></panel><panel id='n'/></row></screen>");
        List<DrawCommand> c = paint(d);
        assertFalse(fills(c, 0xFFFF0000), "숨긴 상자는 그리지 않는다");
        assertTrue(texts(c).isEmpty(), "글자도(상속)");
        assertTrue(fills(c, 0xFF00FF00), "visibility: visible 인 자식은 그린다");
        assertEquals(40, d.findById("n").x, "자리는 그대로 차지한다");
        LayoutBox hit = d.hitTest(20, 15);
        assertTrue(hit == null || !"h".equals(hit.id()), "숨긴 상자는 마우스 대상이 아니다");
    }

    // ---- 위젯 색 ----

    @Test
    void accentColorIsTheDefaultWidgetHighlightAndInherits() throws Exception {
        UiDocument d = doc("<screen><style>column { accent-color: #12AB34 } #p2 { bar-color: #AA00AA }</style><column>"
                + "<progress id='p' width='100' height='8' value='50' max='100'/><progress id='p2' width='100' height='8' value='50' max='100'/>"
                + "<checkbox id='c' checked='true'/></column></screen>");
        List<DrawCommand> c = paint(d);
        assertTrue(fills(c, 0xFF12AB34), "accent-color 로 채운다");
        assertTrue(fills(c, 0xFFAA00AA), "전용 속성이 있으면 그것이 우선");
        assertEquals(2, c.stream().filter(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF12AB34).count(), "진행 막대 하나 + 체크 표시");
    }

    @Test
    void scrollbarWidthAndColor() throws Exception {
        String rows = "<label text='row'/>".repeat(30);
        UiDocument thin = doc("<screen><style>scroll { width: 100; height: 50; scrollbar-width: thin; scrollbar-color: #FF0000 #00FF00 }</style><scroll id='s'>" + rows + "</scroll></screen>");
        List<DrawCommand> c = paint(thin);
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00 && r.w() == 2 && r.x() == 98), "바탕(굵기 2)");
        assertTrue(fills(c, 0xFFFF0000), "손잡이 색");
        UiDocument none = doc("<screen><style>scroll { width: 100; height: 50; scrollbar-width: none }</style><scroll id='s'><panel id='k' width='fill' height='500'/></scroll></screen>");
        assertEquals(100, none.findById("k").w, "막대가 없으면 자리도 비우지 않는다");
        assertTrue(none.mouseScrolled(10, 10, -1), "막대가 없어도 휠로는 스크롤된다");
        UiDocument auto = doc("<screen><style>scroll { width: 100; height: 50 }</style><scroll id='s'><panel id='k' width='fill' height='500'/></scroll></screen>");
        assertEquals(95, auto.findById("k").w, "기본 막대(4) + 1");
    }

    // ---- transition / animation 롱핸드 ----

    private static int bg(List<DrawCommand> c, LayoutBox b) {
        return c.stream().filter(x -> x instanceof DrawCommand.FillRect r && r.x() == b.x && r.y() == b.y && r.w() == b.w && r.h() == b.h)
                .map(x -> ((DrawCommand.FillRect) x).argb()).findFirst().orElseThrow();
    }

    @Test
    void transitionLonghandsBuildTheTransition() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 40; height: 20; background: #000000; transition-property: background; transition-duration: 200ms;"
                + " transition-timing-function: linear } #a:hover { background: #FFFFFF }</style><panel id='a'/></screen>");
        assertEquals("background 200ms linear", d.findById("a").style.get("transition"));
        LayoutBox a = d.findById("a");
        now = 0;
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        d.paint(l = new DrawList(), 5, 5);
        now = 100;
        d.paint(l = new DrawList(), 5, 5);
        assertEquals(0xFF808080, bg(l.commands(), a), "절반 지점");
    }

    @Test
    void longhandOverridesOnlyItsPartOfTheShorthandAndShorthandResetsEarlierLonghands() throws Exception {
        UiDocument d = doc("<screen><style>#a { transition: opacity 1s ease, background 2s; transition-delay: 100ms }"
                + " #b { transition-duration: 9s; transition: opacity 1s }"
                + " #c { animation: spin 1s linear infinite; animation-duration: 3s; animation-direction: alternate }"
                + " #e { animation-name: a, b; animation-duration: 1s, 2s; animation-iteration-count: infinite }"
                + " @keyframes spin { to { rotate: 360 } } @keyframes a { to { opacity: 0 } } @keyframes b { to { scale: 2 } }</style>"
                + "<panel id='a'/><panel id='b'/><panel id='c'/><panel id='e'/></screen>");
        assertEquals("opacity 1s ease 100ms, background 2s 100ms", d.findById("a").style.get("transition"));
        assertEquals("opacity 1s", d.findById("b").style.get("transition"), "뒤에 온 숏핸드가 앞의 롱핸드를 지운다");
        assertEquals("spin 3s linear infinite alternate", d.findById("c").style.get("animation"));
        assertEquals("a 1s infinite, b 2s infinite", d.findById("e").style.get("animation"));
    }

    @Test
    void hoverRuleCanChangeJustTheDuration() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 40; height: 20; background: #000000; transition: background 1000ms linear }"
                + " #a:hover { background: #FFFFFF; transition-duration: 100ms }</style><panel id='a'/></screen>");
        LayoutBox a = d.findById("a");
        now = 0;
        d.paint(new DrawList(), -1, -1);
        d.paint(new DrawList(), 5, 5);
        now = 50;
        DrawList l = new DrawList();
        d.paint(l, 5, 5);
        assertEquals(0xFF808080, bg(l.commands(), a), "호버 중에는 100ms 짜리 전환");
    }

    // ---- font 숏핸드 / 글자 ----

    @Test
    void fontShorthandExpands() throws Exception {
        UiDocument d = doc("<screen><style>#a { font: italic bold 16px/2 uniform, serif } #b { font-weight: bold; font: 12px default } #c { font: 700 10px alt }</style>"
                + "<label id='a' text='x'/><label id='b' text='x'/><label id='c' text='x'/></screen>");
        var a = d.findById("a").style;
        assertEquals("italic", a.get("font-style"));
        assertEquals("bold", a.get("font-weight"));
        assertEquals("16", a.get("font-size").replace("px", ""));
        assertEquals("2", a.get("line-height"));
        assertEquals("uniform, serif", a.get("font-family"));
        assertEquals("normal", d.findById("b").style.get("font-weight"), "숏핸드는 쓰지 않은 부분을 기본값으로 되돌린다");
        assertEquals("700", d.findById("c").style.get("font-weight"));
        assertEquals(32, d.findById("a").h, "줄 높이 2 x 16px");
    }

    @Test
    void textIndentMovesTheFirstLineAndNarrowsItsWrap() throws Exception {
        UiDocument d = doc("<screen><style>#p { width: 60; white-space: normal; text-indent: 12 }</style><label id='p' text='aaa bbb ccc ddd eee'/></screen>");
        List<DrawCommand.DrawText> t = texts(paint(d));
        assertEquals(12, t.get(0).x(), "첫 줄만 민다");
        assertEquals(0, t.get(1).x());
        assertEquals("aaa bbb", t.get(0).text(), "첫 줄은 (60-12)px 에 맞춰 나눈다(글자당 6px)");
        assertEquals("ccc ddd", t.get(1).text().trim().substring(0, 7));
    }

    @Test
    void wordBreakBreakAllFillsLinesByCharacter() throws Exception {
        UiDocument normal = doc("<screen><style>#p { width: 60; white-space: normal }</style><label id='p' text='ab cdefghij'/></screen>");
        UiDocument all = doc("<screen><style>#p { width: 60; white-space: normal; word-break: break-all }</style><label id='p' text='ab cdefghij'/></screen>");
        assertEquals(List.of("ab", "cdefghij"), texts(paint(normal)).stream().map(DrawCommand.DrawText::text).toList());
        assertEquals(List.of("ab cdefghi", "j"), texts(paint(all)).stream().map(DrawCommand.DrawText::text).toList(), "낱말 중간에서도 끊는다");
    }

    @Test
    void textDecorationColorAndStyle() throws Exception {
        UiDocument d = doc("<screen><style>#a { color: #FFFFFF; text-decoration: underline dashed #FF0000 } #b { text-decoration: underline; text-decoration-style: double;"
                + " text-decoration-color: #00FF00 }</style><column><label id='a' text='abcdefghij'/><label id='b' text='abcdefghij'/></column></screen>");
        var a = d.findById("a").style;
        assertEquals("underline", a.get("text-decoration"));
        assertEquals("dashed", a.get("text-decoration-style"));
        List<DrawCommand> c = paint(d);
        long red = c.stream().filter(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFFFF0000).count();
        assertEquals(12, red, "60px 를 3칸 긋고 2칸 띄우면 12 조각");
        assertEquals(2, c.stream().filter(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00).count(), "두 줄");
        assertNull(Stylesheet.lint("text-decoration", "underline dashed red"));
        assertNotNull(Stylesheet.lint("text-decoration", "underline sideways"));
    }

    @Test
    void textAlignJustifySpreadsWordsOnAllButTheLastLine() throws Exception {
        UiDocument d = doc("<screen><style>#p { width: 100; white-space: normal; text-align: justify }</style><label id='p' text='aa bb cc dd ee ff gg hh ii jj kk ll mm'/></screen>");
        List<DrawCommand.DrawText> t = texts(paint(d));
        assertEquals("aa", t.get(0).text(), "낱말을 따로 그린다");
        DrawCommand.DrawText lastOfFirstLine = t.stream().filter(x -> x.y() == t.get(0).y()).reduce((p, q) -> q).orElseThrow();
        assertEquals(100, lastOfFirstLine.x() + lastOfFirstLine.text().length() * 6, "첫 줄의 마지막 낱말이 오른쪽 끝에 닿는다");
        DrawCommand.DrawText last = t.get(t.size() - 1);
        assertTrue(last.text().contains(" ") || t.stream().filter(x -> x.y() == last.y()).count() == 1, "마지막 줄은 벌리지 않는다");
    }

    @Test
    void newPropertiesAreKnownAndValidated() {
        for (String p : List.of("pointer-events", "visibility", "accent-color", "scrollbar-color", "scrollbar-width", "transition-duration",
                "animation-fill-mode", "font", "text-indent", "word-break", "overflow-wrap", "text-decoration-color")) {
            assertTrue(Stylesheet.KNOWN_PROPS.contains(p), p);
        }
        assertNull(Stylesheet.lint("pointer-events", "none"));
        assertNotNull(Stylesheet.lint("pointer-events", "maybe"));
        assertNotNull(Stylesheet.lint("visibility", "gone"));
        assertNotNull(Stylesheet.lint("accent-color", "12px"));
        assertTrue(Stylesheet.valueSuggestions("visibility").contains("hidden"));
    }
}
