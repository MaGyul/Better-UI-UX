package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.i18n.I18n;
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
    void documentCodeWindowAsksAgainWhenTheDiskChangesAfterItAsked() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 3);
        e.keyPressed(EditorKey.HOME, false, false);
        e.keyPressed(EditorKey.END, false, true);                 // 3번 줄 고르기
        type(e, "<label text=\"hi\"/>");
        String mine = e.codeText();
        String first = XML.replace("width=\"100\"", "width=\"120\"");
        h.disk = first;                                          // 바깥 변경 1
        e.externalChanged();
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(first, h.disk, "처음에는 묻는다");
        String second = XML.replace("width=\"100\"", "width=\"140\"");
        h.disk = second;                                         // 물은 뒤 바깥 변경 2
        e.externalChanged();
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(second, h.disk, "물어본 뒤 또 바뀐 디스크 글은 다시 묻는다");
        assertEquals(I18n.tr("better_uiux.editor.status.changed_on_disk"), e.codeMessage());
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(mine, h.disk, "그 다음에야 덮어쓴다");
    }

    @Test
    void linkedCodeWindowAsksAgainWhenTheFileChangesAfterItAsked() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        type(e, "x");
        h.files.put("theme.uicss", "a {}\n");
        e.externalChanged();
        e.keyPressed(EditorKey.S, true, false);
        assertEquals("a {}\n", h.files.get("theme.uicss"), "처음에는 묻는다");
        h.files.put("theme.uicss", "b {}\n");
        e.externalChanged();
        e.keyPressed(EditorKey.S, true, false);
        assertEquals("b {}\n", h.files.get("theme.uicss"), "물어본 뒤 또 바뀌었으면 다시 묻는다");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals("xpanel {\n  padding: 4;\n}\n", h.files.get("theme.uicss"));
    }

    @Test
    void outsideChangeWhileTheVisualSessionIsDirtyOnlyWarnsTheDocumentCodeWindow() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.add("label");                                           // 비주얼 에디터에 저장하지 않은 변경
        assertTrue(e.isDirty());
        String mine = e.text();
        e.openCode(null, 1);
        assertEquals(mine, e.codeText());
        String outside = XML.replace("width=\"100\"", "width=\"120\"");
        h.disk = outside;
        e.externalChanged();
        assertEquals(mine, e.text(), "비주얼 세션은 받아들이지 않는다");
        assertEquals(mine, e.codeText(), "코드 창 글도 그대로");
        assertEquals(I18n.tr("better_uiux.editor.code.external_conflict"), e.codeMessage());
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(outside, h.disk, "저장할 때 한 번 묻는다");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(mine, h.disk, "두 번째에 쓴다");
    }

    @Test
    void outsideBrokenXmlLoadsIntoACleanDocumentCodeWindow() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 1);
        String broken = XML + "<";
        h.disk = broken;
        e.externalChanged();
        assertEquals(XML, e.text(), "비주얼 에디터는 지금 화면을 지킨다");
        assertEquals(broken, e.codeText(), "코드 창은 깨진 글을 보여 고칠 수 있게 한다");
        e.keyPressed(EditorKey.END, true, false);
        e.keyPressed(EditorKey.BACKSPACE, false, false);          // 고친다
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(XML, h.disk, "코드 창은 깨진 글을 보고 고쳤다: 다시 묻지 않고 쓴다");
        assertFalse(e.isDirty());
    }

    @Test
    void cleanDocumentCodeWindowFollowsTheFileBackFromBrokenXml() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 1);
        h.disk = XML + "<";
        e.externalChanged();                                        // 깨진 글이 코드 창에 들어온다(diskBase 는 그대로)
        h.disk = XML;                                               // 밖에서 되돌렸다: 비주얼 세션 쪽에서는 바뀐 것이 없다
        e.externalChanged();
        assertEquals(XML, e.codeText(), "고치지 않은 코드 창은 되돌린 파일을 다시 보여 준다");
        e.keyPressed(EditorKey.END, true, false);
        e.keyPressed(EditorKey.ENTER, false, false);
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(XML + "\n", h.disk, "코드 창의 바탕이 디스크 글이라 묻지 않고 쓴다");
    }

    @Test
    void visualSaveStillAsksAfterOutsideBrokenXml() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode(null, 1);
        String broken = XML + "<";
        h.disk = broken;
        e.externalChanged();
        e.keyPressed(EditorKey.ESCAPE, false, false);
        assertFalse(e.isCodeOpen());
        assertFalse(e.save(), "비주얼 세션의 바탕(diskBase)은 그대로: 깨진 디스크 글을 덮어쓰기 전에 묻는다");
        assertEquals(broken, h.disk);
    }

    @Test
    void outsideLineEndingOnlyChangeOfTheDocumentIsFollowed() throws Exception {
        String crlf = XML.replace("\n", "\r\n");
        Host h = new Host();
        h.disk = crlf;
        EditorController e = new EditorController(h, new FixedMetrics(), crlf, 640, 400);
        paint(e);
        e.openCode(null, 3);
        h.disk = XML;                                            // 밖에서 LF 로만 바꿨다
        e.externalChanged();
        e.keyPressed(EditorKey.END, false, false);
        type(e, " ");
        e.keyPressed(EditorKey.S, true, false);
        assertEquals(XML.replace("height=\"80\"/>", "height=\"80\"/> "), h.disk, "묻지 않고 지금 파일의 줄바꿈(LF)으로 저장");

        String mixed = "<screen>\r\n  <link href=\"theme.uicss\"/>\n  <panel width=\"100\" height=\"80\"/>\r\n</screen>";
        String flipped = "<screen>\n  <link href=\"theme.uicss\"/>\r\n  <panel width=\"100\" height=\"80\"/>\n</screen>";
        Host m = new Host();
        m.disk = mixed;
        EditorController f = new EditorController(m, new FixedMetrics(), mixed, 640, 400);
        paint(f);
        f.openCode(null, 3);
        m.disk = flipped;                                        // 섞인 파일의 줄바꿈만 밖에서 바꿨다
        f.externalChanged();
        f.keyPressed(EditorKey.END, false, false);
        type(f, " ");
        f.keyPressed(EditorKey.S, true, false);
        assertEquals(flipped.replace("height=\"80\"/>", "height=\"80\"/> "), m.disk, "줄마다 지금 파일의 줄바꿈으로");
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

    /** F11d: 코드 편집기의 마우스(클릭 커서, 두 번 낱말, 세 번 줄, Shift+클릭, 끌기, 휠, 스크롤 막대, 오른쪽 클릭 메뉴). */
    @Test
    void mouseDrivesTheCodeEditor() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        paint(e);
        String text = e.codeText();
        int pad = text.indexOf("padding");
        assertTrue(pad > 0);

        int[] p = e.codePointOf(pad + 2);
        e.mousePressed(p[0] + 1, p[1], 0);
        e.mouseReleased(p[0] + 1, p[1], 0);
        assertEquals(pad + 2, e.codeSelection()[0], "클릭한 글자 사이에 커서(화면 전체 막이 본문 클릭을 먹던 문제)");
        assertEquals(pad + 2, e.codeSelection()[1]);

        e.mousePressed(p[0] + 1, p[1], 0);
        e.mouseReleased(p[0] + 1, p[1], 0);
        assertEquals("padding", text.substring(e.codeSelection()[0], e.codeSelection()[1]), "두 번 누르면 낱말");
        e.mousePressed(p[0] + 1, p[1], 0);
        e.mouseReleased(p[0] + 1, p[1], 0);
        assertEquals("  padding: 4;\n", text.substring(e.codeSelection()[0], e.codeSelection()[1]), "세 번 누르면 줄");

        int[] start = e.codePointOf(0);
        e.mousePressed(start[0] + 40, start[1] + 30, 0);           // 다른 자리: 여러 번 누르기로 묶이지 않는다
        e.mouseReleased(start[0] + 40, start[1] + 30, 0);
        e.mousePressed(start[0], start[1], 0);
        e.mouseReleased(start[0], start[1], 0);
        assertEquals(0, e.codeSelection()[1]);
        int[] q = e.codePointOf(pad + 7);
        e.setModifiers(false, true);
        e.mousePressed(q[0], q[1], 0);
        e.mouseReleased(q[0], q[1], 0);
        e.setModifiers(false, false);
        assertEquals(0, e.codeSelection()[0], "Shift+클릭은 선택을 넓힌다");
        assertEquals(pad + 7, e.codeSelection()[1]);

        int[] a = e.codePointOf(pad);
        int[] b = e.codePointOf(pad + 7);
        e.mousePressed(a[0], a[1] + 40, 0);                         // 두 번 누르기로 묶이지 않게 먼저 다른 자리
        e.mouseReleased(a[0], a[1] + 40, 0);
        e.mousePressed(a[0], a[1], 0);
        e.mouseDragged((a[0] + b[0]) / 2, a[1]);
        e.mouseDragged(b[0], b[1]);
        e.mouseReleased(b[0], b[1], 0);
        assertEquals(pad, e.codeSelection()[0], "끌어서 선택");
        assertEquals(pad + 7, e.codeSelection()[1]);

        // 오른쪽 클릭 메뉴: 선택이 있으면 잘라내기·복사, 복사는 클립보드로
        e.mousePressed(a[0] + 2, a[1], 2);
        DrawList menu = paint(e);
        assertTrue(drawn(menu, "better_uiux.editor.code.menu.copy") || drawn(menu, I18n.tr("better_uiux.editor.code.menu.copy")), "메뉴가 그려진다");
        int[] copy = textAt(menu, I18n.tr("better_uiux.editor.code.menu.copy"));
        assertNotNull(copy);
        e.mouseMoved(copy[0] + 2, copy[1] + 2);
        e.mousePressed(copy[0] + 2, copy[1] + 2, 0);
        assertEquals("padding", h.clip, "메뉴의 복사");

        // 긴 글: 휠과 스크롤 막대
        e.keyPressed(EditorKey.A, true, false);
        type(e, "x\n".repeat(200));
        paint(e);
        e.keyPressed(EditorKey.HOME, true, false);                 // Ctrl+Home: 맨 위
        paint(e);
        assertEquals(0, e.codeTopLine());
        e.mouseScrolled(start[0] + 20, start[1] + 20, -1);
        assertEquals(3, e.codeTopLine(), "휠 한 칸에 세 줄");
        e.mousePressed(639, 300, 0);                               // 오른쪽 끝의 스크롤 막대를 아래쪽에서 누른다
        paint(e);
        int top = e.codeTopLine();
        assertTrue(top > 50, "막대를 누른 자리로 굴린다: " + top);
        e.mouseDragged(639, 60);
        e.mouseReleased(639, 60, 0);
        assertTrue(e.codeTopLine() < top, "막대를 위로 끌면 위로: " + e.codeTopLine());
    }

    /** NeoForge 손 시험: Shift+휠과 가로 휠은 긴 줄을 가로로 민다(끝 너머로는 밀지 않는다). */
    @Test
    void shiftWheelScrollsLongLinesSideways() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        paint(e);
        e.keyPressed(EditorKey.A, true, false);
        type(e, "x".repeat(300) + "\nend");
        e.keyPressed(EditorKey.HOME, true, false);
        paint(e);
        int[] o = e.codePointOf(0);
        e.mouseScrolled(o[0] + 20, o[1], 0, -1, true);
        paint(e);
        int[] after = e.codePointOf(0);
        assertTrue(after[0] < o[0], "Shift+휠 아래 = 오른쪽으로: " + o[0] + " -> " + after[0]);
        assertEquals(0, e.codeTopLine(), "Shift+휠은 세로로 굴리지 않는다");
        e.mouseScrolled(o[0] + 20, o[1], 1, 0, true);               // 드라이버가 Shift+휠에 덧붙이는 가로 이벤트는 무시한다
        paint(e);
        assertEquals(after[0], e.codePointOf(0)[0], "Shift 중의 가로 이벤트가 되돌리지 않는다");
        e.keyPressed(EditorKey.OTHER, false, true);                  // Shift 를 누른 채면 Shift 키가 반복해 들어온다
        paint(e);
        assertEquals(after[0], e.codePointOf(0)[0], "처리하지 않는 키는 화면을 커서로 되돌리지 않는다");
        for (int i = 0; i < 200; i++) e.mouseScrolled(o[0] + 20, o[1], -1, 0, false);
        paint(e);
        int[] end = e.codePointOf(300);
        assertTrue(end[0] > 0 && end[0] < 640, "가로 휠은 줄 끝이 보이는 데서 멈춘다: " + end[0]);
        for (int i = 0; i < 200; i++) e.mouseScrolled(o[0] + 20, o[1], 0, 1, true);
        paint(e);
        assertEquals(o[0], e.codePointOf(0)[0], "왼쪽 끝으로 돌아온다");
    }

    private static int[] textAt(DrawList l, String text) {
        return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text))
                .map(c -> (DrawCommand.DrawText) c).reduce((x, y) -> y).map(d -> new int[] {d.x(), d.y()}).orElse(null);
    }

    @Test
    void narrowWindowKeepsTheTitleOffTheButtonsAndTheStatusInside() throws Exception {
        Host h = new Host();
        h.ingame = true;
        EditorController e = editor(h);
        e.openCode("theme.uicss", 1);
        type(e, "x");
        int w = 200;
        e.setView(w, 200);
        DrawList l = paint(e);
        var texts = l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText).map(c -> (DrawCommand.DrawText) c).toList();
        var fm = new FixedMetrics();
        var title = texts.stream().filter(t -> t.x() == 6 && t.y() == 3).findFirst().orElseThrow();
        int buttonsLeft = texts.stream().filter(t -> t.y() < 10 && t != title).mapToInt(DrawCommand.DrawText::x).min().orElseThrow();
        assertTrue(6 + fm.width(title.text()) < buttonsLeft, "제목이 단추와 겹치지 않는다: " + title.text() + " / 단추 " + buttonsLeft);
        assertTrue(title.text().endsWith("●") && title.text().contains("…"), "줄여도 바뀜 표시는 남는다: " + title.text());
        for (var t : texts) assertTrue(t.x() + fm.width(t.text()) <= w, "창 밖으로 나가지 않는다: " + t.text() + " @" + t.x());
    }
}
