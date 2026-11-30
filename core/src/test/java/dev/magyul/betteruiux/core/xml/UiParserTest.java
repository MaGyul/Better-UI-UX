package dev.magyul.betteruiux.core.xml;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class UiParserTest {
    @Test
    void parsesTreeAndAttributes() throws Exception {
        UiNode root = UiParser.parse("""
            <screen id="main">
              <column gap="4">
                <label text="Hello"/>
                <button id="ok" onClick="mymod:ok">OK</button>
              </column>
            </screen>
            """);
        assertEquals("screen", root.tag());
        UiNode column = root.children().get(0);
        assertEquals("4", column.attr("gap"));
        UiNode button = column.children().get(1);
        assertEquals("ok", button.attr("id"));
        assertEquals("OK", button.text());
    }

    @Test
    void reportsLineOnBrokenXml() {
        UiParseException e = assertThrows(UiParseException.class,
            () -> UiParser.parse("<screen>\n<column>\n</screen>"));
        assertTrue(e.line() >= 1);
    }

    @Test
    void rejectsDtd() {
        assertThrows(UiParseException.class,
            () -> UiParser.parse("<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>"));
    }

    private static String nested(int levels) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < levels; i++) sb.append("<column>\n");
        sb.append("text");
        for (int i = 0; i < levels; i++) sb.append("</column>");
        return sb.toString();
    }

    /** 서버가 보낸 깊은 문서가 레이아웃 재귀를 넘치게 하지 않도록 파서도 깊이를 제한한다(code-issues 8.1-7). JDK 의 기본 상한(100)과 상관없이 같은 값이다. */
    @Test
    void enforcesTheDepthLimit() throws Exception {
        UiNode root = UiParser.parse(nested(UiNode.MAX_DEPTH));
        assertEquals(UiNode.MAX_DEPTH, root.height());

        UiParseException e = assertThrows(UiParseException.class, () -> UiParser.parse(nested(UiNode.MAX_DEPTH + 1)));
        assertTrue(e.tooDeep());
        assertTrue(e.getMessage().contains(String.valueOf(UiNode.MAX_DEPTH)), e.getMessage());
        assertEquals(UiNode.MAX_DEPTH + 1, e.line(), "넘친 요소의 줄");

        UiParseException far = assertThrows(UiParseException.class, () -> UiParser.parse(nested(50_000)));
        assertTrue(far.tooDeep());
        assertFalse(assertThrows(UiParseException.class, () -> UiParser.parse("<a><b></a>")).tooDeep());
    }

    /** 식 속성의 {@code <}·{@code &} 를 고치는 일은 시작 태그 안에서만 한다. CDATA 스크립트·스타일 본문은 그대로 둔다(code-issues 8.3-10). */
    @Test
    void expressionEscapingLeavesScriptAndStyleBodiesAlone() throws Exception {
        String script = " const key = \"<b> & more\"; let test = 'R&D'; const end = \"</script>\"; each = \"a<b\"; ";
        String css = " .x[ key=\"a&b\"] { color: red; } ";
        UiNode root = UiParser.parse("<screen>\n"
                + "  <script><![CDATA[" + script + "]]></script>\n"
                + "  <style><![CDATA[" + css + "]]></style>\n"
                + "  <!-- <if test=\"x < 1\"> -->\n"
                + "  <if test=\"hp > 1 && hp < 6\"><label/></if>\n"
                + "  <for each='q in list | where:\"n<3\"' key=\"q.id &amp; q.n\"><label/></for>\n"
                + "</screen>");
        assertEquals(script, root.children().get(0).text(), "CDATA 스크립트 본문은 한 글자도 바뀌지 않는다");
        assertEquals(css, root.children().get(1).text(), "CDATA 스타일 본문도 그대로");
        UiNode ifNode = root.children().get(2);
        assertEquals("hp > 1 && hp < 6", ifNode.attr("test"), "따옴표 안의 > 뒤에서도 식 속성은 고쳐진다");
        UiNode forNode = root.children().get(3);
        assertEquals("q in list | where:\"n<3\"", forNode.attr("each"));
        assertEquals("q.id & q.n", forNode.attr("key"), "이미 엔티티로 쓴 것은 두 번 바꾸지 않는다");
    }

    @Test
    void expressionEscapingOnlyTouchesExpressionAttributeValues() {
        String plain = "<screen>\n  <style>.a { color: red; }</style>\n  <script>let key = 1;</script>\n  <label text=\"key\"/>\n</screen>";
        assertEquals(plain, UiParser.escapeLenientXml(plain), "고칠 것이 없으면 문서가 그대로");
        assertEquals("<if test=\"a &lt; b &amp;&amp; c\"/><script><![CDATA[ key = \"<\" ]]></script><if key='&lt;'/>",
                UiParser.escapeLenientXml("<if test=\"a < b && c\"/><script><![CDATA[ key = \"<\" ]]></script><if key='<'/>"),
                "스크립트 뒤의 태그는 다시 고친다");
        assertEquals("<script/><if test=\"a &lt; b\"/>", UiParser.escapeLenientXml("<script/><if test=\"a < b\"/>"),
                "닫힌 빈 <script/> 뒤는 본문이 아니다");
    }

    /** 주석은 처음 {@code >} 가 아니라 {@code -->} 에서 끝나고, script 본문 속 주석의 {@code </script>} 는 본문의 끝이 아니다(code-issues 8.3-10). */
    @Test
    void commentsAreCopiedByteForByte() {
        String comment = "<!-- a > b <if test=\"x<y\"> -->";
        assertEquals("<s>" + comment + "<if test=\"a&lt;b\"/></s>", UiParser.escapeLenientXml("<s>" + comment + "<if test=\"a<b\"/></s>"));
        String script = "<script><!-- </script><if test=\"x<y\"> --></script>";
        assertEquals(script + "<if test=\"a&lt;b\"/>", UiParser.escapeLenientXml(script + "<if test=\"a<b\"/>"));
    }

    /** style 본문의 단독 {@code &} 고치기도 진짜 {@code <style>} 시작 태그 뒤에서만 한다. 스크립트 문자열이나 주석 속의 {@code <style>} 은 그대로(code-issues 8.3-10). */
    @Test
    void styleAmpersandEscapingOnlyTouchesRealStyleBodies() throws Exception {
        String script = " el.innerHTML = \"<style>a & b</style>\"; ";
        UiNode root = UiParser.parse("<s><script><![CDATA[" + script + "]]></script>"
                + "<!-- <style>c & d</style> --><style>.a { color: red; &:hover { color: blue; } }</style></s>");
        assertEquals(script, root.children().get(0).text(), "CDATA 스크립트 속 <style> 문자열은 그대로");
        assertEquals(".a { color: red; &:hover { color: blue; } }", root.children().get(1).text(), "진짜 style 본문의 & 는 여전히 받아 준다");
        String comment = "<s><!-- <style>c & d</style> --></s>";
        assertEquals(comment, UiParser.escapeLenientXml(comment), "주석 속 <style> 도 그대로");
        assertEquals("<style><![CDATA[a & b]]></style>", UiParser.escapeLenientXml("<style><![CDATA[a & b]]></style>"));
    }

    @Test
    void mixedTextBecomesTextNodesBetweenElements() throws Exception {
        UiNode col = UiParser.parse("<column>\n  one<label/>two\n  <label/>\n</column>");
        assertEquals(2, col.children().size(), "요소 목록에는 요소만");
        assertEquals(4, col.childNodes().size(), "공백뿐인 글자는 버리고, 글자는 텍스트 노드가 된다");
        assertTrue(col.childNodes().get(0).isText());
        assertEquals("\n  one", col.childNodes().get(0).text());
        assertEquals("two\n  ", col.childNodes().get(2).text());
        assertEquals("\n  onetwo\n  ", col.text(), "요소의 글자는 텍스트 노드를 이은 것");

        UiNode moved = col.children().get(1);
        col.insert(0, moved);                                  // 요소 번호 기준: 첫 요소 앞(= 그 앞의 글자 뒤)
        assertSame(moved, col.children().get(0));
        assertSame(moved, col.childNodes().get(1));
        UiNode copy = col.copy();
        assertEquals(4, copy.childNodes().size());
        assertEquals(col.text(), copy.text());
        col.setText("x");
        assertEquals(3, col.childNodes().size(), "setText 는 텍스트 노드만 바꾼다");
        assertEquals("x", col.childNodes().get(0).text());
        assertThrows(IllegalArgumentException.class, () -> col.childNodes().get(0).append(new UiNode("label")));
    }

    /** 사용자 요청: CDATA 없이 쓴 인라인 script·style 도 CDATA 로 감싼 것처럼 읽힌다. 엔티티로 쓴 예전 문서와 본문 속 XML 주석은 그대로. */
    @Test
    void inlineScriptAndStyleReadAsIfWrappedInCdata() throws Exception {
        String js = "if (a < b && c) { go('<b>'); }";
        String css = "@property --w { syntax: '<length>'; inherits: false; initial-value: 0px } .a { &:hover { color: red } }";
        UiNode root = UiParser.parse("<screen><script>" + js + "</script><style>" + css + "</style></screen>");
        assertEquals(js, root.children().get(0).text().trim());
        assertEquals(css, root.children().get(1).text().trim());
        UiNode old = UiParser.parse("<screen><script>if (a &lt; b &amp;&amp; c) x();</script><style><!-- .gone { } --> .kept { }</style></screen>");
        assertEquals("if (a < b && c) x();", old.children().get(0).text().trim(), "엔티티로 쓴 예전 문서는 그대로 풀린다");
        assertEquals(".kept { }", old.children().get(1).text().trim(), "XML 주석은 주석으로 남는다");
        UiNode lines = UiParser.parse("<screen>\n<script>\nlet x = 1 < 2;\n</script>\n<label id='after' text='x'/>\n</screen>");
        assertEquals(5, lines.children().get(1).sourceLine(), "줄 번호가 그대로다");
    }
}
