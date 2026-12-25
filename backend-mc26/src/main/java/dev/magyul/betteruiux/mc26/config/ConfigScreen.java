package dev.magyul.betteruiux.mc26.config;

import dev.magyul.betteruiux.core.doc.UiActions;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 모드 설정 화면({@code config/better-uiux/config.toml} 을 게임 안에서 고친다). Fabric 은 ModMenu, NeoForge 는 모드 목록의 설정 버튼이 연다.
 * 화면은 이 모드의 모드 팩 {@code better_uiux:config}(리소스 {@code uiux/config})이다: 모드 id 네임스페이스라 사용자 팩이나 서버 팩이 바꿀 수 없다.
 * 입력 요소의 id 는 설정 키의 점을 {@code -} 로 바꾼 것이다. 저장은 {@link UiConfig#update} 로 바뀐 줄만 고친다(주석과 다른 줄은 그대로).
 */
public final class ConfigScreen {
    private static final Logger LOG = LoggerFactory.getLogger("better-uiux");
    public static final String SCREEN_ID = "better_uiux:config/index";
    public static final String PACK_ID = "better_uiux:config";

    enum Kind { BOOL, CHOICE, TEXT, NUMBER }

    /** 화면에 보이는 설정. 기본값은 {@link UiConfig#DEFAULT_TEXT} 와 각 사용처의 기본과 같다. */
    record Field(String key, Kind kind, String def) {
        String id() { return key.replace('.', '-'); }
    }

    static final List<Field> FIELDS = List.of(
            new Field("hotReload.enabled", Kind.BOOL, "true"),
            new Field("editor.enabled", Kind.BOOL, "false"),
            new Field("errors.overlay", Kind.CHOICE, "auto"),
            new Field("screens.enabled", Kind.BOOL, "false"),
            new Field("screens.packs", Kind.TEXT, ""),
            new Field("screens.foreignWidgets", Kind.CHOICE, "overlay"),
            new Field("screens.reducedMotion", Kind.BOOL, "false"),
            new Field("shaders.enabled", Kind.BOOL, "true"),
            new Field("shaders.serverShaders", Kind.BOOL, "true"),
            new Field("hud.ids", Kind.TEXT, ""),
            new Field("displays.enabled", Kind.BOOL, "true"),
            new Field("displays.server", Kind.BOOL, "true"),
            new Field("displays.maxVisible", Kind.NUMBER, "32"),
            new Field("displays.maxTextureMB", Kind.NUMBER, "128"),
            new Field("displays.maxFps", Kind.NUMBER, "30"),
            new Field("displays.maxScripted", Kind.NUMBER, "8"),
            new Field("displays.scale", Kind.NUMBER, "2"),
            new Field("scripting.enabled", Kind.BOOL, "false"),
            new Field("scripting.commands", Kind.TEXT, ""),
            new Field("scripting.modules", Kind.TEXT, "*"),
            new Field("media.remote", Kind.CHOICE, "pinned"),
            new Field("media.ffmpeg", Kind.CHOICE, "auto"),
            new Field("server.allowScripts", Kind.CHOICE, "ask"),
            new Field("server.allowOverride", Kind.BOOL, "false"),
            new Field("server.scripts", Kind.CHOICE, "off"),
            new Field("server.scriptsMessage", Kind.TEXT, ""),
            new Field("server.requireMod", Kind.BOOL, "false"),
            new Field("server.requireModMessage", Kind.TEXT, ""),
            new Field("server.sharePacks", Kind.BOOL, "true"),
            new Field("server.policy", Kind.CHOICE, "server-first"));

    private static volatile Path baseDir;
    /** 지금 열린 설정 화면(액션이 어느 화면의 것인지 안다). */
    private static Open open;

    private record Open(UiScreen screen, UiDocument doc, Screen parent) {}

    private ConfigScreen() {}

    public static void init(Path configBaseDir) { baseDir = configBaseDir; }

    /** 설정 화면의 내장 액션(UiApi.init 이 {@link UiActions#registerBuiltins} 로 한꺼번에 붙인다). */
    public static void addActions(java.util.Map<String, java.util.function.Consumer<UiActions.Context>> out) {
        out.put("better_uiux:config_save", ctx -> save());
        out.put("better_uiux:config_cancel", ctx -> back());
        out.put("better_uiux:config_folder", ctx -> openFolder());
        out.put("better_uiux:config_screens", ctx -> syncScreens(ctx.document()));
        // 다른 화면(slide_menu 레일 등)에서 설정 화면을 연다. 닫으면 지금 화면으로 돌아온다
        out.put("better_uiux:open_config", ctx -> openOver());
    }

    /** 지금 화면을 부모로 설정 화면을 연다. 이미 설정 화면이면 아무것도 하지 않는다. */
    private static void openOver() {
        Minecraft mc = Minecraft.getInstance();
        Open o = open;
        Screen current = mc.gui.screen();
        if (o != null && current == o.screen()) return;
        mc.gui.setScreen(create(current));
    }

    private static Path file() { return baseDir.resolve("config.toml"); }

    /** 설정 화면을 만든다. 화면을 불러오지 못하면 오류를 알리는 바닐라 화면을 돌려준다(확인 → {@code parent}). */
    public static Screen create(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        Path base = baseDir;
        String failure;
        if (base == null) {
            failure = "not initialized";
        } else {
            McTextMetrics metrics = new McTextMetrics(mc.font);
            try {
                UiLocation loc = UiPacks.locate(PACK_ID);
                if (loc == null) throw new IOException("UI pack " + PACK_ID + " not found");
                UiDocument doc = UiDocumentLoader.load(loc, metrics);
                fill(doc, UiConfig.load(file()));
                UiApi.fireOpened(SCREEN_ID, doc);
                UiScreen screen = new UiScreen(Component.literal(I18n.tr("better_uiux.config.screen_title")), SCREEN_ID, loc, base, metrics, doc, null,
                        UiScreen.Options.fixed());
                screen.setCloseOverride(ConfigScreen::back);             // Esc: 취소와 같다(저장하지 않는다)
                open = new Open(screen, doc, parent);
                return screen;
            } catch (IOException | UiParseException | RuntimeException e) {
                LOG.warn("[better-uiux] cannot open the config screen: {}", e.toString());
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
        }
        return new AlertScreen(() -> mc.gui.setScreen(parent), Component.literal(I18n.tr("better_uiux.config.load_failed.title")),
                Component.literal(I18n.tr("better_uiux.config.load_failed", failure)));
    }

    /** 설정 파일의 값(없으면 기본값)을 입력 요소에 채운다. 실행 인자({@code -Dbetteruiux.<키>})로 고정된 값은 바꿀 수 없게 한다. */
    static void fill(UiDocument doc, UiConfig cfg) {
        for (Field f : FIELDS) {
            UiElement el = doc.query("#" + f.id());
            if (el == null) continue;
            String v = value(cfg, f);
            if (f.kind() == Kind.BOOL) el.setAttr("checked", v.equals("true") ? "true" : null);   // 위젯처럼: 꺼짐은 속성 없음
            else el.setAttr("value", v);
            String locked = UiConfig.overrideProperty(f.key());
            if (locked != null) {
                el.setEnabled(false);
                el.setAttr("tooltip", I18n.tr("better_uiux.config.locked", "-D" + locked));
            }
        }
        UiElement status = doc.query("#status");
        if (status != null) status.setVisible(false);
        syncScreens(doc);
    }

    /** 화면 대체를 끄면 그 아래 항목(팩, 다른 모드의 버튼)은 쓰이지 않으므로 흐리게 한다. 경고는 켰을 때만 보인다. */
    public static void syncScreens(UiDocument doc) {
        UiElement toggle = doc.query("#screens-enabled");
        if (toggle == null) return;
        boolean on = dev.magyul.betteruiux.core.xml.UiNode.flagValue(toggle.attr("checked"));   // 위젯과 같은 HTML 식(결정 D9)
        for (String id : new String[] {"#screens-packs", "#screens-foreignWidgets"}) {
            UiElement el = doc.query(id);
            if (el != null && UiConfig.overrideProperty(id.substring(1).replace('-', '.')) == null) el.setEnabled(on);
        }
        UiElement warn = doc.query("#screens-warning");
        if (warn != null) warn.toggleClass("on", on);
    }

    private static String value(UiConfig cfg, Field f) {
        if (f.key().equals("screens.enabled")) return String.valueOf(dev.magyul.betteruiux.mc26.screen.ScreenReplacer.enabled(cfg));   // 예전 파일(키 없음)도 같은 규칙
        if (f.kind() == Kind.BOOL) return String.valueOf(cfg.bool(f.key(), Boolean.parseBoolean(f.def())));   // on/yes/1 도 읽는 쪽과 같게
        String v = cfg.get(f.key());
        if (f.kind() == Kind.NUMBER) return v == null || v.isBlank() ? f.def() : v.trim();
        if (f.kind() != Kind.CHOICE) return v == null ? f.def() : v;
        return v == null || v.isBlank() ? f.def() : v.trim().toLowerCase(java.util.Locale.ROOT);   // "Off" 도 읽는 쪽처럼 off
    }

    /** 입력 요소의 지금 값을 설정 파일 형식(문자열은 따옴표)으로. */
    private static String read(UiDocument doc, Field f) {
        UiElement el = doc.query("#" + f.id());
        if (el == null) return null;
        if (f.kind() == Kind.BOOL) {
            return String.valueOf(dev.magyul.betteruiux.core.xml.UiNode.flagValue(el.attr("checked")));
        }
        String v = el.attr("value");
        if (f.kind() == Kind.NUMBER) return v == null || v.isBlank() ? f.def() : v.trim();
        return v == null ? "" : v;
    }

    /** 파일의 값과 다른 것만 모은다(값은 config.toml 에 쓸 형식: 참/거짓과 숫자는 그대로, 나머지는 따옴표). 실행 인자로 고정된 키는 건드리지 않는다. */
    static Map<String, String> changes(UiDocument doc, UiConfig fileCfg) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Field f : FIELDS) {
            if (UiConfig.overrideProperty(f.key()) != null) continue;
            String now = read(doc, f);
            if (now == null) continue;
            if (f.kind() == Kind.TEXT) now = now.replace("\"", "").replace("\\", "").replaceAll("\\R", " ").trim();
            if (now.equals(value(fileCfg, f))) continue;
            out.put(f.key(), f.kind() == Kind.BOOL || f.kind() == Kind.NUMBER ? now : "\"" + now + "\"");
        }
        return out;
    }

    private static void save() {
        Open o = open;
        if (o == null) return;
        UiConfig before = UiConfig.load(file());
        Map<String, String> changes = changes(o.doc(), before);
        if (!changes.isEmpty()) {
            try {
                UiConfig.update(file(), changes);
            } catch (IOException e) {
                LOG.warn("[better-uiux] could not save the config: {}", e.toString());
                UiElement status = o.doc().query("#status");
                if (status != null) {
                    status.setText(I18n.tr("better_uiux.config.save_failed", String.valueOf(e.getMessage())));
                    status.setVisible(true);
                }
                return;
            }
            LOG.info("[better-uiux] config saved: {}", changes.keySet());
            HudManager.reset();                                            // HUD 는 설정을 한 번 읽고 기억한다: 다시 읽게 한다
            dev.magyul.betteruiux.mc26.display.DisplayManager.reset();     // UI Display 도
            dev.magyul.betteruiux.mc26.UiApi.configChanged();              // 브리지·types 도(D14)
            if (changes.containsKey("media.ffmpeg")) {
                Minecraft mc = Minecraft.getInstance();
                SystemToast.addOrUpdate(mc.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                        Component.literal(I18n.tr("better_uiux.config.title")), Component.literal(I18n.tr("better_uiux.config.media.ffmpeg.restart")));
            }
        }
        back();
    }

    /** 저장하지 않고 이전 화면으로 돌아간다. */
    private static void back() {
        Open o = open;
        if (o == null) return;
        open = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() == o.screen()) mc.gui.setScreen(o.parent());
    }

    private static void openFolder() {
        Path dir = baseDir;
        if (dir == null) return;
        try {
            Files.createDirectories(dir);
            com.mojang.blaze3d.Blaze3D.openPath(dir);
        } catch (IOException | RuntimeException e) {
            LOG.warn("[better-uiux] cannot open the config folder: {}", e.toString());
        }
    }
}
