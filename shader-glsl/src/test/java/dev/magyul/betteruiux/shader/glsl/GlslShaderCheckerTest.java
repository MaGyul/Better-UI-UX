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
    void syntaxErrorIsReported() {
        var r = new GlslShaderChecker().check("vec4 effect(vec2 uv, vec4 color) { return color +; }");
        assertFalse(r.ok());
        assertNull(r.code());
    }
}
