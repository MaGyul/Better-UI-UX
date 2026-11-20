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

    /** 이 위젯들의 팩토리. UiApi.init 이 다른 백엔드 태그와 함께 {@code UiWidgets.registerBuiltins} 로 한 번에 붙인다. */
    public static void addTo(java.util.Map<String, java.util.function.Function<UiElement, UiWidget>> factories) {
        factories.put("item-slot", SlotWidget::new);
        factories.put("item-grid", GridWidget::new);
        factories.put("player-model", PlayerModelWidget::new);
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

    /**
     * {@code <item-grid>} 의 칸: {@code from}·{@code count}·{@code columns} 를 읽고 자른다. 위젯(틀)과 컨테이너 화면(슬롯 자리)이 같은 규칙을 써야
     * 틀과 놓인 슬롯이 어긋나지 않는다(screen-replace-plan 5.0·5.7). 서버 UI 와 스크립트도 이 태그를 쓰므로 큰 값으로 그리기·배치를 멈추게 하지 못하게
     * {@code count} 는 [0, {@value #MAX_COUNT}], {@code columns} 는 [1, {@value #MAX_COLUMNS}] 로 자른다. {@code from} 은 자르지 않는다
     * (음수 {@code from} 을 자르면 칸 위치가 모두 밀린다): 메뉴 밖을 가리키는 칸은 건너뛰고 자리는 그대로다.
     */
    public record GridCells(int from, int count, int columns) {
        public static final int MAX_COUNT = 256, MAX_COLUMNS = 64;
        private static final java.util.Set<UiElement> WARNED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

        public static GridCells of(UiElement el) {
            int from = attrInt(el, "from", 0), rawCount = attrInt(el, "count", 0), rawCols = attrInt(el, "columns", 9);
            int count = Math.clamp(rawCount, 0, MAX_COUNT), cols = Math.clamp(rawCols, 1, MAX_COLUMNS);
            if ((count != Math.max(0, rawCount) || cols != Math.max(1, rawCols)) && el.document() != null) {
                boolean first;
                synchronized (WARNED) { first = WARNED.add(el); }
                if (first) el.document().warn(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.widget.grid_clamped", rawCount, rawCols, MAX_COUNT, MAX_COLUMNS));
            }
            return new GridCells(from, count, cols);
        }

        public int width() { return Math.min(columns, Math.max(1, count)) * 18; }

        public int height() { return ((count + columns - 1) / columns) * 18; }

        /** 메뉴 크기가 {@code size} 일 때 쓸 칸 번호 [first, end). 메뉴 번호는 {@code from + k}. */
        public int first() { return (int) Math.min(count, Math.max(0L, -(long) from)); }

        public int end(int size) { return (int) Math.max(0L, Math.min(count, (long) size - from)); }

        public int cellX(int k) { return (k % columns) * 18; }

        public int cellY(int k) { return (k / columns) * 18; }
    }

    static final class GridWidget implements UiWidget {
        private final UiElement el;

        GridWidget(UiElement el) { this.el = el; }

        @Override public int intrinsicWidth() { return GridCells.of(el).width(); }

        @Override public int intrinsicHeight() { return GridCells.of(el).height(); }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            if (!framed(el)) return;
            GridCells c = GridCells.of(el);
            for (int k = 0; k < c.count(); k++) frame(gfx, x + c.cellX(k), y + c.cellY(k));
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
