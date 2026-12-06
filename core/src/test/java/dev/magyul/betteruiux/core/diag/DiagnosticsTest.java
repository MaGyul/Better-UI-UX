package dev.magyul.betteruiux.core.diag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiagnosticsTest {
    @Test
    void codeFrameShowsNeighbouringLinesAndCaret() {
        CodeFrame f = CodeFrame.capture("a\nb\n\tccc\nd\ne\nf", 3, 2);
        assertEquals(List.of(1, 2, 3, 4, 5), f.lines().stream().map(CodeFrame.Line::number).toList());
        assertTrue(f.lines().get(2).focus());
        assertEquals("    ccc", f.lines().get(2).text(), "탭은 공백 4칸");
        assertEquals(5, f.column(), "탭을 펼친 만큼 열도 옮긴다");
        assertTrue(f.render().contains("> 3 |     ccc"), f.render());
        assertNull(CodeFrame.capture("a", 5, 1), "범위 밖이면 없음");
    }

    @Test
    void jsStackFindsFirstUserFrame() {
        JsStack.Parsed p = JsStack.parse("""
                TypeError: x is undefined
                    at R.report (uiux:00-prelude.js:99:7)
                    at onClick (main.js:12:5)
                    at <js> :program(main.js:30:1)""");
        assertEquals(3, p.frames().size());
        assertEquals(new SourcePos("main.js", 12, 5), p.top());
        assertEquals(new SourcePos("lib/a.js", 3, 0), JsStack.location("at f (lib/a.js:3)"));
    }

    @Test
    void repeatedRuntimeDiagnosticsAreCountedAndWarningsExpire() {
        Diagnostics d = new Diagnostics(List.of(UiDiagnostic.warning(UiDiagnostic.Kind.CSS, "load")));
        UiDiagnostic err = UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, "boom").at(new SourcePos("main.js", 3, 1));
        d.report(err, 0);
        d.report(err, 10);
        d.report(UiDiagnostic.warning(UiDiagnostic.Kind.RUNTIME, "w"), 10);
        List<Diagnostics.Entry> now = d.snapshot(20, List.of());
        assertEquals(3, now.size());
        assertEquals(2, now.get(1).count());

        List<Diagnostics.Entry> later = d.snapshot(10 + Diagnostics.TTL_MS + 1, List.of());
        assertEquals(List.of("load"), later.stream().map(e -> e.diagnostic().message()).toList(), "끈끈하지 않으면 오류도 사라진다");

        Diagnostics sticky = new Diagnostics(List.of());
        sticky.setStickyErrors(true);
        sticky.report(err, 0);
        sticky.report(UiDiagnostic.warning(UiDiagnostic.Kind.RUNTIME, "w"), 0);
        assertEquals(List.of("boom"), sticky.snapshot(Diagnostics.TTL_MS * 10, List.of()).stream().map(e -> e.diagnostic().message()).toList(),
                "개발 모드: 오류는 남고 경고는 사라진다");
    }

    @Test
    void touchKeepsResourceWarningAliveWithoutCounting() {
        Diagnostics d = new Diagnostics(List.of());
        UiDiagnostic w = UiDiagnostic.warning(UiDiagnostic.Kind.RESOURCE, "missing.png");
        for (int t = 0; t < 100; t++) d.touch(w, t * 100L);
        List<Diagnostics.Entry> s = d.snapshot(100 * 100L, List.of());
        assertEquals(1, s.size());
        assertEquals(1, s.get(0).count());
    }

    private static ErrorPanel.Item item(UiDiagnostic d) { return new ErrorPanel.Item(null, d, 1); }

    @Test
    void errorViewOpensOnNewErrorsRemembersDismissalAndClosesWhenFixed() {
        ErrorView v = new ErrorView();
        UiDiagnostic a = UiDiagnostic.error(UiDiagnostic.Kind.XML, "a");
        UiDiagnostic b = UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, "b");
        UiDiagnostic warn = UiDiagnostic.warning(UiDiagnostic.Kind.CSS, "w");

        v.update(List.of(item(warn)));
        assertFalse(v.isOpen(), "경고만으로는 열지 않는다");

        v.update(List.of(item(a), item(warn)));
        assertTrue(v.isOpen());
        assertTrue(v.keyPressed(ErrorPanel.Key.OTHER), "열려 있으면 다른 키도 먹는다");
        assertTrue(v.keyPressed(ErrorPanel.Key.ESCAPE));
        assertFalse(v.isOpen());

        v.update(List.of(item(a), item(warn)));
        assertFalse(v.isOpen(), "닫은 오류는 또 나도 다시 열지 않는다");
        v.update(List.of(item(a), item(b)));
        assertTrue(v.isOpen(), "새 오류가 오면 다시 연다");
        assertEquals(1, v.panel().items().size(), "닫은 오류는 빼고 새 오류만");

        v.update(List.of(item(warn)));
        assertFalse(v.isOpen(), "오류가 사라지면 닫힌다");
        assertFalse(v.keyPressed(ErrorPanel.Key.ESCAPE), "닫혀 있으면 Esc 는 화면으로");

        v.reset();
        v.update(List.of(item(a)));
        assertTrue(v.isOpen(), "다시 읽은 뒤에는 같은 오류도 다시 보인다");
    }

    @Test
    void badgeOpensListOfEverything() {
        ErrorView v = new ErrorView();
        v.update(List.of(item(UiDiagnostic.warning(UiDiagnostic.Kind.CSS, "w"))));
        DrawList g = new DrawList();
        v.paint(g, new FixedMetrics(), 320, 240, 0, 0);
        DrawCommand.FillRect badge = (DrawCommand.FillRect) g.commands().get(0);
        assertTrue(badge.y() > 200, "오른쪽 아래");
        assertTrue(v.mouseClicked(badge.x() + 2, badge.y() + 2));
        assertTrue(v.isOpen());
        assertEquals(1, v.panel().items().size());
    }

    @Test
    void panelDrawsMessagePositionFrameAndStack() {
        UiDiagnostic d = UiDiagnostic.error(UiDiagnostic.Kind.SCRIPT, "TypeError: nope")
                .at(new SourcePos("main.js", 2, 3)).withFrameFrom("let a;\nfoo.bar();\nlet b;")
                .withStack(List.of("at f (main.js:2:3)", "at g (main.js:9:1)"));
        ErrorPanel p = new ErrorPanel();
        p.setItems(List.of(new ErrorPanel.Item(null, d, 3)));
        DrawList g = new DrawList();
        p.paint(g, new FixedMetrics(), 400, 300, -1, -1);
        List<String> texts = g.commands().stream().filter(c -> c instanceof DrawCommand.DrawText).map(c -> ((DrawCommand.DrawText) c).text()).toList();
        assertTrue(texts.contains("TypeError: nope"), texts.toString());
        assertTrue(texts.contains("main.js:2:3"), texts.toString());
        assertTrue(texts.contains("foo.bar();"), texts.toString());
        assertTrue(texts.contains("^"), texts.toString());
        assertTrue(texts.stream().anyMatch(t -> t.contains("at g (main.js:9:1)")), texts.toString());
        assertEquals(DrawCommand.FillRect.class, g.commands().get(0).getClass());
        assertEquals(new DrawCommand.FillRect(0, 0, 400, 300, ErrorPanel.BACKDROP), g.commands().get(0), "화면 전체를 덮는다");
    }

    @Test
    void longMessagesWrapInsteadOfBeingCut() {
        List<String> lines = ErrorPanel.wrap(new FixedMetrics(), "aaaa bbbb cccc dddd", 60);
        assertEquals(List.of("aaaa bbbb", "cccc dddd"), lines);
        assertNotNull(ErrorPanel.badgeText(1, 2));
    }

    /** NeoForge 손 시험: 긴 절대 경로는 가운데 폴더를 줄여 파일 이름과 줄 번호를 남긴다. */
    @Test
    void longPathsKeepTheFileNameAndLine() {
        FixedMetrics tm = new FixedMetrics();
        String path = "C:\\Users\\someone\\AppData\\Roaming\\Launcher\\instances\\Test\\minecraft\\config\\better-uiux\\shaders\\nf_bad.fsh:4";
        String shown = ErrorPanel.fitPath(tm, path, tm.width("C:\\...\\better-uiux\\shaders\\nf_bad.fsh:4"));
        assertEquals("C:\\...\\better-uiux\\shaders\\nf_bad.fsh:4", shown);
        assertEquals(path, ErrorPanel.fitPath(tm, path, tm.width(path)), "들어가면 그대로");
        assertTrue(ErrorPanel.fitPath(tm, "/srv/x/very_long_file_name.fsh:4", tm.width("...name.fsh:4")).endsWith(".fsh:4"), "파일 이름도 넘치면 끝을 남긴다");
    }
}
