package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class McvBlockTicksTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld world(int x, int y, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, y, z);
        w.advance(0, 5);
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    private static String id(McvWorld w, int x, int y, int z) { return w.getBlock(x, y, z).id(); }

    @Test
    void sandFallsOneBlockEveryTwoTicksAndStacks() {
        McvWorld w = world(3, 10, 3);
        w.fill(0, 0, 0, 2, 0, 2, b("stone"));
        w.setBlock(1, 7, 1, b("sand"));
        w.setBlock(1, 8, 1, b("gravel"));
        w.setBlock(0, 7, 0, b("stone"));                               // 떨어지지 않는 블록
        ticks(w, 20);
        assertEquals("minecraft:sand", id(w, 1, 7, 1), "켜지 않으면 그대로 떠 있다");
        w.setBlockTicks(true);
        w.setRandomTickSpeed(0);
        ticks(w, 2);
        assertEquals("minecraft:sand", id(w, 1, 6, 1), "2틱에 한 칸");
        ticks(w, 60);
        assertEquals("minecraft:sand", id(w, 1, 1, 1), "바닥에 쌓인다");
        assertEquals("minecraft:gravel", id(w, 1, 2, 1), "그 위에 자갈");
        assertEquals("minecraft:air", id(w, 1, 7, 1));
        assertEquals("minecraft:stone", id(w, 0, 7, 0));
        assertEquals(0, w.pendingSimulation(), "다 떨어지면 멎는다");
        w.setBlock(1, 0, 1, McvBlock.AIR);                               // 받침을 빼도 월드 아래로는 안 떨어진다(바닥)
        ticks(w, 10);
        assertEquals("minecraft:sand", id(w, 1, 0, 1));
        assertEquals("minecraft:gravel", id(w, 1, 1, 1));
    }

    @Test
    void concretePowderHardensInWater() {
        McvWorld w = world(3, 8, 3);
        w.fill(0, 0, 0, 2, 0, 2, b("stone"));
        w.setBlock(1, 1, 1, b("water"));
        w.setBlockTicks(true);
        w.setRandomTickSpeed(0);
        w.setBlock(1, 6, 1, b("red_concrete_powder"));
        ticks(w, 40);
        assertEquals("minecraft:red_concrete", id(w, 1, 2, 1), "물 위에 닿으면 콘크리트가 된다");
    }

    @Test
    void cropsGrowWithRandomTicksAndTheSeedMakesItRepeatable() {
        int[] first = grow(11), again = grow(11);
        assertEquals(first[0], again[0], "같은 씨앗이면 같은 결과");
        assertEquals(first[1], again[1]);
        assertTrue(first[0] > 0, "밀이 자란다: 자란 단계 합 " + first[0]);
        assertTrue(first[1] > 0, "사탕수수가 자란다: " + first[1]);

        McvWorld still = world(8, 4, 8);
        still.fill(0, 0, 0, 7, 0, 7, b("farmland"));
        still.fill(0, 1, 0, 7, 1, 7, b("wheat"));
        still.setBlockTicks(true);
        still.setRandomTickSpeed(0);
        ticks(still, 400);
        assertEquals("0", still.getBlock(3, 1, 3).state().getOrDefault("age", "0"), "속도 0 이면 자라지 않는다");
    }

    /** 밀밭과 사탕수수를 빠른 무작위 틱으로 400틱 돌린 뒤 {밀이 자란 단계 합, 사탕수수 블록 수}. */
    private int[] grow(long seed) {
        McvWorld w = world(8, 5, 8);
        w.fill(0, 0, 0, 7, 0, 7, b("farmland"));
        w.fill(0, 1, 0, 6, 1, 7, b("wheat"));
        w.fill(7, 1, 0, 7, 1, 7, b("sugar_cane"));
        w.setSimulationSeed(seed);
        w.setRandomTickSpeed(2000);
        w.setBlockTicks(true);
        ticks(w, 400);
        int[] out = new int[2];
        w.forEachBlock((x, y, z, b) -> {
            if (b.id().equals("minecraft:wheat")) {
                int age = Integer.parseInt(b.state().getOrDefault("age", "0"));
                assertTrue(age <= 7);
                out[0] += age;
            }
            if (b.id().equals("minecraft:sugar_cane")) {
                assertTrue(y <= 3, "세 칸까지만 자란다");
                out[1]++;
            }
        });
        return out;
    }

    @Test
    void grassSpreadsToDirtAndDiesUnderABlock() {
        McvWorld w = world(8, 4, 8);
        w.fill(0, 0, 0, 7, 0, 7, b("dirt"));
        w.setBlock(4, 0, 4, b("grass_block"));
        w.setBlock(0, 0, 0, b("grass_block"));
        w.setBlock(0, 1, 0, b("stone"));                               // 덮인 잔디
        w.setSimulationSeed(3);
        w.setRandomTickSpeed(2000);
        w.setBlockTicks(true);
        ticks(w, 300);
        int[] grass = {0};
        w.forEachBlock((x, y, z, b) -> {
            if (b.id().equals("minecraft:grass_block")) grass[0]++;
        });
        assertTrue(grass[0] > 40, "잔디가 흙으로 번진다: " + grass[0]);
        assertEquals("minecraft:dirt", id(w, 0, 0, 0), "위가 막힌 잔디는 흙이 된다");
    }
}
