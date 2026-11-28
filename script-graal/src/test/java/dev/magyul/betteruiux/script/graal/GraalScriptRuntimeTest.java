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

    /**
     * 예열은 버리는 문서에서 DOM 스크립트를 돌린다(첫 화면의 DOM 첫 실행 비용을 미리 낸다). 예열 스크립트가 고장 나면(이름 바뀐 DOM API 등)
     * 조용히 효과가 없어지므로, 예열 스크립트를 진짜 호스트에 돌려 오류 로그가 없는지 본다. 그 뒤의 런타임도 평소처럼 돈다.
     */
    @Test
    void prewarmScriptRunsCleanly() throws Exception {
        GraalScriptRuntime.prewarm();
        try (Harness h = new Harness(GraalScriptRuntime.prewarmXml())) {
            h.load(GraalScriptRuntime.prewarmScript());
            h.host.init();
            assertTrue(h.logs.isEmpty(), "예열 스크립트가 오류 없이 돌아야 한다: " + h.logs);
            assertEquals("x" + "xx", h.doc.query("#title").attr("text"));
            assertEquals(29, h.doc.query("#rows").children().size());
        }
    }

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

    /** init 에서 window 에 리스너를 단다. fire() 는 리스너가 받은 횟수를 돌려준다. */
    private static final String INIT_LISTENER = String.join("\n",
            "var hits = 0, inits = 0;",
            "function onInit() { inits++; addEventListener('ping', function () { hits++; }); }",
            "function fire() { dispatchEvent(new Event('ping')); return hits; }",
            "function spin() { for (;;) {} }");

    @Test
    void timeLimitKeepsTheScriptState() throws Exception {
        GraalScriptRuntime t = timeOnly();
        try {
            t.load("t.uijs", INIT_LISTENER + " var loads = (globalThis.loads || 0) + 1; var n = 0;"
                    + " function slow() { n = 99; for (;;) {} } function get() { return n + '|' + loads + '|' + inits; }");
            t.invoke("init");
            ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "slow"));
            assertEquals(I18n.tr("better_uiux.script.time_limit", 200L), e.getMessage());
            assertEquals("99|1|1", t.invoke("call", "get"), "시간 한도는 그 호출만 끊는다: 컨텍스트를 새로 만들지 않고 init 도 다시 돌리지 않는다");
            assertEquals(1.0, t.invoke("call", "fire"), "init 에서 단 리스너도 그대로 있다");
        } finally {
            t.close();
        }
    }

    @Test
    void statementLimitRebuildsFromTheSourcesWithoutReplayingInit() throws Exception {
        GraalScriptRuntime t = new GraalScriptRuntime(100_000, Duration.ofSeconds(30));
        try {
            t.load("t.uijs", INIT_LISTENER + " var loads = 0; loads++; function get() { return loads + '|' + inits; }");
            t.invoke("init");
            assertEquals(1.0, t.invoke("call", "fire"));
            ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "spin"));
            assertEquals(I18n.tr("better_uiux.script.statement_limit", 100_000L), e.getMessage());
            assertEquals("1|0", t.invoke("call", "get"), "소스는 새 컨텍스트에서 처음부터 다시 돌고, init 은 다시 돌지 않는다");
            assertEquals(0.0, t.invoke("call", "fire"), "init 에서 단 리스너는 되살리지 않는다");
        } finally {
            t.close();
        }
    }

    /** 해석 모드는 처음 지나는 코드가 느리다: 불러오기와 첫 init 은 {@link GraalScriptRuntime#STARTUP_TIME_LIMIT}, 그 뒤는 보통 한도다. */
    @Test
    void firstInitGetsTheStartupBudget() throws Exception {
        GraalScriptRuntime t = timeOnly();                                          // 보통 한도 200ms
        try {
            t.load("s.uijs", "function busy(ms) { const end = Date.now() + ms; while (Date.now() < end) {} }"
                    + " function onInit() { busy(400); globalThis.done = true; } function get() { return String(globalThis.done); }");
            t.invoke("init");                                                       // 400ms: 시작 한도(1.5초) 안이라 끊기지 않는다
            assertEquals("true", t.invoke("call", "get"));
            ScriptRuntime.ScriptException e = assertThrows(ScriptRuntime.ScriptException.class, () -> t.invoke("call", "busy", 400));
            assertEquals(I18n.tr("better_uiux.script.time_limit", 200L), e.getMessage(), "첫 init 뒤에는 보통 한도");
        } finally {
            t.close();
        }
    }

    @Test
    void rebuildIsBoundedByTheTimeLimit() throws Exception {
        GraalScriptRuntime t = timeOnly();
        List<String> lines = new ArrayList<>();
        t.setConsole((level, line) -> lines.add(level + ":" + line));
        t.load("a.uijs", "function arm() { globalThis.ok = true; } function fine() { return 'alive'; }");
        t.invoke("init");                                                           // 시작이 끝났다: 그 뒤의 다시 만들기는 보통 한도
        t.invoke("call", "arm");
        t.load("b.uijs", "if (!globalThis.ok) { for (;;) {} }");                   // 처음엔 바로 끝나고, 다시 만들 때만 멈춘다
        t.setModules(rel -> null, "sub");                                           // cwd 가 바뀌어 다음 호출에서 다시 만든다
        Object r = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> t.invoke("call", "fine"), "다시 만들기에도 감시 타이머가 걸린다");
        assertEquals("alive", r, "시간 한도로 끊긴 소스는 알리고 남은 것으로 이어 간다");
        assertEquals(List.of("error:" + I18n.tr("better_uiux.script.reset_source_failed", "b.uijs",
                I18n.tr("better_uiux.script.time_limit", 200L))), lines);
        t.close();                                                                  // 멈췄다면 호출이 잠금을 쥐고 있어 닫지 않는다
    }

    @Test
    void rebuildGivesEachSourceItsOwnTimeBudget() throws Exception {
        GraalScriptRuntime t = new GraalScriptRuntime(Long.MAX_VALUE / 2, Duration.ofMillis(500));
        List<String> lines = new ArrayList<>();
        t.setConsole((level, line) -> lines.add(level + ":" + line));
        try {
            String busy = "var t0 = Date.now(); while (Date.now() - t0 < 250) {}";             // 하나는 한도 안, 셋을 합치면 넘는다
            t.load("a.uijs", busy);
            t.load("b.uijs", busy);
            t.load("c.uijs", busy + " function fine() { return 'ok'; }");
            t.setModules(rel -> null, "sub");                                       // 다음 호출에서 다시 만든다
            assertEquals("ok", t.invoke("call", "fine"));
            assertEquals(List.of(), lines, "소스마다 따로 불러올 수 있었으면 다시 만들 때도 한도에 걸리지 않는다");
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

    @Test
    void sourceThatFailsDuringTheRebuildIsReportedOnce() throws Exception {
        GraalScriptRuntime t = new GraalScriptRuntime(100_000, Duration.ofSeconds(30));
        try (Harness h = new Harness("<screen><label id=\"loading\"/><column id=\"c\"/></screen>", t)) {
            t.load("a.uijs", "document.getElementById('c').appendChild(document.createElement('label'));");
            // 다시 돌면 #loading 이 이미 없어 TypeError 가 난다(선언된 함수는 그래도 생긴다)
            t.load("b.uijs", "document.getElementById('loading').remove(); function spin() { for (;;) {} }"
                    + " function size() { return document.getElementById('c').children.length; }");
            assertEquals(1.0, h.call("size"));
            assertThrows(ScriptRuntime.ScriptException.class, () -> h.call("spin"));
            int before = h.logs.size();
            for (int i = 0; i < 3; i++) assertEquals(2.0, h.call("size"), "다시 만들기는 한 번만: 앞 소스의 부수 효과가 되풀이되지 않는다");
            List<String> reported = h.logs.subList(before, h.logs.size());
            assertEquals(1, reported.size(), reported.toString());
            assertTrue(reported.get(0).contains("b.uijs") && reported.get(0).contains("remove"), reported.toString());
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
