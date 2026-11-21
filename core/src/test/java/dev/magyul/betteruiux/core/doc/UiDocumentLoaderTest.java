package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiDocumentLoaderTest {
    @TempDir Path dir;

    @Test
    void loadsLinkedAndInlineStylesInDocumentOrder() throws Exception {
        Files.writeString(dir.resolve("t.uicss"), ".a { color: red }");
        Files.writeString(dir.resolve("t.uiml"), """
            <screen>
              <link rel="style" href="t.uicss"/>
              <style>.a { color: blue }</style>
              <label id='x' class='a' text='hi'/>
            </screen>""");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        d.layout(100, 100);
        assertEquals("blue", d.findById("x").style.get("color"));   // 나중에 온 규칙이 이김
        assertTrue(d.warnings().isEmpty());
        assertEquals(1, d.layout().children.size());                // <link>/<style> 은 레이아웃에서 제외
    }

    @Test
    void missingStylesheetIsAWarningNotAnError() throws Exception {
        Files.writeString(dir.resolve("t.uiml"), "<screen><link href='nope.uicss'/><label text='a'/></screen>");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        assertEquals(1, d.warnings().size());
    }

    @Test
    void cssWarningsAreCollected() throws Exception {
        Files.writeString(dir.resolve("t.uiml"), "<screen><style>a:bogus { color: red }</style></screen>");
        assertEquals(1, UiDocumentLoader.load(dir, "t", new FixedMetrics()).warnings().size());
    }

    @Test
    void missingXmlAndBrokenXml() throws Exception {
        assertThrows(NoSuchFileException.class, () -> UiDocumentLoader.load(dir, "nothing", new FixedMetrics()));
        Files.writeString(dir.resolve("bad.uiml"), "<screen>\n<column>\n</screen>");
        UiParseException e = assertThrows(UiParseException.class,
                () -> UiDocumentLoader.load(dir, "bad", new FixedMetrics()));
        assertTrue(e.line() >= 1);
    }

    @Test
    void userFileOverridesAndPathTraversalIsRejected() throws IOException {
        Files.writeString(dir.resolve("a.uiml"), "<screen/>");
        assertTrue(UiSources.load(dir, "a").isPresent());
        assertFalse(UiSources.load(dir, "../a").isPresent());
        assertFalse(UiSources.load(dir, "sub/a").isPresent());
        assertFalse(UiSources.loadFile(dir, "..\\a.uiml").isPresent());
    }

    @Test
    void errorOverlayDrawsOneBarPerMessageAndTruncates() {
        DrawList list = new DrawList();
        ErrorOverlay.paint(list, new FixedMetrics(), 120, List.of(
                new ErrorOverlay.Message(true, "아주 아주 긴 오류 메시지가 화면 폭을 넘는 경우"),
                new ErrorOverlay.Message(false, "짧은 경고")));
        List<DrawCommand> c = list.commands();
        assertEquals(4, c.size());                                     // (바+글자) × 2
        assertEquals(new DrawCommand.FillRect(0, 0, 120, 13, 0xE0801010), c.get(0));
        var text = (DrawCommand.DrawText) c.get(1);
        assertTrue(text.text().endsWith("..."));
        assertTrue(text.text().length() * 6 <= 120 - 8);
        assertEquals(0xE0806010, ((DrawCommand.FillRect) c.get(2)).argb());
    }

    @Test
    void configParsesSectionsAndSystemPropertyWins() throws Exception {
        Path f = dir.resolve("cfg").resolve("config.toml");
        UiConfig created = UiConfig.load(f);                           // 없으면 기본 파일 생성
        assertTrue(Files.exists(f));
        assertTrue(created.bool("hotReload.enabled", false));
        assertFalse(created.bool("editor.enabled", true));
        Files.writeString(f, "[hotReload]\nenabled = false # 끔\n");
        assertFalse(UiConfig.load(f).bool("hotReload.enabled", true));
        System.setProperty("betteruiux.hotreload.enabled", "true");
        try {
            assertTrue(UiConfig.load(f).bool("hotReload.enabled", false));
        } finally {
            System.clearProperty("betteruiux.hotreload.enabled");
        }
    }

    @Test
    void watcherReportsChangeOnlyAfterQuietPeriod() throws Exception {
        try (UiFileWatcher w = UiFileWatcher.start(dir)) {
            assertFalse(w.pollChanged(0));
            Files.writeString(dir.resolve("x.uiml"), "<screen/>");
            Files.writeString(dir.resolve("ignored.txt"), "no");
            boolean got = false;
            long end = System.currentTimeMillis() + 5000;
            while (!got && System.currentTimeMillis() < end) {
                got = w.pollChanged(50);
                if (!got) Thread.sleep(20);
            }
            assertTrue(got, "변경 이벤트가 감지되지 않음");
            assertFalse(w.pollChanged(0));                             // 한 번 소비하면 다시 false
        }
    }

    @Test
    void loadTextBuildsADocumentWithoutTouchingTheFileAndAtomicWriteReplacesFiles() throws Exception {
        Files.writeString(dir.resolve("s.uicss"), ".a { color: red }");
        UiDocument d = UiDocumentLoader.loadText(dir,
                "<screen><link href='s.uicss'/><label id='x' class='a' text='t'/></screen>", new FixedMetrics());
        d.layout(100, 100);
        assertEquals("red", d.findById("x").style.get("color"), "텍스트로 만들어도 link 스타일시트를 읽는다");

        Path f = dir.resolve("sub").resolve("out.uiml");
        AtomicFiles.write(f, "<screen/>");
        assertEquals("<screen/>", Files.readString(f));
        AtomicFiles.write(f, "<screen><label/></screen>");
        assertEquals("<screen><label/></screen>", Files.readString(f), "기존 파일을 덮어쓴다");
        try (var files = Files.list(f.getParent())) {
            assertEquals(1, files.count(), "임시 파일이 남지 않는다");
        }
    }

    private static String columns(int levels, String inner) {
        return "<column>".repeat(levels) + inner + "</column>".repeat(levels);
    }

    /**
     * 파서는 파일마다 깊이를 보므로, 하나하나는 상한 아래인 template/include 를 펼쳐 합친 트리도 문서를 조립할 때 다시 검사한다(code-issues 8.1-7).
     * 서버가 보낸 화면도 이 길(UiDocumentLoader)로 오므로, 스크립트 없이도 렌더 스레드 스택을 넘기는 문서를 만들 수 없어야 한다.
     */
    @Test
    void depthLimitAppliesAfterTemplateAndIncludeExpansion() throws Exception {
        int deep = UiNode.MAX_DEPTH - 8;
        // 자기 자신을 쓰는 template: 파싱할 때는 약 123층이지만 펼치면 수백 층이 된다
        String selfUse = "<screen><template id=\"t\">" + columns(deep, "<use template=\"t\"/>") + "</template><use template=\"t\"/></screen>";
        assertTrue(UiParser.parse(selfUse).height() <= UiNode.MAX_DEPTH, "파싱 단계에서는 통과한다");
        UiParseException e = assertThrows(UiParseException.class, () -> UiDocumentLoader.loadText(dir, selfUse, new FixedMetrics()));
        assertTrue(e.tooDeep());
        assertNotNull(e.file(), "오류 화면이 파일을 보여 줄 수 있게");
        assertTrue(assertThrows(UiParseException.class, () -> UiDocument.parse(selfUse, new FixedMetrics())).tooDeep());

        // 서로 다른 template 둘을 이어 쓰는 경우(자기 참조 없음)
        String chained = "<screen><template id=\"a\">" + columns(deep, "<use template=\"b\"/>") + "</template>"
                + "<template id=\"b\">" + columns(deep, "<label text=\"x\"/>") + "</template><use template=\"a\"/></screen>";
        assertTrue(assertThrows(UiParseException.class, () -> UiDocument.parse(chained, new FixedMetrics())).tooDeep());

        // include 사슬: 파일마다 상한 아래지만 합치면 넘는다. 넘친 요소가 있는 파일을 알려 준다
        Files.writeString(dir.resolve("inner.uiml"), "<fragment>" + columns(deep, "<label text=\"x\"/>") + "</fragment>");
        Files.writeString(dir.resolve("outer.uiml"), "<fragment>" + columns(deep, "<include src=\"inner\"/>") + "</fragment>");
        Files.writeString(dir.resolve("main.uiml"), "<screen><include src=\"outer\"/></screen>");
        UiParseException inc = assertThrows(UiParseException.class, () -> UiDocumentLoader.load(dir, "main", new FixedMetrics()));
        assertTrue(inc.tooDeep());
        assertTrue(inc.file() != null && inc.file().contains("inner.uiml"), String.valueOf(inc.file()));

        // 펼친 뒤에도 상한 안이면 그대로 읽힌다(맨 위 screen + 각각 60층 = 121층)
        String fits = "<screen><template id=\"a\">" + columns(60, "<use template=\"b\"/>") + "</template>"
                + "<template id=\"b\">" + columns(60, "<label id=\"leaf\" text=\"x\"/>") + "</template><use template=\"a\"/></screen>";
        UiDocument ok = UiDocumentLoader.loadText(dir, fits, new FixedMetrics());
        assertTrue(ok.root().height() <= UiNode.MAX_DEPTH, String.valueOf(ok.root().height()));
        assertTrue(ok.root().height() > 120, "template 이 실제로 펼쳐졌다");
    }

    /**
     * 펼친 뒤에야 깊이를 보면 늦다: include 사슬 + component + 자기 자신을 쓰는 template 을 겹치면 노드 예산 안에서도 트리가 수천 층
     * (노드 하나에 한 층)이 되어, 검사 전에 UiExpander 의 재귀 순회가 스택을 넘긴다. 펼치는 동안(붙이기 전에) 상한을 보므로,
     * 렌더 스레드(약 1MB)의 절반 스택에서도 StackOverflowError 가 아니라 tooDeep 오류로 거절된다. 고치기 전에는 두 경우 모두 512KB 에서 넘쳤다.
     */
    @Test
    void deepMultiFileExpansionIsRejectedBeforeTheExpanderOverflows() throws Exception {
        int deep = UiNode.MAX_DEPTH - 8;
        for (int k = 0; k < 7; k++) {
            Files.writeString(dir.resolve("i" + k + ".uiml"), "<fragment>" + columns(deep, "<include src=\"i" + (k + 1) + "\"><slot/></include>") + "</fragment>");
        }
        Files.writeString(dir.resolve("i7.uiml"), "<fragment>" + columns(deep, "<slot/>") + "</fragment>");
        Files.writeString(dir.resolve("c.uiml"), "<component><include src=\"i5\"><slot/></include></component>");   // 360층 x my-c 8겹
        Files.writeString(dir.resolve("main.uiml"), "<screen><import src=\"c\" as=\"my-c\"/><template id=\"t\">"
                + "<my-c>".repeat(8) + "<use template=\"t\"/>" + "</my-c>".repeat(8) + "</template><use template=\"t\"/></screen>");
        // component 없이 include 사슬(840층) + 자기 자신을 쓰는 template
        Files.writeString(dir.resolve("plain.uiml"), "<screen><template id=\"t\"><include src=\"i1\"><use template=\"t\"/></include></template>"
                + "<use template=\"t\"/></screen>");
        for (String id : List.of("main", "plain")) {
            AtomicReference<Throwable> thrown = new AtomicReference<>();
            Thread t = new Thread(null, () -> {
                try {
                    UiDocumentLoader.load(dir, id, new FixedMetrics());
                } catch (Throwable e) {
                    thrown.set(e);
                }
            }, "small-stack-load", 1 << 19);
            t.start();
            t.join(60_000);
            assertFalse(t.isAlive(), id + ": 끝나야 한다");
            UiParseException e = assertInstanceOf(UiParseException.class, thrown.get(), id + ": " + thrown.get());
            assertTrue(e.tooDeep(), id + ": " + e.getMessage());
            assertTrue(e.file() != null && e.file().matches(".*i[0-7][.]uiml"), id + ": 넘친 요소가 있는 파일: " + e.file());
        }
    }

    private static void write(Path root, String rel, String text) throws IOException {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    /** UI 팩: 하위 폴더의 include·component 가 {@code <style>} 에서 {@code @import} 한 시트는 그 파일 옆에서 찾는다(본 문서 옆이 아니라). */
    @Test
    void styleImportsInPackIncludesResolveAgainstTheirOwnFile() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        Path pack = packs.resolve("test");
        write(pack, "manifest.json", "{\"format\": 1, \"name\": \"Test\"}");
        write(pack, "sub/card.uiml", """
            <fragment>
              <style>@import "card.uicss"; @import url('wide.uicss') (min-width: 100px);</style>
              <label id='c' class='card' text='card'/>
            </fragment>""");
        write(pack, "sub/card.uicss", "@import 'deep/more.uicss'; .card { color: #00FF00; }");
        write(pack, "sub/wide.uicss", ".card { width: 77; }");
        write(pack, "sub/deep/more.uicss", ".card { height: 9; }");                // @import 한 시트의 @import 는 그 시트 기준
        write(pack, "sub/tag.uiml", "<component><style>@import url(tag.uicss);</style><label id='t' class='tag' text='tag'/></component>");
        write(pack, "sub/tag.uicss", ".tag { color: #0000FF; }");
        write(pack, "card.uicss", ".card { color: #FF0000; }");                    // 본 문서 옆의 같은 이름(잘못 찾으면 이것을 읽는다)
        write(pack, "index.uiml", "<screen><import src='sub/tag' as='ui-tag'/><include src='sub/card'/><ui-tag/></screen>");
        try {
            List<String> problems = UiPacks.rescan(packs, List.of());
            assertTrue(problems.isEmpty(), problems.toString());
            UiDocument d = UiDocumentLoader.load(UiPacks.locate("packs:test"), new FixedMetrics());
            d.layout(200, 100);
            assertTrue(d.warnings().isEmpty(), d.warnings().toString());
            assertEquals("#00FF00", d.findById("c").style.get("color"), "sub/card.uicss");
            assertEquals("77", d.findById("c").style.get("width"), "url() 꼴과 미디어 조건");
            assertEquals("9", d.findById("c").style.get("height"));
            assertEquals("#0000FF", d.findById("t").style.get("color"), "component 의 <style>");
        } finally {
            UiPacks.rescan(null, List.of());
        }
    }

    /**
     * 의존 팩의 조각: app → lib → base(lib 만 base 를 dependencies 에 적었다). base 조각의 {@code <style>} {@code @import},
     * {@code <link href>}, {@code <script src>} 는 본 문서(app)가 아니라 그 조각 파일(base) 기준으로 푼다.
     */
    @Test
    void dependencyPackIncludesResolveSheetsAndScriptsFromTheirOwnPack() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        write(packs, "app/manifest.json", "{\"format\": 1, \"name\": \"App\", \"dependencies\": [\"packs:lib\"]}");
        write(packs, "lib/manifest.json", "{\"format\": 1, \"name\": \"Lib\", \"dependencies\": [\"packs:base\"]}");
        write(packs, "base/manifest.json", "{\"format\": 1, \"name\": \"Base\"}");
        write(packs, "base/sub/card.uiml", """
            <fragment>
              <style>@import "card.uicss";</style>
              <link href="wide.uicss"/>
              <script src="card.uijs"/>
              <label id='c' class='card' text='card'/>
            </fragment>""");
        write(packs, "base/sub/card.uicss", ".card { color: #00FF00; }");
        write(packs, "base/sub/wide.uicss", ".card { width: 77; }");
        write(packs, "base/sub/card.uijs", "var card = 1;");
        write(packs, "lib/frag.uiml", "<fragment><link href='packs:base/sub/tall.uicss'/><include src='packs:base/sub/card'/></fragment>");
        write(packs, "base/sub/tall.uicss", ".card { height: 9; }");      // lib 이 적은 절대 참조: lib 의 dependencies 로 허용
        write(packs, "app/index.uiml", "<screen><include src='packs:lib/frag'/></screen>");
        try {
            List<String> problems = UiPacks.rescan(packs, List.of());
            assertTrue(problems.isEmpty(), problems.toString());
            dev.magyul.betteruiux.core.doc.source.UiLocation loc = UiPacks.locate("packs:app");
            UiDocument d = UiDocumentLoader.load(loc, new FixedMetrics());
            d.layout(200, 100);
            assertTrue(d.warnings().isEmpty(), d.warnings().toString());
            assertEquals("#00FF00", d.findById("c").style.get("color"), "<style> 의 @import");
            assertEquals("77", d.findById("c").style.get("width"), "<link href>");
            assertEquals("9", d.findById("c").style.get("height"), "다른 팩 조각이 적은 packs: 참조");
            UiNode script = d.query("script").node();
            var base = dev.magyul.betteruiux.core.doc.source.PackAssets.refBase(script, loc);
            assertEquals("var card = 1;", base.source().readScript(base.path(), script.attr("src")).orElse(null), "<script src>");
        } finally {
            UiPacks.rescan(null, List.of());
        }
    }

    /** 조각의 {@code @import} 주소에 매개변수가 있으면 바꾸지 않는다: include 하는 쪽이 채운 값은 전처럼 본 문서 기준으로 찾는다. */
    @Test
    void parameterStyleImportsInPackIncludesAreLeftForTheIncluder() throws Exception {
        Path packs = dir.resolve("uiuxpacks");
        Path pack = packs.resolve("test");
        write(pack, "manifest.json", "{\"format\": 1, \"name\": \"Test\"}");
        write(pack, "sub/card.uiml", "<fragment><style>@import \"${sheet}\";</style><label id='c' class='card' text='card'/></fragment>");
        write(pack, "sub/theme.uicss", ".card { color: #FF0000; }");            // 조각 옆(이것을 읽으면 틀림)
        write(pack, "theme.uicss", ".card { color: #00FF00; }");
        write(pack, "index.uiml", "<screen><include src='sub/card' sheet='theme.uicss'/></screen>");
        try {
            List<String> problems = UiPacks.rescan(packs, List.of());
            assertTrue(problems.isEmpty(), problems.toString());
            UiDocument d = UiDocumentLoader.load(UiPacks.locate("packs:test"), new FixedMetrics());
            d.layout(200, 100);
            assertTrue(d.warnings().isEmpty(), d.warnings().toString());
            assertEquals("#00FF00", d.findById("c").style.get("color"));
        } finally {
            UiPacks.rescan(null, List.of());
        }
    }

    /** 옛 {@code ui/} 폴더(평면)에서도 include·component 의 import·{@code @import} 는 그대로 된다. */
    @Test
    void legacyFolderIncludesStillImport() throws Exception {
        Files.writeString(dir.resolve("part.uicss"), ".p { color: #00FF00; }");
        Files.writeString(dir.resolve("badge.uiml"), "<component><label id='b' class='p' text='b'/></component>");
        Files.writeString(dir.resolve("part.uiml"), "<fragment><style>@import 'part.uicss';</style><import src='badge' as='ui-badge'/><ui-badge/></fragment>");
        Files.writeString(dir.resolve("t.uiml"), "<screen><include src='part'/></screen>");
        UiDocument d = UiDocumentLoader.load(dir, "t", new FixedMetrics());
        d.layout(100, 100);
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
        assertEquals("#00FF00", d.findById("b").style.get("color"));
    }
}
