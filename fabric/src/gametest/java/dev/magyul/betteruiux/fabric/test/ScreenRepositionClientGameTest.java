package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.screen.VanillaScreens;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/**
 * 메뉴 대체 {@link UiScreen} 의 창 크기 바꾸기(screen-replace-plan 3.6, code-issues 8.5-20): 그림자의 {@code init}(원래 화면의 {@code resize})이
 * 다른 화면으로 넘기면 지워진 대체 화면은 문서를 다시 배치하지 않는다. 바닐라 메뉴 화면은 {@code init} 에서 넘기지 않으므로 "다른 모드" 역할의
 * {@code ScreenEvents.AFTER_INIT} 리스너가 원래 옵션 화면의 크기 바꾸기 중에 타이틀 화면을 연다(Fabric 은 {@code resize} 에도 이 훅을 부른다).
 * 전에는 {@code repositionElements} 가 계속 돌아 지워진 화면의 문서를 새 크기로 배치하고 {@code ScreenModule.resized} 를 보냈다.
 * 팩 {@code gt_reposition} 을 실행 중에 쓰고, 월드 없이 돈다.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScreenRepositionClientGameTest implements FabricClientGameTest {
    /** 켜져 있으면 리스너가 원래 옵션 화면의 init 후에 타이틀 화면으로 넘긴다(한 번). */
    private static volatile boolean redirect;
    private static final AtomicInteger redirects = new AtomicInteger();
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!redirect || !(screen instanceof OptionsScreen) || client.gui.screen() == screen) return;   // 보이지 않는 그림자 원래 화면만
            redirect = false;
            redirects.incrementAndGet();
            client.gui.setScreen(new TitleScreen());
        });
        write(packs.resolve("gt_reposition/manifest.json"), "{\"format\": 1, \"replaces\": {\"minecraft:options\": \"options.uiml\"}}");
        write(packs.resolve("gt_reposition/options.uiml"), "<screen><label id=\"o\" text=\"gt options\"/></screen>");
        config(Map.of("screens.packs", "\"packs:gt_reposition\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try {
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> mc.gui.setScreen(VanillaScreens.create("minecraft:options", mc.gui.screen())));
            waitUntil(ctx, mc -> mc.gui.screen() instanceof UiScreen u && "minecraft:options".equals(u.replacedScreenId()) && u.document().viewWidth() > 0,
                    "옵션 화면이 gt_reposition 문서로 대체되고 배치돼야 한다");
            String out = ctx.computeOnClient(mc -> {
                UiScreen host = (UiScreen) mc.gui.screen();
                int laid = host.document().viewWidth();
                int w = mc.getWindow().getGuiScaledWidth() - 37, h = mc.getWindow().getGuiScaledHeight() - 23;
                redirect = true;
                try {
                    host.resize(w, h);
                } finally {
                    redirect = false;
                }
                Screen now = mc.gui.screen();
                if (redirects.get() != 1 || !(now instanceof TitleScreen) || now instanceof UiScreen)
                    return " redirects=" + redirects.get() + " screen=" + (now == null ? "null" : now.getClass().getSimpleName());
                int after = host.document().viewWidth();
                return after == laid ? "" : " viewWidth " + laid + " -> " + after + " (resize " + w + ")";
            });
            check(out.isEmpty(), "원래 화면의 init 이 타이틀로 넘긴 뒤 지워진 대체 화면은 문서를 다시 배치하지 않아야 한다:" + out);
        } finally {
            redirect = false;
            config(Map.of("screens.packs", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    // ---- 도우미 ----

    private static void waitUntil(ClientGameTestContext ctx, java.util.function.Predicate<Minecraft> cond, String what) {
        for (int i = 0; i < 200; i++) {
            if (ctx.computeOnClient(cond::test)) return;
            ctx.waitTick();
        }
        throw new AssertionError(what + ": " + ctx.computeOnClient(mc -> mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName()));
    }

    private void config(Map<String, String> changes) {
        Map<String, String> all = new java.util.LinkedHashMap<>(changes);
        String p = changes.get("screens.packs");
        if (p != null) all.put("screens.enabled", String.valueOf(!p.equals("\"\"")));
        try {
            UiConfig.update(base.resolve("config.toml"), all);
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
