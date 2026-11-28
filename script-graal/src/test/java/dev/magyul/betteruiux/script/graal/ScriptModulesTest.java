package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ModuleOrigin;
import dev.magyul.betteruiux.core.script.api.ModulePolicy;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 내장 모듈(require('이름공간:이름'))과 직접 만든 require 로더. */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class ScriptModulesTest {
    /** 테스트용 모듈: 열린 세션 수를 세고, 받은 인자를 돌려준다. */
    static final class Fake implements ScriptModule {
        final String name;
        final Access access;
        final String wrapper;
        final AtomicInteger opened = new AtomicInteger(), closed = new AtomicInteger();
        final List<ModuleContext> contexts = new ArrayList<>();
        final List<ModuleContext.Async> asyncs = new ArrayList<>();

        Fake(String name, Access access, String wrapper) {
            this.name = name;
            this.access = access;
            this.wrapper = wrapper;
        }

        @Override public String name() { return name; }

        @Override public Access access() { return access; }

        @Override public Access access(String fn) { return fn.equals("danger") ? Access.WRITE : access; }

        @Override public List<String> functions() { return List.of("echo", "info", "danger", "fire", "boom", "bad", "later"); }

        @Override public String wrapper() { return wrapper; }

        @Override public Session open(ModuleContext ctx) {
            opened.incrementAndGet();
            contexts.add(ctx);
            return new Session() {
                @Override public Object call(String fn, List<Object> args) {
                    return switch (fn) {
                        case "echo" -> args;
                        case "info" -> Map.of("name", name, "server", ctx.origin().serverPack(), "list", List.of(1, 2, 3));
                        case "danger" -> "done";
                        case "fire" -> {
                            ctx.emit("ping", Map.of("n", args.isEmpty() ? 0 : args.get(0)));
                            yield null;
                        }
                        case "boom" -> throw new IllegalStateException("internal");
                        case "bad" -> throw new IllegalArgumentException("bad argument");
                        case "later" -> {
                            ModuleContext.Async a = ctx.async();
                            asyncs.add(a);
                            yield a.marker();
                        }
                        default -> null;
                    };
                }

                @Override public void close() { closed.incrementAndGet(); }
            };
        }
    }

    private static Harness harness(ScriptModules reg, ModuleOrigin origin, ModulePolicy policy, Map<String, String> files, GraalScriptRuntime rt)
            throws Exception {
        rt.setModules(files::get, "");
        Harness h = new Harness("<screen/>", rt);
        h.host.setModules(reg, policy, origin);
        return h.start();
    }

    private static Harness harness(ScriptModules reg, ModuleOrigin origin, Map<String, String> files) throws Exception {
        return harness(reg, origin, ModulePolicy.allowAll(), files, new GraalScriptRuntime());
    }

    private static String attempt(String expr) {
        return "(function () { try { return String(" + expr + "); } catch (e) { return e.name + ': ' + e.message; } })()";
    }

    @Test
    void builtinModulesLoadLazilyOnceAndAreSharedWithPackModules() throws Exception {
        ScriptModules reg = new ScriptModules();
        Fake fake = new Fake("test:fake", ScriptModule.Access.READ, null);
        reg.register(fake);
        Map<String, String> files = Map.of("lib/use.js", "const f = require('test:fake'); exports.f = f; exports.echo = f.echo('a', 2);");
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, files)) {
            assertEquals(0, fake.opened.get(), "불러오기 전에는 세션이 없다");
            assertEquals("true|a,2|true", h.eval("[require('test:fake') === require('./lib/use').f, require('./lib/use').echo.join(','),"
                    + " Object.isFrozen(require('test:fake'))].join('|')"));
            assertEquals("test:fake|false|1,2,3", h.eval("(function () { var i = require('test:fake').info(); return [i.name, i.server, i.list.join(',')].join('|'); })()"));
            assertEquals(1, fake.opened.get(), "문서마다 한 번만 연다");
            assertEquals("function|function", h.eval("[typeof require('test:fake').on, typeof require('test:fake').once].join('|')"));
        }
        assertEquals(1, fake.closed.get(), "문서를 닫으면 세션도 닫힌다");
    }

    @Test
    void eventsReachListeners() throws Exception {
        ScriptModules reg = new ScriptModules();
        reg.register(new Fake("test:fake", ScriptModule.Access.READ, null));
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, Map.of())) {
            h.load("var got = []; const f = require('test:fake'); function onPing(e) { got.push(e.n); }"
                    + " f.on('ping', onPing); f.once('ping', function (e) { got.push('once' + e.n); });"
                    + " function out() { return got.join(','); } function stop() { f.off('ping', onPing); }");
            h.load("function fire(n) { require('test:fake').fire(n); }");
            h.call("fire", 1);
            h.call("fire", 2);
            h.call("stop");
            h.call("fire", 3);
            assertEquals("1,once1,2", h.call("out"));
        }
    }

    @Test
    void asyncCallsBecomePromises() throws Exception {
        ScriptModules reg = new ScriptModules();
        Fake fake = new Fake("test:fake", ScriptModule.Access.READ, null);
        reg.register(fake);
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, Map.of())) {
            h.load("var got = []; function out() { return got.join(','); }"
                    + " function start() { const f = require('test:fake');"
                    + "  f.later().then(v => got.push('ok:' + v.n), e => got.push('bad'));"
                    + "  f.later().then(v => got.push('bad'), e => got.push(e.name + ':' + e.message)); }");
            h.call("start");
            assertEquals(2, fake.asyncs.size());
            assertEquals("", h.call("out"), "끝나기 전에는 아무것도 없다");
            fake.asyncs.get(1).reject("NotFoundError", "gone");
            fake.asyncs.get(0).resolve(Map.of("n", 7));
            fake.asyncs.get(0).resolve(Map.of("n", 8));                      // 두 번째는 무시
            assertEquals("NotFoundError:gone,ok:7", h.call("out"));
        }
    }

    @Test
    void wrapperSourceShapesTheModule() throws Exception {
        ScriptModules reg = new ScriptModules();
        String wrapper = "'use strict'; class Thing { constructor(v) { this.v = v; } twice() { return this.v * 2; } }"
                + " exports.make = function (v) { return new Thing(host.call('echo', v)[0]); };"
                + " exports.name = host.name; exports.on = host.on; module.exports = Object.freeze(exports);";
        reg.register(new Fake("test:wrapped", ScriptModule.Access.READ, wrapper));
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, Map.of())) {
            assertEquals("42|test:wrapped|undefined", h.eval("[require('test:wrapped').make(21).twice(), require('test:wrapped').name,"
                    + " typeof require('test:wrapped').echo].join('|')"));
        }
    }

    @Test
    void serverScreensOnlyGetReadModulesAndFunctions() throws Exception {
        ScriptModules reg = new ScriptModules();
        Fake read = new Fake("test:read", ScriptModule.Access.READ, null), write = new Fake("test:write", ScriptModule.Access.WRITE, null);
        reg.register(read);
        reg.register(write);
        try (Harness h = harness(reg, ModuleOrigin.server("srv"), Map.of())) {
            assertTrue(h.eval(attempt("require('test:write')")).startsWith("SecurityError"), h.eval(attempt("require('test:write')")));
            assertEquals(0, write.opened.get(), "막힌 모듈은 열리지 않는다");
            assertEquals("true", h.eval("require('test:read').info().server"));
            assertTrue(h.eval(attempt("require('test:read').danger()")).startsWith("SecurityError"), "READ 모듈 안의 WRITE 함수도 막는다");
        }
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, Map.of())) {
            assertEquals("done|done", h.eval("[require('test:write').danger(), require('test:read').danger()].join('|')"));
        }
    }

    @Test
    void configPolicyAndUnknownNames() throws Exception {
        ScriptModules reg = new ScriptModules();
        reg.register(new Fake("test:fake", ScriptModule.Access.READ, null));
        reg.register(new Fake("other:mod", ScriptModule.Access.READ, null));
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, ModulePolicy.parse("test:*"), Map.of(), new GraalScriptRuntime())) {
            assertEquals("ok", h.eval("require('test:fake') ? 'ok' : 'no'"));
            assertTrue(h.eval(attempt("require('other:mod')")).startsWith("SecurityError"), "설정에서 막힌 모듈");
            assertTrue(h.eval(attempt("require('test:missing')")).startsWith("NotFoundError"), "없는 모듈");
            assertTrue(h.eval(attempt("require('test:fake').boom()")).startsWith("OperationError"), "내부 오류는 감춘다");
            assertTrue(h.eval(attempt("require('test:fake').bad()")).startsWith("TypeError: bad argument"), h.eval(attempt("require('test:fake').bad()")));
        }
    }

    @Test
    void sessionsSurviveAContextRebuild() throws Exception {
        ScriptModules reg = new ScriptModules();
        Fake fake = new Fake("test:fake", ScriptModule.Access.READ, null);
        reg.register(fake);
        GraalScriptRuntime rt = new GraalScriptRuntime(200_000, Duration.ofSeconds(5));
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, ModulePolicy.allowAll(), Map.of(), rt)) {
            h.load("function use() { return require('test:fake').echo('x')[0]; } function spin() { for (;;) {} }");
            assertEquals("x", h.call("use"));
            try {
                h.call("spin");
            } catch (Exception expected) {
                // 문장 수 한도로 컨텍스트가 닫힌다
            }
            assertEquals("x", h.call("use"), "새 컨텍스트에서도 모듈을 다시 불러올 수 있다");
            assertEquals(1, fake.opened.get(), "Java 세션은 그대로 유지된다");
        }
    }

    @Test
    void packRequireKeepsNodeSemantics() throws Exception {
        Map<String, String> files = Map.of(
                "screens/shop/a.js", "exports.loaded = false; const b = require('./b'); exports.fromB = b.sawA; exports.loaded = true;",
                "screens/shop/b.js", "const a = require('./a'); exports.sawA = a.loaded; exports.file = __filename; exports.dir = __dirname;",
                "node_modules/pkg/package.json", "{\"main\": \"lib/main.js\"}",
                "node_modules/pkg/lib/main.js", "module.exports = 'main';",
                "screens/node_modules/near/index.js", "module.exports = 'near';",
                "broken.js", "this is not javascript");
        GraalScriptRuntime rt = new GraalScriptRuntime();
        rt.setModules(files::get, "screens/shop");
        try (Harness h = new Harness("<screen/>", rt).start()) {
            assertEquals("false|/screens/shop/b.js|/screens/shop|main|near|/node_modules/pkg/lib/main.js",
                    h.eval("[require('./a').fromB, require('./b').file, require('./b').dir, require('pkg'), require('near'), require.resolve('pkg')].join('|')"));
            assertEquals("true", h.eval("require('./a') === require('./a.js')"));
            assertTrue(h.eval(attempt("require('../../broken')")).startsWith("SyntaxError"), h.eval(attempt("require('../../broken')")));
            assertTrue(h.eval(attempt("require('../../../x')")).contains("Cannot find module"), "루트 밖");
            assertTrue(h.eval(attempt("require(42)")).startsWith("TypeError"));
        }
    }

    /** 파일 스크립트(<script src>)의 require 는 그 파일의 폴더 기준(브라우저 모듈처럼), 인라인 스크립트는 문서 폴더 기준. */
    @Test
    void fileScriptsRequireRelativeToTheirOwnFile() throws Exception {
        Map<String, String> files = Map.of(
                "screens/shop/assets/js/lib/x.js", "exports.v = 'js-lib';",
                "screens/shop/lib/x.js", "exports.v = 'doc-lib';",
                "screens/common/y.js", "exports.v = 'common';");
        GraalScriptRuntime rt = new GraalScriptRuntime();
        rt.setModules(files::get, "screens/shop");
        try (Harness h = new Harness("<screen/>", rt).start()) {
            rt.loadFile("assets/js/page.uijs", "const atLoad = require('./lib/x.js').v;"
                    + " function fromPage() { return atLoad + '|' + require('./lib/x.js').v + '|' + require.resolve('./lib/x.js'); }");
            assertEquals("js-lib|js-lib|/screens/shop/assets/js/lib/x.js", String.valueOf(h.call("fromPage")),
                    "처음 실행할 때도, 나중에 부른 함수 안에서도 그 파일의 폴더 기준");
            rt.loadFile("../common/page2.uijs", "function fromSibling() { return require('./y.js').v; }");
            assertEquals("common", String.valueOf(h.call("fromSibling")), "문서 폴더 밖(팩 안)의 스크립트 파일");
            h.load("function fromInline() { return require('./lib/x.js').v; }");
            assertEquals("doc-lib", String.valueOf(h.call("fromInline")), "인라인 스크립트는 문서 폴더 기준");
            rt.loadFile("../../../evil.uijs", "function fromOutside() { return require('./lib/x.js').v; }");
            assertEquals("doc-lib", String.valueOf(h.call("fromOutside")), "팩 밖 경로의 스크립트는 문서 폴더로 돌아간다");
        }
    }

    @Test
    void translateArgumentsArePlainStrings() throws Exception {
        try (Harness h = new Harness("<screen/>").start()) {
            assertTrue(h.eval("i18n.t('better_uiux.script.module.not_found', 'abc')").contains("'abc'"), "i18n.t 인자가 그대로 들어간다");
        }
    }

    @Test
    void workersCannotUseBuiltinModules() throws Exception {
        ScriptModules reg = new ScriptModules();
        reg.register(new Fake("test:fake", ScriptModule.Access.READ, null));
        try (Harness h = harness(reg, ModuleOrigin.LOCAL, Map.of())) {
            h.load("var got = []; function out() { return got.join(','); }"
                    + " function start() { var w = new Worker(\"try { require('test:fake'); postMessage('loaded'); } catch (e) { postMessage(e.message); }\", {type: 'string'});"
                    + "  w.onmessage = function (e) { got.push(e.data); }; }");
            h.call("start");
            for (int i = 0; i < 100 && String.valueOf(h.call("out")).isEmpty(); i++) {
                Thread.sleep(20);
                h.advance(16);
            }
            String out = String.valueOf(h.call("out"));
            assertTrue(out.contains("test:fake") && !out.contains("loaded"), out);
        }
    }
}
