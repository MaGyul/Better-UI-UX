package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 수레의 방향, 레일의 자동 모양, 타기, 체력·죽음, 아이템 합치기, 화살. */
class McvFollowUp8Test {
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

    private static String shape(McvWorld w, int x, int y, int z) { return w.getBlock(x, y, z).state().get("shape"); }

    @Test
    void cartIsAlignedWithTheRailItRunsOn() {
        McvWorld w = floor(10, 6, 10);
        w.fill(1, 1, 1, 6, 1, 1, b("rail[shape=east_west]"));
        McvEntity east = w.spawnEntity(1.5, 1, 1.5, "minecart");
        w.setEntityVelocity(east.id(), 0.2, 0, 0);
        ticks(w, 5);
        // 수레 모델은 길이 방향이 x 축이다: 동서로 달릴 때 yaw 는 0(또는 180)이어야 레일과 나란하다(보통 엔티티처럼 −90 을 주면 가로로 놓인다)
        assertEquals(0f, east.yaw(), 1e-4f, "동쪽으로 달리는 수레");
        assertEquals(0f, east.pitch(), 1e-4f, "평지에서는 기울지 않는다");
        w.setEntityVelocity(east.id(), -0.2, 0, 0);
        ticks(w, 3);
        assertEquals(180f, Math.abs(east.yaw()), 1e-4f, "서쪽으로");

        w.fill(8, 1, 1, 8, 1, 6, b("rail[shape=north_south]"));
        McvEntity south = w.spawnEntity(8.5, 1, 1.5, "minecart");
        w.setEntityVelocity(south.id(), 0, 0, 0.2);
        ticks(w, 5);
        assertEquals(90f, south.yaw(), 1e-4f, "남쪽으로 달리는 수레");

        McvWorld slope = floor(10, 6, 3);
        slope.setBlock(1, 1, 1, b("rail[shape=east_west]"));
        slope.setBlock(2, 1, 1, b("rail[shape=ascending_east]"));
        slope.setBlock(3, 1, 1, b("stone"));
        slope.setBlock(3, 2, 1, b("rail[shape=ascending_east]"));
        slope.setBlock(4, 1, 1, b("stone"));
        slope.setBlock(4, 2, 1, b("stone"));
        slope.setBlock(4, 3, 1, b("rail[shape=east_west]"));
        McvEntity climber = slope.spawnEntity(1.5, 1, 1.5, "minecart");
        slope.setEntityVelocity(climber.id(), 0.25, 0, 0);
        ticks(slope, 6);
        assertTrue(climber.pitch() > 20f, "오르막에서는 앞이 들린다: " + climber.pitch());
    }

    @Test
    void railsWithoutAShapeFollowTheirNeighbours() {
        McvWorld w = floor(10, 6, 10);
        w.setBlock(2, 1, 2, b("rail"));
        assertEquals("north_south", shape(w, 2, 1, 2), "혼자면 남북");
        w.setBlock(3, 1, 2, b("rail"));
        assertEquals("east_west", shape(w, 2, 1, 2), "옆에 놓으면 그쪽으로 이어진다");
        assertEquals("east_west", shape(w, 3, 1, 2));
        w.setBlock(3, 1, 3, b("rail"));
        assertEquals("south_west", shape(w, 3, 1, 2), "직각으로 이어지면 굽는다");
        assertEquals("north_south", shape(w, 3, 1, 3));
        w.setBlock(3, 1, 4, b("stone"));
        w.setBlock(3, 2, 4, b("rail"));                                  // 한 칸 위
        assertEquals("ascending_south", shape(w, 3, 1, 3), "위의 레일로 이어지면 오르막");
        w.setBlock(3, 1, 3, McvBlock.AIR);                               // 가운데를 빼면 남은 레일이 다시 맞춰진다
        assertEquals("east_west", shape(w, 3, 1, 2));
        w.setBlock(6, 1, 6, b("rail[shape=north_south]"));               // 모양을 직접 준 레일은 건드리지 않는다
        w.setBlock(7, 1, 6, b("rail"));
        assertEquals("north_south", shape(w, 6, 1, 6));
        w.setBlock(5, 1, 8, b("powered_rail"));
        w.setBlock(6, 1, 8, b("powered_rail"));
        w.setBlock(6, 1, 9, b("rail"));
        assertEquals("east_west", shape(w, 6, 1, 8), "동력 레일은 굽지 않는다");

        McvEntity cart = w.spawnEntity(2.5, 1, 2.5, "minecart");          // 자동으로 이어진 레일 위를 달린다
        w.setBlock(3, 1, 3, b("rail"));
        w.setEntityVelocity(cart.id(), 0.3, 0, 0);
        ticks(w, 40);
        assertTrue(cart.z() > 3.0, "굽은 레일을 따라 남쪽으로 꺾었다: " + cart.x() + "," + cart.z());
    }

    @Test
    void ridersFollowTheirVehicle() {
        McvWorld w = floor(10, 4, 3);
        w.fill(1, 1, 1, 8, 1, 1, b("rail"));
        McvEntity cart = w.spawnEntity(1.5, 1, 1.5, "minecart"), rider = w.spawnEntity(5.5, 1, 1.5, "mannequin");
        w.rideEntity(rider.id(), cart.id());
        assertTrue(rider.riding());
        w.setEntityVelocity(cart.id(), 0.25, 0, 0);
        ticks(w, 20);
        assertEquals(cart.x(), rider.x(), 0.3, "수레를 따라간다");
        assertTrue(rider.x() > 4.0);
        assertEquals(-90f, rider.yaw(), 1e-3f, "가는 쪽(동)을 본다");
        w.rideEntity(rider.id(), 0);
        double x = rider.x();
        ticks(w, 10);
        assertEquals(x, rider.x(), 1e-9, "내리면 그 자리에 남는다");
        assertFalse(rider.riding());
        w.rideEntity(rider.id(), cart.id());
        w.removeEntity(cart.id());
        ticks(w, 2);
        assertFalse(rider.riding(), "탈것이 없어지면 내린다");
        assertThrows(IllegalArgumentException.class, () -> w.rideEntity(rider.id(), rider.id()));
    }

