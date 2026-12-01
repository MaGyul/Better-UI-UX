package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * 화면 닫힘 애니메이션(docs/close-anim-plan.md). 스타일시트에 {@code screen[closing]} 규칙이 있는 팩 화면은 게임으로 닫힐 때 루트에
 * {@code closing} 이 붙은 채 애니메이션 동안 남아 있다가 닫힌다. Esc 를 한 번 더 누르면 바로 닫히고, 규칙이 없는 화면은 예전처럼 바로 닫힌다.
 * 일시정지 대체(원래 화면의 onClose 로 닫힘), 팩 화면의 Esc, 스크립트 {@code game.resume()} 이 모두 같은 길({@code Gui.setScreen(null)})을 탄다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScreenCloseAnimClientGameTest implements FabricClientGameTest {
    /** 닫힘 애니메이션 길이. 테스트 틱 몇 개보다 충분히 길게(남아 있는 것을 보려고). */
    private static final int OUT_MS = 800;
    private static final String ANIM = """
            <screen>
              <style>
                @keyframes out { from { opacity: 1 } to { opacity: 0 } }
                screen[closing] .panel { animation: out %dms forwards; }
              </style>
              <panel class="panel" width="100" height="60"><label id="s" text="-"/></panel>
              <script><![CDATA[
              const game = require('uiux:game');
              globalThis.gtResume = () => game.resume();
              document.getElementById('s').setAttribute('text', 'ready');
              ]]></script>
            </screen>
            """.formatted(OUT_MS);
    /**
     * 자유 배치 상자(close-anim-plan 2단계): 열 때 패널이 0 에서 1 로 페이드 인하고, 닫을 때 페이드 아웃한다. 칸의 불투명도가 0.5 아래인 동안
     * 슬롯은 화면 밖이다(아이템은 반투명하게 그릴 수 없다).
     */
    private static final int IN_MS = 1500;
    private static final String CHEST = """
            <screen>
              <style>
                @keyframes fin { from { opacity: 0 } to { opacity: 1 } }
                @keyframes fout { from { opacity: 1 } to { opacity: 0 } }
                .panel { animation: fin %dms linear forwards; }
                screen[closing] .panel { animation: fout %dms linear forwards; }
              </style>
              <column class="panel" container-area="true" anchor="center">
                <item-grid from="0" count="27" columns="9"/>
                <item-grid from="27" count="36" columns="9"/>
              </column>
            </screen>
            """.formatted(IN_MS, OUT_MS);
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_canim/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:pause\": \"anim.uiml\", \"minecraft:container/generic_9x3\": \"chest.uiml\"}}");
        write(packs.resolve("gt_canim/chest.uiml"), CHEST);
        write(packs.resolve("gt_canim/anim.uiml"), ANIM);
        write(packs.resolve("gt_canim/plain.uiml"), "<screen><panel width=\"100\" height=\"60\"/></screen>");
        config(Map.of("screens.packs", "\"packs:gt_canim\"", "screens.enabled", "true", "scripting.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            replacedPauseEscWaitsForAnimation(ctx);
            secondEscClosesAtOnce(ctx);
            scriptResumeAnimatesToo(ctx);
            screenWithoutRulesClosesAtOnce(ctx);
            containerFadesInAndOut(ctx, world);
        } finally {
            config(Map.of("screens.packs", "\"\"", "screens.enabled", "false", "scripting.enabled", "false"));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    /** 대체한 일시정지 화면의 Esc: closing 이 붙고 화면이 남아 있다가, 애니메이션이 끝나면 게임으로 닫힌다. */
    private void replacedPauseEscWaitsForAnimation(ClientGameTestContext ctx) {
        openPause(ctx);
        long start = System.nanoTime();
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen && closing(mc)),
                "Esc 뒤 화면이 closing 상태로 남아 있어야 한다");
        waitUntil(ctx, mc -> mc.gui.screen() == null, 200, "애니메이션 뒤 게임으로 닫혀야 한다");
        long ms = (System.nanoTime() - start) / 1_000_000L;
        check(ms >= OUT_MS - 100, "애니메이션 길이만큼 기다려야 한다: " + ms + "ms");
    }

    /** 닫히는 중 Esc 를 한 번 더 누르면 바로 닫힌다. */
    private void secondEscClosesAtOnce(ClientGameTestContext ctx) {
        openPause(ctx);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(1);
        check(ctx.computeOnClient(ScreenCloseAnimClientGameTest::closing), "첫 Esc 뒤 closing 이어야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "두 번째 Esc 는 바로 닫아야 한다");
    }

    /** 스크립트 game.resume() 도 같은 닫힘 애니메이션을 탄다. */
    private void scriptResumeAnimatesToo(ClientGameTestContext ctx) {
        openPause(ctx);
        boolean ok = ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiHostScreen h && h.evalScript("gtResume()"));
        check(ok, "스크립트가 있는 화면이어야 한다");
        waitUntil(ctx, ScreenCloseAnimClientGameTest::closing, 40, "game.resume() 뒤 closing 이어야 한다");
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen), "애니메이션 동안 화면이 남아 있어야 한다");
        waitUntil(ctx, mc -> mc.gui.screen() == null, 200, "애니메이션 뒤 게임으로 닫혀야 한다");
    }

    /** closing 규칙이 없는 화면은 예전처럼 Esc 에 바로 닫힌다. */
    private void screenWithoutRulesClosesAtOnce(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> UiApi.open("packs:gt_canim/plain"));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen, 200, "팩 화면이 열려야 한다");
        ctx.waitTicks(2);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(1);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "규칙이 없으면 바로 닫아야 한다");
    }

    /**
     * 컨테이너 화면(close-anim-plan 2단계, F10c 반투명 아이템): 페이드 인 초반에도 슬롯은 제자리이고 아이템이 패널과 함께 흐리다(전에는 0.5 아래에서
     * 화면 밖으로 숨겼다). 다 보이면 불투명하다. Esc 를 누르면
     * 서버 쪽 메뉴는 바로 닫히고(든 아이템·상자 상태가 어긋나지 않는다) 화면은 closing 으로 남아 슬롯을 그리지 않다가 애니메이션 뒤 닫힌다.
     */
    private void containerFadesInAndOut(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inv, p) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv), net.minecraft.network.chat.Component.literal("GT Chest"))));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen, 200, "상자가 gt_canim 문서로 대체돼야 한다");
        String names = ctx.computeOnClient(mc -> doc(mc).resolveText("{container.name}|{container.customName}"));
        check(names.equals("GT Chest|GT Chest"), "이름을 붙인 컨테이너는 {container.name}·{container.customName} 이 그 이름이어야 한다(F10g-4): " + names);
        ctx.waitTicks(3);                                                       // 페이드 인 초반(1.5초 중 약 0.15초)
        float early = ctx.computeOnClient(mc -> ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen()).slotAlpha());
        check(ctx.computeOnClient(mc -> slot0X(mc) > -1000) && early > 0f && early < 0.6f,
                "페이드 인 초반에도 슬롯은 제자리이고 아이템은 흐려야 한다: x=" + ctx.computeOnClient(ScreenCloseAnimClientGameTest::slot0X) + ", alpha=" + early);
        ctx.takeScreenshot("close-anim-container-fading-in");
        waitUntil(ctx, mc -> ((dev.magyul.betteruiux.mc26.screen.UiContainerScreen) mc.gui.screen()).slotAlpha() >= 0.999f, 100, "다 보이면 아이템이 불투명해야 한다");
        ctx.waitTicks(10);
        long start = System.nanoTime();
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiContainerScreen && closing(mc)),
                "Esc 뒤 상자 화면이 closing 으로 남아 있어야 한다");
        check(world.getServer().computeOnServer(server -> {
            var p = server.getPlayerList().getPlayers().get(0);
            return p.containerMenu == p.inventoryMenu;
        }), "서버 쪽 메뉴는 Esc 에 바로 닫혀야 한다");
        check(ctx.computeOnClient(mc -> mc.player.containerMenu == mc.player.inventoryMenu), "클라이언트 메뉴도 바로 인벤토리로 돌아가야 한다");
        ctx.takeScreenshot("close-anim-container-closing");
        waitUntil(ctx, mc -> mc.gui.screen() == null, 200, "애니메이션 뒤 게임으로 닫혀야 한다");
        long ms = (System.nanoTime() - start) / 1_000_000L;
        check(ms >= OUT_MS - 100, "닫힘 애니메이션 길이만큼 기다려야 한다: " + ms + "ms");
        check(ctx.computeOnClient(mc -> mc.player.inventoryMenu.getSlot(9).x == 8), "닫은 뒤 공유 인벤토리 슬롯은 바닐라 자리로 돌아가야 한다");
    }

    /** 지금 컨테이너 화면의 0번 슬롯 x(화면 밖이면 -10000 근처). */
    private static int slot0X(Minecraft mc) {
        return mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s ? s.getMenu().getSlot(0).x : 0;
    }

    private static void openPause(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.pauseGame(false));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen s && "minecraft:pause".equals(s.replacedScreenId()), 200,
                "일시정지가 gt_canim 문서로 대체돼야 한다");
        waitUntil(ctx, mc -> {
            UiDocument d = doc(mc);
            UiElement s = d == null ? null : d.query("#s");
            return s != null && "ready".equals(s.attr("text")) && !d.scriptBusy() && !d.layoutPending();
        }, 200, "문서 스크립트가 돌아야 한다");
        ctx.waitTicks(2);
    }

    private static boolean closing(Minecraft mc) {
        UiDocument d = doc(mc);
        return d != null && d.isClosing() && d.root().attr(UiDocument.CLOSING_ATTR) != null;
    }

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiHostScreen h ? h.document() : null; }

    private static void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, int ticks, String what) {
        for (int i = 0; i < ticks; i++) {
            if (ctx.computeOnClient(cond::test)) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void write(Path p, String text) {
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
