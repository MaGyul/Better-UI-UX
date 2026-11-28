package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 태양 방향, 변경 기록(증분 메시), waterlogged 원천, 흐름에 밀리기, 몸 폭 길찾기, 따라가기/피하기, 엔티티끼리 밀기. */
class McvFollowUpTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld world(int x, int y, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, y, z);
        w.advance(0, 5);
        return w;
    }

    private McvWorld floor(int size) {
        McvWorld w = world(size, 8, size);
        w.fill(0, 0, 0, size - 1, 0, size - 1, b("stone"));            // 윗면 y=1
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    // ---- 태양 ----

    @Test
    void sunDirectionIsNormalizedAndCanBeClearedWithoutRebuildingTheMesh() {
        McvWorld w = world(4, 4, 4);
        assertNull(w.sun(), "정하지 않으면 없다(뷰어의 light 속성을 쓴다)");
        long rev = w.blockRevision();
        w.setSun(0, 10, 0);
        assertArrayEquals(new double[] {0, 1, 0}, w.sun(), 1e-12);
        w.setSun(3, 0, 4);
        assertArrayEquals(new double[] {0.6, 0, 0.8}, w.sun(), 1e-12);
        w.setFillLight(0, -2, 0);
        assertArrayEquals(new double[] {0, -1, 0}, w.fillLight(), 1e-12);
        assertEquals(rev, w.blockRevision(), "조명은 그릴 목록을 다시 만들지 않는다");
        assertThrows(IllegalArgumentException.class, () -> w.setSun(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> w.setSun(Double.NaN, 1, 0));
        w.clearSun();
        assertNull(w.sun());
        assertNull(w.fillLight());
    }

    @Test
    void sunAngleUsesMinecraftYawConvention() {
        McvWorld w = world(4, 4, 4);
        w.setSunAngle(0, 90);
        assertArrayEquals(new double[] {0, 1, 0}, w.sun(), 1e-9);
        w.setSunAngle(0, 0);
        assertArrayEquals(new double[] {0, 0, 1}, w.sun(), 1e-9);
        w.setSunAngle(90, 0);
        assertArrayEquals(new double[] {-1, 0, 0}, w.sun(), 1e-9);
        w.setSunAngle(-90, 45);
        assertArrayEquals(new double[] {Math.sqrt(0.5), Math.sqrt(0.5), 0}, w.sun(), 1e-9);
    }

    @Test
    void hostSunCommands() {
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":4,\"y\":4,\"z\":4}");
        assertTrue(h.invoke("{\"cmd\":\"setSun\",\"world\":1,\"x\":0,\"y\":2,\"z\":0}").contains("\"ok\":true"));
        assertArrayEquals(new double[] {0, 1, 0}, h.world(1).sun(), 1e-12);
        assertTrue(h.invoke("{\"cmd\":\"setSun\",\"world\":1,\"x\":0,\"y\":0,\"z\":0}").contains("\"ok\":false"));
        assertTrue(h.invoke("{\"cmd\":\"setFillLight\",\"world\":1,\"x\":1,\"y\":0,\"z\":0}").contains("\"ok\":true"));
        assertNotNull(h.world(1).fillLight());
        assertTrue(h.invoke("{\"cmd\":\"setFillLight\",\"world\":1,\"x\":null}").contains("\"ok\":true"));
        assertNull(h.world(1).fillLight());
        assertTrue(h.invoke("{\"cmd\":\"clearSun\",\"world\":1}").contains("\"ok\":true"));
        assertNull(h.world(1).sun());
    }

    // ---- 변경 기록 ----

    @Test
    void changesSinceListsChangedCellsOrAsksForAFullRebuild() {
        McvWorld w = world(32, 32, 32);
        w.setBlock(1, 2, 3, b("stone"));
        long rev = w.blockRevision();
        w.setBlock(4, 5, 6, b("stone"));
        w.setBlock(4, 5, 6, b("stone"));                               // 같은 블록: 기록되지 않는다
        w.setBlock(1, 2, 3, McvBlock.AIR);
        McvWorld.Changes c = w.changesSince(rev);
        assertNotNull(c);
        assertEquals(w.blockRevision(), c.revision());
        assertArrayEquals(new long[] {McvWorld.key(4, 5, 6), McvWorld.key(1, 2, 3)}, c.keys());
        assertEquals(0, w.changesSince(w.blockRevision()).keys().length, "바뀐 게 없으면 빈 목록");

        long before = w.blockRevision();
        w.setViewArea(0, 0, 0, 3, 3, 3);
        assertNull(w.changesSince(before), "보기 영역이 바뀌면 전체를 다시 만든다");
        long afterView = w.blockRevision();
        w.setBiome("desert");
        assertNull(w.changesSince(afterView), "바이옴도 마찬가지");

        long old = w.blockRevision();
        w.fill(0, 0, 0, 31, 4, 31, b("stone"));                        // 5120칸: 기록(4096)을 넘는다
        assertNull(w.changesSince(old), "기록보다 많이 바뀌었으면 전체를 다시 만든다");
        assertNotNull(w.changesSince(w.blockRevision() - 10));
        assertNull(w.changesSince(-1));
        assertNull(w.changesSince(w.blockRevision() + 5));
    }

    // ---- 유체 ----

    @Test
    void waterloggedBlocksLeakWaterLikeASourceButStayThemselves() {
        McvWorld w = world(9, 3, 3);
        w.fill(0, 0, 0, 8, 0, 2, b("stone"));
        w.setBlock(4, 1, 1, b("oak_slab[waterlogged=true]"));
        w.setFluidFlow(true);
        ticks(w, 40);
        assertEquals("minecraft:oak_slab[waterlogged=true]", w.getBlock(4, 1, 1).stateString(), "자신은 그대로");
        assertEquals("minecraft:water[level=1]", w.getBlock(5, 1, 1).stateString());
        assertEquals("minecraft:water[level=3]", w.getBlock(7, 1, 1).stateString());
        w.setBlock(4, 1, 1, b("oak_slab"));                             // 물을 빼면 흘러나온 물도 마른다
        ticks(w, 100);
        assertEquals("minecraft:air", w.getBlock(5, 1, 1).stateString());
    }

    @Test
    void flowingWaterPushesPhysicsEntitiesDownstreamAndSlowsWalking() {
        McvWorld w = world(12, 4, 3);
        w.fill(0, 0, 0, 11, 0, 2, b("stone"));
        w.fill(0, 1, 0, 11, 2, 0, b("stone"));                          // 한 줄짜리 수로(z=1)
        w.fill(0, 1, 2, 11, 2, 2, b("stone"));
        w.setBlock(0, 1, 1, b("water"));
        w.setFluidFlow(true);
        ticks(w, 60);
        assertArrayEquals(new double[] {1, 0}, McvFluids.flow(w, 3, 1, 1), 1e-9, "물은 +x 로 흐른다");
        assertNull(McvFluids.flow(w, 3, 2, 1), "유체가 아닌 칸에는 흐름이 없다");
        McvEntity e = w.spawnEntity(2.5, 1, 1.5, "cow");
        w.setEntityField(e.id(), "physics", true);
        McvEntity anchored = w.spawnEntity(1.5, 1, 1.5, "cow");
        w.setEntityField(anchored.id(), "physics", true);
        w.setEntityField(anchored.id(), "pushable", false);
        ticks(w, 100);
        assertTrue(e.x() > 4.0, "흐름에 떠밀려 내려간다: x=" + e.x());
        assertEquals(1.5, anchored.x(), 1e-9, "pushable=false 면 안 밀린다");

        McvWorld pool = floor(16);
        pool.fill(0, 1, 0, 15, 1, 15, b("water"));
        McvEntity wet = pool.spawnEntity(2.5, 1, 2.5, "cow");
        pool.setEntityField(wet.id(), "physics", true);
        pool.setEntityField(wet.id(), "swim", false);
        ticks(pool, 5);
        pool.setEntityVelocity(wet.id(), 0.1, 0, 0);
        ticks(pool, 40);
        McvWorld dry = floor(16);                                       // (시계를 새로 시작하므로 수조를 다 돌린 뒤에 만든다)
        McvEntity fast = dry.spawnEntity(2.5, 1, 2.5, "cow");
        dry.setEntityField(fast.id(), "physics", true);
        ticks(dry, 5);
        dry.setEntityVelocity(fast.id(), 0.1, 0, 0);
        ticks(dry, 40);
        assertTrue(fast.x() > 6.3, "땅에서는 틱당 0.1: x=" + fast.x());
        assertEquals(0.5, (wet.x() - 2.5) / (fast.x() - 2.5), 0.03, "물속에서는 절반 속도로 걷는다: x=" + wet.x());
    }

    // ---- AI ----

    @Test
    void wideBodiesNeedWiderGaps() {
        McvWorld w = floor(16);
        w.fill(8, 1, 0, 8, 3, 15, b("stone"));
        w.fill(8, 1, 7, 8, 3, 7, McvBlock.AIR);                          // 한 칸짜리 문
        assertNotNull(McvAi.find(w, 4.5, 1, 7.5, 12.5, 1, 7.5, 0.9, 1.4, 32), "보통 몸은 한 칸 문을 지난다");
        assertNull(McvAi.find(w, 4.5, 1, 7.5, 12.5, 1, 7.5, 1.95, 2.2, 32), "폭 1.95 는 한 칸 문에 낀다");
        w.fill(8, 1, 6, 8, 3, 8, McvBlock.AIR);                          // 세 칸으로 넓힌다
        assertNotNull(McvAi.find(w, 4.5, 1, 7.5, 12.5, 1, 7.5, 1.95, 2.2, 32), "세 칸이면 지난다");
    }

    @Test
    void followKeepsCloseAndAvoidRunsAway() {
        McvWorld w = floor(24);
        McvEntity leader = w.spawnEntity(4.5, 1, 4.5, "cow");
        McvEntity dog = w.spawnEntity(18.5, 1, 18.5, "wolf");
        w.entityFollow(dog.id(), leader.id(), 6, 2, false);
        ticks(w, 200);
        assertTrue(Math.hypot(dog.x() - leader.x(), dog.z() - leader.z()) <= 2.6, "가까이 와서 선다: " + dog.x() + "," + dog.z());
        w.moveEntity(leader.id(), 18.5, 1, 4.5);                         // 상대가 옮겨 가면 다시 따라간다
        ticks(w, 200);
        assertTrue(Math.hypot(dog.x() - 18.5, dog.z() - 4.5) <= 2.6, "옮겨 간 자리로 따라간다: " + dog.x() + "," + dog.z());
        w.stopEntity(dog.id());
        w.moveEntity(leader.id(), 4.5, 1, 18.5);
        double x = dog.x();
        ticks(w, 100);
        assertEquals(x, dog.x(), 1e-9, "stop 하면 더는 따라가지 않는다");

        McvEntity cat = w.spawnEntity(12.5, 1, 12.5, "cat");
        McvEntity scary = w.spawnEntity(11.5, 1, 12.5, "creeper");
        w.entityFollow(cat.id(), scary.id(), 6, 5, true);
        ticks(w, 200);
        assertTrue(Math.hypot(cat.x() - scary.x(), cat.z() - scary.z()) > 5, "거리 밖으로 달아난다: " + cat.x() + "," + cat.z());
        double cx = cat.x(), cz = cat.z();
        ticks(w, 100);
        assertEquals(cx, cat.x(), 1e-6, "멀어지면 가만히 있는다");
        assertEquals(cz, cat.z(), 1e-6);

        w.removeEntity(scary.id());
        ticks(w, 5);
        assertFalse(cat.moving(), "상대가 없어지면 그만둔다");
        assertThrows(IllegalArgumentException.class, () -> w.entityFollow(cat.id(), cat.id(), 2, 2, false));
        assertThrows(IllegalArgumentException.class, () -> w.entityFollow(cat.id(), 999, 2, 2, false));
    }

    @Test
    void overlappingPhysicsEntitiesPushEachOtherApart() {
        McvWorld w = floor(16);
        McvEntity a = w.spawnEntity(8.4, 1, 8.5, "cow"), c = w.spawnEntity(8.6, 1, 8.5, "cow");
        w.setEntityField(a.id(), "physics", true);
        w.setEntityField(c.id(), "physics", true);
        ticks(w, 200);
        assertTrue(c.x() - a.x() >= 0.59, "겹치지 않을 만큼 벌어진다: " + a.x() + " / " + c.x());
        assertTrue(c.x() - a.x() < 1.5, "멀리 날아가지는 않는다");

        McvEntity ghost = w.spawnEntity(3.4, 1, 3.5, "cow"), other = w.spawnEntity(3.6, 1, 3.5, "cow");   // 물리를 안 켠 엔티티는 그대로
        ticks(w, 50);
        assertEquals(3.4, ghost.x(), 0);
        assertEquals(3.6, other.x(), 0);
    }
}
