package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.doc.UiDocument;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * 대체한 바닐라 화면의 "그림자": 원래 화면을 실제로 만들어 {@code init} 까지 돌리되 보여 주지는 않는다.
 * 그동안 다른 모드의 init 훅(Fabric {@code ScreenEvents.AFTER_INIT}, NeoForge {@code ScreenEvent.Init.Post}, mixin)이 모두 돌기 때문에,
 * 그 모드들이 붙인 위젯을 모을 수 있다(<b>외래 위젯</b>). 외래 위젯은 uiml 의 {@code <mod-widgets>} 에 놓이거나, 놓을 자리가 없으면
 * 원래 좌표에 그대로 그려진다(정책 overlay). 그림자 화면의 tick/그리기/닫기 이벤트도 대신 일으켜 모드 오버레이가 유지되게 한다.
 *
 * <p>바닐라 위젯과 외래 위젯을 가르는 기준:
 * <ol>
 *   <li>로더의 가장 이른 init 후 훅에서 찍은 목록에 없으면(그 뒤 다른 모드의 훅이 붙였다) 외래</li>
 *   <li>마인크래프트 패키지 밖의 위젯 클래스면(mixin 으로 붙인 모드 위젯) 외래</li>
 *   <li>아는 화면에서, 일반 Button 인데 번역 키가 그 화면의 바닐라 키가 아니면 외래</li>
 * </ol>
 * 렌더 스레드에서만 쓴다.
 */
public final class ShadowScreen {
    /**
     * 외래 위젯 하나. id 는 이 그림자 안에서 고정이다(스크립트가 press(id) 로 누른다).
     * {@code onHost} 면 {@code widget} 은 원래 화면 쪽 위젯이 아니라 대체 화면(호스트)에 붙은 그 쌍둥이다({@link #foreign}): 호스트가 자기 자식으로 그리고 입력을 받는다.
     * {@code <mod-widgets>} 에 놓이면 다른 외래 위젯처럼 문서가 그리고 받는다({@link #hostTwinPlaced}).
     */
    public record Foreign(int id, AbstractWidget widget, String mod, String kind, String key, boolean onHost) {
        public String text() { return widget.getMessage().getString(); }
    }

    // ---- 로더의 가장 이른 init 후 훅 ----

    private static Screen initializing;
    private static List<GuiEventListener> earlySnapshot;

    /** 로더가 init 직후 다른 모드보다 먼저 부른다(그 시점의 위젯 = 바닐라 위젯). */
    static void onEarlyPostInit(Screen s) {
        if (s != null && s == initializing && earlySnapshot == null) earlySnapshot = new ArrayList<>(s.children());
    }

    // ---- 문서 → 그림자(<mod-widgets> 가 찾는다) ----

    private static final Map<UiDocument, ShadowScreen> BY_DOC = Collections.synchronizedMap(new WeakHashMap<>());

    public static ShadowScreen of(UiDocument doc) { return doc == null ? null : BY_DOC.get(doc); }

    void bind(UiDocument doc) {
        if (doc == null) return;
        BY_DOC.put(doc, this);
        boundDoc = doc;
    }

    void unbind(UiDocument doc) {
        if (doc == null) return;
        BY_DOC.remove(doc, this);
        if (boundDoc == doc) boundDoc = null;
    }

    /** 지금 묶인 문서({@code <mod-widgets>} 가 이번 프레임에 놓을 위젯을 배치로 미리 고른다). */
    private UiDocument boundDoc;

    // ---- 상태 ----

    public final Screen original;
    final String screenId;
    private final VanillaScreens.Entry entry;
    private final Map<AbstractWidget, Integer> ids = new IdentityHashMap<>();
    private int nextId = 1;
    private List<Foreign> foreign = List.of();
    private final Set<AbstractWidget> claimed = Collections.newSetFromMap(new IdentityHashMap<>());
    /**
     * 이번 프레임에 보이는 {@code <mod-widgets>} 가 맡는 위젯(배치로 고른다, {@link #expectPlacements}). 그리기가 놓는 것({@link #claimed})만 보면
     * 덮개 층(모달·popover)의 자리는 {@link #paintOverlay} 뒤에야 놓여, 처음 놓는 프레임에는 원래 자리에도 그려지고 빼는 프레임에는 어디에도 그려지지 않았다.
     * {@code <scroll>} 밖으로 다 밀린 자리는 그리기가 건너뛰어 위젯이 모드의 원래 자리로 돌아갔다(code-issues 8.14-10). 이제는 놓였지만 잘린 위젯은 숨는다.
     */
    private final Set<AbstractWidget> expected = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean expectedFresh;
    private final Map<AbstractWidget, int[]> home = new IdentityHashMap<>();       // 원래 화면이 정한 자리 [x, y, w]
    private AbstractWidget pressed;
    private Runnable onForeignChanged = () -> { };
    private String policy = "overlay";

