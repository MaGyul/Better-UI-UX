// 마스크 텍스처로 모양 자르기(url() 인자 = sampler2D)
uniform sampler2D mask;
uniform vec4 fill = vec4(0.9, 0.3, 0.5, 1.0);
vec4 effect(vec2 uv, vec4 color) {
    float m = texture(mask, uv * 2.0).r;
    float shape = smoothstep(0.45, 0.55, m);
    return vec4(fill.rgb, fill.a * shape);
}
