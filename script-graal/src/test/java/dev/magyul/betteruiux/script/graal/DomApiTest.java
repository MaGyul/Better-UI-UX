package dev.magyul.betteruiux.script.graal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 브라우저식 DOM API(document / Element)가 진짜 문서를 동기로 읽고 쓰는지 확인한다. */
class DomApiTest {
    private Harness h;

    @BeforeEach
    void open() throws Exception {
        h = new Harness("<screen id=\"root\"><panel id=\"list\" class=\"box big\">"
                + "<label id=\"a\" class=\"item\" text=\"A\" data-user-id=\"7\"/>"
                + "<label id=\"b\" class=\"item\" text=\"B\"/>"
                + "</panel><textfield id=\"name\" value=\"Steve\" x=\"10\" y=\"60\" width=\"80\"/>"
                + "<checkbox id=\"cb\" checked=\"true\"/>"
                + "<button id=\"go\" x=\"10\" y=\"100\" width=\"50\" height=\"20\" text=\"Go\"/></screen>").start();
    }

    @AfterEach
    void close() { h.close(); }

    @Test
    void writesAreVisibleToReadsImmediately() throws Exception {
        h.load("function t() { var a = document.getElementById('a'); a.textContent = 'hello'; a.setAttribute('title', 't1');"
                + " return a.textContent + '|' + a.getAttribute('title') + '|' + a.hasAttribute('nope') + '|' + a.getAttribute('nope'); }");
        assertEquals("hello|t1|false|null", h.call("t"));
        assertEquals("hello", h.doc.query("#a").text());
    }

    @Test
    void sameNodeIsSameObject() throws Exception {
        assertEquals("true", h.eval("document.getElementById('a') === document.querySelector('#list > .item')"));
        assertEquals("true", h.eval("document.getElementById('a').parentElement === document.getElementById('list')"));
        assertEquals("true", h.eval("document.documentElement.parentNode === document"));
    }

    @Test
    void queriesMatchJavaSelectors() throws Exception {
        assertEquals("2", h.eval("document.querySelectorAll('.item').length"));
        assertEquals("a,b", h.eval("Array.from(document.querySelectorAll('#list .item')).map(function (e) { return e.id; }).join(',')"));
        assertEquals("b", h.eval("document.querySelector('.item:last-child').id"));
        assertEquals("true", h.eval("document.getElementById('a').matches('.item:first-child')"));
        assertEquals("list", h.eval("document.getElementById('b').closest('.box').id"));
        assertEquals("true", h.eval("document.querySelector('.missing') === null"));
        assertEquals("SyntaxError", h.eval("(function () { try { document.querySelector('[[['); } catch (e) { return e.name; } })()"));
    }

    @Test
    void treeNavigation() throws Exception {
        assertEquals("b|a||2|a|b", h.eval("(function () { var a = document.getElementById('a'), b = a.nextElementSibling;"
                + " return [b.id, b.previousElementSibling.id, b.nextElementSibling, a.parentElement.childElementCount,"
                + " a.parentElement.firstElementChild.id, a.parentElement.lastElementChild.id].join('|'); })()"));
        assertEquals("true|false", h.eval("document.getElementById('list').contains(document.getElementById('a')) + '|'"
                + " + document.getElementById('a').contains(document.getElementById('list'))"));
    }

    @Test
    void createAppendInsertMoveRemoveAndClone() throws Exception {
        h.load("function t() {"
                + " var list = document.getElementById('list');"
                + " var c = document.createElement('label'); c.id = 'c'; c.textContent = 'C';"
                + " var before = c.isConnected;"
                + " list.appendChild(c);"
                + " var z = document.createElement('label'); z.id = 'z'; list.insertBefore(z, document.getElementById('a'));"
                + " list.prepend(document.getElementById('b'));"
                + " var copy = document.getElementById('a').cloneNode(true); copy.id = 'a2'; list.append(copy);"
                + " document.getElementById('z').remove();"
                + " var order = Array.from(list.children).map(function (e) { return e.id; }).join(',');"
                + " return before + '|' + c.isConnected + '|' + order + '|' + copy.textContent; }");
        assertEquals("false|true|b,a,c,a2|A", h.call("t"));
        assertEquals(4, h.doc.query("#list").children().size());
    }

