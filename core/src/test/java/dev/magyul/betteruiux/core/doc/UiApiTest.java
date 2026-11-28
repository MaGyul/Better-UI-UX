package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class UiApiTest {
    private static final String XML = """
        <screen>
          <column id='list' gap='2'>
            <label id='title' class='t' text='Hi'/>
            <button id='a' class='item' text='A' width='40' height='10'/>
            <button id='b' class='item' text='B' width='40' height='10'/>
          </column>
        </screen>""";

    private final List<Runnable> cleanup = new ArrayList<>();

    @AfterEach
    void tearDown() { cleanup.forEach(Runnable::run); }

    private UiDocument doc(String xml) throws Exception {
        UiDocument d = UiDocument.parse(xml, new FixedMetrics());
        d.layout(200, 100);
        return d;
    }

    private static List<DrawCommand> paint(UiDocument d, int mx, int my) {
        DrawList l = new DrawList();
        d.paint(l, mx, my);
        return l.commands();
    }

    // ---- 조회/수정 ----

    @Test
    void queryWorksBeforeLayoutAndReturnsDocumentOrder() throws Exception {
        UiDocument d = UiDocument.parse(XML, new FixedMetrics());   // layout() 호출 전
        assertEquals("title", d.query("#title").id());
        assertEquals(List.of("a", "b"), d.queryAll(".item").stream().map(UiElement::id).toList());
        assertEquals("b", d.query("column > button:last-child").id());
        assertNull(d.query("#none"));
        assertThrows(IllegalArgumentException.class, () -> d.query("a:bogus"));
    }

    @Test
    void textClassesAndStyleChangesApplyOnNextPaint() throws Exception {
        UiDocument d = doc("<screen><style>.hot { color: #FF0000 }</style><label id='l' text='old'/></screen>");
        UiElement l = d.query("#l");
        l.setText("new").addClass("hot");
        assertTrue(l.hasClass("hot"));
        List<DrawCommand> c = paint(d, -1, -1);
        assertTrue(c.contains(new DrawCommand.DrawText("new", 0, 0, 0xFFFF0000, true)), c.toString());

        l.removeClass("hot").setStyle("color", "#00FF00");
        assertTrue(paint(d, -1, -1).contains(new DrawCommand.DrawText("new", 0, 0, 0xFF00FF00, true)));
        l.setStyle("color", null);
        assertNull(l.attr("style"));
        assertEquals("#00FF00", l.document().query("#l").style("color"), "computed 값은 재레이아웃 전의 값");
        paint(d, -1, -1);
        assertNull(d.query("#l").style("color"));
    }

    @Test
    void appendChildAndRemoveRelayout() throws Exception {
        UiDocument d = doc(XML);
        UiElement list = d.query("#list");
        int h0 = list.height();
        UiElement added = list.appendChild("<button id='c' text='C' width='40' height='10'/>");
        paint(d, -1, -1);
        assertEquals(h0 + 12, list.height());
        assertEquals("c", d.query("#c").id());
        added.remove();
        paint(d, -1, -1);
        assertEquals(h0, list.height());
        assertNull(d.query("#c"));
    }

    @Test
    void setVisibleAndEnabled() throws Exception {
        UiDocument d = doc(XML);
        d.query("#a").setVisible(false);
        paint(d, -1, -1);
        assertEquals(0, d.query("#b").y() - d.query("#list").y() - 9 - 2, "a 가 사라지면 b 가 label 바로 아래로 올라온다");
        d.query("#b").setEnabled(false);
        assertEquals("false", d.query("#b").attr("enabled"));
        d.query("#b").setEnabled(true);
        assertNull(d.query("#b").attr("enabled"));
    }

    // ---- 이벤트 ----

    @Test
    void clickBubblesAndStopPropagationWorks() throws Exception {
        UiDocument d = doc(XML);
        List<String> log = new ArrayList<>();
        d.query("#a").on(UiEvent.Type.CLICK, e -> log.add("a:" + e.currentTarget().id() + "<-" + e.target().id()));
        d.query("#list").on(UiEvent.Type.CLICK, e -> log.add("list"));
        var a = d.query("#a");
        int cx = a.x() + 2, cy = a.y() + 2;
        assertTrue(d.mousePressed(cx, cy, 0));
        assertTrue(d.mouseReleased(cx, cy, 0));
        assertEquals(List.of("a:a<-a", "list"), log);

        log.clear();
        d.query("#a").on(UiEvent.Type.CLICK, UiEvent::stopPropagation);
        d.mousePressed(cx, cy, 0);
        d.mouseReleased(cx, cy, 0);
        assertEquals(List.of("a:a<-a"), log, "stopPropagation 이후에는 list 핸들러가 호출되지 않는다");
    }

    @Test
    void delegatedHandlerSeesLaterAddedElementsAndCanBeRemoved() throws Exception {
        UiDocument d = doc(XML);
        List<String> log = new ArrayList<>();
        Runnable off = d.on(".item", UiEvent.Type.CLICK, e -> log.add(e.currentTarget().id()));
        UiElement c = d.query("#list").appendChild("<button id='c' class='item' text='C' width='40' height='10'/>");
        paint(d, -1, -1);
        d.mousePressed(c.x() + 1, c.y() + 1, 0);
        d.mouseReleased(c.x() + 1, c.y() + 1, 0);
        assertEquals(List.of("c"), log);
        off.run();
        d.mousePressed(c.x() + 1, c.y() + 1, 0);
        d.mouseReleased(c.x() + 1, c.y() + 1, 0);
        assertEquals(1, log.size());
    }

    @Test
    void releasingOnAnotherElementDoesNotClickButFiresRelease() throws Exception {
        UiDocument d = doc(XML);
        List<String> log = new ArrayList<>();
        d.on("button", UiEvent.Type.CLICK, e -> log.add("click:" + e.target().id()));
        d.on("button", UiEvent.Type.RELEASE, e -> log.add("release:" + e.target().id()));
        var a = d.query("#a");
        var b = d.query("#b");
        d.mousePressed(a.x() + 1, a.y() + 1, 0);
        d.mouseReleased(b.x() + 1, b.y() + 1, 0);
        assertEquals(List.of("release:b"), log);
    }

    @Test
    void hoverEnterAndLeaveFireOncePerChange() throws Exception {
        UiDocument d = doc(XML);
        List<String> log = new ArrayList<>();
        d.on("button", UiEvent.Type.HOVER_ENTER, e -> log.add("in:" + e.target().id()));
        d.on("button", UiEvent.Type.HOVER_LEAVE, e -> log.add("out:" + e.target().id()));
        var a = d.query("#a");
        paint(d, a.x() + 1, a.y() + 1);
        paint(d, a.x() + 2, a.y() + 2);   // 같은 요소 안에서 이동 → 이벤트 없음
        paint(d, -1, -1);
        assertEquals(List.of("in:a", "out:a"), log);
    }

    @Test
    void throwingHandlerBecomesWarningAndDoesNotBreakDispatch() throws Exception {
        UiDocument d = doc(XML);
        AtomicInteger second = new AtomicInteger();
        d.on("#a", UiEvent.Type.CLICK, e -> { throw new IllegalStateException("boom"); });
        d.on("#a", UiEvent.Type.CLICK, e -> second.incrementAndGet());
        var a = d.query("#a");
        d.mousePressed(a.x() + 1, a.y() + 1, 0);
        d.mouseReleased(a.x() + 1, a.y() + 1, 0);
        assertEquals(1, second.get());
        assertTrue(d.warnings().stream().anyMatch(w -> w.contains("boom")));
    }

    // ---- 액션 ----

    @Test
    void registeredActionRunsWithContextAndUnknownActionWarns() throws Exception {
        UiDocument d = doc("<screen><button id='x' text='X' onClick='test:act' width='30' height='10'/>"
                + "<button id='y' text='Y' onClick='test:nope' y='20' width='30' height='10'/></screen>");
        List<String> log = new ArrayList<>();
        java.util.function.Consumer<UiActions.Context> act = ctx -> log.add(ctx.action() + "@" + ctx.source().id());
        UiActions.register("test:act", act);
        cleanup.add(() -> UiActions.unregister("test:act", act));
        var x = d.query("#x");
        d.mousePressed(x.x() + 1, x.y() + 1, 0);
        d.mouseReleased(x.x() + 1, x.y() + 1, 0);
        assertEquals(List.of("test:act@x"), log);

        var y = d.query("#y");
        d.mousePressed(y.x() + 1, y.y() + 1, 0);
        d.mouseReleased(y.x() + 1, y.y() + 1, 0);
        assertTrue(d.warnings().stream().anyMatch(w -> w.contains("test:nope")));
    }

    @Test
    void closeActionCallsOnClose() throws Exception {
        UiDocument d = doc("<screen><button id='c' text='C' onClick='close' width='30' height='10'/></screen>");
        AtomicInteger closed = new AtomicInteger();
        d.setOnClose(closed::incrementAndGet);
        var c = d.query("#c");
        d.mousePressed(c.x() + 1, c.y() + 1, 0);
        d.mouseReleased(c.x() + 1, c.y() + 1, 0);
        assertEquals(1, closed.get());
    }

    // ---- 바인딩 ----

    @Test
    void bindingsInterpolateAndRelayoutOnlyWhenValueChanges() throws Exception {
        UiDocument d = doc("<screen><label id='l' text='Coins: {coins} ({x})'/></screen>");
        int[] coins = {5};
        d.bind("coins", () -> coins[0]);
        List<DrawCommand> c = paint(d, -1, -1);
        assertTrue(c.contains(new DrawCommand.DrawText("Coins: 5 ({x})", 0, 0, 0xFFFFFFFF, true)), c.toString());
        int w1 = d.query("#l").width();

        coins[0] = 12345;
        c = paint(d, -1, -1);
        assertTrue(c.contains(new DrawCommand.DrawText("Coins: 12345 ({x})", 0, 0, 0xFFFFFFFF, true)));
        assertTrue(d.query("#l").width() > w1, "텍스트가 길어지면 auto 너비가 다시 계산된다");

        d.set("x", "ok");
        assertTrue(paint(d, -1, -1).contains(new DrawCommand.DrawText("Coins: 12345 (ok)", 0, 0, 0xFFFFFFFF, true)));
        d.unbind("x");
        assertTrue(paint(d, -1, -1).contains(new DrawCommand.DrawText("Coins: 12345 ({x})", 0, 0, 0xFFFFFFFF, true)));
    }

    // ---- 커스텀 위젯 ----

    @Test
    void customWidgetGetsIntrinsicSizeAndPaintsWithFrame() throws Exception {
        List<UiWidget.Frame> frames = new ArrayList<>();
        java.util.function.Function<UiElement, UiWidget> gauge = el -> new UiWidget() {
            @Override public int intrinsicWidth() { return 30; }

            @Override public int intrinsicHeight() { return 8; }

            @Override public void paint(dev.magyul.betteruiux.api.UiGfx g, int x, int y, int w, int h, Frame f) {
                frames.add(f);
                g.fillRect(x, y, w / 2, h, 0xFF00FF00);
            }
        };
        UiWidgets.register("gauge", gauge);
        cleanup.add(() -> UiWidgets.unregister("gauge", gauge));
        UiDocument d = doc("<screen><gauge id='g' margin='5'/></screen>");
        UiElement g = d.query("#g");
        assertEquals(30, g.width());
        assertEquals(8, g.height());
        List<DrawCommand> c = paint(d, 7, 7);
        assertTrue(c.contains(new DrawCommand.FillRect(5, 5, 15, 8, 0xFF00FF00)));
        assertEquals(7, frames.get(0).mouseX());
        assertTrue(frames.get(0).hovered());
        assertEquals("g", frames.get(0).element().id());
    }

    @Test
    void widgetInstanceSurvivesRelayoutAndBuiltinTagsCannotBeRegistered() throws Exception {
        List<Object> seen = new ArrayList<>();
        java.util.function.Function<UiElement, UiWidget> keep = el -> new UiWidget() {
            @Override public void paint(dev.magyul.betteruiux.api.UiGfx g, int x, int y, int w, int h, Frame f) {
                seen.add(this);
            }
        };
        UiWidgets.register("keep", keep);
        cleanup.add(() -> UiWidgets.unregister("keep", keep));
        UiDocument d = doc("<screen><keep width='5' height='5'/></screen>");
        paint(d, -1, -1);
        d.layout(300, 200);
        paint(d, -1, -1);
        assertEquals(2, seen.size());
        assertTrue(seen.get(0) == seen.get(1), "재레이아웃 후에도 같은 위젯 인스턴스를 유지");
        assertThrows(IllegalArgumentException.class, () -> UiWidgets.register("label", el -> null));
        assertThrows(IllegalArgumentException.class, () -> UiWidgets.register("Bad Tag", el -> null));
        assertNotNull(UiActions.isRegistered("close"));
        assertFalse(UiActions.isRegistered("never-registered"));
    }

    @Test
    void widgetRegistryRejectsBuiltinAndTakenTags() {
        // 5.5-widget-overwrite(D7): 예전 BUILTIN 집합에 없던 내장 태그와 백엔드가 그리는 태그도 거절한다
        for (String t : List.of("checkbox", "slider", "textfield", "select", "rich-text", "mc-viewer", "mod-widgets", "item-slot", "item-grid", "player-model")) {
            assertThrows(IllegalArgumentException.class, () -> UiWidgets.register(t, el -> null), t);
            assertThrows(IllegalArgumentException.class, () -> UiWidgets.register(t, el -> null, TagSpec.of(t, TagSpec.Kind.LEAF)), t);
        }
        // 모드끼리 같은 태그: 두 번째를 거절하고 첫 번째(위젯과 설명)는 그대로
        TagSpec spec = TagSpec.of("test-taken", TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("level", TagSpec.Type.INT));
        java.util.function.Function<UiElement, UiWidget> first = el -> null;
        UiWidgets.register("test-taken", first, spec);
        cleanup.add(() -> UiWidgets.unregister("test-taken", first));
        assertThrows(IllegalArgumentException.class, () -> UiWidgets.register("test-taken", el -> null));
        assertThrows(IllegalArgumentException.class, () -> UiWidgets.register("test-taken", el -> null, TagSpec.of("test-taken", TagSpec.Kind.LEAF)));
        assertTrue(TagSpecs.get("test-taken") == spec, "거절된 등록이 먼저 등록한 설명을 지우거나 바꾸지 않는다");
        assertTrue(UiWidgets.has("test-taken"));
    }

    @Test
    void otherModCannotUnregisterAndTakeOverATag() {
        // D7: 다른 모드가 unregister 후 register 로 태그를 차지할 수 없다(등록한 factory 객체가 있어야 지워진다)
        TagSpec spec = TagSpec.of("test-owned", TagSpec.Kind.LEAF);
        java.util.function.Function<UiElement, UiWidget> owner = el -> null, other = el -> null;
        UiWidgets.register("test-owned", owner, spec);
        cleanup.add(() -> UiWidgets.unregister("test-owned", owner));
        assertFalse(UiWidgets.unregister("test-owned", other));
        assertThrows(IllegalArgumentException.class, () -> UiWidgets.register("test-owned", other, TagSpec.of("test-owned", TagSpec.Kind.LEAF)));
        assertTrue(TagSpecs.get("test-owned") == spec);
        assertTrue(UiWidgets.has("test-owned"));
        assertTrue(UiWidgets.unregister("test-owned", owner));
        assertFalse(UiWidgets.has("test-owned"));
        assertNull(TagSpecs.get("test-owned"));
    }

    @Test
    void backendBuiltinsAreOnlyTheBackendTagsAndOnlyOnce() throws Exception {
        // D7: 내부 registerBuiltins 는 백엔드가 그리는 6개 태그만 받고, 한 번 부르면 닫힌다
        for (String t : UiWidgets.BACKEND_TAGS) assertTrue(TagSpecs.isBuiltin(t), t);
        AtomicInteger hits = new AtomicInteger();
        java.util.function.Function<UiElement, UiWidget> hijack = el -> new UiWidget() {
            @Override public void paint(dev.magyul.betteruiux.api.UiGfx g, int x, int y, int w, int h, Frame f) { hits.incrementAndGet(); }
        };
        cleanup.add(UiWidgets::resetBuiltinsForTest);
        // 백엔드가 그리지 않는 내장 태그(button, label, screen, panel)와 모르는 태그는 거절하고, 아무것도 붙이지 않는다
        for (String t : List.of("button", "label", "screen", "panel", "test-other")) {
            assertThrows(IllegalArgumentException.class, () -> UiWidgets.registerBuiltins(java.util.Map.of(t, hijack)), t);
            assertFalse(UiWidgets.has(t), t);
        }
        assertThrows(IllegalArgumentException.class, () -> UiWidgets.registerBuiltins(java.util.Map.of("item-slot", hijack, "button", hijack)));
        assertFalse(UiWidgets.has("item-slot"), "잘못된 목록은 하나도 붙이지 않는다");
        paint(doc("<screen><button text='Quit'/></screen>"), -1, -1);
        assertEquals(0, hits.get(), "모드 위젯이 <button> 을 그리지 않는다");
        // 백엔드(UiApi.init)가 한 번 붙이면 그 뒤로는 닫힌다
        java.util.function.Function<UiElement, UiWidget> backend = el -> new UiWidget() {
            @Override public void paint(dev.magyul.betteruiux.api.UiGfx g, int x, int y, int w, int h, Frame f) {}
        };
        UiWidgets.registerBuiltins(java.util.Map.of("player-model", backend));
        assertTrue(UiWidgets.has("player-model"));
        assertThrows(IllegalStateException.class, () -> UiWidgets.registerBuiltins(java.util.Map.of("item-slot", hijack)));
        assertThrows(IllegalStateException.class, () -> UiWidgets.registerBuiltins(java.util.Map.of("player-model", hijack)));
        assertFalse(UiWidgets.has("item-slot"));
        assertFalse(UiWidgets.unregister("player-model", backend), "내장 태그는 지워지지 않는다");
        assertTrue(UiWidgets.has("player-model"));
        paint(doc("<screen><player-model width='5' height='5'/></screen>"), -1, -1);
        assertEquals(0, hits.get(), "닫힌 뒤 바꿔치기한 위젯이 그려지지 않는다");
    }

    // ---- 5.5-builtin-overwrite(D7), 5.5-client-action-origin(D6), 2.5 ----

    private static void click(UiDocument d, String id) {
        var el = d.query("#" + id);
        d.mousePressed(el.x() + 1, el.y() + 1, 0);
        d.mouseReleased(el.x() + 1, el.y() + 1, 0);
    }

    private static boolean shows(UiDocument d, String text) {
        return paint(d, -1, -1).contains(new DrawCommand.DrawText(text, 0, 0, 0xFFFFFFFF, true));
    }

    @Test
    void actionRegistryRejectsBuiltinTakenAndReservedIds() throws Exception {
        // D7: 내장 close·백엔드 id·better_uiux:·script:/server: 와 이미 등록된 id 는 거절한다(조용히 덮어쓰지 않는다)
        for (String id : List.of("close", "hello", "report", "better_uiux:config_save", "better_uiux:new", "script:fn", "server:buy", "", " ")) {
            assertThrows(IllegalArgumentException.class, () -> UiActions.register(id, ctx -> { }), id);
            assertThrows(IllegalArgumentException.class, () -> UiActions.register(id, ctx -> { }, true), id);
        }
        List<String> log = new ArrayList<>();
        java.util.function.Consumer<UiActions.Context> owner = ctx -> log.add("owner");
        java.util.function.Consumer<UiActions.Context> other = ctx -> log.add("other");
        UiActions.register("test:owned", owner);
        cleanup.add(() -> UiActions.unregister("test:owned", owner));
        assertThrows(IllegalArgumentException.class, () -> UiActions.register("test:owned", other));
        assertFalse(UiActions.unregister("test:owned", other), "다른 처리기로는 지우고 차지할 수 없다");
        assertFalse(UiActions.unregister("close", ctx -> { }));
        assertTrue(UiActions.isRegistered("close"));

        UiDocument d = doc("<screen><button id='o' text='O' onClick='test:owned' width='30' height='10'/>"
                + "<button id='c' text='C' onClick='close' y='20' width='30' height='10'/></screen>");
        AtomicInteger closed = new AtomicInteger();
        d.setOnClose(closed::incrementAndGet);
        click(d, "o");
        click(d, "c");
        assertEquals(List.of("owner"), log);
        assertEquals(1, closed.get(), "내장 close 는 그대로 문서를 닫는다");
        assertTrue(UiActions.unregister("test:owned", owner));
        assertFalse(UiActions.isRegistered("test:owned"));
    }

    @Test
    void backendActionsRegisterOnlyOnceAndOnlyBuiltinIds() {
        // D7: 백엔드 내장 액션(hello, report, better_uiux:...)은 내부 registerBuiltins 로만, 한 번만 붙는다
        cleanup.add(UiActions::resetBuiltinsForTest);
        java.util.function.Consumer<UiActions.Context> h = ctx -> { };
        assertThrows(IllegalArgumentException.class, () -> UiActions.registerBuiltins(java.util.Map.of("hello", h, "mymod:evil", h)));
        assertThrows(IllegalArgumentException.class, () -> UiActions.registerBuiltins(java.util.Map.of("close", h)));
        assertFalse(UiActions.isRegistered("hello"), "잘못된 목록은 하나도 붙이지 않는다");
        UiActions.registerBuiltins(java.util.Map.of("hello", h, "better_uiux:config_save", h));
        assertTrue(UiActions.isRegistered("hello"));
        assertTrue(UiActions.isRegistered("better_uiux:config_save"));
        assertThrows(IllegalStateException.class, () -> UiActions.registerBuiltins(java.util.Map.of("report", h)));
        assertFalse(UiActions.isRegistered("report"));
        assertFalse(UiActions.unregister("hello", h), "내장 액션은 지워지지 않는다");
    }

    @Test
    void serverScreenCallsOnlyActionsAllowedFromServer() throws Exception {
        // D6: 서버가 연 화면은 allowFromServer 로 등록한 액션과 내장 close 만 부른다
        List<String> log = new ArrayList<>();
        java.util.function.Consumer<UiActions.Context> local = ctx -> log.add("local:" + ctx.serverUi());
        java.util.function.Consumer<UiActions.Context> shared = ctx -> log.add("shared:" + ctx.serverUi());
        UiActions.register("test:local", local);
        UiActions.register("test:shared", shared, true);
        cleanup.add(() -> UiActions.unregister("test:local", local));
        cleanup.add(() -> UiActions.unregister("test:shared", shared));
        String xml = "<screen><button id='l' text='L' onClick='test:local' width='30' height='10'/>"
                + "<button id='s' text='S' onClick='test:shared' y='20' width='30' height='10'/>"
                + "<button id='c' text='C' onClick='close' y='40' width='30' height='10'/></screen>";

        UiDocument mine = doc(xml);
        assertFalse(mine.isServerUi());
        click(mine, "l");
        click(mine, "s");
        assertEquals(List.of("local:false", "shared:false"), log, "로컬 화면은 모두 부른다");

        log.clear();
        UiDocument server = doc(xml);
        server.markServerUi();
        AtomicInteger closed = new AtomicInteger();
        server.setOnClose(closed::incrementAndGet);
        click(server, "l");
        click(server, "s");
        click(server, "c");
        assertEquals(List.of("shared:true"), log, "허락하지 않은 액션은 서버 화면에서 불리지 않는다");
        assertEquals(1, closed.get(), "내장 close 는 서버 화면에서도 된다");
        assertTrue(server.warnings().stream().anyMatch(w -> w.contains("test:local")), server.warnings().toString());
    }

    @Test
    void dataSourceRegistryRejectsBuiltinAndTakenNames() {
        // D7: player.health 같은 내장 이름·server.*·이미 등록된 이름은 거절한다
        for (String n : List.of("player.health", "fps", "world.day", "server.coins", "bad name", "")) {
            assertThrows(IllegalArgumentException.class, () -> UiDataSources.register(n, () -> 1), n);
        }
        UiDataSources.register("test.owned", () -> 1);
        cleanup.add(() -> UiDataSources.unregisterForTest("test.owned"));
        assertThrows(IllegalArgumentException.class, () -> UiDataSources.register("test.owned", () -> 2));
        assertThrows(IllegalArgumentException.class, () -> UiDataSources.registerBuiltins(java.util.Map.of("test.other", () -> 1)));
    }

    @Test
    void lateDataSourceReachesAlreadyOpenDocuments() throws Exception {
        // 2.5: 문서가 열린 뒤 등록한 소스도 그 문서(HUD 포함)에서 보인다. 문서에 이미 있는 같은 이름은 그대로 둔다
        List<Runnable> queued = new ArrayList<>();
        UiDataSources.setDocumentThread(queued::add);                  // 렌더 스레드로 넘기는 것 흉내
        cleanup.add(() -> UiDataSources.setDocumentThread(null));
        String xml = "<screen><label id='l' text='[{test.late}] [{test.mine}]'/></screen>";
        UiDocument d = doc(xml);
        UiDataSources.bindTo(d);
        d.bind("test.mine", () -> "hook");                             // onDocumentOpened 훅이 붙인 값
        assertTrue(shows(d, "[{test.late}] [hook]"));

        UiDataSources.register("test.late", () -> 7);
        UiDataSources.register("test.mine", () -> "global");
        cleanup.add(() -> UiDataSources.unregisterForTest("test.late"));
        cleanup.add(() -> UiDataSources.unregisterForTest("test.mine"));
        assertTrue(shows(d, "[{test.late}] [hook]"), "렌더 스레드에서 붙기 전에는 그대로");
        queued.forEach(Runnable::run);
        assertTrue(shows(d, "[7] [hook]"), "모드 훅이 붙인 같은 이름은 바꾸지 않는다");

        UiDocument later = doc(xml);
        UiDataSources.bindTo(later);
        assertTrue(shows(later, "[7] [global]"));
    }
}
