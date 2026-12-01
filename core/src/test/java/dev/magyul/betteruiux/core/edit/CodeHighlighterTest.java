package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.edit.CodeHighlighter.Kind;
import dev.magyul.betteruiux.core.edit.CodeHighlighter.Line;
import dev.magyul.betteruiux.core.edit.CodeHighlighter.Span;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** 코드 에디터 줄 단위 색칠기. */
class CodeHighlighterTest {

    /** F10f: 팩 셰이더(.fsh) 색칠. 키워드·타입, 모드가 넣는 값, 숫자, 전처리 줄, 여러 줄 주석. */
    @Test
    void glslHighlightsKeywordsProvidedNamesAndComments() {
        assertEquals(CodeLang.GLSL, CodeLang.of("fx/plasma.fsh"));
        assertEquals(CodeLang.GLSL, CodeLang.of("A.GLSL"));
        Line l = tok(CodeLang.GLSL, "uniform float speed = 1.5; // 속도", 0);
        assertEquals(Kind.KEYWORD, kindAt(l, 0));
        assertEquals(Kind.KEYWORD, kindAt(l, 8));
        assertEquals(Kind.NUMBER, kindAt(l, 22));
        assertEquals(Kind.COMMENT, kindAt(l, 28));
        Line u = tok(CodeLang.GLSL, "vec2 p = uPixel / uSize + noise2(uv);", 0);
        assertEquals(Kind.LITERAL, kindAt(u, 9), "모드가 넣는 값");
        assertEquals(Kind.LITERAL, kindAt(u, 26), "도우미 함수");
        assertEquals(Kind.AT_RULE, kindAt(tok(CodeLang.GLSL, "  #define K 2.0", 0), 2));
        Line open = tok(CodeLang.GLSL, "float a; /* 여러", 0);
        assertEquals(1, open.endState());
        Line close = tok(CodeLang.GLSL, "줄 */ float b;", open.endState());
        assertEquals(Kind.COMMENT, kindAt(close, 0));
        assertEquals(Kind.KEYWORD, kindAt(close, 6));
        assertEquals(0, close.endState());
    }


    /** 한 줄 색칠 + 조각이 줄 전체를 빈틈없이 덮는지 확인. */
    private static Line tok(CodeLang lang, String line, int state) {
        Line l = CodeHighlighter.tokenize(lang, line, state);
        assertCovers(line, l.spans());
        return l;
    }

    private static void assertCovers(String line, List<Span> spans) {
        if (line.isEmpty()) {
            assertTrue(spans.isEmpty(), "빈 줄은 빈 목록");
            return;
        }
        int pos = 0;
        for (Span s : spans) {
            assertEquals(pos, s.start(), () -> "틈/겹침: " + line + " " + spans);
            assertTrue(s.end() > s.start(), () -> "빈 조각: " + line + " " + spans);
            pos = s.end();
        }
        assertEquals(line.length(), pos, () -> "줄 끝까지 안 덮음: " + line + " " + spans);
    }

    /** 여러 줄을 차례로 색칠(상태를 이어 가며). states() 와도 일치해야 한다. */
    private static List<Line> tokAll(CodeLang lang, String text) {
        String[] lines = text.split("\n", -1);
        int[] st = CodeHighlighter.states(lang, lines);
        assertEquals(lines.length + 1, st.length);
        assertEquals(0, st[0]);
        List<Line> res = new ArrayList<>();
        int state = 0;
        for (int i = 0; i < lines.length; i++) {
            assertEquals(st[i], state, "states() 와 tokenize 상태 불일치 @" + i);
            Line l = tok(lang, lines[i], state);
            res.add(l);
            state = l.endState();
        }
        assertEquals(st[lines.length], state);
        return res;
    }

    /** 줄에서 needle 첫 글자 위치의 종류. */
    private static Kind kindAt(String line, Line l, String needle) {
        int at = line.indexOf(needle);
        assertTrue(at >= 0, needle);
        return kindAt(l, at);
    }

