// 마우스를 따라가는 빛
uniform vec4 base = vec4(0.1, 0.1, 0.15, 1.0);
uniform vec4 glow = vec4(1.0, 0.8, 0.4, 1.0);
uniform float radius = 60.0;
vec4 effect(vec2 uv, vec4 color) {
    if (uMouse.x < 0.0) return base;
    float d = length(uPixel - uMouse);
    return mix(base, glow, smoothstep(radius, 0.0, d));
}