    @Test
    void innerAndOuterHtml() throws Exception {
        h.load("function t() { var list = document.getElementById('list');"
                + " list.innerHTML = '<label id=\"x\" text=\"X\"/><button id=\"y\" text=\"Y\"/>';"
                + " var html = list.innerHTML;"
                + " document.getElementById('x').insertAdjacentHTML('afterend', '<label id=\"w\"/>');"
                + " document.getElementById('y').outerHTML = '<label id=\"y2\"/>';"
                + " return html + '|' + Array.from(list.children).map(function (e) { return e.id; }).join(','); }");
        assertEquals("<label id=\"x\" text=\"X\"/><button id=\"y\" text=\"Y\"/>|x,w,y2", h.call("t"));
    }

    @Test
    void classListDatasetAndStyle() throws Exception {
        h.load("function t() { var l = document.getElementById('list'), a = document.getElementById('a');"
                + " l.classList.add('x', 'y'); l.classList.remove('big'); var t = l.classList.toggle('x'); l.classList.replace('box', 'card');"
                + " a.dataset.score = '10';"
                + " a.style.backgroundColor = '#FF0000FF'; a.style.setProperty('width', '40');"
                + " var bg = a.style.backgroundColor; a.style.removeProperty('width');"
                + " return l.className + '|' + t + '|' + l.classList.contains('y') + '|' + a.dataset.userId + '|' + a.getAttribute('data-score')"
                + "  + '|' + bg + '|' + a.style.width + '|' + a.style.cssText; }");
        assertEquals("card y|false|true|7|10|#FF0000FF||background-color: #FF0000FF;", h.call("t"));
    }

    @Test
    void cssVariablesAndComputedStyle() throws Exception {
        h.load("function t() { document.documentElement.style.setProperty('--accent', '#00FF00FF');"
                + " return getComputedStyle(document.documentElement).getPropertyValue('--accent'); }");
        assertEquals("#00FF00FF", h.call("t"), "강제 레이아웃 뒤의 계산된 값");
        assertEquals("#00FF00FF", h.doc.variable("accent"));
    }

    @Test
    void layoutReadsForceLayout() throws Exception {
        h.load("function t() { var go = document.getElementById('go'); var r = go.getBoundingClientRect();"
                + " go.style.width = '80'; var w = go.offsetWidth;"
                + " return [r.x, r.y, r.width, r.height, w, innerWidth, innerHeight].join(','); }");
        assertEquals("10,100,50,20,80,400,300", h.call("t"));
    }

    @Test
    void formPropertiesMapToWidgetAttributes() throws Exception {
        h.load("function t() { var n = document.getElementById('name'), cb = document.getElementById('cb'), go = document.getElementById('go');"
                + " var before = n.value + ',' + cb.checked; n.value = 'Alex'; cb.checked = false; go.disabled = true;"
                + " return before + '|' + n.value + ',' + cb.checked + ',' + go.disabled + ',' + go.getAttribute('enabled'); }");
        assertEquals("Steve,true|Alex,false,true,false", h.call("t"));
        assertEquals("Alex", h.doc.query("#name").attr("value"));
    }

    /** {@code el.checked} 는 위젯·선택자와 같은 HTML 식(결정 D9): 빈 값·이름은 참, 대소문자·공백이 달라도 "false" 는 거짓. */
    @Test
    void checkedPropertyUsesTheSharedHtmlRule() throws Exception {
        h.load("function t() { var cb = document.getElementById('cb'), out = [];"
                + " ['', 'checked', ' False ', 'FALSE', 'false'].forEach(function (v) { cb.setAttribute('checked', v); out.push(cb.checked); });"
                + " return out.join(','); }");
        assertEquals("true,true,false,false,false", h.call("t"));
    }

