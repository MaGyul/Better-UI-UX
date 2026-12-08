package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.api.Cursor;
import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.anim.AnimationEngine;
import dev.magyul.betteruiux.core.anim.Easing;
import dev.magyul.betteruiux.core.diag.Diagnostics;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.LayoutEngine;
import dev.magyul.betteruiux.core.layout.StyleMap;
import dev.magyul.betteruiux.core.render.ScreenBackground;
import dev.magyul.betteruiux.core.render.UiPainter;
import dev.magyul.betteruiux.core.style.Selector;
import dev.magyul.betteruiux.core.style.StyleResolver;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 파싱 + 스타일 + 레이아웃 + 그리기 + 입력 + 이벤트 + 바인딩을 묶은 문서 하나. 마인크래프트 비의존.
 * 백엔드의 Screen/HUD 는 이 객체를 감싸 입력을 전달하고 {@link #paint}를 호출한다.
 *
 * <p>Java API: {@link #query}, {@link #on}, {@link #bind}, {@link UiActions}, {@link UiWidgets}.
 * DOM 을 바꾸면 다음 프레임에 스타일/레이아웃이 자동으로 다시 계산된다.
 */
public final class UiDocument {
    /** 버튼 {@code onClick="..."} 가 등록된 {@link UiActions} 에 없을 때 호출되는 예비 핸들러. */
    @FunctionalInterface
    public interface ActionHandler {
        void onAction(String action, LayoutBox source);
    }

    private record HandlerReg(UiNode node, Selector selector, UiEvent.Type type, UiEvent.Handler handler) {}

    private final UiNode root;
    private final TextMetrics textMetrics;
    private final List<Stylesheet> sheets;
    /** 로드할 때와 실행 중 생긴 오류/경고. 실행 중 경고는 일정 시간이 지나면 사라진다(같은 경고가 또 나면 다시 보인다). */
    private final Diagnostics diagnostics;
    private final UiPainter painter;
    private LayoutEngine layoutEngine;
    private StyleResolver resolver;
    private AnimationEngine anim;
    private long frameNow;

    // ---- 애니메이션 시계 ----
    // 애니메이션은 실제 시계가 아니라 이 시계로 돈다: 그린 프레임 사이에 흐른 시간을 한 번에 maxFrameStep 까지만 센다.
    // 게임이 한 프레임을 오래 멈추면(싱글플레이 일시정지 때 바닐라에서도 생기는 50~130ms 멈춤) 실제 시계로는 애니메이션이 그만큼 건너뛰어
    // 처음 몇 단계가 보이지 않았다. 0 이면 상한 없이 실제 시계와 같다(코어 테스트는 시계를 일부러 건너뛴다).
    private static volatile long defaultMaxFrameStep;
    private long maxFrameStep = defaultMaxFrameStep;
    private long animNow;                    // 마지막으로 그린 프레임의 애니메이션 시각
    private long animReal = Long.MIN_VALUE;  // 그때의 실제 시각(아직 안 그렸으면 MIN_VALUE)
    private boolean animationsEnabled = true;

    private LayoutBox layout;
    private final Map<UiNode, LayoutBox> boxes = new IdentityHashMap<>();
    private final Map<UiNode, UiElement> elements = new IdentityHashMap<>();
    /** 문서 락: 렌더 스레드(그리기/입력/레이아웃)와 스크립트 스레드(DOM 호출)가 문서를 동시에 만지지 않게 한다. 재진입 가능. */
    private final java.util.concurrent.locks.ReentrantLock lock = new java.util.concurrent.locks.ReentrantLock();
    /** 스크립트 작업(이벤트/타이머 하나)이 실행 중이면 true: 그동안 입력은 큐에 쌓이고 다시 레이아웃하지 않는다(실행 완료 보장). */
    private volatile boolean scriptBusy;
    private final java.util.concurrent.ConcurrentLinkedQueue<Runnable> deferredInput = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** 마지막 실제 사용자 입력({@link #markUserInput})의 {@code System.nanoTime}. 받은 적이 없으면 0. 스크립트 스레드에서도 읽는다. */
    private volatile long userInputAt;
    /** 이 문서에서 눌린 마우스 버튼(비트). 그 버튼을 뗄 때만 실제 입력으로 센다. 렌더 스레드 전용. */
    private int userButtonsDown;
    /**
     * 이 문서가 뗌을 본 키({@link UiKeyInfo#code}). 키 누르기는 이 안에 있는 키일 때만 실제 입력으로 센다.
     * 화면이 열리기 전부터 누르고 있던 키(이동 키, 점프)의 자동 반복도 {@code keyPressed} 로 오므로 첫 누름은 세지 않는다. 렌더 스레드 전용.
     */
    private final Set<String> userKeysReleased = new java.util.HashSet<>();
    private int viewW, viewH;
    private boolean dirty;
    private ScreenBackground background = ScreenBackground.defaults();

    /** 글자 입력 칸이 포커스를 받거나 잃을 때(IME/글자 입력을 켜고 끄기 위해) 백엔드에 알린다. (x,y,w,h)는 입력 칸의 화면 사각형. */
    @FunctionalInterface
    public interface TextInputHandler {
        void textInput(boolean active, int x, int y, int w, int h);
    }

    private UiNode forcedNode;
    private boolean forcedHover, forcedActive, forcedFocus;

    /**
     * 요소의 :hover / :active 모양을 강제로 보여 준다(에디터의 상태 미리보기). {@code sourceIndex} 가 음수이거나 둘 다 false 면 해제.
     */
    public void forcePseudo(int sourceIndex, boolean hover, boolean active) { forcePseudo(sourceIndex, hover, active, false); }

    /** :hover / :active / :focus 를 강제로 보여 준다. */
    public void forcePseudo(int sourceIndex, boolean hover, boolean active, boolean focus) {
        forcedHover = hover;
        forcedActive = active;
        forcedFocus = focus;
        forcedNode = sourceIndex < 0 || !(hover || active || focus) ? null : findBySource(root, sourceIndex);
    }

    private static UiNode findBySource(UiNode n, int index) {
        if (n.sourceIndex() == index) return n;
        for (UiNode c : n.children()) {
            UiNode r = findBySource(c, index);
            if (r != null) return r;
        }
        return null;
    }

    private UiNode focusNode;       // 키보드 포커스를 가진 위젯
    private LayoutBox pressWidget;  // 마우스를 누른 위젯(드래그/뗌을 받는다)
    private UiNode popupNode;       // 팝업(드롭다운)이 열린 위젯
    private long hoverSince;
    private TextInputHandler textInputHandler = (a, x, y, w, h) -> { };
    private String internalClipboard = "";
    private java.util.function.Supplier<String> clipboardGet = () -> internalClipboard;
    private java.util.function.Consumer<String> clipboardSet = s -> internalClipboard = s;

    private UiNode hoverNode;       // 마우스 아래의 가장 깊은 요소
    private UiNode hoverButton;     // 마우스 아래의 (활성) 버튼
    private UiNode pressNode;       // 마우스를 누른 가장 깊은 요소
    private UiNode pressButton;     // 누른 버튼
    private int mouseX = -1, mouseY = -1;

    private final List<HandlerReg> handlers = new ArrayList<>();
    private final Map<String, Supplier<?>> bindings = new LinkedHashMap<>();
    private final Map<String, String> bindingValues = new LinkedHashMap<>();
    /** 바인딩이 마지막으로 돌려준 값 그대로(배열·객체를 경로 {@code {a.0.b}} 로 읽는다). */
    private final Map<String, Object> bindingRaw = new LinkedHashMap<>();
    /** 스크립트가 {@code document.data} 로 준 값(JSON 으로 받아 만든 Map/List/String/Double/Boolean/null). Java 바인딩이 같은 이름이면 그쪽이 이긴다. */
    private final Map<String, Object> scriptData = new LinkedHashMap<>();
    /** 경로 이름 → 글자. 값이 바뀌면 비운다. */
    private final Map<String, String> pathCache = new java.util.HashMap<>();
    private final java.util.Set<String> shadowWarned = new java.util.HashSet<>();
    /** {@code <for>} 블록 별칭: 이름 → 경로 글자({@link AliasPath}) 또는 값 그대로(반복 번호). {@link UiDirectives} 가 관리한다. */
    private final Map<String, Object> aliases = new java.util.HashMap<>();
    /** 바인딩·데이터·별칭이 바뀔 때마다 는다({@link UiDirectives} 가 다시 볼지 정한다). */
    private long dataVersion;
    private UiDirectives directives;
    private UiBindings attrBindings;
    private UiClock clock = UiClock.SYSTEM;
    private ActionHandler actionHandler;
    private Runnable onClose = () -> { };

    private final UiPainter.PaintState state = new UiPainter.PaintState() {
        @Override public boolean hovered(UiNode n) {
            UiNode h = forcedNode != null && (forcedHover || forcedActive) ? forcedNode : hoverNode;
            return h != null && n.isAncestorOf(h);
        }

        @Override public boolean pressed(UiNode n) {
            UiNode p = forcedNode != null && forcedActive ? forcedNode : pressNode;
            return p != null && n.isAncestorOf(p) && hovered(n);
        }

        @Override public boolean focused(UiNode n) {
            UiNode f = forcedNode != null && forcedFocus ? forcedNode : focusNode;
            return f != null && n == f;
        }

        @Override public boolean focusWithin(UiNode n) {
            UiNode f = forcedNode != null && forcedFocus ? forcedNode : focusNode;
            return f != null && n.isAncestorOf(f);
        }

        @Override public StyleMap style(LayoutBox b) {
            StyleMap s = b.effective(this);
            return animationsEnabled ? anim.apply(b.node, s, animNow) : s;
        }

        @Override public int mouseX() { return mouseX; }

        @Override public int mouseY() { return mouseY; }

        @Override public long nowMillis() { return frameNow; }

        @Override public UiElement element(LayoutBox b) { return UiDocument.this.element(b.node); }

        @Override public long stateVersion() { return stateVersion; }

        @Override public boolean focusVisible(UiNode n) {
            if (forcedNode != null && forcedFocus) return n == forcedNode;
            return focusNode != null && n == focusNode && (focusByKeyboard || n.tag().equals("textfield"));
        }

        @Override public boolean inkDynamic(LayoutBox b) { return !animatedBoxes.isEmpty() && animatedBoxes.contains(b); }
    };

    /** 명령형 애니메이션이 걸린 상자와 그 조상들(이번 프레임). 이 가지들은 화면 밖 판정으로 건너뛰지 않는다. */
    private final Set<LayoutBox> animatedBoxes = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean culling = !Boolean.getBoolean("betteruiux.noCull");

    /**
     * 화면/클립 밖 요소를 그리기에서 빼는 최적화를 켜고 끈다(기본 켬; {@code -Dbetteruiux.noCull=true} 로도 끌 수 있다).
     * 보이는 결과는 같아야 하며, 이상이 있을 때 원인을 가리는 용도다.
     */
    public void setCullingEnabled(boolean enabled) { this.culling = enabled; }

    /** 마지막 {@link #paint} 의 통계(그린 상자 수, 건너뛴 가지 수). */
    public UiPainter.Stats lastPaintStats() { return painter.lastStats(); }

    public UiDocument(UiNode root, TextMetrics text, List<Stylesheet> sheets, List<String> warnings) {
        this(root, text, sheets, new Diagnostics(warnings.stream().map(w -> UiDiagnostic.warning(UiDiagnostic.Kind.XML, w)).toList()));
    }

    /** 위치 정보가 있는 로드 진단으로 만든다({@link UiDocumentLoader}). */
    public UiDocument(UiNode root, TextMetrics text, List<Stylesheet> sheets, Diagnostics diagnostics) {
        this.root = root;
        this.textMetrics = text;
        this.sheets = List.copyOf(sheets);
        this.diagnostics = diagnostics;
        this.painter = new UiPainter(text, this::interpolate);
        this.painter.setTextureSizer(src -> imageSizer.apply(src));
        this.painter.setAssetUrl(this::assetUrl);                // <video poster> 의 상대 경로(UI 팩 본 문서)
        this.directives = UiDirectives.attach(this, root);     // <for>/<if>: 틀을 떼어 두고 첫 바인딩 갱신 때 펼친다
        UiPopovers.portal(root);                                // <popover> 는 문서 맨 끝으로(맨 위에 그려지고 잘리지 않는다)
        this.attrBindings = new UiBindings(this);
        attrBindings.scan(root);                                // class:/style:/{=경로} 속성(틀 안의 것은 펼쳐 넣을 때 찾는다)
        rebuildEngine();
    }

    public UiDocument(UiNode root, TextMetrics text) {
        this(root, text, inlineSheets(root), List.of());
    }

    /** 문서 안의 {@code <style>} 블록만 읽는다(외부 {@code <link>} 까지 읽으려면 {@link UiDocumentLoader}). */
    public static UiDocument parse(String xml, TextMetrics text) throws UiParseException {
        UiNode root = UiParser.parse(xml);
        List<String> warnings = new ArrayList<>();
        UiExpander.expand(root, (java.nio.file.Path) null, warnings);   // template/use/slot (include 는 기본 제공 파일만)
        UiParser.checkDepth(root);                                      // 펼치며 겹쳐 붙은 깊이도 상한 안이어야 한다(UiNode.MAX_DEPTH)
        return new UiDocument(root, text, inlineSheets(root), warnings);
    }

    static List<Stylesheet> inlineSheets(UiNode root) {
        List<Stylesheet> sheets = new ArrayList<>();
        collectStyleBlocks(root, sheets);
        return sheets;
    }

    private static void collectStyleBlocks(UiNode n, List<Stylesheet> out) {
        if (n.tag().equals("style")) out.add(Stylesheet.parse(n.text()));
        for (UiNode c : n.children()) collectStyleBlocks(c, out);
    }

    private void rebuildEngine() {
        this.resolver = new StyleResolver(sheets);
        this.resolver.setInlineAssets(inlineAssets);
        this.anim = new AnimationEngine(name -> resolver.keyframes(name));
        this.anim.setCustomProperties(resolver.registered(), resolver::reexpand);   // @property(F10c)
        this.layoutEngine = new LayoutEngine(textMetrics, resolver, this::interpolate, this::widgetFor);
        this.layoutEngine.setImageSizer(imageSizer);
        this.layoutEngine.setDynState(state);              // :hover 같은 상태 규칙의 width/margin 등도 배치에 반영
        this.layoutEngine.setStyleAnimator((box, s) -> animationsEnabled ? animateLayout(box, s) : s);
    }

    /**
     * 레이아웃 단계의 전환·애니메이션. 엔진에는 그리기 단계와 같은 대상({@code :hover} 등 상태 규칙의 {@code transition}/{@code animation}
     * 까지 덧입힌 스타일)을 준다. 다르면 다시 배치할 때마다 엔진이 상태 규칙의 애니메이션을 지우거나 처음부터 다시 돌린다.
     * 돌려주는 스타일에는 움직인 레이아웃 속성만 반영한다(상태 규칙의 값은 그릴 때 덧입힌다).
     */
    private StyleMap animateLayout(LayoutBox box, StyleMap s) {
        StyleMap target = box.withDynTiming(s, state);
        StyleMap out = anim.applyLayout(box.node, target, animTime());
        if (out == target) return s;
        // 움직인 레이아웃 속성만 상자 스타일에 남긴다. --변수(@property)까지 남기면 그리기 패스가 그 값을 새 목표로 보고 전환을 다시 시작한다
        if (target == s && !registeredMoved(out, s)) return out;
        StyleMap r = s.copy();
        for (String k : dev.magyul.betteruiux.core.anim.Interpolator.LAYOUT) {
            String v = out.get(k);
            if (v != null && !v.equals(target.get(k))) r.put(k, v);
        }
        return r;
    }

    /** 레이아웃 패스가 등록 변수({@code @property}) 값을 움직였는가. */
    private boolean registeredMoved(StyleMap out, StyleMap s) {
        for (String name : resolver.registered().keySet()) {
            String v = out.get(name);
            if (v != null && !v.equals(s.get(name))) return true;
        }
        return false;
    }

    /** 레이아웃 속성(width, margin …)이 아직 움직이는 중이면 매 프레임 다시 배치한다. */
    private boolean layoutAnimating;

    private java.util.function.BinaryOperator<String> inlineAssets;

    /** 요소 속성의 이미지 주소를 스타일에 넣기 전에 바꾸는 함수(UI 팩의 상대 주소 풀기). 로더가 문서를 만든 직후, 배치 전에 정한다. */
    public void setInlineAssets(java.util.function.BinaryOperator<String> rewriter) {
        this.inlineAssets = rewriter;
        resolver.setInlineAssets(rewriter);
    }

    /**
     * 요소 속성에 적힌 자산 주소({@code <audio>}/{@code <video>} 의 {@code src}, {@code poster})를 이 문서 위치 기준으로 푼 값.
     * UI 팩 본 문서의 상대 경로는 스타일 계산과 같은 {@link #setInlineAssets} 함수로 {@code uipack://...} 로 바꾸고, 그 밖({@code file:},
     * 텍스처 id, https, 바인딩, 팩이 아닌 문서)은 그대로 돌려준다. 그리기({@code poster})와 백엔드 재생기(요소 찾기)가 늘 같은 주소를 보게 하는
     * 한 곳이다(다르면 재생기를 계속 다시 만든다). include·component 조각의 {@code src}·{@code poster} 는
     * 불러올 때 그 조각 파일 기준으로 이미 바뀌어 있다({@link dev.magyul.betteruiux.core.doc.source.PackAssets#absolutize}).
     */
    public String assetUrl(String value) {
        java.util.function.BinaryOperator<String> f = inlineAssets;
        return f == null || value == null || value.isBlank() ? value : f.apply("src", value);
    }

    private java.util.function.Function<String, int[]> imageSizer = src -> null;

    /**
     * 이미지의 원래 크기를 알려 주는 함수를 정한다(외부 이미지처럼 크기를 문서가 모를 때). width/height 가 auto 인 {@code <image>} 가 이 크기로 놓인다.
     * 아직 불러오는 중이면 null 을 돌려주고, 준비되면 {@link #requestRelayout()} 을 불러 다시 배치하게 한다.
     */
    public void setImageSizer(java.util.function.Function<String, int[]> sizer) {
        this.imageSizer = sizer == null ? src -> null : sizer;
        layoutEngine.setImageSizer(imageSizer);
        placeDirty = true;
    }

    /**
     * 텍스처의 원래 크기를 알려 주는 함수(그리기 전용: 배경 이미지의 크기/타일, {@code object-fit}, {@code border-image}).
     * {@link #setImageSizer} 와 달리 레이아웃에는 영향을 주지 않는다. 정하지 않으면 {@link #setImageSizer} 의 함수를 쓴다.
     */
    public void setTextureSizer(java.util.function.Function<String, int[]> sizer) {
        this.textureSizer = sizer;
        painter.setTextureSizer(sizer != null ? sizer : src -> imageSizer.apply(src));
    }

    private java.util.function.Function<String, int[]> textureSizer;

    /**
     * {@code <video>}/{@code <audio>} 재생을 맡는 쪽(백엔드). 문서는 재생을 모르고, 그리기 직전마다 {@link #frame} 을 부르고
     * {@code <video>} 를 그릴 때 요소별 텍스처 이름을 묻기만 한다(같은 영상을 둔 두 요소가 따로 재생/소리 조절되도록).
     */
    public interface MediaHost {
        /** 그리기 직전, 프레임마다(렌더 스레드, 문서 잠금 안). 재생 상태 갱신, 사라진 요소 정리. */
        void frame(UiDocument doc);

        /** 이 요소를 그릴 텍스처 이름. 그대로 {@code src} 를 쓰려면 {@code src} 를 돌려준다. */
        String texture(UiNode node, String src);

        /** 이 요소의 재생 상태(컨트롤 바, poster, 스크립트). 재생기가 아직 없으면 null. */
        default MediaState state(UiNode node) { return null; }

        /** 재생 조작: {@code "play"}, {@code "pause"}, {@code "seek"}(value = ms). 음소거/볼륨은 요소 속성으로 바꾼다. */
        default void control(UiNode node, String action, double value) { }
    }

    /**
     * 재생 상태.
     *
     * @param started  한 번이라도 재생했는가(poster 를 걷어 낸다)
     * @param hasFrame 보여 줄 영상 프레임이 올라가 있는가
     * @param durationMs 길이(모르면 0), positionMs 미디어 안의 위치
     */
    public record MediaState(boolean ready, boolean failed, boolean playing, boolean started, boolean ended, boolean hasFrame,
                             long positionMs, long durationMs, boolean muted, float volume, String error, float playbackRate) {
        /** 배속 1(예전 모양). */
        public MediaState(boolean ready, boolean failed, boolean playing, boolean started, boolean ended, boolean hasFrame,
                          long positionMs, long durationMs, boolean muted, float volume, String error) {
            this(ready, failed, playing, started, ended, hasFrame, positionMs, durationMs, muted, volume, error, 1f);
        }
    }

    private MediaHost mediaHost;

    public void setMediaHost(MediaHost host) {
        this.mediaHost = host;
        painter.setMediaTexture(host == null ? null : host::texture);
        painter.setMediaState(host == null ? null : host::state);
    }

    public MediaHost mediaHost() { return mediaHost; }

    /** 다음 프레임에 레이아웃을 다시 계산하게 한다(백그라운드에서 이미지가 준비되었을 때 등). 렌더 스레드에서 불러야 한다. */
    public void requestRelayout() { placeDirty = true; }

    /**
     * 구조·스타일은 그대로이고 내용의 크기만 달라졌다(바인딩 글자, 스크롤 위치, 이미지 크기): 다음 프레임에 스타일을 다시 해석하지 않고
     * 배치만 다시 한다. 속성/스타일/구조가 바뀌면 {@link #markDirty()}.
     */
    void markPlaceDirty() { placeDirty = true; }

    private boolean placeDirty;

    /** 폼 입력의 처음 값 {value, checked}(위젯을 처음 만들 때 기록한다): {@code <button type="reset">} 이 되돌린다. */
    private final Map<UiNode, String[]> formInitial = new java.util.WeakHashMap<>();

    private UiWidget widgetFor(UiNode node) {
        if (UiForms.INPUTS.contains(node.tag())) formInitial.putIfAbsent(node, new String[] {node.attr("value"), node.attr("checked")});
        if (BuiltinWidgets.has(node.tag())) {
            if (node.userData() instanceof UiWidget w) return w;
            UiWidget w = BuiltinWidgets.create(element(node), this, textMetrics);
            node.setUserData(w);
            return w;
        }
        return UiWidgets.has(node.tag()) ? UiWidgets.instance(element(node)) : null;
    }

    // ---- 백엔드 연결(클립보드, 글자 입력) ----

    public void setClipboardHandler(java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
        this.clipboardGet = get;
        this.clipboardSet = set;
    }

    public void setTextInputHandler(TextInputHandler h) { this.textInputHandler = h == null ? (a, x, y, w, ht) -> { } : h; }

    String clipboard() {
        String s = clipboardGet.get();
        return s == null ? "" : s;
    }

    void setClipboard(String s) { clipboardSet.accept(s); }

    /** 마지막으로 호스트에 알린 글 입력(IME) 상태. {@link #syncTextInput} 이 포커스 뒤의 readonly 변화를 맞출 때 견준다. */
    private boolean textInputOn;

    void textInput(boolean active, int x, int y, int w, int h) {
        textInputOn = active;
        textInputHandler.textInput(active, x, y, w, h);
    }

    /**
     * 포커스를 가진 글자 칸(textfield, textarea)이 글을 받는지({@link UiWidget#acceptsText}: {@code readonly} 가 아닌지)가 포커스 뒤에 바뀌었으면
     * (스크립트의 {@code removeAttribute('readonly')}, 바인딩 {@code readonly="{locked}"}) 호스트의 글 입력(SDL, IME)을 다시 맞춘다. 그릴 때마다 부른다.
     * 전에는 포커스가 바뀔 때만 정해, readonly 를 뗀 칸에는 글자(charTyped·IME)가 오지 않았고 readonly 를 붙인 칸에는 조합창이 남았다.
     */
    private void syncTextInput() {
        LayoutBox b = focusNode == null ? null : boxes.get(focusNode);
        if (b == null || !(b.widget instanceof BuiltinWidgets.TextField || b.widget instanceof MoreWidgets.TextArea)) return;
        boolean want = b.widget.acceptsText();
        if (want != textInputOn) textInput(want, b.x, b.y, b.w, b.h);
    }

    int viewHeight() { return viewH; }

    // ---- CSS 변수 ----

    /**
     * 문서 전체에서 쓰는 CSS 변수({@code --accent} 같은 이름, 접두사 {@code --} 는 생략해도 된다)를 바꾼다.
     * 스타일시트의 {@code var(--accent)} 를 쓰는 모든 요소에 다음 프레임부터 반영된다. {@code value} 가 null 이면 지운다.
     */
    public void setVariable(String name, String value) {
        element(root).setStyle(varName(name), value);
    }

    /** 루트에 지정된 CSS 변수 값(없으면 null). 레이아웃 전이면 null. */
    public String variable(String name) {
        return layout == null ? null : layout.style.get(varName(name));
    }

    private static String varName(String name) { return name.startsWith("--") ? name : "--" + name; }

    // ---- 기본 접근자 ----

    public UiNode root() { return root; }

    public LayoutBox layout() { return layout; }

    /** 로드/스타일/배경/실행 중 생긴 오류·경고의 메시지(문서는 정상 표시됨). 위치·스택까지는 {@link #diagnostics()}. */
    public List<String> warnings() {
        List<String> all = new ArrayList<>();
        for (Diagnostics.Entry e : diagnostics()) all.add(e.diagnostic().message());
        return all;
    }

    /** 지금 보일 오류/경고(로드 + 배경 + 실행 중). */
    public List<Diagnostics.Entry> diagnostics() {
        List<UiDiagnostic> extra = new ArrayList<>();
        for (String w : background.warnings()) extra.add(UiDiagnostic.warning(UiDiagnostic.Kind.CSS, w));
        return diagnostics.snapshot(clock.nowMillis(), extra);
    }

    private String sourcePath = "";
    private String sourceText;

    /** 이 문서를 읽은 파일 경로와 XML 텍스트(오류 화면의 위치·코드 프레임용, {@link UiDocumentLoader} 가 채운다). */
    public void setSource(String path, String xml) {
        this.sourcePath = path == null ? "" : path;
        this.sourceText = xml;
    }

    public String sourcePath() { return sourcePath; }

    private volatile Map<String, Object> openParams = Map.of();

    /** 이 화면을 연 쪽이 넘긴 값(서버의 {@code ServerSync.open(player, id, params)}). 없으면 비어 있다. 스크립트 {@code screen.params}. */
    public Map<String, Object> openParams() { return openParams; }

    public void setOpenParams(Map<String, Object> params) {
        this.openParams = params == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(params));
    }

    private java.util.List<dev.magyul.betteruiux.core.doc.source.UiSource> readSources = java.util.List.of();

    /** 이 문서를 읽으며 파일을 읽은 소스(자기 팩, include·스타일시트를 가져온 다른 팩). 핫리로드 감시에 쓴다. */
    public java.util.List<dev.magyul.betteruiux.core.doc.source.UiSource> readSources() { return readSources; }

    public void setReadSources(java.util.List<dev.magyul.betteruiux.core.doc.source.UiSource> sources) {
        this.readSources = sources == null ? java.util.List.of() : java.util.List.copyOf(sources);
    }

    /** 읽은 XML 텍스트(모르면 null). */
    public String sourceText() { return sourceText; }

    /** 오류 화면의 닫기/유지 상태를 다루는 진단 모음. */
    public Diagnostics diagnosticStore() { return diagnostics; }

    /** 지금 이 스레드에서 그리는 중인 문서(그리기 백엔드가 리소스 실패를 알릴 곳). */
    private static final ThreadLocal<UiDocument> PAINTING = new ThreadLocal<>();

    /**
     * 그리는 중에 리소스(이미지, 영상, 스프라이트, 아이템)를 쓸 수 없을 때 백엔드가 부른다: 지금 그리는 문서에 경고로 남긴다.
     * 매 프레임 불려도 한 항목(횟수는 그대로)이고, 더 이상 불리지 않으면 잠시 뒤 사라진다.
     */
    public static void reportResource(String message) {
        reportResource(UiDiagnostic.warning(UiDiagnostic.Kind.RESOURCE, message));
    }

    /** {@link #reportResource(String)} 와 같고, 진단을 직접 준다(파일 위치가 있는 셰이더 오류 등: 편집기가 그 파일에 표시한다). */
    public static void reportResource(UiDiagnostic diagnostic) {
        UiDocument d = PAINTING.get();
        if (d != null) d.diagnostics.touch(diagnostic, d.clock.nowMillis());
    }

    /** 실행 중 생긴 오류/경고를 남긴다(어느 스레드에서 불러도 된다). */
    public void report(UiDiagnostic d) { diagnostics.report(d, clock.nowMillis()); }

    /** 루트의 {@code use} 로 정해진 배경 레이어. {@link #layout} 이후 유효. */
    public ScreenBackground background() { return background; }

    /**
     * false 면 전환/@keyframes/Java 애니메이션을 적용하지 않고 스타일시트가 정한 최종 모양만 그린다.
     * 에디터는 편집 중 문서가 자주 다시 만들어지므로(드래그마다) 애니메이션이 매번 처음부터 재생되지 않게 끈다.
     */
    public void setAnimationsEnabled(boolean enabled) { this.animationsEnabled = enabled; }

    /** 애니메이션 시간원을 바꾼다(테스트용). */
    public void setClock(UiClock clock) { this.clock = clock == null ? UiClock.SYSTEM : clock; }

    public UiClock clock() { return clock; }

    /** 등록된 액션이 없을 때의 예비 핸들러. */
    public void setActionHandler(ActionHandler h) { this.actionHandler = h; }

    /** {@code close} 액션이나 {@link #close()} 가 호출됐을 때 실행할 동작(백엔드가 화면 닫기를 연결한다). */
    public void setOnClose(Runnable r) { this.onClose = r == null ? () -> { } : r; }

    public void close() { onClose.run(); }

    // ---- 닫힘 애니메이션(docs/close-anim-plan.md) ----

    /** 루트에 붙는 닫힘 표시 속성: {@code screen[closing] .panel { ... }}. */
    public static final String CLOSING_ATTR = "closing";
    /** 루트 속성: 기다릴 시간을 직접 정한다({@code 250ms}, {@code 0.3s}). {@code none}/{@code 0} 이면 닫힘 애니메이션을 끈다. */
    public static final String CLOSE_DELAY_ATTR = "close-delay";
    /** 자동으로 기다리는 시간의 상한(애니메이션이 아무리 길어도 이만큼 뒤에는 닫는다). */
    public static final long CLOSE_AUTO_MAX_MS = 2000;
    /** {@code close-delay} 의 상한. */
    public static final long CLOSE_DELAY_MAX_MS = 5000;
    /** 한 프레임도 못 그렸을 때(창 최소화) 상한에 더 기다리는 시간. */
    static final long CLOSE_GRACE_MS = 250;

    private boolean firstFramePainted;   // 한 번이라도 그렸는가(첫 프레임에 애니메이션 시계를 맞춘다)
    private Boolean closingRules;        // 스타일시트에 [closing 선택자가 있는가(처음 물을 때 계산)
    private long closingSince = -1;      // 닫힘을 시작한 애니메이션 시각(-1 이면 닫히는 중이 아니다)
    private long closingSinceReal;       // 그때의 실제 시각(그리기가 멈춰도 닫는 안전망)
    private long closingDeadline;        // 이 시각이 되면 닫는다(닫힘 상태로 그린 프레임마다 다시 계산)
    private boolean closingPainted;      // 닫힘 상태로 한 프레임 이상 그렸는가

    /**
     * 이 문서가 닫힘 애니메이션을 쓰는가: 루트에 유효한 {@code close-delay}(0 보다 큼)가 있거나, {@code none}/{@code 0} 이 아니면서
     * 어느 스타일시트 선택자에 {@code [closing} 이 있을 때.
     */
    public boolean wantsCloseAnimation() {
        String delay = root.attr(CLOSE_DELAY_ATTR);
        if (delay != null) {
            String d = delay.trim();
            if (d.equalsIgnoreCase("none") || d.equals("0")) return false;
            if (AnimationEngine.parseTime(d) > 0) return true;
            if (AnimationEngine.parseTime(d) == 0) return false;
        }
        if (closingRules == null) closingRules = hasClosingSelector();
        return closingRules;
    }

    private boolean hasClosingSelector() {
        for (Stylesheet s : sheets) {
            for (Stylesheet.Rule r : s.rules()) {
                if (r.selector().toString().contains("[" + CLOSING_ATTR)) return true;
            }
        }
        return false;
    }

    /** {@code close-delay} 로 정한 시간(밀리초, 상한 적용). 없거나 잘못됐으면 -1. */
    private long explicitCloseDelay() {
        double ms = AnimationEngine.parseTime(root.attr(CLOSE_DELAY_ATTR));
        return ms > 0 ? Math.min(CLOSE_DELAY_MAX_MS, (long) Math.ceil(ms)) : -1;
    }

    /**
     * 닫힘 애니메이션을 시작한다: 루트에 {@link #CLOSING_ATTR} 를 붙인다. 이 문서가 닫힘 애니메이션을 쓰지 않으면 아무것도 하지 않고 false.
     * 이미 닫히는 중이면 그대로 true.
     */
    public boolean beginClosing() {
        lock.lock();
        try {
            if (closingSince >= 0) return true;
            if (!wantsCloseAnimation()) return false;
            closingSince = animTime();
            closingSinceReal = clock.nowMillis();
            closingPainted = false;
            long fixed = explicitCloseDelay();
            closingDeadline = closingSince + (fixed > 0 ? fixed : CLOSE_AUTO_MAX_MS);
            element(root).setAttr(CLOSING_ATTR, "");
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** 닫힘을 멈추고 표시 속성을 뗀다(다른 화면으로 가서 화면이 지워졌다, 돌아올 때 닫히는 모양이 남지 않게). */
    public void cancelClosing() {
        lock.lock();
        try {
            if (closingSince < 0) return;
            closingSince = -1;
            closingPainted = false;
            element(root).setAttr(CLOSING_ATTR, null);
        } finally {
            lock.unlock();
        }
    }

    public boolean isClosing() { return closingSince >= 0; }

    /**
     * 이제 실제로 닫아도 되는가. 닫힘 상태로 한 프레임 이상 그렸고 그때 정한 마감 시각이 지났으면 true. 한 프레임도 못 그렸으면
     * 상한 + {@link #CLOSE_GRACE_MS} 뒤에 true(그리기가 멈춰도 화면이 남지 않게). 닫히는 중이 아니면 false.
     */
    public boolean closingDone() {
        if (closingSince < 0) return false;
        long fixed = explicitCloseDelay();
        if (clock.nowMillis() >= closingSinceReal + (fixed > 0 ? fixed : CLOSE_AUTO_MAX_MS) + CLOSE_GRACE_MS) return true;   // 그리기가 멈췄거나 아주 느리다
        return closingPainted && animTime() >= closingDeadline;
    }

    /** 닫힘 상태로 그린 프레임 뒤: 지금 도는 유한한 애니메이션이 끝나는 시각으로 마감을 다시 정한다(상한 적용). */
    private void updateClosingDeadline() {
        closingPainted = true;
        long fixed = explicitCloseDelay();
        if (fixed > 0) {
            closingDeadline = closingSince + fixed;
            return;
        }
        long end = animationsEnabled ? anim.latestEnd(animNow) : Long.MIN_VALUE;
        closingDeadline = Math.min(closingSince + CLOSE_AUTO_MAX_MS, Math.max(animNow, end));
    }

    /** 이 문서의 애니메이션 시계가 그린 프레임 사이에 셀 수 있는 최대 시간(ms). 0 이면 상한 없음(실제 시계). */
    public void setMaxFrameStep(long ms) { this.maxFrameStep = Math.max(0, ms); }

    /** 새로 만드는 문서의 {@link #setMaxFrameStep} 기본값. 게임 백엔드가 켠다(약 한 프레임). */
    public static void setDefaultMaxFrameStep(long ms) { defaultMaxFrameStep = Math.max(0, ms); }

    /** 지금의 애니메이션 시각: 마지막 프레임의 시각 + 그 뒤 흐른 실제 시간(상한까지). */
    private long animTime() {
        long real = clock.nowMillis();
        if (animReal == Long.MIN_VALUE) return real;
        long d = Math.max(0, real - animReal);
        if (maxFrameStep > 0) d = Math.min(d, maxFrameStep);
        return animNow + d;
    }

    /** 그리기 시작: 애니메이션 시계를 이 프레임으로 옮긴다. */
    private void advanceAnimClock() {
        long t = animTime();
        animNow = t;
        animReal = clock.nowMillis();
    }

    void markDirty() { dirty = true; }

    /** 스타일/레이아웃을 다음 프레임(또는 다음 강제 레이아웃)에 다시 계산하게 한다. */
    public void invalidate() { dirty = true; }

    /** 문서 락. 렌더 스레드 밖(스크립트 스레드)에서 문서를 읽고 쓸 때 잡는다. */
    public java.util.concurrent.locks.ReentrantLock lock() { return lock; }

    /** 스크립트 작업이 실행 중인지 알린다. 끝나면 쌓인 입력은 다음 렌더 스레드 호출에서 처리된다. */
    public void setScriptBusy(boolean busy) { this.scriptBusy = busy; }

    private volatile Runnable frameListener;

    /** 문서 트리/속성 변경을 받는 곳(스크립트의 MutationObserver). 변경한 스레드에서, 문서 락을 잡은 채로 불린다. */
    public interface MutationListener {
        void attribute(UiNode node, String name, String oldValue);

        /** added/removed 중 하나는 null 이다. 텍스트 노드일 수도 있다. */
        void childList(UiNode parent, UiNode added, UiNode removed);

        /** 텍스트 노드의 글자가 바뀌었다. */
        default void characterData(UiNode text, String oldValue) { }
    }

    private volatile MutationListener mutationListener;

    public void setMutationListener(MutationListener l) { this.mutationListener = l; }

    void notifyAttribute(UiNode n, String name, String oldValue) {
        MutationListener l = mutationListener;
        if (l != null) l.attribute(n, name, oldValue);
    }

    void notifyChild(UiNode parent, UiNode added, UiNode removed) {
        MutationListener l = mutationListener;
        if (l != null && parent != null) l.childList(parent, added, removed);
    }

    // ---- 노드 단위 변경(텍스트 노드 포함) ----

    /**
     * {@code child}(요소 또는 텍스트 노드)를 {@code parent} 의 {@code ref}(자식 노드, null 이면 맨 뒤) 앞에 넣는다. 다른 곳에 있던 노드는 옮겨진다.
     * @throws IllegalArgumentException 순환 구조, 텍스트 노드 아래에 넣기, ref 가 parent 의 자식이 아님
     */
    public void insertNode(UiNode parent, UiNode child, UiNode ref) {
        lock.lock();
        try {
            if (ref == child) return;
            UiNode oldParent = child.parent();
            parent.insertBefore(child, ref);
            if (oldParent == null && attrBindings != null) attrBindings.scan(child);   // 새로 들어온 노드의 class:/style:/{=경로}
            markDirty();
            if (oldParent != null) notifyChild(oldParent, null, child);
            notifyChild(parent, child, null);
        } finally {
            lock.unlock();
        }
    }

    /** 노드(요소 또는 텍스트)를 부모에서 떼어낸다. */
    public void removeNode(UiNode n) {
        lock.lock();
        try {
            UiNode p = n.parent();
            if (p == null) return;
            n.detach();
            markDirty();
            notifyChild(p, null, n);
        } finally {
            lock.unlock();
        }
    }

    /** 텍스트 노드의 글자를 바꾼다(그 글자를 보여 주는 요소는 다음 레이아웃에 반영된다). */
    public void setTextData(UiNode text, String data) {
        if (!text.isText()) throw new IllegalArgumentException("not a text node");
        lock.lock();
        try {
            String old = text.text();
            String v = data == null ? "" : data;
            if (old.equals(v)) return;
            text.setText(v);
            if (text.parent() != null) markDirty();
            MutationListener l = mutationListener;
            if (l != null) l.characterData(text, old);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 스크립트 DOM 이벤트를 받는 곳(스크립트 호스트가 등록한다). 렌더 스레드에서 불린다.
     * 기본 동작이 있는 취소 가능한 이벤트에 passive 가 아닌 리스너가 있으면, 문서는 기본 동작을 바로 하지 않고 보류한다:
     * 스크립트가 {@code await event.cancel()} 로 막거나, 디스패치가 끝나거나(settle), 기한이 지나면 {@link #pumpDefaults} 가 처리한다.
     */
    public interface ScriptEvents {
        /** target 에서 루트까지의 경로(또는 document)에 이 종류의 리스너가 있는지. */
        boolean wants(String type, UiNode target);

        /**
         * target 에서 뿌리 바로 아래까지의 요소에 이 종류의 리스너가 있는지(뿌리·document·window 의 리스너는 세지 않는다, {@link #pressTargetAt}).
         * 기본은 {@link #wants}(넓게 본다).
         */
        default boolean wantsOnElement(String type, UiNode target) { return wants(type, target); }

        /** 경로에 passive 가 아닌 리스너가 있는지(기본 동작을 보류할지). */
        boolean holds(String type, UiNode target);

        /** 보류할 기본 동작의 번호를 새로 받는다(1 이상). */
        int reserve();

        /** 이벤트를 스크립트로 보낸다. @param eventId 보류한 기본 동작의 번호(없으면 0) */
        void dispatch(String type, UiNode target, Map<String, Object> fields, int eventId);

        /** 보류한 기본 동작을 어떻게 할지: 0 = 아직 기다린다, 1 = 실행, 2 = 버린다(취소됨). expired 면 기다리지 않는다. */
        int resolve(int eventId, boolean expired);

        /** 스크립트의 init(최상위 코드)이 끝났는가. 그 전에는 리스너가 아직 없으므로 재생 이벤트를 문서가 모아 둔다. */
        default boolean ready() { return true; }
    }

    private static final int MAX_PENDING_MEDIA_EVENTS = 256;
    private final java.util.ArrayDeque<Object[]> pendingMediaEvents = new java.util.ArrayDeque<>();
    /** 스크립트 런타임을 준비하는 중(아직 {@link ScriptEvents} 가 없다): 재생 이벤트를 모아 둔다. */
    private volatile boolean scriptsPending;

    /**
     * 이 문서에 스크립트가 붙을 예정이다(런타임을 백그라운드에서 준비하는 동안). true 인 동안 재생 이벤트를 모아 두었다가 init 뒤에 보낸다.
     * 붙이지 못하게 되면 false 로 되돌린다(모아 둔 이벤트는 버린다: 받을 리스너가 없다). 렌더 스레드에서.
     */
    public void setScriptsPending(boolean pending) {
        scriptsPending = pending;
        if (!pending && scriptEvents == null) pendingMediaEvents.clear();
    }

    /** 스크립트 init 이 끝났다(렌더 스레드): 그동안 모아 둔 재생 이벤트를 순서대로 보낸다. */
    public void flushMediaEvents() {
        scriptsPending = false;
        while (!pendingMediaEvents.isEmpty()) {
            Object[] e = pendingMediaEvents.poll();
            fireMediaEvent((UiNode) e[0], (String) e[1]);
        }
    }

    private record Deferred(int id, Runnable action, long deadline) {}

    private volatile ScriptEvents scriptEvents;
    private final java.util.ArrayDeque<Deferred> defaults = new java.util.ArrayDeque<>();
    private long defaultHoldMillis = 250;

    public void setScriptEvents(ScriptEvents events) { this.scriptEvents = events; }

    /** 기본 동작을 스크립트 응답을 위해 보류하는 최대 시간(ms). */
    public void setDefaultHoldMillis(long ms) { this.defaultHoldMillis = Math.max(0, ms); }

    /**
     * {@code <audio>}/{@code <video>} 의 재생 이벤트({@code play pause ended timeupdate loadedmetadata canplay seeked volumechange ratechange error})를
     * 스크립트에 보낸다. HTML 처럼 버블링하지 않고 취소할 수 없다. 렌더 스레드에서(재생기가) 부른다. 리스너가 없으면 아무것도 하지 않는다.
     */
    /**
     * {@code items} 로 채운 칸을 눌렀다(F10g-3): Java 처리기에 {@link UiEvent.Type#SLOT_CLICK}, 스크립트에 {@code slotclick}
     * ({@code index, button, shift, item, carried}, 버블링, 취소할 수 있다)을 보낸다. 게임 인벤토리는 바뀌지 않는다: 처리기는
     * {@link UiEvent#setItem}·{@link UiEvent#setCarried}(스크립트 {@code e.setItem}·{@code e.setCarried})로 칸과 문서의 가상 커서를 고친다(F11e).
     * 렌더 스레드에서.
     *
     * @param item 그 칸의 값(목록의 원소 그대로, 빈 칸이면 null)
     * @param def  기본 동작({@code pickup="true"} 의 집기·놓기, 없으면 null). Java 처리기나 스크립트가 {@code preventDefault()} 하면 돌지 않는다
     */
    public void fireSlotClick(UiNode target, int index, int button, Object item, Runnable def) { fireSlotClick(target, index, button, item, 1, def); }

    /**
     * {@link #fireSlotClick(UiNode, int, int, Object, Runnable)} 에 누른 횟수를 붙여서(F12b): 같은 칸을 250ms 안에 다시 누르면 {@code detail} 2
     * (스크립트 {@code e.detail}, Java {@link UiEvent#detail()}).
     */
    public void fireSlotClick(UiNode target, int index, int button, Object item, int detail, Runnable def) {
        if (!handlers.isEmpty()) {
            UiEvent ev = new UiEvent(UiEvent.Type.SLOT_CLICK, element(target), mouseX, mouseY, button);
            ev.setSlot(index, modShift);
            ev.setSlotItem(item);
            ev.setDetail(detail);
            dispatch(ev, target);
            if (ev.isDefaultPrevented()) def = null;
        }
        if (scriptEvents == null) {
            perform(def);
            return;
        }
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("index", index);
        f.put("button", button);
        f.put("shift", modShift);
        f.put("item", item);
        f.put("detail", detail);
        fire("slotclick", target, f, true, def);
    }

    /**
     * {@code pickup="true"} 칸에서 아이템을 든 채 여러 칸을 끌고 뗐다(F12b, D44): Java 처리기에 {@link UiEvent.Type#SLOT_DRAG}, 스크립트에
     * {@code slotdrag}({@code indices}, {@code button}, {@code carried}, 버블링, 취소할 수 있다)를 보낸다. 취소하지 않으면 {@code def}(나누기)가 돈다.
     * 렌더 스레드에서.
     *
     * @param indices 끈 칸들({@code items} 목록의 번호, 끈 순서)
     */
    public void fireSlotDrag(UiNode target, int[] indices, int button, Runnable def) {
        if (!handlers.isEmpty()) {
            UiEvent ev = new UiEvent(UiEvent.Type.SLOT_DRAG, element(target), mouseX, mouseY, button);
            ev.setSlots(indices);
            dispatch(ev, target);
            if (ev.isDefaultPrevented()) def = null;
        }
        if (scriptEvents == null) {
            perform(def);
            return;
        }
        Map<String, Object> f = new LinkedHashMap<>();
        List<Object> list = new ArrayList<>();
        for (int i : indices) list.add(i);
        f.put("indices", list);
        f.put("button", button);
        fire("slotdrag", target, f, true, def);
    }

    /** {@link #fireSlotClick(UiNode, int, int, Object, Runnable)} 에 기본 동작 없이. */
    public void fireSlotClick(UiNode target, int index, int button, Object item) { fireSlotClick(target, index, button, item, null); }

    // ---- 데이터 칸의 가상 커서(F11e, D36) ----

    private Object slotCursor;

    private volatile java.util.function.Supplier<java.util.Optional<dev.magyul.betteruiux.core.script.WorldData>> worldData = java.util.Optional::empty;

    /**
     * 이 문서의 월드 저장소(F12a): 스크립트 {@code worldStorage} 와 같은 파일(문서가 온 팩 기준). 월드 밖(타이틀 화면 등)이거나
     * 게임이 아직 자리를 정해 주지 않은 문서면 빈 값. 월드를 오갈 때마다 다시 불러 쓴다.
     */
    public java.util.Optional<dev.magyul.betteruiux.core.script.WorldData> worldData() {
        var v = worldData.get();
        return v == null ? java.util.Optional.empty() : v;
    }

    /** 백엔드가 문서를 열 때 정한다: 지금 월드의 이 문서 저장소를 돌려주는 함수. */
    public void setWorldDataSource(java.util.function.Supplier<java.util.Optional<dev.magyul.betteruiux.core.script.WorldData>> source) {
        this.worldData = source == null ? java.util.Optional::empty : source;
    }

    /**
     * 문서의 가상 커서에 든 아이템: {@code items} 칸끼리 집고 놓을 때 쓰는, 게임 인벤토리와 상관없는 값(아이템 id 글자, {@code {id, count, …}} 맵,
     * {@code ItemStack}). 없으면 null. 화면이 닫히면 비운다. 어느 스레드에서나.
     */
    public Object slotCursor() {
        lock.lock();
        try {
            return slotCursor;
        } finally {
            lock.unlock();
        }
    }

    /** 가상 커서의 아이템을 바꾼다(null·빈 글자면 비운다). 어느 스레드에서나. */
    public void setSlotCursor(Object item) {
        lock.lock();
        try {
            slotCursor = item == null || "".equals(item) ? null : item;
        } finally {
            lock.unlock();
        }
    }

    /**
     * {@code items} 로 채운 칸 {@code node} 의 목록에서 {@code index} 번 값을 바꾼다. 목록보다 뒤면 빈 칸(null)으로 늘린다(최대 1024 칸).
     * 스크립트 데이터 경로면 그 자리를 바꾼 새 목록으로({@link #writePath}), Java 바인딩이 바꿀 수 있는 {@code List} 를 주면 제자리에서 고친다.
     * 어느 스레드에서나.
     *
     * @return 썼으면 true(바인딩 식이 아니거나, 계산한 값이거나, 바꿀 수 없는 Java 목록이면 false)
     */
    @SuppressWarnings("unchecked")
    public boolean setSlotItem(UiNode node, int index, Object item) {
        if (node == null || index < 0 || index >= 1024) return false;
        String raw = node.attr("items");
        if (raw == null) return false;
        raw = raw.trim();
        String expr = (raw.startsWith("{") && raw.endsWith("}") ? raw.substring(1, raw.length() - 1) : raw).trim();
        if (expr.isEmpty() || expr.contains(":") || !SLOT_PATH.matcher(expr).matches()) return false;
        Object value = "".equals(item) ? null : item;
        lock.lock();
        try {
            Object now = evaluate(expr);
            List<Object> copy = new ArrayList<>();
            if (now instanceof List<?> l) copy.addAll(l);
            else if (now instanceof Object[] a) copy.addAll(java.util.Arrays.asList(a));
            else if (now != null && !"".equals(now)) copy.add(now);
            while (copy.size() <= index) copy.add(null);
            copy.set(index, value);
            if (writePath(expr, java.util.Collections.unmodifiableList(copy))) return true;
            Object java = javaBindingValue(expr);                          // Java 바인딩이 준 바꿀 수 있는 목록: 제자리에서
            if (java instanceof List<?> l) {
                try {
                    List<Object> live = (List<Object>) l;
                    while (live.size() <= index) live.add(null);
                    live.set(index, value);
                    pathCache.clear();
                    placeDirty = true;
                    dataVersion++;
                    return true;
                } catch (UnsupportedOperationException | ClassCastException e) {
                    return false;
                }
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    /** 경로를 덮는 Java 바인딩의 지금 값(공급자를 바로 부른다, 없으면 null). */
    private Object javaBindingValue(String path) {
        for (int dot = path.length(); dot > 0; dot = path.lastIndexOf('.', dot - 1)) {
            Supplier<?> sup = bindings.get(path.substring(0, dot));
            if (sup == null) continue;
            Object base;
            try {
                base = sup.get();
            } catch (RuntimeException e) {
                return null;
            }
            if (sup instanceof JsonBinding jb) base = jb.parsed(base);
            Object v = dot == path.length() ? base : walk(base, path.substring(dot + 1));
            return v == MISSING ? null : v;
        }
        return null;
    }

    /** {@link #setSlotItem} 이 쓸 수 있는 {@code items} 식: 이름과 점·숫자 경로만(계산식은 아니다). */
    private static final java.util.regex.Pattern SLOT_PATH = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_\\-]*(\\.[A-Za-z0-9_\\-]+)*");

    // ---- 영상 전체 화면(F10g-1) ----

    private UiNode fullscreenNode;
    private LayoutBox fullscreenPress;

    /** 지금 전체 화면인 {@code <video>}(없으면 null). */
    public UiNode fullscreenNode() { return fullscreenNode; }

    /**
     * {@code <video>} 를 화면 전체로 그린다(문서 맨 위, 검은 바탕, 비율 유지, 아래에 컨트롤 바). 이 동안 입력은 그 영상의 컨트롤이 받고 Esc 는 전체 화면만 끝낸다.
     * {@code fullscreenchange} 이벤트가 그 요소에 간다. 렌더 스레드에서.
     */
    public void requestFullscreen(UiNode video) {
        if (video == null || !"video".equals(video.tag()) || fullscreenNode == video) return;
        UiNode old = fullscreenNode;
        fullscreenNode = video;
        fullscreenPress = null;
        if (old != null) fireMediaEvent(old, "fullscreenchange");
        fireMediaEvent(video, "fullscreenchange");
    }

    public void exitFullscreen() {
        UiNode old = fullscreenNode;
        if (old == null) return;
        fullscreenNode = null;
        fullscreenPress = null;
        fireMediaEvent(old, "fullscreenchange");
    }

    public void toggleFullscreen(UiNode video) {
        if (fullscreenNode == video) exitFullscreen();
        else requestFullscreen(video);
    }

    /** 전체 화면 영상의 상자(위젯이 컨트롤 바). 요소가 사라졌으면 전체 화면을 끝내고 null. */
    private LayoutBox fullscreenBox() {
        if (fullscreenNode == null) return null;
        LayoutBox b = boxes.get(fullscreenNode);
        if (b == null || !(b.widget instanceof BuiltinWidgets.MediaControls)) {
            exitFullscreen();
            return null;
        }
        return b;
    }

    private void paintFullscreen(UiGfx gfx) {
        LayoutBox b = fullscreenBox();
        if (b == null) return;
        painter.paintFullscreenVideo(b, gfx, viewW, viewH);
        boolean hovered = mouseY >= viewH * 2 / 3;                       // 아래쪽에 마우스가 있으면 막대를 보인다
        ((BuiltinWidgets.MediaControls) b.widget).paintFullscreenBar(gfx, viewW, viewH,
                new UiWidget.Frame(mouseX, mouseY, hovered, frameNow, element(fullscreenNode)));
    }

    public void fireMediaEvent(UiNode target, String type) {
        ScriptEvents se = scriptEvents;
        if (se == null ? scriptsPending : !se.ready()) {               // 스크립트가 아직 리스너를 달기 전(파일이 금방 열리면 흔하다): 모아 두었다 init 뒤에
            if (pendingMediaEvents.size() >= MAX_PENDING_MEDIA_EVENTS) pendingMediaEvents.poll();
            pendingMediaEvents.add(new Object[] {target, type});
            return;
        }
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("bubbles", false);
        fire(type, target, f, false, null);
    }

    /**
     * 스크립트에 DOM 이벤트를 보낸다. 기본 동작(def)은 보류하지 않으면 바로(앞에 보류된 것이 있으면 그 뒤에) 실행한다.
     *
     * @return 스크립트에 보냈으면 true
     */
    private boolean fire(String type, UiNode target, Map<String, Object> fields, boolean cancelable, Runnable def) {
        ScriptEvents se = scriptEvents;
        if (se == null || target == null || !se.wants(type, target)) {
            perform(def);
            return false;
        }
        boolean hold = cancelable && def != null && se.holds(type, target);
        int id = 0;
        if (hold) {
            id = se.reserve();
            defaults.add(new Deferred(id, def, clock.nowMillis() + defaultHoldMillis));
        } else {
            perform(def);
        }
        fields.put("cancelable", cancelable);
        se.dispatch(type, target, fields, id);
        if (hold) pumpDefaults();
        return true;
    }

    /** 기본 동작을 실행한다. 앞에 보류된 기본 동작이 있으면 순서를 지키려고 그 뒤에 줄을 세운다. */
    private void perform(Runnable def) {
        if (def == null) return;
        if (defaults.isEmpty()) def.run();
        else defaults.add(new Deferred(0, def, 0));
    }

    /** 보류된 기본 동작을 앞에서부터 처리한다(스크립트가 답했거나 기한이 지난 것). 렌더 스레드에서 부를 것. */
    public void pumpDefaults() {
        lock.lock();
        try {
            if (scriptBusy) return;
            ScriptEvents se = scriptEvents;
            long now = clock.nowMillis();
            while (!defaults.isEmpty()) {
                Deferred d = defaults.peek();
                if (d.id() != 0) {
                    int r = se == null ? 1 : se.resolve(d.id(), now >= d.deadline());
                    if (r == 0) break;
                    defaults.poll();
                    if (r == 1) runDefault(d.action());
                } else {
                    defaults.poll();
                    runDefault(d.action());
                }
            }
        } finally {
            lock.unlock();
        }
    }

    /** 보류 중인 기본 동작이 있는지. */
    public boolean hasPendingDefaults() { return !defaults.isEmpty(); }

    private void runDefault(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            reportHandlerError("default", e);
        }
        applyDirty();
    }

    /** 이벤트 필드(좌표, 버튼, 수정키). */
    private Map<String, Object> pointerFields(UiNode target, int x, int y, int button, int buttons) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("clientX", x);
        m.put("clientY", y);
        LayoutBox b = target == null ? null : boxes.get(target);
        m.put("offsetX", b == null ? 0 : x - b.x);
        m.put("offsetY", b == null ? 0 : y - b.y);
        m.put("button", button);
        m.put("buttons", buttons);
        m.put("pointerType", "mouse");
        modifierFields(m);
        return m;
    }

    private void modifierFields(Map<String, Object> m) {
        m.put("shiftKey", modShift);
        m.put("ctrlKey", modCtrl);
        m.put("altKey", modAlt);
        m.put("metaKey", modMeta);
    }

    private boolean modShift, modCtrl, modAlt, modMeta;

    /** 마지막 입력에서 Shift 를 누르고 있었는가(데이터 칸의 기본 동작이 Shift 누르기를 건너뛰는 데 쓴다). */
    public boolean modShift() { return modShift; }
    /** 마지막 누름 순간의 Shift. 누름의 기본 동작은 스크립트가 붙잡는 동안 늦게 돌 수 있고, 그 사이 키 이벤트가 {@code modShift} 를 바꾼다. */
    private boolean pressShift;
    private int buttonsDown;

    /** 마지막 누름 순간에 Shift 가 눌려 있었는가(위젯 누름에서 읽는다. 팩 화면의 칸 Shift+클릭, F10e-6). */
    public boolean pressShift() { return pressShift; }
    private UiNode lastClickNode;
    private long lastClickAt;
    private int lastMoveX = Integer.MIN_VALUE, lastMoveY = Integer.MIN_VALUE;

    /** 백엔드가 알려 주는 수정키 상태(포인터 이벤트의 shiftKey 등). */
    public void setModifiers(boolean shift, boolean ctrl, boolean alt, boolean meta) {
        modShift = shift;
        modCtrl = ctrl;
        modAlt = alt;
        modMeta = meta;
    }

    /** 그릴 때마다(프레임 끝) 불릴 콜백(스크립트의 requestAnimationFrame). null 이면 해제. */
    public void setFrameListener(Runnable r) { this.frameListener = r; }

    public boolean scriptBusy() { return scriptBusy; }

    /** {@link #hasRecentUserInput()} 가 실제 입력을 "방금" 으로 보는 시간(브라우저의 일시적 사용자 활성화와 같은 5초). */
    public static final long USER_INPUT_MILLIS = 5_000;

    /**
     * 이 문서가 {@value #USER_INPUT_MILLIS}ms 안에 실제 사용자 입력을 받았는지. 세는 것: 마우스 누르기, 이 문서에서 누른 버튼의 떼기,
     * 이 문서가 한 번 뗌을 본 키의 누르기. 다른 곳에서 누른 버튼의 떼기, 화면이 열리기 전부터 누르던 키의 자동 반복, 글자 입력
     * (앞선 키 누르기가 이미 셈), 마우스 이동·끌기·스크롤은 치지 않고, 스크립트가 만든 이벤트({@code el.click()} 등)는 이 진입점을 지나지 않는다.
     * HUD 문서는 HUD 마우스 키를 누른 채 누를 때만 마우스 입력을 받고(키보드는 받지 않는다) 그 누름을 받은 문서만 true 가 된다({@link #mousePressedLayered}). 모듈이 사용자 동작에만 허락할 일(인벤토리 바꾸기 등)을 가를 때 쓴다. 아무 스레드에서나.
     */
    public boolean hasRecentUserInput() {
        long at = userInputAt;
        return at != 0 && System.nanoTime() - at <= USER_INPUT_MILLIS * 1_000_000L;
    }

    /** 렌더 스레드의 실제 입력 진입점이 부른다(스크립트가 바빠 입력이 큐에 들어가도 누른 때를 적는다). */
    private void markUserInput() {
        long now = System.nanoTime();
        userInputAt = now == 0 ? 1 : now;
    }

    /** 키를 가르는 이름: 물리 키 코드, 없으면 UiKey 이름. */
    private static String keyCode(UiKey key, UiKeyInfo info) {
        String code = info != null ? info.code() : null;
        return code != null && !code.isEmpty() ? code : String.valueOf(key);
    }

    /**
     * 지금 바로 스타일/레이아웃을 다시 계산한다(스크립트의 getBoundingClientRect 같은 강제 레이아웃). 화면 크기를 아직 모르면 아무 일도 없다.
     * 문서 락을 잡은 채로 부를 것.
     */
    public void forceLayout() {
        if (viewW <= 0) return;
        if (dirty || layout == null) relayout();
        else if (placeDirty) replace();
    }

    /** 화면 크기(GUI 픽셀). 레이아웃 전이면 0. */
    public int viewWidth() { return viewW; }

    /** 다시 레이아웃해야 하는지(속성/스타일이 바뀌었거나 아직 레이아웃 전). */
    public boolean layoutPending() { return viewW > 0 && (dirty || placeDirty || layout == null); }

    /** 렌더 스레드의 입력/그리기 진입점: 스크립트 작업 중이면 입력을 큐에 넣고, 아니면 쌓인 입력부터 처리한 뒤 실행한다. */
    private boolean input(java.util.function.BooleanSupplier action) {
        if (scriptBusy) {
            deferredInput.add(action::getAsBoolean);
            return true;
        }
        lock.lock();
        try {
            drainInput();
            pumpDefaults();
            return action.getAsBoolean();
        } finally {
            lock.unlock();
        }
    }

    private void drainInput() {
        for (Runnable r; !scriptBusy && (r = deferredInput.poll()) != null; ) r.run();
    }

    private void addRuntimeWarning(String w) {
        report(UiDiagnostic.warning(UiDiagnostic.Kind.RUNTIME, w));   // 스크립트 스레드에서도 경고를 남긴다
    }

    private void reportHandlerError(String type, RuntimeException e) {
        report(UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.doc.handler_error", type, e)).withStack(UiDiagnostic.javaStack(e, 16)));
    }

    /** 레이아웃/그리기 중 예외: 렌더 루프로 올려 보내지 않고 오류로 남긴다(같은 예외가 매 프레임 나도 횟수만 는다). */
    private void reportCrash(String phase, RuntimeException e) {
        report(UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, I18n.tr("better_uiux.doc.crash", phase, e)).withStack(UiDiagnostic.javaStack(e, 16)));
    }

    /** 실행 중 생긴 경고를 문서 경고 목록(오류 오버레이)에 추가한다. */
    public void warn(String message) { addRuntimeWarning(message); }

    private java.util.function.BiConsumer<UiElement, String> scriptDispatcher;

    /** {@code onClick="script:fn"} 처럼 {@code script:} 로 시작하는 액션을 받을 곳(스크립트 호스트가 등록한다). */
    public void setScriptDispatcher(java.util.function.BiConsumer<UiElement, String> d) { this.scriptDispatcher = d; }

    private java.util.function.BiConsumer<UiElement, String> serverDispatcher;

    /** {@code onClick="server:액션"} 처럼 {@code server:} 로 시작하는 액션을 받을 곳(서버가 연 화면에만 등록된다). */
    public void setServerDispatcher(java.util.function.BiConsumer<UiElement, String> d) { this.serverDispatcher = d; }

    private volatile boolean serverUi;

    /** 백엔드 전용: 서버가 연 화면의 문서로 표시한다(되돌릴 수 없다). 그런 문서에서는 서버에 허락한 액션만 불린다({@link UiActions}). */
    public void markServerUi() { this.serverUi = true; }

    /** 서버가 연 화면의 문서인가. */
    public boolean isServerUi() { return serverUi; }

    // ---- 바인딩: 텍스트의 {이름} 을 값으로 치환 ----

    /** {@code {이름}} 에 쓸 값을 공급한다. 값이 바뀌면 다음 프레임에 자동으로 다시 레이아웃된다. */
    public void bind(String name, Supplier<?> value) {
        bindings.put(name, value);
        placeDirty = true;
    }

    /** 상수 값 바인딩. */
    public void set(String name, Object value) { bind(name, () -> value); }

    /**
     * {@link #bind} 와 같고, 값이 JSON 배열·객체 모양의 글자({@code [..]}, {@code {..}})면 풀어서 경로({@code {name.0.x}})와
     * {@code <for each="name">} 에 쓸 수 있게 한다. 보이는 글자({@code {name}})는 받은 글자 그대로다. 서버 값({@code {server.키}})이 쓴다.
     */
    public void bindJson(String name, Supplier<?> value) { bind(name, new JsonBinding(value)); }

    /** {@link #bindJson} 의 공급자: 같은 글자는 다시 풀지 않는다. */
    private static final class JsonBinding implements Supplier<Object> {
        private final Supplier<?> source;
        private String lastText;
        private Object lastParsed;

        JsonBinding(Supplier<?> source) { this.source = source; }

        @Override public Object get() { return source.get(); }

        /** 풀린 값(JSON 이 아니면 받은 값 그대로). */
        Object parsed(Object v) {
            if (!(v instanceof String s)) return v;
            String t = s.trim();
            if (!(t.startsWith("[") && t.endsWith("]") || t.startsWith("{") && t.endsWith("}"))) return v;
            if (!t.equals(lastText)) {
                lastText = t;
                try {
                    lastParsed = dev.magyul.betteruiux.core.script.Json.parse(t);
                } catch (IllegalArgumentException e) {
                    lastParsed = v;
                }
            }
            return lastParsed;
        }
    }

    /**
     * 같은 이름의 바인딩이 없을 때만 {@link #bind} 한다(문서가 열린 뒤 등록된 데이터 소스: 모드 훅이 붙인 같은 이름은 그대로 둔다).
     * 렌더 스레드에서 부른다. 스크립트 스레드가 바인딩을 읽으므로 락을 잡는다.
     */
    void bindIfAbsent(String name, Supplier<?> value) {
        lock.lock();
        try {
            if (bindings.containsKey(name)) return;
            bindings.put(name, value);
            pathCache.clear();                                    // 없던 이름으로 풀어 둔 경로를 다시 찾는다
            placeDirty = true;
            dataVersion++;
        } finally {
            lock.unlock();
        }
    }

    public void unbind(String name) {
        bindings.remove(name);
        bindingValues.remove(name);
        bindingRaw.remove(name);
        pathCache.clear();
        placeDirty = true;
        dataVersion++;
    }

    private void refreshBindings() {
        refreshLang();
        for (Map.Entry<String, Supplier<?>> e : bindings.entrySet()) {
            String v;
            Object raw;
            try {
                raw = e.getValue().get();
                v = String.valueOf(raw);
                if (e.getValue() instanceof JsonBinding jb) raw = jb.parsed(raw);   // 글자는 받은 그대로, 경로는 풀린 값으로
            } catch (RuntimeException ex) {
                raw = v = "?";
                addRuntimeWarning(I18n.tr("better_uiux.doc.binding_error", e.getKey(), ex));
            }
            bindingRaw.put(e.getKey(), raw);
            if (!v.equals(bindingValues.put(e.getKey(), v))) {   // 글자만 달라진다: 스타일 해석은 그대로 쓴다
                placeDirty = true;
                pathCache.clear();                                // 글자로 비교하므로 제자리에서 고친 목록도 바뀐 것으로 본다
                dataVersion++;
            }
        }
        if (directives != null) {
            try {
                directives.update(dataVersion);                   // 값이 바뀌었으면 <for>/<if> 를 다시 펼친다(구조가 바뀌면 markDirty)
            } catch (RuntimeException ex) {
                reportCrash("directives", ex);
            }
        }
        if (attrBindings != null) {
            try {
                attrBindings.update(dataVersion);                 // class:이름, style:속성, 양방향 {=경로} 의 실제 속성
            } catch (RuntimeException ex) {
                reportCrash("bindings", ex);
            }
        }
    }

    /** 속성이 바뀌었다({@link UiElement#setAttr}): 양방향 바인딩이면 값을 데이터로 돌려 쓴다. */
    void attributeWritten(UiNode n, String name, String value) {
        if (attrBindings != null) attrBindings.written(n, name, value);
    }

    UiNode rootNode() { return root; }

    /** 문서 트리를 바꾸는 쪽({@link UiDirectives})이 쓰는 경고. */
    void directiveWarning(UiNode at, String message) {
        UiDiagnostic d = UiDiagnostic.warning(UiDiagnostic.Kind.XML, message);
        if (at != null && at.sourceLine() > 0) d = d.at(dev.magyul.betteruiux.core.diag.SourcePos.of(at.sourceFile() != null ? at.sourceFile() : sourcePath, at.sourceLine()));
        report(d);
    }

    // ---- 별칭(<for> 블록) ----

    /** 별칭이 가리키는 경로. */
    record AliasPath(String path) {}

    void setAlias(String name, Object target) {
        Object old = aliases.put(name, target);
        if (!java.util.Objects.equals(old, target)) aliasChanged();
    }

    void removeAlias(String name) {
        if (aliases.remove(name) != null) aliasChanged();
    }

    private void aliasChanged() {
        pathCache.clear();
        placeDirty = true;
    }

    // ---- 스크립트 데이터: document.data ----

    /** 데이터 이름: 바인딩 이름과 같은 글자, 128자까지. */
    public static final java.util.regex.Pattern DATA_NAME = java.util.regex.Pattern.compile("[A-Za-z0-9_.\\-]{1,128}");

    /**
     * 스크립트 데이터 하나를 정한다({@code document.data.이름 = 값}). {@code {이름}}, {@code {이름.경로}} 로 문서에서 읽는다.
     * 같은 이름(또는 그 앞부분)의 Java 바인딩이 있으면 바꾸지 않고 경고를 한 번 남긴다(스크립트가 HUD 값을 속이지 못하게).
     *
     * @param value JSON 값({@code Map List String Double Boolean null})
     * @return 정했으면 true, Java 바인딩에 가려져 거부했으면 false
     */
    public boolean setScriptData(String name, Object value) {
        lock.lock();
        try {
            String javaName = javaBindingCovering(name);
            if (javaName != null) {
                if (shadowWarned.add(name)) addRuntimeWarning(I18n.tr("better_uiux.doc.data_shadowed", name, javaName));
                return false;
            }
            scriptData.put(name, value);
            pathCache.clear();
            placeDirty = true;
            dataVersion++;
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** 스크립트 데이터 하나를 지운다({@code delete document.data.이름}). */
    public void removeScriptData(String name) {
        lock.lock();
        try {
            if (scriptData.containsKey(name)) {
                scriptData.remove(name);
                pathCache.clear();
                placeDirty = true;
                dataVersion++;
            }
        } finally {
            lock.unlock();
        }
    }

    /** 스크립트가 {@code document.data} 로 준 값이 하나라도 있는가. */
    public boolean hasScriptData() {
        lock.lock();
        try {
            return !scriptData.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    /** 스크립트 데이터 하나를 JSON 으로(없으면 null). 양방향 바인딩이 바꾼 값도 보인다. */
    public String scriptDataJson(String name) {
        lock.lock();
        try {
            return scriptData.containsKey(name) ? dev.magyul.betteruiux.core.script.Json.write(scriptData.get(name)) : null;
        } finally {
            lock.unlock();
        }
    }

    /** 스크립트 데이터 이름들(넣은 순서). */
    public List<String> scriptDataNames() {
        lock.lock();
        try {
            return List.copyOf(scriptData.keySet());
        } finally {
            lock.unlock();
        }
    }

    /** 이름이 {@code name} 이거나 그 앞부분({@code a.b} 의 {@code a})인 Java 바인딩. 없으면 null. */
    private String javaBindingCovering(String name) {
        if (bindings.containsKey(name)) return name;
        for (int dot = name.indexOf('.'); dot > 0; dot = name.indexOf('.', dot + 1)) {
            String head = name.substring(0, dot);
            if (bindings.containsKey(head)) return head;
        }
        return null;
    }

    /** 경로를 따라갈 수 없는 이름(맨 앞 이름 자체가 없음). */
    private static final Object MISSING = new Object();

    /**
     * 바인딩/스크립트 데이터의 값을 경로로 읽는다: {@code quests.0.name}, {@code quests.length}.
     * 맨 앞 이름은 가장 긴 일치를 쓴다(점이 든 이름 {@code player.health} 와 호환). 앞 이름은 있는데 경로가 없거나 모르는 이름이면 null.
     * Java 바인딩은 마지막으로 그린 때의 값이다.
     */
    public Object data(String path) {
        lock.lock();
        try {
            Object v = resolve(path);
            return v == MISSING ? null : v;
        } finally {
            lock.unlock();
        }
    }

    /** 경로의 값(별칭을 풀어서). 모르는 이름이면 {@link #MISSING}. {@link UiDirectives} 가 문서 잠금 아래에서 부른다. */
    Object resolve(String name) { return resolve(name, 0); }

    /** {@link #resolve} 와 같고, 모르는 이름이면 null. */
    Object lookup(String name) {
        Object v = resolve(name, 0);
        return v == MISSING ? null : v;
    }

    private Object resolve(String name, int depth) {
        if (!aliases.isEmpty() && depth < 32) {
            int dot = name.indexOf('.');
            Object a = aliases.get(dot < 0 ? name : name.substring(0, dot));
            if (a instanceof AliasPath ap) return resolve(dot < 0 ? ap.path() : ap.path() + name.substring(dot), depth + 1);
            if (a != null) return dot < 0 ? ((Object[]) a)[0] : walk(((Object[]) a)[0], name.substring(dot + 1));
        }
        if (bindingRaw.containsKey(name)) return bindingRaw.get(name);
        if (scriptData.containsKey(name)) return scriptData.get(name);
        for (int dot = name.lastIndexOf('.'); dot > 0; dot = name.lastIndexOf('.', dot - 1)) {
            String head = name.substring(0, dot);
            Object base = bindingRaw.containsKey(head) ? bindingRaw.get(head) : scriptData.containsKey(head) ? scriptData.get(head) : MISSING;
            if (base != MISSING) return walk(base, name.substring(dot + 1));
        }
        return MISSING;
    }

    static Object walk(Object v, String rest) {
        for (String seg : rest.split("\\.", -1)) {
            if (v instanceof Map<?, ?> m) {
                v = m.get(seg);
            } else if (v instanceof List<?> l) {
                if (seg.equals("length")) {
                    v = (double) l.size();
                } else {
                    int i = index(seg);
                    v = i >= 0 && i < l.size() ? l.get(i) : null;
                }
            } else if (v instanceof CharSequence cs && seg.equals("length")) {
                v = (double) cs.length();
            } else {
                return null;
            }
        }
        return v;
    }

    private static int index(String seg) {
        if (seg.isEmpty() || seg.length() > 9) return -1;
        for (int i = 0; i < seg.length(); i++) if (seg.charAt(i) < '0' || seg.charAt(i) > '9') return -1;
        return Integer.parseInt(seg);
    }

    /** 데이터 값 → 문서에 보일 글자: null 은 빈 글자, 정수인 수는 소수점 없이, 배열·객체는 JSON. */
    static String dataText(Object v) {
        if (v == null) return "";
        if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            if (Double.isFinite(d) && d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
            return String.valueOf(d);
        }
        if (v instanceof Map<?, ?> || v instanceof List<?>) return dev.magyul.betteruiux.core.script.Json.write(v);
        return String.valueOf(v);
    }

    /** 경로 캐시의 "모르는 이름" 표시. */
    private static final String MISSING_TEXT = "\u0000missing";

    /** {@code {이름}} 의 글자. Java 바인딩은 예전처럼 {@code String.valueOf}, 스크립트 데이터와 경로는 {@link #dataText}. 모르는 이름이면 null. */
    private String bindingText(String name) {
        String v = bindingValues.get(name);
        if (v != null) return v;
        String cached = pathCache.get(name);
        if (cached != null) return cached == MISSING_TEXT ? null : cached;
        Object raw = resolve(name);
        String text = raw == MISSING ? null : dataText(raw);
        if (pathCache.size() < 1024) pathCache.put(name, text == null ? MISSING_TEXT : text);
        return text;
    }

    /**
     * {@code {식}} 의 글자({@code {hp / maxHp * 100 | round}}, {@code {=draft}} 는 {@code {draft}} 와 같다).
     * 식이 아니거나, 식의 경로가 하나도 알려진 값이 아니면 null(원문 유지: {@code json='{"text":"Hi"}'}, 중괄호가 든 보통 문구).
     */
    private String exprText(String body) {
        if (body.startsWith("=")) {
            String p = body.substring(1).trim();
            return p.matches("[A-Za-z0-9_.\\-]+") ? bindingText(p) : null;
        }
        String key = "\u0001" + body;
        String cached = pathCache.get(key);
        if (cached != null) return cached == MISSING_TEXT ? null : cached;
        String text = null;
        BindExpr e = BindExpr.tryParse(body.trim());
        if (e != null) {
            boolean known = false;
            for (String p : e.paths()) if (resolve(p) != MISSING) { known = true; break; }
            if (known) text = dataText(e.eval(this::lookup));
        }
        if (pathCache.size() < 1024) pathCache.put(key, text == null ? MISSING_TEXT : text);
        return text;
    }

    /** 글자의 {@code {t:키}}, {@code {이름}}, {@code {식}} 을 지금 값으로 푼다(그려질 때와 같다). */
    public String resolveText(String s) {
        lock.lock();
        try {
            return interpolate(s);
        } finally {
            lock.unlock();
        }
    }

    /** 바인딩 식 하나를 이 문서의 값으로 계산한다(별칭 포함). 식이 아니면 null. */
    public Object evaluate(String expr) {
        BindExpr e = BindExpr.tryParse(expr == null ? "" : expr.trim());
        if (e == null) return null;
        lock.lock();
        try {
            return e.eval(this::lookup);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 경로에 값을 쓴다(양방향 바인딩 {@code value="{=draft}"}, {@code {=q.name}}). 별칭을 풀고, 앞부분이 스크립트 데이터면
     * 그 값 안의 자리를 바꾼 새 값으로 바꾼다(제자리 수정 없음). Java 바인딩이거나 계산한 목록의 항목이면 쓰지 않는다.
     *
     * @return 썼으면 true
     */
    boolean writePath(String path, Object value) {
        lock.lock();
        try {
            String real = realPath(path, 0);
            if (real == null) return false;
            if (scriptData.containsKey(real) || real.indexOf('.') < 0) return setScriptData(real, value);
            for (int dot = real.lastIndexOf('.'); dot > 0; dot = real.lastIndexOf('.', dot - 1)) {
                String head = real.substring(0, dot);
                if (scriptData.containsKey(head)) {
                    Object updated = withPath(scriptData.get(head), real.substring(dot + 1).split("\\."), 0, value);
                    return updated != MISSING && setScriptData(head, updated);
                }
            }
            return setScriptData(real, value);
        } finally {
            lock.unlock();
        }
    }

    /** 별칭을 실제 경로로. 값 별칭(계산한 목록)이면 null. */
    private String realPath(String path, int depth) {
        if (aliases.isEmpty() || depth > 32) return path;
        int dot = path.indexOf('.');
        Object a = aliases.get(dot < 0 ? path : path.substring(0, dot));
        if (a == null) return path;
        if (!(a instanceof AliasPath ap)) return null;
        return realPath(dot < 0 ? ap.path() : ap.path() + path.substring(dot), depth + 1);
    }

    /** {@code v} 의 복사본에서 경로 자리를 {@code value} 로 바꾼다. 따라갈 수 없으면 {@link #MISSING}. */
    @SuppressWarnings("unchecked")
    private static Object withPath(Object v, String[] segs, int at, Object value) {
        if (at == segs.length) return value;
        String seg = segs[at];
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) m);
            Object inner = withPath(copy.get(seg), segs, at + 1, value);
            if (inner == MISSING) return MISSING;
            copy.put(seg, inner);
            return java.util.Collections.unmodifiableMap(copy);
        }
        if (v instanceof List<?> l) {
            int i = index(seg);
            if (i < 0 || i >= l.size()) return MISSING;
            List<Object> copy = new ArrayList<>(l);
            Object inner = withPath(copy.get(i), segs, at + 1, value);
            if (inner == MISSING) return MISSING;
            copy.set(i, inner);
            return java.util.Collections.unmodifiableList(copy);
        }
        return MISSING;
    }

    // ---- 번역: 텍스트의 {t:키} 를 지금 언어의 문구로 ----

    private java.util.function.Function<String, Map<String, String>> langSource;
    private volatile Map<String, String> langNow = Map.of(), langFallback = Map.of();
    private int langGeneration = -1;

    /**
     * 이 문서가 속한 곳(UI 팩, ui 폴더)의 언어 파일을 읽는 방법: 언어 이름 → 키와 문구.
     * {@code {t:키}} 는 여기서 먼저 찾고(지금 언어 → en_us), 없으면 모드의 문구에서 찾는다.
     */
    public void setLangSource(java.util.function.Function<String, Map<String, String>> source) {
        this.langSource = source;
        this.langGeneration = -1;
        refreshLang();
    }

    /** 언어가 바뀌었으면(또는 처음이면) 언어 파일을 다시 읽고 글자를 다시 놓는다. */
    private void refreshLang() {
        int g = I18n.generation();
        if (g == langGeneration) return;
        langGeneration = g;
        Map<String, String> now = Map.of(), fallback = Map.of();
        if (langSource != null) {
            try {
                now = langSource.apply(I18n.locale());
                fallback = I18n.locale().equals(I18n.FALLBACK) ? now : langSource.apply(I18n.FALLBACK);
            } catch (RuntimeException e) {
                now = Map.of();
                fallback = Map.of();
            }
        }
        langNow = now == null ? Map.of() : now;
        langFallback = fallback == null ? Map.of() : fallback;
        placeDirty = true;
    }

    /**
     * 번역 키의 문구(서식 적용 전): 이 문서의 언어 파일 → 모드의 문구. 모르는 키면 null.
     * 스크립트 스레드에서도 부른다({@code ui.t}).
     */
    public String translation(String key) {
        if (key == null) return null;
        String v = langNow.get(key);
        if (v == null) v = langFallback.get(key);
        return v != null ? v : I18n.lookup(key);
    }

    /** {@code ui.t(키, 인자...)}: 번역한 뒤 {@code %s} 자리에 인자를 넣는다. 모르는 키면 키 그대로. */
    public String translate(String key, Object... args) {
        String p = translation(key);
        return p == null ? String.valueOf(key) : I18n.format(p, args);
    }

    /** {@code {t:키}} → 번역, {@code {이름}} → 마지막으로 읽은 바인딩 값. 정의되지 않은 이름은 그대로 둔다. */
    String interpolate(String s) {
        if (s == null || s.indexOf('{') < 0) return s;
        s = I18n.expandTokens(s, this::translation);   // 문구 안의 {이름} 은 이어서 바인딩으로 풀린다
        if ((bindingValues.isEmpty() && scriptData.isEmpty() && aliases.isEmpty()) || s.indexOf('{') < 0) return s;
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int open = s.indexOf('{', i);
            if (open < 0) break;
            int close = s.indexOf('}', open + 1);
            if (close < 0) break;
            String name = s.substring(open + 1, close);
            String v = name.matches("[A-Za-z0-9_.\\-]+") ? bindingText(name) : exprText(name);
            out.append(s, i, open);
            out.append(v != null ? v : s.substring(open, close + 1));
            i = close + 1;
        }
        out.append(s, i, s.length());
        return out.toString();
    }

    // ---- 레이아웃 ----

    /** 화면 크기(GUI 픽셀)에 맞춰 레이아웃을 다시 계산한다. 창 크기/GUI scale 변경 시 호출. */
    public void layout(int viewW, int viewH) {
        lock.lock();
        try {
            doLayout(viewW, viewH);
        } catch (RuntimeException e) {
            reportCrash("layout", e);
        } finally {
            lock.unlock();
        }
    }

    private void doLayout(int viewW, int viewH) {
        this.viewW = viewW;
        this.viewH = viewH;
        relayout();
    }

    private void relayout() {
        refreshBindings();
        anim.beginLayoutPass();
        this.layout = layoutEngine.layout(root, viewW, viewH);
        boxes.clear();
        index(layout);
        if (UiPopovers.position(this, popoverPoints, viewW, viewH)) {   // 열린 popover 의 자리(크기를 안 뒤에 정한다)
            anim.beginLayoutPass();                        // 두 번째 패스가 기준이다(첫 패스의 ::before 상자 같은 노드는 남기지 않는다)
            this.layout = layoutEngine.layout(root, viewW, viewH);
            boxes.clear();
            index(layout);
        }
        layoutAnimating = animationsEnabled && anim.layoutActive();
        if (animationsEnabled) anim.endLayoutPass();       // 이번 트리에 없는 노드(지운 요소 등)의 애니메이션 상태를 버린다
        dev.magyul.betteruiux.core.render.InkBounds.compute(layout, textMetrics, this::interpolate);
        this.background = ScreenBackground.parse(layout.style.get("use"));
        dirty = false;
        placeDirty = false;
    }

    /** 상자 트리와 해석된 스타일은 그대로 두고 배치(사각형)만 다시 계산한다. */
    private void replace() {
        layoutEngine.placeAgain(layout, viewW, viewH);
        if (UiPopovers.position(this, popoverPoints, viewW, viewH)) dirty = true;   // 붙은 요소가 스크롤 등으로 움직였다
        dev.magyul.betteruiux.core.render.InkBounds.compute(layout, textMetrics, this::interpolate);
        placeDirty = false;
    }

    private void index(LayoutBox b) {
        boxes.put(b.node, b);
        for (LayoutBox c : b.children) index(c);
    }

    private boolean layoutDynChanged(LayoutBox b) {
        if (b.layoutDyn && b.layoutHitMask(state) != b.layoutDynMask) return true;
        for (LayoutBox c : b.children) if (layoutDynChanged(c)) return true;
        return false;
    }

    private void applyDirty() {
        if (viewW <= 0) return;
        if (scriptBusy && layout != null) return;              // 스크립트 작업 중에는 이전 레이아웃으로 그린다(작업이 끝난 뒤 반영)
        if (dirty || layout == null) {
            if (dirty) relayout();
        } else if (placeDirty) {
            replace();
        }
    }

    LayoutBox boxOf(UiNode node) { return boxes.get(node); }

    /** {@code @media} 조건 글자(예: {@code (max-width: 600)})가 지금 화면 크기에서 맞는지. 해석할 수 없으면 false. */
    public boolean mediaMatches(String condition) {
        try {
            return dev.magyul.betteruiux.core.style.MediaQuery.parse(condition).matches(viewW, viewH);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 요소의 스타일 값이 어디서 왔는지(inline / 어느 규칙 / 속성 / 기본값 / 상속) 설명한다. 에디터 툴팁용. */
    public String explainStyle(LayoutBox box, String prop) { return resolver.explain(box, prop); }

    // ---- 그리기 ----

    /**
     * {@code <hud use="dim">}: HUD 루트에 {@code use} 를 적었을 때만 그 배경을 HUD 아래에 그린다(3.1-hud-use). {@code blur} 는 그리지 않는다
     * (게임은 한 프레임에 블러를 한 번만 허락해 위에 열린 화면의 블러와 부딪친다). {@link #paint} 보다 먼저 부른다.
     */
    public void paintHudBackground(UiGfx gfx) {
        lock.lock();
        try {
            if (layout == null || root.attr("use") == null) return;
            background.withoutBlur().paint(gfx, viewW, viewH,
                    layout.style.integer("block-size", ScreenBackground.DEFAULT_BLOCK_SIZE),
                    layout.style.color("block-tint", ScreenBackground.DEFAULT_BLOCK_TINT));
        } finally {
            lock.unlock();
        }
    }

    /** {@code <screen title="...">}({@code {t:키}}·바인딩을 푼 값). 없으면 null: 화면 제목(내레이터가 읽는다)으로 쓴다(3.1-screen-title). */
    public String screenTitle() {
        lock.lock();
        try {
            String t = root.attr("title");
            return t == null || t.isBlank() ? null : interpolate(t);
        } finally {
            lock.unlock();
        }
    }

    public void paintBackground(UiGfx gfx) {
        lock.lock();
        try {
            doPaintBackground(gfx);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 화면 배경(blur / dim / block:&lt;id&gt;)을 {@code use} 에 적힌 순서대로 그린다.
     * 문서 내용({@link #paint})보다 먼저, 게임의 배경 단계에서 호출해야 한다.
     */
    private void doPaintBackground(UiGfx gfx) {
        if (layout == null) return;
        background.paint(gfx, viewW, viewH,
                layout.style.integer("block-size", ScreenBackground.DEFAULT_BLOCK_SIZE),
                layout.style.color("block-tint", ScreenBackground.DEFAULT_BLOCK_TINT));
    }

    /**
     * {@code use} 에 {@code vanilla} 가 있을 때: 그 앞의 레이어, {@code vanilla}(원래 화면의 배경을 그리는 백엔드 콜백), 뒤의 레이어 순서로 그린다.
     * 콜백은 문서 잠금 밖에서 부른다(게임 코드를 잠금 안에서 돌리지 않게).
     */
    public void paintBackground(UiGfx gfx, Runnable vanilla) {
        int at;
        int[] style = new int[2];
        lock.lock();
        try {
            if (layout == null) return;
            at = background.vanillaAt();
            if (at < 0) {
                doPaintBackground(gfx);
                return;
            }
            style[0] = layout.style.integer("block-size", ScreenBackground.DEFAULT_BLOCK_SIZE);
            style[1] = layout.style.color("block-tint", ScreenBackground.DEFAULT_BLOCK_TINT);
            background.paint(gfx, viewW, viewH, style[0], style[1], 0, at);
        } finally {
            lock.unlock();
        }
        vanilla.run();
        lock.lock();
        try {
            if (layout != null) background.paint(gfx, viewW, viewH, style[0], style[1], at, Integer.MAX_VALUE);
        } finally {
            lock.unlock();
        }
    }

    public void paint(UiGfx gfx, int mouseX, int mouseY) { paint(gfx, mouseX, mouseY, 0, 0, viewW, viewH); }

    public void paint(UiGfx gfx, int mouseX, int mouseY, int visX, int visY, int visW, int visH) {
        lock.lock();
        try {
            drainInput();
            pumpDefaults();
            PAINTING.set(this);
            doPaint(gfx, mouseX, mouseY, visX, visY, visW, visH);
        } catch (RuntimeException e) {
            reportCrash("paint", e);
        } finally {
            PAINTING.remove();
            lock.unlock();
        }
    }

    /**
     * 문서를 그리되 문서 좌표의 사각형 (visX, visY, visW, visH) 에 보이는 것만 그린다. 바깥에서 변환을 걸고 부를 때(에디터의 화면 이동)
     * 실제로 보이는 영역을 알려 주는 용도다.
     */
    private void doPaint(UiGfx gfx, int mouseX, int mouseY, int visX, int visY, int visW, int visH) {
        if (layout == null) return;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.frameNow = clock.nowMillis();   // 한 프레임 안에서는 같은 시각을 쓴다
        advanceAnimClock();
        if (mediaHost != null) {
            try {
                mediaHost.frame(this);
            } catch (RuntimeException e) {
                // 재생 오류가 그리기를 막지 않게 한다(백엔드가 로그를 남긴다)
            }
        }
        refreshBindings();   // 값이 바뀌었으면 dirty 가 켜져 아래에서 다시 레이아웃된다
        if (layoutAnimating) dirty = true;
        applyDirty();
        updateHover();
        refreshStateVersion();
        if (layoutDynChanged(layout)) dirty = true;        // 상태(hover/active/focus)가 바뀌어 레이아웃 상태 규칙이 달라졌으면 다시 배치
        applyDirty();
        syncTextInput();
        if (!firstFramePainted) {                          // 여는 비용이 열림 애니메이션 시간을 먹지 않게(AnimationEngine.anchorToFirstFrame)
            firstFramePainted = true;
            if (animationsEnabled) anim.anchorToFirstFrame(animNow);
        }
        animatedBoxes.clear();
        if (animationsEnabled && anim.hasActiveImperative()) {
            anim.forEachImperativeNode(n -> {
                for (LayoutBox b = boxes.get(n); b != null && animatedBoxes.add(b); b = b.parent) { }
            });
        }
        deferredBoxes.clear();
        if (deferredOverlays) collectDeferred(layout);
        painter.setDeferred(deferredBoxes);
        if (culling) painter.paint(layout, gfx, state, visX, visY, visW, visH);
        else painter.paint(layout, gfx, state);
        if (animationsEnabled) anim.finishDue(animNow);      // 건너뛴 가지의 애니메이션도 제때 끝낸다
        if (closingSince >= 0 && !dirty) updateClosingDeadline();   // 닫힘 표시가 반영된 프레임(아직 다시 배치 전이면 다음 프레임에)
        if (fullscreenNode != null) paintFullscreen(gfx);   // 전체 화면 영상은 문서 맨 위(F10g-1)
        if (!deferredOverlays) {                             // 미뤘으면 호스트가 paintOverlays 로 그린다
            paintPopupAndTooltip(gfx);
            paintToasts(gfx);
        }
        gfx.requestCursor(cursorAtHover());
        Runnable f = frameListener;
        if (f != null) f.run();
    }

    // ---- 덮개 층(screen-replace-plan 5.5, code-issues 8.5-33) ----
    // 컨테이너 화면은 문서를 바닐라 슬롯·아이템 아래(extractBackground)에 그린다. 그러면 팝업·툴팁·토스트·popover·모달이 아이템 아래에 깔리므로
    // 호스트가 그것들을 미루고(setDeferredOverlays) 아이템 다음, 든 아이템 앞에 paintOverlays 로 따로 그린다.

    /** 덮개(팝업·작성자 툴팁·토스트·열린 popover·모달 대화상자)를 {@link #paint} 에서 빼고 {@link #paintOverlays} 로 미루는가. */
    private boolean deferredOverlays;
    /** 이번 프레임에 본 패스가 건너뛴 상자({@link #deferrable}). 렌더 스레드에서 잠금 안에서만 쓴다. */
    private final java.util.Set<LayoutBox> deferredBoxes = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /**
     * 덮개 층으로 미루는 상자: popover 와 모달 대화상자. 깊이와 상관없다: {@code <for>}·{@code <if>} 가 펼친 popover 나 스크립트가 패널 안에 붙인 popover 는
     * 문서를 만들 때의 뿌리 옮기기({@code UiPopovers.portal})를 거치지 않았고, 모달은 어디에 있든 그 밖의 입력을 막는다({@link #pointerBlocked}·{@link #popoverAreas} 도
     * 깊이를 보지 않는다). 그래서 아이템 위에 그려야 보이는 것과 받는 것이 맞는다(모달의 배경 어둡게도 아이템을 덮는다). 조상의 변환·불투명도·잘라내기는
     * 덮개 층도 그대로 건다({@link UiPainter#paintLayer}).
     */
    private static boolean deferrable(LayoutBox c) {
        return c.tag().equals("popover") || c.tag().equals("dialog") && !"false".equalsIgnoreCase(c.node.attr("modal"));
    }

    /** 보이는 가지에서 미룰 상자를 모은다. 미룬 상자 안은 더 보지 않는다(덮개 층이 통째로 그린다). */
    private void collectDeferred(LayoutBox b) {
        for (LayoutBox c : b.children) {
            if (!c.visible()) continue;
            if (deferrable(c)) deferredBoxes.add(c);
            else collectDeferred(c);
        }
    }

    /** 켜면 {@link #paint} 가 덮개를 그리지 않는다. 호스트는 같은 프레임의 더 위 층에서 {@link #paintOverlays} 를 부른다. */
    public void setDeferredOverlays(boolean on) {
        lock.lock();
        try {
            deferredOverlays = on;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 미룬 덮개를 그린다: 모달 대화상자와 열린 popover(그리기 순서대로, 조상의 변환·불투명도·잘라내기를 건 채), 팝업(드롭다운)이나 작성자 툴팁, 토스트 순
     * (미루지 않을 때 {@link #paint} 의 순서와 같다).
     * 마우스 자리와 시각은 이 프레임의 {@link #paint} 가 받은 값이다. {@link #setDeferredOverlays} 가 꺼져 있으면 아무것도 하지 않는다.
     */
    public void paintOverlays(UiGfx gfx) {
        lock.lock();
        try {
            if (!deferredOverlays || layout == null) return;
            PAINTING.set(this);
            painter.paintLayer(layout, gfx, state);
            paintPopupAndTooltip(gfx);
            paintToasts(gfx);
        } catch (RuntimeException e) {
            reportCrash("paint", e);
        } finally {
            PAINTING.remove();
            lock.unlock();
        }
    }

    /**
     * 덮개가 포인터를 모두 잡는가: 열린 팝업(드롭다운, 어디를 눌러도 팝업이 먼저 받고 닫힌다)이나 입력을 막는 모달 대화상자.
     * 그러면 컨테이너 화면은 슬롯 위의 누름·휠·호버도 문서에 먼저 주고, 모달이면 컨테이너 키도 막는다(screen-replace-plan 5.5·4.2 의 7단계).
     */
    public boolean capturesPointer() {
        lock.lock();
        try {
            return layout != null && (popupNode != null || modalDialog() != null);
        } finally {
            lock.unlock();
        }
    }

    /** 이 점의 포인터 입력을 문서가 먼저 받아야 하는가: {@link #capturesPointer} 이거나 점이 열린 popover 상자 안. */
    public boolean pointerBlocked(int x, int y) {
        lock.lock();
        try {
            if (capturesPointer()) return true;
            for (int[] r : popoverAreas()) if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) return true;
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 덮개가 이 요소의 포인터를 막는가: 열린 팝업(드롭다운)이 있거나, 입력을 막는 모달 대화상자가 있고 요소가 그 밖이다. 위에 그린 popover 등
     * 보통 상자는 호버({@code :hover}, {@link UiWidget.Frame#hovered})가 이미 거른다. 위젯이 바닐라 아이템 툴팁을 걸기 전에 본다: 코어 툴팁도
     * 팝업이 열린 동안은 그리지 않는다(screen-replace-plan 8.5). {@link #pointerBlocked} 와 달리 모달 안의 요소는 막지 않는다.
     */
    public boolean overlayBlocks(UiElement el) {
        lock.lock();
        try {
            if (layout == null) return false;
            if (popupNode != null) return true;
            LayoutBox modal = modalDialog();
            if (modal == null) return false;
            LayoutBox b = el == null || el.document() != this ? null : boxOf(el.node());
            return b == null || !isInside(b, modal);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 덮개가 이 점의 아래(문서 밖의 바닐라 부분: 레시피 책, 효과 목록, 모드 위젯)를 가리는가: 열린 팝업(드롭다운)이 있거나, 입력을 막는 모달 대화상자가
     * 있고 점이 그 상자 밖이다. 호스트는 그러면 그 부분에 마우스를 넘기지 않는다: 그 툴팁이 모달 위에 그려지지 않게(code-issues 8.14-10).
     * 모달 안({@code <mod-widgets>} 를 둔 대화상자)은 가리지 않는다.
     */
    public boolean overlayHidesBelow(int x, int y) {
        lock.lock();
        try {
            if (layout == null) return false;
            if (popupNode != null) return true;
            LayoutBox modal = modalDialog();
            if (modal == null) return false;
            int[] r = screenBounds(modal);
            return !(x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 화면 좌표 (x, y) 를 요소 {@code el} 의 (변환 전) 레이아웃 좌표로 옮긴다: 뿌리에서 그 요소까지 마지막으로 그린 변환을 거꾸로 적용한다
     * (hit 판정과 같다). 위젯이 그리기 중에 마우스 아래 칸을 고를 때 쓴다(screen-replace-plan 8.5·8.10). 요소가 놓이지 않았으면 그대로.
     */
    public int[] localPoint(UiElement el, int x, int y) {
        lock.lock();
        try {
            LayoutBox b = el == null || el.document() != this ? null : boxOf(el.node());
            return b == null ? new int[] {x, y} : local(b, x, y);
        } finally {
            lock.unlock();
        }
    }

    /** 보이는 열린 popover 상자들 {x, y, w, h}(뒤의 것이 위). 호스트가 프레임 스냅숏에 적어 둔다(슬롯 호버 판정에서 잠그지 않게). */
    public int[][] popoverAreas() {
        lock.lock();
        try {
            if (layout == null || root == null) return new int[0][];
            List<int[]> out = new ArrayList<>();
            for (UiNode p : UiPopovers.open(root)) {
                LayoutBox b = boxes.get(p);
                if (b != null && b.visible()) out.add(screenBounds(b));
            }
            return out.toArray(new int[0][]);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 이 점 아래의 요소나 그 조상이 {@code tooltip} 속성을 가졌는가(빈 값도 친다). 컨테이너 화면은 그러면 바닐라 아이템 툴팁을 띄우지 않는다:
     * 작성자 툴팁이 이기고 {@code tooltip=""} 는 바닐라 툴팁을 끈다(screen-replace-plan 5.10).
     */
    public boolean authorTooltipAt(int x, int y) {
        lock.lock();
        try {
            LayoutBox hit = hitTest(x, y);
            for (UiNode n = hit == null ? null : hit.node; n != null; n = n.parent()) if (n.attr("tooltip") != null) return true;
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 문서가 아닌 것(슬롯, 레시피 책, 바닐라 위젯)이 받은 누름: 그 점 바깥의 열린 popover 를 닫는다(붙은 요소 위면 둔다). 문서가 받은 누름과 같은
     * 가벼운 닫기이고, 누름은 그대로 바닐라로 간다(screen-replace-plan 5.5). 스크립트가 바쁘면 다른 입력처럼 줄을 선다.
     */
    public void dismissPopovers(int x, int y) {
        input(() -> {
            closePopoversOutside(x, y);
            applyDirty();
            return false;
        });
    }

    /** 열린 popover 중 이 점이 그 상자에도 붙은 요소에도 없는 것을 닫는다. */
    private void closePopoversOutside(int x, int y) {
        for (UiNode p : UiPopovers.open(root)) {
            if (UiPopovers.contains(boxes.get(p), x, y) || UiPopovers.contains(UiPopovers.anchor(this, p), x, y)) continue;
            closePopover(p);
        }
    }

    /** 상태 규칙(:hover/:active/:focus)의 판정에 쓰이는 값들이 지난 프레임과 달라졌으면 번호를 올린다(상자가 매칭 결과를 다시 쓰는 기준). */
    private void refreshStateVersion() {
        Object[] now = {hoverNode, pressNode, focusNode, forcedNode, forcedHover, forcedActive, forcedFocus, focusByKeyboard};
        if (!java.util.Arrays.equals(now, stateSeen)) {
            stateSeen = now;
            stateVersion++;
        }
    }

    private Object[] stateSeen = new Object[0];
    private long stateVersion;
    /** 지금의 포커스가 키보드(Tab)로 옮겨진 것인가({@code :focus-visible}). 마우스로 누르면 꺼진다. */
    private boolean focusByKeyboard;

    private void paintPopupAndTooltip(UiGfx gfx) {
        if (popupNode != null) {
            LayoutBox pb = boxes.get(popupNode);
            if (pb == null || pb.widget == null || !pb.widget.popupOpen()) {
                popupNode = null;
            } else {
                pb.widget.paintPopup(gfx, new UiWidget.Frame(mouseX, mouseY, true, frameNow, element(popupNode)));
                return;
            }
        }
        if (hoverNode == null || frameNow - hoverSince < TOOLTIP_DELAY_MS) return;
        String tip = null;
        for (UiNode n = hoverNode; n != null && tip == null; n = n.parent()) {
            String t = n.attr("tooltip");
            if (t != null && !t.isBlank()) tip = interpolate(t);
        }
        if (tip == null) return;
        String[] lines = tip.split("\\n", -1);
        int w = 0;
        for (String l : lines) w = Math.max(w, textMetrics.width(l));
        int lh = textMetrics.lineHeight(), h = lines.length * lh;
        int x = Math.max(2, Math.min(mouseX + 10, viewW - w - 10)), y = Math.max(2, Math.min(mouseY - h - 10, viewH - h - 8));
        if (mouseY - h - 10 < 2) y = Math.min(mouseY + 12, viewH - h - 8);
        gfx.fillRect(x - 4, y - 4, w + 8, h + 8, 0xF0300070);
        gfx.fillRect(x - 3, y - 3, w + 6, h + 6, 0xF0100010);
        for (int i = 0; i < lines.length; i++) gfx.drawText(lines[i], x, y + i * lh, 0xFFFFFFFF, true);
    }

    private static final long TOOLTIP_DELAY_MS = 450;

    /** 마우스 아래 요소의 {@code cursor} 스타일(상속). 없으면 활성 버튼 위에서는 손가락, 그 외에는 기본. */
    private Cursor cursorAtHover() {
        if (hoverNode == null) return Cursor.DEFAULT;
        LayoutBox b = boxes.get(hoverNode);
        Cursor c = b == null ? null : Cursor.parse(b.style.get("cursor"));
        if (c != null) return c;
        for (LayoutBox w = b; w != null; w = w.parent) {
            Cursor wc = w.widget == null ? null : w.widget.cursor();
            if (wc != null) return wc;
        }
        return hoverButton != null ? Cursor.POINTER : Cursor.DEFAULT;
    }

    /** 이 박스의 내용이 잘리지 않는 최소 {너비, 높이}. */
    public int[] minimumSize(LayoutBox b) { return layoutEngine.minimumSize(b); }

    private void updateHover() {
        LayoutBox hit = hitTest(mouseX, mouseY);
        UiNode now = hit == null ? null : hit.node;
        hoverButton = buttonNode(hit);
        boolean moved = mouseX != lastMoveX || mouseY != lastMoveY;
        lastMoveX = mouseX;
        lastMoveY = mouseY;
        if (now == hoverNode) {
            if (moved && now != null) fire("pointermove", now, pointerFields(now, mouseX, mouseY, 0, buttonsDown), false, null);
            return;
        }
        UiNode old = hoverNode;
        hoverNode = now;
        hoverSince = frameNow;
        LayoutBox speak = UiNarration.target(this, hit);                // 누를 수 있는 요소에 올라가면 내레이터가 읽는다
        UiNode speakNode = speak == null ? null : speak.node;
        if (speakNode != narratedHover) {
            narratedHover = speakNode;
            if (speakNode != null) narrate(speakNode);
        }
        if (old != null) dispatch(UiEvent.Type.HOVER_LEAVE, old, mouseX, mouseY, 0);
        if (now != null) dispatch(UiEvent.Type.HOVER_ENTER, now, mouseX, mouseY, 0);
        if (scriptEvents == null) return;
        if (old != null) fire("pointerout", old, pointerFields(old, mouseX, mouseY, 0, buttonsDown), false, null);
        for (UiNode n = old; n != null && (now == null || !n.isAncestorOf(now)); n = n.parent()) {
            Map<String, Object> f = pointerFields(n, mouseX, mouseY, 0, buttonsDown);
            f.put("bubbles", false);
            fire("pointerleave", n, f, false, null);
        }
        if (now != null) fire("pointerover", now, pointerFields(now, mouseX, mouseY, 0, buttonsDown), false, null);
        List<UiNode> entered = new ArrayList<>();
        for (UiNode n = now; n != null && (old == null || !n.isAncestorOf(old)); n = n.parent()) entered.add(0, n);
        for (UiNode n : entered) {
            Map<String, Object> f = pointerFields(n, mouseX, mouseY, 0, buttonsDown);
            f.put("bubbles", false);
            fire("pointerenter", n, f, false, null);
        }
        if (moved && now != null) fire("pointermove", now, pointerFields(now, mouseX, mouseY, 0, buttonsDown), false, null);
    }

    /** UiAnimation.play() 가 호출한다. */
    AnimationEngine.Imperative startAnimation(UiElement el, java.util.Map<String, String> from,
                                              java.util.Map<String, String> to, double duration, double delay,
                                              Easing easing, Runnable onFinish) {
        long now = clock.nowMillis();
        frameNow = Math.max(frameNow, now);
        dirty = true;                                  // 레이아웃 속성이 들어 있을 수 있으니 다음 프레임에 레이아웃 패스가 보게 한다
        return anim.start(el.node(), from, to, duration, delay, easing, animTime(),
                el::style, onFinish, (prop, value) -> commitAnimated(el, prop, value));
    }

    /**
     * 끝난 명령형 애니메이션의 끝 값을 인라인 스타일에 확정한다. 다만 인라인에 그 속성이 없고 요소가 이미 그 값이면
     * (예: {@code from("scale", 1.25).to("scale", 1)}) 적지 않는다. 인라인 값은 {@code :hover}/{@code :active} 규칙(보통)을 이기므로,
     * 적으면 그 속성의 상태 규칙이 더는 듣지 않는다. 레이아웃 속성은 {@link LayoutBox#style} 에 움직이는 값과 상태 규칙의 값이
     * 섞여 있어 비교하지 않고 늘 적는다.
     */
    private static void commitAnimated(UiElement el, String prop, String value) {
        if (!LayoutBox.isLayoutKey(prop) && el.inlineStyle(prop) == null) {
            String current = el.style(prop);
            if (current == null) current = dev.magyul.betteruiux.core.anim.Interpolator.DEFAULTS.get(prop);
            if (sameStyleValue(current, value)) return;
        }
        el.setStyle(prop, value);
    }

    /** 글자가 같거나(대소문자 무시) 둘 다 같은 수({@code 1} 과 {@code 1.0})인지. */
    private static boolean sameStyleValue(String a, String b) {
        if (a == null || b == null) return false;
        a = a.trim();
        b = b.trim();
        if (a.equalsIgnoreCase(b)) return true;
        try {
            return Double.parseDouble(a) == Double.parseDouble(b);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** 전환·애니메이션 상태를 가진 노드 수(테스트용). */
    int trackedAnimationNodes() { return anim.trackedNodes(); }

    // ---- 조회 ----

    /** 점 아래의 가장 깊은 박스. */
    public LayoutBox hitTest(int x, int y) {
        return layout == null ? null : hit(layout, x + 0.5, y + 0.5);
    }

    /** 점은 화면 픽셀의 가운데(실수 좌표). 변환이 걸린 상자는 마지막으로 그린 변환을 거꾸로 적용해 그 상자의 좌표로 옮긴 뒤 판정한다. */
    private LayoutBox hit(LayoutBox b, double x, double y) {
        if (!b.visible()) return null;
        if (b.paintMatrix != null) {
            dev.magyul.betteruiux.core.layout.Affine inv = b.paintMatrix.inverse();
            if (inv == null) return null;
            double nx = inv.x(x, y), ny = inv.y(x, y);
            x = nx;
            y = ny;
        }
        if (!b.contains((int) Math.floor(x), (int) Math.floor(y))) return null;
        java.util.List<LayoutBox> order = b.paintOrder();
        for (int i = order.size() - 1; i >= 0; i--) {
            if (order.get(i).synthetic) continue;                 // ::before/::after 상자는 클릭 대상이 아니다(주인 요소가 받는다)
            LayoutBox r = hit(order.get(i), x, y);
            if (r != null) return r;
        }
        return interactive(b) ? b : null;
    }

    /** {@code pointer-events: none} 이나 {@code visibility: hidden} 인 상자는 마우스 대상이 아니다(자식은 따로 판정: 둘 다 상속되지만 자식이 되돌릴 수 있다). */
    private static boolean interactive(LayoutBox b) {
        return !"none".equalsIgnoreCase(b.style.get("pointer-events")) && !hiddenVisibility(b);
    }

    private static boolean hiddenVisibility(LayoutBox b) { return hiddenVisibility(b.style); }

    private static boolean hiddenVisibility(StyleMap s) {
        String v = s.get("visibility");
        return v != null && (v.equalsIgnoreCase("hidden") || v.equalsIgnoreCase("collapse"));
    }

    /**
     * 화면 좌표 (x, y) 를 상자 {@code b} 의 (변환 전) 좌표로 옮긴다: 루트에서 b 까지 걸린 변환을 차례로 거꾸로 적용한다.
     * 변환된 상자 안의 위젯이 자기 사각형 기준으로 마우스를 판정할 수 있게 한다. 변환이 없으면 그대로.
     */
    /**
     * 상자가 화면에 그려진 자리 {x, y, w, h}: 자신과 조상의 변환을 건 네 모서리를 감싸는 사각형({@link #local} 의 반대).
     * 변환이 없으면 레이아웃 자리 그대로다(code-issues 8.14-10: popover 의 포인터 막기가 조상의 변환을 보지 않았다).
     */
    private static int[] screenBounds(LayoutBox b) {
        boolean any = false;
        for (LayoutBox p = b; p != null && !any; p = p.parent) any = p.paintMatrix != null;
        if (!any) return new int[] {b.x, b.y, b.w, b.h};
        double[][] pts = {{b.x, b.y}, {b.x + b.w, b.y}, {b.x, b.y + b.h}, {b.x + b.w, b.y + b.h}};
        for (LayoutBox p = b; p != null; p = p.parent) {
            if (p.paintMatrix == null) continue;
            for (double[] q : pts) {
                double nx = p.paintMatrix.x(q[0], q[1]), ny = p.paintMatrix.y(q[0], q[1]);
                q[0] = nx;
                q[1] = ny;
            }
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] q : pts) {
            minX = Math.min(minX, q[0]);
            minY = Math.min(minY, q[1]);
            maxX = Math.max(maxX, q[0]);
            maxY = Math.max(maxY, q[1]);
        }
        int x0 = (int) Math.floor(minX), y0 = (int) Math.floor(minY);
        return new int[] {x0, y0, (int) Math.ceil(maxX) - x0, (int) Math.ceil(maxY) - y0};
    }

    private static int[] local(LayoutBox b, int x, int y) {
        boolean any = false;
        for (LayoutBox p = b; p != null && !any; p = p.parent) any = p.paintMatrix != null;
        if (!any) return new int[] {x, y};
        List<LayoutBox> chain = new ArrayList<>();
        for (LayoutBox p = b; p != null; p = p.parent) chain.add(0, p);
        double px = x + 0.5, py = y + 0.5;
        for (LayoutBox p : chain) {
            if (p.paintMatrix == null) continue;
            dev.magyul.betteruiux.core.layout.Affine inv = p.paintMatrix.inverse();
            if (inv == null) continue;
            double nx = inv.x(px, py), ny = inv.y(px, py);
            px = nx;
            py = ny;
        }
        return new int[] {(int) Math.floor(px), (int) Math.floor(py)};
    }

    // ---- 보임 검사(컨테이너 화면의 바닐라 슬롯 자리) ----

    /** 슬롯 칸(바닐라 슬롯 틀) 한 변의 길이. */
    private static final int CELL = 18;
    /** 칸 경고를 한 번만 낸 요소: 크기·회전 변환으로 자리를 어림함, 다른 상자에 가려 칸을 뺌. */
    private final Set<UiNode> cellApproxWarned = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final Set<UiNode> cellCoveredWarned = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * 요소가 지금 화면에 보이는가: 놓였고(상자가 있고 크기가 0 이 아님), 자신과 조상이 모두 보이고({@code display:none}·{@code visible:false}·
     * 비활성 탭·닫힌 대화상자가 아님), {@code visibility} 가 hidden/collapse 가 아니고, 자신이나 조상의 {@code opacity} 가 0 이 아니다.
     * {@code opacity}·{@code visibility} 는 마지막으로 그린 값(애니메이션·전환·{@code :hover} 같은 상태 규칙 반영)으로 본다.
     * 컨테이너 화면이 {@code container-area}·GUI 영역과 슬롯 칸을 고를 때 쓴다(screen-replace-plan 5.4·5.9·4.1).
     */
    public boolean shown(UiElement e) {
        lock.lock();
        try {
            return shownBox(e) != null;
        } finally {
            lock.unlock();
        }
    }

    /**
     * {@code container-area} 가 켜진 요소들(문서 순서, 보임은 보지 않는다). {@code checked} 처럼 바인딩을 푼 값을 HTML 식으로 읽는다
     * ({@link TagSpecs#HTML_FLAGS}, 결정 D9): {@code container-area=""}·{@code "True"}·{@code "container-area"} 도 켜짐이고 {@code "false"} 만 꺼짐이다.
     * 작성 검사와 XSD 가 받는 값과 같다. 전에는 컨테이너 화면이 {@code "true"} 만 영역으로 봤다(code-issues 8.3-14, screen-replace-plan 5.16).
     */
    public List<UiElement> containerAreas() {
        List<UiElement> out = new ArrayList<>();
        for (UiElement e : queryAll("[container-area]")) if (UiNode.flagValue(e.attr("container-area"), this::interpolate)) out.add(e);
        return out;
    }

    /**
     * 요소가 보이는 불투명도: 자신과 조상의 마지막으로 그린 {@code opacity} 곱(0~1). 보이지 않으면({@link #shown} 이 false) 0.
     * 컨테이너 화면이 슬롯 아이템을 그 불투명도로 그리고, 0 이면 칸을 숨긴다(F10c 반투명 아이템, close-anim-plan 2단계).
     */
    public float shownOpacity(UiElement e) {
        lock.lock();
        try {
            LayoutBox box = shownBox(e);
            if (box == null) return 0f;
            float o = 1f;
            for (LayoutBox p = box; p != null; p = p.parent) o *= Math.max(0f, Math.min(1f, UiPainter.opacity(drawn(p))));
            return o;
        } finally {
            lock.unlock();
        }
    }

    private LayoutBox shownBox(UiElement e) {
        LayoutBox box = e == null || e.document() != this ? null : boxOf(e.node());
        // opacity·visibility 는 그린 스타일로 본다: 애니메이션·전환·상태 규칙 값은 레이아웃 스타일에 닿지 않는다(그리기 전이면 레이아웃 스타일)
        if (box == null || box.w <= 0 || box.h <= 0 || hiddenVisibility(drawn(box))) return null;   // visibility 는 상속되므로 자기 값만 본다
        for (LayoutBox p = box; p != null; p = p.parent) {
            if (!p.visible() || UiPainter.opacity(drawn(p)) <= 0f) return null;
        }
        return box;
    }

    /** 상자를 마지막으로 그릴 때 쓴 스타일(아직 그리지 않았으면 레이아웃 스타일). */
    private static StyleMap drawn(LayoutBox b) { return b.paintStyle != null ? b.paintStyle : b.style; }

    /**
     * 슬롯 칸 하나가 화면에 보이는 자리(screen-replace-plan 5.4). {@code (x, y)} 는 요소 {@code e} 의 레이아웃 좌표에서 18x18 칸 틀의 왼쪽 위이고,
     * 돌려주는 값은 마지막으로 그린 변환을 적용한 화면 좌표의 틀 왼쪽 위다. 렌더 스레드에서 {@code paint} 뒤에 부른다(변환은 그릴 때 정해진다).
     * 바닐라 슬롯은 변환·잘라내기 없이 그려지므로 칸을 그대로 쓸 수 없으면 null 이다:
     * <ul>
     *   <li>요소가 보이지 않는다({@link #shown}).</li>
     *   <li>잘라내는 조상({@code overflow:hidden}, {@code <scroll>}, {@code <list>})의 사각형 안에 칸 전체가 들지 않는다.</li>
     *   <li>칸 가운데에서 이 요소보다 위에 그려진, 마우스를 받고 무언가를 칠하는 상자가 있다(다른 상자에 가려짐, {@code cover}). 배경 없는
     *       배치용 상자는 가리지 않는다. 장식 덮개는 {@code pointer-events:none} 을 쓴다. 이렇게 뺀 칸이 있으면 요소마다 한 번 경고한다.</li>
     * </ul>
     * 조상의 변환이 이동뿐이면 정확하다. 크기·회전이 있으면 변환된 칸 가운데에 칸을 두고(어림) 요소마다 한 번 경고한다.
     * 팝업·모달 층은 여기서 보지 않는다(screen-replace-plan 5.5).
     */
    public int[] visibleCellOrigin(UiElement e, int x, int y) {
        lock.lock();
        try {
            LayoutBox box = shownBox(e);
            if (box == null) return null;
            double x0 = x, y0 = y, x1 = x + CELL, y1 = y + CELL;          // 칸 사각형(지금 상자의 좌표)
            double cx = x + CELL / 2.0, cy = y + CELL / 2.0;             // 칸 가운데
            boolean approx = false;
            for (LayoutBox p = box; p != null; p = p.parent) {
                // 그리기는 상자의 변환을 건 뒤 그 상자 좌표에서 자식을 자른다: 잘라내기를 먼저 보고 그 상자의 변환으로 부모 좌표로 옮긴다.
                // 요소 자신의 잘라내기는 그 자식만 자른다
                if (p != box && dev.magyul.betteruiux.core.render.InkBounds.clips(p.style, p.tag())
                        && (x0 < p.x || y0 < p.y || x1 > p.x + p.w || y1 > p.y + p.h)) return null;
                dev.magyul.betteruiux.core.layout.Affine m = p.paintMatrix;
                if (m == null) continue;
                if (m.a() != 1 || m.b() != 0 || m.c() != 0 || m.d() != 1) approx = true;
                double ax = m.x(x0, y0), ay = m.y(x0, y0), bx = m.x(x1, y0), by = m.y(x1, y0);
                double qx = m.x(x0, y1), qy = m.y(x0, y1), dx = m.x(x1, y1), dy = m.y(x1, y1);
                x0 = Math.min(Math.min(ax, bx), Math.min(qx, dx));
                y0 = Math.min(Math.min(ay, by), Math.min(qy, dy));
                x1 = Math.max(Math.max(ax, bx), Math.max(qx, dx));
                y1 = Math.max(Math.max(ay, by), Math.max(qy, dy));
                double ncx = m.x(cx, cy), ncy = m.y(cx, cy);
                cx = ncx;
                cy = ncy;
            }
            LayoutBox top = layout == null ? null : cover(layout, Math.floor(cx) + 0.5, Math.floor(cy) + 0.5, box);
            if (top != null && top != box) {
                if (cellCoveredWarned.add(box.node)) addRuntimeWarning(I18n.tr("better_uiux.doc.slot_covered", box.tag(), top.tag()));
                return null;
            }
            if (approx && cellApproxWarned.add(box.node)) addRuntimeWarning(I18n.tr("better_uiux.doc.slot_transform_approx", box.tag()));
            return new int[] {(int) Math.round(cx - CELL / 2.0), (int) Math.round(cy - CELL / 2.0)};
        } finally {
            lock.unlock();
        }
    }

    /**
     * 점 (x, y)(화면 좌표, {@link #hit} 처럼 픽셀 가운데)에서 {@code target} 보다 위에 그려져 칸을 덮는 상자. 그리기 순서를 위에서부터 따라가다
     * target 에 먼저 닿으면 target 을, 덮개도 target 도 없으면 null 을 돌려준다. 덮개는 마우스를 받고({@code pointer-events:none}·
     * {@code visibility:hidden} 이 아님) 그 자리를 칠하는({@link UiPainter#paintsContent}, 투명도 0 이 아님) 상자다: 배경 없는 배치용 상자
     * (격자 위에 겹친 전체 크기 줄 등)는 덮지 않는다. 주인 대신 그 {@code ::before}/{@code ::after} 상자가 그 자리를 칠해도 주인이 덮개다
     * (가상 요소의 마우스는 주인이 받는다). target 은 pointer-events 와 상관없이 닿는다: 상속된 {@code none} 때문에 아래에 그린
     * 상자가 덮개로 잡히지 않게. target 의 조상은 target 아래에 그려지므로 덮개가 아니다. 판정은 마지막으로 그린 스타일로 한다.
     */
    private static LayoutBox cover(LayoutBox b, double x, double y, LayoutBox target) {
        if (b == target) return target;
        if (!b.visible()) return null;
        StyleMap s = drawn(b);
        if (UiPainter.opacity(s) <= 0f) return null;                        // 이 가지는 보이지 않는다(target 이 여기 있으면 shown 이 이미 걸렀다)
        if (b.paintMatrix != null) {
            dev.magyul.betteruiux.core.layout.Affine inv = b.paintMatrix.inverse();
            if (inv == null) return null;
            double nx = inv.x(x, y), ny = inv.y(x, y);
            x = nx;
            y = ny;
        }
        if (!b.contains((int) Math.floor(x), (int) Math.floor(y))) return null;
        java.util.List<LayoutBox> order = b.paintOrder();
        boolean takes = !"none".equalsIgnoreCase(s.get("pointer-events"));
        for (int i = order.size() - 1; i >= 0; i--) {
            LayoutBox c = order.get(i);
            if (c.synthetic) {
                // ::before/::after 는 hit 처럼 주인이 마우스를 받는다: 그 자리를 칠하면 주인이 덮개다(배경 없는 주인의 ::after 어둡게 덮기 등).
                // 그리기 순서 그대로 보므로 조상의 ::after 는 target 위에, ::before 는 아래에 있다
                if (takes && pseudoPaintsAt(c, x, y)) return b;
                continue;
            }
            LayoutBox r = cover(c, x, y, target);
            if (r != null) return r;
        }
        if (!takes || !UiPainter.paintsContent(b, s)) return null;
        for (LayoutBox p = target.parent; p != null; p = p.parent) if (p == b) return null;
        return b;
    }

    /** 가상 요소 상자 {@code pb} 가 점 (x, y)(주인의 좌표)를 칠하는가: 보이고, 자기 사각형 안이고, 마우스를 받고, 무언가를 칠한다. */
    private static boolean pseudoPaintsAt(LayoutBox pb, double x, double y) {
        if (!pb.visible()) return false;
        StyleMap s = drawn(pb);
        if (UiPainter.opacity(s) <= 0f || "none".equalsIgnoreCase(s.get("pointer-events"))) return false;
        if (pb.paintMatrix != null) {
            dev.magyul.betteruiux.core.layout.Affine inv = pb.paintMatrix.inverse();
            if (inv == null) return false;
            double nx = inv.x(x, y), ny = inv.y(x, y);
            x = nx;
            y = ny;
        }
        return pb.contains((int) Math.floor(x), (int) Math.floor(y)) && UiPainter.paintsContent(pb, s);
    }

    private UiNode buttonNode(LayoutBox from) {
        for (LayoutBox b = from; b != null; b = b.parent) {
            // button, 그리고 onClick 이 붙은 다른 요소(웹처럼): 자식 위에서 눌러도 가장 가까운 조상이 받는다
            if (isButton(b)) return b.node;
        }
        return null;
    }

    /** 누르면 동작하는 단추인가: 켜진 button, onClick 이 붙은 다른 요소, 폼 단추. */
    private boolean isButton(LayoutBox b) {
        return (b.tag().equals("button") || b.style.get("onclick") != null || formButton(b.node) != null) && b.enabled();
    }

    public LayoutBox findById(String id) { return layout == null ? null : find(layout, id); }

    private LayoutBox find(LayoutBox b, String id) {
        if (id.equals(b.id())) return b;
        for (LayoutBox c : b.children) {
            LayoutBox r = find(c, id);
            if (r != null) return r;
        }
        return null;
    }

    UiElement element(UiNode node) { return elements.computeIfAbsent(node, n -> new UiElement(this, n)); }

    /** 노드의 요소 핸들(이 문서에 붙지 않은 노드도 된다: 스크립트가 만든 분리된 노드). */
    public UiElement elementOf(UiNode node) { return element(node); }

    /** 선택자에 맞는 첫 요소(없으면 null). 레이아웃 전에도 동작한다. @throws IllegalArgumentException 잘못된 선택자 */
    public UiElement query(String selector) { return queryAll(selector).stream().findFirst().orElse(null); }

    /** 선택자에 맞는 모든 요소(문서 순서). */
    public List<UiElement> queryAll(String selector) { return queryFrom(root, selector, true); }

    List<UiElement> queryFrom(UiNode scope, String selector, boolean includeScope) {
        Selector sel = Selector.parse(selector);
        List<UiElement> out = new ArrayList<>();
        collect(scope, sel, includeScope, out);
        return out;
    }

    private void collect(UiNode n, Selector sel, boolean include, List<UiElement> out) {
        if (include && sel.matches(n)) out.add(element(n));
        for (UiNode c : n.children()) collect(c, sel, true, out);
    }

    // ---- 이벤트 ----

    /**
     * 선택자 위임 핸들러: 선택자에 맞는 요소(나중에 추가된 요소 포함)에서 일어난 이벤트를 받는다.
     *
     * @return 등록 해제 함수
     */
    public Runnable on(String selector, UiEvent.Type type, UiEvent.Handler handler) {
        return addHandler(null, Selector.parse(selector), type, handler);
    }

    Runnable addHandler(UiNode node, Selector selector, UiEvent.Type type, UiEvent.Handler handler) {
        HandlerReg reg = new HandlerReg(node, selector, type, handler);
        handlers.add(reg);
        return () -> handlers.remove(reg);
    }

    private boolean dispatch(UiEvent.Type type, UiNode target, int x, int y, int button) {
        if (handlers.isEmpty()) return false;
        return dispatch(new UiEvent(type, element(target), x, y, button), target);
    }

    private boolean dispatch(UiEvent ev, UiNode target) {
        UiEvent.Type type = ev.type();
        boolean handled = false;
        for (UiNode n = target; n != null && !ev.isPropagationStopped(); n = n.parent()) {
            ev.setCurrent(element(n));
            for (HandlerReg r : List.copyOf(handlers)) {
                if (r.type() != type) continue;
                boolean match = r.node() != null ? r.node() == n : r.selector().matches(n);
                if (!match) continue;
                handled = true;
                try {
                    r.handler().handle(ev);
                } catch (RuntimeException ex) {
                    reportHandlerError(String.valueOf(type), ex);
                }
                if (ev.isPropagationStopped()) break;
            }
        }
        return handled;
    }

    // ---- 입력 ----

    /** 포커스를 옮긴다(null 이면 해제). 이전/새 위젯에 {@link UiWidget#focusChanged} 를 알린다. */
    public void focus(UiElement el) {
        UiNode next = el == null ? null : el.node();
        if (next == focusNode) return;
        UiNode old = focusNode;
        focusNode = next;
        notifyFocus(old, false);
        notifyFocus(next, true);
        if (next != null) narrate(next);
        if (scriptEvents == null) return;
        if (old != null) {
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("bubbles", false);
            fire("blur", old, f, false, null);
            fire("focusout", old, new LinkedHashMap<>(), false, null);
        }
        if (next != null) {
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("bubbles", false);
            fire("focus", next, f, false, null);
            fire("focusin", next, new LinkedHashMap<>(), false, null);
        }
    }

    // ---- 내레이터(화면 낭독) ----

    private volatile java.util.function.Consumer<String> narrator;
    private UiNode narratedHover;

    /** 내레이터에 글을 넘기는 곳(백엔드가 게임 내레이터를 연결한다, 켜져 있을 때만 읽는다). */
    public void setNarrator(java.util.function.Consumer<String> n) { this.narrator = n; }

    /** 요소를 읽을 글: 이름({@code aria-label}/글자/placeholder/tooltip) + 역할 + 상태. 읽을 것이 없으면 null. */
    public String narration(UiElement el) {
        lock.lock();
        try {
            return UiNarration.text(this, el.node());
        } finally {
            lock.unlock();
        }
    }

    private void narrate(UiNode n) {
        java.util.function.Consumer<String> sink = narrator;
        if (sink == null) return;
        String t = UiNarration.text(this, n);
        if (t != null && !t.isBlank()) sink.accept(t);
    }

    private void notifyFocus(UiNode n, boolean focused) {
        LayoutBox b = n == null ? null : boxes.get(n);
        if (b != null && b.widget != null) b.widget.focusChanged(element(n), focused);
    }

    boolean isFocused(UiElement el) { return focusNode != null && focusNode == el.node(); }

    /** 지금 포커스를 가진 요소(없으면 null). */
    public UiElement focusedElement() { return focusNode == null ? null : element(focusNode); }

    /**
     * 글자 입력 칸({@link UiWidget#acceptsText}: textfield, textarea, number)에 포커스가 있는가. 그러면 호스트는 글자 키를
     * 게임·컨테이너 단축키(E, Q, 숫자 키)나 레시피 책보다 먼저 문서에 준다(screen-replace-plan 4.2). 잠금 안에서 읽는다.
     */
    public boolean textEntryFocused() {
        lock.lock();
        try {
            LayoutBox b = focusNode == null ? null : boxes.get(focusNode);
            // 비활성·읽기 전용 칸은 글을 받지 않는다: 키가 컨테이너(E 닫기, 1-9)로 간다(code-issues 8.14-12)
            return b != null && b.widget != null && b.enabled() && b.widget.acceptsText();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 포커스를 푼다(blur/focusout, 글 입력 끄기). 문서 밖의 것(슬롯, 레시피 책, 연결한 바닐라 위젯)이 클릭을 받았거나 화면을 떠날 때
     * 호스트가 부른다: 바닐라가 바깥 클릭과 화면 바꾸기에 포커스를 푸는 것과 같다(screen-replace-plan 4.3). 스크립트가 바쁘면 다른 입력처럼 줄을 선다.
     */
    public void blur() {
        input(() -> {
            focus(null);
            applyDirty();
            return false;
        });
    }

    /** 글자 입력 칸(textfield, textarea, number)에 포커스가 있으면 글자 커서의 화면 위치 {x, y, 높이}(IME 조합창 위치), 아니면 null. */
    public int[] caretScreen() {
        lock.lock();
        try {
            LayoutBox b = focusNode == null ? null : boxes.get(focusNode);
            if (b != null && b.widget instanceof MoreWidgets.TextArea ta) return ta.caret();
            if (b != null && b.widget instanceof MoreWidgets.NumberInput n) return n.caret();
            return b != null && b.widget instanceof BuiltinWidgets.TextField t ? t.caret() : null;
        } finally {
            lock.unlock();
        }
    }

    void openPopup(UiElement el) { popupNode = el.node(); }

    private void closePopupNow() {
        LayoutBox b = popupNode == null ? null : boxes.get(popupNode);
        if (b != null && b.widget != null) b.widget.closePopup();
        popupNode = null;
    }

    /** 맨 위에서 입력을 막는 {@code <dialog>} (없으면 null). */
    private LayoutBox modalDialog() { return layout == null ? null : findModal(layout); }

    private LayoutBox findModal(LayoutBox b) {
        LayoutBox found = null;
        for (LayoutBox c : b.children) {
            LayoutBox r = findModal(c);
            if (r != null) found = r;
        }
        if (found != null) return found;
        return b.tag().equals("dialog") && b.visible() && !"false".equalsIgnoreCase(b.node.attr("modal")) ? b : null;
    }

    private static boolean isInside(LayoutBox b, LayoutBox ancestor) {
        for (LayoutBox x = b; x != null; x = x.parent) if (x == ancestor) return true;
        return false;
    }

    public boolean mousePressed(int x, int y, int button) {
        markUserInput();
        if (button >= 0 && button < 31) userButtonsDown |= 1 << button;
        return input(() -> doMousePressed(x, y, button));
    }

    /**
     * 문서 여럿이 위에서부터 차례로 받는 누르기(HUD: 위 문서가 소비하지 않으면 아래 문서로 간다). {@link #mousePressed} 와 같지만
     * 이 문서가 누름을 <b>받을 때만</b> 실제 사용자 입력으로 친다: 소비하거나(버튼·위젯·열린 팝업·대화상자·오른쪽 클릭 메뉴),
     * 누른 요소의 경로에 스크립트의 pointerdown/pointerup/click/dblclick/contextmenu 리스너가 있을 때. 표시만 하는 요소나 빈 곳을
     * 지나간 누름은 이 문서의 스크립트에 사용자 활성화를 주지 않는다(그 버튼의 떼기도 세지 않는다). 치는 때는 스크립트에 이벤트를 보내기 전이다.
     * 스크립트가 바빠 누름이 줄을 서면 "줄 섰으니 소비" 로 보지 않고, 지금 레이아웃으로 받을지 가늠해({@link #predictsPress}) 돌려주고
     * 그 자리에서 사용자 입력으로 친다(줄 선 누름이 나중에 돌 때는 다시 세지 않는다). 그래야 바쁜 위 문서가 아래 문서의 누름을 삼키지 않고,
     * 바로 뒤의 떼기가 버튼 표시를 늦게 보지 않는다.
     */
    public boolean mousePressedLayered(int x, int y, int button) {
        lock.lock();
        try {
            if (!scriptBusy) {
                drainInput();
                pumpDefaults();
                takeButton = button;
                try {
                    return doMousePressed(x, y, button);
                } finally {
                    takeButton = -1;
                }
            }
            boolean take = predictsPress(x, y, button);
            if (take) {
                markUserInput();
                if (button >= 0 && button < 31) userButtonsDown |= 1 << button;
            }
            deferredInput.add(() -> doMousePressed(x, y, button));    // takeButton 은 -1: 다시 세지 않는다
            return take;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 문서 여럿이 위에서부터 차례로 받는 휠(HUD). {@link #mouseScrolled} 와 같지만 스크립트가 바빠 줄을 서면 지금 레이아웃으로
     * 받을지 가늠해 돌려준다(위젯이나 wheel 리스너가 있는 요소 위인가).
     */
    public boolean mouseScrolledLayered(int x, int y, double amount) {
        lock.lock();
        try {
            if (!scriptBusy) {
                drainInput();
                pumpDefaults();
                return doMouseScrolled(x, y, amount);
            }
            boolean take = predictsScroll(x, y);
            deferredInput.add(() -> doMouseScrolled(x, y, amount));
            return take;
        } finally {
            lock.unlock();
        }
    }

    /** 스크립트가 바쁠 때 이 문서가 누름을 받을지 어림한다({@link #doMousePressed} 가 소비하거나 {@link #takePress} 하는 조건). 락을 잡고. */
    private boolean predictsPress(int x, int y, int button) {
        if (layout == null) return false;
        if (popupNode != null || modalDialog() != null) return true;
        LayoutBox hit = hitTest(x, y);
        if (hit == null) return false;
        if (button == 0 && buttonNode(hit) != null) return true;
        if (scriptListensToPress(hit.node)) return true;
        for (LayoutBox b = hit; b != null; b = b.parent) {
            if (button == 2) {
                String sel = b.node.attr("context-menu");
                if (sel != null && !sel.isBlank()) return true;
            }
            if (b.widget != null && b.enabled()) return true;
        }
        return false;
    }

    /**
     * 이 점의 누름을 받을 상호작용 요소가 뿌리 아래에 있는가: 그 점·단추를 받는 위젯({@link UiWidget#takesPress}, scroll 의 몸통·표시만 하는 위젯은
     * 아니다), 단추·{@code onClick}, 그 요소(뿌리 빼고)나 조상에 붙은 누르기·떼기·클릭 스크립트 리스너나 Java 처리기. 오른쪽 클릭 메뉴는
     * {@link #openContextMenu} 처럼 뿌리의 것도 센다. 빈 곳·뿌리만 지나거나 document·window·뿌리의 리스너만 있으면 false 다
     * ({@link #mousePressed} 는 그런 리스너만 있어도, 스크립트가 바쁘기만 해도 썼다고 한다). 열린 드롭다운·모달은 보지 않는다(부르는 쪽이 먼저 본다).
     * 대체된 컨테이너 화면이 바닐라(바깥 버리기, 호스트 자식)를 문서보다 먼저 부를지 정한다(screen-replace-plan 4.0 의 9단계·4.5, code-issues 8.5-24).
     */
    public boolean pressTargetAt(int x, int y, int button) {
        lock.lock();
        try {
            if (layout == null) return false;
            LayoutBox hit = hitTest(x, y);
            if (hit == null) return false;
            if (button == 2 && contextMenuFor(hit) != null) return true;  // 뿌리의 메뉴도 연다({@link #openContextMenu}): 바닐라가 먼저 빠른 제작을 시작하지 않게
            if (hit == layout) return false;
            ScriptEvents se = scriptEvents;
            if (se != null) for (String t : PRESS_EVENTS) if (se.wantsOnElement(t, hit.node)) return true;
            List<HandlerReg> regs = handlers.isEmpty() ? List.of() : List.copyOf(handlers);
            for (LayoutBox b = hit; b != null && b != layout; b = b.parent) {
                if (b.widget != null && b.enabled()) {                    // 위젯이 그 점·단추를 받을 때만: 화면을 덮는 scroll 의 몸통은 아니다
                    int[] at = local(b, x, y);
                    if (b.widget.takesPress(element(b.node), at[0], at[1], button)) return true;
                }
                if (button == 0 && isButton(b)) return true;
                for (HandlerReg r : regs) {
                    if (r.type() != UiEvent.Type.PRESS && r.type() != UiEvent.Type.RELEASE && r.type() != UiEvent.Type.CLICK) continue;
                    if (r.node() != null ? r.node() == b.node : r.selector().matches(b.node)) return true;
                }
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 휠을 바닐라보다 문서에 먼저 줄 곳인가({@link #pressTargetAt} 의 휠판, code-issues 8.14-3): 뿌리 아래의 요소 중 휠을 받는 위젯(scroll, slider 등)이나
     * {@code wheel} 리스너가 있는 요소 위. 뿌리·document·window 의 리스너나 빈 곳이면 false 라서 호스트가 바닐라(레시피 책 쪽 넘기기 등)에 먼저 준다.
     */
    public boolean wheelTargetAt(int x, int y) {
        lock.lock();
        try {
            if (layout == null || popupNode != null) return false;
            if (fullscreenBox() != null) return true;
            LayoutBox hit = hitTest(x, y);
            if (hit == null || hit == layout) return false;
            ScriptEvents se = scriptEvents;
            if (se != null && se.wantsOnElement("wheel", hit.node)) return true;
            for (LayoutBox b = hit; b != null && b != layout; b = b.parent) if (b.widget != null && b.enabled()) return true;
            return false;
        } finally {
            lock.unlock();
        }
    }

    /** 스크립트가 바쁠 때 이 문서가 휠을 받을지 어림한다({@link #doMouseScrolled}). 락을 잡고. */
    private boolean predictsScroll(int x, int y) {
        if (layout == null || popupNode != null) return false;
        LayoutBox hit = hitTest(x, y);
        if (hit == null) return false;
        ScriptEvents se = scriptEvents;
        if (se != null && se.wants("wheel", hit.node)) return true;
        for (LayoutBox b = hit; b != null; b = b.parent) if (b.widget != null && b.enabled()) return true;
        return false;
    }

    /** {@link #mousePressedLayered} 로 처리 중인 버튼(아니면 -1). 렌더 스레드 전용. */
    private int takeButton = -1;

    /**
     * 누름을 취소한다: 누른 채 화면을 떠났다(호스트의 {@code removed()}). 뗌이 이 문서에 오지 않으므로 누름 상태(누른 요소·버튼·위젯,
     * 팝업 끌기, 눌린 버튼 비트)를 지우고 누른 요소에 {@code pointercancel} 을 보낸다. click·onclick 은 없다(code-issues 8.11-1).
     */
    public void cancelPress() {
        input(() -> {
            UiNode down = pressNode;
            boolean any = down != null || pressWidget != null || popupDrag != null || fullscreenPress != null || buttonsDown != 0;
            pressNode = null;
            pressButton = null;
            pressWidget = null;
            popupDrag = null;
            fullscreenPress = null;
            buttonsDown = 0;
            userButtonsDown = 0;
            takeButton = -1;
            if (!any) return false;
            if (down != null && layout != null) fire("pointercancel", down, pointerFields(down, mouseX, mouseY, 0, 0), false, null);
            applyDirty();
            return true;
        });
    }

    /** {@link #mousePressedLayered} 의 누름을 이 문서가 받았다: 지금 실제 입력으로 친다(한 번만). */
    private void takePress() {
        if (takeButton < 0) return;
        markUserInput();
        if (takeButton < 31) userButtonsDown |= 1 << takeButton;
        takeButton = -1;
    }

    /** 누른 요소의 경로에 누르기/떼기/클릭을 듣는 스크립트 리스너가 있는가. */
    private boolean scriptListensToPress(UiNode n) {
        ScriptEvents se = scriptEvents;
        if (se == null || n == null) return false;
        for (String t : PRESS_EVENTS) if (se.wants(t, n)) return true;
        return false;
    }

    private static final List<String> PRESS_EVENTS = List.of("pointerdown", "pointerup", "click", "dblclick", "contextmenu");

    /**
     * 사용자가 이 문서를 떠났다(HUD 마우스 키를 뗐다): 잠깐 열린 것을 닫는다. 열린 드롭다운(팝업)과 popover(오른쪽 클릭 메뉴 포함)를 닫고
     * 포커스를 푼다(blur/focusout, popover 의 toggle 만 생기고 click·change 는 없다). 키보드를 받지 않는 문서에 글자 커서가 남지 않게 한다.
     */
    public void dismissTransient() {
        input(() -> {                                              // 스크립트가 바쁘면 다른 입력처럼 줄을 선다
            closePopupNow();
            popupDrag = null;
            for (UiNode p : UiPopovers.open(root)) closePopover(p);
            focus(null);
            applyDirty();
            return false;
        });
    }

    /**
     * 마우스 버튼 번호는 DOM 관례를 따른다: 0=좌, 1=가운데, 2=우. 백엔드가 게임의 번호를 이 체계로 변환해서 넘긴다.
     *
     * @return 입력을 소비했으면 true (버튼 위 좌클릭이거나 핸들러가 처리함).
     */
    private boolean doMousePressed(int x, int y, int button) {
        if (layout == null) return false;
        if (fullscreenNode != null) {                              // 전체 화면 영상: 그 컨트롤이 모든 누름을 받는다(문서 좌표 그대로)
            LayoutBox fb = fullscreenBox();
            if (fb != null) {
                takePress();
                fullscreenPress = fb;
                fb.widget.mousePressed(element(fb.node), x, y, button);
                applyDirty();
                return true;
            }
        }
        if (popupNode != null) {                                   // 열린 드롭다운이 먼저 받는다(어디를 눌러도 닫힌다)
            takePress();
            LayoutBox pb = boxes.get(popupNode);
            boolean inside = pb != null && pb.widget != null && pb.widget.popupPressed(element(popupNode), x, y);
            if (inside && pb.widget.popupStaysOpen()) {            // 끌어서 고르는 팝업(색 고르개): 열어 둔 채 끌기를 준다
                popupDrag = pb;
                return true;
            }
            closePopupNow();
            return true;
        }
        closePopoversOutside(x, y);                                // 열린 popover 바깥(붙은 요소 빼고)을 누르면 닫는다. 누름은 그대로 아래로 간다
        LayoutBox hit = hitTest(x, y);
        if (button == 2 && openContextMenu(hit, x, y)) return true;
        LayoutBox modal = modalDialog();
        if (modal != null && (hit == null || !isInside(hit, modal))) {   // 대화상자 밖은 막는다
            takePress();
            return true;
        }
        pressNode = hit == null ? null : hit.node;
        pressShift = modShift;
        pressButton = button == 0 ? buttonNode(hit) : null;
        if (pressButton != null || scriptListensToPress(pressNode)) takePress();
        buttonsDown |= 1 << Math.min(button, 4);
        boolean handled = pressNode != null && dispatch(UiEvent.Type.PRESS, pressNode, x, y, button);
        if (handled) takePress();
        pressWidget = null;
        boolean[] pressed = {false};
        pressDefaultRan = false;
        Runnable def = () -> {                                     // 기본 동작: 위젯 누름 + 포커스 이동(pointerdown 을 취소하면 둘 다 없다)
            pressDefaultRan = true;
            LayoutBox focusTarget = null;
            for (LayoutBox b = hit; b != null; b = b.parent) {
                if (b.widget == null) continue;
                if (focusTarget == null && b.widget.focusable()) focusTarget = b;
                int[] at = local(b, x, y);
                if (b.enabled() && b.widget.mousePressed(element(b.node), at[0], at[1], button)) {
                    pressWidget = b;
                    pressed[0] = true;
                    takePress();                                    // 포커스 이벤트를 보내기 전에
                    break;
                }
            }
            if (pressWidget != null && pressWidget.widget.focusable()) focusTarget = pressWidget;
            focusByKeyboard = false;
            focus(focusTarget == null ? null : element(focusTarget.node));
        };
        boolean sent = fire("pointerdown", pressNode, pointerFields(pressNode, x, y, button, buttonsDown), true, def);
        applyDirty();
        return pressButton != null || handled || pressed[0] || sent;
    }

    public boolean mouseDragged(int x, int y) { return input(() -> doMouseDragged(x, y)); }

    /** 팝업 안에서 누른 채 끄는 위젯(없으면 null). */
    private LayoutBox popupDrag;

    private boolean doMouseDragged(int x, int y) {
        if (fullscreenPress != null) {
            if (fullscreenPress.widget != null) fullscreenPress.widget.mouseDragged(element(fullscreenPress.node), x, y);
            return true;
        }
        if (popupDrag != null) {
            if (popupDrag.widget != null) popupDrag.widget.popupDragged(element(popupDrag.node), x, y);
            return true;
        }
        if (pressWidget == null && defaults.isEmpty()) return false;
        perform(() -> {                                          // 보류된 누름이 있으면 그 뒤에 처리한다
            if (pressWidget == null) return;
            int[] at = local(pressWidget, x, y);
            pressWidget.widget.mouseDragged(element(pressWidget.node), at[0], at[1]);
        });
        applyDirty();                                           // 같은 프레임의 다음 입력이 새 레이아웃을 보도록
        return true;
    }

    public boolean mouseScrolled(int x, int y, double amount) { return input(() -> doMouseScrolled(x, y, amount)); }

    /** 휠(양수=위로). 마우스 아래에서 안쪽부터 바깥쪽으로 올라가며 처음 처리하는 위젯(예: scroll)이 받는다. */
    private boolean doMouseScrolled(int x, int y, double amount) {
        if (layout == null || popupNode != null) return false;
        LayoutBox fsb = fullscreenBox();
        if (fsb != null) {
            fsb.widget.mouseScrolled(element(fsb.node), x, y, amount);
            applyDirty();
            return true;
        }
        LayoutBox hit = hitTest(x, y);
        boolean[] used = {false};
        Runnable def = () -> {
            for (LayoutBox b = hit; b != null; b = b.parent) {
                if (b.widget == null || !b.enabled()) continue;
                int[] at = local(b, x, y);
                if (b.widget.mouseScrolled(element(b.node), at[0], at[1], amount)) {
                    used[0] = true;
                    return;
                }
            }
        };
        UiNode target = hit == null ? null : hit.node;
        Map<String, Object> f = pointerFields(target, x, y, 0, buttonsDown);
        f.put("deltaX", 0.0);
        f.put("deltaY", -amount * 100);                          // 브라우저처럼 아래로 굴리면 양수(픽셀 단위 근사)
        f.put("deltaMode", 0);
        boolean sent = fire("wheel", target, f, true, def);
        if (used[0]) applyDirty();
        return used[0] || sent;
    }

    public boolean keyPressed(UiKey key, boolean ctrl, boolean shift) { return keyPressed(key, ctrl, shift, null); }

    /**
     * 키 정보(DOM 의 {@code key}/{@code code}, Alt/Meta)를 함께 넘기는 키 입력. info 가 null 이면 UiKey 에서 만든다.
     * 스크립트에 {@code keydown} 이 가고, 위젯 처리(글자 편집, 포커스 이동, 버튼 누름)는 그 기본 동작이다.
     */
    public boolean keyPressed(UiKey key, boolean ctrl, boolean shift, UiKeyInfo info) {
        if (userKeysReleased.contains(keyCode(key, info))) markUserInput();
        if (key == UiKey.ESCAPE && scriptBusy) return false;                 // 스크립트가 바빠도 Esc(화면 닫기)는 게임이 바로 처리한다
        return input(() -> {
            UiKeyInfo k = info != null ? info : UiKeyInfo.of(key);
            setModifiers(shift, ctrl, k.alt(), k.meta());
            currentKey = k;
            boolean[] used = {false};
            keyDefaultRan = false;
            Runnable def = () -> {
                keyDefaultRan = true;
                used[0] = doKeyPressed(key, ctrl, shift, k);
            };
            boolean cancelable = key != UiKey.ESCAPE;                // Esc 는 막을 수 없다(화면 닫기가 게임 쪽 처리라서)
            boolean sent = fire("keydown", keyTarget(), keyFields(k, false), cancelable, def);
            return used[0] || sent && defaults.size() > 0;
        });
    }

    /** 키를 뗐다: 스크립트에 {@code keyup}(기본 동작 없음). */
    public boolean keyReleased(UiKey key, boolean ctrl, boolean shift, UiKeyInfo info) {
        userKeysReleased.add(keyCode(key, info));
        return input(() -> {
            UiKeyInfo k = info != null ? info : UiKeyInfo.of(key);
            setModifiers(shift, ctrl, k.alt(), k.meta());
            return fire("keyup", keyTarget(), keyFields(k, false), false, null);
        });
    }

    /** 지금 처리 중인 키의 정보(위젯이 UiKey 로 알 수 없는 키 이름을 볼 때, {@code keybind}). */
    private volatile UiKeyInfo currentKey = UiKeyInfo.of(UiKey.OTHER);

    UiKeyInfo currentKey() { return currentKey; }

    /** 키 이벤트를 받을 요소: 포커스가 있는 요소, 없으면 루트. */
    private UiNode keyTarget() { return focusNode != null ? focusNode : root; }

    private Map<String, Object> keyFields(UiKeyInfo k, boolean repeat) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", k.key());
        m.put("code", k.code());
        m.put("repeat", repeat);
        modifierFields(m);
        return m;
    }

    /** 포커스가 있는 위젯에 키를 준다. Tab/Shift+Tab 은 포커스 이동, Esc 는 포커스 해제. @return 처리했으면 true */
    private boolean doKeyPressed(UiKey key, boolean ctrl, boolean shift, UiKeyInfo k) {
        if (layout == null) return false;
        LayoutBox fsb = fullscreenBox();
        if (fsb != null) {                                          // 전체 화면: Esc 는 화면을 닫지 않고 전체 화면만 끝낸다
            if (key == UiKey.ESCAPE) exitFullscreen();
            else fsb.widget.keyPressed(element(fsb.node), key, ctrl, shift);
            applyDirty();
            return true;
        }
        if (popupNode != null) {
            LayoutBox pb = boxes.get(popupNode);
            boolean used = pb != null && pb.widget != null && pb.widget.popupKey(element(popupNode), key);
            if (!used && key == UiKey.ESCAPE) closePopupNow();
            if (pb == null || pb.widget == null || !pb.widget.popupOpen()) popupNode = null;
            applyDirty();
            return true;
        }
        LayoutBox fb = focusNode == null ? null : boxes.get(focusNode);
        if (fb != null && fb.widget != null && fb.widget.keyPressed(element(focusNode), key, ctrl, shift)) {
            applyDirty();
            return true;
        }
        // <shortcut key="ctrl+s" onPress="...">: 무언가에 포커스가 있으면(글자 입력 중일 수 있다) Ctrl/Alt/Meta 가 붙은 것만
        UiNode sc = k == null ? null : Shortcuts.find(root, k, ctrl, shift, focusNode != null, this::interpolate);
        if (sc != null) {
            String a = sc.attr("onPress");
            if (a == null) a = sc.attr("onpress");
            if (a != null && !a.isBlank()) fireAction(element(sc), a.trim());
            applyDirty();
            return true;
        }
        if (fb != null && fb.widget == null && fb.tag().equals("button") && (key == UiKey.ENTER || key == UiKey.SPACE)) {
            fireAction(focusNode);                              // 포커스가 있는 버튼은 Enter/Space 로 누른다
            applyDirty();
            return true;
        }
        if (key == UiKey.ESCAPE) {                                 // Esc: 맨 위의 열린 popover 부터 닫는다
            List<UiNode> open = UiPopovers.open(root);
            if (!open.isEmpty()) {
                closePopover(open.get(open.size() - 1));
                return true;
            }
        }
        if (key == UiKey.TAB) return moveFocus(shift ? -1 : 1);
        if (key == UiKey.ESCAPE && focusNode != null) {
            focus(null);
            return true;
        }
        return false;
    }

    /** 직전 keydown 의 기본 동작이 실행됐는지(취소됐으면 뒤따르는 글자도 넣지 않는다, 브라우저와 같다). */
    private boolean keyDefaultRan = true;

    /** 직전 keydown 의 기본 동작이 돌았는가(스크립트가 취소하지 않았다). 호스트가 문서가 쓰지 않은 키를 게임 동작에 쓸지 정한다(F10e-7). */
    public boolean keyDefaultRan() { return keyDefaultRan; }

    /** 직전 pointerdown 의 기본 동작이 돌았는가(스크립트가 취소하지 않았다). 팩 화면의 바깥 버리기가 본다(F10e-7, D34). */
    public boolean pressDefaultRan() { return pressDefaultRan; }

    private boolean pressDefaultRan = true;

    /** 이 점에서 뿌리(또는 아무것도) 말고는 맞는 요소가 없는가: 패널·격자·글자 위가 아닌 빈 곳(F10e-7 의 바깥, D34). */
    public boolean emptyAt(int x, int y) {
        lock.lock();
        try {
            if (layout == null) return true;
            LayoutBox hit = hitTest(x, y);
            return hit == null || hit == layout;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 글자 입력: 스크립트에 {@code beforeinput}(inputType = insertText, data = 그 글자, 취소 가능)이 가고, 글자 넣기가 기본 동작이다.
     * 같은 키의 keydown 이 취소됐으면 글자를 넣지 않는다.
     */
    public boolean charTyped(char c) {
        return input(() -> {
            boolean[] used = {false};
            Runnable def = () -> {
                if (keyDefaultRan) used[0] = doCharTyped(c);
            };
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("data", String.valueOf(c));
            f.put("inputType", "insertText");
            f.put("isComposing", false);
            if (focusNode != null && UiNode.flagValue(focusNode.attr("readonly"))) {   // 읽기 전용 칸: HTML 처럼 beforeinput 이 없다(code-issues 8.15-6)
                def.run();
                return used[0];
            }
            boolean sent = fire("beforeinput", keyTarget(), f, true, def);
            return used[0] || sent && defaults.size() > 0;
        });
    }

    private boolean doCharTyped(char c) {
        LayoutBox fsb = fullscreenBox();
        if (fsb != null) {
            fsb.widget.charTyped(element(fsb.node), c);
            applyDirty();
            return true;
        }
        LayoutBox fb = focusNode == null ? null : boxes.get(focusNode);
        boolean used = fb != null && fb.widget != null && fb.widget.charTyped(element(focusNode), c);
        if (used) applyDirty();
        return used;
    }

    private boolean moveFocus(int dir) {
        List<LayoutBox> order = new ArrayList<>();
        collectFocusable(layout, order);
        if (order.isEmpty()) return false;
        int cur = -1;
        for (int i = 0; i < order.size(); i++) if (order.get(i).node == focusNode) cur = i;
        int next = cur < 0 ? (dir > 0 ? 0 : order.size() - 1) : (cur + dir + order.size()) % order.size();
        focusByKeyboard = true;
        focus(element(order.get(next).node));
        reveal(order.get(next));
        return true;
    }

    /**
     * Tab 으로 옮긴 포커스가 보이게 감싸는 {@code <scroll>}/{@code <list>} 를 민다(브라우저의 포커스 스크롤과 같다; 깨끗한 인스턴스 확인 2026-11-28:
     * 스크롤이 따라오지 않음). 안쪽 스크롤부터: 안쪽을 d 만큼 밀면 요소도 -d 만큼 옮겨진 것으로 보고 바깥을 계산한다.
     */
    private void reveal(LayoutBox target) {
        int x0 = target.x, y0 = target.y, x1 = target.x + target.w, y1 = target.y + target.h;
        for (LayoutBox p = target.parent; p != null; p = p.parent) {
            if (!(p.widget instanceof BuiltinWidgets.Scroll s) || !s.canScroll()) continue;
            boolean hz = s.horizontal();
            int lo = hz ? p.x : p.y, hi = hz ? p.x + p.w : p.y + p.h;
            int a = hz ? x0 : y0, b = hz ? x1 : y1;
            int d = a < lo ? a - lo : b > hi ? Math.min(b - hi, a - lo) : 0;    // 아래로 넘치면 아래끝을 맞추되 위끝이 잘리지 않게
            if (d == 0) continue;
            int before = s.scrollY();
            s.scrollBy(d);
            int moved = s.scrollY() - before;
            if (hz) { x0 -= moved; x1 -= moved; } else { y0 -= moved; y1 -= moved; }
        }
        applyDirty();                                                         // Tab 은 다른 입력처럼 끝에 반영하지 않으므로 여기서
    }

    private void collectFocusable(LayoutBox b, List<LayoutBox> out) {
        if (!b.visible()) return;
        if (hiddenVisibility(b)) {                         // 안 보이는 요소는 Tab 으로 고를 수 없다(자식은 visibility: visible 로 되돌릴 수 있다)
        } else if (b.widget != null && b.widget.focusable() && b.enabled()) out.add(b);
        else if (b.widget == null && b.tag().equals("button") && b.enabled()) out.add(b);   // 버튼도 Tab 으로 고를 수 있다
        for (LayoutBox c : b.children) collectFocusable(c, out);
    }

    public boolean mouseReleased(int x, int y, int button) {
        int bit = button >= 0 && button < 31 ? 1 << button : 0;
        if ((userButtonsDown & bit) != 0) {
            userButtonsDown &= ~bit;
            markUserInput();
        }
        return input(() -> doMouseReleased(x, y, button));
    }

    /** 누른 버튼 위에서 뗐을 때 {@code onClick} 액션을, 같은 요소에서 뗐을 때 CLICK 이벤트를 발생시킨다. */
    private boolean doMouseReleased(int x, int y, int button) {
        if (layout == null) return false;
        if (fullscreenPress != null) {
            LayoutBox fb = fullscreenPress;
            fullscreenPress = null;
            if (fb.widget != null) fb.widget.mouseReleased(element(fb.node), x, y, button);
            applyDirty();
            return true;
        }
        if (fullscreenNode != null) return true;
        if (popupDrag != null) {
            popupDrag = null;
            return true;
        }
        UiNode downNode = pressNode, downButton = pressButton;
        LayoutBox widgetBox = pressWidget;
        pressNode = null;
        pressButton = null;
        pressWidget = null;
        LayoutBox hit = hitTest(x, y);
        UiNode up = hit == null ? null : hit.node;
        buttonsDown &= ~(1 << Math.min(button, 4));
        boolean handled = false;
        if (up != null) handled |= dispatch(UiEvent.Type.RELEASE, up, x, y, button);
        boolean clicked = downNode != null && up == downNode;
        if (clicked) handled |= dispatch(UiEvent.Type.CLICK, up, x, y, button);
        boolean activates = downButton != null && buttonNode(hit) == downButton;
        // 기본 동작(click 을 취소하면 없다): 위젯 뗌(체크박스 토글 등) + 버튼의 onClick 액션
        Runnable def = () -> {
            if (widgetBox != null) {
                int[] at = local(widgetBox, x, y);
                widgetBox.widget.mouseReleased(element(widgetBox.node), at[0], at[1], button);
            }
            if (activates) fireAction(downButton);
        };
        boolean sent = false;
        if (up != null) sent |= fire("pointerup", up, pointerFields(up, x, y, button, buttonsDown), false, null);
        if (clicked && button == 0) {
            long now = clock.nowMillis();
            boolean dbl = lastClickNode == up && now - lastClickAt < 500;
            Map<String, Object> f = pointerFields(up, x, y, button, buttonsDown);
            f.put("detail", dbl ? 2 : 1);
            sent |= fire("click", up, f, true, def);
            if (dbl) {
                Map<String, Object> d = pointerFields(up, x, y, button, buttonsDown);
                d.put("detail", 2);
                sent |= fire("dblclick", up, d, false, null);
                lastClickNode = null;
            } else {
                lastClickNode = up;
                lastClickAt = now;
            }
        } else {
            if (clicked && button == 2) sent |= fire("contextmenu", up, pointerFields(up, x, y, button, buttonsDown), true, null);
            perform(def);                                        // 다른 곳에서 뗐다: 위젯 뗌은 언제나 한다
        }
        if (widgetBox != null) handled = true;
        applyDirty();
        return downButton != null || handled || sent;
    }

    private void fireAction(UiNode buttonNode) {
        LayoutBox box = boxes.get(buttonNode);
        String action = box == null ? null : box.style.get("onclick");
        if (action != null && !action.isBlank()) fireAction(element(buttonNode), action.trim());
        String type = formButton(buttonNode);                       // <button type="submit|reset"> 은 onClick 다음에 폼을 보내거나 되돌린다
        UiNode form = type == null ? null : UiForms.closestForm(buttonNode);
        if (form != null) {
            if (type.equals("submit")) submitForm(element(form));
            else resetForm(element(form));
        }
    }

    /** 폼 단추의 종류({@code submit}/{@code reset}), 아니면 null. */
    private static String formButton(UiNode n) {
        String t = n.attr("type");
        if (t == null) return null;
        t = t.trim().toLowerCase(java.util.Locale.ROOT);
        return t.equals("submit") || t.equals("reset") ? t : null;
    }

    // ---- popover / 오른쪽 클릭 메뉴 ----

    /** 오른쪽 클릭으로 연 popover 의 마우스 자리. */
    private final Map<UiNode, int[]> popoverPoints = new java.util.WeakHashMap<>();

    /** popover 를 연다. {@code x,y} 가 있으면 그 자리에(오른쪽 클릭 메뉴), 없으면 {@code for} 요소 옆에. */
    public void openPopover(UiElement popover, Integer x, Integer y) {
        lock.lock();
        try {
            if (x != null && y != null) popoverPoints.put(popover.node(), new int[] {x, y});
            else popoverPoints.remove(popover.node());
            popover.setAttr("open", "true");
            fire("toggle", popover.node(), new LinkedHashMap<>(Map.of("newState", "open")), false, null);
        } finally {
            lock.unlock();
        }
    }

    public void closePopover(UiElement popover) { closePopover(popover.node()); }

    private void closePopover(UiNode p) {
        if (!UiPopovers.isOpen(p)) return;
        popoverPoints.remove(p);
        element(p).setAttr("open", "false");
        fire("toggle", p, new LinkedHashMap<>(Map.of("newState", "closed")), false, null);
    }

    /** 누른 요소(또는 조상)의 {@code context-menu="#id"} 가 가리키는 popover 를 마우스 자리에 연다. */
    private boolean openContextMenu(LayoutBox hit, int x, int y) {
        UiElement menu = contextMenuFor(hit);
        if (menu == null) return false;
        takePress();                                                // toggle 을 보내기 전에
        openPopover(menu, x, y);
        return true;
    }

    /** 누른 요소에서 뿌리까지 처음 만나는 {@code context-menu} 가 가리키는 popover. 없거나 popover 가 아니면 null({@link #pressTargetAt} 도 쓴다). */
    private UiElement contextMenuFor(LayoutBox hit) {
        for (LayoutBox b = hit; b != null; b = b.parent) {
            String sel = b.node.attr("context-menu");
            if (sel == null || sel.isBlank()) continue;
            UiElement menu;
            try {
                menu = query(sel.trim());
            } catch (RuntimeException e) {
                menu = null;
            }
            return menu != null && UiPopovers.isPopover(menu.node()) ? menu : null;
        }
        return null;
    }

    // ---- 토스트 ----

    /** 잠깐 떴다 사라지는 알림 하나. */
    private record Toast(String text, String type, long start, long until) {}

    private final List<Toast> toasts = new ArrayList<>();
    private static final int MAX_TOASTS = 5;

    /**
     * 화면 오른쪽 위에 잠깐 알림을 띄운다(레이아웃과 상관없이 맨 위에 그린다, 누를 수 없다).
     * @param type {@code info}(기본) {@code success} {@code warn} {@code error}
     * @param durationMs 보이는 시간(0 이하면 3초, 최대 30초)
     */
    public void toast(String text, String type, int durationMs) {
        lock.lock();
        try {
            long now = clock.nowMillis();
            int d = durationMs <= 0 ? 3000 : Math.min(durationMs, 30_000);
            toasts.add(new Toast(text == null ? "" : text, type == null ? "info" : type, now, now + d));
            while (toasts.size() > MAX_TOASTS) toasts.remove(0);
        } finally {
            lock.unlock();
        }
    }

    /** 지금 떠 있는 알림 글자(테스트·스크립트용). */
    public List<String> toasts() {
        lock.lock();
        try {
            long now = clock.nowMillis();
            List<String> out = new ArrayList<>();
            for (Toast t : toasts) if (t.until() > now) out.add(t.text());
            return out;
        } finally {
            lock.unlock();
        }
    }

    private void paintToasts(UiGfx g) {
        if (toasts.isEmpty()) return;
        toasts.removeIf(t -> t.until() <= frameNow);
        int y = 4, lh = textMetrics.lineHeight();
        for (int i = toasts.size() - 1; i >= 0; i--) {                       // 새 것이 위에
            Toast t = toasts.get(i);
            int tw = Math.min(textMetrics.width(t.text()), Math.max(40, viewW / 2));
            int w = tw + 12, h = lh + 8, x = viewW - w - 4;
            long left = t.until() - frameNow;
            int alpha = left < 300 ? (int) (255 * left / 300) : 255;           // 마지막 0.3초 동안 사라진다
            int accent = switch (t.type()) {
                case "success" -> 0x55FF55;
                case "warn", "warning" -> 0xFFAA00;
                case "error" -> 0xFF5555;
                default -> 0x8AB4FF;
            };
            g.fillRect(x, y, w, h, (Math.max(0, alpha * 0xE8 / 255) << 24) | 0x161820);
            g.fillRect(x, y, 2, h, (alpha << 24) | accent);
            String shown = textMetrics.width(t.text()) > tw ? fitText(t.text(), tw) : t.text();
            g.drawText(shown, x + 7, y + 4, (alpha << 24) | 0xFFFFFF, false);
            y += h + 3;
        }
    }

    private String fitText(String s, int maxW) {
        int end = s.length();
        while (end > 0 && textMetrics.width(s.substring(0, end) + "...") > maxW) end--;
        return s.substring(0, end) + "...";
    }

    // ---- 폼 ----

    /** 폼 안 입력의 이름 → 값({@link UiForms#values}). */
    public Map<String, Object> formValues(UiElement form) {
        lock.lock();
        try {
            return UiForms.values(this, form.node());
        } finally {
            lock.unlock();
        }
    }

    /**
     * 폼을 보낸다: {@code required} 를 검사해 틀린 입력에 {@code aria-invalid}(선택자 {@code :invalid})를 달고 첫 것에 포커스를 준다.
     * 다 맞으면 스크립트에 {@code submit}(취소 가능, {@code detail} = 값)이 가고 폼의 {@code onSubmit} 액션이 기본 동작이다.
     * @return 검사를 통과했으면 true
     */
    public boolean submitForm(UiElement form) {
        lock.lock();
        try {
            List<UiNode> bad = UiForms.validate(this, form.node());
            if (!bad.isEmpty()) {
                focus(element(bad.get(0)));
                return false;
            }
            String action = form.attr("onSubmit");
            if (action == null) action = form.attr("onsubmit");
            String a = action == null || action.isBlank() ? null : action.trim();
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("detail", UiForms.values(this, form.node()));
            fire("submit", form.node(), f, true, a == null ? null : () -> fireAction(form, a));
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** 폼 안 입력을 처음 값으로 되돌린다(틀림 표시도 지운다). */
    public void resetForm(UiElement form) {
        lock.lock();
        try {
            UiForms.reset(this, form.node(), formInitial);
            fire("reset", form.node(), new LinkedHashMap<>(), false, null);
        } finally {
            lock.unlock();
        }
    }

    /** 요소의 값이 사용자 조작으로 바뀌었다: CHANGE 이벤트 + {@code onChange} 액션. */
    void fireChange(UiElement el) {
        UiForms.revalidate(this, el.node());                      // 틀렸던 칸을 고치면 바로 :invalid 를 푼다
        dispatch(UiEvent.Type.CHANGE, el.node(), 0, 0, 0);
        if (scriptEvents != null) {
            fire("input", el.node(), new LinkedHashMap<>(), false, null);
            fire("change", el.node(), new LinkedHashMap<>(), false, null);
        }
        String action = el.attr("onChange");
        if (action == null) action = el.attr("onchange");
        if (action != null && !action.isBlank()) fireAction(el, action.trim());
    }

    /** 글자 칸에서 Enter: 스크립트에 {@code submit}(취소 가능)이 가고, {@code onSubmit} 액션이 기본 동작이다. */
    void fireSubmit(UiElement el) {
        String action = el.attr("onSubmit");
        if (action == null) action = el.attr("onsubmit");
        UiNode form = action == null ? UiForms.closestForm(el.node()) : null;
        if (form != null) {                                        // 폼 안의 칸에서 Enter(칸 자체의 onSubmit 이 없을 때): 폼을 보낸다
            submitForm(element(form));
            return;
        }
        String a = action == null || action.isBlank() ? null : action.trim();
        fire("submit", el.node(), new LinkedHashMap<>(), true, a == null ? null : () -> fireAction(el, a));
    }

    /**
     * 스크립트의 {@code el.click()} 기본 동작: 버튼이면 onClick 액션, 체크박스/라디오/탭 같은 위젯이면 Space 를 누른 것처럼 동작한다.
     * 렌더 스레드에서 부를 것.
     */
    public void activate(UiElement el) {
        lock.lock();
        try {
            UiNode n = el.node();
            if (!root.isAncestorOf(n)) return;
            forceLayout();                                         // 스크립트가 방금 바꾼 속성(onClick 등)을 본다
            LayoutBox b = boxes.get(n);
            if (b != null && b.widget != null) {
                if (b.enabled()) b.widget.keyPressed(el, UiKey.SPACE, false, false);
            } else if (n.tag().equals("button")) {
                if (b == null || b.enabled()) fireAction(n);
            }
            applyDirty();
        } finally {
            lock.unlock();
        }
    }

    void fireAction(UiElement el, String action) {
        if (action.startsWith("script:")) {
            if (scriptDispatcher != null) scriptDispatcher.accept(el, action.substring(7).trim());
            else addRuntimeWarning(I18n.tr("better_uiux.doc.scripts_disabled", action));
            return;
        }
        if (action.startsWith("server:")) {
            if (serverDispatcher != null) serverDispatcher.accept(el, action.substring(7).trim());
            else addRuntimeWarning(I18n.tr("better_uiux.doc.server_action_unavailable", action));
            return;
        }
        switch (UiActions.dispatch(new UiActions.Context(this, el, action))) {
            case RAN -> { return; }
            case BLOCKED_FROM_SERVER -> {                          // 서버가 연 화면은 모드가 허락한 액션만 부른다(5.5-client-action-origin)
                addRuntimeWarning(I18n.tr("better_uiux.doc.action_not_from_server", action));
                return;
            }
            case MISSING -> { }
        }
        LayoutBox box = boxes.get(el.node());
        if (actionHandler != null) actionHandler.onAction(action, box);
        else addRuntimeWarning(I18n.tr("better_uiux.doc.unknown_action", action));
    }
}
