package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UIML 작성 검사: 모르는 태그·속성, 잘못된 값, 건너뛰는 경우, 기본 제공 화면에 경고가 없는지. */
class UiValidatorTest {
    @TempDir Path dir;

    private static List<UiDiagnostic> check(String xml) throws Exception {
        UiNode root = UiParser.parse(xml);
        List<UiDiagnostic> out = new ArrayList<>();
        UiExpander.expandDiagnostics(root, null, new ArrayList<>());
        UiValidator.validate(root, "t.uiml", xml, out);
        return out;
    }

    private static List<String> messages(String xml) throws Exception {
        return check(xml).stream().map(UiDiagnostic::message).toList();
    }

    @Test
    void unknownTagSuggestsClosestTag() throws Exception {
        List<UiDiagnostic> d = check("<screen>\n  <lable text='a'/>\n</screen>");
        assertEquals(1, d.size());
        assertEquals("알 수 없는 태그 <lable> (<label>을(를) 말씀하신 건가요?)", d.get(0).message());
        assertEquals(2, d.get(0).pos().line());
        assertEquals("t.uiml", d.get(0).pos().file());
        assertTrue(d.get(0).lint());
        assertTrue(d.get(0).frame() != null, "이 문서에 적힌 요소는 코드 프레임이 붙는다");
    }

    @Test
    void unknownTagWithoutCloseNameHasNoHint() throws Exception {
        assertEquals(List.of("알 수 없는 태그 <spaceship>"), messages("<screen><spaceship/></screen>"));
    }

    @Test
    void unknownAttributeSuggestsCssOrTagAttribute() throws Exception {
        assertEquals(List.of("<label>에 알 수 없는 속성 'colour' ('color'을(를) 말씀하신 건가요?)"), messages("<screen><label colour='red'/></screen>"));
        assertEquals(List.of("<slider>에 알 수 없는 속성 'stpe' ('step'을(를) 말씀하신 건가요?)"), messages("<screen><slider stpe='2'/></screen>"));
    }

    @Test
    void cssPropertiesCommonAndPrefixedAttributesAreAccepted() throws Exception {
        assertEquals(List.of(), messages("""
            <screen pause="false">
              <row id="r" class="a b" gap="4" width="fill" height="50%" background="#000000" anchor="top-left" justify="space-between"
                   align="center" tooltip="hi" enabled="true" visible="false" onClick="script:go" data-page="2" aria-label="x"
                   vanilla="kind:list" vanilla-render="true" style="padding: 2">
                <label text="a" font-size="10" Color="red"/>
                <image src="sprite:minecraft:widget/button" uv="0 0 16 16"/>
                <textfield value="" placeholder="이름" maxlength="16" onSubmit="script:send" required=""/>
                <video src="a.mp4" controls="" autoplay="true" loop="false" muted="true" volume="0.5"/>
              </row>
              <link rel="stylesheet" href="a.uicss"/>
              <script src="a.uijs"/>
            </screen>"""));
    }

    @Test
    void badValuesAreReported() throws Exception {
        List<String> m = messages("""
            <screen>
              <checkbox checked="yes"/>
              <grid columns="three"/>
              <slider value="abc"/>
              <mc-viewer light="flatt"/>
              <label anchor="centre"/>
              <row justify="middle"/>
              <label opacity="red"/>
            </screen>""");
        assertEquals(7, m.size(), m.toString());
        assertEquals("<checkbox checked=\"yes\"> - 켜짐으로 읽힙니다. \"false\"로 쓰거나 속성을 빼야만 꺼집니다", m.get(0));
        assertEquals("<grid columns=\"three\"> - 정수여야 합니다", m.get(1));
        assertEquals("<slider value=\"abc\"> - 숫자여야 합니다", m.get(2));
        assertEquals("<mc-viewer light=\"flatt\"> - 'flat'을(를) 말씀하신 건가요? (허용 값: 3d, flat, entity)", m.get(3));
        assertTrue(m.get(4).startsWith("<label anchor=\"centre\"> - "), m.get(4));
        assertTrue(m.get(5).startsWith("<row justify=\"middle\"> - 허용 값: "), m.get(5));
        assertTrue(m.get(6).startsWith("<label opacity=\"red\"> - "), m.get(6));
    }

