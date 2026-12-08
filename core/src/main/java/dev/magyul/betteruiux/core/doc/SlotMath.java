package dev.magyul.betteruiux.core.doc;

/**
 * {@code pickup="true"} 데이터 칸의 끌어서 나누기·더블 클릭 모으기 셈(F12b). 아이템 종류는 부르는 쪽(백엔드)이 가리고, 여기는 개수만 센다.
 * 바닐라 {@code AbstractContainerMenu} 의 QUICK_CRAFT(나누기)와 PICKUP_ALL(모으기)과 같은 결과를 낸다.
 */
public final class SlotMath {
    private SlotMath() {}

    /**
     * 든 개수 {@code carried} 를 끈 칸들에 나눈다. 왼쪽({@code evenly})은 칸마다 {@code carried / 칸 수}(내림), 오른쪽은 칸마다 하나.
     * 칸마다 묶음 최대 {@code max} 를 넘지 않는다.
     *
     * @param have 끈 칸들에 이미 든 개수(빈 칸은 0)
     * @return 칸마다 더할 개수. 남는 개수는 {@code carried - 합}
     */
    public static int[] split(int carried, int[] have, int max, boolean evenly) {
        int n = have.length;
        int[] add = new int[n];
        if (n == 0 || carried <= 0) return add;
        int each = evenly ? carried / n : 1;
        int left = carried;
        for (int i = 0; i < n && left > 0; i++) {
            int put = Math.min(Math.min(each, left), Math.max(0, max - have[i]));
            add[i] = put;
            left -= put;
        }
        return add;
    }

    /**
     * 더블 클릭 모으기: 든 개수 {@code carried} 에 같은 아이템 칸들에서 묶음 최대 {@code max} 까지 가져온다. 바닐라처럼 덜 찬 칸을 먼저,
     * 그 다음에 가득 찬 칸을, 각각 앞 칸부터.
     *
     * @param counts 같은 아이템 칸들의 개수(순서대로)
     * @return 칸마다 가져올 개수
     */
    public static int[] gather(int carried, int[] counts, int max) {
        int[] take = new int[counts.length];
        int room = max - carried;
        for (int pass = 0; pass < 2 && room > 0; pass++) {
            for (int i = 0; i < counts.length && room > 0; i++) {
                int c = counts[i] - take[i];
                if (c <= 0) continue;
                boolean full = counts[i] >= max;
                if (pass == 0 && full) continue;                                 // 첫 번째는 덜 찬 칸만
                int t = Math.min(c, room);
                take[i] += t;
                room -= t;
            }
        }
        return take;
    }
}
