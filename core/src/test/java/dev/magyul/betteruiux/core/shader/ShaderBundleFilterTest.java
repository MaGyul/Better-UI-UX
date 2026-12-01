package dev.magyul.betteruiux.core.shader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** F10f S4·S5: 서버 번들의 셰이더 거르기(애드온 없음 → 셰이더 팩 빼기, 오류 → 팩 빼기, 증명 못 한 반복 → 목록). */
class ShaderBundleFilterTest {
    private static Map<String, byte[]> bundle() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        for (String p : new String[] {"_packs/packs/fx/manifest.json", "_packs/packs/fx/main.uiml", "_packs/packs/fx/ok.fsh",
                "_packs/packs/bad/manifest.json", "_packs/packs/bad/x.fsh", "_packs/packs/loop/manifest.json", "_packs/packs/loop/spin.glsl",
                "_packs/packs/plain/manifest.json", "shop.uiml"}) {
            String body = p.endsWith("x.fsh") ? "BAD" : p.endsWith("spin.glsl") ? "SPIN" : "ok";
            m.put(p, body.getBytes(StandardCharsets.UTF_8));
        }
        return m;
    }

    /** 내용이 BAD 면 오류, SPIN 이면 증명 못 한 반복 하나. */
    private static final ShaderChecker FAKE = src -> src.equals("BAD")
            ? new ShaderChecker.Result(null, List.of(), List.of("a while loop never ends"), 1, 0)
            : new ShaderChecker.Result("code", List.of(), List.of(), 1, src.equals("SPIN") ? 1 : 0);

    @Test
    void withoutTheAddonShaderPacksAreNotSent() {
        var files = bundle();
        List<String> w = new ArrayList<>();
        assertTrue(ShaderBundleFilter.filter(files, null, w).isEmpty());
        assertFalse(files.keySet().stream().anyMatch(p -> p.startsWith("_packs/packs/fx/") || p.startsWith("_packs/packs/loop/")
                || p.startsWith("_packs/packs/bad/")), files.keySet().toString());
        assertTrue(files.containsKey("_packs/packs/plain/manifest.json") && files.containsKey("shop.uiml"), "셰이더가 없는 팩·화면은 그대로");
        assertEquals(3, w.size(), w.toString());
        assertTrue(w.get(0).contains("shader-glsl addon"), w.toString());
    }

    @Test
    void brokenShadersDropTheirPackAndUnprovenLoopsAreListed() {
        var files = bundle();
        List<String> w = new ArrayList<>();
        var unproven = ShaderBundleFilter.filter(files, FAKE, w);
        assertFalse(files.keySet().stream().anyMatch(p -> p.startsWith("_packs/packs/bad/")), "오류가 있는 팩은 통째로 뺀다");
        assertTrue(files.containsKey("_packs/packs/fx/ok.fsh") && files.containsKey("_packs/packs/loop/spin.glsl"));
        assertEquals(List.of("_packs/packs/loop/spin.glsl"), List.copyOf(unproven));
        assertEquals(1, w.size());
        assertTrue(w.get(0).contains("packs:bad") && w.get(0).contains("never ends"), w.toString());
    }
}
