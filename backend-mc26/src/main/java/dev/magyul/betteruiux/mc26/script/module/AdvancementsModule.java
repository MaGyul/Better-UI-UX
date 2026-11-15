package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.resources.Identifier;

/**
 * {@code uiux:advancements} (READ): 발전과제. 탭(뿌리 발전과제)과 탭 안의 나무. 서버가 보내 준 것만 보인다(숨김 발전과제는 이룰 때까지 빠진다).
 * 항목: {@code {id, parent, depth, title, description, icon, frame, done, percent, progressText}}. icon 은 uiux:item 과 같은 아이템 정보.
 */
public final class AdvancementsModule implements ScriptModule {
    static final String NAME = "uiux:advancements";

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public List<String> functions() { return List.of("tabs", "tree"); }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 탭: [{id, title, icon, done}]. */
                  tabs() { return host.call('tabs'); },
                  /** 탭 하나의 발전과제(위에서 아래, 부모 다음에 자식): [{id, parent, depth, title, description, icon, frame, done, percent, progressText}]. */
                  tree(tab) { return host.call('tree', String(tab)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    private static ClientAdvancements adv() {
        var conn = Minecraft.getInstance().getConnection();
        return conn == null ? null : conn.getAdvancements();
    }

    private static Map<String, Object> describe(ClientAdvancements a, AdvancementNode n, int depth) {
        DisplayInfo d = n.advancement().display().orElse(null);
        if (d == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.holder().id().toString());
        m.put("parent", n.parent() == null ? null : n.parent().holder().id().toString());
        m.put("depth", depth);
        m.put("title", d.title().getString());
        m.put("description", d.description().getString());
        m.put("icon", ItemModule.describe(d.icon().create()));
        m.put("frame", d.type().name().toLowerCase(java.util.Locale.ROOT));
        AdvancementProgress p = a.progress().get(n.holder());
        m.put("done", p != null && p.isDone());
        m.put("percent", p == null ? 0.0 : (double) p.getPercent());
        m.put("progressText", p == null || p.getProgressText() == null ? null : p.getProgressText().getString());
        return m;
    }

    private static void walk(ClientAdvancements a, AdvancementNode n, int depth, List<Object> out) {
        if (out.size() >= 2000) return;
        Map<String, Object> d = describe(a, n, depth);
        if (d != null) out.add(d);
        for (AdvancementNode c : n.children()) walk(a, c, depth + 1, out);
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        return (fn, args) -> switch (fn) {
            case "tabs" -> ctx.onRender(() -> {
                List<Object> out = new ArrayList<>();
                ClientAdvancements a = adv();
                if (a == null) return out;
                for (AdvancementNode root : a.tree().roots()) {
                    Map<String, Object> d = describe(a, root, 0);
                    if (d != null) out.add(d);
                }
                return out;
            });
            case "tree" -> {
                String tab = ModuleArgs.str(args, 0, "tab");
                Identifier id = Identifier.tryParse(tab);
                yield ctx.onRender(() -> {
                    ClientAdvancements a = adv();
                    AdvancementNode root = a == null || id == null ? null : a.tree().get(id);
                    if (root == null) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.advancements.unknown", tab));
                    List<Object> out = new ArrayList<>();
                    walk(a, root, 0, out);
                    return out;
                });
            }
            default -> null;
        };
    }
}
