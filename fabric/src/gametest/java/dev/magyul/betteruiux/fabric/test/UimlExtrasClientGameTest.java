package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.KEY_J;
import static com.mojang.blaze3d.platform.InputConstants.KEY_RETURN;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * 2차 UIML 위젯(docs/uiml-extras-plan.md)을 실제 게임에서 진짜 마우스·키보드로 확인한다: 내장 API 데모의 "추가 위젯" 페이지
 * ({@code better_uiux:api_demo/extras}, 스크립트 켜짐). toggle, number, keybind, color-input(팝업 끌기), form(required)·textarea,
 * popover·오른쪽 클릭 메뉴·토스트, 단축키(Ctrl+S), 가로 scroll, 가상 list. 스크린샷은 {@code screenshots/uiml-extras-*}.
 */
@SuppressWarnings("UnstableApiUsage")
public class UimlExtrasClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        config(Map.of("scripting.enabled", "true"));
        int oldScale = ctx.computeOnClient(mc -> mc.options.guiScale().get());
        try {
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(1);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            run(ctx);
        } finally {
            ctx.runOnClient(mc -> {
                mc.gui.setScreen(null);
                mc.options.guiScale().set(oldScale);
                mc.resizeGui();
            });
            config(Map.of("scripting.enabled", "false"));
        }
    }

    private void run(ClientGameTestContext ctx) {
        open(ctx, "better_uiux:api_demo/extras");
        waitUntil(ctx, d -> Boolean.TRUE.equals(d.data("opt.sound")) && d.queryAll(".list-row").size() > 3, "onInit 이 값과 목록을 넣어야 한다");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        ctx.takeScreenshot("uiml-extras-1-initial");

        // toggle · number · keybind
        click(ctx, d -> d.query("#sound"));
        waitUntil(ctx, d -> Boolean.FALSE.equals(d.data("opt.sound")), "스위치를 누르면 opt.sound 가 false");
        click(ctx, d -> d.query("#qty"), 0.95, 0.2);                       // 오른쪽 위 + 단추
        waitUntil(ctx, d -> Double.valueOf(9).equals(d.data("opt.qty")), "+ 단추로 8 → 9");
        click(ctx, d -> d.query("#key"));
        ctx.getInput().pressKey(KEY_J);
        waitUntil(ctx, d -> "j".equals(d.data("opt.key")), "keybind 가 다음 키(J)를 받아야 한다");

        // color-input: 팝업을 열고 판을 누른다
        click(ctx, d -> d.query("#color"));
        double[] sv = ctx.computeOnClient(mc -> {
            UiElement c = doc(mc).query("#color");
            double gs = mc.getWindow().getGuiScale();
            return new double[] {(c.x() + 4 + 99) * gs, (c.y() + c.height() + 1 + 4 + 2) * gs};    // 판 오른쪽 위(채도·명도 최대)
        });
        ctx.getInput().setCursorPos(sv[0], sv[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        waitUntil(ctx, d -> !"#55AAFF".equals(d.data("opt.color")), "색 판을 누르면 색이 바뀐다");
        ctx.takeScreenshot("uiml-extras-2-color-popup");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(2);

        // form: 제목이 비면 보내지 않고 :invalid, 채우면 토스트
        click(ctx, d -> d.query("#save"));
        waitUntil(ctx, d -> "true".equals(d.query("#title").attr("aria-invalid")), "required 칸이 비면 aria-invalid");
        ctx.getInput().typeChars("Hello");
        waitUntil(ctx, d -> d.query("#title").attr("aria-invalid") == null, "고치면 풀린다");
        click(ctx, d -> d.query("#memo"));
        ctx.getInput().typeChars("a");
        ctx.getInput().pressKey(KEY_RETURN);
        ctx.getInput().typeChars("b");
        waitUntil(ctx, d -> "a\nb".equals(d.query("#memo").attr("value")), "textarea 의 Enter 는 줄바꿈");
        click(ctx, d -> d.query("#save"));
        String saved = ctx.computeOnClient(mc -> I18n.tr("demo.extras.saved"));
        waitUntil(ctx, d -> d.toasts().stream().anyMatch(t -> t.endsWith(": Hello")), "폼을 보내면 스크립트가 토스트를 띄운다(" + saved + ")");
        ctx.takeScreenshot("uiml-extras-3-form");

        // popover · 오른쪽 클릭 메뉴 · 토스트 단추 · Ctrl+S
        click(ctx, d -> d.query("#more"));
        waitUntil(ctx, d -> "true".equals(d.query("#menu").attr("open")) && d.query("#menuCopy").width() > 0, "더보기로 popover 가 열린다");
        ctx.takeScreenshot("uiml-extras-4-popover");
        click(ctx, d -> d.query("#menuCopy"));
        waitUntil(ctx, d -> "false".equals(d.query("#menu").attr("open")) && d.toasts().stream().anyMatch(t -> t.endsWith("menuCopy")), "메뉴를 고르면 닫히고 토스트");
        double[] area = center(ctx, d -> d.query("#ctxArea"), 0.5, 0.5);
        ctx.getInput().setCursorPos(area[0], area[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_RIGHT);
        waitUntil(ctx, d -> "true".equals(d.query("#ctx").attr("open")), "오른쪽 클릭으로 메뉴가 열린다");
        ctx.takeScreenshot("uiml-extras-5-context-menu");
        ctx.getInput().pressKey(KEY_ESCAPE);
        waitUntil(ctx, d -> "false".equals(d.query("#ctx").attr("open")), "Esc 로 닫힌다");
        ctx.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_S, 0,
                com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL)));
        waitUntil(ctx, d -> d.toasts().contains("Ctrl+S"), "<shortcut key=ctrl+s> 가 동작한다");

        // 가로 scroll, 가상 list: 휠
        int chipX = ctx.computeOnClient(mc -> doc(mc).queryAll(".chip").get(0).x());
        double[] hs = center(ctx, d -> d.query("#hscroll"), 0.5, 0.3);
        ctx.getInput().setCursorPos(hs[0], hs[1]);
        ctx.waitTicks(2);
        ctx.getInput().scroll(-3);
        waitUntil(ctx, d -> d.queryAll(".chip").get(0).x() < chipX, "가로 스크롤은 휠로 옆으로 움직인다");
        double[] ls = center(ctx, d -> d.query("#biglist"), 0.5, 0.5);
        ctx.getInput().setCursorPos(ls[0], ls[1]);
        ctx.waitTicks(2);
        for (int i = 0; i < 20; i++) ctx.getInput().scroll(-1);
        waitUntil(ctx, d -> d.queryAll(".list-row").stream().anyMatch(e -> d.resolveText(e.attr("text")).startsWith("#2"))
                && d.queryAll(".list-row").size() < 30, "가상 목록이 스크롤되고 보이는 줄만 있다");
        check(warnings(ctx).isEmpty(), "조작한 뒤에도 경고가 없어야 한다: " + warnings(ctx));
        ctx.takeScreenshot("uiml-extras-6-scrolled");
    }

    // ---- 도우미 ----

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiScreen s ? s.document() : null; }

    private static List<String> warnings(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> doc(mc) == null ? List.<String>of() : new ArrayList<>(doc(mc).warnings()));
    }

    private static double[] center(ClientGameTestContext ctx, Function<UiDocument, UiElement> pick, double fx, double fy) {
        return ctx.computeOnClient(mc -> {
            UiElement e = pick.apply(doc(mc));
            if (e == null) throw new AssertionError("요소가 없다");
            double gs = mc.getWindow().getGuiScale();
            return new double[] {(e.x() + e.width() * fx) * gs, (e.y() + e.height() * fy) * gs};
        });
    }

    private static void click(ClientGameTestContext ctx, Function<UiDocument, UiElement> pick) { click(ctx, pick, 0.5, 0.5); }

    private static void click(ClientGameTestContext ctx, Function<UiDocument, UiElement> pick, double fx, double fy) {
        double[] at = center(ctx, pick, fx, fy);
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    private static void waitUntil(ClientGameTestContext ctx, Predicate<UiDocument> p, String message) {
        for (int t = 0; t < 100; t++) {
            if (ctx.computeOnClient(mc -> {
                UiDocument d = doc(mc);
                try {
                    return d != null && p.test(d);
                } catch (RuntimeException e) {
                    return false;
                }
            })) return;
            ctx.waitTick();
        }
        throw new AssertionError(message + " (경고: " + warnings(ctx) + ")");
    }

    private static void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiApi.open(id));
        waitUntil(ctx, d -> {
            UiElement n = d.query("#noscript");
            return n != null && String.valueOf(n.attr("style")).contains("display") && !d.scriptBusy();
        }, id + " 이 열리고 스크립트가 돌아야 한다");
        ctx.waitTicks(3);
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
