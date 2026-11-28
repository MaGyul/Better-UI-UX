package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * {@link UiDocument#hasRecentUserInput()}: 모듈이 사용자 동작에만 허락할 일(code-issues 8.1-14, {@code uiux:inventory} 의 WRITE 함수)을 가르는 값.
 * 실제 입력 진입점(누르기·떼기·키·글자)만 세고, 마우스 이동·끌기·스크롤과 스크립트의 합성 이벤트는 세지 않는다.
 */
class UserInputTest {
    private static UiDocument doc() throws Exception {
        UiDocument d = UiDocument.parse("<screen><button id='b' text='go'/><text-field id='f'/></screen>", new FixedMetrics());
        d.layout(300, 200);
        return d;
    }

    private static void assertMarks(String what, Consumer<UiDocument> input) throws Exception {
        UiDocument d = doc();
        assertFalse(d.hasRecentUserInput(), "입력 전에는 false");
        input.accept(d);
        assertTrue(d.hasRecentUserInput(), what + " 는 실제 입력이다");
    }

    @Test
    void freshDocumentHasNoUserInput() throws Exception {
        assertFalse(doc().hasRecentUserInput());
    }

    @Test
    void pressAndFreshKeyCount() throws Exception {
        assertMarks("마우스 누르기", d -> d.mousePressed(5, 5, 0));
        assertMarks("뗌을 본 키의 누르기", d -> {
            d.keyReleased(UiKey.TAB, false, false, null);
            d.keyPressed(UiKey.TAB, false, false);
        });
    }

    @Test
    void releaseCountsOnlyForAPressOnThisDocument() throws Exception {
        UiDocument d = doc();
        d.mouseReleased(5, 5, 0);                                       // 다른 곳에서 누른 버튼을 이 화면 위에서 뗐다
        assertFalse(d.hasRecentUserInput(), "이 문서에서 누르지 않은 버튼의 떼기는 세지 않는다");
    }

    @Test
    void heldKeyRepeatsAndCharsDoNotCount() throws Exception {
        UiDocument d = doc();
        for (int i = 0; i < 5; i++) d.keyPressed(UiKey.SPACE, false, false);   // 화면이 열리기 전부터 누르던 키의 자동 반복
        d.charTyped('w');
        assertFalse(d.hasRecentUserInput(), "뗌을 보지 못한 키의 누르기와 글자는 세지 않는다");
        d.keyReleased(UiKey.SPACE, false, false, null);
        assertFalse(d.hasRecentUserInput(), "키 떼기 자체는 입력이 아니다");
        d.keyPressed(UiKey.SPACE, false, false);
        assertTrue(d.hasRecentUserInput(), "뗀 뒤 다시 누르면 실제 입력이다");
    }

    @Test
    void scriptBusyInputStillCountsWhenPressed() throws Exception {
        UiDocument d = doc();
        d.setScriptBusy(true);                                          // 입력은 큐에 들어가도 누른 때를 적는다
        d.mousePressed(5, 5, 0);
        assertTrue(d.hasRecentUserInput());
        d.setScriptBusy(false);
    }

    @Test
    void hoverDragScrollAndSyntheticClicksDoNotCount() throws Exception {
        UiDocument d = doc();
        d.mouseDragged(5, 5);
        d.mouseScrolled(5, 5, 1);
        d.activate(d.query("#b"));                                      // 스크립트의 el.click() 기본 동작(합성 클릭)
        d.activate(d.query("#f"));
        assertFalse(d.hasRecentUserInput(), "이동·끌기·스크롤·합성 클릭은 사용자 입력이 아니다");
    }
}
