package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiExpanderTest {
    @TempDir Path dir;

    private UiDocument load(String id) throws Exception {
        UiDocument d = UiDocumentLoader.load(dir, id, new FixedMetrics());
        d.layout(200, 100);
        return d;
    }

    private void write(String name, String content) throws Exception {
        Files.writeString(dir.resolve(name), content);
    }

    // ---- template / use ----

    @Test
    void useClonesTemplateWithParametersAndDefaults() throws Exception {
        UiDocument d = UiDocument.parse("""
            <screen>
              <template id="item" text="기본" tint="#111">
                <label class="${cls:row}" text="${text}-${tint}"/>
              </template>
              <column>
                <use template="item" text="A"/>
                <use template="item" text="B" tint="#222" cls="hot"/>
              </column>
            </screen>""", new FixedMetrics());
        List<UiElement> labels = d.queryAll("label");
        assertEquals(2, labels.size());
        assertEquals("A-#111", labels.get(0).attr("text"));
        assertEquals("row", labels.get(0).attr("class"));
        assertEquals("B-#222", labels.get(1).attr("text"));
        assertEquals("hot", labels.get(1).attr("class"));
        assertNull(d.query("template"), "template 정의는 문서에서 사라진다");
        assertNull(d.query("use"));
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
    }

    @Test
    void slotsReceiveUseChildrenOrFallbackToDefaultContent() throws Exception {
        UiDocument d = UiDocument.parse("""
            <screen>
              <template id="card">
                <panel class="card"><label class="head" text="${title}"/><slot><label class="empty" text="(비어 있음)"/></slot></panel>
              </template>
              <use template="card" title="One"><label class="body" text="내용"/></use>
              <use template="card" title="Two"/>
            </screen>""", new FixedMetrics());
        List<UiElement> cards = d.queryAll(".card");
        assertEquals(2, cards.size());
        assertNotNull(cards.get(0).query(".body"));
        assertNull(cards.get(0).query(".empty"));
        assertNotNull(cards.get(1).query(".empty"), "내용이 없으면 slot 기본 내용");
    }

    @Test
    void nestedTemplatesExpandAndRecursionIsStopped() throws Exception {
        UiDocument ok = UiDocument.parse("""
            <screen>
              <template id="inner"><label text="in"/></template>
              <template id="outer"><panel><use template="inner"/></panel></template>
              <use template="outer"/>
            </screen>""", new FixedMetrics());
        assertEquals(1, ok.queryAll("label").size());
        assertTrue(ok.warnings().isEmpty());

        UiDocument loop = UiDocument.parse("""
            <screen>
              <template id="a"><use template="a"/></template>
              <use template="a"/>
            </screen>""", new FixedMetrics());
        assertTrue(loop.warnings().stream().anyMatch(w -> w.contains("깊게")), loop.warnings().toString());
        assertNull(loop.query("use"));
    }

    @Test
    void unknownTemplateAndMissingParameterBecomeWarnings() throws Exception {
        UiDocument d = UiDocument.parse("""
            <screen>
              <template id="t"><label text="[${must}]"/></template>
              <use template="nope"/>
              <use template="t"/>
              <use template="t"/>
            </screen>""", new FixedMetrics());
        assertEquals(2, d.queryAll("label").size(), "알 수 없는 템플릿만 빠지고 나머지는 표시");
        assertEquals("[]", d.queryAll("label").get(0).attr("text"));
        assertEquals(1, d.warnings().stream().filter(w -> w.contains("nope")).count());
        assertEquals(1, d.warnings().stream().filter(w -> w.contains("must")).count(), "같은 누락은 한 번만 보고");
    }

    // ---- include ----

    @Test
    void includeSplicesFragmentChildrenAndPassesParameters() throws Exception {
        write("card.uiml", """
            <fragment>
              <link rel="style" href="card.uicss"/>
              <panel class="card"><label text="${title:untitled}"/><slot/></panel>
            </fragment>""");
        write("card.uicss", ".card { background: #112233FF }");
        write("main.uiml", """
            <screen>
              <include src="card" title="Hello"><label id="extra" text="x"/></include>
              <include src="card.uiml"/>
            </screen>""");
        UiDocument d = load("main");
        List<UiElement> cards = d.queryAll(".card");
        assertEquals(2, cards.size());
        assertEquals("Hello", cards.get(0).query("label").attr("text"));
        assertNotNull(d.query("#extra"), "include 의 자식은 slot 으로 들어간다");
        assertEquals("untitled", cards.get(1).query("label").attr("text"), "기본값");
        assertEquals("#112233FF", cards.get(0).style("background"), "include 된 파일의 link 스타일도 적용");
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
    }

    @Test
    void includeOfNonFragmentRootInsertsRootItselfAndTemplatesSpanFiles() throws Exception {
        write("parts.uiml", """
            <fragment>
              <template id="btn"><button text="${t}"/></template>
            </fragment>""");
        write("one.uiml", "<label id='one' text='1'/>");
        write("main.uiml", """
            <screen>
              <include src="parts"/>
              <include src="one"/>
              <use template="btn" t="OK"/>
            </screen>""");
        UiDocument d = load("main");
        assertEquals("1", d.query("#one").attr("text"));
        assertEquals("OK", d.query("button").attr("text"), "다른 파일에서 정의한 template 도 쓸 수 있다");
    }

    @Test
    void includeProblemsAreWarningsNotErrors() throws Exception {
        write("a.uiml", "<fragment><include src='b'/><label text='a'/></fragment>");
        write("b.uiml", "<fragment><include src='a'/><label text='b'/></fragment>");
        write("broken.uiml", "<fragment>\n<column>\n</fragment>");
        write("main.uiml", """
            <screen>
              <include src="a"/>
              <include src="missing"/>
              <include src="broken"/>
              <include src="../escape"/>
              <include/>
              <label id="alive" text="still here"/>
            </screen>""");
        UiDocument d = load("main");
        assertNotNull(d.query("#alive"));
        String w = d.warnings().toString();
        assertTrue(w.contains("순환"), w);
        assertTrue(w.contains("missing"), w);
        assertTrue(w.contains("broken") && w.contains("XML 오류"), w);
        assertTrue(w.contains("../escape"), w);
        assertTrue(w.contains("src 속성이 없습니다"), w);
        assertEquals(2, d.queryAll("label").stream().filter(l -> !"alive".equals(l.id())).count(),
                "순환 직전까지는 펼쳐진다(a, b 한 번씩)");
    }

    @Test
    void expandedDocumentIsLaidOutAndHotReloadsThroughLoader() throws Exception {
        write("row.uiml", "<fragment><button id='b' text='${t}' width='40' height='10'/></fragment>");
        write("main.uiml", "<screen><column><include src='row' t='A'/><include src='row' t='B'/></column></screen>");
        UiDocument d = load("main");
        assertEquals(10, d.queryAll("button").get(1).y() - d.queryAll("button").get(0).y(), "두 버튼이 세로로 배치");
        write("row.uiml", "<fragment><button text='${t}!' width='40' height='20'/></fragment>");
        UiDocument again = load("main");
        assertEquals("A!", again.queryAll("button").get(0).attr("text"));
        assertEquals(20, again.queryAll("button").get(1).y() - again.queryAll("button").get(0).y());
    }

    @Test
    void includeGivenAsSlotContentOfAnotherIncludeIsExpanded() throws Exception {
        write("card.uiml", "<fragment><panel class='card'><slot/></panel></fragment>");
        write("btn.uiml", "<fragment><button text='${t:B}'/></fragment>");
        write("main.uiml", "<screen><include src='card'><include src='btn' t='OK'/></include></screen>");
        UiDocument d = load("main");
        assertNotNull(d.query(".card > button"), "슬롯 내용으로 준 include 도 펼쳐진다");
        assertEquals("OK", d.query(".card > button").attr("text"));
        assertNull(d.query("include"));
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
    }

    @Test
    void includeGivenAsNamedSlotContentGoesToThatSlot() throws Exception {
        write("card.uiml", "<fragment><panel class='card'><slot/><row class='footer'><slot name='footer'/></row></panel></fragment>");
        write("box.uiml", "<component><panel class='box'><slot/><row class='footer'><slot name='footer'/></row></panel></component>");
        write("btn.uiml", "<fragment><button text='OK'/></fragment>");
        write("main.uiml", """
            <screen>
              <import src='box' as='ui-box'/>
              <template id='tpl'><panel class='tpl'><slot/><row class='footer'><slot name='footer'/></row></panel></template>
              <include src='card'><include src='btn' slot='footer'/><label text='body'/></include>
              <use template='tpl'><include src='btn' slot='footer'/></use>
              <ui-box><include src='btn' slot='footer'/></ui-box>
            </screen>""");
        UiDocument d = load("main");
        for (String host : List.of(".card", ".tpl", ".box")) {
            assertNotNull(d.query(host + " > .footer > button"), host + ": slot 이름을 준 include 는 그 slot 으로 간다");
            assertNull(d.query(host + " > button"), host + ": 이름 없는 slot 으로 가지 않는다");
            assertNull(d.query(host + " button").attr("slot"), "보낸 뒤 slot 속성은 지운다");
        }
        assertNotNull(d.query(".card > label"));
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
    }

    @Test
    void includeKeepsScriptTemplateLiteralsButSubstitutesStyle() throws Exception {
        write("hp.uiml", """
            <fragment>
              <style>.hp { color: ${color}; }</style>
              <label class="hp" text="${hp}"/>
              <script>const s = `HP ${hp} / ${max}`;</script>
            </fragment>""");
        UiNode root = UiParser.parse("<screen><include src='hp' hp='5' color='#FF0000FF'/></screen>");
        List<String> w = new ArrayList<>();
        UiExpander.expand(root, dir, w);
        UiNode script = root.children().stream().filter(n -> n.tag().equals("script")).findFirst().orElseThrow();
        UiNode style = root.children().stream().filter(n -> n.tag().equals("style")).findFirst().orElseThrow();
        assertEquals("const s = `HP ${hp} / ${max}`;", script.text().trim(), "script 본문의 ${} 는 JS 템플릿 리터럴");
        assertTrue(style.text().contains("#FF0000FF"), "style 본문은 매개변수를 치환한다: " + style.text());
        assertEquals("5", root.children().stream().filter(n -> n.tag().equals("label")).findFirst().orElseThrow().attr("text"));
        assertTrue(w.isEmpty(), w.toString());
    }

    // ---- 노드 예산 ----

    private static boolean budgetWarned(List<String> warnings) {
        String msg = I18n.tr("better_uiux.doc.expand_too_many_nodes", UiExpander.MAX_NODES);
        return warnings.stream().anyMatch(w -> w.contains(msg));
    }

    @Test
    void selfRecursiveTemplateStopsAtTheNodeBudget() {
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> UiDocument.parse(
                "<screen><template id='a'><panel>" + "<use template='a'/>".repeat(10) + "</panel></template>"
                + "<use template='a'/><label id='alive' text='ok'/></screen>", new FixedMetrics()));
        assertTrue(budgetWarned(d.warnings()), d.warnings().toString());
        assertTrue(d.queryAll("panel").size() <= UiExpander.MAX_NODES, "펼친 노드는 예산 안: " + d.queryAll("panel").size());
        assertTrue(d.queryAll("panel").size() >= UiExpander.MAX_NODES / 20, "예산을 다 쓰기 전에 멈추지 않는다: " + d.queryAll("panel").size());
        assertNull(d.query("use"), "펼치지 못한 use 는 지운다");
        assertNotNull(d.query("#alive"));
    }

    @Test
    void includeFanOutAcrossFilesStopsAtTheNodeBudget() throws Exception {
        for (int i = 1; i < 8; i++) write("a" + i + ".uiml", "<fragment>" + ("<include src='a" + (i + 1) + "'/>").repeat(10) + "</fragment>");
        write("a8.uiml", "<fragment><label text='x'/></fragment>");
        write("main.uiml", "<screen><include src='a1'/><label id='alive' text='ok'/></screen>");
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> load("main"));
        assertTrue(budgetWarned(d.warnings()), d.warnings().toString());
        int labels = d.queryAll("label").size();
        assertTrue(labels <= UiExpander.MAX_NODES, "펼친 노드는 예산 안: " + labels);
        assertTrue(labels >= UiExpander.MAX_NODES / 10, "예산을 다 쓰기 전에 멈추지 않는다: " + labels);
        assertNull(d.query("include"));
        assertNotNull(d.query("#alive"));
    }

    @Test
    void slottedIncludeSurvivesWhenItsSlotContentUsesUpTheBudget() throws Exception {
        // 슬롯 내용 안의 include 가 예산을 다 써도, 이미 불러온 바깥 include 와 작성자의 내용은 남는다(옮기기는 새 노드가 아니다)
        for (int i = 1; i < 8; i++) write("a" + i + ".uiml", "<fragment>" + ("<include src='a" + (i + 1) + "'/>").repeat(10) + "</fragment>");
        write("a8.uiml", "<fragment><label text='x'/></fragment>");
        write("card.uiml", "<fragment><panel class='card'><slot/></panel></fragment>");
        write("main.uiml", "<screen><include src='card'><include src='a1'/><label id='mine' text='kept'/></include></screen>");
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> load("main"));
        assertTrue(budgetWarned(d.warnings()), d.warnings().toString());
        assertNotNull(d.query(".card > #mine"), "예산이 떨어진 뒤에도 슬롯으로 옮기는 내용은 버리지 않는다");
    }

    @Test
    void nestedIncludesAndSlotContentAreChargedOnce() throws Exception {
        // 실제로 쓸 만한 문서: layout → panel → content(3,400개) 의 include 사슬과, slot 내용으로 준 include. 예산의 절반도 안 된다.
        write("layout.uiml", "<fragment><column class='layout'><include src='panel'/><slot/></column></fragment>");
        write("panel.uiml", "<fragment><panel class='panel'><include src='content'/></panel></fragment>");
        write("content.uiml", "<fragment>" + "<label text='x'/>".repeat(3400) + "</fragment>");
        write("card.uiml", "<fragment><panel class='card'><slot/><row class='footer'><slot name='footer'/></row></panel></fragment>");
        write("list.uiml", "<fragment>" + "<button text='y'/>".repeat(1000) + "</fragment>");
        write("main.uiml", "<screen><include src='layout'><include src='card'><include src='list' slot='footer'/></include></include></screen>");
        UiDocument d = load("main");
        assertTrue(d.warnings().isEmpty(), "이미 센 노드를 바깥 include 에서 다시 세지 않는다: " + d.warnings());
        assertEquals(3400, d.queryAll(".layout > .panel > label").size());
        assertEquals(1000, d.queryAll(".layout > .card > .footer > button").size());
    }

    @Test
    void failingIncludesCostBudget() throws Exception {
        // 찾지 못하는 include 와 순환 include 도 자리마다 예산을 쓴다: 실패한 펼치기가 끝없이 일을 늘리지 못한다
        for (String bad : List.of("nope", "a1")) {
            write("a1.uiml", "<fragment>" + "<include src='a2'/>".repeat(150) + "</fragment>");
            write("a2.uiml", "<fragment>" + ("<include src='" + bad + "'/>").repeat(150) + "</fragment>");
            write("main.uiml", "<screen><include src='a1'/><label id='alive' text='ok'/></screen>");
            UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> load("main"));
            assertTrue(budgetWarned(d.warnings()), bad + ": " + d.warnings().size());
            assertTrue(d.warnings().size() <= UiExpander.MAX_NODES, bad + ": 경고 수도 예산 안: " + d.warnings().size());
            assertNotNull(d.query("#alive"));
        }
        UiDocument d = UiDocument.parse("<screen>" + "<include/>".repeat(UiExpander.MAX_NODES + 5) + "</screen>", new FixedMetrics());
        assertTrue(budgetWarned(d.warnings()), "src 없는 include 도 1을 쓴다: " + d.warnings().size());
    }

    @Test
    void usesInsideDiscardedOrMovedSlotContentAreChargedOnce() throws Exception {
        // slot 이 없는 template: 안의 use 는 버려진다. 버려진 것은 펼치지 않으므로 예산을 쓰지 않는다
        UiDocument d = UiDocument.parse("<screen><template id='row'><row/></template>"
                + "<template id='big'><panel>" + "<label text='x'/>".repeat(300) + "</panel></template>"
                + "<use template='row'><use template='big'/></use>".repeat(40) + "</screen>", new FixedMetrics());
        assertTrue(d.warnings().isEmpty(), "버려진 use 는 세지 않는다: " + d.warnings());
        assertEquals(40, d.queryAll("row").size());
        assertNull(d.query("label"));
        // slot 내용으로 준 use: 옮겨진 원본을 한 번만 펼친다(버린 원본과 복사본을 두 번 세지 않는다)
        d = UiDocument.parse("<screen><template id='row'><row><slot/></row></template>"
                + "<template id='cell'><panel>" + "<label text='x'/>".repeat(150) + "</panel></template>"
                + "<use template='row'><use template='cell'/></use>".repeat(40) + "</screen>", new FixedMetrics());
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
        assertEquals(40 * 150, d.queryAll("row > panel > label").size());
    }

    @Test
    void usesPastTheBudgetDoNotRecountTheBody() throws Exception {
        // 틀이 크고(50,500 노드: 첫 자리에서 바로 예산을 넘는다) 쓰는 자리가 많다(50,000). 예산이 떨어진 뒤의 자리는 틀을 다시 세지 않는다
        String body = ("<q>" + "<p/>".repeat(100) + "</q>").repeat(500);
        String uses = ("<g>" + "<use template='t'/>".repeat(100) + "</g>").repeat(500);
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> UiDocument.parse(
                "<screen><template id='t'>" + body + "</template>" + uses + "<label id='alive' text='ok'/></screen>", new FixedMetrics()));
        assertTrue(budgetWarned(d.warnings()), d.warnings().toString());
        assertNull(d.query("use"));
        assertNotNull(d.query("#alive"));
        // component 도 같다(틀 202,000 노드, 자리 10,000)
        write("big.uiml", "<component>" + body.repeat(4) + "</component>");
        write("main.uiml", "<screen><import src='big' as='x-big'/>" + ("<g>" + "<x-big/>".repeat(100) + "</g>").repeat(100)
                + "<label id='alive' text='ok'/></screen>");
        UiDocument c = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> load("main"));
        assertTrue(budgetWarned(c.warnings()), c.warnings().toString());
        assertNull(c.query("x-big"));
        assertNotNull(c.query("#alive"));
    }

    private static boolean textBudgetWarned(List<String> warnings) {
        String msg = I18n.tr("better_uiux.doc.expand_too_many_chars", UiExpander.MAX_CHARS);
        return warnings.stream().anyMatch(w -> w.contains(msg));
    }

    private static long textChars(UiDocument d) {
        long n = 0;
        for (UiElement e : d.queryAll("label")) n += e.attr("text") == null ? 0 : e.attr("text").length();
        return n;
    }

    @Test
    void parameterGrowthStopsAtTheTextBudget() throws Exception {
        // 노드는 몇 개뿐이어도 단계마다 매개변수를 10배로 늘려 넘기면 글자가 곱으로 커진다: 글자 예산에서 멈춘다
        String times10 = "${v}".repeat(10);
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> UiDocument.parse(
                "<screen><template id='a'><use template='a' v='" + times10 + "'/><label text='${v}'/></template>"
                + "<use template='a' v='0123456789'/><label id='alive' text='ok'/></screen>", new FixedMetrics()));
        assertTrue(textBudgetWarned(d.warnings()), d.warnings().toString());
        assertTrue(textChars(d) <= UiExpander.MAX_CHARS, "만든 글자는 예산 안: " + textChars(d));
        assertTrue(d.queryAll("label").size() >= 4, "예산을 다 쓰기 전에 멈추지 않는다");
        assertNull(d.query("use"));
        assertNotNull(d.query("#alive"));
        // 파일에 걸친 include 사슬(서버가 보낸 파일만으로)도 같다
        for (int i = 1; i < 8; i++) write("s" + i + ".uiml", "<fragment><include src='s" + (i + 1) + "' v='" + times10 + "'/><label text='${v}'/></fragment>");
        write("s8.uiml", "<fragment><label text='${v}'/></fragment>");
        write("main.uiml", "<screen><include src='s1' v='0123456789'/><label id='alive' text='ok'/></screen>");
        UiDocument inc = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> load("main"));
        assertTrue(textBudgetWarned(inc.warnings()), inc.warnings().toString());
        assertTrue(textChars(inc) <= UiExpander.MAX_CHARS, "만든 글자는 예산 안: " + textChars(inc));
        assertNotNull(inc.query("#alive"));
        // 보통 문서의 치환은 그대로다
        UiDocument ok = UiDocument.parse("<screen><template id='a' v='x'><label text='${v}-${v}'/></template>"
                + "<use template='a' v='12'/>".repeat(1000) + "</screen>", new FixedMetrics());
        assertTrue(ok.warnings().isEmpty(), ok.warnings().toString());
        assertEquals(1000, ok.queryAll("label").size());
        assertEquals("12-12", ok.query("label").attr("text"));
    }

    @Test
    void aBrokenFileIsParsedOncePerExpansion() throws Exception {
        // 끝에 닫히지 않은 태그가 있는 큰 파일(10만 노드)을 1,000번 include·import 해도 파싱은 한 번이다(경고도 한 번)
        write("bad.uiml", "<fragment>" + ("<column>" + "<label text='x'/>".repeat(100) + "</column>").repeat(1000) + "<panel>");
        write("main.uiml", "<screen>" + ("<column>" + "<include src='bad'/>".repeat(100) + "</column>").repeat(10)
                + "<label id='alive' text='ok'/></screen>");
        UiDocument d = assertTimeoutPreemptively(Duration.ofSeconds(8), () -> load("main"));
        assertEquals(1, d.warnings().size(), d.warnings().toString());
        assertNull(d.query("include"));
        assertNotNull(d.query("#alive"));
        StringBuilder imports = new StringBuilder("<screen>");
        for (int i = 0; i < 1000; i++) imports.append("<import src='bad' as='x-a").append(i).append("'/>");
        write("imports.uiml", imports + "<label id='alive' text='ok'/></screen>");
        UiDocument im = assertTimeoutPreemptively(Duration.ofSeconds(8), () -> load("imports"));
        assertEquals(1, im.warnings().size(), im.warnings().toString());
        assertNotNull(im.query("#alive"));
        // 찾지 못한 파일은 자리(줄)마다 경고한다. 같은 파일을 여러 번 써도 자리마다 따로 치환된다(읽어 둔 원본의 복사본)
        write("item.uiml", "<fragment><label text='${t}'/></fragment>");
        write("twice.uiml", "<screen>\n<include src='nope'/>\n<include src='nope'/>\n<include src='item' t='a'/><include src='item' t='b'/></screen>");
        UiDocument t = load("twice");
        assertEquals(2, t.warnings().size(), t.warnings().toString());
        assertEquals(List.of("a", "b"), t.queryAll("label").stream().map(e -> e.attr("text")).toList());
    }

    @Test
    void textOfAnIncludeGivenAsNamedSlotContentGoesToThatSlotToo() throws Exception {
        write("card.uiml", "<fragment><panel class='card'><slot/><row class='footer'><slot name='footer'/></row></panel></fragment>");
        write("txt.uiml", "<fragment>hello <label class='mid'/> world</fragment>");
        write("main.uiml", "<screen>"
                + "<template id='card'><panel class='tcard'><slot/><row class='footer'><slot name='footer'/></row></panel></template>"
                + "<template id='wrap'><use template='card'><include src='txt' slot='footer'/></use></template>"
                + "<include src='card'><include src='txt' slot='footer'/></include>"
                + "<use template='wrap'/><use template='wrap'/></screen>");
        UiDocument d = load("main");
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
        // include 의 slot 내용, 그리고 template 틀 안에 적혀 복사되는 use 의 slot 내용(복사본도 표시를 잇는다)
        List<UiElement> cards = new ArrayList<>(d.queryAll(".card"));
        cards.addAll(d.queryAll(".tcard"));
        assertEquals(3, cards.size());
        for (UiElement card : cards) {
            assertEquals("", card.node().text().trim(), "글이 이름 없는 slot 으로 가지 않는다");
            UiNode footer = card.node().children().get(0);
            assertEquals("footer", footer.attr("class"));
            assertTrue(footer.text().contains("hello") && footer.text().contains("world"), footer.text());
            assertEquals("mid", footer.children().get(0).attr("class"));
        }
    }
}
