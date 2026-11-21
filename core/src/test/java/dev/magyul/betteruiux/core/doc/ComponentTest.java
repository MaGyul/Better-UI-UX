package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 이름 있는 slot 과 {@code <import>} 로 만드는 사용자 정의 태그. */
class ComponentTest {
    @TempDir Path dir;

    private void write(String name, String content) throws Exception {
        Path p = dir.resolve(name);
        Files.createDirectories(p.getParent());
        Files.writeString(p, content);
    }

    private UiDocument load(String id) throws Exception {
        UiDocument d = UiDocumentLoader.load(dir, id, new FixedMetrics());
        d.layout(300, 200);
        return d;
    }

    private static List<String> labels(UiDocument d) {
        List<String> out = new ArrayList<>();
        for (UiElement e : d.queryAll("label")) out.add(d.interpolate(e.attr("text")));
        return out;
    }

    private static List<String> messages(UiDocument d) {
        return d.diagnostics().stream().map(Diagnostics.Entry::diagnostic).map(x -> x.message()).toList();
    }

    @Test
    void namedSlotsRouteChildrenByName() throws Exception {
        UiDocument d = UiDocument.parse("""
            <screen>
              <template id="card"><column class="card">
                <row class="head"><slot name="header"><label text="기본 머리"/></slot></row>
                <column class="body"><slot/></column>
                <row class="foot"><slot name="footer"/></row>
              </column></template>
              <use template="card">
                <label slot="footer" text="F"/>
                <label text="B1"/>
                <item-slot slot="0"/>
                <label text="B2"/>
              </use>
            </screen>""", new FixedMetrics());
        d.layout(300, 200);
        assertEquals(List.of("기본 머리", "B1", "B2", "F"), labels(d), "머리글은 비어서 기본 내용, 바닥글은 이름으로");
        assertNotNull(d.query(".foot > label"));
        assertNull(d.query(".foot > label").attr("slot"), "옮긴 뒤에는 slot 속성을 뗀다");
        assertEquals("0", d.query(".body > item-slot").attr("slot"), "그런 이름의 slot 이 없으면 보통 속성(item-slot 의 번호)");
    }

    @Test
    void importedComponentBecomesATag() throws Exception {
        write("card.uiml", """
            <component title="제목 없음" required="body">
              <style>.card { padding: 2; } .card .title { color: #FFAA00; }</style>
              <column class="card">
                <label class="title" text="${title}"/>
                <label text="${body}"/>
                <row class="foot"><slot name="footer"><label text="(없음)"/></slot></row>
              </column>
            </component>""");
        write("shop.uiml", """
            <screen>
              <import src="card.uiml" as="ui-card"/>
              <ui-card id="a" class="wide" title="상점" body="사과">
                <label slot="footer" text="구매"/>
              </ui-card>
              <ui-card body="배"/>
            </screen>""");
        UiDocument d = load("shop");
        assertEquals(List.of("상점", "사과", "구매", "제목 없음", "배", "(없음)"), labels(d), messages(d).toString());
        UiElement a = d.query("#a");
        assertNotNull(a, "쓰는 쪽의 id 가 뿌리 요소로");
        assertEquals("card wide", a.attr("class"));
        assertEquals("#FFAA00", a.query(".title").style("color"), "component 의 <style> 이 문서에 들어간다");
        assertEquals(List.of(), messages(d));
    }

    @Test
    void componentsCanUseOtherComponentsAndStylesAreAddedOnce() throws Exception {
        write("badge.uiml", "<component text='?'><style>.badge { color: #00FF00; }</style><label class='badge' text='[${text}]'/></component>");
        write("row.uiml", "<component name=''><import src='badge.uiml' as='ui-badge'/><row class='r'><label text='${name}'/><ui-badge text='${name}'/></row></component>");
        write("list.uiml", "<screen><import src='row.uiml' as='ui-row'/><ui-row name='a'/><ui-row name='b'/></screen>");
        UiDocument d = load("list");
        assertEquals(List.of("a", "[a]", "b", "[b]"), labels(d));
        long styles = d.rootNode().children().stream().filter(n -> n.tag().equals("style")).count();
        assertEquals(1, styles, "같은 파일의 스타일은 한 번");
    }

    @Test
    void problemsAreReported() throws Exception {
        write("c.uiml", "<component required='body'><label text='${body}'/></component>");
        write("notcomp.uiml", "<fragment><label/></fragment>");
        write("bad.uiml", """
            <screen>
              <import src="c.uiml" as="card"/>
              <import src="notcomp.uiml" as="ui-x"/>
              <import src="missing.uiml" as="ui-m"/>
              <import src="c.uiml" as="ui-c"/>
              <ui-c titel="x"/>
            </screen>""");
        UiDocument d = load("bad");
        List<String> m = messages(d);
        assertTrue(m.stream().anyMatch(s -> s.contains("as=\"card\"") && s.contains("'-'")), m.toString());
        assertTrue(m.stream().anyMatch(s -> s.contains("notcomp.uiml") && s.contains("<component>")), m.toString());
        assertTrue(m.stream().anyMatch(s -> s.contains("missing")), m.toString());
        assertTrue(m.stream().anyMatch(s -> s.contains("'body'")), "필수 매개변수: " + m);
        assertTrue(m.stream().anyMatch(s -> s.contains("'titel'")), "선언하지 않은 매개변수: " + m);
    }

    @Test
    void importCycleIsStopped() throws Exception {
        write("a.uiml", "<component><import src='b.uiml' as='ui-b'/><ui-b/></component>");
        write("b.uiml", "<component><import src='a.uiml' as='ui-a'/><ui-a/></component>");
        write("main.uiml", "<screen><import src='a.uiml' as='ui-a'/><ui-a/></screen>");
        UiDocument d = load("main");
        assertTrue(messages(d).stream().anyMatch(s -> s.contains("a.uiml")), messages(d).toString());
    }

