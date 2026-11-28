package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class McvRedstoneTest {
    private static final long TICK = 50_000_000L;   // 20 틱/초

    private long clock;

    /** 돌 바닥(y=0) 위의 빈 월드. 부품은 y=1 에 놓는다. */
    private McvWorld floor(int x, int z) {
        clock = 0;
        McvWorld w = new McvWorld(x, 6, z);
        w.advance(0, 5);
        w.fill(0, 0, 0, x - 1, 0, z - 1, b("stone"));
        w.setRedstone(true);
        return w;
    }

    private void ticks(McvWorld w, int n) {
        for (int i = 0; i < n; i++) w.advance(clock += TICK, 5);
    }

    private static McvBlock b(String s) { return McvBlock.parse(s, null); }

    private static String prop(McvWorld w, int x, int y, int z, String key) { return w.getBlock(x, y, z).state().get(key); }

    private static int power(McvWorld w, int x, int y, int z) { return Integer.parseInt(w.getBlock(x, y, z).state().getOrDefault("power", "0")); }

    @Test
    void nothingHappensUntilRedstoneIsEnabled() {
        clock = 0;
        McvWorld w = new McvWorld(8, 4, 3);
        w.advance(0, 5);
        w.fill(0, 0, 0, 7, 0, 2, b("stone"));
        w.setBlock(0, 1, 1, b("redstone_block"));
        w.setBlock(1, 1, 1, b("redstone_wire"));
        ticks(w, 20);
        assertEquals(0, power(w, 1, 1, 1), "기본은 꺼져 있다(놓은 그대로)");
        w.setRedstone(true);
        ticks(w, 1);
        assertEquals(15, power(w, 1, 1, 1), "켜면 이미 놓인 회로부터 계산한다");
    }

    @Test
    void wireLosesOnePowerPerBlockAndShapesItself() {
        McvWorld w = floor(20, 3);
        w.setBlock(0, 1, 1, b("redstone_block"));
        w.fill(1, 1, 1, 18, 1, 1, b("redstone_wire"));
        ticks(w, 1);
        for (int i = 1; i <= 15; i++) assertEquals(16 - i, power(w, i, 1, 1), "x=" + i);
        assertEquals(0, power(w, 16, 1, 1), "열다섯 칸까지만 간다");
        assertEquals("side", prop(w, 5, 1, 1, "east"));
        assertEquals("side", prop(w, 5, 1, 1, "west"));
        assertEquals("none", prop(w, 5, 1, 1, "north"));
        w.setBlock(0, 1, 1, McvBlock.AIR);
        ticks(w, 1);
        assertEquals(0, power(w, 1, 1, 1), "전원을 치우면 꺼진다");
        assertEquals(0, power(w, 9, 1, 1));
        assertEquals(0, w.pendingSimulation(), "다 계산하면 멎는다");
    }

    @Test
    void wireClimbsAndDescendsOneBlockSteps() {
        McvWorld w = floor(8, 3);
        w.setBlock(0, 1, 1, b("redstone_block"));
        w.setBlock(1, 1, 1, b("redstone_wire"));
        w.setBlock(2, 1, 1, b("stone"));                               // 한 칸 높은 단
        w.setBlock(2, 2, 1, b("redstone_wire"));
        w.setBlock(3, 1, 1, b("redstone_wire"));                       // 다시 내려온다
        ticks(w, 1);
        assertEquals(15, power(w, 1, 1, 1));
        assertEquals(14, power(w, 2, 2, 1), "한 칸 위로 오른다");
        assertEquals(13, power(w, 3, 1, 1), "한 칸 아래로 내려온다");
        assertEquals("up", prop(w, 1, 1, 1, "east"), "오르는 쪽은 up 모양");
    }

    @Test
    void leverPowersTheBlockItSitsOnAndALampBehindIt() {
        McvWorld w = floor(6, 3);
        w.setBlock(2, 1, 1, b("stone"));
        w.setBlock(2, 2, 1, b("lever[face=floor,facing=north]"));       // 돌 위의 레버
        w.setBlock(3, 1, 1, b("redstone_lamp"));                        // 돌 옆의 램프
        ticks(w, 2);
        assertEquals("false", w.getBlock(3, 1, 1).state().getOrDefault("lit", "false"));
        assertTrue(w.interact(2, 2, 1));
        ticks(w, 1);
        assertEquals("true", prop(w, 3, 1, 1, "lit"), "레버가 켠 블록이 옆의 램프를 켠다");
        assertEquals(15, w.powerAt(3, 1, 1));
        assertTrue(w.interact(2, 2, 1));
        ticks(w, 3);
        assertEquals("true", prop(w, 3, 1, 1, "lit"), "램프는 4틱 뒤에 꺼진다");
        ticks(w, 2);
        assertEquals("false", prop(w, 3, 1, 1, "lit"));
    }

    @Test
    void wirePoweredBlocksDoNotPowerOtherWires() {
        McvWorld w = floor(8, 3);
        w.setBlock(0, 1, 1, b("redstone_block"));
        w.setBlock(1, 1, 1, b("redstone_wire"));
        w.setBlock(2, 1, 1, b("stone"));                               // 가루가 켜는 블록
        w.setBlock(3, 1, 1, b("redstone_wire"));                       // 그 뒤의 가루: 켜지지 않는다
        w.setBlock(2, 1, 0, b("redstone_lamp"));                       // 블록 옆의 램프: 켜진다
        ticks(w, 2);
        assertEquals(15, power(w, 1, 1, 1));
        assertEquals(0, power(w, 3, 1, 1), "가루가 켠 블록은 다른 가루를 켜지 않는다");
        assertEquals("true", prop(w, 2, 1, 0, "lit"), "하지만 램프는 켠다");
    }

    @Test
    void torchInvertsWithATwoTickDelay() {
        McvWorld w = floor(6, 3);
        w.setBlock(2, 1, 1, b("stone"));
        w.setBlock(2, 2, 1, b("redstone_torch"));                       // 돌 위의 횃불
        w.setBlock(1, 1, 1, b("lever[face=wall,facing=west]"));         // 돌의 서쪽 면에 붙은 레버
        w.setBlock(3, 2, 1, b("redstone_lamp"));                        // 횃불 옆의 램프
        ticks(w, 3);
        assertEquals("true", prop(w, 3, 2, 1, "lit"), "횃불은 처음에 켜져 있다");
        w.interact(1, 1, 1);
        ticks(w, 1);
        assertFalse("false".equals(prop(w, 2, 2, 1, "lit")), "2틱이 지나기 전에는 아직 켜져 있다");
        ticks(w, 2);
        assertEquals("false", prop(w, 2, 2, 1, "lit"), "받친 블록이 켜지면 횃불이 꺼진다");
        w.interact(1, 1, 1);
        ticks(w, 4);
        assertEquals("true", prop(w, 2, 2, 1, "lit"), "다시 꺼지면 횃불이 켜진다");
    }

    @Test
    void torchClockKeepsBlinkingWithoutFreezing() {
        McvWorld w = floor(5, 5);
        // 횃불 → 가루 → 받침 블록: 자기 자신을 끄는 고리(2틱마다 깜박인다)
        w.setBlock(2, 1, 2, b("stone"));
        w.setBlock(3, 1, 2, b("redstone_wall_torch[facing=east]"));
        w.setBlock(3, 1, 3, b("redstone_wire"));
        w.setBlock(2, 1, 3, b("redstone_wire"));
        w.setBlock(2, 2, 2, b("redstone_wire"));                        // 받침 블록 위로 올라가 그 블록을 켠다
        int flips = 0;
        String last = prop(w, 3, 1, 2, "lit");
        for (int i = 0; i < 60; i++) {
            ticks(w, 1);
            String lit = prop(w, 3, 1, 2, "lit");
            if (lit != null && !lit.equals(last)) flips++;
            last = lit;
        }
        assertTrue(flips >= 10, "횃불 시계가 계속 깜박인다: " + flips);
    }

    @Test
    void repeaterDelaysAndOnlyWorksOneWay() {
        McvWorld w = floor(8, 3);
        w.setBlock(1, 1, 1, b("lever[face=floor,facing=north]"));
        w.setBlock(2, 1, 1, b("repeater[facing=west,delay=3]"));        // 서쪽(레버)에서 받아 동쪽으로 낸다
        w.setBlock(3, 1, 1, b("redstone_wire"));
        w.setBlock(4, 1, 1, b("redstone_wire"));
        ticks(w, 2);
        w.interact(1, 1, 1);
        ticks(w, 5);
        assertEquals(0, power(w, 3, 1, 1), "지연 3 = 6틱이 지나기 전");
        ticks(w, 2);
        assertEquals("true", prop(w, 2, 1, 1, "powered"));
        assertEquals(15, power(w, 3, 1, 1), "리피터는 15 로 다시 내보낸다");
        assertEquals(14, power(w, 4, 1, 1));

        McvWorld back = floor(8, 3);                                    // 거꾸로 놓으면 통과하지 않는다
        back.setBlock(1, 1, 1, b("redstone_block"));
        back.setBlock(2, 1, 1, b("repeater[facing=east,delay=1]"));
        back.setBlock(3, 1, 1, b("redstone_wire"));
        ticks(back, 10);
        assertEquals(0, power(back, 3, 1, 1));
        assertTrue(back.interact(2, 1, 1));
        assertEquals("2", prop(back, 2, 1, 1, "delay"), "손으로 누르면 지연이 바뀐다");
    }

    @Test
    void buttonPulsesAndDoorsOpen() {
        McvWorld w = floor(8, 3);
        w.setBlock(1, 1, 1, b("stone"));
        w.setBlock(1, 2, 1, b("stone_button[face=floor,facing=north]"));
        w.setBlock(2, 1, 1, b("iron_door[half=lower,facing=east]"));
        w.setBlock(2, 2, 1, b("iron_door[half=upper,facing=east]"));
        w.setBlock(0, 1, 1, b("oak_trapdoor[facing=north]"));
        ticks(w, 2);
        assertFalse(w.interact(2, 1, 1), "철문은 손으로 안 열린다");
        assertTrue(w.interact(1, 2, 1));
        ticks(w, 1);
        assertEquals("true", prop(w, 2, 1, 1, "open"), "버튼이 켠 블록 옆의 철문이 열린다");
        assertEquals("true", prop(w, 2, 2, 1, "open"), "위 칸도 함께");
        assertEquals("true", prop(w, 0, 1, 1, "open"));
        ticks(w, 18);
        assertEquals("true", prop(w, 2, 1, 1, "open"), "돌 버튼은 20틱 동안 눌려 있다");
        ticks(w, 3);
        assertEquals("false", prop(w, 1, 2, 1, "powered"));
        assertEquals("false", prop(w, 2, 1, 1, "open"));
        assertEquals("false", prop(w, 2, 2, 1, "open"));
        assertTrue(w.interact(0, 1, 1), "나무 다락문은 손으로 열린다");
        assertEquals("true", prop(w, 0, 1, 1, "open"));
    }

    @Test
    void pressurePlateFollowsEntities() {
        McvWorld w = floor(8, 3);
        w.setBlock(3, 1, 1, b("stone_pressure_plate"));
        w.setBlock(4, 1, 1, b("redstone_wire"));
        McvEntity cow = w.spawnEntity(1.5, 1, 1.5, "cow");
        ticks(w, 2);
        assertEquals(0, power(w, 4, 1, 1));
        w.moveEntity(cow.id(), 3.5, 1, 1.5);
        ticks(w, 2);
        assertEquals("true", prop(w, 3, 1, 1, "powered"), "엔티티가 올라서면 켜진다");
        assertEquals(15, power(w, 4, 1, 1));
        w.moveEntity(cow.id(), 6.5, 1, 1.5);
        ticks(w, 2);
        assertEquals("false", prop(w, 3, 1, 1, "powered"), "내려오면 꺼진다");
        assertEquals(0, power(w, 4, 1, 1));
    }

    @Test
    void pistonsPushUpToTwelveBlocksAndStickyOnesPullBack() {
        McvWorld w = floor(20, 3);
        w.setBlock(1, 1, 1, b("sticky_piston[facing=east]"));
        w.setBlock(2, 1, 1, b("gold_block"));
        w.setBlock(3, 1, 1, b("diamond_block"));
        w.setBlock(1, 1, 0, b("lever[face=floor,facing=north]"));
        ticks(w, 2);
        w.interact(1, 1, 0);
        ticks(w, 4);
        assertEquals("true", prop(w, 1, 1, 1, "extended"));
        assertEquals("minecraft:piston_head", w.getBlock(2, 1, 1).id());
        assertEquals("sticky", prop(w, 2, 1, 1, "type"));
        assertEquals("minecraft:gold_block", w.getBlock(3, 1, 1).id(), "앞의 블록들이 한 칸씩 밀린다");
        assertEquals("minecraft:diamond_block", w.getBlock(4, 1, 1).id());
        w.interact(1, 1, 0);
        ticks(w, 4);
        assertEquals("false", prop(w, 1, 1, 1, "extended"));
        assertEquals("minecraft:gold_block", w.getBlock(2, 1, 1).id(), "끈끈이 피스톤은 바로 앞 블록을 끌어온다");
        assertEquals("minecraft:diamond_block", w.getBlock(4, 1, 1).id(), "그 뒤의 블록은 그대로");

        McvWorld blocked = floor(20, 3);
        blocked.setBlock(1, 1, 1, b("piston[facing=east]"));
        blocked.fill(2, 1, 1, 14, 1, 1, b("stone"));                     // 13개: 못 민다
        blocked.setBlock(1, 2, 1, b("redstone_block"));
        ticks(blocked, 6);
        assertEquals("false", blocked.getBlock(1, 1, 1).state().getOrDefault("extended", "false"));
        blocked.setBlock(14, 1, 1, McvBlock.AIR);                        // 12개로 줄이고 다시 신호를 준다
        blocked.setBlock(1, 2, 1, McvBlock.AIR);
        ticks(blocked, 4);
        blocked.setBlock(1, 2, 1, b("redstone_block"));
        ticks(blocked, 6);
        assertEquals("true", prop(blocked, 1, 1, 1, "extended"), "12개까지는 민다");
        assertEquals("minecraft:stone", blocked.getBlock(14, 1, 1).id());

        McvWorld obsidian = floor(8, 3);
        obsidian.setBlock(1, 1, 1, b("piston[facing=east]"));
        obsidian.setBlock(2, 1, 1, b("obsidian"));
        obsidian.setBlock(1, 2, 1, b("redstone_block"));
        ticks(obsidian, 6);
        assertEquals("minecraft:obsidian", obsidian.getBlock(2, 1, 1).id(), "흑요석은 밀리지 않는다");
    }

    @Test
    void hostCommands() {
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":6,\"y\":4,\"z\":3}");
        assertTrue(h.invoke("{\"cmd\":\"setRedstone\",\"world\":1}").contains("\"ok\":true"));
        assertTrue(h.world(1).redstone());
        h.invoke("{\"cmd\":\"setBlock\",\"world\":1,\"x\":1,\"y\":1,\"z\":1,\"block\":\"lever[face=floor]\"}");
        assertTrue(h.invoke("{\"cmd\":\"interact\",\"world\":1,\"x\":1,\"y\":1,\"z\":1}").contains("\"value\":true"));
        assertTrue(h.invoke("{\"cmd\":\"getPower\",\"world\":1,\"x\":2,\"y\":1,\"z\":1}").contains("\"value\":15"));
        assertTrue(h.invoke("{\"cmd\":\"interact\",\"world\":1,\"x\":3,\"y\":1,\"z\":1}").contains("\"value\":false"));
        assertTrue(h.invoke("{\"cmd\":\"setBlockTicks\",\"world\":1,\"on\":true}").contains("\"ok\":true"));
        assertTrue(h.invoke("{\"cmd\":\"setRandomTickSpeed\",\"world\":1,\"speed\":99999}").contains("\"ok\":false"));
        assertTrue(h.invoke("{\"cmd\":\"setRandomTickSpeed\",\"world\":1,\"speed\":20}").contains("\"ok\":true"));
        assertEquals(20, h.world(1).randomTickSpeed());
    }
}
