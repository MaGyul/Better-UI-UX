package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 보관함(아이템), 호퍼·드로퍼, 보관함을 읽는 비교기, 블록 이동 애니메이션, 문을 여는 길찾기. */
class McvContainersTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld floor(int x, int y, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, y, z);
        w.advance(0, 5);
        w.fill(0, 0, 0, x - 1, 0, z - 1, b("stone"));
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    private static int count(McvWorld w, int x, int y, int z) {
        int n = 0;
        for (Map.Entry<String, Integer> s : w.itemsAt(x, y, z)) n += s.getValue();
        return n;
    }

    private static int power(McvWorld w, int x, int y, int z) { return Integer.parseInt(w.getBlock(x, y, z).state().getOrDefault("power", "0")); }

    @Test
    void itemsStackUpToSixtyFourAndOnlyContainersHoldThem() {
        McvWorld w = floor(6, 4, 3);
        w.setBlock(1, 1, 1, b("chest"));
        assertEquals(100, w.addItem(1, 1, 1, "diamond", 100));
        assertEquals(List.of(Map.entry("minecraft:diamond", 64), Map.entry("minecraft:diamond", 36)), w.itemsAt(1, 1, 1));
        assertEquals(25 * 64, w.addItem(1, 1, 1, "stone", 27 * 64), "가득 차면 들어간 만큼만(다이아몬드가 두 칸을 쓴다)");
        assertEquals(0, w.addItem(1, 1, 1, "stone", 1));
        w.setItems(1, 1, 1, List.of(Map.entry("apple", 3)));
        assertEquals(List.of(Map.entry("minecraft:apple", 3)), w.itemsAt(1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> w.addItem(2, 1, 1, "apple", 1), "보관함이 아니다");
        assertThrows(IllegalArgumentException.class, () -> w.setItems(1, 1, 1, List.of(Map.entry("apple", 65))));
        assertThrows(IllegalArgumentException.class, () -> w.setItems(1, 1, 1, List.of(Map.entry("Bad Id", 1))));
        w.setBlock(3, 1, 1, b("hopper"));
        assertThrows(IllegalArgumentException.class, () -> w.setItems(3, 1, 1, List.of(Map.entry("a", 1), Map.entry("b", 1), Map.entry("c", 1),
                Map.entry("d", 1), Map.entry("e", 1), Map.entry("f", 1))), "호퍼는 5칸");
        w.setBlock(1, 1, 1, b("stone"));                               // 보관함을 없애면 내용물도 사라진다
        w.setBlock(1, 1, 1, b("chest"));
        assertTrue(w.itemsAt(1, 1, 1).isEmpty());
        assertEquals(-1, w.containerSignal(2, 1, 1));
        assertEquals(0, w.containerSignal(1, 1, 1));
    }

    @Test
    void comparatorReadsHowFullAContainerIs() {
        McvWorld w = floor(8, 4, 3);
        w.setRedstone(true);
        w.setBlock(1, 1, 1, b("chest"));
        w.setBlock(2, 1, 1, b("comparator[facing=west]"));
        w.setBlock(3, 1, 1, b("redstone_wire"));
        ticks(w, 6);
        assertEquals(0, power(w, 3, 1, 1), "빈 상자");
        w.addItem(1, 1, 1, "stone", 1);
        ticks(w, 6);
        assertEquals(1, power(w, 3, 1, 1), "하나라도 들어 있으면 1");
        w.addItem(1, 1, 1, "stone", 27 * 32);                           // 절반쯤
        ticks(w, 6);
        assertEquals(8, power(w, 3, 1, 1), "1 + 절반 × 14");
        w.addItem(1, 1, 1, "stone", 27 * 64);                           // 가득
        ticks(w, 6);
        assertEquals(15, power(w, 3, 1, 1));
        w.setItems(1, 1, 1, List.of());
        ticks(w, 6);
        assertEquals(0, power(w, 3, 1, 1), "비우면 꺼진다");
    }

    @Test
    void hoppersMoveOneItemEveryEightTicksAndStopWhenPowered() {
        McvWorld w = floor(6, 6, 3);
        w.setRedstone(true);
        w.setBlock(2, 3, 1, b("chest"));                                // 위 상자
        w.setBlock(2, 2, 1, b("hopper[facing=down]"));
        w.setBlock(2, 1, 1, b("barrel"));                               // 아래 통
        w.addItem(2, 3, 1, "wheat", 10);
        ticks(w, 40);
        int moved = count(w, 2, 1, 1);
        assertTrue(moved >= 3 && moved <= 5, "8틱에 하나씩 내려온다: " + moved);
        assertEquals(10, count(w, 2, 3, 1) + count(w, 2, 2, 1) + count(w, 2, 1, 1), "아이템은 없어지지 않는다");
        w.setBlock(3, 2, 1, b("redstone_block"));                       // 호퍼에 신호: 멈춘다
        ticks(w, 2);
        int locked = count(w, 2, 1, 1), inChest = count(w, 2, 3, 1);
        ticks(w, 60);
        assertEquals(locked, count(w, 2, 1, 1), "신호를 받으면 옮기지 않는다");
        assertEquals(inChest, count(w, 2, 3, 1));
        w.setBlock(3, 2, 1, McvBlock.AIR);
        ticks(w, 200);
        assertEquals(10, count(w, 2, 1, 1), "풀리면 끝까지 옮긴다");

        McvWorld side = floor(6, 4, 3);                                  // 옆을 보는 호퍼
        side.setRedstone(true);
        side.setBlock(2, 1, 1, b("hopper[facing=east]"));
        side.setBlock(3, 1, 1, b("chest"));
        side.addItem(2, 1, 1, "apple", 2);
        ticks(side, 30);
        assertEquals(2, count(side, 3, 1, 1));
    }

    @Test
    void droppersPassOneItemPerPulse() {
        McvWorld w = floor(6, 4, 3);
        w.setRedstone(true);
        w.setBlock(2, 1, 1, b("dropper[facing=east]"));
        w.setBlock(3, 1, 1, b("chest"));
        w.setBlock(2, 1, 0, b("lever[face=floor,facing=north]"));
        w.addItem(2, 1, 1, "emerald", 3);
        ticks(w, 10);
        assertEquals(0, count(w, 3, 1, 1), "신호가 없으면 가만히 있는다");
        w.interact(2, 1, 0);
        ticks(w, 10);
        assertEquals(1, count(w, 3, 1, 1), "신호가 들어오는 순간 하나");
        ticks(w, 40);
        assertEquals(1, count(w, 3, 1, 1), "켜져 있는 동안 더 보내지 않는다");
        w.interact(2, 1, 0);
        ticks(w, 4);
        w.interact(2, 1, 0);
        ticks(w, 10);
        assertEquals(2, count(w, 3, 1, 1), "다시 켜면 하나 더");
        assertEquals(1, count(w, 2, 1, 1));
    }

    @Test
    void hostItemCommands() {
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":4,\"y\":4,\"z\":4}");
        h.invoke("{\"cmd\":\"setBlock\",\"world\":1,\"x\":1,\"y\":1,\"z\":1,\"block\":\"chest\"}");
        assertTrue(h.invoke("{\"cmd\":\"setItems\",\"world\":1,\"x\":1,\"y\":1,\"z\":1,\"items\":[{\"id\":\"apple\",\"count\":5},[\"stone\",2],\"stick\"]}").contains("\"ok\":true"));
        String got = h.invoke("{\"cmd\":\"getItems\",\"world\":1,\"x\":1,\"y\":1,\"z\":1}");
        assertTrue(got.contains("\"id\":\"minecraft:apple\",\"count\":5") && got.contains("minecraft:stone") && got.contains("minecraft:stick"), got);
        assertTrue(h.invoke("{\"cmd\":\"addItem\",\"world\":1,\"x\":1,\"y\":1,\"z\":1,\"id\":\"apple\",\"count\":3}").contains("\"value\":3"));
        assertTrue(h.invoke("{\"cmd\":\"addItem\",\"world\":1,\"x\":2,\"y\":1,\"z\":1,\"id\":\"apple\"}").contains("\"ok\":false"));
        assertTrue(h.invoke("{\"cmd\":\"setShadows\",\"world\":1}").contains("\"ok\":true"));
        assertTrue(h.world(1).shadows());
    }

    // ---- 블록 이동 애니메이션 ----

    @Test
    void movedBlocksSlideInFromWhereTheyCame() {
        McvWorld w = floor(6, 8, 3);
        w.setBlockTicks(true);
        w.setRandomTickSpeed(0);
        w.setBlock(1, 5, 1, b("sand"));
        assertFalse(w.hasMotions());
        ticks(w, 2);                                                    // 한 칸 떨어졌다: (1,4,1) 에 있고 위에서 내려오는 중
        assertTrue(w.hasMotions());
        double[] start = w.motionOffset(McvWorld.key(1, 4, 1), 0f), half = w.motionOffset(McvWorld.key(1, 4, 1), 1f);
        assertArrayEquals(new double[] {0, 1, 0}, start, 1e-9, "옮겨진 직후에는 원래 자리(한 칸 위)에 그린다");
        assertArrayEquals(new double[] {0, 0.5, 0}, half, 1e-9, "2틱에 걸쳐 내려온다");
        assertNull(w.motionOffset(McvWorld.key(3, 3, 1), 0f), "움직이지 않은 칸");
        ticks(w, 40);
        assertEquals("minecraft:sand", w.getBlock(1, 1, 1).id());
        assertFalse(w.hasMotions(), "다 내려오면 기록이 치워진다");

        McvWorld p = floor(8, 4, 3);
        p.setRedstone(true);
        p.setBlock(1, 1, 1, b("piston[facing=east]"));
        p.setBlock(2, 1, 1, b("stone"));
        p.setBlock(1, 2, 1, b("redstone_block"));
        ticks(p, 3);
        assertNotNull(p.motionOffset(McvWorld.key(3, 1, 1), 0f), "피스톤이 민 블록");
        assertEquals(-1.0, p.motionOffset(McvWorld.key(3, 1, 1), 0f)[0], 1e-9, "민 방향의 반대(원래 자리)에서 온다");
        assertNotNull(p.motionOffset(McvWorld.key(2, 1, 1), 0f), "피스톤 머리도");
    }

    // ---- 문을 여는 길찾기 ----

    @Test
    void pathsGoThroughWoodenDoorsOpeningAndClosingThemButNotIronDoors() {
        McvWorld w = floor(12, 5, 5);
        w.setCollisionShapes(bl -> bl.id().endsWith("_door") && "true".equals(bl.state().get("open")) ? new double[0][] : new double[][] {{0, 0, 0, 1, 1, 1}});
        w.fill(6, 1, 0, 6, 3, 4, b("stone"));                           // 벽
        w.setBlock(6, 1, 2, b("oak_door[half=lower,facing=east]"));     // 벽의 문
        w.setBlock(6, 2, 2, b("oak_door[half=upper,facing=east]"));
        McvEntity e = w.spawnEntity(2.5, 1, 2.5, "villager");
        assertTrue(w.pathEntityTo(e.id(), 10.5, 1, 2.5, 4), "나무 문은 지나갈 수 있는 길이다");
        boolean opened = false;
        for (int i = 0; i < 300 && e.navigating(); i++) {
            ticks(w, 1);
            opened |= "true".equals(w.getBlock(6, 1, 2).state().get("open"));
        }
        assertTrue(opened, "지나가는 동안 문이 열린다");
        assertEquals(10.5, e.x(), 0.2, "문을 지나 도착한다");
        ticks(w, 5);
        assertEquals("false", w.getBlock(6, 1, 2).state().get("open"), "지나간 뒤에는 닫는다");
        assertEquals("false", w.getBlock(6, 2, 2).state().get("open"));

        w.setBlock(6, 1, 2, b("iron_door[half=lower,facing=east]"));
        w.setBlock(6, 2, 2, b("iron_door[half=upper,facing=east]"));
        assertFalse(w.pathEntityTo(e.id(), 2.5, 1, 2.5, 4), "철문은 못 연다");
    }
}
