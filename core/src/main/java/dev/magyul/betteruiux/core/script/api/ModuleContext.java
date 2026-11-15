package dev.magyul.betteruiux.core.script.api;

import java.util.concurrent.Callable;

/** 모듈 세션이 쓰는, 문서 하나에 대한 호스트 기능. */
public interface ModuleContext {
    /** 이 문서의 출처(서버 팩인지, 팩 id). */
    ModuleOrigin origin();

    /** 모듈을 불러온 문서(화면 단위 모듈이 자기 화면을 찾을 때). 테스트처럼 문서가 없으면 null. */
    dev.magyul.betteruiux.core.doc.UiDocument document();

    /**
     * 스크립트에 이벤트를 보낸다({@code require('...').on(event, fn)} 의 fn 이 {@code payload} 를 받는다).
     * 아무 스레드에서나 불러도 된다(스크립트 스레드에 줄을 세운다). 문서가 닫혔으면 버린다.
     */
    void emit(String event, Object payload);

    /**
     * 렌더(게임) 스레드에서 실행하고 결과를 기다린다. 게임 객체는 대부분 렌더 스레드에서만 만져야 한다.
     * 오래 걸리면(상한 {@link ModuleSessions#RENDER_WAIT_MILLIS}) 스크립트에 TimeoutError 가 간다.
     */
    <T> T onRender(Callable<T> job);

    /**
     * 나중에 끝나는 작업(스크립트에는 Promise 로 보인다). 함수에서 {@link Async#marker()} 를 돌려주면 스크립트의 호출이 Promise 를 받고,
     * 나중에(아무 스레드에서나) {@link Async#resolve}/{@link Async#reject} 로 끝낸다. 문서가 닫히면 버려진다.
     */
    Async async();

    /** 나중에 끝나는 작업 하나. 처음 한 번만 효과가 있다. */
    interface Async {
        int id();

        /** 함수가 돌려줄 표시({@code {$async: id}}): 스크립트 쪽 래퍼가 이것을 Promise 로 바꾼다. */
        default java.util.Map<String, Object> marker() { return java.util.Map.of("$async", id()); }

        void resolve(Object value);

        /** @param name DOMException 이름(TypeError 면 TypeError) */
        void reject(String name, String message);
    }

    /** 렌더 스레드에서 실행만 하고 기다리지 않는다. */
    void onRenderLater(Runnable job);

    /** 오래 사는 객체에 정수 id 를 준다(문서가 닫히면 모두 풀린다). */
    int handle(Object value);

    /** id → 객체(없거나 풀렸으면 null). */
    Object resolve(int id);

    /** id 를 푼다. */
    void release(int id);
}
