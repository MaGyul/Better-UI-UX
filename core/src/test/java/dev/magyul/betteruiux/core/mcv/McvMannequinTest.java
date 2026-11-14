package dev.magyul.betteruiux.core.mcv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class McvMannequinTest {
    private static String call(McvHost h, int entity, String op, String argsJson) {
        return h.invoke("{\"cmd\":\"entityCall\",\"world\":1,\"entity\":" + entity + ",\"method\":\"mannequin\",\"args\":[\"" + op + "\"" + (argsJson.isEmpty() ? "" : "," + argsJson) + "]}");
    }

    private static McvHost host() {
        McvHost h = new McvHost();
        h.invoke("{\"cmd\":\"createWorld\",\"x\":8,\"y\":4,\"z\":8}");
        h.invoke("{\"cmd\":\"spawnEntity\",\"world\":1,\"x\":1,\"y\":1,\"z\":1,\"type\":\"mannequin\"}");   // 1
        h.invoke("{\"cmd\":\"spawnEntity\",\"world\":1,\"x\":2,\"y\":1,\"z\":2,\"type\":\"cow\"}");         // 2
        return h;
    }

    @Test
    void entitySettingsBecomeNbtMerges() {
        McvHost h = host();
        McvEntity m = h.world(1).entity(1);
        assertTrue(call(h, 1, "setPose", "\"crouching\"").contains("\"ok\":true"));
        assertEquals("{pose:\"crouching\"}", m.pollPendingNbt());
        assertTrue(call(h, 1, "setMainHand", "\"left\"").contains("\"ok\":true"));
        assertEquals("{main_hand:\"left\"}", m.pollPendingNbt());
        assertTrue(call(h, 1, "setSkin", "\"Notch\"").contains("\"ok\":true"));
        assertEquals("{profile:{name:\"Notch\"}}", m.pollPendingNbt());
        assertTrue(call(h, 1, "setHiddenLayers", "[\"cape\",\"hat\"]").contains("\"ok\":true"));
        assertEquals("{hidden_layers:[\"cape\",\"hat\"]}", m.pollPendingNbt());
        assertTrue(call(h, 1, "setDescription", "\"He said \\\"hi\\\"\"").contains("\"ok\":true"));
        assertEquals("{hide_description:0b,description:\"He said \\\"hi\\\"\"}", m.pollPendingNbt(), "따옴표는 이스케이프된다");
        assertTrue(call(h, 1, "setDescription", "null").contains("\"ok\":true"));
        assertEquals("{hide_description:1b}", m.pollPendingNbt());
        assertNull(m.pollPendingNbt());
    }

    @Test
    void modelStateIsValidatedAndStored() {
        McvHost h = host();
        Map<String, Object> s = h.world(1).entity(1).mannequinState();
        assertTrue(call(h, 1, "setArmPose", "\"right\",\"bow_and_arrow\"").contains("\"ok\":true"));
        assertEquals("bow_and_arrow", s.get("arm.right"));
        assertTrue(call(h, 1, "setArmPose", "\"right\",null").contains("\"ok\":true"));
        assertFalse(s.containsKey("arm.right"), "null 이면 바닐라가 정한 자세로 돌아간다");
        assertTrue(call(h, 1, "setEquipment", "\"head\",\"diamond_helmet\"").contains("\"ok\":true"));
        assertEquals("minecraft:diamond_helmet", s.get("equip.head"));
        assertTrue(call(h, 1, "setEquipment", "\"head\",null").contains("\"ok\":true"));
        assertEquals("", s.get("equip.head"), "빈 글자 = 벗긴다");
        assertTrue(call(h, 1, "setSitting", "true").contains("\"ok\":true"));
        assertEquals(true, s.get("sitting"));
        assertTrue(call(h, 1, "setWalkCycle", "1.5,0.8").contains("\"ok\":true"));
        assertEquals(1.5, s.get("walkPhase"));
        assertEquals(0.8, s.get("walkAmount"));
        assertTrue(call(h, 1, "setWalkCycle", "").contains("\"ok\":true"));
        assertFalse(s.containsKey("walkPhase"));
        assertTrue(call(h, 1, "setHeadRotation", "200,-30").contains("\"ok\":true"));
        assertEquals(90.0, s.get("headYaw"), "범위 안으로 잘린다");
        assertEquals(-30.0, s.get("headPitch"));
        assertTrue(call(h, 1, "swing", "\"off\"").contains("\"ok\":true"));
        assertEquals("off", s.get("swingHand"));
        assertTrue(s.containsKey("swingStart"));
        assertTrue(call(h, 1, "setSwing", "0.5").contains("\"ok\":true"));
        assertEquals(0.5, s.get("swingFixed"));
        assertTrue(call(h, 1, "get", "").contains("\"swingFixed\":0.5"));

        for (String[] bad : List.of(new String[] {"setPose", "\"flying\""}, new String[] {"setArmPose", "\"middle\",\"item\""},
                new String[] {"setArmPose", "\"left\",\"wave\""}, new String[] {"setEquipment", "\"tail\",\"stone\""},
                new String[] {"setEquipment", "\"head\",\"Bad Id\""}, new String[] {"setSkin", "\"not a name!\""},
                new String[] {"setHiddenLayers", "[\"shoes\"]"}, new String[] {"dance", ""})) {
            assertTrue(call(h, 1, bad[0], bad[1]).contains("\"ok\":false"), bad[0] + " " + bad[1]);
        }
    }

    @Test
    void onlyMannequinsAcceptTheseCalls() {
        McvHost h = host();
        assertTrue(call(h, 2, "setPose", "\"crouching\"").contains("\"ok\":false"), "소에는 쓸 수 없다");
        assertTrue(h.world(1).entity(2).mannequinState().isEmpty());
    }
}
