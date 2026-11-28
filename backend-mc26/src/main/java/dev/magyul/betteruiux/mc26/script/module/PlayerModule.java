package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * {@code uiux:player} (READ): 플레이어 상태. {@code info()} 는 지금 값, 바뀌면 이벤트 {@code change}(같은 모양)가 온다(틱마다 확인).
 * {@code {name, uuid, health, maxHealth, food, saturation, armor, air, maxAir, level, xp, gameMode, selectedSlot, x, y, z, yaw, pitch,
 * dimension, effects: [{id, name, amplifier, duration, ambient}]}}. 월드 밖이면 null.
 */
public final class PlayerModule implements ScriptModule {
    static final String NAME = "uiux:player";
    private static final Set<ModuleContext> LISTENERS = new CopyOnWriteArraySet<>();
    private static Map<String, Object> last;

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public List<String> functions() { return List.of("info"); }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 지금 상태(월드 밖이면 null). */
                  get info() { return host.call('info'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    /** 렌더 스레드에서. */
    static Map<String, Object> snapshot() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p.getGameProfile().name());
        m.put("uuid", p.getUUID().toString());
        m.put("health", (double) p.getHealth());
        m.put("maxHealth", (double) p.getMaxHealth());
        m.put("food", p.getFoodData().getFoodLevel());
        m.put("saturation", (double) p.getFoodData().getSaturationLevel());
        m.put("armor", p.getArmorValue());
        m.put("air", p.getAirSupply());
        m.put("maxAir", p.getMaxAirSupply());
        m.put("level", p.experienceLevel);
        m.put("xp", (double) p.experienceProgress);
        var gm = Minecraft.getInstance().gameMode;
        m.put("gameMode", gm == null ? null : gm.getPlayerMode().getName());
        m.put("selectedSlot", p.getInventory().getSelectedSlot());
        m.put("x", Math.floor(p.getX() * 100) / 100);
        m.put("y", Math.floor(p.getY() * 100) / 100);
        m.put("z", Math.floor(p.getZ() * 100) / 100);
        m.put("yaw", (double) Math.round(p.getYRot()));
        m.put("pitch", (double) Math.round(p.getXRot()));
        m.put("dimension", p.level().dimension().identifier().toString());
        List<Object> effects = new ArrayList<>();
        for (MobEffectInstance e : p.getActiveEffects()) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id", e.getEffect().unwrapKey().map(k -> k.identifier().toString()).orElse(""));
            d.put("name", e.getEffect().value().getDisplayName().getString());
            d.put("amplifier", e.getAmplifier());
            d.put("duration", e.getDuration());
            d.put("ambient", e.isAmbient());
            effects.add(d);
        }
        m.put("effects", effects);
        return m;
    }

    /** 틱마다: 바뀌었으면 듣는 문서들에 알린다. 렌더 스레드에서. */
    static void tickAll() {
        if (LISTENERS.isEmpty()) return;
        Map<String, Object> now = snapshot();
        if (now == null || now.equals(last)) return;
        last = now;
        for (ModuleContext c : LISTENERS) c.emit("change", now);
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        LISTENERS.add(ctx);
        return new ScriptModule.Session() {
            @Override public Object call(String fn, List<Object> args) { return ctx.onRender(PlayerModule::snapshot); }

            @Override public void close() { LISTENERS.remove(ctx); }
        };
    }
}