    private static Kind kindAt(Line l, int at) {
        for (Span s : l.spans()) if (at >= s.start() && at < s.end()) return s.kind();
        throw new AssertionError("no span at " + at);
    }

    /** needle 전체가 한 종류인지. */
    private static void assertKind(Kind k, String line, Line l, String needle) {
        int at = line.indexOf(needle);
        assertTrue(at >= 0, needle);
        for (int i = at; i < at + needle.length(); i++) assertEquals(k, kindAt(l, i), "'" + needle + "' in: " + line);
    }

    // ------------------------------------------------------------ CodeLang

    @Test
    void langByExtension() {
        assertEquals(CodeLang.XML, CodeLang.of("a/b/index.uiml"));
        assertEquals(CodeLang.XML, CodeLang.of("X.XML"));
        assertEquals(CodeLang.CSS, CodeLang.of("main.UICSS"));
        assertEquals(CodeLang.CSS, CodeLang.of("a.css"));
        assertEquals(CodeLang.JS, CodeLang.of("a.uijs"));
        assertEquals(CodeLang.JS, CodeLang.of("a.js"));
        assertEquals(CodeLang.JS, CodeLang.of("a.cjs"));
        assertEquals(CodeLang.JS, CodeLang.of("a.mjs"));
        assertEquals(CodeLang.JS, CodeLang.of("a.json"));
        assertEquals(CodeLang.PLAIN, CodeLang.of("readme.txt"));
        assertEquals(CodeLang.PLAIN, CodeLang.of("Makefile"));
        assertEquals(CodeLang.PLAIN, CodeLang.of(null));
    }

    @Test
    void plainIsOneTextSpan() {
        Line l = tok(CodeLang.PLAIN, "hello <b> world", 0);
        assertEquals(List.of(new Span(0, 15, Kind.TEXT)), l.spans());
        assertEquals(0, l.endState());
        assertTrue(tok(CodeLang.PLAIN, "", 0).spans().isEmpty());
        assertTrue(tok(CodeLang.JS, "", 0).spans().isEmpty());
    }

    // ------------------------------------------------------------ JS

    @Test
    void jsKeywordsLiteralsIdentifiers() {
        String s = "  return returned + this.return; let x = true || null; typeof undefined";
        Line l = tok(CodeLang.JS, s, 0);
        assertKind(Kind.KEYWORD, s, l, "return");
        assertKind(Kind.TEXT, s, l, "returned");
        assertKind(Kind.KEYWORD, s, l, "this");
        assertEquals(Kind.TEXT, kindAt(l, s.indexOf(".return") + 1), "속성 이름은 키워드 아님");
        assertKind(Kind.KEYWORD, s, l, "let");
        assertKind(Kind.LITERAL, s, l, "true");
        assertKind(Kind.LITERAL, s, l, "null");
        assertKind(Kind.LITERAL, s, l, "undefined");
        assertKind(Kind.PUNCT, s, l, "||");
        assertKind(Kind.PUNCT, s, l, ";");
        assertEquals(0, l.endState());
    }

    @Test
    void jsNumbers() {
        String s = "f(42, 3.14, .5, 1e5, 2E-3, 0xFF, 0b101, 0o17, 1_000, 10n, 0x1Fn)";
        Line l = tok(CodeLang.JS, s, 0);
        for (String num : new String[] {"42", "3.14", ".5", "1e5", "2E-3", "0xFF", "0b101", "0o17", "1_000", "10n", "0x1Fn"}) {
            assertKind(Kind.NUMBER, s, l, num);
        }
        assertEquals(Kind.PUNCT, kindAt(s, l, ","));
        assertEquals(Kind.TEXT, kindAt(s, l, "f"));
    }

