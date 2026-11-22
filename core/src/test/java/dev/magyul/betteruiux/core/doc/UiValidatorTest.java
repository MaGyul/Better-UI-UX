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
        assertEquals("알 수 없는 태그 <lable> (혹시 <label>?)", d.get(0).message());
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
        assertEquals(List.of("<label> 의 알 수 없는 속성 'colour' (혹시 'color'?)"), messages("<screen><label colour='red'/></screen>"));
        assertEquals(List.of("<slider> 의 알 수 없는 속성 'stpe' (혹시 'step'?)"), messages("<screen><slider stpe='2'/></screen>"));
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
        assertEquals("<checkbox checked=\"yes\"> - 켜진 것으로 읽힙니다: \"false\" 이거나 속성이 없을 때만 꺼집니다", m.get(0));
        assertEquals("<grid columns=\"three\"> - 정수여야 합니다", m.get(1));
        assertEquals("<slider value=\"abc\"> - 숫자여야 합니다", m.get(2));
        assertEquals("<mc-viewer light=\"flatt\"> - 혹시 'flat'? (가능한 값: 3d, flat, entity)", m.get(3));
        assertTrue(m.get(4).startsWith("<label anchor=\"centre\"> - "), m.get(4));
        assertTrue(m.get(5).startsWith("<row justify=\"middle\"> - 가능한 값: "), m.get(5));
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
        assertEquals(List.of("<toggle checked=\"no\"> - 켜진 것으로 읽힙니다: \"false\" 이거나 속성이 없을 때만 꺼집니다",
                "<textfield readonly=\"0\"> - 켜진 것으로 읽힙니다: \"false\" 이거나 속성이 없을 때만 꺼집니다",
                "<checkbox enabled=\"yes\"> - true 또는 false 여야 합니다"),
                messages("<screen><toggle checked='no'/><textfield readonly='0'/><checkbox enabled='yes'/></screen>"));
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
            assertEquals(List.of("<test-meter> 의 알 수 없는 속성 'levle' (혹시 'level'?)", "<test-meter level=\"high\"> - 정수여야 합니다"),
                    messages("<screen><test-meter levle='3'/><test-meter level='high'/></screen>"));
        } finally {
            UiWidgets.unregister("test-gauge", gauge);
            UiWidgets.unregister("test-meter", meter);
        }
        assertEquals(List.of("알 수 없는 태그 <test-meter>"), messages("<screen><test-meter/></screen>"));
    }

    @Test
    void metaTagsOnlyTakeTheirOwnAttributes() throws Exception {
        assertEquals(List.of("<script> 의 알 수 없는 속성 'width'"), messages("<screen><script src='a.uijs' width='3'/></screen>"));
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
