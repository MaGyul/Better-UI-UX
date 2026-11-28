package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 진짜 GraalJS 오류가 오류 화면용 진단(위치·스택)이 되는지. */
class ScriptDiagnosticsTest {
    private static List<UiDiagnostic> errors(Harness h) {
        return h.doc.diagnostics().stream().map(Diagnostics.Entry::diagnostic).filter(UiDiagnostic::isError).toList();
    }

    @Test
    void uncaughtListenerErrorPointsAtTheDocumentLine() throws Exception {
        String xml = "<screen>\n"                                  // 1
                + "<button id='go' text='go'/>\n"                     // 2
                + "<script>\n"                                       // 3
                + "function f() {\n"                                 // 4
                + "  null.x;\n"                                      // 5
                + "}\n"                                              // 6
                + "document.getElementById('go').addEventListener('click', f);\n"
                + "</script></screen>";
        try (Harness h = new Harness(xml).start()) {
            h.click("#go");
            List<UiDiagnostic> e = errors(h);
            assertEquals(1, e.size(), h.doc.diagnostics().toString());
            UiDiagnostic d = e.get(0);
            assertEquals(UiDiagnostic.Kind.SCRIPT, d.kind());
            assertTrue(d.message().startsWith("Uncaught TypeError"), d.message());
            assertFalse(d.message().contains("\n    at "), "스택은 메시지와 따로: " + d.message());
            assertEquals(5, d.pos().line(), d.toString());
            assertFalse(d.stack().isEmpty());
            assertTrue(h.logs.stream().anyMatch(l -> l.contains("Uncaught TypeError")), "로그에도 남는다: " + h.logs);
        }
    }

    @Test
    void syntaxErrorInAScriptFileHasItsPosition() throws Exception {
        try (Harness h = new Harness("<screen><script src='main.js'/></screen>")) {
            h.host.loadScripts(n -> n.equals("main.js") ? "let a = 1;\nlet b = ;\n" : null);
            List<UiDiagnostic> e = errors(h);
            assertEquals(1, e.size(), h.doc.diagnostics().toString());
            UiDiagnostic d = e.get(0);
            assertEquals("main.js", d.pos().file());
            assertEquals(2, d.pos().line());
            assertTrue(d.frame() != null && d.frame().lines().stream().anyMatch(l -> l.focus() && l.text().contains("let b")), String.valueOf(d.frame()));
        }
    }

    @Test
    void thrownErrorInInitHasAStack() throws Exception {
        try (Harness h = new Harness("<screen><script src='main.js'/></screen>")) {
            h.host.loadScripts(n -> "function boom() { throw new Error('kaboom'); }\nwindow.addEventListener('load', function () { boom(); });\n");
            h.host.init();
            UiDiagnostic d = errors(h).stream().filter(x -> x.message().contains("kaboom")).findFirst().orElseThrow();
            assertEquals("main.js", d.pos().file());
            assertEquals(1, d.pos().line());
            assertTrue(d.stack().stream().anyMatch(s -> s.contains("main.js:2")), d.stack().toString());
        }
    }

    @Test
    void consoleOutputIsAWarningNotABlockingError() throws Exception {
        try (Harness h = new Harness("<screen><script>console.error('bad'); console.warn('meh');</script></screen>").start()) {
            List<UiDiagnostic> all = h.doc.diagnostics().stream().map(Diagnostics.Entry::diagnostic).toList();
            assertEquals(List.of("bad", "meh"), all.stream().map(UiDiagnostic::message).toList());
            assertTrue(all.stream().noneMatch(UiDiagnostic::isError), "잡히지 않은 오류만 오류 화면을 연다");
        }
    }
}
