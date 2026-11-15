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
}
