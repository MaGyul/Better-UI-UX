package dev.magyul.betteruiux.mc26;


import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.screen.DevErrors;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiSources;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.doc.source.UiRef;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** id 로 UI 문서를 찾아 Screen 으로 연다. 로더(Fabric/NeoForge)의 명령/키바인드가 호출하는 공통 진입점. */
public final class UiOpener {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private UiOpener() {}

    /** 개발용: JVM 속성 -Dbetteruiux.autoopen=&lt;id&gt; 가 있으면 해당 화면을 연다(-Dbetteruiux.autoedit=true 면 에디터까지). */
    public static void autoOpenIfRequested(Path baseDir) {
        String id = System.getProperty("betteruiux.autoopen");
        if (id != null && !id.isBlank()) open(id, baseDir, Boolean.getBoolean("betteruiux.autoedit"));
    }

    public static java.util.List<String> commaList(String s) {
        if (s == null || s.isBlank()) return java.util.List.of();
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String part : s.split(",")) if (!part.isBlank()) out.add(part.trim());
        return out;
    }

    /** 설정 파일로 화면 옵션을 만든다. */
    public static UiScreen.Options options(UiConfig config, boolean editor) {
        return new UiScreen.Options(config.bool("hotReload.enabled", true), config.bool("editor.enabled", false), editor,
                config.bool("scripting.enabled", false), commaList(config.get("scripting.commands")));
    }

    /** @param baseDir {@code <gameDir>/config/better-uiux} (설정 파일 {@code config.toml}, UI 폴더 {@code ui/}) */
    public static void open(String id, Path baseDir) { open(id, baseDir, false); }

    /** @param editor true 면 화면이 열리자마자 인게임 에디터를 켠다(설정에서 에디터가 꺼져 있으면 안내만 한다). */
    public static void open(String id, Path baseDir, boolean editor) { open(id, baseDir, editor, null); }

    /** 스크립트가 연 하위 화면: 닫으면 {@code parent} 로 돌아간다. 렌더 스레드에서. */
    public static void openChild(String id, net.minecraft.client.gui.screens.Screen parent) { openChild(id, parent, true); }

    /**
     * {@link #openChild(String, net.minecraft.client.gui.screens.Screen)} 와 같고, {@code trusted} 가 false 면 연 화면을 사용자 동작 없이 열린 화면으로 적는다
     * ({@link dev.magyul.betteruiux.mc26.screen.UserActivation}: 그 화면의 스크립트는 실제 입력 없이 인벤토리를 바꾸지 못한다).
     */
    public static void openChild(String id, net.minecraft.client.gui.screens.Screen parent, boolean trusted) {
        Path dir = UiApi.baseDirOrNull();
        if (dir != null) open(id, dir, false, parent, trusted);
    }

    private static void open(String id, Path baseDir, boolean editor, net.minecraft.client.gui.screens.Screen parent) {
        open(id, baseDir, editor, parent, true);
    }

    private static void open(String id, Path baseDir, boolean editor, net.minecraft.client.gui.screens.Screen parent, boolean trusted) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> dev.magyul.betteruiux.mc26.screen.UserActivation.open(trusted, () -> {
            // 컨테이너 위에 여는 하위 화면: 그것이 게임으로 닫히면 서버에서도 닫는다(screen-replace-plan 3.2). 미룬 사이 닫혔으면 무장하지 않는다
            if (parent != null) dev.magyul.betteruiux.mc26.screen.ContainerGuard.armIfOpen(mc);
            Path userDir = baseDir.resolve("ui");
            UiConfig config = UiConfig.load(baseDir.resolve("config.toml"));
            UiScreen.Options options = new UiScreen.Options(
                    config.bool("hotReload.enabled", true), config.bool("editor.enabled", false), editor,
                    config.bool("scripting.enabled", false), commaList(config.get("scripting.commands")));
            McTextMetrics metrics = new McTextMetrics(mc.font);
            UiLocation loc;
            String docId;                                             // 문서 id: 팩이면 정규화한 것(packs:shop → packs:shop/index)
            boolean pack = UiRef.parse(id) != null;
            if (pack) {
                loc = UiPacks.locate(id);
                if (loc == null) {
                    String msg = I18n.tr("better_uiux.open.pack_screen_missing", id, "/uiux packs");
                    DevErrors.openFailed(mc, "/uiux open " + id, dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, msg), msg);
                    return;
                }
                if (loc.source() instanceof dev.magyul.betteruiux.core.doc.source.PackSource ps
                        && ps.pack().kind() == dev.magyul.betteruiux.core.doc.source.UiPack.Kind.SERVER) {
                    say(mc, I18n.tr("better_uiux.open.server_only", id));   // 스크립트 동의·서버 동작이 서버 화면으로 열릴 때만 맞게 동작한다
                    return;
                }
                docId = loc.id();
            } else if (UiSources.validId(id)) {
                loc = UiLocation.legacy(userDir, id + ".uiml");
                docId = id;
            } else {
                say(mc, I18n.tr("better_uiux.ui.bad_id", id));
                return;
            }
            try {
                UiDocument doc = UiDocumentLoader.load(loc, metrics);
                UiApi.fireOpened(docId, doc);
                UiScreen screen = new UiScreen(Component.literal(docId), docId, loc, baseDir, metrics, doc, null, options);
                screen.setParent(parent);
                mc.gui.setScreen(screen);
            } catch (NoSuchFileException e) {
                String unsaved = NewDocs.get(loc);                // 에디터에서 새로 만들었지만 아직 저장하지 않은 화면
                if (unsaved == null) {
                    String msg = pack ? I18n.tr("better_uiux.open.missing_in_pack", id, loc.path()) : I18n.tr("better_uiux.open.missing_file", id, "config/better-uiux/ui/" + id + ".uiml");
                    DevErrors.openFailed(mc, "/uiux open " + id, dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, msg), msg);
                    return;
                }
                try {
                    UiDocument doc = UiDocumentLoader.loadText(loc, unsaved, metrics);
                    UiScreen screen = new UiScreen(Component.literal(docId), docId, loc, baseDir, metrics, doc, null, options);
                    screen.setParent(parent);                         // 성공 경로와 같다: Esc 가 부모로 돌아간다(screen-replace-plan 3.5)
                    mc.gui.setScreen(screen);
                } catch (IOException | UiParseException ex) {
                    String msg = I18n.tr("better_uiux.open.read_failed", id, ex.getMessage());
                    DevErrors.openFailed(mc, "/uiux open " + id, ex instanceof UiParseException pe ? pe.diagnostic() : dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, msg), msg);
                }
            } catch (UiParseException e) {
                // 문법 오류여도 화면은 열어 오류 띠를 보여준다. 파일을 고쳐 저장하면 핫리로드로 바로 나타난다.
                String msg = I18n.tr("better_uiux.ui.xml_error", e.line(), e.getMessage());
                LOG.warn("[better-uiux] '{}': {}", id, msg);
                UiScreen screen = new UiScreen(Component.literal(docId), docId, loc, baseDir, metrics, null, msg, options);
                if (DevErrors.enabled()) screen.setLoadError(e.diagnostic());   // 오류 화면: 위치와 코드 프레임까지
                screen.setParent(parent);                             // 오류 화면도 Esc 가 부모로 돌아간다(전에는 게임으로 갔다. screen-replace-plan 3.5)
                mc.gui.setScreen(screen);
            } catch (IOException e) {
                String msg = I18n.tr("better_uiux.open.read_failed", id, e.getMessage());
                DevErrors.openFailed(mc, "/uiux open " + id, dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, msg), msg);
            }
        }));
    }

    /** 열린 화면이 하나도 없는 빈 에디터를 연다(/uiux editor): 안에서 File 로 편집할 화면을 고르거나 새로 만든다. 에디터가 꺼져 있으면 안내만 한다. */
    public static void openBlankEditor(Path baseDir) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            Path userDir = baseDir.resolve("ui");
            UiConfig config = UiConfig.load(baseDir.resolve("config.toml"));
            if (!config.bool("editor.enabled", false)) {
                say(mc, editorDisabled());
                return;
            }
            UiScreen.Options options = new UiScreen.Options(
                    config.bool("hotReload.enabled", true), true, true,
                    config.bool("scripting.enabled", false), commaList(config.get("scripting.commands")));
            McTextMetrics metrics = new McTextMetrics(mc.font);
            mc.gui.setScreen(new UiScreen(Component.literal("editor"), UiScreen.BLANK_ID, userDir, metrics, null, null, options));
        });
    }

    /** "에디터가 꺼져 있다" 안내(두 자리: 설정 파일, 켜는 줄). F8·{@code /uiux editor} 가 함께 쓴다. */
    public static String editorDisabled() {
        return I18n.tr("better_uiux.host.editor.disabled", "config/better-uiux/config.toml", "[editor] enabled = true");
    }

    public static void say(Minecraft mc, String msg) {
        LOG.warn("[better-uiux] {}", msg);
        mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[better-uiux] " + msg));
    }
}
