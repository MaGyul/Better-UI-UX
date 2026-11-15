package dev.magyul.betteruiux.script.graal;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.doc.UiClock;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.script.CommandPolicy;
import dev.magyul.betteruiux.core.script.ScriptHost;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 테스트용: 문서 + 진짜 GraalJS 런타임 + 스크립트 호스트(모두 같은 스레드에서 동기로 돈다). 시계는 손으로 움직인다. */
final class Harness implements AutoCloseable {
    static final TextMetrics METRICS = new TextMetrics() {
        @Override public int width(String text) { return text.length() * 6; }

        @Override public int lineHeight() { return 9; }
    };

    final UiDocument doc;
    final GraalScriptRuntime rt;
    final ScriptHost host;
    final List<String> logs = new ArrayList<>(), commands = new ArrayList<>();
    long now = 1_000;

    Harness(String xml) throws Exception { this(xml, new GraalScriptRuntime()); }

    Harness(String xml, GraalScriptRuntime runtime) throws Exception {
        doc = UiDocument.parse(xml, METRICS);
        doc.setClock(new UiClock() {
            @Override public long nowMillis() { return now; }
        });
        doc.setAnimationsEnabled(false);
        doc.layout(400, 300);
        rt = runtime;
        host = new ScriptHost(doc, rt, CommandPolicy.allowing(Set.of("say")), commands::add);
        host.setLogSink(logs::add);
    }

    /** 문서의 script 를 불러오고 init 을 보낸다. */
    Harness start() {
        host.loadScripts(n -> null);
        host.init();
        return this;
    }

    /** 스크립트 하나를 더 불러온다. */
    Harness load(String src) throws Exception {
        rt.load("test.uijs", src);
        return this;
    }

    /** 전역 함수를 부르고 결과(원시값)를 돌려준다. */
    Object call(String fn, Object... args) throws Exception {
        Object[] a = new Object[args.length + 1];
        a[0] = fn;
        System.arraycopy(args, 0, a, 1, args.length);
        return rt.invoke("call", a);
    }

    /** 표현식 값을 문자열로(전역 함수 __eval 을 만들어 부른다). */
    String eval(String expr) throws Exception {
        rt.load("eval.uijs", "function __eval() { return String(" + expr + "); }");
        return String(call("__eval"));
    }

    private static String String(Object o) { return o == null ? "null" : o.toString(); }

    /** 시계를 움직이고 기한이 된 타이머를 돌린다. */
    void advance(long ms) {
        now += ms;
        host.runTimers();
    }

    void click(String selector) {
        var el = doc.query(selector);
        int x = el.x() + 2, y = el.y() + 2;
        doc.mousePressed(x, y, 0);
        doc.mouseReleased(x, y, 0);
    }

    String lastLog() { return logs.isEmpty() ? null : logs.get(logs.size() - 1); }

    @Override
    public void close() { host.close(); }
}
