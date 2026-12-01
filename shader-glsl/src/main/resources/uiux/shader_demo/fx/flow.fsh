// 흐르는 그라디언트: 색상환을 따라 시간에 흐른다
uniform float speed = 0.2;
vec4 effect(vec2 uv, vec4 color) {
    float h = fract(uv.x * 0.5 + uv.y * 0.2 + uTime * speed);
    return vec4(hsv2rgb(vec3(h, 0.6, 0.9)), 1.0);
}
