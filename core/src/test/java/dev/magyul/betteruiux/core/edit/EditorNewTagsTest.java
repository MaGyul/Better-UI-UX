package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** 팔레트의 "기타" 탭: video, stack 을 추가할 수 있다. */
class EditorNewTagsTest {
    private static final class Host implements EditorHost {
        @Override public UiDocument load(String text) throws UiParseException { return UiDocument.parse(text, new FixedMetrics()); }

        @Override public void save(String text) throws IOException { }

        @Override public String title() { return "t.uiml"; }
    }

    private static boolean paints(EditorController e, String text) {
        DrawList l = new DrawList();
        e.paint(l);
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text));
    }

    @Test
    void videoAndStackSnippetsParse() {
        for (String tag : new String[] {"video", "audio", "stack", "mc-viewer"}) {
            String xml = "<screen>" + EditorOps.snippet(tag) + "</screen>";
            XmlSource.parse(xml);                                           // 올바른 XML
            assertTrue(xml.contains("<" + tag + " "), xml);
        }
    }

    @Test
    void thePaletteHasAnOtherTabWithBothTags() throws Exception {
        assertEquals(29, EditorController.PALETTE_TAGS.size());
        assertEquals(4, EditorController.PALETTE_TABS.length);
        assertEquals(25, EditorController.PALETTE_TAGS.indexOf("video"));
        assertEquals(26, EditorController.PALETTE_TAGS.indexOf("audio"));
        assertEquals(27, EditorController.PALETTE_TAGS.indexOf("stack"));
        assertEquals(28, EditorController.PALETTE_TAGS.indexOf("mc-viewer"));
        for (Object[] tab : EditorController.PALETTE_TABS) {                // 탭 범위가 목록과 맞는다(블록마다 스니펫이 있다)
            for (int i = (int) tab[1]; i < (int) tab[2]; i++) EditorOps.snippet(EditorController.PALETTE_TAGS.get(i));
        }
        assertEquals(EditorController.PALETTE_TAGS.size(), (int) EditorController.PALETTE_TABS[3][2]);
        EditorController e = new EditorController(new Host(), new FixedMetrics(), "<screen/>", 700, 300);
        assertTrue(paints(e, "기타"), "탭 이름이 보여야 한다");
    }

    @Test
    void addingThemPutsThemInTheDocument() throws Exception {
        EditorController e = new EditorController(new Host(), new FixedMetrics(), "<screen/>", 700, 300);
        e.add("stack");
        assertTrue(e.text().contains("<stack "), e.text());
        e.select(0);
        e.add("video");
        assertTrue(e.text().contains("<video src=\"file:video.mp4\""), e.text());
        assertTrue(e.isDirty());
        e.select(0);
        e.add("mc-viewer");
        assertTrue(e.text().contains("<mc-viewer "), e.text());
        e.select(0);
        e.add("audio");
        assertTrue(e.text().contains("<audio src=\"file:sound.ogg\" controls=\"\""), e.text());
    }
}
