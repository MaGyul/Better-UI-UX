package dev.magyul.betteruiux.mc26.script.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * {@code uiux:keybinds} (WRITE): 조작 키. 바닐라 조작 화면처럼 키를 읽고 바꾸고 되돌린다. 키 이름은 options.txt 와 같은
 * {@code key.keyboard.w}, {@code key.mouse.left} 형식이고, {@code key.keyboard.unknown} 은 "할당 안 함" 이다.
 * {@code capture()} 는 이 화면에서 다음에 누르는 키(또는 마우스 버튼)를 Promise 로 돌려준다(Esc 는 할당 해제).
 */
public final class KeybindsModule implements ScriptModule {
    static final String NAME = "uiux:keybinds";
    private static final List<String> FUNCTIONS = List.of("list", "set", "reset", "resetAll", "capture", "cancelCapture");
    /** 문서 → 기다리는 capture. */
    private static final Map<UiDocument, ModuleContext.Async> CAPTURES = new ConcurrentHashMap<>();

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** [{id, label, category, categoryLabel, key, keyLabel, defaultKey, isDefault, unbound, conflict}] (바닐라 조작 화면 순서). */
                  list() { return host.call('list'); },
                  /** 키를 바꾼다: set('key.jump', 'key.keyboard.space'). 바뀐 항목을 돌려준다. */
                  set(id, key) { return host.call('set', String(id), String(key)); },
                  reset(id) { return host.call('reset', String(id)); },
                  resetAll() { host.call('resetAll'); },
                  /** 다음에 누르는 키 이름(Promise). Esc 는 'key.keyboard.unknown'. 다른 capture 를 부르면 앞의 것은 AbortError. */
                  capture() { return host.call('capture'); },
                  cancelCapture() { host.call('cancelCapture'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    /**
     * 대기 중인 capture 가 있으면 이 키로 끝낸다(UiScreen 의 키/마우스 입력이 먼저 부른다). 렌더 스레드에서.
     *
     * @return 키를 가져갔으면 true(화면은 이 입력을 더 처리하지 않는다)
     */
    public static boolean capture(UiDocument doc, InputConstants.Key key) {
        ModuleContext.Async a = doc == null ? null : CAPTURES.remove(doc);
        if (a == null) return false;
        InputConstants.Key k = key.getType() == InputConstants.Type.KEYBOARD && key.getValue() == InputConstants.KEY_ESCAPE ? InputConstants.UNKNOWN : key;
        a.resolve(k.getName());
        return true;
    }

    static boolean capturing(UiDocument doc) { return doc != null && CAPTURES.containsKey(doc); }

    private static Map<String, Object> describe(KeyMapping k, KeyMapping[] all) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", k.getName());
        m.put("label", net.minecraft.network.chat.Component.translatable(k.getName()).getString());
        m.put("category", k.getCategory().id().toString());
        m.put("categoryLabel", k.getCategory().label().getString());
        m.put("key", k.saveString());
        m.put("keyLabel", k.getTranslatedKeyMessage().getString());
        m.put("defaultKey", k.getDefaultKey().getName());
        m.put("isDefault", k.isDefault());
        m.put("unbound", k.isUnbound());
        boolean conflict = false;
        if (!k.isUnbound()) for (KeyMapping o : all) if (o != k && k.same(o)) conflict = true;
        m.put("conflict", conflict);
        return m;
    }

    private static KeyMapping find(String id) {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals(id)) return k;
        throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.keybinds.unknown", id));
    }

    private static InputConstants.Key parseKey(String name) {
        if (name == null || name.isBlank() || name.equals(InputConstants.UNKNOWN.getName())) return InputConstants.UNKNOWN;
        try {
            return InputConstants.getKey(name.trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.keybinds.bad_key", name));
        }
    }

    private static void changed(Minecraft mc) {
        KeyMapping.resetMapping();                                         // 바닐라 조작 화면과 같이 키 → 동작 표를 다시 만든다
        mc.options.save();
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        return new ScriptModule.Session() {
            @Override
            public Object call(String fn, List<Object> args) {
                return switch (fn) {
                    case "list" -> ctx.onRender(() -> {
                        KeyMapping[] all = mc.options.keyMappings;
                        KeyMapping[] sorted = all.clone();
                        java.util.Arrays.sort(sorted);                       // 바닐라 화면과 같은 순서(범주, 이름)
                        List<Object> out = new ArrayList<>();
                        for (KeyMapping k : sorted) out.add(describe(k, all));
                        return out;
                    });
                    case "set", "reset" -> {
                        String id = ModuleArgs.str(args, 0, "id");
                        String key = fn.equals("set") ? ModuleArgs.str(args, 1, "key") : null;
                        yield ctx.onRender(() -> {
                            KeyMapping k = find(id);
                            k.setKey(key == null ? k.getDefaultKey() : parseKey(key));
                            changed(mc);
                            Map<String, Object> d = describe(k, mc.options.keyMappings);
                            ctx.emit("change", d);
                            return d;
                        });
                    }
                    case "resetAll" -> {
                        ctx.onRender(() -> {
                            for (KeyMapping k : mc.options.keyMappings) k.setKey(k.getDefaultKey());
                            changed(mc);
                            ctx.emit("change", Map.of("all", true));
                            return null;
                        });
                        yield null;
                    }
                    case "capture" -> {
                        UiDocument doc = ctx.document();
                        if (doc == null) throw new IllegalStateException("no document");
                        ModuleContext.Async a = ctx.async();
                        ModuleContext.Async old = CAPTURES.put(doc, a);
                        if (old != null) old.reject("AbortError", I18n.tr("better_uiux.script.module.keybinds.capture_replaced"));
                        yield a.marker();
                    }
                    case "cancelCapture" -> {
                        ModuleContext.Async old = ctx.document() == null ? null : CAPTURES.remove(ctx.document());
                        if (old != null) old.reject("AbortError", I18n.tr("better_uiux.script.module.keybinds.capture_cancelled"));
                        yield null;
                    }
                    default -> null;
                };
            }

            @Override
            public void close() {
                UiDocument doc = ctx.document();
                if (doc != null) CAPTURES.remove(doc);
            }
        };
    }
}
