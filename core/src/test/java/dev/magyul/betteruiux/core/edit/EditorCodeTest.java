package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 인게임 코드 편집기: 열기(File 메뉴, ingame 설정), 입력과 저장(연결 파일·문서), 깨진 XML 거절, Esc 확인, 밖의 변경, 찾기. */
class EditorCodeTest {
    private static final String XML = "<screen>\n  <link href=\"theme.uicss\"/>\n  <panel width=\"100\" height=\"80\"/>\n</screen>";

    private static final class Host implements EditorHost {
        final Map<String, String> files = new HashMap<>(Map.of("theme.uicss", "panel {\n  padding: 4;\n}\n"));
        String disk = XML, clip = "";
        boolean ingame;
        /** 이 글이 든 문서는 {@link #passes} 번 만든 뒤부터 만들 수 없다(null 이면 모두 된다). */
        String failOn;
        int passes;

        @Override public UiDocument load(String text) throws UiParseException {
            if (failOn != null && text.contains(failOn) && passes-- <= 0) throw new UiParseException("boom", 1);
            return UiDocument.parse(text, new FixedMetrics());
        }

        @Override public void save(String text) { disk = text; }

        @Override public String title() { return "t.uiml"; }

        @Override public String diskText() { return disk; }

        @Override public String readFile(String name) { return files.get(name); }

        @Override public void writeFile(String name, String text) { files.put(name, text); }

        @Override public String clipboard() { return clip; }

        @Override public void setClipboard(String text) { clip = text; }

        @Override public boolean preferInGameCode() { return ingame; }
    }

    private static DrawList paint(EditorController e) {
        DrawList l = new DrawList();
        e.paint(l);
        return l;
    }

