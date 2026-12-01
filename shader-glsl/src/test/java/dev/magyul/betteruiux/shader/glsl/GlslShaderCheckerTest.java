package dev.magyul.betteruiux.shader.glsl;

import dev.magyul.betteruiux.core.shader.ShaderChecker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlslShaderCheckerTest {
    @Test
    void uniformsAreListedInOrderAndRemoved() {
        var r = new GlslShaderChecker().check("""
                uniform float speed = 1.5;
                uniform vec4 tint;
                uniform sampler2D noise;
                vec4 effect(vec2 uv, vec4 color) {
                    for (int i = 0; i < 3; i++) color.r += 0.1;
                    return mix(color, tint, texture(noise, uv).r * speed);
                }
                """);
        assertTrue(r.ok(), r.errors().toString());
        assertEquals(3, r.uniforms().size());
        assertEquals(new ShaderChecker.Uniform("speed", "float", "1.5f"), r.uniforms().get(0));
        assertEquals(new ShaderChecker.Uniform("tint", "vec4", null), r.uniforms().get(1));
        assertEquals("sampler2D", r.uniforms().get(2).type());
        assertFalse(r.code().contains("uniform"), r.code());
        assertEquals(1, r.loops());
        assertTrue(r.code().contains("++_uiuxIter > uIterMax"), r.code());
    }

    @Test
    void loopsAreClassified() {
        var c = new GlslShaderChecker();
        var proven = c.check("vec4 effect(vec2 uv, vec4 color) { for (int i = 0; i < 8; i++) color.r += 0.1; for (int j = 10; j > 0; j -= 2) color.g += 0.1; return color; }");
        assertTrue(proven.ok(), proven.errors().toString());
        assertEquals(2, proven.loops());
        assertEquals(0, proven.unproven(), "상수 횟수 for 는 증명된다");

        var unproven = c.check("vec4 effect(vec2 uv, vec4 color) { float x = 0.0; while (x < uv.x) { x += 0.01; }"
                + " for (int i = 0; i < 8; i++) { i += 1; } for (int k = 0; k < 4; k--) { } return vec4(x); }");
        assertTrue(unproven.ok(), unproven.errors().toString());
        assertEquals(3, unproven.unproven(), "조건이 식인 while, 몸체가 i 를 바꾸는 for, 방향이 틀린 for");

        var exits = c.check("vec4 effect(vec2 uv, vec4 color) { while (true) { if (color.r > 0.5) break; color.r += 0.1; } for (;;) { return color; } }");
        assertTrue(exits.ok(), "break·return 으로 벗어나는 while(true)·for(;;) 는 무한이 아니다: " + exits.errors());
        assertEquals(2, exits.unproven());

        var infinite = c.check("vec4 effect(vec2 uv, vec4 color) { while (true) { for (int i = 0; i < 2; i++) { break; } color.r += 0.1; } return color; }");
        assertFalse(infinite.ok(), "안쪽 반복의 break 는 바깥을 벗어나지 않는다");
        assertTrue(infinite.errors().get(0).contains("never ends"), infinite.errors().toString());
    }

    @Test
    void syntaxErrorIsReported() {
        var r = new GlslShaderChecker().check("vec4 effect(vec2 uv, vec4 color) { return color +; }");
        assertFalse(r.ok());
        assertNull(r.code());
    }
}
