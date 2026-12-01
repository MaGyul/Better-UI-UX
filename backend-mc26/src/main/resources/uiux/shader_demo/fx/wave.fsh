// 이미지 물결 왜곡(image-shader: uImage 를 아무 위치나 읽는다)
uniform float amount = 0.03;
vec4 effect(vec2 uv, vec4 color) {
    vec2 q = uv + vec2(sin(uv.y * 20.0 + uTime * 3.0), cos(uv.x * 20.0 + uTime * 2.0)) * amount;
    return texture(uImage, q);
}
