#version 330
#extension GL_ARB_separate_shader_objects : require

// 색 필터(filter: grayscale/invert/sepia/...) 셰이더: 텍스처 색에 3x4 색 행렬을 적용한다. 꼭짓점 셰이더는 round.vsh 를 같이 쓴다.
// 파이프라인마다 정수 정의 M0..M11: 색 행렬의 칸 × 1000 (행마다 r, g, b, 상수).
layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) in vec2 guiPos;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    if (color.a == 0.0) {
        discard;
    }
    vec3 c = color.rgb;
    vec3 f = vec3(
        dot(c, vec3(float(M0), float(M1), float(M2))) + float(M3),
        dot(c, vec3(float(M4), float(M5), float(M6))) + float(M7),
        dot(c, vec3(float(M8), float(M9), float(M10))) + float(M11)) * 0.001;
    fragColor = vec4(clamp(f, 0.0, 1.0), color.a) * ColorModulator;
}
