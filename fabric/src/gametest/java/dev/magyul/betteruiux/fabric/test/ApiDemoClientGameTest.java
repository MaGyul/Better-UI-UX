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
    private static final List<String> PAGES = List.of("screen", "game", "text", "options", "worlds", "player", "media", "hud");
    /** 누르지 않는 버튼(앞부분이 같으면). */
    private static final List<String> SKIP = List.of("screen.open(", "screen.back(", "game.openScreen(", "game.openVanilla(", "game.openLink(",
            "game.openFolder('screenshots')", "worlds.create(", "await keybinds.capture(", "options.cycle(", "options.setSlider(", "options.save(",
            "new <video src=\"file:demo.webm\">");   // FFmpeg 를 받았는지에 따라 결과가 다르다(MediaClientGameTest 가 확인)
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
                worldsRejectPathsOutsideTheList(ctx);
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
        ctx.takeScreenshot("api-demo-" + page);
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
