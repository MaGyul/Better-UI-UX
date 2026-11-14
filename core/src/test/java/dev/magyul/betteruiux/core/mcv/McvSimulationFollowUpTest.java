package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 관측기, 비교기, 피스톤이 엔티티를 미는 것, 묘목·잎, 유체를 막는 블록, 포인터 이벤트용 화면 → 월드 변환과 카메라 조작 설정. */
class McvSimulationFollowUpTest {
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

    private static String prop(McvWorld w, int x, int y, int z, String key) { return w.getBlock(x, y, z).state().get(key); }

    private static int power(McvWorld w, int x, int y, int z) { return Integer.parseInt(w.getBlock(x, y, z).state().getOrDefault("power", "0")); }

    // ---- 레드스톤 ----

    @Test
    void observerPulsesWhenTheBlockItFacesChanges() {
        McvWorld w = floor(8, 4, 3);
        w.setRedstone(true);
        w.setBlock(3, 1, 1, b("observer[facing=west]"));               // (2,1,1) 을 바라보고 동쪽(뒤)으로 낸다
        w.setBlock(4, 1, 1, b("redstone_wire"));
        ticks(w, 6);
        assertEquals(0, power(w, 4, 1, 1));
        w.setBlock(2, 1, 1, b("stone"));                               // 바라보는 칸이 바뀐다
        ticks(w, 1);
        assertEquals(0, power(w, 4, 1, 1), "2틱이 지나기 전");
        ticks(w, 2);
        assertEquals("true", prop(w, 3, 1, 1, "powered"));
        assertEquals(15, power(w, 4, 1, 1), "뒤쪽으로 신호를 낸다");
        ticks(w, 3);
        assertEquals("false", prop(w, 3, 1, 1, "powered"), "2틱짜리 신호");
        assertEquals(0, power(w, 4, 1, 1));
        w.setBlock(3, 2, 1, b("stone"));                               // 바라보지 않는 칸의 변화는 무시
        ticks(w, 6);
        assertEquals("false", prop(w, 3, 1, 1, "powered"));
    }

    @Test
    void comparatorKeepsStrengthAndComparesOrSubtractsTheSideInput() {
        McvWorld w = floor(12, 4, 6);
        w.setRedstone(true);
        // 뒤 입력: 레드스톤 블록에서 3칸 떨어진 가루(세기 13) → 비교기 → 앞의 가루
        w.setBlock(0, 1, 2, b("redstone_block"));
        w.fill(1, 1, 2, 3, 1, 2, b("redstone_wire"));
        w.setBlock(4, 1, 2, b("comparator[facing=west]"));
        w.setBlock(5, 1, 2, b("redstone_wire"));
        ticks(w, 6);
        assertEquals(13, power(w, 3, 1, 2));
        assertEquals("true", prop(w, 4, 1, 2, "powered"));
        assertEquals(13, power(w, 5, 1, 2), "리피터와 달리 받은 세기를 그대로 낸다");

        // 옆 입력(세기 15): compare 는 뒤 < 옆이라 꺼지고, subtract 는 max(13 − 15, 0) = 0
        w.setBlock(4, 1, 3, b("redstone_block"));
        ticks(w, 6);
        assertEquals(0, power(w, 5, 1, 2), "옆이 더 세면 꺼진다");
        w.setBlock(4, 1, 3, McvBlock.AIR);
        w.setBlock(4, 1, 5, b("redstone_block"));                       // 옆 입력을 세기 14 로: (4,1,4) 의 가루
        w.setBlock(4, 1, 4, b("redstone_wire"));
        w.setBlock(4, 1, 3, b("redstone_wire"));                        // 세기 14 → (4,1,3) 은 14
        ticks(w, 6);
        assertEquals(14, power(w, 4, 1, 3));
        assertEquals(0, power(w, 5, 1, 2), "compare: 13 < 14");
        assertTrue(w.interact(4, 1, 2));
        assertEquals("subtract", prop(w, 4, 1, 2, "mode"));
        w.setBlock(4, 1, 5, McvBlock.AIR);                              // 옆 입력을 없앤다 → subtract: 13 − 0
        ticks(w, 6);
        assertEquals(13, power(w, 5, 1, 2));
        w.fill(1, 1, 2, 3, 1, 2, McvBlock.AIR);                         // 뒤 입력을 15 로(레드스톤 블록을 바로 뒤에)
        w.setBlock(3, 1, 2, b("redstone_block"));
        w.setBlock(4, 1, 5, b("redstone_block"));                       // 옆 14
        ticks(w, 8);
        assertEquals(1, power(w, 5, 1, 2), "subtract: 15 − 14");
    }

