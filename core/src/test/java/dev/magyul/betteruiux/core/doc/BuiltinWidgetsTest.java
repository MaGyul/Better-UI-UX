package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 내장 입력/레이아웃 태그: checkbox radio slider progress textfield scroll tabs select grid separator item dialog + tooltip. */
class BuiltinWidgetsTest {
    private final List<String> actions = new ArrayList<>();

    @AfterEach
    void cleanup() { UiActions.unregister("changed", onChanged); }

    private final java.util.function.Consumer<UiActions.Context> onChanged =
            ctx -> actions.add(ctx.source().id() + ":" + ctx.source().attr("value") + ":" + ctx.source().attr("checked"));

    private UiDocument doc(String body) throws Exception {
        if (!UiActions.isRegistered("changed")) UiActions.register("changed", onChanged);   // 이미 등록된 id 는 거절된다(D7)
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(400, 300);
        return d;
    }

    private static void click(UiDocument d, int x, int y) {
        d.mousePressed(x, y, 0);
        d.mouseReleased(x, y, 0);
    }

    private static DrawList paint(UiDocument d, int mx, int my) {
        DrawList l = new DrawList();
        d.paint(l, mx, my);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().contains(t));
    }

    // ---- checkbox / radio ----

    @Test
    void checkboxTogglesOnClickAndFiresChange() throws Exception {
        UiDocument d = doc("<checkbox id=\"c\" x=\"20\" y=\"20\" text=\"Sound\" onChange=\"changed\"/>");
        UiElement c = d.query("#c");
        assertNull(c.attr("checked"));
        click(d, c.x() + 3, c.y() + 3);
        assertEquals("true", c.attr("checked"));
        assertEquals(List.of("c:null:true"), actions);
        click(d, c.x() + 3, c.y() + 3);
        assertNull(c.attr("checked"));
        assertEquals(2, actions.size());
    }

    @Test
    void checkboxAutoWidthIncludesTheLabel() throws Exception {
        UiDocument d = doc("<checkbox id=\"c\" text=\"Sound\"/>");
        assertEquals(10 + 4 + 5 * 6, d.query("#c").width());
    }

    @Test
    void disabledCheckboxIgnoresClicks() throws Exception {
        UiDocument d = doc("<checkbox id=\"c\" x=\"20\" y=\"20\" text=\"S\" enabled=\"false\"/>");
        UiElement c = d.query("#c");
        click(d, c.x() + 3, c.y() + 3);
        assertNull(c.attr("checked"));
    }

    @Test
    void radiosInTheSameGroupAreExclusive() throws Exception {
        UiDocument d = doc("<column x=\"10\" y=\"10\"><radio id=\"a\" group=\"g\" text=\"A\" checked=\"true\"/>"
                + "<radio id=\"b\" group=\"g\" text=\"B\"/></column>");
        UiElement b = d.query("#b");
        click(d, b.x() + 3, b.y() + 3);
        assertEquals("true", b.attr("checked"));
        assertNull(d.query("#a").attr("checked"));
        click(d, b.x() + 3, b.y() + 3);
        assertEquals("true", b.attr("checked"), "이미 켜진 라디오는 꺼지지 않는다");
    }

    /**
     * {@code checked} 는 HTML 식(있고 {@code "false"} 가 아니면 참)으로, 위젯 그림·클릭·{@code :checked}·폼 값·내레이터가 모두 같게 읽는다(code-issues 8.3-5, 결정 D9).
     * 전에는 위젯만 {@code "true"} 를 받아 {@code checked="checked"} 가 안 체크로 그려지면서 다른 곳은 체크로 셌고, 첫 클릭이 그대로 "true" 를 썼다.
     */
    @Test
    void checkedIsReadHtmlStyleByEveryReader() throws Exception {
        String[][] cases = {{"", "true"}, {"checked", "true"}, {"1", "true"}, {"TRUE", "true"}, {"yes", "true"}, {" False ", "false"}, {"false", "false"}};
        for (String[] c : cases) {
            boolean on = Boolean.parseBoolean(c[1]);
            String what = "checked=\"" + c[0] + "\"";
            UiDocument d = doc("<form id=\"f\"><checkbox id=\"c\" name=\"c\" text=\"S\" checked=\"" + c[0] + "\"/></form>");
            UiElement box = d.query("#c");
            boolean painted = paint(d, -1, -1).commands().stream()
                    .anyMatch(cmd -> cmd instanceof DrawCommand.FillRect r && r.argb() == BuiltinWidgets.C_ACCENT);
            assertEquals(on, painted, what + ": 위젯 그림");
            assertEquals(on, d.query("checkbox:checked") != null, what + ": :checked");
            assertEquals(on, d.formValues(d.query("#f")).get("c"), what + ": 폼 값");
            assertEquals("S, 체크 상자, " + (on ? "켜짐" : "꺼짐"), d.narration(box), what + ": 내레이터");
            click(d, box.x() + 3, box.y() + 3);
            assertEquals(on ? null : "true", box.attr("checked"), what + ": 클릭은 읽은 상태를 뒤집는다");
        }
    }

    // ---- slider ----

    @Test
    void sliderFollowsTheMouseAndFiresChangeOnRelease() throws Exception {
        UiDocument d = doc("<slider id=\"s\" x=\"20\" y=\"20\" width=\"102\" min=\"0\" max=\"100\" step=\"10\" onChange=\"changed\"/>");
        UiElement s = d.query("#s");
        d.mousePressed(s.x() + 1 + 50, s.y() + 3, 0);
        assertEquals("50", s.attr("value"));
        d.mouseDragged(s.x() + 1 + 83, s.y() + 3);
        assertEquals("80", s.attr("value"), "step 10 으로 맞춰진다");
        assertTrue(actions.isEmpty(), "끄는 중에는 알리지 않는다");
        d.mouseReleased(s.x() + 1 + 83, s.y() + 3, 0);
        assertEquals(1, actions.size());
        d.mousePressed(s.x() - 50, s.y() + 3, 0);
    }

    @Test
    void sliderKeysStepWhenFocused() throws Exception {
        UiDocument d = doc("<slider id=\"s\" x=\"20\" y=\"20\" min=\"0\" max=\"10\" value=\"5\"/>");
        UiElement s = d.query("#s");
        d.mousePressed(s.x() + 1 + 49, s.y() + 3, 0);          // 포커스 + 값 설정(대략 중간)
        d.mouseReleased(s.x() + 1 + 49, s.y() + 3, 0);
        assertEquals(s, d.focusedElement());
        double before = Double.parseDouble(s.attr("value"));
        assertTrue(d.keyPressed(UiKey.RIGHT, false, false));
        assertEquals(before + 1, Double.parseDouble(s.attr("value")));
        d.keyPressed(UiKey.END, false, false);
        assertEquals("10", s.attr("value"));
    }

    // ---- progress ----

    @Test
    void progressFillsProportionallyAndFollowsBindings() throws Exception {
        UiDocument d = doc("<progress id=\"p\" x=\"10\" y=\"10\" width=\"102\" value=\"{hp}\" max=\"20\"/>");
        d.set("hp", 10);
        d.layout(400, 300);
        DrawList l = paint(d, -1, -1);
        long fill = l.commands().stream().filter(c -> c instanceof DrawCommand.FillRect f && f.w() == 50 && f.argb() == 0xFF55FF55).count();
        assertEquals(1, fill, "절반 채움(100 * 0.5)");
    }

    // ---- textfield ----

    @Test
    void textfieldTypesEditsAndFiresChange() throws Exception {
        UiDocument d = doc("<textfield id=\"t\" x=\"20\" y=\"20\" width=\"100\" onChange=\"changed\" onSubmit=\"changed\"/>");
        UiElement t = d.query("#t");
        paint(d, -1, -1);
        click(d, t.x() + 5, t.y() + 5);
        assertEquals(t, d.focusedElement());
        for (char c : "hello".toCharArray()) d.charTyped(c);
        assertEquals("hello", t.attr("value"));
        d.keyPressed(UiKey.BACKSPACE, false, false);
        assertEquals("hell", t.attr("value"));
        d.keyPressed(UiKey.A, true, false);
        d.charTyped('X');
        assertEquals("X", t.attr("value"), "전체 선택 후 입력하면 바뀐다");
        assertEquals(7, actions.size());
        d.keyPressed(UiKey.ENTER, false, false);
        assertEquals(8, actions.size(), "Enter 는 onSubmit");
    }

    @Test
    void focusedTextfieldTakesValuesSetFromOutside() throws Exception {
        UiDocument d = doc("<textfield id=\"t\" x=\"20\" y=\"20\" width=\"100\"/>");
        UiElement t = d.query("#t");
        paint(d, -1, -1);
        click(d, t.x() + 5, t.y() + 5);
        for (char c : "hello".toCharArray()) d.charTyped(c);
        paint(d, -1, -1);
        t.setAttr("value", "");                                         // Enter 로 보낸 뒤 스크립트가 칸을 비운다(포커스는 그대로)
        paint(d, -1, -1);
        d.charTyped('a');
        assertEquals("a", t.attr("value"), "비운 칸에 이어서 쳐야 한다(옛 글자 'hello' 가 되살아나면 안 된다)");
        paint(d, -1, -1);
        d.charTyped('b');
        assertEquals("ab", t.attr("value"), "사용자가 친 글자는 그대로 남는다");
    }

    @Test
    void textfieldClipboardAndMaxLength() throws Exception {
        UiDocument d = doc("<textfield id=\"t\" x=\"20\" y=\"20\" width=\"100\" maxlength=\"4\" value=\"ab\"/>");
        String[] clip = {""};
        d.setClipboardHandler(() -> clip[0], s -> clip[0] = s);
        UiElement t = d.query("#t");
        paint(d, -1, -1);
        click(d, t.x() + 5, t.y() + 5);
        d.keyPressed(UiKey.A, true, false);
        d.keyPressed(UiKey.C, true, false);
        assertEquals("ab", clip[0]);
        d.keyPressed(UiKey.END, false, false);
        clip[0] = "WXYZ";
        d.keyPressed(UiKey.V, true, false);
        assertEquals("abWX", t.attr("value"), "최대 길이에서 잘린다");
    }

    /**
     * {@code readonly}: 캐럿·선택·복사·Enter 는 되고 글자·붙여넣기·잘라내기·지우기는 글을 바꾸지 않으며 IME(글 입력)도 켜지 않는다(code-issues {@code 3.1-readonly}).
     * 글자 키는 칸이 받지 않아 호스트가 게임 키로 쓴다(바닐라 {@code EditBox} 가 고칠 수 없을 때와 같다). 전에는 {@code :read-only} 만 바뀌고 입력은 그대로 됐다.
     */
    @Test
    void readonlyTextfieldBlocksEditingButKeepsCaretSelectionAndCopy() throws Exception {
        UiDocument d = doc("<textfield id=\"t\" x=\"20\" y=\"20\" width=\"100\" readonly=\"readonly\" value=\"abc\" onChange=\"changed\" onSubmit=\"changed\"/>");
        String[] clip = {"zz"};
        d.setClipboardHandler(() -> clip[0], s -> clip[0] = s);
        List<Boolean> typing = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> typing.add(on));
        UiElement t = d.query("#t");
        paint(d, -1, -1);
        click(d, t.x() + 5, t.y() + 5);
        assertEquals(t, d.focusedElement(), "readonly 칸도 포커스를 받는다(선택·복사)");
        assertEquals(List.of(false), typing, "IME 는 켜지 않는다");
        assertFalse(d.textEntryFocused(), "글자 키는 칸의 것이 아니다");
        assertFalse(d.charTyped('x'), "글자를 받지 않는다");
        assertTrue(d.keyPressed(UiKey.BACKSPACE, false, false));
        d.keyPressed(UiKey.DELETE, false, false);
        d.keyPressed(UiKey.HOME, false, false);
        d.keyPressed(UiKey.DELETE, false, false);
        d.keyPressed(UiKey.V, true, false);
        assertEquals("abc", t.attr("value"), "지우기·붙여넣기는 글을 바꾸지 않는다");
        d.keyPressed(UiKey.A, true, false);
        d.keyPressed(UiKey.X, true, false);
        assertEquals("abc", t.attr("value"), "잘라내기도 글을 바꾸지 않는다");
        assertEquals("zz", clip[0], "HTML 처럼 readonly 의 잘라내기는 복사도 하지 않는다");
        d.keyPressed(UiKey.C, true, false);
        assertEquals("abc", clip[0], "선택과 복사는 된다");
        assertEquals(List.of(), actions, "바뀐 것이 없으니 onChange 도 없다");
        d.keyPressed(UiKey.ENTER, false, false);
        assertEquals(1, actions.size(), "Enter 는 보낸다(HTML 의 암묵적 보내기처럼)");
        assertNotNull(d.query("textfield:read-only"));
    }

    /**
     * 포커스를 가진 칸의 {@code readonly} 가 바뀌면(스크립트·단축키 처리기, 바인딩) 다음 그리기에서 글 입력(SDL, IME)을 다시 맞춘다.
     * 전에는 포커스가 바뀔 때만 정해, readonly 를 뗀 칸은 글자 키를 받는데 글자(charTyped·IME)가 오지 않았고, 붙인 칸에는 조합창이 남았다.
     */
    @Test
    void readonlyChangeWhileFocusedResyncsTextInput() throws Exception {
        boolean[] locked = {true};
        UiDocument d = doc("<textfield id=\"t\" x=\"20\" y=\"20\" width=\"100\" readonly=\"true\" value=\"ab\"/>"
                + "<textarea id=\"a\" x=\"20\" y=\"60\" width=\"100\" height=\"40\" readonly=\"{locked}\"/>");
        d.bind("locked", () -> locked[0]);
        List<Boolean> typing = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> typing.add(on));
        paint(d, -1, -1);
        UiElement t = d.query("#t");
        click(d, t.x() + 5, t.y() + 5);
        assertEquals(List.of(false), typing);
        paint(d, -1, -1);
        assertEquals(List.of(false), typing, "바뀐 것이 없으면 다시 알리지 않는다");
        t.setAttr("readonly", null);
        paint(d, -1, -1);
        assertEquals(List.of(false, true), typing, "readonly 를 떼면 글 입력을 켠다");
        assertTrue(d.textEntryFocused());
        d.keyPressed(UiKey.END, false, false);
        assertTrue(d.charTyped('x'));
        assertEquals("abx", t.attr("value"));
        t.setAttr("readonly", "readonly");
        paint(d, -1, -1);
        assertEquals(List.of(false, true, false), typing, "readonly 를 붙이면 끈다(조합창이 남지 않게)");

        UiElement a = d.query("#a");
        click(d, a.x() + 5, a.y() + 5);
        assertEquals(a, d.focusedElement());
        typing.clear();
        paint(d, -1, -1);
        assertEquals(List.of(), typing, "바인딩으로 readonly 인 textarea: 글 입력은 꺼진 그대로");
        locked[0] = false;
        paint(d, -1, -1);
        assertEquals(List.of(true), typing, "바인딩 값이 바뀌어도 맞춘다");
        assertTrue(d.charTyped('y'));
        assertEquals("y", a.attr("value"));
    }

    /**
     * 한쪽 바인딩 {@code checked="{opt.on}"} 은 위젯처럼 값을 푼 뒤 같은 HTML 식으로 읽는다: 폼·내레이터·스크립트가 위젯 그림과 같다(결정 D9).
     * 선택자는 실제 속성만 보므로(바인딩이 바뀌어도 스타일을 다시 풀지 않는다) 풀리지 않은 값으로 꺼짐이다. 값이 없는 바인딩은 어디서나 꺼짐(D11).
     * 전에는 위젯은 꺼짐으로 그리는데 {@code :checked}·폼·내레이터는 날것의 {@code "{opt.on}"} 을 켜짐으로 셌다.
     */
    @Test
    void boundCheckedIsReadAfterInterpolationByEveryReader() throws Exception {
        for (Boolean on : new Boolean[] {false, true, null}) {
            String what = "opt.on=" + on;
            UiDocument d = doc("<form id=\"f\"><checkbox id=\"c\" name=\"c\" text=\"S\" checked=\"{opt.on}\"/></form>");
            if (on != null) d.set("opt", java.util.Map.of("on", on));
            boolean painted = paint(d, -1, -1).commands().stream()
                    .anyMatch(cmd -> cmd instanceof DrawCommand.FillRect r && r.argb() == BuiltinWidgets.C_ACCENT);
            boolean want = Boolean.TRUE.equals(on);
            assertEquals(want, painted, what + ": 위젯 그림");
            assertNull(d.query("checkbox:checked"), what + ": 선택자는 한쪽 바인딩을 켜짐으로 세지 않는다");
            assertEquals(want, d.formValues(d.query("#f")).get("c"), what + ": 폼 값");
            assertEquals("S, 체크 상자, " + (want ? "켜짐" : "꺼짐"), d.narration(d.query("#c")), what + ": 내레이터");
        }
    }

    @Test
    void textfieldReportsTextInputAndTabMovesFocus() throws Exception {
        UiDocument d = doc("<textfield id=\"a\" x=\"20\" y=\"20\" width=\"100\"/><textfield id=\"b\" x=\"20\" y=\"60\" width=\"100\"/>");
        List<Boolean> events = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> events.add(on));
        paint(d, -1, -1);
        click(d, d.query("#a").x() + 5, d.query("#a").y() + 5);
        assertEquals(List.of(true), events);
        assertNotNull(d.caretScreen());
        d.keyPressed(UiKey.TAB, false, false);
        assertEquals(d.query("#b"), d.focusedElement());
        click(d, 300, 250);                                           // 빈 곳을 누르면 포커스 해제
        assertNull(d.focusedElement());
        assertEquals(false, events.get(events.size() - 1));
    }

    /** {@code <number>} 도 IME 조합창 자리(캐럿)를 알린다: 칸 안, 값 글자 끝, 치면 오른쪽으로. 읽기 전용이면 글 입력도 캐럿도 없다(code-issues 8.14-16). */
    @Test
    void numberReportsACaretForTheImeWindow() throws Exception {
        UiDocument d = doc("<number id=\"n\" x=\"20\" y=\"20\" value=\"5\" style=\"width: 80px\"/><number id=\"r\" x=\"20\" y=\"60\" value=\"5\" readonly=\"true\" style=\"width: 80px\"/>");
        List<Boolean> events = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> events.add(on));
        paint(d, -1, -1);
        var n = d.query("#n");
        click(d, n.x() + 5, n.y() + 5);
        assertEquals(List.of(true), events);
        int[] c = d.caretScreen();
        assertNotNull(c, "<number> 에 포커스가 있으면 캐럿이 있다");
        assertTrue(c[0] > n.x() + 4 && c[0] < n.x() + n.width(), "캐럿은 값 글자 '5' 의 끝: " + c[0]);
        assertEquals(n.y(), c[1]);
        d.charTyped('1');
        d.charTyped('2');
        paint(d, -1, -1);
        assertTrue(d.caretScreen()[0] > c[0], "두 글자를 치면 캐럿이 오른쪽으로 간다");
        var r = d.query("#r");
        click(d, r.x() + 5, r.y() + 5);
        assertEquals(r, d.focusedElement());
        assertEquals(false, events.get(events.size() - 1), "읽기 전용 칸은 글 입력을 켜지 않는다");
        assertNull(d.caretScreen(), "읽기 전용 칸은 조합창 자리가 없다");
    }

    // ---- scroll ----

    private static final String LIST = "<scroll id=\"s\" x=\"20\" y=\"20\" width=\"100\" height=\"50\">"
            + "<label id=\"l1\" text=\"A\" height=\"20\"/><label id=\"l2\" text=\"B\" height=\"20\"/>"
            + "<label id=\"l3\" text=\"C\" height=\"20\"/><label id=\"l4\" text=\"D\" height=\"20\"/></scroll>";

    @Test
    void scrollMovesContentWithTheWheelAndClampsAtTheEnds() throws Exception {
        UiDocument d = doc(LIST);
        int y0 = d.query("#l1").y();
        assertTrue(d.mouseScrolled(40, 30, -1.0), "아래로 휠");
        assertEquals(y0 - 12, d.query("#l1").y());
        for (int i = 0; i < 20; i++) d.mouseScrolled(40, 30, -1.0);
        assertEquals(30, y0 - d.query("#l1").y(), "내용 80 - 보이는 50 = 30 까지만");
        for (int i = 0; i < 20; i++) d.mouseScrolled(40, 30, 1.0);
        assertEquals(y0, d.query("#l1").y());
    }

    @Test
    void tabScrollsTheFocusedButtonIntoView() throws Exception {
        StringBuilder rows = new StringBuilder();
        for (int i = 1; i <= 6; i++) rows.append("<button id=\"b").append(i).append("\" text=\"").append(i).append("\" height=\"20\"/>");
        UiDocument d = doc("<scroll id=\"s\" x=\"20\" y=\"20\" width=\"100\" height=\"50\">" + rows + "</scroll>");
        UiElement s = d.query("#s");
        for (int i = 1; i <= 6; i++) {
            d.keyPressed(UiKey.TAB, false, false);
            UiElement b = d.query("#b" + i);
            assertEquals(b, d.focusedElement());
            assertTrue(b.y() >= s.y() && b.y() + b.height() <= s.y() + s.height(), "Tab 으로 고른 b" + i + " 가 스크롤 안에 다 보여야 한다: y=" + b.y());
        }
        d.keyPressed(UiKey.TAB, false, false);                           // 처음으로 돌아가면 위로 민다
        assertEquals(s.y(), d.query("#b1").y());
    }

    @Test
    void scrollOnlyHitsContentInsideItsViewport() throws Exception {
        UiDocument d = doc(LIST + "<button id=\"b\" x=\"200\" y=\"200\" text=\"x\"/>");
        assertEquals("s", d.hitTest(40, 30).parent.id() == null ? d.hitTest(40, 30).id() : d.hitTest(40, 30).parent.id());
        assertNull(d.hitTest(40, 80).id() == null || !"l4".equals(d.hitTest(40, 80).id()) ? null : "found", "뷰포트 밖의 잘린 항목은 눌리지 않는다");
    }

    @Test
    void scrollbarThumbDragMovesTheContent() throws Exception {
        UiDocument d = doc(LIST);
        UiElement s = d.query("#s");
        d.mousePressed(s.x() + s.width() - 2, s.y() + 5, 0);
        d.mouseDragged(s.x() + s.width() - 2, s.y() + 200);
        d.mouseReleased(s.x() + s.width() - 2, s.y() + 200, 0);
        assertEquals(30, s.y() - d.query("#l1").y());
    }

    @Test
    void scrollContentIsClippedWhenPainted() throws Exception {
        UiDocument d = doc(LIST);
        DrawList l = paint(d, -1, -1);
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.PushClip p && p.w() == 100 && p.h() == 50));
    }

    // ---- grid ----

    @Test
    void gridPlacesItemsInColumnsAndRows() throws Exception {
        UiDocument d = doc("<grid id=\"g\" x=\"10\" y=\"10\" columns=\"3\" gap=\"2\">"
                + "<panel id=\"a\" width=\"10\" height=\"8\"/><panel id=\"b\" width=\"20\" height=\"8\"/><panel id=\"c\" width=\"10\" height=\"8\"/>"
                + "<panel id=\"d\" width=\"10\" height=\"12\"/></grid>");
        assertEquals(10, d.query("#a").x());
        assertEquals(10 + 10 + 2, d.query("#b").x());
        assertEquals(10 + 10 + 2 + 20 + 2, d.query("#c").x());
        assertEquals(10, d.query("#d").x(), "다음 줄은 처음 열부터");
        assertEquals(10 + 8 + 2, d.query("#d").y());
        assertEquals(10 + 20 + 10 + 4, d.query("#g").width(), "자동 너비 = 열 너비 합 + 간격");
        assertEquals(8 + 2 + 12, d.query("#g").height());
    }

    // ---- tabs ----

    @Test
    void tabsShowOnlyTheSelectedTabAndSwitchOnClick() throws Exception {
        UiDocument d = doc("<tabs id=\"t\" x=\"10\" y=\"10\" width=\"200\" height=\"100\">"
                + "<tab title=\"One\"><label id=\"l1\" text=\"first\"/></tab><tab title=\"Two\"><label id=\"l2\" text=\"second\"/></tab></tabs>");
        DrawList l = paint(d, -1, -1);
        assertTrue(hasText(l, "first"));
        assertFalse(hasText(l, "second"));
        UiElement t = d.query("#t");
        click(d, t.x() + 14 + 3 + 6 + 20, t.y() + 3);                   // 두 번째 탭 머리글
        l = paint(d, -1, -1);
        assertFalse(hasText(l, "first"));
        assertTrue(hasText(l, "second"));
        assertTrue(d.query("#l2").y() >= t.y() + 10, "머리글 아래에 놓인다");
    }

    // ---- select ----

    @Test
    void selectOpensAPopupAndPickingAnOptionSetsTheValue() throws Exception {
        UiDocument d = doc("<select id=\"s\" x=\"20\" y=\"20\" width=\"80\" options=\"red,green,blue\" value=\"red\" onChange=\"changed\"/>");
        UiElement s = d.query("#s");
        paint(d, -1, -1);
        click(d, s.x() + 5, s.y() + 5);
        DrawList l = paint(d, -1, -1);
        assertTrue(hasText(l, "green") && hasText(l, "blue"), "팝업에 선택지가 보인다");
        DrawCommand.DrawText green = l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText t && t.text().equals("green"))
                .map(c -> (DrawCommand.DrawText) c).findFirst().orElseThrow();
        click(d, green.x() + 2, green.y() + 2);
        assertEquals("green", s.attr("value"));
        assertEquals(1, actions.size());
        assertFalse(hasText(paint(d, -1, -1), "blue"), "고르면 팝업이 닫힌다");
    }

    // ---- separator / item / dialog / tooltip ----

    @Test
    void separatorDrawsALineAcrossAColumn() throws Exception {
        UiDocument d = doc("<column x=\"10\" y=\"10\" width=\"100\" height=\"50\"><label text=\"a\"/><separator id=\"s\"/><label text=\"b\"/></column>");
        assertEquals(100, d.query("#s").width());
        assertEquals(1, d.query("#s").height());
    }

    @Test
    void itemDrawsAnItemIconWithItsCount() throws Exception {
        UiDocument d = doc("<item id=\"i\" item=\"minecraft:diamond\" count=\"3\" x=\"10\" y=\"10\"/>");
        DrawList l = paint(d, -1, -1);
        assertTrue(l.commands().contains(new DrawCommand.DrawItem("minecraft:diamond", 10, 10, 3)));
        assertEquals(16, d.query("#i").width());
    }

    @Test
    void modalDialogBlocksClicksOutsideAndDimsTheScreen() throws Exception {
        List<String> clicks = new ArrayList<>();
        java.util.function.Consumer<UiActions.Context> hit = ctx -> clicks.add(ctx.source().id());
        UiActions.register("hit", hit);
        try {
            UiDocument d = UiDocument.parse("<screen><button id=\"under\" x=\"10\" y=\"10\" text=\"under\" onClick=\"hit\"/>"
                    + "<dialog id=\"dlg\" width=\"120\" height=\"60\"><button id=\"ok\" text=\"OK\" onClick=\"hit\"/></dialog></screen>", new FixedMetrics());
            d.layout(400, 300);
            click(d, 15, 15);
            assertTrue(clicks.isEmpty(), "대화상자 밖의 버튼은 눌리지 않는다");
            UiElement ok = d.query("#ok");
            click(d, ok.x() + 2, ok.y() + 2);
            assertEquals(List.of("ok"), clicks);
            DrawList l = paint(d, -1, -1);
            assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.w() == 400 && f.h() == 300 && f.argb() == 0x90000000));
        } finally {
            UiActions.unregister("hit", hit);
        }
    }

    @Test
    void tooltipAppearsAfterHoveringForAWhile() throws Exception {
        UiDocument d = doc("<panel id=\"p\" x=\"20\" y=\"20\" width=\"50\" height=\"30\" tooltip=\"Hello tip\"/>");
        long[] now = {0};
        d.setClock(() -> now[0]);
        paint(d, 30, 30);
        assertFalse(hasText(paint(d, 30, 30), "Hello tip"), "바로는 나오지 않는다");
        now[0] += 600;
        assertTrue(hasText(paint(d, 30, 30), "Hello tip"));
        assertFalse(hasText(paint(d, 300, 200), "Hello tip"), "벗어나면 사라진다");
    }

    @Test
    void spaceTogglesAFocusedCheckbox() throws Exception {
        UiDocument d = doc("<checkbox id=\"c\" x=\"20\" y=\"20\" text=\"S\"/><button id=\"b\" x=\"100\" y=\"100\" text=\"b\"/>");
        d.keyPressed(UiKey.TAB, false, false);
        assertEquals(d.query("#c"), d.focusedElement());
        assertTrue(d.keyPressed(UiKey.SPACE, false, false));
        assertEquals("true", d.query("#c").attr("checked"));
        d.keyPressed(UiKey.SPACE, false, false);
        assertNull(d.query("#c").attr("checked"));
    }

    @Test
    void spaceKeyAndItsCharacterToggleACheckboxOnce() throws Exception {
        // SDL 글 입력이 켜져 있으면 Space 누름 뒤에 ' ' 글자가 따라온다: 한 번만 바뀌고 글자는 삼킨다(screen-replace-plan 4.7, code-issues 8.5-27)
        UiDocument d = doc("<checkbox id=\"c\" x=\"20\" y=\"20\" text=\"S\"/>");
        d.focus(d.query("#c"));
        assertTrue(d.keyPressed(UiKey.SPACE, false, false));
        assertTrue(d.charTyped(' '), "같은 누름의 글자는 다른 칸으로 가지 않는다");
        assertEquals("true", d.query("#c").attr("checked"));
        assertFalse(d.charTyped('a'));
    }

    @Test
    void selectOpensWithEnterAndArrowsPickWithKeyboard() throws Exception {
        UiDocument d = doc("<select id=\"s\" x=\"20\" y=\"20\" width=\"80\" options=\"red,green,blue\" value=\"red\" onChange=\"changed\"/>");
        d.keyPressed(UiKey.TAB, false, false);
        assertTrue(d.keyPressed(UiKey.ENTER, false, false));
        assertTrue(hasText(paint(d, -1, -1), "blue"), "Enter 로 열린다");
        d.keyPressed(UiKey.DOWN, false, false);
        d.keyPressed(UiKey.DOWN, false, false);
        d.keyPressed(UiKey.ENTER, false, false);
        assertEquals("blue", d.query("#s").attr("value"));
        assertFalse(hasText(paint(d, -1, -1), "green"), "고르면 닫힌다");
        d.keyPressed(UiKey.SPACE, false, false);                     // 다시 열고 Esc 로 닫기
        assertTrue(hasText(paint(d, -1, -1), "green"));
        d.keyPressed(UiKey.ESCAPE, false, false);
        assertFalse(hasText(paint(d, -1, -1), "green"));
    }

    @Test
    void widgetBackgroundColorsFollowTheBackgroundStyle() throws Exception {
        for (String tag : new String[] {"slider", "progress", "textfield", "select", "checkbox"}) {
            UiDocument d = doc("<" + tag + " id=\"w\" x=\"20\" y=\"20\" width=\"80\" height=\"14\" text=\"t\" background=\"#123456FF\"/>");
            DrawList l = paint(d, -1, -1);
            assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.argb() == 0xFF123456), tag);
        }
    }

    @Test
    void cssVariablesCanBeChangedFromJava() throws Exception {
        UiDocument d = UiDocument.parse("<screen><style>panel { background: var(--accent, #000000FF) }</style>"
                + "<panel id=\"p\" width=\"10\" height=\"10\"/></screen>", new FixedMetrics());
        d.layout(100, 100);
        assertTrue(paint(d, -1, -1).commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.argb() == 0xFF000000 && f.w() == 10));
        d.setVariable("accent", "#00FF00FF");
        assertTrue(paint(d, -1, -1).commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRect f && f.argb() == 0xFF00FF00 && f.w() == 10));
        assertEquals("#00FF00FF", d.variable("--accent"));
        d.setVariable("--accent", null);
        paint(d, -1, -1);
        assertNull(d.variable("accent"));
    }
}
