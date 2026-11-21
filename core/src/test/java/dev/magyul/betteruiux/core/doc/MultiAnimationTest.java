package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import org.junit.jupiter.api.Test;

class MultiAnimationTest {
    private long now;

    private UiDocument doc(String style) throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>@keyframes slide { from { width: 100 } to { width: 200 } } "
                + "@keyframes tall { from { height: 10 } to { height: 50 } } #a { " + style + " }</style><panel id='a'/></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        return d;
    }

    private void frame(UiDocument d, long t) {
        now = t;
        d.paint(new DrawList(), -1, -1);
    }

    /** 마우스를 {@code (5,5)} 에 두고 그렸을 때 {@code #b} 의 배경이 {@code argb} 인지. */
    private boolean hoverPaints(UiDocument d, long t, int argb) {
        now = t;
        DrawList l = new DrawList();
        d.paint(l, 5, 5);
        var b = d.findById("b");
        return l.commands().contains(new dev.magyul.betteruiux.api.DrawCommand.FillRect(b.x, b.y, b.w, b.h, argb));
    }

    @Test
    void hoverAnimationSurvivesARelayoutWithoutRestarting() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>@keyframes glow { from { background: #000000FF } to { background: #C80000FF } } "
                + "#b { background: #000000FF } #b:hover { animation: glow 1000ms linear forwards }</style>"
                + "<panel id='b' x='0' y='0' width='20' height='20'/></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        hoverPaints(d, 0, 0xFF000000);
        assertTrue(hoverPaints(d, 500, 0xFF640000), "가운데쯤");
        d.layout(300, 200);                                   // 바인딩 변경 같은 다시 배치
        assertTrue(hoverPaints(d, 600, 0xFF780000), "다시 배치해도 이어서 돈다(처음부터 다시 시작하지 않는다)");
    }

    @Test
    void hoverTransitionStateSurvivesARelayout() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>#b { background: #000000FF } #b:hover { transition: background 1000ms linear } "
                + "#b.on:hover { background: #C80000FF }</style>"
                + "<panel id='b' x='0' y='0' width='20' height='20'/></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        assertTrue(hoverPaints(d, 0, 0xFF000000));
        now = 100;
        d.query("#b").addClass("on");                         // 클래스가 바뀌어 다시 배치된다
        assertTrue(hoverPaints(d, 100, 0xFF000000), "전환이 막 시작됐다");
        assertTrue(hoverPaints(d, 600, 0xFF640000), "다시 배치 뒤에도 :hover 규칙의 전환 상태가 남아 이어서 움직인다");
    }

    @Test
    void severalAnimationsRunTogether() throws Exception {
        UiDocument d = doc("animation: slide 100ms linear forwards, tall 200ms linear forwards;");
        frame(d, 0);
        frame(d, 50);
        assertEquals(150, d.findById("a").w);
        assertEquals(20, d.findById("a").h);
        frame(d, 100);
        assertEquals(200, d.findById("a").w);
        assertEquals(30, d.findById("a").h);
        frame(d, 200);
        assertEquals(200, d.findById("a").w, "forwards 라 끝값 유지");
        assertEquals(50, d.findById("a").h);
    }

    @Test
    void laterAnimationWinsOnTheSameProperty() throws Exception {
        UiDocument d = doc("animation: slide 100ms linear forwards, slide 100ms steps(1, jump-start) forwards;");
        frame(d, 0);
        frame(d, 10);
        assertEquals(200, d.findById("a").w, "뒤의 애니메이션(점프)이 덮어쓴다");
    }

    @Test
    void pausedFreezesAndResumesFromTheSamePoint() throws Exception {
        UiDocument d = doc("animation: slide 100ms linear forwards;");
        frame(d, 0);
        frame(d, 40);
        assertEquals(140, d.findById("a").w);
        d.query("#a").setStyle("animation-play-state", "paused");
        frame(d, 40);
        frame(d, 500);
        assertEquals(140, d.findById("a").w, "멈추면 시간이 흘러도 그대로");
        d.query("#a").setStyle("animation-play-state", "running");
        frame(d, 500);
        frame(d, 530);
        assertEquals(170, d.findById("a").w, "멈춘 자리(40ms)에서 30ms 더 진행");
    }

    /** 마우스를 {@code (5,5)} 에 두고 {@code t} 에 그린다. */
    private void hoverFrame(UiDocument d, long t) {
        now = t;
        d.paint(new DrawList(), 5, 5);
    }

    @Test
    void hoverOnlyLayoutAnimationStartsWithTheHoverAndStopsRelayoutingWhenDone() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>@keyframes grow { to { width: 100 } } "
                + "#b { width: 20 } #b:hover { animation: grow 1000ms linear forwards }</style>"
                + "<panel id='b' x='0' y='0' height='20'/></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        hoverFrame(d, 0);
        hoverFrame(d, 500);
        assertEquals(60, d.findById("b").w, ":hover 로 켠 width 애니메이션이 hover 때 시작해 다른 다시 배치 없이도 움직인다");
        hoverFrame(d, 1000);
        assertEquals(100, d.findById("b").w);
        var done = d.findById("b");
        hoverFrame(d, 1100);
        assertEquals(100, d.findById("b").w, "forwards 라 끝 값 유지");
        assertTrue(done == d.findById("b"), "끝난 뒤(forwards)에는 매 프레임 다시 배치하지 않는다");
    }

    @Test
    void delayedLayoutAnimationStartsAfterTheDelayWithoutAnotherRelayout() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>@keyframes grow { to { width: 100 } } "
                + "#b { width: 20 } #b:hover { animation: grow 1000ms linear 200ms }</style>"
                + "<panel id='b' x='0' y='0' height='20'/></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        hoverFrame(d, 0);
        assertEquals(20, d.findById("b").w, "지연 중");
        hoverFrame(d, 700);
        assertEquals(60, d.findById("b").w, "지연이 끝나면 다른 다시 배치 없이도 시작한다");
    }

    @Test
    void relayoutDropsAnimationStateOfRemovedNodesAndPseudoBoxes() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>.t { transition: width 100ms } "
                + "#box::before { content: 'x'; transition: width 100ms }</style>"
                + "<column><panel id='first' class='t' width='10' height='5'/><panel class='t' width='10' height='5'/></column>"
                + "<panel id='box' width='50' height='20'><panel width='5' height='5'/></panel></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        assertEquals(3, d.trackedAnimationNodes(), "두 .t 와 #box::before");
        d.layout(300, 200);
        d.layout(300, 200);
        assertEquals(3, d.trackedAnimationNodes(), "레이아웃마다 새로 만드는 ::before 상자의 상태가 쌓이지 않는다");
        d.query("#first").remove();
        d.layout(300, 200);
        assertEquals(2, d.trackedAnimationNodes(), "지운 요소의 상태는 다음 전체 레이아웃에서 버린다");
    }

    @Test
    void popoverRelayoutKeepsOnlyTheSecondPassesNodes() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>#in::before { content: 'x'; transition: width 100ms }</style>"
                + "<popover id='pop' open='true' width='40' height='20'>"
                + "<panel id='in' width='30' height='10'><panel width='5' height='5'/></panel></popover></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);                                   // popover 자리를 정하느라 한 번 더 배치한다
        assertEquals(1, d.trackedAnimationNodes(), "첫 패스에서 만든 ::before 상자의 상태는 남지 않는다");
    }
}
