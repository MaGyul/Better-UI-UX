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

    /**
     * 정수 속성. 값에 {@code {바인딩}}·식·{@code <for>} 별칭이 있으면 문서의 지금 값으로 푼다(screen-replace-plan 5.8, code-issues 8.3-13):
     * 전에는 원문을 그대로 읽어 {@code count="{n}"} 이 0, {@code slot="{i}"} 가 놓이지 않음이 됐다. 정수인 실수({@code 3.0}, 스크립트 숫자)도 받는다.
     * 없거나 숫자가 아니면 {@code def}. 문서 잠금은 재진입이라 레이아웃·그리기·슬롯 배치 안에서 불러도 된다.
     */
    public static int intAttr(UiElement el, String name, int def) {
        String v = el.attr(name);
        if (v == null) return def;
        if (v.indexOf('{') >= 0 && el.document() != null) v = el.document().resolveText(v);
        String t = v.trim();
        try {
            return Integer.parseInt(t);
        } catch (NumberFormatException e) {
            try {
                double d = Double.parseDouble(t);
                return d == Math.rint(d) ? (int) d : def;                  // (int) 는 int 범위로 포화한다. NaN 은 def
            } catch (NumberFormatException e2) {
                return def;
            }
        }
    }

    /**
     * 칸 해석기(screen-replace-plan 5.0 "칸 해석기 하나"·8.3): 슬롯 요소 {@code el} 의 칸 {@code k} 가 가리키는 메뉴 번호. 칸이 없거나
     * 메뉴(크기 {@code size}) 밖이면 -1. {@code <item-slot>} 은 칸 0 하나({@code slot}), {@code <item-grid>} 는 {@code from + k}({@code k < count}).
     * 위젯과 컨테이너 화면이 같은 규칙(자르기 5.7, 바인딩 5.8)을 써서 틀과 놓인 슬롯이 다른 칸을 가리키지 않게 한다.
     * 여러 칸을 볼 때는 {@link GridCells#of} 를 한 번 부르고 {@link GridCells#target} 을 쓴다(값을 칸마다 다시 풀지 않게).
     */
    public static int target(UiElement el, int k, int size) { return GridCells.of(el).target(k, size); }

    /**
     * {@code <item-slot>} 상자({@code start} 에서 길이 {@code size}) 가운데에 놓는 칸 틀(18)의 시작. 아이템(16)은 늘 이것 + 1 이다.
     * 틀(위젯)과 놓인 슬롯(컨테이너 화면)이 함께 쓴다. 셈은 코어의 {@link dev.magyul.betteruiux.core.layout.SlotBox}(JUnit 으로 확인한다):
     * 바닥 나눗셈이라 상자가 18 보다 작아도 둘이 어긋나지 않는다(screen-replace-plan 5.15, code-issues 8.5-43).
     */
    public static int slotFrameStart(int start, int size) { return dev.magyul.betteruiux.core.layout.SlotBox.frameStart(start, size); }

    static final class SlotWidget implements UiWidget {
        private final UiElement el;

        SlotWidget(UiElement el) { this.el = el; }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return false; }   // 틀만 그린다(누름은 놓인 슬롯·바닐라의 것)

        @Override public int intrinsicWidth() { return 18; }

        @Override public int intrinsicHeight() { return 18; }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            if (framed(el)) frame(gfx, slotFrameStart(x, w), slotFrameStart(y, h));
        }
    }

    /**
     * {@code <item-grid>} 의 칸: {@code from}·{@code count}·{@code columns} 를 읽고 자른다. 위젯(틀)과 컨테이너 화면(슬롯 자리)이 같은 규칙을 써야
     * 틀과 놓인 슬롯이 어긋나지 않는다(screen-replace-plan 5.0·5.7). 서버 UI 와 스크립트도 이 태그를 쓰므로 큰 값으로 그리기·배치를 멈추게 하지 못하게
     * {@code count} 는 [0, {@value #MAX_COUNT}], {@code columns} 는 [1, {@value #MAX_COLUMNS}] 로 자른다. {@code from} 은 자르지 않는다
     * (음수 {@code from} 을 자르면 칸 위치가 모두 밀린다): 메뉴 밖을 가리키는 칸은 건너뛰고 자리는 그대로다.
     * 값의 {@code {바인딩}} 은 부를 때마다 지금 값으로 푼다({@link #intAttr}). {@code <item-slot>} 은 칸 하나({@code from} = {@code slot}, 없으면 -1)다.
     */
    public record GridCells(int from, int count, int columns) {
        public static final int MAX_COUNT = 256, MAX_COLUMNS = 64;
        private static final java.util.Set<UiElement> WARNED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

        public static GridCells of(UiElement el) {
            if ("item-slot".equals(el.tag())) return new GridCells(intAttr(el, "slot", -1), 1, 1);
            int from = intAttr(el, "from", 0), rawCount = intAttr(el, "count", 0), rawCols = intAttr(el, "columns", 9);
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

        /** 칸 {@code k} 의 메뉴 번호(메뉴 크기 {@code size}). 칸이 없거나 메뉴 밖이면 -1({@link ContainerWidgets#target}). */
        public int target(int k, int size) {
            if (k < 0 || k >= count) return -1;
            long i = (long) from + k;
            return i >= 0 && i < size ? (int) i : -1;
        }

        public int cellX(int k) { return (k % columns) * 18; }

        public int cellY(int k) { return (k / columns) * 18; }
    }

    static final class GridWidget implements UiWidget {
        private final UiElement el;

        GridWidget(UiElement el) { this.el = el; }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return false; }   // 칸 사이·둘레의 누름은 바닐라의 것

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

        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return false; }   // 표시만 한다

        @Override public int intrinsicWidth() { return 50; }

        @Override public int intrinsicHeight() { return 70; }

        @Override public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
            var player = Minecraft.getInstance().player;
            if (player == null || !(gfx.unwrapped() instanceof McGfx mc)) return;
            int scale = Math.max(1, intAttr(el, "scale", 30));
            net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(
                    mc.graphics(), x, y, x + w, y + h, scale, 0.0625f, frame.mouseX(), frame.mouseY(), player);
        }
    }
}
