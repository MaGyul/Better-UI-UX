package dev.magyul.betteruiux.core.script;

import java.util.function.BiConsumer;

/**
 * 스크립트 실행 환경. 구현체(예: GraalJS)는 이 인터페이스 뒤에 숨는다.
 * 스크립트는 {@link ScriptDom} 을 <b>직접 호출</b>해 문서를 읽고 쓰며(구현체가 허용한 메서드만), 호스트는 {@link #invoke} 로 스크립트의
 * 진입점(init, 이벤트, 타이머, 프레임)을 부른다. 경계를 넘는 값은 원시값, 문자열, 그리고 그것들로 만든 Map/List/배열뿐이다.
 */
public interface ScriptRuntime extends AutoCloseable {
    /** 스크립트 소스를 불러온다. 문법 오류 등은 {@link ScriptException}. */
    void load(String name, String source) throws ScriptException;

    /**
     * 파일({@code <script src="...">})에서 읽은 스크립트를 불러온다. 그 안의 {@code require('./x')} 는 브라우저 모듈처럼
     * <b>그 파일의 폴더</b>를 기준으로 찾는다({@link #load} 로 불러온 인라인 스크립트는 문서 폴더 기준).
     *
     * @param path 문서 폴더 기준 경로(src 그대로, "assets/js/page.uijs")
     */
    default void loadFile(String path, String source) throws ScriptException { load(path, source); }

    /**
     * 부트스트랩의 진입점을 부른다. 진입점: {@code init}, {@code inline(fn, targetUid, event)}, {@code event(...)},
     * {@code mcvCall(fn, event)}, {@code tick(tick, world)}, {@code timers()}, {@code frame(now)}.
     * 인자는 null, Boolean, Number, String, Map, List, int[] 만 쓴다.
     *
     * @return 진입점의 반환값(원시값/문자열/null). 모든 진입점은 다음 타이머까지 남은 밀리초(없으면 -1)를 돌려준다.
     */
    Object invoke(String entry, Object... args) throws ScriptException;

    /** 문서 API 를 연결한다(스크립트의 {@code document}). 연결 전에는 문서 API 가 오류를 낸다. */
    default void setDom(ScriptDom dom) { }

    /** 콘솔 출력(console.log/print 등)을 받을 곳: (수준 "log"|"warn"|"error", 한 줄). */
    default void setConsole(BiConsumer<String, String> console) { }

    /**
     * {@code require()} 가 읽을 팩 파일을 연결한다. 스크립트를 불러오기 전에 부를 것.
     *
     * @param reader 팩 루트 기준 경로("lib/math.js") → 내용(없으면 null). 팩 밖 경로는 구현체가 먼저 거른다.
     * @param cwd    팩 루트 기준의 문서 폴더("" = 루트, "screens/shop")
     */
    default void setModules(java.util.function.Function<String, String> reader, String cwd) { }

    /** 영구 저장소({@code storage}/{@code localStorage}, {@code globalStorage})를 연결한다. null 이면 그 저장소는 메모리에만 있다. */
    default void setStorage(ScriptStorage local, ScriptStorage global) { }

    /** 월드 저장소({@code worldStorage}, F12a). 월드에 들어가고 나갈 때마다 다시 부른다. null 이면 월드 밖({@code worldStorage === null}). */
    default void setWorldStorage(ScriptStorage world) { }

    /**
     * 문서 변경 기록(MutationObserver)을 연결한다.
     *
     * @param source 쌓인 기록을 꺼내 비운다: [종류("attributes"|"childList"), 대상 uid, 속성 이름, 이전 값, 추가된 uid[], 지운 uid[]]
     * @param onOff  관찰자가 생기면 true, 모두 사라지면 false(기록을 켜고 끈다)
     */
    default void setMutations(java.util.function.Supplier<java.util.List<Object[]>> source, java.util.function.Consumer<Boolean> onOff) { }

    /** 이 런타임이 저장소를 바꿀 때 쓰는 출처 표시(자기 변경으로는 storage 이벤트를 받지 않는다). */
    default Object storageOrigin() { return null; }

    /**
     * 전역 {@code mcv}(가상 월드)가 부르는 곳을 연결한다. 요청은 Map, 결과는 Map/List/원시값이다(JSON 을 거치지 않는다).
     *
     * @param call      요청 하나를 실행한다(잘못된 요청이면 IllegalArgumentException)
     * @param beginCall 진입점을 부르기 직전마다 한 번(호출 횟수 예산을 되돌린다). null 이면 없음
     */
    default void setMcv(java.util.function.Function<java.util.Map<String, Object>, Object> call, Runnable beginCall) { }

    /**
     * 내장 모듈({@code require('uiux:player')} 같은 이름공간 모듈)을 찾고 부를 곳을 연결한다. 스크립트를 불러오기 전에 부를 것.
     * null 이면 내장 모듈을 불러오면 NotFoundError.
     */
    default void setModuleHost(dev.magyul.betteruiux.core.script.api.ModuleHost host) { }

    /** 문서 하나가 동시에 만들 수 있는 Worker 수(0 이면 Worker 를 막는다). 다음 {@code new Worker} 부터 적용된다. */
    default void setMaxWorkers(int max) { }

    @Override
    void close();

    /** 스크립트 쪽 오류(문법, 실행 중 예외, 시간/메모리 한도 초과). 메시지는 사용자에게 경고로 보인다. */
    class ScriptException extends Exception {
        private final dev.magyul.betteruiux.core.diag.SourcePos pos;
        private final java.util.List<String> scriptStack;

        public ScriptException(String message) { this(message, null, null, java.util.List.of()); }

        public ScriptException(String message, Throwable cause) { this(message, cause, null, java.util.List.of()); }

        /** @param pos 스크립트 안의 위치(소스 이름 = 불러올 때 준 이름), @param stack 스크립트 스택("at fn (file:line:col)") */
        public ScriptException(String message, Throwable cause, dev.magyul.betteruiux.core.diag.SourcePos pos, java.util.List<String> stack) {
            super(message, cause);
            this.pos = pos;
            this.scriptStack = stack == null ? java.util.List.of() : java.util.List.copyOf(stack);
        }

        /** 오류가 난 곳(모르면 null). */
        public dev.magyul.betteruiux.core.diag.SourcePos pos() { return pos; }

        /** 스크립트 스택(가장 안쪽부터). */
        public java.util.List<String> scriptStack() { return scriptStack; }
    }
}
