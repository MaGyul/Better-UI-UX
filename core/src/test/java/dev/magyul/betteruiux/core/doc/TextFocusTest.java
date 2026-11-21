package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 글자 입력 칸의 포커스(screen-replace-plan 4.2·4.3). 컨테이너 호스트는 {@link UiDocument#textEntryFocused} 로 글자 키를 컨테이너 단축키보다
 * 먼저 문서에 줄지 정하고, 문서 밖의 것이 클릭을 받거나 화면을 떠나면 {@link UiDocument#blur} 로 포커스를 푼다.
 */
class TextFocusTest {
    private static final String BODY = "<screen><textfield id='t' x='10' y='10' width='60'/><textarea id='a' x='10' y='40' width='60'/>"
            + "<number id='n' x='10' y='90' width='60'/><checkbox id='c' x='10' y='120' text='c'/>"
            + "<slider id='s' x='100' y='10' width='60'/><button id='b' x='100' y='40' width='40' height='12' text='go'/></screen>";

    private static UiDocument doc() throws Exception {
        UiDocument d = UiDocument.parse(BODY, new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    @Test
    void onlyTextEntryWidgetsAcceptText() throws Exception {
        UiDocument d = doc();
        assertFalse(d.textEntryFocused(), "포커스가 없으면 false");
        for (String id : List.of("t", "a", "n")) {
            d.focus(d.query("#" + id));
            assertTrue(d.textEntryFocused(), id + " 는 글자를 받는다");
            assertTrue(d.findById(id).widget.acceptsText());
        }
        for (String id : List.of("c", "s")) {
            d.focus(d.query("#" + id));
            assertEquals(id, d.focusedElement().id());
            assertFalse(d.textEntryFocused(), id + " 는 포커스를 받아도 글자 칸이 아니다(E·숫자 키는 컨테이너로)");
        }
    }

    @Test
    void numberInputTurnsTextInputOnAndOff() throws Exception {
        UiDocument d = doc();
        List<Boolean> events = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> events.add(on));
        d.focus(d.query("#n"));
        assertEquals(List.of(true), events, "number 도 SDL 글 입력을 켠다(아니면 숫자가 오지 않는다)");
        d.focus(null);
        assertEquals(List.of(true, false), events);
    }

    @Test
    void blurClearsFocusAndStopsTextInput() throws Exception {
        UiDocument d = doc();
        List<Boolean> events = new ArrayList<>();
        d.setTextInputHandler((on, x, y, w, h) -> events.add(on));
        d.focus(d.query("#t"));
        d.charTyped('q');
        d.blur();
        assertNull(d.focusedElement());
        assertFalse(d.textEntryFocused());
        assertEquals(List.of(true, false), events, "글 입력을 끈다");
        assertEquals("q", d.query("#t").attr("value"), "친 글은 남는다");
        d.blur();                                                       // 포커스가 없으면 아무 일도 없다
        assertEquals(List.of(true, false), events);
    }

    @Test
    void blurWaitsForABusyScript() throws Exception {
        UiDocument d = doc();
        d.focus(d.query("#t"));
        d.setScriptBusy(true);
        d.blur();                                                       // 스크립트가 DOM 을 쓰는 중: 다른 입력처럼 줄을 선다
        assertEquals("t", d.focusedElement().id());
        d.setScriptBusy(false);
        d.paint(new DrawList(), -1, -1);                                // 줄 선 입력을 처리한다
        assertNull(d.focusedElement());
    }
}
