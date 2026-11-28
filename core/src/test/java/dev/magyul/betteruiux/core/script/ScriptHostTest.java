package dev.magyul.betteruiux.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 스크립트 호스트(진입점, 이벤트 연결)와 문서 API({@link ScriptDom})의 보안 규칙. GraalJS 없이 돈다. */
class ScriptHostTest {
    /** 호스트가 부른 진입점을 기록하는 가짜 런타임. */
    private static final class FakeRuntime implements ScriptRuntime {
        final List<String> calls = new ArrayList<>();
        final List<String> loaded = new ArrayList<>();
        ScriptDom dom;
        boolean closed;
        java.util.function.Consumer<Object[]> onInvoke = a -> { };

        @Override public void load(String name, String source) { loaded.add(name + ":" + source.strip()); }

        @Override public Object invoke(String entry, Object... args) {
            calls.add(entry + Arrays.deepToString(args));
            onInvoke.accept(args);
            return -1.0;
        }

        @Override public void setDom(ScriptDom d) { this.dom = d; }

        @Override public void close() { closed = true; }
    }

    private final FakeRuntime rt = new FakeRuntime();
    private final List<String> commands = new ArrayList<>();

    private UiDocument doc(String body) throws Exception {
        UiDocument d = UiDocument.parse("<screen>" + body + "</screen>", new FixedMetrics());
        d.layout(400, 300);
        return d;
    }

    private ScriptHost host(UiDocument d, CommandPolicy policy) { return new ScriptHost(d, rt, policy, commands::add); }

    private static void click(UiDocument d, UiElement el) {
        d.mousePressed(el.x() + 1, el.y() + 1, 0);
        d.mouseReleased(el.x() + 1, el.y() + 1, 0);
    }

    // ---- 호스트 ----

    @Test
    void scriptsInTheDocumentAreLoadedAndInitIsSent() throws Exception {
        UiDocument d = doc("<script src=\"a.uijs\"/><script>var inline = 1;</script>");
        ScriptHost h = host(d, CommandPolicy.denyAll());
        h.loadScripts(n -> n.equals("a.uijs") ? "var a = 1;" : null);
        h.init();
        assertEquals(2, rt.loaded.size());
        assertTrue(rt.loaded.get(0).startsWith("a.uijs:"));
        assertEquals(List.of("init[]"), rt.calls);
        assertTrue(rt.dom != null, "문서 API 가 연결됐다");
    }

    @org.junit.jupiter.api.io.TempDir java.nio.file.Path dir;

    private static void write(java.nio.file.Path root, String rel, String text) throws java.io.IOException {
        java.nio.file.Path f = root.resolve(rel);
        java.nio.file.Files.createDirectories(f.getParent());
        java.nio.file.Files.writeString(f, text);
    }

    /**
     * 팩 문서를 그 위치로 불러오면({@link ScriptHost#loadScripts(dev.magyul.betteruiux.core.doc.source.UiLocation, java.util.function.BiConsumer)},
     * 게임의 ScriptBridge 가 쓰는 길) 의존 팩 조각의 {@code <script src>} 도 읽는다: app → lib → base 에서 app 은 base 를 선언하지 않았다.
     * 본 문서 위치와 이름만으로 읽으면 "스크립트를 찾을 수 없음"이 된다.
     */
    @Test
    void packDocumentScriptsFromDependencyFragmentsAreLoaded() throws Exception {
        java.nio.file.Path packs = dir.resolve("uiuxpacks");
        write(packs, "app/manifest.json", "{\"format\": 1, \"name\": \"App\", \"dependencies\": [\"packs:lib\"]}");
        write(packs, "lib/manifest.json", "{\"format\": 1, \"name\": \"Lib\", \"dependencies\": [\"packs:base\"]}");
        write(packs, "base/manifest.json", "{\"format\": 1, \"name\": \"Base\"}");
        write(packs, "base/sub/card.uiml", "<fragment><script src='card.uijs'/><label text='card'/></fragment>");
        write(packs, "base/sub/card.uijs", "var card = 1;");
        write(packs, "lib/frag.uiml", "<fragment><include src='packs:base/sub/card'/></fragment>");
        write(packs, "app/main.uijs", "var main = 1;");
        write(packs, "app/index.uiml", "<screen><script src='main.uijs'/><include src='packs:lib/frag'/></screen>");
        try {
            List<String> problems = dev.magyul.betteruiux.core.doc.source.UiPacks.rescan(packs, List.of());
            assertTrue(problems.isEmpty(), problems.toString());
            var loc = dev.magyul.betteruiux.core.doc.source.UiPacks.locate("packs:app");
            UiDocument d = dev.magyul.betteruiux.core.doc.UiDocumentLoader.load(loc, new FixedMetrics());
            d.layout(400, 300);
            List<String> errors = new ArrayList<>();
            host(d, CommandPolicy.denyAll()).loadScripts(loc, (name, e) -> errors.add(name + ": " + e));
            assertEquals(List.of(), errors);
            assertTrue(d.warnings().isEmpty(), d.warnings().toString());
            assertEquals(List.of("main.uijs:var main = 1;", "packs:base/sub/card.uijs:var card = 1;"), rt.loaded);
        } finally {
            dev.magyul.betteruiux.core.doc.source.UiPacks.rescan(null, List.of());
        }
    }

