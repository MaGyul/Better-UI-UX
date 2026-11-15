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
 * 다른 모드의 요소는 처음 숨기라고 할 때 감싼다(그 모드가 이미 등록했어야 한다).
 */
final class FabricHudLayers {
    private FabricHudLayers() {}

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
            @Override public void ensureWrapped(String layer) {
                Identifier id = Identifier.tryParse(layer);
                if (id == null) return;
                try {
                    wrap(id);
                } catch (RuntimeException ignored) {
                    // 없는 요소이거나 등록이 끝났다
                }
            }
        });
    }

    private static void wrap(Identifier id) {
        if (!WRAPPED.add(id.toString())) return;
        HudElementRegistry.replaceElement(id, original -> (graphics, delta) -> {
            if (!HudLayers.hidden(id)) original.extractRenderState(graphics, delta);
        });
    }
}