    @Test
    void selfRecursiveComponentStopsAtTheNodeBudget() throws Exception {
        write("boom.uiml", "<component><column>" + "<ui-boom/>".repeat(10) + "</column></component>");
        write("main.uiml", "<screen><import src='boom.uiml' as='ui-boom'/><ui-boom/><label id='alive' text='ok'/></screen>");
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> load("main"));
        String budget = I18n.tr("better_uiux.doc.expand_too_many_nodes", UiExpander.MAX_NODES);
        assertTrue(messages(d).stream().anyMatch(s -> s.contains(budget)), messages(d).toString());
        assertTrue(d.queryAll("column").size() <= UiExpander.MAX_NODES, "펼친 노드는 예산 안: " + d.queryAll("column").size());
        assertNull(d.query("ui-boom"), "펼치지 못한 태그는 지운다");
        assertNotNull(d.query("#alive"));
    }

    /**
     * UI 팩의 하위 폴더 component 가 옆 파일의 component 를 불러오고, 옆의 시트를 {@code @import} 한다.
     * 루트에 같은 이름의 파일을 두어, 본 문서 기준으로 잘못 찾으면 틀린 값이 나오게 한다.
     */
    @Test
    void packComponentsInASubFolderImportTheirNeighbours() throws Exception {
        Path pack = dir.resolve("uiuxpacks").resolve("test");
        write("uiuxpacks/test/manifest.json", "{\"format\": 1, \"name\": \"Test\"}");
        write("uiuxpacks/test/sub/badge.uiml", "<component text='?'><style>@import \"badge.uicss\";</style><label class='badge' text='[${text}]'/></component>");
        write("uiuxpacks/test/sub/badge.uicss", ".badge { color: #00FF00; }");
        write("uiuxpacks/test/sub/row.uiml", "<component name=''><import src='badge.uiml' as='ui-badge'/><row class='r'><label text='${name}'/><ui-badge text='${name}'/></row></component>");
        write("uiuxpacks/test/sub/more.uiml", "<fragment><import src='row' as='ui-row'/><ui-row name='c'/></fragment>");   // include 로 들어오는 조각의 import
        write("uiuxpacks/test/badge.uicss", ".badge { color: #FF0000; }");                                                 // 본 문서 옆의 엉뚱한 시트
        write("uiuxpacks/test/index.uiml", "<screen><import src='sub/row.uiml' as='ui-row'/><ui-row name='a'/><include src='sub/more'/></screen>");
        try {
            List<String> problems = UiPacks.rescan(pack.getParent(), List.of());
            assertTrue(problems.isEmpty(), problems.toString());
            UiDocument d = UiDocumentLoader.load(UiPacks.locate("packs:test"), new FixedMetrics());
            d.layout(300, 200);
            assertEquals(List.of(), messages(d), "component 안의 import 와 @import 는 그 파일 기준");
            assertEquals(List.of("a", "[a]", "c", "[c]"), labels(d));
            assertEquals("#00FF00", d.query(".badge").style("color"));
        } finally {
            UiPacks.rescan(null, List.of());
        }
    }

    /**
     * 의존 팩의 조각: app → lib(app 의 dependencies) → base(lib 의 dependencies 에만 있다). base 의 조각·component 가 옆 파일을
     * import·{@code @import} 해도, lib 의 조각이 {@code packs:base/..} 를 import 해도 그 조각 파일 기준(그 팩의 dependencies)으로 푼다.
     * 본 문서(app) 기준으로 풀면 base 를 선언하지 않았으므로 "찾을 수 없음"이 된다.
     */
    @Test
    void dependencyPackFragmentsImportFromTheirOwnPack() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        write("uiuxpacks/app/manifest.json", "{\"format\": 1, \"name\": \"App\", \"dependencies\": [\"packs:lib\"]}");
        write("uiuxpacks/lib/manifest.json", "{\"format\": 1, \"name\": \"Lib\", \"dependencies\": [\"packs:base\"]}");
        write("uiuxpacks/base/manifest.json", "{\"format\": 1, \"name\": \"Base\"}");
        write("uiuxpacks/base/sub/badge.uiml", "<component text='?'><style scoped='true'>@import \"badge.uicss\"; label { width: 33; }</style><label class='badge' text='[${text}]'/></component>");
        write("uiuxpacks/base/sub/badge.uicss", ".badge { color: #00FF00; }");
        write("uiuxpacks/base/sub/card.uiml", "<fragment><import src='badge' as='ui-badge'/><ui-badge text='card'/></fragment>");
        write("uiuxpacks/lib/frag.uiml", "<fragment><import src='packs:base/sub/badge' as='ui-tag'/><ui-tag text='lib'/><include src='packs:base/sub/card'/></fragment>");
        write("uiuxpacks/app/index.uiml", "<screen><include src='packs:lib/frag'/></screen>");
        try {
            List<String> problems = UiPacks.rescan(packs, List.of());
            assertTrue(problems.isEmpty(), problems.toString());
            UiDocument d = UiDocumentLoader.load(UiPacks.locate("packs:app"), new FixedMetrics());
            d.layout(300, 200);
            assertEquals(List.of(), messages(d), "의존 팩 조각의 import 와 @import 는 그 조각 파일 기준");
            assertEquals(List.of("[lib]", "[card]"), labels(d));
            assertEquals("#00FF00", d.query(".badge").style("color"), "<style scoped> 의 @import");
            assertEquals("33", d.query(".badge").style("width"), "scoped 규칙도 그대로");
        } finally {
            UiPacks.rescan(null, List.of());
        }
    }
}
