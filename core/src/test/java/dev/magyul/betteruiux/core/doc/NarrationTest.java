package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 내레이터에 넘기는 글(이름 + 역할 + 상태)과 읽는 때(호버, 포커스). */
class NarrationTest {
    private static UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    @Test
    void namesRolesAndStates() throws Exception {
        UiDocument d = doc("<button id='ok' text='OK'/>"
                + "<stack id='go' onClick='x'><image/><label text='Go'/></stack>"
                + "<checkbox id='snd' text='§aSound' checked='true'/>"
                + "<textfield id='name' placeholder='이름' value='Steve'/>"
                + "<slider id='vol' text='Volume' value='30'/>"
                + "<button id='icon' aria-label='설정 열기' text='⚙'/>"
                + "<button id='hidden' aria-hidden='true' text='x'/>");
        assertEquals("OK, 버튼", d.narration(d.query("#ok")));
        assertEquals("Go, 버튼", d.narration(d.query("#go")), "자식 글자를 이름으로");
        assertEquals("Sound, 체크 상자, 켜짐", d.narration(d.query("#snd")), "서식 코드는 뺀다");
        assertEquals("이름, 입력 칸, Steve", d.narration(d.query("#name")));
        assertEquals("Volume, 슬라이더, 30", d.narration(d.query("#vol")));
        assertEquals("설정 열기, 버튼", d.narration(d.query("#icon")), "aria-label 이 먼저");
        assertNull(d.narration(d.query("#hidden")));
    }

    /** 켜짐·꺼짐은 위젯·선택자·폼과 같은 HTML 식으로 읽는다(결정 D9): 빈 값·이름은 켜짐, 앞뒤 공백이 있어도 "false" 는 꺼짐. */
    @Test
    void checkedStateUsesTheSharedHtmlRule() throws Exception {
        UiDocument d = doc("<checkbox id='a' text='A' checked=''/><toggle id='b' text='B' checked='checked'/>"
                + "<checkbox id='c' text='C' checked=' False '/><radio id='e' text='E'/>");
        assertEquals("A, 체크 상자, 켜짐", d.narration(d.query("#a")));
        assertEquals("B, 체크 상자, 켜짐", d.narration(d.query("#b")));
        assertEquals("C, 체크 상자, 꺼짐", d.narration(d.query("#c")), "위젯은 꺼진 것으로 그리므로 내레이터도 꺼짐");
        assertEquals("E, 라디오 버튼, 꺼짐", d.narration(d.query("#e")));
    }

    @Test
    void speaksOnHoverChangeAndFocus() throws Exception {
        UiDocument d = doc("<column><button id='a' text='A' width='40' height='12'/><label id='l' text='just text' height='12'/>"
                + "<button id='b' text='B' width='40' height='12'/></column>");
        List<String> said = new ArrayList<>();
        d.setNarrator(said::add);
        UiElement a = d.query("#a"), l = d.query("#l");
        d.paint(new DrawList(), a.x() + 2, a.y() + 2);
        d.paint(new DrawList(), a.x() + 5, a.y() + 3);                    // 같은 단추 안에서 움직이면 다시 읽지 않는다
        d.paint(new DrawList(), l.x() + 2, l.y() + 2);                    // 보통 글자는 읽지 않는다
        assertEquals(List.of("A, 버튼"), said);
        d.keyPressed(UiKey.TAB, false, false);
        d.keyPressed(UiKey.TAB, false, false);
        assertEquals(List.of("A, 버튼", "A, 버튼", "B, 버튼"), said, "Tab 으로 포커스가 옮겨질 때마다");
    }
}