    @Test
    void pistonsCarryEntitiesAlong() {
        McvWorld w = floor(8, 6, 3);
        w.setRedstone(true);
        w.setBlock(1, 1, 1, b("piston[facing=east]"));
        w.setBlock(2, 1, 1, b("stone"));
        McvEntity inFront = w.spawnEntity(3.5, 1, 1.5, "cow");          // 밀리는 블록 앞에 서 있다
        w.setBlock(5, 1, 1, b("piston[facing=up]"));
        w.setBlock(5, 2, 1, b("stone"));
        McvEntity onTop = w.spawnEntity(5.5, 3, 1.5, "pig");            // 위로 밀리는 블록 위에 서 있다
        McvEntity away = w.spawnEntity(7.5, 1, 1.5, "sheep");
        w.setBlock(1, 2, 1, b("redstone_block"));
        w.setBlock(5, 1, 0, b("redstone_block"));
        ticks(w, 5);
        assertEquals("minecraft:stone", w.getBlock(3, 1, 1).id());
        assertEquals(4.5, inFront.x(), 1e-9, "밀린 블록 앞의 엔티티도 한 칸 밀린다");
        assertEquals("minecraft:stone", w.getBlock(5, 3, 1).id());
        assertEquals(4.0, onTop.y(), 1e-9, "위로 밀린 블록 위의 엔티티가 함께 올라간다");
        assertEquals(7.5, away.x(), 1e-9);
    }

    @Test
    void slimeBlocksDragTheirNeighboursAndHoneyDoesNotStickToSlime() {
        McvWorld w = floor(10, 6, 5);
        w.setRedstone(true);
        w.setBlock(1, 3, 2, b("sticky_piston[facing=east]"));
        w.setBlock(2, 3, 2, b("slime_block"));
        w.setBlock(2, 4, 2, b("gold_block"));                           // 슬라임 위: 함께 끌려간다
        w.setBlock(2, 3, 3, b("honey_block"));                          // 슬라임 옆의 꿀: 붙지 않는다
        w.setBlock(2, 3, 1, b("obsidian"));                             // 슬라임 옆의 흑요석: 붙어도 못 움직인다(남는다)
        w.setBlock(1, 3, 3, b("lever[face=floor,facing=north]"));
        ticks(w, 2);
        w.interact(1, 3, 3);
        ticks(w, 4);
        assertEquals("minecraft:slime_block", w.getBlock(3, 3, 2).id());
        assertEquals("minecraft:gold_block", w.getBlock(3, 4, 2).id(), "슬라임에 붙은 블록이 함께 밀린다");
        assertEquals("minecraft:honey_block", w.getBlock(2, 3, 3).id(), "꿀은 슬라임에 붙지 않는다");
        assertEquals("minecraft:obsidian", w.getBlock(2, 3, 1).id());
        w.interact(1, 3, 3);
        ticks(w, 4);
        assertEquals("minecraft:slime_block", w.getBlock(2, 3, 2).id(), "끈끈이 피스톤이 슬라임을 끌어온다");
        assertEquals("minecraft:gold_block", w.getBlock(2, 4, 2).id(), "붙은 블록도 함께 돌아온다");
        assertEquals("minecraft:air", w.getBlock(3, 4, 2).id());
    }

