package dev.magyul.betteruiux.mc26.screen;


import dev.magyul.betteruiux.mc26.NewDocs;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.editor.EditorBackend;
import dev.magyul.betteruiux.mc26.input.McEditorKeys;
import dev.magyul.betteruiux.mc26.input.McUiKeys;
import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.mc26.script.module.KeybindsModule;
import dev.magyul.betteruiux.mc26.script.module.ScreenModule;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.core.i18n.I18n;
import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.diag.ErrorView;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.ErrorOverlay;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiFileWatcher;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.edit.EditorController;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link UiDocument} 하나를 마인크래프트 Screen 으로 보여주는 어댑터. 레이아웃/그리기/클릭은 코어가 처리한다.
 *
 * <p>핫리로드가 켜져 있으면 UI 폴더의 xml/uicss 변경을 감지해 문서를 다시 읽는다. 다시 읽기에 실패하면
 * 직전의 정상 문서를 유지하고 화면 위쪽에 오류 띠를 표시한다.
 *
 * <p>설정에서 에디터가 켜져 있으면({@code editor.enabled}) F8 로 인게임 에디터를 토글한다. 에디터가 켜져 있는 동안
 * 모든 입력은 {@link EditorController} 가 받고, 파일 변경 감시는 무시한다(편집 중인 내용을 덮어쓰지 않도록).
 * 에디터 클래스는 처음 켤 때에만 로드된다.
 */
public final class UiScreen extends Screen implements UiHostScreen, EditorBackend.Host {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final long RELOAD_QUIET_MS = 120;
    /** -Dbetteruiux.debug=true : 입력 이벤트를 로그로 남긴다(개발용). */
    private static final boolean DEBUG = Boolean.getBoolean("betteruiux.debug");

    /**
     * @param startInEditor 화면이 열리자마자 에디터를 켠다({@code /uiux edit})
     * @param editable      에디터로 편집할 수 있는 화면인가. 서버 화면·설정 화면·동의 창은 false 라 F8 이 "편집할 수 없다" 고 안내한다
     *                      (전에는 {@code editorEnabled=false} 만 보고 에디터를 켜 두었어도 "꺼져 있다" 고 했다. code-issues {@code 5-f8-not-editable})
     */
    public record Options(boolean hotReload, boolean editorEnabled, boolean startInEditor, boolean scripting, java.util.List<String> scriptCommands, boolean serverUi,
                          boolean editable, boolean inventoryClicks) {
        /** {@code inventoryClicks}: {@code interactive="true"} 칸이 인벤토리 클릭을 보내도 되는가(F10e-6). 메뉴 대체 화면은 규칙 C 신뢰 비트를 넘긴다. */
        public Options(boolean hotReload, boolean editorEnabled, boolean startInEditor, boolean scripting, java.util.List<String> scriptCommands, boolean serverUi,
                       boolean editable) {
            this(hotReload, editorEnabled, startInEditor, scripting, scriptCommands, serverUi, editable, true);
        }

        public Options(boolean hotReload, boolean editorEnabled, boolean startInEditor, boolean scripting, java.util.List<String> scriptCommands, boolean serverUi) {
            this(hotReload, editorEnabled, startInEditor, scripting, scriptCommands, serverUi, true);
        }

        public Options(boolean hotReload, boolean editorEnabled, boolean startInEditor, boolean scripting, java.util.List<String> scriptCommands) {
            this(hotReload, editorEnabled, startInEditor, scripting, scriptCommands, false);
        }

        /** 모드가 만든 고정 화면(설정 화면, 동의 창): 핫리로드·에디터·스크립트 없음, 편집할 수 없다. */
        public static Options fixed() { return new Options(false, false, false, false, java.util.List.of(), false, false, false); }
    }

    private final String id;
    /** 문서 파일의 위치(기존 폴더 또는 UI 팩). 다시 읽기/스크립트/에디터가 모두 이 위치를 기준으로 한다. */
    private final UiLocation loc;
    /** 설정 폴더({@code config/better-uiux}): config.toml, images, autosave. */
    private final Path baseDir;
    private final TextMetrics metrics;
    private final Options options;
    private UiDocument doc;
    private UiFileWatcher watcher;
    /** 열린 화면 없이 시작하는 빈 에디터의 id(실제 화면 id 는 비어 있을 수 없다). */
    public static final String BLANK_ID = "";

    private EditorController editor;
    private boolean startInEditor;
    /** 문서를 읽지 못한 오류(이전 문서를 그대로 보여 주는 중). */
    private UiDiagnostic error;
    /** 개발 모드 오류 화면({@code [errors] overlay}). 꺼져 있으면 예전처럼 위쪽 띠. */
    private final boolean devErrors;
    private final ErrorView errorView = new ErrorView();
    private boolean loggedFirstFrame;
    private boolean selfTestDone;
    /** -Dbetteruiux.selftest=true : 에디터가 켜지면 게임 안에서 "속성 클릭 → 입력 → Enter" 를 스스로 수행해 결과를 로그에 남긴다(개발용). */
    private static final boolean SELFTEST = Boolean.getBoolean("betteruiux.selftest");

    /** @param doc 처음 로드에 실패했으면 null(빈 화면 + 오류 띠 → 파일을 고쳐 저장하면 자동으로 나타난다) */
    public UiScreen(Component title, String id, Path userDir, TextMetrics metrics,
                    UiDocument doc, String initialError, Options options) {
        this(title, id, UiLocation.legacy(userDir, id.isEmpty() ? "" : id + ".uiml"), userDir.getParent(), metrics, doc, initialError, options);
    }

    /**
     * @param loc     문서 파일의 위치(UI 팩이면 그 팩 안의 경로)
     * @param baseDir 설정 폴더({@code config/better-uiux})
     */
    public UiScreen(Component title, String id, UiLocation loc, Path baseDir, TextMetrics metrics,
                    UiDocument doc, String initialError, Options options) {
        super(title);
        this.id = id;
        this.loc = loc;
        errorView.setOnOpen(pos -> dev.magyul.betteruiux.mc26.bridge.GameBridge.reveal(loc, pos));   // 오류 위치를 누르면 편집기로(연결된 VS Code, 없으면 바깥 편집기)
        this.baseDir = baseDir;
        this.metrics = metrics;
        this.options = options;
        this.startInEditor = options.startInEditor();
        this.doc = doc != null ? doc : new UiDocument(new UiNode("screen"), metrics);
        this.error = initialError == null ? null : UiDiagnostic.error(UiDiagnostic.Kind.XML, initialError);
        this.devErrors = DevErrors.enabled();
        bind(this.doc);
        UserActivation.created(this);                                     // 사용자 동작 없이 스크립트가 여는 중이면 적는다(code-issues 8.1-14)
    }

