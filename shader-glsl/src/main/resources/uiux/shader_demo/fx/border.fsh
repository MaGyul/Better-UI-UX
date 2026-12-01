// 빛나는 둥근 테두리(요소의 border-radius 를 따른다)
uniform vec4 glowColor = vec4(0.3, 0.9, 1.0, 1.0);
uniform float width = 3.0;
vec4 effect(vec2 uv, vec4 color) {
    vec2 p = uPixel - uSize * 0.5;
    float d = sdRoundBox(p, uSize * 0.5 - 1.0, uRadii.x);
    float edge = exp(-abs(d) / width) * (0.75 + 0.25 * sin(uTime * 3.0));
    return vec4(glowColor.rgb, glowColor.a * edge);
}
