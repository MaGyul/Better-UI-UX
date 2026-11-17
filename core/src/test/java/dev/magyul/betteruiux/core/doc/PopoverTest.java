package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@code <popover>}, 오른쪽 클릭 메뉴({@code context-menu}), 토스트. */
class PopoverTest {
    private long now = 1_000;

    private UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.setClock(() -> now);
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    private static void frame(UiDocument d) {
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
    }

    private static final String MENU = "<scroll id='s' x='20' y='20' width='100' height='40'>"
            + "<button id='btn' text='Menu' width='40' height='12'/>"
            + "<popover id='menu' for='#btn' width='60' height='30'><button id='item' text='Copy'/></popover>"
            + "</scroll><label id='far' x='250' y='180' text='far'/>";

    @Test
    void popoversMoveToTheEndAndStayHiddenUntilOpened() throws Exception {
        UiDocument d = doc(MENU);
        UiElement menu = d.query("#menu");
        assertSame(d.rootNode(), menu.node().parent(), "문서 맨 끝으로 옮겨진다(스크롤에 잘리지 않게)");
        assertFalse(d.findById("menu").visible(), "닫혀 있으면 보이지 않는다");
        d.openPopover(menu, null, null);
        frame(d);
        UiElement btn = d.query("#btn");
        assertTrue(d.findById("menu").visible());
        assertEquals(btn.x(), menu.x(), "붙은 요소의 왼쪽");
        assertEquals(btn.y() + btn.height() + UiPopovers.GAP, menu.y(), "붙은 요소 바로 아래");
    }

    @Test
    void popoverChildrenStackVerticallyLikeAMenu() throws Exception {
        UiDocument d = doc("<button id='b' x='10' y='10' text='x'/><popover id='p' for='#b'><button id='one' text='One'/><button id='two' text='Two'/></popover>");
        d.openPopover(d.query("#p"), null, null);
        frame(d);
        UiElement one = d.query("#one"), two = d.query("#two");
        assertTrue(two.y() >= one.y() + one.height(), "겹치지 않고 아래로: " + one.y() + "/" + two.y());
    }

    @Test
    void outsideClickAndEscapeClose() throws Exception {
        UiDocument d = doc(MENU);
        UiElement menu = d.query("#menu");
        d.openPopover(menu, null, null);
        frame(d);
        UiElement item = d.query("#item");
        d.mousePressed(item.x() + 1, item.y() + 1, 0);
        d.mouseReleased(item.x() + 1, item.y() + 1, 0);
        assertEquals("true", menu.attr("open"), "안쪽을 누르면 그대로");
        d.mousePressed(250, 180, 0);
        d.mouseReleased(250, 180, 0);
        assertEquals("false", menu.attr("open"), "바깥을 누르면 닫힌다");
        d.openPopover(menu, null, null);
        frame(d);
        d.keyPressed(UiKey.ESCAPE, false, false);
        assertEquals("false", menu.attr("open"), "Esc 로 닫힌다");
    }

    @Test
    void flipsAndClampsInsideTheScreen() throws Exception {
        UiDocument d = doc("<button id='low' x='280' y='190' text='x' width='10' height='8'/>"
                + "<popover id='p' for='#low' width='60' height='40'/>");
        d.openPopover(d.query("#p"), null, null);
        frame(d);
        UiElement p = d.query("#p");
        assertEquals(190 - 40 - UiPopovers.GAP, p.y(), "아래에 자리가 없으면 위로 뒤집는다");
        assertEquals(300 - 60, p.x(), "오른쪽 끝을 넘지 않게 민다");
    }

    @Test
    void contextMenuOpensAtTheMouse() throws Exception {
        UiDocument d = doc("<panel id='area' x='10' y='10' width='200' height='100' context-menu='#ctx'><label text='a'/></panel>"
                + "<popover id='ctx' width='50' height='20'><button text='Delete'/></popover>");
        assertTrue(d.mousePressed(40, 30, 2), "오른쪽 클릭을 쓴다");
        d.mouseReleased(40, 30, 2);
        frame(d);
        UiElement ctx = d.query("#ctx");
        assertEquals("true", ctx.attr("open"));
        assertEquals(40, ctx.x());
        assertEquals(30, ctx.y());
    }

    @Test
    void openBindsTwoWay() throws Exception {
        UiDocument d = doc(MENU.replace("<popover id='menu' for='#btn'", "<popover id='menu' for='#btn' open='{=menuOpen}'"));
        d.setScriptData("menuOpen", true);
        frame(d);
        assertTrue(d.findById("menu").visible(), "데이터로 연다");
        d.keyPressed(UiKey.ESCAPE, false, false);
        assertEquals(false, d.data("menuOpen"), "닫으면 데이터도 false");
    }

    @Test
    void toastsStackAndExpire() throws Exception {
        UiDocument d = doc("<label text='x'/>");
        d.toast("저장했습니다", "success", 2000);
        d.toast("두 번째", null, 0);
        assertEquals(List.of("저장했습니다", "두 번째"), d.toasts());
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText t && t.text().equals("저장했습니다")));
        now += 2500;
        assertEquals(List.of("두 번째"), d.toasts(), "2초짜리는 사라지고 기본 3초짜리는 남는다");
        now += 1000;
        assertEquals(List.of(), d.toasts());
    }
}
