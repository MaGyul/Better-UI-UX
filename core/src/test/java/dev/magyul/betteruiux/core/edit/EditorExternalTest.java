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
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 외부 편집기 연동: File 메뉴 항목, Ctrl+E, » 단추, 에디터 밖 변경 받아들이기/충돌 알림. */
class EditorExternalTest {
    private static final String XML = """
            <screen>
              <link href="theme.uicss"/>
              <script src="shop.uijs"/>
              <panel width="100" height="80">
                <button id="buy" text="Buy" onClick="script:buy"/>
              </panel>
            </screen>""";

    private static final class Host implements EditorHost {
        final List<String> opened = new ArrayList<>();
        final Map<String, String> files = new HashMap<>(Map.of("theme.uicss", "button { color: #FFFFFFFF; }\n",
                "shop.uijs", "// shop\n\nfunction buy(e) {}\n"));
        String disk;
        boolean copy;
        int loads;

        Host(String disk) { this.disk = disk; }

        @Override public UiDocument load(String text) throws UiParseException {
            loads++;
            return UiDocument.parse(text, new FixedMetrics());
        }

        @Override public void save(String text) { disk = text; }

        @Override public String title() { return "t.uiml"; }

        @Override public String diskText() { return disk; }

        @Override public String readFile(String name) { return files.get(name); }

        @Override public void writeFile(String name, String text) { files.put(name, text); }

        @Override public boolean openExternal(String ref, int line) throws IOException {
            if ("missing.uicss".equals(ref)) throw new IOException("없음");
            opened.add((ref == null ? "<doc>" : ref) + ":" + line);
            return copy;
        }
    }

    private static DrawList paint(EditorController e) {
        DrawList l = new DrawList();
        e.paint(l);
        return l;
    }

