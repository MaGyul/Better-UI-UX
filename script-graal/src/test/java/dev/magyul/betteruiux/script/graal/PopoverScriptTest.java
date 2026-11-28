package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 스크립트의 showPopover/hidePopover/togglePopover, toggle 이벤트, document.toast. */
class PopoverScriptTest {
    @Test
    void scriptsOpenPopoversAndShowToasts() throws Exception {
        try (Harness h = new Harness("<screen><button id=\"b\" text=\"x\"/><popover id=\"p\" for=\"#b\"><label text=\"in\"/></popover></screen>")) {
            h.start();
            h.load("var states = []; document.getElementById('p').addEventListener('toggle', function (e) { states.push(e.newState); });"
                    + " function show() { document.getElementById('p').showPopover(); }"
                    + " function toggle() { document.getElementById('p').togglePopover(); }"
                    + " function bad() { try { document.getElementById('b').showPopover(); return 'no'; } catch (e) { return e.name; } }"
                    + " function note() { document.toast('Saved', {type: 'success', duration: 1500}); }"
                    + " function result() { return states.join(','); }");
            h.call("show");
            assertEquals("true", h.doc.query("#p").attr("open"));
            h.call("toggle");
            assertEquals("false", h.doc.query("#p").attr("open"));
            assertEquals("open,closed", h.call("result"));
            assertEquals("NotSupportedError", h.call("bad"));
            h.call("note");
            assertEquals(List.of("Saved"), h.doc.toasts());
        }
    }
}
