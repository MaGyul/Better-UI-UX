package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import org.junit.jupiter.api.Test;

/**
 * 컨테이너 화면의 덮개 층(screen-replace-plan 5.5·5.10, code-issues 8.5-33·8.5-36): 포인터를 잡는 덮개({@code capturesPointer}·{@code pointerBlocked}),
 * 미룬 덮개 그리기({@code setDeferredOverlays}·{@code paintOverlays}), 작성자 툴팁 판정, 바깥 누름의 popover 닫기.
 */
class DeferredOverlayTest {
    private long now = 1_000;

    private UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    private static DrawList paint(UiDocument d, int mx, int my) {
        DrawList l = new DrawList();
        d.paint(l, mx, my);
        return l;
    }

    private static DrawList overlays(UiDocument d) {
        DrawList l = new DrawList();
        d.paintOverlays(l);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().contains(t));
    }

    private static final String SELECT = "<select id='s' x='20' y='20' width='80' options='red,green,blue' value='red'/>";

    @Test
    void anOpenPopupCapturesThePointerEverywhere() throws Exception {
        UiDocument d = doc(SELECT);
        assertFalse(d.capturesPointer());
        assertFalse(d.pointerBlocked(250, 150));
        UiElement s = d.query("#s");
        d.mousePressed(s.x() + 5, s.y() + 5, 0);
        d.mouseReleased(s.x() + 5, s.y() + 5, 0);
        paint(d, -1, -1);
        assertTrue(d.capturesPointer(), "열린 드롭다운은 어디를 눌러도 먼저 받는다");
        assertTrue(d.pointerBlocked(250, 150), "팝업 밖의 점도 막는다");
        d.mousePressed(250, 150, 0);                                       // 바깥을 누르면 닫힌다
        d.mouseReleased(250, 150, 0);
        paint(d, -1, -1);
        assertFalse(d.capturesPointer());
        assertFalse(d.pointerBlocked(250, 150));
    }

    @Test
    void aModalDialogCapturesThePointerButANonModalOneDoesNot() throws Exception {
        UiDocument d = doc("<dialog id='dlg' width='60' height='30'><label text='hi'/></dialog>");
        assertTrue(d.capturesPointer(), "보이는 모달 대화상자는 입력을 막는다");
        assertTrue(d.pointerBlocked(2, 2));
        d.query("#dlg").setAttr("modal", "false");
        paint(d, -1, -1);
        assertFalse(d.capturesPointer(), "modal=false 는 막지 않는다");
        d.query("#dlg").setAttr("modal", "true");
        d.query("#dlg").setStyle("display", "none");
        paint(d, -1, -1);
        assertFalse(d.capturesPointer(), "숨긴 대화상자는 막지 않는다");
    }

    @Test
    void anOpenPopoverBlocksOnlyItsOwnBox() throws Exception {
        UiDocument d = doc("<button id='b' x='10' y='10' text='b' width='20' height='10'/>"
                + "<popover id='p' for='#b' width='60' height='30'><label text='menu'/></popover>");
        assertFalse(d.pointerBlocked(15, 30), "닫힌 popover 는 막지 않는다");
        d.openPopover(d.query("#p"), null, null);
        paint(d, -1, -1);
        UiElement p = d.query("#p");
        assertFalse(d.capturesPointer(), "popover 는 포인터를 모두 잡지 않는다(바깥 누름은 아래로 간다)");
        assertTrue(d.pointerBlocked(p.x() + 5, p.y() + 5), "popover 상자 안");
        assertFalse(d.pointerBlocked(250, 150), "popover 상자 밖");
        assertEquals(1, d.popoverAreas().length);
        assertEquals(p.x(), d.popoverAreas()[0][0]);
    }

    @Test
    void deferredOverlaysLeaveThePaintAndComeFromPaintOverlays() throws Exception {
        UiDocument d = doc(SELECT + "<button id='b' x='150' y='10' text='b' width='20' height='10'/>"
                + "<popover id='p' for='#b' width='60' height='30'><label text='menuitem'/></popover>"
                + "<panel id='tip' x='200' y='150' width='40' height='30' tooltip='Tip text'/>");
        UiElement s = d.query("#s");
        d.mousePressed(s.x() + 5, s.y() + 5, 0);
        d.mouseReleased(s.x() + 5, s.y() + 5, 0);
        d.openPopover(d.query("#p"), null, null);
        d.toast("Toast text", "info", 5000);
        DrawList plain = paint(d, -1, -1);
        assertTrue(hasText(plain, "green") && hasText(plain, "menuitem") && hasText(plain, "Toast text"), "미루지 않으면 paint 가 모두 그린다");
        assertTrue(overlays(d).commands().isEmpty(), "미루지 않으면 paintOverlays 는 아무것도 하지 않는다");

        d.setDeferredOverlays(true);
        DrawList main = paint(d, -1, -1);
        assertFalse(hasText(main, "green"), "팝업은 본 패스에서 빠진다");
        assertFalse(hasText(main, "menuitem"), "popover 는 본 패스에서 빠진다");
        assertFalse(hasText(main, "Toast text"), "토스트는 본 패스에서 빠진다");
        DrawList top = overlays(d);
        assertTrue(hasText(top, "green") && hasText(top, "menuitem") && hasText(top, "Toast text"), "덮개 층이 그린다");
        assertTrue(hasText(main, "red"), "닫힌 select 본체는 본 패스에 남는다");

        d.mousePressed(250, 190, 0);                                       // 드롭다운을 닫고 작성자 툴팁
        d.mouseReleased(250, 190, 0);
        paint(d, 210, 160);
        now += 600;
        assertFalse(hasText(paint(d, 210, 160), "Tip text"), "툴팁도 본 패스에서 빠진다");
        assertTrue(hasText(overlays(d), "Tip text"));
    }

    @Test
    void aTopLevelModalDialogMovesToTheOverlayLayerButANestedOneStays() throws Exception {
        UiDocument d = doc("<dialog id='dlg' width='80' height='30'><label text='modal text'/></dialog>"
                + "<column x='0' y='150' width='200' height='40'><dialog id='inner' modal='false' width='60' height='20'><label text='inner text'/></dialog></column>");
        d.setDeferredOverlays(true);
        DrawList main = paint(d, -1, -1);
        assertFalse(hasText(main, "modal text"), "뿌리의 모달 대화상자는 본 패스에서 빠진다");
        assertTrue(hasText(main, "inner text"), "다른 요소 안의 대화상자는 트리에 남는다");
        DrawList top = overlays(d);
        assertTrue(hasText(top, "modal text"), "덮개 층이 모달을 그린다");
        assertTrue(top.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 300 && f.h() == 200 && f.argb() == 0x90000000),
                "모달의 배경 어둡게도 덮개 층에 있다(아이템을 덮는다)");
    }

    @Test
    void authorTooltipCountsAnEmptyValueOnAnAncestor() throws Exception {
        UiDocument d = doc("<panel x='10' y='10' width='50' height='50' tooltip=''><panel id='in' width='20' height='20'/></panel>"
                + "<panel x='100' y='10' width='50' height='50' tooltip='Storage'/><panel x='200' y='10' width='50' height='50'/>");
        assertTrue(d.authorTooltipAt(15, 15), "조상의 빈 tooltip 도 바닐라 툴팁을 끈다");
        assertTrue(d.authorTooltipAt(110, 20));
        assertFalse(d.authorTooltipAt(210, 20), "tooltip 이 없는 요소");
        assertFalse(d.authorTooltipAt(290, 190), "요소 밖");
    }

    @Test
    void dismissPopoversClosesOnlyThoseOutsideThePoint() throws Exception {
        UiDocument d = doc("<button id='b' x='10' y='10' text='b' width='20' height='10'/>"
                + "<popover id='p' for='#b' width='60' height='30'><label text='menu'/></popover>");
        UiElement p = d.query("#p");
        d.openPopover(p, null, null);
        paint(d, -1, -1);
        d.dismissPopovers(p.x() + 5, p.y() + 5);
        assertEquals("true", p.attr("open"), "상자 안은 닫지 않는다");
        d.dismissPopovers(15, 12);
        assertEquals("true", p.attr("open"), "붙은 요소 위도 닫지 않는다");
        d.dismissPopovers(250, 150);
        assertEquals("false", p.attr("open"), "바깥 누름은 닫는다");
    }
}
