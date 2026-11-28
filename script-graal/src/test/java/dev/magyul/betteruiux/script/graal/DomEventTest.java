package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DOM 이벤트(캡처/버블, 리스너 옵션)와 await event.cancel() 의 기본 동작 보류를 확인한다. */
class DomEventTest {
    private Harness h;

    @BeforeEach
    void open() throws Exception {
        h = new Harness("<screen id=\"root\"><panel id=\"outer\" x=\"0\" y=\"0\" width=\"200\" height=\"200\">"
                + "<button id=\"go\" x=\"10\" y=\"10\" width=\"50\" height=\"20\" text=\"Go\" onClick=\"script:act\"/>"
                + "<checkbox id=\"cb\" x=\"10\" y=\"50\"/>"
                + "<textfield id=\"tf\" x=\"10\" y=\"80\" width=\"100\"/>"
                + "</panel></screen>").start();
        h.load("var acts = 0; function act() { acts++; } function acts_() { return acts; }");
    }

    @AfterEach
    void close() { h.close(); }

    private String log() throws Exception { return String.valueOf(h.call("out")); }

    @Test
    void captureTargetBubbleOrderAndStopPropagation() throws Exception {
        h.load("var seen = []; function out() { return seen.join(' '); }"
                + " document.addEventListener('click', function (e) { seen.push('doc-capture'); }, true);"
                + " document.getElementById('outer').addEventListener('click', function (e) { seen.push('outer-capture:' + e.eventPhase); }, {capture: true});"
                + " document.getElementById('go').addEventListener('click', function (e) { seen.push('go:' + e.eventPhase + ':' + e.isTrusted + ':' + e.clientX); });"
                + " document.getElementById('outer').addEventListener('click', function (e) { seen.push('outer:' + e.eventPhase + ':' + (e.target.id)); e.stopPropagation(); });"
                + " document.addEventListener('click', function () { seen.push('doc-bubble'); });");
        h.click("#go");
        assertEquals("doc-capture outer-capture:1 go:2:true:12 outer:3:go", log());
        assertEquals(1.0, h.call("acts_"), "리스너가 취소하지 않았으니 onClick 액션이 실행된다");
    }

    @Test
    void onceSignalAndHandlerProperties() throws Exception {
        h.load("var seen = []; function out() { return seen.join(' '); }"
                + " var go = document.getElementById('go'); var ac = new AbortController();"
                + " go.addEventListener('click', function () { seen.push('once'); }, {once: true});"
                + " go.addEventListener('click', function () { seen.push('signal'); }, {signal: ac.signal});"
                + " go.onclick = function (e) { seen.push('prop:' + e.type); };"
                + " function abort() { ac.abort(); go.onclick = null; }");
        h.click("#go");
        h.call("abort");
        h.click("#go");
        assertEquals("once signal prop:click", log());
    }

    @Test
    void cancelBlocksTheOnClickActionAndCheckboxToggle() throws Exception {
        h.load("var r = []; function out() { return r.join(','); }"
                + " document.getElementById('go').addEventListener('click', function (e) { e.cancel().then(function (ok) { r.push('go:' + ok); }); });"
                + " document.getElementById('cb').addEventListener('click', async function (e) { r.push('cb:' + await e.cancel()); });");
        h.click("#go");
        h.click("#cb");
        assertEquals(0.0, h.call("acts_"), "취소된 click 은 onClick 을 실행하지 않는다");
        assertEquals("false", h.doc.query("#cb").attr("checked") == null ? "false" : h.doc.query("#cb").attr("checked"), "체크박스도 바뀌지 않는다");
        assertEquals("go:true,cb:true", log());
        assertFalse(h.doc.hasPendingDefaults());
    }

    @Test
    void asyncListenersHoldTheDefaultUntilTheySettle() throws Exception {
        h.load("var allow = null; function out() { return String(acts); }"
                + " document.getElementById('go').addEventListener('click', async function (e) {"
                + "   await new Promise(function (res) { setTimeout(res, 100); });"
                + "   if (!allow) await e.cancel(); });"
                + " function setAllow(v) { allow = v; }");
        h.call("setAllow", false);
        h.click("#go");
        assertTrue(h.doc.hasPendingDefaults(), "리스너가 끝날 때까지 보류된다");
        h.advance(100);
        h.doc.pumpDefaults();
        assertEquals("0", log(), "타이머 뒤에 취소했다");
        assertFalse(h.doc.hasPendingDefaults());

        h.call("setAllow", true);
        h.click("#go");
        h.advance(100);
        h.doc.pumpDefaults();
        assertEquals("1", log(), "취소하지 않으면 settle 뒤에 실행된다");
    }

    @Test
    void theDefaultRunsAfterTheDeadlineAndLateCancelReturnsFalse() throws Exception {
        h.doc.setDefaultHoldMillis(250);
        h.load("var late = null; function out() { return acts + ',' + late; }"
                + " document.getElementById('go').addEventListener('click', function (e) {"
                + "   setTimeout(function () { e.cancel().then(function (ok) { late = ok; }); }, 1000); return new Promise(function () {}); });");
        h.click("#go");
        assertTrue(h.doc.hasPendingDefaults());
        h.now += 300;
        h.doc.pumpDefaults();
        assertEquals(1.0, h.call("acts_"), "기한이 지나면 기본 동작을 실행한다");
        h.advance(1000);
        assertEquals("1,false", log(), "이미 실행된 뒤의 cancel() 은 false");
    }