    /** 처음 읽기에 실패한 오류를 위치·코드 프레임과 함께 보인다({@link UiOpener}). */
    public void setLoadError(UiDiagnostic d) { this.error = d; }

    /** 개발 모드 오류 화면이 열려 있는지(GameTest 용). */
    public boolean errorPanelOpen() { return devErrors && errorView.isOpen(); }

    /** 오류 화면에 지금 보이는 항목(GameTest 용). */
    public java.util.List<dev.magyul.betteruiux.core.diag.ErrorPanel.Item> errorPanelItems() { return errorView.panel().items(); }

    /** 입력을 오류 화면이 막고 있는지. */
    private boolean blocked() { return editor == null && devErrors && errorView.blocksInput(); }

    /** 입력을 받지 않는가: 오류 화면이 막거나 닫힘 애니메이션 중(docs/close-anim-plan.md). */
    private boolean inputBlocked() { return blocked() || doc.isClosing(); }

    /** 닫힘 애니메이션이 끝나 실제 닫기를 다음 프레임에 걸어 두었다. */
    private boolean closeScheduled;

    /**
     * 게임으로 닫히려 할 때({@link ScreenClosing#deferToGame}): 문서가 닫힘 애니메이션을 쓰면 루트에 {@code closing} 을 붙이고 true(닫기를 미룬다).
     * 편집 중이면 바로 닫는다.
     */
    boolean beginClosing() { return editor == null && doc.beginClosing(); }

    /** 닫힘 애니메이션이 끝났으면 실제 닫기를 다음 프레임에 건다. 걸었으면(또는 이미 걸었으면) true. */
    private boolean finishClosingIfDone() {
        if (!doc.isClosing() || !doc.closingDone()) return false;
        if (!closeScheduled) {
            closeScheduled = true;
            ScreenClosing.finishLater(this);
        }
        return true;
    }

    /** 지금 보여주는 문서(핫리로드/편집 시 교체될 수 있으니 오래 들고 있지 말 것). */
    public UiDocument document() { return activeDoc(); }

    /** {@code interactive="true"} 칸이 지금 인벤토리 클릭을 보내도 되는가: 편집기가 닫혀 있고 화면이 허락한다(F10e-6, screen-replace-plan 8.6). */
    public boolean allowsInventoryClicks() { return editor == null && options.inventoryClicks(); }

    /** 에디터가 켜져 있으면 그 컨트롤러(GameTest 가 상태를 확인할 때 쓴다), 아니면 null. */
    public EditorController editor() { return editor; }

    private UiDocument activeDoc() { return editor != null ? editor.document() : doc; }

    private ScriptBridge.Attached scriptHost;
    /** 이 화면이 바닐라(또는 모드) 화면을 대신하고 있으면 그 원래 화면의 그림자, 아니면 null. */
    private ShadowScreen shadow;

    /** 대체한 원래 화면을 붙인다({@link ScreenReplacer} 가 부른다). */
    void attachShadow(ShadowScreen s) {
        this.shadow = s;
        if (s != null) s.bind(activeDoc());
    }

    /** 대신하고 있는 원래 화면의 그림자(대체 화면이 아니면 null). */
    @Override public ShadowScreen shadow() { return shadow; }

    /** 대신하고 있는 화면의 id({@code minecraft:title} ...). 대체 화면이 아니면 null. */
    public String replacedScreenId() { return shadow == null ? null : shadow.screenId; }

    /** 문서 파일의 위치. */
    @Override public UiLocation location() { return loc; }

    /** 닫으면 돌아갈 화면(스크립트가 {@code uiux:screen.open} 으로 연 화면). */
    private net.minecraft.client.gui.screens.Screen parent;

    public void setParent(net.minecraft.client.gui.screens.Screen p) { this.parent = p; }

    /** 서버가 연 화면인가(번들 캐시에서 읽고, 서버 동작을 보낼 수 있고, 에디터/스크립트는 쓰지 않는다). */
    public boolean isServerUi() { return options.serverUi(); }

    public String uiId() { return id; }

    private void bind(UiDocument d) {
        if (doc != null && doc != d) dev.magyul.betteruiux.mc26.render.MediaPlayers.release(doc);   // 문서가 바뀌면(핫리로드 등) 옛 문서의 소리를 바로 멈춘다
        if (shadow != null) {
            shadow.unbind(doc);
            shadow.bind(d);
        }
        d.setOnClose(this::onClose);
        d.diagnosticStore().setStickyErrors(devErrors);                    // 오류 화면에서는 실행 중 오류가 저절로 사라지지 않는다
        if (options.serverUi()) {
            d.markServerUi();                                                 // 모드의 클라이언트 액션은 허락한 것만 불린다
            d.setServerDispatcher((el, action) -> ClientSync.sendUiAction(id, el, action));
        }
        if (scriptHost != null) scriptHost.close();                       // 문서가 바뀌면(핫리로드 등) 스크립트도 새로 시작한다
        // 스크립트는 화면이 실제로 붙은 뒤(added/init 중 먼저)에 시작한다. 생성자에서 시작하면 만들고 쓰지 않은 화면(다른 모드가 버린 대체 화면)의
        // 스크립트·타이머·스레드가 남았다(code-issues 8.1-16, screen-replace-plan 3.6)
        scriptHost = attached ? ScriptBridge.attach(d, loc, options) : null;
        // 내레이터(화면 낭독): 포커스·호버한 요소의 aria-label/글자를 읽는다(게임 설정에서 내레이터가 켜져 있을 때만)
        d.setNarrator(text -> {
            var narrator = net.minecraft.client.Minecraft.getInstance().getNarrator();
            if (narrator.isActive()) narrator.saySystemNow(text);
        });
        // 글자 입력 칸(textfield): 채팅창과 같은 시스템 클립보드, SDL 글자 입력(IME 포함) 켜기/끄기
        d.setClipboardHandler(() -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard(),
                s -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(s));
        d.setTextInputHandler((on, x, y, w, h) -> {
            var manager = net.minecraft.client.Minecraft.getInstance().textInputManager();
            if (on) {
                manager.setTextInputArea(x, y, x + w, y + h);
                manager.startTextInput(this);
            } else {
                manager.stopTextInput(this);
                preedit = null;
                // 문서 칸이 포커스를 놓으면 아직 포커스를 가진 연결 칸(채팅처럼 setCanLoseFocus(false))에 글 입력을 돌려준다(UiContainerScreen 과 같다, screen-replace-plan 4.3 (b))
                if (!wasRemoved && editor == null && shadow != null) shadow.binding.syncTextInput();
            }
        });
    }