    @Test
    void jsStringsWithEscapes() {
        String s = "let a = 'it\\'s', b = \"q\\\"x\"; c";
        Line l = tok(CodeLang.JS, s, 0);
        assertKind(Kind.STRING, s, l, "'it\\'s'");
        assertKind(Kind.STRING, s, l, "\"q\\\"x\"");
        assertEquals(Kind.TEXT, kindAt(l, s.length() - 1));
        // 안 닫힌 문자열은 줄 끝에서 끝난다
        Line u = tok(CodeLang.JS, "x = 'open", 0);
        assertEquals(0, u.endState());
    }

    @Test
    void jsLineAndBlockComments() {
        List<Line> ls = tokAll(CodeLang.JS, """
                a = 1; // note
                /* start
                   middle */ b = 2;
                c /* inline */ = 3;""");
        assertEquals(Kind.COMMENT, kindAt(ls.get(0), 7));
        assertEquals(Kind.COMMENT, kindAt(ls.get(1), 0));
        assertNotEquals(0, ls.get(1).endState());
        assertEquals(Kind.COMMENT, kindAt(ls.get(2), 3));
        String l2 = "   middle */ b = 2;";
        assertEquals(Kind.TEXT, kindAt(l2, ls.get(2), "b"));
        assertEquals(Kind.NUMBER, kindAt(l2, ls.get(2), "2"));
        assertEquals(0, ls.get(2).endState());
        assertEquals(Kind.COMMENT, kindAt("c /* inline */ = 3;", ls.get(3), "inline"));
    }

    @Test
    void jsMultiLineTemplate() {
        List<Line> ls = tokAll(CodeLang.JS, """
                const t = `line one
                still ${ name } here
                end` + 1;""");
        assertEquals(Kind.KEYWORD, kindAt(ls.get(0), 0));
        assertEquals(Kind.STRING, kindAt("const t = `line one", ls.get(0), "`"));
        assertNotEquals(0, ls.get(0).endState());
        String l1 = "still ${ name } here";
        assertEquals(Kind.STRING, kindAt(l1, ls.get(1), "still"));
        assertEquals(Kind.TEXT, kindAt(l1, ls.get(1), "name"));
        assertEquals(Kind.STRING, kindAt(l1, ls.get(1), "here"));
        String l2 = "end` + 1;";
        assertEquals(Kind.STRING, kindAt(l2, ls.get(2), "end`"));
        assertEquals(Kind.NUMBER, kindAt(l2, ls.get(2), "1"));
        assertEquals(0, ls.get(2).endState());
    }

    @Test
    void jsTemplateWithNestedBacktickDoesNotBreak() {
        List<Line> ls = tokAll(CodeLang.JS, "let s = `a ${ '`' } b ${ {x: 1}.x } c`;\nlet z = 2;");
        assertEquals(0, ls.get(0).endState());
        assertEquals(Kind.KEYWORD, kindAt(ls.get(1), 0));
        // 식 안의 중괄호와 템플릿 안 템플릿
        assertEquals(0, tokAll(CodeLang.JS, "x = `${ `in` + { a: `${1}` }.a }`;").getLast().endState());
    }

    @Test
    void jsRegexVsDivision() {
        String div = "c = a / b / 2;";
        Line d = tok(CodeLang.JS, div, 0);
        assertEquals(Kind.PUNCT, kindAt(div, d, "/"));
        assertEquals(Kind.TEXT, kindAt(div, d, "b"));

        String re = "x = /ab+c/g; y = (/[/]x\\//).test(s) ? 1 : 0;";
        Line r = tok(CodeLang.JS, re, 0);
        assertKind(Kind.STRING, re, r, "/ab+c/g");
        assertKind(Kind.STRING, re, r, "/[/]x\\//");
        assertEquals(Kind.PUNCT, kindAt(re, r, ";"));

        String ret = "return /x/.test(s)";
        assertKind(Kind.STRING, ret, tok(CodeLang.JS, ret, 0), "/x/");
        String paren = "(a) / 2 / (b)";
        Line p = tok(CodeLang.JS, paren, 0);
        assertEquals(Kind.PUNCT, kindAt(paren, p, "/"));
        assertEquals(Kind.NUMBER, kindAt(paren, p, "2"));
    }

