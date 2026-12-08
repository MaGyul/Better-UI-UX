package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.script.ScriptDom;
import dev.magyul.betteruiux.core.script.ScriptRuntime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 악의적이거나 서툰 스크립트가 호스트를 해치지 못하는지 확인한다(다리 탈출, 보호 속성, 명령 정책, 자원 소모).
 * 실제 GraalJS 와 실제 {@link ScriptDom} 규칙을 함께 쓴다.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class ScriptEscapeAttemptsTest {
    private Harness h;

    @AfterEach
    void close() { if (h != null) h.close(); }

    private Harness start(String script) throws Exception { return start(script, new GraalScriptRuntime()); }

    private Harness start(String script, GraalScriptRuntime runtime) throws Exception {
        h = new Harness("<screen><script>" + script.replace("&", "&amp;").replace("<", "&lt;") + "</script><label id=\"out\" text=\"-\"/>"
                + "<button id=\"b\" x=\"10\" y=\"10\" text=\"go\" onClick=\"script:attack\"/></screen>", runtime);
        h.start();
        return h;
    }

    // ---- 다리(브리지) 탈출 ----

    @Test
    void theBridgeIsHiddenAndExposesNoJavaReflection() throws Exception {
        start("function attack() {"
                + " var r = [typeof __bridge, typeof __host, typeof __entry, typeof __uiux, typeof Graal, typeof Java, typeof Packages, typeof load];"
                + " console.log(r.join('|')); }");
        h.click("#b");
        assertEquals("undefined|undefined|undefined|undefined|undefined|undefined|undefined|undefined", h.lastLog(), h.doc.warnings().toString());
    }

    @Test
    void hostExceptionsDoNotLeakJavaObjects() throws Exception {
        start("function attack() {"
                + " try { document.createElement('script'); } catch (e) {"
                + "   console.log((e instanceof DOMException) + ':' + e.name + ':' + typeof e.getClass + ':' + typeof e.getStackTrace); } }");
        h.click("#b");
        assertEquals("true:SecurityError:undefined:undefined", h.lastLog(), h.doc.warnings().toString());
    }

    @Test
    void nonDocumentNodesCannotBeForgedByGuessingUids() throws Exception {
        start("function attack() { var n = Object.create(Element.prototype);"
                + " try { Object.defineProperty(n, Object.getOwnPropertySymbols(document.body)[0] || 'x', {value: 999999}); n.remove(); console.log('removed'); }"
                + " catch (e) { console.log('blocked:' + e.name); } }");
        h.click("#b");
        assertTrue(h.lastLog() != null && h.lastLog().startsWith("blocked"), h.logs + " " + h.doc.warnings());
    }

    // ---- 보호 규칙 ----

    @Test
    void protectedAttributesAndEventAttributesCannotBeRewritten() throws Exception {
        start("function attack() { var b = document.getElementById('b'), out = [];"
                + " try { b.setAttribute('onClick', 'close'); } catch (e) { out.push(e.name); }"
                + " try { b.setAttribute('src', 'x.png'); } catch (e) { out.push(e.name); }"
                + " try { b.setAttribute('template', 'x'); } catch (e) { out.push(e.name); }"
                + " try { b.innerHTML = '<include src=\"evil.uiml\"/>'; } catch (e) { out.push(e.name); }"
                + " try { b.insertAdjacentHTML('afterend', '<button onClick=\"close\"/>'); } catch (e) { out.push(e.name); }"
                + " try { document.documentElement.remove(); } catch (e) { out.push(e.name); }"
                + " console.log(out.join(',')); }");
        h.click("#b");
        assertEquals("SecurityError,SecurityError,SecurityError,SecurityError,SecurityError,HierarchyRequestError", h.lastLog(), h.doc.warnings().toString());
        assertEquals("script:attack", h.doc.query("#b").attr("onClick"), "Java 액션으로 바꿀 수 없다");
    }

    /** 이미지 주소: 스타일·인라인 style 의 {@code src} 는 게임 텍스처와 스프라이트만. {@code <image src>} 속성은 F12c(D45)부터 로컬 팩에서 {@code file:}·팩 경로도 받고, 네트워크는 어디서도 안 된다. */
    @Test
    void imageSourcesAreLimitedToGameTexturesEverywhere() throws Exception {
        start("function attack() { var b = document.getElementById('b'), out = [];"
                + " var img = document.createElement('image'); b.append(img);"
                + " function t(f) { try { f(); out.push('ok'); } catch (e) { out.push(e.name); } }"
                + " t(() => img.setAttribute('src', 'minecraft:textures/misc/unknown_server.png'));"
                + " t(() => img.setAttribute('src', 'sprite:minecraft:widget/button'));"
                + " t(() => img.setAttribute('src', 'file:secret.png'));"                 // F12c(D45): <image src> 는 로컬 팩에서 file: 도 된다(서버 UI 는 아님)
                + " t(() => img.setAttribute('src', 'https://example.com/x.png'));"
                + " t(() => img.style.setProperty('src', 'file:secret.png'));"
                + " t(() => img.setAttribute('style', 'width: 4; src: uipack://packs/x/y.png'));"
                + " t(() => { b.innerHTML = '<image src=\"file:secret.png\"/>'; });"
                + " t(() => { b.innerHTML = '<image style=\"src: file:a.png\"/>'; });"
                + " t(() => img.style.setProperty('src', 'minecraft:textures/item/apple.png'));"
                + " console.log(out.join(',')); }");
        h.click("#b");
        assertEquals("ok,ok,ok,SecurityError,SecurityError,SecurityError,ok,SecurityError,ok", h.lastLog(), h.doc.warnings().toString());
    }

    @Test
    void commandsFollowThePolicy() throws Exception {
        start("function attack() { var out = [];"
                + " try { mc.command('op Steve'); } catch (e) { out.push(e.name); }"
                + " mc.command('say hi');"
                + " console.log(out.join(',')); }");
        h.click("#b");
        assertEquals("NotAllowedError", h.lastLog());
        assertEquals(List.of("say hi"), h.commands);
    }

    @Test
    void floodingTheDocumentIsCappedPerTask() throws Exception {
        start("function attack() { var out = document.getElementById('out');"
                + " try { for (var i = 0; i < 100000; i++) out.setAttribute('data-i', String(i)); } catch (e) { console.log(e.name); } }",
                new GraalScriptRuntime(50_000_000L, 20_000L));                // 시간 한도가 아니라 변경 수 한도에 걸리는지 본다
        h.click("#b");
        assertEquals("QuotaExceededError", h.lastLog());
        assertEquals(String.valueOf(ScriptDom.MAX_MUTATIONS - 1), h.doc.query("#out").attr("data-i"));
    }

    // ---- 실행 환경 ----

    @Test
    void dynamicImportAndFunctionConstructorsDoNotReachTheHost() throws Exception {
        start(String.join("\n",
                "function attack() {",
                "  var results = [];",
                "  try { import('fs'); results.push('import-ok'); } catch (e) { results.push('import-blocked'); }",
                "  try { results.push(String(this.constructor.constructor('return typeof process')())); } catch (e) { results.push('blocked'); }",
                "  try { results.push(typeof require('fs')); } catch (e) { results.push('require-blocked'); }",
                "  console.log(results.join('|'));",
                "}"));
        h.click("#b");
        assertTrue(h.logs.stream().anyMatch(r -> r.contains("|blocked|require-blocked")), h.logs + " " + h.doc.warnings());
    }

    @Test
    void blockingAtomicsWaitIsStoppedByTheTimeLimit() throws Exception {
        start("function attack() { try { var s = new SharedArrayBuffer(16); Atomics.wait(new Int32Array(s), 0, 0, 60000); } catch (e) { } }");
        long t0 = System.nanoTime();
        h.click("#b");
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 10_000, "60초를 기다리지 않고 한도에서 끊긴다(" + ms + "ms)");
    }

    @Test
    void deepRecursionAndRegexBombsDoNotHangTheHost() throws Exception {
        start(String.join("\n",
                "function rec(n) { return rec(n + 1) + 1; }",
                "function attack() { try { rec(0); } catch (e) { console.log('recursion stopped'); } }"));
        h.click("#b");
        assertTrue(h.logs.contains("recursion stopped"), "호출 깊이가 끝나면 예외로 끝난다: " + h.logs + h.doc.warnings());
        h.close();
        start("function attack() { /(a+)+$/.test('a'.repeat(40) + '!'); console.log('survived'); }");
        long t0 = System.nanoTime();
        h.click("#b");
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 10_000, "정규식 폭탄도 시간 한도에서 끊긴다");
    }

    @Test
    void aBrokenScriptDoesNotBreakTheDocumentOrOtherActions() throws Exception {
        start("function attack() { throw new Error('boom'); }");
        h.click("#b");
        h.click("#b");
        assertEquals("-", h.doc.query("#out").text());
        assertTrue(h.doc.warnings().stream().anyMatch(w -> w.contains("boom")));
        assertThrows(ScriptRuntime.ScriptException.class, () -> h.rt.load("bad", "function ("));
        assertFalse(h.doc.scriptBusy(), "실패한 작업 뒤에도 문서가 막혀 있지 않다");
    }
}
