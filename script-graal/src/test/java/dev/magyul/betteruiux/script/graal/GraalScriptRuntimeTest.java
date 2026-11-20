package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 진짜 GraalJS 로 샌드박스, 진입점, 콘솔, 문서와의 연결을 확인한다. */
class GraalScriptRuntimeTest {
    private final GraalScriptRuntime rt = new GraalScriptRuntime();
    private final List<String> console = new ArrayList<>();

    GraalScriptRuntimeTest() { rt.setConsole((level, line) -> console.add(level + ":" + line)); }

    @AfterEach
    void close() { rt.close(); }

    private Object call(String fn) throws Exception { return rt.invoke("call", fn); }

    @Test
    void consoleGoesToTheSinkWithItsLevel() throws Exception {
        rt.load("t.uijs", "function hi() { console.log('a', 1); console.info('i'); console.warn('w'); console.error('e'); print('p'); }");
        call("hi");
        assertEquals(List.of("log:a 1", "log:i", "error:w", "error:e", "log:p"), console);
    }

    @Test
    void callReturnsPrimitivesAndMissingFunctionsAreNull() throws Exception {
        rt.load("t.uijs", "function n() { return 42; } function s() { return 'x'; }");
        assertEquals(42.0, call("n"));
        assertEquals("x", call("s"));
        assertEquals(null, call("missing"));
    }

    @Test
    void entriesReportTheNextTimerDelay() throws Exception {
        rt.load("t.uijs", "function arm() { setTimeout(function () {}, 500); }");
        assertEquals(-1.0, rt.invoke("timers"));
        Object next = rt.invoke("call", "arm");
        assertEquals(null, next, "call 은 함수의 반환값을 돌려준다");
        double delay = (Double) rt.invoke("timers");
        assertTrue(delay > 0 && delay <= 500, "다음 타이머까지 남은 시간: " + delay);
    }

