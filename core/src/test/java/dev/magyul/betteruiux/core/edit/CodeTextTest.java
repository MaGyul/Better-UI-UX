package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 코드 편집기 글 모델: 줄, 들여쓰기, 되돌리기 묶음, 찾기/바꾸기, 커서 이동. 커서 자리는 "|" 로 적는다. */
class CodeTextTest {
    /** "|" 자리에 커서를 둔 모델. */
    private static CodeText at(String withCaret, CodeLang lang) {
        int c = withCaret.indexOf('|');
        CodeText t = new CodeText(withCaret.replace("|", ""), lang);
        t.setCaret(c, false);
        return t;
    }

    private static String show(CodeText t) { return t.text().substring(0, t.caret()) + "|" + t.text().substring(t.caret()); }

    @Test
    void crlfIsKeptOnSave() {
        CodeText t = new CodeText("a\r\nb\r\n", CodeLang.PLAIN);
        assertEquals("a\nb\n", t.text());
        assertEquals(3, t.lineCount());
        t.setCaret(1, false);
        t.type("x");
        assertEquals("ax\r\nb\r\n", t.fileText());
        assertEquals("a\nb", new CodeText("a\nb", CodeLang.PLAIN).fileText());
    }

    @Test
    void mixedLineEndingsAreKeptForUntouchedLines() {
        CodeText t = new CodeText("a\r\nb\nc\r\nd\n", CodeLang.PLAIN);
        assertEquals("a\r\nb\nc\r\nd\n", t.fileText(), "손대지 않으면 그대로");
        t.setCaret(3, false);                                     // "b" 뒤
        t.type("x");
        assertEquals("a\r\nbx\nc\r\nd\n", t.fileText(), "줄 수가 같으면 줄마다 원래 줄바꿈");

        CodeText u = new CodeText("a\r\nb\r\nc\n", CodeLang.PLAIN);
        u.setCaret(1, false);                                     // "a" 뒤에 새 줄
        u.newline();
        u.type("z");
        assertEquals("a\nz\nb\nc\n", u.text());
        assertEquals("a\r\nz\r\nb\r\nc\n", u.fileText(), "앞뒤 그대로인 줄은 원래 줄바꿈, 새 줄은 파일에 많은 쪽(CRLF)");
    }

    @Test
    void movedLinesInAMixedFileKeepTheirOwnLineEndings() {
        CodeText t = new CodeText("a\r\nb\nc\r\nd\n", CodeLang.PLAIN);
        t.setCaret(0, false);
        String cut = t.cut();                                     // 고른 글 없이 Ctrl+X: 1번 줄을 잘라낸다
        assertEquals("a\n", cut);
        assertEquals("b\nc\nd\n", t.text());
        t.setCaret(t.text().indexOf('d'), false);
        t.paste(cut);                                             // "d" 앞에 붙인다: 줄 수는 그대로
        assertEquals("b\nc\na\nd\n", t.text());
        assertEquals("b\nc\r\na\r\nd\n", t.fileText(), "옮긴 줄도, 손대지 않은 줄도 자기 줄바꿈 그대로");

        CodeText u = new CodeText("a\r\nb\nc\r\nd\n", CodeLang.PLAIN);
        u.setCaret(u.text().indexOf('b'), false);
        u.delete(false);
        u.type("B");                                              // 제자리에서 고친 줄
        assertEquals("a\r\nB\nc\r\nd\n", u.fileText(), "고친 줄은 그 자리 원래 줄바꿈");
    }

    @Test
    void reloadDecidesLineEndingsAgain() {
        CodeText t = new CodeText("a\nb\n", CodeLang.PLAIN);
        t.reloadFrom("a\r\nb\r\nc\r\n");
        assertEquals("a\nb\nc\n", t.text());
        assertEquals("a\r\nb\r\nc\r\n", t.fileText(), "LF 로 연 파일이 바깥에서 CRLF 가 되면 CRLF 로 저장");

        CodeText u = new CodeText("a\r\nb", CodeLang.PLAIN);
        u.reloadFrom("a\nb");
        assertEquals("a\nb", u.fileText(), "줄바꿈만 바뀌어도 따른다");
        assertFalse(u.undo(), "글이 같으면 되돌리기 단계를 만들지 않는다");
    }

