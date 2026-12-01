// 노이즈 물결 배경
uniform vec4 deep = vec4(0.05, 0.2, 0.4, 1.0);
uniform vec4 light = vec4(0.4, 0.8, 1.0, 1.0);
vec4 effect(vec2 uv, vec4 color) {
    vec2 p = uPixel / 40.0;
    float n = fbm(p + vec2(uTime * 0.3, uTime * 0.1));
    float r = 0.5 + 0.5 * sin((n + uTime * 0.2) * 12.0);
    return mix(deep, light, r * n);
}