    @Test
    void pistonsAreAlsoPoweredThroughTheBlockAbove() {
        McvWorld w = floor(8, 6, 3);
        w.setRedstone(true);
        w.setBlock(2, 1, 1, b("piston[facing=east]"));
        w.setBlock(3, 1, 1, b("stone"));
        w.setBlock(2, 3, 1, b("redstone_block"));                       // 피스톤 두 칸 위: 바로 위 칸(공기)이 신호를 받는다
        ticks(w, 5);
        assertEquals("true", prop(w, 2, 1, 1, "extended"), "준연결(QC): 바로 위 칸이 받는 신호로도 뻗는다");
        assertEquals("minecraft:stone", w.getBlock(4, 1, 1).id());
    }

    @Test
    void perViewerSunOverridesTheWorldSun() {
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":4,\"y\":4,\"z\":4}");
        McvWorld w = h.world(1);
        h.attach(w, "#a");
        h.viewer("a").show(w);
        assertTrue(h.invoke("{\"cmd\":\"camera\",\"world\":1,\"viewer\":\"#a\",\"op\":\"setSun\",\"args\":[0,3,0]}").contains("\"ok\":true"));
        assertArrayEquals(new double[] {0, 1, 0}, h.viewer("a").camera().sun(), 1e-12);
        assertNull(w.sun(), "월드의 태양은 그대로");
        assertNull(h.viewer("b").camera().sun(), "다른 뷰어에는 없다");
        assertTrue(h.invoke("{\"cmd\":\"camera\",\"world\":1,\"viewer\":\"#a\",\"op\":\"setSun\",\"args\":[0,0,0]}").contains("\"ok\":false"));
        assertTrue(h.invoke("{\"cmd\":\"camera\",\"world\":1,\"viewer\":\"#a\",\"op\":\"clearSun\",\"args\":[]}").contains("\"ok\":true"));
        assertNull(h.viewer("a").camera().sun());
    }

    // ---- 블록 틱 ----

    @Test
    void fireBurnsWoodSpreadsAndDiesWithoutFuelOrInWater() {
        McvWorld w = floor(9, 8, 9);
        w.fill(2, 1, 2, 6, 3, 6, b("oak_planks"));                       // 나무 더미
        w.setSimulationSeed(4);
        w.setRandomTickSpeed(0);
        w.setBlockTicks(true);
        w.setBlock(4, 4, 4, b("fire"));
        int planksBefore = 5 * 3 * 5;
        ticks(w, 3000);
        int[] count = new int[2];
        w.forEachBlock((x, y, z, bl) -> {
            if (bl.id().equals("minecraft:oak_planks")) count[0]++;
            if (bl.id().equals("minecraft:fire")) count[1]++;
        });
        assertTrue(count[0] < planksBefore - 20, "나무가 타 없어진다: 남은 판자 " + count[0]);
        ticks(w, 12000);
        int[] after = new int[2];
        w.forEachBlock((x, y, z, bl) -> {
            if (bl.id().equals("minecraft:oak_planks")) after[0]++;
            if (bl.id().equals("minecraft:fire")) after[1]++;
        });
        assertTrue(after[0] <= count[0], "계속 탄다");
        assertEquals("minecraft:stone", w.getBlock(4, 0, 4).id(), "돌은 타지 않는다");

        McvWorld bare = floor(5, 4, 5);                                  // 탈 것이 없는 돌 위의 불: 곧 꺼진다
        bare.setRandomTickSpeed(0);
        bare.setBlockTicks(true);
        bare.setBlock(2, 1, 2, b("fire"));
        ticks(bare, 3000);                                              // 타지 않는 바닥 위에서는 나이가 차야 꺼진다(바닐라와 같다)
        assertEquals("minecraft:air", bare.getBlock(2, 1, 2).id(), "탈 것이 없으면 꺼진다");

        McvWorld wet = floor(5, 4, 5);
        wet.fill(0, 1, 0, 4, 1, 4, b("oak_planks"));
        wet.setRandomTickSpeed(0);
        wet.setBlockTicks(true);
        wet.setBlock(2, 2, 2, b("fire"));
        wet.setBlock(3, 2, 2, b("water"));
        ticks(wet, 60);
        assertEquals("minecraft:air", wet.getBlock(2, 2, 2).id(), "물에 닿으면 꺼진다");
        assertNull(McvBlockTicks.flammable(b("stone")));
        assertNotNull(McvBlockTicks.flammable(b("oak_stairs")));
        assertNull(McvBlockTicks.flammable(b("stone_stairs")), "돌 계단은 타지 않는다");
    }

    @Test
    void spruceSaplingsGrowIntoConicalTrees() {
        McvWorld w = floor(9, 14, 9);
        w.fill(0, 0, 0, 8, 0, 8, b("dirt"));
        w.setBlock(4, 1, 4, b("spruce_sapling"));
        w.setSimulationSeed(2);
        w.setRandomTickSpeed(3000);
        w.setBlockTicks(true);
        ticks(w, 300);
        assertEquals("minecraft:spruce_log", w.getBlock(4, 1, 4).id());
        int top = 1;
        while (w.getBlock(4, top + 1, 4).id().equals("minecraft:spruce_log")) top++;
        assertTrue(top >= 6, "가문비는 키가 크다: " + top);
        assertEquals("minecraft:spruce_leaves", w.getBlock(4, top + 1, 4).id(), "꼭대기에 잎 한 칸");
        assertEquals("minecraft:air", w.getBlock(6, top, 4).id(), "꼭대기 층은 좁다");
        assertEquals("minecraft:spruce_leaves", w.getBlock(6, top - 1, 4).id(), "그 아래 층은 넓다");
    }

    @Test
    void saplingsGrowIntoTreesAndLooseLeavesDecay() {
        McvWorld w = floor(9, 12, 9);
        w.fill(0, 0, 0, 8, 0, 8, b("dirt"));
        w.setBlock(4, 1, 4, b("oak_sapling"));
        w.setBlock(0, 3, 0, b("birch_leaves"));                          // 통나무 없는 잎: 썩는다
        w.setBlock(8, 3, 8, b("birch_leaves[persistent=true]"));          // 사람이 놓은 잎: 남는다
        w.setSimulationSeed(5);
        w.setRandomTickSpeed(3000);
        w.setBlockTicks(true);
        ticks(w, 300);
        assertEquals("minecraft:oak_log", w.getBlock(4, 1, 4).id(), "묘목이 나무가 된다");
        assertEquals("minecraft:oak_log", w.getBlock(4, 4, 4).id());
        int[] leaves = {0};
        w.forEachBlock((x, y, z, bl) -> {
            if (bl.id().equals("minecraft:oak_leaves")) leaves[0]++;
        });
        assertTrue(leaves[0] > 20, "잎이 달린다: " + leaves[0]);
        assertEquals("minecraft:air", w.getBlock(0, 3, 0).id(), "통나무에서 떨어진 잎은 썩는다");
        assertEquals("minecraft:birch_leaves", w.getBlock(8, 3, 8).id(), "persistent 잎은 남는다");
        ticks(w, 300);
        int[] after = {0};
        w.forEachBlock((x, y, z, bl) -> {
            if (bl.id().equals("minecraft:oak_leaves")) after[0]++;
        });
        assertEquals(leaves[0], after[0], "나무에 달린 잎은 썩지 않는다");
    }

    // ---- 유체 ----

    @Test
    void signsAndDoorsHoldWaterBackEvenWithoutCollision() {
        McvWorld w = floor(9, 3, 3);
        w.setCollisionShapes(bl -> bl.id().contains("sign") || bl.id().contains("poppy") ? new double[0][] : new double[][] {{0, 0, 0, 1, 1, 1}});
        w.setBlock(5, 1, 1, b("oak_sign"));
        w.setBlock(3, 1, 1, b("poppy"));
        w.setBlock(4, 1, 1, b("water"));
        w.setFluidFlow(true);
        ticks(w, 20);
        assertEquals("minecraft:oak_sign", w.getBlock(5, 1, 1).id(), "표지판은 물을 막는다");
        assertEquals("minecraft:water", w.getBlock(3, 1, 1).id(), "꽃은 쓸려 나간다");
    }

    // ---- 포인터 이벤트: 화면 → 월드, 카메라 조작 설정 ----

    @Test
    void planePointFindsTheWorldPositionUnderAScreenPoint() {
        McvWorld w = floor(16, 4, 16);
        McvViewer v = new McvViewer("v");
        v.show(w);
        v.setViewport(new McvViewer.Viewport(0, 0, 400, 300, 12));
        for (McvCamera.Projection p : McvCamera.Projection.values()) {
            v.camera().setProjection(p);
            double[] screen = McvView.project(w, v, 5.25, 1, 9.75);
            assertNotNull(screen);
            double[] back = McvView.planePoint(w, v, screen[0], screen[1], 1);
            assertNotNull(back);
            assertArrayEquals(new double[] {5.25, 1, 9.75}, back, 1e-6, "화면에 투영한 점을 같은 높이의 평면에서 되찾는다(" + p + ")");
        }
        v.camera().setProjection(McvCamera.Projection.ORTHO);
        v.camera().setPitch(0);                                         // 수평으로 보면 수평면과 만나지 않는다
        assertNull(McvView.planePoint(w, v, 200, 150, 1));
        assertNull(McvView.planePoint(w, new McvViewer("unpainted"), 200, 150, 1), "아직 그려지지 않은 뷰어");
    }

    @Test
    void controlsSetBeforeTheViewerAppearsAreInherited() {
        McvWorld w = floor(8, 4, 8);
        w.camera().setControls(McvCamera.Controls.BACKGROUND);          // onInit 에서: 아직 뷰어가 이 월드를 보여 주기 전
        w.camera().setWheelZoom(false);
        McvViewer v = new McvViewer("v");
        v.show(w);
        assertEquals(McvCamera.Controls.BACKGROUND, v.camera().controls(), "뷰어의 카메라가 이어받는다");
        assertTrue(!v.camera().wheelZoom());
    }

    @Test
    void cameraControlsAndPickAreHostCommands() {
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":8,\"y\":4,\"z\":8}");
        McvWorld w = h.world(1);
        h.attach(w, "#v");
        McvViewer v = h.viewer("v");
        v.show(w);
        v.setViewport(new McvViewer.Viewport(0, 0, 200, 200, 10));
        assertEquals(McvCamera.Controls.ORBIT, v.camera().controls(), "기본은 드래그로 회전");
        assertTrue(h.invoke("{\"cmd\":\"camera\",\"world\":1,\"op\":\"setControls\",\"args\":[\"background\"]}").contains("\"ok\":true"));
        assertEquals(McvCamera.Controls.BACKGROUND, v.camera().controls());
        assertTrue(h.invoke("{\"cmd\":\"camera\",\"world\":1,\"op\":\"setControls\",\"args\":[\"spin\"]}").contains("\"ok\":false"));
        assertTrue(h.invoke("{\"cmd\":\"camera\",\"world\":1,\"op\":\"setWheelZoom\",\"args\":[false]}").contains("\"ok\":true"));
        assertTrue(!v.camera().wheelZoom());
        String got = h.invoke("{\"cmd\":\"camera\",\"world\":1,\"op\":\"get\",\"args\":[]}");
        assertTrue(got.contains("\"controls\":\"background\"") && got.contains("\"wheelZoom\":false"), got);
        double[] screen = McvView.project(w, v, 2.5, 0, 6.5);
        String pick = h.invoke("{\"cmd\":\"pick\",\"world\":1,\"x\":" + screen[0] + ",\"y\":" + screen[1] + ",\"planeY\":0}");
        assertTrue(pick.contains("\"ok\":true") && pick.contains("\"y\":0"), pick);
        assertTrue(h.invoke("{\"cmd\":\"ray\",\"world\":1,\"x\":100,\"y\":100}").contains("\"dx\""));
    }
}
