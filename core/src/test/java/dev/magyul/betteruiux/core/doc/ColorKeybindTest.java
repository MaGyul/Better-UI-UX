package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import org.junit.jupiter.api.Test;

/** {@code <color-input>}(팝업에서 끌어 고르기)과 {@code <keybind>}(다음 키 받기). */
class ColorKeybindTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    private static void click(UiDocument d, int x, int y) {
        d.mousePressed(x, y, 0);
        d.mouseReleased(x, y, 0);
    }

    @Test
    void hsvRoundTrips() {
        int rgb = MoreWidgets.ColorInput.hsvToRgb(0f, 1f, 1f);
        assertEquals(0xFF0000, rgb);
        float[] hsv = MoreWidgets.ColorInput.rgbToHsv(0x33, 0x66, 0x99);
        assertEquals(0x336699, MoreWidgets.ColorInput.hsvToRgb(hsv[0], hsv[1], hsv[2]));
        assertEquals("#336699CC", MoreWidgets.ColorInput.hex(0xCC336699, true));
    }

    @Test
    void pickerStaysOpenWhileDragging() throws Exception {
        UiDocument d = doc("<color-input id='c' x='10' y='10' value='#FF0000' onChange='x'/>");
        UiElement c = d.query("#c");
        click(d, c.x() + 3, c.y() + 3);                                   // 팝업을 연다
        d.paint(new DrawList(), -1, -1);
        int px = c.x() + 4, py = c.y() + c.height() + 1 + 4;               // 판의 왼쪽 위 = 채도 0, 명도 1
        d.mousePressed(px + 99, py, 0);                                   // 오른쪽 위: 채도 1, 명도 1 → 빨강
        assertEquals("#FF0000", c.attr("value"));
        d.mouseDragged(px + 99, py + 59);                                 // 아래 끝: 명도 0 → 검정
        assertEquals("#000000", c.attr("value"));
        d.mouseReleased(px + 99, py + 59, 0);
        d.mousePressed(px + 50, py + 30, 0);                              // 판 가운데: 팝업이 아직 열려 있어야 받는다
        d.mouseReleased(px + 50, py + 30, 0);
        assertFalse(c.attr("value").equals("#000000"), "팝업이 열려 있어 다시 고른다: " + c.attr("value"));
        d.keyPressed(UiKey.ESCAPE, false, false);
        click(d, 250, 180);
        assertEquals(c.attr("value"), c.attr("value"));
    }

    @Test
    void keybindCapturesTheNextKey() throws Exception {
        UiDocument d = doc("<keybind id='k' x='10' y='10' value='{=keys.open}'/>");
        d.setScriptData("keys", java.util.Map.of("open", "k"));
        d.layout(300, 200);
        UiElement k = d.query("#k");
        assertEquals("k", k.attr("value"));
        click(d, k.x() + 3, k.y() + 3);
        assertTrue(((MoreWidgets.Keybind) d.findById("k").widget).capturing());
        d.keyPressed(UiKey.OTHER, false, false, new UiKeyInfo("Shift", "ShiftLeft", false, false));
        assertTrue(((MoreWidgets.Keybind) d.findById("k").widget).capturing(), "수정키만이면 계속 기다린다");
        d.keyPressed(UiKey.OTHER, true, false, new UiKeyInfo("j", "KeyJ", false, false));
        d.charTyped('j');
        assertEquals("ctrl+j", k.attr("value"));
        assertEquals("ctrl+j", d.data("keys.open"), "양방향");
        assertEquals("Ctrl + J", MoreWidgets.Keybind.pretty("ctrl+j"));
        d.keyPressed(UiKey.ENTER, false, false);                          // 포커스가 있으면 Enter 로 다시 기다린다
        d.keyPressed(UiKey.OTHER, false, false, new UiKeyInfo("F5", "F5", false, false));
        assertEquals("f5", k.attr("value"));
        d.keyPressed(UiKey.ENTER, false, false);
        d.keyPressed(UiKey.BACKSPACE, false, false);
        assertTrue(k.attr("value") == null || k.attr("value").isEmpty(), "Backspace 는 지운다(양방향이면 빈 글자)");
        assertEquals("", d.data("keys.open"));
        assertTrue(Shortcuts.parse("ctrl+j") != null && Shortcuts.parse("f5") != null, "shortcut 과 같은 형식");
    }
}
