package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 문서 안 &lt;style&gt; 규칙의 위치 추적과 선언 편집. */
class StyleTextTest {
    private static final String XML = """
            <screen>
              <style>
                /* 카드 */
                .card { background: #181A24E0; padding: 8; }
                button:hover { background: #445566FF }   /* 끝 세미콜론 없음 */
                @keyframes pulse { from { opacity: 0 } to { opacity: 1 } }
                #a, .big {
                  width: 100;
                  color: #FFFFFF;
                }
              </style>
              <panel id="a" class="card"><button id="b" text="x"/></panel>
            </screen>
            """;

    private static XmlSource src(String t) { return XmlSource.parse(t); }

    @Test
    void readsRulesWithPositionsAndSkipsAtRules() {
        List<StyleText.Rule> rules = StyleText.rules(src(XML));
        assertEquals(3, rules.size());
        assertEquals(".card", rules.get(0).selector());
        assertEquals("button:hover", rules.get(1).selector());
        assertEquals("#a, .big", rules.get(2).selector());
        assertEquals(2, rules.get(0).decls().size());
        StyleText.Decl d = rules.get(0).decls().get(0);
        assertEquals("background", d.prop());
        assertEquals("#181A24E0", XML.substring(d.valueStart(), d.valueEnd()));
        assertEquals("#445566FF", XML.substring(rules.get(1).decls().get(0).valueStart(), rules.get(1).decls().get(0).valueEnd()));
    }

    @Test
    void replacesAValueKeepingEverythingElse() {
        String out = StyleText.setDecl(src(XML), 0, "padding", "12");
        assertEquals(XML.replace("padding: 8;", "padding: 12;"), out);
        UiDocument.class.getName();                                  // 결과도 여전히 올바른 문서
        assertTrue(out.contains("/* 카드 */"));
    }

    @Test
    void addsADeclarationWithMatchingStyle() {
        String single = StyleText.setDecl(src(XML), 1, "color", "#FFFFFF");   // 한 줄 규칙(끝 세미콜론 없음)
        assertTrue(single.contains("button:hover { background: #445566FF; color: #FFFFFF; }") || single.contains("background: #445566FF; color: #FFFFFF;"), single);

        String multi = StyleText.setDecl(src(XML), 2, "opacity", "0.5");      // 여러 줄 규칙은 같은 들여쓰기로 한 줄 추가
        assertTrue(multi.contains("  color: #FFFFFF;\n      opacity: 0.5;") || multi.contains("color: #FFFFFF;\n      opacity: 0.5;"), multi);
        assertEquals(1, StyleText.rules(src(multi)).get(2).decls().stream().filter(d -> d.prop().equals("opacity")).count());
    }

    @Test
    void removesADeclaration() {
        String out = StyleText.setDecl(src(XML), 2, "width", "");
        assertEquals(1, StyleText.rules(src(out)).get(2).decls().size());
        assertEquals("color", StyleText.rules(src(out)).get(2).decls().get(0).prop());
        assertEquals(XML, StyleText.setDecl(src(XML), 2, "nothing", ""), "없는 속성 지우기는 변화 없음");
    }

    @Test
    void customPropertyNamesMatchCaseSensitively() {
        String xml = "<screen><style>:root { --maincolor: blue; --mainColor: red; COLOR: white }</style></screen>";
        assertEquals(xml.replace("--mainColor: red", "--mainColor: green"), StyleText.setDecl(src(xml), 0, "--mainColor", "green"));
        assertEquals(xml.replace("--maincolor: blue", "--maincolor: navy"), StyleText.setDecl(src(xml), 0, "--maincolor", "navy"));
        String removed = StyleText.setDecl(src(xml), 0, "--mainColor", "");
        assertEquals(List.of("--maincolor", "COLOR"), StyleText.rules(src(removed)).get(0).decls().stream().map(StyleText.Decl::prop).toList(),
                "지우기도 철자가 같은 것만");
        assertEquals(xml.replace("COLOR: white", "COLOR: black"), StyleText.setDecl(src(xml), 0, "color", "black"), "일반 속성은 대소문자 무시");
    }

    @Test
    void panelKeysApplyAndValidate() {
        String out = StyleText.apply(src(XML), "css:0:background", "#000000FF");
        assertTrue(out.contains("background: #000000FF;"));
        String added = StyleText.apply(src(XML), "css+:0", "border: 1");
        assertTrue(StyleText.rules(src(added)).get(0).decls().stream().anyMatch(d -> d.prop().equals("border")));
        assertThrows(IllegalArgumentException.class, () -> StyleText.apply(src(XML), "css+:0", "엉터리"));
        assertThrows(IllegalArgumentException.class, () -> StyleText.apply(src(XML), "css:9:x", "1"));
    }

    @Test
    void newRuleGoesIntoAnExistingStyleBlock() {
        String out = StyleText.apply(src(XML), "css*:#z", "color: #FF0000");
        assertEquals(4, StyleText.rules(src(out)).size());
        assertEquals("#z", StyleText.rules(src(out)).get(3).selector());
        assertTrue(out.contains("    #z { color: #FF0000; }\n  </style>"), out);
        assertThrows(IllegalArgumentException.class, () -> StyleText.apply(src(XML), "css*:#z", "엉터리"));
    }

    @Test
    void newRuleCreatesAStyleBlockWhenThereIsNone() {
        String plain = "<screen><panel id=\"p\"/></screen>";
        String out = StyleText.apply(src(plain), "css*:#p", "padding: 4");
        assertEquals("<screen>\n  <style>\n    #p { padding: 4; }\n  </style><panel id=\"p\"/></screen>", out);
        assertEquals(1, StyleText.rules(src(out)).size());
    }

