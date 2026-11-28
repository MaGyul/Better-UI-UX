package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class McvAiTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld floor(int size) {
        clock = 0;
        McvWorld w = new McvWorld(size, 8, size);
        w.advance(0, 5);
        w.fill(0, 0, 0, size - 1, 0, size - 1, b("stone"));            // 윗면 y=1
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    @Test
    void pathGoesAroundAWallInsteadOfThroughIt() {
        McvWorld w = floor(16);
        w.fill(8, 1, 0, 8, 3, 12, b("stone"));                          // x=8 의 벽, z=13..15 만 뚫려 있다
        McvAi.Path p = McvAi.find(w, 5.5, 1, 5.5, 12.5, 1, 5.5, 1.4, 32);
        assertNotNull(p);
        boolean throughGap = false;
        for (int i = 0; i < p.length(); i++) {
            assertFalse(Math.floor(p.xs[i]) == 8 && p.zs[i] < 13, "벽 속을 지나지 않는다");
            throughGap |= Math.floor(p.xs[i]) == 8 && p.zs[i] > 13;
        }
        assertTrue(throughGap, "뚫린 곳으로 돌아간다");
        w.fill(8, 1, 13, 8, 3, 15, b("stone"));
        assertNull(McvAi.find(w, 5.5, 1, 5.5, 12.5, 1, 5.5, 1.4, 32), "완전히 막히면 길이 없다");
    }

    @Test
    void pathClimbsOneBlockDropsUpToThreeAndAvoidsWater() {
        McvWorld w = floor(16);
        w.fill(8, 1, 0, 15, 1, 15, b("stone"));                         // x>=8 은 한 칸 높다
        McvAi.Path up = McvAi.find(w, 5.5, 1, 5.5, 12.5, 2, 5.5, 1.4, 32);
        assertNotNull(up, "한 칸은 뛰어오른다");
        assertEquals(2.0, up.ys[up.length() - 1], 1e-9);
        assertNotNull(McvAi.find(w, 12.5, 2, 5.5, 5.5, 1, 5.5, 1.4, 32), "내려오는 길도 있다");
        w.fill(8, 2, 0, 15, 2, 15, b("stone"));                         // 두 칸 높이 → 못 오른다
        assertNull(McvAi.find(w, 5.5, 1, 5.5, 12.5, 3, 5.5, 1.4, 32));
        assertNotNull(McvAi.find(w, 12.5, 3, 5.5, 5.5, 1, 5.5, 1.4, 32), "두 칸은 내려온다");

        McvWorld pond = floor(16);
        pond.fill(8, 0, 0, 8, 0, 12, b("water"));                       // 바닥에 파인 물길, z=13..15 만 땅
        McvAi.Path p = McvAi.find(pond, 5.5, 1, 5.5, 12.5, 1, 5.5, 1.4, 32);
        assertNotNull(p);
        for (int i = 0; i < p.length(); i++) assertFalse(Math.floor(p.xs[i]) == 8 && p.zs[i] < 13, "물 위로는 가지 않는다");
    }

    @Test
    void pathToWalksThereWithPhysicsAndJumpsUpALedge() {
        McvWorld w = floor(16);
        w.fill(8, 1, 0, 8, 3, 12, b("stone"));
        w.fill(12, 1, 0, 15, 1, 15, b("stone"));                        // 목적지는 한 칸 높은 단 위
        McvEntity e = w.spawnEntity(5.5, 1, 5.5, "cow");
        assertTrue(w.pathEntityTo(e.id(), 13.5, 2, 5.5, 4));
        assertTrue(e.navigating());
        ticks(w, 600);
        assertFalse(e.navigating(), "도착하면 길이 끝난다");
        assertEquals(13.5, e.x(), 0.1);
        assertEquals(5.5, e.z(), 0.1);
        assertEquals(2.0, e.y(), 1e-6, "단 위에 올라섰다");
        assertFalse(w.pathEntityTo(e.id(), 8.5, 2, 5.5, 4), "벽 속으로는 길이 없다");
        assertFalse(e.navigating());
    }

    @Test
    void stopCancelsThePath() {
        McvWorld w = floor(16);
        McvEntity e = w.spawnEntity(2.5, 1, 2.5, "cow");
        assertTrue(w.pathEntityTo(e.id(), 12.5, 1, 12.5, 2));
        ticks(w, 10);
        w.stopEntity(e.id());
        double x = e.x();
        ticks(w, 20);
        assertEquals(x, e.x(), 1e-9);
        assertFalse(e.moving());
    }

    @Test
    void aiWandersButStaysOnTheGroundInsideItsRangeAndIsRepeatable() {
        double[] first = wander(7), again = wander(7), other = wander(8);
        assertEquals(first[0], again[0], 0, "같은 씨앗이면 같은 행동");
        assertEquals(first[1], again[1], 0);
        assertTrue(first[2] > 2.0, "어슬렁거리며 꽤 돌아다닌다: " + first[2]);
        assertTrue(first[0] != other[0] || first[1] != other[1], "씨앗이 다르면 다르게 움직인다");
    }

    /** 작은 섬(가장자리 밖은 낭떠러지) 위에서 3000틱 어슬렁거린 뒤 {x, z, 걸은 거리}. 그동안 섬·범위를 벗어나지 않는지도 본다. */
    private double[] wander(long seed) {
        clock = 0;
        McvWorld w = new McvWorld(24, 12, 24);
        w.advance(0, 5);
        w.fill(4, 5, 4, 19, 5, 19, b("stone"));                         // 공중의 섬: 떨어지면 안 된다
        McvEntity e = w.spawnEntity(12.5, 6, 12.5, "cow");
        w.setEntityField(e.id(), "aiSeed", seed);
        w.setEntityField(e.id(), "aiRange", 5);
        w.setEntityField(e.id(), "ai", true);
        double walked = 0, px = e.x(), pz = e.z();
        for (int i = 0; i < 3000; i++) {
            ticks(w, 1);
            walked += Math.hypot(e.x() - px, e.z() - pz);
            px = e.x();
            pz = e.z();
            assertEquals(6.0, e.y(), 1e-6, "섬 위에 머문다");
            assertTrue(Math.abs(e.x() - 12.5) <= 6 && Math.abs(e.z() - 12.5) <= 6, "집에서 aiRange 안에 머문다: " + e.x() + "," + e.z());
        }
        return new double[] {e.x(), e.z(), walked};
    }

    @Test
    void turningAiOffStopsWandering() {
        McvWorld w = floor(16);
        McvEntity e = w.spawnEntity(8.5, 1, 8.5, "cow");
        w.setEntityField(e.id(), "aiSeed", 3);
        w.setEntityField(e.id(), "ai", true);
        ticks(w, 1500);
        w.setEntityField(e.id(), "ai", false);
        ticks(w, 2);
        double x = e.x(), z = e.z();
        ticks(w, 1500);
        assertEquals(x, e.x(), 1e-9);
        assertEquals(z, e.z(), 1e-9);
    }
}
