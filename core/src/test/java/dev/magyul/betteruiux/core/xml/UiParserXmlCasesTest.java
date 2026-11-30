package dev.magyul.betteruiux.core.xml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.magyul.betteruiux.core.script.Json;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * F10h: 게임과 VS Code 확장(vscode/test/unit.js)이 같은 표({@code uiml-xml-cases.json})로 시험한다. ok 는 게임이 느슨한 꼴과
 * "XML 도구가 받는 꼴"을 똑같이 읽는지, bad 는 게임이 거절하는지(확장도 오류로 표시한다).
 */
class UiParserXmlCasesTest {
    @SuppressWarnings("unchecked")
    private static Map<String, Object> cases() throws Exception {
        try (InputStream in = UiParserXmlCasesTest.class.getResourceAsStream("/uiml-xml-cases.json")) {
            return (Map<String, Object>) Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** 트리를 비교할 수 있는 글로: 태그, 속성(이름 순), 글(앞뒤 공백 무시), 자식. */
    private static String dump(UiNode n) {
        StringBuilder sb = new StringBuilder("<").append(n.tag());
        new TreeMap<>(n.attributes()).forEach((k, v) -> sb.append(' ').append(k).append("=[").append(v).append(']'));
        sb.append('>').append(n.text() == null ? "" : n.text().trim());
        for (UiNode c : n.children()) sb.append(dump(c));
        return sb.append("</>").toString();
    }

    @Test
    @SuppressWarnings("unchecked")
    void lenientAndStrictFormsReadTheSame() throws Exception {
        for (Object o : (List<Object>) cases().get("ok")) {
            Map<String, Object> c = (Map<String, Object>) o;
            String name = (String) c.get("name");
            assertEquals(dump(UiParser.parse((String) c.get("strict"))), dump(UiParser.parse((String) c.get("lenient"))), name);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void badDocumentsAreRefused() throws Exception {
        for (Object o : (List<Object>) cases().get("bad")) {
            Map<String, Object> c = (Map<String, Object>) o;
            assertThrows(UiParseException.class, () -> UiParser.parse((String) c.get("xml")), (String) c.get("name"));
        }
    }
}
