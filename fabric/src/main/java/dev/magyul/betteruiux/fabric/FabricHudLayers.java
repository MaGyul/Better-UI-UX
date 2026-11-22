package dev.magyul.betteruiux.fabric;

import dev.magyul.betteruiux.mc26.hud.HudLayers;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

/**
 * Fabric 의 HUD 레이어 숨기기: 요소를 감싸서 {@link HudLayers#hidden} 이면 그리지 않는다. 바닐라 요소는 시작할 때 모두 감싸고,
 * 다른 모드의 요소는 처음 숨기라고 할 때 감싼다(그 모드가 이미 등록했어야 한다. 아직 없으면 다음 숨기기 때 다시 해 본다).
 * 등록부(요소 목록)는 렌더 스레드에서 그리는 동안 돌기 때문에 감싸기도 렌더 스레드에서 한다(시작할 때와 {@link HudLayers} 의 훅).
 *
 * <p>감싼 요소만 그려질 때 {@link HudLayers#hidden} 을 부르므로, {@code uiux:hud} 의 {@code layers()} 에는 바닐라 레이어와 이미 감싼
 * 레이어만 보인다(code-issues {@code 2.3-layers}, D5: 믹스인 없이 알려진 한계로 둔다).
 */
final class FabricHudLayers {
    private FabricHudLayers() {}

    /** 감싸기에 성공한 요소. {@code replaceElement} 가 던지면(아직 등록 전) 넣지 않아 나중에 다시 해 본다(code-issues {@code 2.3-retry}). */
    private static final Set<String> WRAPPED = ConcurrentHashMap.newKeySet();

    static void install() {
        for (Field f : VanillaHudElements.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != Identifier.class) continue;
            try {
                wrap((Identifier) f.get(null));
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // 감쌀 수 없는 요소는 숨길 수 없다
            }
        }
        HudLayers.HudHooks.install(new HudLayers.HudHooks.Impl() {
            @Override public boolean ensureWrapped(String layer) {
                Identifier id = Identifier.tryParse(layer);
                if (id == null) return false;
                try {
                    wrap(id);
                    return true;
                } catch (RuntimeException e) {
                    return false;                                      // 아직 없는 요소: 감싼 것으로 적지 않았으니 다음에 다시 해 본다
                }
            }
        });
    }

    private static void wrap(Identifier id) {
        String key = id.toString();
        if (WRAPPED.contains(key)) return;
        HudElementRegistry.replaceElement(id, original -> (graphics, delta) -> {
            if (!HudLayers.hidden(id)) original.extractRenderState(graphics, delta);
        });
        WRAPPED.add(key);                                              // 바꾸기에 성공한 뒤에만(던지면 다시 시도할 수 있게)
    }
}