    @Override
    protected void init() {
        attachScripts();
        if (editor != null) editor.setView(this.width, this.height);
        else doc.layout(this.width, this.height);
        startWatcher();
        if (startInEditor) {
            startInEditor = false;
            toggleEditor();
        }
        // 스크립트가 onInit 에서 만드는 요소까지 첫 프레임에 보이게(이전 화면이 그대로 보이는 동안 기다린다). 레이아웃 뒤에 둔다: onInit 이 크기를 읽는다
        if (editor == null) ScriptBridge.awaitInit(scriptHost);
    }

    /** {@code <screen title="...">} 가 있으면 그 제목(내레이터가 화면을 열 때 읽는다), 없으면 원래 제목(3.1-screen-title). */
    @Override
    public net.minecraft.network.chat.Component getTitle() {
        UiDocument d = doc;
        String t = d == null ? null : d.screenTitle();
        return t == null ? super.getTitle() : net.minecraft.network.chat.Component.literal(t);
    }

    /** 지금 감시하는 폴더(다시 읽은 문서가 다른 팩을 include 하게 되면 감시를 다시 시작한다). */
    private java.util.Map<Path, Boolean> watchedRoots = java.util.Map.of();

    /**
     * 핫리로드 감시를 시작한다(이미 같은 폴더를 보고 있으면 그대로). 문서의 팩과, 문서가 include·스타일시트를 가져온 다른 팩(의존 팩)을 함께 본다(8.3-9).
     * zip/jar 안의 팩은 감시할 수 없다.
     */
    private void startWatcher() {
        if (!options.hotReload()) return;
        java.util.Map<Path, Boolean> roots = UiFileWatcher.rootsOf(loc, doc);
        if (roots.isEmpty() || watcher != null && roots.equals(watchedRoots)) return;
        if (watcher != null) watcher.close();
        watcher = null;
        try {
            watcher = UiFileWatcher.start(roots);
            watchedRoots = roots;
        } catch (IOException e) {
            LOG.warn("[better-uiux] hot reload disabled: {}", e.toString());
        }
    }

    /** 창 크기/GUI scale 변경 시 마인크래프트가 init() 대신 호출한다. */
    @Override
    protected void repositionElements() {
        Screen before = this.minecraft.gui.screen();
        if (shadow != null) shadow.init(this.width, this.height);           // 원래 화면도 같은 크기로(모드 위젯이 자리를 다시 잡는다)
        // 원래 화면의 init 이 다른 화면으로 넘겼으면 지워진 이 화면은 더 놓지 않는다(screen-replace-plan 3.6).
        // "!= this" 가 아니다: NeoForge 화면 층은 아래 층 화면도 resize 한다
        if (this.minecraft.gui.screen() != before) return;
        if (editor != null) editor.setView(this.width, this.height);
        else doc.layout(this.width, this.height);
        ScreenModule.resized(activeDoc(), this.width, this.height);
    }

    @Override
    public void tick() {
        super.tick();
        if (shadow != null) shadow.tick();
        if (finishClosingIfDone()) return;                 // 그리기가 멈춰도(창 최소화) 닫힘 상한 뒤에는 닫는다
        if (doc.isClosing()) return;                       // 닫히는 동안은 다시 읽지 않는다(새 문서에는 닫힘 상태가 없다)
        if (watcher != null && watcher.pollChanged(RELOAD_QUIET_MS)) {
            if (editor == null) reload();
            else editor.externalChanged();        // 외부 편집기 저장: 저장하지 않은 변경이 없으면 받아들이고, 있으면 알리기만 한다
        }
    }

    /** 한 번 닫혔다가(하위 화면을 열었다가) 다시 열렸는가. */
    private boolean wasRemoved;
    /** 화면이 붙었는가(added 나 init 이 한 번이라도 돌았다): 그 뒤에만 스크립트를 붙인다(3.6). */
    private boolean attached;

    /**
     * 처음 붙을 때 스크립트를 시작한다. {@code added()} 와 {@code init()} 중 먼저 오는 쪽: NeoForge 의 화면 층({@code pushScreenLayer})은
     * {@code init()} 만 부른다.
     */
    private void attachScripts() {
        if (attached) return;
        attached = true;
        if (scriptHost == null && editor == null) scriptHost = ScriptBridge.attach(doc, loc, options);
    }

    /** 하위 화면(옵션 등)에서 돌아와 다시 열릴 때: 닫을 때 끊은 스크립트와 원래 화면을 다시 잇는다. */
    @Override
    public void added() {
        super.added();
        attachScripts();
        if (!wasRemoved) return;
        wasRemoved = false;
        if (shadow != null) {
            shadow.bind(doc);
            shadow.added();
        }
        // 스크립트는 removed() 에서 닫혔다. 같은 문서에 다시 붙이면 onInit 이 한 번 더 돌아 스크립트가 만든 요소가 겹친다
        // (api_demo 에서 openVanilla 로 갔다 오면 버튼이 늘었다): 스크립트가 있는 문서는 파일에서 새로 읽어 처음부터 시작한다
        if (editor == null) {
            if (!doc.queryAll("script").isEmpty()) {
                reload();
                if (error != null) bind(doc);                              // 다시 읽지 못하면 옛 문서라도 다시 잇는다
            } else {
                bind(doc);
            }
        }
        // removed() 가 감시를 닫는다. 돌아올 때 마인크래프트는 init() 이 아니라 repositionElements() 를 부르므로(이 화면은 init 을 다시 부르지 않게
        // 재정의했다) 여기서 다시 시작한다. 전에는 자식 화면에서 돌아오면 핫리로드가 멈췄다(code-issues 8.5-5)
        startWatcher();
    }

