package dev.magyul.betteruiux.mc26.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

/**
 * 바닐라(와 모드) HUD 레이어 숨기기. 레이어 id 는 로더의 HUD 레이어 이름이다(예: {@code minecraft:hotbar}, {@code minecraft:health_bar}).
 * 누가 숨겼는지(HUD 문서, 스크립트 세션)를 기억해서, 그 주인이 사라지면 다시 보인다. 모르는 모드 레이어는 기본으로 숨기지 않는다.
 *
 * <p>로더가 레이어를 그리기 직전에 {@link #hidden} 을 묻는다(Fabric: 요소 감싸기, NeoForge: {@code RenderGuiLayerEvent.Pre} 취소).
 * 그때 본 레이어 id 는 {@link #seen()} 에 모인다. Fabric 은 감싼 요소만 묻기 때문에 바닐라 레이어와 이미 감싼 레이어만 모인다
 * (다른 모드의 레이어는 한 번 숨겨 감싼 뒤에야 보인다, code-issues {@code 2.3-layers}).
 */
public final class HudLayers {
    private HudLayers() {}

    /** 레이어 id → 숨긴 주인들. */
    private static final Map<String, Set<Object>> HIDDEN = new ConcurrentHashMap<>();
    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    /** 로더 훅: 이 레이어를 지금 그리지 말아야 하는가(그리고 본 레이어로 기록한다). */
    public static boolean hidden(Identifier layer) {
        String id = layer.toString();
        SEEN.add(id);
        Set<Object> owners = HIDDEN.get(id);
        return owners != null && !owners.isEmpty();
    }

    /**
     * 레이어를 숨긴다(문서의 {@code <hud hide>}: id 수가 문서 크기로 정해지므로 모르는 id 도 받는다). 렌더 스레드에서 부른다
     * (Fabric 은 여기서 HUD 등록부를 고친다).
     */
    public static void hide(Object owner, String layer) {
        add(owner, layer);
        HudHooks.get().ensureWrapped(layer);
    }

    /**
     * 알려진 레이어(그려진 적이 있거나 로더가 아는 것)만 숨긴다. 스크립트의 {@code uiux:hud.hide} 용: 모르는 id 마다 키가 늘지 않게 한다
     * (code-issues 8.1-12). 렌더 스레드에서 부른다.
     * @return 숨겼으면 true, 모르는 레이어라 그냥 두었으면 false
     */
    public static boolean hideKnown(Object owner, String layer) {
        if (!SEEN.contains(layer) && !HudHooks.get().ensureWrapped(layer)) return false;
        add(owner, layer);
        return true;
    }

    private static void add(Object owner, String layer) {
        HIDDEN.compute(layer, (k, owners) -> {
            Set<Object> s = owners == null ? ConcurrentHashMap.newKeySet() : owners;
            s.add(owner);
            return s;
        });
    }

    public static void show(Object owner, String layer) {
        HIDDEN.computeIfPresent(layer, (k, owners) -> without(owners, owner));
    }

    /** 이 주인이 숨긴 것을 모두 되돌린다. 빈 키는 지운다. */
    public static void release(Object owner) {
        for (String layer : HIDDEN.keySet()) HIDDEN.computeIfPresent(layer, (k, owners) -> without(owners, owner));
    }

    /** 주인을 뺀다. 비면 null(키를 지운다). */
    private static Set<Object> without(Set<Object> owners, Object owner) {
        owners.remove(owner);
        return owners.isEmpty() ? null : owners;
    }

    /** 지금 숨겨진 레이어들. */
    public static List<String> hiddenLayers() {
        List<String> out = new ArrayList<>();
        HIDDEN.forEach((k, v) -> {
            if (!v.isEmpty()) out.add(k);
        });
        return out;
    }

    /** 이 레이어가 그려진 적이 있는가(그러면 {@link #hideKnown} 이 로더 훅을 부르지 않는다). 아무 스레드에서나. */
    public static boolean wasSeen(String layer) { return SEEN.contains(layer); }

    /** 한 번이라도 그려진(=있는) 레이어 id. */
    public static List<String> seen() {
        List<String> out = new ArrayList<>(SEEN);
        java.util.Collections.sort(out);
        return out;
    }

    /** 로더별 레이어 감싸기(Fabric 은 감싼 요소만 숨길 수 있어 처음 숨길 때 감싼다). */
    public static final class HudHooks {
        public interface Impl {
            /**
             * 렌더 스레드에서: 이 레이어를 숨길 수 있게 준비한다(Fabric: 요소를 감싼다).
             * @return 로더가 아는(숨길 수 있는) 레이어인가
             */
            default boolean ensureWrapped(String layer) { return false; }
        }

        private static volatile Impl impl = new Impl() { };

        public static void install(Impl i) { impl = i == null ? new Impl() { } : i; }

        static Impl get() { return impl; }
    }
}