    private static List<DrawCommand.DrawText> texts(DrawList l, String text) {
        return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text))
                .map(c -> (DrawCommand.DrawText) c).toList();
    }

    private static void click(EditorController e, int x, int y) {
        e.mouseMoved(x, y);
        e.mousePressed(x, y, 0);
        e.mouseReleased(x, y, 0);
    }

    private static void pick(EditorController e, String label) {
        click(e, 8, 8);                                          // 툴바 첫 버튼 = File
        List<DrawCommand.DrawText> t = texts(paint(e), label);
        assertFalse(t.isEmpty(), label + " 항목이 보여야 한다");
        click(e, t.get(0).x() + 2, t.get(0).y() + 2);
    }

    private static EditorController editor(Host h) throws UiParseException {
        EditorController e = new EditorController(h, new FixedMetrics(), XML, 640, 400);
        paint(e);
        return e;
    }

    @Test
    void fileMenuListsDocumentAndLinkedFiles() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        assertEquals(List.of("theme.uicss", "shop.uijs"), e.codeFiles());
        pick(e, "외부 편집기에서 열기: t.uiml");
        pick(e, "외부 편집기에서 열기: shop.uijs");
        assertEquals(List.of("<doc>:1", "shop.uijs:1"), h.opened);
        assertTrue(e.status().contains("shop.uijs"), e.status());
    }

    @Test
    void openingIsAllowedWithUnsavedChanges() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        e.select(1);
        e.duplicate();
        assertTrue(e.isDirty());
        pick(e, "외부 편집기에서 열기: theme.uicss");
        assertEquals(List.of("theme.uicss:1"), h.opened);
    }

    @Test
    void ctrlEOpensDocumentAndCtrlShiftEOpensScript() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        assertTrue(e.keyPressed(EditorKey.E, true, false));
        assertTrue(e.keyPressed(EditorKey.E, true, true));
        assertEquals(List.of("<doc>:1", "shop.uijs:1"), h.opened);
    }

    @Test
    void scriptFieldArrowOpensFunctionLine() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        e.openFunction("buy");
        e.openFunction("nothing");
        assertEquals(List.of("shop.uijs:3", "shop.uijs:1"), h.opened);
        assertTrue(e.status().contains("nothing"), e.status());

        int button = XmlSource.parse(XML).all().stream().filter(x -> x.tag.equals("button")).findFirst().orElseThrow().index();
        e.select(button);
        DrawList l = paint(e);
        DrawCommand.DrawText value = texts(l, "script:buy").get(0);
        DrawCommand.DrawText a = texts(l, EditorController.EXTERNAL_MARK).stream().filter(t -> t.y() == value.y()).findFirst().orElse(null);
        assertNotNull(a, "script: 칸에 » 단추가 있어야 한다");
        click(e, a.x() + 3, a.y() + 3);
        assertEquals("shop.uijs:3", h.opened.get(h.opened.size() - 1));

        DrawCommand.DrawText header = texts(l, EditorController.EXTERNAL_MARK).stream().filter(t -> t.y() != value.y()).findFirst().orElse(null);
        assertNotNull(header, "스타일시트 구역 머리말에도 » 가 있어야 한다");
        click(e, header.x() + 3, header.y() + 3);
        assertEquals("theme.uicss:1", h.opened.get(h.opened.size() - 1));
    }

    @Test
    void failureIsReported() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        e.openExternal("missing.uicss", 1);
        assertTrue(e.status().contains("missing.uicss") && e.status().contains("없음"), e.status());
    }

    @Test
    void cleanEditorAdoptsDocumentChangedOutside() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        String changed = XML.replace("width=\"100\"", "width=\"150\"");
        h.disk = changed;
        e.externalChanged();
        assertEquals(changed, e.text());
        assertFalse(e.isDirty(), "받아들인 내용은 저장된 상태");
        assertTrue(e.status().contains("t.uiml"), e.status());
        assertTrue(e.save(), "받아들였으니 저장할 때 '밖에서 바뀜' 확인이 없다");

        e.undo();                                                 // 받아들이기도 되돌릴 수 있다
        assertEquals(XML, e.text());
    }

    @Test
    void dirtyEditorKeepsItsTextAndWarns() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        e.select(1);
        e.duplicate();
        String mine = e.text();
        h.disk = XML.replace("Buy", "Sell");
        e.externalChanged();
        assertEquals(mine, e.text());
        assertTrue(e.isDirty());
        assertFalse(e.save(), "저장은 한 번 멈추고 덮어쓸지 묻는다");
        assertTrue(e.save());
        assertEquals(mine, h.disk);
    }

    @Test
    void visualSaveAsksAgainWhenTheDiskChangesAfterItAsked() throws Exception {
        // code-issues 8.13-1: 한 번 물은 뒤 또 바뀐 디스크 글은 말없이 덮어쓰지 않는다
        Host h = new Host(XML);
        EditorController e = editor(h);
        e.select(1);
        e.duplicate();
        String mine = e.text();
        h.disk = XML.replace("Buy", "Sell");
        e.externalChanged();
        assertFalse(e.save(), "처음에는 묻는다");
        String second = XML.replace("Buy", "Trade");
        h.disk = second;
        e.externalChanged();
        assertFalse(e.save(), "물은 뒤 또 바뀌었으면 다시 묻는다");
        assertEquals(second, h.disk);
        assertTrue(e.save());
        assertEquals(mine, h.disk);
    }

    @Test
    void linkedFileChangeRedrawsButOwnWritesStayQuiet() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        int before = h.loads;
        e.externalChanged();                                      // 아무것도 바뀌지 않았다(다른 파일): 다시 만들지 않는다
        assertEquals(before, h.loads);
        assertEquals("", e.status());

        h.files.put("shop.uijs", "function buy() { return 1; }\n");
        e.externalChanged();
        assertEquals(before + 1, h.loads);
        assertFalse(e.status().isEmpty());

        assertTrue(e.save());                                     // 에디터가 직접 저장한 뒤 감시가 알려도 '저장했다' 알림을 덮지 않는다
        String saved = e.status();
        e.externalChanged();
        assertEquals(saved, e.status());
    }

    @Test
    void brokenXmlFromOutsideIsNotAdopted() throws Exception {
        Host h = new Host(XML);
        EditorController e = editor(h);
        h.disk = "<screen><panel></screen";
        e.externalChanged();
        assertEquals(XML, e.text());
        assertFalse(e.isDirty());
        assertNotNull(e.document());
        assertFalse(e.save(), "깨진 파일을 말없이 덮어쓰지 않는다: 한 번 묻는다");
    }
}
