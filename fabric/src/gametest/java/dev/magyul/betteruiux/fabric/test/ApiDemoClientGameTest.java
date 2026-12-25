package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * 내장 MC API 데모 팩({@code better_uiux:api_demo}): 목록과 모든 페이지가 열리고(스크립트 켜짐), 페이지의 "코드" 버튼을 눌렀을 때
 * 결과가 나오며 예상하지 않은 오류가 없어야 한다. 화면을 바꾸거나 게임 밖으로 나가는 버튼(다른 화면 열기, 링크, 폴더, 키 기다리기,
 * 설정 바꾸기)은 누르지 않는다. 스크린샷은 {@code screenshots/api-demo-*}.
 */
@SuppressWarnings("UnstableApiUsage")
public class ApiDemoClientGameTest implements FabricClientGameTest {
    private static final List<String> PAGES = List.of("screen", "game", "text", "options", "worlds", "player", "media", "hud", "display");
    /** 누르지 않는 버튼(앞부분이 같으면). */
    private static final List<String> SKIP = List.of("screen.open(", "screen.back(", "game.openScreen(", "game.openVanilla(", "game.openLink(",
            "game.openFolder('screenshots')", "worlds.create(", "await keybinds.capture(", "options.cycle(", "options.setSlider(", "options.save(",
            "new <video src=\"file:av-sync-test.webm\">");   // FFmpeg 를 받았는지에 따라 결과가 다르다(MediaClientGameTest 가 확인)
    /** 오류가 나야 맞는 버튼. */
    private static final Set<String> EXPECTED_ERRORS = Set.of("game.openFolder('nope')");

    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        config(Map.of("scripting.enabled", "true"));
        try {
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            open(ctx, "better_uiux:api_demo/index");
            // 코드 버튼 페이지 + 데이터 바인딩·추가 위젯 페이지(data, extras: UimlBinding/UimlExtras GameTest 가 조작해 확인한다)
            check(ctx.computeOnClient(mc -> doc(mc).queryAll(".nav").size()) == PAGES.size() + 2, "목록에 페이지마다 줄이 있어야 한다");
            ctx.takeScreenshot("api-demo-0-index");
            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                world.getServer().runCommand("give @a minecraft:diamond 3");
                for (String page : PAGES) runPage(ctx, page);
                childScreenRoundTripKeepsOneSetOfButtons(ctx);
                check(ctx.computeOnClient(mc -> UiApi.displays().all()).isEmpty(), "display 페이지를 떠나면 놓은 것도 닫힌다");
                scriptBuiltElementsInTheFirstFrame(ctx);
                worldsRejectPathsOutsideTheList(ctx);
                hudLayersFromScripts(ctx);
                ctx.runOnClient(mc -> mc.gui.setScreen(null));
            }
        } finally {
            config(Map.of("scripting.enabled", "false"));
        }
    }

    private void runPage(ClientGameTestContext ctx, String page) {
        open(ctx, "better_uiux:api_demo/" + page);
        List<String> codes = ctx.computeOnClient(mc -> {
            List<String> out = new ArrayList<>();
            for (UiElement b : doc(mc).queryAll("button.code")) out.add(b.attr("text"));
            return out;
        });
        check(!codes.isEmpty(), page + ": 데모 버튼이 만들어져야 한다");
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < codes.size(); i++) {
            String code = codes.get(i);
            if (SKIP.stream().anyMatch(code::startsWith)) continue;
            int index = i;
            ctx.runOnClient(mc -> {
                UiDocument d = doc(mc);
                d.activate(d.queryAll("button.code").get(index));
            });
            String result = null;
            for (int t = 0; t < 100; t++) {                                       // Promise(월드 목록, 자동 완성)는 몇 틱 걸린다
                ctx.waitTick();
                result = ctx.computeOnClient(mc -> result(mc, index));
                if (result != null && !result.isEmpty() && !result.equals("…")) break;
            }
            boolean error = result != null && result.startsWith("✗");
            if (result == null || result.isEmpty() || result.equals("…")) problems.add(code + " → (결과 없음)");
            else if (error != EXPECTED_ERRORS.contains(code)) problems.add(code + " → " + result);
        }
        check(problems.isEmpty(), page + " 페이지의 버튼 결과가 예상과 다르다:\n  " + String.join("\n  ", problems));
        check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), page + ": 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
        if (page.equals("player")) playerPageSlots(ctx);
        if (page.equals("display")) displayPageSign(ctx);
        ctx.takeScreenshot("api-demo-" + page);
    }

    /**
     * 깨끗한 인스턴스 확인(2026-11-28): 스크립트가 onInit 에서 만드는 요소가 0.1초쯤 늦게 나타나 화면이 깜빡였다(옵션 화면의 빈 목록이 한 프레임).
     * 이제 화면은 첫 그리기 전에 onInit 을 기다린다: 화면을 연 같은 렌더 스레드 작업 안에서(아직 한 프레임도 그리지 않았다) 버튼이 이미 있어야 한다.
     */
    private void scriptBuiltElementsInTheFirstFrame(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        for (String page : List.of("game", "screen", "text")) {
            int now = ctx.computeOnClient(mc -> {
                UiApi.open("better_uiux:api_demo/" + page);
                UiDocument d = doc(mc);
                return d == null ? -1 : d.queryAll("button.code").size();
            });
            check(now > 0, page + ": 화면을 연 직후(첫 프레임 전)에 스크립트가 만든 버튼이 있어야 한다: " + now);
        }
    }

    /**
     * 깨끗한 인스턴스 확인(2026-11-28): game 페이지에서 {@code game.openVanilla('minecraft:options')} 로 옵션에 갔다가 돌아오면 데모 버튼이
     * 한 벌 더 생겼다. 돌아올 때 닫았던 스크립트를 같은 문서에 다시 붙여 {@code onInit} 이 또 돌았기 때문이다. 이제 문서를 새로 읽어 처음부터 시작한다.
     */
    private void childScreenRoundTripKeepsOneSetOfButtons(ClientGameTestContext ctx) {
        open(ctx, "better_uiux:api_demo/game");
        int before = ctx.computeOnClient(mc -> doc(mc).queryAll("button.code").size());
        Object page = ctx.computeOnClient(mc -> mc.gui.screen());
        for (int round = 0; round < 2; round++) {
            ctx.runOnClient(mc -> {
                UiDocument d = doc(mc);
                for (UiElement b : d.queryAll("button.code")) {
                    if (b.attr("text").startsWith("game.openVanilla(")) { d.activate(b); break; }
                }
            });
            ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.options.OptionsScreen);
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            ctx.waitFor(mc -> mc.gui.screen() == page);
            ctx.waitFor(mc -> doc(mc).queryAll("button.code").size() >= before, 200);
            ctx.waitTicks(5);
            int after = ctx.computeOnClient(mc -> doc(mc).queryAll("button.code").size());
            check(after == before, "옵션에서 돌아온 뒤(" + (round + 1) + "번째) 데모 버튼 수가 같아야 한다: " + before + " → " + after);
        }
        check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "돌아온 뒤 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
    }

    /**
     * screen-replace-plan 10.3(code-issues {@code 7-container-comments}): player 페이지의 칸 태그가 플레이어 인벤토리를 그린다. 처음에 준
     * 다이아몬드 3개가 {@code <item-grid numbering="inventory">} 의 첫 칸(핫바 첫 칸)에 개수와 함께 그려지고, 모델도 그려진다.
     * 전에는 스크립트가 열린 메뉴의 36~44 를 손으로 {@code <item>} 으로 베꼈고 개수가 낡았다.
     */
    private void playerPageSlots(ClientGameTestContext ctx) {
        String bad = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            StringBuilder out = new StringBuilder();
            var first = dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedStack(d.query("#hotbar"));
            if (first == null || !first.is(net.minecraft.world.item.Items.DIAMOND) || first.getCount() != 3) out.append(" hotbar[0] ").append(first);
            if (dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedStack(d.query("#offhand")) == null) out.append(" offhand not painted");
            if (dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintedModel(d.query("#model")) == null) out.append(" model not painted");
            return out.toString();
        });
        check(bad.isEmpty(), "player 페이지의 칸·모델:" + bad);
    }

    /** display 페이지의 첫 버튼이 놓은 화면이 월드에 그려지고, 그 안의 스크립트가 거리를 적는다. */
    private void displayPageSign(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> doc(mc).activate(doc(mc).queryAll("button.code").getFirst()));
        ctx.waitFor(mc -> UiApi.displays().all().size() == 1 && UiApi.displays().all().getFirst().document() instanceof UiDocument d
                && !"-".equals(d.query("#distance").attr("text")) && dev.magyul.betteruiux.mc26.display.DisplayManager.stats().textures() == 1, 400);
        check(ctx.computeOnClient(mc -> UiApi.displays().all().getFirst().document().warnings()).isEmpty(), "놓인 화면에 경고가 없어야 한다");
        ctx.waitTicks(10);
    }

    /**
     * code-issues 8.1-2: {@code uiux:worlds} 의 delete·rename·backup 은 월드 목록의 폴더 이름만 받는다. 전에는 {@code "../saves/<월드>"} 나
     * {@code ".."} 처럼 저장 폴더 밖을 가리키는 경로도 그대로 열었다(이 월드는 열려 있어 잠금에 걸려 OperationError 였다).
     * 이제는 열기 전에 "모르는 월드" 로 거절한다.
     */
    private void worldsRejectPathsOutsideTheList(ClientGameTestContext ctx) {
        Path packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        try {
            Files.createDirectories(packs.resolve("gt_worlds"));
            Files.writeString(packs.resolve("gt_worlds/manifest.json"), "{\"format\": 1}");
            Files.writeString(packs.resolve("gt_worlds/index.uiml"), """
                    <screen>
                      <label id="rel" text="-"/><label id="dots" text="-"/><label id="rename" text="-"/><label id="abs" text="-"/><label id="list" text="-"/>
                      <script><![CDATA[
                    const worlds = require('uiux:worlds');
                    const set = (id, v) => document.getElementById(id).setAttribute('text', v);
                    async function t(id, f) { try { await f(); set(id, 'done'); } catch (e) { set(id, String(e.name) + ': ' + String(e.message)); } }
                    (async () => {
                      const list = await worlds.list();
                      const w = list.length > 0 ? list[0].id : 'missing';
                      set('list', w);
                      await t('rel', () => worlds.backup('../saves/' + w));
                      await t('dots', () => worlds.delete('..'));
                      await t('rename', () => worlds.rename('../saves/' + w, 'gt renamed'));
                      await t('abs', () => worlds.backup('C:/Windows'));
                    })();
                    ]]></script>
                    </screen>
                    """);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> UiApi.open("packs:gt_worlds/index"));
        String[] ids = {"rel", "dots", "rename", "abs"};
        for (int t = 0; t < 200; t++) {
            ctx.waitTick();
            boolean all = ctx.computeOnClient(mc -> {
                UiDocument d = doc(mc);
                if (d == null) return false;
                for (String id : ids) if ("-".equals(d.query("#" + id).attr("text"))) return false;
                return true;
            });
            if (all) break;
        }
        String unknown = ctx.computeOnClient(mc -> dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.script.module.worlds.unknown", "").trim());
        String bad = ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            StringBuilder out = new StringBuilder();
            for (String id : ids) {
                String r = d.query("#" + id).attr("text");
                if (r.equals("-") || r.equals("done") || r.startsWith("OperationError")) out.append(' ').append(id).append('=').append(r);
            }
            return out.toString() + (out.length() > 0 ? " (world " + d.query("#list").attr("text") + ")" : "");
        });
        check(bad.isEmpty(), "월드 목록 밖의 경로는 열기 전에 거절돼야 한다(" + unknown + "):" + bad);
    }

    /** 늦게 등록하는 모드 HUD 요소가 그려진 횟수. */
    private static final java.util.concurrent.atomic.AtomicInteger LATE_DRAWS = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * code-issues 8.1-12·{@code 2.3-retry}: {@code uiux:hud.hide} 는 HUD 등록부 작업(Fabric 감싸기)을 렌더 스레드에서 하고, 모르는 레이어는
     * 받지 않아(false) 숨긴 레이어 키가 늘지 않는다. 보이기·닫기는 빈 키를 지운다. 아직 등록 전이라 감싸지 못한 모드 레이어는 등록된 뒤의
     * 숨기기에서 다시 감싼다(전에는 감싼 것으로 적혀 다시 시도하지 않았다).
     */
    private void hudLayersFromScripts(ClientGameTestContext ctx) {
        Path packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        String late = "better-uiux-test:gt_late";
        try {
            Files.createDirectories(packs.resolve("gt_hudlayers"));
            Files.writeString(packs.resolve("gt_hudlayers/manifest.json"), "{\"format\": 1}");
            Files.writeString(packs.resolve("gt_hudlayers/index.uiml"), """
                    <screen>
                      <button id="a" text="a" onClick="script:a"/><button id="b" text="b" onClick="script:b"/>
                      <button id="c" text="c" onClick="script:c"/><button id="d" text="d" onClick="script:d"/>
                      <label id="ra" text="-"/><label id="rb" text="-"/><label id="rc" text="-"/><label id="rd" text="-"/>
                      <script><![CDATA[
                    const hud = require('uiux:hud');
                    const set = (id, v) => document.getElementById(id).setAttribute('text', String(v));
                    const run = (id, f) => { try { set(id, f()); } catch (e) { set(id, 'ERR ' + e.name + ': ' + e.message); } };
                    // hide 는 렌더 스레드를 기다리므로(시험에서는 틱마다 하나) 한 번에 둘까지만 부른다: 스크립트 시간 한도
                    function a() { run('ra', () => [hud.hide('gt:nope_1'), hud.hide('gt:nope_2')].join('|')); }
                    function b() { run('rb', () => [hud.hide('minecraft:hotbar'), hud.hide('%s')].join('|')); }
                    function c() { run('rc', () => hud.hide('%s')); }
                    function d() { run('rd', () => { hud.show('minecraft:hotbar'); return hud.hidden().sort().join(','); }); }
                    ]]></script>
                    </screen>
                    """.formatted(late, late));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        // 로더 훅(Fabric 감싸기)을 부르는 스레드를 적는다
        List<Boolean> onRenderThread = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.lang.reflect.Field implField;
        Object original;
        try {
            implField = dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.class.getDeclaredField("impl");
            implField.setAccessible(true);
            original = implField.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        var delegate = (dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.Impl) original;
        dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.install(new dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.Impl() {
            @Override public boolean ensureWrapped(String layer) {
                onRenderThread.add(Minecraft.getInstance().isSameThread());
                return delegate.ensureWrapped(layer);
            }
        });
        try {
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.runOnClient(mc -> UiApi.open("packs:gt_hudlayers/index"));
            ctx.waitFor(mc -> doc(mc) != null && doc(mc).query("#a") != null && !doc(mc).scriptBusy());
            ctx.waitTicks(3);
            String ra = press(ctx, "a"), rb = press(ctx, "b");
            check(ra.equals("false|false"), "모르는 레이어는 숨기지 않는다(false): " + ra);
            check(rb.equals("true|false"), "바닐라 레이어는 숨기고, 아직 등록 전인 모드 레이어는 false: " + rb);
            check(!onRenderThread.isEmpty() && !onRenderThread.contains(false), "HUD 등록부 작업은 렌더 스레드에서: " + onRenderThread);
            check(ctx.computeOnClient(mc -> hiddenKeys()).equals(Set.of("minecraft:hotbar")), "모르는 레이어는 키를 남기지 않는다: " + ctx.computeOnClient(mc -> hiddenKeys()));

            // 이제 모드가 요소를 등록한다: 다음 숨기기가 다시 감싼다
            ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                    net.minecraft.resources.Identifier.parse(late), (graphics, delta) -> LATE_DRAWS.incrementAndGet()));
            int before = LATE_DRAWS.get();
            ctx.waitTicks(5);
            check(LATE_DRAWS.get() > before, "등록한 모드 요소가 화면 뒤에서 그려져야 한다(시험의 전제)");
            String rc = press(ctx, "c"), rd = press(ctx, "d");
            check(rc.equals("true"), "등록된 뒤의 숨기기는 다시 감싸고 숨긴다: " + rc);
            check(rd.equals(late), "보이기는 바닐라 레이어를 되돌린다: " + rd);
            ctx.waitTicks(2);
            int hiddenAt = LATE_DRAWS.get();
            ctx.waitTicks(5);
            check(LATE_DRAWS.get() == hiddenAt, "숨긴 모드 요소는 그려지지 않아야 한다: " + hiddenAt + " → " + LATE_DRAWS.get());
            check(ctx.computeOnClient(mc -> hiddenKeys()).equals(Set.of(late)), "보인 레이어의 빈 키는 지운다: " + ctx.computeOnClient(mc -> hiddenKeys()));
            check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.hud.HudLayers.seen()).contains(late), "감싼 모드 레이어는 layers() 에 보인다");

            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> hiddenKeys()).isEmpty(), "닫으면 숨긴 것이 돌아오고 키도 지운다: " + ctx.computeOnClient(mc -> hiddenKeys()));
            int shownAt = LATE_DRAWS.get();
            ctx.waitTicks(3);
            check(LATE_DRAWS.get() > shownAt, "닫은 뒤 모드 요소가 다시 그려진다");
        } finally {
            dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.install(delegate);
        }
    }

    /** 버튼 #id 를 누르고 그 결과 라벨 #r&lt;id&gt; 를 기다린다. */
    private static String press(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> doc(mc).activate(doc(mc).query("#" + id)));
        return waitText(ctx, "r" + id);
    }

    /** 지금 문서의 라벨 글자가 "-" 에서 바뀔 때까지 기다린다. */
    private static String waitText(ClientGameTestContext ctx, String id) {
        for (int t = 0; t < 200; t++) {
            ctx.waitTick();
            String v = ctx.computeOnClient(mc -> doc(mc) == null || doc(mc).query("#" + id) == null ? "-" : doc(mc).query("#" + id).attr("text"));
            if (!"-".equals(v)) return v;
        }
        throw new AssertionError("#" + id + " 가 채워져야 한다: " + ctx.computeOnClient(mc -> doc(mc) == null ? "no doc" : doc(mc).warnings() + " " + doc(mc).diagnostics()));
    }

    /** {@code HudLayers.HIDDEN} 의 키(빈 주인 집합이 남는지 본다). */
    @SuppressWarnings("unchecked")
    private static Set<String> hiddenKeys() {
        try {
            java.lang.reflect.Field f = dev.magyul.betteruiux.mc26.hud.HudLayers.class.getDeclaredField("HIDDEN");
            f.setAccessible(true);
            return Set.copyOf(((Map<String, ?>) f.get(null)).keySet());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String result(Minecraft mc, int index) {
        UiDocument d = doc(mc);
        if (d == null) return null;
        List<UiElement> buttons = d.queryAll("button.code");
        if (index >= buttons.size()) return null;
        UiElement r = buttons.get(index).parent().query(".result");
        return r == null ? null : r.attr("text");
    }

    /** 문서를 열고 스크립트의 onInit 이 "스크립트 꺼짐" 안내를 숨길 때까지 기다린다. */
    private void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiApi.open(id));
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (int t = 0; t < 200; t++) {
            ctx.waitTick();
            seen.addAll(ctx.computeOnClient(mc -> doc(mc) == null ? List.<String>of() : new ArrayList<>(doc(mc).warnings())));
            boolean ok = ctx.computeOnClient(mc -> {
                UiDocument d = doc(mc);
                UiElement n = d == null ? null : d.query("#noscript");
                return n != null && String.valueOf(n.attr("style")).contains("display") && !d.scriptBusy();
            });
            if (ok) {
                ctx.waitTicks(3);
                return;
            }
        }
        throw new AssertionError(id + " 이 열리고 스크립트가 돌아야 한다: " + ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null"
                : mc.gui.screen().getClass().getName() + " id=" + (mc.gui.screen() instanceof UiScreen u ? u.uiId() : "-") + " warnings=" + seen
                + " nav=" + (doc(mc) == null ? "-" : doc(mc).queryAll(".nav").size()) + " noscript=" + (doc(mc) == null || doc(mc).query("#noscript") == null ? "-" : doc(mc).query("#noscript").node().attributes())
                + " config=" + readConfig()));
    }

    private String readConfig() {
        try {
            return java.nio.file.Files.readString(base.resolve("config.toml")).replaceAll("(?m)^#.*\\R", "").replaceAll("\\R", "|");
        } catch (IOException e) {
            return e.toString();
        }
    }

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiScreen s ? s.document() : null; }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
