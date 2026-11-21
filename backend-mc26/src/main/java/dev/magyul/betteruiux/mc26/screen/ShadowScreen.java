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
    /** 외래 위젯 하나. id 는 이 그림자 안에서 고정이다(스크립트가 press(id) 로 누른다). */
    public record Foreign(int id, AbstractWidget widget, String mod, String kind, String key) {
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

    void bind(UiDocument doc) { if (doc != null) BY_DOC.put(doc, this); }

    void unbind(UiDocument doc) { if (doc != null) BY_DOC.remove(doc, this); }

    // ---- 상태 ----

    public final Screen original;
    final String screenId;
    private final VanillaScreens.Entry entry;
    private final Map<AbstractWidget, Integer> ids = new IdentityHashMap<>();
    private int nextId = 1;
    private List<Foreign> foreign = List.of();
    private final Set<AbstractWidget> claimed = Collections.newSetFromMap(new IdentityHashMap<>());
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
        try {
            if (original.width == 0 && original.height == 0) original.init(width, height);
            else original.resize(width, height);
        } finally {
            initializing = null;
        }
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
            out.add(new Foreign(id, w, ownerOf(w), kindOf(w), keyOf(w)));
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

    /** 외래 위젯 목록. 호스트에 쌍둥이가 있는 것은 빠진다({@link #twin}). */
    public List<Foreign> foreign() {
        if (host == null || foreign.isEmpty()) return foreign;
        List<Foreign> out = null;
        for (int i = 0; i < foreign.size(); i++) {
            Foreign f = foreign.get(i);
            if (!twin(f.widget())) {
                if (out != null) out.add(f);
            } else if (out == null) {
                out = new ArrayList<>(foreign.subList(0, i));
            }
        }
        return out == null ? foreign : List.copyOf(out);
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

    /** 대체 화면(컨테이너 호스트, 아니면 null). */
    Screen host() { return host; }

    private static final Set<String> TWIN_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("better_uiux");

    /**
     * 호스트 자식에 이 외래 위젯과 같은 클래스(그래서 같은 모드)이고 같은 글(번역 키, 없으면 보이는 글)인 위젯이 있는가. 어림이라 클래스마다 한 번 로그를 남긴다.
     * 두 번 오는 tick·그리기·닫기 이벤트는 막지 않는다: 원래 화면 클래스만 노리는 모드가 깨진다.
     */
    private boolean twin(AbstractWidget w) {
        String key = keyOf(w);
        for (GuiEventListener c : host.children()) {
            if (c == w || !(c instanceof AbstractWidget h) || h.getClass() != w.getClass()) continue;
            String hk = keyOf(h);
            if (key.isEmpty() && hk.isEmpty() ? h.getMessage().getString().equals(w.getMessage().getString()) : key.equals(hk)) {
                if (TWIN_LOGGED.add(w.getClass().getName())) {
                    LOG.info("[better-uiux] {}: {} '{}' is attached to both the original and the replacing screen; keeping only the replacing screen's",
                            screenId, w.getClass().getName(), w.getMessage().getString());
                }
                return true;
            }
        }
        return false;
    }

    // ---- 프레임 ----

    /** 프레임 시작: 이번 프레임에 {@code <mod-widgets>} 가 놓은 위젯 기록을 비운다. */
    void beginFrame() { claimed.clear(); }

    public void claim(AbstractWidget w) { claimed.add(w); }

    boolean overlayEnabled() { return policy.equals("overlay"); }

    /** {@code <mod-widgets>} 가 놓지 않은 외래 위젯을 원래 자리에 그린다(정책 overlay). */
    void paintOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (!overlayEnabled()) return;
        for (Foreign f : foreign()) {
            AbstractWidget w = f.widget();
            if (claimed.contains(w) || binding.isBound(w)) continue;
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
        for (Foreign f : foreign()) if (!claimed.contains(f.widget()) && !binding.isBound(f.widget()) && f.widget().visible) out.add(f.widget());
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
