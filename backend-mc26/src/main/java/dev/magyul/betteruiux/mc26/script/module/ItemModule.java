package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * {@code uiux:item} (READ): 아이템 정보. 다른 모듈(inventory)이 주는 아이템 항목과 같은 모양이다:
 * {@code {id, count, name, nameSpans, tooltip, damage, maxDamage, enchanted, rarity, maxStack}}. tooltip 은 줄마다 조각(span) 목록이다.
 */
public final class ItemModule implements ScriptModule {
    static final String NAME = "uiux:item";

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public List<String> functions() { return List.of("describe", "exists"); }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 아이템 id 의 기본 아이템 정보: describe('minecraft:diamond_sword'). */
                  describe(id, count) { return host.call('describe', String(id), count === undefined ? 1 : count); },
                  exists(id) { return host.call('exists', String(id)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    /** 아이템 하나(빈 칸이면 null). 렌더 스레드에서. */
    static Map<String, Object> describe(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Minecraft mc = Minecraft.getInstance();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        m.put("count", stack.getCount());
        Component name = stack.getHoverName();
        m.put("name", name.getString());
        m.put("nameSpans", TextModule.spans(name));
        List<Object> tooltip = new ArrayList<>();
        try {
            for (Component line : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(mc, stack)) tooltip.add(TextModule.spans(line));
        } catch (RuntimeException e) {
            // 월드가 없을 때 일부 아이템은 툴팁을 만들지 못한다
        }
        m.put("tooltip", tooltip);
        m.put("damage", stack.isDamageableItem() ? stack.getDamageValue() : 0);
        m.put("maxDamage", stack.isDamageableItem() ? stack.getMaxDamage() : 0);
        m.put("enchanted", stack.hasFoil());
        m.put("rarity", stack.getRarity().name().toLowerCase(java.util.Locale.ROOT));
        m.put("maxStack", stack.getMaxStackSize());
        return m;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        return (fn, args) -> {
            Identifier id = Identifier.tryParse(ModuleArgs.str(args, 0, "id").trim());
            boolean exists = id != null && BuiltInRegistries.ITEM.containsKey(id);
            if (fn.equals("exists")) return exists;
            if (!exists) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.item.unknown", String.valueOf(id)));
            int count = Math.max(1, Math.min(99, (int) ModuleArgs.num(args, 1, "count")));
            return ctx.onRender(() -> describe(new ItemStack(BuiltInRegistries.ITEM.getValue(id), count)));
        };
    }
}