    @Override
    public void removed() {
        super.removed();
        wasRemoved = true;
        UiApi.fireClosed(id, doc);                                         // 모드의 닫힘 훅(5.5-close-hook)
        doc.cancelClosing();                               // 다른 화면으로 갔다: 돌아올 때 닫히는 모양이 남지 않게
        doc.cancelPress();                                                 // 누른 채 떠났다: 뗌이 오지 않으므로 문서의 누름 상태를 지운다(pointercancel, code-issues 8.11-1)
        closeScheduled = false;
        if (shadow != null) {
            shadow.removed();
            shadow.unbind(doc);
        }
        if (options.serverUi()) ClientSync.screenClosed(id);
        dev.magyul.betteruiux.mc26.render.MediaPlayers.release(doc);                                  // <video>/<audio> 소리를 바로 멈춘다
        if (scriptHost != null) {
            scriptHost.close();
            scriptHost = null;
        }
        if (watcher != null) {
            watcher.close();
            watcher = null;
        }
    }

    /** 편집기 브리지가 요청한 다시 불러오기: 에디터가 열려 있으면 바깥 변경 처리(저장하지 않은 변경 보호), 아니면 다시 읽는다. 렌더 스레드에서. */
    @Override
    public boolean reloadNow() {
        if (editor != null) editor.externalChanged();
        else reload();
        return true;
    }

    /** 편집기 브리지의 eval: 이 화면의 스크립트 샌드박스에서 돌린다(결과는 console 로). 스크립트가 없으면 false. */
    @Override
    public boolean evalScript(String code) { return scriptHost != null && scriptHost.eval(code); }

    private final BridgeHighlight highlight = new BridgeHighlight();

    /** 편집기 브리지의 요소 강조: 소스 번호가 {@code sourceIndex} 인 요소에 2초 동안 외곽선을 그린다. */
    @Override
    public void highlight(int sourceIndex) { highlight.set(sourceIndex); }

    @Override
    public boolean editorOpen() { return editor != null; }

    /** 다시 읽기에 실패해 이전 화면을 유지 중이면 그 오류(아니면 null). */
    @Override
    public UiDiagnostic loadError() { return error; }

    /**
     * F8 을 편집기가 가져가는가(편집기가 닫혀 있을 때). 편집기를 켤 수 있는 화면이면 늘 가져가고, 아니면("편집기가 꺼져 있다" 안내만 낼 때)
     * 게임·다른 모드의 키를 F8 에 묶어 두었으면 그 키에 넘긴다(code-issues 8.14-14).
     */
    static boolean editorKey(Options options, net.minecraft.client.input.KeyEvent event) {
        if (event.key() != InputConstants.KEY_F8) return false;
        if (options.editorEnabled() && options.editable()) return true;
        for (net.minecraft.client.KeyMapping k : net.minecraft.client.Minecraft.getInstance().options.keyMappings) if (k.matches(event)) return false;
        return true;
    }

    /**
     * 다시 읽은 대체 화면 문서에 스크립트가 생겼는데 그 팩의 스크립트를 돌릴 수 없는가({@code "*"} 로만 들어온 팩이고 {@code [scripting] enabled} 가 꺼짐).
     * 처음 대체할 때는 이런 문서를 바닐라로 둔다(ScreenReplacer): 다시 읽을 때도 죽은 문서로 바꾸지 않는다.
     */
    static boolean untrustedScripts(boolean replacement, Options options, UiDocument next) {
        return replacement && !options.scripting() && !options.serverUi() && !next.queryAll("script").isEmpty();
    }

    private void reload() {
        errorView.reset();                                                  // 다시 읽을 때마다 닫았던 오류도 다시 보인다(Vite 와 같다)
        UiDocument next = null;
        try {
            next = UiDocumentLoader.load(loc, metrics);
            if (untrustedScripts(shadow != null, options, next)) {
                // 처음 대체할 때(ScreenReplacer, 규칙 C)처럼 스크립트를 돌릴 수 없는 대체 화면을 띄우지 않는다: 옛 문서를 둔다(code-issues 8.14-14)
                error = UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.script.host.untrusted_pack", "config.toml"));
                LOG.warn("[better-uiux] reload failed (keeping '{}'): {}", id, error.describe());
                return;
            }
            if (options.serverUi()) next.markServerUi();                      // 훅도 서버 화면인지 안다(bind 에서도 표시한다)
            UiApi.fireOpened(id, next);   // 핫리로드로 새 문서가 만들어져도 모드의 초기화 훅을 다시 적용한다
            // 스크립트·그림자 화면을 잇기 전에 레이아웃한다: 여기까지 실패하면 옛 문서와 그 스크립트가 그대로 남는다(code-issues 8.5-9)
            next.layout(this.width, this.height);
            bind(next);
            UiDocument old = doc;
            doc = next;
            if (old != next) UiApi.fireClosed(id, old);                       // 모드의 닫힘 훅: 옛 문서는 더 쓰이지 않는다
            error = null;
            LOG.info("[better-uiux] reloaded '{}'", id);
            startWatcher();                                                  // include 한 다른 팩이 바뀌었으면 그 폴더도 본다
            ScriptBridge.awaitInit(scriptHost);                              // 다시 읽은 문서도 스크립트가 만든 뒤에 그린다(핫리로드, 하위 화면에서 돌아옴)
        } catch (NoSuchFileException e) {
            error = UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.ui.file_missing", loc.path()));
        } catch (UiParseException e) {
            error = devErrors ? e.diagnostic() : UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.ui.xml_error", e.line(), e.getMessage()));
        } catch (IOException e) {
            error = UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.ui.read_failed", e.getMessage()));
        } catch (RuntimeException e) {                                      // tick() 에서 불리므로 던지면 게임이 튕긴다: 오류 패널로 돌린다
            if (next != null && next != doc) dev.magyul.betteruiux.mc26.render.MediaPlayers.release(next);
            error = UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.ui.reload_crashed", e)).withStack(UiDiagnostic.javaStack(e, 16));
        }
        if (error != null) LOG.warn("[better-uiux] reload failed (keeping '{}'): {}", id, error.describe());
    }