    /**
     * 원래 화면이 컨테이너 화면인가. 그렇다면 메뉴를 대체 화면과 나눠 쓴다. 원래 화면의 {@code tick}·{@code added}·{@code removed} 는 그래도 돌린다
     * (신호기 단추, 대장장이 아이콘, 크리에이티브 전환, 슬롯 리스너 정리. screen-replace-plan 3.3). 클라이언트의 {@code AbstractContainerScreen.removed} 는
     * {@code menu.removed} 만 부르고 그것은 서버 플레이어에만 동작하므로 메뉴를 닫지 않는다. 대신 호스트가 자기 {@code removed} 에서 {@code menu.removed} 를 건너뛰어
     * 바닐라처럼 원래 화면을 거쳐 꼭 한 번 돈다.
     */
    final boolean container;
    /** 문서 요소를 이 화면의 바닐라 위젯에 묶는다({@code vanilla="..."}). */
    public final VanillaBinding binding = new VanillaBinding(this);

    ShadowScreen(Screen original) {
        this.original = original;
        this.container = original instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>;
        this.screenId = VanillaScreens.id(original);
        this.entry = VanillaScreens.entry(original);
    }

    void setPolicy(String p) { this.policy = p == null || p.isEmpty() ? "overlay" : p; }

    String policy() { return policy; }

    public void setOnForeignChanged(Runnable r) { this.onForeignChanged = r == null ? () -> { } : r; }

    /** 원래 화면을 이 크기로 만든다(처음이면 init, 다음부터는 크기 바꾸기). 외래 위젯 목록을 새로 만든다. */
    void init(int width, int height) {
        initializing = original;
        earlySnapshot = null;
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        net.minecraft.client.gui.screens.Screen before = gui.screen();
        try {
            if (original.width == 0 && original.height == 0) original.init(width, height);
            else original.resize(width, height);
        } finally {
            initializing = null;
        }
        if (gui.screen() != before) {
            // 원래 화면의 init 이 다른 화면을 열었다: 호스트는 대체를 포기한다. 그 화면의 위젯을 분류해 onForeignChanged 를 부르지 않는다(code-issues 8.11-7)
            earlySnapshot = null;
            return;
        }
        originAtInit = originOf(original);                                 // 모드의 init 후 훅이 위젯 자리를 잰 기준({@link #twins})
        List<GuiEventListener> base = earlySnapshot;
        earlySnapshot = null;
        classify(base);
    }

    private void classify(List<GuiEventListener> base) {
        Set<GuiEventListener> baseSet = null;
        if (base != null) {
            baseSet = Collections.newSetFromMap(new IdentityHashMap<>());
            baseSet.addAll(base);
        }
        List<Foreign> out = new ArrayList<>();
        home.clear();
        for (GuiEventListener c : original.children()) {
            if (!(c instanceof AbstractWidget w)) continue;
            if (isVanilla(w, baseSet)) continue;
            int id = ids.computeIfAbsent(w, k -> nextId++);
            out.add(new Foreign(id, w, ownerOf(w), kindOf(w), keyOf(w), false));
            home.put(w, new int[] {w.getX(), w.getY(), w.getWidth()});
        }
        boolean changed = !sameWidgets(out, foreign);
        foreign = List.copyOf(out);
        if (changed) onForeignChanged.run();
    }

