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
 * 그때 본 레이어 id 는 {@link #seen()} 에 모인다.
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

    public static void hide(Object owner, String layer) {
        HIDDEN.computeIfAbsent(layer, k -> ConcurrentHashMap.newKeySet()).add(owner);
        HudHooks.get().ensureWrapped(layer);
    }

    public static void show(Object owner, String layer) {
        Set<Object> owners = HIDDEN.get(layer);
        if (owners != null) owners.remove(owner);
    }

    /** 이 주인이 숨긴 것을 모두 되돌린다. */
    public static void release(Object owner) {
        for (Set<Object> owners : HIDDEN.values()) owners.remove(owner);
    }

    /** 지금 숨겨진 레이어들. */
    public static List<String> hiddenLayers() {
        List<String> out = new ArrayList<>();
        HIDDEN.forEach((k, v) -> {
            if (!v.isEmpty()) out.add(k);
        });
        return out;
    }

    /** 한 번이라도 그려진(=있는) 레이어 id. */
    public static List<String> seen() {
        List<String> out = new ArrayList<>(SEEN);
        java.util.Collections.sort(out);
        return out;
    }

    /** 로더별 레이어 감싸기(Fabric 은 감싼 요소만 숨길 수 있어 처음 숨길 때 감싼다). */
    public static final class HudHooks {
        public interface Impl {
            default void ensureWrapped(String layer) { }
        }

        private static volatile Impl impl = new Impl() { };

        public static void install(Impl i) { impl = i == null ? new Impl() { } : i; }

        static Impl get() { return impl; }
    }
}
