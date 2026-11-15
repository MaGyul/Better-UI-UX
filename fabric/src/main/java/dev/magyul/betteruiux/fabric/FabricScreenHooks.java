package dev.magyul.betteruiux.fabric;

import dev.magyul.betteruiux.mc26.screen.ScreenHooks;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Fabric 의 화면 이벤트를 대체한 화면의 그림자(원래 화면)로 일으킨다. */
final class FabricScreenHooks implements ScreenHooks.Impl {
    private final Map<Class<?>, String> owners = new ConcurrentHashMap<>();

    @Override public void afterExtract(Screen s, GuiGraphicsExtractor g, int mx, int my, float d) {
        ScreenEvents.afterExtract(s).invoker().afterExtract(s, g, mx, my, d);
    }

    @Override public void beforeTick(Screen s) { ScreenEvents.beforeTick(s).invoker().beforeTick(s); }

    @Override public void afterTick(Screen s) { ScreenEvents.afterTick(s).invoker().afterTick(s); }

    @Override public void removed(Screen s) { ScreenEvents.remove(s).invoker().onRemove(s); }

    /** 클래스가 들어 있는 jar(또는 개발 중의 폴더)를 가진 모드. */
    @Override public String modOf(Class<?> type) {
        return owners.computeIfAbsent(type, c -> {
            try {
                var src = c.getProtectionDomain().getCodeSource();
                if (src == null || src.getLocation() == null) return "";
                Path p = Path.of(src.getLocation().toURI()).toAbsolutePath().normalize();
                for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                    for (Path origin : mod.getOrigin().getPaths()) {
                        if (origin.toAbsolutePath().normalize().equals(p)) return mod.getMetadata().getId();
                    }
                }
            } catch (URISyntaxException | RuntimeException e) {
                // 알 수 없다
            }
            return "";
        });
    }
}