    @Test
    void detectsIndentUnit() {
        assertEquals("\t", CodeText.detectIndent("a\n\tb\n\tc\n  d"));
        assertEquals("    ", CodeText.detectIndent("a {\n    b;\n        c;\n}"));
        assertEquals("  ", CodeText.detectIndent("plain\ntext"));
    }

    @Test
    void lineQueries() {
        CodeText t = new CodeText("ab\n\ncde", CodeLang.PLAIN);
        assertEquals(3, t.lineCount());
        assertEquals("cde", t.line(2));
        assertEquals(2, t.lineOf(4));
        assertEquals(1, t.colOf(5));
        assertEquals(3, t.offsetAt(1, 99), "열이 넘치면 줄 끝");
    }

    @Test
    void typingIsOneUndoStepUntilWhitespace() {
        CodeText t = at("|", CodeLang.JS);
        for (char c : "let x".toCharArray()) t.type(String.valueOf(c));
        assertEquals("let x|", show(t));
        t.undo();
        assertEquals("let|", show(t), "공백에서 끊긴다");
        t.undo();
        assertEquals("|", show(t));
        t.redo();
        assertEquals("let|", show(t));
    }

    @Test
    void enterKeepsIndentAndOpensBlocks() {
        CodeText js = at("function f() {|}", CodeLang.JS);
        js.newline();
        assertEquals("function f() {\n  |\n}", show(js));

        CodeText keep = at("  a();|", CodeLang.JS);
        keep.newline();
        assertEquals("  a();\n  |", show(keep));

        CodeText xml = at("<screen>\n  <panel>|</panel>\n</screen>", CodeLang.XML);
        xml.newline();
        assertEquals("<screen>\n  <panel>\n    |\n  </panel>\n</screen>", show(xml));

        CodeText selfClose = at("  <label text=\"a\"/>|", CodeLang.XML);
        selfClose.newline();
        assertEquals("  <label text=\"a\"/>\n  |", show(selfClose), "자기닫힘 태그 뒤에는 더 들여 쓰지 않는다");

        CodeText closeTag = at("  </panel>|", CodeLang.XML);
        closeTag.newline();
        assertEquals("  </panel>\n  |", show(closeTag));
    }

    @Test
    void closingBraceOnBlankLineDedents() {
        CodeText t = at("if (a) {\n    b();\n    |", CodeLang.JS);
        t.type("}");
        assertEquals("if (a) {\n    b();\n}|", show(t), "들여쓰기 단위는 파일에서 감지(4칸): 한 단계 내어 쓴다");
    }

    @Test
    void backspaceInIndentRemovesOneLevel() {
        CodeText t = at("a {\n  b {\n    |", CodeLang.JS);
        t.backspace(false);
        assertEquals("a {\n  b {\n  |", show(t));
        t.backspace(false);
        assertEquals("a {\n  b {\n|", show(t));
    }

    @Test
    void tabIndentsSelectedLinesAndShiftTabOutdents() {
        CodeText t = new CodeText("a\nb\n\nc", CodeLang.PLAIN);
        t.select(0, t.text().length());
        t.indent();
        assertEquals("  a\n  b\n\n  c", t.text(), "빈 줄은 들여 쓰지 않는다");
        t.unindent();
        assertEquals("a\nb\n\nc", t.text());
        CodeText one = at("x|", CodeLang.PLAIN);
        one.indent();
        assertEquals("x  |", show(one));
        CodeText out = at("  a\n    y|", CodeLang.PLAIN);
        out.unindent();
        assertEquals("  a\n  y|", show(out), "들여쓰기 단위(2칸)만큼 줄이고 커서는 글과 함께 움직인다");
    }

