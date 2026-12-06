package dev.magyul.betteruiux.mc26.screen;


import dev.magyul.betteruiux.mc26.input.McUiKeys;
import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.mc26.script.module.KeybindsModule;
import dev.magyul.betteruiux.mc26.script.module.ScreenModule;
import dev.magyul.betteruiux.mc26.widget.ContainerWidgets;
import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.diag.ErrorView;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.ErrorOverlay;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiFileWatcher;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 컨테이너(인벤토리, 상자, 화로 ...)를 uiml 로 보여 주는 화면. 바닐라 {@link AbstractContainerScreen} 을 그대로 상속해서
 * 슬롯 클릭/드래그 분배/더블클릭 모으기/숫자키/버리기, 아이템·툴팁·손에 든 아이템 그리기는 모두 바닐라가 한다.
 * 이 화면은 문서를 그리고, 레이아웃이 끝날 때마다 메뉴의 각 {@link Slot} 좌표를 문서의 {@code <item-slot>}/{@code <item-grid>} 자리로 옮긴다.
 * 그래서 {@code AbstractContainerScreen} 공통 메서드·필드(슬롯 클릭, 호버 슬롯, GUI 영역)에 붙는 다른 모드(정렬 버튼, Mouse Tweaks, 레시피 뷰어의 일반 오버레이)는
 * 그대로 동작한다. 다만 원래 화면 클래스에 맞춰 등록한 처리(레시피 뷰어의 클래스별 배제 영역·클릭 영역·레시피 책 처리기)는 이 클래스에 맞지 않아
 * 붙지 않을 수 있다(screen-replace-plan 5.14).
 *
 * <p>문서에 자리가 없는 슬롯은 화면 밖으로 보낸다(보이지도 눌리지도 않는다). 칸이 숨었거나 잘렸거나 다른 상자에 가려도 그렇다:
 * 바닐라 슬롯은 변환·잘라내기 없이 그려지므로 보이는 칸만 쓴다(조상의 이동은 따른다).
 * {@code leftPos/topPos/imageWidth/imageHeight}(다른 모드가 GUI 영역으로 쓰는 값)는 {@code container-area="true"} 요소들,
 * 없으면 슬롯 자리들을 감싼 사각형이다. 효과가 없는 슬롯 태그(1대1 문서 안, 메뉴 밖 번호, 두 번 잡힌 번호)는 문서 경고로 알린다.
 *
 * <p>1대1 모드({@code <screen vanilla-slots="true">}): 슬롯을 옮기지 않고(바닐라 자리), GUI 영역은 원래(그림자) 화면을 매 프레임 따른다.
 * 원래 화면에 레시피 책이 있으면(인벤토리, 화로, 제작대) 그리기·입력·고스트 레시피·서버의 레시피 갱신을 원래 화면의 레시피 책에 넘기고,
 * 인벤토리의 상태 효과 목록도 원래 화면이 그린다. 문서는 {@code vanilla="screen"} 요소로 GUI 영역과 원래 화면의 값(제목, 진행도)을 쓴다.
 */
