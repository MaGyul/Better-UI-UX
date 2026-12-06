package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 속성 패널에서 {@code <link>} 로 불러온 외부 스타일시트(.uicss)의 규칙을 고친다. */
class EditorExternalStyleTest {
    private static final int W = 700, H = 700;
    private static final String XML = "<screen><link rel=\"style\" href=\"t.uicss\"/><panel id=\"a\" class=\"card\" width=\"80\" height=\"40\"/></screen>";

    private static final class Host implements EditorHost {
        final Map<String, String> files = new HashMap<>(Map.of("t.uicss", ".card { padding: 8; }\n"));
        /** 이 글이 든 문서는 만들 수 없다(null 이면 모두 된다). */
        String failOn;
        /** 디스크의 문서 글(null 이면 알 수 없다). */
        String disk;

        @Override public String diskText() { return disk; }

        @Override public UiDocument load(String text) throws UiParseException {
            if (failOn != null && text.contains(failOn)) throw new UiParseException("boom", 1);
            return UiDocument.parse(text, new FixedMetrics());
        }

        @Override public void save(String text) throws IOException { }

        @Override public String title() { return "t.uiml"; }

        @Override public String readFile(String name) { return files.get(name); }

        @Override public void writeFile(String name, String text) { files.put(name, text); }
    }

    private static DrawList paint(EditorController e) {
        DrawList l = new DrawList();
        e.paint(l);
        return l;
    }

