package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import org.junit.jupiter.api.Test;

/** 화면 닫힘 애니메이션(docs/close-anim-plan.md): 켜지는 조건, closing 표시, 마감 시각. */
class CloseAnimationTest {
    private final long[] now = {1000};

    private UiDocument doc(String rootAttrs, String css, String body) throws Exception {
        String style = css == null ? "" : "<style>" + css + "</style>";
        UiDocument d = UiDocument.parse("<screen" + rootAttrs + ">" + style + body + "</screen>", new FixedMetrics());
        d.setClock(() -> now[0]);
        d.layout(400, 300);
        paint(d);
        return d;
    }

    private static void paint(UiDocument d) { d.paint(new DrawList(), -1, -1); }

    private static final String KEYFRAMES = "@keyframes out { from { opacity: 1 } to { opacity: 0 } }";

    @Test
    void offWithoutClosingRulesOrDelay() throws Exception {
        UiDocument d = doc("", ".p { opacity: 1 }", "<panel class=\"p\"/>");
        assertFalse(d.wantsCloseAnimation());
        assertFalse(d.beginClosing(), "규칙이 없으면 바로 닫는다");
        assertFalse(d.isClosing());
        assertNull(d.root().attr(UiDocument.CLOSING_ATTR));
    }

    @Test
    void closingRuleTurnsItOnAndMarksRoot() throws Exception {
        UiDocument d = doc("", KEYFRAMES + " screen[closing] .p { animation: out 200ms forwards; }", "<panel class=\"p\"/>");
        assertTrue(d.wantsCloseAnimation());
        assertTrue(d.beginClosing());
        assertTrue(d.isClosing());
        assertEquals("", d.root().attr(UiDocument.CLOSING_ATTR));
        assertTrue(d.beginClosing(), "두 번째 요청도 닫히는 중으로 본다");
    }

    @Test
    void waitsForKeyframesStartedByClosing() throws Exception {
        UiDocument d = doc("", KEYFRAMES + " screen[closing] .p { animation: out 200ms forwards; }",
                "<panel class=\"p\" width=\"50\" height=\"50\"/>");
        d.beginClosing();
        assertFalse(d.closingDone(), "그리기 전에는 닫지 않는다");
        paint(d);                                   // 닫힘 표시가 반영된 첫 프레임: 애니메이션이 시작되고 마감이 정해진다
        now[0] += 150;
        paint(d);
        assertFalse(d.closingDone());
        now[0] += 60;
        assertTrue(d.closingDone());
    }

    @Test
    void waitsForTransitions() throws Exception {
        UiDocument d = doc("", ".p { opacity: 1; transition: opacity 300ms 100ms } screen[closing] .p { opacity: 0 }",
                "<panel class=\"p\" width=\"50\" height=\"50\"/>");
        d.beginClosing();
        paint(d);
        now[0] += 390;
        paint(d);
        assertFalse(d.closingDone(), "지연 100ms + 300ms");
        now[0] += 20;
        assertTrue(d.closingDone());
    }

    @Test
    void noAnimationClosesAfterOneFrame() throws Exception {
        UiDocument d = doc("", "screen[closing] .p { opacity: 0 }", "<panel class=\"p\" width=\"50\" height=\"50\"/>");
        d.beginClosing();
        assertFalse(d.closingDone());
        paint(d);
        assertTrue(d.closingDone(), "도는 애니메이션이 없으면 한 프레임 뒤 닫는다");
    }

    @Test
    void ignoresInfiniteAnimations() throws Exception {
        UiDocument d = doc("", KEYFRAMES + " .spin { animation: out 500ms infinite } screen[closing] .p { opacity: 0 }",
                "<panel class=\"spin\" width=\"20\" height=\"20\"/><panel class=\"p\" width=\"50\" height=\"50\"/>");
        d.beginClosing();
        paint(d);
        assertTrue(d.closingDone(), "무한 반복은 기다리지 않는다");
    }

    @Test
    void cappedAtAutoMax() throws Exception {
        UiDocument d = doc("", KEYFRAMES + " screen[closing] .p { animation: out 10s forwards; }",
                "<panel class=\"p\" width=\"50\" height=\"50\"/>");
        d.beginClosing();
        paint(d);
        now[0] += UiDocument.CLOSE_AUTO_MAX_MS - 1;
        assertFalse(d.closingDone());
        now[0] += 1;
        assertTrue(d.closingDone());
    }

    @Test
    void explicitCloseDelay() throws Exception {
        UiDocument d = doc(" close-delay=\"250ms\"", null, "<panel/>");
        assertTrue(d.wantsCloseAnimation(), "close-delay 만으로 켜진다");
        d.beginClosing();
        paint(d);
        now[0] += 249;
        assertFalse(d.closingDone());
        now[0] += 1;
        assertTrue(d.closingDone());
    }

    @Test
    void closeDelayNoneTurnsItOff() throws Exception {
        UiDocument d = doc(" close-delay=\"none\"", "screen[closing] .p { opacity: 0 }", "<panel class=\"p\"/>");
        assertFalse(d.wantsCloseAnimation());
        UiDocument zero = doc(" close-delay=\"0\"", "screen[closing] .p { opacity: 0 }", "<panel class=\"p\"/>");
        assertFalse(zero.wantsCloseAnimation());
    }

    @Test
    void unpaintedFallsBackToCapPlusGrace() throws Exception {
        UiDocument d = doc("", "screen[closing] .p { opacity: 0 }", "<panel class=\"p\"/>");
        d.beginClosing();
        now[0] += UiDocument.CLOSE_AUTO_MAX_MS + UiDocument.CLOSE_GRACE_MS - 1;
        assertFalse(d.closingDone());
        now[0] += 1;
        assertTrue(d.closingDone(), "그리기가 멈춰도 상한 + 여유 뒤에는 닫는다");
    }

    @Test
    void cancelRemovesMark() throws Exception {
        UiDocument d = doc("", "screen[closing] .p { opacity: 0 }", "<panel class=\"p\"/>");
        d.beginClosing();
        d.cancelClosing();
        assertFalse(d.isClosing());
        assertFalse(d.closingDone());
        assertNull(d.root().attr(UiDocument.CLOSING_ATTR));
    }
}
