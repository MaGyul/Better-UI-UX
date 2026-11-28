package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CSS3 2차 계획 8F 에서 고른 것: position: sticky, clip-path(inset/circle/ellipse), CSS 카운터. */
class Phase8FTest {
    private static UiDocument doc(String css, String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>" + css + "</style>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        assertEquals(List.of(), d.warnings());
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l.commands();
    }

    private static List<String> texts(UiDocument d) {
        return paint(d).stream().filter(x -> x instanceof DrawCommand.DrawText).map(x -> ((DrawCommand.DrawText) x).text()).toList();
    }

    // ---- sticky ----

    @Test
    void stickyHeaderStaysAtTheTopWhileTheListScrolls() throws Exception {
        String rows = "<label text='row'/>".repeat(40);
        UiDocument d = doc("scroll { width: 120; height: 60 } #head { position: sticky; top: 0; height: 12; width: fill; background: #202020 }",
                "<scroll id='s'><label text='intro'/><panel id='head'/>" + rows + "</scroll>");
        LayoutBox s = d.findById("s");
        assertEquals(s.y + 9, d.findById("head").y, "스크롤 전에는 제자리(intro 한 줄 아래)");
        for (int i = 0; i < 5; i++) d.mouseScrolled(s.x + 5, s.y + 5, -1);
        paint(d);
        assertEquals(s.y, d.findById("head").y, "스크롤해도 위에 붙어 있다");
        LayoutBox head = d.findById("head");
        assertEquals("head", d.hitTest(head.x + 3, head.y + 3).id(), "붙어 있는 자리에서 마우스가 맞는다");
        List<DrawCommand> c = paint(d);
        int headAt = -1, lastRow = -1;
        for (int i = 0; i < c.size(); i++) {
            if (c.get(i) instanceof DrawCommand.FillRect r && r.argb() == 0xFF202020) headAt = i;
            if (c.get(i) instanceof DrawCommand.DrawText t && t.text().equals("row")) lastRow = i;
        }
        assertTrue(headAt > lastRow, "지나가는 행들 위에 그려진다");
    }

    @Test
    void stickyBottomAndOffset() throws Exception {
        String rows = "<label text='row'/>".repeat(40);
        UiDocument d = doc("scroll { width: 120; height: 60 } #foot { position: sticky; bottom: 2; height: 10; width: fill } #top { position: sticky; top: 4; height: 6; width: fill }",
                "<scroll id='s'><panel id='top'/>" + rows + "<panel id='foot'/></scroll>");
        LayoutBox s = d.findById("s");
        assertEquals(s.y + 60 - 10 - 2, d.findById("foot").y, "맨 아래 요소가 보이는 영역 아래쪽에 붙는다");
        assertEquals(s.y + 4, d.findById("top").y, "top: 4 만큼 떨어져서");
        for (int i = 0; i < 100; i++) d.mouseScrolled(s.x + 5, s.y + 5, -1);
        paint(d);
        assertEquals(s.y + 4, d.findById("top").y);
        assertEquals(s.y + 60 - 10 - 2, d.findById("foot").y, "끝까지 내려도 제자리(원래 위치)");
    }

    // ---- clip-path ----

    @Test
    void clipPathInsetClipsTheBoxAndItsChildren() throws Exception {
        UiDocument d = doc("#a { width: 100; height: 60; background: #FF0000; clip-path: inset(10px 20px) } #k { width: 100; height: 60; background: #00FF00 }",
                "<panel id='a'><panel id='k'/></panel>");
        List<DrawCommand> c = paint(d);
        assertEquals(new DrawCommand.PushClip(20, 10, 60, 40), c.get(0), "위아래 10, 좌우 20 을 잘라 낸 영역");
        assertTrue(c.stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "자식도 같은 클립 안에서");
        assertEquals(c.stream().filter(x -> x instanceof DrawCommand.PushClip).count(), c.stream().filter(x -> x instanceof DrawCommand.PopClip).count());
        UiDocument gone = doc("#a { width: 100; height: 60; background: #FF0000; clip-path: inset(50%) }", "<panel id='a'/>");
        assertTrue(paint(gone).stream().noneMatch(x -> x instanceof DrawCommand.FillRect), "다 잘라 내면 아무것도 그리지 않는다");
    }

