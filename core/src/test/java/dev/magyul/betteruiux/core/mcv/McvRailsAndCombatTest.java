package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 광산 수레와 레일, 피격·공격·먹이 따라가기, 떨어진 아이템과 호퍼, 마네킹의 관절 각도·장비 옵션. */
class McvRailsAndCombatTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld floor(int x, int y, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, y, z);
        w.advance(0, 5);
        w.fill(0, 0, 0, x - 1, 0, z - 1, b("stone"));
        w.setCollisionShapes(bl -> bl.id().endsWith("rail") ? new double[0][] : new double[][] {{0, 0, 0, 1, 1, 1}});
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    // ---- 레일 ----

    @Test
    void cartFollowsStraightCurvedAndSlopedRails() {
        McvWorld w = floor(12, 6, 8);
        w.fill(1, 1, 1, 5, 1, 1, b("rail[shape=east_west]"));
        w.setBlock(6, 1, 1, b("rail[shape=south_west]"));               // 동쪽으로 오다가 남쪽으로 꺾는다
        w.fill(6, 1, 2, 6, 1, 3, b("rail[shape=north_south]"));
        w.setBlock(6, 1, 4, b("stone"));
        w.setBlock(6, 1, 4, b("rail[shape=ascending_south]"));          // 남쪽으로 오르막
        w.setBlock(6, 1, 5, b("stone"));
        w.setBlock(6, 2, 5, b("rail[shape=north_south]"));              // 한 칸 위의 평지
        w.setBlock(6, 2, 6, b("rail[shape=north_south]"));
        McvEntity cart = w.spawnEntity(1.5, 1, 1.5, "minecart");
        w.setEntityVelocity(cart.id(), 0.3, 0, 0);
        ticks(w, 12);
        assertTrue(cart.x() > 3 && Math.abs(cart.z() - 1.5) < 1e-6, "곧은 레일을 따라 동쪽으로: " + cart.x() + "," + cart.z());
        assertTrue(cart.railSpeed() > 0.25 && cart.railSpeed() < 0.3, "평지에서는 아주 조금씩 느려진다: " + cart.railSpeed());
        ticks(w, 12);
        assertEquals(6.5, cart.x(), 1e-6, "굽은 레일에서 남쪽으로 꺾었다");
        assertTrue(cart.z() > 2.0, "남쪽으로 가는 중: " + cart.z());
        ticks(w, 40);
        assertTrue(cart.z() > 6.6 && cart.z() < 7.6, "빠르게 달리던 수레는 레일 끝에서 튀어나가 조금 미끄러지다 선다(탈선): " + cart.z());
        assertEquals(1.0, cart.y(), 1e-6, "높은 선로에서 벗어나면 바닥으로 떨어진다");
        assertEquals(0.0, cart.railSpeed(), 1e-9);
        double rest = cart.z();
        ticks(w, 20);
        assertEquals(rest, cart.z(), 1e-9, "멈춘 뒤에는 그 자리에");
    }

    @Test
    void poweredRailsBoostAndBrakeAndDetectorRailsSeeCarts() {
        McvWorld w = floor(14, 4, 3);
        w.setRedstone(true);
        w.fill(1, 1, 1, 12, 1, 1, b("rail[shape=east_west]"));
        w.setBlock(2, 1, 1, b("powered_rail[shape=east_west]"));
        w.setBlock(2, 1, 0, b("redstone_block"));                       // 동력 레일을 켠다
        w.setBlock(6, 1, 1, b("detector_rail[shape=east_west]"));
        w.setBlock(6, 1, 2, b("redstone_lamp"));
        w.setBlock(10, 1, 1, b("powered_rail[shape=east_west]"));       // 꺼진 동력 레일: 세운다
        ticks(w, 3);
        assertEquals("true", w.getBlock(2, 1, 1).state().get("powered"), "신호를 받은 동력 레일");
        McvEntity cart = w.spawnEntity(2.5, 1, 1.5, "minecart");
        w.setEntityVelocity(cart.id(), 0.05, 0, 0);
        boolean lamp = false;
        for (int i = 0; i < 120; i++) {
            ticks(w, 1);
            lamp |= "true".equals(w.getBlock(6, 1, 2).state().get("lit"));
        }
        assertTrue(lamp, "수레가 감지 레일을 지날 때 램프가 켜진다");
        assertEquals(10.5, cart.x(), 0.6, "꺼진 동력 레일에서 멈춘다: " + cart.x());
        assertEquals(0.0, cart.railSpeed(), 1e-9);
        ticks(w, 10);
        assertEquals("false", w.getBlock(6, 1, 1).state().get("powered"), "수레가 지나가면 감지 레일이 꺼진다");
    }

    @Test
    void cartOffRailsBehavesLikeAnyEntity() {
        McvWorld w = floor(8, 4, 3);
        McvEntity cart = w.spawnEntity(2.5, 1, 1.5, "minecart");
        w.setEntityVelocity(cart.id(), 0.1, 0, 0);
        ticks(w, 10);
        assertEquals(3.5, cart.x(), 1e-6, "레일이 없으면 보통의 이동");
        assertEquals(0.0, cart.railSpeed(), 0);
    }

    // ---- 피격 · 공격 · 먹이 ----

    @Test
    void hurtFlashesAndKnocksBackAndAttackersKeepHitting() {
        McvWorld w = floor(48, 4, 16);                             // 맞을 때마다 두세 칸씩 밀려나므로 넉넉한 바닥
        McvEntity victim = w.spawnEntity(8.5, 1, 8.5, "cow"), wolf = w.spawnEntity(3.5, 1, 8.5, "wolf");
        w.setEntityField(victim.id(), "physics", true);
        ticks(w, 3);
        assertFalse(victim.hurting(w.tickCount()));
        w.hurtEntity(victim.id(), wolf.id());
        assertTrue(victim.hurting(w.tickCount()), "맞으면 빨갛게 번쩍인다");
        ticks(w, 12);
        assertFalse(victim.hurting(w.tickCount()), "10틱 뒤에는 돌아온다");
        assertTrue(victim.x() > 8.6, "때린 쪽의 반대로 밀려난다: " + victim.x());

        w.entityAttack(wolf.id(), victim.id(), 6, 1.6);
        int hits = 0;
        boolean was = false;
        for (int i = 0; i < 300; i++) {
            ticks(w, 1);
            boolean now = victim.hurting(w.tickCount());
            if (now && !was) hits++;
            was = now;
        }
        assertTrue(hits >= 3, "쫓아가서 계속 때린다: " + hits);
        w.stopEntity(wolf.id());
        ticks(w, 15);
        was = victim.hurting(w.tickCount());
        ticks(w, 60);
        assertFalse(victim.hurting(w.tickCount()), "stop 하면 그만 때린다");
    }

    @Test
    void temptedAnimalsFollowOnlyWhileTheFoodIsHeld() {
        McvWorld w = floor(16, 4, 16);
        McvHost unused = new McvHost();
        McvEntity farmer = w.spawnEntity(12.5, 1, 8.5, "mannequin"), cow = w.spawnEntity(3.5, 1, 8.5, "cow");
        w.entityTempt(cow.id(), farmer.id(), "wheat", 4, 2.5);
        ticks(w, 100);
        assertEquals(3.5, cow.x(), 1e-6, "먹이를 들고 있지 않으면 가만히 있는다");
        McvMannequin.call(w, farmer, "setEquipment", List.of("mainhand", "wheat"));
        ticks(w, 200);
        assertTrue(Math.hypot(cow.x() - farmer.x(), cow.z() - farmer.z()) <= 3.0, "밀을 들면 따라온다: " + cow.x());
        McvMannequin.call(w, farmer, "setEquipment", List.of("mainhand", "stick"));
        w.moveEntity(farmer.id(), 3.5, 1, 3.5);
        double x = cow.x();
        ticks(w, 100);
        assertEquals(x, cow.x(), 1e-6, "다른 것을 들면 따라오지 않는다");
        assertThrows(IllegalArgumentException.class, () -> w.entityTempt(cow.id(), cow.id(), "wheat", 4, 2), "자기 자신");
        McvEntity pig = w.spawnEntity(1.5, 1, 1.5, "pig");
        assertThrows(IllegalArgumentException.class, () -> w.entityTempt(cow.id(), pig.id(), "wheat", 4, 2), "먹이를 드는 쪽은 마네킹");
    }

    // ---- 아이템 ----

    @Test
    void droppedItemsFallAndHoppersPickThemUp() {
        McvWorld w = floor(6, 8, 3);
        w.setRedstone(true);
        w.setBlock(2, 1, 1, b("hopper[facing=down]"));
        McvEntity item = w.dropItem(2.5, 5, 1.5, "diamond", 3);
        assertEquals("minecraft:item", item.type());
        assertEquals("{Item:{id:\"minecraft:diamond\",count:3}}", item.pollPendingNbt());
        ticks(w, 60);
        assertEquals(List.of(Map.entry("minecraft:diamond", 3)), w.itemsAt(2, 1, 1), "호퍼가 위에 떨어진 아이템을 줍는다");
        assertThrows(IllegalArgumentException.class, () -> w.entity(item.id()), "주운 아이템 엔티티는 없어진다");

        McvEntity loose = w.dropItem(4.5, 5, 1.5, "apple", 1);            // 호퍼가 없는 곳: 바닥에 남는다
        ticks(w, 60);
        assertEquals(1.0, loose.y(), 1e-6);
        assertThrows(IllegalArgumentException.class, () -> w.dropItem(1, 1, 1, "apple", 0));
    }

    @Test
    void droppersSpitItemsOutWhenNothingIsInFront() {
        McvWorld w = floor(8, 4, 3);
        w.setRedstone(true);
        w.setBlock(2, 1, 1, b("dropper[facing=east]"));
        w.setBlock(2, 1, 0, b("redstone_block"));
        w.setItems(2, 1, 1, List.of(Map.entry("emerald", 1)));
        ticks(w, 10);
        assertTrue(w.itemsAt(2, 1, 1).isEmpty());
        McvEntity spat = null;
        for (McvEntity e : w.entities()) if (e.type().equals("minecraft:item")) spat = e;
        assertTrue(spat != null && "minecraft:emerald".equals(spat.getField("item")), "뱉은 아이템이 엔티티로 나온다");
        assertTrue(spat.x() >= 3.0, "앞쪽으로 나온다: " + spat.x());
    }

    // ---- 마네킹 ----

    @Test
    void limbAnglesAndEquipmentOptionsAreStored() {
        McvWorld w = floor(4, 4, 4);
        McvEntity m = w.spawnEntity(1.5, 1, 1.5, "mannequin");
        Map<String, Object> s = m.mannequinState();
        McvMannequin.call(w, m, "setLimb", List.of("rightArm", -90.0, 0.0, 15.0));
        assertEquals(List.of(-90.0, 0.0, 15.0), s.get("limb.rightArm"));
        McvMannequin.call(w, m, "setLimb", List.of("left_leg", 30.0));
        assertEquals(List.of(30.0, 0.0, 0.0), s.get("limb.leftLeg"), "생략한 각도는 0, 이름은 대소문자·밑줄을 가리지 않는다");
        McvMannequin.call(w, m, "setLimb", java.util.Arrays.asList("rightArm", null));
        assertFalse(s.containsKey("limb.rightArm"), "각도를 안 주면 그 부위를 푼다");
        McvMannequin.call(w, m, "clearLimbs", List.of());
        assertFalse(s.containsKey("limb.leftLeg"));
        assertThrows(IllegalArgumentException.class, () -> McvMannequin.call(w, m, "setLimb", List.of("tail", 10.0)));

        McvMannequin.call(w, m, "setEquipment", List.of("chest", "leather_chestplate", Map.of("enchanted", true, "color", 0xFF3366)));
        assertEquals("minecraft:leather_chestplate", s.get("equip.chest"));
        assertEquals(true, s.get("equipGlint.chest"));
        assertEquals((double) 0xFF3366, s.get("equipColor.chest"));
        McvMannequin.call(w, m, "setEquipment", List.of("chest", "leather_chestplate"));
        assertFalse(s.containsKey("equipGlint.chest"), "옵션 없이 다시 주면 옵션이 지워진다");
        assertFalse(s.containsKey("equipColor.chest"));
    }
}
