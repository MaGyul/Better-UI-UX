package dev.magyul.betteruiux.mc26.widget;


import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.screen.ShadowScreen;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/**
 * {@code <mod-widgets>}: 대체한 화면에 다른 모드가 붙인 위젯(버튼 등)을 놓을 자리. 위젯은 원래 모양 그대로 그려지고 입력도 원래 위젯이 받는다.
 * <pre>{@code
 * <mod-widgets direction="column" gap="4" fill="true" mod="modmenu" exclude="somemod"/>
 * }</pre>
 * <ul>
 *   <li>{@code direction}: {@code column}(기본, 위에서 아래로) | {@code row}(왼쪽에서 오른쪽으로, 넘치면 다음 줄)</li>
 *   <li>{@code gap}: 위젯 사이 간격(px, 기본 4)</li>
 *   <li>{@code fill}: true 면 column 에서 위젯 너비를 자리 너비에 맞춘다</li>
 *   <li>{@code mod} / {@code exclude}: 모드 id 또는 번역 키(쉼표로 구분)로 고르거나 뺀다</li>
 * </ul>
 * 대체 화면이 아닐 때(에디터 미리 보기 등)는 자리 표시만 한다.
 */
public final class ModWidgetsWidget implements UiWidget {
    private final UiElement el;
    private final List<int[]> placed = new ArrayList<>();          // 이번 프레임에 놓은 위젯의 [x, y, w, h]
    private final List<AbstractWidget> placedWidgets = new ArrayList<>();
    private AbstractWidget pressed;
    private int lastX, lastY;

    public ModWidgetsWidget(UiElement el) { this.el = el; }

    private static Set<String> set(String v) {
        if (v == null || v.isBlank()) return Set.of();
        Set<String> out = new java.util.HashSet<>();
        for (String s : v.split(",")) if (!s.isBlank()) out.add(s.trim().toLowerCase(Locale.ROOT));
        return out;
    }

