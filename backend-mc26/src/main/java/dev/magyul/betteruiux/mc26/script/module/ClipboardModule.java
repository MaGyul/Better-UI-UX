package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.List;
import net.minecraft.client.Minecraft;

/** {@code uiux:clipboard} (WRITE): 시스템 클립보드 읽기/쓰기. 쓰기는 {@value #MAX} 자까지. */
public final class ClipboardModule implements ScriptModule {
    static final String NAME = "uiux:clipboard";
    static final int MAX = 32_768;

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return List.of("read", "write"); }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 클립보드의 글자. */
                  read() { return host.call('read'); },
                  /** 클립보드에 글자를 넣는다. */
                  write(text) { host.call('write', String(text)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        return (fn, args) -> switch (fn) {
            case "read" -> ctx.onRender(() -> {
                String s = mc.keyboardHandler.getClipboard();
                return s == null ? "" : s.length() > MAX ? s.substring(0, MAX) : s;
            });
            case "write" -> {
                String text = ModuleArgs.str(args, 0, "text");
                if (text.length() > MAX) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.clipboard.too_long", MAX));
                ctx.onRender(() -> {
                    mc.keyboardHandler.setClipboard(text);
                    return null;
                });
                yield null;
            }
            default -> null;
        };
    }
}