    // ------------------------------------------------------------ CSS

    @Test
    void cssSingleLineRule() {
        String s = ".nav:hover, a > b { color: #FFAA55FF; width: 12.5px; margin: -4 0; font: \"x\" !important; }";
        Line l = tok(CodeLang.CSS, s, 0);
        assertKind(Kind.SELECTOR, s, l, ".nav");
        assertEquals(Kind.PUNCT, kindAt(s, l, ":"));
        assertKind(Kind.SELECTOR, s, l, "hover");
        assertEquals(Kind.PUNCT, kindAt(s, l, ","));
        assertEquals(Kind.PUNCT, kindAt(s, l, ">"));
        assertEquals(Kind.PUNCT, kindAt(s, l, "{"));
        assertKind(Kind.PROPERTY, s, l, "color");
        assertKind(Kind.NUMBER, s, l, "#FFAA55FF");
        assertKind(Kind.PROPERTY, s, l, "width");
        assertKind(Kind.NUMBER, s, l, "12.5px");
        assertKind(Kind.NUMBER, s, l, "-4");
        assertKind(Kind.STRING, s, l, "\"x\"");
        assertKind(Kind.KEYWORD, s, l, "!important");
        assertEquals(0, l.endState());
    }

    @Test
    void cssBlockAcrossLines() {
        String src = """
                /* 머리
                   주석 */
                .card,
                .tile {
                  --accent: var(--base, #fff);
                  background:
                    rgb(1, 2, 3)
                    url("a.png");
                  color: red
                }
                @media (min-width: 100px) {
                  .a { gap: 2; }
                  &:hover { gap: 3 }
                }
                @keyframes spin {
                  from { rotate: 0deg; }
                  50% { rotate: 180deg; }
                }
                @import "x.uicss";""";
        List<Line> ls = tokAll(CodeLang.CSS, src);
        String[] lines = src.split("\n");
        assertEquals(Kind.COMMENT, kindAt(ls.get(1), 0));
        assertEquals(Kind.SELECTOR, kindAt(lines[2], ls.get(2), ".card"));
        assertEquals(Kind.SELECTOR, kindAt(lines[3], ls.get(3), ".tile"));
        assertKind(Kind.PROPERTY, lines[4], ls.get(4), "--accent");
        assertKind(Kind.KEYWORD, lines[4], ls.get(4), "var");
        assertKind(Kind.TEXT, lines[4], ls.get(4), "--base");
        assertKind(Kind.PROPERTY, lines[5], ls.get(5), "background");
        assertKind(Kind.KEYWORD, lines[6], ls.get(6), "rgb");
        assertKind(Kind.NUMBER, lines[6], ls.get(6), "1");
        assertKind(Kind.STRING, lines[7], ls.get(7), "\"a.png\"");
        assertKind(Kind.PROPERTY, lines[8], ls.get(8), "color");
        assertKind(Kind.TEXT, lines[8], ls.get(8), "red");
        assertKind(Kind.AT_RULE, lines[10], ls.get(10), "@media");
        assertKind(Kind.NUMBER, lines[10], ls.get(10), "100px");
        assertKind(Kind.SELECTOR, lines[11], ls.get(11), ".a");
        assertKind(Kind.PROPERTY, lines[11], ls.get(11), "gap");
        assertKind(Kind.SELECTOR, lines[12], ls.get(12), "&");
        assertKind(Kind.PROPERTY, lines[12], ls.get(12), "gap");
        assertKind(Kind.AT_RULE, lines[14], ls.get(14), "@keyframes");
        assertKind(Kind.SELECTOR, lines[15], ls.get(15), "from");
        assertKind(Kind.PROPERTY, lines[15], ls.get(15), "rotate");
        assertKind(Kind.NUMBER, lines[15], ls.get(15), "0deg");
        assertKind(Kind.SELECTOR, lines[16], ls.get(16), "50%");
        assertKind(Kind.AT_RULE, lines[18], ls.get(18), "@import");
        assertKind(Kind.STRING, lines[18], ls.get(18), "\"x.uicss\"");
        assertEquals(0, ls.getLast().endState());
    }