    // ---- 에디터 ----

    private void toggleEditor() {
        if (editor != null) {
            leaveEditor();
            return;
        }
        if (!options.editable()) {                                // 서버 화면·설정 화면·동의 창: 에디터를 켜도 편집할 수 없다
            UiOpener.say(this.minecraft, I18n.tr("better_uiux.host.editor.not_editable"));
            return;
        }
        if (!options.editorEnabled()) {
            UiOpener.say(this.minecraft, UiOpener.editorDisabled());
            return;
        }
        try {
            editor = EditorBackend.create(id, loc, baseDir, metrics, this, this.width, this.height);   // 이때 에디터 클래스가 로드된다
            error = null;
            LOG.info("[better-uiux] editor on ('{}')", id);
        } catch (NoSuchFileException e) {
            UiOpener.say(this.minecraft, I18n.tr("better_uiux.host.editor.open_missing", id));
        } catch (UiParseException e) {
            error = UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.host.editor.open_xml_error", e.line(), e.getMessage()));
        } catch (IOException e) {
            UiOpener.say(this.minecraft, I18n.tr("better_uiux.host.editor.open_read_failed", e.getMessage()));
        }
    }

    @Override public Screen screen() { return this; }

    /** 에디터의 Exit 버튼/Esc 에서 부른다. */
    public void exitEditor() {
        if (editor == null) return;
        leaveEditor();
        this.onClose();   // 열린 화면으로 돌아가지 않고 그대로 닫는다
    }

    /** 에디터의 File 메뉴에서 다른 UI 를 같은 에디터로 연다(저장하지 않은 변경이 없을 때만 불린다). */
    public void switchEditor(String otherId) {
        if (editor == null || !(dev.magyul.betteruiux.core.doc.UiSources.validId(otherId)
                || dev.magyul.betteruiux.core.doc.source.UiRef.parse(otherId) != null)) return;
        leaveEditor();
        UiOpener.open(otherId, baseDir, true);
    }

    private void leaveEditor() {
        boolean dirty = editor.isDirty();
        UiDocument edited = editor.document();
        editor.close();   // 편집 중이던 칸 취소 + 글자 입력 끄기
        editor = null;
        if (!id.isEmpty() && !loc.onDisk()) NewDocs.remove(loc);   // 저장하지 않고 떠난 새 화면은 버린다
        edited.setAnimationsEnabled(true);
        bind(edited);
        doc = edited;
        doc.layout(this.width, this.height);
        LOG.info("[better-uiux] editor off ('{}', unsaved={})", id, dirty);
    }

    /** 속성 패널 입력 경로를 실제 게임 환경(실제 폰트/좌표)에서 점검한다. 결과는 로그로만 남기고 편집은 되돌린다. */
    private void runEditorSelfTest() {
        var first = editor.document().layout().children.stream().filter(b -> b.node.sourceIndex() >= 0).findFirst();
        if (first.isEmpty()) {
            LOG.info("[better-uiux] selftest: no element is rendered");
            return;
        }
        int idx = first.get().node.sourceIndex();
        editor.select(idx);
        int fx = this.width - 142 + 60 + 6, fy = 16 + 3 + 4 * 12 + 1;   // 속성 패널의 5번째 행(너비)
        String before = editor.text();
        editor.mousePressed(fx, fy, 0);
        editor.mouseReleased(fx, fy, 0);
        boolean editing = editor.isEditingField();
        editor.charTyped('9');
        editor.keyPressed(dev.magyul.betteruiux.core.edit.EditorKey.ENTER, false, false);
        boolean changed = !editor.text().equals(before);
        LOG.info("[better-uiux] selftest: select({}) field-click({}, {}) -> editing={} -> typed '9' + Enter -> changed={} dirty={} status='{}' (view {}x{})",
                idx, fx, fy, editing, changed, editor.isDirty(), editor.status(), this.width, this.height);
        editor.undo();
    }

    // ---- 그리기 ----

