package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.config.ConfigScreen;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 설정 화면(ModMenu / NeoForge 모드 목록이 여는 {@link ConfigScreen}, 모드 팩 {@code better_uiux:config})을 실제 게임에서 확인한다:
 * 파일 값이 채워지는지, 저장하면 바뀐 줄만 고치고 주석은 남는지, Esc(취소)는 저장하지 않는지, 실행 인자로 고정된 값은 바꿀 수 없는지.
 * 실행: {@code ./gradlew :fabric:runClientGameTest}.
 */
@SuppressWarnings("UnstableApiUsage")
public class ConfigScreenClientGameTest implements FabricClientGameTest {
    private static final String CONFIG = """
            # 테스트 주석
            [hotReload]
            # 핫리로드 주석
            enabled = true

            [errors]
            overlay = "off"

            [media]
            remote = "pinned"
            """;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("better-uiux").resolve("config.toml");
        String backup = read(file);
        try {
            write(file, CONFIG);
            System.setProperty("betteruiux.media.remote", "off");          // 실행 인자로 고정한 값
            fillsAndSaves(ctx, file);
            escapeDoesNotSave(ctx, file);
            legacyPacksMeanEnabled(ctx, file);
        } finally {
            System.clearProperty("betteruiux.media.remote");
            if (backup != null) write(file, backup);
        }
    }

    private void fillsAndSaves(ClientGameTestContext ctx, Path file) {
        var parent = openScreen(ctx);
        check(ctx.computeOnClient(mc -> doc(mc).warnings()).isEmpty(), "설정 화면에 경고가 없어야 한다: " + ctx.computeOnClient(mc -> doc(mc).warnings()));
        check("true".equals(attr(ctx, "#hotReload-enabled", "checked")), "파일의 값(true)이 채워진다");
        check("off".equals(attr(ctx, "#errors-overlay", "value")), "파일의 값(off)이 채워진다: " + attr(ctx, "#errors-overlay", "value"));
        check("ask".equals(attr(ctx, "#server-allowScripts", "value")), "파일에 없는 값은 기본값: " + attr(ctx, "#server-allowScripts", "value"));
        check("off".equals(attr(ctx, "#media-remote", "value")) && "false".equals(attr(ctx, "#media-remote", "enabled")),
                "실행 인자로 고정된 값은 그 값으로 보이고 바꿀 수 없다");
        check(attr(ctx, "#screens-enabled", "checked") == null, "바닐라 화면 대체는 기본 꺼짐");
        check("false".equals(attr(ctx, "#screens-packs", "enabled")), "대체가 꺼져 있으면 팩 칸은 흐리다");
        ctx.takeScreenshot("config-1-general");

        click(ctx, "hotReload-enabled");                                     // 체크 해제
        ctx.waitTicks(2);
        check(attr(ctx, "#hotReload-enabled", "checked") == null, "체크박스를 누르면 꺼진다(속성 없음)");
        ctx.runOnClient(mc -> doc(mc).query("#hud-ids").setAttr("value", "a, \"b\""));   // 따옴표는 지운다(파서가 escape 를 모른다)
        click(ctx, "save");
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == parent), "저장하면 이전 화면으로 돌아간다");
        String saved = read(file);
        check(saved.contains("# 테스트 주석") && saved.contains("# 핫리로드 주석"), "주석은 남는다:\n" + saved);
        check(saved.contains("enabled = false"), "바뀐 값을 쓴다:\n" + saved);
        check(saved.contains("[hud]") && saved.contains("ids = \"a, b\""), "없던 섹션은 더한다:\n" + saved);
        check(saved.contains("overlay = \"off\"") && saved.contains("remote = \"pinned\""), "바뀌지 않은 값과 고정된 값은 그대로:\n" + saved);
        check(!saved.contains("[server]") && !saved.contains("[screens]"), "바꾸지 않은 기본값은 쓰지 않는다:\n" + saved);
    }

    /** 예전 설정 파일(enabled 없이 packs 만)은 켜진 것으로 본다. 끄고 저장하면 enabled = false 만 쓴다. */
    private void legacyPacksMeanEnabled(ClientGameTestContext ctx, Path file) {
        write(file, "[screens]\npacks = \"better_uiux:vanilla\"\n");
        openScreen(ctx);
        check("true".equals(attr(ctx, "#screens-enabled", "checked")), "packs 만 있는 예전 파일은 켜짐으로 보인다");
        check(attr(ctx, "#screens-packs", "enabled") == null, "켜져 있으면 팩 칸을 고칠 수 있다");
        check(ctx.computeOnClient(mc -> doc(mc).query("#screens-warning").hasClass("on")), "켜져 있으면 경고가 눈에 띈다");
        ctx.runOnClient(mc -> {
            doc(mc).query("#screens-enabled").setAttr("checked", null);
            ConfigScreen.syncScreens(doc(mc));
        });
        check("false".equals(attr(ctx, "#screens-packs", "enabled")), "끄면 팩 칸이 흐려진다");
        click(ctx, "save");
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
        String saved = read(file);
        check(saved.contains("enabled = false") && saved.contains("packs = \"better_uiux:vanilla\""), "끈 것만 쓴다:\n" + saved);
    }

    private void escapeDoesNotSave(ClientGameTestContext ctx, Path file) {
        String before = read(file);
        var parent = openScreen(ctx);
        check(attr(ctx, "#hotReload-enabled", "checked") == null, "저장한 값(false)이 다시 열 때 보인다");
        click(ctx, "hotReload-enabled");
        ctx.waitTicks(2);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);   // 처음 Esc 는 체크박스 포커스를 푼다
        ctx.waitTicks(2);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == parent), "Esc 는 이전 화면으로 돌아간다");
        check(before.equals(read(file)), "Esc(취소)는 저장하지 않는다");
    }

    /** @return 설정 화면을 열기 전의 화면(돌아갈 곳) */
    private net.minecraft.client.gui.screens.Screen openScreen(ClientGameTestContext ctx) {
        var parent = ctx.computeOnClient(mc -> mc.gui.screen());
        ctx.runOnClient(mc -> mc.gui.setScreen(ConfigScreen.create(parent)));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(ConfigScreen.SCREEN_ID));
        ctx.waitTicks(3);
        return parent;
    }

    private static UiDocument doc(net.minecraft.client.Minecraft mc) { return ((UiScreen) mc.gui.screen()).document(); }

    private static String attr(ClientGameTestContext ctx, String selector, String name) {
        return ctx.computeOnClient(mc -> {
            UiElement el = doc(mc).query(selector);
            return el == null ? null : el.attr(name);
        });
    }

    private static void click(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> {
            UiDocument d = doc(mc);
            LayoutBox b = d.findById(id);
            if (b == null) throw new AssertionError("요소 #" + id + " 없음");
            d.mousePressed(b.x + b.w / 2, b.y + b.h / 2, 0);
            d.mouseReleased(b.x + b.w / 2, b.y + b.h / 2, 0);
        });
    }

    private static String read(Path f) {
        try {
            return Files.exists(f) ? Files.readString(f, StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void write(Path f, String text) {
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
