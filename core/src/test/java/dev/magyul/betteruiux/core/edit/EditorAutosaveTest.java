package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** 자동 저장(편집 중 임시 보관)과 시작할 때 복구 여부 묻기. */
class EditorAutosaveTest {
    private static final String XML = "<screen><panel width=\"100\" height=\"80\"><label text=\"a\"/></panel></screen>";

    private static final class Host implements EditorHost {
        String auto;
        int clears;
        int exits;

        @Override public UiDocument load(String text) throws UiParseException { return UiDocument.parse(text, new FixedMetrics()); }

        @Override public void save(String text) throws IOException { }

        @Override public String title() { return "t.uiml"; }

        @Override public void autosave(String text) { auto = text; }

        @Override public String readAutosave() { return auto; }

        @Override public void clearAutosave() {
            auto = null;
            clears++;
        }

        @Override public void requestExit() { exits++; }
    }

    private static final long[] now = {10_000_000_000L};

    private static EditorController editor(Host h) throws Exception {
        EditorController e = new EditorController(h, new FixedMetrics(), XML, 400, 240);
        now[0] = 10_000_000_000L;
        e.setClockForTests(() -> now[0]);
        return e;
    }

    private static DrawList paint(EditorController e) {
        DrawList l = new DrawList();
        e.paint(l);
        return l;
    }

