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
import net.minecraft.client.input.PreeditEvent;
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
 *   <li>{@code kind:list}: 위젯 종류(list, slider, edit, checkbox, cycle, icon, button, text, other. {@code #n} 가능)</li>
 *   <li>{@code entry:4}: 목록의 줄(모든 목록의 줄을 화면 순서로, 0부터). 줄의 안쪽 사각형을 따르고, {@code vanilla-message} 는 줄의 이름(키 설정의 동작 이름 등)</li>
 *   <li>{@code screen}: 원래 화면 자신. 컨테이너 화면이면 GUI 영역(leftPos, topPos, imageWidth, imageHeight), 아니면 화면 전체.
 *       안의 {@code vanilla-field} 는 화면의 값(제목, 메뉴의 진행도 등)을 읽는다</li>
 *   <li>{@code a|b}: 앞에서부터 처음 찾은 것(싱글/멀티에서 키가 다른 버튼: {@code menu.returnToMenu|menu.disconnect})</li>
 * </ul>
 * 묶인 요소 안의 특별한 자식:
 * <ul>
 *   <li>{@code <image vanilla-icon/>}: 아이콘 버튼의 스프라이트(활성/비활성/호버)와 크기</li>
 *   <li>목록 줄과 그 안의 위젯 요소에는 줄의 boolean 필드가 {@code data-<이름>} 으로 붙는다(키 설정의 {@code data-has-collision}).
 *       줄 요소에는 {@code vanilla-selected}, {@code vanilla-focused}(목록에 포커스)도 붙는다</li>
 *   <li>{@code vanilla-field="serverData.motd"}: 묶인 줄·위젯의 필드(또는 인자 없는 메서드)를 점으로 따라간 값. 글자(Component, 문자열, 숫자)는
 *       {@code text}(rich-text 면 {@code json}), Identifier 는 {@code src}({@code vanilla-sprite} 가 있으면 {@code sprite:}), 서버·월드 아이콘(FaviconTexture)은
 *       텍스처 {@code src}, 위젯(StringWidget 등)은 그 자리·글자, 그 밖의 값은 {@code vanilla-value} 속성. null 이면 {@code vanilla-value="null"}.
 *       숫자 값에 {@code vanilla-scale="width 24"}(속성 배수 [더할 값])를 주면 그 속성을 {@code ceil(값×배수)+더할 값} px 로 둔다(화로 진행도, 상자 높이)</li>
 *   <li>{@code vanilla-left="titleLabelX"}, {@code vanilla-top="titleLabelY"}: 숫자 필드 값을 {@code left}/{@code top} px 로(컨테이너 제목 자리)</li>
 *   <li>{@code vanilla-same="selectedTab"}: {@code vanilla-field} 값이 이 경로의 값과 같은 객체면 {@code vanilla-selected="true"}(고른 발전과제 탭)</li>
 *   <li>경로는 목록·맵의 n 번째({@code tabs.0}, 맵은 값의 순서)와 정적 필드도 따라간다</li>
 * </ul>
 * {@code vanilla="screen"} 요소의 {@code vanilla-paint="extractInside"} 는 원래 화면의 그 메서드(첫 인자가 그리기 객체, 나머지는 마우스 x·y와 프레임 시간)로
 * 그 부분만 바닐라가 그리게 한다({@code commandSuggestions.extractRenderState} 처럼 경로 뒤의 메서드도 된다). {@code vanilla-paint-layer="below"} 면 문서 아래에,
 * 아니면 문서 위에 그린다. {@code vanilla-paint="chat"} 은 채팅 화면의 입력 줄 바탕과 채팅 기록(바닐라 채팅 화면과 같이).
 * <ul>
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
    /** vanilla-paint: {경로.메서드 또는 chat, 아래?}. 문서 순서. */
    private record Paint(String spec, boolean below) {}

    private List<Paint> paints = List.of();
    /** 문서 위에 그릴 것(위쪽 vanilla-paint 와 vanilla-render 요소), 문서 순서. */
    private List<Object> above = List.of();
    private final Map<UiNode, Map<String, String>> styles = new IdentityHashMap<>();
    private Map<Object, AbstractWidget> owners = Map.of();
    private AbstractWidget pressed, focused;
    private String structure = "";
    private boolean initialFocus;
    private Runnable onStructureChanged = () -> { };

    VanillaBinding(ShadowScreen shadow) { this.shadow = shadow; }

    /** 원래 화면의 위젯·목록 줄 구성(개수와 종류)이 바뀔 때(월드 목록을 다 읽음, 서버 추가 등). 스크립트가 줄을 다시 만든다. */
    public void setOnStructureChanged(Runnable r) { this.onStructureChanged = r == null ? () -> { } : r; }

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
        if (colon > 0 && s.substring(0, colon).matches("key|text|index|type|kind|entry")) {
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
                case "kind" -> kindOf(w).equals(s);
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
                if (l == entry) for (AbstractWidget w : widgetFields(l)) w.setY(OFFSCREEN);   // 줄이 필드로 가진 위젯(월드 이름 글자 등)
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

    /** 레시피 책 단추 안내를 낸 요소(요소마다 한 번). */
    private final java.util.Set<UiNode> warnedBook = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * 레시피 책 화면({@code AbstractRecipeBookScreen.initButton})의 책 단추인가: 책 스프라이트를 쓰는 {@code ImageButton}. 스프라이트를 읽지 못하면
     * 바닐라 레시피 책 화면의 {@code ImageButton} 은 그것 하나라 단추로 본다.
     */
    private static boolean isRecipeBookButton(Object t) {
        if (!(t instanceof net.minecraft.client.gui.components.ImageButton b)) return false;
        Object sprites = get(field(net.minecraft.client.gui.components.ImageButton.class, "sprites"), b);
        return sprites == null || sprites == net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.RECIPE_BUTTON_SPRITES;
    }

    private boolean failed;

    private static String signature(List<AbstractWidget> all, List<LayoutElement> entries) {
        StringBuilder sig = new StringBuilder();
        for (AbstractWidget w : all) sig.append(w.getClass().getSimpleName()).append(',');
        for (LayoutElement en : entries) sig.append(en.getClass().getSimpleName()).append(';');
        return sig.toString();
    }

    /**
     * 스크립트가 원래 화면의 구성을 읽었을 때({@code screen.vanilla()}, 렌더 스레드): 그때의 구성을 기준으로 삼는다. 그래야 그 뒤에 바뀐 것(늦게
     * 읽힌 월드 목록 등)이 첫 그리기 전이라도 'vanilla' 이벤트로 간다. 전에는 첫 그리기 때의 구성을 기준으로 삼아, 스크립트가 첫 그리기 전에
     * 빈 목록을 읽고(onInit 기다리기) 그 사이 목록이 채워지면 이벤트가 오지 않아 줄이 비어 있었다.
     */
    public void rememberStructure() {
        structure = signature(widgets(shadow.original), entries(shadow.original));
    }

    /** 문서의 묶인 요소를 바닐라 위젯에 맞춘다(그리기 직전, 렌더 스레드에서). 바뀐 것만 고친다. 실패해도 게임을 멈추지 않는다(한 번 기록). */
    void apply(UiDocument doc, int mouseX, int mouseY, float delta) {
        try {
            doApply(doc, mouseX, mouseY, delta);
        } catch (RuntimeException e) {
            if (!failed) {
                failed = true;
                org.slf4j.LoggerFactory.getLogger("better_uiux").warn("[better-uiux] vanilla binding failed on {}", shadow.screenId, e);
            }
        }
    }

    private void doApply(UiDocument doc, int mouseX, int mouseY, float delta) {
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
        // 크기 바꾸기·돌아오기로 원래 화면이 위젯을 다시 만들면(모루 같은 화면은 resize 에서 새 EditBox) 낡은 참조를 버린다(screen-replace-plan 4.2)
        if (focused != null && !all.contains(focused)) focused = null;
        if (pressed != null && !all.contains(pressed)) pressed = null;
        List<LayoutElement> entries = entries(shadow.original);
        Map<Object, AbstractWidget> own = new IdentityHashMap<>();
        Map<Object, Object> rowOf = new IdentityHashMap<>();
        walk(shadow.original, (l, list, entry) -> {
            if (list != null && l != list) own.put(l, list);
            if (entry != null && l != entry) rowOf.put(l, entry);
        });
        owners = own;
        String sig = signature(all, entries);
        if (!sig.equals(structure)) {
            boolean first = structure.isEmpty();
            structure = sig;
            if (!first) onStructureChanged.run();
        }
        boolean inWorld = Minecraft.getInstance().level != null;
        lock.lock();
        try {
            List<Bound> out = new ArrayList<>();
            List<Paint> ps = new ArrayList<>();
            List<Object> ab = new ArrayList<>();
            UiNode root = doc.root();
            boolean bookOff = shadow.host() instanceof UiContainerScreen && shadow.original instanceof net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen<?>
                    && (root == null || !dev.magyul.betteruiux.core.xml.UiNode.boolAttr(root.attr("vanilla-slots"), "vanilla-slots", false));
            for (UiElement e : doc.queryAll("[vanilla]")) {
                String sel = String.valueOf(e.attr("vanilla")).trim();
                if (sel.equals("screen")) {                                        // 원래 화면 자신(컨테이너의 GUI 영역)
                    applyScreen(e, shadow.original);
                    String paint = e.attr("vanilla-paint");
                    if (paint != null && !paint.isBlank()) {
                        Paint p = new Paint(paint.trim(), "below".equalsIgnoreCase(String.valueOf(e.attr("vanilla-paint-layer")).trim()));
                        ps.add(p);
                        if (!p.below()) ab.add(p);
                    }
                    continue;
                }
                Object t = findTarget(all, entries, sel);
                boolean render = dev.magyul.betteruiux.core.xml.UiNode.boolAttr(e.attr("vanilla-render"), "vanilla-render", false);
                if (t == null) {
                    visible(e, false);
                    continue;
                }
                if (bookOff && isRecipeBookButton(t)) {
                    // 자유 배치 컨테이너 문서의 레시피 책 단추: 책은 1대1 모드에서만 그려지고 입력을 받는다. 이으면 보이지 않는 책을 토글하고
                    // 서버에 "열림" 을 저장해 다음 바닐라 인벤토리가 책이 열린 채 열렸다(screen-replace-plan 5.15, code-issues 8.5-45). 숨기고 한 번 알린다
                    visible(e, false);
                    if (warnedBook.add(e.node())) doc.warn(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.doc.recipe_book_needs_vanilla_slots", e.tag()));
                    continue;
                }
                if (t instanceof AbstractWidget w) {
                    applyWidget(e, w, inWorld);
                    Object row = rowOf.get(w);
                    if (row != null) entryFlags(row).forEach((k, v) -> attr(e, k, v));   // 줄의 상태(키 충돌 등)를 줄 안 위젯 요소에도
                }
                else applyEntry(e, (LayoutElement) t);
                Bound b = new Bound(e, t, render);
                out.add(b);
                if (render) ab.add(b);
            }
            bound = out;
            paints = ps;
            above = ab;
        } finally {
            lock.unlock();
        }
        if (!initialFocus) {                                                      // 원래 화면이 처음 포커스를 준 입력 칸(월드 검색 등)을 그대로
            initialFocus = true;
            if (leaf(shadow.original) instanceof EditBox box && isBound(box)) {
                box.setFocused(true);
                focused = route(box);
            }
        }
    }

    private void applyEntry(UiElement e, LayoutElement en) {
        rect(e, en.getX() + 2, en.getY() + 2, en.getWidth() - 4, en.getHeight() - 4);
        visible(e, true);
        message(e, entryLabel(en));
        entryFlags(en).forEach((k, v) -> attr(e, k, v));
        if (owners.get(en) instanceof AbstractSelectionList<?> list) {
            attr(e, "vanilla-selected", String.valueOf(list.getSelected() == en));
            attr(e, "vanilla-focused", String.valueOf(list.isFocused()));
        }
        applyFields(e, en);
    }

    // ---- vanilla-field ----

    /** 줄이 필드로 가진 위젯들(컨테이너가 아닌 줄이 직접 그리는 StringWidget 등). */
    private static List<AbstractWidget> widgetFields(Object entry) {
        List<AbstractWidget> out = new ArrayList<>();
        for (Class<?> c = entry.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic() || !AbstractWidget.class.isAssignableFrom(f.getType())) continue;
                // 줄이 가리키는 자기 목록(Entry.list, 바깥 클래스)은 빼고, 줄이 그리는 작은 위젯만
                if (get(field(c, f.getName()), entry) instanceof AbstractWidget w && !(w instanceof AbstractScrollArea) && !(w instanceof ContainerEventHandler)) out.add(w);
            }
        }
        return out;
    }

    // ---- 팩이 따라갈 수 있는 경로: 닫힌 허용 목록(screen-replace-plan 7-1) ----
    //
    // vanilla-field·vanilla-left/top/same 과 스크립트의 screen.vanillaValue 는 팩(대체 화면 팩은 스크립트가 켜진 채 돈다)이 정하는 경로다.
    // 예전에는 아무 private·정적 필드를 읽고 인자 없는 메서드를 불러 `minecraft.user.accessToken`(계정 토큰)을 읽거나 `minecraft.stop` 을 실행할 수
    // 있었다. 이제 아래 표의 소유 클래스·조각만 따라간다. 표는 내장 팩이 쓰는 전부다(두 로더 jar 에 있고, tabPage·getPage 는 NeoForge 에만 있다).
    // 내부 도우미(tooltipText, sliderValue …)는 팩이 이름을 정할 수 없으므로 이 표를 거치지 않고 field()/method() 를 그대로 쓴다.

    private static final Map<String, java.util.Set<String>> ALLOWED = new java.util.concurrent.ConcurrentHashMap<>(Map.ofEntries(
            Map.entry("net.minecraft.client.gui.screens.advancements.AdvancementsScreen", java.util.Set.of("leftPos", "topPos", "tabs", "selectedTab", "tabPage")),
            Map.entry("net.minecraft.client.gui.screens.advancements.AdvancementTab", java.util.Set.of("type", "index", "icon", "title", "getPage")),
            Map.entry("net.minecraft.client.gui.screens.worldselection.WorldSelectionList$WorldListEntry",
                    java.util.Set.of("icon", "worldNameText", "idAndLastPlayedText", "infoText", "summary")),
            Map.entry("net.minecraft.world.level.storage.LevelSummary",
                    java.util.Set.of("isLocked", "isCompatible", "requiresManualConversion", "shouldBackup", "isDowngrade")),
            Map.entry("net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$OnlineServerEntry", java.util.Set.of("icon", "serverData", "statusIcon")),
            Map.entry("net.minecraft.client.multiplayer.ServerData", java.util.Set.of("name", "motd", "status")),
            Map.entry("net.minecraft.client.gui.screens.inventory.AbstractContainerScreen",
                    java.util.Set.of("playerInventoryTitle", "titleLabelX", "titleLabelY", "inventoryLabelX", "inventoryLabelY", "menu")),
            Map.entry("net.minecraft.client.gui.screens.inventory.ContainerScreen", java.util.Set.of("containerRows")),
            Map.entry("net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen", java.util.Set.of("texture", "litProgressSprite", "burnProgressSprite")),
            Map.entry("net.minecraft.world.inventory.AbstractFurnaceMenu", java.util.Set.of("isLit", "getLitProgress", "getBurnProgress"))));

    /** 정적 필드로 받는 것(소유 클래스#이름). NeoForge 의 발전과제 탭 쪽 하나뿐이다. */
    private static final java.util.Set<String> ALLOWED_STATIC = java.util.Set.of("net.minecraft.client.gui.screens.advancements.AdvancementsScreen#tabPage");

    /** 한 걸음으로만 받는 것: 끝에 오면 값이 아니다(메뉴 객체를 그대로 내놓지 않는다). */
    private static final java.util.Set<String> STEP_ONLY = java.util.Set.of("net.minecraft.client.gui.screens.inventory.AbstractContainerScreen#menu");

    /** vanilla-paint 의 소유 경로로만 받는 것(값으로는 읽지 못한다). */
    private static final Map<String, java.util.Set<String>> PAINT_OWNERS = Map.of(
            "net.minecraft.client.gui.screens.ChatScreen", java.util.Set.of("commandSuggestions"));

    /** vanilla-paint 로 부를 수 있는 그리기 메서드(소유 클래스 → 이름). 그 밖은 한 번 경고하고 무시한다(screen-replace-plan 7-2). */
    private static final Map<String, java.util.Set<String>> PAINT_METHODS = Map.of(
            "net.minecraft.client.gui.screens.advancements.AdvancementsScreen", java.util.Set.of("extractInside", "extractTooltips"),
            "net.minecraft.client.gui.components.CommandSuggestions", java.util.Set.of("extractRenderState"));

    /**
     * 표의 한 줄: 바닐라 컨테이너 화면({@code AbstractContainerScreen} 의 바닐라 하위 클래스)의 {@code extractBackground}. 컨테이너 문서가
     * {@code vanilla-paint="extractBackground" vanilla-paint-layer="below"} 로 원래 GUI 배경을 그 자리에 그린다(screen-replace-plan 5.6·7-2).
     * 원래 화면의 어둡게도 함께 돌아 세계가 한 번 더 어두워지므로 보통은 {@code <screen use="vanilla">} 가 낫다.
     */
    private static boolean containerBackground(Class<?> c, String name) {
        return name.equals("extractBackground") && c.getName().startsWith("net.minecraft.")
                && net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(c);
    }

    /**
     * 모드 화면의 필드·순수 getter 를 팩이 읽게 허락한다({@code UiApi.allowVanillaPath}). 값을 돌려주기만 하고 상태를 바꾸지 않는 멤버만 넣는다.
     * 정적 멤버는 받지 않는다.
     */
    public static void allow(Class<?> owner, String member) {
        ALLOWED.compute(owner.getName(), (k, v) -> {
            java.util.Set<String> out = new java.util.HashSet<>(v == null ? java.util.Set.of() : v);
            out.add(member);
            return java.util.Set.copyOf(out);
        });
    }

    /** {@code a.b.c}: 허용 목록의 필드 또는 인자 없는 getter 를 차례로 따라간다. 목록·맵은 숫자 조각(n 번째)과 {@code size} 만. 못 찾거나 막히면 null. */
    public static Object path(Object o, String p) { return path(o, p, false); }

    private static Object path(Object o, String p, boolean paintOwner) {
        if (p == null) return null;
        String[] segs = p.split("\\.");
        for (int i = 0; i < segs.length; i++) {
            if (o == null) return null;
            String name = segs[i].trim();
            if (name.endsWith("()")) name = name.substring(0, name.length() - 2);
            boolean last = i == segs.length - 1;
            if (o instanceof java.util.Collection<?> || o instanceof Map<?, ?>) {           // 목록·맵: 리플렉션 없이
                java.util.Collection<?> items = o instanceof Map<?, ?> m ? m.values() : (java.util.Collection<?>) o;
                if (name.equals("size")) {
                    o = items.size();
                    continue;
                }
                if (!name.matches("\\d{1,6}")) return null;
                int n = Integer.parseInt(name), k = 0;
                Object next = null;
                for (Object it : items) {
                    if (k++ == n) {
                        next = it;
                        break;
                    }
                }
                o = next;
                continue;
            }
            if (name.equals("title") && o instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs) {   // Screen 의 제목(공개 getter)
                o = acs.getTitle();
                continue;
            }
            Object next = MISSING;
            for (Class<?> c = o.getClass(); c != null && c != Object.class && next == MISSING; c = c.getSuperclass()) {
                String key = c.getName();
                java.util.Set<String> allowed = ALLOWED.get(key);
                boolean ok = allowed != null && allowed.contains(name);
                // 그리기 소유 경로: paintPart 는 메서드 이름을 뺀 소유 경로만 넘기므로 그 마지막 걸음(commandSuggestions)도 받는다.
                // 전에는 "!last" 라 마지막 걸음이 늘 거절돼 대체한 채팅이 명령 자동 완성 목록·사용법 줄을 그리지 않았다(깨끗한 인스턴스 확인 2026-11-28)
                if (!ok && paintOwner) ok = PAINT_OWNERS.getOrDefault(key, java.util.Set.of()).contains(name);
                if (!ok) continue;
                if (last && STEP_ONLY.contains(key + "#" + name)) return null;
                Field f = field(c, name);
                if (f != null && (!Modifier.isStatic(f.getModifiers()) || ALLOWED_STATIC.contains(key + "#" + name))) {
                    next = get(f, Modifier.isStatic(f.getModifiers()) ? null : o);
                    break;
                }
                Method m = method(c, name);
                if (m != null && !Modifier.isStatic(m.getModifiers())) {
                    try {
                        next = m.invoke(o);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        next = null;
                    }
                }
            }
            if (next == MISSING) return null;
            o = next;
        }
        return o;
    }

    private void applyScreen(UiElement e, net.minecraft.client.gui.screens.Screen s) {
        if (s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> c) {
            int[] o = UiContainerScreen.origin(c);
            // 기하는 팩이 정하는 경로가 아니라 고정 이름이라 허용 목록을 거치지 않는다(캐시한 Field)
            Object w = get(field(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class, "imageWidth"), c);
            Object h = get(field(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class, "imageHeight"), c);
            rect(e, o[0], o[1], w instanceof Integer iw ? iw : 176, h instanceof Integer ih ? ih : 166);
        } else {
            rect(e, 0, 0, s.width, s.height);
        }
        visible(e, true);
        applyFields(e, s);
    }

    private void applyFields(UiElement e, Object target) {
        for (String side : new String[] {"left", "top"}) {
            for (UiElement f : e.queryAll("[vanilla-" + side + "]")) {
                if (path(target, f.attr("vanilla-" + side)) instanceof Number n) style(f, side, n.intValue() + "px");
            }
        }
        for (UiElement f : e.queryAll("[vanilla-field]")) {
            Object v = path(target, f.attr("vanilla-field"));
            String same = f.attr("vanilla-same");
            if (same != null) attr(f, "vanilla-selected", String.valueOf(v != null && v == path(target, same)));
            String scale = f.attr("vanilla-scale");
            if (scale != null && v instanceof Number n) {                       // 진행도·칸 수 → 크기/자리
                String[] parts = scale.trim().split("\\s+");
                try {
                    double factor = parts.length > 1 ? Double.parseDouble(parts[1]) : 1;
                    int add = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
                    style(f, parts[0], ((int) Math.ceil(n.doubleValue() * factor) + add) + "px");
                } catch (NumberFormatException ignored) {
                    // 잘못 쓴 vanilla-scale 은 무시한다
                }
            }
            if (v instanceof AbstractWidget w) {
                rect(f, w.getX(), w.getY(), w.getWidth(), w.getHeight());
                visible(f, w.visible);
                setMessage(f, w.getMessage());
            } else if (v instanceof Component c) {
                setMessage(f, c);
            } else if (v instanceof net.minecraft.resources.Identifier id) {
                attr(f, "src", (f.attr("vanilla-sprite") != null ? "sprite:" : "") + id);
                visible(f, true);
            } else if (v instanceof net.minecraft.client.gui.screens.FaviconTexture t) {
                attr(f, "src", t.textureLocation().toString());
                visible(f, true);
            } else if (v instanceof String || v instanceof Number) {
                if (f.tag().equals("label") || f.tag().equals("rich-text")) attr(f, "text", String.valueOf(v));
                attr(f, "vanilla-value", String.valueOf(v));
            } else if (v == null || v instanceof Boolean || v instanceof Enum<?> || v instanceof net.minecraft.world.item.ItemStack) {
                attr(f, "vanilla-value", String.valueOf(v));                     // 잎 형식만 글로 쓴다(screen-replace-plan 7-3)
                if (v == null && f.tag().equals("image")) visible(f, false);
            } else {
                attr(f, "vanilla-value", "object");                              // 그 밖의 객체는 toString 이 새는 통로가 되지 않게 고정 표시만
            }
        }
    }

    private void setMessage(UiElement l, Component msg) {
        if (l.tag().equals("rich-text")) {
            String j = json(msg);
            if (j != null) attr(l, "json", j);
        } else {
            attr(l, "text", msg.getString());
        }
    }

    private void message(UiElement e, Component msg) {
        if (msg == null) return;
        List<UiElement> targets = new ArrayList<>(e.queryAll("[vanilla-message]"));
        if (e.attr("vanilla-message") != null) targets.add(e);
        for (UiElement l : targets) setMessage(l, msg);
    }

    private void applyWidget(UiElement e, AbstractWidget w, boolean inWorld) {
        if (followsElement(e)) placeWidget(e, w);
        else rect(e, w.getX(), w.getY(), w.getWidth(), w.getHeight());
        visible(e, w.visible);
        attr(e, "enabled", w.active ? null : "false");
        attr(e, "tooltip", tooltipText(w));
        attr(e, "vanilla-focused", w.isFocused() ? "true" : null);        // Tab 으로 원래 화면이 준 포커스: 바닐라는 강조 모양으로 그린다(isHoveredOrFocused)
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
            attr(e, "vanilla-editing", Boolean.TRUE.equals(get(field(AbstractSliderButton.class, "canChangeValue"), w)) ? "true" : null);   // Enter 로 값 바꾸기 중
            for (UiElement h : e.queryAll("[vanilla-handle]")) {
                style(h, "position", "absolute");
                style(h, "left", (int) (v * (w.getWidth() - 8)) + "px");
                style(h, "top", "0px");
                style(h, "width", "8px");
                style(h, "height", w.getHeight() + "px");
            }
        }
        if (w instanceof AbstractScrollArea area) applyScrollArea(e, area, inWorld);
        applyFields(e, w);
    }

    /**
     * {@code vanilla-place="element"}: 요소가 위젯 자리를 따르지 않고, 반대로 위젯을 문서가 배치한 요소 자리로 옮긴다. 누르기·툴팁·활성 상태는
     * 그대로 바닐라 위젯이 맡으므로 자유 배치(사이드 메뉴의 타일 격자 등)에서도 동작은 원래 화면에 맡긴다. 슬라이더·목록 같은 안쪽 기하가 있는 위젯은
     * 요소 크기를 그대로 받는다(줄·손잡이 자리는 위젯이 정한다). 이동 애니메이션({@code translate})은 반영하지 않는다(배치된 자리 기준).
     */
    static boolean followsElement(UiElement e) {
        return "element".equalsIgnoreCase(String.valueOf(e.attr("vanilla-place")).trim());
    }

    /** 위젯을 요소의 배치 사각형으로 옮긴다. 요소가 아직 배치되지 않았거나 숨었으면(크기 0) 그대로 둔다(그때는 눌림도 요소 크기 검사로 막힌다). */
    private static void placeWidget(UiElement e, AbstractWidget w) {
        int ew = e.width(), eh = e.height();
        if (ew <= 0 || eh <= 0) return;
        if (w.getX() != e.x() || w.getY() != e.y() || w.getWidth() != ew || w.getHeight() != eh) w.setRectangle(ew, eh, e.x(), e.y());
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

    /** {@code vanilla-paint-layer="below"} 부분: 문서보다 먼저(배경 다음에) 그린다. */
    void paintBelow(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        for (Paint p : paints) if (p.below()) paintPart(g, p.spec(), mouseX, mouseY, delta);
    }

    private void paintPart(GuiGraphicsExtractor g, String spec, int mouseX, int mouseY, float delta) {
        try {
            if (spec.equals("chat") && shadow.original instanceof net.minecraft.client.gui.screens.ChatScreen chat) {
                paintChat(g, chat, mouseX, mouseY);
                return;
            }
            int dot = spec.lastIndexOf('.');
            Object owner = dot < 0 ? shadow.original : path(shadow.original, spec.substring(0, dot), true);
            String name = dot < 0 ? spec : spec.substring(dot + 1);
            if (owner == null) return;
            for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                if (!PAINT_METHODS.getOrDefault(c.getName(), java.util.Set.of()).contains(name) && !containerBackground(c, name)) continue;   // 표에 있는 그리기 메서드만(screen-replace-plan 7-2)
                for (Method m : c.getDeclaredMethods()) {
                    Class<?>[] ps = m.getParameterTypes();
                    if (!m.getName().equals(name) || ps.length == 0 || ps[0] != GuiGraphicsExtractor.class) continue;
                    Object[] args = new Object[ps.length];
                    args[0] = g;
                    int ints = 0;
                    for (int i = 1; i < ps.length; i++) {
                        if (ps[i] == int.class) args[i] = ints++ == 0 ? mouseX : ints == 2 ? mouseY : 0;
                        else if (ps[i] == float.class) args[i] = delta;
                        else if (ps[i] == boolean.class) args[i] = false;
                        else args[i] = null;
                    }
                    m.setAccessible(true);
                    m.invoke(owner, args);
                    return;
                }
            }
            if (!failed) {
                failed = true;
                org.slf4j.LoggerFactory.getLogger("better_uiux").warn("[better-uiux] vanilla-paint '{}' is not an allowed paint method on {}; ignored", spec, shadow.screenId);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!failed) {
                failed = true;
                org.slf4j.LoggerFactory.getLogger("better_uiux").warn("[better-uiux] vanilla-paint '{}' failed on {}", spec, shadow.screenId, e);
            }
        }
    }

    /** 바닐라 채팅 화면과 같이: 입력 줄 바탕, 채팅 기록(포커스된 모양, 기록 위 클릭할 수 있는 글자 표시). */
    private static void paintChat(GuiGraphicsExtractor g, net.minecraft.client.gui.screens.ChatScreen chat, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        g.fill(2, chat.height - 14, chat.width - 2, chat.height - 2, mc.options.getBackgroundColor(Integer.MIN_VALUE));
        Object mode = get(field(net.minecraft.client.gui.screens.ChatScreen.class, "displayMode"), chat);
        mc.gui.hud.getChat().extractRenderState(g, mc.font, mc.gui.hud.getGuiTicks(), mouseX, mouseY,
                mode instanceof net.minecraft.client.gui.components.ChatComponent.DisplayMode d ? d : net.minecraft.client.gui.components.ChatComponent.DisplayMode.FOREGROUND,
                mc.hasShiftDown());
    }

    /**
     * 원래 채팅 화면이 키를 받은 뒤: Enter 로 보내 닫기로 했는데({@code exitReason = DONE}) 대체 화면이 아직 열려 있으면 닫는다.
     * NeoForge 는 {@code ChatScreen.keyPressed} 에 "지금 화면이 나일 때만 닫는다" 패치가 있어, 지금 화면이 대체 화면이면 원래 채팅 화면이 닫지 못한다
     * (깨끗한 인스턴스 확인 2026-11-28: 보낸 뒤에도 채팅이 열려 있음). Fabric 은 바닐라가 이미 닫았으므로 아무것도 하지 않는다.
     */
    public static void closeIfChatSubmitted(net.minecraft.client.gui.screens.Screen host, net.minecraft.client.gui.screens.Screen original) {
        if (!(original instanceof net.minecraft.client.gui.screens.ChatScreen chat)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != host) return;
        if (get(field(net.minecraft.client.gui.screens.ChatScreen.class, "exitReason"), chat) instanceof Enum<?> r && r.name().equals("DONE")) mc.gui.setScreen(null);
    }

    /** 대체한 채팅 화면이 열려 있는가(채팅 기록이 "채팅 중" 모양이 되게: ChatComponent.isChatFocused 훅). */
    public static boolean replacedChatOpen() {
        return Minecraft.getInstance().gui.screen() instanceof UiHostScreen h && h.shadow() != null
                && h.shadow().original instanceof net.minecraft.client.gui.screens.ChatScreen;
    }

    /** 스크립트용 값({@code uiux:screen.vanillaValue}): 글자, 숫자, 참/거짓, 열거형 이름, 아이템 id, 목록(두 단계까지). 그 밖은 null. */
    public static Object plain(Object v, int depth) {
        if (v == null || v instanceof String || v instanceof Boolean) return v;
        if (v instanceof Number n) return n instanceof Integer || n instanceof Long || n instanceof Short || n instanceof Byte ? (Object) n.longValue() : (Object) n.doubleValue();
        if (v instanceof Component c) return c.getString();
        if (v instanceof Enum<?> en) return en.name();
        if (v instanceof net.minecraft.resources.Identifier id) return id.toString();
        if (v instanceof net.minecraft.world.item.ItemStack st) return st.isEmpty() ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        if (depth < 2 && (v instanceof java.util.Collection<?> || v instanceof Map<?, ?>)) {
            List<Object> out = new ArrayList<>();
            for (Object it : v instanceof Map<?, ?> m ? m.values() : (java.util.Collection<?>) v) out.add(plain(it, depth + 1));
            return out;
        }
        return null;
    }

    /** {@code vanilla-render} 요소와 위쪽 {@code vanilla-paint} 부분을 그린다(문서를 그린 뒤). */
    void paint(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        for (Object o : above) {
            if (o instanceof Paint p) {
                paintPart(g, p.spec(), mouseX, mouseY, delta);
                continue;
            }
            Bound b = (Bound) o;
            if (b.target() instanceof AbstractWidget w) {
                if (w.visible) w.extractRenderState(g, mouseX, mouseY, delta);
            } else if (owners.get(b.target()) instanceof AbstractSelectionList<?> list) {
                paintEntry(g, list, b.target(), mouseX, mouseY, delta);          // 줄을 바닐라가 그린다(목록 사각형으로 잘라)
            }
        }
    }

    private static void paintEntry(GuiGraphicsExtractor g, AbstractSelectionList<?> list, Object entry, int mouseX, int mouseY, float delta) {
        Method m = null;
        for (Class<?> c = entry.getClass(); c != null && m == null; c = c.getSuperclass()) {
            for (Method x : c.getDeclaredMethods()) {
                if (x.getName().equals("extractContent") && x.getParameterCount() == 5) {
                    m = x;
                    break;
                }
            }
        }
        if (m == null) return;
        try {
            m.setAccessible(true);
            boolean hovered = list.isMouseOver(mouseX, mouseY) && ((GuiEventListener) entry).isMouseOver(mouseX, mouseY);
            g.enableScissor(list.getX(), list.getY(), list.getRight(), list.getBottom());
            try {
                m.invoke(entry, g, mouseX, mouseY, hovered, delta);
            } finally {
                g.disableScissor();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // 그리지 못한 줄은 비워 둔다
        }
    }

    /** 이 위젯이 묶여 있는가(외래 위젯 목록·{@code <mod-widgets>} 에서 뺀다). 목록 안의 위젯은 그 목록이 묶여 있으면 묶인 것으로 본다. */
    public boolean isBound(AbstractWidget w) {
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
        // 다른 곳을 누르면 입력 칸의 포커스를 푼다. 누른 칸이 없어도 원래 화면이 스스로 포커스를 준 칸(크기 바꾸기·돌아오기로 새로 만든 칸)도 푼다:
        // 전에는 그 칸이 포커스를 가진 채 남아 문서 칸을 누른 뒤에도 키를 받았다. setCanLoseFocus(false) 인 칸(모루, 채팅)은 바닐라처럼 그대로다
        EditBox self = focused == null ? textTarget() : null;
        AbstractWidget current = focused != null ? focused : self == null ? null : route(self);
        if (current != null && current != hit) {
            current.setFocused(false);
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

    /**
     * 키·글자를 받을 연결 입력 칸(screen-replace-plan 4.2). 누른 칸({@link #focused} 의 끝)이 아니면 원래 화면이 스스로 포커스를 준 묶인 칸
     * (모루처럼 init 에서 {@code setInitialFocus}, 크기를 바꾼 뒤 새로 만든 칸)이다. 포커스가 있고 아직 원래 화면에 있는 칸만 돌려준다. 없으면 null.
     */
    EditBox textTarget() {
        // 누른 칸이 낡았으면(다음 apply 전에 원래 화면이 위젯을 다시 만들었다) 원래 화면의 포커스로 넘어간다
        if (focused != null && leaf(focused) instanceof EditBox b && live(b)) return b;
        return leaf(shadow.original) instanceof EditBox b && isBound(b) && live(b) ? b : null;
    }

    /** 포커스가 있고 아직 원래 화면에 있는 칸인가. */
    private boolean live(EditBox b) { return b.isFocused() && widgets(shadow.original).contains(b); }

    /** 키·글자를 보낼 위젯: 누른 칸이 그 입력 칸을 가진 목록이면 목록(바닐라처럼 목록이 나눠 준다), 아니면 입력 칸. */
    private AbstractWidget inputTarget() {
        EditBox box = textTarget();
        if (box == null) return null;
        return focused != null && leaf(focused) == box ? focused : box;
    }

    /** 이 키를 묶인 위젯(또는 키를 기다리는 원래 화면)이 받는가. Esc 는 입력 칸이 아니라 화면이 받는다. */
    boolean wantsKey(KeyEvent e) {
        return capturing() || (!e.isEscape() && textTarget() != null);
    }

    boolean keyPressed(KeyEvent e) {
        if (capturing()) return shadow.original.keyPressed(e);
        AbstractWidget w = inputTarget();
        return w != null && w.keyPressed(e);
    }

    /**
     * 연결 입력 칸이 글자를 받는 중인가({@code EditBox.canConsumeInput}: 보이고 포커스가 있고 고칠 수 있음). 그러면 그 칸이 쓰지 않은 키
     * (글자 키는 {@code charTyped} 로 오므로 {@code keyPressed} 가 false)도 화면의 단축키(E 닫기, Q 버리기, 숫자 키)로 보내지 않는다. 바닐라의 {@code AnvilScreen} 과 같다.
     */
    boolean consumesInput() {
        EditBox box = textTarget();
        return box != null && box.canConsumeInput();
    }

    /**
     * 연결 입력 칸이 글자를 받는 중이면 SDL 글 입력을 그 칸에 준다(screen-replace-plan 4.3 (b)). 호스트가 문서 칸이 글 입력을 끈 뒤(Esc, 문서 안의 다른 곳 클릭,
     * 슬롯·연결 위젯 클릭으로 풀린 포커스)에 부른다. 문서는 호스트를 owner 로 글 입력을 끄므로, 그대로 두면 포커스를 가진 칸(모루처럼
     * {@code setCanLoseFocus(false)}, 원래 화면이 스스로 포커스를 준 칸)이 키는 받는데 글자는 오지 않는다.
     */
    void syncTextInput() {
        EditBox box = textTarget();
        if (box != null && box.canConsumeInput()) Minecraft.getInstance().onTextInputFocusChange(box, true);
    }

    /** 키 설정 화면은 키를 뗄 때도 처리한다(NeoForge 의 조합키). */
    boolean keyReleased(KeyEvent e) {
        return shadow.original instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen && shadow.original.keyReleased(e);
    }

    boolean charTyped(CharacterEvent e) {
        AbstractWidget w = inputTarget();
        return w != null && w.charTyped(e);
    }

    /** IME 조합 중인 글자: 글자를 받는 연결 입력 칸(목록이면 목록이 나눠 준다)에 보낸다. 칸이 조합창을 스스로 그린다(screen-replace-plan 4.4). */
    boolean preeditUpdated(PreeditEvent e) {
        AbstractWidget w = inputTarget();
        return w != null && w.preeditUpdated(e);
    }

    boolean hasFocus() { return focused != null; }
}
