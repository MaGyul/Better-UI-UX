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

    /** 칸 위젯의 바닐라 툴팁 판정(screen-replace-plan 8.5): 열린 드롭다운은 모두 막고, 모달은 그 밖의 요소만 막는다. */
    @Test
    void overlayBlocksPopupsEverywhereAndModalsOnlyOutside() throws Exception {
        UiDocument d = doc(SELECT + "<panel id='out' x='200' y='150' width='20' height='20'/>");
        UiElement out = d.query("#out"), s = d.query("#s");
        assertFalse(d.overlayBlocks(out));
        d.mousePressed(s.x() + 5, s.y() + 5, 0);
        d.mouseReleased(s.x() + 5, s.y() + 5, 0);
        paint(d, -1, -1);
        assertTrue(d.overlayBlocks(out), "열린 드롭다운은 다른 요소의 툴팁을 막는다");

        UiDocument m = doc("<panel id='out' x='200' y='150' width='20' height='20'/>"
                + "<dialog id='dlg' width='60' height='40'><panel id='in' width='20' height='20'/></dialog>");
        assertTrue(m.overlayBlocks(m.query("#out")), "모달 밖의 요소는 막는다");
        assertFalse(m.overlayBlocks(m.query("#in")), "모달 안의 요소는 막지 않는다(pointerBlocked 와 다르다)");
        m.query("#dlg").setAttr("modal", "false");
        paint(m, -1, -1);
        assertFalse(m.overlayBlocks(m.query("#out")), "modal=false 는 막지 않는다");
    }

    /** 위젯이 마우스 아래 칸을 고르는 좌표(screen-replace-plan 8.10·8.11): 조상의 이동·크기 변환을 거꾸로 적용한다. */
    @Test
    void localPointUndoesAncestorTransforms() throws Exception {
        UiDocument d = doc("<panel id='p' x='10' y='10' width='100' height='100' style='translate: 20px 30px'>"
                + "<panel id='c' x='0' y='0' width='40' height='40'/></panel>"
                + "<panel id='s' x='150' y='10' width='40' height='40' style='scale: 2; transform-origin: 0 0'/>");
        UiElement c = d.query("#c"), s = d.query("#s");
        int[] lc = d.localPoint(c, c.x() + 20 + 5, c.y() + 30 + 7);
        assertEquals(c.x() + 5, lc[0], "이동은 빼고");
        assertEquals(c.y() + 7, lc[1]);
        int[] ls = d.localPoint(s, s.x() + 10, s.y() + 20);
        assertEquals(s.x() + 5, ls[0], "크기는 나눈다");
        assertEquals(s.y() + 10, ls[1]);
        int[] same = d.localPoint(null, 3, 4);
        assertEquals(3, same[0], "요소가 없으면 그대로");
        assertEquals(4, same[1]);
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
    void popoverAreaFollowsAncestorTransforms() throws Exception {
        // code-issues 8.14-10: <for> 가 펼친 popover 는 뿌리로 옮겨지지 않아 조상의 변환 아래에 있다. 막는 사각형도 그려진 자리여야 한다
        UiDocument d = doc("<button id='b' x='10' y='10' text='b' width='20' height='10'/>"
                + "<panel x='0' y='0' width='300' height='200' style='translate: 100px 50px'>"
                + "<for each='xs' as='x'><popover id='p' width='60' height='30'><label text='menu'/></popover></for></panel>");
        d.setScriptData("xs", java.util.List.of(1.0));
        paint(d, -1, -1);
        UiElement p = d.query("#p");
        d.openPopover(p, null, null);
        paint(d, -1, -1);
        int[] r = d.popoverAreas()[0];
        assertEquals(p.x() + 100, r[0], "이동한 자리");
        assertEquals(p.y() + 50, r[1]);
        assertTrue(d.pointerBlocked(p.x() + 100 + 5, p.y() + 50 + 5), "그려진 자리를 막는다");
        assertFalse(d.pointerBlocked(p.x() + 2, p.y() + 2) && p.x() + 2 < p.x() + 100, "레이아웃 자리(그려지지 않은 곳)는 막지 않는다");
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
    void modalDialogsMoveToTheOverlayLayerAtAnyDepthButANonModalOneStays() throws Exception {
        UiDocument d = doc("<dialog id='dlg' width='80' height='30'><label text='modal text'/></dialog>"
                + "<column x='0' y='150' width='200' height='40'><dialog id='inner' modal='false' width='60' height='20'><label text='inner text'/></dialog></column>");
        d.setDeferredOverlays(true);
        DrawList main = paint(d, -1, -1);
        assertFalse(hasText(main, "modal text"), "뿌리의 모달 대화상자는 본 패스에서 빠진다");
        assertTrue(hasText(main, "inner text"), "modal=false 대화상자는 입력을 막지 않으므로 트리에 남는다");
        DrawList top = overlays(d);
        assertTrue(hasText(top, "modal text"), "덮개 층이 모달을 그린다");
        assertFalse(hasText(top, "inner text"), "덮개 층은 미룬 상자 밖의 가지를 다시 그리지 않는다");
        assertTrue(top.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 300 && f.h() == 200 && f.argb() == 0x90000000),
                "모달의 배경 어둡게도 덮개 층에 있다(아이템을 덮는다)");

        // 다른 요소 안의 모달: 입력을 막으므로(capturesPointer) 아이템 위에 그려야 한다. 전에는 뿌리의 자식만 미뤄 아이템 아래에 깔렸다
        UiDocument n = doc("<column x='0' y='0' width='300' height='200'><panel width='50' height='20'/>"
                + "<dialog id='dlg' width='80' height='30'><label text='nested modal'/></dialog></column>");
        n.setDeferredOverlays(true);
        assertTrue(n.capturesPointer(), "안쪽 모달도 입력을 막는다");
        assertFalse(hasText(paint(n, -1, -1), "nested modal"), "안쪽 모달도 본 패스에서 빠진다");
        DrawList nested = overlays(n);
        assertTrue(hasText(nested, "nested modal"), "덮개 층이 안쪽 모달을 그린다");
        assertTrue(nested.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 300 && f.h() == 200 && f.argb() == 0x90000000),
                "안쪽 모달의 배경 어둡게도 덮개 층에 있다");
    }

    @Test
    void aPopoverFromAForBodyIsDeferredToo() throws Exception {
        UiDocument d = UiDocument.parse("<screen><column x='0' y='0' width='200' height='100'><for each='rows' as='r'>"
                + "<panel class='row' width='50' height='10' context-menu='#m'/><popover id='m' width='60' height='20'><label text='row menu'/></popover>"
                + "</for></column></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.setScriptData("rows", dev.magyul.betteruiux.core.script.Json.parse("[1]"));
        d.layout(300, 200);
        paint(d, -1, -1);
        UiElement m = d.query("#m");
        assertTrue(m != null && m.node().parent() != d.root(), "<for> 가 펼친 popover 는 뿌리로 옮겨지지 않는다(이 시험이 뜻이 있다)");
        d.openPopover(m, null, null);
        d.setDeferredOverlays(true);
        DrawList main = paint(d, -1, -1);
        assertFalse(hasText(main, "row menu"), "안쪽 popover 도 본 패스에서 빠진다(아이템 아래에 깔리지 않는다)");
        assertTrue(hasText(overlays(d), "row menu"), "덮개 층이 안쪽 popover 를 그린다");
        assertTrue(d.pointerBlocked(m.x() + 5, m.y() + 5), "그려지는 곳과 막는 곳이 같다");
    }

    @Test
    void theOverlayLayerKeepsTheAncestorsOpacityAndTransform() throws Exception {
        UiDocument d = UiDocument.parse("<screen style='opacity: 0.5; translate-x: 10px'>"
                + "<dialog id='dlg' width='80' height='30'><label text='modal text'/></dialog></screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        paint(d, -1, -1);
        DrawList plain = paint(d, -1, -1);
        d.setDeferredOverlays(true);
        paint(d, -1, -1);
        DrawList top = overlays(d);
        int backdrop = 0x90000000;
        int half = Math.round((backdrop >>> 24) * 0.5f) << 24;
        assertTrue(plain.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 300 && f.argb() == half), "미루지 않으면 뿌리의 불투명도가 배경 어둡게에 걸린다");
        assertTrue(top.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 300 && f.argb() == half),
                "덮개 층도 뿌리의 불투명도를 건다: " + top.commands());
        assertFalse(top.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 300 && f.argb() == backdrop), "흐려지지 않은 배경 어둡게는 없다");
        assertTrue(top.commands().stream().anyMatch(c -> c instanceof DrawCommand.PushMatrix p && p.e() == 10f), "덮개 층도 뿌리의 변환을 건다(클릭 판정과 같은 자리)");
        assertEquals(top.commands().stream().filter(c -> c instanceof DrawCommand.PushMatrix).count(),
                top.commands().stream().filter(c -> c instanceof DrawCommand.PopTransform).count(), "건 변환은 모두 되돌린다");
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