    private static boolean hasText(DrawList l, String t) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().contains(t));
    }

    @Test
    void dirtyEditsAreAutosavedAfterAWhileAndClearedOnSave() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        paint(e);
        assertNull(h.auto, "편집 전에는 저장하지 않는다");
        e.add("label");
        paint(e);
        assertEquals(e.text(), h.auto, "첫 저장은 바로");
        e.add("label");
        now[0] += 1_000_000_000L;
        paint(e);
        assertNotEquals(e.text(), h.auto, "5초가 지나기 전에는 다시 쓰지 않는다");
        now[0] += 5_000_000_000L;
        paint(e);
        assertEquals(e.text(), h.auto);
        assertTrue(e.save());
        assertNull(h.auto, "저장하면 임시본을 지운다");
    }

    @Test
    void undoBackToCleanClearsAutosave() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.add("label");
        paint(e);
        assertNotNull(h.auto);
        e.undo();
        paint(e);
        assertNull(h.auto);
    }

    @Test
    void leftoverAutosaveAsksAndRecoverApplies() throws Exception {
        Host h = new Host();
        String leftover = XML.replace("text=\"a\"", "text=\"recovered\"");
        h.auto = leftover;
        EditorController e = editor(h);
        assertTrue(hasText(paint(e), "복구할까요"));
        paint(e);
        assertEquals(leftover, h.auto, "묻는 동안 임시본을 덮어쓰지 않는다");
        assertTrue(e.keyPressed(EditorKey.ENTER, false, false));
        assertEquals(leftover, e.text());
        assertTrue(e.isDirty(), "복구한 내용은 저장해야 적용된다");
        assertFalse(hasText(paint(e), "복구할까요"));
    }

    @Test
    void escLeavesFileAndDiscardDeletesIt() throws Exception {
        Host h = new Host();
        h.auto = XML.replace("text=\"a\"", "text=\"x\"");
        EditorController e = editor(h);
        paint(e);
        e.keyPressed(EditorKey.ESCAPE, false, false);
        assertEquals(XML, e.text());
        assertNotNull(h.auto, "나중에 = 임시본 유지");
        assertFalse(hasText(paint(e), "복구할까요"));
    }

    @Test
    void sameAsCurrentTextIsNotOffered() throws Exception {
        Host h = new Host();
        h.auto = XML;
        EditorController e = editor(h);
        assertFalse(hasText(paint(e), "복구할까요"));
    }

    @Test
    void cleanExitAndDiscardOnExitRemoveAutosave() throws Exception {
        Host h = new Host();
        EditorController e = editor(h);
        e.requestExit();
        assertEquals(1, h.exits);
        assertTrue(h.clears > 0);

        Host h2 = new Host();
        EditorController e2 = editor(h2);
        e2.add("label");
        paint(e2);
        assertNotNull(h2.auto);
        e2.requestExit();                                    // 변경이 있으니 확인 창
        assertEquals(0, h2.exits);
        assertNotNull(h2.auto);
    }

    /** 예전 이름(허용 밖 글자 → _)은 아래 쌍마다 같은 파일이었다. 새 이름은 id 마다 다르고, 파일 이름에 쓸 수 있는 글자만 쓴다. */
    @Test
    void autosaveNamesAreDistinctPerId() {
        String[][] pairs = {
                {"packs:p/a b", "packs:p/a_b"},
                {"packs:p/sub/x", "packs:p/sub_x"},
                {"packs:p/x", "packs_p_x"},
                {"Demo", "demo"},                            // 대소문자를 가리지 않는 파일 시스템에서도 겹치지 않게
                {"packs:p/한글", "packs:p/__"},
        };
        for (String[] p : pairs) {
            String a = EditorHost.autosaveName(p[0]), b = EditorHost.autosaveName(p[1]);
            assertNotEquals(a.toLowerCase(), b.toLowerCase(), p[0] + " / " + p[1]);
        }
        assertEquals("~demo.uiml", EditorHost.autosaveName("demo"));
        assertEquals("~packs~3ap~2fsub~2fx.uiml", EditorHost.autosaveName("packs:p/sub/x"));
        for (String id : new String[] {"packs:p/a b", "packs:p/한글", "x".repeat(300), "packs:p/" + "가".repeat(100)}) {
            String n = EditorHost.autosaveName(id);
            assertTrue(n.matches("~[a-z0-9.~-]+\\.uiml"), n);
            assertTrue(n.length() <= 230, n);
        }
        String longA = "packs:p/" + "a".repeat(300), longB = longA + "b";      // 앞부분이 같아도 해시로 갈린다
        assertNotEquals(EditorHost.autosaveName(longA), EditorHost.autosaveName(longB));
        assertNotEquals(EditorHost.autosaveName("a".repeat(150)), EditorHost.autosaveName("a".repeat(151)));
    }

    /**
     * 새 이름은 예전 이름(허용 밖 글자 → _, 대소문자 그대로)과 대소문자를 무시해도 겹치지 않는다. 예전에는 {@code demo} 의 새 이름이 {@code demo.uiml} 이라
     * 대소문자를 가리지 않는 파일 시스템에서 {@code Demo} 가 남긴 {@code Demo.uiml} 을 자기 것으로 읽었다.
     */
    @Test
    void autosaveNamesNeverMatchOldFiles() {
        String[] ids = {"demo", "Demo", "MyScreen", "myscreen", "a.b-c", "packs:p/x", "packs_p_x", "con"};
        for (String x : ids) {
            for (String y : ids) {
                String oldName = y.replaceAll("[^A-Za-z0-9_.\\-]", "_") + ".uiml";
                assertFalse(EditorHost.autosaveName(x).equalsIgnoreCase(oldName), x + " / 예전 " + y);
            }
        }
    }

    /** 긴 이름을 자르는 곳이 ~xx 안이면 앞으로 당긴다: 잘린 앞부분은 온전한 글자·~xx 로만 되고, 되돌리면 id 의 앞부분이다. */
    @Test
    void longAutosaveNamesCutOnWholeEscapes() {
        for (int at = 145; at <= 151; at++) {                  // ~ 가 149·148 번째(자르는 곳 150 의 바로 앞·두 칸 앞)에 오는 경우를 포함
            String id = "a".repeat(at) + "_" + "a".repeat(10);
            String n = EditorHost.autosaveName(id);
            assertTrue(n.matches("~([a-z0-9.-]|~[0-9a-f]{2})*~~[0-9a-f]{64}\\.uiml"), at + ": " + n);
            String head = n.substring(1, n.indexOf("~~"));
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            for (int i = 0; i < head.length(); i++) {
                if (head.charAt(i) == '~') {
                    bytes.write(Integer.parseInt(head.substring(i + 1, i + 3), 16));
                    i += 2;
                } else bytes.write(head.charAt(i));
            }
            String decoded = bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(id.startsWith(decoded), at + ": " + decoded);
            assertTrue(head.length() >= 148 && head.length() <= 150, at + ": " + head.length());
        }
    }
}