    @Test
    void missingScriptFilesBecomeWarnings() throws Exception {
        UiDocument d = doc("<script src=\"nope.uijs\"/>");
        host(d, CommandPolicy.denyAll()).loadScripts(n -> null);
        assertEquals(1, d.warnings().size());
    }

    @Test
    void buttonActionsCallTheInlineEntryWithTheTargetHandle() throws Exception {
        UiDocument d = doc("<button id=\"b\" x=\"10\" y=\"10\" text=\"go\" onClick=\"script:buy\"/>");
        ScriptHost h = host(d, CommandPolicy.denyAll());
        click(d, d.query("#b"));
        assertEquals(1, rt.calls.size());
        assertTrue(rt.calls.get(0).startsWith("inline[buy, " + d.query("#b").node().uid() + ","), rt.calls.toString());
        assertEquals("button", h.dom().tag(d.query("#b").node().uid()), "보낸 번호로 스크립트가 노드를 찾을 수 있다");
    }

    @Test
    void invalidFunctionNamesAreNotSentToTheRuntime() throws Exception {
        UiDocument d = doc("<button id=\"b\" x=\"10\" y=\"10\" text=\"go\" onClick=\"script:bad name()\"/>");
        host(d, CommandPolicy.denyAll());
        click(d, d.query("#b"));
        assertEquals(List.of(), rt.calls);
        assertEquals(1, d.warnings().size());
    }

    @Test
    void withoutAHostScriptActionsJustWarn() throws Exception {
        UiDocument d = doc("<button id=\"b\" x=\"10\" y=\"10\" text=\"go\" onClick=\"script:buy\"/>");
        click(d, d.query("#b"));
        assertEquals(1, d.warnings().size());
    }

    @Test
    void listenedEventsAreSentWithTheirPathAndFields() throws Exception {
        UiDocument d = doc("<panel id=\"p\"><button id=\"b\" x=\"10\" y=\"10\" text=\"go\"/></panel>");
        ScriptHost h = host(d, CommandPolicy.denyAll());
        int b = h.dom().byId("b"), p = h.dom().byId("p");
        click(d, d.query("#b"));
        assertEquals(List.of(), rt.calls, "리스너가 없으면 보내지 않는다");
        h.dom().listen(p, "click", true, 1);
        click(d, d.query("#b"));
        assertEquals(1, rt.calls.size(), rt.calls.toString());
        String c = rt.calls.get(0);
        assertTrue(c.startsWith("event[click, 0, [" + b + ", " + p + ", "), "경로는 대상 → 루트: " + c);
        assertTrue(c.contains("clientX=11") && c.contains("button=0"), c);
    }

    /**
     * {@code UiDocument.pressTargetAt} 는 뿌리 아래 요소의 리스너만 센다: document·window·뿌리({@code <screen>})의 포인터 리스너로는 빈 곳이
     * 누름 대상이 아니다(대체된 컨테이너 화면이 그때 바닐라의 바깥 버리기를 먼저 부른다, screen-replace-plan 4.5, code-issues 8.5-24).
     * 고장 난 호스트의 리스너는 세지 않는다.
     */
    @Test
    void onlyElementListenersBelowTheRootMakeAPressTarget() throws Exception {
        UiDocument d = doc("<panel id=\"p\" x=\"10\" y=\"10\" width=\"50\" height=\"20\"/>");
        ScriptDom dom = host(d, CommandPolicy.denyAll()).dom();
        dom.listen(ScriptDom.DOCUMENT, "pointerdown", true, 1);
        dom.listen(ScriptDom.WINDOW, "click", true, 1);
        dom.listen(dom.root(), "pointerup", true, 1);
        assertFalse(d.pressTargetAt(390, 290, 0), "빈 곳: document·window·뿌리의 리스너");
        assertFalse(d.pressTargetAt(20, 15, 0), "리스너가 없는 패널");
        dom.listen(dom.byId("p"), "pointerdown", true, 1);
        assertTrue(d.pressTargetAt(20, 15, 0), "패널의 리스너");
        assertFalse(d.pressTargetAt(390, 290, 0), "빈 곳은 그대로");

        UiDocument b = doc("<panel id=\"p\" x=\"10\" y=\"10\" width=\"50\" height=\"20\"/><script>broken(</script>");
        ScriptHost broken = new ScriptHost(b, new ScriptRuntime() {
            @Override public void load(String name, String source) throws ScriptException { throw new ScriptException("syntax"); }

            @Override public Object invoke(String entry, Object... args) { return null; }

            @Override public void close() { }
        }, CommandPolicy.denyAll(), null);
        broken.dom().listen(broken.dom().byId("p"), "pointerdown", true, 1);
        assertTrue(b.pressTargetAt(20, 15, 0), "불러오기 전에는 센다");
        broken.loadScripts(n -> null);
        assertFalse(b.pressTargetAt(20, 15, 0), "고장 난 호스트의 리스너는 세지 않는다");
    }

