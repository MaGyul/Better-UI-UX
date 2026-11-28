package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** TNT 와 폭발, 아이템을 쓰는 디스펜서, 물에 잠긴 블록의 모양에 따른 새는 방향. */
class McvExplosivesTest {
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

    private static String id(McvWorld w, int x, int y, int z) { return w.getBlock(x, y, z).id(); }

    @Test
    void tntExplodesEightyTicksAfterBeingPoweredAndChains() {
        McvWorld w = floor(16, 8, 9);
        w.setRedstone(true);
        w.fill(0, 1, 0, 15, 2, 8, b("stone"));
        w.setBlock(4, 3, 4, b("tnt"));
        w.setBlock(7, 3, 4, b("tnt"));                                  // 첫 폭발 범위 안: 이어서 터진다
        w.setBlock(5, 2, 4, b("obsidian"));
        w.setBlock(4, 3, 3, b("lever[face=floor,facing=north]"));
        McvEntity cow = w.spawnEntity(4.5, 3, 6.5, "cow");
        w.setEntityField(cow.id(), "physics", true);
        ticks(w, 5);
        w.interact(4, 3, 3);
        ticks(w, 70);
        assertEquals("minecraft:tnt", id(w, 4, 3, 4), "80틱이 지나기 전");
        ticks(w, 15);
        assertEquals("minecraft:air", id(w, 4, 3, 4), "터졌다");
        assertEquals("minecraft:air", id(w, 4, 2, 4), "주변 블록이 없어진다");
        assertEquals("minecraft:air", id(w, 4, 1, 4));
        assertEquals("minecraft:obsidian", id(w, 5, 2, 4), "흑요석은 남는다");
        assertEquals("minecraft:stone", id(w, 12, 1, 4), "멀리 있는 블록은 그대로");
        assertTrue(cow.z() > 6.6 || cow.y() > 3.05, "가까운 엔티티가 튕겨 나간다: " + cow.z() + ", " + cow.y());
        assertEquals("minecraft:tnt", id(w, 7, 3, 4), "옆의 TNT 는 조금 뒤에");
        ticks(w, 40);
        assertEquals("minecraft:air", id(w, 7, 3, 4), "이어서 터진다");
        assertEquals("minecraft:air", id(w, 9, 2, 4));
    }

    @Test
    void scriptedExplosionWorksWithoutRedstoneAndLeavesFluids() {
        McvWorld w = floor(9, 6, 9);
        w.fill(0, 1, 0, 8, 2, 8, b("dirt"));
        w.setBlock(4, 2, 6, b("water"));
        w.explode(4, 2, 4, 3);
        assertEquals("minecraft:air", id(w, 4, 2, 4));
        assertEquals("minecraft:air", id(w, 5, 1, 4));
        assertEquals("minecraft:water", id(w, 4, 2, 6), "유체는 남는다");
        assertEquals("minecraft:dirt", id(w, 8, 1, 8));
        assertThrows(IllegalArgumentException.class, () -> w.explode(4, 2, 4, 0));
        assertThrows(IllegalArgumentException.class, () -> w.explode(99, 2, 4, 4));
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":5,\"y\":5,\"z\":5}");
        h.invoke("{\"cmd\":\"fill\",\"world\":1,\"x1\":0,\"y1\":0,\"z1\":0,\"x2\":4,\"y2\":2,\"z2\":4,\"block\":\"stone\"}");
        assertTrue(h.invoke("{\"cmd\":\"explode\",\"world\":1,\"x\":2,\"y\":2,\"z\":2}").contains("\"ok\":true"));
        assertEquals("minecraft:air", h.world(1).getBlock(2, 1, 2).id());
    }

    @Test
    void dispensersUseBucketsFlintAndTnt() {
        McvWorld w = floor(8, 5, 5);
        w.setRedstone(true);
        w.setBlock(2, 1, 2, b("dispenser[facing=east]"));
        w.setBlock(2, 1, 1, b("lever[face=floor,facing=north]"));
        w.setItems(2, 1, 2, List.of(Map.entry("water_bucket", 1)));
        ticks(w, 3);
        w.interact(2, 1, 1);
        ticks(w, 8);
        assertEquals("minecraft:water", id(w, 3, 1, 2), "물 양동이는 앞에 물을 붓는다");
        assertEquals(List.of(Map.entry("minecraft:bucket", 1)), w.itemsAt(2, 1, 2), "빈 양동이가 남는다");
        w.interact(2, 1, 1);
        ticks(w, 4);
        w.interact(2, 1, 1);
        ticks(w, 8);
        assertEquals("minecraft:air", id(w, 3, 1, 2), "빈 양동이는 앞의 물을 퍼 담는다");
        assertEquals(List.of(Map.entry("minecraft:water_bucket", 1)), w.itemsAt(2, 1, 2));

        w.setItems(2, 1, 2, List.of(Map.entry("flint_and_steel", 1)));
        w.setBlock(3, 1, 2, b("tnt"));
        w.interact(2, 1, 1);
        ticks(w, 4);
        w.interact(2, 1, 1);
        ticks(w, 8);
        assertEquals("minecraft:tnt", id(w, 3, 1, 2), "불이 붙었지만 아직");
        assertEquals(List.of(Map.entry("minecraft:flint_and_steel", 1)), w.itemsAt(2, 1, 2), "부싯돌은 없어지지 않는다");
        ticks(w, 90);
        assertEquals("minecraft:air", id(w, 3, 1, 2), "디스펜서가 붙인 불로 TNT 가 터진다");

        McvWorld plain = floor(8, 5, 5);                                 // 쓸 수 없는 아이템은 드로퍼처럼 넘긴다
        plain.setRedstone(true);
        plain.setBlock(2, 1, 2, b("dispenser[facing=east]"));
        plain.setBlock(3, 1, 2, b("chest"));
        plain.setBlock(2, 1, 1, b("redstone_block"));
        plain.setItems(2, 1, 2, List.of(Map.entry("apple", 2)));
        ticks(plain, 10);
        assertEquals(List.of(Map.entry("minecraft:apple", 1)), plain.itemsAt(3, 1, 2));
    }

    @Test
    void waterloggedBlocksOnlyLeakThroughTheirOpenFaces() {
        McvWorld w = floor(7, 6, 7);
        // 아래 반블록: 아랫면이 막혀 있다. 공중에 두면 옆으로만 새고 바로 아래로는 새지 않는다
        w.setCollisionShapes(bl -> bl.id().endsWith("_slab") ? new double[][] {{0, 0, 0, 1, 0.5, 1}}
                : bl.id().endsWith("glass") ? new double[][] {{0, 0, 0, 1, 1, 1}} : new double[][] {{0, 0, 0, 1, 1, 1}});
        w.setBlock(3, 3, 3, b("oak_slab[type=bottom,waterlogged=true]"));
        w.setFluidFlow(true);
        ticks(w, 12);
        assertEquals("minecraft:air", id(w, 3, 2, 3), "아랫면이 막힌 반블록은 아래로 새지 않는다");
        assertEquals("minecraft:water", id(w, 4, 3, 3), "옆으로는 샌다");

        McvWorld full = floor(7, 6, 7);                                  // 모든 면이 막힌 블록(꽉 찬 모양)은 어디로도 새지 않는다
        full.setCollisionShapes(bl -> new double[][] {{0, 0, 0, 1, 1, 1}});
        full.setBlock(3, 3, 3, b("glass[waterlogged=true]"));
        full.setFluidFlow(true);
        ticks(full, 30);
        assertEquals("minecraft:air", id(full, 4, 3, 3));
        assertEquals("minecraft:air", id(full, 3, 2, 3));
    }
}
