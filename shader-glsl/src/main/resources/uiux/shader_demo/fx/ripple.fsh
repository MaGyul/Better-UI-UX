// 호버 때 마우스 자리에서 물결이 퍼진다(uHoverTime = 호버가 바뀐 뒤 지난 초)
uniform vec4 tint = vec4(0.2, 0.5, 1.0, 1.0);
vec4 effect(vec2 uv, vec4 color) {
    vec4 bg = vec4(0.12, 0.12, 0.18, 1.0);
    if (uHover < 0.5) return bg;
    vec2 c = uMouse.x < 0.0 ? uSize * 0.5 : uMouse;
    float ring = length(uPixel - c) - uHoverTime * 120.0;
    float w = exp(-ring * ring / 60.0) * exp(-uHoverTime * 1.5);
    return mix(bg, tint, clamp(w + uPressed * 0.2, 0.0, 1.0));
}
