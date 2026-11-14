package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 공격 상태(몹별 공격 동작의 재료), 물약·경험치 병·돌풍구·폭죽, 위아래로 쏘기, 스포너 수레, 수레가 엔티티를 밀치기. */
class McvFollowUp10Test {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld floor(int x, int y, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, y, z);
        w.advance(0, 5);
        w.fill(0, 0, 0, x - 1, 0, z - 1, b("stone"));
        w.setCollisionShapes(bl -> bl.id().endsWith("rail") || bl.id().equals("minecraft:fire") ? new double[0][] : new double[][] {{0, 0, 0, 1, 1, 1}});
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    private static boolean alive(McvWorld w, McvEntity e) {
        for (McvEntity o : w.entities()) if (o == e) return true;
        return false;
    }

    private static int count(McvWorld w, String type) {
        int n = 0;
        for (McvEntity e : w.entities()) if (e.type().equals(type)) n++;
        return n;
    }

    // ---- 공격 상태 ----

    @Test
    void attackersAreAggressiveAndSwingsRememberTheirStartTick() {
        McvWorld w = floor(12, 4, 12);
        McvEntity zombie = w.spawnEntity(2.5, 1, 2.5, "zombie"), villager = w.spawnEntity(8.5, 1, 2.5, "villager");
        assertFalse(zombie.aggressive());
        assertEquals(-1, zombie.swingStartTick());
        w.entityFollow(zombie.id(), villager.id(), 1.5, 1.6, false);
        assertFalse(zombie.aggressive(), "그냥 따라가는 것은 공격이 아니다");
        w.entityAttack(zombie.id(), villager.id(), 2, 1.6);
        assertTrue(zombie.aggressive(), "공격하러 쫓는 동안 팔을 든다");
        ticks(w, 3);
        w.swingEntity(zombie.id(), false);
        assertEquals(w.tickCount(), zombie.swingStartTick(), "긴 공격 동작은 이 틱부터 재생한다");
    }

    // ---- 투사체 ----

    @Test
    void potionsAndBottlesBreakWithoutDamage() {
        McvWorld w = floor(20, 6, 5);
        McvEntity cow = w.spawnEntity(8.5, 1, 1.5, "cow");
        w.setEntityField(cow.id(), "health", 10);
        for (String kind : new String[] {"splash_potion", "lingering_potion", "experience_bottle"}) {
            McvEntity hit = w.shoot(kind, 3.5, 1.8, 1.5, 1, 0, 0.9, 0), miss = w.shoot(kind, 3.5, 1.8, 3.5, 1, 0, 0.5, 0);
            ticks(w, 40);
            assertFalse(alive(w, hit), kind + ": 엔티티에 맞으면 깨진다");
            assertFalse(alive(w, miss), kind + ": 땅에 떨어지면 깨진다");
        }
        assertEquals(10.0, ((Number) w.getEntityField(cow.id(), "health")).doubleValue(), 1e-9, "피해는 없다");
    }

    @Test
    void windChargePushesEntitiesAwayWithoutHurtingThem() {
        McvWorld w = floor(20, 8, 5);
        McvEntity cow = w.spawnEntity(8.5, 1, 2.5, "cow");
        w.setEntityField(cow.id(), "physics", true);
        w.setEntityField(cow.id(), "health", 10);
        ticks(w, 3);
        McvEntity charge = w.shoot("wind_charge", 3.5, 1.5, 2.5, 1, 0, 0.9, 0);
        double top = 0;
        for (int i = 0; i < 40; i++) {
            ticks(w, 1);
            top = Math.max(top, cow.y());
            if (i == 2) assertEquals(1.5, charge.y(), 1e-9, "돌풍구는 곧게 날아간다");
        }
        assertFalse(alive(w, charge));
        assertTrue(cow.x() > 9.0, "터진 곳에서 바깥으로 밀려난다: " + cow.x());
        assertTrue(top > 1.3, "위로도 떠오른다: " + top);
        assertEquals(10.0, ((Number) w.getEntityField(cow.id(), "health")).doubleValue(), 1e-9);
    }

    @Test
    void fireworksFlyStraightUpAndBurnOut() {
        McvWorld w = floor(5, 32, 5);
        McvEntity rocket = w.shoot("firework_rocket", 2.5, 2, 2.5, 0, 1, 0, 0.5, 0);
        ticks(w, 10);
        assertTrue(alive(w, rocket));
        assertTrue(rocket.y() > 6.0, "위로 올라간다: " + rocket.y());
        assertEquals(2.5, rocket.x(), 1e-9);
        ticks(w, McvWorld.FIREWORK_TICKS);
        assertFalse(alive(w, rocket), "수명이 다하면 터져 사라진다");
    }

