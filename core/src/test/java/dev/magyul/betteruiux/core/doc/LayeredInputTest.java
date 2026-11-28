package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 문서 여럿이 위에서부터 차례로 받는 누르기({@link UiDocument#mousePressedLayered}, HUD)와 HUD 마우스 키를 뗄 때의 정리
 * ({@link UiDocument#dismissTransient}). 받은 문서만 사용자 입력으로 치고, 지나간 문서는 치지 않는다.
 */
class LayeredInputTest {
    private static final String BODY = "<screen><button id='b' x='10' y='10' width='40' height='12' text='go'/>"
            + "<label id='l' x='10' y='40' text='info'/><textfield id='f' x='10' y='70' width='60'/>"
            + "<select id='s' x='10' y='100' width='60' options='red,green,blue' value='red'/>"
            + "<panel id='area' x='150' y='10' width='100' height='40' context-menu='#ctx'/>"
            + "<popover id='ctx' width='50' height='20'><button text='Delete'/></popover></screen>";

    private static UiDocument doc() throws Exception {
        UiDocument d = UiDocument.parse(BODY, new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    /** 이 종류의 이벤트만 듣는 스크립트(보낸 이벤트를 적는다). */
    private static UiDocument.ScriptEvents listening(Set<String> types, List<String> got) {
        return new UiDocument.ScriptEvents() {
            @Override public boolean wants(String type, UiNode target) { return types.contains(type); }

            @Override public boolean holds(String type, UiNode target) { return false; }

            @Override public int reserve() { return 1; }

            @Override public void dispatch(String type, UiNode target, Map<String, Object> fields, int eventId) { got.add(type); }

            @Override public int resolve(int eventId, boolean expired) { return 1; }
        };
    }

    private static int[] mid(UiDocument d, String sel) {
        UiElement e = d.query(sel);
        return new int[] {e.x() + e.width() / 2, e.y() + e.height() / 2};
    }

    @Test
    void passingPressIsNotUserInput() throws Exception {
        UiDocument d = doc();
        int[] l = mid(d, "#l");
        assertFalse(d.mousePressedLayered(l[0], l[1], 0), "표시만 하는 글자는 누름을 소비하지 않는다(아래 문서로 간다)");
        d.mouseReleased(l[0], l[1], 0);
        assertFalse(d.mousePressedLayered(290, 190, 0), "빈 곳도 소비하지 않는다");
        d.mouseReleased(290, 190, 0);
        assertFalse(d.hasRecentUserInput(), "지나간 누름과 그 떼기는 이 문서의 사용자 입력이 아니다");
    }

    @Test
    void takenPressIsUserInput() throws Exception {
        UiDocument button = doc();
        int[] b = mid(button, "#b");
        assertTrue(button.mousePressedLayered(b[0], b[1], 0), "버튼은 누름을 받는다");
        assertTrue(button.hasRecentUserInput(), "받은 누름은 사용자 입력이다");

        UiDocument field = doc();
        int[] f = mid(field, "#f");
        assertTrue(field.mousePressedLayered(f[0], f[1], 0), "글자 칸(위젯)은 누름을 받는다");
        assertTrue(field.hasRecentUserInput());

        UiDocument menu = doc();
        int[] a = mid(menu, "#area");
        assertTrue(menu.mousePressedLayered(a[0], a[1], 2), "오른쪽 클릭 메뉴를 연다");
        assertTrue(menu.hasRecentUserInput());
    }

    @Test
    void scriptClickListenerTakesThePress() throws Exception {
        UiDocument d = doc();
        List<String> got = new ArrayList<>();
        d.setScriptEvents(listening(Set.of("click"), got));          // el.addEventListener('click') 만: 누르기 자체는 소비하지 않는다
        int[] l = mid(d, "#l");
        d.mousePressedLayered(l[0], l[1], 0);
        assertTrue(d.hasRecentUserInput(), "click 을 듣는 요소를 눌렀으면 이 문서가 받은 것이다(떼기의 click 처리기가 활성화를 본다)");
        d.mouseReleased(l[0], l[1], 0);
        assertEquals(List.of("click"), got);
    }

    @Test
    void busyDocumentDoesNotSwallowPassingPress() throws Exception {
        UiDocument d = doc();
        d.setScriptBusy(true);                                         // 위 HUD 의 스크립트가 rAF 등으로 바쁜 순간
        assertFalse(d.mousePressedLayered(290, 190, 0), "빈 곳의 누름은 줄을 서도 아래 문서로 간다");
        d.mouseReleased(290, 190, 0);
        assertFalse(d.mouseScrolledLayered(290, 190, 1), "빈 곳의 휠도 아래 문서로 간다");
        assertFalse(d.hasRecentUserInput(), "지나간 누름은 사용자 입력이 아니다");
        int[] b = mid(d, "#b");
        assertTrue(d.mousePressedLayered(b[0], b[1], 0), "버튼 위면 바빠도 받는다");
        assertTrue(d.hasRecentUserInput(), "받은 누름은 줄을 서도 바로 사용자 입력이다");
        int[] f = mid(d, "#f");
        assertTrue(d.mouseScrolledLayered(f[0], f[1], 1), "위젯 위 휠은 받는다고 가늠한다(위젯이 실제로 쓰는지는 줄 선 뒤에)");
        d.setScriptBusy(false);
        d.paint(new DrawList(), -1, -1);                               // 줄 선 입력을 처리한다
    }

    @Test
    void queuedPressLeavesNoStaleButtonMark() throws Exception {
        UiDocument d = doc();
        int[] b = mid(d, "#b");
        d.setScriptBusy(true);
        assertTrue(d.mousePressedLayered(b[0], b[1], 0));              // 받은 누름: 표시는 지금 붙는다
        d.mouseReleased(b[0], b[1], 0);                               // 같은 줄에서 바로 뗀다: 표시를 지운다
        d.setScriptBusy(false);
        d.paint(new DrawList(), -1, -1);                               // 줄 선 누름·떼기가 이제 돈다(누름이 표시를 다시 붙이면 안 된다)
        clearUserInput(d);
        assertFalse(d.mousePressedLayered(290, 190, 0), "빈 곳");
        d.mouseReleased(290, 190, 0);
        assertFalse(d.hasRecentUserInput(), "앞의 누름이 남긴 표시로 빈 곳의 떼기가 사용자 입력이 되면 안 된다");
    }

    /** 사용자 입력 시각을 지운다(5초를 기다리지 않으려고). */
    private static void clearUserInput(UiDocument d) throws Exception {
        java.lang.reflect.Field f = UiDocument.class.getDeclaredField("userInputAt");
        f.setAccessible(true);
        f.setLong(d, 0L);
    }

    @Test
    void normalPressStillAlwaysCounts() throws Exception {
        UiDocument d = doc();
        d.mousePressed(290, 190, 0);                                   // 화면 문서: 어디를 눌러도 그 화면의 입력이다
        assertTrue(d.hasRecentUserInput());
    }

    @Test
    void dismissTransientClosesPopupsAndBlurs() throws Exception {
        UiDocument d = doc();
        List<String> got = new ArrayList<>();
        d.setScriptEvents(listening(Set.of("click", "change", "input", "toggle", "blur"), got));
        int[] s = mid(d, "#s");
        d.mousePressedLayered(s[0], s[1], 0);                          // 드롭다운을 연다(포커스는 select 로)
        d.mouseReleased(s[0], s[1], 0);
        d.openPopover(d.query("#ctx"), 160, 20);                       // 오른쪽 클릭 메뉴처럼 자리에 연 popover
        assertTrue(hasText(paint(d), "green"), "드롭다운이 열렸다");
        assertEquals("true", d.query("#ctx").attr("open"), "메뉴가 열렸다");
        assertEquals("s", d.focusedElement().id());
        got.clear();
        d.dismissTransient();
        assertFalse(hasText(paint(d), "green"), "드롭다운이 닫힌다");
        assertEquals("false", d.query("#ctx").attr("open"), "popover 가 닫힌다");
        assertNull(d.focusedElement(), "포커스를 푼다");
        assertEquals("red", d.query("#s").attr("value"), "값은 그대로");
        assertFalse(got.contains("click") || got.contains("change") || got.contains("input"), "클릭·변경 이벤트는 없다: " + got);
        assertTrue(got.contains("toggle") && got.contains("blur"), "닫힘과 blur 는 알린다: " + got);
    }

    private static DrawList paint(UiDocument d) {
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText x && x.text().contains(t));
    }

    /**
     * {@link UiDocument#pressTargetAt}: document 수준 pointerdown 리스너만으로는 빈 곳·표시만 하는 요소가 누름 대상이 아니다
     * (대체된 컨테이너 화면이 그때 바닐라를 먼저 부른다, screen-replace-plan 4.5, code-issues 8.5-24). {@code mousePressed} 는 그래도 썼다고 한다.
     */
    @Test
    void documentListenerDoesNotMakeEmptySpaceAPressTarget() throws Exception {
        UiDocument d = doc();
        List<String> got = new ArrayList<>();
        UiDocument.ScriptEvents docLevel = listening(Set.of("pointerdown"), got);
        UiNode label = d.query("#l").node();
        d.setScriptEvents(new UiDocument.ScriptEvents() {               // document.addEventListener('pointerdown') 와 #l 의 click 리스너
            @Override public boolean wants(String type, UiNode target) { return docLevel.wants(type, target) || wantsOnElement(type, target); }

            @Override public boolean wantsOnElement(String type, UiNode target) {
                for (UiNode n = target; n != null; n = n.parent()) if (n == label && type.equals("click")) return true;
                return false;
            }

            @Override public boolean holds(String type, UiNode target) { return false; }

            @Override public int reserve() { return 1; }

            @Override public void dispatch(String type, UiNode target, Map<String, Object> fields, int eventId) { got.add(type); }

            @Override public int resolve(int eventId, boolean expired) { return 1; }
        });
        assertFalse(d.pressTargetAt(290, 190, 0), "빈 곳(뿌리)");
        assertTrue(d.mousePressed(290, 190, 0), "document 리스너가 있으면 mousePressed 는 썼다고 한다(그래서 따로 묻는다)");
        d.mouseReleased(290, 190, 0);
        int[] b = mid(d, "#b"), f = mid(d, "#f"), l = mid(d, "#l"), a = mid(d, "#area");
        assertTrue(d.pressTargetAt(b[0], b[1], 0), "단추");
        assertTrue(d.pressTargetAt(f[0], f[1], 0), "위젯");
        assertTrue(d.pressTargetAt(l[0], l[1], 0), "그 요소의 리스너");
        assertFalse(d.pressTargetAt(a[0], a[1], 0), "오른쪽 클릭 메뉴만 있는 패널의 왼쪽 클릭");
        assertTrue(d.pressTargetAt(a[0], a[1], 2), "오른쪽 클릭 메뉴");
        Runnable off = d.on("#area", UiEvent.Type.CLICK, e -> { });
        assertTrue(d.pressTargetAt(a[0], a[1], 0), "Java 처리기");
        off.run();
        d.on("screen", UiEvent.Type.CLICK, e -> { });
        assertFalse(d.pressTargetAt(290, 190, 0), "뿌리의 처리기는 세지 않는다");
    }

    /**
     * 뿌리의 {@code context-menu} 는 빈 곳의 오른쪽 누름도 연다({@code openContextMenu} 는 뿌리까지 본다): 누름 대상이어야 대체된 컨테이너 화면이
     * 바닐라를 먼저 불러 든 아이템으로 오른쪽 빠른 제작을 시작하고 뗄 때 하나를 버리지 않는다.
     */
    @Test
    void theRootContextMenuMakesEmptySpaceARightButtonPressTarget() throws Exception {
        UiDocument d = UiDocument.parse("<screen context-menu='#m'><popover id='m' width='50' height='20'><button text='Delete'/></popover></screen>",
                new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        assertTrue(d.pressTargetAt(290, 190, 2), "뿌리의 오른쪽 클릭 메뉴");
        assertFalse(d.pressTargetAt(290, 190, 0), "왼쪽 누름은 여전히 빈 곳");
        assertTrue(d.mousePressed(290, 190, 2), "문서가 메뉴를 연다");
        d.mouseReleased(290, 190, 2);
        assertTrue(UiPopovers.isOpen(d.query("#m").node()), "메뉴가 열렸다");
        UiDocument bad = UiDocument.parse("<screen context-menu='#none'><label id='m'/></screen>", new FixedMetrics());
        bad.layout(300, 200);
        assertFalse(bad.pressTargetAt(290, 190, 2), "popover 를 가리키지 않는 메뉴는 열리지 않는다");
    }

    /**
     * 위젯은 그 점·단추의 누름을 받을 때만 누름 대상이다({@link UiWidget#takesPress}): 화면을 덮는 scroll 의 몸통, progress, tabs 의 본문,
     * 체크박스의 오른쪽 누름은 아니다. 전에는 켜진 위젯 상자면 어디든 대상이라, 화면을 감싼 scroll 과 document 리스너 하나로 슬롯 밖 클릭을 모두 먹었다
     * (screen-replace-plan 4.1·4.5, code-issues 8.5-24).
     */
    @Test
    void widgetsArePressTargetsOnlyWhereTheyTakeThePress() throws Exception {
        UiDocument d = UiDocument.parse("<screen><scroll id='s' x='0' y='0' width='200' height='100'>"
                + "<label text='A' height='80'/><label text='B' height='80'/></scroll>"
                + "<progress id='p' x='210' y='10' width='60'/>"
                + "<tabs id='t' x='210' y='40' width='80' height='60'><tab title='One'><label text='a'/></tab></tabs>"
                + "<checkbox id='c' x='210' y='120' text='S'/></screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        UiElement s = d.query("#s"), t = d.query("#t");
        assertFalse(d.pressTargetAt(s.x() + 50, s.y() + 50, 0), "scroll 의 몸통");
        assertTrue(d.pressTargetAt(s.x() + s.width() - 2, s.y() + 5, 0), "스크롤 막대");
        assertFalse(d.pressTargetAt(s.x() + s.width() - 2, s.y() + 5, 2), "스크롤 막대의 오른쪽 누름");
        int[] p = mid(d, "#p"), c = mid(d, "#c");
        assertFalse(d.pressTargetAt(p[0], p[1], 0), "progress");
        assertTrue(d.pressTargetAt(t.x() + 3, t.y() + 3, 0), "탭 머리글");
        assertFalse(d.pressTargetAt(t.x() + 75, t.y() + 3, 0), "탭이 없는 머리글");
        assertFalse(d.pressTargetAt(t.x() + 40, t.y() + 40, 0), "탭 본문");
        assertTrue(d.pressTargetAt(c[0], c[1], 0), "체크박스");
        assertFalse(d.pressTargetAt(c[0], c[1], 2), "체크박스의 오른쪽 누름");
    }
}
