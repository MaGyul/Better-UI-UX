package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * {@code uiux:options} (WRITE): 게임 설정. 바닐라 옵션 화면이 쓰는 {@link OptionInstance} 를 그대로 읽고 바꾼다(바꾸면 게임에 바로 적용된다).
 * 옵션 키는 {@code Options} 의 필드 이름(renderDistance, fov ...)이고, 소리 크기는 {@code sound:<소리 종류>}(sound:master ...)다.
 * 범주는 바닐라 하위 화면의 목록을 그대로 쓴다: video(quality/display/preferences), sound, chat, mouse, accessibility, font.
 *
 * <p>항목 하나: {@code {key, caption, label, type, value, values?, min?, max?, slider?, tooltip, group?}}.
 * type 은 boolean, enum(value = 목록의 번호), range(정수, min/max), slider(0~1 위치, value 는 실제 값).
 */
public final class OptionsModule implements ScriptModule {
    static final String NAME = "uiux:options";
    private static final List<String> FUNCTIONS = List.of("categories", "list", "get", "set", "cycle", "setSlider", "save",
            "languages", "setLanguage", "resourcePacks", "setResourcePacks", "modelParts", "setModelPart");
    private static final List<String> CATEGORIES = List.of("video", "sound", "chat", "mouse", "accessibility", "font");

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 범주: [{id, title}]. */
                  categories() { return host.call('categories'); },
                  /** 범주의 항목들(바닐라 화면과 같은 순서). */
                  list(category) { return host.call('list', String(category)); },
                  get(key) { return host.call('get', String(key)); },
                  /** 값을 바꾼다: boolean 은 true/false, enum 은 번호, range 는 정수, slider 는 실제 값. 바뀐 항목을 돌려준다. */
                  set(key, value) { return host.call('set', String(key), value); },
                  /** boolean/enum 을 다음(dir=-1 이면 앞) 값으로. */
                  cycle(key, dir) { return host.call('cycle', String(key), dir === undefined ? 1 : dir); },
                  /** range/slider 를 0~1 위치로. */
                  setSlider(key, pos) { return host.call('setSlider', String(key), Number(pos)); },
                  /** options.txt 에 저장(대체한 옵션 화면은 닫힐 때 바닐라처럼 저장된다). */
                  save() { host.call('save'); },
                  /** 언어 목록: [{code, name, region, selected}]. */
                  languages() { return host.call('languages'); },
                  /** 언어를 바꾸고 리소스를 다시 읽는다(Promise, 끝나면 풀린다). */
                  setLanguage(code) { return host.call('setLanguage', String(code)); },
                  /** 리소스 팩: {available: [{id, title, description, compatible, required, fixed}], selected: [id...]}(selected 는 아래→위 순서). */
                  resourcePacks() { return host.call('resourcePacks'); },
                  /** 켤 리소스 팩(아래→위 순서)을 정하고 다시 읽는다(Promise). */
                  setResourcePacks(ids) { return host.call('setResourcePacks', Array.from(ids, String)); },
                  /** 스킨 부위: [{id, label, enabled}]. */
                  modelParts() { return host.call('modelParts'); },
                  setModelPart(id, on) { host.call('setModelPart', String(id), !!on); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) { return (fn, args) -> call(ctx, fn, args); }

    // ---- 옵션 찾기(리플렉션: 26.x 는 이름이 고정이다) ----

    private static Map<String, OptionInstance<?>> byKey;
    private static Map<OptionInstance<?>, String> keyOf;

    /** 렌더 스레드에서. 처음 한 번 Options 의 OptionInstance 필드와 소리 크기를 모은다. */
    private static synchronized void index(Options options) {
        if (byKey != null) return;
        Map<String, OptionInstance<?>> m = new LinkedHashMap<>();
        Map<OptionInstance<?>, String> r = new IdentityHashMap<>();
        for (Field f : Options.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType() != OptionInstance.class) continue;
            try {
                f.setAccessible(true);
                OptionInstance<?> o = (OptionInstance<?>) f.get(options);
                if (o != null && !r.containsKey(o)) {
                    m.put(f.getName(), o);
                    r.put(o, f.getName());
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                // 읽을 수 없는 필드는 건너뛴다
            }
        }
        for (SoundSource s : SoundSource.values()) {
            OptionInstance<Double> o = options.getSoundSourceOptionInstance(s);
            String key = "sound:" + s.getName();
            m.put(key, o);
            r.put(o, key);
        }
        byKey = m;
        keyOf = r;
    }

