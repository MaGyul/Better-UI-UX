package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * 대체 화면의 요소를 원래(그림자) 화면의 바닐라 위젯에 묶는다: {@code <stack vanilla="menu.options">}.
 * 묶인 요소는 그 위젯의 자리(위치·크기), 보임, 활성 상태, 툴팁을 그대로 따르고, 안의 {@code <label vanilla-message/>} 는 위젯 글자를 따른다
 * ({@code <rich-text vanilla-message/>} 면 색·서식까지). 입력(누르기, 끌기, 스크롤, 글자)은 그 위젯이 바닐라 그대로 처리한다(요소와 위젯의 자리가 같다).
 * 그래서 창 크기, GUI 배율, 데모 모드, 다른 모드가 옮긴 버튼까지 바닐라와 똑같고, 팩은 모양만 정하면 된다.
 *
 * <p>고르기({@code vanilla} 값):
 * <ul>
 *   <li>{@code menu.options} 또는 {@code key:menu.options}: 글자의 번역 키. 같은 키가 여럿이면 {@code key:menu.options#2}(두 번째)</li>
 *   <li>{@code text:Copyright Mojang AB...}: 보이는 글자 그대로</li>
 *   <li>{@code index:3}: 화면의 위젯 순서(목록 안의 위젯 포함, 0부터)</li>
 *   <li>{@code type:EditBox}: 위젯 클래스 이름(간단한 이름, {@code #n} 가능)</li>
 *   <li>{@code entry:4}: 목록의 줄(모든 목록의 줄을 화면 순서로, 0부터). 줄의 안쪽 사각형을 따르고, {@code vanilla-message} 는 줄의 이름(키 설정의 동작 이름 등)</li>
 *   <li>{@code a|b}: 앞에서부터 처음 찾은 것(싱글/멀티에서 키가 다른 버튼: {@code menu.returnToMenu|menu.disconnect})</li>
 * </ul>
 * 묶인 요소 안의 특별한 자식:
 * <ul>
 *   <li>{@code <image vanilla-icon/>}: 아이콘 버튼의 스프라이트(활성/비활성/호버)와 크기</li>
 *   <li>목록 줄과 그 안의 위젯 요소에는 줄의 boolean 필드가 {@code data-<이름>} 으로 붙는다(키 설정의 {@code data-has-collision})</li>
 *   <li>{@code vanilla-handle}: 슬라이더 손잡이. 값에 맞춰 {@code left} 가 바뀐다(슬라이더 요소 기준, 손잡이 폭 8)</li>
 *   <li>목록(스크롤 영역)에 묶인 요소: {@code vanilla-list-background}(목록 배경 타일, 스크롤과 함께 움직인다), {@code vanilla-separator="top|bottom"},
 *       {@code vanilla-scroll-track}, {@code vanilla-scroller}. 목록 요소에는 {@code vanilla-in-world} 가 붙는다(월드 안/밖 텍스처 고르기)</li>
 * </ul>
 * 목록의 줄 위젯은 바닐라가 목록을 그릴 때만 자리를 잡으므로, 그리기 전에 원래 화면의 목록을 버리는 렌더 상태에 한 번 그려 자리를 잡는다
 * (보이지 않는 줄의 위젯은 화면 밖으로 보낸다). 목록 안의 위젯에 대한 입력은 목록이 받아 나눠 준다(바닐라와 같은 경로).
 * {@code vanilla-render="true"} 면 요소를 그리지 않고 바닐라 위젯 자체를 그 자리에 그린다(따라 그리기 어려운 것).
 * 찾지 못하면 요소를 숨긴다. 렌더 스레드에서 쓴다.
 */
public final class VanillaBinding {
    /** 묶인 요소 하나. target 은 위젯 또는 목록의 줄({@link LayoutElement}). */
    record Bound(UiElement element, Object target, boolean render) {}

    /** 보이지 않는 줄의 위젯을 보내는 자리. */
    private static final int OFFSCREEN = -100000;

    private final ShadowScreen shadow;
    private List<Bound> bound = List.of();
    private final Map<UiNode, Map<String, String>> styles = new IdentityHashMap<>();
    private Map<Object, AbstractWidget> owners = Map.of();
    private AbstractWidget pressed, focused;

    VanillaBinding(ShadowScreen shadow) { this.shadow = shadow; }

    // ---- 원래 화면 훑기 ----

    /** 원래 화면의 모든 위젯(목록·컨테이너 안까지, 화면 순서). */
    public static List<AbstractWidget> widgets(GuiEventListener root) {
        List<AbstractWidget> out = new ArrayList<>();
        walk(root, (l, list, entry) -> {
            if (l != entry && l instanceof AbstractWidget w) out.add(w);
        });
        return out;
    }

    /** 원래 화면의 모든 목록 줄(화면 순서). */
    public static List<LayoutElement> entries(GuiEventListener root) {
        List<LayoutElement> out = new ArrayList<>();
        walk(root, (l, list, entry) -> {
            if (l == entry && l instanceof LayoutElement e) out.add(e);
        });
        return out;
    }

    private interface Visitor {
        /**
         * @param list  가장 바깥 목록(그 목록 자신이거나 밖이면 null)
         * @param entry 지금 줄(줄 자신을 알릴 때는 l == entry, 밖이면 null)
         */
        void visit(GuiEventListener l, AbstractWidget list, GuiEventListener entry);
    }

    private static void walk(GuiEventListener root, Visitor v) { walk(root, null, null, v, 0, new int[1]); }

    private static void walk(GuiEventListener l, AbstractWidget list, GuiEventListener entry, Visitor v, int depth, int[] count) {
        if (depth > 12 || count[0]++ > 4096) return;
        v.visit(l, list, entry);
        if (!(l instanceof ContainerEventHandler c)) return;
        boolean isList = l instanceof AbstractSelectionList<?>;
        AbstractWidget innerList = list == null && isList ? (AbstractWidget) l : list;
        for (GuiEventListener child : c.children()) {
            if (isList) {
                v.visit(child, innerList, child);                                 // 줄 자신(위젯이 아니다)
                if (child instanceof ContainerEventHandler row) {
                    for (GuiEventListener g : row.children()) walk(g, innerList, child, v, depth + 2, count);
                }
            } else {
                walk(child, innerList, entry, v, depth + 1, count);
            }
        }
    }

    static String keyOf(AbstractWidget w) {
        return w.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    /** 고르기 값으로 위젯을 찾는다(없으면 null). {@code entry:} 는 {@link #findTarget} 을 쓴다. */
    public static AbstractWidget find(List<AbstractWidget> all, String selector) {
        return findTarget(all, List.of(), selector) instanceof AbstractWidget w ? w : null;
    }

    /** 고르기 값으로 위젯 또는 목록 줄을 찾는다(없으면 null). */
    public static Object findTarget(List<AbstractWidget> all, List<LayoutElement> entries, String selector) {
        if (selector == null || selector.isBlank()) return null;
        if (selector.indexOf('|') >= 0) {
            for (String alt : selector.split("\\|")) {
                Object t = findTarget(all, entries, alt);
                if (t != null) return t;
            }
            return null;
        }
        String s = selector.trim();
        String kind = "key";
        int colon = s.indexOf(':');
        if (colon > 0 && s.substring(0, colon).matches("key|text|index|type|entry")) {
            kind = s.substring(0, colon);
            s = s.substring(colon + 1);
        }
        if (kind.equals("index") || kind.equals("entry")) {
            List<?> from = kind.equals("index") ? all : entries;
            try {
                int i = Integer.parseInt(s.trim());
                return i >= 0 && i < from.size() ? from.get(i) : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        int nth = 1;
        int hash = s.lastIndexOf('#');
        if (hash > 0 && s.substring(hash + 1).matches("\\d+")) {
            nth = Math.max(1, Integer.parseInt(s.substring(hash + 1)));
            s = s.substring(0, hash);
        }
        int seen = 0;
        for (AbstractWidget w : all) {
            boolean match = switch (kind) {
                case "text" -> w.getMessage().getString().equals(s);
                case "type" -> w.getClass().getSimpleName().equals(s);
                default -> keyOf(w).equals(s);
            };
            if (match && ++seen == nth) return w;
        }
        return null;
    }

    /** 위젯의 종류(스크립트가 줄을 만들 때 쓴다). */
    static String kindOf(AbstractWidget w) {
        if (w instanceof AbstractScrollArea) return "list";
        if (w instanceof AbstractSliderButton) return "slider";
        if (w instanceof EditBox) return "edit";
        if (w instanceof Checkbox) return "checkbox";
        if (w instanceof CycleButton<?>) return "cycle";
        if (w instanceof SpriteIconButton) return "icon";
        if (w instanceof AbstractButton) return "button";
        if (w instanceof net.minecraft.client.gui.components.AbstractStringWidget || w instanceof net.minecraft.client.gui.components.FocusableTextWidget) return "text";
        return "other";
    }

    /**
     * 원래 화면의 위젯과 목록 줄 설명({@code uiux:screen.vanilla()}): 스크립트가 목록의 줄을 {@code vanilla="index:n"}/{@code entry:n} 요소로 만든다.
     * {widgets: [{index, type, kind, key, text, active, visible, x, y, width, height, list, entry, value}], entries: [{index, type, list, label, x, y, width, height}]}
     */
    public static Map<String, Object> describe(GuiEventListener root) {
        List<Object> ws = new ArrayList<>(), es = new ArrayList<>();
        Map<Object, Integer> widgetIndex = new IdentityHashMap<>(), entryIndex = new IdentityHashMap<>();
        walk(root, (l, list, entry) -> {
            if (l == entry && l instanceof LayoutElement e) {
                entryIndex.put(l, es.size());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("index", es.size());
                m.put("type", l.getClass().getSimpleName());
                m.put("list", list == null ? -1 : widgetIndex.getOrDefault(list, -1));
                Component label = entryLabel(l);
                m.put("label", label == null ? null : label.getString());
                m.put("x", e.getX() + 2);
                m.put("y", e.getY() + 2);
                m.put("width", e.getWidth() - 4);
                m.put("height", e.getHeight() - 4);
                es.add(m);
            } else if (l instanceof AbstractWidget w) {
                widgetIndex.put(w, ws.size());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("index", ws.size());
                m.put("type", w.getClass().getSimpleName());
                m.put("kind", kindOf(w));
                m.put("key", keyOf(w));
                m.put("text", w.getMessage().getString());
                m.put("active", w.active);
                m.put("visible", w.visible);
                m.put("x", w.getX());
                m.put("y", w.getY());
                m.put("width", w.getWidth());
                m.put("height", w.getHeight());
                m.put("list", list == null || list == w ? -1 : widgetIndex.getOrDefault(list, -1));
                m.put("entry", entry == null ? -1 : entryIndex.getOrDefault(entry, -1));
                if (w instanceof AbstractSliderButton) m.put("value", sliderValue(w));
                ws.add(m);
            }
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("widgets", ws);
        out.put("entries", es);
        return out;
    }

    // ---- 리플렉션 도우미(바닐라가 감춘 값) ----

    private static final Map<String, Object> REFLECT = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Object MISSING = new Object();

    private static Field field(Class<?> c, String name) {
        Object o = REFLECT.computeIfAbsent(c.getName() + "#" + name, k -> {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return MISSING;
            }
        });
        return o instanceof Field f ? f : null;
    }

    private static Method method(Class<?> c, String name) {
        Object o = REFLECT.computeIfAbsent(c.getName() + "." + name, k -> {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return MISSING;
            }
        });
        return o instanceof Method m ? m : null;
    }

    private static Object get(Field f, Object o) {
        try {
            return f == null ? null : f.get(o);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static int callInt(Class<?> c, String name, Object o, int fallback) {
        try {
            Method m = method(c, name);
            return m == null ? fallback : ((Number) m.invoke(o)).intValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    private static boolean callBool(Class<?> c, String name, Object o) {
        try {
            Method m = method(c, name);
            return m != null && (Boolean) m.invoke(o);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static String tooltipText(AbstractWidget w) {
        Object holder = get(field(AbstractWidget.class, "tooltip"), w);
        if (!(holder instanceof net.minecraft.client.gui.components.WidgetTooltipHolder h)) return null;
        Tooltip t = h.get();
        return t == null || !(get(field(Tooltip.class, "message"), t) instanceof Component c) ? null : c.getString();
    }

    static double sliderValue(AbstractWidget w) {
        return get(field(AbstractSliderButton.class, "value"), w) instanceof Double d ? d : 0;
    }

    /** 아이콘 버튼의 {스프라이트 주소, 너비, 높이}(아이콘 버튼이 아니면 null). */
    private static Object[] iconOf(AbstractWidget w) {
        if (!(w instanceof SpriteIconButton)) return null;
        Class<?> c = SpriteIconButton.class;
        if (!(get(field(c, "sprite"), w) instanceof net.minecraft.client.gui.components.WidgetSprites sprites)) return null;
        Object sw = get(field(c, "spriteWidth"), w), sh = get(field(c, "spriteHeight"), w);
        if (!(sw instanceof Integer iw) || !(sh instanceof Integer ih)) return null;
        return new Object[] {"sprite:" + sprites.get(w.active, w.isHoveredOrFocused()), iw, ih};
    }

    /** 목록 줄의 이름: 줄 클래스(와 조상)의 첫 {@link Component} 필드(키 설정의 동작 이름 등). */
    private static Component entryLabel(Object entry) {
        for (Class<?> c = entry.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType() != Component.class) continue;
                if (get(field(c, f.getName()), entry) instanceof Component comp) return comp;
            }
        }
        return null;
    }

    /** 목록 줄의 boolean 필드들(키 설정의 hasCollision 등): {@code data-<이름>} 속성으로 붙인다. */
    private static Map<String, String> entryFlags(Object entry) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Class<?> c = entry.getClass(); c != null && c != Object.class && !c.getName().startsWith("net.minecraft.client.gui.components."); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType() != boolean.class) continue;
                Object v = get(field(c, f.getName()), entry);
                out.put("data-" + f.getName().replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase(java.util.Locale.ROOT), String.valueOf(v));
            }
        }
        return out;
    }

    private static String json(Component c) {
        try {
            return net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, c)
                    .result().map(Object::toString).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- 목록 줄 자리 잡기 ----

    /** 원래 화면의 목록들을 버리는 렌더 상태에 그려 줄 위젯의 자리를 잡는다(보이지 않는 줄의 위젯은 화면 밖으로). */
    private void layoutLists(int mouseX, int mouseY, float delta) {
        List<AbstractWidget> lists = new ArrayList<>();
        walk(shadow.original, (l, list, entry) -> {
            if (list == null && l instanceof AbstractSelectionList<?> s && s.visible) lists.add(s);   // 가장 바깥 목록
        });
        if (lists.isEmpty()) return;
        GuiGraphicsExtractor scratch = new GuiGraphicsExtractor(Minecraft.getInstance(), new GuiRenderState(), mouseX, mouseY);
        for (AbstractWidget list : lists) {
            walk(list, (l, owner, entry) -> {
                if (entry != null && l != entry && l instanceof AbstractWidget w) w.setY(OFFSCREEN);
            });
            list.extractRenderState(scratch, mouseX, mouseY, delta);
        }
    }

    // ---- 문서에 반영 ----

    private void style(UiElement e, String prop, String value) {
        Map<String, String> m = styles.computeIfAbsent(e.node(), k -> new HashMap<>());
        if (m.containsKey(prop) && Objects.equals(m.get(prop), value)) return;
        m.put(prop, value);
        e.setStyle(prop, value);
    }

    private static void attr(UiElement e, String name, String value) {
        if (!Objects.equals(e.attr(name), value)) e.setAttr(name, value);
    }

    private void rect(UiElement e, int x, int y, int w, int h) {
        style(e, "position", "fixed");
        style(e, "left", x + "px");
        style(e, "top", y + "px");
        style(e, "width", w + "px");
        style(e, "height", h + "px");
    }

    private void visible(UiElement e, boolean v) { style(e, "visible", v ? null : "false"); }

    /** 문서의 묶인 요소를 바닐라 위젯에 맞춘다(그리기 직전, 렌더 스레드에서). 바뀐 것만 고친다. */
    void apply(UiDocument doc, int mouseX, int mouseY, float delta) {
        var lock = doc.lock();
        lock.lock();
        try {
            if (doc.queryAll("[vanilla]").isEmpty()) {
                bound = List.of();
                return;
            }
        } finally {
            lock.unlock();
        }
        layoutLists(mouseX, mouseY, delta);                                       // 바닐라 코드는 문서 잠금 밖에서
        List<AbstractWidget> all = widgets(shadow.original);
        List<LayoutElement> entries = entries(shadow.original);
        Map<Object, AbstractWidget> own = new IdentityHashMap<>();
        Map<Object, Object> rowOf = new IdentityHashMap<>();
        walk(shadow.original, (l, list, entry) -> {
            if (list != null && l != list) own.put(l, list);
            if (entry != null && l != entry) rowOf.put(l, entry);
        });
        owners = own;
        boolean inWorld = Minecraft.getInstance().level != null;
        lock.lock();
        try {
            List<Bound> out = new ArrayList<>();
            for (UiElement e : doc.queryAll("[vanilla]")) {
                Object t = findTarget(all, entries, e.attr("vanilla"));
                boolean render = "true".equalsIgnoreCase(String.valueOf(e.attr("vanilla-render")).trim());
                if (t == null) {
                    visible(e, false);
                    continue;
                }
                if (t instanceof AbstractWidget w) {
                    applyWidget(e, w, inWorld);
                    Object row = rowOf.get(w);
                    if (row != null) entryFlags(row).forEach((k, v) -> attr(e, k, v));   // 줄의 상태(키 충돌 등)를 줄 안 위젯 요소에도
                }
                else applyEntry(e, (LayoutElement) t);
                out.add(new Bound(e, t, render));
            }
            bound = out;
        } finally {
            lock.unlock();
        }
    }

    private void applyEntry(UiElement e, LayoutElement en) {
        rect(e, en.getX() + 2, en.getY() + 2, en.getWidth() - 4, en.getHeight() - 4);
        visible(e, true);
        message(e, entryLabel(en));
        entryFlags(en).forEach((k, v) -> attr(e, k, v));
    }

    private void message(UiElement e, Component msg) {
        if (msg == null) return;
        String text = msg.getString();
        List<UiElement> targets = new ArrayList<>(e.queryAll("[vanilla-message]"));
        if (e.attr("vanilla-message") != null) targets.add(e);
        for (UiElement l : targets) {
            if (l.tag().equals("rich-text")) {
                String j = json(msg);
                if (j != null) attr(l, "json", j);
            } else {
                attr(l, "text", text);
            }
        }
    }

    private void applyWidget(UiElement e, AbstractWidget w, boolean inWorld) {
        rect(e, w.getX(), w.getY(), w.getWidth(), w.getHeight());
        visible(e, w.visible);
        attr(e, "enabled", w.active ? null : "false");
        attr(e, "tooltip", tooltipText(w));
        message(e, w.getMessage());
        Object[] icon = iconOf(w);
        for (UiElement ic : e.queryAll("[vanilla-icon]")) {
            if (icon == null) {
                visible(ic, false);
                continue;
            }
            attr(ic, "src", (String) icon[0]);
            style(ic, "width", icon[1] + "px");
            style(ic, "height", icon[2] + "px");
        }
        if (w instanceof AbstractSliderButton) {
            double v = sliderValue(w);
            attr(e, "vanilla-value", String.valueOf(Math.round(v * 1000) / 1000.0));
            for (UiElement h : e.queryAll("[vanilla-handle]")) {
                style(h, "position", "absolute");
                style(h, "left", (int) (v * (w.getWidth() - 8)) + "px");
                style(h, "top", "0px");
                style(h, "width", "8px");
                style(h, "height", w.getHeight() + "px");
            }
        }
        if (w instanceof AbstractScrollArea area) applyScrollArea(e, area, inWorld);
    }

    private void applyScrollArea(UiElement e, AbstractScrollArea a, boolean inWorld) {
        attr(e, "vanilla-in-world", String.valueOf(inWorld));
        int scroll = (int) a.scrollAmount();
        attr(e, "vanilla-scroll", String.valueOf(scroll));
        attr(e, "vanilla-scroll-max", String.valueOf(a.maxScrollAmount()));
        boolean scrollable = callBool(AbstractScrollArea.class, "scrollable", a);
        int sbx = callInt(AbstractScrollArea.class, "scrollBarX", a, a.getRight() - a.scrollbarWidth());
        int sbw = a.scrollbarWidth();
        for (UiElement c : e.queryAll("[vanilla-list-background]")) {
            rect(c, a.getX(), a.getY(), a.getWidth(), a.getHeight());
            style(c, "uv", a.getRight() + " " + (a.getBottom() + scroll) + " " + a.getWidth() + " " + a.getHeight());
            style(c, "tex", "32 32");
        }
        for (UiElement c : e.queryAll("[vanilla-separator]")) {
            boolean top = "top".equalsIgnoreCase(c.attr("vanilla-separator"));
            rect(c, a.getX(), top ? a.getY() - 2 : a.getBottom(), a.getWidth(), 2);
            style(c, "uv", "0 0 " + a.getWidth() + " 2");
            style(c, "tex", "32 2");
        }
        for (UiElement c : e.queryAll("[vanilla-scroll-track]")) {
            rect(c, sbx, a.getY(), sbw, a.getHeight());
            visible(c, scrollable);
        }
        for (UiElement c : e.queryAll("[vanilla-scroller]")) {
            rect(c, sbx, a.scrollBarY(), sbw, callInt(AbstractScrollArea.class, "scrollerHeight", a, 32));
            visible(c, scrollable);
        }
    }

    /** {@code vanilla-render} 요소: 바닐라 위젯 자체를 그린다(문서를 그린 뒤). */
    void paint(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        for (Bound b : bound) {
            if (b.render() && b.target() instanceof AbstractWidget w && w.visible) w.extractRenderState(g, mouseX, mouseY, delta);
        }
    }

    /** 이 위젯이 묶여 있는가(외래 위젯 목록에서 뺀다). 목록 안의 위젯은 그 목록이 묶여 있으면 묶인 것으로 본다. */
    boolean isBound(AbstractWidget w) {
        AbstractWidget owner = owners.get(w);
        for (Bound b : bound) if (b.target() == w || (owner != null && b.target() == owner)) return true;
        return false;
    }

    // ---- 입력: 묶인 위젯이 바닐라 그대로 처리한다(목록 안의 것은 목록이 나눠 준다) ----

    /** 입력을 받을 위젯: 목록 안의 위젯·줄이면 그 목록. */
    private AbstractWidget route(Object target) {
        AbstractWidget owner = owners.get(target);
        if (owner != null) return owner;
        return target instanceof AbstractWidget w ? w : null;
    }

    /** 키 설정 화면이 다음 키를 기다리는 중인가(그때는 키와 마우스를 원래 화면이 받는다). */
    private boolean capturing() {
        return shadow.original instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen k && k.selectedKey != null;
    }

    private static GuiEventListener leaf(GuiEventListener l) {
        int guard = 0;
        while (l instanceof ContainerEventHandler c && c.getFocused() != null && guard++ < 16) l = c.getFocused();
        return l;
    }

    boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (capturing()) return shadow.original.mouseClicked(e, doubleClick);
        AbstractWidget hit = null;
        for (Bound b : bound) {
            AbstractWidget w = route(b.target());
            if (w != null && w.visible && b.element().width() > 0 && w.isMouseOver(e.x(), e.y())) hit = w;
        }
        if (focused != null && focused != hit) {
            focused.setFocused(false);
            focused = null;
        }
        if (hit == null || !hit.mouseClicked(e, doubleClick)) return false;
        pressed = hit;
        if (leaf(hit) instanceof EditBox) {
            hit.setFocused(true);
            focused = hit;
        }
        return true;
    }

    boolean mouseReleased(MouseButtonEvent e) {
        AbstractWidget w = pressed;
        pressed = null;
        return w != null && (w.mouseReleased(e) || true);
    }

    boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return pressed != null && pressed.mouseDragged(e, dx, dy);
    }

    boolean mouseScrolled(double x, double y, double sx, double sy) {
        for (Bound b : bound) {
            AbstractWidget w = route(b.target());
            if (w != null && w.visible && w.isMouseOver(x, y) && w.mouseScrolled(x, y, sx, sy)) return true;
        }
        return false;
    }

    /** 이 키를 묶인 위젯(또는 키를 기다리는 원래 화면)이 받는가. Esc 는 입력 칸이 아니라 화면이 받는다. */
    boolean wantsKey(KeyEvent e) {
        return capturing() || (focused != null && e.key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
    }

    boolean keyPressed(KeyEvent e) {
        if (capturing()) return shadow.original.keyPressed(e);
        return focused != null && focused.keyPressed(e);
    }

    /** 키 설정 화면은 키를 뗄 때도 처리한다(NeoForge 의 조합키). */
    boolean keyReleased(KeyEvent e) {
        return shadow.original instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen && shadow.original.keyReleased(e);
    }

    boolean charTyped(CharacterEvent e) { return focused != null && focused.charTyped(e); }

    boolean hasFocus() { return focused != null; }
}
