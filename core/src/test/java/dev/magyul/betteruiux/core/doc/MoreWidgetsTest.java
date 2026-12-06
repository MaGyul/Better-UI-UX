package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 2차 내장 위젯: toggle, number, icon. */
class MoreWidgetsTest {
    private final List<String> actions = new ArrayList<>();

    @AfterEach
    void cleanup() { UiActions.unregister("changed", onChanged); }

    private final java.util.function.Consumer<UiActions.Context> onChanged =
            ctx -> actions.add(ctx.source().id() + ":" + ctx.source().attr("value") + ":" + ctx.source().attr("checked"));

    private UiDocument doc(String body) throws Exception {
        if (!UiActions.isRegistered("changed")) UiActions.register("changed", onChanged);   // 이미 등록된 id 는 거절된다(D7)
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(400, 300);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    private static void click(UiDocument d, int x, int y) {
        d.mousePressed(x, y, 0);
        d.mouseReleased(x, y, 0);
    }

    // ---- toggle ----

    @Test
    void toggleFlipsWithMouseAndKeysAndBindsTwoWay() throws Exception {
        UiDocument d = doc("<toggle id='t' x='20' y='20' text='Sound' onChange='changed' checked='{=opt.sound}'/>");
        UiElement t = d.query("#t");
        assertTrue(t.width() >= 20 + 4, "스위치 + 글자 폭");
        click(d, t.x() + 3, t.y() + 3);
        assertEquals("true", t.attr("checked"));
        assertEquals(true, d.data("opt.sound"), "양방향");
        d.focus(t);
        d.keyPressed(UiKey.LEFT, false, false);
        assertNull(t.attr("checked"), "← 는 끈다");
        d.keyPressed(UiKey.LEFT, false, false);
        assertNull(t.attr("checked"), "이미 꺼져 있으면 그대로");
        d.keyPressed(UiKey.SPACE, false, false);
        assertEquals("true", t.attr("checked"));
        assertEquals(3, actions.size());
        assertTrue(d.query("toggle:checked") != null, ":checked 선택자");
    }

    @Test
    void spaceKeyAndItsCharacterFlipAToggleOnce() throws Exception {
        // Space 누름 + 뒤따르는 ' ' 글자(SDL 글 입력이 켜진 동안): 한 번만 바뀐다(screen-replace-plan 4.7, code-issues 8.5-27)
        UiDocument d = doc("<toggle id='t' x='20' y='20' text='Sound'/>");
        UiElement t = d.query("#t");
        d.focus(t);
        assertTrue(d.keyPressed(UiKey.SPACE, false, false));
        assertTrue(d.charTyped(' '));
        assertEquals("true", t.attr("checked"));
    }

    /** {@code checked="checked"} 도 켜진 스위치다(HTML 식, 결정 D9): 전에는 꺼진 것으로 그려 ← 를 "이미 꺼짐" 으로 무시했다. */
    @Test
    void toggleReadsCheckedHtmlStyle() throws Exception {
        UiDocument d = doc("<toggle id='t' x='20' y='20' text='Sound' checked='checked'/>");
        UiElement t = d.query("#t");
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.FillRoundRect r && r.argb() == BuiltinWidgets.C_ACCENT
                || c instanceof DrawCommand.FillRect r2 && r2.argb() == BuiltinWidgets.C_ACCENT), "켜진 색으로 그린다");
        d.focus(t);
        d.keyPressed(UiKey.LEFT, false, false);
        assertNull(t.attr("checked"), "← 는 켜진 스위치를 끈다");
    }

    // ---- number ----

    @Test
    void numberStepsWithButtonsWheelAndKeys() throws Exception {
        UiDocument d = doc("<number id='n' x='20' y='20' width='60' value='5' min='0' max='10' step='2' onChange='changed'/>");
        UiElement n = d.query("#n");
        click(d, n.x() + n.width() - 3, n.y() + 2);                    // 위쪽 + 단추
        assertEquals("6", n.attr("value"), "min 기준 간격(0,2,4,6..)으로 맞춘다");
        click(d, n.x() + n.width() - 3, n.y() + n.height() - 2);       // 아래쪽 − 단추
        assertEquals("4", n.attr("value"));
        d.mouseScrolled(n.x() + 5, n.y() + 5, 1);
        assertEquals("6", n.attr("value"), "휠 위로 +");
        d.focus(n);
        d.keyPressed(UiKey.UP, false, true);
        assertEquals("10", n.attr("value"), "Shift+↑ 는 ×10, max 에서 멈춘다");
        d.keyPressed(UiKey.HOME, false, false);
        assertEquals("0", n.attr("value"));
        assertEquals(5, actions.size());
    }

    @Test
    void readonlyNumberKeepsItsValue() throws Exception {
        // code-issues 8.15-6: 단추·휠·화살표·글 입력이 값을 바꾸지 않는다
        UiDocument d = doc("<number id='n' x='20' y='20' width='60' value='5' min='0' max='10' readonly='readonly' onChange='changed'/>");
        UiElement n = d.query("#n");
        click(d, n.x() + n.width() - 3, n.y() + 2);
        d.mouseScrolled(n.x() + 5, n.y() + 5, 1);
        d.focus(n);
        d.keyPressed(UiKey.UP, false, false);
        d.keyPressed(UiKey.HOME, false, false);
        for (char c : "7".toCharArray()) d.charTyped(c);
        d.keyPressed(UiKey.BACKSPACE, false, false);
        d.keyPressed(UiKey.ENTER, false, false);
        assertEquals("5", n.attr("value"));
        assertEquals(List.of(), actions);
    }

    @Test
    void numberTypingCommitsOnEnterAndBlur() throws Exception {
        UiDocument d = doc("<number id='n' x='20' y='20' value='1.5' min='0' max='100' step='0.5' onSubmit='changed'/>"
                + "<textfield id='other' x='20' y='60'/>");
        UiElement n = d.query("#n");
        d.focus(n);
        for (char c : "42.3".toCharArray()) d.charTyped(c);          // 처음 치면 전체가 바뀐다
        assertEquals("1.5", n.attr("value"), "확정 전에는 그대로");
        d.keyPressed(UiKey.ENTER, false, false);
        assertEquals("42.5", n.attr("value"), "간격 0.5 에 맞춘다");
        assertEquals(List.of("n:42.5:null"), actions, "Enter 는 onSubmit");
        for (char c : "999".toCharArray()) d.charTyped(c);
        d.focus(d.query("#other"));
        assertEquals("100", n.attr("value"), "포커스를 잃으면 확정하고 max 로 자른다");
        d.focus(n);
        d.charTyped('x');
        d.focus(d.query("#other"));
        assertEquals("100", n.attr("value"), "숫자가 아닌 글자는 받지 않는다");
    }

    @Test
    void numberBindsTwoWay() throws Exception {
        UiDocument d = doc("<number id='n' x='20' y='20' value='{=qty}' min='1' max='64'/>");
        d.setScriptData("qty", 3.0);
        d.layout(400, 300);
        assertEquals("3", d.query("#n").attr("value"));
        d.focus(d.query("#n"));
        d.keyPressed(UiKey.UP, false, false);
        assertEquals(4.0, d.data("qty"));
    }

    // ---- icon ----

    @Test
    void iconIsASquareSpriteOrItem() throws Exception {
        UiDocument d = doc("<row><icon id='a' src='sprite:minecraft:icon/accessibility'/><icon id='b' item='minecraft:diamond' size='32'/></row>");
        assertEquals(16, d.query("#a").width());
        assertEquals(16, d.query("#a").height());
        assertEquals(32, d.query("#b").width());
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        assertTrue(l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawItem i && i.itemId().equals("minecraft:diamond")), "아이템 아이콘");
        assertTrue(l.commands().stream().anyMatch(c -> c.toString().contains("icon/accessibility")), "스프라이트 아이콘: " + l.commands());
    }

    @Test
    void newTagsAreKnownToTheLinter() {
        for (String t : List.of("toggle", "number", "icon")) assertTrue(TagSpecs.get(t) != null, t);
        assertEquals(Map.of(), Map.of());
    }
}
