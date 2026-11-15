package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * 대체 화면의 요소를 원래(그림자) 화면의 바닐라 위젯에 묶는다: {@code <stack vanilla="menu.options">}.
 * 묶인 요소는 그 위젯의 자리(위치·크기), 보임, 활성 상태, 툴팁을 그대로 따르고, 안의 {@code <label vanilla-message/>} 는 위젯 글자를 따른다.
 * 입력(누르기, 끌기, 글자)은 그 위젯이 바닐라 그대로 처리한다(요소와 위젯의 자리가 같다). 그래서 창 크기, GUI 배율, 데모 모드,
 * 다른 모드가 옮긴 버튼까지 바닐라와 똑같고, 팩은 모양만 정하면 된다.
 *
 * <p>고르기({@code vanilla} 값):
 * <ul>
 *   <li>{@code menu.options} 또는 {@code key:menu.options}: 글자의 번역 키. 같은 키가 여럿이면 {@code key:menu.options#2}(두 번째)</li>
 *   <li>{@code text:Copyright Mojang AB...}: 보이는 글자 그대로</li>
 *   <li>{@code index:3}: 화면의 위젯 순서(목록 안의 위젯 포함, 0부터)</li>
 *   <li>{@code type:EditBox}: 위젯 클래스 이름(간단한 이름, {@code #n} 가능)</li>
 *   <li>{@code a|b}: 앞에서부터 처음 찾은 것(싱글/멀티에서 키가 다른 버튼: {@code menu.returnToMenu|menu.disconnect})</li>
 * </ul>
 * 안의 {@code <image vanilla-icon/>} 는 아이콘 버튼의 스프라이트(활성/비활성에 맞춰)와 크기를 따른다.
 * {@code vanilla-render="true"} 면 요소를 그리지 않고 바닐라 위젯 자체를 그 자리에 그린다(입력 칸·목록처럼 따라 그리기 어려운 것).
 * 찾지 못하면 요소를 숨긴다. 렌더 스레드에서, 문서 잠금을 잡고 쓴다.
 */
public final class VanillaBinding {
    /** 묶인 요소 하나. */
    record Bound(UiElement element, AbstractWidget widget, boolean render) {}

    private final ShadowScreen shadow;
    private List<Bound> bound = List.of();
    private final Map<UiNode, int[]> applied = new IdentityHashMap<>();
    private AbstractWidget pressed, focused;
    private double lastX, lastY;

    VanillaBinding(ShadowScreen shadow) { this.shadow = shadow; }

    /** 원래 화면의 모든 위젯(목록·컨테이너 안까지, 화면 순서). */
    public static List<AbstractWidget> widgets(GuiEventListener root) {
        List<AbstractWidget> out = new ArrayList<>();
        collect(root, out, 0);
        return out;
    }

    private static void collect(GuiEventListener l, List<AbstractWidget> out, int depth) {
        if (depth > 12 || out.size() > 4096) return;
        if (l instanceof AbstractWidget w) out.add(w);
        if (l instanceof ContainerEventHandler c) {
            for (GuiEventListener child : c.children()) collect(child, out, depth + 1);
        }
    }

    static String keyOf(AbstractWidget w) {
        return w.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    /** 고르기 값으로 위젯을 찾는다(없으면 null). */
    public static AbstractWidget find(List<AbstractWidget> all, String selector) {
        if (selector == null || selector.isBlank()) return null;
        if (selector.indexOf('|') >= 0) {
            for (String alt : selector.split("\\|")) {
                AbstractWidget w = find(all, alt);
                if (w != null) return w;
            }
            return null;
        }
        String s = selector.trim();
        String kind = "key";
        int colon = s.indexOf(':');
        if (colon > 0 && s.substring(0, colon).matches("key|text|index|type")) {
            kind = s.substring(0, colon);
            s = s.substring(colon + 1);
        }
        if (kind.equals("index")) {
            try {
                int i = Integer.parseInt(s.trim());
                return i >= 0 && i < all.size() ? all.get(i) : null;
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

    private static String tooltipText(AbstractWidget w) {
        try {
            Field f = AbstractWidget.class.getDeclaredField("tooltip");
            f.setAccessible(true);
            Tooltip t = ((net.minecraft.client.gui.components.WidgetTooltipHolder) f.get(w)).get();
            if (t == null) return null;
            Field m = Tooltip.class.getDeclaredField("message");
            m.setAccessible(true);
            return ((Component) m.get(t)).getString();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** 아이콘 버튼의 {스프라이트 주소, 너비, 높이}(아이콘 버튼이 아니면 null). */
    private static Object[] iconOf(AbstractWidget w) {
        if (!(w instanceof net.minecraft.client.gui.components.SpriteIconButton)) return null;
        try {
            Class<?> c = net.minecraft.client.gui.components.SpriteIconButton.class;
            Field sf = c.getDeclaredField("sprite"), wf = c.getDeclaredField("spriteWidth"), hf = c.getDeclaredField("spriteHeight");
            sf.setAccessible(true);
            wf.setAccessible(true);
            hf.setAccessible(true);
            var sprites = (net.minecraft.client.gui.components.WidgetSprites) sf.get(w);
            var id = sprites.get(w.active, w.isHoveredOrFocused());
            return new Object[] {"sprite:" + id, wf.getInt(w), hf.getInt(w)};
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** 문서의 묶인 요소를 바닐라 위젯에 맞춘다(그리기 직전, 렌더 스레드에서). 바뀐 것만 고친다. */
    void apply(UiDocument doc) {
        var lock = doc.lock();
        lock.lock();
        try {
            List<UiElement> els = doc.queryAll("[vanilla]");
            if (els.isEmpty()) {
                bound = List.of();
                return;
            }
            List<AbstractWidget> all = widgets(shadow.original);
            List<Bound> out = new ArrayList<>();
            for (UiElement e : els) {
                AbstractWidget w = find(all, e.attr("vanilla"));
                boolean render = "true".equalsIgnoreCase(String.valueOf(e.attr("vanilla-render")).trim());
                int[] want = w == null ? new int[] {0, 0, 0, 0, 0, 0} : new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.visible ? 1 : 0, w.active ? 1 : 0};
                int[] had = applied.get(e.node());
                if (had == null || !java.util.Arrays.equals(had, want)) {
                    applied.put(e.node(), want);
                    if (w == null) {
                        e.setVisible(false);
                    } else {
                        e.setStyle("position", "fixed");
                        e.setStyle("left", want[0] + "px");
                        e.setStyle("top", want[1] + "px");
                        e.setStyle("width", want[2] + "px");
                        e.setStyle("height", want[3] + "px");
                        e.setVisible(w.visible);
                        e.setEnabled(w.active);
                    }
                }
                if (w == null) continue;
                String tip = tooltipText(w);
                if (!Objects.equals(tip, e.attr("tooltip"))) e.setAttr("tooltip", tip);
                String msg = w.getMessage().getString();
                for (UiElement l : e.queryAll("[vanilla-message]")) {
                    if (!msg.equals(l.attr("text"))) l.setAttr("text", msg);
                }
                if (e.attr("vanilla-message") != null && !msg.equals(e.attr("text"))) e.setAttr("text", msg);
                Object[] icon = iconOf(w);
                for (UiElement ic : e.queryAll("[vanilla-icon]")) {
                    if (icon == null) {
                        ic.setVisible(false);
                        continue;
                    }
                    if (!icon[0].equals(ic.attr("src"))) ic.setAttr("src", (String) icon[0]);
                    String iw = icon[1] + "px", ih = icon[2] + "px";
                    if (!iw.equals(ic.attr("data-vw")) || !ih.equals(ic.attr("data-vh"))) {
                        ic.setAttr("data-vw", iw);
                        ic.setAttr("data-vh", ih);
                        ic.setStyle("width", iw);
                        ic.setStyle("height", ih);
                    }
                }
                out.add(new Bound(e, w, render));
            }
            bound = out;
        } finally {
            lock.unlock();
        }
    }

    /** {@code vanilla-render} 요소: 바닐라 위젯 자체를 그린다(문서를 그린 뒤). */
    void paint(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        for (Bound b : bound) {
            if (b.render() && b.widget().visible) b.widget().extractRenderState(g, mouseX, mouseY, delta);
        }
    }

    /** 이 위젯이 묶여 있는가(외래 위젯 목록에서 뺀다). */
    boolean isBound(AbstractWidget w) {
        for (Bound b : bound) if (b.widget() == w) return true;
        return false;
    }

    // ---- 입력: 묶인 위젯이 바닐라 그대로 처리한다 ----

    boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        AbstractWidget hit = null;
        for (Bound b : bound) {
            AbstractWidget w = b.widget();
            if (w.visible && b.element().width() > 0 && w.isMouseOver(e.x(), e.y())) hit = w;
        }
        if (focused != null && focused != hit) {
            focused.setFocused(false);
            focused = null;
        }
        if (hit == null || !hit.mouseClicked(e, doubleClick)) return false;
        pressed = hit;
        lastX = e.x();
        lastY = e.y();
        if (hit instanceof net.minecraft.client.gui.components.EditBox) {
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
            if (b.widget().visible && b.widget().isMouseOver(x, y) && b.widget().mouseScrolled(x, y, sx, sy)) return true;
        }
        return false;
    }

    boolean keyPressed(KeyEvent e) { return focused != null && focused.keyPressed(e); }

    boolean charTyped(CharacterEvent e) { return focused != null && focused.charTyped(e); }

    boolean hasFocus() { return focused != null; }
}