    private static boolean drawn(DrawList l, String text) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().contains(text));
    }

    private static void type(EditorController e, String s) {
        for (char c : s.toCharArray()) {
            if (c == '\n') e.keyPressed(EditorKey.ENTER, false, false);
            else e.charTyped(c);
        }
    }

    private static EditorController editor(Host h) throws UiParseException {
        EditorController e = new EditorController(h, new FixedMetrics(), XML, 640, 400);
        paint(e);
        return e;
    }

    @Test
    void fileMenuOffersInGameEditingForDocumentAndLinkedFiles() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.mouseMoved(8, 8);
        e.mousePressed(8, 8, 0);
        e.mouseReleased(8, 8, 0);
        DrawList l = paint(e);
        assertTrue(drawn(l, "게임 안에서 편집: t.uiml"));
        assertTrue(drawn(l, "게임 안에서 편집: theme.uicss"));
    }

    @Test
    void editAndSaveLinkedStylesheet() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 2);
        assertTrue(e.isCodeOpen());
        assertTrue(e.isEditingField(), "글자 입력(IME)을 받는다");
        assertNotNull(e.caretScreen());
        DrawList l = paint(e);
        assertTrue(drawn(l, "코드: theme.uicss"));
        assertTrue(drawn(l, "padding"), "본문이 그려진다");

        e.keyPressed(EditorKey.END, false, false);                // 2번 줄 끝
        type(e, "\ncolor: red;");
        assertEquals("panel {\n  padding: 4;\n  color: red;\n}\n", e.codeText());
        assertEquals("panel {\n  padding: 4;\n}\n", h.files.get("theme.uicss"), "저장 전에는 파일이 그대로");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals("panel {\n  padding: 4;\n  color: red;\n}\n", h.files.get("theme.uicss"));
        assertTrue(e.codeMessage().contains("theme.uicss"), e.codeMessage());
        e.keyPressed(EditorKey.ESCAPE, false, false);
        assertFalse(e.isCodeOpen(), "저장했으니 한 번에 닫힌다");
    }

    @Test
    void savingTheDocumentUpdatesTheVisualEditorAndIsUndoable() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 3);
        e.keyPressed(EditorKey.HOME, false, false);
        e.keyPressed(EditorKey.END, false, true);                 // 3번 줄 고르기
        type(e, "<label text=\"hi\"/>");
        e.keyPressed(EditorKey.S, true, false);
        String expected = "<screen>\n  <link href=\"theme.uicss\"/>\n  <label text=\"hi\"/>\n</screen>";
        assertEquals(expected, e.text(), "비주얼 에디터의 글이 된다");
        assertEquals(expected, h.disk, "파일에도 저장");
        e.keyPressed(EditorKey.ESCAPE, false, false);
        assertFalse(e.isCodeOpen());
        e.undo();
        assertEquals(XML, e.text(), "비주얼 에디터에서 되돌릴 수 있다");
    }

    @Test
    void documentSaveRolledBackOnReloadFailureIsNotRedone() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 3);
        e.keyPressed(EditorKey.HOME, false, false);
        e.keyPressed(EditorKey.END, false, true);                 // 3번 줄 고르기
        type(e, "<label text=\"ZAP\"/>");
        h.failOn = "ZAP";
        h.passes = 1;                                             // 저장 전 검사는 지나고, 편집 뒤 다시 만들 때 실패한다
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(XML, e.text(), "문서를 만들지 못한 저장은 되돌려진다");
        assertEquals(XML, h.disk, "파일에 쓰지 않는다");
        h.failOn = null;
        e.redo();
        assertEquals(XML, e.text(), "되돌린 글은 다시 실행 목록에 남지 않는다");
    }

    @Test
    void brokenXmlIsNotSavedAndTheLineIsMarked() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 1);
        e.keyPressed(EditorKey.A, true, false);
        type(e, "<screen>\n  <panel>\n</screen>");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(XML, e.text());
        assertEquals(XML, h.disk);
        assertTrue(e.codeMessage().contains("XML"), e.codeMessage());
        assertTrue(e.isCodeOpen());
    }

    @Test
    void escapeAsksOnceWhenThereAreUnsavedChanges() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        type(e, "x");
        e.keyPressed(EditorKey.ESCAPE, false, false);
        assertTrue(e.isCodeOpen(), "처음 Esc 는 알리기만");
        assertTrue(e.codeMessage().contains("Esc"), e.codeMessage());
        e.keyPressed(EditorKey.ESCAPE, false, false);
        assertFalse(e.isCodeOpen());
        assertEquals("panel {\n  padding: 4;\n}\n", h.files.get("theme.uicss"), "버리고 닫았다");
    }

    @Test
    void f8ClosesCodeEditorFirst() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        e.requestExit();
        assertFalse(e.isCodeOpen());
    }

    @Test
    void outsideChangeReloadsCleanEditorButNotDirtyOne() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        h.files.put("theme.uicss", "panel { padding: 9; }\n");
        e.externalChanged();
        assertEquals("panel { padding: 9; }\n", e.codeText());

        type(e, "y");
        h.files.put("theme.uicss", "changed again\n");
        e.externalChanged();
        assertTrue(e.codeText().startsWith("y"), e.codeText());
        e.keyPressed(EditorKey.S, true, false);
        assertEquals("changed again\n", h.files.get("theme.uicss"), "밖에서 바뀐 파일은 한 번 묻는다");
        e.keyPressed(EditorKey.S, true, false);
        assertTrue(h.files.get("theme.uicss").startsWith("y"));
    }

    @Test
    void outsideChangeToTheDocumentReloadsItsCleanCodeWindow() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 1);
        String outside = XML.replace("width=\"100\"", "width=\"120\"");
        h.disk = outside;
        e.externalChanged();
        assertEquals(outside, e.text(), "비주얼 에디터가 받아들인다");
        assertEquals(outside, e.codeText(), "문서 코드 창도 새 글로");
    }

    @Test
    void savingTheDocumentFromADirtyCodeWindowAsksOnceAfterOutsideChange() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 3);
        e.keyPressed(EditorKey.HOME, false, false);
        e.keyPressed(EditorKey.END, false, true);                 // 3번 줄 고르기
        type(e, "<label text=\"hi\"/>");
        String mine = e.codeText();
        String outside = XML.replace("width=\"100\"", "width=\"120\"");
        h.disk = outside;                                        // VS Code 에서 고쳐 저장
        e.externalChanged();
        assertEquals(mine, e.codeText(), "저장하지 않은 코드 창 글은 그대로");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(outside, h.disk, "밖에서 바뀐 문서는 조용히 덮어쓰지 않고 한 번 묻는다");
        assertTrue(e.isCodeOpen());
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(mine, h.disk, "한 번 더 저장하면 덮어쓴다");
        assertEquals(mine, e.text());
    }

    @Test
    void outsideLineEndingChangeIsFollowedOnSave() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        h.files.put("theme.uicss", "panel {\r\n  padding: 4;\r\n}\r\n");   // 밖에서 CRLF 로만 바꿨다
        e.externalChanged();
        type(e, "x");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals("xpanel {\r\n  padding: 4;\r\n}\r\n", h.files.get("theme.uicss"), "LF 로 연 파일도 지금 파일의 줄바꿈으로 저장");
    }

    @Test
    void documentCodeWindowAsksOnceWhenTheDiskChangedBeforeItOpened() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        String outside = XML.replace("width=\"100\"", "width=\"120\"");
        h.disk = outside;                                        // 알림(감시)이 오기 전에 연다
        e.openCode(null, 1);
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(outside, h.disk, "비주얼 세션이 보지 못한 디스크 글은 덮어쓰기 전에 묻는다");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(XML, h.disk, "두 번째는 한 번만 묻고 쓴다");
    }

    @Test
    void ingameSettingRoutesExternalOpenToCodeEditor() throws Exception {
        Host h = new Host();
        h.ingame = true;
        EditorController e = editor(h);
        e.keyPressed(EditorKey.E, true, false);
        assertTrue(e.isCodeOpen());
        assertEquals(XML, e.codeText());
    }

    @Test
    void findSelectsMatchesAndClipboardWorks() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 1);
        e.keyPressed(EditorKey.F, true, false);
        type(e, "panel");
        paint(e);
        e.keyPressed(EditorKey.ESCAPE, false, false);             // 찾기 칸 닫기(편집기는 열린 채)
        assertTrue(e.isCodeOpen());
        e.keyPressed(EditorKey.C, true, false);
        assertEquals("panel", h.clip, "찾은 글이 골라져 있다");
    }
}
