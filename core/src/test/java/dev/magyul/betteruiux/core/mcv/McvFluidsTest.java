package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class McvFluidsTest {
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

    private static String at(McvWorld w, int x, int y, int z) { return w.getBlock(x, y, z).stateString(); }

    @Test
    void fluidsStayStillUnlessFlowIsEnabled() {
        McvWorld w = world(9, 3, 9);
        w.fill(0, 0, 0, 8, 0, 8, b("stone"));
        w.setBlock(4, 1, 4, b("water"));
        ticks(w, 100);
        assertEquals("minecraft:air", at(w, 5, 1, 4), "기본은 흐르지 않는다(놓은 그대로)");
        assertEquals(0, w.pendingFluidUpdates());
    }

    @Test
    void waterSpreadsSevenBlocksOnFlatGroundLosingOneLevelPerBlock() {
        McvWorld w = world(17, 3, 17);
        w.fill(0, 0, 0, 16, 0, 16, b("stone"));
        w.setBlock(8, 1, 8, b("water"));
        w.setFluidFlow(true);
        ticks(w, 5);
        assertEquals("minecraft:water[level=1]", at(w, 9, 1, 8), "5틱 뒤 옆 칸으로");
        assertEquals("minecraft:air", at(w, 10, 1, 8));
        ticks(w, 100);
        for (int i = 1; i <= 7; i++) assertEquals("minecraft:water[level=" + i + "]", at(w, 8 + i, 1, 8));
        assertEquals("minecraft:air", at(w, 16, 1, 8), "일곱 칸까지만 간다");
        assertEquals("minecraft:water[level=2]", at(w, 9, 1, 9), "대각선은 두 칸 거리");
        assertEquals(0, w.pendingFluidUpdates(), "다 퍼지면 멎는다");
        long rev = w.blockRevision();
        ticks(w, 40);
        assertEquals(rev, w.blockRevision(), "멎은 뒤에는 아무것도 바뀌지 않는다");
    }

    @Test
    void removingTheSourceDrainsTheFlow() {
        McvWorld w = world(17, 3, 17);
        w.fill(0, 0, 0, 16, 0, 16, b("stone"));
        w.setBlock(8, 1, 8, b("water"));
        w.setFluidFlow(true);
        ticks(w, 100);
        assertTrue(w.blockCount() > 17 * 17 + 50);
        w.setBlock(8, 1, 8, McvBlock.AIR);
        ticks(w, 200);
        assertEquals(17 * 17, w.blockCount(), "바닥만 남는다");
    }

    @Test
    void waterFallsThenSpreadsAndPrefersTheNearestHole() {
        McvWorld w = world(9, 6, 9);
        w.fill(0, 0, 0, 8, 0, 8, b("stone"));
        w.setBlock(4, 4, 4, b("water"));                               // 공중의 원천: 아래로만 떨어진다
        w.setFluidFlow(true);
        ticks(w, 40);
        assertEquals("minecraft:water[level=8]", at(w, 4, 3, 4), "떨어지는 물");
        assertEquals("minecraft:water[level=8]", at(w, 4, 1, 4));
        assertEquals("minecraft:water[level=1]", at(w, 5, 4, 4), "원천은 옆으로도 한 칸 퍼진다(바닐라와 같다)");
        assertEquals("minecraft:air", at(w, 6, 4, 4), "흐르는 물은 아래가 뚫려 있으면 옆으로 안 퍼진다");
        assertEquals("minecraft:water[level=1]", at(w, 6, 1, 4), "바닥에 닿으면 퍼진다");

        McvWorld h = world(9, 4, 3);                                   // 한 줄짜리 통로, 동쪽 두 칸 옆에 구멍
        h.fill(0, 0, 0, 8, 1, 2, b("stone"));
        h.fill(0, 2, 0, 8, 3, 0, b("stone"));
        h.fill(0, 2, 2, 8, 3, 2, b("stone"));
        h.setBlock(6, 1, 1, McvBlock.AIR);
        h.setBlock(4, 2, 1, b("water"));
        h.setFluidFlow(true);
        ticks(h, 6);
        assertEquals("minecraft:water[level=1]", at(h, 5, 2, 1), "구멍 쪽으로 흐른다");
        assertEquals("minecraft:air", at(h, 3, 2, 1), "반대쪽으로는 안 간다");
    }

    @Test
    void twoSourcesMakeAnInfiniteSpring() {
        McvWorld w = world(5, 3, 3);
        w.fill(0, 0, 0, 4, 2, 2, b("stone"));
        w.fill(1, 1, 1, 3, 2, 1, McvBlock.AIR);
        w.setBlock(1, 1, 1, b("water"));
        w.setBlock(3, 1, 1, b("water"));
        w.setFluidFlow(true);
        ticks(w, 30);
        assertEquals("minecraft:water", at(w, 2, 1, 1), "원천 둘 사이는 원천이 된다");
    }

    @Test
    void lavaIsSlowShortAndHardensAgainstWater() {
        McvWorld w = world(17, 3, 17);
        w.fill(0, 0, 0, 16, 0, 16, b("stone"));
        w.setBlock(8, 1, 8, b("lava"));
        w.setFluidFlow(true);
        ticks(w, 29);
        assertEquals("minecraft:air", at(w, 9, 1, 8), "용암은 30틱마다");
        ticks(w, 200);
        assertEquals("minecraft:lava[level=2]", at(w, 9, 1, 8), "한 칸에 두 단계씩 준다");
        assertEquals("minecraft:lava[level=6]", at(w, 11, 1, 8));
        assertEquals("minecraft:air", at(w, 12, 1, 8), "세 칸까지만 간다");
        w.setBlock(11, 1, 9, b("water"));
        assertEquals("minecraft:cobblestone", at(w, 11, 1, 8), "흐르는 용암 + 물 = 조약돌");
        w.setBlock(8, 2, 8, b("water"));
        assertEquals("minecraft:obsidian", at(w, 8, 1, 8), "용암 원천 + 물 = 흑요석");
    }

    @Test
    void nonCollidingBlocksAreWashedAwayButSolidOnesBlock() {
        McvWorld w = world(9, 3, 3);
        w.fill(0, 0, 0, 8, 0, 2, b("stone"));
        w.setCollisionShapes(bl -> bl.id().endsWith("poppy") ? new double[0][] : new double[][] {{0, 0, 0, 1, 1, 1}});
        w.setBlock(5, 1, 1, b("poppy"));
        w.setBlock(3, 1, 1, b("glass"));
        w.setBlock(4, 1, 1, b("water"));
        w.setFluidFlow(true);
        ticks(w, 20);
        assertEquals("minecraft:water[level=1]", at(w, 5, 1, 1), "꽃은 쓸려 나간다");
        assertEquals("minecraft:glass", at(w, 3, 1, 1), "단단한 블록은 막는다");
    }

    @Test
    void physicsEntitiesFloatInWaterAndSinkWhenSwimIsOff() {
        McvWorld w = world(5, 8, 5);
        w.fill(0, 0, 0, 4, 0, 4, b("stone"));
        w.fill(0, 1, 0, 4, 4, 4, b("water"));                          // 깊이 4 의 물(표면 y = 4 + 8/9)
        McvEntity floater = w.spawnEntity(2.5, 1, 2.5, "cow");
        w.setEntityField(floater.id(), "physics", true);
        McvEntity sinker = w.spawnEntity(1.5, 4, 1.5, "cow");
        w.setEntityField(sinker.id(), "physics", true);
        w.setEntityField(sinker.id(), "swim", false);
        ticks(w, 400);
        assertTrue(floater.inFluid());
        assertTrue(floater.y() > 4.0 && floater.y() < 4.9, "수면 근처에 떠 있다: y=" + floater.y());
        assertEquals(1.0, sinker.y(), 1e-6, "헤엄을 끄면 바닥까지 가라앉는다");

        McvWorld air = world(5, 8, 5);
        air.fill(0, 0, 0, 4, 0, 4, b("stone"));
        McvEntity faller = air.spawnEntity(2.5, 6, 2.5, "cow");
        air.setEntityField(faller.id(), "physics", true);
        long start = clock;
        ticks(air, 12);
        McvWorld pool = world(5, 8, 5);
        pool.fill(0, 0, 0, 4, 0, 4, b("stone"));
        pool.fill(0, 1, 0, 4, 5, 4, b("water"));
        McvEntity slow = pool.spawnEntity(2.5, 6, 2.5, "cow");
        pool.setEntityField(slow.id(), "physics", true);
        pool.setEntityField(slow.id(), "swim", false);
        ticks(pool, 12);
        assertTrue(start >= 0 && slow.y() > faller.y() + 1.0, "물속에서는 훨씬 천천히 떨어진다: " + slow.y() + " vs " + faller.y());
        assertFalse(faller.inFluid());
    }
}
