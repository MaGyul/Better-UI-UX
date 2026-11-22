package dev.magyul.betteruiux.core.script.api;

import java.util.concurrent.Callable;

/** 모듈 세션이 쓰는, 문서 하나에 대한 호스트 기능. */
public interface ModuleContext {
    /** 이 문서의 출처(서버 팩인지, 팩 id). */
    ModuleOrigin origin();

    /** 모듈을 불러온 문서(화면 단위 모듈이 자기 화면을 찾을 때). 테스트처럼 문서가 없으면 null. */
    dev.magyul.betteruiux.core.doc.UiDocument document();

    /**
     * 모듈이 보내려는 명령 한 줄({@code /} 는 있어도 된다)을 이 문서의 명령 정책에 센다: 문서의 허용 목록({@code UiScreen.Options.scriptCommands}),
     * 작업당·초당 한도(스크립트의 {@code mc.command} 와 같은 창). 실행은 하지 않는다. 스크립트 스레드에서(모듈 함수 안에서) 부를 것.
     * @throws dev.magyul.betteruiux.core.script.ScriptDom.DomError 허용되지 않거나 한도를 넘으면
     */
    void admitCommand(String line);

    /**
     * 모듈이 보내려는 일반 채팅 한 줄을 이 문서의 명령 정책에 센다: 제어 문자·{@code §} 거절, 채팅 한도(바닐라 서버의 도배 킥보다 낮게). 보내지는 않는다.
     * @throws dev.magyul.betteruiux.core.script.ScriptDom.DomError 거절되면
     */
    void admitChat(String text);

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

        /**
         * 예외로 끝낸다: {@code DomError} 는 그 이름, {@link IllegalArgumentException} 은 TypeError, 나머지는 OperationError
         * (모듈 세션은 나머지를 기록하고 메시지 대신 내부 오류 문구를 준다).
         */
        default void reject(Throwable t) {
            if (t instanceof dev.magyul.betteruiux.core.script.ScriptDom.DomError d) reject(d.domName(), d.getMessage());
            else if (t instanceof IllegalArgumentException) reject("TypeError", String.valueOf(t.getMessage()));
            else reject("OperationError", String.valueOf(t.getMessage()));
        }
    }

    /** {@link #onRenderAsync} 의 일: 렌더 스레드에서 돌고, 받은 {@link Async} 를 지금 또는 나중에 끝낸다. */
    interface AsyncJob {
        void run(Async a) throws Exception;
    }

    /**
     * Promise 를 돌려주는 함수의 렌더 스레드 작업: {@link #async()} 를 만들고 {@code job} 을 {@link #onRender} 로 돌린 뒤 함수가 돌려줄 표시를 준다.
     * {@code job} 이 던지면 동기 예외 대신 Promise 를 reject 한다. 렌더 스레드 기다림이 시간을 넘었을 때 아직 시작하지 않은 작업은 실행되지 않고
     * TimeoutError 로 reject 하며, 이미 시작한 작업은 끝날 때 스스로 Promise 를 끝낸다(효과가 났는데 TimeoutError 를 주지 않는다, code-issues 8.1-10).
     */
    default java.util.Map<String, Object> onRenderAsync(AsyncJob job) {
        Async a = async();
        java.util.concurrent.atomic.AtomicBoolean started = new java.util.concurrent.atomic.AtomicBoolean();
        try {
            onRender(() -> {
                started.set(true);
                try {
                    job.run(a);
                } catch (Exception e) {
                    a.reject(e);
                }
                return null;
            });
        } catch (RuntimeException e) {
            if (!started.get()) a.reject(e);             // 시작 전 시간 초과·중단: 작업은 실행되지 않는다
        }
        return a.marker();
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