    // ------------------------------------------------------------ XML

    @Test
    void xmlTagsAttributesEntities() {
        String s = "<?xml version=\"1.0\"?><text class='a b' id=\"t\">a &amp; b &#123; c & d</text><br/>";
        Line l = tok(CodeLang.XML, s, 0);
        assertKind(Kind.PUNCT, s, l, "<?");
        assertKind(Kind.TAG, s, l, "xml");
        assertKind(Kind.ATTR, s, l, "version");
        assertKind(Kind.STRING, s, l, "\"1.0\"");
        assertKind(Kind.PUNCT, s, l, "?>");
        assertKind(Kind.TAG, s, l, "text");
        assertKind(Kind.ATTR, s, l, "class");
        assertEquals(Kind.PUNCT, kindAt(s, l, "="));
        assertKind(Kind.STRING, s, l, "'a b'");
        assertKind(Kind.ENTITY, s, l, "&amp;");
        assertKind(Kind.ENTITY, s, l, "&#123;");
        assertEquals(Kind.TEXT, kindAt(s, l, "& d"));
        assertKind(Kind.PUNCT, s, l, "</");
        assertKind(Kind.PUNCT, s, l, "/>");
        assertKind(Kind.TAG, s, l, "br");
        assertEquals(0, l.endState());
    }

    @Test
    void xmlMultiLineCommentStartTagValueAndCdata() {
        String src = """
                <!-- 여러 줄
                   주석 -->
                <button
                    id="b"
                    title="첫 줄
                둘째 줄"
                    on-click='go()'>
                  Go
                </button>
                <data><![CDATA[ a < b
                 && c ]]></data>
                <!DOCTYPE
                 x>""";
        List<Line> ls = tokAll(CodeLang.XML, src);
        String[] lines = src.split("\n");
        assertEquals(Kind.COMMENT, kindAt(ls.get(1), 0));
        assertEquals(0, ls.get(1).endState());
        assertKind(Kind.TAG, lines[2], ls.get(2), "button");
        assertNotEquals(0, ls.get(2).endState());
        assertKind(Kind.ATTR, lines[3], ls.get(3), "id");
        assertKind(Kind.STRING, lines[3], ls.get(3), "\"b\"");
        assertKind(Kind.STRING, lines[4], ls.get(4), "\"첫 줄");
        assertKind(Kind.STRING, lines[5], ls.get(5), "둘째 줄\"");
        assertKind(Kind.ATTR, lines[6], ls.get(6), "on-click");
        assertKind(Kind.PUNCT, lines[6], ls.get(6), ">");
        assertEquals(0, ls.get(6).endState());
        assertKind(Kind.TEXT, lines[7], ls.get(7), "Go");
        assertKind(Kind.STRING, lines[9], ls.get(9), "<![CDATA[ a < b");
        assertKind(Kind.STRING, lines[10], ls.get(10), " && c ]]>");
        assertKind(Kind.TAG, lines[10], ls.get(10), "data");
        assertEquals(Kind.TAG, kindAt(ls.get(12), 1));
        assertEquals(0, ls.getLast().endState());
    }

