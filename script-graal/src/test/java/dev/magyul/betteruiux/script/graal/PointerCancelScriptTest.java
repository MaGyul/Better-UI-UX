package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** code-issues 8.11-1: 누른 채 화면을 떠나면(호스트 removed → cancelPress) 누른 요소에 pointercancel 이 가고 click 은 없다. */
class PointerCancelScriptTest {
    @Test
    void cancelPressSendsPointercancelAndNoClick() throws Exception {
        try (Harness h = new Harness("<screen><button id=\"b\" text=\"go\"/></screen>")) {
            h.start();
            h.load("var seen = [];"
                    + " var b = document.getElementById('b');"
                    + " ['pointerdown', 'pointercancel', 'pointerup', 'click'].forEach(function (t) { b.addEventListener(t, function () { seen.push(t); }); });"
                    + " function log() { return seen.join(','); }");
            var el = h.doc.query("#b");
            int x = el.x() + 2, y = el.y() + 2;
            h.doc.mousePressed(x, y, 0);
            h.doc.cancelPress();
            h.doc.mouseReleased(x, y, 0);
            h.advance(10);
            assertEquals("pointerdown,pointercancel,pointerup", h.call("log"), "뗌은 오지만 누른 것이 아니라 click 은 없다");
        }
    }
}
