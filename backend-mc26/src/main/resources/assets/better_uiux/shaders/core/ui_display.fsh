#version 330
#extension GL_ARB_separate_shader_objects : require

// UI Display(F13): 표면 텍스처를 월드에 붙인다. 바닐라 core/text 의 월드 글자와 같은 밝기·안개·OIT 처리이고, 두 가지만 다르다.
//  - 표면의 색은 알파가 미리 곱해져 있다(투명한 텍스처에 GUI 를 겹쳐 그린 결과). 안개와 OIT 함수는 곱하지 않은 색을 받으므로 먼저 나눈다.
//  - 버리는 알파의 기준(ALPHA_CUTOUT)이 글자(0.1)보다 낮다: 옅은 그림자가 잘리지 않게.
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 finalColor(vec4 color) {
#ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
#else
    vec4 fogColor = FogColor;
#endif
    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}

void main() {
    vec4 surface = texture(Sampler0, texCoord0);
    if (surface.a < ALPHA_CUTOUT) {
        discard;
    }
    surface.rgb = min(surface.rgb / surface.a, vec3(1.0));
    vec4 color = surface * vertexColor * ColorModulator;
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
#else
    fragColor = finalColor(color);
#endif
}