    @Test
    void xmlScriptAndStyleBodiesArePlainAndReturnToNormal() {
        String src = """
                <script>
                  if (a < b && c > d) { x = "<tag>"; } // </scrip
                </script>
                <style>.a { color: red; } /* <b> */</style>
                <script src="x.uijs"/>
                <text>&lt;</text>""";
        List<Line> ls = tokAll(CodeLang.XML, src);
        String[] lines = src.split("\n");
        assertNotEquals(0, ls.get(0).endState());
        assertEquals(List.of(new Span(0, lines[1].length(), Kind.TEXT)), ls.get(1).spans());
        assertKind(Kind.TAG, lines[2], ls.get(2), "script");
        assertEquals(0, ls.get(2).endState());
        assertKind(Kind.TEXT, lines[3], ls.get(3), ".a { color: red; } /* <b> */");
        assertKind(Kind.TAG, lines[3], ls.get(3), "style>".substring(0, 5));
        assertEquals(0, ls.get(3).endState());
        assertEquals(0, ls.get(4).endState(), "자기 닫는 script 는 본문 모드로 안 간다");
        assertKind(Kind.ENTITY, lines[5], ls.get(5), "&lt;");
    }

    // ------------------------------------------------------------ 견고함

    @Test
    void carriageReturnAndTabsAreText() {
        for (CodeLang lang : CodeLang.values()) {
            String s = "\tx = 'a' // c\r";
            Line l = tok(lang, s, 0);
            assertEquals(Kind.TEXT, kindAt(l, s.length() - 1), lang.name());
        }
        Line c = tok(CodeLang.JS, "/* open\r", 0);
        assertNotEquals(0, c.endState());
        assertEquals(Kind.TEXT, kindAt(c, 7));
    }

    @Test
    void fuzzNeverThrowsAndAlwaysCovers() {
        String alphabet = "abcxyz019 \t\r_$#@!.,;:{}()[]<>/\\*+-=?&|^~%'\"`\n-->![CDATA[]]>?&amp;é한";
        String[] snippets = {"<!--", "-->", "<![CDATA[", "]]>", "/*", "*/", "${", "</script>", "<script>", "<style>",
                "</style>", "<?xml", "?>", "@media", "!important", "0x1F", "1e-5", "return", "//", "/>"};
        Random rnd = new Random(12345);
        for (CodeLang lang : CodeLang.values()) {
            for (int round = 0; round < 400; round++) {
                StringBuilder sb = new StringBuilder();
                int len = rnd.nextInt(120);
                for (int k = 0; k < len; k++) {
                    if (rnd.nextInt(6) == 0) sb.append(snippets[rnd.nextInt(snippets.length)]);
                    else sb.append(alphabet.charAt(rnd.nextInt(alphabet.length())));
                }
                String[] lines = sb.toString().split("\n", -1);
                int state = 0;
                for (String line : lines) {
                    state = tok(lang, line, state).endState();
                }
                // 아무 상태값에서 시작해도 터지지 않는다
                for (String line : lines) tok(lang, line, rnd.nextInt());
                tokAll(lang, sb.toString());
            }
        }
    }

    @Test
    void realRepoFilesTokenizeAndEndNormal() throws IOException {
        Path root = Path.of("..", "backend-mc26", "src", "main", "resources");
        assertTrue(Files.isDirectory(root), root.toAbsolutePath().toString());
        List<Path> files;
        try (Stream<Path> w = Files.walk(root)) {
            files = w.filter(Files::isRegularFile).filter(p -> {
                String n = p.getFileName().toString();
                return n.endsWith(".uiml") || n.endsWith(".uicss") || n.endsWith(".uijs") || n.endsWith(".js");
            }).toList();
        }
        assertFalse(files.isEmpty());
        int[] counts = new int[CodeLang.values().length];
        for (Path p : files) {
            CodeLang lang = CodeLang.of(p.getFileName().toString());
            counts[lang.ordinal()]++;
            String text = Files.readString(p, StandardCharsets.UTF_8);
            List<Line> ls = tokAll(lang, text);
            assertEquals(0, ls.getLast().endState(), () -> "끝 상태가 0 이 아님: " + p);
        }
        assertTrue(counts[CodeLang.XML.ordinal()] > 0 && counts[CodeLang.CSS.ordinal()] > 0 && counts[CodeLang.JS.ordinal()] > 0);
    }
}
