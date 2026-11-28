package dev.magyul.betteruiux.core.layout;

/**
 * {@code <item-slot>}·{@code <item-grid>} 의 칸 셈(screen-replace-plan 5.7·8.2·8.3). 백엔드의 칸 해석기({@code ContainerWidgets})가 요소의 값을 읽어
 * 만들고, 위젯(그리기·툴팁)과 컨테이너 대체 화면(슬롯 배치)이 함께 쓴다. 마인크래프트를 모르는 부분만 여기 두어 JUnit 으로 확인한다.
 * <ul>
 *   <li>{@code <item-slot>} 은 칸 하나({@link #slot}): 번호는 {@code slot}. 번호가 없거나 숫자가 아니면 {@link #numbered} 가 거짓이다.</li>
 *   <li>{@code <item-grid>} 는 {@code from} 부터 {@code count} 칸({@link #grid}): 칸 {@code k} 의 번호는 {@code from + k}, 자리는 {@code columns} 열 격자.</li>
 * </ul>
 * {@code count} 는 [0, 번호 체계의 칸 수]로 자른다({@link #limit}: 메뉴 번호면 대상 메뉴 크기, {@code numbering="inventory"} 면 {@value #INVENTORY_SLOTS}).
 * 서버 UI 와 스크립트도 이 태그를 쓰므로 큰 값으로 그리기·배치를 멈추게 하지 못한다. {@code columns} 는 [1, {@value #MAX_COLUMNS}].
 * {@code from} 은 자르지 않는다(음수 {@code from} 을 자르면 칸 위치가 모두 밀린다): 번호 체계 밖을 가리키는 칸은 비워 두고 자리는 그대로다.
 */
public record SlotCells(int from, int count, int columns, boolean numbered) {
    /** 열 수의 상한. */
    public static final int MAX_COLUMNS = 64;
    /**
     * 플레이어 {@code Inventory} 번호({@code numbering="inventory"})의 칸 수: 0-8 핫바, 9-35 주 인벤토리, 36-39 갑옷(발·다리·가슴·머리), 40 왼손
     * ({@code Inventory.SLOT_OFFHAND + 1}). 41(몸 갑옷)·42(안장)는 {@code InventoryMenu} 에 칸이 없어 받지 않는다.
     */
    public static final int INVENTORY_SLOTS = 41;

    /** {@code <item-slot>} 칸 하나. {@code slot} 이 null(없음, 숫자가 아님)이면 번호 없는 칸이다(틀만 그린다). */
    public static SlotCells slot(Integer slot) { return new SlotCells(slot == null ? -1 : slot, 1, 1, slot != null); }

    /** {@code <item-grid>} 칸들. {@code count} 는 [0, {@code limit}], {@code columns} 는 [1, {@value #MAX_COLUMNS}] 로 자른다. */
    public static SlotCells grid(int from, int rawCount, int rawColumns, int limit) {
        return new SlotCells(from, Math.clamp(rawCount, 0, Math.max(0, limit)), Math.clamp(rawColumns, 1, MAX_COLUMNS), true);
    }

    /** {@link #grid} 가 값을 잘랐는가(0 보다 작은 count·1 보다 작은 columns 는 경고하지 않는다). */
    public static boolean clamped(int rawCount, int rawColumns, int limit) { return rawCount > Math.max(0, limit) || rawColumns > MAX_COLUMNS; }

    /** 번호 체계의 칸 수: {@code numbering="inventory"} 면 {@value #INVENTORY_SLOTS}, 아니면 대상 메뉴의 칸 수({@code menuSize}). */
    public static int limit(boolean inventoryNumbering, int menuSize) { return inventoryNumbering ? INVENTORY_SLOTS : Math.max(0, menuSize); }

    public int width() { return Math.min(columns, Math.max(1, count)) * SlotBox.FRAME; }

    public int height() { return ((count + columns - 1) / columns) * SlotBox.FRAME; }

    /** 칸 {@code k} 가 번호를 가졌는가(칸이 있고 번호가 있다). 번호가 체계 안인지는 보지 않는다({@link #target}). */
    public boolean has(int k) { return numbered && k >= 0 && k < count; }

    /** 칸 {@code k} 의 번호({@code from + k}, int 를 넘지 않게 long). {@link #has} 가 거짓이면 뜻이 없다. */
    public long number(int k) { return (long) from + k; }

    /** 칸 {@code k} 의 번호가 [0, {@code size}) 안이면 그 번호, 칸이 없거나 밖이면 -1. */
    public int target(int k, int size) {
        if (!has(k)) return -1;
        long i = number(k);
        return i >= 0 && i < size ? (int) i : -1;
    }

    /** 칸 {@code k} 틀의 요소 안 자리(왼쪽 위). */
    public int cellX(int k) { return (k % columns) * SlotBox.FRAME; }

    public int cellY(int k) { return (k / columns) * SlotBox.FRAME; }

    /**
     * 요소 안의 점(요소 왼쪽 위 기준, 변환 전 좌표)이 든 격자 칸. 칸 밖(격자 바깥, 마지막 줄의 빈 자리)이면 -1.
     * 위젯이 마우스 아래 칸의 툴팁을 고를 때 쓴다(screen-replace-plan 8.5).
     */
    public int cellAt(int x, int y) {
        if (x < 0 || y < 0) return -1;
        int col = x / SlotBox.FRAME, row = y / SlotBox.FRAME;
        if (col >= columns) return -1;
        long k = (long) row * columns + col;
        return k < count ? (int) k : -1;
    }
}