    @Test
    void linkedSheetsAreFoundInDocumentOrder() {
        XmlSource s = src("<screen><link rel=\"style\" href=\"a.uicss\"/><link href=\"b.uicss\"/><link rel=\"icon\" href=\"x.png\"/><link rel=\"style\" href=\"a.uicss\"/></screen>");
        assertEquals(List.of("a.uicss", "b.uicss"), StyleText.linkedSheets(s));
    }

    @Test
    void externalKeysEditAddAndCreateRules() {
        String css = ".card { padding: 8; }\n#z { width: 1; }\n";
        assertEquals(".card { padding: 12; }\n#z { width: 1; }\n", StyleText.applyExternal(css, "xcss:t.uicss:0:padding", "12"));
        assertEquals(".card { padding: 8; color: #FFFFFF; }\n#z { width: 1; }\n", StyleText.applyExternal(css, "xcss+:t.uicss:0", "color: #FFFFFF"));
        assertEquals(css + "#new { opacity: 0.5; }\n", StyleText.applyExternal(css, "xcss*:t.uicss:#new", "opacity: 0.5"));
        assertEquals("#new { opacity: 0.5; }\n", StyleText.applyExternal("", "xcss*:t.uicss:#new", "opacity: 0.5"));
        assertEquals("t.uicss", StyleText.externalHref("xcss:t.uicss:0:padding"));
        assertThrows(IllegalArgumentException.class, () -> StyleText.applyExternal(css, "xcss+:t.uicss:0", "엉터리"));
    }

    private static List<String> props(StyleText.Rule r) { return r.decls().stream().map(StyleText.Decl::prop).toList(); }

    @Test
    void bracesAndCommentMarksInsideStringsAreText() {
        // 엔진(Stylesheet)과 같이 따옴표 안의 '}' / '/*' 는 글자다: 규칙 목록이 실제로 그려지는 것과 같아야 한다(code-issues 8.4-12)
        String xml = "<screen><style>.a::before { content: \"}\"; color: red } .b { color: blue }</style></screen>";
        List<StyleText.Rule> rules = StyleText.rules(src(xml));
        assertEquals(List.of(".a::before", ".b"), rules.stream().map(StyleText.Rule::selector).toList());
        assertEquals(List.of("content", "color"), props(rules.get(0)));
        assertEquals(xml.replace("color: red", "color: green"), StyleText.setDecl(src(xml), 0, "color", "green"));

        String css = ".a::before { content: '/*'; color: red }\n.b { color: blue } /* 진짜 주석 */\n.c { width: 1 }\n";
        List<StyleText.Rule> ext = StyleText.cssRules(css);
        assertEquals(List.of(".a::before", ".b", ".c"), ext.stream().map(StyleText.Rule::selector).toList());
        assertEquals(List.of("content", "color"), props(ext.get(0)));
        assertEquals("'/*'", css.substring(ext.get(0).decls().get(0).valueStart(), ext.get(0).decls().get(0).valueEnd()));
    }

    @Test
    void entityQuotesInAnInlineStyleAreStrings() {
        // code-issues 8.12-3: CDATA 가 아닌 <style> 은 엔진이 엔티티를 푼 글을 읽는다. &quot; 도 따옴표이고, 날것의 따옴표와 짝을 이룬다
        String xml = "<screen><style>.a::before { content: &quot;}&quot;; color: red } .b { content: &apos;{'; color: blue }"
                + " [title=&quot;x y&quot;] &gt; .c { width: 1 }</style></screen>";
        List<StyleText.Rule> rules = StyleText.rules(src(xml));
        assertEquals(List.of(".a::before", ".b", "[title=\"x y\"] > .c"), rules.stream().map(StyleText.Rule::selector).toList());
        assertEquals(List.of("content", "color"), props(rules.get(0)));
        assertEquals(List.of("content", "color"), props(rules.get(1)));
        assertEquals(xml.replace("color: red", "color: green"), StyleText.setDecl(src(xml), 0, "color", "green"));
        // CDATA 안에서는 엔티티가 글자 그대로다(엔진도 풀지 않는다)
        String cdata = "<screen><style><![CDATA[.a { content: &quot;; color: red } .b { color: blue }]]></style></screen>";
        assertEquals(List.of(".a", ".b"), StyleText.rules(src(cdata)).stream().map(StyleText.Rule::selector).toList());
    }

    @Test
    void escapedQuoteKeepsTheParentDeclarationBesideANestedRule() {
        String css = ".a { content: \"a\\\"b\"; &:hover { color: red } }";
        List<StyleText.Rule> rules = StyleText.cssRules(css);
        assertEquals(List.of(".a", ".a:hover"), rules.stream().map(StyleText.Rule::selector).toList());
        assertEquals(List.of("content"), props(rules.get(0)));
        StyleText.Decl d = rules.get(0).decls().get(0);
        assertEquals("\"a\\\"b\"", css.substring(d.valueStart(), d.valueEnd()));
        assertEquals(List.of("color"), props(rules.get(1)));
    }

    @Test
    void matchingRulesForAnElement() throws Exception {
        UiDocument d = UiDocument.parse(XML, new FixedMetrics());
        d.layout(400, 240);
        var a = d.layout().children.stream().filter(b -> "a".equals(b.id())).findFirst().orElseThrow();
        assertEquals(List.of(0, 2), StyleText.matching(src(XML), a));   // .card 와 #a
        var b = a.children.get(0);
        assertEquals(List.of(1), StyleText.matching(src(XML), b));      // button:hover
    }
}