    @Test
    void passiveListenersCannotCancelAndDoNotHold() throws Exception {
        h.load("var r = null; function out() { return acts + ',' + r; }"
                + " document.getElementById('go').addEventListener('click', function (e) { e.cancel().then(function (ok) { r = ok; }); }, {passive: true});");
        h.click("#go");
        assertFalse(h.doc.hasPendingDefaults(), "passive 리스너만 있으면 보류하지 않는다");
        assertEquals("1,false", log());
    }

    @Test
    void heldDefaultsKeepInputOrder() throws Exception {
        h.load("var keys = []; function out() { return keys.join(''); }"
                + " document.getElementById('tf').addEventListener('beforeinput', async function (e) {"
                + "   keys.push(e.data); await new Promise(function (res) { setTimeout(res, 50); }); if (e.data === 'b') await e.cancel(); });");
        h.doc.focus(h.doc.query("#tf"));
        h.doc.charTyped('a');
        h.doc.charTyped('b');
        h.doc.charTyped('c');
        assertEquals("", h.doc.query("#tf").attr("value") == null ? "" : h.doc.query("#tf").attr("value"), "아직 아무 글자도 들어가지 않았다");
        h.advance(60);
        h.doc.pumpDefaults();
        assertEquals("abc", log());
        assertEquals("ac", h.doc.query("#tf").attr("value"), "b 만 취소되고 순서는 지켜진다");
    }

    @Test
    void keyboardWheelPointerAndFocusEvents() throws Exception {
        h.load("var seen = []; function out() { return seen.join(' '); }"
                + " document.addEventListener('keydown', function (e) { seen.push('kd:' + e.key + ':' + e.code + ':' + e.ctrlKey + ':' + (e instanceof KeyboardEvent)); });"
                + " document.addEventListener('keyup', function (e) { seen.push('ku:' + e.key); });"
                + " document.getElementById('outer').addEventListener('wheel', function (e) { seen.push('wheel:' + e.deltaY + ':' + (e instanceof WheelEvent)); });"
                + " document.getElementById('go').addEventListener('pointerdown', function (e) { seen.push('pd:' + e.button + ':' + e.pointerType); });"
                + " document.getElementById('go').addEventListener('mousedown', function (e) { seen.push('md'); });"
                + " document.getElementById('tf').addEventListener('focus', function (e) { seen.push('focus:' + e.bubbles); });"
                + " document.addEventListener('focusin', function (e) { seen.push('focusin:' + e.target.id); });");
        h.doc.keyPressed(UiKey.ENTER, true, false);
        h.doc.keyReleased(UiKey.ENTER, false, false, null);
        h.doc.mouseScrolled(20, 20, 1);
        var go = h.doc.query("#go");
        h.doc.mousePressed(go.x() + 1, go.y() + 1, 0);
        h.doc.mouseReleased(go.x() + 1, go.y() + 1, 0);
        h.doc.focus(h.doc.query("#tf"));
        assertEquals("kd:Enter:Enter:true:true ku:Enter wheel:-100:true pd:0:mouse md focus:false focusin:tf", log());
    }

    @Test
    void inputAndChangeFireOnWidgetChanges() throws Exception {
        h.load("var seen = []; function out() { return seen.join(' '); }"
                + " document.getElementById('cb').addEventListener('change', function (e) { seen.push('change:' + this.checked); });"
                + " document.getElementById('cb').addEventListener('input', function (e) { seen.push('input'); });");
        h.click("#cb");
        assertEquals("input change:true", log());
    }

    @Test
    void syntheticEventsAndCustomEvents() throws Exception {
        h.load("function out() { var go = document.getElementById('go'), got = [];"
                + " go.addEventListener('hello', function (e) { got.push(e.detail.n + ':' + e.isTrusted); e.cancel(); });"
                + " document.addEventListener('hello', function () { got.push('bubbled'); });"
                + " var ok = go.dispatchEvent(new CustomEvent('hello', {bubbles: true, cancelable: true, detail: {n: 3}}));"
                + " return got.join(',') + '|' + ok; }");
        assertEquals("3:false,bubbled|false", log());
    }

    @Test
    void listenerErrorsAreReportedButOthersStillRun() throws Exception {
        h.load("var seen = []; function out() { return seen.join(' '); }"
                + " document.getElementById('go').addEventListener('click', function () { throw new Error('bad listener'); });"
                + " document.getElementById('go').addEventListener('click', function () { seen.push('second'); });");
        h.click("#go");
        assertEquals("second", log());
        assertTrue(h.doc.warnings().stream().anyMatch(w -> w.contains("bad listener")), h.doc.warnings().toString());
        assertEquals(1.0, h.call("acts_"));
    }

    @Test
    void windowLoadAndStorageEventsReachWindowListeners() throws Exception {
        try (Harness w = new Harness("<screen><script>var seen = []; window.addEventListener('load', function () { seen.push('load'); });"
                + " document.addEventListener('DOMContentLoaded', function () { seen.push('ready'); });"
                + " function out() { return seen.join(' '); }</script></screen>").start()) {
            assertEquals("ready load", w.call("out"));
        }
    }
}