    @Test
    void entitiesWithHealthDieAndDisappear() {
        McvWorld w = floor(8, 4, 8);
        McvEntity cow = w.spawnEntity(3.5, 1, 3.5, "cow"), tough = w.spawnEntity(5.5, 1, 5.5, "cow");
        w.setEntityField(cow.id(), "health", 3);
        w.hurtEntity(cow.id(), 0, 2);
        assertEquals(1.0, ((Number) w.getEntityField(cow.id(), "health")).doubleValue(), 1e-9);
        assertEquals(-1, cow.deadFor(w.tickCount()));
        w.hurtEntity(cow.id(), 0, 2);
        assertEquals(0, cow.deadFor(w.tickCount()), "체력이 0 이하가 되면 죽는다");
        assertEquals(true, w.getEntityField(cow.id(), "dead"));
        ticks(w, 10);
        assertEquals(10, cow.deadFor(w.tickCount()), "쓰러지는 중");
        ticks(w, 15);
        assertThrows(IllegalArgumentException.class, () -> w.entity(cow.id()), "1초 뒤 사라진다");
        for (int i = 0; i < 50; i++) w.hurtEntity(tough.id(), 0, 5);      // health 를 안 준 엔티티는 죽지 않는다
        assertEquals(-1, tough.deadFor(w.tickCount()));

        McvEntity wolf = w.spawnEntity(1.5, 1, 1.5, "wolf"), sheep = w.spawnEntity(3.5, 1, 1.5, "sheep");   // 공격으로 쓰러뜨린다
        w.setEntityField(sheep.id(), "health", 2);
        w.setEntityField(wolf.id(), "attackDamage", 2);
        w.entityAttack(wolf.id(), sheep.id(), 6, 1.6);
        ticks(w, 100);
        assertThrows(IllegalArgumentException.class, () -> w.entity(sheep.id()), "공격받아 죽었다");
        assertFalse(wolf.moving(), "쓰러뜨리면 그만 쫓는다");
    }

    @Test
    void nearbyItemsOfTheSameKindMerge() {
        McvWorld w = floor(8, 4, 3);
        McvEntity a = w.dropItem(2.5, 1, 1.5, "apple", 5), same = w.dropItem(2.9, 1, 1.5, "apple", 7), other = w.dropItem(2.7, 1, 1.5, "stick", 1);
        McvEntity far = w.dropItem(6.5, 1, 1.5, "apple", 2);
        ticks(w, 25);
        assertEquals(12, ((Number) w.getEntityField(a.id(), "count")).intValue(), "가까운 같은 아이템은 합쳐진다");
        assertThrows(IllegalArgumentException.class, () -> w.entity(same.id()));
        assertEquals(1, ((Number) w.getEntityField(other.id(), "count")).intValue(), "다른 아이템은 그대로");
        assertEquals(2, ((Number) w.getEntityField(far.id(), "count")).intValue(), "멀리 있으면 그대로");
    }

    @Test
    void arrowsFlyStickAndHurt() {
        McvWorld w = floor(16, 6, 5);
        w.fill(12, 1, 0, 12, 4, 4, b("stone"));                          // 벽
        McvEntity arrow = w.shootArrow(2.5, 2, 2.5, 1, 0, 0.9, 0);
        ticks(w, 40);
        assertTrue(arrow.x() > 8 && arrow.x() < 12, "날아가다 벽이나 땅에 박힌다: " + arrow.x());
        double x = arrow.x();
        ticks(w, 20);
        assertEquals(x, arrow.x(), 1e-9, "박힌 뒤에는 그 자리에");

        McvEntity cow = w.spawnEntity(6.5, 1, 1.5, "cow");
        w.setEntityField(cow.id(), "health", 10);
        McvEntity shot = w.shootArrow(2.5, 1.8, 1.5, 1, 0, 0.9, 0);
        ticks(w, 15);
        assertEquals(8.0, ((Number) w.getEntityField(cow.id(), "health")).doubleValue(), 1e-9, "맞은 엔티티는 체력이 준다");
        assertThrows(IllegalArgumentException.class, () -> w.entity(shot.id()), "맞힌 화살은 사라진다");

        McvWorld d = floor(12, 4, 3);                                    // 디스펜서가 화살을 쏜다
        d.setRedstone(true);
        d.setBlock(2, 1, 1, b("dispenser[facing=east]"));
        d.setItems(2, 1, 1, List.of(Map.entry("arrow", 2)));
        d.setBlock(2, 2, 1, b("redstone_block"));
        ticks(d, 10);
        assertEquals(List.of(Map.entry("minecraft:arrow", 1)), d.itemsAt(2, 1, 1));
        boolean flying = false;
        for (McvEntity e : d.entities()) flying |= e.type().equals("minecraft:arrow") && e.x() > 3.5;
        assertTrue(flying, "화살 엔티티가 앞으로 날아간다");
        assertThrows(IllegalArgumentException.class, () -> d.shootArrow(1, 1, 1, 0, 0, 1, 0));
    }
}
