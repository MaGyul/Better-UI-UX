package dev.magyul.betteruiux.core.diag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** XML/CSS 오류가 파일·줄·열과 코드 프레임을 갖는지. */
class SourcePositionTest {
    @TempDir Path dir;

    private static UiDiagnostic only(UiDocument d, String containing) {
        return d.diagnostics().stream().map(Diagnostics.Entry::diagnostic).filter(x -> x.message().contains(containing)).findFirst().orElseThrow();
    }

    @Test
    void cssWarningsCarryLineAndColumn() {
        Stylesheet s = Stylesheet.parse("/* 주석\n   두 줄 */\n.a {\n  colr: red;\n}\n@bogus x { .b { color: red } }");
        List<UiDiagnostic> d = s.diagnostics("t.uicss", 0, null);
        assertEquals(2, d.size(), d.toString());
        assertEquals(new SourcePos("t.uicss", 4, 3), d.get(0).pos(), "주석의 줄바꿈도 센다");
        assertEquals(6, d.get(1).pos().line());
    }

    @Test
    void inlineStyleLinesAreCountedFromTheDocument() throws Exception {
        Files.writeString(dir.resolve("t.uiml"), """
                <screen>
                  <label text="hi"/>
                  <style>
                    .a { color: red }
                    .b { bogus-prop: 1 }
                  </style>
                </screen>""");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        UiDiagnostic w = only(d, "bogus-prop");
        assertEquals("t.uiml", w.pos().file());
        assertEquals(5, w.pos().line());
        assertNotNull(w.frame());
        assertTrue(w.frame().lines().stream().anyMatch(l -> l.focus() && l.text().contains("bogus-prop")), w.frame().render());
    }

    @Test
    void linkedSheetUsesItsOwnFile() throws Exception {
        Files.writeString(dir.resolve("s.uicss"), ".a { color: red }\n\n.b { wat: 1 }");
        Files.writeString(dir.resolve("t.uiml"), "<screen>\n<link href='s.uicss'/>\n<link href='missing.uicss'/>\n</screen>");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        UiDiagnostic w = only(d, "wat");
        assertEquals(new SourcePos("s.uicss", 3, 6), w.pos());
        UiDiagnostic missing = only(d, "missing.uicss");
        assertEquals("t.uiml", missing.pos().file());
        assertEquals(3, missing.pos().line());
    }

    @Test
    void xmlErrorsKnowFileLineColumnAndFrame() throws Exception {
        Files.writeString(dir.resolve("bad.uiml"), "<screen>\n  <label text='a'>\n</screen>");
        UiParseException e = assertThrows(UiParseException.class, () -> UiDocumentLoader.load(dir, "bad", new FixedMetrics()));
        UiDiagnostic d = e.diagnostic();
        assertEquals(UiDiagnostic.Kind.XML, d.kind());
        assertEquals("bad.uiml", d.pos().file());
        assertEquals(3, d.pos().line());
        assertTrue(d.pos().column() > 0);
        assertNotNull(d.frame());
        assertTrue(!d.message().startsWith("ParseError"), "StAX 의 위치 머리말은 뗀다: " + d.message());
    }

    @Test
    void templateWarningsPointAtTheUseSite() throws Exception {
        Files.writeString(dir.resolve("t.uiml"), "<screen>\n\n<use template='nope'/>\n</screen>");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        UiDiagnostic w = only(d, "nope");
        assertEquals(SourcePos.of("t.uiml", 3), w.pos());
    }

    @Test
    void layoutAndPaintCrashesBecomeErrorsInsteadOfThrowing() throws Exception {
        UiDocument d = UiDocument.parse("<screen><label text='a'/></screen>", new FixedMetrics());
        d.layout(100, 100);
        dev.magyul.betteruiux.api.UiGfx broken = (dev.magyul.betteruiux.api.UiGfx) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {dev.magyul.betteruiux.api.UiGfx.class}, (proxy, m, args) -> {
                    if (m.getName().contains("Text")) throw new IllegalStateException("gpu gone");
                    if (m.getName().equals("unwrapped")) return proxy;
                    return m.getReturnType() == boolean.class ? false : null;
                });
        d.paint(broken, 0, 0);
        UiDiagnostic e = only(d, "gpu gone");
        assertTrue(e.isError());
        assertEquals(UiDiagnostic.Kind.RUNTIME, e.kind());
        assertTrue(!e.stack().isEmpty());
    }
}