    private static DrawCommand.DrawText find(DrawList l, String text) {
        return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text))
                .map(c -> (DrawCommand.DrawText) c).reduce((x, y) -> y).orElse(null);
    }

    private static void click(EditorController e, int x, int y) {
        e.mouseMoved(x, y);
        e.mousePressed(x, y, 0);
        e.mouseReleased(x, y, 0);
    }

    private static EditorController selected(Host host) throws Exception {
        EditorController e = new EditorController(host, new FixedMetrics(), XML, W, H);
        int idx = e.document().layout().children.stream().filter(b -> "a".equals(b.id())).findFirst().orElseThrow().node.sourceIndex();
        e.select(idx);
        paint(e);
        return e;
    }

    private static void type(EditorController e, String s) {
        for (char c : s.toCharArray()) e.charTyped(c);
        e.keyPressed(EditorKey.ENTER, false, false);
    }

    private static void editPadding(EditorController e, String value) {
        DrawCommand.DrawText prop = find(paint(e), "padding");
        click(e, W - EditorController.RIGHT_W + 60 + 5, prop.y() + 2);
        for (int i = 0; i < 4; i++) e.keyPressed(EditorKey.BACKSPACE, false, false);
        type(e, value);
    }

    @Test
    void showsTheLinkedSheetAndEditsItsFile() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        DrawList l = paint(e);
        assertTrue(find(l, "- 스타일시트: t.uicss") != null, "외부 스타일시트 구역");
        assertTrue(find(l, "- .card") != null, "규칙 선택자");
        editPadding(e, "16");
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
        assertEquals(XML, e.text(), "문서 XML 은 그대로");
        assertFalse(e.isDirty(), "외부 파일 편집은 문서를 더럽히지 않는다");
    }

    @Test
    void undoAndRedoRestoreTheFile() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        editPadding(e, "16");
        e.undo();
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"));
        e.redo();
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
    }

    @Test
    void undoDoesNotSilentlyOverwriteALaterOutsideEdit() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        editPadding(e, "16");
        String outside = ".card { padding: 16; }\n.x { color: #FF0000; }\n";
        host.files.put("t.uicss", outside);                      // 그 뒤 VS Code 에서 같은 파일을 고쳤다
        e.undo();
        assertEquals(outside, host.files.get("t.uicss"), "바깥 편집을 지우지 않는다");
        assertTrue(e.status().contains("t.uicss"), e.status());
        String again = outside + ".y { color: #00FF00; }\n";
        host.files.put("t.uicss", again);                        // 묻는 사이 또 바뀌었다: 다시 묻는다
        e.undo();
        assertEquals(again, host.files.get("t.uicss"));
        e.undo();                                                // 같은 글에서 한 번 더 누르면 덮어쓴다
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"));
    }

    @Test
    void redoDoesNotSilentlyOverwriteALaterOutsideEdit() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        editPadding(e, "16");
        e.undo();
        String outside = ".card { padding: 8; }\n.x { color: #FF0000; }\n";
        host.files.put("t.uicss", outside);
        e.redo();
        assertEquals(outside, host.files.get("t.uicss"), "바깥 편집을 지우지 않는다");
        assertTrue(e.status().contains("t.uicss"), e.status());
        e.redo();
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
    }

    @Test
    void sheetEditStaysUndoableAfterMoreDocumentEditsThanTheSessionKeeps() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        editPadding(e, "16");                                    // 파일 편집
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
        for (int i = 0; i < 201; i++) e.alignSelected(i % 2 == 0 ? "center" : "bottom-right");   // 세션이 두는 200단계보다 하나 더
        for (int i = 0; i < 200; i++) e.undo();                  // 남은 문서 편집을 모두 되돌린다
        e.undo();                                                // 그다음은 파일 편집
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"), "버려진 문서 단계가 순서 기록에 남지 않는다");
    }

    @Test
    void failedDocumentEditKeepsTheSheetRedo() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        e.alignSelected("bottom-right");                         // 문서 편집
        editPadding(e, "16");                                    // 파일 편집
        e.undo();                                                // 파일 편집 되돌리기
        e.undo();                                                // 문서 편집 되돌리기
        assertEquals(XML, e.text());
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"));
        host.failOn = "anchor=\"center\"";
        e.alignSelected("center");                               // 문서를 만들 수 없는 편집: 쌓지 않는다
        assertEquals(XML, e.text());
        host.failOn = null;
        // 실패한 편집은 아무 일도 없던 것이다(code-issues 8.13-3): 다시 실행 순서가 그대로 남는다
        e.redo();
        assertNotEquals(XML, e.text(), "문서 다시 실행이 남아 있다");
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"));
        e.redo();
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"), "실패한 문서 편집이 파일 다시 실행을 지우지 않는다");
    }

    @Test
    void failedEditAtTheStepLimitKeepsTheOldestStep() throws Exception {
        // code-issues 8.13-3: 200단계가 찬 뒤 만들 수 없는 편집이 가장 오래된 단계를 버리지 않는다
        Host host = new Host();
        EditorController e = selected(host);
        for (int i = 0; i < 200; i++) e.alignSelected(i % 2 == 0 ? "bottom-right" : "top-left");
        host.failOn = "anchor=\"center\"";
        for (int i = 0; i < 3; i++) e.alignSelected("center");
        host.failOn = null;
        for (int i = 0; i < 200; i++) e.undo();
        assertEquals(XML, e.text(), "200단계를 모두 되돌릴 수 있다");
    }

    @Test
    void sheetUndoIsCappedLikeTheDocument() throws Exception {
        // code-issues 8.13-2: 파일 편집 기록도 200단계. 버린 단계는 순서 기록에서도 빠진다
        Host host = new Host();
        EditorController e = selected(host);
        for (int i = 0; i < 202; i++) editPadding(e, String.valueOf(10 + i));
        for (int i = 0; i < 205; i++) e.undo();
        assertEquals(".card { padding: 11; }\n", host.files.get("t.uicss"), "가장 오래된 두 단계는 버렸다");
    }

    @Test
    void outsideBrokenXmlKeepsTheSheetRedo() throws Exception {
        Host host = new Host();
        host.disk = XML;
        EditorController e = selected(host);
        e.alignSelected("bottom-right");                         // 문서 편집
        editPadding(e, "16");                                    // 파일 편집
        e.undo();
        e.undo();                                                // 문서는 저장한 글 그대로(바뀐 것 없음)
        assertEquals(XML, e.text());
        host.disk = XML + "<";                                   // 밖에서 깨진 XML 을 저장했다: 받아들였다가 되돌린다
        e.externalChanged();
        assertEquals(XML, e.text());
        e.redo();
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"), "되돌린 바깥 변경이 파일 다시 실행을 가리지 않는다");
    }

    @Test
    void dragDroppedBackInPlaceDoesNotHideTheSheetEdit() throws Exception {
        Host host = new Host();
        String xml = "<screen><link rel=\"style\" href=\"t.uicss\"/><panel id=\"a\" class=\"card\" x=\"200\" y=\"100\" width=\"80\" height=\"40\"/></screen>";
        EditorController e = new EditorController(host, new FixedMetrics(), xml, W, H);
        paint(e);
        editPaddingOf(e, "16");
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
        e.mousePressed(210, 110, 0);                            // 끌었다가 제자리에 놓는다
        for (int i = 1; i <= 5; i++) e.mouseDragged(210 + i * 4, 110 + i * 4);
        for (int i = 4; i >= 0; i--) e.mouseDragged(210 + i * 4, 110 + i * 4);
        e.mouseReleased(210, 110, 0);
        assertEquals(xml, e.text(), "제자리");
        e.undo();
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"), "바뀌지 않은 끌기는 되돌리기 단계가 아니다");
    }

    /** 캔버스에서 #a 를 눌러 고르고 padding 을 바꾼다. */
    private static void editPaddingOf(EditorController e, String value) {
        e.mouseMoved(210, 110);
        e.mousePressed(210, 110, 0);
        e.mouseReleased(210, 110, 0);
        editPadding(e, value);
    }

    @Test
    void undoFollowsTheOrderOfMixedEdits() throws Exception {
        Host host = new Host();
        EditorController e = selected(host);
        editPadding(e, "16");                                    // 1) 파일 편집
        e.alignSelected("center");                               // 2) 문서 편집
        String afterDoc = e.text();
        assertTrue(!afterDoc.equals(XML));
        e.undo();                                                // 문서 편집부터 되돌린다
        assertEquals(XML, e.text());
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
        e.undo();                                                // 그다음 파일 편집
        assertEquals(".card { padding: 8; }\n", host.files.get("t.uicss"));
        e.redo();
        assertEquals(".card { padding: 16; }\n", host.files.get("t.uicss"));
        e.redo();
        assertEquals(afterDoc, e.text());
    }

    @Test
    void newRuleIsAppendedToTheFile() throws Exception {
        Host host = new Host();
        host.files.put("t.uicss", ".other { color: #FFFFFF; }\n");     // 맞는 규칙이 없는 시트
        EditorController e = selected(host);
        DrawCommand.DrawText add = find(paint(e), "+ 새 규칙");
        assertTrue(add != null);
        click(e, W - EditorController.RIGHT_W + 60 + 5, add.y() + 2);
        type(e, "padding: 4");
        assertEquals(".other { color: #FFFFFF; }\n#a { padding: 4; }\n", host.files.get("t.uicss"));
    }
}
