package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 수레끼리의 충돌, 탈선, 화로·상자·호퍼·TNT 수레, 여러 가지 투사체, 휘두르기. */
class McvFollowUp9Test {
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

    private static int count(List<Map.Entry<String, Integer>> stacks) {
        int n = 0;
        for (Map.Entry<String, Integer> s : stacks) n += s.getValue();
        return n;
    }

    // ---- 수레 ----

    @Test
    void movingCartHandsItsSpeedToTheCartItHits() {
        McvWorld w = floor(16, 4, 3);
        w.fill(1, 1, 1, 14, 1, 1, b("rail"));
        McvEntity a = w.spawnEntity(1.5, 1, 1.5, "minecart"), c = w.spawnEntity(6.5, 1, 1.5, "minecart");
        ticks(w, 2);
        w.setEntityVelocity(a.id(), 0.3, 0, 0);
        ticks(w, 60);
        assertTrue(a.x() < 6.0, "부딪힌 수레는 뒤에 선다: " + a.x());
        assertTrue(c.x() > 9.0, "서 있던 수레가 밀려 달려 나간다: " + c.x());
        assertTrue(a.railSpeed() < 0.05, "속도를 넘겨주고 멈춘다: " + a.railSpeed());
    }

    @Test
    void slowCartsStopAtTheEndAndFastOnesDerail() {
        McvWorld w = floor(16, 4, 5);
        w.fill(1, 1, 1, 6, 1, 1, b("rail"));
        McvEntity slow = w.spawnEntity(5.5, 1, 1.5, "minecart");
        ticks(w, 2);
        w.setEntityVelocity(slow.id(), 0.05, 0, 0);
        ticks(w, 60);
        assertEquals(6.5, slow.x(), 1e-6, "느린 수레는 레일 끝 칸에서 선다");

        w.fill(1, 1, 3, 6, 1, 3, b("rail"));
        McvEntity fast = w.spawnEntity(1.5, 1, 3.5, "minecart");
        ticks(w, 2);
        w.setEntityVelocity(fast.id(), 0.4, 0, 0);
        ticks(w, 60);
        assertTrue(fast.x() > 6.8 && fast.x() < 8.5, "빠른 수레는 레일 밖으로 튀어나가 조금 미끄러지다 선다: " + fast.x());
        assertEquals(0f, fast.yaw(), 1e-4f, "튀어나가도 방향은 그대로");
        assertEquals(0.0, fast.railSpeed(), 0);
    }

    @Test
    void furnaceChestHopperAndTntCarts() {
        McvWorld w = floor(16, 6, 5);
        w.setRedstone(true);
        w.fill(1, 1, 1, 12, 1, 1, b("rail"));
        McvEntity furnace = w.spawnEntity(1.5, 1, 1.5, "furnace_minecart");
        w.setEntityField(furnace.id(), "fuel", 40);
        ticks(w, 2);
        w.setEntityVelocity(furnace.id(), 0.01, 0, 0);                  // 방향만 잡아 준다
        ticks(w, 30);
        assertTrue(furnace.x() > 5.0, "화로 수레는 연료가 있는 동안 스스로 달린다: " + furnace.x());
        assertTrue(((Number) w.getEntityField(furnace.id(), "fuel")).doubleValue() < 15, "연료가 준다");

        McvWorld h = floor(10, 6, 3);                                    // 상자 수레의 짐을 아래 호퍼가 꺼낸다
        h.setRedstone(true);
        h.setBlock(4, 0, 1, b("hopper[facing=down]"));
        h.setBlock(4, 1, 1, b("rail[shape=east_west]"));
        McvEntity chest = h.spawnEntity(4.5, 1, 1.5, "chest_minecart");
        assertEquals(10, h.addEntityItem(chest.id(), "coal", 10));
        assertEquals(List.of(Map.entry("minecraft:coal", 10)), h.entityItems(chest.id()));
        ticks(h, 60);
        assertTrue(count(h.itemsAt(4, 0, 1)) >= 3, "아래의 호퍼가 수레에서 꺼낸다: " + h.itemsAt(4, 0, 1));
        assertEquals(10, count(h.itemsAt(4, 0, 1)) + count(h.entityItems(chest.id())), "아이템은 없어지지 않는다");
        McvEntity plain = h.spawnEntity(7.5, 1, 1.5, "minecart");
        assertThrows(IllegalArgumentException.class, () -> h.addEntityItem(plain.id(), "coal", 1), "보통 수레에는 짐칸이 없다");

        McvWorld p = floor(10, 6, 3);                                    // 호퍼 수레가 떨어진 아이템과 위 상자의 아이템을 싣는다
        p.fill(1, 1, 1, 8, 1, 1, b("rail"));
        McvEntity hopper = p.spawnEntity(3.5, 1, 1.5, "hopper_minecart");
        p.dropItem(3.6, 1, 1.5, "apple", 4);
        p.setBlock(3, 2, 1, b("chest"));
        p.addItem(3, 2, 1, "wheat", 2);
        ticks(p, 60);
        assertEquals(6, count(p.entityItems(hopper.id())), "주운 사과 4 + 위 상자의 밀 2: " + p.entityItems(hopper.id()));

        McvWorld t = floor(12, 6, 5);                                    // TNT 수레는 켜진 활성화 레일에서 터진다
        t.setRedstone(true);
        t.fill(1, 1, 2, 9, 1, 2, b("rail[shape=east_west]"));
        t.setBlock(6, 1, 2, b("activator_rail[shape=east_west]"));
        t.setBlock(6, 1, 3, b("redstone_block"));
        t.fill(5, 1, 0, 7, 1, 0, b("dirt"));
        McvEntity tnt = t.spawnEntity(2.5, 1, 2.5, "tnt_minecart");
        ticks(t, 3);
        t.setEntityVelocity(tnt.id(), 0.3, 0, 0);
        ticks(t, 40);
        assertThrows(IllegalArgumentException.class, () -> t.entity(tnt.id()), "터진 수레는 사라진다");
        assertEquals("minecraft:air", t.getBlock(6, 0, 2).id(), "폭발로 주변 블록이 없어진다");
    }

