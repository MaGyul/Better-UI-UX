package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** {@code <textarea>}: 줄바꿈, Ctrl+Enter, 자동 줄바꿈, 줄 단위 이동, 붙여넣기. 글자 폭은 6px(FixedMetrics). */
class TextAreaTest {
    private final List<String> submitted = new ArrayList<>();

    @AfterEach
    void cleanup() { UiActions.unregister("gt.send", onSend); }

    private final java.util.function.Consumer<UiActions.Context> onSend = c -> submitted.add(c.source().attr("value"));

    private UiDocument doc(String attrs) throws Exception {
        if (!UiActions.isRegistered("gt.send")) UiActions.register("gt.send", onSend);   // 이미 등록된 id 는 거절된다(D7)
        UiDocument d = UiDocument.parse("<screen><textarea id='t' x='10' y='10' " + attrs + "/></screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        d.focus(d.query("#t"));
        return d;
    }

    private static void type(UiDocument d, String s) {
        for (char c : s.toCharArray()) {
            if (c == '\n') d.keyPressed(UiKey.ENTER, false, false);
            else d.charTyped(c);
        }
        d.paint(new DrawList(), -1, -1);
    }

    @Test
    void enterMakesNewLinesAndCtrlEnterSubmits() throws Exception {
        UiDocument d = doc("onSubmit='gt.send'");
        type(d, "hello\nworld");
        assertEquals("hello\nworld", d.query("#t").attr("value"));
        d.keyPressed(UiKey.ENTER, true, false);
        assertEquals(List.of("hello\nworld"), submitted);
        assertEquals(4 * 9 + 8, d.query("#t").height(), "기본 4줄 높이");
    }

    /** {@code readonly}: textfield 처럼 고치기(글자, Enter 줄바꿈, 지우기, 붙여넣기, 잘라내기, IME)만 막고 이동·선택·복사·Ctrl+Enter 는 된다(code-issues {@code 3.1-readonly}). */
    @Test
    void readonlyBlocksEditingButKeepsSelectionCopyAndSubmit() throws Exception {
        UiDocument d = UiDocument.parse("<screen><textarea id='t' x='10' y='10' readonly='' value='ab' onSubmit='gt.send'/></screen>", new FixedMetrics());
        if (!UiActions.isRegistered("gt.send")) UiActions.register("gt.send", onSend);
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        String[] clip = {"zz"};
        d.setClipboardHandler(() -> clip[0], s -> clip[0] = s);
        List<Boolean> typing = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> typing.add(on));
        d.focus(d.query("#t"));
        assertEquals(List.of(false), typing, "IME 는 켜지 않는다");
        assertFalse(d.textEntryFocused());
        type(d, "x\ny");
        d.keyPressed(UiKey.BACKSPACE, false, false);
        d.keyPressed(UiKey.V, true, false);
        d.keyPressed(UiKey.A, true, false);
        d.keyPressed(UiKey.X, true, false);
        assertEquals("ab", d.query("#t").attr("value"), "글이 바뀌지 않는다");
        assertEquals("zz", clip[0], "잘라내기는 복사도 하지 않는다");
        d.keyPressed(UiKey.C, true, false);
        assertEquals("ab", clip[0], "선택과 복사는 된다");
        d.keyPressed(UiKey.ENTER, true, false);
        assertEquals(List.of("ab"), submitted, "Ctrl+Enter 는 보낸다");
        assertTrue(d.query("textarea:read-only") != null && d.query("textarea:read-write") == null, "textarea 도 :read-only");
    }

    @Test
    void longLinesWrapAtWords() throws Exception {
        UiDocument d = doc("width='68'");                              // 안쪽 폭 = 68 - 8 - 3 = 57px → 9글자
        type(d, "alpha beta gamma");
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        List<String> drawn = l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText).map(c -> ((DrawCommand.DrawText) c).text()).toList();
        assertTrue(drawn.containsAll(List.of("alpha", "beta", "gamma")), "단어 단위로 접힌다: " + drawn);
    }

    @Test
    void upDownHomeEndMoveByLine() throws Exception {
        UiDocument d = doc("width='200'");
        type(d, "abcdef\nxy\n12345");
        d.keyPressed(UiKey.UP, false, false);                          // 12345| → xy| (짧은 줄은 끝에)
        d.charTyped('!');
        assertEquals("abcdef\nxy!\n12345", d.query("#t").attr("value"));
        d.keyPressed(UiKey.UP, false, false);                          // xy!| (x=18) → abc|def
        d.charTyped('?');
        assertEquals("abc?def\nxy!\n12345", d.query("#t").attr("value"));
        d.keyPressed(UiKey.HOME, false, false);
        d.charTyped('>');
        assertEquals(">abc?def\nxy!\n12345", d.query("#t").attr("value"), "Home 은 그 줄의 처음");
        d.keyPressed(UiKey.END, true, false);
        d.charTyped('.');
        assertTrue(d.query("#t").attr("value").endsWith("12345."), "Ctrl+End 는 글 끝");
    }

    @Test
    void pasteKeepsNewLinesButTextfieldDoesNot() throws Exception {
        UiDocument d = doc("maxlength='20'");
        d.setClipboardHandler(() -> "one\r\ntwo\tthree", s -> { });
        d.keyPressed(UiKey.V, true, false);
        assertEquals("one\ntwo    three", d.query("#t").attr("value"), "줄바꿈은 남기고 탭은 공백 넷");
        d.keyPressed(UiKey.V, true, false);
        assertEquals(20, d.query("#t").attr("value").length(), "maxlength");
    }

    @Test
    void textareaJoinsForms() throws Exception {
        UiDocument d = UiDocument.parse("<screen><form id='f'><textarea name='memo' value='a&#10;b'/></form></screen>", new FixedMetrics());
        d.layout(300, 200);
        assertEquals("a\nb", d.formValues(d.query("#f")).get("memo"));
    }
}