    private static OptionInstance<?> option(String key) {
        Options options = Minecraft.getInstance().options;
        index(options);
        OptionInstance<?> o = byKey.get(key);
        if (o == null) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.unknown", key));
        return o;
    }

    /** 바닐라 하위 화면이 정한 범주의 옵션들(화면의 비공개 정적 메서드를 부른다). [그룹, 옵션들] */
    private static List<Object[]> categoryGroups(String category, Options o) {
        List<Object[]> out = new ArrayList<>();
        switch (category) {
            case "video" -> {
                for (String g : List.of("qualityOptions", "displayOptions", "preferenceOptions")) {
                    out.add(new Object[] {g.replace("Options", ""), staticOptions(net.minecraft.client.gui.screens.options.VideoSettingsScreen.class, g, o)});
                }
            }
            case "sound" -> {
                List<OptionInstance<?>> l = new ArrayList<>();
                for (SoundSource s : SoundSource.values()) l.add(o.getSoundSourceOptionInstance(s));
                out.add(new Object[] {"", l.toArray(new OptionInstance<?>[0])});
            }
            case "chat" -> out.add(new Object[] {"", staticOptions(net.minecraft.client.gui.screens.options.ChatOptionsScreen.class, "options", o)});
            case "mouse" -> out.add(new Object[] {"", staticOptions(net.minecraft.client.gui.screens.options.MouseSettingsScreen.class, "options", o)});
            case "accessibility" -> out.add(new Object[] {"", staticOptions(net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen.class, "options", o)});
            case "font" -> out.add(new Object[] {"", staticOptions(net.minecraft.client.gui.screens.options.FontOptionsScreen.class, "options", o)});
            default -> throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.unknown_category", category, String.join(", ", CATEGORIES)));
        }
        return out;
    }

    private static OptionInstance<?>[] staticOptions(Class<?> screen, String method, Options o) {
        try {
            Method m = screen.getDeclaredMethod(method, Options.class);
            m.setAccessible(true);
            return (OptionInstance<?>[]) m.invoke(null, o);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new DomError("NotSupportedError", I18n.tr("better_uiux.script.module.options.category_unavailable", screen.getSimpleName() + "." + method));
        }
    }

    // ---- 항목 → 값 ----

