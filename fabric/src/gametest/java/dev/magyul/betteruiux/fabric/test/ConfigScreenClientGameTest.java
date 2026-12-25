package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.RemoteAccess;
import dev.magyul.betteruiux.mc26.config.ConfigScreen;
import dev.magyul.betteruiux.mc26.screen.ScreenReplacer;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.sync.ServerSync;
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
            System.clearProperty("betteruiux.media.remote");
            normalizedValuesAndCamelCaseLock(ctx, file);
            readersNormalizeChoices(file);
            f8SaysNotEditable(ctx, file);
        } finally {
            System.clearProperty("betteruiux.media.remote");
            System.clearProperty("betteruiux.hotReload.enabled");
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
        check("true".equals(attr(ctx, "#displays-enabled", "checked")) && "true".equals(attr(ctx, "#displays-server", "checked")) && "32".equals(attr(ctx, "#displays-maxVisible", "value"))
                && "128".equals(attr(ctx, "#displays-maxTextureMB", "value")) && "2".equals(attr(ctx, "#displays-scale", "value")), "[displays] 의 기본값이 보인다");
        ctx.takeScreenshot("config-1-general");
        pressTab(ctx, mc -> mc.font.width(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.config.tab.general")) + 24);   // 화면과 HUD 탭의 맨 아래: UI Display
        ctx.waitTicks(3);
        for (int i = 0; i < 20; i++) ctx.runOnClient(mc -> doc(mc).mouseScrolled(mc.gui.screen().width / 2, mc.gui.screen().height / 2, -1));
        ctx.waitTicks(5);
        ctx.takeScreenshot("config-1-displays");
        pressTab(ctx, mc -> 8);
        ctx.waitTicks(3);

        click(ctx, "hotReload-enabled");                                     // 체크 해제
        ctx.waitTicks(2);
        check(attr(ctx, "#hotReload-enabled", "checked") == null, "체크박스를 누르면 꺼진다(속성 없음)");
        ctx.runOnClient(mc -> doc(mc).query("#hud-ids").setAttr("value", "a, \"b\""));   // 따옴표는 지운다(파서가 escape 를 모른다)
        ctx.runOnClient(mc -> doc(mc).query("#displays-maxFps").setAttr("value", "60"));
        click(ctx, "save");
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
        check(ctx.computeOnClient(mc -> mc.gui.screen() == parent), "저장하면 이전 화면으로 돌아간다");
        String saved = read(file);
        check(saved.contains("# 테스트 주석") && saved.contains("# 핫리로드 주석"), "주석은 남는다:\n" + saved);
        check(saved.contains("enabled = false"), "바뀐 값을 쓴다:\n" + saved);
        check(saved.contains("[hud]") && saved.contains("ids = \"a, b\""), "없던 섹션은 더한다:\n" + saved);
        check(saved.contains("[displays]") && saved.contains("maxFps = 60") && !saved.contains("maxVisible"), "숫자는 따옴표 없이, 바꾼 것만 쓴다:\n" + saved);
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

    /**
     * 4-jvm-keys / 4-bool / 4-trim: 원래 대소문자 실행 인자({@code -Dbetteruiux.hotReload.enabled})도 잠그고 그 이름을 보여 주며 저장하지 않는다.
     * {@code on} 은 켜짐, {@code " Off "} 는 off 로 보이고, 아무것도 바꾸지 않고 저장하면 파일을 다시 쓰지 않는다.
     */
    private void normalizedValuesAndCamelCaseLock(ClientGameTestContext ctx, Path file) {
        write(file, "[hotReload]\nenabled = true\n\n[editor]\nenabled = on\n\n[errors]\noverlay = \" Off \"\n");
        System.setProperty("betteruiux.hotReload.enabled", "false");
        try {
            openScreen(ctx);
            check(attr(ctx, "#hotReload-enabled", "checked") == null, "원래 대소문자 실행 인자의 값(false)이 보인다");
            check("false".equals(attr(ctx, "#hotReload-enabled", "enabled")), "원래 대소문자 실행 인자로 잠긴다");
            String tip = attr(ctx, "#hotReload-enabled", "tooltip");
            check(tip != null && tip.contains("-Dbetteruiux.hotReload.enabled"), "잠금 안내는 실제로 쓴 인자 이름: " + tip);
            check("true".equals(attr(ctx, "#editor-enabled", "checked")), "enabled = on 은 켜짐으로 보인다");
            check("off".equals(attr(ctx, "#errors-overlay", "value")), "\" Off \" 는 off 로 보인다: " + attr(ctx, "#errors-overlay", "value"));
            String before = read(file);
            ctx.runOnClient(mc -> doc(mc).query("#hotReload-enabled").setAttr("checked", "true"));   // 잠긴 칸이 어떻게든 바뀌어도
            click(ctx, "save");
            ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
            check(before.equals(read(file)), "잠긴 키와 표기만 다른 값(on, \" Off \")은 다시 쓰지 않는다:\n" + read(file));
        } finally {
            System.clearProperty("betteruiux.hotReload.enabled");
        }
    }

    /** 4-trim: 낱말 설정을 읽는 곳(원격 미디어, 다른 모드 버튼 정책, 서버 정책)도 공백·대소문자를 무시하고, 모르는 값은 기본값. */
    private void readersNormalizeChoices(Path file) {
        write(file, "[media]\nremote = \" Off \"\n\n[screens]\nforeignWidgets = \" Hide \"\n\n[server]\npolicy = \"Local-First\"\n");
        UiConfig cfg = UiConfig.load(file);
        check("off".equals(RemoteAccess.mode(cfg)), "media.remote \" Off \" 는 off: " + RemoteAccess.mode(cfg));
        check("hide".equals(ScreenReplacer.foreignPolicy("", cfg)), "foreignWidgets \" Hide \" 는 hide: " + ScreenReplacer.foreignPolicy("", cfg));
        check("vanilla".equals(ScreenReplacer.foreignPolicy("vanilla", cfg)), "팩 manifest 의 값이 우선");
        check(ServerSync.localFirst(cfg), "server.policy \"Local-First\" 는 local-first");
        write(file, "[media]\nremote = \"ON\"\n\n[screens]\nforeignWidgets = \"sometimes\"\n\n[server]\npolicy = \"local first\"\n");
        cfg = UiConfig.load(file);
        check("on".equals(RemoteAccess.mode(cfg)), "media.remote \"ON\" 은 on");
        check("overlay".equals(ScreenReplacer.foreignPolicy("", cfg)), "모르는 foreignWidgets 는 overlay");
        check(!ServerSync.localFirst(cfg), "모르는 server.policy 는 server-first");
    }

    /**
     * 5-f8-not-editable: 에디터를 켜 두었어도 설정 화면에서 F8 은 "편집할 수 없다" 고 안내한다. 전에는 {@code editorEnabled=false} 로 만든 화면이라
     * "에디터가 꺼져 있다(... [editor] enabled = true)" 고 했다. 화면은 그대로 열려 있다.
     */
    private void f8SaysNotEditable(ClientGameTestContext ctx, Path file) {
        write(file, "[editor]\nenabled = true\n");
        openScreen(ctx);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F8);
        ctx.waitTicks(2);
        String said = lastChat(ctx);
        String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.host.editor.not_editable");
        check(said.contains(want), "F8 은 편집할 수 없다고 안내해야 한다: " + said);
        check(!said.contains("[editor] enabled"), "에디터가 켜져 있으면 꺼져 있다고 하지 않는다: " + said);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(ConfigScreen.SCREEN_ID) && s.editor() == null),
                "설정 화면은 에디터 없이 그대로 열려 있어야 한다");
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
    }

    /** 채팅의 가장 새 메시지(없으면 빈 글). */
    @SuppressWarnings("unchecked")
    private static String lastChat(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            try {
                var f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
                f.setAccessible(true);
                var all = (java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage>) f.get(mc.gui.hud.getChat());
                return all.isEmpty() ? "" : all.get(0).content().getString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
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

    /** 탭 머리글을 누른다({@code x} 는 머리글 왼쪽에서부터). */
    private static void pressTab(ClientGameTestContext ctx, java.util.function.ToIntFunction<net.minecraft.client.Minecraft> x) {
        ctx.runOnClient(mc -> {
            LayoutBox tabs = find(doc(mc).layout(), "tabs");
            int px = tabs.x + x.applyAsInt(mc), py = tabs.y + 5;
            doc(mc).mousePressed(px, py, 0);
            doc(mc).mouseReleased(px, py, 0);
        });
    }

    private static LayoutBox find(LayoutBox b, String tag) {
        if (b.tag().equals(tag)) return b;
        for (LayoutBox c : b.children) {
            LayoutBox f = find(c, tag);
            if (f != null) return f;
        }
        return null;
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
