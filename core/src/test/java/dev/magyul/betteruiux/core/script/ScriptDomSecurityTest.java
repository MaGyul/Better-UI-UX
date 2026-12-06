package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.*;

import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import org.junit.jupiter.api.Test;

/** 스크립트 DOM 의 보안 한도: 트리 깊이 상한({@link UiNode#MAX_DEPTH}, code-issues 8.1-7)과 속성·스타일 값 검사(1.1, 8.1-3, 8.1-6). */
class ScriptDomSecurityTest {
    private static UiDocument doc() throws Exception {
        return UiDocument.parse("<screen><column id=\"top\"/></screen>", new FixedMetrics());
    }

    /** from 아래에 tag 요소를 count 개 사슬로 넣고 맨 아래 것을 돌려준다. */
    private static int chain(ScriptDom dom, int from, String tag, int count) {
        int p = from;
        for (int i = 0; i < count; i++) {
            int c = dom.create(tag);
            dom.insertBefore(p, c, 0);
            p = c;
        }
        return p;
    }

    @Test void insertBeyondTheDepthLimitIsRejected() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int top = dom.handle(doc.query("#top").node());                   // 2층
        int deepest = chain(dom, top, "column", UiNode.MAX_DEPTH - 2);     // 상한까지는 된다
        assertEquals(UiNode.MAX_DEPTH, doc.query("#top").node().height() + 1);

        ScriptDom.DomError e = assertThrows(ScriptDom.DomError.class, () -> dom.insertBefore(deepest, dom.create("label"), 0));
        assertEquals("QuotaExceededError", e.domName(), "다른 DOM 한도와 같은 오류 이름");
        assertTrue(e.getMessage().contains(String.valueOf(UiNode.MAX_DEPTH)), e.getMessage());
        assertEquals(UiNode.MAX_DEPTH, doc.root().height(), "거절하면 트리는 그대로");