    @Test
    void clipPathCircleAndEllipseBecomeBandsInsideTheShape() throws Exception {
        UiDocument d = doc("#a { width: 80; height: 80; background: #FF0000; clip-path: circle(40px at 50% 50%) }", "<panel id='a'/>");
        List<DrawCommand.PushClip> clips = paint(d).stream().filter(x -> x instanceof DrawCommand.PushClip).map(x -> (DrawCommand.PushClip) x).toList();
        assertTrue(clips.size() > 4 && clips.size() <= 12, "띠 수: " + clips.size());
        for (DrawCommand.PushClip p : clips) {
            for (int[] corner : new int[][] {{p.x(), p.y()}, {p.x() + p.w(), p.y()}, {p.x(), p.y() + p.h()}, {p.x() + p.w(), p.y() + p.h()}}) {
                double dx = corner[0] - 40, dy = corner[1] - 40;
                assertTrue(dx * dx + dy * dy <= 40 * 40 + 80, "띠가 원 밖으로 나가면 안 된다: " + p);
            }
        }
        DrawCommand.PushClip widest = clips.stream().max((p, q) -> p.w() - q.w()).orElseThrow();
        assertTrue(widest.w() >= 70, "가운데 띠는 거의 지름만큼 넓다: " + widest);
        UiDocument e = doc("#a { width: 100; height: 40; background: #FF0000; clip-path: ellipse(closest-side closest-side) }", "<panel id='a'/>");
        List<DrawCommand.PushClip> ec = paint(e).stream().filter(x -> x instanceof DrawCommand.PushClip).map(x -> (DrawCommand.PushClip) x).toList();
        assertTrue(ec.stream().anyMatch(p -> p.w() >= 90) && ec.stream().allMatch(p -> p.y() >= 0 && p.y() + p.h() <= 40), "타원: " + ec);
    }

    @Test
    void clippedBoxDoesNotHideWhatIsBelowIt() throws Exception {
        UiDocument d = doc("#u { position: absolute; left: 0; top: 0; width: 20; height: 20; background: #00FF00 }"
                + " #top { position: absolute; left: 0; top: 0; width: 300; height: 200; background: #000000; clip-path: circle(50px) }", "<panel id='u'/><panel id='top'/>");
        assertTrue(paint(d).stream().anyMatch(x -> x instanceof DrawCommand.FillRect r && r.argb() == 0xFF00FF00), "잘린 덮개는 가리개가 아니다");
    }

    // ---- 카운터 ----

    @Test
    void countersNumberItems() throws Exception {
        UiDocument d = doc("column { counter-reset: item } label { counter-increment: item } label::before { content: counter(item) '. ' }",
                "<column><label text='a'/><label text='b'/><label text='c'/></column>");
        assertEquals(List.of("1. a", "2. b", "3. c"), texts(d));
    }

    @Test
    void counterStylesStartValuesAndSteps() throws Exception {
        UiDocument d = doc("column { counter-reset: n 4 } label { counter-increment: n 2 } label::before { content: counter(n, upper-roman) ') ' }"
                + " #z::before { content: counter(n, lower-alpha) counter(n, decimal-leading-zero) }",
                "<column><label text='a'/><label text='b'/><label id='z' text='!'/></column>");
        assertEquals(List.of("VI) a", "VIII) b", "j10!"), texts(d));
    }

    @Test
    void nestedCountersJoinWithCounters() throws Exception {
        UiDocument d = doc(".list { counter-reset: sec } .item { counter-increment: sec } .item > label::before { content: counters(sec, '.') ' ' }",
                "<column class='list'><column class='item'><label text='A'/><column class='list'><column class='item'><label text='A1'/></column>"
                        + "<column class='item'><label text='A2'/></column></column></column><column class='item'><label text='B'/></column></column>");
        assertEquals(List.of("1 A", "1.1 A1", "1.2 A2", "2 B"), texts(d));
    }

    @Test
    void countersRestartOnRelayoutAndCounterSetOverrides() throws Exception {
        UiDocument d = doc("label { counter-increment: n } label::before { content: counter(n) ':' } #j { counter-set: n 10 }",
                "<column><label text='a'/><label id='j' text='b'/><label text='c'/></column>");
        assertEquals(List.of("1:a", "10:b", "11:c"), texts(d));
        d.layout(300, 200);
        assertEquals(List.of("1:a", "10:b", "11:c"), texts(d), "다시 배치해도 처음부터 센다");
    }

    @Test
    void known() {
        for (String p : List.of("clip-path", "counter-reset", "counter-increment", "counter-set")) assertTrue(Stylesheet.KNOWN_PROPS.contains(p), p);
        assertArrayEquals(new String[] {"i", "iv", "ix", "xl", "mcmxciv"}, new String[] {
            dev.magyul.betteruiux.core.style.ContentValue.eval("counter(x, lower-roman)", null, counter(1)),
            dev.magyul.betteruiux.core.style.ContentValue.eval("counter(x, lower-roman)", null, counter(4)),
            dev.magyul.betteruiux.core.style.ContentValue.eval("counter(x, lower-roman)", null, counter(9)),
            dev.magyul.betteruiux.core.style.ContentValue.eval("counter(x, lower-roman)", null, counter(40)),
            dev.magyul.betteruiux.core.style.ContentValue.eval("counter(x, lower-roman)", null, counter(1994))});
    }

    private static dev.magyul.betteruiux.core.style.Counters counter(int value) throws RuntimeException {
        try {
            UiDocument d = UiDocument.parse("<screen><style>#a { counter-set: x " + value + " }</style><panel id='a'/></screen>", new FixedMetrics());
            d.layout(10, 10);
            dev.magyul.betteruiux.core.style.Counters c = new dev.magyul.betteruiux.core.style.Counters();
            c.enter(d.findById("a"));
            return c;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
