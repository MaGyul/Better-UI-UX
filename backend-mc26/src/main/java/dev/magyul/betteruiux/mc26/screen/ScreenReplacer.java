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
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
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
    /**
     * {@link #openWithoutReplacing} 로 연 인스턴스(약한 참조, 같은 객체로 비교). 가로챌 때 지우지 않는다: 그 화면이 연 하위 화면에서 같은 인스턴스로
     * 돌아올 때({@code openVanilla('minecraft:options')} → 비디오 설정 → 완료)도 바닐라로 남아야 한다(code-issues 8.5-8). 렌더 스레드에서만 쓴다.
     */
    private static final List<WeakReference<Screen>> BYPASS = new ArrayList<>();
    private static volatile Path baseDir;
    private static boolean busy;

    /** 마지막으로 열린 화면에 대한 기록(/uiux screens 진단용). */
    record Last(String screenId, String className, String result) {}

    /** {@link #build} 의 결과: 열 화면과, 원래 화면을 둔 이유(대체했으면 null). 이유는 {@code /uiux screens} 와 GameTest 가 본다. */
    record Built(Screen screen, String reason) {
        static Built replaced(Screen s) { return new Built(s, null); }

        static Built kept(Screen original, String reason) { return new Built(original, reason); }
    }

    /**
     * 대체하지 않는 화면인가. 크리에이티브 인벤토리는 클라이언트 전용 {@code ItemPickerMenu} 위에서 클릭을 클라이언트가 처리하므로 대체하면
     * 서버와 어긋나고, 크리에이티브에서 여는 {@code InventoryScreen} 은 init 안에서 크리에이티브 화면으로 넘어가 레시피 책이 초기화되지 않는다
     * (다음 틱 NPE, code-issues 2.4). id 가 아니라 형식으로 본다: {@code class:} id 로 적어도 막힌다(screen-replace-plan 2.1).
     */
    static boolean creative(Screen s) {
        if (s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) return true;
        var player = Minecraft.getInstance().player;
        return s instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && player != null && player.hasInfiniteMaterials();
    }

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
            for (String line : commandLines()) mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal(line));
        });
        return 1;
    }

    /** {@code /uiux screens} 가 보여 줄 줄들. 렌더 스레드에서(GameTest 도 부른다). */
    public static List<String> commandLines() {
        Minecraft mc = Minecraft.getInstance();
        List<String> out = new java.util.ArrayList<>();
        Screen cur = mc.gui.screen();
        Path dir = baseDir;
        UiConfig config = dir == null ? null : UiConfig.load(dir.resolve("config.toml"));
        List<String> packs = config == null ? List.of() : activePacks(config);
        out.add(I18n.tr("better_uiux.screens.cmd.active", packs.isEmpty() ? "-" : String.join(", ", packs)));
        if (cur instanceof UiHostScreen ui && ui.shadow() != null) {                  // 대체된 컨테이너 화면도(screen-replace-plan 6.1)
            ShadowScreen sh = ui.shadow();
            out.add(I18n.tr("better_uiux.screens.cmd.replaced", sh.screenId, sh.original.getClass().getName(), ui.uiId(), sh.policy()));
            out.addAll(sh.describe());
        } else if (cur != null) {
            out.add(I18n.tr("better_uiux.screens.cmd.current", VanillaScreens.id(cur), cur.getClass().getName()));
        } else {
            out.add(I18n.tr("better_uiux.screens.cmd.none"));
        }
        Last l = last;
        if (!l.screenId().isEmpty()) out.add(I18n.tr("better_uiux.screens.cmd.last", l.screenId(), l.result()));
        return out;
    }

    static Last last() { return last; }

    /** 마지막 가로채기의 결과 글("not replaced", "kept (creative)", "replaced by …"). GameTest 용. */
    public static String lastResult() { return last.result(); }

    /** 대체하지 않고 이 화면을 연다(스크립트의 openVanilla). */
    public static void openWithoutReplacing(Screen s) {
        if (s == null) return;
        if (!bypassed(s)) BYPASS.add(new WeakReference<>(s));
        Minecraft.getInstance().gui.setScreen(s);
    }

    /** 대체하지 않기로 한 인스턴스인가. 버려진 참조는 이때 지운다. */
    private static boolean bypassed(Screen s) {
        boolean found = false;
        for (Iterator<WeakReference<Screen>> it = BYPASS.iterator(); it.hasNext(); ) {
            Screen b = it.next().get();
            if (b == null) it.remove();
            else if (b == s) found = true;
        }
        return found;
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

    /**
     * 다른 모드의 버튼을 둘 곳이 없을 때의 정책: 팩 manifest 의 {@code foreignWidgets} 가 있으면 그것, 없으면 설정 {@code [screens] foreignWidgets}
     * (공백·대소문자 무시, 모르는 값은 경고와 {@code overlay}).
     */
    public static String foreignPolicy(String manifestPolicy, UiConfig config) {
        String policy = manifestPolicy != null && !manifestPolicy.isEmpty() ? manifestPolicy
                : config.choice("screens.foreignWidgets", "overlay", dev.magyul.betteruiux.core.doc.source.PackManifest.FOREIGN_POLICIES);
        return dev.magyul.betteruiux.core.doc.source.PackManifest.FOREIGN_POLICIES.contains(policy) ? policy : "overlay";
    }

    /** 화면이 열리기 직전: 대체할 화면이면 팩 화면을, 아니면 그대로 돌려준다. */
    public static Screen intercept(Screen next) {
        // 우리 화면(UiContainerScreen 포함)은 다시 대체하지 않는다. 자식 화면에서 같은 호스트로 돌아오면 바닐라처럼 added()·init 이 다시 붙인다
        // (전에는 UiContainerScreen 을 컨테이너 화면으로 보고 그 위에 호스트를 하나 더 만들었다. screen-replace-plan 2.2, code-issues 8.5-14)
        if (next == null || next instanceof UiHostScreen || busy) return next;
        if (bypassed(next)) {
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
            if (creative(next)) {
                if (next instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen && REPORTED.add(id + "|creative"))
                    LOG.warn("[better-uiux] {} targets the creative inventory ({}); it is never replaced", r.pack().id(), id);
                last = new Last(id, next.getClass().getName(), "kept (creative)");
                return next;
            }
            // 슬롯 없는 메뉴 화면(독서대, MenuScreens 로 등록한 모드의 Screen & MenuAccess)은 대체하지 않는다. 쪽 글이 위젯 밖에서 그려져
            // 대체해도 보이는 것이 거의 없고, 살아 있는 메뉴 위에 일반 화면이 선다(screen-replace-plan 1-3 A, 2.4)
            if (next instanceof net.minecraft.client.gui.screens.inventory.MenuAccess<?> && !(next instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
                last = new Last(id, next.getClass().getName(), "kept (menu screen without slots)");
                return next;
            }
            Built out = build(next, id, r, config, dir);
            String result = out.reason() != null ? out.reason()
                    : out.screen() == next ? "kept (" + r.pack().id() + ")" : "replaced by " + r.location().id();
            last = new Last(id, next.getClass().getName(), result);
            return out.screen();
        } catch (RuntimeException | LinkageError e) {
            replaceFailed(id, "?", dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, e.toString())
                    .withStack(dev.magyul.betteruiux.core.diag.UiDiagnostic.javaStack(e, 16)));
            last = new Last(id, next.getClass().getName(), "error: " + e);
            return next;
        } finally {
            busy = false;
        }
    }

    /** 하위 클래스가 이 정확한 시그니처로 선언하면 "자기 입력·슬롯 처리" 로 본다(screen-replace-plan 1-1 A, 2.3 1단계). 이름만 보면 안 된다:
     *  말·노틸러스 화면은 {@code extractSlot} 의 다른 오버로드를 선언한다. */
    private static final List<Object[]> OWN_INPUT = List.of(
            new Object[] {"mouseClicked", new Class<?>[] {net.minecraft.client.input.MouseButtonEvent.class, boolean.class}},
            new Object[] {"mouseReleased", new Class<?>[] {net.minecraft.client.input.MouseButtonEvent.class}},
            new Object[] {"mouseDragged", new Class<?>[] {net.minecraft.client.input.MouseButtonEvent.class, double.class, double.class}},
            new Object[] {"mouseScrolled", new Class<?>[] {double.class, double.class, double.class, double.class}},
            new Object[] {"keyPressed", new Class<?>[] {net.minecraft.client.input.KeyEvent.class}},
            new Object[] {"charTyped", new Class<?>[] {net.minecraft.client.input.CharacterEvent.class}},
            new Object[] {"slotClicked", new Class<?>[] {net.minecraft.world.inventory.Slot.class, int.class, int.class, net.minecraft.world.inventory.ContainerInput.class}},
            new Object[] {"extractSlot", new Class<?>[] {net.minecraft.client.gui.GuiGraphicsExtractor.class, net.minecraft.world.inventory.Slot.class, int.class, int.class}},
            new Object[] {"hasClickedOutside", new Class<?>[] {double.class, double.class, int.class, int.class}},
            new Object[] {"extractTooltip", new Class<?>[] {net.minecraft.client.gui.GuiGraphicsExtractor.class, int.class, int.class}},
            new Object[] {"extractContents", new Class<?>[] {net.minecraft.client.gui.GuiGraphicsExtractor.class, int.class, int.class, float.class}});

    private static final java.util.Map<Class<?>, List<String>> OWN_INPUT_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 컨테이너 화면 클래스에서 {@code AbstractContainerScreen}·{@code AbstractRecipeBookScreen} 직전까지 올라가며, 대체 화면(호스트)이 원래 화면으로
     * 넘기지 않는 입력·슬롯·그리기 메서드를 선언한 것을 모은다. 마법 부여대·석재 절단기·베틀·상인·제작기·모루와 대부분의 모드 기계 화면이 걸린다.
     * {@code InventoryScreen.mouseReleased} 는 호스트가 대신하는 레시피 책 처리라 뺀다.
     */
    public static List<String> ownInput(Class<?> cls) {
        return OWN_INPUT_CACHE.computeIfAbsent(cls, k -> {
            List<String> out = new java.util.ArrayList<>();
            for (Class<?> c = k; c != null && c != net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class
                    && c != net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class; c = c.getSuperclass()) {
                for (Object[] m : OWN_INPUT) {
                    String name = (String) m[0];
                    if (c == net.minecraft.client.gui.screens.inventory.InventoryScreen.class && name.equals("mouseReleased")) continue;
                    try {
                        c.getDeclaredMethod(name, (Class<?>[]) m[1]);
                        if (!out.contains(name)) out.add(name);
                    } catch (NoSuchMethodException | LinkageError e) {
                        // 선언하지 않음
                    }
                }
            }
            return List.copyOf(out);
        });
    }

    private static Built build(Screen original, String id, UiPacks.Replacement r, UiConfig config, Path dir) {
        Minecraft mc = Minecraft.getInstance();
        McTextMetrics metrics = new McTextMetrics(mc.font);
        UiDocument doc;
        try {
            doc = UiDocumentLoader.load(r.location(), metrics);
        } catch (UiParseException e) {
            replaceFailed(id, r.location().id(), e.diagnostic());
            return Built.kept(original, "kept (load error)");
        } catch (IOException e) {
            replaceFailed(id, r.location().id(), dev.magyul.betteruiux.core.diag.UiDiagnostic.error(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.SCREEN, e.toString()));
            return Built.kept(original, "kept (load error)");
        }
        boolean scripted = !doc.queryAll("script").isEmpty();
        // 스크립트 신뢰 규칙 C(screen-replace-plan 7-4): [screens] packs 에 이름으로 적은 팩과 모드 jar 팩은 그 자체로 허락,
        // "*" 로만 들어온 팩(uiuxpacks/ 에 떨어진 아무 zip)은 [scripting] enabled 가 있어야 한다. 아니면 스크립트가 든 화면은 바닐라로 둔다.
        boolean scriptsAllowed = r.trustedForScripts() || config.bool("scripting.enabled", false);
        if (scripted && !scriptsAllowed) {
            if (REPORTED.add(id + "|scripts-disabled")) LOG.warn("[better-uiux] keeping vanilla {}: {} has scripts, and {} is only enabled through \"*\" "
                    + "(name it in [screens] packs or set [scripting] enabled = true)", id, r.location().id(), r.pack().id());
            return Built.kept(original, "kept (scripts disabled)");
        }
        if (scripted && !ScriptBridge.runtimeAvailable()) {                  // 버튼이 스크립트로 동작하는 화면을 죽은 채로 띄우지 않는다
            LOG.warn("[better-uiux] keeping vanilla {}: {} needs the script runtime (script-graal) which is not installed", id, r.location().id());
            return Built.kept(original, "kept (no script runtime)");
        }
        if (original instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            List<String> own = ownInput(original.getClass());
            // 꾸미기 모드(F10e-5, screen-replace-plan 2.3 의 2단계): <screen vanilla-slots="true" vanilla-input="true"> 면 입력과 앞쪽 그리기는 원래 화면이 하므로
            // 자기 입력이 있는 화면(마법 부여대·석재 절단기·베틀·상인·제작기·모루)도 대체한다. vanilla-input 만 있으면 슬롯을 옮겨야 해서 받을 수 없다
            dev.magyul.betteruiux.core.xml.UiNode rootNode = doc.root();
            boolean vSlots = rootNode != null && dev.magyul.betteruiux.core.xml.UiNode.boolAttr(rootNode.attr("vanilla-slots"), "vanilla-slots", false);
            boolean vInput = rootNode != null && dev.magyul.betteruiux.core.xml.UiNode.boolAttr(rootNode.attr("vanilla-input"), "vanilla-input", false);
            if (vInput && !vSlots) {
                if (REPORTED.add(id + "|input-without-slots")) LOG.warn("[better-uiux] keeping vanilla {}: vanilla-input on a container screen needs vanilla-slots=\"true\" ({})", id, r.location().id());
                return Built.kept(original, "kept (vanilla-input needs vanilla-slots)");
            }
            if (!own.isEmpty() && !(vSlots && vInput)) {
                if (REPORTED.add(id + "|own-input")) LOG.warn("[better-uiux] keeping vanilla {}: {} handles its own input or slots ({}); use <screen vanilla-slots=\"true\" vanilla-input=\"true\"> to decorate it",
                        id, original.getClass().getName(), String.join(", ", own));
                return Built.kept(original, "kept (screen has own input: " + String.join(", ", own) + ")");
            }
        }
        ShadowScreen shadow = new ShadowScreen(original);
        String policy = foreignPolicy(r.foreignWidgets(), config);
        shadow.setPolicy(policy);
        // 원래 화면의 init 이 다른 화면을 열면(바닐라 InventoryScreen 의 크리에이티브 분기 등) 대체를 포기하고 그 화면을 둔다.
        // 그대로 대체하면 init 을 끝까지 하지 못한 원래 화면 위에 호스트가 서서 다음 틱에 튕긴다(screen-replace-plan 2.1 의 3).
        Screen before = mc.gui.screen();
        shadow.init(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        if (mc.gui.screen() != before) {
            if (REPORTED.add(id + "|init-changed")) LOG.warn("[better-uiux] {}: the original screen opened {} during init; not replacing it", id,
                    mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getName());
            return Built.kept(mc.gui.screen(), "abandoned (screen changed during init)");
        }
        boolean hasSlot = !doc.queryAll("mod-widgets").isEmpty();
        if (policy.equals("vanilla") && !shadow.foreign().isEmpty() && !hasSlot) {
            LOG.info("[better-uiux] keeping vanilla {}: {} widget(s) from other mods and no <mod-widgets> in {}", id, shadow.foreign().size(), r.location().id());
            return Built.kept(original, "kept (foreign widgets)");
        }
        if (!shadow.foreign().isEmpty() && !hasSlot && policy.equals("hide")) {
            LOG.warn("[better-uiux] {}: hiding {} widget(s) from other mods (foreignWidgets = hide)", id, shadow.foreign().size());
        }
        String docId = r.location().id();
        // 컨테이너 대체 문서의 칸 번호·{menu.*} 를 모드의 열림 훅보다 먼저 붙인다(다시 불러올 때와 같다, UiContainerScreen.bindMenu)
        if (original instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs && mc.player != null) UiContainerScreen.bindMenu(doc, acs.getMenu(), acs.getTitle());
        UiApi.fireOpened(docId, doc);
        // 규칙 C 로 허락된 대체 화면은 [scripting] enabled 와 상관없이 스크립트를 켠다(명령 허용 목록은 그대로).
        UiScreen.Options base = UiOpener.options(config, false);
        // interactive 칸의 인벤토리 클릭은 규칙 C 신뢰 비트가 켜진 대체만(screen-replace-plan 8.4 표, F10e-6)
        UiScreen.Options options = new UiScreen.Options(base.hotReload(), base.editorEnabled(), false, scriptsAllowed, base.scriptCommands(), false, true,
                r.trustedForScripts());
        if (original instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs && mc.player != null) {
            // 컨테이너는 같은 메뉴를 쓰는 컨테이너 화면으로 바꾼다(슬롯 클릭·동기화는 바닐라 그대로)
            UiContainerScreen screen = new UiContainerScreen(acs.getMenu(), mc.player.getInventory(), original.getTitle(), docId, r.location(), dir,
                    metrics, doc, options);
            screen.attachShadow(shadow);
            return Built.replaced(screen);
        }
        UiScreen screen = new UiScreen(original.getTitle(), docId, r.location(), dir, metrics, doc, null, options);
        screen.attachShadow(shadow);
        return Built.replaced(screen);
    }
}
