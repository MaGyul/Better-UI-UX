package dev.magyul.betteruiux.mc26;


import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.i18n.McI18nClient;
import dev.magyul.betteruiux.mc26.render.ExternalImages;
import dev.magyul.betteruiux.mc26.render.ExternalVideos;
import dev.magyul.betteruiux.mc26.screen.ScreenReplacer;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.mc26.script.ScriptConsentClient;
import dev.magyul.betteruiux.mc26.script.module.BuiltinModules;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.mc26.viewer.McViewerWidget;
import dev.magyul.betteruiux.mc26.widget.ContainerWidgets;
import dev.magyul.betteruiux.mc26.widget.ModWidgetsWidget;
import dev.magyul.betteruiux.mc26.widget.RichTextWidget;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.doc.UiActions;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.doc.UiWidgets;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 모드가 쓰는 공개 API(클라이언트). XML 은 구조와 스타일, 로직은 Java 로 나눈다.
 *
 * <pre>{@code
 * UiApi.registerAction("mymod:buy", ctx -> ...);             // XML: <button onClick="mymod:buy"/>
 * UiApi.registerWidget("minimap", el -> new MinimapWidget()); // XML: <minimap/>
 * UiApi.onDocumentOpened((id, doc) -> {                       // 화면이 열릴 때(핫리로드 포함)마다
 *     if (id.equals("shop")) doc.bind("coins", () -> player.coins());
 * });
 * UiApi.open("shop");
 * }</pre>
 */
public final class UiApi {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final List<BiConsumer<String, UiDocument>> OPENED = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<String, UiDocument>> CLOSED = new CopyOnWriteArrayList<>();
    private static volatile Path baseDir;

    private UiApi() {}

    /** 로더 진입점이 설정 폴더({@code config/better-uiux})를 알려준다. UI 팩 없이 기존 폴더만 쓴다. */
    public static void init(Path configBaseDir) { init(configBaseDir, null, List.of()); }

    /** 설정 폴더(초기화 전이면 null). */
    public static Path baseDirOrNull() { return baseDir; }