    private int intAttr(String name, int def) {
        try {
            String v = el.attr(name);
            return v == null ? def : Math.max(0, Integer.parseInt(v.trim()));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 이 자리에 놓을 외래 위젯(속성으로 고른 것). 대체 화면에도 붙은 것은 그 호스트 쌍둥이다({@link ShadowScreen.Foreign#onHost}). */
    private List<ShadowScreen.Foreign> widgets() {
        ShadowScreen sh = ShadowScreen.of(el.document());
        if (sh == null) return List.of();
        Set<String> only = set(el.attr("mod")), exclude = set(el.attr("exclude"));
        List<ShadowScreen.Foreign> out = new ArrayList<>();
        for (ShadowScreen.Foreign f : sh.foreign()) {
            String mod = f.mod().toLowerCase(Locale.ROOT), key = f.key().toLowerCase(Locale.ROOT);
            if (!only.isEmpty() && !only.contains(mod) && !only.contains(key)) continue;
            if (exclude.contains(mod) || (!key.isEmpty() && exclude.contains(key))) continue;
            // vanilla="..." 로 묶인 외래 위젯(타일에 묶은 Mod Menu 단추 등)은 그 요소가 맡는다. 여기서도 놓으면 위젯을 이 자리로 다시 옮겨
            // 묶인 요소를 눌러도 반응하지 않았다(overlay 그리기는 이미 묶인 것을 뺀다)
            if (f.widget().visible && !sh.binding.isBound(f.widget())) out.add(f);
        }
        return out;
    }

    /** 이 자리가 보이면 맡는 위젯(그리기 전에 {@link ShadowScreen} 이 배치로 고른다, code-issues 8.14-10). */
    public List<AbstractWidget> claims() {
        List<AbstractWidget> out = new ArrayList<>();
        for (ShadowScreen.Foreign f : widgets()) out.add(f.widget());
        return out;
    }

    private boolean row() { return "row".equalsIgnoreCase(String.valueOf(el.attr("direction")).trim()); }

    @Override
    public int intrinsicWidth() {
        List<ShadowScreen.Foreign> ws = widgets();
        if (ws.isEmpty()) return ShadowScreen.of(el.document()) == null ? 120 : 0;
        int gap = intAttr("gap", 4), w = 0;
        for (ShadowScreen.Foreign f : ws) w = row() ? w + f.widget().getWidth() + gap : Math.max(w, f.widget().getWidth());
        return row() ? Math.max(0, w - gap) : w;
    }

    @Override
    public int intrinsicHeight() {
        List<ShadowScreen.Foreign> ws = widgets();
        if (ws.isEmpty()) return ShadowScreen.of(el.document()) == null ? 20 : 0;
        int gap = intAttr("gap", 4), h = 0;
        for (ShadowScreen.Foreign f : ws) h = row() ? Math.max(h, f.widget().getHeight()) : h + f.widget().getHeight() + gap;
        return row() ? h : Math.max(0, h - gap);
    }

    @Override
    public int paintOutset() { return -1; }

    @Override
    public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
        placed.clear();
        placedWidgets.clear();
        ShadowScreen sh = ShadowScreen.of(el.document());
        if (sh == null) {                                                  // 대체 화면이 아니다: 자리만 보여 준다
            gfx.fillRect(x, y, w, h, 0x22FFFFFF);
            gfx.drawText("<mod-widgets>", x + 3, y + Math.max(0, (h - 8) / 2), 0x88FFFFFF, false);
            return;
        }
        if (!(gfx.unwrapped() instanceof McGfx mc)) return;
        int gap = intAttr("gap", 4);
        boolean row = row(), fill = dev.magyul.betteruiux.core.xml.UiNode.boolAttr(el.attr("fill"), "fill", false);
        int cx = x, cy = y, lineH = 0;
        for (ShadowScreen.Foreign f : widgets()) {
            AbstractWidget wd = f.widget();
            sh.claim(wd);                                                  // 옮기기 전에: 호스트 쌍둥이면 원래 자리를 적어 둔다
            if (row) {
                if (cx > x && cx + wd.getWidth() > x + w) {                // 다음 줄로
                    cx = x;
                    cy += lineH + gap;
                    lineH = 0;
                }
                wd.setX(cx);
                wd.setY(cy);
                cx += wd.getWidth() + gap;
                lineH = Math.max(lineH, wd.getHeight());
            } else {
                if (fill) wd.setWidth(w);
                wd.setX(cx);
                wd.setY(cy);
                cy += wd.getHeight() + gap;
            }
            // 호스트 쌍둥이(모든 컨테이너 화면을 꾸미는 모드가 대체 화면에도 붙인 것)도 여기서 그리고 받는다: 호스트는 놓인 쌍둥이를 그리지도 누름을 주지도 않는다
            // (ShadowScreen.hostTwinPlaced, screen-replace-plan 5.11). 전에는 호스트가 문서 뒤에 그려 조상의 잘라내기·변환·불투명도가 빠졌고,
            // 모달·popover 안이면 덮개 아래에 깔리고 눌리지 않았다
            wd.extractRenderState(mc.graphics(), frame.mouseX(), frame.mouseY(), 0f);
            placed.add(new int[] {wd.getX(), wd.getY(), wd.getWidth(), wd.getHeight()});
            placedWidgets.add(wd);
        }
    }

    private static MouseButtonEvent event(int x, int y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button + com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    /** 놓인 모드 위젯 위의 누름만 받는다(그 위젯이 정말 받는지는 누를 때 안다). 빈 자리는 바닐라의 것이다. */
    @Override
    public boolean takesPress(UiElement element, int x, int y, int button) {
        for (int[] r : placed) if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) return true;
        return false;
    }

    @Override
    public boolean mousePressed(UiElement element, int x, int y, int button) {
        for (int i = 0; i < placed.size(); i++) {
            int[] r = placed.get(i);
            if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) {
                AbstractWidget wd = placedWidgets.get(i);
                if (wd.mouseClicked(event(x, y, button), false)) {
                    ShadowScreen sh = ShadowScreen.of(el.document());
                    if (sh != null) sh.focusTwin(wd);                       // 호스트 쌍둥이: 바닐라처럼 호스트 포커스(검색 칸에 키가 간다)
                    pressed = wd;
                    lastX = x;
                    lastY = y;
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void mouseDragged(UiElement element, int x, int y) {
        if (pressed == null) return;
        pressed.mouseDragged(event(x, y, 0), x - lastX, y - lastY);
        lastX = x;
        lastY = y;
    }

    @Override
    public void mouseReleased(UiElement element, int x, int y, int button) {
        AbstractWidget wd = pressed;
        pressed = null;
        if (wd != null) wd.mouseReleased(event(x, y, button));
    }
}
