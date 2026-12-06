package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.doc.TagSpec.AttrSpec;
import dev.magyul.betteruiux.core.style.Stylesheet;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * {@link TagSpecs} 로 UIML 의 XSD 스키마를 만든다({@code ./gradlew :core:generateUimlSchema} → {@code docs/schema/uiml.xsd}).
 * IDE(IntelliJ, VS Code 의 XML 확장)가 태그·속성 자동 완성과 값 검사를 하게 하는 용도다.
 *
 * <ul>
 *   <li>자식은 {@code xs:any processContents="lax"}: 알려진 태그는 검사하고, 모드·사용자 정의 태그({@code <ui-card>})는 받는다.</li>
 *   <li>화면 태그는 {@code xs:anyAttribute processContents="skip"}: {@code class:이름 style:속성 data-*} 등을 받는다(오타 검사는 게임 안의 작성 검사가 한다).</li>
 *   <li>참/거짓·수·정해진 값의 속성은 그 값 또는 바인딩({@code {..}}, {@code ${..}}) 을 받는다.</li>
 * </ul>
 */
public final class UimlSchema {
    private UimlSchema() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("usage: UimlSchema <out.xsd>");
        Path out = Path.of(args[0]);
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        Files.writeString(out, generate(), StandardCharsets.UTF_8);
        System.out.println("wrote " + out.toAbsolutePath());
    }

    public static String generate() {
        StringBuilder x = new StringBuilder();
        x.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        x.append("<!-- UIML 스키마. 손으로 고치지 말 것: ./gradlew :core:generateUimlSchema 로 TagSpecs 에서 만든다. -->\n");
        x.append("<!-- XML tools need strict XML: wrap inline <script>/<style> in CDATA and write < and & in test/each/key as &lt; &amp;.\n"
                + "     The game also reads the lenient form. VS Code: \"Make this .uiml valid for XML tools\". -->\n");
        x.append("<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\">\n\n");
        x.append("  <!-- 바인딩·매개변수가 든 값: {이름}, {식}, ${매개변수} -->\n");
        x.append("  <xs:simpleType name=\"binding\"><xs:restriction base=\"xs:string\"><xs:pattern value=\".*\\{.*\\}.*\"/></xs:restriction></xs:simpleType>\n");
        x.append("  <xs:simpleType name=\"bool\"><xs:union memberTypes=\"binding\"><xs:simpleType><xs:restriction base=\"xs:string\">")
                .append("<xs:enumeration value=\"true\"/><xs:enumeration value=\"false\"/><xs:enumeration value=\"\"/></xs:restriction></xs:simpleType>")
                // 실행과 작성 검사처럼 대소문자·앞뒤 공백을 가리지 않는다(True, " false "). 위의 정해진 값은 IDE 자동 완성용이다.
                .append("<xs:simpleType><xs:restriction base=\"xs:string\"><xs:pattern value=\"\\s*(").append(anyCase("true")).append('|')
                .append(anyCase("false")).append(")?\\s*\"/></xs:restriction></xs:simpleType></xs:union></xs:simpleType>\n");
        x.append("  <xs:simpleType name=\"number\"><xs:union memberTypes=\"xs:double binding\"/></xs:simpleType>\n");
        x.append("  <xs:simpleType name=\"int\"><xs:union memberTypes=\"xs:integer binding\"/></xs:simpleType>\n");
        // HTML 식 불리언(결정 D9): 작성 검사처럼 속성 이름 값(checked="checked", 대소문자 무시)도 받는다
        for (String f : new TreeSet<>(TagSpecs.HTML_FLAGS)) {
            x.append("  <xs:simpleType name=\"flag-").append(f).append("\"><xs:union memberTypes=\"bool\"><xs:simpleType><xs:restriction base=\"xs:string\">")
                    .append("<xs:enumeration value=\"").append(f).append("\"/></xs:restriction></xs:simpleType><xs:simpleType><xs:restriction base=\"xs:string\">")
                    .append("<xs:pattern value=\"\\s*").append(anyCase(f)).append("\\s*\"/></xs:restriction></xs:simpleType></xs:union></xs:simpleType>\n");
        }
        x.append('\n');

        // 태그의 속성으로 따로 적은 이름은 CSS 묶음에서 뺀다(같은 요소에 두 번 선언하지 않게).
        Set<String> declared = new TreeSet<>();
        for (AttrSpec a : TagSpecs.COMMON.values()) declared.add(a.name().toLowerCase(Locale.ROOT));
        for (TagSpec s : TagSpecs.builtins()) for (AttrSpec a : s.attrs().values()) declared.add(a.name().toLowerCase(Locale.ROOT));
        x.append("  <!-- 모든 화면 태그가 XML 속성으로 받는 CSS 속성 -->\n");
        x.append("  <xs:attributeGroup name=\"css\">\n");
        for (String p : new TreeSet<>(Stylesheet.KNOWN_PROPS)) {
            if (declared.contains(p)) continue;
            x.append("    <xs:attribute name=\"").append(p).append("\" type=\"xs:string\"/>\n");
        }
        x.append("  </xs:attributeGroup>\n\n");

        for (TagSpec s : TagSpecs.builtins()) element(x, s);
        x.append("</xs:schema>\n");
        return x.toString();
    }

    private static void element(StringBuilder x, TagSpec s) {
        x.append("  <xs:element name=\"").append(s.tag()).append("\">\n");
        x.append("    <xs:complexType mixed=\"true\">\n");
        x.append("      <xs:sequence><xs:any processContents=\"lax\" minOccurs=\"0\" maxOccurs=\"unbounded\"/></xs:sequence>\n");
        Map<String, AttrSpec> attrs = new LinkedHashMap<>();
        for (AttrSpec a : s.attrs().values()) attrs.put(a.name(), a);
        if (s.visual()) for (AttrSpec a : TagSpecs.COMMON.values()) attrs.putIfAbsent(a.name(), a);
        if (!s.openAttrs()) for (AttrSpec a : attrs.values()) attribute(x, a);
        if (s.visual()) x.append("      <xs:attributeGroup ref=\"css\"/>\n");
        if (s.visual() || s.openAttrs()) x.append("      <xs:anyAttribute processContents=\"skip\"/>\n");
        x.append("    </xs:complexType>\n");
        x.append("  </xs:element>\n");
    }

    /** 대소문자를 가리지 않는 XSD 정규식 조각: {@code true} → {@code [tT][rR][uU][eE]}. 글자가 아닌 것({@code -})은 그대로 둔다. */
    private static String anyCase(String word) {
        StringBuilder b = new StringBuilder();
        for (char c : word.toCharArray()) {
            if (Character.isLetter(c)) b.append('[').append(Character.toLowerCase(c)).append(Character.toUpperCase(c)).append(']');
            else if (".+*?()[]{}|\\^$".indexOf(c) >= 0) b.append('\\').append(c);   // 정규식 글자는 글자 그대로 맞게
            else b.append(c);
        }
        return b.toString();
    }

    private static void attribute(StringBuilder x, AttrSpec a) {
        x.append("      <xs:attribute name=\"").append(a.name()).append('"');
        switch (a.type()) {
            case BOOL -> {
                x.append(" type=\"").append(TagSpecs.HTML_FLAGS.contains(a.name()) ? "flag-" + a.name() : "bool").append("\"/>\n");
            }
            case NUMBER -> x.append(" type=\"number\"/>\n");
            case INT -> x.append(" type=\"int\"/>\n");
            case ENUM -> {
                x.append(">\n        <xs:simpleType><xs:union memberTypes=\"binding\"><xs:simpleType><xs:restriction base=\"xs:string\">");
                for (String v : a.values()) x.append("<xs:enumeration value=\"").append(v).append("\"/>");
                // 작성 검사처럼 대소문자·앞뒤 공백을 가리지 않고 CSS 전역 키워드와 var(...) 도 받는다(code-issues 8.15-5). 위의 정해진 값은 IDE 자동 완성용이다
                StringBuilder alts = new StringBuilder();
                for (String v : a.values()) alts.append(alts.isEmpty() ? "" : "|").append(anyCase(v));
                for (String g : List.of("inherit", "initial", "unset", "revert")) alts.append('|').append(anyCase(g));
                alts.append("|var\\(.*\\)");
                x.append("</xs:restriction></xs:simpleType><xs:simpleType><xs:restriction base=\"xs:string\"><xs:pattern value=\"\\s*(")
                        .append(alts).append(")\\s*\"/></xs:restriction></xs:simpleType></xs:union></xs:simpleType>\n      </xs:attribute>\n");
            }
            default -> x.append(" type=\"xs:string\"/>\n");
        }
    }
}