    /** 한쪽 바인딩 {@code checked="{opt.on}"} 은 위젯처럼 값을 푼 뒤 읽는다: opt.on=false 면 거짓, 값이 없으면 거짓(D11). 전에는 날것의 글자라 참이었다. */
    @Test
    void checkedPropertyReadsTheBoundValue() throws Exception {
        h.load("function t(v) { var cb = document.getElementById('cb'); cb.setAttribute('checked', v); return String(cb.checked); }");
        assertEquals("false", h.call("t", "{opt.on}"), "값이 없는 바인딩");
        h.doc.set("opt", java.util.Map.of("on", false));
        h.doc.paint(new dev.magyul.betteruiux.api.DrawList(), -1, -1);
        assertEquals("false", h.call("t", "{opt.on}"));
        h.doc.set("opt", java.util.Map.of("on", true));
        h.doc.paint(new dev.magyul.betteruiux.api.DrawList(), -1, -1);
        assertEquals("true", h.call("t", "{opt.on}"));
    }

    @Test
    void liveCollectionsFollowTheDocument() throws Exception {
        h.load("var items; function t() { items = document.getElementsByClassName('item'); var n = items.length;"
                + " var x = document.createElement('label'); x.className = 'item'; document.getElementById('list').append(x);"
                + " return n + ',' + items.length + ',' + (items[2] === x); }");
        assertEquals("2,3,true", h.call("t"));
    }

    @Test
    void fragmentsMoveTheirChildren() throws Exception {
        h.load("function t() { var f = document.createDocumentFragment();"
                + " for (var i = 0; i < 3; i++) { var l = document.createElement('label'); l.id = 'f' + i; f.append(l); }"
                + " document.getElementById('list').append(f);"
                + " return f.childElementCount + '|' + document.querySelectorAll('#list > label').length; }");
        assertEquals("0|5", h.call("t"));
    }

    @Test
    void errorsAreDomExceptions() throws Exception {
        h.load("function t() { var out = [];"
                + " try { document.createElement('1bad'); } catch (e) { out.push(e.name); }"
                + " try { document.getElementById('list').removeChild(document.getElementById('name')); } catch (e) { out.push(e.name); }"
                + " try { document.getElementById('a').appendChild(document.getElementById('list')); } catch (e) { out.push(e.name); }"
                + " try { document.createTextNode('t').appendChild(document.createElement('label')); } catch (e) { out.push(e.name); }"
                + " try { document.getElementById('a').classList.add(''); } catch (e) { out.push(e.name); }"
                + " return out.join(','); }");
        assertEquals("InvalidCharacterError,NotFoundError,HierarchyRequestError,HierarchyRequestError,SyntaxError", h.call("t"));
    }

    @Test
    void focusAndActiveElement() throws Exception {
        h.load("function t() { var before = document.activeElement === document.documentElement;"
                + " document.getElementById('name').focus(); var now = document.activeElement.id;"
                + " document.getElementById('name').blur(); return before + ',' + now + ',' + (document.activeElement === document.body); }");
        assertEquals("true,name,true", h.call("t"));
    }

    @Test
    void clickRunsTheButtonActionUnlessCanceled() throws Exception {
        h.doc.query("#go").setAttr("onClick", "script:act");
        h.load("var n = 0; function act() { n++; }"
                + " function t() { var go = document.getElementById('go'); go.click();"
                + "  go.addEventListener('click', function (e) { e.cancel(); }); go.click(); return n; }"
                + " function count() { return n; }");
        h.call("t");
        assertEquals(1.0, h.call("count"), "두 번째 click 은 취소됐다: " + h.doc.warnings());
    }

    @Test
    void mutationObserverSeesScriptAndWidgetChanges() throws Exception {
        h.load("var seen = []; var mo = new MutationObserver(function (recs) { recs.forEach(function (r) {"
                + "  seen.push(r.type + ':' + r.target.id + ':' + (r.attributeName || '') + ':' + (r.oldValue || '') + ':' + r.addedNodes.length + '/' + r.removedNodes.length); }); });"
                + " function t() { mo.observe(document.getElementById('list'), {attributes: true, attributeOldValue: true, childList: true, subtree: true});"
                + "  document.getElementById('a').setAttribute('title', 'x');"
                + "  document.getElementById('list').append(document.createElement('label')); }"
                + " function out() { return seen.join(' '); }");
        h.call("t");
        assertEquals("attributes:a:title::0/0 childList:list:::1/0", h.call("out"));
        h.doc.query("#b").setAttr("text", "changed by java");
        assertEquals("attributes:a:title::0/0 childList:list:::1/0 attributes:b:text:B:0/0", h.call("out"), "Java 쪽 변경도 전달된다");
    }
}
