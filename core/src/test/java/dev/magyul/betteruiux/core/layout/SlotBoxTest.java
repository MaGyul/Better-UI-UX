package dev.magyul.betteruiux.core.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** {@code <item-slot>} 상자 안의 틀·아이템 맞춤(screen-replace-plan 5.15·9.7, code-issues 8.5-43). */
class SlotBoxTest {
    @Test
    void frameAndItemForCommonSizes() {
        // 상자 크기 → 틀 시작(상자 시작 10). 아이템은 늘 틀 + 1
        int[][] want = {{13, 7}, {15, 8}, {16, 9}, {17, 9}, {18, 10}, {19, 10}, {20, 11}};
        for (int[] w : want) {
            assertEquals(w[1], SlotBox.frameStart(10, w[0]), "틀 시작, 상자 " + w[0]);
            assertEquals(w[1] + 1, SlotBox.itemStart(10, w[0]), "아이템 시작, 상자 " + w[0]);
        }
    }

    @Test
    void seventeenPxItemSitsInsideTheFrame() {
        // 전에는 틀도 아이템도 0 쪽으로 버려 둘 다 10 이었다: 아이템이 틀의 어두운 왼쪽 위 테두리에 걸쳤다
        int frame = SlotBox.frameStart(10, 17), item = SlotBox.itemStart(10, 17);
        assertEquals(1, item - frame);
        assertEquals(10, item);
    }

    @Test
    void oddPixelAlwaysGoesToTheSameSide() {
        for (int start : new int[] {-7, 0, 10}) {
            for (int size = 0; size <= 40; size++) {
                int frame = SlotBox.frameStart(start, size);
                int before = frame - start, after = (start + size) - (frame + SlotBox.FRAME);
                assertTrue(before - after == 0 || before - after == -1, "상자 " + size + " 의 앞뒤 여백 " + before + "/" + after);
                assertEquals(start + Math.floorDiv(size - SlotBox.ITEM, 2), SlotBox.itemStart(start, size), "아이템도 상자 가운데, 상자 " + size);
            }
        }
    }
}
