package dev.magyul.betteruiux.core.shader;

import java.util.List;

/**
 * 팩 GLSL 셰이더 검사·변환(docs/shader-plan.md S4·S5). 구현은 선택 애드온 {@code shader-glsl}(AGPL-3.0, glsl-transformer)에 있고,
 * 본 모드(Apache-2.0)는 이 인터페이스만 안다: 애드온이 없으면 셰이더를 쓰지 않는다. 서버(팩 배포 전)와 클라이언트(컴파일 전)가 함께 부른다.
 */
public interface ShaderChecker {
    /** 애드온의 구현 클래스 이름(클래스 이름으로 찾는다, {@code ScriptBridge} 와 같은 방식). */
    String IMPLEMENTATION = "dev.magyul.betteruiux.shader.glsl.GlslShaderChecker";

    /**
     * 제작자 코드({@code effect()} 와 그 위의 함수·상수·{@code uniform})를 읽어 검사하고 다시 쓴다.
     * 모든 반복 몸체 앞에 {@code if (++_uiuxIter > uIterMax) break;} 를 넣고, {@code uniform} 선언은 지우고 {@link Result#uniforms} 로 돌려준다
     * (본 모드가 값 버퍼·텍스처 칸으로 잇는다). 다시 쓴 코드는 줄이 바뀌므로, 제작자 줄의 오류는 본 모드가 원본을 먼저 컴파일해 알린다.
     */
    Result check(String source);

    /** 설치된 애드온의 검사기(없으면 null). 클래스 이름으로 찾는다. */
    static ShaderChecker find() {
        try {
            return (ShaderChecker) Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            return null;
        }
    }

    /** 셰이더 파일인가(확장자 .fsh, .glsl). */
    static boolean isShaderFile(String path) {
        String p = path.toLowerCase(java.util.Locale.ROOT);
        return p.endsWith(".fsh") || p.endsWith(".glsl");
    }

    /** 제작자가 선언한 {@code uniform} 하나: 이름, 타입({@code float}, {@code vec4}, {@code sampler2D} …), 초기값 식(없으면 null). 선언 순서. */
    record Uniform(String name, String type, String init) {}

    /**
     * @param code 다시 쓴 코드(오류면 null)
     * @param errors 읽지 못한 이유(문법 오류 등, 비면 성공)
     * @param loops 넣은 반복 상한 수
     * @param unproven 끝남을 증명하지 못해 상한으로만 멈추는 반복 수(서버 셰이더면 확인 창을 띄운다, S4). 확실한 무한 반복은 {@code errors} 에 든다
     */
    record Result(String code, List<Uniform> uniforms, List<String> errors, int loops, int unproven) {
        public Result {
            uniforms = List.copyOf(uniforms);
            errors = List.copyOf(errors);
        }

        public boolean ok() { return errors.isEmpty() && code != null; }
    }
}