    // ---- 투사체 ----

    @Test
    void snowballsVanishFireballsBurnAndExplodeAndPearlsTeleport() {
        McvWorld w = floor(20, 6, 5);
        w.fill(14, 1, 0, 14, 4, 4, b("oak_planks"));                     // 나무 벽
        McvEntity cow = w.spawnEntity(8.5, 1, 1.5, "cow");
        w.setEntityField(cow.id(), "health", 10);
        McvEntity snow = w.shoot("snowball", 3.5, 1.8, 1.5, 1, 0, 0.9, 0);
        ticks(w, 15);
        assertThrows(IllegalArgumentException.class, () -> w.entity(snow.id()), "눈덩이는 맞으면 사라진다");
        assertEquals(10.0, ((Number) w.getEntityField(cow.id(), "health")).doubleValue(), 1e-9, "눈덩이는 피해가 없다");

        McvEntity small = w.shoot("small_fireball", 3.5, 2.5, 3.5, 1, 0, 0.8, 0);
        ticks(w, 6);
        assertEquals(2.5, small.y(), 1e-9, "불덩이는 곧게 날아간다(중력 없음)");
        ticks(w, 30);
        assertThrows(IllegalArgumentException.class, () -> w.entity(small.id()));
        boolean fire = false;
        for (int y = 1; y <= 4; y++) fire |= w.getBlock(13, y, 3).id().equals("minecraft:fire");
        assertTrue(fire, "작은 화염구는 부딪힌 자리에 불을 붙인다");

        McvEntity big = w.shoot("fireball", 3.5, 2.5, 0.5, 1, 0, 0.8, 0);
        ticks(w, 40);
        assertEquals("minecraft:air", w.getBlock(14, 2, 0).id(), "화염구는 부딪힌 곳에서 터진다");
        assertThrows(IllegalArgumentException.class, () -> w.entity(big.id()));

        McvWorld tp = floor(20, 6, 5);
        McvEntity thrower = tp.spawnEntity(2.5, 1, 2.5, "mannequin");
        tp.shoot("ender_pearl", 2.5, 2.5, 2.5, 1, 0, 0.6, thrower.id());
        ticks(tp, 60);
        assertTrue(thrower.x() > 6.0, "엔더 진주가 떨어진 곳으로 던진 엔티티가 옮겨진다: " + thrower.x());
        assertThrows(IllegalArgumentException.class, () -> tp.shoot("cow", 1, 1, 1, 1, 0, 1, 0), "투사체가 아니다");
    }

    @Test
    void dispensersShootSnowballsAndFireCharges() {
        McvWorld w = floor(12, 4, 3);
        w.setRedstone(true);
        w.setBlock(2, 1, 1, b("dispenser[facing=east]"));
        w.setItems(2, 1, 1, List.of(Map.entry("fire_charge", 1)));
        w.setBlock(2, 2, 1, b("redstone_block"));
        ticks(w, 8);
        boolean fireball = false;
        for (McvEntity e : w.entities()) fireball |= e.type().equals("minecraft:small_fireball");
        assertTrue(fireball, "화염구 아이템은 작은 화염구로 날아간다");
        assertTrue(w.itemsAt(2, 1, 1).isEmpty());
    }

    // ---- 휘두르기 ----

    @Test
    void swingRunsForSixTicksAndAttacksTriggerIt() {
        McvWorld w = floor(12, 4, 12);
        McvEntity zombie = w.spawnEntity(3.5, 1, 3.5, "zombie"), villager = w.spawnEntity(5.5, 1, 3.5, "villager");
        assertEquals(-1, zombie.swingProgress(w.tickCount(), 0f), 0);
        w.swingEntity(zombie.id(), false);
        assertEquals(0.0, zombie.swingProgress(w.tickCount(), 0f), 1e-9);
        ticks(w, 3);
        assertEquals(0.5, zombie.swingProgress(w.tickCount(), 0f), 1e-9, "6틱에 걸쳐 진행한다");
        ticks(w, 4);
        assertEquals(-1, zombie.swingProgress(w.tickCount(), 0f), 0, "끝나면 멈춘다");
        w.swingEntity(zombie.id(), true);
        assertTrue(zombie.swingOffHand());

        w.entityAttack(zombie.id(), villager.id(), 6, 1.6);
        boolean swung = false;
        for (int i = 0; i < 80; i++) {
            ticks(w, 1);
            swung |= zombie.swingProgress(w.tickCount(), 0f) >= 0 && villager.hurting(w.tickCount());
        }
        assertTrue(swung, "때릴 때 팔을 휘두른다");
        assertFalse(villager.deadFor(w.tickCount()) >= 0, "체력을 안 준 엔티티는 죽지 않는다");
    }
}