    @Test
    void runtimeErrorsBecomeWarningsAndTheDocumentIsNotLeftBusy() throws Exception {
        UiDocument d = doc("<label/>");
        ScriptRuntime failing = new ScriptRuntime() {
            @Override public void load(String name, String source) { }

            @Override public Object invoke(String entry, Object... args) throws ScriptException { throw new ScriptException("boom"); }

            @Override public void close() { }
        };
        ScriptHost h = new ScriptHost(d, failing, CommandPolicy.denyAll(), null);
        h.init();
        assertTrue(d.warnings().stream().anyMatch(w -> w.contains("boom")));
        assertFalse(d.scriptBusy());
    }

    // ---- 문서 API 의 보안 규칙 ----

    private ScriptDom dom(UiDocument d, CommandPolicy p) { return host(d, p).dom(); }

    @Test
    void attributesAndTextAreReadAndWritten() throws Exception {
        UiDocument d = doc("<label id=\"t\" text=\"a\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int t = s.byId("t");
        s.setAttr(t, "title", "hi");
        s.setText(t, "b");
        s.setStyle(t, "color", "#FF0000FF");
        assertEquals("hi", s.attr(t, "title"));
        assertEquals("b", s.text(t));
        assertEquals("#FF0000FF", s.computed(t, "color"));
        s.setAttr(t, "title", null);
        assertNull(d.query("#t").attr("title"));
    }

    @Test
    void protectedAttributesAndEventValuesAreRefused() throws Exception {
        UiDocument d = doc("<button id=\"b\" onClick=\"script:x\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int b = s.byId("b");
        assertEquals("SecurityError", assertThrows(ScriptDom.DomError.class, () -> s.setAttr(b, "src", "x.png")).domName());
        assertEquals("SecurityError", assertThrows(ScriptDom.DomError.class, () -> s.setAttr(b, "TEMPLATE", "x")).domName());
        assertEquals("SecurityError", assertThrows(ScriptDom.DomError.class, () -> s.setAttr(b, "onClick", "close")).domName());
        assertEquals("InvalidCharacterError", assertThrows(ScriptDom.DomError.class, () -> s.setAttr(b, "bad name", "x")).domName());
        s.setAttr(b, "onclick", "script:y");
        assertEquals("script:y", d.query("#b").attr("onClick"), "대소문자만 다른 이름은 같은 속성을 고친다");
    }

    @Test
    void xmlFragmentsAreCheckedForDangerousElements() throws Exception {
        UiDocument d = doc("<panel id=\"p\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int p = s.byId("p");
        for (String bad : List.of("<script>x</script>", "<include src=\"a.uiml\"/>", "<use/>", "<template/>", "<link/>",
                                  "<button onClick=\"close\"/>", "<panel><label onChange=\"server:x\"/></panel>")) {
            assertEquals("SecurityError", assertThrows(ScriptDom.DomError.class, () -> s.setInnerXml(p, bad), bad).domName(), bad);
        }
        assertEquals("SyntaxError", assertThrows(ScriptDom.DomError.class, () -> s.setInnerXml(p, "<label")).domName());
        s.setInnerXml(p, "<label id=\"x\"/><button id=\"y\" onClick=\"script:ok\"/>");
        assertEquals(2, d.query("#p").children().size());
        assertEquals("<label id=\"x\"/><button id=\"y\" onClick=\"script:ok\"/>", s.innerXml(p));
        assertEquals("SecurityError", assertThrows(ScriptDom.DomError.class, () -> s.create("script")).domName());
    }

    @Test
    void theRootCannotBeRemovedMovedOrReplaced() throws Exception {
        UiDocument d = doc("<panel id=\"p\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int root = s.root(), p = s.byId("p");
        assertEquals("HierarchyRequestError", assertThrows(ScriptDom.DomError.class, () -> s.remove(root)).domName());
        assertEquals("HierarchyRequestError", assertThrows(ScriptDom.DomError.class, () -> s.insertBefore(p, root, 0)).domName());
        assertEquals("NoModificationAllowedError", assertThrows(ScriptDom.DomError.class, () -> s.setOuterXml(root, "<screen/>")).domName());
    }

    @Test
    void unknownHandlesAreRefused() throws Exception {
        UiDocument d = doc("<panel id=\"p\"/>");
        UiDocument other = doc("<panel id=\"q\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int foreign = other.query("#q").node().uid();
        assertEquals("NotFoundError", assertThrows(ScriptDom.DomError.class, () -> s.remove(foreign)).domName(), "다른 문서의 노드");
        assertEquals("NotFoundError", assertThrows(ScriptDom.DomError.class, () -> s.tag(123456789)).domName());
    }

    @Test
    void mutationsPerTaskAreCapped() throws Exception {
        UiDocument d = doc("<label id=\"t\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int t = s.byId("t");
        s.beginTask();
        for (int i = 0; i < ScriptDom.MAX_MUTATIONS; i++) s.setAttr(t, "data-i", Integer.toString(i));
        assertEquals("QuotaExceededError", assertThrows(ScriptDom.DomError.class, () -> s.setAttr(t, "data-i", "x")).domName());
        s.beginTask();
        s.setAttr(t, "data-i", "y");
        assertEquals("y", d.query("#t").attr("data-i"), "새 작업은 예산을 다시 받는다");
    }

    @Test
    void layoutReadsForceALayout() throws Exception {
        UiDocument d = doc("<button id=\"b\" x=\"10\" y=\"20\" width=\"30\" height=\"40\"/>");
        ScriptDom s = dom(d, CommandPolicy.denyAll());
        int b = s.byId("b");
        s.setStyle(b, "width", "70");
        assertEquals(List.of(10.0, 20.0, 70.0, 40.0), Arrays.stream(s.rect(b)).boxed().toList());
    }

    // ---- 명령 ----

    @Test
    void commandsAreDeniedByDefaultAndFilteredByThePolicy() throws Exception {
        ScriptDom denied = dom(doc("<label/>"), CommandPolicy.denyAll());
        assertEquals("NotAllowedError", assertThrows(ScriptDom.DomError.class, () -> denied.command("say hi")).domName());
        ScriptDom s = dom(doc("<label/>"), CommandPolicy.allowing(Set.of("say", "give")));
        s.command("/say hi");
        s.command("give @s minecraft:apple 1");
        assertThrows(ScriptDom.DomError.class, () -> s.command("op Steve"));
        assertThrows(ScriptDom.DomError.class, () -> s.command("say a\nstop"));
        assertEquals(List.of("say hi", "give @s minecraft:apple 1"), commands, "허용된 것만, 앞의 / 는 뗀다");
    }

    @Test
    void commandRateAndPerCallLimitsApply() {
        long[] now = {0};
        CommandPolicy p = new CommandPolicy(Set.of("say"), 2, 3, () -> now[0]);
        assertNull(p.check("say 1"));
        assertNull(p.check("say 2"));
        assertNull(p.check("say 3"));
        assertTrue(p.check("say 4").contains("자주"), "초당 3개 초과");
        now[0] += 1_100_000_000L;
        assertNull(p.check("say 5"), "1초가 지나면 다시 허용");
        assertTrue(p.check("x".repeat(CommandPolicy.MAX_LINE + 1)).contains("깁"));
        assertFalse(CommandPolicy.normalize(" /say hi ").startsWith("/"));
    }

    @Test
    void perTaskCommandLimitStopsExtraCommands() throws Exception {
        ScriptDom s = dom(doc("<label/>"), new CommandPolicy(Set.of("say"), 2, 100, System::nanoTime));
        s.beginTask();
        s.command("say 1");
        s.command("say 2");
        assertEquals("QuotaExceededError", assertThrows(ScriptDom.DomError.class, () -> s.command("say 3")).domName());
        assertEquals(List.of("say 1", "say 2"), commands);
    }

    @Test
    void jsonStillRoundTripsForTheMcvBridge() {
        Object v = Json.parse("{\"a\":[1,2.5,\"x\",true,null],\"b\":{\"c\":\"\\u00e9\"}}");
        assertEquals("{\"a\":[1,2.5,\"x\",true,null],\"b\":{\"c\":\"é\"}}", Json.write(v));
        assertTrue(v instanceof Map<?, ?>);
    }
}
