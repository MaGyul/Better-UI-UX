package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.config.ConfigScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;

/**
 * 내장 팩 {@code better_uiux:slide_menu}: 일시정지 대신 왼쪽 사이드 메뉴. 타일은 {@code vanilla-place="element"} 로 바닐라 버튼을 타일 자리로
 * 옮겨 누르기를 바닐라에 맡긴다. 열림 스크린샷, 경고 없음, 타일 누르기 → 통계 화면, 돌아오면 다시 메뉴, Esc → 닫힘 애니메이션 뒤 게임.
 */
@SuppressWarnings("UnstableApiUsage")
public class SlideMenuClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        config(Map.of("screens.packs", "\"better_uiux:slide_menu\"", "screens.enabled", "true"));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            openMenu(ctx);
            waitMillis(ctx, 700);                                                    // 열림 애니메이션(타일 차례 포함)이 끝나게
            ctx.takeScreenshot("slide-menu-open");
            String warnings = ctx.computeOnClient(mc -> doc(mc).warnings() + " " + doc(mc).diagnostics());
            check(ctx.computeOnClient(mc -> doc(mc).warnings().isEmpty()), "경고가 없어야 한다: " + warnings);

            // 통계 타일: 바닐라 버튼이 타일 자리로 옮겨졌고, 누르면 바닐라 통계 화면이 열린다
            int[] at = ctx.computeOnClient(mc -> {
                UiElement t = doc(mc).query("[vanilla='gui.stats']");
                return new int[] {t.x() + t.width() / 2, t.y() + 10, t.width(), t.height()};
            });
            check(at[2] > 0 && at[3] > 0, "통계 타일이 배치돼야 한다");
            double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
            ctx.getInput().setCursorPos(at[0] * gs, at[1] * gs);
            ctx.waitTicks(2);
            ctx.takeScreenshot("slide-menu-hover");
            ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.gui.screen() instanceof StatsScreen, "통계 타일을 누르면 통계 화면이 열려야 한다");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen s && "minecraft:pause".equals(s.replacedScreenId()), "통계에서 돌아오면 메뉴여야 한다");
            ctx.waitTicks(10);

            // 레일의 설정 버튼: 나가기 바로 위, 누르면 Better UI/UX 설정 화면, Esc 로 메뉴에 돌아온다(F11c)
            int[] rail = ctx.computeOnClient(mc -> {
                UiElement s = doc(mc).query(".rail-btn.settings");
                UiElement e = doc(mc).query(".rail-btn.exit");
                return new int[] {s.x() + s.width() / 2, s.y() + s.height() / 2, s.y() + s.height(), e.y(), s.x(), e.x(), s.width()};
            });
            check(rail[6] > 0 && rail[2] <= rail[3] && rail[3] - rail[2] <= 8 && rail[4] == rail[5],
                    "설정 버튼이 나가기 바로 위에 있어야 한다: " + java.util.Arrays.toString(rail));
            ctx.getInput().setCursorPos(rail[0] * gs, rail[1] * gs);
            ctx.waitTicks(2);
            ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen s && ConfigScreen.SCREEN_ID.equals(s.uiId()), "설정 버튼을 누르면 설정 화면이 열려야 한다");
            ctx.waitTicks(5);
            ctx.takeScreenshot("slide-menu-config");
            ctx.getInput().pressKey(KEY_ESCAPE);
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen s && "minecraft:pause".equals(s.replacedScreenId()), "설정에서 Esc 면 메뉴로 돌아와야 한다");
            ctx.waitTicks(10);

            // Esc: 닫힘 애니메이션(패널이 왼쪽으로) 뒤 게임
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitTick();
            check(ctx.computeOnClient(mc -> doc(mc) != null && doc(mc).isClosing()), "Esc 뒤 닫히는 중이어야 한다");
            ctx.takeScreenshot("slide-menu-closing");
            waitUntil(ctx, mc -> mc.gui.screen() == null, "닫힘 애니메이션 뒤 게임으로 돌아가야 한다");
        } finally {
            config(Map.of("screens.packs", "\"\"", "screens.enabled", "false"));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    private static void openMenu(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.pauseGame(false));
        waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen s && "minecraft:pause".equals(s.replacedScreenId())
                && doc(mc) != null && !doc(mc).layoutPending(), "일시정지가 slide_menu 로 대체돼야 한다");
    }

    /** 애니메이션은 실제 시간으로 흐르므로 틱 수가 아니라 시간을 기다린다. */
    private static void waitMillis(ClientGameTestContext ctx, long ms) {
        long end = System.nanoTime() + ms * 1_000_000L;
        while (System.nanoTime() < end) ctx.waitTick();
    }

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiHostScreen h ? h.document() : null; }

    private static void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, String what) {
        for (int i = 0; i < 200; i++) {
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

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
