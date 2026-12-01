package dev.magyul.betteruiux.shader.glsl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoopGuardTest {
    private static int count(String s, String part) {
        int n = 0;
        for (int i = s.indexOf(part); i >= 0; i = s.indexOf(part, i + 1)) n++;
        return n;
    }

    @Test
    void everyLoopKindGetsTheGuard() {
        String src = """
                float f(float x) {
                    for (int i = 0; i < 10; i++) x += 1.0;
                    while (x > 0.0) { x -= 0.5; }
                    do x *= 2.0; while (x < 100.0);
                    return x;
                }
                vec4 effect(vec2 uv, vec4 color) {
                    float y = 0.0;
                    while (true) {
                        for (int j = 0; j < 4; j++) { y += f(float(j)); }
                    }
                    return vec4(y);
                }
                """;
        String out = LoopGuard.guard(src);
        assertEquals(5, count(out, "++_uiuxIter > uIterMax"), out);   // for, while, do, 바깥 while, 안쪽 for
        assertTrue(out.contains("effect"), out);
    }

    @Test
    void commentsAndMacrosDoNotHideALoop() {
        String src = """
                // while (true) {} 는 주석이라 반복이 아니다
                vec4 effect(vec2 uv, vec4 color) {
                    float y = 0.0;
                    /* for (;;) {} */
                    for (;;) { y += 1.0; }
                    return vec4(y);
                }
                """;
        String out = LoopGuard.guard(src);
        assertEquals(1, count(out, "++_uiuxIter > uIterMax"), out);
    }
}