    private static boolean sameWidgets(List<Foreign> a, List<Foreign> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i).widget() != b.get(i).widget()) return false;
        return true;
    }

    private boolean isVanilla(AbstractWidget w, Set<GuiEventListener> base) {
        if (base != null && !base.contains(w)) return false;
        if (!minecraftClass(w.getClass())) return false;
        if (entry != null && !entry.vanillaKeys().isEmpty() && w instanceof net.minecraft.client.gui.components.Button) {   // Button.Plain 등
            String key = keyOf(w);
            return key.isEmpty() || entry.vanillaKeys().contains(key);
        }
        return true;
    }

    private static boolean minecraftClass(Class<?> c) {
        String n = c.getName();
        return n.startsWith("net.minecraft.") || n.startsWith("com.mojang.");
    }

    static String keyOf(AbstractWidget w) {
        return w.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    static String kindOf(AbstractWidget w) {
        if (w instanceof net.minecraft.client.gui.components.Checkbox) return "checkbox";
        if (w instanceof net.minecraft.client.gui.components.AbstractSliderButton) return "slider";
        if (w instanceof net.minecraft.client.gui.components.EditBox) return "edit";
        if (w instanceof net.minecraft.client.gui.components.AbstractButton) return "button";
        return "other";
    }

    /** 위젯을 만든 모드 id(클래스가 마인크래프트 것이면 알 수 없어서 빈 문자열). */
    private static String ownerOf(AbstractWidget w) {
        Class<?> c = w.getClass();
        if (minecraftClass(c)) return "";
        String mod = ScreenHooks.get().modOf(c);
        return mod == null ? "" : mod;
    }

    /**
     * 외래 위젯 목록. 호스트에 쌍둥이가 있는 것은 같은 id·모드·글로 그 쌍둥이를 가리킨다({@link #twins}, {@link Foreign#onHost}). 빼지 않는다:
     * {@code <mod-widgets>} 가 호스트 쪽 단추를 놓고, 스크립트의 목록과 {@code press(id)} 도 그대로 쓴다.
     */
    public List<Foreign> foreign() {
        if (host == null || foreign.isEmpty()) return foreign;
        Map<AbstractWidget, AbstractWidget> twins = twins();
        if (twins.isEmpty()) return foreign;
        List<Foreign> out = new ArrayList<>(foreign.size());
        for (Foreign f : foreign) {
            AbstractWidget t = twins.get(f.widget());
            out.add(t == null ? f : new Foreign(f.id(), t, f.mod(), f.kind(), f.key(), true));
        }
        return List.copyOf(out);
    }

    Foreign find(int id) {
        for (Foreign f : foreign()) if (f.id() == id) return f;
        return null;
    }

    // ---- 호스트의 쌍둥이(screen-replace-plan 5.11, code-issues 8.5-37) ----

    /**
     * 대체 화면(컨테이너 호스트, 아니면 null). 그림자와 호스트가 둘 다 {@code Screen.init} 을 돌려 Fabric {@code AFTER_INIT}·NeoForge {@code Init.Post} 가
     * 두 번 오므로, 모든 컨테이너 화면을 꾸미는 모드(정렬 단추)는 위젯을 둘 다에 붙인다. 전에는 그림자 쪽도 외래 위젯으로 그려 단추가 둘이었다.
     * 호스트 쪽을 남긴다: 모드가 추적하는 살아 있는 화면에 붙어 있다. 자식은 그리기·클릭 때 읽어 init 뒤의 훅이 붙인 위젯도 센다.
     */
    private Screen host;

    void setHost(Screen host) { this.host = host; }

    /** 원래 화면과 호스트의 init 이 끝났을 때의 GUI 원점: 모드의 init 후 훅({@code AFTER_INIT}·{@code Init.Post})은 이 원점에서 위젯 자리를 정한다. */
    private int[] originAtInit = {0, 0}, hostOriginAtInit;

    /** 호스트의 {@code init} 이 끝났다(슬롯을 놓아 GUI 원점이 정해진 뒤, 모드의 init 후 훅 앞). 그 뒤 원점이 옮겨도 쌍둥이는 이 원점으로 잰다. */
    void hostInitialized() { if (host != null) hostOriginAtInit = originOf(host); }

    /** 대체 화면(컨테이너 호스트, 아니면 null). */
    Screen host() { return host; }

    private static final Set<String> TWIN_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("better_uiux");

    /**
     * 외래 위젯 → 호스트의 쌍둥이. 후보는 같은 클래스(그래서 같은 모드)이고 같은 글(번역 키, 없으면 보이는 글)인 호스트 자식이다. 짝은 하나씩만 짓는다:
     * 각 화면의 init 때 GUI 원점에서 잰 자리와 크기가 가장 가까운 짝부터 고르고, 호스트 위젯 하나는 한 외래 위젯의 쌍둥이만 된다. 전에는 같은 클래스·같은 글이면 모두
     * 쌍둥이로 쳐서, 글 없는 아이콘 단추 둘 중 원래 화면에만 붙은 것도 빠졌다. 어림이라 클래스마다 한 번 로그를 남긴다.
     * 두 번 오는 tick·그리기·닫기 이벤트는 막지 않는다: 원래 화면 클래스만 노리는 모드가 깨진다.
     */
    private Map<AbstractWidget, AbstractWidget> twins() {
        List<AbstractWidget> hs = new ArrayList<>();
        for (GuiEventListener c : host.children()) if (c instanceof AbstractWidget h) hs.add(h);
        if (hs.isEmpty()) return Map.of();
        // 자리는 두 화면의 init 때 원점에서 잰다: 모드는 그때의 leftPos/topPos 로 놓고, 호스트의 원점은 문서 배치가 바뀌면 나중에 옮긴다
        int[] so = originAtInit, ho = hostOriginAtInit != null ? hostOriginAtInit : originOf(host);
        List<long[]> pairs = new ArrayList<>();                             // {거리, 외래 번호, 호스트 번호}
        for (int i = 0; i < foreign.size(); i++) {
            AbstractWidget w = foreign.get(i).widget();
            String key = keyOf(w);
            for (int j = 0; j < hs.size(); j++) {
                AbstractWidget h = hs.get(j);
                if (h == w || h.getClass() != w.getClass()) continue;
                String hk = keyOf(h);
                if (!(key.isEmpty() && hk.isEmpty() ? h.getMessage().getString().equals(w.getMessage().getString()) : key.equals(hk))) continue;
                // 모드가 정한 자리로 잰다: <mod-widgets> 가 옮긴 자리로 재면 짝이 프레임마다 바뀐다
                int[] wa = home.getOrDefault(w, new int[] {w.getX(), w.getY(), w.getWidth()});
                int[] ha = movedHostWidgets.getOrDefault(h, new int[] {h.getX(), h.getY(), h.getWidth()});
                long d = (long) Math.abs((wa[0] - so[0]) - (ha[0] - ho[0])) + Math.abs((wa[1] - so[1]) - (ha[1] - ho[1]))
                        + Math.abs(wa[2] - ha[2]) + Math.abs(w.getHeight() - h.getHeight());
                pairs.add(new long[] {d, i, j});
            }
        }
        if (pairs.isEmpty()) return Map.of();
        pairs.sort((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : a[1] != b[1] ? Long.compare(a[1], b[1]) : Long.compare(a[2], b[2]));
        Map<AbstractWidget, AbstractWidget> out = new IdentityHashMap<>();
        Set<AbstractWidget> used = Collections.newSetFromMap(new IdentityHashMap<>());
        for (long[] p : pairs) {
            AbstractWidget w = foreign.get((int) p[1]).widget(), h = hs.get((int) p[2]);
            if (out.containsKey(w) || used.contains(h)) continue;
            out.put(w, h);
            used.add(h);
            if (TWIN_LOGGED.add(w.getClass().getName())) {
                LOG.info("[better-uiux] {}: {} '{}' is attached to both the original and the replacing screen; keeping only the replacing screen's",
                        screenId, w.getClass().getName(), w.getMessage().getString());
            }
        }
        return out;
    }

    /** 컨테이너 화면의 GUI 원점(쌍둥이의 자리를 잴 기준). 컨테이너 화면이 아니면 (0, 0). */
    private static int[] originOf(Screen s) {
        return s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs ? UiContainerScreen.origin(acs) : new int[] {0, 0};
    }

    /** {@code <mod-widgets>} 가 옮긴 호스트 쌍둥이의 원래 자리 [x, y, w]. 놓던 자리가 없어지면(요소를 숨기거나 지움) 되돌린다. */
    private final Map<AbstractWidget, int[]> movedHostWidgets = new IdentityHashMap<>();

    // ---- 프레임 ----

    /** 프레임 시작: 이번 프레임에 {@code <mod-widgets>} 가 놓은 위젯 기록을 비운다. */
    void beginFrame() {
        claimed.clear();
        expectedFresh = false;
    }

    /**
     * 문서를 그린 뒤(배치가 이번 프레임 것일 때) 보이는 {@code <mod-widgets>} 마다 맡을 위젯을 모은다. 보임은 {@link UiDocument#shown}
     * (닫힌 대화상자·popover, {@code display:none}, 숨긴 조상이면 아니다)으로 본다. 스크롤에 잘렸는지는 보지 않는다: 잘린 자리의 위젯은 숨는다.
     */
    private void expectPlacements() {
        if (expectedFresh) return;
        expectedFresh = true;
        expected.clear();
        UiDocument d = boundDoc;
        if (d == null) return;
        d.lock().lock();                                                   // 스크립트 스레드가 트리를 바꾸는 중에 돌지 않게(shown 도 같은 잠금)
        try {
            for (dev.magyul.betteruiux.core.doc.UiElement e : d.queryAll("mod-widgets")) {
                var box = e.box();
                if (box != null && box.widget instanceof dev.magyul.betteruiux.mc26.widget.ModWidgetsWidget m && d.shown(e)) expected.addAll(m.claims());
            }
        } finally {
            d.lock().unlock();
        }
    }

    /** 이번 프레임에 {@code <mod-widgets>} 가 놓았거나 놓을 위젯(덮개 층의 것은 {@link #paintOverlay} 때 아직 놓이지 않았다). */
    private boolean placed(AbstractWidget w) { return claimed.contains(w) || expected.contains(w); }

    /**
     * 호스트의 이 자식이 {@code <mod-widgets>} 에 놓인 쌍둥이인가. 그러면 문서가 그 자리에서 그리고(조상의 잘라내기·변환·불투명도, 덮개 층의 순서) 누름도 받으므로
     * 호스트는 그리지도({@link UiContainerScreen#extractContents}) 누름을 주지도({@code getChildAt}) 않는다(screen-replace-plan 5.11).
     */
    boolean hostTwinPlaced(AbstractWidget w) {
        if (movedHostWidgets.containsKey(w)) return true;
        expectPlacements();                                                // 문서를 그린 뒤라 배치가 이번 프레임 것: 처음부터 스크롤 밖인 자리는 claim 이 오지 않는다
        return expected.contains(w);
    }

    /**
     * 프레임 끝(덮개 층까지 그린 뒤): 이번 프레임에 놓이지 않은 쌍둥이를 모드가 정한 자리로 되돌린다. 덮개 층 앞({@link #paintOverlay})에서 되돌리면
     * 모달·popover 안의 쌍둥이가 프레임마다 원래 자리로 갔다 오고 호스트가 그 사이 자리에 그렸다.
     */
    void endFrame() {
        if (movedHostWidgets.isEmpty()) return;
        expectPlacements();
        for (var it = movedHostWidgets.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (placed(e.getKey())) continue;                              // 스크롤에 잘린 자리의 쌍둥이도 놓인 채로 숨는다(호스트가 그리지도 누름을 주지도 않는다)
            e.getKey().setX(e.getValue()[0]);
            e.getKey().setY(e.getValue()[1]);
            e.getKey().setWidth(e.getValue()[2]);
            it.remove();
        }
    }

    /** {@code <mod-widgets>} 가 이번 프레임에 이 위젯을 놓는다. 옮기기 전에 부른다: 호스트 쌍둥이면 원래 자리를 적어 둔다. */
    public void claim(AbstractWidget w) {
        claimed.add(w);
        if (host != null && !movedHostWidgets.containsKey(w) && host.children().contains(w)) movedHostWidgets.put(w, new int[] {w.getX(), w.getY(), w.getWidth()});
    }

    /**
     * {@code <mod-widgets>} 가 놓은 호스트 쌍둥이가 누름을 받았다: 호스트의 포커스를 준다. 바닐라 {@code ContainerEventHandler.mouseClicked} 가
     * 하는 일이다(getChildAt → mouseClicked → shouldTakeFocusAfterInteraction → setFocused). 쌍둥이 누름은 문서로 오므로 이것이 없으면
     * 모드의 검색 칸에 캐럿만 놓이고 키는 아무 데도 가지 않았다(E 는 화면을 닫았다).
     */
    public void focusTwin(AbstractWidget w) {
        if (host != null && host.children().contains(w) && w.shouldTakeFocusAfterInteraction()) host.setFocused(w);
    }

    boolean overlayEnabled() { return policy.equals("overlay"); }

    /**
     * {@code <mod-widgets>} 가 놓지 않은 외래 위젯을 원래 자리에 그린다(정책 overlay). 호스트 쌍둥이는 호스트가 자기 자식으로 그리므로 그리지 않는다.
     * 덮개 층의 {@code <mod-widgets>} 가 맡는 것도 건너뛴다: 그 자리는 이 뒤에 놓으므로 전에는 원래 자리에도 한 번 더 그려졌다(누를 수 없는 그림자).
     */
    void paintOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        expectPlacements();
        if (!overlayEnabled()) return;
        for (Foreign f : foreign()) {
            AbstractWidget w = f.widget();
            if (f.onHost() || placed(w) || binding.isBound(w)) continue;
            int[] at = home.get(w);
            if (at != null) {
                w.setX(at[0]);
                w.setY(at[1]);
                w.setWidth(at[2]);
            }
            w.extractRenderState(g, mouseX, mouseY, delta);
        }
    }

    /** 다른 모드의 그리기 후 이벤트(오버레이)를 원래 화면으로 일으킨다. */
    void afterExtract(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ScreenHooks.get().afterExtract(original, g, mouseX, mouseY, delta);
    }

    /**
     * 원래 화면을 틱한다. 컨테이너 화면이면 {@code AbstractContainerScreen.tick}(final)이 {@code containerTick} 을 돌린다. 호스트의
     * {@code containerTick} 에서만 불리므로 플레이어가 살아 있을 때만 오고, 죽은 플레이어의 {@code closeContainer} 분기가 두 번 돌지 않는다.
     */
    void tick() {
        ScreenHooks.Impl h = ScreenHooks.get();
        h.beforeTick(original);
        original.tick();
        h.afterTick(original);
    }

    /** 대체 화면이 다시 열릴 때(하위 화면에서 돌아옴). */
    void added() { original.added(); }

    void removed() {
        original.removed();                                                // 컨테이너 화면이면 슬롯 리스너 정리와 menu.removed(호스트는 건너뛴다)
        ScreenHooks.get().removed(original);
    }

    // ---- 입력(overlay 로 그린 위젯) ----

    private List<AbstractWidget> overlayTargets() {
        List<AbstractWidget> out = new ArrayList<>();
        if (!overlayEnabled()) return out;
        for (Foreign f : foreign()) {                                   // 호스트 쌍둥이는 호스트의 자식(getChildAt)이나 <mod-widgets> 가 받는다
            // <mod-widgets> 가 맡은 것(잘려 숨은 것 포함)은 뺀다: paintOverlay 가 그리지도 집으로 옮기지도 않아 옛 자리에 보이지 않는 위젯이 눌렸다
            if (!f.onHost() && !placed(f.widget()) && !binding.isBound(f.widget()) && f.widget().visible) out.add(f.widget());
        }
        return out;
    }

    boolean overlayPressed(MouseButtonEvent e, boolean doubleClick) {
        for (AbstractWidget w : overlayTargets()) {
            if (w.isMouseOver(e.x(), e.y()) && w.mouseClicked(e, doubleClick)) {
                pressed = w;
                return true;
            }
        }
        return false;
    }

    boolean overlayReleased(MouseButtonEvent e) {
        AbstractWidget w = pressed;
        pressed = null;
        return w != null && w.mouseReleased(e);
    }

    boolean overlayDragged(MouseButtonEvent e, double dx, double dy) {
        return pressed != null && pressed.mouseDragged(e, dx, dy);
    }

    /**
     * 외래 위젯 하나를 누른다(스크립트의 {@code press(id)}): 위젯 가운데를 왼쪽 버튼으로 누르고 뗀다. 위젯이 비활성이면 false.
     */
    public boolean press(int id) {
        Foreign f = find(id);
        if (f == null || !f.widget().active || !f.widget().visible) return false;
        AbstractWidget w = f.widget();
        double cx = w.getX() + w.getWidth() / 2.0, cy = w.getY() + w.getHeight() / 2.0;
        MouseButtonEvent ev = new MouseButtonEvent(cx, cy, new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
        boolean used = w.mouseClicked(ev, false);
        w.mouseReleased(ev);
        return used;
    }

    /** 진단용(/uiux screens): 원래 화면의 모든 위젯과 판정. */
    List<String> describe() {
        List<String> out = new ArrayList<>();
        Map<AbstractWidget, Foreign> f = new LinkedHashMap<>();
        for (Foreign x : foreign) f.put(x.widget(), x);
        for (GuiEventListener c : original.children()) {
            if (!(c instanceof AbstractWidget w)) continue;
            Foreign x = f.get(w);
            String key = keyOf(w);
            out.add((x == null ? "  vanilla " : "  foreign #" + x.id() + (x.mod().isEmpty() ? "" : " [" + x.mod() + "]") + " ")
                    + w.getClass().getSimpleName() + " '" + w.getMessage().getString() + "'" + (key.isEmpty() ? "" : " (" + key + ")"));
        }
        return out;
    }
}
