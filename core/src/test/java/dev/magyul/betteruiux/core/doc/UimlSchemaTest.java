package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import org.junit.jupiter.api.Test;
import org.xml.sax.SAXParseException;

/** docs/schema/uiml.xsd: TagSpecs 와 같은지, 올바른 스키마인지, 기본 제공 화면이 통과하는지. */
class UimlSchemaTest {
    private static final Path FILE = Path.of("../docs/schema/uiml.xsd");

    @Test
    void committedSchemaMatchesTagSpecs() throws Exception {
        String generated = UimlSchema.generate();
        if (Boolean.getBoolean("golden.update") || !Files.exists(FILE)) {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, generated, StandardCharsets.UTF_8);
        }
        assertEquals(Files.readString(FILE, StandardCharsets.UTF_8).replace("\r\n", "\n"), generated,
                "TagSpecs 가 바뀌었다: ./gradlew :core:generateUimlSchema 로 다시 만들고 diff 를 커밋한다");
    }

    private static Schema schema() throws Exception {
        SchemaFactory f = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        return f.newSchema(new StreamSource(new StringReader(UimlSchema.generate())));
    }

    @Test
    void bundledDocumentsValidate() throws Exception {
        Validator v = schema().newValidator();
        Path res = Path.of("../backend-mc26/src/main/resources");
        List<Path> files;
        try (Stream<Path> s = Files.walk(res)) {
            files = s.filter(p -> p.toString().endsWith(".uiml")).sorted().toList();
        }
        List<String> problems = new ArrayList<>();
        for (Path f : files) {
            try {
                v.validate(new StreamSource(f.toFile()));
            } catch (SAXParseException e) {
                problems.add(res.relativize(f) + ":" + e.getLineNumber() + ": " + e.getMessage());
            }
        }
        assertTrue(files.size() > 20);
        assertEquals(List.of(), problems);
    }

    @Test
    void typedAttributesAreChecked() throws Exception {
        Validator v = schema().newValidator();
        v.validate(new StreamSource(new StringReader("<screen><checkbox checked='{=on}'/><slider value='0.5' max='{m}'/>"
                + "<mc-viewer light='flat'/><ui-card title='x'/><label class.low='hp &lt; 6' style.width='{w}' data-x='1'/></screen>")));
        // 작성 검사와 같게: HTML 식 불리언은 속성 이름 값도(결정 D9), container-area·numbering(screen-replace-plan 5.16·8.2), 모든 입력의 required
        v.validate(new StreamSource(new StringReader("<screen><checkbox checked='checked' required='true'/><radio checked=''/>"
                + "<textarea readonly='readonly'/><textfield readonly='true'/><select required=''/>"
                + "<column container-area='true'><item-slot slot='40' numbering='inventory'/><item-grid numbering='menu'/></column></screen>")));
        for (String bad : List.of("<screen><checkbox checked='yes'/></screen>", "<screen><grid columns='three'/></screen>",
                "<screen><mc-viewer light='flatt'/></screen>", "<screen><script src='a' width='3'/></screen>",
                "<screen><toggle checked='on'/></screen>", "<screen><item-slot numbering='player'/></screen>",
                "<screen><panel container-area='yes'/></screen>")) {
            try {
                v.validate(new StreamSource(new StringReader(bad)));
                throw new AssertionError("통과하면 안 된다: " + bad);
            } catch (SAXParseException expected) {
                // 기대한 오류
            }
        }
    }

    /**
     * 결정 D9: 참/거짓 속성은 작성 검사가 경고 없이 받는 값과 XSD 가 받는 값이 같다. 속성 이름 값은 HTML 식 불리언({@link TagSpecs#HTML_FLAGS})만,
     * 대소문자·앞뒤 공백은 둘 다(실행처럼) 가리지 않는다. 전에는 {@code frame="frame"}·{@code checked="TRUE"} 를 작성 검사만 받았다.
     */
    @Test
    void boolValuesAgreeWithLint() throws Exception {
        Validator v = schema().newValidator();
        List<String> mismatch = new ArrayList<>();
        String[][] attrs = {{"checkbox", "checked"}, {"textarea", "readonly"}, {"select", "required"}, {"panel", "container-area"},
                {"button", "enabled"}, {"item-slot", "frame"}, {"slider", "show-value"}};
        for (String[] ta : attrs) {
            TagSpec.AttrSpec a = TagSpecs.get(ta[0]).attr(ta[1]);
            if (a == null) a = TagSpecs.COMMON.get(ta[1]);
            for (String value : List.of("", "true", "false", "True", "FALSE", " true ", "yes", "0", "on", ta[1], ta[1].toUpperCase(), "frame")) {
                boolean lint = UiValidator.problem(a, value) == null;
                boolean xsd;
                try {
                    v.validate(new StreamSource(new StringReader("<screen><" + ta[0] + " " + ta[1] + "='" + value + "'/></screen>")));
                    xsd = true;
                } catch (SAXParseException e) {
                    xsd = false;
                }
                if (lint != xsd) mismatch.add("<" + ta[0] + " " + ta[1] + "='" + value + "'> lint=" + lint + " xsd=" + xsd);
            }
        }
        assertEquals(List.of(), mismatch);
    }

    /**
     * 작성 검사(와 같은 XSD)가 받는 {@code enabled}·{@code visible} 값은 실행도 같은 뜻으로 읽는다: {@code "false"}(공백·대소문자 무시)만 거짓.
     * 전에는 레이아웃과 {@code :disabled} 가 공백을 다듬지 않고 빈 값을 거짓으로 읽어 {@code <button enabled=" true "/>} 가 경고 없이 꺼졌다.
     */
    @Test
    void acceptedBoolValuesReadTheSameAtRuntime() throws Exception {
        List<String> mismatch = new ArrayList<>();
        for (String value : List.of("", "  ", "true", "True", " true ", "false", "FALSE", " false ")) {
            for (String attr : List.of("enabled", "visible")) {
                assertTrue(UiValidator.problem(TagSpecs.COMMON.get(attr), value) == null, attr + "='" + value + "' 는 검사를 통과한다");
            }
            boolean expect = !value.trim().equalsIgnoreCase("false");
            UiDocument d = UiDocument.parse("<screen><button id='b' enabled='" + value + "'/><panel id='p' visible='" + value + "'/></screen>",
                    new dev.magyul.betteruiux.core.layout.FixedMetrics());
            d.layout(200, 100);
            if (d.query("#b").box().enabled() != expect) mismatch.add("enabled='" + value + "' box");
            if ((d.query("button:disabled") == null) != expect) mismatch.add("enabled='" + value + "' :disabled");
            if (d.query("#p").box().visible() != expect) mismatch.add("visible='" + value + "' box");
        }
        assertEquals(List.of(), mismatch);
    }
}
