package dev.magyul.betteruiux.core.script.api;

import java.util.List;

/**
 * 스크립트 런타임이 보는 모듈 쪽 창구(문서 하나). 구현은 {@link ModuleSessions}. 실패는
 * {@link dev.magyul.betteruiux.core.script.ScriptDom.DomError} 로 던진다(스크립트에는 DOMException/TypeError).
 */
public interface ModuleHost {
    /** require 결과: 함수 목록과 스크립트 쪽 래퍼 소스(없으면 null). */
    record Descriptor(String name, List<String> functions, String wrapper) {
        public Descriptor {
            functions = List.copyOf(functions);
        }
    }

    /** 모듈을 불러온다(처음이면 세션을 연다). 없는 모듈은 NotFoundError, 막힌 모듈은 SecurityError. */
    Descriptor require(String name);

    /** 불러온 모듈의 함수를 부른다. */
    Object call(String name, String function, List<Object> args);

    /** 모듈이 준 핸들을 푼다. */
    void release(String name, int handle);
}