public final class UiContainerScreen extends AbstractContainerScreen<AbstractContainerMenu>
        implements UiHostScreen, net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener, dev.magyul.betteruiux.mc26.editor.EditorBackend.Host {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final int OFFSCREEN = -10_000;
    /** 슬롯 아이템을 보이는 칸의 최소 불투명도: 바닐라 아이템은 반투명하게 그릴 수 없어 그 아래에서는 숨긴다(문서 안 아이템과 같은 규칙, close-anim-plan 2단계). */
    /** 메뉴 슬롯 아이템의 불투명도(칸을 놓은 요소 중 가장 흐린 값, 1대1 이면 GUI 불투명도). 페이드 중에도 아이템이 함께 흐려진다(F10c). */
    private float slotAlpha = 1f;

    /** 지금 메뉴 슬롯 아이템의 불투명도(GameTest 용). */
    public float slotAlpha() { return slotAlpha; }

    private final String id;
    private final UiLocation loc;
    private final TextMetrics metrics;
    private final UiScreen.Options options;
    /** 보여 주는 문서. 핫리로드가 같은 호스트(같은 메뉴)에서 바꾼다(screen-replace-plan 6.2). 렌더 스레드 전용. */
    private UiDocument doc;
    /** 폴더 팩·설정 폴더 문서의 핫리로드 감시({@code [hotReload] enabled}). 화면이 보이는 동안만 돈다. */
    private UiFileWatcher watcher;
    /** 다시 읽기에 실패해 옛 문서를 보여 주는 중이면 그 오류(오류 화면·띠에 보인다), 아니면 null. */
    private UiDiagnostic error;
    private static final long RELOAD_QUIET_MS = 120;
    private ShadowScreen shadow;
    private ScriptBridge.Attached scriptHost;
    private boolean docPressed, wasRemoved;
    /**
     * 바닐라가 먼저 받고 문서는 이벤트만 받은 누름(뿌리·빈 곳, screen-replace-plan 4.0 의 9단계·4.5): 뗌·끌기도 바닐라 다음 문서로 보낸다.
     * {@link #docPressed} 와 달리 바닐라의 뗌(빠른 제작 드래그, 바깥 버리기)을 먹지 않는다.
     */
    private boolean docSidePress;
    /** 개발 모드 오류 화면({@code [errors] overlay}). 꺼져 있으면 예전처럼 위쪽 띠. */
    private final boolean devErrors = DevErrors.enabled();
    private final ErrorView errorView = new ErrorView();

    /** 입력을 오류 화면이 막고 있는지. */
    private boolean blocked() { return devErrors && errorView.blocksInput(); }

    /** 개발 모드 오류 화면이 열려 있는지(GameTest 용). */
    public boolean errorPanelOpen() { return devErrors && errorView.isOpen(); }

    /** 오류 화면이 마지막으로 그린 위치 줄(파일:줄)의 자리 {x, y, w, h}(GameTest 용). */
    public int[] errorPanelLinkArea() { return errorView.panel().linkArea(); }

    // ---- 프레임 스냅숏(screen-replace-plan 5.0·5.12, code-issues 8.5-38) ----
    // 프레임마다 한 번(extractBackground 의 doc.paint 바로 뒤, 문서 잠금 안)과 마우스 처리기마다 바닐라 처리 전에 찍는다.
    // 바닐라는 isHovering 을 슬롯마다, 매 프레임과 마우스 이벤트마다 부른다: 전에는 그 안에서 트리 전체를 잠금 없이 질의해
    // 프레임마다 수십 번 DOM 을 돌았고, 스크립트 스레드가 DOM 을 바꾸는 중이면 튕길 수 있었다.
    // isHovering·slotAt·레시피 책 위임은 이 값만 읽는다(잠금도 질의도 없다). 렌더 스레드 전용.

    /** 오류 화면이 입력을 막는가. */
    private boolean inputBlocked;
    /** 문서 덮개가 포인터를 모두 잡는가: 열린 팝업(드롭다운)이나 모달 대화상자({@link UiDocument#capturesPointer}, screen-replace-plan 5.5). */
    private boolean overlayCaptures;
    /** 열린 popover 상자들 {x, y, w, h}: 그 안의 포인터 입력은 문서가 먼저 받는다. */
    private int[][] popoverAreas = new int[0][];
    /** 이 프레임의 마우스 아래 요소나 조상이 {@code tooltip} 을 가졌는가(빈 값 포함, screen-replace-plan 5.10). 그러면 바닐라 아이템 툴팁을 띄우지 않는다. */
    private boolean authorTooltip;
    /** 1대1 모드인가({@code <screen vanilla-slots="true">}, 원래 화면이 컨테이너 화면). */
    private boolean oneToOne;
    /**
     * 꾸미기 모드인가({@code <screen vanilla-slots="true" vanilla-input="true">}, F10e-5, screen-replace-plan 2.3 의 2단계): 입력과 앞쪽 그리기(슬롯·글자·위젯·툴팁·
     * 든 아이템)는 원래 화면이 하고, 문서는 배경과 꾸밈, 그리고 문서가 받는 요소(뿌리가 아닌 상호작용 상자, 글 포커스)만 한다.
     */
    private boolean decorate;

    /** 꾸미기 모드인가(GameTest 용). */
    public boolean decorating() { return decorate; }

    /** 원래 화면의 호버 슬롯을 호스트에 베낀다(다른 모드가 호스트의 hoveredSlot 을 본다. Fabric 에는 public getter 가 없다). */
    private static Field hoveredField;

    private void copyHovered() {
        try {
            if (hoveredField == null) {
                hoveredField = AbstractContainerScreen.class.getDeclaredField("hoveredSlot");
                hoveredField.setAccessible(true);
            }
            this.hoveredSlot = (Slot) hoveredField.get(shadow.original);
        } catch (ReflectiveOperationException | RuntimeException e) {
            this.hoveredSlot = null;
        }
    }

    /** 꾸미기 모드에서 이 점을 문서가 받는가: 뿌리가 아닌 상호작용 상자 위이거나 문서 입력 칸에 글 포커스가 있다. */
    private boolean docTakes(double x, double y, int button) {
        return doc.textEntryFocused() || doc.pressTargetAt((int) x, (int) y, button);
    }
    /** 원래 화면의 레시피 책(1대1 모드이고 원래 화면이 초기화된 레시피 책 화면일 때만, 아니면 null)과 좁은 창 여부. */
    private net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book;
    private boolean bookNarrow;

    /** 스냅숏을 찍는다. 문서 잠금 안에서만 부른다. */
    private void snapshotLocked() {
        inputBlocked = blocked();
        overlayCaptures = doc.capturesPointer();
        popoverAreas = doc.popoverAreas();
        UiNode root = doc.root();
        oneToOne = shadow != null && shadow.original instanceof AbstractContainerScreen<?> && root != null
                && dev.magyul.betteruiux.core.xml.UiNode.boolAttr(root.attr("vanilla-slots"), "vanilla-slots", false);
        decorate = oneToOne && dev.magyul.betteruiux.core.xml.UiNode.boolAttr(root.attr("vanilla-input"), "vanilla-input", false);
        var before = book;
        book = oneToOne ? resolveBook() : null;
        bookNarrow = book != null && Boolean.TRUE.equals(get(NARROW, shadow.original));
        // 1대1 이 아니게 됐다(핫리로드로 옮긴 배치, 스크립트가 vanilla-slots 를 지움): 책을 눌러 준 포커스를 푼다. 책은 그리지도 보내지도 않는데
        // 원래 화면 안에서는 여전히 보이므로, 남겨 두면 super.keyPressed 가 포커스 자식인 책에 키를 보내 T 가 숨은 검색 칸을 잡고
        // 그 뒤로 Esc 밖의 키(E, Q, 1-9, F)와 글자를 모두 삼켰다(F7d1)
        if (before != null && before != book && getFocused() == before) setFocused(null);
    }

    /** 마우스 처리기 들머리: 바닐라 처리 전에 스냅숏을 다시 찍는다(프레임 사이에 스크립트가 문서를 바꿨을 수 있다). */
    private void snapshot() {
        var lock = doc.lock();
        lock.lock();
        try {
            snapshotLocked();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 이 점의 포인터 입력(누름, 휠, 슬롯 호버)을 문서가 먼저 받는가: 덮개가 포인터를 잡았거나 점이 열린 popover 안(screen-replace-plan 5.5).
     * 스냅숏만 읽는다. 그러면 바닐라는 그 아래 슬롯을 호버·클릭·툴팁으로 보지 않는다.
     */
    private boolean pointerBlocked(double x, double y) {
        if (overlayCaptures) return true;
        for (int[] r : popoverAreas) if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) return true;
        return false;
    }

    UiContainerScreen(AbstractContainerMenu menu, Inventory inventory, Component title, String id, UiLocation loc, Path baseDir,
                      TextMetrics metrics, UiDocument doc, UiScreen.Options options) {
        super(menu, inventory, title, 176, 166);
        this.id = id;
        this.loc = loc;
        this.metrics = metrics;
        this.options = options;
        this.doc = doc;
        this.baseDir = baseDir;
        // 오류 위치(파일:줄)를 누르면 편집기로(연결된 VS Code, 없으면 바깥 편집기). 전에는 UiScreen 에만 이어져 눌러도 아무것도 하지 않았다(screen-replace-plan 6.3)
        errorView.setOnOpen(pos -> dev.magyul.betteruiux.mc26.bridge.GameBridge.reveal(loc, pos));
        bind();
        UserActivation.created(this);                                     // 사용자 동작 없이 스크립트가 여는 중이면 적는다(code-issues 8.1-14)
    }

    void attachShadow(ShadowScreen s) {
        this.shadow = s;
        if (s != null) {
            s.bind(doc);
            s.setHost(this);                                               // 이 화면에도 붙은 모드 위젯의 쌍둥이를 호스트 쪽으로 돌린다(screen-replace-plan 5.11)
        }
    }

    private static Field leftField, topField;

    /** 컨테이너 화면의 GUI 원점 {leftPos, topPos}(슬롯 좌표의 기준). 테스트·도구용. */
    public static int[] origin(AbstractContainerScreen<?> screen) {
        try {
            if (leftField == null) {
                leftField = field(AbstractContainerScreen.class, "leftPos");
                topField = field(AbstractContainerScreen.class, "topPos");
            }
            return new int[] {leftField.getInt(screen), topField.getInt(screen)};
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new int[] {0, 0};
        }
    }

    // ---- UiHostScreen ----

    @Override public UiDocument document() { return doc; }

    @Override public String uiId() { return id; }

    @Override public String replacedScreenId() { return shadow == null ? null : shadow.screenId; }

    @Override public ShadowScreen shadow() { return shadow; }

    @Override public UiLocation location() { return loc; }

    @Override public UiDiagnostic loadError() { return error; }

    /** 편집기 브리지가 요청한 다시 불러오기(렌더 스레드). 컨테이너 화면에는 편집기가 없어 늘 다시 읽는다. */
    @Override
    public boolean reloadNow() {
        reload();
        return true;
    }

    /** 편집기 브리지의 eval: 이 화면의 스크립트 샌드박스에서 돌린다(결과는 console 로). 스크립트가 없으면 false. */
    @Override public boolean evalScript(String code) { return scriptHost != null && scriptHost.eval(code); }

    private final BridgeHighlight highlight = new BridgeHighlight();

    /** 편집기 브리지의 요소 강조. 아이템·툴팁 위에 그린다(extractRenderState). */
    @Override public void highlight(int sourceIndex) { highlight.set(sourceIndex); }

    /**
     * 문서를 이 메뉴의 컨테이너 대체 문서로 적고 메뉴 값을 붙인다. 문서의 첫 레이아웃과 모드의 열림 훅({@code UiApi.fireOpened})보다 먼저 불러야 한다
     * (처음 대체할 때는 {@code ScreenReplacer}, 다시 불러올 때는 {@link #reload}): 전에는 다시 불러온 새 문서를 이 표에 적기 전에 배치해
     * 첫 배치가 {@code player.inventoryMenu}(46칸)로 {@code count} 를 잘라 거짓 경고를 남기고, {@code {menu.*}} 가 없어 격자가 0x0 이었다.
     */
    static void bindMenu(UiDocument doc, AbstractContainerMenu menu, net.minecraft.network.chat.Component title) {
        ContainerWidgets.containerDocument(doc, menu);                    // 이 문서의 칸 번호는 이 메뉴의 번호다(그 밖의 문서는 player.inventoryMenu, screen-replace-plan 8.2)
        // 컨테이너 대체 문서에만 있는 메뉴 값(8.2-5): {menu.size}, {menu.containerSlots}(플레이어 인벤토리가 아닌 칸 수), {menu.rows}(상자 줄 수, 상자가 아니면 0).
        // 문서 하나로 1-6줄 상자를 모두 덮는다(<item-grid count="{menu.containerSlots}"/>). 팩 화면에는 값이 없어 count 가 0 이 된다
        int containerSlots = 0;
        for (Slot s : menu.slots) if (!(s.container instanceof Inventory)) containerSlots++;
        doc.set("menu.size", menu.slots.size());
        doc.set("menu.containerSlots", containerSlots);
        doc.set("menu.rows", menu instanceof net.minecraft.world.inventory.ChestMenu chest ? chest.getRowCount() : 0);
        // 화면 제목(F10g-4): 이름표로 이름을 붙인 상자·호퍼는 그 이름, 아니면 기본 이름("상자")의 지금 언어. 메뉴가 열릴 때 정해지므로 다시 묶지 않는다
        String[] names = containerNames(title);
        doc.set("container.name", names[0]);
        doc.set("container.customName", names[1]);
        doc.set("menu.title", names[0]);
    }

    /**
     * 화면 제목 → {@code {container.name}, {container.customName}}. 바닐라의 기본 이름은 번역 키({@code container.chest})로 오고,
     * 이름표 이름은 글자로 온다: 번역 키가 아니면 붙인 이름이다.
     */
    public static String[] containerNames(net.minecraft.network.chat.Component title) {
        String name = title == null ? "" : title.getString();
        boolean custom = title != null && !(title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents);
        return new String[] {name, custom ? name : ""};
    }

    /** 화면이 붙었는가(added 나 init 이 한 번이라도 돌았다): 그 뒤에만 스크립트를 붙인다(screen-replace-plan 3.6). */
    private boolean attached;

    // ---- 편집기(F10e-4, screen-replace-plan 6.4 2단계) ----

    /** 설정 폴더({@code config/better-uiux}): 편집기의 다른 화면 열기에 쓴다. */
    private final Path baseDir;
    /** 열린 인게임 편집기(없으면 null). 편집하는 동안 바닐라 슬롯·아이템·툴팁은 그리지 않고 입력은 모두 편집기로 간다. */
    private dev.magyul.betteruiux.core.edit.EditorController editor;

    /** 열린 편집기(GameTest 용). */
    public dev.magyul.betteruiux.core.edit.EditorController editor() { return editor; }

    @Override public net.minecraft.client.gui.screens.Screen screen() { return this; }

    private void toggleEditor() {
        if (editor != null) {
            leaveEditor();
            return;
        }
        if (!options.editable()) {
            UiOpener.say(this.minecraft, I18n.tr("better_uiux.host.editor.not_editable"));
            return;
        }
        if (!options.editorEnabled()) {
            UiOpener.say(this.minecraft, UiOpener.editorDisabled());
            return;
        }
        try {
            editor = dev.magyul.betteruiux.mc26.editor.EditorBackend.create(id, loc, baseDir, metrics, this, this.width, this.height);
            restoreSlots();                                                // 편집하는 동안 슬롯은 바닐라 자리(그리지 않는다): 문서가 바뀌어도 낡은 자리를 가리키지 않게
            LOG.info("[better-uiux] editor on ('{}', container)", id);
        } catch (java.nio.file.NoSuchFileException e) {
            UiOpener.say(this.minecraft, I18n.tr("better_uiux.host.editor.open_missing", id));
        } catch (dev.magyul.betteruiux.core.xml.UiParseException e) {
            error = UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.host.editor.open_xml_error", e.line(), e.getMessage()));
        } catch (IOException e) {
            UiOpener.say(this.minecraft, I18n.tr("better_uiux.host.editor.open_read_failed", e.getMessage()));
        }
    }

    /** 편집기를 끝내고 편집한 문서로 돌아온다(슬롯을 다시 놓는다). */
    private void leaveEditor() {
        var ed = editor;
        UiDocument edited = ed.document();
        ed.close();
        editor = null;
        if (!id.isEmpty() && !loc.onDisk()) dev.magyul.betteruiux.mc26.NewDocs.remove(loc);
        edited.setAnimationsEnabled(true);
        bindMenu(edited, menu, title);
        swap(edited);
        doc.layout(this.width, this.height);
        placeSlots(Integer.MIN_VALUE, Integer.MIN_VALUE);
        LOG.info("[better-uiux] editor off ('{}', container, unsaved={})", id, ed.isDirty());
    }

    /**
     * 편집기의 Exit·F8: 편집기를 끝내고 같은 상자로 돌아온다(팩 화면과 달리 닫지 않는다: 닫으면 서버에서도 컨테이너가 닫혀 다시 열어야 한다).
     * 상자를 닫으려면 돌아온 뒤 Esc.
     */
    @Override
    public void exitEditor() {
        if (editor == null) return;
        leaveEditor();
    }

    /** 편집기의 File 메뉴: 이 컨테이너를 닫고 다른 화면을 편집기로 연다. */
    @Override
    public void switchEditor(String otherId) {
        if (editor == null || !(dev.magyul.betteruiux.core.doc.UiSources.validId(otherId)
                || dev.magyul.betteruiux.core.doc.source.UiRef.parse(otherId) != null)) return;
        leaveEditor();
        this.onClose();
        UiOpener.open(otherId, baseDir, true);
    }

    private void attachScripts() {
        if (attached) return;
        attached = true;
        if (scriptHost == null) scriptHost = ScriptBridge.attach(doc, loc, options);
    }

    private void bind() {
        bindMenu(doc, menu, title);
        doc.setOnClose(this::onClose);
        doc.setDeferredOverlays(true);                                     // 팝업·툴팁·토스트·popover·모달은 아이템 위에(extractCarriedItem, screen-replace-plan 5.5)
        doc.diagnosticStore().setStickyErrors(devErrors);
        if (scriptHost != null) scriptHost.close();
        scriptHost = attached ? ScriptBridge.attach(doc, loc, options) : null;   // 붙은 뒤에만(UiScreen 과 같다, screen-replace-plan 3.6)
        // 내레이터(화면 낭독): UiScreen 과 같다. 전에는 없어 대체된 인벤토리·상자의 UIML 글·단추가 들리지 않았다(screen-replace-plan 4.7, code-issues 8.5-28)
        doc.setNarrator(text -> {
            var narrator = net.minecraft.client.Minecraft.getInstance().getNarrator();
            if (narrator.isActive()) narrator.saySystemNow(text);
        });
        doc.setClipboardHandler(() -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard(),
                s -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(s));
        doc.setTextInputHandler((on, x, y, w, h) -> {
            var manager = net.minecraft.client.Minecraft.getInstance().textInputManager();
            if (on) {
                manager.setTextInputArea(x, y, x + w, y + h);
                manager.startTextInput(this);
            } else {
                manager.stopTextInput(this);
                preedit = null;                                            // 입력 칸을 떠나면 남은 조합창도 지운다
                // 문서 칸이 스스로 포커스를 놓아도(Esc, 문서 안의 다른 곳 클릭) 포커스를 가진 연결 칸에 글 입력을 돌려준다(screen-replace-plan 4.3 (b)).
                // 전에는 슬롯·연결 클릭의 blur 뒤에만 돌려줘, 그 밖에는 연결 칸이 키(E 포함)를 삼키는데 글자는 오지 않았다
                syncTextInput();
            }
        });
    }

    /**
     * SDL 글 입력을 아직 포커스를 가진 연결 바닐라 입력 칸에 돌려준다({@link VanillaBinding#syncTextInput}). 레시피 책 검색이 잡았거나(그 칸이 글 입력을 가졌다)
     * 화면을 떠나는 중이면({@code Gui.setScreen} 이 글 입력을 끈 뒤 {@link #removed} 의 blur) 돌려주지 않는다.
     */
    private void syncTextInput() {
        if (wasRemoved || shadow == null) return;
        var rb = book;
        if (rb != null && rb.isVisible() && rb.capturesInput()) return;   // 숨은 책(리로드한 문서가 책을 두지 않음)의 검색 칸은 글 입력을 쥐지 않는다(code-issues 8.14-16)
        shadow.binding.syncTextInput();
    }

    // ---- 슬롯 배치 ----

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Field slotX, slotY, imageW, imageH;
    private static boolean reflectFailed;
    /** 슬롯을 옮기지 못한다는 문서 경고를 이 화면에서 냈는가. */
    private boolean warnedReflect;

    /**
     * 옮기기 전 슬롯 자리 {x, y}(렌더 스레드 전용). 화면보다 오래 사는 슬롯은 공유 {@code player.inventoryMenu} 것뿐이라, 닫을 때 되돌리지 않으면
     * 옮긴 자리가 그 뒤의 바닐라 {@code InventoryScreen} 에 남는다(screen-replace-plan 5.2, code-issues 8.5-3). 화면마다 두지 않고 공유한다:
     * 앞 호스트가 되돌리지 않은 자리를 원래 자리로 적지 않게. {@code Slot} 은 동일성으로 비교하고(모드 슬롯이 {@code equals} 를 값으로
     * 재정의해도 다른 메뉴의 슬롯과 자리를 나누지 않는다, code-issues 8.11-5), 새 {@code LocalPlayer} 가 생기면 항목이 빠진다(약한 참조).
     */
    private static final SlotHomes HOME = new SlotHomes();

    /** GameTest 훅: 이 슬롯의 옮기기 전 자리가 남아 있는가. 렌더 스레드에서. */
    public static boolean homeHas(Slot s) { return HOME.containsKey(s); }

    /** 동일성으로 찾는 약한 키 지도(슬롯 → 원래 자리). {@code WeakHashMap} 은 {@code equals} 로 찾는다. 렌더 스레드 전용. */
    static final class SlotHomes {
        private record Entry(java.lang.ref.WeakReference<Slot> slot, int[] pos) { }

        private final Map<Integer, List<Entry>> byHash = new java.util.HashMap<>();
        private int puts;

        boolean isEmpty() { return byHash.isEmpty(); }

        int[] get(Slot s) {
            List<Entry> l = byHash.get(System.identityHashCode(s));
            if (l != null) for (Entry e : l) if (e.slot().get() == s) return e.pos();
            return null;
        }

        boolean containsKey(Slot s) { return get(s) != null; }

        void put(Slot s, int[] pos) {
            if (++puts % 256 == 0) purge();
            List<Entry> l = byHash.computeIfAbsent(System.identityHashCode(s), k -> new java.util.ArrayList<>(1));
            l.removeIf(e -> e.slot().get() == s || e.slot().get() == null);
            l.add(new Entry(new java.lang.ref.WeakReference<>(s), pos));
        }

        void remove(Slot s) {
            int h = System.identityHashCode(s);
            List<Entry> l = byHash.get(h);
            if (l == null) return;
            l.removeIf(e -> e.slot().get() == s || e.slot().get() == null);
            if (l.isEmpty()) byHash.remove(h);
        }

        /** 버려진 슬롯(지난 플레이어의 메뉴 등)의 항목을 지운다. */
        private void purge() {
            byHash.values().forEach(l -> l.removeIf(e -> e.slot().get() == null));
            byHash.values().removeIf(List::isEmpty);
        }
    }

    /** 이 메뉴에서 옮긴 슬롯을 원래 자리로 되돌린다. 다음 배치는 실제 {@code Slot.x/y} 와 비교하므로 다시 놓는다(screen-replace-plan 5.0). */
    private void restoreSlots() {
        if (HOME.isEmpty()) return;
        for (Slot s : menu.slots) {
            int[] home = HOME.get(s);
            if (home == null) continue;
            try {
                slotX.setInt(s, home[0]);
                slotY.setInt(s, home[1]);
                HOME.remove(s);                                // 되돌린 뒤에만 지운다: 쓰기가 실패하면 원래 자리를 잃지 않는다
            } catch (IllegalAccessException | RuntimeException e) {
                LOG.warn("[better-uiux] cannot restore container slot positions: {}", e.toString());
                return;
            }
        }
    }

    /** 슬롯/영역 좌표는 final 필드라 리플렉션으로 바꾼다(26.x 는 이름이 고정이다). */
    private static boolean reflect() {
        if (reflectFailed) return false;
        if (slotX != null) return true;
        try {
            slotX = field(Slot.class, "x");
            slotY = field(Slot.class, "y");
            imageW = field(AbstractContainerScreen.class, "imageWidth");
            imageH = field(AbstractContainerScreen.class, "imageHeight");
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectFailed = true;
            LOG.warn("[better-uiux] cannot move container slots (Slot.x/y): {}", e.toString());
            return false;
        }
    }

    /**
     * 문서의 자리에서 슬롯 번호 → 화면 좌표(아이템 왼쪽 위, 16x16). 슬롯을 하나라도 놓은 요소는 {@code placers} 에 모은다.
     * 칸 번호는 위젯과 같은 해석기({@link ContainerWidgets#cells}: 자르기, {@code {바인딩}}·{@code <for>} 별칭, {@code numbering}, screen-replace-plan 5.0·5.7·5.8·8.2)로 풀고,
     * 칸 자리는 문서가 그린 그대로 본다({@link UiDocument#visibleCellOrigin}: 조상의 이동을 따르고, 숨었거나 잘렸거나 가려진 칸은 빼서 화면 밖으로, 5.4).
     * 메뉴 밖 번호와 두 번 잡힌 번호(먼저 것이 갖는다)는 요소마다 한 번 경고한다(5.16).
     */
    private Map<Integer, int[]> slotPositions(List<UiElement> placers) {
        Map<Integer, int[]> out = new HashMap<>();
        Map<Integer, UiElement> owner = new HashMap<>();
        int size = menu.slots.size();
        float alpha = 1f;
        for (String tag : SLOT_TAGS) {
            for (UiElement e : doc.queryAll(tag)) {
                if (ContainerWidgets.dataBacked(e)) continue;              // items 로 채운 칸은 게임 메뉴와 상관없다(F10g-3)
                float shown = doc.shownOpacity(e);
                if (shown <= 0f) continue;                                  // 완전히 투명하면 칸을 쓰지 않는다. 반투명이면 아이템도 그만큼 흐리게(F10c)
                alpha = Math.min(alpha, shown);
                var resolved = ContainerWidgets.cells(e, menu);
                var cells = resolved.cells();
                boolean slot = "item-slot".equals(tag), any = false;
                for (int k = 0; k < cells.count(); k++) {
                    var target = resolved.target(k);
                    if (!target.vanilla() || target.menu() != menu) {
                        // 플레이어 인벤토리 번호(numbering="inventory")의 칸이 이 메뉴에 없으면 위젯이 player.inventoryMenu 의 그 칸을 표시만 한다(8.2 빠진 경우 1).
                        // 0-40 밖이거나 번호 없는 칸은 위젯이 알린다.
                        // 메뉴 번호의 메뉴 밖 번호: 칸은 틀만 남는다(screen-replace-plan 5.16). 번호가 없는 item-slot(slot 없음, 아직 풀리지 않은 바인딩)은 위젯이 알린다.
                        // 격자는 메뉴 끝을 넘는 번호만 알린다: 음수 from 은 칸을 미는 문서화된 쓰임이다(from="-2" 면 슬롯 0 이 셋째 칸, 5.7)
                        if (!resolved.inventory() && cells.has(k) && (slot || cells.number(k) >= size)) {
                            warnOnce(warnedOutside, e, "better_uiux.doc.slot_not_in_menu", tag, cells.number(k), size);
                        }
                        continue;
                    }
                    int i = target.index();
                    // 칸 틀(18x18)의 왼쪽 위. item-slot 은 위젯이 틀을 그리는 자리와 같은 도우미로 상자 가운데에 둔다(17px 상자도 맞는다, screen-replace-plan 5.15)
                    int fx = slot ? ContainerWidgets.slotFrameStart(e.x(), e.width()) : e.x() + cells.cellX(k);
                    int fy = slot ? ContainerWidgets.slotFrameStart(e.y(), e.height()) : e.y() + cells.cellY(k);
                    int[] at = doc.visibleCellOrigin(e, fx, fy);
                    if (at == null) continue;
                    // 두 번 잡힌 번호: 먼저 것(item-slot 이 격자보다 먼저, 같은 태그는 문서 순서)이 갖는다. 전에는 나중 것이 조용히 가져갔다.
                    // 보이는 칸끼리만 본다: 탭마다 같은 슬롯을 두는 문서는 겹치지 않는다
                    UiElement first = owner.putIfAbsent(i, e);
                    if (first != null) {
                        warnOnce(warnedDuplicate, e, "better_uiux.doc.slot_duplicate", tag, i, first.tag());
                        continue;
                    }
                    out.put(i, new int[] {at[0] + 1, at[1] + 1});
                    any = true;
                }
                if (any) placers.add(e);
            }
        }
        slotAlpha = alpha;
        return out;
    }

    private static final String[] SLOT_TAGS = {"item-slot", "item-grid"};

    /**
     * 효과가 없는 슬롯 태그의 진단(screen-replace-plan 5.16, code-issues 8.5-46): 1대1 문서의 슬롯 태그, 메뉴 밖 번호, 두 번 잡힌 번호,
     * {@code container-area} 가 없는 옮긴 배치(안내). 요소(노드)와 종류마다 한 번이다: 배치는 프레임마다 돌아 스크롤·전이 중에도 되풀이되므로
     * 위치 변화로는 다시 내지 않고, DOM 이 바뀌어 새 노드가 생기거나 다시 읽을 때만 다시 낸다. 렌더 스레드 전용.
     */
    private final java.util.Set<UiNode> warnedVanillaSlots = weakSet(), warnedOutside = weakSet(), warnedDuplicate = weakSet(), warnedNoArea = weakSet();

    private static java.util.Set<UiNode> weakSet() { return java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()); }

    private void warnOnce(java.util.Set<UiNode> warned, UiElement e, String key, Object... args) {
        if (warned.add(e.node())) doc.warn(I18n.tr(key, args));
    }

    /**
     * GUI 영역 {x, y, w, h}. {@code leftPos/topPos/imageWidth/imageHeight}(다른 모드가 읽는 사각형)와 바깥 클릭 판정이 함께 쓴다(screen-replace-plan 5.0).
     * 1대1 모드에서는 보이는 {@code container-area} 만 담는다(없으면 null: 원래 화면이 바깥을 정한다).
     */
    private int[] guiArea;

    /** 보이는 {@code container-area} 요소들의 합. 없으면 null. 슬롯 칸과 같은 보임 검사(숨긴 조상, 비활성 탭, 닫힌 대화상자, screen-replace-plan 5.9·5.4)를 쓴다. */
    private int[] visibleAreas() {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (UiElement a : doc.containerAreas()) {
            if (!doc.shown(a)) continue;
            minX = Math.min(minX, a.x());
            minY = Math.min(minY, a.y());
            maxX = Math.max(maxX, a.x() + a.width());
            maxY = Math.max(maxY, a.y() + a.height());
        }
        return minX == Integer.MAX_VALUE ? null : new int[] {minX, minY, maxX - minX, maxY - minY};
    }

    /**
     * 슬롯을 놓은 요소 전부의 가장 가까운 공통 조상(뿌리 제외)의 상자. 보통 패널이라 제목줄·여백을 눌러도 든 아이템을 떨어뜨리지 않는다
     * (screen-replace-plan 1-6 A). 공통 조상이 슬롯 요소 자신이면 그 부모를 쓴다. 없거나 뿌리면 null.
     */
    private int[] commonAncestorArea(List<UiElement> placers) {
        if (placers.isEmpty()) return null;
        List<UiElement> chain = new ArrayList<>();
        for (UiElement e = placers.get(0); e != null; e = e.parent()) chain.add(e);
        int best = 0;
        for (UiElement other : placers) {
            java.util.Set<dev.magyul.betteruiux.core.xml.UiNode> mine = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (UiElement e = other; e != null; e = e.parent()) mine.add(e.node());
            while (best < chain.size() && !mine.contains(chain.get(best).node())) best++;
        }
        if (best < chain.size()) {
            for (UiElement p : placers) {
                if (chain.get(best).node() == p.node()) {                      // 슬롯 요소 자신 → 부모
                    best++;
                    break;
                }
            }
        }
        if (best >= chain.size() - 1) return null;                              // 없거나 뿌리
        UiElement a = chain.get(best);
        return doc.shown(a) ? new int[] {a.x(), a.y(), a.width(), a.height()} : null;
    }

    /** 이 화면 좌표가 GUI 영역 안인가. */
    private boolean insideGuiArea(double x, double y) {
        int[] g = guiArea;
        return g != null && x >= g[0] && y >= g[1] && x < g[0] + g[2] && y < g[1] + g[3];
    }

    /**
     * 슬롯과 GUI 영역을 문서의 지금 상자 자리에 놓는다. 렌더 스레드에서, {@code init} 과 프레임마다({@code doc.paint} 뒤) 부른다.
     * 레이아웃 객체가 같아도 상자는 제자리에서 옮겨질 수 있어(스크롤, {@code {binding}} 글, 언어, 늦은 그림 크기, 팝오버) 늘 계산하고,
     * 실제 값과 다른 것만 쓴다(screen-replace-plan 5.0·5.3, code-issues 8.5-31).
     */
    void placeSlots(int mouseX, int mouseY) {
        var lock = doc.lock();
        lock.lock();                                                       // 스크립트 스레드가 DOM 을 바꾸는 중일 수 있다
        try {
            snapshotLocked();                                              // 이 프레임의 스냅숏(screen-replace-plan 5.0)
            authorTooltip = mouseX != Integer.MIN_VALUE && doc.authorTooltipAt(mouseX, mouseY);   // 이 프레임의 extractTooltip 이 읽는다(5.10)
            doPlaceSlots();
        } finally {
            lock.unlock();
        }
    }

    /** 1대1 모드: GUI 영역을 원래 화면과 같게(레시피 책을 열면 원래 화면의 leftPos 가 바뀐다). 슬롯은 옮기지 않는다. */
    private void followShadow() {
        if (!reflect()) return;
        AbstractContainerScreen<?> o = (AbstractContainerScreen<?>) shadow.original;
        try {
            int[] p = origin(o);
            leftPos = p[0];
            topPos = p[1];
            imageW.setInt(this, imageW.getInt(o));
            imageH.setInt(this, imageH.getInt(o));
        } catch (IllegalAccessException | RuntimeException e) {
            reflectFailed = true;
        }
    }

    private void doPlaceSlots() {
        if (oneToOne) {
            restoreSlots();                                                // 실행 중에 1대1 로 바뀌어도 바닐라 자리(screen-replace-plan 5.2)
            followShadow();
            guiArea = visibleAreas();                                      // 1대1 모드도 container-area 로 영역을 넓힐 수 있다(screen-replace-plan 4.1)
            float gui = guiOpacity();
            slotAlpha = gui;                                               // GUI 가 페이드 중이면 바닐라 자리의 아이템도 함께 흐리게(F10c)
            if (gui <= 0f) hideAllSlots();
            // 슬롯은 바닐라 자리에 있어 슬롯 태그의 자리는 쓰지 않는다: 메뉴에 묶인 칸은 틀만 그린다(screen-replace-plan 5.16, 8.2 의 4번)
            for (String tag : SLOT_TAGS) {
                for (UiElement e : doc.queryAll(tag)) warnOnce(warnedVanillaSlots, e, "better_uiux.doc.slot_vanilla_slots", tag);
            }
            return;
        }
        // 캐시(지난번 레이아웃)와 비교하지 않는다: restoreSlots·핫리로드·1대1 분기가 실제 Slot.x/y·leftPos 를 바꾼 뒤에도 다시 놓게(screen-replace-plan 5.0)
        if (doc.layout() == null) return;
        if (!reflect()) {
            if (!warnedReflect) {                                          // 로그만으로는 팩 작성자가 모른다: 문서 진단으로도(5.13)
                warnedReflect = true;
                doc.warn(I18n.tr("better_uiux.doc.slots_cannot_move"));
            }
            return;
        }
        List<UiElement> placers = new ArrayList<>();
        Map<Integer, int[]> pos = slotPositions(placers);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        // GUI 영역: 보이는 container-area 합 → 슬롯 요소들의 공통 조상 → 슬롯 사각형 + 8 (screen-replace-plan 5.0·5.9·1-6)
        int[] area = visibleAreas();
        if (area == null && !placers.isEmpty() && doc.root() != null && !warnedNoArea.contains(doc.root())
                && doc.containerAreas().isEmpty()) {
            // 기본값(1-6 A)을 알려 주는 안내라 작성 검사 경고로 낸다: 로그와 개발 배지에만 가고 위쪽 띠에는 나오지 않는다
            warnedNoArea.add(doc.root());
            doc.report(UiDiagnostic.lintWarning(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.doc.slot_no_container_area")));
        }
        if (area == null) area = commonAncestorArea(placers);
        if (area != null) {
            minX = area[0];
            minY = area[1];
            maxX = area[0] + area[2];
            maxY = area[1] + area[3];
        } else {
            for (int[] p : pos.values()) {
                minX = Math.min(minX, p[0] - 8);
                minY = Math.min(minY, p[1] - 8);
                maxX = Math.max(maxX, p[0] + 24);
                maxY = Math.max(maxY, p[1] + 24);
            }
        }
        if (minX == Integer.MAX_VALUE) {
            minX = 0;
            minY = 0;
            maxX = width;
            maxY = height;
        }
        guiArea = new int[] {minX, minY, maxX - minX, maxY - minY};
        try {                                                              // 실제 값과 다를 때만 쓴다(프레임마다 불린다)
            leftPos = minX;
            topPos = minY;
            if (imageWidth != maxX - minX) imageW.setInt(this, maxX - minX);
            if (imageHeight != maxY - minY) imageH.setInt(this, maxY - minY);
            List<Slot> slots = menu.slots;
            for (int i = 0; i < slots.size(); i++) {
                Slot s = slots.get(i);
                int[] p = pos.get(i);
                int nx = p == null ? OFFSCREEN : p[0] - leftPos, ny = p == null ? OFFSCREEN : p[1] - topPos;
                if (s.x == nx && s.y == ny) continue;
                if (!HOME.containsKey(s)) HOME.put(s, new int[] {s.x, s.y});   // 처음 옮기기 전 자리(닫을 때 되돌린다)
                slotX.setInt(s, nx);
                slotY.setInt(s, ny);
            }
        } catch (IllegalAccessException | RuntimeException e) {
            reflectFailed = true;
            LOG.warn("[better-uiux] cannot move container slots: {}", e.toString());
            restoreSlots();                                                // 반쯤 옮긴 메뉴를 남기지 않는다
        }
    }

    /** 1대1 모드의 GUI 불투명도: 보이는 container-area 중 가장 낮은 값, 없으면 루트(close-anim-plan 2단계). */
    private float guiOpacity() {
        float min = Float.MAX_VALUE;
        List<UiElement> areas = doc.containerAreas();
        for (UiElement a : areas) {
            float o = doc.shownOpacity(a);                                 // 0 은 숨은 영역(비활성 탭)이거나 완전히 투명한 영역
            if (o > 0f) min = Math.min(min, o);
        }
        if (!areas.isEmpty()) return min == Float.MAX_VALUE ? 0f : min;
        UiElement root = doc.query("screen");
        return root == null ? 1f : doc.shownOpacity(root);
    }

    /** 모든 슬롯을 화면 밖으로(처음 자리는 HOME 에 둔다: 다음 프레임의 restoreSlots·닫을 때 되돌린다). */
    private void hideAllSlots() {
        if (!reflect()) return;
        try {
            for (Slot s : menu.slots) {
                if (s.x == OFFSCREEN && s.y == OFFSCREEN) continue;
                if (!HOME.containsKey(s)) HOME.put(s, new int[] {s.x, s.y});
                slotX.setInt(s, OFFSCREEN);
                slotY.setInt(s, OFFSCREEN);
            }
        } catch (IllegalAccessException | RuntimeException e) {
            reflectFailed = true;
            restoreSlots();
        }
    }

    /** 이 화면 좌표에 (보이는) 슬롯이 있는가. 덮개가 막는 점은 슬롯 위가 아니다(screen-replace-plan 5.5). */
    private boolean slotAt(double x, double y) {
        if (pointerBlocked(x, y)) return false;
        for (Slot s : menu.slots) {
            int sx = leftPos + s.x, sy = topPos + s.y;
            if (s.isActive() && x >= sx - 1 && y >= sy - 1 && x < sx + 17 && y < sy + 17) return true;
        }
        return false;
    }

    // ---- 화면 ----

    @Override
    protected void init() {
        attachScripts();
        super.init();
        if (editor != null) {                                              // 편집 중 창 크기가 바뀌었다: 편집기만 맞춘다(슬롯은 나갈 때 다시 놓는다)
            editor.setView(this.width, this.height);
            return;
        }
        doc.layout(this.width, this.height);
        placeSlots(Integer.MIN_VALUE, Integer.MIN_VALUE);
        if (shadow != null) shadow.hostInitialized();                       // 이 원점에서 모드의 init 후 훅이 위젯을 놓는다(쌍둥이 짝짓기, 5.11)
        // 핫리로드 감시. 자식 화면에서 돌아오면 바닐라가 init 을 다시 부르므로(repositionElements → rebuildWidgets) 여기서 다시 시작한다(code-issues 8.5-5 의 함정)
        startWatcher();
        ScriptBridge.awaitInit(scriptHost);                                // 스크립트가 onInit 에서 만드는 요소까지 첫 프레임에(UiScreen 과 같다)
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

    /**
     * 문서를 다시 읽어 같은 호스트(같은 메뉴·{@code Slot}·containerId, 서버는 모른다)에서 바꾼다(screen-replace-plan 6.2, code-issues 8.5-7).
     * 전에는 컨테이너 화면이 핫리로드되지 않고, 오류도 고친 뒤에 저절로 닫히지 않았다.
     * 레이아웃까지 성공한 뒤에만 스크립트·그림자 화면을 새 문서에 잇는다: 실패하면 옛 문서와 그 스크립트가 그대로 남고 오류 화면이 열린다(code-issues 8.5-9).
     */
    private void reload() {
        errorView.reset();                                                  // 다시 읽을 때마다 닫았던 오류도 다시 보인다(UiScreen 과 같다)
        UiDocument next = null;
        try {
            next = UiDocumentLoader.load(loc, metrics);
            if (!next.queryAll("script").isEmpty() && !ScriptBridge.runtimeAvailable()) {
                // 처음 대체할 때(ScreenReplacer)처럼 스크립트로 동작하는 문서를 죽은 채로 띄우지 않는다: 옛 문서를 둔다
                error = UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.script.host.no_runtime", "script-graal"));
            } else if (UiScreen.untrustedScripts(shadow != null, options, next)) {
                // 스크립트를 믿지 않는 팩(규칙 C)도 처음 대체할 때처럼 옛 문서를 둔다(code-issues 8.14-14)
                error = UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.script.host.untrusted_pack", "config.toml"));
            } else {
                bindMenu(next, menu, title);                                       // 첫 배치·모드 훅부터 이 메뉴의 번호와 {menu.*} 로(처음 대체할 때와 같다)
                UiApi.fireOpened(id, next);                                 // 모드의 초기화 훅을 새 문서에도(처음 대체할 때와 같다)
                next.layout(this.width, this.height);
                swap(next);
                error = null;
                LOG.info("[better-uiux] reloaded '{}'", id);
                startWatcher();                                             // include 한 다른 팩이 바뀌었으면 그 폴더도 본다
                ScriptBridge.awaitInit(scriptHost);
            }
        } catch (NoSuchFileException e) {
            error = UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.ui.file_missing", loc.path()));
        } catch (UiParseException e) {
            error = devErrors ? e.diagnostic() : UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.ui.xml_error", e.line(), e.getMessage()));
        } catch (IOException e) {
            error = UiDiagnostic.error(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.ui.read_failed", e.getMessage()));
        } catch (RuntimeException e) {                                      // 틱에서 불리므로 던지면 게임이 튕긴다: 오류 화면으로 돌린다
            if (next != null && next != doc) dev.magyul.betteruiux.mc26.render.MediaPlayers.release(next);
            error = UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.ui.reload_crashed", e)).withStack(UiDiagnostic.javaStack(e, 16));
        }
        if (error != null) LOG.warn("[better-uiux] reload failed (keeping '{}'): {}", id, error.describe());
    }

    /** 레이아웃을 마친 새 문서로 바꾼다. 메뉴와 슬롯은 그대로고, 슬롯은 새 문서의 자리로 다시 놓는다(1대1 이면 바닐라 자리로 되돌린다). */
    private void swap(UiDocument next) {
        UiDocument old = doc;
        old.blur();                                                         // 옛 문서의 입력 칸이 켠 SDL 글 입력을 끈다
        preedit = null;
        dev.magyul.betteruiux.mc26.render.MediaPlayers.release(old);        // 옛 문서의 <video>/<audio> 소리를 바로 멈춘다
        if (old != next) UiApi.fireClosed(id, old);                         // 모드의 닫힘 훅: 옛 문서는 더 쓰이지 않는다
        if (shadow != null) {                                               // <mod-widgets> 와 ScreenModule 이 새 문서를 찾는다
            shadow.unbind(old);
            shadow.bind(next);
        }
        doc = next;
        bind();                                                             // 옛 스크립트를 닫고 새 문서에 스크립트·처리기를 잇는다
        docPressed = false;
        docSidePress = false;
        placeSlots(Integer.MIN_VALUE, Integer.MIN_VALUE);                   // 실제 Slot.x/y 와 비교하므로 되돌릴 배치 상태가 없다(screen-replace-plan 5.0)
    }

    @Override
    protected void repositionElements() {
        // 원래 화면의 init 이 다른 화면으로 넘기면(게임 모드가 바뀐 인벤토리 → 크리에이티브, init 에서 넘기는 모드 화면) 지워진 이 화면을
        // 다시 놓지 않는다: 되돌린 슬롯을 다시 옮기고 닫힌 스크립트에 보낸다(screen-replace-plan 3.6). "!= this" 로 보지 않는다:
        // NeoForge 화면 층은 아래 층 화면도 resize 하므로 그러면 층 아래의 호스트가 배치를 건너뛴다
        net.minecraft.client.gui.screens.Screen before = this.minecraft.gui.screen();
        if (shadow != null) shadow.init(this.width, this.height);
        if (this.minecraft.gui.screen() != before) return;
        super.repositionElements();
        ScreenModule.resized(doc, this.width, this.height);
    }

    @Override
    public void added() {
        super.added();
        attachScripts();
        docPressed = false;                                                // 누른 채 떠났다 돌아오면 첫 뗌을 문서가 삼키지 않게(screen-replace-plan 4.7)
        docSidePress = false;
        ContainerGuard.disarm();                                           // 컨테이너가 다시 보인다(screen-replace-plan 3.2)
        if (!wasRemoved) return;
        wasRemoved = false;
        if (shadow != null) {
            shadow.bind(doc);
            shadow.added();
        }
        // UiScreen 과 같다: 닫힌 스크립트를 같은 문서에 다시 붙이면 onInit 이 또 돌아 스크립트가 만든 요소가 겹친다. 새로 읽어 처음부터
        if (!doc.queryAll("script").isEmpty()) {
            UiDocument before = doc;
            reload();
            if (doc == before) bind();                                     // 다시 읽지 못했으면(오류·런타임 없음) 옛 문서라도 다시 잇는다
        } else {
            bind();
        }
    }

    @Override
    public void removed() {
        if (editor != null) {                                              // 다른 화면으로 갔다: 편집기를 닫는다(자동 저장이 작업을 지킨다)
            editor.close();
            editor = null;
        }
        UiApi.fireClosed(id, doc);                                         // 모드의 닫힘 훅(5.5-close-hook)
        doc.cancelClosing();                                               // 다른 화면으로 갔다(서버가 다른 상자를 열었다 등): 닫히는 모양을 지운다
        doc.cancelPress();                                                 // 누른 채 떠났다: 뗌이 오지 않으므로 문서의 누름 상태를 지운다(pointercancel, code-issues 8.11-1)
        closeScheduled = false;
        // menu.removed 는 그림자의 원래 화면이 removed 에서 부른다(바닐라처럼 원래 화면을 거쳐 한 번, screen-replace-plan 3.3)
        if (shadow == null || !shadow.container) super.removed();
        restoreSlots();                                                    // 공유 inventoryMenu 의 슬롯을 바닐라 자리로(screen-replace-plan 5.2). 돌아오면 init 이 다시 놓는다
        // 닫히지 않고 지워졌다(자식 화면, 우리 API 가 연 바닐라 화면): 그 화면이 게임으로 닫히면 서버에서도 닫는다(screen-replace-plan 3.2).
        // Esc·E·서버의 닫기는 메뉴를 먼저 되돌리므로 여기 오지 않고, 플레이어 인벤토리 메뉴는 무장하지 않는다(닫기 패킷이 두 번 간다)
        var p = this.minecraft == null ? null : this.minecraft.player;
        if (p != null && menu != p.inventoryMenu && p.containerMenu == menu) ContainerGuard.arm(menu);
        wasRemoved = true;
        docPressed = false;
        docSidePress = false;
        // 바닐라 Gui.setScreen 이 떠나는 화면의 포커스를 푸는 것처럼(clearFocus): 돌아왔을 때(자식 화면, JEI, 옵션) 캐럿이 남은 채 키를 삼키지 않게.
        // 화면을 바꾸면 게임이 SDL 글 입력을 끄므로 문서 쪽도 맞춘다(screen-replace-plan 4.3 (c))
        doc.blur();
        if (shadow != null) {
            shadow.removed();
            shadow.unbind(doc);
        }
        dev.magyul.betteruiux.mc26.render.MediaPlayers.release(doc);                                  // <video>/<audio> 소리를 바로 멈춘다
        if (scriptHost != null) {
            scriptHost.close();
            scriptHost = null;
        }
        if (watcher != null) {                                             // 돌아오면 init 이 다시 시작한다
            watcher.close();
            watcher = null;
        }
    }

    /**
     * Esc·E·문서의 close 동작: 바닐라처럼 닫기 패킷을 보낸다. 무장한 감시는 풀어 두 번 닫지 않는다(screen-replace-plan 3.2).
     * 원래 화면이 {@code onClose} 를 재정의했으면(모드 화면) 그것을 부른다(screen-replace-plan 3.3). 바닐라 화면은 호스트 자신의
     * {@code AbstractContainerScreen.onClose} 를 쓴다: 호스트의 번들 호버를 되돌린다(그림자 화면의 {@code hoveredSlot} 은 늘 null).
     */
    /** 닫힘 애니메이션이 끝나 실제 닫기를 다음 프레임에 걸어 두었다. */
    private boolean closeScheduled;

    /**
     * 게임으로 닫히려 할 때({@link ScreenClosing#deferToGame}, close-anim-plan 2단계): 서버에 닫기가 이미 갔을 때만 미룬다. Esc·E·문서 close·
     * {@code screen.close()} 는 {@code closeContainer()} 로, 서버의 닫기는 {@code clientSideCloseContainer()} 로 클라이언트 메뉴를 먼저 되돌린다.
     * 플레이어 인벤토리 화면은 메뉴가 그대로지만 닫기 패킷은 이미 갔다. 그 밖의 직접 {@code setScreen(null)} 은 바로 닫는다.
     */
    boolean beginClosing() {
        var p = this.minecraft == null ? null : this.minecraft.player;
        if (p == null) return false;
        boolean serverClosed = p.containerMenu != menu || menu == p.inventoryMenu;
        return serverClosed && doc.beginClosing();
    }

    /** 닫힘 애니메이션이 끝났으면 실제 닫기를 다음 프레임에 건다. 걸었으면(또는 이미 걸었으면) true. */
    private boolean finishClosingIfDone() {
        if (!doc.isClosing() || !doc.closingDone()) return false;
        if (!closeScheduled) {
            closeScheduled = true;
            ScreenClosing.finishLater(this);
        }
        return true;
    }

    @Override
    public void onClose() {
        ContainerGuard.disarm();
        if (closesThroughOriginal()) {
            stopHovering();                                                // super.onClose 를 거치지 않으므로 번들 호버 되돌리기를 직접(code-issues 8.11-6)
            shadow.original.onClose();
        } else super.onClose();
    }

    private static final java.lang.reflect.Method STOP_HOVERING = findStopHovering();

    private static java.lang.reflect.Method findStopHovering() {
        try {
            var m = AbstractContainerScreen.class.getDeclaredMethod("onStopHovering", Slot.class);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("[better-uiux] AbstractContainerScreen.onStopHovering not found: {}", e.toString());
            return null;
        }
    }

    /** 바닐라 {@code AbstractContainerScreen.onClose} 의 호버 되돌리기(번들의 고른 칸 등): 호스트가 받은 마우스의 칸에. */
    private void stopHovering() {
        if (hoveredSlot == null || STOP_HOVERING == null) return;
        try {
            STOP_HOVERING.invoke(this, hoveredSlot);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("[better-uiux] onStopHovering failed: {}", e.toString());
        }
    }

    /**
     * {@link #onClose} 가 원래 화면이 재정의한 {@code onClose}(모드 화면)로 가는가. 그러면 게임이 아니라 부모 화면이나 확인 화면으로 갈 수 있어,
     * {@link ScreenClose#toGame} 은 대체되지 않은 같은 화면처럼 {@code closeContainer()} 로 닫는다.
     */
    boolean closesThroughOriginal() {
        net.minecraft.client.gui.screens.Screen o = shadow == null ? null : shadow.original;
        return o instanceof AbstractContainerScreen<?> && OWN_CLOSE.get(o.getClass());
    }

    /** {@code AbstractContainerScreen} 아래(그것은 빼고)에서 {@code onClose} 를 선언한 클래스인가. */
    private static final ClassValue<Boolean> OWN_CLOSE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != AbstractContainerScreen.class; c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("onClose");
                    return true;
                } catch (NoSuchMethodException e) {
                    // 조상에서 찾는다
                } catch (LinkageError e) {
                    // 클래스의 메서드를 읽지 못했다(없는 선택 의존성 등): 재정의했다고 본다. 원래 화면의 onClose 로 가는 것이
                    // 대체되지 않은 화면과 같고, 재정의하지 않았어도 바닐라 닫기가 돈다(code-issues 8.11-6)
                    return true;
                }
            }
            return false;
        }
    };

    /** 원래 화면의 컨테이너 틱(레시피 책은 원래 화면의 {@code containerTick} 이 틱한다. 여기서 또 틱하면 두 번 돈다). */
    @Override
    protected void containerTick() {
        super.containerTick();
        if (shadow != null) shadow.tick();
        if (finishClosingIfDone() || doc.isClosing()) return;          // 닫히는 동안은 다시 읽지 않는다. 그리기가 멈춰도 상한 뒤에는 닫는다
        if (watcher != null && watcher.pollChanged(RELOAD_QUIET_MS)) {      // 핫리로드(screen-replace-plan 6.2)
            if (editor == null) reload();
            else editor.externalChanged();                                 // 편집 중: 저장하지 않은 변경이 없으면 받아들이고, 있으면 알리기만 한다
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (editor != null) {                                              // 편집 중: 세계를 어둡게만(문서는 편집기가 화면 이동에 맞춰 그린다)
            super.extractBackground(graphics, mouseX, mouseY, a);
            return;
        }
        frameDelta = a;
        if (finishClosingIfDone()) return;                                 // 닫힘 애니메이션이 끝났다: 끝 모양이 풀린 한 프레임을 그리지 않는다
        // 프레임의 처음(Screen.extractRenderStateWithTooltipAndSubtitles 가 extractRenderState 보다 먼저 부른다): 오류 화면의 항목을 먼저 정해
        // 이 프레임의 막기(-1 마우스, 호버 없음, screen-replace-plan 6.3)가 문서·슬롯을 그리기 전에 맞게 한다
        if (devErrors) errorView.update(ErrorView.items(doc.diagnostics(), error));
        mouseX = underPanel(mouseX);                                       // 오류 화면 아래의 문서·연결 위젯은 호버를 받지 않는다(UiScreen 과 같다)
        mouseY = underPanel(mouseY);
        // 원래 인벤토리 배경의 모델이 볼 마우스: use="vanilla" 도, vanilla-paint="extractBackground"(위·아래층)도 그 배경을 그린다(code-issues 8.14-8)
        if (shadow != null) followMouse(mouseX, mouseY);
        // 순서(screen-replace-plan 5.0): 호스트의 어둡게(use=vanilla 가 아닐 때만) → 좁은 창의 덧 어둡게 → 문서 배경(use=vanilla 면 원래 화면의 배경) → 연결 → 아래층 → 문서
        boolean useVanilla = useVanillaBackground();
        if (!useVanilla) super.extractBackground(graphics, mouseX, mouseY, a);   // 게임 위의 흐림/어둡게. use=vanilla 면 원래 화면의 배경이 한다(두 번 어둡게 하지 않는다)
        var rb = book;
        // 좁은 창에서 레시피 책이 열리면 바닐라는 세계를 한 번 더 어둡게 하고 책만 그린다. 그 어둡게를 문서 앞에 그린다
        // (전에는 extractRenderState 가 이 메서드를 다시 불러 문서를 두 번 그렸고, blur 문서는 한 프레임 두 번 blur 로 튕겼다. screen-replace-plan 5.1)
        if (rb != null && rb.isVisible() && bookNarrow) extractTransparentBackground(graphics);
        McGfx gfx = new McGfx(graphics, this.font);
        if (useVanilla) {
            // use="vanilla": 그 자리에 원래 화면의 배경(어둡게, GUI 텍스처, 양조기 거품·진행, 대장장이 미리보기 …)과 미룬 자막을 꼭 한 번(UiScreen 과 같다).
            // 전에는 인자 하나짜리 paintBackground 라 바닐라 층이 빠져 GUI 자리에 아무것도 없었다(screen-replace-plan 5.6, code-issues 8.5-34)
            int mx = mouseX, my = mouseY;
            doc.paintBackground(gfx, () -> {
                try {
                    shadow.original.extractBackground(graphics, mx, my, a);
                } catch (IllegalStateException e) {                          // 앞의 blur 와 원래 화면의 블러가 겹쳤다("한 프레임에 한 번만")
                    if (!blurClashLogged) {
                        blurClashLogged = true;
                        LOG.warn("[better-uiux] use=\"blur, vanilla\": {} blurs by itself; drop blur", shadow.screenId);
                    }
                }
            });
        } else {
            doc.paintBackground(gfx);
        }
        if (shadow != null) {
            shadow.beginFrame();
            shadow.binding.apply(doc, mouseX, mouseY, a);
            shadow.binding.paintBelow(graphics, mouseX, mouseY, a);        // vanilla-paint-layer="below": 문서 아래에(UiScreen 과 같다. 전에는 빠졌다, 5.6)
        }
        doc.paint(gfx, mouseX, mouseY);                                    // 슬롯·아이템은 이 위에 바닐라가 그린다(덮개는 extractCarriedItem 에서)
        if (shadow != null) shadow.binding.paint(graphics, mouseX, mouseY, a);
        placeSlots(mouseX, mouseY);                                        // 이 프레임의 스냅숏과 슬롯 배치: 바로 뒤의 getHoveredSlot 이 읽는다
    }

    /** 이 프레임의 부분 틱(extractCarriedItem 은 받지 않는다). */
    private float frameDelta;

    private boolean blurClashLogged;
    private final java.util.Set<UiNode> warnedUseVanilla = weakSet();

    /**
     * {@code <screen use="..., vanilla">} 를 원래 화면의 배경으로 그리는가: 1대1 모드에서만(스냅숏의 {@link #oneToOne}).
     * 자유 배치에서는 원래 화면이 자기 {@code leftPos} 에 GUI 텍스처를 그려 문서와 맞지 않으므로 그 층을 빼고 문서마다 한 번 경고한다(screen-replace-plan 5.6).
     */
    private boolean useVanillaBackground() {
        if (shadow == null || !doc.background().vanilla()) return false;
        if (oneToOne) return true;
        UiNode root = doc.root();
        if (root != null && warnedUseVanilla.add(root)) doc.warn(I18n.tr("better_uiux.doc.use_vanilla_needs_vanilla_slots"));
        return false;
    }

    /** 오류 화면이 막는 동안 패널 아래에 넘길 마우스 좌표: 막으면 -1(UiScreen 과 같다, screen-replace-plan 6.3). */
    private int underPanel(int v) { return blocked() || doc.isClosing() ? -1 : v; }

    /**
     * 호스트 위젯과 슬롯(슬롯 호버·강조). 오류 화면이 막는 동안은 {@link #extractBackground}(문서)처럼 -1,-1 을 넘긴다: 전에는 실제 마우스가 가서
     * 패널 아래의 문서 {@code :hover}·위젯 호버·슬롯 강조가 바뀌었다(screen-replace-plan 6.3). 든 아이템({@link #extractCarriedItem})은 바닐라처럼 실제 마우스를 따른다.
     */
    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // <mod-widgets> 에 놓인 호스트 쌍둥이는 문서가 그 자리에서 그린다(5.11): 호스트의 자식 그리기에서만 잠시 숨긴다(AbstractWidget.extractRenderState 는 final 이고 visible 을 본다)
        List<net.minecraft.client.gui.components.AbstractWidget> hidden = null;
        if (shadow != null) {
            for (var c : children()) {
                if (c instanceof net.minecraft.client.gui.components.AbstractWidget w && w.visible && shadow.hostTwinPlaced(w)) {
                    if (hidden == null) hidden = new ArrayList<>();
                    hidden.add(w);
                    w.visible = false;
                }
            }
        }
        try {
            super.extractContents(graphics, underPanel(mouseX), underPanel(mouseY), a);
        } finally {
            if (hidden != null) for (var w : hidden) w.visible = true;
        }
    }

    /** 호스트 자식 중 마우스 아래의 것. {@code <mod-widgets>} 에 놓인 쌍둥이는 뺀다: 그 누름은 문서가 그 요소로 받는다(잘라내기·덮개 순서를 따른다, 5.11). */
    @Override
    public java.util.Optional<net.minecraft.client.gui.components.events.GuiEventListener> getChildAt(double x, double y) {
        if (shadow == null) return super.getChildAt(x, y);
        for (var c : children()) {
            if (c instanceof net.minecraft.client.gui.components.AbstractWidget w && shadow.hostTwinPlaced(w)) continue;
            if (c.isMouseOver(x, y)) return java.util.Optional.of(c);
        }
        return java.util.Optional.empty();
    }

    /**
     * 든 아이템 바로 앞: 원래 화면 쪽 외래 위젯(정책 overlay)과 문서의 덮개(모달 대화상자, 열린 popover, 팝업·작성자 툴팁, 토스트)를 슬롯·아이템 위에 그린다
     * (screen-replace-plan 5.5·5.11, code-issues 8.5-33·8.5-37). 전에는 문서 전체가 extractBackground 에서 그려져 드롭다운·툴팁이 아이템 아래에
     * 깔렸고(모달 밖의 아이템도 어둡게 되지 않았다), 외래 위젯은 든 아이템을 덮었다. 바닐라 {@code extractRenderState} 와 레시피 책 분기가 모두 {@code extractContents} 바로 뒤에 부르므로
     * 순서는 문서, 슬롯·아이템, 호스트 위젯, 외래 위젯, 덮개, 든 아이템, 바닐라 툴팁(화면을 다 그린 뒤)이 된다.
     */
    @Override
    public void extractCarriedItem(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (shadow != null) shadow.paintOverlay(graphics, underPanel(mouseX), underPanel(mouseY), frameDelta);
        graphics.nextStratum();
        doc.paintOverlays(new McGfx(graphics, this.font));
        if (shadow != null) shadow.endFrame();                             // 덮개 층까지 놓은 뒤에 놓이지 않은 쌍둥이를 되돌린다
        super.extractCarriedItem(graphics, mouseX, mouseY);
    }

    /** 바닐라 아이템 툴팁을 맡긴 프레임 수(테스트용, screen-replace-plan 5.10): 슬롯에 아이템이 있고 작성자 툴팁·덮개가 없을 때만 는다. */
    private int vanillaTooltips;

    public int vanillaTooltipCalls() { return vanillaTooltips; }

    /**
     * 바닐라 아이템 툴팁. 마우스 아래 요소나 조상에 {@code tooltip} 이 있으면(빈 값은 바닐라를 끄기만 한다) 작성자 툴팁이 이기고,
     * 덮개(팝업, 모달, popover) 아래도 띄우지 않는다(screen-replace-plan 5.10, code-issues 8.5-36). 전에는 둘이 함께 떴다.
     * 레시피 책 분기의 {@code this.extractTooltip} 도 여기로 온다.
     */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (authorTooltip || pointerBlocked(mouseX, mouseY)) return;
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) vanillaTooltips++;
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    /** 제목/"인벤토리" 글자는 문서가 그린다. */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) { }

    // ---- 1대1 모드: 원래 화면의 레시피 책·상태 효과 ----

    // 원래 화면의 비공개 필드. 한 번만 찾는다(전에는 부를 때마다 문자열 키를 만들어 맵에서 찾았다, screen-replace-plan 5.12). 못 찾으면 null
    private static final Field BOOK = declared(net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class, "recipeBookComponent"),
            BOOK_MC = declared(net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.class, "minecraft"),
            NARROW = declared(net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class, "widthTooNarrow"),
            EFFECTS = declared(net.minecraft.client.gui.screens.inventory.InventoryScreen.class, "effects"),
            INV_MOUSE_X = declared(net.minecraft.client.gui.screens.inventory.InventoryScreen.class, "xMouse"),
            INV_MOUSE_Y = declared(net.minecraft.client.gui.screens.inventory.InventoryScreen.class, "yMouse");

    /**
     * {@code use="vanilla"} 나 {@code vanilla-paint="extractBackground"} 로 원래 인벤토리의 배경을 그리기 전에 그 화면이 기억하는 마우스를 맞춘다: 원래 {@code InventoryScreen} 은 자기
     * {@code extractRenderState} 에서 {@code xMouse/yMouse} 를 적고 {@code extractBackground} 의 플레이어 모델이 그것을 본다. 그림자 화면은
     * {@code extractRenderState} 가 돌지 않아 값이 0 으로 남아 모델이 왼쪽 위만 봤다(code-issues 8.14-8). 바닐라처럼 이 프레임의 마우스를 적는다.
     * 오류 패널 아래(-1)에서는 모델 상자({@code leftPos + 26, topPos + 8}-{@code leftPos + 75, topPos + 78}) 가운데를 적어 정면을 보게 한다
     * ({@code <player-model>} 의 -1 과 같다, screen-replace-plan 8.3): 전에는 적지 않아, 패널이 뜬 채 열린 화면의 모델이 0,0(왼쪽 위)을 봤다.
     */
    private void followMouse(int mouseX, int mouseY) {
        if (INV_MOUSE_X == null || INV_MOUSE_Y == null || !(shadow.original instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv)) return;
        float lx = mouseX, ly = mouseY;
        if (mouseX < 0 || mouseY < 0) {
            int[] o = origin(inv);
            lx = o[0] + (26 + 75) / 2f;
            ly = o[1] + (8 + 78) / 2f;
        }
        try {
            INV_MOUSE_X.setFloat(inv, lx);
            INV_MOUSE_Y.setFloat(inv, ly);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // 적지 못하면 바닐라 그림자 화면 그대로(왼쪽 위를 본다)
        }
    }

    private static Field declared(Class<?> owner, String name) {
        try {
            return field(owner, name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Object get(Field f, Object o) {
        if (f == null || o == null) return null;
        try {
            return f.get(o);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** 원래 화면의 레시피 책(원래 화면이 레시피 책 화면일 때만). 스냅숏이 부른다: 나머지는 {@link #book} 을 읽는다. */
    private net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> resolveBook() {
        if (!(shadow.original instanceof net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen<?> r)) return null;
        // init 에서 일찍 빠진 화면(크리에이티브 분기, 모드 화면)의 책은 초기화되지 않아(minecraft 가 null) 만지면 NPE 가 난다(screen-replace-plan 2.1 의 2).
        return get(BOOK, r) instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> c && get(BOOK_MC, c) != null ? c : null;
    }

    private boolean biggerResultSlot() {
        for (Class<?> c = shadow.original.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Method m = c.getDeclaredMethod("isBiggerResultSlot");
                m.setAccessible(true);
                return (Boolean) m.invoke(shadow.original);
            } catch (NoSuchMethodException e) {
                // 조상에서 찾는다
            } catch (ReflectiveOperationException | RuntimeException e) {
                return true;
            }
        }
        return true;
    }

    /**
     * GUI 영역({@code leftPos/topPos/imageWidth/imageHeight}) 밖에 이 화면이 그리는 것의 사각형(F10e-3, screen-replace-plan 5.14): 열린 레시피 책,
     * 1대1 인벤토리의 상태 효과 열, GUI 영역 밖으로 나간 문서 요소(맨 위 요소의 상자). 레시피 뷰어(JEI/REI/EMI)의 배제 영역으로 쓰라고 공개한다.
     * 뷰어가 원래 화면 클래스에 등록한 처리기는 이 화면에 붙지 않으므로 모드나 연결 모드가 이 목록을 넘긴다. 렌더 스레드에서.
     */
    public java.util.List<net.minecraft.client.renderer.Rect2i> extraAreas() {
        java.util.List<net.minecraft.client.renderer.Rect2i> out = new java.util.ArrayList<>();
        var rb = book;
        if (rb != null && rb.isVisible()) {
            try {
                java.lang.reflect.Method mx = findMethod(rb.getClass(), "getXOrigin");
                java.lang.reflect.Method my = findMethod(rb.getClass(), "getYOrigin");
                if (mx != null && my != null) {
                    out.add(new net.minecraft.client.renderer.Rect2i((int) mx.invoke(rb), (int) my.invoke(rb),
                            net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.IMAGE_WIDTH, net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.IMAGE_HEIGHT));
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                // 레시피 책 자리를 모르면 넣지 않는다
            }
        }
        var p = this.minecraft == null ? null : this.minecraft.player;
        if (showsActiveEffects() && p != null && !p.getActiveEffects().isEmpty()) {
            int x = leftPos + imageWidth + 2;
            if (x < this.width) out.add(new net.minecraft.client.renderer.Rect2i(x, topPos, this.width - x, imageHeight));
        }
        var root = doc.layout();
        if (root != null) {
            for (var c : root.children) {
                if (!c.visible() || c.w <= 0 || c.h <= 0) continue;
                boolean inside = c.x >= leftPos && c.y >= topPos && c.x + c.w <= leftPos + imageWidth && c.y + c.h <= topPos + imageHeight;
                if (!inside) out.add(new net.minecraft.client.renderer.Rect2i(c.x, c.y, c.w, c.h));
            }
        }
        return out;
    }

    private static java.lang.reflect.Method findMethod(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                java.lang.reflect.Method m = k.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                // 위로
            }
        }
        return null;
    }

    /** 인벤토리의 상태 효과 목록(원래 화면의 것)을 그린다. */
    private void paintEffects(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!oneToOne || !(shadow.original instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv)) return;
        Object effects = get(EFFECTS, inv);
        if (effects == null) return;
        try {
            java.lang.reflect.Method m = effects.getClass().getDeclaredMethod("extractRenderState", GuiGraphicsExtractor.class, int.class, int.class);
            m.setAccessible(true);
            m.invoke(effects, graphics, mouseX, mouseY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // 효과 목록을 그리지 못하면 비워 둔다
        }
    }

    /**
     * 화면이 상태 효과를 보여 주는가: {@code Hud.extractEffects} 는 이것이 true 일 때만 HUD 의 효과 아이콘을 숨긴다. {@link #paintEffects} 가 실제로 그리는 경우
     * (1대1 인벤토리)에 원래 화면의 답을 따른다. 전에는 기본값 false 라 대체된 인벤토리에 효과가 두 번(목록과 HUD 아이콘) 보였다(screen-replace-plan 5.15, code-issues 8.5-41).
     * HUD 가 프레임마다 부르므로 문서를 질의하지 않고 스냅숏의 {@link #oneToOne} 을 읽는다.
     */
    @Override
    public boolean showsActiveEffects() {
        return oneToOne && shadow != null && shadow.original instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv && inv.showsActiveEffects();
    }

    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        dev.magyul.betteruiux.mc26.render.ItemAlpha.run(slotAlpha, () -> super.extractSlots(graphics, mouseX, mouseY));
        var rb = book;
        if (rb != null) rb.extractGhostRecipe(graphics, biggerResultSlot());   // 레시피 책에서 고른 레시피의 고스트 아이템
    }

    @Override
    public void recipesUpdated() {
        var rb = book;
        if (rb != null) rb.recipesUpdated();
    }

    @Override
    public void fillGhostRecipe(net.minecraft.world.item.crafting.display.RecipeDisplay display) {
        var rb = book;
        if (rb != null) rb.fillGhostRecipe(display);
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
        // 슬롯 위는 늘 안쪽이다. 옮긴 배치에서는 슬롯이 GUI 영역 밖에 있을 수 있는데, Fabric(패치 없는 바닐라)은 바깥이면 슬롯 위여도
        // slotId=-999 로 그 아이템을 버린다. NeoForge 는 패치로 같은 검사를 한다(screen-replace-plan 4.1, code-issues 8.5-21).
        if (slotAt(mx, my)) return false;
        if (insideGuiArea(mx, my)) return false;                           // container-area·패널 안(여백, 제목줄)은 바깥이 아니다
        if (oneToOne) {
            Boolean shadowSays = shadowHasClickedOutside(mx, my, xo, yo);   // 1대1: 원래 화면이 바깥을 정한다(레시피 책 규칙 포함)
            if (shadowSays != null) return shadowSays;
        }
        var rb = book;
        boolean outside = super.hasClickedOutside(mx, my, xo, yo);
        return rb == null ? outside : rb.hasClickedOutside(mx, my, leftPos, topPos, imageWidth, imageHeight) && outside;
    }

    private static java.lang.reflect.Method shadowOutside;
    private static boolean shadowOutsideFailed;

    /** 원래 화면의 {@code hasClickedOutside}(가상 호출이라 그 화면의 재정의가 돈다). 리플렉션이 안 되면 null. */
    private Boolean shadowHasClickedOutside(double mx, double my, int xo, int yo) {
        if (shadowOutsideFailed || shadow == null) return null;
        try {
            if (shadowOutside == null) {
                java.lang.reflect.Method m = AbstractContainerScreen.class.getDeclaredMethod("hasClickedOutside", double.class, double.class, int.class, int.class);
                m.setAccessible(true);
                shadowOutside = m;
            }
            return (Boolean) shadowOutside.invoke(shadow.original, mx, my, xo, yo);
        } catch (ReflectiveOperationException | RuntimeException e) {
            shadowOutsideFailed = true;
            LOG.warn("[better-uiux] cannot ask the original screen about outside clicks: {}", e.toString());
            return null;
        }
    }

    /**
     * 슬롯마다, 매 프레임과 마우스 이벤트마다 불린다: 스냅숏만 읽는다(잠금·질의·할당 없음, screen-replace-plan 5.0·5.12).
     * 문서 덮개(열린 드롭다운, 모달, popover)가 막는 점은 호버가 아니다: 바닐라의 호버 강조·클릭·드래그·뗌·툴팁이 모두 이것을 거친다(5.5).
     * 개발 오류 화면이 열린 동안도 호버가 없다(6.3): 전에는 패널 아래 슬롯이 강조되고 아이템 툴팁(미룬 툴팁이라 패널 위)이 떴다.
     */
    @Override
    protected boolean isHovering(int left, int top, int w, int h, double xm, double ym) {
        var rb = book;
        return !inputBlocked && (rb == null || !bookNarrow || !rb.isVisible()) && !pointerBlocked(xm, ym) && super.isHovering(left, top, w, h, xm, ym);
    }

    @Override
    protected void slotClicked(Slot slot, int slotId, int buttonNum, net.minecraft.world.inventory.ContainerInput containerInput) {
        super.slotClicked(slot, slotId, buttonNum, containerInput);
        var rb = book;
        if (rb != null) rb.slotClicked(slot);
    }

    @Override
    public boolean isInputCaptured() {
        var rb = book;
        return super.isInputCaptured() || (rb != null && rb.capturesInput());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (editor != null) {                                              // 편집 중: 바닐라 슬롯·아이템·툴팁·든 아이템은 그리지 않는다(편집기 화면 이동을 따르지 않는다)
            hoveredSlot = null;
            McGfx gfx = new McGfx(graphics, this.font);
            editor.paintDocument(gfx);
            editor.mouseMoved(mouseX, mouseY);
            editor.paint(gfx);
            return;
        }
        // 닫히는 중(close-anim-plan 2단계): 문서만(extractBackground). 서버는 이미 닫았으니 남은 클라이언트 메뉴의 슬롯·든 아이템·툴팁, 레시피 책, 효과 목록, 외래 위젯은 그리지 않는다
        if (doc.isClosing()) return;
        int mx = underPanel(mouseX), my = underPanel(mouseY);              // 패널 아래(효과 목록, 레시피 책, 외래 위젯)는 호버·툴팁이 없다
        if (!decorate && doc.overlayHidesBelow(mouseX, mouseY)) mx = my = -1;   // 꾸미기 모드는 든 아이템도 이 좌표로 그린다. 모달 밖·열린 드롭다운: 그 아래 바닐라 부분의 툴팁이 덮개 위에 뜨지 않게(code-issues 8.14-10)
        var rb = book;
        if (decorate) {                                                    // 꾸미기 모드: 원래 화면이 슬롯·글자·위젯·툴팁·든 아이템(NeoForge Foreground 포함)을 그린다
            shadow.original.extractRenderState(graphics, mx, my, a);
            copyHovered();
            graphics.nextStratum();
            doc.paintOverlays(new McGfx(graphics, this.font));               // 팝업·작성자 툴팁·토스트는 그 위에
            if (shadow != null) shadow.endFrame();
        } else if (rb == null) {
            paintEffects(graphics, mx, my);
            super.extractRenderState(graphics, mouseX, mouseY, a);         // 문서·슬롯은 extractContents 가 막고, 든 아이템은 실제 마우스
        } else {                                                           // AbstractRecipeBookScreen 과 같은 순서
            paintEffects(graphics, mx, my);
            if (rb.isVisible() && bookNarrow) this.hoveredSlot = null;   // 책이 화면을 가린다: 슬롯·아이템을 그리지 않는다(바닐라와 같다)
            else this.extractContents(graphics, mouseX, mouseY, a);
            graphics.nextStratum();
            rb.extractRenderState(graphics, mx, my, a);
            // NeoForge: AbstractRecipeBookScreen 처럼 여기서 ScreenEvent.Render.Foreground(다른 분기는 super 가 게시한다). 이 분기는 그 순서를 다시 짜면서
            // 빠뜨려 슬롯 덮개를 그리는 모드가 인벤토리·화로·제작대에서 아무것도 못 그렸다(screen-replace-plan 5.15, code-issues 8.5-42). Fabric 은 아무것도 안 한다
            ScreenHooks.get().foreground(this, graphics, mouseX, mouseY, a);
            graphics.nextStratum();
            this.extractCarriedItem(graphics, mouseX, mouseY);
            this.extractTooltip(graphics, mouseX, mouseY);
            rb.extractTooltip(graphics, mx, my, this.hoveredSlot);
        }
        if (shadow != null && !decorate) shadow.afterExtract(graphics, mx, my, a);   // 외래 위젯은 extractCarriedItem 이 든 아이템 앞에 그렸다(5.11). 꾸미기 모드는 원래 화면이 그린다
        if (highlight.active()) {
            graphics.nextStratum();                                         // 편집기 브리지가 고른 요소: 슬롯의 아이템 위에(screen-replace-plan 6.1)
            highlight.paint(new McGfx(graphics, this.font), doc);
        }
        paintPreedit(graphics, mouseX, mouseY, a);
        if (devErrors) {
            graphics.nextStratum();                                         // 슬롯/아이템/툴팁 위에
            McGfx gfx = new McGfx(graphics, this.font);
            errorView.paint(gfx, metrics, this.width, this.height, mouseX, mouseY);   // 패널 자신은 실제 마우스
            if (errorView.isOpen()) gfx.requestCursor(dev.magyul.betteruiux.api.Cursor.DEFAULT);
        } else {
            List<ErrorOverlay.Message> messages = ErrorOverlay.messages(error, doc.diagnostics());
            if (!messages.isEmpty()) ErrorOverlay.paint(new McGfx(graphics, this.font), metrics, this.width, messages);
        }
    }

    // ---- 입력: 슬롯 위는 바닐라, 그 밖은 문서가 먼저(screen-replace-plan 4.0 의 순서 하나) ----

    private static int uiButton(MouseButtonEvent event) { return event.button() - InputConstants.MOUSE_BUTTON_LEFT; }

    /**
     * 누름 순서(screen-replace-plan 4.0). 항목마다 따로 고치면 서로 부딪쳐 한 순서로 쓴다:
     * <ol>
     *   <li>오류 화면, 2. 키 바꾸기 입력({@code KeybindsModule.capture})</li>
     *   <li>문서 덮개가 막는 점(열린 드롭다운·모달은 어디든, 열린 popover 는 그 안): 문서가 먼저 받는다. 전에는 슬롯 검사가 먼저라
     *       슬롯 위의 드롭다운 항목을 누르면 아이템을 집고 팝업은 열린 채였고, 모달이 슬롯을 막지 못했다(5.5, code-issues 8.5-33)</li>
     *   <li>원래 화면 쪽 외래 위젯(호스트에도 붙은 쌍둥이는 호스트 자식으로 8단계가 받는다. {@code <mod-widgets>} 에 놓였으면 문서가 3·9단계에서 받는다, 5.11), 5. 레시피 책, 6. 좁은 창의 책 가림, 7. 연결한 바닐라 위젯</li>
     *   <li>호스트에 붙은 모드 위젯({@code getChildAt}, Fabric {@code AFTER_INIT}·NeoForge {@code Init.Post}): 바닐라처럼 자식이 먼저다.
     *       문서 위에 그려지는데도 전에는 그 아래의 UIML 요소가 가져갔다(4.6, code-issues 8.5-25). 덮개(3)·레시피 책·연결 뒤라 열린 팝업은 이긴다</li>
     *   <li>슬롯 밖: 뿌리 아래의 상호작용 요소({@link UiDocument#pressTargetAt}) 위면 문서, 쓰지 않으면 바닐라. 뿌리·빈 곳이면 바닐라 먼저
     *       (바깥 버리기, 호스트 자식), 그다음 이벤트만 위해 문서({@link #docSidePress}): 전에는 document 수준 포인터 리스너 하나나 바쁜 스크립트가
     *       슬롯 밖 클릭을 모두 먹어 든 아이템을 버릴 수 없었다(4.5, code-issues 8.5-24)</li>
     *   <li>슬롯 위: 바닐라</li>
     * </ol>
     * 문서가 아닌 것이 받으면 문서 포커스를 풀고(4.3) 그 점 바깥의 popover 를 닫는다(문서의 바깥 누름과 같은 가벼운 닫기, 5.5).
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (editor != null) {
            editor.setModifiers(event.hasControlDown(), event.hasShiftDown());
            return editor.mousePressed((int) event.x(), (int) event.y(), uiButton(event));
        }
        if (doc.isClosing()) return true;                                  // 닫히는 동안 입력은 막는다
        snapshot();
        double x = event.x(), y = event.y();
        // 1. 오류 화면 또는 오류 배지
        if (devErrors && errorView.mouseClicked(x, y)) return true;
        // 2. 키 바꾸기 입력이 마우스 단추를 기다린다
        if (KeybindsModule.capture(doc, InputConstants.Type.MOUSE.getOrCreate(event.button()))) return true;
        // 꾸미기 모드: 문서가 받는 점(덮개, 뿌리가 아닌 상호작용 상자, 글 포커스)만 문서, 나머지는 모두 원래 화면(제작법 격자, 마법 부여 줄, 슬롯)
        if (decorate) {
            if (pointerBlocked(x, y) || docTakes(x, y, uiButton(event))) {
                doc.setModifiers(event.hasShiftDown(), event.hasControlDown(), event.hasAltDown(), false);
                doc.mousePressed((int) x, (int) y, uiButton(event));
                docPressed = true;
                return true;
            }
            doc.blur();
            return shadow.original.mouseClicked(event, doubleClick);
        }
        // 3. 문서 덮개가 그 점을 막는다: 아래의 슬롯·위젯은 받지 않는다
        if (pointerBlocked(x, y)) {
            doc.setModifiers(event.hasShiftDown(), event.hasControlDown(), event.hasAltDown(), false);
            doc.mousePressed((int) x, (int) y, uiButton(event));
            docPressed = true;
            return true;
        }
        // 4~7. 문서가 아닌 것(맨 위 외래 위젯, 레시피 책, 연결한 바닐라 위젯)이 받으면 문서 포커스를 푼다: 바닐라가 바깥 클릭에 포커스를 푸는 것과 같다.
        // 전에는 #f 의 캐럿이 남은 채 키를 삼켰다(screen-replace-plan 4.3, code-issues 8.5-22)
        if (shadow != null && shadow.overlayPressed(event, doubleClick)) {
            pressedOutsideDoc(x, y);
            blurDoc();                                                     // 글 입력도 맞춘다: 외래 입력 칸이 받았는데 keep-focus 연결 칸이 SDL 글 입력을 쥐지 않게(code-issues 8.14-12)
            return true;
        }
        var rb = book;
        if (rb != null && rb.mouseClicked(event, doubleClick)) {              // 레시피 책이 먼저(바닐라와 같다)
            setFocused(rb);
            pressedOutsideDoc(x, y);
            doc.blur();
            return true;
        }
        if (rb != null && bookNarrow && rb.isVisible()) return true;   // 좁은 창에서 책이 열려 있으면 화면을 가린다(바닐라와 같다)
        if (shadow != null && shadow.binding.mouseClicked(event, doubleClick)) {
            pressedOutsideDoc(x, y);
            blurDoc();
            return true;
        }
        // 8. 호스트에 붙은 모드 위젯: 바닐라 ContainerEventHandler 가 받는다(screen-replace-plan 4.6)
        if (getChildAt(x, y).isPresent()) {
            pressedOutsideDoc(x, y);
            blurDoc();
            return super.mouseClicked(event, doubleClick);
        }
        if (!slotAt(x, y)) {
            // 9. 슬롯 밖
            doc.setModifiers(event.hasShiftDown(), event.hasControlDown(), event.hasAltDown(), false);
            if (doc.pressTargetAt((int) x, (int) y, uiButton(event))) {      // 상호작용 요소: 문서가 먼저, 쓰지 않으면 바닐라
                if (doc.mousePressed((int) x, (int) y, uiButton(event))) {
                    docPressed = true;
                    return true;
                }
                return super.mouseClicked(event, doubleClick);
            }
            // 뿌리·빈 곳: 바닐라가 먼저(바깥 버리기), 문서는 이벤트(pointerdown, 포커스 풀기, popover 닫기)만. 바닐라가 화면을 바꿨으면 보내지 않는다
            boolean used = super.mouseClicked(event, doubleClick);
            if (!wasRemoved) {
                used |= doc.mousePressed((int) x, (int) y, uiButton(event));
                docSidePress = true;
            }
            return used;
        }
        // 10. 슬롯 위: 바닐라가 받는다
        pressedOutsideDoc(x, y);
        blurDoc();
        return super.mouseClicked(event, doubleClick);
    }

    /** 문서가 아닌 것이 누름을 받았다: 그 점 바깥의 열린 popover 를 닫는다(누름은 그대로 간다, screen-replace-plan 5.5). 열린 것이 없으면 문서에 묻지 않는다. */
    private void pressedOutsideDoc(double x, double y) {
        if (popoverAreas.length > 0) doc.dismissPopovers((int) x, (int) y);
    }

    /**
     * 문서 포커스를 풀고, 연결한 바닐라 입력 칸이 아직 포커스를 가졌으면 SDL 글 입력을 그 칸에 돌려준다(screen-replace-plan 4.3 (b)).
     * 문서 칸이 글 입력을 끄면 원래 화면이 스스로 포커스를 준 칸(모루처럼 {@code setInitialFocus})에 글자가 오지 않는다.
     * 문서 포커스가 없어도 맞춘다: 글 입력은 문서 포커스와 따로 꺼질 수 있다.
     */
    private void blurDoc() {
        doc.blur();
        syncTextInput();
    }

    /** 뗌(screen-replace-plan 4.0): 오류 화면, 문서가 가진 누름, 바닐라가 먼저 받은 누름({@link #docSidePress}: 바닐라 다음 문서, 4.5), 외래·연결 위젯, 바닐라. */
    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (editor != null) return editor.mouseReleased((int) event.x(), (int) event.y(), uiButton(event));
        if (decorate && !doc.isClosing()) {
            if (docPressed) {
                docPressed = false;
                doc.mouseReleased((int) event.x(), (int) event.y(), uiButton(event));
                return true;
            }
            return shadow.original.mouseReleased(event);
        }
        if (doc.isClosing()) {
            docPressed = false;
            return true;
        }
        snapshot();
        if (inputBlocked) {
            docPressed = false;                                            // 누른 사이 오류 화면이 떴다: 다음 뗌이 문서로 가지 않게
            docSidePress = false;
            return true;
        }
        if (docPressed) {
            docPressed = false;
            doc.mouseReleased((int) event.x(), (int) event.y(), uiButton(event));
            return true;
        }
        if (docSidePress) {                                                // 바닐라의 뗌(빠른 제작 끝, 바깥 버리기)을 먹지 않는다. 결과는 바닐라의 것
            docSidePress = false;
            boolean used = super.mouseReleased(event);
            if (!wasRemoved) doc.mouseReleased((int) event.x(), (int) event.y(), uiButton(event));
            return used;
        }
        if (shadow != null && (shadow.overlayReleased(event) | shadow.binding.mouseReleased(event))) return true;
        return super.mouseReleased(event);
    }

    /** 끌기: 뗌과 같은 순서에 레시피 책이 외래·연결 위젯 앞이다. */
    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (editor != null) {
            editor.setModifiers(event.hasControlDown(), event.hasShiftDown());
            return editor.mouseDragged((int) event.x(), (int) event.y());
        }
        if (decorate && !doc.isClosing()) {
            if (docPressed) return doc.mouseDragged((int) event.x(), (int) event.y());
            return shadow.original.mouseDragged(event, dx, dy);
        }
        if (doc.isClosing()) return true;
        snapshot();
        if (inputBlocked) return true;
        if (docPressed) return doc.mouseDragged((int) event.x(), (int) event.y());
        if (docSidePress) {                                                // 바닐라 다음 문서(screen-replace-plan 4.0)
            boolean used = super.mouseDragged(event, dx, dy);
            doc.mouseDragged((int) event.x(), (int) event.y());
            return used;
        }
        var rb = book;
        if (rb != null && rb.mouseDragged(event, dx, dy)) return true;
        if (shadow != null && (shadow.overlayDragged(event, dx, dy) || shadow.binding.mouseDragged(event, dx, dy))) return true;
        return super.mouseDragged(event, dx, dy);
    }

    /**
     * 휠(screen-replace-plan 4.0): 오류 화면, 덮개가 막는 점은 문서만(번들 고르기·연결 목록이 그 아래에서 돌지 않게, 5.5), 연결한 바닐라 위젯,
     * 슬롯 위는 바닐라(번들) 다음 문서, 그 밖은 문서 다음 바닐라. {@code getChildAt} 은 넣지 않는다: 바닐라 {@code AbstractContainerScreen.mouseScrolled} 도
     * 자식에게 휠을 보내지 않는다.
     */
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (editor != null) {
            boolean shift = net.minecraft.client.Minecraft.getInstance().hasShiftDown();
            return editor.mouseScrolled((int) x, (int) y, scrollX, scrollY, shift);
        }
        if (decorate && !doc.isClosing()) {
            if (docTakes(x, y, 0) && doc.mouseScrolled((int) x, (int) y, scrollY)) return true;
            return shadow.original.mouseScrolled(x, y, scrollX, scrollY);
        }
        if (doc.isClosing()) return true;
        snapshot();
        if (devErrors && errorView.mouseScrolled(scrollY)) return true;
        if (pointerBlocked(x, y)) {
            doc.mouseScrolled((int) x, (int) y, scrollY);
            return true;
        }
        if (shadow != null && shadow.binding.mouseScrolled(x, y, scrollX, scrollY)) return true;   // 연결한 바닐라 위젯(목록, 슬라이더). UiScreen 과 같다(screen-replace-plan 4.2)
        // 슬롯 위: 바닐라 먼저(번들 고르기만 true), 그다음 문서. 슬롯으로 꽉 찬 스크롤 격자도 칸 위에서 스크롤된다(screen-replace-plan 4.0·5.3)
        if (slotAt(x, y)) return super.mouseScrolled(x, y, scrollX, scrollY) || doc.mouseScrolled((int) x, (int) y, scrollY);
        // 슬롯 밖: 뿌리 아래의 휠 대상(scroll, wheel 리스너가 있는 요소) 위면 문서 먼저, 아니면 바닐라 먼저(레시피 책 쪽 넘기기 등, code-issues 8.14-3)
        if (doc.wheelTargetAt((int) x, (int) y)) return doc.mouseScrolled((int) x, (int) y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
        return super.mouseScrolled(x, y, scrollX, scrollY) || doc.mouseScrolled((int) x, (int) y, scrollY);
    }

    /**
     * 키 순서(screen-replace-plan 4.2, code-issues 8.5-6). 글을 치는 칸이 먼저고(레시피 책 검색을 잡은 동안은 책, 문서 입력 칸, 연결한 바닐라 입력 칸),
     * 그다음 포커스된 문서 위젯, 레시피 책 단축키(T, Space·Enter), 마지막에 바닐라 컨테이너 키(E, Q, 1-9, F, 집기)와 문서다.
     * <ul>
     *   <li>전에는 연결한 {@code EditBox}({@code vanilla="kind:edit"})가 키를 받지 못해 E 가 화면을 닫고 Q 가 아이템을 버렸고, 레시피 책이 문서 입력 칸보다 먼저
     *       T·Space 를 가져갔고, 포커스된 체크박스·슬라이더가 Esc 밖의 키를 모두 삼켰고, 포커스가 없으면 문서가 키를 받지 못했다
     *       ({@code <shortcut>}, keydown, Tab, Esc 로 팝오버 닫기).</li>
     *   <li>컨테이너 키는 문서에 보내지 않는다: Fabric 의 {@code AbstractContainerScreen.keyPressed} 는 처리한 뒤에도 false 를 돌려줘
     *       "바닐라 다음 문서" 로 보내면 keydown 리스너·{@code <shortcut key="1">} 이 한 번 더 돈다.</li>
     *   <li>덮개가 포인터를 잡았으면(열린 드롭다운, 모달 대화상자) 키도 문서가 먼저 받고, 쓰지 않은 키는 Esc 만 아래로 간다: 모달 아래에서
     *       E·Q·1-9·레시피 책 단축키가 돌지 않는다(5.5, 4.2 의 7단계).</li>
     * </ul>
     */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (doc.isClosing()) {                                             // 닫히는 중: Esc 를 한 번 더 누르면 바로 닫고, 다른 키는 막는다
            if (event.key() == InputConstants.KEY_ESCAPE) ScreenClosing.finishNow(this.minecraft);
            return true;
        }
        if (editor != null ? event.key() == InputConstants.KEY_F8 : UiScreen.editorKey(options, event)) {   // 제자리 편집기(screen-replace-plan 6.4 2단계). 오류 패널보다 먼저
            if (editor != null) editor.requestExit();                      // 저장하지 않은 변경이 있으면 먼저 묻는다
            else toggleEditor();
            return true;
        }
        if (editor != null) {                                              // 편집 중에는 게임 단축키(Esc 닫기, E, Q)를 막는다. 나가려면 F8
            editor.keyPressed(dev.magyul.betteruiux.mc26.input.McEditorKeys.map(event), event.hasControlDown(), event.hasShiftDown());
            return true;
        }
        if (decorate) {                                                    // 꾸미기 모드: 오류 화면·키 바꾸기·문서 입력 칸 다음은 원래 화면(모루 이름 칸 등). 닫기(Esc·E)는 이 화면이(닫힘 애니메이션)
            if (devErrors && errorView.keyPressed(DevErrors.key(event))) return true;
            if (KeybindsModule.capture(doc, InputConstants.getKey(event))) return true;
            if (doc.textEntryFocused()) return doc.keyPressed(McUiKeys.map(event), event.hasControlDown(), event.hasShiftDown(), McUiKeys.info(event)) || true;
            if (event.key() == InputConstants.KEY_ESCAPE) return super.keyPressed(event);
            if (shadow.original.keyPressed(event)) return true;
            return this.minecraft.options.keyInventory.matches(event) && super.keyPressed(event);
        }
        if (devErrors && errorView.keyPressed(DevErrors.key(event))) return true;   // 오류 화면: Esc 닫기, ←/→ 넘기기, 나머지 키는 막는다
        if (KeybindsModule.capture(doc, InputConstants.getKey(event))) return true;
        var rb = book;
        if (rb != null && rb.capturesInput() && rb.keyPressed(event)) return true;   // 레시피 책 검색 칸에 글을 치는 중
        boolean sent = false;                                              // 문서가 이 키를 이미 받았는가(두 번 보내지 않는다)
        if (doc.textEntryFocused()) {                                      // 문서 입력 칸: Esc(포커스 풀기) 밖의 키는 모두 그 칸의 것이다
            if (docKey(event) || !event.isEscape()) return true;
            sent = true;
        }
        // 연결한 바닐라 입력 칸: 쓰지 않은 키(글자 키는 charTyped 로 온다)도 컨테이너 키로 보내지 않는다(바닐라 AnvilScreen 과 같다)
        if (shadow != null && shadow.binding.wantsKey(event) && (shadow.binding.keyPressed(event) || shadow.binding.consumesInput())) return true;
        boolean captured = doc.capturesPointer();                          // 열린 드롭다운·모달(screen-replace-plan 5.5)
        if (!sent && (captured || doc.focusedElement() != null)) {         // 포커스된 문서 위젯(체크박스, 슬라이더, select): 쓰지 않은 키는 아래로 간다
            if (docKey(event)) return true;
            sent = true;
        }
        if (captured && !event.isEscape()) return true;                      // 모달 아래의 컨테이너 키·레시피 책 키는 막는다. Esc 는 바닐라처럼 화면을 닫는다
        if (rb != null && rb.keyPressed(event)) return true;                 // 레시피 책: T 로 검색, 좁은 창의 Esc, Space·Enter 로 다시 놓기
        boolean navigation = event.isEscape() || event.isCycleFocus();
        if (!sent && navigation && docKey(event)) return true;               // 팝오버·팝업을 닫거나 포커스를 옮겼을 때만 문서가 쓴다
        if (sent || navigation || containerKey(event)) return super.keyPressed(event);
        if (super.keyPressed(event)) return true;
        return docKey(event);                                              // 포커스 없는 문서: <shortcut>, keydown
    }

    private boolean docKey(KeyEvent event) {
        return doc.keyPressed(McUiKeys.map(event), event.hasControlDown(), event.hasShiftDown(), McUiKeys.info(event));
    }

    /** 바닐라 컨테이너 화면이 쓰는 키인가(인벤토리 닫기, 왼손 바꾸기, 집기, 버리기, 핫바 숫자 키). */
    private boolean containerKey(KeyEvent event) {
        var o = this.minecraft.options;
        if (o.keyInventory.matches(event) || o.keySwapOffhand.matches(event) || o.keyPickItem.matches(event) || o.keyDrop.matches(event)) return true;
        for (var k : o.keyHotbarSlots) if (k.matches(event)) return true;
        return false;
    }

    /** 바닐라 먼저(레시피 책이 T 뒤의 글자 무시를 되돌린다), 그다음 문서의 keyup. 문서는 늘 받는다: 키를 뗀 것을 알아야 다음 누름을 사용자 입력으로 친다. */
    @Override
    public boolean keyReleased(KeyEvent event) {
        if (blocked() || doc.isClosing()) return true;
        boolean used = super.keyReleased(event);
        return doc.keyReleased(McUiKeys.map(event), event.hasControlDown(), event.hasShiftDown(), McUiKeys.info(event)) || used;
    }

    /**
     * 글자: 레시피 책 검색(잡은 동안), 포커스된 문서 위젯, 연결한 바닐라 입력 칸, 레시피 책, 바닐라 순. 포커스가 없으면 문서에 보내지 않는다(screen-replace-plan 4.2).
     * 덮개가 포인터를 잡았으면(열린 드롭다운, 모달) 연결 칸 뒤의 레시피 책·호스트 자식(모드 {@code EditBox})에는 보내지 않는다: {@link #keyPressed} 의 7단계와 같다.
     * 전에는 모달 아래의 모드 입력 칸에 Backspace·화살표는 막히고 글자만 들어갔다.
     */
    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editor != null) {
            if (event.codepoint() <= 0xFFFF) editor.charTyped((char) event.codepoint());
            return true;
        }
        if (decorate && !blocked() && !doc.isClosing()) {
            if (doc.focusedElement() != null && event.codepoint() <= 0xFFFF && doc.charTyped((char) event.codepoint())) return true;
            return shadow.original.charTyped(event);
        }
        if (blocked() || doc.isClosing()) return true;
        var rb = book;
        if (rb != null && rb.capturesInput() && rb.charTyped(event)) return true;
        if (doc.focusedElement() != null && event.codepoint() <= 0xFFFF && doc.charTyped((char) event.codepoint())) return true;
        if (shadow != null && shadow.binding.charTyped(event)) return true;
        if (doc.capturesPointer()) return true;                            // 모달·드롭다운 아래로는 보내지 않는다(4.2 의 7단계)
        if (rb != null && rb.charTyped(event)) return true;
        return super.charTyped(event);
    }

    // ---- IME 조합창(screen-replace-plan 4.4, code-issues 8.5-23) ----

    private net.minecraft.client.input.PreeditEvent preedit;

    /**
     * SDL 이 보내 주는 IME 조합 중인 글자(비어 있거나 null 이면 조합이 끝난 것). {@link #keyPressed} 와 같은 순서로 보낸다: 레시피 책 검색(잡은 동안),
     * 문서 입력 칸(여기서 그린다), 연결한 바닐라 입력 칸, 바닐라(포커스 자식, 모드 {@code EditBox}). 전에는 재정의가 없어 바닐라가 포커스 자식
     * (없거나 레시피 책)에만 보내, 인벤토리·상자의 문서 입력 칸과 연결 입력 칸에 한글·일본어 조합이 보이지 않았다.
     */
    @Override
    public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent event) {
        if (blocked()) {                                                   // 오류 화면: 글자처럼(charTyped) 막는다
            preedit = null;
            return true;
        }
        var rb = book;
        if (rb != null && rb.capturesInput() && rb.preeditUpdated(event)) return true;   // 책은 보이기만 하면 true 라 잡은 동안만 묻는다
        // 키(keyPressed)와 같은 조건: 문서 입력 칸이 키와 확정 글자를 받으면 조합도 그 칸의 것이다. 캐럿이 없는 칸(<number>)은 조합창을 그리지 않을 뿐
        // 아래로 보내지 않는다. 전에는 캐럿만 보고 #n 의 조합을 연결 칸(포커스를 잃지 않는 칸)이나 레시피 책 검색에 그렸다
        if (doc.textEntryFocused()) {
            preedit = event == null || event.fullText().isEmpty() || doc.caretScreen() == null ? null : event;
            return true;
        }
        if (shadow != null && shadow.binding.preeditUpdated(event)) return true;
        // 글자(charTyped)처럼 모달·드롭다운 아래의 모드 입력 칸에는 조합을 보내지 않는다. 조합 끝(빈 값)은 보낸다: 모달 전에 시작한 조합창이 남지 않게
        if (doc.capturesPointer() && event != null && !event.fullText().isEmpty()) return true;
        return super.preeditUpdated(event);
    }

    /** 문서 캐럿 자리에 바닐라 조합창을 그린다(UiScreen 과 같다). 슬롯의 아이템·툴팁 위에. 캐럿이 없어졌으면 조합도 버린다. */
    private void paintPreedit(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (preedit == null) return;
        int[] caret = doc.caretScreen();
        if (caret == null) {
            preedit = null;
            return;
        }
        graphics.nextStratum();
        var overlay = new net.minecraft.client.gui.components.IMEPreeditOverlay(preedit, this.font, caret[2]);
        overlay.updateInputPosition(caret[0], caret[1]);
        overlay.extractRenderState(graphics, mouseX, mouseY, a);
    }

    @Override
    public boolean shouldCloseOnEsc() { return editor == null && doc.focusedElement() == null && !blocked(); }
}
