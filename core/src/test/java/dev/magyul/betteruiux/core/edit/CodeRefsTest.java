package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 문서가 불러오는 파일 목록과 script: 함수 위치 찾기. */
class CodeRefsTest {
    /** F10f: 문서 CSS 의 shader("경로") 도 코드 에디터로 열 파일이다. */
    @Test
    void listsShaderFiles() {
        String xml = "<screen><style>#a { background-image: shader(\"fx/plasma.fsh\", 2); }</style>"
                + "<panel style=\"image-shader: shader('fx/wave.glsl')\"/><panel style=\"x: shader(&quot;fx/q.fsh&quot;)\"/></screen>";
        assertEquals(List.of("fx/plasma.fsh", "fx/wave.glsl", "fx/q.fsh"), CodeRefs.files(xml));
    }

    @Test
    void listsLinkedFilesOnceInOrder() {
        String xml = """
                <screen>
                  <link rel="stylesheet" href="theme.uicss"/>
                  <script src="assets/js/shop.uijs"/>
                  <include src="parts/header.uiml"/>
                  <import src="parts/card.uiml" as="ui-card"/>
                  <link href="theme.uicss"/>
                  <link href="{state.theme}"/>
                  <script src="https://x/y.js"/>
                  <script>function inline() {}</script>
                </screen>""";
        assertEquals(List.of("theme.uicss", "assets/js/shop.uijs", "parts/header.uiml", "parts/card.uiml"), CodeRefs.files(xml));
    }

    @Test
    void functionLineFindsCommonDefinitionForms() {
        String js = """
                // buy() 는 아래
                const util = require('./u.js');
                function onInit() {}
                async function buy(e) {}
                let sell = (e) => {};
                window.other = function () {};
                refund = async () => {};
                function* gen() {}
                """;
        assertEquals(4, CodeRefs.functionLine(js, "buy"));
        assertEquals(5, CodeRefs.functionLine(js, "sell"));
        assertEquals(7, CodeRefs.functionLine(js, "refund"));
        assertEquals(8, CodeRefs.functionLine(js, "gen"));
        assertEquals(-1, CodeRefs.functionLine(js, "other"), "다른 객체의 속성(window.other)은 전역 함수 정의로 보지 않는다");
        assertEquals(-1, CodeRefs.functionLine(js, "missing"));
        assertEquals(-1, CodeRefs.functionLine(js, "bad name"));
    }

    @Test
    void functionSearchesScriptFilesThenInlineBodies() {
        String xml = "<screen>\n  <script src=\"a.uijs\"/>\n  <script>\n    let x = 1;\n    function local() {}\n  </script>\n</screen>";
        Map<String, String> files = Map.of("a.uijs", "\n\nfunction fromFile() {}\n");
        assertEquals(new CodeRefs.Spot("a.uijs", 3), CodeRefs.function(xml, "fromFile", files::get));
        assertEquals(new CodeRefs.Spot(null, 5), CodeRefs.function(xml, "local", files::get), "인라인 본문은 문서의 줄 번호");
        assertNull(CodeRefs.function(xml, "nope", files::get));
        assertEquals("a.uijs", CodeRefs.firstScript(xml));
        assertNull(CodeRefs.firstScript("<screen/>"));
    }

    @Test
    void headerAndEventHelpers() {
        assertEquals("theme.uicss", EditorController.headerFile("§sheet:theme.uicss"));
        assertEquals("ns:pack/x.uicss", EditorController.headerFile("§keyframes:ns:pack/x.uicss:spin"));
        assertEquals("", EditorController.headerFile("§keyframes:" + StyleText.INLINE_SHEET + ":spin"));
        assertNull(EditorController.headerFile("§rules"));
        assertEquals("buy", EditorController.scriptFunction(" script:buy "));
        assertNull(EditorController.scriptFunction("close"));
        assertNull(EditorController.scriptFunction("script:a.b"));
    }
}
