package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class UiAnimationIntegrationTest {
    /** 테스트가 시간을 직접 움직이는 시계. */
    private static final class ManualClock implements UiClock {
        long now;

        @Override public long nowMillis() { return now; }
    }

    private final ManualClock clock = new ManualClock();

    private UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.setClock(clock);
        d.layout(200, 100);
        return d;
    }

    private List<DrawCommand> paint(UiDocument d, long t, int mx, int my) {
        clock.now = t;
        DrawList l = new DrawList();
        d.paint(l, mx, my);
        return l.commands();
    }

    private static int textColor(List<DrawCommand> c, String text) {
        return c.stream().filter(x -> x instanceof DrawCommand.DrawText t && t.text().equals(text))
                .map(x -> ((DrawCommand.DrawText) x).argb()).findFirst().orElseThrow();
    }

    // ---- transition ----

    @Test
    void hoverTransitionInterpolatesColorOverTime() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                button { background: #000000FF; transition: background 200ms linear }
                button:hover { background: #FFFFFFFF }
              </style>
              <button id='b' text='x' width='40' height='20'/>
            </screen>""");
        var b = d.query("#b");
        int hx = b.x() + 2, hy = b.y() + 2;
        DrawCommand.FillRect black = new DrawCommand.FillRect(b.x(), b.y(), b.width(), b.height(), 0xFF000000);

        assertTrue(paint(d, 0, -1, -1).contains(black), "첫 프레임은 전환 없이 기본값");
        assertTrue(paint(d, 100, hx, hy).contains(black), "호버 직후(경과 0)는 아직 시작 색");
        assertTrue(paint(d, 200, hx, hy).contains(
                new DrawCommand.FillRect(b.x(), b.y(), b.width(), b.height(), 0xFF808080)), "100ms 경과 = 중간 색");
        assertTrue(paint(d, 400, hx, hy).contains(
                new DrawCommand.FillRect(b.x(), b.y(), b.width(), b.height(), 0xFFFFFFFF)), "전환 완료");

        paint(d, 500, -1, -1);   // 호버 해제 → 흰색에서 검정으로 되돌아가기 시작
        assertTrue(paint(d, 600, -1, -1).contains(
                new DrawCommand.FillRect(b.x(), b.y(), b.width(), b.height(), 0xFF808080)));
    }

    @Test
    void transitionStartsFromCurrentValueWhenInterrupted() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                label { transition: opacity 100ms linear }
                label:hover { opacity: 0 }
              </style>
              <label id='l' text='hello' width='60' height='20'/>
            </screen>""");
        var l = d.query("#l");
        paint(d, 0, -1, -1);
        paint(d, 10, l.x() + 1, l.y() + 1);                                   // 호버 시작(1 → 0)
        assertEquals(0x80FFFFFF, textColor(paint(d, 60, l.x() + 1, l.y() + 1), "hello"), "절반(0.5)");
        paint(d, 60, -1, -1);                                                 // 절반에서 호버 해제
        int c = textColor(paint(d, 110, -1, -1), "hello");                    // 0.5 → 1 로 50ms 진행 = 0.75
        assertEquals(0xBFFFFFFF, c);
    }

    // ---- @keyframes ----

    @Test
    void keyframeAnimationRunsThenReleasesWithoutFill() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                @keyframes fade { from { opacity: 0 } to { opacity: 1 } }
                label { animation: fade 1s linear }
              </style>
              <label id='l' text='hello'/>
            </screen>""");
        assertEquals(0x00FFFFFF, textColor(paint(d, 0, -1, -1), "hello"));
        assertEquals(0x80FFFFFF, textColor(paint(d, 500, -1, -1), "hello"));
        assertEquals(0xFFFFFFFF, textColor(paint(d, 1500, -1, -1), "hello"), "끝난 뒤(fill 없음)는 원래 스타일");
    }

    @Test
    void infiniteAlternateAnimationLoopsAndUnknownKeyframesAreIgnored() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                @keyframes blink { from { opacity: 0 } to { opacity: 1 } }
                .a { animation: blink 1s linear infinite alternate }
                .b { animation: nothere 1s linear }
              </style>
              <label id='a' class='a' text='A'/>
              <label id='b' class='b' text='B' y='20'/>
            </screen>""");
        paint(d, 0, -1, -1);
        List<DrawCommand> c = paint(d, 1250, -1, -1);     // 두 번째 반복(역방향)의 25% → 진행도 0.75
        assertEquals(0xBFFFFFFF, textColor(c, "A"));
        assertEquals(0xFFFFFFFF, textColor(c, "B"), "없는 @keyframes 이름은 무시");
    }

    @Test
    void changingAnimationValueRestartsIt() throws Exception {
        UiDocument d = doc("""
            <screen>
              <style>
                @keyframes fade { from { opacity: 0 } to { opacity: 1 } }
                label { animation: fade 1s linear }
              </style>
              <label id='l' text='hello'/>
            </screen>""");
        paint(d, 0, -1, -1);
        paint(d, 800, -1, -1);
        d.query("#l").setStyle("animation", "fade 2s linear");           // 다른 값 → 처음부터 다시
        assertEquals(0x00FFFFFF, textColor(paint(d, 900, -1, -1), "hello"));
        assertEquals(0x80FFFFFF, textColor(paint(d, 1900, -1, -1), "hello"));
    }

    // ---- transform / opacity ----

    @Test
    void transformStylesBecomePushPopTransformAroundBoxAndChildren() throws Exception {
        UiDocument d = doc("<screen><panel width='20' height='10' style='scale: 2; translate-x: 5; rotate: 90'>"
                + "<panel width='20' height='10' style='background: #FFFFFFFF'/></panel></screen>");   // 변환 뒤에도 화면에 걸치는 크기(화면 밖이면 그리지 않는다)
        List<DrawCommand> c = paint(d, 0, -1, -1);
        assertEquals(new DrawCommand.PushTransform(5, 0, 2, 90, 10, 5), c.get(0));
        assertTrue(c.get(1) instanceof DrawCommand.FillRect, "자식도 변환 안에서 그려진다");
        assertEquals(new DrawCommand.PopTransform(), c.get(c.size() - 2), "마지막은 포인터 모양 요청(RequestCursor), 그 앞이 변환 해제");
        assertTrue(c.get(c.size() - 1) instanceof DrawCommand.RequestCursor);
        assertFalse(paint(d, 0, -1, -1).isEmpty());
    }

    @Test
    void opacityIsInheritedMultiplicatively() throws Exception {
        UiDocument d = doc("<screen><panel width='10' height='10' style='opacity: 0.5; background: #FFFFFFFF'>"
                + "<panel width='5' height='5' style='opacity: 0.5; background: #FFFFFFFF'/></panel></screen>");
        List<DrawCommand> c = paint(d, 0, -1, -1);
        assertEquals(0x80FFFFFF, ((DrawCommand.FillRect) c.get(0)).argb());
        assertEquals(0x40FFFFFF, ((DrawCommand.FillRect) c.get(1)).argb(), "0.5 × 0.5 = 0.25");
    }

    // ---- Java API ----

    @Test
    void imperativeAnimationRunsCommitsFinalStateAndCallsOnFinish() throws Exception {
        UiDocument d = doc("<screen><label id='l' text='hello'/></screen>");
        var l = d.query("#l");
        AtomicBoolean finished = new AtomicBoolean();
        paint(d, 0, -1, -1);
        var handle = l.animate().from("opacity", 1).to("opacity", 0).duration(200).easing("linear")
                .onFinish(() -> finished.set(true)).play();
        assertTrue(handle.isRunning());
        assertEquals(0x80FFFFFF, textColor(paint(d, 100, -1, -1), "hello"));
        assertFalse(finished.get());

        assertEquals(0x00FFFFFF, textColor(paint(d, 300, -1, -1), "hello"));
        assertTrue(finished.get());
        assertFalse(handle.isRunning());
        assertEquals("0", d.findById("l").node.animatedStyle().get("opacity"), "끝 상태가 애니메이션 층에 확정");
        assertEquals(null, l.attr("style"), "작성자의 인라인 스타일은 건드리지 않는다");
        assertEquals(0x00FFFFFF, textColor(paint(d, 400, -1, -1), "hello"), "끝난 뒤에도 유지");
    }

    @Test
    void cancelledAnimationDoesNotCommitAndNewOneReplacesOldOnSameProperty() throws Exception {
        UiDocument d = doc("<screen><label id='l' text='hello'/></screen>");
        var l = d.query("#l");
        paint(d, 0, -1, -1);
        var first = l.animate().to("opacity", 0).duration(100).play();
        first.cancel();
        paint(d, 500, -1, -1);
        assertEquals(null, l.attr("style"), "취소된 애니메이션은 확정되지 않는다");

        var a = l.animate().to("opacity", 0).duration(1000).play();
        var b = l.animate().to("opacity", 0.5).duration(1000).play();
        assertFalse(a.isRunning(), "같은 속성의 이전 애니메이션은 대체된다");
        assertTrue(b.isRunning());
    }

    @Test
    void animationEndingOnTheCurrentValueLeavesStateRulesWorking() throws Exception {
        UiDocument d = doc("<screen><style>#b:hover { scale: 2 } #c { background: #000000FF } #c:hover { background: #808080FF }</style>"
                + "<panel id='b' x='0' y='0' width='20' height='20'/><panel id='c' x='0' y='30' width='20' height='20'/></screen>");
        var b = d.query("#b");
        var c = d.query("#c");
        paint(d, 0, -1, -1);
        b.animate().from("scale", 1.25).to("scale", 1).duration(100).play();     // 데모의 hello 버튼과 같은 모양
        c.animate().from("background", "#FFFFFFFF").to("background", "#000000FF").duration(100).play();
        paint(d, 200, -1, -1);
        assertEquals(null, b.attr("style"), "끝 값이 이미 그 요소의 값이면 인라인에 적지 않는다");
        assertEquals(null, c.attr("style"));
        paint(d, 300, 5, 5);
        assertEquals("2", d.findById("b").effective(true, false).get("scale"), ":hover 규칙이 계속 듣는다");
        var cb = d.findById("c");
        assertTrue(paint(d, 400, 5, 35).contains(new DrawCommand.FillRect(cb.x, cb.y, cb.w, cb.h, 0xFF808080)));
    }

    /** 끝 값은 상태 규칙을 막지 않는다: 입장 애니메이션 뒤에도 :hover 가 듣는다(F5e 최종 검토 2). */
    @Test
    void committedEndValuesDoNotBeatStateRules() throws Exception {
        UiDocument d = doc("<screen><style>#p { height: 40 } #p:hover { height: 60 } "
                + "#c { background: #000000FF } #c:hover { background: #808080FF }</style>"
                + "<panel id='p' x='0' y='0' width='20'/><panel id='c' x='0' y='70' width='20' height='20'/></screen>");
        var p = d.query("#p");
        var c = d.query("#c");
        paint(d, 0, -1, -1);
        p.animate().from("height", 0).to("height", 40).duration(100).play();      // 입장 애니메이션
        c.animate().from("background", "#FFFFFFFF").to("background", "#202020FF").duration(100).play();
        paint(d, 0, -1, -1);
        paint(d, 200, -1, -1);
        paint(d, 250, -1, -1);
        assertEquals(40, d.findById("p").h);
        assertEquals(null, p.attr("style"));
        paint(d, 300, 5, 5);
        paint(d, 350, 5, 5);
        assertEquals(60, d.findById("p").h, ":hover 가 레이아웃 속성의 끝 값을 이긴다");
        var cb = d.findById("c");
        assertTrue(paint(d, 400, 5, 75).contains(new DrawCommand.FillRect(cb.x, cb.y, cb.w, cb.h, 0xFF808080)),
                ":hover 가 그리기 속성의 끝 값을 이긴다");
        assertTrue(paint(d, 450, -1, -1).contains(new DrawCommand.FillRect(cb.x, cb.y, cb.w, cb.h, 0xFF202020)),
                "벗어나면 끝 값이 다시 보인다(시트의 보통 규칙 위)");
        paint(d, 500, -1, -1);
        assertEquals(40, d.findById("p").h);
    }

    @Test
    void committedEndValueSitsAboveNormalRulesButBelowInlineAndImportant() throws Exception {
        UiDocument d = doc("<screen><style>#a { width: 10 } #b { width: 10 !important }</style>"
                + "<panel id='a' x='0' y='0' height='5'/><panel id='b' x='0' y='10' height='5'/>"
                + "<panel id='c' x='0' y='20' height='5' style='width: 10'/></screen>");
        paint(d, 0, -1, -1);
        for (String id : new String[] {"#a", "#b", "#c"}) d.query(id).animate().to("width", 30).duration(100).play();
        paint(d, 0, -1, -1);
        paint(d, 200, -1, -1);
        paint(d, 250, -1, -1);
        assertEquals(30, d.findById("a").w, "시트의 보통 규칙 위");
        assertEquals(10, d.findById("b").w, "시트의 !important 아래");
        assertEquals(30, d.findById("c").w, "인라인에 이미 있던 속성은 인라인 값을 바꿔 끝 값이 유지된다");
        assertEquals("30", d.query("#c").inlineStyle("width"));
        var a = d.query("#a");
        a.setStyle("width", "15");
        paint(d, 300, -1, -1);
        assertEquals(15, d.findById("a").w, "작성자의 인라인 스타일이 끝 값을 이긴다");
        a.setStyle("width", null);
        paint(d, 350, -1, -1);
        assertEquals(10, d.findById("a").w, "인라인을 지우면 시트 값으로 돌아간다(끝 값이 되살아나지 않는다)");
    }

    @Test
    void committedEndValueBeatsInlineAliasAndLonghandOfTheSameProperty() throws Exception {
        // 인라인이 같은 값을 별칭(background-color)이나 롱핸드(padding-left, border-width)로 적었으면 끝 값을 인라인에 적어야 한다
        // (애니메이션 층에 적으면 인라인 선언이 그 위에 덮여 끝 값이 되돌아간다)
        UiDocument d = doc("<screen>"
                + "<panel id='c' x='0' y='0' width='10' height='5' style='background-color: #000000FF'/>"
                + "<panel id='p' x='0' y='10' width='60' height='30' style='padding-left: 4'/>"
                + "<panel id='b' x='0' y='50' width='10' height='5' style='border-width: 1'/></screen>");
        paint(d, 0, -1, -1);
        d.query("#c").animate().to("background", "#FFFFFFFF").duration(100).play();
        d.query("#p").animate().to("padding", "10").duration(100).play();
        d.query("#b").animate().to("border", "3").duration(100).play();
        paint(d, 0, -1, -1);
        paint(d, 200, -1, -1);
        paint(d, 250, -1, -1);
        assertEquals("#FFFFFFFF", d.query("#c").style("background").toUpperCase(), "background-color 인라인이 끝 값을 덮지 않는다");
        assertEquals(null, d.query("#c").inlineStyle("background-color"), "별칭은 하나로 합친다");
        assertEquals("10", d.query("#p").style("padding"), "padding-left 인라인이 끝 값의 왼쪽을 되돌리지 않는다");
        assertEquals("3", d.query("#b").style("border"), "border-width 인라인이 끝 값을 덮지 않는다");
    }

    @Test
    void clearingAnAliasOrLonghandDropsTheCommittedEndValueItReplaces() throws Exception {
        UiDocument d = doc("<screen><style>#c { background: #FF0000FF } #b { border: 2 }</style>"
                + "<panel id='c' x='0' y='0' width='10' height='5'/>"
                + "<panel id='b' x='0' y='10' width='10' height='5'/></screen>");
        paint(d, 0, -1, -1);
        d.query("#c").animate().to("background", "#FFFFFFFF").duration(100).play();
        d.query("#b").animate().to("border", "5").duration(100).play();
        paint(d, 0, -1, -1);
        paint(d, 200, -1, -1);
        paint(d, 250, -1, -1);
        assertEquals("#FFFFFFFF", d.query("#c").style("background").toUpperCase());
        assertEquals("5", d.query("#b").style("border"));
        var c = d.query("#c");
        c.setStyle("background-color", "#00FF00FF");
        c.setStyle("background-color", null);
        var b = d.query("#b");
        b.setStyle("border-width", "1");
        b.setStyle("border-width", null);
        paint(d, 300, -1, -1);
        assertEquals("#FF0000FF", c.style("background").toUpperCase(), "별칭으로 지워도 시트 값으로 돌아간다(끝 값이 되살아나지 않는다)");
        assertEquals("2", b.style("border"), "border-width 로 지워도 시트 값으로 돌아간다");
    }

    @Test
    void longhandWrittenAfterACommittedShorthandKeepsTheOtherSides() throws Exception {
        UiDocument d = doc("<screen><style>#p { padding: 2 }</style><panel id='p' x='0' y='0' width='60' height='30'/></screen>");
        paint(d, 0, -1, -1);
        var p = d.query("#p");
        p.animate().to("padding", "10").duration(100).play();
        paint(d, 0, -1, -1);
        paint(d, 200, -1, -1);
        paint(d, 250, -1, -1);
        p.setStyle("padding-left", "4");
        paint(d, 300, -1, -1);
        assertEquals("10 10 10 4", p.style("padding"), "한 변 롱핸드는 그 변만 바꾼다");
    }

    @Test
    void replacingTheWholeStyleAttributeDropsCommittedEndValues() throws Exception {
        UiDocument d = doc("<screen><style>#a, #b { width: 10 }</style>"
                + "<panel id='a' x='0' y='0' height='5'/><panel id='b' x='0' y='10' height='5' style='height: 5'/></screen>");
        paint(d, 0, -1, -1);
        for (String id : new String[] {"#a", "#b"}) d.query(id).animate().to("width", 30).duration(100).play();
        paint(d, 0, -1, -1);
        paint(d, 200, -1, -1);
        paint(d, 250, -1, -1);
        assertEquals(30, d.findById("a").w);
        assertEquals(30, d.findById("b").w);
        d.query("#a").setAttr("style", null);              // style 이 없던 요소에서 지우기(스크립트의 style.cssText = '')
        d.query("#b").setAttr("style", "height: 6");       // 통째로 바꾸기(setAttribute('style', ...))
        paint(d, 300, -1, -1);
        assertEquals(10, d.findById("a").w, "style 을 지우면 시트 값으로 돌아간다");
        assertEquals(10, d.findById("b").w, "style 을 바꾸면 끝 값도 없어진다");
    }

    @Test
    void animateValidatesProperties() throws Exception {
        UiDocument d = doc("<screen><label id='l' text='x'/></screen>");
        var l = d.query("#l");
        assertThrows(IllegalArgumentException.class, () -> l.animate().to("display", 10));
        assertThrows(IllegalStateException.class, () -> l.animate().play());
    }
}
