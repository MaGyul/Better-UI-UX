package dev.magyul.betteruiux.core.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** {@code <item-slot>}·{@code <item-grid>} 의 칸 셈과 번호 체계의 자르기(screen-replace-plan 5.7·8.2·8.3, code-issues 8.14-7). */
class SlotCellsTest {
    /** 바닐라 {@code InventoryMenu} 의 칸 수(0 결과, 1-4 제작, 5-8 갑옷, 9-35 주, 36-44 핫바, 45 왼손). */
    private static final int INVENTORY_MENU = 46;

    @Test
    void countIsClampedToTheNumberingNotAFixedCap() {
        // 메뉴 번호: 대상 메뉴의 크기로. 플레이어 인벤토리 번호: 41(0-40)로. 전에는 어느 쪽이든 256 이라 팩 화면의 큰 격자가 256칸이었다
        SlotCells menu = SlotCells.grid(0, 2_000_000_000, 9, SlotCells.limit(false, INVENTORY_MENU));
        assertEquals(46, menu.count());
        assertEquals(162, menu.width());
        assertEquals(108, menu.height(), "46칸, 9열 = 6줄");
        SlotCells inv = SlotCells.grid(0, 2_000_000_000, 9, SlotCells.limit(true, INVENTORY_MENU));
        assertEquals(SlotCells.INVENTORY_SLOTS, inv.count(), "numbering=inventory 는 메뉴 크기가 아니라 0-40");
        SlotCells chest = SlotCells.grid(0, 500, 9, SlotCells.limit(false, 63));
        assertEquals(63, chest.count(), "3줄 상자 대체 화면은 그 메뉴(63칸)로");
        assertTrue(SlotCells.clamped(500, 9, 63));
        assertFalse(SlotCells.clamped(63, 9, 63));
        assertFalse(SlotCells.clamped(-5, 0, 63), "작은 값은 자르되 알리지 않는다");
        assertEquals(0, SlotCells.grid(0, -5, 0, 63).count());
        assertEquals(1, SlotCells.grid(0, 5, 0, 63).columns());
        assertEquals(SlotCells.MAX_COLUMNS, SlotCells.grid(0, 5, 1_000, 63).columns());
    }

    @Test
    void fromIsNotClampedSoCellsKeepTheirPlace() {
        // <item-grid from="-2" count="5">: 앞 두 칸은 비고 셋째 칸이 0번
        SlotCells c = SlotCells.grid(-2, 5, 9, INVENTORY_MENU);
        assertEquals(-1, c.target(0, INVENTORY_MENU));
        assertEquals(-1, c.target(1, INVENTORY_MENU));
        assertEquals(0, c.target(2, INVENTORY_MENU));
        assertEquals(2, c.target(4, INVENTORY_MENU));
        assertEquals(-1, c.target(5, INVENTORY_MENU), "count 밖의 칸은 없다");
        assertEquals(2 * 18, c.cellX(2));
        // int 끝 근처의 from 도 넘치지 않는다
        SlotCells big = SlotCells.grid(Integer.MAX_VALUE, 3, 9, INVENTORY_MENU);
        assertEquals((long) Integer.MAX_VALUE + 2, big.number(2));
        assertEquals(-1, big.target(2, INVENTORY_MENU));
    }

    @Test
    void inventoryNumbersAreCheckedAgainstZeroToForty() {
        SlotCells offhand = SlotCells.slot(40);
        assertEquals(40, offhand.target(0, SlotCells.INVENTORY_SLOTS));
        assertEquals(-1, SlotCells.slot(41).target(0, SlotCells.INVENTORY_SLOTS), "41(몸 갑옷)은 받지 않는다");
        assertEquals(-1, SlotCells.slot(-1).target(0, SlotCells.INVENTORY_SLOTS));
        // 메뉴 번호의 45(왼손)는 인벤토리 번호로는 범위 밖
        assertEquals(45, SlotCells.slot(45).target(0, INVENTORY_MENU));
        assertEquals(-1, SlotCells.slot(45).target(0, SlotCells.INVENTORY_SLOTS));
    }

    @Test
    void aSlotWithoutNumberHasNoCell() {
        SlotCells none = SlotCells.slot(null);
        assertFalse(none.numbered());
        assertFalse(none.has(0));
        assertEquals(-1, none.target(0, INVENTORY_MENU));
        assertTrue(SlotCells.slot(-1).numbered(), "-1 은 번호가 있고 범위 밖이다(경고 대상)");
        assertEquals(18, none.width());
        assertEquals(18, none.height());
    }

    @Test
    void cellAtPicksTheCellUnderAPoint() {
        SlotCells c = SlotCells.grid(0, 11, 9, INVENTORY_MENU);          // 9 + 2 칸
        assertEquals(0, c.cellAt(0, 0));
        assertEquals(0, c.cellAt(17, 17));
        assertEquals(1, c.cellAt(18, 0));
        assertEquals(8, c.cellAt(8 * 18 + 3, 5));
        assertEquals(9, c.cellAt(2, 18));
        assertEquals(10, c.cellAt(18 + 2, 18 + 2));
        assertEquals(-1, c.cellAt(2 * 18 + 2, 18 + 2), "마지막 줄의 빈 자리");
        assertEquals(-1, c.cellAt(9 * 18, 0), "오른쪽 밖");
        assertEquals(-1, c.cellAt(-1, 0));
        assertEquals(-1, c.cellAt(0, 2 * 18), "아래 밖");
        SlotCells row = SlotCells.grid(0, 3, 9, INVENTORY_MENU);          // 열보다 적은 칸
        assertEquals(-1, row.cellAt(3 * 18 + 1, 1));
    }
}