    @Test
    void thrownThingsCanBeAimedUpwardButNotStraightUp() {
        McvWorld w = floor(30, 16, 5);
        McvEntity flat = w.shoot("snowball", 2.5, 2, 1.5, 1, 0, 0, 0.6, 0), lobbed = w.shoot("snowball", 2.5, 2, 3.5, 1, 1, 0, 0.6, 0);
        double flatTop = 0, lobTop = 0;
        for (int i = 0; i < 12; i++) {
            ticks(w, 1);
            if (alive(w, flat)) flatTop = Math.max(flatTop, flat.y());
            if (alive(w, lobbed)) lobTop = Math.max(lobTop, lobbed.y());
        }
        assertTrue(lobTop > flatTop + 0.5, "위로 던지면 더 높이 올라간다: " + lobTop + " / " + flatTop);
        assertThrows(IllegalArgumentException.class, () -> w.shoot("snowball", 2, 2, 2, 0, 1, 0, 0.6, 0), "포물선으로 나는 것은 수직으로 못 쏜다");
        assertThrows(IllegalArgumentException.class, () -> w.shoot("firework_rocket", 2, 2, 2, 0, 0, 0, 0.6, 0), "방향이 없다");
    }

    @Test
    void dispensersLaunchRocketsUpwardButKeepThrowablesWhenFacingUp() {
        McvWorld w = floor(8, 24, 3);
        w.setRedstone(true);
        w.setBlock(2, 1, 1, b("dispenser[facing=up]"));
        w.setItems(2, 1, 1, List.of(Map.entry("firework_rocket", 1)));
        w.setBlock(5, 1, 1, b("dispenser[facing=up]"));
        w.setItems(5, 1, 1, List.of(Map.entry("snowball", 1)));
        w.setBlock(1, 1, 1, b("redstone_block"));
        w.setBlock(6, 1, 1, b("redstone_block"));
        ticks(w, 8);
        assertEquals(1, count(w, "minecraft:firework_rocket"), "폭죽은 위로 쏜다");
        assertTrue(w.itemsAt(2, 1, 1).isEmpty());
        assertEquals(0, count(w, "minecraft:snowball"));
        assertEquals(1, w.itemsAt(5, 1, 1).size(), "던지는 것은 위아래로 쏘지 않고 남겨 둔다");

        McvWorld side = floor(12, 4, 3);
        side.setRedstone(true);
        side.setBlock(2, 1, 1, b("dispenser[facing=east]"));
        side.setItems(2, 1, 1, List.of(Map.entry("wind_charge", 1)));
        side.setBlock(2, 2, 1, b("redstone_block"));
        ticks(side, 6);
        assertEquals(1, count(side, "minecraft:wind_charge"));
    }

    // ---- 수레 ----

    @Test
    void spawnerCartSummonsUntilFourAreNearby() {
        McvWorld w = floor(12, 4, 12);
        w.setSimulationSeed(7);
        McvEntity cart = w.spawnEntity(6.5, 1, 6.5, "spawner_minecart");
        ticks(w, 30);
        assertEquals(0, count(w, "minecraft:zombie"), "종류를 주지 않으면 소환하지 않는다");
        w.setEntityField(cart.id(), "spawns", "zombie");
        w.setEntityField(cart.id(), "spawnDelay", 10);
        ticks(w, 25);
        int early = count(w, "minecraft:zombie");
        assertTrue(early >= 1 && early <= 3, "간격마다 하나씩: " + early);
        ticks(w, 400);
        assertEquals(4, count(w, "minecraft:zombie"), "가까이에 4마리가 있으면 쉰다");
        for (McvEntity e : w.entities()) {
            if (!e.type().equals("minecraft:zombie")) continue;
            assertTrue(Math.abs(e.x() - 6.5) <= 2.01 && Math.abs(e.z() - 6.5) <= 2.01, "둘레 2블록 안에 나온다");
            assertEquals(1.0, e.y(), 1e-9);
        }
        w.setEntityField(cart.id(), "spawns", "no such mob!");
        ticks(w, 30);                                                    // 잘못된 종류는 조용히 건너뛴다
    }

    @Test
    void movingCartShovesEntitiesOutOfItsWay() {
        McvWorld w = floor(20, 4, 3);
        w.fill(1, 1, 1, 18, 1, 1, b("rail"));
        McvEntity cart = w.spawnEntity(1.5, 1, 1.5, "minecart"), cow = w.spawnEntity(6.5, 1, 1.5, "cow"), ghost = w.spawnEntity(4.5, 1, 1.5, "cow");
        w.setEntityField(cow.id(), "physics", true);                     // ghost 는 물리를 켜지 않았다: 밀리지 않는다
        ticks(w, 3);
        w.setEntityVelocity(cart.id(), 0.3, 0, 0);
        ticks(w, 40);
        assertTrue(cow.x() > 7.5, "달리는 수레에 닿으면 가는 쪽으로 밀려난다: " + cow.x());
        assertEquals(4.5, ghost.x(), 1e-9);
        assertTrue(cart.x() > 6.5, "수레는 계속 달린다: " + cart.x());
    }
}