    /**
     * 배경은 {@code <screen use="...">} 가 결정한다(vanilla 기본 배경을 쓰지 않는다).
     * 월드가 없을 때(타이틀 화면 등)는 vanilla 와 같이 파노라마를 먼저 깔아 배경이 비어 보이지 않게 한다(none 제외).
     */
    private boolean blurClashLogged;

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        UiDocument d = activeDoc();
        if (d.background().vanilla() && shadow != null && editor == null) {
            McGfx gfx = new McGfx(graphics, this.font);
            d.paintBackground(gfx, () -> {                                   // use="..., vanilla, ...": 그 자리에 원래 화면의 배경(메뉴 배경 텍스처 등)
                graphics.nextStratum();                                      // 원래 화면이 블러를 걸면 "이 층 앞의 것" 에 걸린다
                try {
                    shadow.original.extractBackground(graphics, mouseX, mouseY, a);
                } catch (IllegalStateException e) {                          // 앞의 blur 와 원래 화면의 블러가 겹쳤다("한 프레임에 한 번만")
                    if (!blurClashLogged) {
                        blurClashLogged = true;
                        org.slf4j.LoggerFactory.getLogger("better_uiux").warn("[better-uiux] use=\"blur, vanilla\": {} blurs by itself; drop blur", shadow.screenId);
                    }
                }
            });
            return;
        }
        if (this.minecraft.level == null && !d.background().isNone()) extractPanorama(graphics, a);
        d.paintBackground(new McGfx(graphics, this.font));
        this.minecraft.gui.hud.extractDeferredSubtitles();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int realMouseX = mouseX, realMouseY = mouseY;
        McGfx gfx = new McGfx(graphics, this.font);
        if (editor != null) {
            editor.paintDocument(gfx);   // 편집 중에는 호버/클릭 효과를 끄고, 화면 이동(팬) 위치에 맞춰 그린다
            editor.mouseMoved(mouseX, mouseY);
            editor.paint(gfx);
            paintPreedit(graphics, mouseX, mouseY, a);
            if (SELFTEST && !selfTestDone) {
                selfTestDone = true;
                runEditorSelfTest();
            }
        } else {
            if (finishClosingIfDone()) return;                                 // 닫힘 애니메이션이 끝났다: 끝 모양이 풀린 한 프레임을 그리지 않는다
            if (devErrors) errorView.update(ErrorView.items(doc.diagnostics(), error));
            if (blocked()) {                                                   // 오류 화면 아래의 문서는 호버/클릭을 받지 않는다
                mouseX = -1;
                mouseY = -1;
            }
            if (shadow != null) {
                shadow.beginFrame();
                shadow.binding.apply(doc, mouseX, mouseY, a);                                      // vanilla="..." 요소를 바닐라 위젯 자리에 맞춘다
            }
            if (shadow != null) shadow.binding.paintBelow(graphics, mouseX, mouseY, a);   // vanilla-paint-layer="below"(발전과제 나무 등)
            doc.paint(gfx, mouseX, mouseY);
            dev.magyul.betteruiux.mc26.widget.ContainerWidgets.paintCarried(graphics, doc, mouseX, mouseY);   // interactive 칸이 있으면 든 아이템을 커서에(F10e-6)
            var shaderTest = dev.magyul.betteruiux.mc26.render.PackShaders.testOverlay;                        // 팩 셰이더 시제품(F10f 0단계, GameTest 만)
            if (shaderTest != null) shaderTest.accept(graphics);
            highlight.paint(gfx, doc);                                         // 편집기 브리지가 고른 요소
            if (shadow != null) {
                shadow.binding.paint(graphics, mouseX, mouseY, a);
                shadow.paintOverlay(graphics, mouseX, mouseY, a);              // <mod-widgets> 가 놓지 않은 다른 모드의 위젯
                shadow.afterExtract(graphics, mouseX, mouseY, a);              // 다른 모드가 원래 화면 위에 그리던 것
            }
            if (devErrors) {
                errorView.paint(gfx, metrics, this.width, this.height, realMouseX, realMouseY);
                if (errorView.isOpen()) gfx.requestCursor(dev.magyul.betteruiux.api.Cursor.DEFAULT);
            } else {
                List<ErrorOverlay.Message> messages = ErrorOverlay.messages(error, doc.diagnostics());
                if (!messages.isEmpty()) ErrorOverlay.paint(gfx, metrics, this.width, messages);
            }
            paintPreedit(graphics, mouseX, mouseY, a);
        }
        if (!loggedFirstFrame) {
            loggedFirstFrame = true;
            LOG.info("[better-uiux] first frame painted: {}x{} (warnings={})", this.width, this.height, activeDoc().warnings());
        }
    }

    // ---- IME 조합창 ----

    private net.minecraft.client.input.PreeditEvent preedit;

    /**
     * SDL 이 보내 주는 IME 조합 중인 글자. 비어 있으면 조합이 끝난 것. 편집기 입력 칸, 문서 입력 칸(여기서 그린다), 연결한 바닐라 입력 칸
     * (칸이 스스로 그린다), 바닐라 순서로 보낸다(UiContainerScreen 과 같다). 전에는 연결 칸에 보내지 않아, 대체 화면의 연결 칸(채팅 등)에서
     * 한글·일본어 조합창이 보이지 않았다(code-issues 8.14-16).
     */
    @Override
    public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent event) {
        if (inputBlocked()) {                                               // 글자(charTyped)처럼 막는다
            preedit = null;
            return true;
        }
        if (editor != null) {
            if (!editor.isEditingField()) return super.preeditUpdated(event);
            preedit = event == null || event.fullText().isEmpty() ? null : event;
            return true;
        }
        if (doc.textEntryFocused()) {                                       // 키·확정 글자를 받는 칸이 조합도 받는다
            preedit = event == null || event.fullText().isEmpty() || doc.caretScreen() == null ? null : event;
            return true;
        }
        if (vanillaInput() && shadow.original.preeditUpdated(event)) return true;
        if (shadow != null && shadow.binding.preeditUpdated(event)) return true;
        return super.preeditUpdated(event);
    }

    private void paintPreedit(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int[] caret = editor != null ? editor.caretScreen() : doc.caretScreen();
        if (preedit == null || caret == null) {
            if (caret == null) preedit = null;
            return;
        }
        var overlay = new net.minecraft.client.gui.components.IMEPreeditOverlay(preedit, this.font, caret[2]);
        overlay.updateInputPosition(caret[0], caret[1]);
        overlay.extractRenderState(graphics, mouseX, mouseY, a);
    }

    // ---- 입력 ----

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (editor == null && doc.isClosing()) {                                    // 닫히는 중: Esc 를 한 번 더 누르면 바로 닫고, 다른 키는 막는다
            if (event.key() == InputConstants.KEY_ESCAPE) ScreenClosing.finishNow(this.minecraft);
            return true;
        }
        if (editor != null ? event.key() == InputConstants.KEY_F8 : editorKey(options, event)) {
            if (editor != null) editor.requestExit();   // 저장하지 않은 변경이 있으면 먼저 물어본다
            else toggleEditor();
            return true;
        }
        if (editor == null && devErrors && errorView.keyPressed(DevErrors.key(event))) return true;   // 오류 화면: Esc 닫기, ←/→ 넘기기, 나머지 키는 막는다
        if (editor != null) {
            var mapped = McEditorKeys.map(event);
            boolean used = editor.keyPressed(mapped, event.hasControlDown(), event.hasShiftDown());
            if (DEBUG) LOG.info("[better-uiux] editor key={} -> {} used={} editing={}", event.key(), mapped, used, editor.isEditingField());
            return true;   // 편집 중에는 게임 단축키(Esc 로 닫기 등)를 막는다. 나가려면 F8.
        }
        if (KeybindsModule.capture(doc, InputConstants.getKey(event))) return true;   // 스크립트가 다음 키를 기다린다(uiux:keybinds.capture)
        // 문서 입력 칸이 먼저(UiContainerScreen 의 5단계와 같다, screen-replace-plan 4.2): 연결 칸은 누른 칸이 아니어도 원래 화면이 포커스를 준 칸이면
        // 키를 받으므로(textTarget), 풀리지 않는 칸(채팅 입력, 크기를 바꾼 뒤 새로 만든 칸)이 문서 칸의 키와 글자를 가져갔다
        if (doc.textEntryFocused()) return doc.keyPressed(McUiKeys.map(event), event.hasControlDown(), event.hasShiftDown(), McUiKeys.info(event)) || super.keyPressed(event);
        if (vanillaInput() && shadow.original.keyPressed(event)) {               // <screen vanilla-input>: 원래 화면이 먼저(채팅, 발전과제)
            VanillaBinding.closeIfChatSubmitted(this, shadow.original);           // NeoForge 의 채팅은 지금 화면이 자기일 때만 닫는다
            return true;
        }
        if (shadow != null && shadow.binding.wantsKey(event) && shadow.binding.keyPressed(event)) return true;   // 묶인 입력 칸, 키 설정의 키 기다리기
        if (doc.keyPressed(McUiKeys.map(event), event.hasControlDown(), event.hasShiftDown(), McUiKeys.info(event))) return true;
        // interactive 칸 위의 Q·숫자키·왼손 키(F10e-7): 문서가 쓰지 않았고 스크립트가 keydown 을 취소하지 않았을 때
        if (doc.keyDefaultRan() && dev.magyul.betteruiux.mc26.widget.ContainerWidgets.inventoryKey(doc, event)) return true;
        if (shadow != null && !vanillaInput() && navigationKey(event) && shadow.original.keyPressed(event)) return true;
        return super.keyPressed(event);
    }

    /**
     * 대체 화면에서 문서가 쓰지 않은 Tab·화살표·Enter·Space 는 원래 화면이 받는다: 묶인 위젯은 원래 화면의 것이라 포커스 이동(목록이면 그 줄로 스크롤)과
     * 포커스 위젯 누르기를 바닐라가 한다. 그리는 쪽은 위젯의 포커스 모양을 그대로 따른다(깨끗한 인스턴스 확인 2026-11-28: 대체한 옵션에서 Tab 이 반응 없음).
     * Esc 는 넘기지 않는다(닫기는 이 화면의 onClose 가 한다).
     */
    private static boolean navigationKey(KeyEvent e) {
        int k = e.key();
        return k == InputConstants.KEY_TAB || k == InputConstants.KEY_UP || k == InputConstants.KEY_DOWN || k == InputConstants.KEY_LEFT
                || k == InputConstants.KEY_RIGHT || k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER || k == InputConstants.KEY_SPACE;
    }

    private boolean vanillaPressed;

    /** {@code <screen vanilla-input="true">}: 입력을 원래 화면이 먼저 받는다(채팅 입력·자동 완성·기록, 발전과제 탭·나무). */
    private boolean vanillaInput() {
        if (shadow == null || editor != null) return false;
        dev.magyul.betteruiux.core.doc.UiElement root = doc.query("screen");
        return root != null && dev.magyul.betteruiux.core.xml.UiNode.boolAttr(root.attr("vanilla-input"), "vanilla-input", false);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (inputBlocked()) return true;
        if (vanillaInput() && shadow.original.keyReleased(event)) return true;
        if (editor == null && shadow != null && shadow.binding.keyReleased(event)) return true;
        if (editor == null && doc.keyReleased(McUiKeys.map(event), event.hasControlDown(), event.hasShiftDown(), McUiKeys.info(event))) return true;
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (inputBlocked()) return true;
        if (editor != null) {
            boolean used = event.codepoint() <= 0xFFFF && editor.charTyped((char) event.codepoint());
            if (DEBUG) LOG.info("[better-uiux] editor char U+{} used={} editing={}", Integer.toHexString(event.codepoint()), used, editor.isEditingField());
            return true;
        }
        if (doc.textEntryFocused()) return event.codepoint() <= 0xFFFF && doc.charTyped((char) event.codepoint()) || super.charTyped(event);   // 문서 입력 칸이 먼저(keyPressed 와 같다)
        if (vanillaInput() && shadow.original.charTyped(event)) return true;
        if (shadow != null && shadow.binding.charTyped(event)) return true;
        if (event.codepoint() <= 0xFFFF && doc.charTyped((char) event.codepoint())) return true;
        return super.charTyped(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (editor == null && doc.isClosing()) return true;
        if (editor == null && devErrors && errorView.mouseClicked(event.x(), event.y())) return true;   // 오류 화면 또는 오류 배지
        if (editor != null) {
            editor.setModifiers(event.hasControlDown(), event.hasShiftDown());   // Ctrl/Shift+클릭으로 여러 개 선택
            boolean used = editor.mousePressed((int) event.x(), (int) event.y(), uiButton(event));
            if (DEBUG) LOG.info("[better-uiux] editor press ({}, {}) btn={} selected={} editing={} status='{}'", event.x(), event.y(),
                    uiButton(event), editor.selectedIndex(), editor.isEditingField(), editor.status());
            return used;
        }
        if (KeybindsModule.capture(doc, InputConstants.Type.MOUSE.getOrCreate(event.button()))) return true;
        if (shadow != null && shadow.overlayPressed(event, doubleClick)) {   // 맨 위에 그린 다른 모드의 위젯이 먼저
            doc.blur();                                                    // 바닐라처럼 바깥 누름은 문서 입력 칸의 포커스를 푼다(컨테이너와 같다, code-issues 8.5-22)
            return true;
        }
        if (vanillaInput() && shadow.original.mouseClicked(event, doubleClick)) {
            vanillaPressed = true;
            // 원래 화면이 누름을 받았다(채팅 입력 줄, 채팅의 링크): 문서 입력 칸의 포커스를 푼다. 안 풀면 위의 "문서 입력 칸이 먼저" 단계가
            // 그 뒤의 키(Enter, ↑ 기록 포함)와 글자를 계속 문서 칸에 보냈다. 글 입력은 텍스트 입력 처리기가 포커스를 가진 연결 칸에 돌려준다(4.3 (b))
            doc.blur();
            return true;
        }
        if (shadow != null && shadow.binding.mouseClicked(event, doubleClick)) {   // 바닐라 위젯에 묶인 요소는 바닐라가 처리
            doc.blur();                                                    // 바닐라 칸이 포커스를 가져갔다: 문서 입력 칸에 캐럿을 남기지 않는다(screen-replace-plan 4.3)
            return true;
        }
        doc.setModifiers(event.hasShiftDown(), event.hasControlDown(), event.hasAltDown(), false);   // 포인터 이벤트의 shiftKey 등
        boolean used = doc.mousePressed((int) event.x(), (int) event.y(), uiButton(event));
        if (DEBUG) LOG.info("[better-uiux] press ({}, {}) mc-button={} -> consumed={}", event.x(), event.y(), event.button(), used);
        // interactive 칸(F10e-7): 문서가 쓰지 않은 누름이 바깥이면 든 아이템을 버리고, 마우스 단추에 묶인 단축바·왼손 키는 칸을 바꾼다
        if (!used && doc.pressDefaultRan()) {
            if (dev.magyul.betteruiux.mc26.widget.ContainerWidgets.dropOutside(doc, (int) event.x(), (int) event.y(), uiButton(event))) return true;
            if (dev.magyul.betteruiux.mc26.widget.ContainerWidgets.inventoryMouseKey(doc, event)) return true;
        }
        return used || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (inputBlocked()) return true;
        if (editor != null) return editor.mouseReleased((int) event.x(), (int) event.y(), uiButton(event));
        if (vanillaPressed) {
            vanillaPressed = false;
            shadow.original.mouseReleased(event);
            return true;
        }
        if (shadow != null && (shadow.overlayReleased(event) | shadow.binding.mouseReleased(event))) return true;
        boolean used = doc.mouseReleased((int) event.x(), (int) event.y(), uiButton(event));
        if (DEBUG) LOG.info("[better-uiux] release ({}, {}) mc-button={} -> consumed={}", event.x(), event.y(), event.button(), used);
        return used || super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (inputBlocked()) return true;
        if (editor != null) {
            editor.setModifiers(event.hasControlDown(), event.hasShiftDown());   // 끄는 동안 Shift 를 누르면 비율 유지(F10g-5)
            return editor.mouseDragged((int) event.x(), (int) event.y());
        }
        if (vanillaPressed && shadow.original.mouseDragged(event, dx, dy)) return true;   // 발전과제 나무 끌기
        if (shadow != null && (shadow.overlayDragged(event, dx, dy) || shadow.binding.mouseDragged(event, dx, dy))) return true;
        return doc.mouseDragged((int) event.x(), (int) event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (editor == null && doc.isClosing()) return true;
        if (editor == null && devErrors && errorView.mouseScrolled(scrollY)) return true;
        if (editor != null) {
            boolean shift = net.minecraft.client.Minecraft.getInstance().hasShiftDown();
            return editor.mouseScrolled((int) x, (int) y, scrollX, scrollY, shift);
        }
        if (vanillaInput() && shadow.original.mouseScrolled(x, y, scrollX, scrollY)) return true;
        if (shadow != null && shadow.binding.mouseScrolled(x, y, scrollX, scrollY)) return true;
        return doc.mouseScrolled((int) x, (int) y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    /**
     * 마인크래프트 버튼 번호 → 코어 번호(DOM 관례: 0=좌, 1=가운데, 2=우).
     * 26.x 는 SDL 기반이라 좌클릭이 1 이다(예전 GLFW 는 0). 상수를 기준으로 변환해 번호 체계 변경에 대비한다.
     */
    private static int uiButton(MouseButtonEvent event) {
        return event.button() - InputConstants.MOUSE_BUTTON_LEFT;
    }

    private Runnable closeOverride;

    /** 닫기(Esc, close 동작)를 가로챈다: 월드 밖에서 뜨는 확인 창처럼 닫을 때 돌아갈 화면을 직접 정해야 하는 화면이 쓴다. */
    public void setCloseOverride(Runnable handler) { this.closeOverride = handler; }

    @Override
    public void onClose() {
        if (closeOverride != null) closeOverride.run();
        else if (shadow != null) closeLikeOriginal();                        // 원래 화면이 닫히던 대로(부모 화면으로, 게임으로)
        else if (parent != null) ScreenClose.toParent(this.minecraft, parent);   // 그사이 닫힌 컨테이너 부모면 게임으로(screen-replace-plan 3.4)
        else {
            // 부모 없이 게임으로: 열린 컨테이너는 서버에서도 닫고, 플레이어 인벤토리의 커서·2x2 제작 칸은 돌려놓는다(code-issues 8.5-2·8.5-13)
            var p = this.minecraft.player;
            if (p != null && p.hasContainerOpen()) p.closeContainer();
            else {
                ScreenClose.returnCursor(this.minecraft);
                super.onClose();
            }
        }
    }

    /**
     * 원래 화면의 {@code onClose}. 그것이 게임으로 갔을 때만({@code setScreen(null)}) 커서·제작 칸을 돌려놓는다. 부모 화면(대체된 인벤토리 등)으로
     * 돌아가면 커서 아이템은 그대로 있어야 한다. 원래 화면이 어디로 갈지는 미리 알 수 없어서 닫은 뒤에 본다(닫기 패킷은 화면과 상관없이 처리된다).
     */
    private void closeLikeOriginal() {
        ScreenClose.wentToGame = false;
        shadow.original.onClose();
        // setScreen(null) 안에서 다른 모드의 닫기 리스너가 새 화면을 열었어도 게임으로 간 것이다(code-issues 8.11-2). 새 컨테이너가 열렸으면 returnCursor 가 건너뛴다
        if (ScreenClose.wentToGame || this.minecraft.gui.screen() == null) ScreenClose.returnCursor(this.minecraft);
        ScreenClose.wentToGame = false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return editor == null && doc.focusedElement() == null && (shadow == null || shadow.original.shouldCloseOnEsc());
    }

    /** {@code <screen pause="true|false">} 가 정한다. 없으면 대신하는 원래 화면을 따르고, 그것도 없으면 멈추지 않는다. */
    @Override
    public boolean isPauseScreen() {
        String p = doc.root().attr("pause");
        if (p != null) return dev.magyul.betteruiux.core.xml.UiNode.boolAttr(p, "pause", false);   // lint 의 BOOL 과 같게(code-issues 8.15-3)
        return shadow != null && shadow.original.isPauseScreen();
    }
}
