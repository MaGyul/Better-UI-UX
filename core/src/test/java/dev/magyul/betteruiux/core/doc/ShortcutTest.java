package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** {@code <shortcut key="ctrl+s" onPress="...">}. */
class ShortcutTest {
    private final List<String> fired = new ArrayList<>();

    @AfterEach
    void cleanup() {
        UiActions.unregister("gt.save", onSave);
        UiActions.unregister("gt.help", onHelp);
        UiActions.unregister("gt.next", onNext);
    }

    private final java.util.function.Consumer<UiActions.Context> onSave = c -> fired.add("save");
    private final java.util.function.Consumer<UiActions.Context> onHelp = c -> fired.add("help");
    private final java.util.function.Consumer<UiActions.Context> onNext = c -> fired.add("next");

    private UiDocument doc(String body) throws Exception {
        if (!UiActions.isRegistered("gt.save")) {                 // 이미 등록된 id 는 거절된다(D7)
            UiActions.register("gt.save", onSave);
            UiActions.register("gt.help", onHelp);
            UiActions.register("gt.next", onNext);
        }
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(300, 200);
        d.paint(new DrawList(), -1, -1);
        return d;
    }

    private static UiKeyInfo key(String key, String code) { return new UiKeyInfo(key, code, false, false); }

    @Test
    void parsesModifiersAndAliases() {
        assertEquals(new Shortcuts.Spec(true, false, false, false, "s"), Shortcuts.parse("Ctrl+S"));
        assertEquals(new Shortcuts.Spec(false, true, false, false, "f1"), Shortcuts.parse("shift + F1"));
        assertEquals("escape", Shortcuts.parse("esc").key());
        assertEquals("+", Shortcuts.parse("ctrl++").key());
        assertNull(Shortcuts.parse("ctrl+"));
        assertNull(Shortcuts.parse("a+b"));
    }

    @Test
    void firesTheMatchingShortcut() throws Exception {
        UiDocument d = doc("<shortcut key='ctrl+s' onPress='gt.save'/><shortcut key='F1' onPress='gt.help'/><shortcut key='ArrowRight' onPress='gt.next'/>"
                + "<label text='x'/>");
        assertTrue(d.keyPressed(UiKey.OTHER, true, false, key("s", "KeyS")));
        assertTrue(d.keyPressed(UiKey.OTHER, false, false, key("F1", "F1")));
        assertTrue(d.keyPressed(UiKey.RIGHT, false, false, null));
        assertFalse(d.keyPressed(UiKey.OTHER, false, false, key("s", "KeyS")), "Ctrl 없이 s 는 아니다");
        assertEquals(List.of("save", "help", "next"), fired);
    }

    @Test
    void whileTypingOnlyCommandShortcutsFire() throws Exception {
        UiDocument d = doc("<shortcut key='s' onPress='gt.help'/><shortcut key='ctrl+s' onPress='gt.save'/>"
                + "<textfield id='t' x='10' y='10' width='100'/>");
        d.focus(d.query("#t"));
        d.keyPressed(UiKey.OTHER, false, false, key("s", "KeyS"));
        d.charTyped('s');
        assertEquals("s", d.query("#t").attr("value"), "글자는 입력 칸으로");
        d.keyPressed(UiKey.OTHER, true, false, key("s", "KeyS"));
        assertEquals(List.of("save"), fired, "입력 중에는 Ctrl 이 붙은 것만");
    }

    @Test
    void disabledShortcutsAndMarkersAreSkipped() throws Exception {
        UiDocument d = doc("<shortcut key='F1' onPress='gt.help' enabled='false'/><row id='r'><shortcut key='F1' onPress='gt.save'/><label text='a'/></row>");
        d.keyPressed(UiKey.OTHER, false, false, key("F1", "F1"));
        assertEquals(List.of("save"), fired);
        assertEquals(1, d.findById("r").children.size(), "단축키는 레이아웃 상자가 없다");
    }

    @Test
    void badKeysAreLinted() throws Exception {
        String xml = "<screen><shortcut key='ctrl+' onPress='x'/></screen>";
        UiNode root = UiParser.parse(xml);
        List<UiDiagnostic> out = new ArrayList<>();
        UiValidator.validate(root, "t.uiml", xml, out);
        assertEquals(1, out.size());
        assertTrue(out.get(0).message().contains("ctrl+s"), out.get(0).message());
    }
}
