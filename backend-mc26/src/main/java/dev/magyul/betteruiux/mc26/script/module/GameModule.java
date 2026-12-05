package dev.magyul.betteruiux.mc26.script.module;


import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.ContainerGuard;
import dev.magyul.betteruiux.mc26.screen.ScreenClose;
import dev.magyul.betteruiux.mc26.screen.ScreenReplacer;
import dev.magyul.betteruiux.mc26.screen.UserActivation;
import dev.magyul.betteruiux.mc26.screen.VanillaScreens;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * {@code uiux:game} (WRITE): 게임 수준의 동작. 바닐라 화면 열기, 게임으로 돌아가기, 월드에서 나가기, 게임 끄기, 링크/폴더 열기.
 * 타이틀 화면과 일시정지 화면을 다시 만들 때 필요한 것들이다.
 */
public final class GameModule implements ScriptModule {
    static final String NAME = "uiux:game";
    private static final List<String> FUNCTIONS = List.of("info", "splash", "screens", "openScreen", "openVanilla", "resume", "disconnect", "quit",
            "openLink", "openFolder");
    /** openFolder 로 열 수 있는 게임 폴더. */
    private static final List<String> FOLDERS = List.of("screenshots", "resourcepacks", "saves", "uiuxpacks", "shaderpacks", "logs");

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** {version, launchedVersion, inWorld, singleplayer, multiplayerServer, demo, multiplayerAllowed, paused, versionText}. */
                  get info() { return host.call('info'); },
                  /** 타이틀 화면의 스플래시 문구(원래 타이틀 화면이 고른 것과 같다). 옵션에서 껐거나 타이틀 화면이 아니면 null. */
                  splash() { return host.call('splash'); },
                  /** openScreen/openVanilla 로 열 수 있는 바닐라 화면 id. */
                  screens() { return host.call('screens'); },
                  /** 화면을 연다: 바닐라 id(minecraft:options ...)면 대체 팩이 있으면 그 화면이, 팩 화면 id(packs:x)면 그 화면이 열린다. 닫으면 지금 화면으로 돌아온다. */
                  openScreen(id) { host.call('openScreen', String(id)); },
                  /** 대체하지 않은 원래 바닐라 화면을 연다(아직 다시 만들지 않은 하위 화면). */
                  openVanilla(id) { host.call('openVanilla', String(id)); },
                  /** 화면을 닫고 게임으로 돌아간다(월드 안에서). 열린 컨테이너는 Esc 처럼 서버에서도 닫는다. */
                  resume() { host.call('resume'); },
                  /** 월드/서버에서 나간다. */
                  disconnect() { host.call('disconnect'); },
                  /** 게임을 끈다. */
                  quit() { host.call('quit'); },
                  /** 바닐라 확인 창을 거쳐 웹 링크(http/https)를 연다. */
                  openLink(url) { host.call('openLink', String(url)); },
                  /** 게임 폴더를 연다: screenshots, resourcepacks, saves, uiuxpacks, shaderpacks, logs. */
                  openFolder(name) { host.call('openFolder', String(name)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) { return (fn, args) -> call(ctx, fn, args); }

    private static Screen current() { return Minecraft.getInstance().gui.screen(); }

    /** 이 문서가 대체한 원래 타이틀 화면이 고른 스플래시(없으면 null). */
    private static String splashText(ModuleContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideSplashTexts().get()) return null;
        net.minecraft.client.gui.screens.TitleScreen title = null;
        if (current() instanceof dev.magyul.betteruiux.mc26.screen.UiHostScreen h && h.document() == ctx.document() && h.shadow() != null
                && h.shadow().original instanceof net.minecraft.client.gui.screens.TitleScreen t) {
            title = t;
        }
        try {
            Object renderer = null;
            if (title != null) {
                java.lang.reflect.Field f = net.minecraft.client.gui.screens.TitleScreen.class.getDeclaredField("splash");
                f.setAccessible(true);
                renderer = f.get(title);
            }
            if (renderer == null) renderer = mc.gui.splashManager().getSplash();
            if (renderer == null) return null;
            java.lang.reflect.Field c = net.minecraft.client.gui.components.SplashRenderer.class.getDeclaredField("splash");
            c.setAccessible(true);
            return ((net.minecraft.network.chat.Component) c.get(renderer)).getString();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Object call(ModuleContext ctx, String fn, List<Object> args) {
        Minecraft mc = Minecraft.getInstance();
        return switch (fn) {
            case "info" -> ctx.onRender(() -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("version", net.minecraft.SharedConstants.getCurrentVersion().name());
                m.put("launchedVersion", mc.getLaunchedVersion());
                m.put("inWorld", mc.level != null);
                m.put("singleplayer", mc.hasSingleplayerServer());
                m.put("multiplayerServer", mc.isMultiplayerServer());
                m.put("demo", mc.isDemo());
                m.put("multiplayerAllowed", mc.allowsMultiplayer());
                m.put("paused", mc.isPaused());
                String vt = "Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name();   // 타이틀 화면 왼쪽 아래 글자(바닐라와 같다)
                if (mc.isDemo()) vt += " Demo";
                if (Minecraft.checkModStatus().shouldReportAsModified()) vt += net.minecraft.client.resources.language.I18n.get("menu.modded");
                m.put("versionText", vt);
                return m;
            });
            case "splash" -> ctx.onRender(() -> splashText(ctx));
            case "screens" -> VanillaScreens.openable();
            case "openScreen", "openVanilla" -> {
                String id = ModuleArgs.str(args, 0, "id").trim();
                boolean vanilla = fn.equals("openVanilla");
                ctx.onRender(() -> {
                    Screen parent = current();
                    // 사용자 동작 없이(HUD, 입력 없는 화면) 연 화면은 그 화면의 스크립트도 실제 입력 없이 인벤토리를 바꾸지 못한다(code-issues 8.1-14)
                    boolean trusted = UserActivation.allowed(ctx.document());
                    if (!vanilla && VanillaScreens.entry(id) == null && id.contains(":")) {
                        UiOpener.openChild(id, parent, trusted);     // 팩 화면
                        return null;
                    }
                    Screen s = VanillaScreens.create(id, parent);
                    if (s == null) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.game.unknown_screen", id));
                    ContainerGuard.armIfOpen(mc);                    // 컨테이너 위에 열었다: 그 화면이 게임으로 닫히면 서버에서도 닫는다(screen-replace-plan 3.2)
                    if (vanilla) ScreenReplacer.openWithoutReplacing(s);
                    else UserActivation.open(trusted, () -> mc.gui.setScreen(s));   // 대체 화면은 setScreen 안에서 만들어진다
                    return null;
                });
                yield null;
            }
            case "resume" -> {
                ctx.onRender(() -> {
                    if (mc.level != null) ScreenClose.toGame(mc);   // 열린 컨테이너는 서버에서도 닫는다(code-issues 8.5-2)
                    return null;
                });
                yield null;
            }
            case "disconnect" -> {
                ctx.onRenderLater(() -> {
                    if (mc.level != null) mc.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
                });
                yield null;
            }
            case "quit" -> {
                ctx.onRenderLater(mc::stop);
                yield null;
            }
            case "openLink" -> {
                URI uri;
                try {
                    uri = URI.create(ModuleArgs.str(args, 0, "url").trim());
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.game.bad_link"));
                }
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if (!scheme.equals("http") && !scheme.equals("https")) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.game.bad_link"));
                ctx.onRender(() -> {
                    net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(current(), uri);
                    return null;
                });
                yield null;
            }
            case "openFolder" -> {
                String name = ModuleArgs.str(args, 0, "name").trim().toLowerCase(Locale.ROOT);
                if (!FOLDERS.contains(name)) {
                    throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.game.bad_folder", String.join(", ", FOLDERS)));
                }
                ctx.onRenderLater(() -> {
                    Path dir = name.equals("resourcepacks") ? mc.getResourcePackDirectory() : mc.gameDirectory.toPath().resolve(name);
                    try {
                        Files.createDirectories(dir);
                        com.mojang.blaze3d.Blaze3D.openPath(dir);
                    } catch (java.io.IOException | RuntimeException e) {
                        throw new DomError("OperationError", String.valueOf(e.getMessage()));
                    }
                });
                yield null;
            }
            default -> null;
        };
    }
}
