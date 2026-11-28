package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 텍스트 노드(D7): childNodes, Text, 섞인 innerHTML, textContent, MutationObserver characterData, 레이아웃 반영. */
class TextNodeTest {
    private Harness h;

    @BeforeEach
    void open() throws Exception {
        h = new Harness("<screen id=\"root\">"
                + "<label id=\"body\">Hello</label>"
                + "<label id=\"attr\" text=\"Attr\"/>"
                + "<column id=\"mix\">one<label id=\"m1\" text=\"x\"/>two<label id=\"m2\"/>three</column>"
                + "</screen>").start();
    }

    @AfterEach
    void close() { h.close(); }

    @Test
    void parsedTextBecomesTextNodes() throws Exception {
        h.load("function t() { var m = document.getElementById('mix'); var out = [];"
                + " for (var n of m.childNodes) out.push(n.nodeType + ':' + (n.nodeType === 3 ? n.data : n.id));"
                + " return out.join(',') + '|' + m.children.length + '|' + m.childNodes.length + '|' + (m.firstChild instanceof Text)"
                + "  + '|' + (m.firstChild.nextSibling === document.getElementById('m1')) + '|' + (document.getElementById('m1').nextSibling.data)"
                + "  + '|' + (document.getElementById('m1').nextElementSibling.id) + '|' + (m.firstChild.nextElementSibling.id)"
                + "  + '|' + (m.firstChild.parentNode === m) + '|' + m.firstChild.nodeName; }");
        assertEquals("3:one,1:m1,3:two,1:m2,3:three|2|5|true|true|two|m2|m1|true|#text", h.call("t"));
    }

    @Test
    void textContentReadsAndReplaces() throws Exception {
        assertEquals("Hello|Attr|onextwothree", h.eval("['body','attr','mix'].map(function (i) { return document.getElementById(i).textContent; }).join('|')"));
        h.load("function t() { var a = document.getElementById('attr'); a.textContent = 'New';"
                + " var m = document.getElementById('mix'); m.textContent = 'flat';"
                + " return a.getAttribute('text') + '|' + a.childNodes.length + '|' + a.firstChild.data + '|' + m.children.length + '|' + m.childNodes.length; }");
        assertEquals("null|1|New|0|1", h.call("t"));
        assertEquals("New", h.doc.query("#attr").text(), "위젯이 보여 주는 글자도 바뀐다");
        assertEquals("flat", h.doc.query("#mix").node().text());
    }

    @Test
    void textNodesCanBeCreatedMovedAndEdited() throws Exception {
        h.load("function t() { var b = document.getElementById('body'); var t = b.firstChild;"
                + " t.appendData(' world'); t.insertData(0, '>'); t.replaceData(1, 5, 'Hi'); t.deleteData(t.length - 1, 1);"
                + " var s = t.data; var tail = t.splitText(2);"
                + " var nn = document.createTextNode('!'); b.appendChild(nn); b.append('?', document.createElement('label'));"
                + " var whole = t.wholeText; var cnt = b.childNodes.length;"
                + " b.normalize();"
                + " return s + '|' + tail.data + '|' + whole + '|' + cnt + '|' + b.childNodes.length + '|' + b.firstChild.data + '|' + (new Text('z')).data; }");
        assertEquals(">Hi worl|i worl|>Hi worl!?|5|2|>Hi worl!?|z", h.call("t"));
        assertEquals(">Hi worl!?", h.doc.query("#body").node().text().trim());
    }

    @Test
    void innerHtmlKeepsMixedText() throws Exception {
        assertEquals("one<label id=\"m1\" text=\"x\"/>two<label id=\"m2\"/>three", h.eval("document.getElementById('mix').innerHTML"));
        h.load("function t() { var m = document.getElementById('mix'); m.innerHTML = 'a &amp; b<label id=\"q\"/>c';"
                + " var kinds = Array.from(m.childNodes).map(function (n) { return n.nodeType; }).join('');"
                + " m.insertAdjacentHTML('afterbegin', 'start '); m.insertAdjacentHTML('beforeend', ' end');"
                + " return kinds + '|' + m.firstChild.data + '|' + m.innerHTML; }");
        assertEquals("313|start |start a &amp; b<label id=\"q\"/>c end", h.call("t"));
    }

    @Test
    void cloneAndCompare() throws Exception {
        h.load("function t() { var m = document.getElementById('mix'); var deep = m.cloneNode(true), shallow = m.cloneNode(false);"
                + " var tc = m.firstChild.cloneNode();"
                + " return deep.childNodes.length + '|' + shallow.childNodes.length + '|' + tc.data + '|' + tc.isEqualNode(m.firstChild)"
                + "  + '|' + (tc === m.firstChild) + '|' + (m.firstChild.compareDocumentPosition(m.lastChild) & Node.DOCUMENT_POSITION_FOLLOWING); }");
        assertEquals("5|0|one|true|false|4", h.call("t"));
    }

    @Test
    void observerSeesCharacterData() throws Exception {
        h.load("var recs = []; function t() { var b = document.getElementById('body');"
                + " new MutationObserver(function (rs) { rs.forEach(function (r) { recs.push(r.type + ':' + r.oldValue + ':' + r.target.data); }); })"
                + "  .observe(b, {subtree: true, characterDataOldValue: true});"
                + " b.firstChild.data = 'Bye'; }"
                + " function out() { return recs.join(','); }");
        h.call("t");
        assertEquals("characterData:Hello:Bye", h.call("out"));
    }

    @Test
    void textChangeRelayoutsTheWidget() throws Exception {
        h.load("function w() { return document.getElementById('body').offsetWidth; }"
                + " function grow() { document.getElementById('body').firstChild.data = 'Hello there, much longer text'; }");
        double before = ((Number) h.call("w")).doubleValue();
        h.call("grow");
        double after = ((Number) h.call("w")).doubleValue();
        assertTrue(after > before, before + " → " + after);
    }

    @Test
    void textNodesRejectElementOperations() throws Exception {
        h.load("function t() { var t = document.getElementById('body').firstChild, out = [];"
                + " try { t.appendChild(document.createElement('label')); } catch (e) { out.push(e.name); }"
                + " out.push(typeof t.setAttribute, typeof t.querySelector, t.childNodes.length, t.hasChildNodes());"
                + " try { t.splitText(99); } catch (e) { out.push(e.name); }"
                + " return out.join(','); }");
        assertEquals("HierarchyRequestError,undefined,undefined,0,false,IndexSizeError", h.call("t"));
    }

    @Test
    void uimlAliasesMatchHtmlNames() throws Exception {
        h.load("function t() { var m = document.getElementById('mix'); var same = m.innerUIML === m.innerHTML && m.outerUIML === m.outerHTML;"
                + " m.innerUIML = \"x<label id='u'/>\"; m.insertAdjacentUIML('beforeend', 'y');"
                + " var err; try { m.innerUIML = '<br>'; } catch (e) { err = e.name; }"
                + " return same + '|' + m.innerHTML + '|' + err; }");
        assertEquals("true|x<label id=\"u\"/>y|SyntaxError", h.call("t"));
    }
}
