package dev.magyul.betteruiux.core.doc;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * XML {@code onClick="액션id"} 로 호출되는 액션 레지스트리. 내장: {@code close}.
 * 모드는 {@link #register} 로 자기 액션(예: {@code mymod:buy})을 등록한다. 내장 id 와 이미 등록된 id 는 다시 등록할 수 없다(모드끼리 같은 id 도).
 *
 * <p>서버가 연 화면({@link UiDocument#isServerUi()})에서는 {@code allowFromServer} 로 등록한 액션과 내장 {@code close} 만 불린다.
 */
public final class UiActions {
    /** 액션이 호출될 때 전달되는 정보. */
    public record Context(UiDocument document, UiElement source, String action) {
        /** 서버가 연 화면에서 불렸는가. */
        public boolean serverUi() { return document != null && document.isServerUi(); }
    }

    /** 백엔드가 붙이는 내장 액션 id({@code better_uiux:} 이름공간 밖의 것). 이 id 와 {@code better_uiux:} 에는 {@link #registerBuiltins} 만 붙인다. */
    public static final Set<String> BACKEND_IDS = Set.of("hello", "report");
    private static final String BACKEND_NAMESPACE = "better_uiux:";

    private record Entry(Consumer<Context> handler, boolean allowFromServer) {}

    private static final Map<String, Entry> ACTIONS = new ConcurrentHashMap<>();
    /** 백엔드 내장 액션을 이미 붙였는지. 붙인 뒤에는 그 길이 닫힌다. */
    private static final AtomicBoolean BUILTINS_DONE = new AtomicBoolean();

    static {
        ACTIONS.put("close", new Entry(ctx -> ctx.document().close(), true));   // 서버 화면에서도 닫을 수 있다
    }

    /** 다른 곳이 받는 id({@code script:}·{@code server:})나 내장 id 인가. */
    private static boolean reserved(String id) {
        return id.equals("close") || BACKEND_IDS.contains(id) || id.startsWith(BACKEND_NAMESPACE) || id.startsWith("script:") || id.startsWith("server:");
    }

    private UiActions() {}

    /**
     * {@link #register(String, Consumer, boolean)} 에 {@code allowFromServer = false}: 서버가 연 화면에서는 이 액션을 부르지 않는다.
     *
     * @throws IllegalArgumentException id 가 비었거나, 내장 id({@code close} 등)·{@code script:}·{@code server:} 이거나, 이미 등록됐을 때
     */
    public static void register(String id, Consumer<Context> handler) { register(id, handler, false); }

    /**
     * 액션을 등록한다.
     *
     * @param allowFromServer 서버가 연 화면에서도 부를지. 서버는 화면의 {@code onClick} 을 마음대로 쓸 수 있으므로,
     *                        서버가 불러도 되는 액션만 true 로 한다. 처리기는 {@link Context#serverUi()} 로 구별할 수 있다
     * @throws IllegalArgumentException id 가 비었거나, 내장 id({@code close} 등)·{@code script:}·{@code server:} 이거나, 이미 등록됐을 때
     */
    public static void register(String id, Consumer<Context> handler, boolean allowFromServer) {
        if (id == null || id.isBlank() || reserved(id)) throw new IllegalArgumentException("사용할 수 없는 액션 id: " + id);
        if (handler == null) throw new IllegalArgumentException("액션 처리기가 없음: " + id);
        if (ACTIONS.putIfAbsent(id, new Entry(handler, allowFromServer)) != null) throw new IllegalArgumentException("이미 등록된 액션 id: " + id);
    }

    /**
     * Better UI/UX 백엔드 전용(UiApi.init 이 한 번 부른다): 내장 액션({@link #BACKEND_IDS}, {@code better_uiux:...})을 한꺼번에 붙인다.
     * 서버가 연 화면에서는 부르지 않는다. 모드는 {@link #register} 를 쓴다. 한 번 부르면 이 길은 닫힌다.
     *
     * @throws IllegalArgumentException 내장 id 가 아닌 것이 있을 때(아무것도 붙이지 않는다)
     * @throws IllegalStateException 이미 불렀을 때
     */
    public static void registerBuiltins(Map<String, Consumer<Context>> handlers) {
        for (Map.Entry<String, Consumer<Context>> e : handlers.entrySet()) {
            String id = e.getKey();
            if (!BACKEND_IDS.contains(id) && !(id.startsWith(BACKEND_NAMESPACE) && id.length() > BACKEND_NAMESPACE.length())) {
                throw new IllegalArgumentException("백엔드 내장 액션이 아님: " + id);
            }
            if (e.getValue() == null) throw new IllegalArgumentException("액션 처리기가 없음: " + id);
        }
        if (!BUILTINS_DONE.compareAndSet(false, true)) throw new IllegalStateException("백엔드 내장 액션은 이미 붙였습니다");
        handlers.forEach((id, h) -> ACTIONS.put(id, new Entry(h, false)));
    }

    /**
     * 등록한 액션을 지운다. 등록할 때 넘긴 그 {@code handler} 객체를 넘겨야 지워진다(다른 모드의 액션을 지우고 차지할 수 없다).
     * 내장 액션은 지우지 않는다.
     *
     * @return 지웠으면 true
     */
    public static boolean unregister(String id, Consumer<Context> handler) {
        if (id == null || handler == null || reserved(id)) return false;
        Entry e = ACTIONS.get(id);
        return e != null && e.handler() == handler && ACTIONS.remove(id, e);
    }

    /** 테스트 정리용: 백엔드 내장 액션을 지우고 {@link #registerBuiltins} 를 다시 열어 둔다. */
    static void resetBuiltinsForTest() {
        ACTIONS.keySet().removeIf(id -> BACKEND_IDS.contains(id) || id.startsWith(BACKEND_NAMESPACE));
        BUILTINS_DONE.set(false);
    }

    public static boolean isRegistered(String id) { return ACTIONS.containsKey(id); }

    /** 등록된 액션 id 들(이름순). 에디터의 {@code onClick} 자동 완성에 쓴다. */
    public static java.util.List<String> registeredIds() {
        java.util.List<String> ids = new java.util.ArrayList<>(ACTIONS.keySet());
        java.util.Collections.sort(ids);
        return ids;
    }

    /** {@link #dispatch} 의 결과. */
    enum Dispatch { RAN, MISSING, BLOCKED_FROM_SERVER }

    /** 등록된 액션이 있으면 실행한다. 서버가 연 화면이면 서버에 허락한 액션만 실행한다. */
    static Dispatch dispatch(Context ctx) {
        Entry e = ACTIONS.get(ctx.action());
        if (e == null) return Dispatch.MISSING;
        if (ctx.serverUi() && !e.allowFromServer()) return Dispatch.BLOCKED_FROM_SERVER;
        e.handler().accept(ctx);
        return Dispatch.RAN;
    }
}
