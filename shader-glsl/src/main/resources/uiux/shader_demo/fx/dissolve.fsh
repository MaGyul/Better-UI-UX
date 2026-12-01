// 디졸브 전환: progress 0 → 1 로 이미지가 타들어가며 사라진다(@property --progress 를 CSS 전환으로 움직인다)
uniform float progress = 0.0;
uniform vec4 edge = vec4(1.0, 0.5, 0.1, 1.0);
vec4 effect(vec2 uv, vec4 color) {
    float n = fbm(uv * 6.0);
    if (n < progress) return vec4(0.0);
    float e = smoothstep(progress + 0.06, progress, n);
    return mix(color, edge, e * step(0.001, progress));
}