    /**
     * {@code checked}·{@code readonly} 는 엔진이 HTML 식으로 읽으므로(결정 D9) {@code ""}, true, false, 속성 이름은 경고 없이 받고, 그 밖의 값은
     * "켜진 것으로 읽힌다" 고 알린다({@code checked="no"} 가 체크로 그려지는 것을 미리 알게). 다른 참/거짓 속성은 그대로 "true 또는 false".
     */
    @Test
    void htmlStyleFlagsSayHowOddValuesAreRead() throws Exception {
        assertEquals(List.of(), messages("<screen><checkbox checked=''/><checkbox checked='checked'/><radio checked='FALSE'/>"
                + "<textfield readonly='readonly'/><textfield readonly=''/></screen>"));
        assertEquals(List.of("<toggle checked=\"no\"> - 켜짐으로 읽힙니다. \"false\"로 쓰거나 속성을 빼야만 꺼집니다",
                "<textfield readonly=\"0\"> - 켜짐으로 읽힙니다. \"false\"로 쓰거나 속성을 빼야만 꺼집니다",
                "<checkbox enabled=\"yes\"> - true 또는 false여야 합니다"),
                messages("<screen><toggle checked='no'/><textfield readonly='0'/><checkbox enabled='yes'/></screen>"));
        // required 도 폼·:required 가 HTML 식으로 읽는다. 속성 이름 값은 HTML 식 불리언만(XSD 와 같게): frame="frame" 은 true/false 가 아니다
        assertEquals(List.of(), messages("<screen><form><select name='a' required=''/><checkbox name='b' required='Required'/></form></screen>"));
        assertEquals(List.of("<select required=\"yes\"> - 켜짐으로 읽힙니다. \"false\"로 쓰거나 속성을 빼야만 꺼집니다",
                "<button enabled=\"enabled\"> - true 또는 false여야 합니다", "<item-slot frame=\"frame\"> - true 또는 false여야 합니다"),
                messages("<screen><select required='yes'/><button enabled='enabled'/><item-slot frame='frame'/></screen>"));
    }

    /**
     * screen-replace-plan 5.16·8.2: 위키 컨테이너 예제({@code container-area} 는 어떤 요소에든)와 {@code numbering} 에 경고가 없다.
     * 전에는 {@code container-area} 가 "모르는 속성" 이었다(code-issues 8.3-14).
     */
    @Test
    void containerAreaAndNumberingAreDeclared() throws Exception {
        assertEquals(List.of(), messages("""
            <screen>
              <column class="panel" container-area="true">
                <item-slot slot="0" />
                <item-grid from="9" count="27" columns="9" />
                <player-model scale="30" />
              </column>
              <row container-area="false"><item-slot slot="40" numbering="inventory"/><item-grid from="0" count="9" numbering="menu"/></row>
            </screen>"""));
        assertEquals(List.of("<item-grid numbering=\"inventroy\"> - 'inventory'을(를) 말씀하신 건가요? (허용 값: menu, inventory)",
                "<panel container-area=\"yes\"> - 켜짐으로 읽힙니다. \"false\"로 쓰거나 속성을 빼야만 꺼집니다"),
                messages("<screen><item-grid numbering='inventroy'/><panel container-area='yes'/></screen>"));
        // 컨테이너 화면처럼 HTML 식으로 읽으므로(UiDocument.containerAreas) 빈 값·속성 이름·대소문자 다른 true 도 경고가 없다
        assertEquals(List.of(), messages("<screen><column container-area=''/><row container-area='True'/><stack container-area='container-area'/></screen>"));
    }

    /** code-issues {@code 3.1-required}·{@code 3.1-readonly}: 폼이 검사하는 모든 입력에 required, 입력을 막는 두 글자 칸에 readonly 가 있다. */
    @Test
    void requiredOnEveryFormInputAndReadonlyOnTextInputs() throws Exception {
        StringBuilder xml = new StringBuilder("<screen><form>");
        for (String tag : UiForms.INPUTS) xml.append('<').append(tag).append(" name='x' required='true'/>");
        xml.append("<textarea readonly='readonly'/></form></screen>");
        assertEquals(List.of(), messages(xml.toString()));
        List<String> m = messages("<screen><select readonly='true'/></screen>");         // select 는 readonly 를 읽지 않는다
        assertEquals(1, m.size(), m.toString());
        assertTrue(m.get(0).startsWith("<select>에 알 수 없는 속성 'readonly'"), m.get(0));
    }

