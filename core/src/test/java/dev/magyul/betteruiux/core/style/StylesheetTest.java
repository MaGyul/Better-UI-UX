package dev.magyul.betteruiux.core.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StylesheetTest {
    @Test
    void parsesRulesCommentsAndSelectorLists() {
        Stylesheet s = Stylesheet.parse("""
            /* 주석 */
            .a, #b > c { color: red; width : 10px }
            label { margin: 4 }
            """);
        assertEquals(3, s.rules().size());               // .a, "#b > c", label
        assertEquals(2, s.rules().get(0).declarations().size());
        assertEquals("10px", s.rules().get(0).declarations().get(1).value());
        assertTrue(s.warnings().isEmpty());
    }

    @Test
    void bracesAndCommentMarksInsideStringsAreText() {
        // 따옴표 안의 '}' 가 규칙을 일찍 닫거나, '/*' 가 다음 '*/' 까지 지우면 안 된다(code-issues 8.4-12)
        Stylesheet s = Stylesheet.parse("""
            .a::before { content: "}"; color: red }
            .b::after { content: '/*'; color: blue }
            .c { width: 10px } /* 진짜 주석 */
            .d::before { content: "a\\"}b"; margin: 2 }
            """);
        assertEquals(List.of(".a::before", ".b::after", ".c", ".d::before"),
                s.rules().stream().map(r -> r.selector().toString()).toList());
        assertEquals("\"}\"", s.rules().get(0).declarations().get(0).value());
        assertEquals("red", s.rules().get(0).declarations().get(1).value());
        assertEquals("'/*'", s.rules().get(1).declarations().get(0).value());
        assertEquals("blue", s.rules().get(1).declarations().get(1).value());
        assertEquals("\"a\\\"}b\"", s.rules().get(3).declarations().get(0).value());
        assertEquals("2", s.rules().get(3).declarations().get(1).value());
        assertTrue(s.warnings().isEmpty(), () -> s.warnings().toString());
    }

    @Test
    void quotedBraceInANestedRuleStaysInsideIt() {
        // NestedCss.matching 도 따옴표 문자열(이스케이프 포함) 안의 '}' 를 세지 않는다(code-issues 8.4-12)
        Stylesheet s = Stylesheet.parse(".a { &::before { content: \"}\" } &::after { content: \"\\\"}\" } color: red }");
        assertTrue(s.warnings().isEmpty(), () -> s.warnings().toString());
        java.util.Map<String, List<Stylesheet.Declaration>> by = new java.util.HashMap<>();
        for (Stylesheet.Rule r : s.rules()) by.computeIfAbsent(r.selector().toString(), k -> new java.util.ArrayList<>()).addAll(r.declarations());
        assertEquals(java.util.Set.of(".a", ".a::before", ".a::after"), by.keySet());
        assertEquals(List.of("\"}\""), by.get(".a::before").stream().map(Stylesheet.Declaration::value).toList());
        assertEquals(List.of("\"\\\"}\""), by.get(".a::after").stream().map(Stylesheet.Declaration::value).toList());
        assertEquals(List.of("color"), by.get(".a").stream().map(Stylesheet.Declaration::prop).toList());
        assertEquals("red", by.get(".a").get(0).value());
    }

    @Test
    void unclosedStringEndsAtTheLineEnd() {
        // CSS 처럼 닫히지 않은 문자열은 줄바꿈에서 끝난다: 시트 나머지를 삼키지 않는다
        Stylesheet s = Stylesheet.parse(".a { content: \"x\n; color: red }\n.b { color: blue }");
        assertEquals(List.of(".a", ".b"), s.rules().stream().map(r -> r.selector().toString()).toList());
        assertEquals("red", s.rules().get(0).declarations().stream().filter(d -> d.prop().equals("color")).findFirst().orElseThrow().value());
        assertEquals("blue", s.rules().get(1).declarations().get(0).value());
        assertTrue(s.warnings().stream().noneMatch(w -> w.contains(".a")), () -> s.warnings().toString());
    }

    @Test
    void warningLinesStayRightWhenAStringPrecedesAComment() {
        // 문자열 안의 '/*' 는 주석이 아니고, 뒤의 진짜 주석의 줄바꿈은 그대로 센다
        Stylesheet s = Stylesheet.parse(".a::before { content: \"/*\" }\n/* 진짜\n   주석 */\n.b {\n  colr: red;\n}");
        var d = s.diagnostics("t.uicss", 0, null);
        assertEquals(1, d.size(), d.toString());
        assertEquals(new dev.magyul.betteruiux.core.diag.SourcePos("t.uicss", 5, 3), d.get(0).pos());
        assertEquals(List.of(".a::before", ".b"), s.rules().stream().map(r -> r.selector().toString()).toList());
    }

    @Test
    void escapedQuoteDoesNotEndTheString() {
        var d = Stylesheet.parseDeclarations("content: \"x\\\";y\"; color: red");
        assertEquals(2, d.size());
        assertEquals("\"x\\\";y\"", d.get(0).value());
        assertEquals("red", d.get(1).value());
    }

    @Test
    void importantAndVariablesAreKept() {
        var d = Stylesheet.parseDeclarations("--accent: #ff0; color: var(--accent, red) !important");
        assertEquals("--accent", d.get(0).prop());
        assertEquals("var(--accent, red)", d.get(1).value());
        assertTrue(d.get(1).important());
    }

    @Test
    void semicolonInsideParensIsNotASeparator() {
        var d = Stylesheet.parseDeclarations("a: f(1;2); b: 3");
        assertEquals(2, d.size());
        assertEquals("f(1;2)", d.get(0).value());
    }

    @Test
    void unsupportedAtRuleAndBadSelectorsOnlyWarn() {
        Stylesheet s = Stylesheet.parse("""
            @font-face { font-family: x }
            label:nonsense { color: red }
            button { color: blue }
            """);
        assertEquals(1, s.rules().size());
        assertEquals(2, s.warnings().size());
    }

    @Test
    void unclosedRuleWarns() {
        Stylesheet s = Stylesheet.parse("button { color: red");
        assertTrue(s.rules().isEmpty());
        assertFalse(s.warnings().isEmpty());
    }

    @Test
    void selectorSpecificityAndDynamicPseudos() {
        assertEquals(1, Selector.parse("button").specificity());
        assertEquals(1_001, Selector.parse("button.primary").specificity());
        assertEquals(1_000_001, Selector.parse("#ok button").specificity());
        // 클래스 11개가 id 하나를 넘지 못한다 (옛 십진 합산의 오버플로 수정)
        assertTrue(Selector.parse("#a").specificity()
                > Selector.parse(".a.b.c.d.e.f.g.h.i.j.k.l").specificity());
        assertEquals(Selector.parse(".a").specificity(), Selector.parse(":not(.a)").specificity());
        assertEquals(0, Selector.parse(":where(.a, #b)").specificity());
        assertEquals(Set.of("hover"), Selector.parse("button:hover").dynamicPseudos());
        assertEquals(List.of("active", "hover"), List.copyOf(Selector.parse("button:hover:active").dynamicPseudos()));
        assertTrue(Selector.parse("button:first-child").dynamicPseudos().isEmpty());
    }

    @Test
    void invalidSelectorsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> Selector.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Selector.parse("> a"));
        assertThrows(IllegalArgumentException.class, () -> Selector.parse("a >"));
        assertThrows(IllegalArgumentException.class, () -> Selector.parse("a:bogus"));
    }
}
