package dev.magyul.betteruiux.mc26.input;

import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.core.doc.UiKey;
import net.minecraft.client.input.KeyEvent;

/** 게임 키 → 문서(위젯) 키. 에디터 클래스를 불러오지 않도록 {@link McEditorKeys} 와 따로 둔다. */
public final class McUiKeys {
    private McUiKeys() {}

    public static UiKey map(KeyEvent e) {
        int k = e.key();
        if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER) return UiKey.ENTER;
        if (k == InputConstants.KEY_SPACE) return UiKey.SPACE;
        if (k == InputConstants.KEY_ESCAPE) return UiKey.ESCAPE;
        if (k == InputConstants.KEY_BACKSPACE) return UiKey.BACKSPACE;
        if (k == InputConstants.KEY_DELETE) return UiKey.DELETE;
        if (k == InputConstants.KEY_LEFT) return UiKey.LEFT;
        if (k == InputConstants.KEY_RIGHT) return UiKey.RIGHT;
        if (k == InputConstants.KEY_UP) return UiKey.UP;
        if (k == InputConstants.KEY_DOWN) return UiKey.DOWN;
        if (k == InputConstants.KEY_HOME) return UiKey.HOME;
        if (k == InputConstants.KEY_END) return UiKey.END;
        if (k == InputConstants.KEY_TAB) return UiKey.TAB;
        if (k == InputConstants.KEY_A) return UiKey.A;
        if (k == InputConstants.KEY_C) return UiKey.C;
        if (k == InputConstants.KEY_V) return UiKey.V;
        if (k == InputConstants.KEY_X) return UiKey.X;
        return UiKey.OTHER;
    }

    private static final int[] LETTERS = {InputConstants.KEY_A, InputConstants.KEY_B, InputConstants.KEY_C, InputConstants.KEY_D, InputConstants.KEY_E,
        InputConstants.KEY_F, InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_I, InputConstants.KEY_J, InputConstants.KEY_K,
        InputConstants.KEY_L, InputConstants.KEY_M, InputConstants.KEY_N, InputConstants.KEY_O, InputConstants.KEY_P, InputConstants.KEY_Q,
        InputConstants.KEY_R, InputConstants.KEY_S, InputConstants.KEY_T, InputConstants.KEY_U, InputConstants.KEY_V, InputConstants.KEY_W,
        InputConstants.KEY_X, InputConstants.KEY_Y, InputConstants.KEY_Z};
    private static final int[] DIGITS = {InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4,
        InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8, InputConstants.KEY_9};
    private static final int[] NUMPAD = {InputConstants.KEY_NUMPAD0, InputConstants.KEY_NUMPAD1, InputConstants.KEY_NUMPAD2, InputConstants.KEY_NUMPAD3,
        InputConstants.KEY_NUMPAD4, InputConstants.KEY_NUMPAD5, InputConstants.KEY_NUMPAD6, InputConstants.KEY_NUMPAD7, InputConstants.KEY_NUMPAD8,
        InputConstants.KEY_NUMPAD9};
    private static final int[] FKEYS = {InputConstants.KEY_F1, InputConstants.KEY_F2, InputConstants.KEY_F3, InputConstants.KEY_F4, InputConstants.KEY_F5,
        InputConstants.KEY_F6, InputConstants.KEY_F7, InputConstants.KEY_F8, InputConstants.KEY_F9, InputConstants.KEY_F10, InputConstants.KEY_F11,
        InputConstants.KEY_F12};
    /** 이름 있는 키: {게임 키, key, code}. 게임의 키 번호는 버전마다 다를 수 있어 숫자가 아니라 InputConstants 로 맞춘다. */
    private static final Object[][] NAMED = {
        {InputConstants.KEY_SPACE, " ", "Space"}, {InputConstants.KEY_RETURN, "Enter", "Enter"}, {InputConstants.KEY_NUMPADENTER, "Enter", "NumpadEnter"},
        {InputConstants.KEY_ESCAPE, "Escape", "Escape"}, {InputConstants.KEY_BACKSPACE, "Backspace", "Backspace"}, {InputConstants.KEY_TAB, "Tab", "Tab"},
        {InputConstants.KEY_DELETE, "Delete", "Delete"}, {InputConstants.KEY_INSERT, "Insert", "Insert"}, {InputConstants.KEY_HOME, "Home", "Home"},
        {InputConstants.KEY_END, "End", "End"}, {InputConstants.KEY_PAGEUP, "PageUp", "PageUp"}, {InputConstants.KEY_PAGEDOWN, "PageDown", "PageDown"},
        {InputConstants.KEY_RIGHT, "ArrowRight", "ArrowRight"}, {InputConstants.KEY_LEFT, "ArrowLeft", "ArrowLeft"},
        {InputConstants.KEY_DOWN, "ArrowDown", "ArrowDown"}, {InputConstants.KEY_UP, "ArrowUp", "ArrowUp"},
        {InputConstants.KEY_LSHIFT, "Shift", "ShiftLeft"}, {InputConstants.KEY_RSHIFT, "Shift", "ShiftRight"},
        {InputConstants.KEY_LCONTROL, "Control", "ControlLeft"}, {InputConstants.KEY_RCONTROL, "Control", "ControlRight"},
        {InputConstants.KEY_LALT, "Alt", "AltLeft"}, {InputConstants.KEY_RALT, "Alt", "AltRight"},
        {InputConstants.KEY_LGUI, "Meta", "MetaLeft"}, {InputConstants.KEY_RGUI, "Meta", "MetaRight"},
        {InputConstants.KEY_CAPSLOCK, "CapsLock", "CapsLock"}, {InputConstants.KEY_MINUS, "-", "Minus"}, {InputConstants.KEY_EQUALS, "=", "Equal"},
        {InputConstants.KEY_LBRACKET, "[", "BracketLeft"}, {InputConstants.KEY_RBRACKET, "]", "BracketRight"}, {InputConstants.KEY_BACKSLASH, "\\", "Backslash"},
        {InputConstants.KEY_SEMICOLON, ";", "Semicolon"}, {InputConstants.KEY_APOSTROPHE, "'", "Quote"}, {InputConstants.KEY_COMMA, ",", "Comma"},
        {InputConstants.KEY_PERIOD, ".", "Period"}, {InputConstants.KEY_SLASH, "/", "Slash"}, {InputConstants.KEY_GRAVE, "`", "Backquote"}};

    private static int indexOf(int[] a, int k) {
        for (int i = 0; i < a.length; i++) if (a[i] == k) return i;
        return -1;
    }

    /** 스크립트 KeyboardEvent 의 key/code(브라우저와 같은 이름). */
    public static dev.magyul.betteruiux.core.doc.UiKeyInfo info(KeyEvent e) {
        int k = e.key();
        boolean shift = e.hasShiftDown(), alt = e.hasAltDown();
        int i;
        if ((i = indexOf(LETTERS, k)) >= 0) {
            char c = (char) ('a' + i);
            return new dev.magyul.betteruiux.core.doc.UiKeyInfo(String.valueOf(shift ? Character.toUpperCase(c) : c), "Key" + Character.toUpperCase(c), alt, false);
        }
        if ((i = indexOf(DIGITS, k)) >= 0) return new dev.magyul.betteruiux.core.doc.UiKeyInfo(String.valueOf((char) ('0' + i)), "Digit" + i, alt, false);
        if ((i = indexOf(NUMPAD, k)) >= 0) return new dev.magyul.betteruiux.core.doc.UiKeyInfo(String.valueOf((char) ('0' + i)), "Numpad" + i, alt, false);
        if ((i = indexOf(FKEYS, k)) >= 0) return new dev.magyul.betteruiux.core.doc.UiKeyInfo("F" + (i + 1), "F" + (i + 1), alt, false);
        for (Object[] n : NAMED) {
            if ((int) n[0] == k) return new dev.magyul.betteruiux.core.doc.UiKeyInfo((String) n[1], (String) n[2], alt, false);
        }
        return new dev.magyul.betteruiux.core.doc.UiKeyInfo("Unidentified", "", alt, false);
    }
}