    /**
     * code-issues 8.3-6(결정 D10): 실행은 정해진 철자만 읽으므로 선언한 철자나 그 소문자(onClick·onclick)가 아닌 이름을 알린다.
     * CSS 속성 이름은 소문자로 바뀌어 동작하므로 알리지 않는다.
     */
    @Test
    void attributeNameCaseMismatchIsReported() throws Exception {
        assertEquals(List.of(), messages("<screen><button onclick='script:a' onClick='script:b'/><number onchange='script:c' onsubmit='script:d'/>"
                + "<label Color='red' FONT-SIZE='8'/></screen>"));
        assertEquals(List.of("<textfield>의 속성 'maxLength'은(는) 'maxlength'과(와) 표기가 다릅니다. 속성 이름은 대소문자를 구분하니 'maxlength'(으)로 쓰세요",
                "<textfield>의 속성 'readOnly'은(는) 'readonly'과(와) 표기가 다릅니다. 속성 이름은 대소문자를 구분하니 'readonly'(으)로 쓰세요",
                "<button>의 속성 'OnClick'은(는) 'onClick'과(와) 표기가 다릅니다. 속성 이름은 대소문자를 구분하니 'onClick'(으)로 쓰세요"),
                messages("<screen><textfield maxLength='5' readOnly='true'/><button OnClick='script:a'/></screen>"));
    }

    /** code-issues {@code 6-xsd-class-prefix}(결정 D25): 점 표기가 표준이고, 게임이 받는 콜론 표기에는 XML 도구가 거절한다고 알린다. */
    @Test
    void colonPrefixGetsDotFormHint() throws Exception {
        assertEquals(List.of(), messages("<screen><label class.low='hp &lt; 6' style.width='{w}' text='x'/></screen>"));
        assertEquals(List.of("<label>의 속성 'class:low': XML 도구(XSD, IDE)는 여기의 ':'를 선언되지 않은 네임스페이스 접두사로 보고 거부합니다. 같은 뜻인 'class.low'(으)로 쓰세요",
                "<label>의 속성 'style:width': XML 도구(XSD, IDE)는 여기의 ':'를 선언되지 않은 네임스페이스 접두사로 보고 거부합니다. 같은 뜻인 'style.width'(으)로 쓰세요"),
                messages("<screen><label class:low='hp &lt; 6' style:width='{w}' text='x'/></screen>"));
    }

    @Test
    void bindingsAndParametersSkipValueChecks() throws Exception {
        assertEquals(List.of(), messages("""
            <screen>
              <progress value="{player.health}" max="{player.maxHealth}"/>
              <template id="t" on="false"><checkbox checked="${on}"/></template>
              <use template="t" on="true" anything="ok"/>
            </screen>"""));
    }

    @Test
    void sameProblemInRepeatedTemplateIsReportedOnce() throws Exception {
        List<UiDiagnostic> d = check("""
            <screen>
              <template id="t"><lable/></template>
              <use template="t"/><use template="t"/><use template="t"/>
            </screen>""");
        assertEquals(1, d.size(), d.toString());
    }

    @Test
    void modWidgetsWithoutSpecSkipAttributesWithSpecAreChecked() throws Exception {
        java.util.function.Function<UiElement, UiWidget> gauge = el -> null, meter = el -> null;
        UiWidgets.register("test-gauge", gauge);
        UiWidgets.register("test-meter", meter, TagSpec.of("test-meter", TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("level", TagSpec.Type.INT)));
        try {
            assertEquals(List.of(), messages("<screen><test-gauge whatever='1'/><test-meter level='3' width='20'/></screen>"));
            assertEquals(List.of("<test-meter>에 알 수 없는 속성 'levle' ('level'을(를) 말씀하신 건가요?)", "<test-meter level=\"high\"> - 정수여야 합니다"),
                    messages("<screen><test-meter levle='3'/><test-meter level='high'/></screen>"));
        } finally {
            UiWidgets.unregister("test-gauge", gauge);
            UiWidgets.unregister("test-meter", meter);
        }
        assertEquals(List.of("알 수 없는 태그 <test-meter>"), messages("<screen><test-meter/></screen>"));
    }