    private static Object field(OptionInstance<?> o, String name) {
        try {
            Field f = OptionInstance.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String text(OptionInstance<?> o, Object value) {
        Object fn = field(o, "toString");
        try {
            if (fn instanceof Function f) return ((Component) f.apply(value)).getString();
        } catch (RuntimeException e) {
            // 값 → 글자 변환 실패
        }
        return String.valueOf(value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String tooltip(OptionInstance<?> o, Object value) {
        try {
            if (field(o, "tooltip") instanceof OptionInstance.TooltipSupplier ts) {
                net.minecraft.client.gui.components.Tooltip t = ts.apply(value);
                if (t == null) return null;
                Field mf = net.minecraft.client.gui.components.Tooltip.class.getDeclaredField("message");
                mf.setAccessible(true);
                return ((Component) mf.get(t)).getString();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // 설명 없음
        }
        return null;
    }

    private static List<?> cycleValues(OptionInstance<?> o) {
        if (o.values() instanceof OptionInstance.CycleableValueSet<?> c) return c.valueListSupplier().getDefaultList();
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Map<String, Object> describe(OptionInstance<?> o) {
        Map<String, Object> m = new LinkedHashMap<>();
        Object value = o.get();
        m.put("key", keyOf.get(o));
        Object caption = field(o, "caption");
        m.put("caption", caption instanceof Component c ? c.getString() : "");
        m.put("label", text(o, value));
        List<?> cycle = cycleValues(o);
        if (cycle != null) {
            // 순환 버튼은 바닐라처럼 "항목: 값"(options.generic_value)으로 보인다. 값만은 valueLabel.
            String valueText = text(o, value);
            m.put("valueLabel", valueText);
            m.put("label", caption instanceof Component c ? Component.translatable("options.generic_value", c, Component.literal(valueText)).getString() : valueText);
            boolean bool = !cycle.isEmpty() && cycle.stream().allMatch(v -> v instanceof Boolean);
            m.put("type", bool ? "boolean" : "enum");
            if (bool) m.put("value", value);
            else m.put("value", cycle.indexOf(value));
            List<Object> values = new ArrayList<>();
            for (int i = 0; i < cycle.size(); i++) {
                Map<String, Object> v = new LinkedHashMap<>();
                v.put("index", i);
                v.put("label", text(o, cycle.get(i)));
                values.add(v);
            }
            m.put("values", values);
        } else if (o.values() instanceof OptionInstance.IntRangeBase r) {
            m.put("type", "range");
            m.put("value", value);
            m.put("min", r.minInclusive());
            m.put("max", r.maxInclusive());
            m.put("slider", ((OptionInstance.SliderableValueSet) r).toSliderValue(value));
        } else if (o.values() instanceof OptionInstance.SliderableValueSet s) {
            m.put("type", "slider");
            m.put("value", value instanceof Number || value instanceof Boolean ? value : String.valueOf(value));
            m.put("slider", s.toSliderValue(value));
        } else {
            m.put("type", "other");
            m.put("value", String.valueOf(value));
        }
        m.put("tooltip", tooltip(o, value));
        return m;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setRaw(OptionInstance o, Object value) {
        Object v = o.values().validateValue(value).orElse(null);
        if (v == null) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.bad_value", keyOf.get(o), String.valueOf(value)));
        o.set(v);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void set(OptionInstance o, Object value) {
        List<?> cycle = cycleValues(o);
        if (cycle != null) {
            if (value instanceof Boolean b && cycle.contains(b)) setRaw(o, b);
            else if (value instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue()) && n.intValue() >= 0 && n.intValue() < cycle.size()) setRaw(o, cycle.get(n.intValue()));
            else throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.bad_value", keyOf.get(o), String.valueOf(value)));
        } else if (o.values() instanceof OptionInstance.IntRangeBase) {
            if (!(value instanceof Number n)) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.bad_value", keyOf.get(o), String.valueOf(value)));
            setRaw(o, (int) Math.round(n.doubleValue()));
        } else if (o.get() instanceof Double) {
            if (!(value instanceof Number n)) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.bad_value", keyOf.get(o), String.valueOf(value)));
            setRaw(o, n.doubleValue());
        } else {
            throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.not_settable", keyOf.get(o)));
        }
    }

    // ---- 호출 ----

    private static Object call(ModuleContext ctx, String fn, List<Object> args) {
        Minecraft mc = Minecraft.getInstance();
        return switch (fn) {
            case "categories" -> {
                List<Object> out = new ArrayList<>();
                for (String c : CATEGORIES) out.add(Map.of("id", c, "title", I18n.tr("better_uiux.script.module.options.category." + c)));
                yield out;
            }
            case "list" -> {
                String cat = ModuleArgs.str(args, 0, "category");
                yield ctx.onRender(() -> {
                    index(mc.options);
                    List<Object> out = new ArrayList<>();
                    for (Object[] g : categoryGroups(cat, mc.options)) {
                        for (OptionInstance<?> o : (OptionInstance<?>[]) g[1]) {
                            if (o == null || !keyOf.containsKey(o)) continue;
                            Map<String, Object> d = describe(o);
                            if (!((String) g[0]).isEmpty()) d.put("group", g[0]);
                            out.add(d);
                        }
                    }
                    return out;
                });
            }
            case "get" -> {
                String key = ModuleArgs.str(args, 0, "key");
                yield ctx.onRender(() -> describe(option(key)));
            }
            case "set" -> {
                String key = ModuleArgs.str(args, 0, "key");
                Object value = ModuleArgs.at(args, 1);
                yield ctx.onRender(() -> {
                    OptionInstance<?> o = option(key);
                    set(o, value);
                    Map<String, Object> d = describe(o);
                    ctx.emit("change", d);
                    return d;
                });
            }
            case "cycle" -> {
                String key = ModuleArgs.str(args, 0, "key");
                int dir = ModuleArgs.at(args, 1) instanceof Number n && n.intValue() < 0 ? -1 : 1;
                yield ctx.onRender(() -> {
                    OptionInstance<?> o = option(key);
                    List<?> cycle = cycleValues(o);
                    if (cycle == null || cycle.isEmpty()) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.not_cyclable", key));
                    int i = Math.max(0, cycle.indexOf(o.get()));
                    set(o, (double) Math.floorMod(i + dir, cycle.size()));
                    Map<String, Object> d = describe(o);
                    ctx.emit("change", d);
                    return d;
                });
            }
            case "setSlider" -> {
                String key = ModuleArgs.str(args, 0, "key");
                double pos = Math.max(0, Math.min(1, ModuleArgs.num(args, 1, "position")));
                yield ctx.onRender(() -> {
                    OptionInstance<?> o = option(key);
                    if (!(o.values() instanceof OptionInstance.SliderableValueSet<?> s)) {
                        throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.not_slider", key));
                    }
                    setRaw(o, s.fromSliderValue(pos));
                    Map<String, Object> d = describe(o);
                    ctx.emit("change", d);
                    return d;
                });
            }
            case "save" -> {
                ctx.onRenderLater(mc.options::save);
                yield null;
            }
            case "languages" -> ctx.onRender(() -> {
                List<Object> out = new ArrayList<>();
                String selected = mc.getLanguageManager().getSelected();
                mc.getLanguageManager().getLanguages().forEach((code, info) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", code);
                    m.put("name", info.name());
                    m.put("region", info.region());
                    m.put("label", info.toComponent().getString());
                    m.put("selected", code.equals(selected));
                    out.add(m);
                });
                return out;
            });
            case "setLanguage" -> {
                String code = ModuleArgs.str(args, 0, "code");
                ModuleContext.Async a = ctx.async();
                ctx.onRender(() -> {
                    if (mc.getLanguageManager().getLanguage(code) == null) {
                        throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.unknown_language", code));
                    }
                    if (code.equals(mc.getLanguageManager().getSelected())) {
                        a.resolve(true);
                        return null;
                    }
                    mc.getLanguageManager().setSelected(code);       // 바닐라 언어 화면과 같은 순서
                    mc.options.languageCode = code;
                    mc.reloadResourcePacks().whenComplete((v, err) -> {
                        if (err != null) a.reject("OperationError", String.valueOf(err.getMessage()));
                        else a.resolve(true);
                    });
                    mc.options.save();
                    return null;
                });
                yield a.marker();
            }
            case "resourcePacks" -> ctx.onRender(() -> {
                PackRepository repo = mc.getResourcePackRepository();
                List<Object> available = new ArrayList<>();
                for (Pack p : repo.getAvailablePacks()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", p.getId());
                    m.put("title", p.getTitle().getString());
                    m.put("description", p.getDescription().getString());
                    m.put("compatible", p.getCompatibility().isCompatible());
                    m.put("required", p.isRequired());
                    m.put("fixed", p.isFixedPosition());
                    available.add(m);
                }
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("available", available);
                out.put("selected", new ArrayList<>(repo.getSelectedIds()));
                return out;
            });
            case "setResourcePacks" -> {
                if (!(ModuleArgs.at(args, 0) instanceof List<?> l)) throw new IllegalArgumentException("ids must be an array");
                List<String> ids = new ArrayList<>();
                for (Object x : l) ids.add(String.valueOf(x));
                ModuleContext.Async a = ctx.async();
                ctx.onRender(() -> {
                    PackRepository repo = mc.getResourcePackRepository();
                    List<String> wanted = new ArrayList<>();
                    for (Pack p : repo.getAvailablePacks()) if (p.isRequired()) wanted.add(p.getId());   // 필수 팩은 끌 수 없다
                    for (String id : ids) {
                        if (repo.getPack(id) == null) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.unknown_pack", id));
                        if (!wanted.contains(id)) wanted.add(id);
                    }
                    if (new ArrayList<>(repo.getSelectedIds()).equals(wanted)) {
                        a.resolve(false);
                        return null;
                    }
                    repo.setSelected(wanted);
                    // Options.updateResourcePacks 와 같은 일을 하되, 다시 읽기가 끝나는 시점을 알기 위해 직접 한다
                    mc.options.resourcePacks.clear();
                    mc.options.incompatibleResourcePacks.clear();
                    for (Pack p : repo.getSelectedPacks()) {
                        if (p.isFixedPosition()) continue;
                        mc.options.resourcePacks.add(p.getId());
                        if (!p.getCompatibility().isCompatible()) mc.options.incompatibleResourcePacks.add(p.getId());
                    }
                    mc.options.save();
                    mc.reloadResourcePacks().whenComplete((v, err) -> {
                        if (err != null) a.reject("OperationError", String.valueOf(err.getMessage()));
                        else a.resolve(true);
                    });
                    return null;
                });
                yield a.marker();
            }
            case "modelParts" -> ctx.onRender(() -> {
                List<Object> out = new ArrayList<>();
                for (PlayerModelPart p : PlayerModelPart.values()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", p.getId());
                    m.put("label", p.getName().getString());
                    m.put("enabled", mc.options.isModelPartEnabled(p));
                    out.add(m);
                }
                return out;
            });
            case "setModelPart" -> {
                String id = ModuleArgs.str(args, 0, "id");
                boolean on = Boolean.TRUE.equals(ModuleArgs.at(args, 1));
                ctx.onRender(() -> {
                    for (PlayerModelPart p : PlayerModelPart.values()) {
                        if (p.getId().equals(id)) {
                            mc.options.setModelPart(p, on);
                            return null;
                        }
                    }
                    throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.options.unknown", id));
                });
                yield null;
            }
            default -> null;
        };
    }
}