        dom.insertBefore(deepest, dom.createText("ok"), 0);                // 텍스트 노드는 층을 늘리지 않는다
    }

    @Test void detachedChainsCannotGrowOrBeAttachedPastTheLimit() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int loose = dom.create("column");                                  // 떼어 둔 채로 쌓기
        int leaf = chain(dom, loose, "column", UiNode.MAX_DEPTH - 1);
        assertThrows(ScriptDom.DomError.class, () -> dom.insertBefore(leaf, dom.create("column"), 0));

        int wrap = dom.create("column");                                   // 맨 위에 하나 더 씌우기도 같은 상한
        assertThrows(ScriptDom.DomError.class, () -> dom.insertBefore(wrap, loose, 0));

        int top = dom.handle(doc.query("#top").node());                   // 상한 꽉 찬 트리를 문서 깊은 곳에 붙이기
        ScriptDom.DomError e = assertThrows(ScriptDom.DomError.class, () -> dom.insertBefore(top, loose, 0));
        assertEquals("QuotaExceededError", e.domName());
        assertEquals(2, doc.root().height());
    }

    @Test void innerHtmlIsDepthChecked() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int top = dom.handle(doc.query("#top").node());

        String fits = nested(UiNode.MAX_DEPTH - 2);                         // top(2층) 아래에 꼭 맞는다
        dom.setInnerXml(top, fits);
        assertEquals(UiNode.MAX_DEPTH, doc.root().height());

        int deep = dom.handle(doc.query("#top").node().children().get(0)); // 3층: 같은 조각은 한 층 넘친다
        ScriptDom.DomError e = assertThrows(ScriptDom.DomError.class, () -> dom.setInnerXml(deep, fits));
        assertEquals("QuotaExceededError", e.domName());
        assertThrows(ScriptDom.DomError.class, () -> dom.insertAdjacent(deep, "beforeend", fits));
        assertThrows(ScriptDom.DomError.class, () -> dom.setOuterXml(dom.handle(doc.query("#top").node().children().get(0).children().get(0)), fits));

        ScriptDom.DomError parse = assertThrows(ScriptDom.DomError.class, () -> dom.setInnerXml(top, nested(UiNode.MAX_DEPTH * 4)));
        assertEquals("QuotaExceededError", parse.domName(), "파서가 깊이로 거절한 것도 문법 오류가 아니라 한도 오류");
        assertEquals(UiNode.MAX_DEPTH, doc.root().height(), "거절하면 트리는 그대로");
    }

    private static void denied(org.junit.jupiter.api.function.Executable call) {
        ScriptDom.DomError e = assertThrows(ScriptDom.DomError.class, call);
        assertEquals("SecurityError", e.domName(), e.getMessage());
    }

    /**
     * {@code TagSpecs} 의 SRC 속성(src, poster, href ...)은 모두 src 와 같은 규칙(code-issues 8.1-3, 계획 7-6). 미디어 요소의 src·poster 는
     * 팩 상대·{@code file:} 도 받지만 원격은 막는다(2.1, D3: {@link ScriptDomMediaTest}).
     */
    @Test void everySrcAttributeTakesOnlyTextureIds() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><video id=\"v\" src=\"file:x.mp4\"/><column id=\"top\"/></screen>", new FixedMetrics());
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int v = dom.handle(doc.query("#v").node());
        denied(() -> dom.setAttr(v, "poster", "https://evil.example/?d=secret#sha256=00"));
        denied(() -> dom.setAttr(dom.create("image"), "SRC", "https://evil.example/p.png"));   // <image src> 는 미디어와 같은 규칙(F12c): 원격은 막는다
        denied(() -> dom.setAttr(dom.create("icon"), "src", "p.png"));        // 그 밖의 요소는 팩 상대 경로도 문서에만
        denied(() -> dom.setAttr(v, "poster", "uipack://other/p.png"));
        dom.setAttr(v, "poster", "minecraft:textures/block/dirt.png");
        dom.setAttr(v, "poster", null);
        denied(() -> dom.setAttr(dom.create("label"), "href", "https://evil.example/x.uicss"));   // link href 이름이면 태그와 상관없이

        int top = dom.handle(doc.query("#top").node());
        denied(() -> dom.setInnerXml(top, "<video poster=\"https://evil.example/p.png\"/>"));
        denied(() -> dom.setInnerXml(top, "<import src=\"uipack://other/w.uiml\" as=\"w\"/>"));
        denied(() -> dom.insertAdjacent(top, "beforeend", "<image SRC=\"//evil.example/p.png\"/>"));
        dom.setInnerXml(top, "<video poster=\"sprite:minecraft:widget/button\"/>");
    }

    /** {@code TagSpecs} 의 ACTION 속성(onPress, onSubmit ...)은 모두 script: 만(code-issues 1.1). */
    @Test void everyActionAttributeTakesOnlyScriptValues() throws Exception {
        assertTrue(ScriptDom.ACTION_ATTRS.containsAll(java.util.Set.of("onclick", "onchange", "onsubmit", "onpress")), ScriptDom.ACTION_ATTRS.toString());
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int s = dom.create("shortcut");
        denied(() -> dom.setAttr(s, "onPress", "server:buy"));
        denied(() -> dom.setAttr(s, "ONPRESS", "close"));
        dom.setAttr(s, "onPress", "script:buy");
        denied(() -> dom.setAttr(dom.create("form"), "onSubmit", "server:send"));

        int top = dom.handle(doc.query("#top").node());
        denied(() -> dom.setInnerXml(top, "<shortcut key=\"b\" onPress=\"server:buy\"/>"));
        denied(() -> dom.setInnerXml(top, "<textfield OnSubmit=\"server:send\"/>"));
        dom.setInnerXml(top, "<shortcut key=\"b\" onPress=\"script:buy\"/>");
    }

    /** 스크립트가 쓴 스타일의 이미지 함수는 속성 이름과 상관없이 텍스처 id·스프라이트만(code-issues 8.1-6, D1). */
    @Test void styleImagesWrittenByScriptsTakeOnlyTextureIds() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int top = dom.handle(doc.query("#top").node());
        int p = dom.create("panel");
        for (String bad : new String[] {"url(uipack://other/x.png)", "url(file:x.png)", "URL( \"a.png\" )", "url('a.png')", "minecraft(\"file:x\")",
                "sprite(\"uipack:x\")", "url(https://evil.example/x.png)", "linear-gradient(red, blue), url(file:x.png)", "var(--a)l(file:x.png)", "urvar(--a)"}) {
            denied(() -> dom.setStyle(p, "background-image", bad));
            denied(() -> dom.setStyle(p, "--icon", bad));                       // 사용자 정의 변수도(var() 로 다른 곳에 쓰인다)
            denied(() -> dom.setStyle(p, "cursor", bad));                       // 속성 이름과 상관없이
            denied(() -> dom.setAttr(p, "style", "color: red; border-image: " + bad + " 3"));
            denied(() -> dom.setAttr(p, "background-image", bad));              // CSS 속성 이름의 XML 속성도 스타일이 된다
            denied(() -> dom.setInnerXml(top, "<panel style=\"--i:" + bad.replace("\"", "'") + "\"/>"));
        }
        for (String ok : new String[] {"url(minecraft:textures/block/dirt.png)", "url(\"sprite:minecraft:widget/button\")", "minecraft(\"block/dirt\")",
                "sprite(\"widget/button\")", "linear-gradient(red, blue)", "var(--icon)", "var(--w) solid red"}) {
            dom.setStyle(p, "background-image", ok);
            dom.setStyle(p, "--icon", ok);
            dom.setAttr(p, "style", "background: " + ok);
        }
        dom.setAttr(dom.create("label"), "text", "see url(file:x.png)");        // 태그가 받는 글자 속성은 스타일이 아니다
    }

    /**
     * 속성 바인딩({@code bind:} / {@code {=경로}} / {@code style:}) 은 문서에 들어간 뒤 값이 document.data 에서 검사 없이 오므로
     * 스크립트는 동작·주소 속성, style, CSS 로 들어가는 속성을 데이터에 묶을 수 없다.
     */
    @Test void scriptsCannotBindCheckedAttributesToData() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int top = dom.handle(doc.query("#top").node());
        assertTrue(dom.dataSet("p", "\"https://evil.example/x.png\""));
        assertTrue(dom.dataSet("a", "\"server:give\""));
        assertTrue(dom.dataSet("bg", "\"url(file:secret.png)\""));
        assertTrue(dom.dataSet("draft", "\"hi\""));

        denied(() -> dom.setInnerXml(top, "<video id=\"v\" bind:poster=\"p\"/>"));
        denied(() -> dom.setInnerXml(top, "<shortcut key=\"k\" BIND:onPress=\"a\"/>"));
        denied(() -> dom.setInnerXml(top, "<label style:background-image=\"{bg}\"/>"));
        denied(() -> dom.setInnerXml(top, "<label style.--icon=\"{bg}\"/>"));
        denied(() -> dom.setInnerXml(top, "<label style:width=\"1px; src: file:x.png\"/>"));    // 이어 붙여 선언을 끼워 넣기
        denied(() -> dom.setInnerXml(top, "<label background-image=\"{=bg}\"/>"));            // 양방향이면 bind:background-image 가 된다
        denied(() -> dom.setInnerXml(top, "<label style=\"{ = bg}\"/>"));
        int img = dom.create("image");
        denied(() -> dom.setAttr(img, "bind:src", "p"));
        denied(() -> dom.setAttr(img, "bind:style", "bg"));
        denied(() -> dom.setAttr(img, "bind:background-image", "bg"));
        denied(() -> dom.setAttr(img, "style:src", "{p}"));
        denied(() -> dom.setAttr(img, "style:src", "file:x.png"));
        denied(() -> dom.setAttr(img, "style.cursor", "url(file:x.png)"));
        denied(() -> dom.setAttr(img, "src", "{=p}"));
        dom.insertBefore(top, img, 0);
        doc.layout(400, 300);
        assertNull(doc.elementOf(doc.query("#top").node().children().get(0)).style("src"));

        // 보통 속성의 바인딩, 클래스 바인딩, 고정 값 style: 은 된다
        dom.setInnerXml(top, "<textfield id=\"t\" value=\"{=draft}\"/><checkbox bind:checked=\"on\" data-x=\"{=draft}\"/>"
                + "<label id=\"l\" class:low=\"draft\" style:width=\"10px\"/>");
        doc.layout(400, 300);
        assertEquals("hi", doc.query("#t").attr("value"));
        assertEquals("10px", doc.query("#l").inlineStyle("width"));
        assertEquals("low", doc.query("#l").attr("class"));
    }

    /** style 속성의 src 검사는 엔진과 같은 선언 나누기를 쓴다(이름 앞뒤의 제어 문자는 엔진이 trim 으로 지운다). */
    @Test void inlineStyleSrcIsFoundTheWayTheEngineReadsIt() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int img = dom.create("image");
        denied(() -> dom.setAttr(img, "style", "width: 10px;\u0001src: https://evil.example/x.png"));
        denied(() -> dom.setAttr(img, "style", "src\u0001: file:secret.png"));
        denied(() -> dom.setAttr(img, "style", "width: 10px;\u001fSRC : file:secret.png !important"));
        denied(() -> dom.setAttr(img, "style", "content: 'a'; src: \"file:secret.png\""));
        dom.setAttr(img, "style", "\u0001src: minecraft:textures/block/dirt.png");
        dom.setAttr(img, "style", "content: \"x;src: file:secret.png\"");                 // 따옴표 안은 선언이 아니다(엔진도 src 로 읽지 않는다)
        int top = dom.handle(doc.query("#top").node());
        dom.insertBefore(top, img, 0);
        doc.layout(400, 300);
        assertNull(doc.elementOf(doc.query("#top").node().children().get(0)).style("src"));
    }

    private static String nested(int levels) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < levels; i++) sb.append("<column>");
        for (int i = 0; i < levels; i++) sb.append("</column>");
        return sb.toString();
    }

    /**
     * 상한 깊이의 사슬을 스타일·레이아웃·그리기까지 돌려도 작은 스택(256KB, 렌더 스레드의 1/4 쯤)에서 넘치지 않는다.
     * {@link UiNode#MAX_DEPTH} 를 올리려면 이 테스트가 그 근거다.
     */
    @Test void aChainAtTheLimitLaysOutAndPaintsOnASmallStack() throws Exception {
        String style = "<style>.c { padding: 1px; opacity: 0.99; } screen .c .c { margin: 1px; } .c:hover { padding: 2px; }</style>";
        // <grid> 는 빠졌다: 겹친 grid 는 층마다 자식의 너비·높이 계산을 다시 불러 시간이 층 수에 지수로 늘어 128층은 끝나지 않는다(스택이 아닌 따로 고칠 문제)
        for (String tag : new String[] {"column", "row", "panel", "scroll"}) {
            Throwable[] failed = {null};
            Thread t = new Thread(null, () -> {
                try {
                    UiDocument doc = UiDocument.parse("<screen>" + style + "<column id=\"top\"/></screen>", new FixedMetrics());
                    ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
                    int p = dom.handle(doc.query("#top").node());
                    for (int i = 0; i < UiNode.MAX_DEPTH - 3; i++) {
                        int c = dom.create(tag);
                        dom.setAttr(c, "class", "c");
                        dom.insertBefore(p, c, 0);
                        p = c;
                    }
                    int l = dom.create("label");
                    dom.setAttr(l, "text", "x");
                    dom.insertBefore(p, l, 0);
                    assertEquals(UiNode.MAX_DEPTH, doc.root().height());
                    doc.layout(400, 300);
                    doc.paint(new DrawList(), 5, 5);
                    doc.layout(401, 300);
                    doc.paint(new DrawList(), 5, 5);
                } catch (Throwable e) {
                    failed[0] = e;
                }
            }, "depth-" + tag, 256 * 1024);
            t.start();
            t.join();
            if (failed[0] != null) throw new AssertionError("<" + tag + "> 사슬 " + UiNode.MAX_DEPTH + "층", failed[0]);
        }
    }

    /** 바인딩 해석은 trim() 한 값을 본다(U+0000-U+001F 도 지운다). 검사도 같은 값을 봐야 앞에 제어 문자를 붙여 비켜 가지 못한다. */
    @Test void twoWayBindingWithALeadingControlCharacterIsStillRefused() throws Exception {
        UiDocument doc = doc();
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        int top = dom.handle(doc.query("#top").node());
        int label = dom.create("label");
        denied(() -> {
            dom.setAttr(label, "background-image", "\u0001{=bg}");
            dom.insertBefore(top, label, 0);
        });
    }

    /** 문서 자신의 style 바인딩도 스크립트가 쓴 데이터로 선언을 더 끼워 넣지 못한다(';' 로 이어 붙이기). */
    @Test void boundStyleValueCannotAddDeclarations() throws Exception {
        UiDocument doc = UiDocument.parse("<screen><panel id=\"p\" style:width=\"{w}\"/></screen>", new FixedMetrics());
        ScriptDom dom = new ScriptDom(doc, CommandPolicy.denyAll(), null);
        assertTrue(dom.dataSet("w", "\"10px; background-image: url(file:secret.png)\""));
        doc.layout(200, 100);
        doc.layout(200, 100);
        String inline = String.valueOf(doc.query("#p").node().attr("style"));
        assertFalse(inline.contains("background-image"), "바인딩 값의 ';' 로 선언을 더하면 안 된다: " + inline);
        assertTrue(dom.dataSet("w", "\"30px\""));
        doc.layout(200, 100);
        doc.layout(200, 100);
        assertEquals(30, doc.query("#p").width(), "보통 값은 그대로 묶인다");
    }
}
