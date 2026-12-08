package dev.magyul.betteruiux.core.doc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/** F12b: 끌어서 나누기·더블 클릭 모으기 셈이 바닐라 QUICK_CRAFT·PICKUP_ALL 과 같다. */
class SlotMathTest {
    @Test
    void leftDragSplitsEvenlyAndKeepsTheRest() {
        assertArrayEquals(new int[] {21, 21, 21}, SlotMath.split(64, new int[] {0, 0, 0}, 64, true), "64 / 3 = 21, 하나 남는다");
        assertArrayEquals(new int[] {0, 0, 0}, SlotMath.split(2, new int[] {0, 0, 0}, 64, true), "2 / 3 = 0 이면 아무것도 두지 않는다");
    }

    @Test
    void rightDragPutsOneEach() {
        assertArrayEquals(new int[] {1, 1, 1}, SlotMath.split(10, new int[] {0, 5, 0}, 64, false));
        assertArrayEquals(new int[] {1, 1, 0}, SlotMath.split(2, new int[] {0, 0, 0}, 64, false), "든 것이 다하면 멈춘다");
    }

    @Test
    void splitStopsAtTheStackLimit() {
        assertArrayEquals(new int[] {2, 10, 0}, SlotMath.split(30, new int[] {62, 0, 64}, 64, true));
        assertArrayEquals(new int[] {}, SlotMath.split(5, new int[] {}, 64, true));
    }

    @Test
    void gatherTakesFromPartialStacksFirst() {
        assertArrayEquals(new int[] {0, 5, 20}, SlotMath.gather(10, new int[] {64, 5, 30}, 35), "최대 35: 덜 찬 5 와 20 만, 가득 찬 칸은 손대지 않는다");
        assertArrayEquals(new int[] {19, 5, 30}, SlotMath.gather(10, new int[] {64, 5, 30}, 64), "덜 찬 칸을 다 가져온 뒤 남은 19 는 가득 찬 칸에서");
        assertArrayEquals(new int[] {0, 0}, SlotMath.gather(64, new int[] {3, 4}, 64), "이미 가득 들었다");
    }
}