    /**
     * 결정 D10: 소문자 꼴({@code onclick})을 받는 것은 두 철자를 다 읽는 내장 태그와 공통 속성뿐이다. 모드 위젯은 {@link UiElement#attr} 로
     * 선언한 철자만 읽으므로 {@code maxvalue} 는 무시된다: 알린다. 공통 속성의 소문자({@code onclick})는 모드 위젯에서도 받는다.
     */
    @Test
    void modWidgetCamelCaseAttributeNeedsTheDeclaredSpelling() throws Exception {
        java.util.function.Function<UiElement, UiWidget> gauge = el -> null;
        UiWidgets.register("test-gauge2", gauge, TagSpec.of("test-gauge2", TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("maxValue", TagSpec.Type.NUMBER)));
        try {
            assertEquals(List.of(), messages("<screen><test-gauge2 maxValue='3' onclick='script:a'/></screen>"));
            assertEquals(List.of("<test-gauge2>의 속성 'maxvalue'은(는) 'maxValue'과(와) 표기가 다릅니다. 속성 이름은 대소문자를 구분하니 'maxValue'(으)로 쓰세요"),
                    messages("<screen><test-gauge2 maxvalue='3'/></screen>"));
        } finally {
            UiWidgets.unregister("test-gauge2", gauge);
        }
    }

    @Test
    void metaTagsOnlyTakeTheirOwnAttributes() throws Exception {
        assertEquals(List.of("<script>에 알 수 없는 속성 'width'"), messages("<screen><script src='a.uijs' width='3'/></screen>"));
    }

    @Test
    void loaderReportsLintWarningsButStripHidesThem() throws Exception {
        Files.writeString(dir.resolve("t.uiml"), "<screen>\n<lable/>\n</screen>");
        UiDocument doc = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        List<Diagnostics.Entry> entries = doc.diagnostics();
        assertEquals(1, entries.size());
        assertTrue(entries.get(0).diagnostic().lint());
        assertTrue(doc.warnings().get(0).contains("lable"), "로그에 쓰는 경고 목록에는 남는다");
        assertEquals(List.of(), ErrorOverlay.messages(null, entries), "비개발 모드의 띠에는 보이지 않는다");
    }

    @Test
    void builtinWidgetAttributesAreDescribed() {
        for (String tag : BuiltinWidgets.TAGS) assertTrue(TagSpecs.get(tag) != null, tag);
        assertFalse(TagSpecs.builtins().isEmpty());
    }

    /** 기본 제공 화면(데모, 바닐라 1:1, 설정, 동의 창, API 데모)에는 작성 검사 경고가 없어야 한다. */
    @Test
    void bundledDocumentsHaveNoLintWarnings() throws Exception {
        Path res = Path.of("../backend-mc26/src/main/resources");
        List<Path> files;
        try (Stream<Path> s = Files.walk(res)) {
            files = s.filter(p -> p.toString().endsWith(".uiml")).sorted().toList();
        }
        assertTrue(files.size() > 20, "기본 제공 화면을 찾는다: " + files.size());
        List<String> problems = new ArrayList<>();
        Path packs = res.resolve("uiux");
        dev.magyul.betteruiux.core.doc.source.UiPacks.rescan(null, List.of(new dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot("better_uiux", packs)));
        try {
            for (Path f : files) {
                if (f.startsWith(packs)) {                                   // UI 팩: 게임처럼 팩 위치로 불러 상대 경로(<import>, <link>)를 푼다
                    Path rel = packs.relativize(f);
                    String id = "better_uiux:" + rel.getName(0) + "/" + rel.subpath(1, rel.getNameCount()).toString().replace(java.io.File.separatorChar, '/');
                    if (Files.readString(f).contains("<component")) continue;   // component 파일은 쓰는 쪽에서 펼쳐 검사된다
                    UiDocument d = UiDocumentLoader.load(dev.magyul.betteruiux.core.doc.source.UiPacks.locate(id), new FixedMetrics());
                    for (Diagnostics.Entry e : d.diagnostics()) {
                        if (e.diagnostic().kind() == UiDiagnostic.Kind.XML) problems.add(id + " " + e.diagnostic().pos() + ": " + e.diagnostic().message());
                    }
                    continue;
                }
                String xml = Files.readString(f);
                UiNode root = UiParser.parse(xml);
                UiExpander.expandDiagnostics(root, null, new ArrayList<>());
                List<UiDiagnostic> out = new ArrayList<>();
                UiValidator.validate(root, res.relativize(f).toString(), xml, out);
                for (UiDiagnostic d : out) problems.add(d.pos() + ": " + d.message());
            }
        } finally {
            dev.magyul.betteruiux.core.doc.source.UiPacks.rescan(null, List.of());
        }
        assertEquals(List.of(), problems);
    }
}
