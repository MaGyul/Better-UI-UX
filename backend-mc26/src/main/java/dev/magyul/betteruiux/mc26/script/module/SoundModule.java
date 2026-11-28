package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * {@code uiux:sound} (READ): UI 소리(위치 없이 듣는 사람에게 바로). 문서마다 1초에 {@value #MAX_PER_SECOND} 번까지.
 */
public final class SoundModule implements ScriptModule {
    static final String NAME = "uiux:sound";
    static final int MAX_PER_SECOND = 20;
    private static final List<String> FUNCTIONS = List.of("play", "click");

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 소리를 낸다: play('minecraft:ui.button.click', {volume: 1, pitch: 1}). */
                  play(id, opts) { host.call('play', String(id), opts || {}); },
                  /** 바닐라 버튼 클릭 소리. */
                  click() { host.call('click'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        long[] window = {0, 0};                                             // [이번 1초가 시작한 시각, 이번 1초에 낸 횟수]
        return (fn, args) -> {
            long now = System.currentTimeMillis();
            if (now - window[0] >= 1000) {
                window[0] = now;
                window[1] = 0;
            }
            if (++window[1] > MAX_PER_SECOND) throw new DomError("QuotaExceededError", I18n.tr("better_uiux.script.module.sound.too_many", MAX_PER_SECOND));
            SimpleSoundInstance sound;
            if (fn.equals("click")) {
                sound = SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f);
            } else {
                Identifier id = Identifier.tryParse(ModuleArgs.str(args, 0, "id").trim());
                if (id == null) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.sound.bad_id"));
                Map<String, Object> o = ModuleArgs.opts(args, 1);
                float volume = (float) Math.max(0, Math.min(1, ModuleArgs.optNum(o, "volume", 1)));
                float pitch = (float) Math.max(0.5, Math.min(2, ModuleArgs.optNum(o, "pitch", 1)));
                SoundEvent event = SoundEvent.createVariableRangeEvent(id);     // 리소스 팩의 소리도 이름으로 낼 수 있다
                sound = SimpleSoundInstance.forUI(event, pitch, volume);
            }
            SimpleSoundInstance s = sound;
            ctx.onRenderLater(() -> Minecraft.getInstance().getSoundManager().play(s));
            return null;
        };
    }
}
