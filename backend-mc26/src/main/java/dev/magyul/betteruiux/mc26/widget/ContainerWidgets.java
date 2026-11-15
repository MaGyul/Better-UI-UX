package dev.magyul.betteruiux.mc26.widget;


import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import net.minecraft.client.Minecraft;

/**
 * 컨테이너 화면용 위젯. 아이템 자체는 바닐라 컨테이너 화면이 슬롯 좌표에 그리므로({@link UiContainerScreen}), 이 위젯들은 자리와 슬롯 틀만 그린다.
 * <ul>
 *   <li>{@code <item-slot slot="12"/>}: 메뉴의 슬롯 하나(18x18).</li>
 *   <li>{@code <item-grid from="9" count="27" columns="9"/>}: 연속한 슬롯들을 격자로(칸 18x18).</li>
 *   <li>{@code <player-model scale="30"/>}: 마우스를 따라 보는 플레이어 모델(인벤토리 화면).</li>
 * </ul>
 * {@code frame="false"} 면 슬롯 틀을 그리지 않는다(배경 이미지에 틀이 있을 때).
 */
public final class ContainerWidgets {
    private ContainerWidgets() {}

    public static void register() {
        dev.magyul.betteruiux.core.doc.UiWidgets.register("item-slot", SlotWidget::new);
        dev.magyul.betteruiux.core.doc.UiWidgets.register("item-grid", GridWidget::new);
        dev.magyul.betteruiux.core.doc.UiWidgets.register("player-model", PlayerModelWidget::new);
    }

    /** 바닐라 슬롯 모양의 틀(18x18): 회색 바탕, 왼쪽 위는 어둡게, 오른쪽 아래는 밝게. */
    static void frame(UiGfx g, int x, int y) {
        g.fillRect(x, y, 18, 18, 0xFF8B8B8B);
        g.fillRect(x, y, 17, 1, 0xFF373737);
        g.fillRect(x, y, 1, 17, 0xFF373737);
        g.fillRect(x + 1, y + 17, 17, 1, 0xFFFFFFFF);
        g.fillRect(x + 17, y + 1, 1, 17, 0xFFFFFFFF);
    }

    private static boolean framed(UiElement el) { return !"false".equalsIgnoreCase(String.valueOf(el.attr("frame")).trim()); }

    private static int attrInt(UiElement el, String name, int def) {
        try {
            String v = el.attr(name);
            return v == null ? def : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static final class SlotWidget implements UiWidget {
        private final UiElement el;

        SlotWidget(UiElement el) { this.el = el; }

        @Override public int intrinsicWidth() { return 18; }

        @Override public int intrinsicHeight() { return 18; }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            if (framed(el)) frame(gfx, x + (w - 18) / 2, y + (h - 18) / 2);
        }
    }

    static final class GridWidget implements UiWidget {
        private final UiElement el;

        GridWidget(UiElement el) { this.el = el; }

        private int cols() { return Math.max(1, attrInt(el, "columns", 9)); }

        private int count() { return Math.max(0, attrInt(el, "count", 0)); }

        @Override public int intrinsicWidth() { return Math.min(cols(), Math.max(1, count())) * 18; }

        @Override public int intrinsicHeight() { return ((count() + cols() - 1) / cols()) * 18; }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            if (!framed(el)) return;
            int cols = cols(), n = count();
            for (int k = 0; k < n; k++) frame(gfx, x + (k % cols) * 18, y + (k / cols) * 18);
        }
    }

    static final class PlayerModelWidget implements UiWidget {
        private final UiElement el;

        PlayerModelWidget(UiElement el) { this.el = el; }

        @Override public int intrinsicWidth() { return 50; }

        @Override public int intrinsicHeight() { return 70; }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            var player = Minecraft.getInstance().player;
            if (player == null || !(gfx.unwrapped() instanceof McGfx mc)) return;
            int scale = Math.max(1, attrInt(el, "scale", 30));
            net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(
                    mc.graphics(), x, y, x + w, y + h, scale, 0.0625f, frame.mouseX(), frame.mouseY(), player);
        }
    }
}