    /**
     * @param packsDir UI 팩 폴더({@code <게임 폴더>/uiuxpacks}: 폴더/zip 팩 → {@code packs:<이름>})
     * @param modRoots 모드들의 {@code uiux} 리소스 폴더(→ {@code <modid>:<폴더>})
     */
    public static void init(Path configBaseDir, Path packsDir, List<UiPacks.ModRoot> modRoots) {
        baseDir = configBaseDir;
        dev.magyul.betteruiux.core.doc.UiConfig.setWarningSink(w -> LOG.warn("[better-uiux] {}", w));   // 잘못된 설정 값(예: enabled = maybe)
        McI18nClient.install();
        // 개발용(-Dbetteruiux.packsdir=경로): 팩 폴더를 바꾼다. 서버와 같은 실행 폴더를 쓰는 개발 클라이언트가 "서버에만 있는 팩" 을 받는지 볼 때 쓴다.
        String override = System.getProperty("betteruiux.packsdir");
        if (override != null && !override.isBlank()) packsDir = Path.of(override);
        logPacks(UiPacks.rescan(packsDir, modRoots));
        HudManager.init(configBaseDir);
        RemoteAccess.init(configBaseDir);
        ExternalImages.init(configBaseDir);
        dev.magyul.betteruiux.mc26.render.ShaderDraws.init(configBaseDir);
        ExternalVideos.init(configBaseDir);
        dev.magyul.betteruiux.mc26.render.MediaSources.init(configBaseDir);
        dev.magyul.betteruiux.mc26.render.MediaNatives.init(configBaseDir);   // FFmpeg 네이티브(필요하면 백그라운드에서 내려받는다)
        ScriptConsentClient.init(configBaseDir);
        dev.magyul.betteruiux.mc26.config.ConfigScreen.init(configBaseDir);   // 설정 화면(ModMenu / NeoForge 모드 목록)
        // 내장 액션(close 밖: hello, report, better_uiux:...)과 데이터 소스: 한 번에 붙이고 나면 그 길이 닫힌다(모드가 먼저 차지할 수 없다)
        java.util.Map<String, Consumer<UiActions.Context>> actions = new java.util.HashMap<>();
        ScriptConsentClient.addActions(actions);
        dev.magyul.betteruiux.mc26.config.ConfigScreen.addActions(actions);
        BackendBuiltins.register(actions);
        UiActions.registerBuiltins(actions);
        DataSources.registerBuiltins();
        // @media (min-gui-scale: N): 게임의 GUI 배율
        dev.magyul.betteruiux.core.style.MediaQuery.setGuiScale(() -> net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
        // @media (prefers-reduced-motion: reduce): 마인크래프트에 그런 옵션이 없어 설정 [screens] reducedMotion 을 쓴다(D17)
        dev.magyul.betteruiux.core.style.MediaQuery.setReducedMotion(() -> reducedMotion);
        reloadReducedMotion();
        // 백엔드가 그리는 내장 태그: 한 번에 붙이고 나면 그 길이 닫힌다(모드가 바꾸거나 먼저 차지할 수 없다)
        java.util.Map<String, Function<UiElement, UiWidget>> widgets = new java.util.HashMap<>();
        widgets.put("mc-viewer", McViewerWidget::new);               // 가상 마인크래프트 월드 뷰어(스크립트의 mcv 로 만든 월드)
        widgets.put("mod-widgets", ModWidgetsWidget::new);           // 대체한 화면에 다른 모드가 붙인 위젯을 놓을 자리
        widgets.put("rich-text", RichTextWidget::new);               // 게임 서식 글자(§ 코드, JSON 텍스트 컴포넌트)
        ContainerWidgets.addTo(widgets);                             // <item-slot> <item-grid> <player-model>(컨테이너 화면)
        UiWidgets.registerBuiltins(widgets);
        // 애니메이션 시계: 그린 프레임 사이를 최대 34ms(약 30fps 한 프레임)까지만 센다. 일시정지 때 바닐라에서도 생기는 프레임 멈춤 뒤에
        // 열림 애니메이션이 앞부분을 건너뛰지 않고 이어서 돈다(UiDocument 의 애니메이션 시계)
        dev.magyul.betteruiux.core.doc.UiDocument.setDefaultMaxFrameStep(34);
        ScreenReplacer.init(configBaseDir);                          // 바닐라 화면 대체([screens] packs + 팩 manifest 의 replaces)
        BuiltinModules.register();                                   // require('uiux:...') 내장 모듈
        ScriptBridge.prewarm(configBaseDir);
    }

    private static void logPacks(List<String> problems) {
        for (String p : problems) LOG.warn("[better-uiux] ui pack: {}", p);
        LOG.info("[better-uiux] ui packs: {}", UiPacks.all().stream().map(UiPack::id).toList());
    }

    /** {@code /uiux errors}: 최근 오류(HUD, 열기 실패)를 오류 화면으로 보인다. */
    public static int errorsCommand() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.setScreen(dev.magyul.betteruiux.mc26.screen.UiErrorScreen.hub(mc.gui.screen())));
        return 1;
    }

    /** {@code /uiux bridge}: 편집기 브리지 상태. 꺼져 있으면 이 명령으로 연다({@code [editor] bridge} 가 off 여도). */
    public static int bridgeCommand() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            // 설정에서 분명히 끈 브리지는 명령으로도 켜지 않는다(모드팩이 끈 것을 사용자가 우회하지 못하게. auto 로 꺼져 있으면 켤 수 있다)
            if (dev.magyul.betteruiux.mc26.bridge.GameBridge.server() == null && dev.magyul.betteruiux.mc26.bridge.GameBridge.disabledByConfig()) {
                mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("[better-uiux] "
                        + I18n.tr("better_uiux.bridge.cmd.disabled", "config/better-uiux/config.toml", "[editor] bridge")));
                return;
            }
            if (dev.magyul.betteruiux.mc26.bridge.GameBridge.server() == null) dev.magyul.betteruiux.mc26.bridge.GameBridge.startByCommand();
            var s = dev.magyul.betteruiux.mc26.bridge.GameBridge.server();
            String msg = s == null ? I18n.tr("better_uiux.bridge.cmd.off")
                    : I18n.tr("better_uiux.bridge.cmd.on", s.port(), s.clients(), String.valueOf(dev.magyul.betteruiux.mc26.bridge.GameBridge.discoveryFile()));
            mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("[better-uiux] " + msg));
        });
        return 1;
    }

    /** {@code /uiux types}: 스크립트 타입 정의와 jsconfig.json 을 지금 다시 만든다({@code [editor] types} 설정과 상관없이). */
    public static int typesCommand() {
        Minecraft mc = Minecraft.getInstance();
        dev.magyul.betteruiux.mc26.script.TypesWriter.Snapshot snap;
        try {
            snap = dev.magyul.betteruiux.mc26.script.TypesWriter.snapshot();       // 게임 상태는 렌더 스레드(명령)에서 읽고, 파일은 따로 쓴다(code-issues 8.6-12)
        } catch (RuntimeException e) {
            mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal(
                    "[better-uiux] " + I18n.tr("better_uiux.types.cmd.failed", e.getMessage())));
            return 1;
        }
        Thread t = new Thread(() -> {
            String msg;
            try {
                var r = dev.magyul.betteruiux.mc26.script.TypesWriter.write(snap);
                msg = I18n.tr("better_uiux.types.cmd.done", r.dir().toAbsolutePath(), r.changed(), r.jsconfigs().size());
            } catch (java.io.IOException | RuntimeException e) {
                msg = I18n.tr("better_uiux.types.cmd.failed", e.getMessage());
            }
            String line = "[better-uiux] " + msg;
            mc.execute(() -> mc.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal(line)));
        }, "better-uiux-types");
        t.setDaemon(true);
        t.start();
        return 1;
    }

    /** UI 팩을 다시 찾는다({@code /uiux packs reload}). @return 건너뛴 팩과 manifest 경고 */
    public static List<String> reloadPacks() {
        List<String> problems = UiPacks.rescan();
        logPacks(problems);
        screenIdCacheAt = 0;
        HudManager.reset();                                            // 팩의 HUD 목록이 바뀌었을 수 있다
        dev.magyul.betteruiux.mc26.display.DisplayManager.reset();
        dev.magyul.betteruiux.mc26.screen.ScreenReplacer.clearReported();
        return problems;
    }

    /**
     * 설정이 바뀌었다(설정 화면 저장, {@code /uiux packs reload}): 시작할 때 한 번 읽던 설정({@code [editor] bridge}·{@code linkedPacks}·{@code types})을
     * 다시 평가한다(code-issues {@code 4-apply-timing}, 결정 D14). 렌더 스레드에서.
     */
    public static void configChanged() {
        reloadReducedMotion();
        dev.magyul.betteruiux.mc26.bridge.GameBridge.reevaluate();
        dev.magyul.betteruiux.mc26.script.TypesWriter.reevaluate();
        dev.magyul.betteruiux.mc26.render.MediaPlayers.reloadConfig();   // [media] maxVideos(F10v)
        dev.magyul.betteruiux.mc26.render.ShaderDraws.reloadConfig();   // [shaders] enabled·serverShaders(F10f)
    }

    private static volatile boolean reducedMotion;

    /** 설정 {@code [screens] reducedMotion}(기본 false)을 다시 읽는다. 열린 화면은 다음 스타일 계산(창 크기 바뀜, 다시 읽기)부터 따른다. */
    private static void reloadReducedMotion() {
        Path base = baseDir;
        reducedMotion = base != null && dev.magyul.betteruiux.core.doc.UiConfig.load(base.resolve("config.toml")).bool("screens.reducedMotion", false);
    }

    /** {@link PackRoots#fromContentRoots} 와 같다(이전 이름). */
    public static List<UiPacks.ModRoot> modRoots(String modId, java.util.Collection<Path> contentRoots) {
        return PackRoots.fromContentRoots(modId, contentRoots);
    }

    /** {@code /uiux packs [reload]}: 불러온 팩을 채팅창에 보여 준다(reload 면 먼저 다시 찾는다). */
    public static int packsCommand(boolean reload) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            List<String> problems = reload ? reloadPacks() : List.of();
            if (reload) configChanged();                                   // 브리지·types 도 설정을 다시 본다(D14)
            var chat = mc.gui.hud.getChat();
            java.util.function.Consumer<String> say = line -> chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal(line));
            say.accept("[better-uiux] " + I18n.tr(reload ? "better_uiux.packs.cmd.count_reloaded" : "better_uiux.packs.cmd.count", UiPacks.all().size()));
            for (UiPack p : UiPacks.all()) {
                String kind = I18n.tr(switch (p.kind()) {
                    case FOLDER -> "better_uiux.packs.kind.folder";
                    case ZIP -> "better_uiux.packs.kind.zip";
                    case MOD -> "better_uiux.packs.kind.mod";
                    case SERVER -> "better_uiux.packs.kind.server";
                });
                String name = p.manifest().name().isEmpty() ? "" : " \"" + p.localized(p.manifest().name()) + "\"";
                String version = p.manifest().version().isEmpty() ? "" : " " + p.manifest().version();
                say.accept("  " + p.id() + name + version + " [" + (p.writable() ? kind : I18n.tr("better_uiux.packs.cmd.kind_readonly", kind)) + "] → " + p.manifest().entry());
            }
            for (String problem : problems) say.accept("  ! " + problem);
        });
        return 1;
    }

    private static volatile List<String> screenIdCache = List.of();
    private static volatile long screenIdCacheAt;

    /** 불러온 UI 팩들. */
    public static java.util.Collection<UiPack> packs() { return UiPacks.all(); }

    /** {@code /uiux open} 자동 완성 후보: 기존 폴더의 화면 id 와 팩 화면 id. */
    public static List<String> screenIds() {
        long now = System.currentTimeMillis();
        if (now - screenIdCacheAt < 2000) return screenIdCache;        // 글자를 칠 때마다 폴더를 훑지 않는다
        List<String> out = new java.util.ArrayList<>();
        if (baseDir != null) out.addAll(new dev.magyul.betteruiux.core.doc.source.LegacyDirSource(baseDir.resolve("ui")).screenIds());
        for (UiPack p : UiPacks.all()) {
            if (p.kind() == UiPack.Kind.SERVER) continue;              // 서버가 보낸 팩은 서버만 열 수 있다
            out.add(p.id());
            out.addAll(p.source().screenIds());
        }
        screenIdCache = List.copyOf(out);
        screenIdCacheAt = now;
        return out;
    }

    /**
     * 화면을 연다(렌더 스레드로 넘겨 실행). id 는 {@code config/better-uiux/ui/<id>.uiml} 또는 기본 제공 파일,
     * 또는 UI 팩의 화면 {@code <ns>:<pack>[/<path>]}({@code packs:shop}, {@code mymod:shop/pages/buy.uiml}).
     */
    public static void open(String id) {
        requireInit();
        UiOpener.open(id, baseDir);
    }

    /** 화면을 연 뒤 인게임 에디터를 켠다. 설정({@code editor.enabled})에서 에디터가 꺼져 있으면 안내 메시지만 보여준다. */
    public static void edit(String id) {
        requireInit();
        UiOpener.open(id, baseDir, true);
    }

    /**
     * 월드에 놓는 UI(UI Display): {@code UiApi.displays().show(UiDisplaySpec.of("mymod:shop/sign").size(160, 90).at(...))}.
     * 이 클라이언트에만 보인다. 렌더 스레드에서.
     */
    public static dev.magyul.betteruiux.mc26.display.UiDisplays displays() {
        requireInit();
        return dev.magyul.betteruiux.mc26.display.UiDisplays.INSTANCE;
    }

    /** 열린 화면 없이 에디터만 연다(안에서 편집할 화면을 고른다). */
    public static void editor() {
        requireInit();
        UiOpener.openBlankEditor(baseDir);
    }

    /**
     * 클라이언트 액션을 등록한다({@code onClick="mymod:buy"}). 서버가 연 화면에서는 부르지 않는다({@link #registerAction(String, Consumer, boolean)}).
     *
     * @throws IllegalArgumentException id 가 내장 id({@code close} 등)·{@code script:}·{@code server:} 이거나 이미 등록됐을 때
     */
    public static void registerAction(String id, Consumer<UiActions.Context> handler) { UiActions.register(id, handler); }

    /**
     * {@link #registerAction(String, Consumer)} 와 같고, {@code allowFromServer} 가 true 면 서버가 연 화면에서도 부른다.
     * 서버는 화면에 아무 {@code onClick} 이나 쓸 수 있으니 서버가 불러도 되는 액션만 허락한다. 처리기는 {@link UiActions.Context#serverUi()} 로 구별한다.
     */
    public static void registerAction(String id, Consumer<UiActions.Context> handler, boolean allowFromServer) { UiActions.register(id, handler, allowFromServer); }

    /**
     * 커스텀 위젯 태그를 등록한다.
     *
     * @throws IllegalArgumentException 태그가 내장 태그(백엔드가 그리는 {@code rich-text item-slot} 등 포함)이거나, 이미 등록됐거나, 형식이 올바르지 않을 때
     */
    public static void registerWidget(String tag, Function<UiElement, UiWidget> factory) { UiWidgets.register(tag, factory); }

    /**
     * 바인딩 필터를 더한다: {@code {mymod.mana | bars:10}}. 인자는 {@code :} 뒤의 값들이다. 내장 필터 이름은 쓸 수 없다.
     * <pre>{@code UiApi.registerFilter("bars", (v, args) -> "|".repeat((int) Math.round(((Number) v).doubleValue())));}</pre>
     */
    public static void registerFilter(String name, dev.magyul.betteruiux.core.doc.BindFilters.Filter filter) {
        dev.magyul.betteruiux.core.doc.BindFilters.register(name, filter);
    }

    /**
     * 위젯과 함께 받는 속성의 설명을 등록한다. 작성 검사가 이 태그의 모르는 속성·잘못된 값을 알려 준다(설명이 없으면 속성을 검사하지 않는다).
     * 거절하는 태그는 {@link #registerWidget(String, Function)} 과 같다.
     * <pre>{@code UiApi.registerWidget("minimap", el -> new MinimapWidget(),
     *     TagSpec.of("minimap", TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("zoom", TagSpec.Type.NUMBER)));}</pre>
     */
    public static void registerWidget(String tag, Function<UiElement, UiWidget> factory, dev.magyul.betteruiux.core.doc.TagSpec spec) {
        UiWidgets.register(tag, factory, spec);
    }

    /**
     * 스크립트가 {@code require('모드id:이름')} 으로 불러 쓸 모듈을 등록한다. 모듈은 문서가 처음 불러올 때 세션을 열고 문서가 닫히면 닫는다.
     * {@code uiux:} 이름공간은 Better UI/UX 전용이라 쓸 수 없다. 서버가 연 화면은 {@link ScriptModule.Access#READ} 모듈과 함수만 쓴다.
     *
     * @throws IllegalArgumentException 이름이 규칙({@code 이름공간:이름})에 맞지 않거나, uiux: 이거나, 이미 등록됐을 때
     */
    public static void registerScriptModule(ScriptModule module) {
        ScriptModules.global().register(module);   // uiux: 예약은 global() 이 검사한다
    }

    /** 문서가 만들어질 때마다(처음 열 때와 핫리로드 때) 호출된다. 바인딩/이벤트 핸들러 설정에 쓴다. */
    public static void onDocumentOpened(BiConsumer<String, UiDocument> listener) { OPENED.add(listener); }

    /**
     * 문서가 화면에서 내려갈 때 호출된다(5.5-close-hook): 화면이 닫히거나 다른 화면으로 바뀔 때, 핫리로드가 새 문서로 바꿀 때(옛 문서),
     * HUD 문서를 다시 읽거나 끌 때. {@link #onDocumentOpened} 에서 붙인 타이머·구독을 풀 때 쓴다. 렌더 스레드에서 부른다.
     * 하위 화면(옵션 등)을 열었다가 돌아오면 같은 문서가 다시 보인다(이때 {@code onDocumentOpened} 는 다시 부르지 않는다).
     */
    public static void onDocumentClosed(BiConsumer<String, UiDocument> listener) { CLOSED.add(listener); }

    /** {@link #onDocumentClosed} 의 처리기들을 부른다(백엔드 내부용). */
    public static void fireClosed(String id, UiDocument doc) {
        if (doc == null) return;
        doc.setSlotCursor(null);                                           // 데이터 칸의 가상 커서는 화면과 함께 비운다(F11e)
        for (BiConsumer<String, UiDocument> l : CLOSED) {
            try {
                l.accept(id, doc);
            } catch (RuntimeException e) {
                LOG.warn("[better-uiux] onDocumentClosed listener failed ('{}'): {}", id, e.toString());
            }
        }
    }

    /**
     * 화면 대체 팩이 {@code vanilla-field}·{@code screen.vanillaValue} 로 모드 화면의 이 필드(또는 인자 없는 getter)를 읽게 허락한다.
     * 팩이 따라갈 수 있는 경로는 닫힌 목록이라(계정 토큰 같은 게임 내부를 읽지 못하게) 모드 화면의 값은 여기서 하나씩 연다.
     * 값을 돌려주기만 하고 상태를 바꾸지 않는 멤버만 넣는다. 정적 멤버는 받지 않는다.
     */
    public static void allowVanillaPath(Class<?> owner, String member) { dev.magyul.betteruiux.mc26.screen.VanillaBinding.allow(owner, member); }

    /** 지금 열려 있는 UI 문서(없으면 null). 대체된 컨테이너 화면(상자, 화로 ...)의 문서도 포함한다. */
    public static UiDocument current() {
        return Minecraft.getInstance().gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiHostScreen h ? h.document() : null;
    }

    /**
     * 모드가 팩 없이 쓰는 월드별 저장소(F12a, D42): 싱글은 세이브 폴더의 {@code better-uiux/mods/<modId>.uidat}, 멀티는
     * {@code config/better-uiux/storage/world/<서버 키>/mods/<modId>.uidat}. 월드 밖이면 빈 값. 월드를 오가면 다시 얻는다.
     * 문서(팩)의 것은 {@link UiDocument#worldData()}.
     */
    public static java.util.Optional<dev.magyul.betteruiux.core.script.WorldData> worldData(String modId) {
        return dev.magyul.betteruiux.mc26.script.WorldStorage.forMod(modId);
    }

    /**
     * 모든 문서에서 {@code {이름}} 으로 쓸 수 있는 읽기 전용 값을 추가한다(내장: fps, player.health, world.day ...).
     * 값은 문서가 그려질 때마다 {@code value} 를 읽는다. 이름은 {@code [A-Za-z0-9_.-]} 만 가능하다. 이미 열린 문서(HUD 포함)에도 바로 붙는다.
     *
     * @throws IllegalArgumentException 이름이 올바르지 않거나, 내장 이름({@code player.health}, {@code server.*} 등)이거나, 이미 등록됐을 때
     */
    public static void registerDataSource(String name, java.util.function.Supplier<?> value) { dev.magyul.betteruiux.core.doc.UiDataSources.register(name, value); }

    private static final java.util.Map<String, int[]> TEXTURE_SIZES = new java.util.concurrent.ConcurrentHashMap<>();

    /** 게임 텍스처({@code namespace:path})의 크기 {w, h}. 읽을 수 없으면 null(그 이미지는 그리지 않는다). */
    private static int[] gameTextureSize(String src) {
        // 아틀라스 스프라이트는 캐시하지 않는다(리소스를 다시 불러오면 바뀐다; 찾기는 해시 조회 몇 번이라 싸다)
        var gui = dev.magyul.betteruiux.mc26.render.AtlasTextures.gui(src);                 // sprite:<id>: GUI 스프라이트 한 장의 크기
        if (gui != null) return dev.magyul.betteruiux.mc26.render.AtlasTextures.size(gui);
        if (src.startsWith("sprite:")) return null;
        var anim = dev.magyul.betteruiux.mc26.render.AtlasTextures.animated(src);          // 애니메이션 텍스처: 띠 전체가 아니라 한 프레임의 크기
        if (anim != null) return dev.magyul.betteruiux.mc26.render.AtlasTextures.size(anim);
        int[] hit = TEXTURE_SIZES.get(src);
        if (hit != null) return hit.length == 0 ? null : hit;
        int[] size = new int[0];
        try {
            net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(src);
            if (id != null) {
                var gpu = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(id).getTexture();
                size = new int[] {gpu.getWidth(0), gpu.getHeight(0)};
            }
        } catch (RuntimeException e) {
            size = new int[0];                                 // 없는 텍스처 등: 다시 묻지 않는다
        }
        TEXTURE_SIZES.put(src, size);
        return size.length == 0 ? null : size;
    }

    public static void fireOpened(String id, UiDocument doc) {
        dev.magyul.betteruiux.core.doc.UiDataSources.bindTo(doc);                          // 나중에 등록되는 소스도 이 문서에 붙는다
        ClientSync.bindState(doc);                                                         // {server.키}
        dev.magyul.betteruiux.mc26.render.MediaPlayers.attach(doc);                         // <video>/<audio> 재생(요소마다)
        doc.setImageSizer(src -> dev.magyul.betteruiux.mc26.render.PlayerHeads.handles(src) ? dev.magyul.betteruiux.mc26.render.PlayerHeads.size()
                : dev.magyul.betteruiux.mc26.render.MediaSources.handles(src)
                ? dev.magyul.betteruiux.mc26.render.MediaSources.size(src, doc::requestRelayout)
                : ExternalImages.size(src, doc::requestRelayout));
        // 그리기 전용 크기(배경 이미지/object-fit/border-image): 파일 이미지는 위와 같고, 게임 텍스처는 올라가 있는 텍스처에서 읽는다
        doc.setTextureSizer(src -> dev.magyul.betteruiux.mc26.render.PlayerHeads.handles(src) ? dev.magyul.betteruiux.mc26.render.PlayerHeads.size()
                : dev.magyul.betteruiux.mc26.render.MediaSources.handles(src)
                ? dev.magyul.betteruiux.mc26.render.MediaSources.size(src, doc::requestRelayout)
                : ExternalImages.handles(src) ? ExternalImages.size(src, doc::requestRelayout) : gameTextureSize(src));                        // file: 이미지/영상은 원래 크기로 놓는다                                     // 내장/등록된 데이터 소스 먼저(모드의 훅이 같은 이름을 덮어쓸 수 있다)
        for (BiConsumer<String, UiDocument> l : OPENED) {
            try {
                l.accept(id, doc);
            } catch (RuntimeException e) {
                LOG.warn("[better-uiux] onDocumentOpened listener failed ('{}'): {}", id, e.toString());
            }
        }
    }

    private static void requireInit() {
        if (baseDir == null) throw new IllegalStateException("UiApi.init() 이 호출되지 않았습니다");
    }
}
