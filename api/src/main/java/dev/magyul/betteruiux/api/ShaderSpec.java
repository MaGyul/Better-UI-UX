package dev.magyul.betteruiux.api;

import java.util.List;

/**
 * 팩 GLSL 셰이더 호출 하나: CSS {@code shader("경로", 값…)}(docs/shader-plan.md). 경로는 팩 상대 주소를 푼 것({@code uipack://…}) 또는
 * 사용자 폴더의 이름이다. 인자는 제작자 코드의 {@code uniform} 선언 순서대로 들어간다(결정 S3).
 */
public record ShaderSpec(String src, List<Arg> args) {
    public ShaderSpec {
        args = List.copyOf(args);
    }

    /** 인자 하나. */
    public sealed interface Arg {}

    /** 숫자 1~4 개({@code float}·{@code vec2}~{@code vec4}). */
    public record Num(float[] values) implements Arg {
        public Num {
            values = values.clone();
        }

        @Override public boolean equals(Object o) { return o instanceof Num n && java.util.Arrays.equals(values, n.values); }

        @Override public int hashCode() { return java.util.Arrays.hashCode(values); }

        @Override public String toString() { return "Num" + java.util.Arrays.toString(values); }
    }

    /** 색({@code vec4}, 0~1 RGBA 로 넘긴다). */
    public record Color(int argb) implements Arg {}

    /** 이미지({@code sampler2D}): 텍스처 주소({@code url(…)} 를 푼 것). */
    public record Image(String src) implements Arg {}
}
