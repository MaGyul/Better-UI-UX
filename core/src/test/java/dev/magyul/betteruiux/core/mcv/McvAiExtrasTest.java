package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 사다리 오르내리기, 헤엄쳐 건너기, 양의 풀 뜯기, 번식. */
class McvAiExtrasTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    private McvWorld floor(int x, int y, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, y, z);
        w.advance(0, 5);
        w.fill(0, 0, 0, x - 1, 0, z - 1, b("stone"));
        // 진짜 게임처럼: 사다리·물은 막지 않고 나머지는 꽉 찬 블록
        w.setCollisionShapes(bl -> bl.id().endsWith("ladder") || bl.id().endsWith("short_grass") ? new double[0][] : new double[][] {{0, 0, 0, 1, 1, 1}});
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    @Test
    void laddersLeadUpAWallAndBackDown() {
        McvWorld w = floor(12, 10, 5);
        w.fill(6, 1, 0, 11, 4, 4, b("stone"));                          // 높이 4 의 단(윗면 y=5)
        assertFalse(w.pathEntityTo(w.spawnEntity(2.5, 1, 2.5, "villager").id(), 9.5, 5, 2.5, 4), "사다리가 없으면 올라갈 길이 없다");
        w.fill(5, 1, 2, 5, 4, 2, b("ladder[facing=west]"));             // 단 앞의 사다리
        McvEntity e = w.spawnEntity(2.5, 1, 2.5, "villager");
        assertTrue(w.pathEntityTo(e.id(), 9.5, 5, 2.5, 4), "사다리를 타고 올라가는 길");
        boolean climbed = false;
        for (int i = 0; i < 600 && e.navigating(); i++) {
            ticks(w, 1);
            climbed |= e.onLadder() && e.y() > 2.0;
        }
        assertTrue(climbed, "사다리에 매달려 올라간다");
        assertEquals(5.0, e.y(), 1e-6, "단 위에 올라섰다");
        assertEquals(9.5, e.x(), 0.2);
        assertTrue(w.pathEntityTo(e.id(), 2.5, 1, 2.5, 4));
        ticks(w, 600);
        assertEquals(1.0, e.y(), 1e-6, "다시 내려온다");
        assertEquals(2.5, e.x(), 0.2);
    }

    @Test
    void swimsAcrossWaterOnlyWhenThereIsNoWayOnLand() {
        McvWorld w = floor(14, 5, 5);
        w.fill(5, 0, 0, 8, 0, 4, b("water"));                           // 바닥에 파인 폭 4 의 물길(끝에서 끝까지: 돌아갈 땅이 없다)
        McvAi.Path p = McvAi.find(w, 2.5, 1, 2.5, 11.5, 1, 2.5, 0.6, 1.8, 32);
        assertNotNull(p, "헤엄쳐 건너는 길");
        McvEntity e = w.spawnEntity(2.5, 1, 2.5, "villager");
        assertTrue(w.pathEntityTo(e.id(), 11.5, 1, 2.5, 4));
        boolean swam = false;
        for (int i = 0; i < 900 && e.navigating(); i++) {
            ticks(w, 1);
            swam |= e.inFluid();
        }
        assertTrue(swam, "물에 들어가 헤엄친다");
        assertEquals(11.5, e.x(), 0.3, "건너편에 도착한다");
        assertEquals(1.0, e.y(), 1e-6, "둑 위로 올라섰다");

        McvWorld bridge = floor(14, 5, 5);
        bridge.fill(5, 0, 0, 8, 0, 3, b("water"));                      // z=4 에 땅이 남아 있다
        McvAi.Path land = McvAi.find(bridge, 2.5, 1, 2.5, 11.5, 1, 2.5, 0.6, 1.8, 32);
        assertNotNull(land);
        for (int i = 0; i < land.length(); i++) {
            assertFalse(land.xs[i] > 5 && land.xs[i] < 9 && land.zs[i] < 4, "땅으로 갈 수 있으면 물에 들어가지 않는다");
        }
    }

    @Test
    void sheepEatGrassWhileIdle() {
        McvWorld w = floor(7, 4, 7);
        w.fill(0, 0, 0, 6, 0, 6, b("grass_block"));
        McvEntity sheep = w.spawnEntity(3.5, 1, 3.5, "sheep");
        w.setEntityField(sheep.id(), "aiSeed", 4);
        w.setEntityField(sheep.id(), "aiRange", 2);
        w.setEntityField(sheep.id(), "ai", true);
        McvEntity cow = w.spawnEntity(1.5, 1, 1.5, "cow");
        w.setEntityField(cow.id(), "aiSeed", 4);
        w.setEntityField(cow.id(), "ai", true);
        ticks(w, 6000);
        int[] dirt = {0};
        w.forEachBlock((x, y, z, bl) -> {
            if (bl.id().equals("minecraft:dirt")) dirt[0]++;
        });
        assertTrue(dirt[0] > 0, "양이 뜯은 자리는 흙이 된다: " + dirt[0]);
        assertTrue(dirt[0] < 49, "한꺼번에 다 뜯지는 않는다");

        McvWorld off = floor(7, 4, 7);
        off.fill(0, 0, 0, 6, 0, 6, b("grass_block"));
        McvEntity fasting = off.spawnEntity(3.5, 1, 3.5, "sheep");
        off.setEntityField(fasting.id(), "aiSeed", 4);
        off.setEntityField(fasting.id(), "aiEat", false);
        off.setEntityField(fasting.id(), "ai", true);
        ticks(off, 6000);
        off.forEachBlock((x, y, z, bl) -> assertEquals("minecraft:grass_block", bl.id(), "aiEat=false 면 뜯지 않는다"));
    }

    @Test
    void breedingSpawnsABabyBetweenTwoOfTheSameKind() {
        McvWorld w = floor(8, 4, 8);
        McvEntity a = w.spawnEntity(2.5, 1, 2.5, "cow"), c = w.spawnEntity(4.5, 1, 2.5, "cow"), pig = w.spawnEntity(3.5, 1, 4.5, "pig");
        McvEntity far = w.spawnEntity(7.5, 1, 7.5, "cow");
        McvEntity baby = w.breedEntities(a.id(), c.id());
        assertEquals("minecraft:cow", baby.type());
        assertEquals(3.5, baby.x(), 1e-9, "둘 사이에 태어난다");
        assertEquals("{Age:-24000}", baby.pollPendingNbt(), "새끼로 태어난다");
        assertThrows(IllegalArgumentException.class, () -> w.breedEntities(a.id(), pig.id()), "다른 종류");
        assertThrows(IllegalArgumentException.class, () -> w.breedEntities(a.id(), far.id()), "너무 멀다");
        assertThrows(IllegalArgumentException.class, () -> w.breedEntities(a.id(), a.id()));
    }
}