    @Test
    void syntaxAndRuntimeErrorsAreScriptExceptions() throws Exception {
        assertThrows(ScriptRuntime.ScriptException.class, () -> rt.load("bad.uijs", "function ("));
        rt.load("t.uijs", "function boom() { throw new Error('nope'); }");
        ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> call("boom"));
        assertTrue(e.getMessage().contains("nope"));
    }

    @Test
    void scriptsCannotTouchJavaFilesProcessesOrTheEnvironment() throws Exception {
        rt.load("t.uijs", String.join("\n",
                "function tryHost() { Java.type('java.lang.System').exit(1); }",
                "function tryIo() { return load('/etc/passwd'); }",
                "function tryRequire() { return require('fs'); }",
                "function tryProcess() { return process.env.PATH; }",
                "function tryEval() { return eval('1 + 1'); }",
                "function tryFunction() { return new Function('return 1')(); }",
                "function tryPackages() { return Packages.java.lang.System; }"));
        for (String fn : List.of("tryHost", "tryIo", "tryRequire", "tryProcess", "tryEval", "tryFunction", "tryPackages")) {
            assertThrows(ScriptRuntime.ScriptException.class, () -> call(fn), fn);
        }
        rt.load("ok.uijs", "function fine() { return 'ok'; }");
        assertEquals("ok", call("fine"), "위의 시도들이 컨텍스트를 망가뜨리지 않았다");
    }

    @Test
    void infiniteLoopsAreStoppedAndTheRuntimeKeepsWorking() throws Exception {
        rt.load("t.uijs", "function spin() { while (true) {} } function fine() { return 'alive'; }");
        long t0 = System.nanoTime();
        ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> call("spin"));
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 5_000, "한도 안에 끝난다");
        assertTrue(e.getMessage().contains("한도"), e.getMessage());
        assertEquals("alive", call("fine"), "중단 뒤에도 다음 호출은 동작한다");
    }

    /** 문장 수 한도는 사실상 없고 시간 한도만 짧은 런타임(시간 한도의 interrupt 만 일어난다). */
    private static GraalScriptRuntime timeOnly() { return new GraalScriptRuntime(Long.MAX_VALUE / 2, Duration.ofMillis(200)); }

    @Test
    void timeLimitInterruptResetsTheScriptState() throws Exception {
        GraalScriptRuntime t = timeOnly();
        try {
            t.load("t.uijs", "var n = 0; function spin() { n = 99; for (;;) {} } function get() { return n; }");
            ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals(I18n.tr("better_uiux.script.time_limit", 200L), e.getMessage());
            assertEquals(0.0, t.invoke("call", "get"), "시간 한도 뒤에는 컨텍스트를 새로 만들어 반쯤 끝난 상태가 남지 않는다");
        } finally {
            t.close();
        }
    }

    @Test
    void rebuildIsBoundedByTheTimeLimit() throws Exception {
        GraalScriptRuntime t = timeOnly();
        t.load("a.uijs", "function arm() { globalThis.ok = true; } function fine() { return 'alive'; }");
        t.invoke("call", "arm");
        t.load("b.uijs", "if (!globalThis.ok) { for (;;) {} }");                   // 처음엔 바로 끝나고, 다시 만들 때만 멈춘다
        t.setModules(rel -> null, "sub");                                           // cwd 가 바뀌어 다음 호출에서 다시 만든다
        ScriptRuntime.ScriptException e = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "fine")),
                "다시 만들기에도 감시 타이머가 걸린다");
        assertEquals(I18n.tr("better_uiux.script.time_limit", 200L), e.getMessage());
        t.close();                                                                  // 멈췄다면 호출이 잠금을 쥐고 있어 닫지 않는다
    }

    @Test
    void rebuildGivesEachSourceItsOwnTimeBudget() throws Exception {
        GraalScriptRuntime t = new GraalScriptRuntime(Long.MAX_VALUE / 2, Duration.ofMillis(500));
        try {
            String busy = "var t0 = Date.now(); while (Date.now() - t0 < 250) {}";             // 하나는 한도 안, 셋을 합치면 넘는다
            t.load("a.uijs", busy);
            t.load("b.uijs", busy);
            t.load("c.uijs", busy + " function spin() { for (;;) {} } function fine() { return 'ok'; }");
            assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals("ok", t.invoke("call", "fine"), "소스마다 따로 불러올 수 있었으면 다시 만들 수도 있다");
            assertEquals("ok", t.invoke("call", "fine"));
        } finally {
            t.close();
        }
    }

    @Test
    void rebuildGivesEachSourceItsOwnStatementBudget() throws Exception {
        GraalScriptRuntime t = new GraalScriptRuntime(100_000, Duration.ofSeconds(30));
        try {
            String busy = "(function () { var x = 0; for (var i = 0; i < 20000; i++) { x++; } })();"; // 하나는 한도 안, 다섯을 합치면 넘는다
            for (int i = 0; i < 5; i++) t.load("s" + i + ".uijs", busy);
            t.load("f.uijs", "function spin() { for (;;) {} } function fine() { return 'ok'; }");
            ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals(I18n.tr("better_uiux.script.statement_limit", 100_000L), e.getMessage());
            assertEquals("ok", t.invoke("call", "fine"));
        } finally {
            t.close();
        }
    }

    /** init 에서 window 에 리스너와 타이머를 단다. fire() 는 리스너가 받은 횟수를 돌려준다. */
    private static final String INIT_LISTENER = String.join("\n",
            "var hits = 0, inits = 0;",
            "function onInit() { inits++; addEventListener('ping', function () { hits++; }); setTimeout(function () {}, 5000); }",
            "function fire() { dispatchEvent(new Event('ping')); return hits; }",
            "function count() { return inits; }",
            "function spin() { for (;;) {} }");

    @Test
    void timeLimitRebuildReplaysInit() throws Exception {
        GraalScriptRuntime t = timeOnly();
        try {
            t.load("t.uijs", INIT_LISTENER);
            t.invoke("init");
            assertEquals(1.0, t.invoke("call", "fire"));
            assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals(1.0, t.invoke("call", "fire"), "init 에서 단 리스너가 새 컨텍스트에도 있다(상태는 처음부터)");
            assertEquals(1.0, t.invoke("call", "count"), "init 은 새 컨텍스트에서 한 번만 돌았다");
            double delay = (Double) t.invoke("timers");
            assertTrue(delay > 0 && delay <= 5000, "init 에서 건 타이머도 다시 걸렸다: " + delay);
        } finally {
            t.close();
        }
    }

    @Test
    void statementLimitRebuildReplaysInit() throws Exception {
        GraalScriptRuntime t = new GraalScriptRuntime(100_000, Duration.ofSeconds(30));
        try {
            t.load("t.uijs", INIT_LISTENER);
            t.invoke("init");
            ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals(I18n.tr("better_uiux.script.statement_limit", 100_000L), e.getMessage());
            assertEquals(1.0, t.invoke("call", "fire"));
        } finally {
            t.close();
        }
    }

    @Test
    void initErrorsDoNotBreakTheRebuild() throws Exception {
        GraalScriptRuntime t = timeOnly();
        List<String> lines = new ArrayList<>();
        t.setConsole((level, line) -> lines.add(level + ":" + line));
        try {
            t.load("t.uijs", INIT_LISTENER.replace("setTimeout(function () {}, 5000); }", "throw new Error('late'); }"));
            assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("init"));
            assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals(1.0, t.invoke("call", "fire"), "새로 연 문서처럼 init 이 오류 전에 단 리스너는 남는다");
            assertTrue(lines.stream().anyMatch(l -> l.startsWith("error:") && l.contains("late")), lines.toString());
            assertEquals(2.0, t.invoke("call", "fire"), "다시 만들기는 한 번으로 끝났다");
        } finally {
            t.close();
        }
    }

    @Test
    void initThatHitTheTimeLimitIsNotReplayed() throws Exception {
        GraalScriptRuntime t = timeOnly();
        try {
            t.load("t.uijs", "var inits = 0; function onInit() { inits++; for (;;) {} } function count() { return inits; }");
            assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("init"));
            assertEquals(0.0, t.invoke("call", "count"), "끝나지 않는 init 을 다시 돌려 모든 호출이 막히지 않는다");
        } finally {
            t.close();
        }
    }

    @Test
    void hugeStringsAreRefused() throws Exception {
        rt.load("t.uijs", "function big() { var s = 'x'; for (var i = 0; i < 40; i++) s = s + s; return s.length; }");
        assertThrows(ScriptRuntime.ScriptException.class, () -> call("big"));
    }

    @Test
    void closedRuntimesRefuseCalls() {
        rt.close();
        assertThrows(ScriptRuntime.ScriptException.class, () -> call("x"));
    }

    @Test
    void consoleFloodIsCapped() throws Exception {
        rt.load("t.uijs", "function flood() { for (var i = 0; i < 2000; i++) console.log(i); }");
        call("flood");
        assertEquals(GraalScriptRuntime.MAX_CONSOLE_LINES + 1, console.size());
        assertTrue(console.get(console.size() - 1).startsWith("warn:"), console.get(console.size() - 1));
    }

    // ---- 문서까지 이어서 ----

    @Test
    void endToEndButtonClickRunsJavaScriptAndEditsTheDocument() throws Exception {
        try (Harness h = new Harness("<screen><script>"
                + "var clicks = 0;"
                + "function onInit() { document.getElementById('count').textContent = 'clicks: 0'; }"
                + "function clicked(ev) { clicks++;"
                + "  document.querySelector('#count').textContent = 'clicks: ' + clicks + ' by ' + this.id + ' name=' + document.getElementById('name').value;"
                + "  document.documentElement.style.setProperty('--accent', clicks > 1 ? '#FF0000FF' : '#00FF00FF');"
                + "  document.getElementById('count').classList.toggle('hot', clicks > 1); mc.command('say clicked ' + clicks); console.log('x'); }"
                + "</script>"
                + "<label id=\"count\" text=\"-\"/><textfield id=\"name\" value=\"Steve\" x=\"10\" y=\"60\" width=\"80\"/>"
                + "<button id=\"go\" x=\"10\" y=\"100\" text=\"Go\" onClick=\"script:clicked\"/></screen>").start()) {
            assertEquals("clicks: 0", h.doc.query("#count").text());
            h.click("#go");
            h.click("#go");
            assertEquals("clicks: 2 by go name=Steve", h.doc.query("#count").text(), h.logs + " " + h.doc.warnings());
            assertTrue(h.doc.query("#count").hasClass("hot"));
            h.doc.layout(400, 300);
            assertEquals("#FF0000FF", h.doc.variable("accent"));
            assertEquals(List.of("say clicked 1", "say clicked 2"), h.commands);
            assertEquals(List.of("x", "x"), h.logs);
            assertEquals(List.of(), h.doc.warnings());
        }
    }

    @Test
    void runtimesShareOneEngineButNotTheirState() throws Exception {
        GraalScriptRuntime other = new GraalScriptRuntime();
        try {
            rt.load("a.uijs", "var secret = 'A'; function who() { return typeof globalThis.secret + ':' + secret; }");
            other.load("b.uijs", "function who() { return typeof globalThis.secret; }");
            assertEquals("string:A", call("who"));
            assertEquals("undefined", other.invoke("call", "who"), "다른 런타임의 전역은 보이지 않는다");
        } finally {
            other.close();
        }
        assertEquals("string:A", call("who"), "다른 런타임을 닫아도 영향이 없다");
    }

    @Test
    void prewarmMakesTheNextRuntimeStartFast() {
        GraalScriptRuntime.prewarm();
        long t0 = System.nanoTime();
        GraalScriptRuntime fresh = new GraalScriptRuntime();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        fresh.close();
        assertTrue(ms < 2_000, "예열 뒤 런타임 생성 시간: " + ms + "ms");
    }
}
