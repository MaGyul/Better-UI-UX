package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.script.ScriptStorage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** 타이머, GraalJS 기본 기능(옵션), require, 저장소, Worker. */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class RuntimeFeaturesTest {
    @TempDir
    Path tmp;

    private static Harness plain() throws Exception { return new Harness("<screen><label id=\"out\"/></screen>").start(); }

    // ---- 타이머 ----

    @Test
    void timersRunInOrderWithArgumentsAndCanBeCleared() throws Exception {
        try (Harness h = plain()) {
            h.load("var seen = []; function out() { return seen.join(' '); }"
                    + " function t() {"
                    + "  setTimeout(function (a, b) { seen.push('t100:' + a + b); }, 100, 'x', 'y');"
                    + "  setTimeout(function () { seen.push('t50'); }, 50);"
                    + "  var dead = setTimeout(function () { seen.push('dead'); }, 10); clearTimeout(dead);"
                    + "  var byNumber = setTimeout(function () { seen.push('num'); }, 10); clearTimeout(+byNumber);"
                    + "  var n = 0, iv = setInterval(function () { seen.push('iv' + (++n)); if (n === 3) clearInterval(iv); }, 30);"
                    + "  setImmediate(function () { seen.push('imm'); });"
                    + "  Promise.resolve().then(function () { seen.push('micro'); });"
                    + "  queueMicrotask(function () { seen.push('qm'); });"
                    + " }");
            h.call("t");
            assertEquals("micro qm imm", h.call("out"), "마이크로태스크 → setImmediate");
            for (int i = 0; i < 12; i++) h.advance(10);
            assertEquals("micro qm imm iv1 t50 iv2 iv3 t100:xy", h.call("out"));
        }
    }

    @Test
    void timeoutObjectsHaveNodeMethods() throws Exception {
        try (Harness h = plain()) {
            h.load("var fired = 0, t; function out() { return fired; }"
                    + " function arm() { t = setTimeout(function () { fired++; }, 100); return [typeof t.ref, t.hasRef(), t.unref().hasRef(), typeof t[Symbol.dispose]].join(','); }"
                    + " function refresh() { t.refresh(); }");
            assertEquals("function,true,false,function", h.call("arm"));
            h.advance(80);
            h.call("refresh");
            h.advance(80);
            assertEquals(0.0, h.call("out"), "refresh 로 처음부터 다시 셌다");
            h.advance(30);
            assertEquals(1.0, h.call("out"));
        }
    }

    @Test
    void requestAnimationFrameRunsOnPaint() throws Exception {
        try (Harness h = plain()) {
            h.load("var frames = []; function out() { return frames.length; }"
                    + " function t() { requestAnimationFrame(function (ts) { frames.push(ts); }); nextFrame().then(function () { frames.push('p'); }); }");
            h.call("t");
            assertTrue(h.host.dom().wantsFrame());
            h.doc.paint(NullGfx.create(), 0, 0);
            assertEquals(2.0, h.call("out"));
            assertTrue(!h.host.dom().wantsFrame(), "모두 실행되면 프레임 요청을 끈다");
        }
    }

    // ---- GraalJS 기본 기능 ----

    @Test
    void builtinOptionsAreEnabled() throws Exception {
        try (Harness h = plain()) {
            assertEquals("number|function|object|true|function|36|function|true",
                    h.eval("[typeof performance.now(), typeof TextEncoder, typeof global, /[[a-z]--[aeiou]]/v.test('b'),"
                            + " typeof crypto.getRandomValues, crypto.randomUUID().length, typeof DisposableStack,"
                            + " (function () { class A { #x = 1; get x() { return this.#x; } } return new A().x === 1; })()].join('|')"));
            assertEquals("string", h.eval("typeof structuredClone({a: [1, {b: 2}]}).a[1].b === 'number' ? 'string' : 'x'"));
        }
    }

    // ---- require ----

    @Test
    void requireReadsOnlyThePack() throws Exception {
        Map<String, String> files = Map.of(
                "lib/math.js", "exports.add = function (a, b) { return a + b; };",
                "data.json", "{\"v\": 42}",
                "node_modules/greet/index.js", "module.exports = function (n) { return 'hi ' + n; };",
                "storage.uidat", "module.exports = 'secret';",
                "evil.txt", "module.exports = 1;");
        GraalScriptRuntime rt = new GraalScriptRuntime();
        rt.setModules(files::get, "");
        try (Harness h = new Harness("<screen/>", rt).start()) {
            assertEquals("5|42|hi x", h.eval("[require('./lib/math').add(2, 3), require('./data.json').v, require('greet')('x')].join('|')"));
            for (String bad : new String[] {"../outside.js", "/etc/passwd", "C:/Windows/win.ini", "fs", "./storage.uidat", "./evil.txt"}) {
                assertEquals("blocked", h.eval("(function () { try { require('" + bad + "'); return 'loaded'; } catch (e) { return 'blocked'; } })()"), bad);
            }
        }
    }

    // ---- 저장소 ----

    @Test
    void storageKeepsPrimitiveTypesAndPersists() throws Exception {
        Path file = tmp.resolve("storage.uidat");
        ScriptStorage local = new ScriptStorage(file, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
        ScriptStorage global = new ScriptStorage(tmp.resolve("global.uidat"), ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
        try (Harness h = new Harness("<screen/>")) {
            h.host.setStorage(local, global);
            h.start();
            h.load("function t() { storage.setItem('n', -0); storage.s = 'hi'; storage.b = true; storage.big = 12345678901234567890n;"
                    + " storage.nul = null; storage.und = undefined; storage.nan = NaN; globalStorage.shared = 1;"
                    + " var bad = 'ok'; try { storage.obj = {}; } catch (e) { bad = e.name; }"
                    + " return [Object.is(storage.n, -0), typeof storage.s, storage.b, typeof storage.big, storage.big === 12345678901234567890n,"
                    + "  storage.nul, storage.has('und'), storage.und, Number.isNaN(storage.nan), storage.getItem('missing'),"
                    + "  storage.length, Object.keys(storage).join('/'), 'b' in storage, bad, storage.persistent].join(','); }");
            assertEquals("true,string,true,bigint,true,,true,,true,,7,n/s/b/big/nul/und/nan,true,TypeError,true", h.call("t"));
        }
        local.save();
        ScriptStorage again = new ScriptStorage(file, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
        assertEquals(7, again.size());
        assertEquals(new java.math.BigInteger("12345678901234567890"), again.get("big"));
        assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits((Double) again.get("n")));
        assertTrue(Files.size(file) == again.bytesUsed(), "계산한 크기 = 실제 파일 크기");
    }

    @Test
    void storageEventsReachOtherDocumentsOnly() throws Exception {
        ScriptStorage shared = new ScriptStorage(null, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
        try (Harness a = new Harness("<screen/>"); Harness b = new Harness("<screen/>")) {
            a.host.setStorage(shared, null);
            b.host.setStorage(shared, null);
            a.start();
            b.start();
            String listen = "var ev = []; window.addEventListener('storage', function (e) { ev.push(e.key + '=' + e.oldValue + '>' + e.newValue + ':' + (e.storageArea === storage)); });"
                    + " function out() { return ev.join(' '); } function put(k, v) { storage.setItem(k, v); }";
            a.load(listen);
            b.load(listen);
            a.call("put", "k", 5);
            assertEquals("", a.call("out"), "자기 변경은 받지 않는다");
            assertEquals("k=null>5:true", b.call("out"));
        }
    }

    @Test
    void worldStorageIsNullOutsideAWorldAndAnnouncesWorldChanges() throws Exception {
        ScriptStorage worldA = new ScriptStorage(null, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
        ScriptStorage worldB = new ScriptStorage(null, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
        try (Harness h = new Harness("<screen/>")) {
            h.start();
            h.load("var ev = []; var kept = worldStorage;"
                    + " window.addEventListener('storage', function (e) { ev.push(e.key + ':' + e.newValue + ':' + (e.storageArea === worldStorage) + ':' + (worldStorage === null)); });"
                    + " function out() { return ev.join(' '); }"
                    + " function outside() { return [worldStorage === null, kept === null].join(','); }"
                    + " function put(k, v) { worldStorage[k] = v; return [worldStorage.getItem(k), worldStorage.length, worldStorage.persistent, typeof worldStorage.keys].join(','); }"
                    + " function get(k) { return worldStorage === null ? 'null' : String(worldStorage.getItem(k)); }"
                    + " var held; function hold() { held = worldStorage; } function useHeld() { try { held.setItem('a', 1); return 'ok'; } catch (e) { return e.name; } }");
            assertEquals("true,true", h.call("outside"), "월드 밖이면 null");
            h.host.setWorldStorage(worldA, true);
            assertEquals("null:null:true:false", h.call("out"), "들어가면 key null 인 storage 이벤트");
            assertEquals("7,1,true,function", h.call("put", "coins", 7));
            assertEquals(7.0, worldA.get("coins"));
            new dev.magyul.betteruiux.core.script.WorldData(worldA).set("coins", 8);
            assertEquals("null:null:true:false coins:8:true:false", h.call("out"), "Java 가 바꾸면 스크립트가 받는다");
            h.host.setWorldStorage(worldB, true);
            assertEquals("null", h.call("get", "coins"), "다른 월드에는 없다");
            h.call("hold");
            h.host.setWorldStorage(null, true);
            assertEquals("InvalidStateError", h.call("useHeld"), "나간 뒤 잡아 둔 객체로는 쓸 수 없다");
            assertEquals("null", h.call("get", "coins"));
            assertEquals("null:null:true:false coins:8:true:false null:null:true:false null:null:true:true", h.call("out"), "나가면 worldStorage 가 null(storageArea 도 null)");
            h.host.setWorldStorage(worldA, false);
            assertEquals("8", h.call("get", "coins"), "돌아오면 그대로");
            assertEquals("null:null:true:false coins:8:true:false null:null:true:false null:null:true:true", h.call("out"), "announce=false 면 알리지 않는다");
        }
    }

    // ---- Worker ----

    @Test
    void workersExchangeMessagesAndAreLimited() throws Exception {
        try (Harness h = plain()) {
            h.load("var got = []; var w; function out() { return got.join(','); }"
                    + " function start() { w = new Worker('onmessage = function (e) { postMessage(e.data * 2); };', {type: 'string'});"
                    + "  w.onmessage = function (e) { got.push(e.data + ':' + (e instanceof MessageEvent) + ':' + (typeof document)); };"
                    + "  w.postMessage(21); }"
                    + " function probe() { var w2 = new Worker('postMessage(typeof document + \"/\" + typeof __bridge + \"/\" + typeof storage);', {type: 'string'});"
                    + "  w2.onmessage = function (e) { got.push(e.data); }; }"
                    + " function many() { var n = 0; try { for (var i = 0; i < 10; i++) { new Worker('1', {type: 'string'}); n++; } } catch (e) { return n + ':' + e.name; } }"
                    + " function stopAll() { w.terminate(); }");
            h.call("start");
            h.call("probe");
            for (int i = 0; i < 100 && !String.valueOf(h.call("out")).contains("undefined/undefined/undefined"); i++) {
                Thread.sleep(20);
                h.advance(16);
            }
            String out = String.valueOf(h.call("out"));
            assertTrue(out.contains("42:true:object"), out + " logs=" + h.logs + " warnings=" + h.doc.warnings());
            assertTrue(out.contains("undefined/undefined/undefined"), "워커 안에는 문서/다리/저장소가 없다: " + out);
            assertEquals("2:QuotaExceededError", h.call("many"), "문서마다 4개까지");
        }
    }

    @Test
    void workerLimitComesFromConfig() throws Exception {
        GraalScriptRuntime rt = new GraalScriptRuntime();
        rt.setMaxWorkers(1);
        try (Harness h = new Harness("<screen/>", rt).start()) {
            h.load("function many() { var n = 0; try { for (var i = 0; i < 10; i++) { new Worker('1', {type: 'string'}); n++; } } catch (e) { return n + ':' + e.name; } }");
            assertEquals("1:QuotaExceededError", h.call("many"));
            rt.setMaxWorkers(0);
            h.load("function none() { try { new Worker('1', {type: 'string'}); return 'made'; } catch (e) { return e.name; } }");
            assertEquals("QuotaExceededError", h.call("none"), "0 이면 Worker 금지");
        }
    }
}
