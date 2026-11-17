package dev.magyul.betteruiux.mc26.screen;


import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 바닐라(또는 모드) 화면을 UI 팩의 화면으로 바꿔 끼운다. 로더 훅이 화면이 열리기 직전에 {@link #intercept} 를 부른다
 * (Fabric: {@code Gui.setScreen} mixin, NeoForge: {@code ScreenEvent.Opening}).
 *
 * <p>규칙:
 * <ul>
 *   <li>설정 {@code [screens] packs} 에 적힌 팩의 manifest {@code replaces} 만 적용된다(기본은 아무것도 바꾸지 않는다).</li>
 *   <li>화면 id 는 정확한 클래스로 정한다({@link VanillaScreens}). 다른 모드가 상속해 바꾼 화면은 바닐라 id 를 받지 않는다.</li>
 *   <li>원래 화면은 그림자({@link ShadowScreen})로 만들어 두고, 다른 모드가 붙인 위젯과 이벤트를 이어 준다.</li>
 *   <li>팩 화면을 읽지 못하면 원래 화면을 그대로 연다.</li>
 * </ul>
 * 렌더 스레드에서만 불린다.
 */
public final class ScreenReplacer {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final Set<Screen> BYPASS = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile Path baseDir;
    private static boolean busy;

    /** 마지막으로 열린 화면에 대한 기록(/uiux screens 진단용). */
    record Last(String screenId, String className, String result) {}

    /** 이미 로그에 남긴 교체 실패(화면 id | 오류 키). 팩을 다시 찾으면 비운다. */
    private static final Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** {@code /uiux packs reload}: 같은 교체 실패도 다시 로그에 남긴다. */
    public static void clearReported() { REPORTED.clear(); }

    /**
     * 교체 실패는 오류 화면을 띄우지 않는다(원래 화면이 그대로 보이므로). 대신 위치·코드 프레임·스택까지 콘솔에 남긴다.
     * 같은 화면의 같은 실패는 팩을 다시 찾기 전까지 한 번만.
     */
    private static void replaceFailed(String screenId, String uiId, dev.magyul.betteruiux.core.diag.UiDiagnostic d) {
        if (REPORTED.add(screenId + "|" + d.key())) LOG.warn("[better-uiux] screen replace failed: {} -> {}\n{}", screenId, uiId, d.describe());
    }

    private static volatile Last last = new Last("", "", "");

    private ScreenReplacer() {}

    public static void init(Path dir) { baseDir = dir; }

    /** 로더가 화면 init 직후, 다른 모드의 init 훅보다 먼저 부른다(바닐라 위젯 목록을 찍는다). */
    public static void earlyPostInit(Screen s) { ShadowScreen.onEarlyPostInit(s); }

    /** {@code /uiux screens}: 지금 화면의 id 와 대체 여부, 다른 모드가 붙인 위젯. */
    public static int command() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            Screen cur = mc.gui.screen();
            java.util.function.Consumer<String> say = line -> mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal(line));
            Path dir = baseDir;
            UiConfig config = dir == null ? null : UiConfig.load(dir.resolve("config.toml"));
            List<String> packs = config == null ? List.of() : activePacks(config);
            say.accept(I18n.tr("better_uiux.screens.cmd.active", packs.isEmpty() ? "-" : String.join(", ", packs)));
            if (cur instanceof UiScreen ui && ui.shadow() != null) {
                ShadowScreen sh = ui.shadow();
                say.accept(I18n.tr("better_uiux.screens.cmd.replaced", sh.screenId, sh.original.getClass().getName(), ui.uiId(), sh.policy()));
                for (String line : sh.describe()) say.accept(line);
            } else if (cur != null) {
                say.accept(I18n.tr("better_uiux.screens.cmd.current", VanillaScreens.id(cur), cur.getClass().getName()));
            } else {
                say.accept(I18n.tr("better_uiux.screens.cmd.none"));
            }
            Last l = last;
            if (!l.screenId().isEmpty()) say.accept(I18n.tr("better_uiux.screens.cmd.last", l.screenId(), l.result()));
        });
        return 1;
    }

    static Last last() { return last; }

    /** 대체하지 않고 이 화면을 연다(스크립트의 openVanilla). */
    public static void openWithoutReplacing(Screen s) {
        if (s == null) return;
        BYPASS.add(s);
        Minecraft.getInstance().gui.setScreen(s);
    }

    /** 화면 대체를 켰는데 {@code [screens] packs} 가 비어 있을 때 쓰는 팩(모드에 들어 있는 예시 팩). */
    public static final String DEFAULT_PACK = "better_uiux:vanilla";

    /**
     * 화면을 바꿀 팩들. {@code [screens] enabled}(기본 꺼짐)가 꺼져 있으면 없다. 켜져 있고 {@code packs} 가 비어 있으면 {@link #DEFAULT_PACK}.
     * 예전 설정 파일처럼 {@code enabled} 가 없으면 {@code packs} 를 적어 둔 것을 켠 것으로 본다.
     */
    public static List<String> activePacks(UiConfig config) {
        String raw = config.get("screens.packs");
        boolean listed = raw != null && !raw.isBlank();
        if (!enabled(config)) return List.of();
        return listed ? UiOpener.commaList(raw) : List.of(DEFAULT_PACK);
    }

    /** {@code [screens] enabled}. 키가 없으면 {@code packs} 가 적혀 있는지로 정한다(예전 설정 파일). */
    public static boolean enabled(UiConfig config) {
        String raw = config.get("screens.packs");
        return config.bool("screens.enabled", raw != null && !raw.isBlank());
    }

    /** 화면이 열리기 직전: 대체할 화면이면 팩 화면을, 아니면 그대로 돌려준다. */
    public static Screen intercept(Screen next) {
        if (next == null || next instanceof UiScreen || busy) return next;
        if (BYPASS.remove(next)) {
            last = new Last(VanillaScreens.id(next), next.getClass().getName(), "bypass");
            return next;
        }
        Path dir = baseDir;
        if (dir == null) return next;
        String id = VanillaScreens.id(next);
        busy = true;
        try {
            UiConfig config = UiConfig.load(dir.resolve("config.toml"));
            List<String> active = activePacks(config);
            UiPacks.Replacement r = active.isEmpty() ? null : UiPacks.replacement(id, active);
            if (r == null) {
                last = new Last(id, next.getClass().getName(), "not replaced");
                return next;
            }
            Screen out = build(next, id, r, config, dir);
            last = new Last(id, next.getClass().getName(), out == next ? "kept (" + r.pack().id() + ")" : "replaced by " + r.location().id());
            return out;
        } catch (RuntimeException | LinkageError e) {
            replaceFailed(id, "?", dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, e.toString())
                    .withStack(dev.magyul.betteruiux.core.diag.UiDiagnostic.javaStack(e, 16)));
            last = new Last(id, next.getClass().getName(), "error: " + e);
            return next;
        } finally {
            busy = false;
        }
    }

    private static Screen build(Screen original, String id, UiPacks.Replacement r, UiConfig config, Path dir) {
        Minecraft mc = Minecraft.getInstance();
        McTextMetrics metrics = new McTextMetrics(mc.font);
        UiDocument doc;
        try {
            doc = UiDocumentLoader.load(r.location(), metrics);
        } catch (UiParseException e) {
            replaceFailed(id, r.location().id(), e.diagnostic());
            return original;
        } catch (IOException e) {
            replaceFailed(id, r.location().id(), dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, e.toString()));
            return original;
        }
        boolean scripted = !doc.queryAll("script").isEmpty();
        if (scripted && !ScriptBridge.runtimeAvailable()) {                  // 버튼이 스크립트로 동작하는 화면을 죽은 채로 띄우지 않는다
            LOG.warn("[better-uiux] keeping vanilla {}: {} needs the script runtime (script-graal) which is not installed", id, r.location().id());
            return original;
        }
        ShadowScreen shadow = new ShadowScreen(original);
        String policy = !r.foreignWidgets().isEmpty() ? r.foreignWidgets() : config.get("screens.foreignWidgets");
        if (policy == null || !dev.magyul.betteruiux.core.doc.source.PackManifest.FOREIGN_POLICIES.contains(policy)) policy = "overlay";
        shadow.setPolicy(policy);
        shadow.init(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        boolean hasSlot = !doc.queryAll("mod-widgets").isEmpty();
        if (policy.equals("vanilla") && !shadow.foreign().isEmpty() && !hasSlot) {
            LOG.info("[better-uiux] keeping vanilla {}: {} widget(s) from other mods and no <mod-widgets> in {}", id, shadow.foreign().size(), r.location().id());
            return original;
        }
        if (!shadow.foreign().isEmpty() && !hasSlot && policy.equals("hide")) {
            LOG.warn("[better-uiux] {}: hiding {} widget(s) from other mods (foreignWidgets = hide)", id, shadow.foreign().size());
        }
        String docId = r.location().id();
        UiApi.fireOpened(docId, doc);
        // 화면 대체 팩은 사용자가 [screens] packs 에 직접 켠 것이라 [scripting] enabled 와 상관없이 스크립트를 켠다(명령 허용 목록은 그대로).
        UiScreen.Options base = UiOpener.options(config, false);
        UiScreen.Options options = new UiScreen.Options(base.hotReload(), base.editorEnabled(), false, true, base.scriptCommands());
        if (original instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs && mc.player != null) {
            // 컨테이너는 같은 메뉴를 쓰는 컨테이너 화면으로 바꾼다(슬롯 클릭·동기화는 바닐라 그대로)
            UiContainerScreen screen = new UiContainerScreen(acs.getMenu(), mc.player.getInventory(), original.getTitle(), docId, r.location(), dir,
                    metrics, doc, options);
            screen.attachShadow(shadow);
            return screen;
        }
        UiScreen screen = new UiScreen(original.getTitle(), docId, r.location(), dir, metrics, doc, null, options);
        screen.attachShadow(shadow);
        return screen;
    }
}