    @Test
    void duplicateCutCopyWholeLine() {
        CodeText t = at("one\nt|wo\nthree", CodeLang.PLAIN);
        t.duplicateLines();
        assertEquals("one\ntwo\nt|wo\nthree", show(t));
        assertEquals("two\n", t.copyText());
        assertEquals("two\n", t.cut());
        assertEquals("one\ntwo\n|three", show(t));
        t.undo();
        assertEquals("one\ntwo\ntwo\nthree", t.text());
    }

    @Test
    void findWrapsAndReplaceAllIsOneStep() {
        CodeText t = at("foo bar Foo |foo", CodeLang.PLAIN);
        assertTrue(t.find("foo", true, true));
        assertEquals(12, t.selStart());
        assertTrue(t.find("foo", true, true));
        assertEquals(0, t.selStart(), "끝에서 처음으로");
        assertTrue(t.find("FOO", false, false));
        assertEquals(12, t.selStart(), "뒤로, 대소문자 무시");
        assertEquals(3, t.count("foo", false));
        assertFalse(t.find("zzz", true, false));

        assertEquals(3, t.replaceAll("foo", "x", false));
        assertEquals("x bar x x", t.text());
        t.undo();
        assertEquals("foo bar Foo foo", t.text());

        CodeText r = at("|a a a", CodeLang.PLAIN);
        assertFalse(r.replaceNext("a", "b", true), "처음에는 고르기만");
        assertTrue(r.replaceNext("a", "b", true));
        assertEquals("b a a", r.text());
    }

    @Test
    void verticalMovesKeepGoalColumn() {
        CodeText t = at("abcdef|\nab\nabcdefgh", CodeLang.PLAIN);
        t.moveVertical(1, false);
        assertEquals("abcdef\nab|\nabcdefgh", show(t));
        t.moveVertical(1, false);
        assertEquals("abcdef\nab\nabcdef|gh", show(t));
        t.moveVertical(-5, true);
        assertEquals(0, t.caret());
        assertTrue(t.hasSelection());
    }

    @Test
    void wordMovesAndSmartHome() {
        CodeText t = at("  foo.bar(baz)|", CodeLang.JS);
        t.moveLeft(false, true);
        assertEquals("  foo.bar(baz|)", show(t), "Ctrl+← : 기호 묶음에서 한 번 멈춘다");
        t.moveLeft(false, true);
        assertEquals("  foo.bar(|baz)", show(t));
        t.home(false, false);
        assertEquals("  |foo.bar(baz)", show(t));
        t.home(false, false);
        assertEquals("|  foo.bar(baz)", show(t));
        t.end(false, false);
        t.backspace(true);
        assertEquals("  foo.bar(baz|", show(t));
    }

    @Test
    void bracketMatching() {
        CodeText t = at("f(a[1]|)", CodeLang.JS);
        assertArrayEquals(new int[] {5, 3}, t.matchingBracket());
        CodeText none = at("ab|c", CodeLang.JS);
        assertNull(none.matchingBracket());
    }

    @Test
    void pasteNormalizesLineEndingsAndReloadKeepsLine() {
        CodeText t = at("|", CodeLang.PLAIN);
        t.paste("a\r\nb\rc");
        assertEquals("a\nb\nc|", show(t));
        t.setCaret(t.offsetAt(1, 1), false);
        t.reloadFrom("a\nbX\nc\nd");
        assertEquals(1, t.lineOf(t.caret()));
        t.undo();
        assertEquals("a\nb\nc", t.text());
    }

    @Test
    void selectWordOnDoubleClick() {
        CodeText t = new CodeText("let total_count = 1;", CodeLang.JS);
        t.selectWord(8);
        assertEquals("total_count", t.selectedText());
    }
}
