package dev.magyul.betteruiux.core.script.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 내장 스크립트 모듈 레지스트리. 등록만 하고, 문서마다의 세션은 {@link ModuleSessions} 가 들고 있다.
 * 보통은 {@link #global()} 하나를 쓴다(테스트는 따로 만들어 쓴다).
 *
 * <p>{@link #global()} 에서는 {@code uiux:} 이름공간이 Better UI/UX 전용이다: {@link #register}·{@link #replace}·{@link #unregister} 로
 * {@code uiux:} 모듈을 만들거나 바꾸거나 지울 수 없고, 내장 모듈은 {@link #registerBuiltin} 으로만 들어간다. 따로 만든 레지스트리(테스트)는 막지 않는다.
 */
public final class ScriptModules {
    /** 모듈 이름 규칙: {@code 이름공간:이름}. */
    public static final Pattern NAME = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}");
    /** 함수 이름 규칙. */
    public static final Pattern FUNCTION = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]{0,63}");

    /** Better UI/UX 내장 모듈의 이름공간. */
    public static final String RESERVED_PREFIX = "uiux:";

    private static final ScriptModules GLOBAL = new ScriptModules(true);

    private final Map<String, ScriptModule> modules = new ConcurrentHashMap<>();
    /** {@code uiux:} 를 막는지({@link #global()} 만). */
    private final boolean reserveUiux;

    /** 예약 없는 새 레지스트리(테스트용). */
    public ScriptModules() { this(false); }

    private ScriptModules(boolean reserveUiux) { this.reserveUiux = reserveUiux; }

    public static ScriptModules global() { return GLOBAL; }

    /**
     * 모듈을 등록한다. 이름이 규칙에 맞지 않거나, 함수 이름이 잘못됐거나, 같은 이름이 이미 있거나,
     * {@link #global()} 에 {@code uiux:} 이름을 넣으려 하면 {@link IllegalArgumentException}.
     */
    public void register(ScriptModule module) {
        checkNotReserved(module.name());
        add(module);
    }

    /**
     * Better UI/UX 백엔드 전용: {@code uiux:} 내장 모듈을 등록한다. 모드는 {@link #register} 를 쓴다.
     *
     * @throws IllegalArgumentException 이름이 {@code uiux:} 가 아니거나, 규칙에 맞지 않거나, 이미 있을 때
     */
    public void registerBuiltin(ScriptModule module) {
        String name = module.name();
        if (name == null || !name.startsWith(RESERVED_PREFIX)) throw new IllegalArgumentException("not a built-in script module: " + name);
        add(module);
    }

    private void checkNotReserved(String name) {
        if (reserveUiux && name != null && name.startsWith(RESERVED_PREFIX)) {
            throw new IllegalArgumentException("the uiux: namespace is reserved for Better UI/UX: " + name);
        }
    }

    private void add(ScriptModule module) {
        String name = module.name();
        if (name == null || !NAME.matcher(name).matches()) throw new IllegalArgumentException("invalid script module name: " + name);
        for (String f : module.functions()) {
            if (f == null || !FUNCTION.matcher(f).matches()) throw new IllegalArgumentException("invalid function name in " + name + ": " + f);
        }
        if (modules.putIfAbsent(name, module) != null) throw new IllegalArgumentException("script module already registered: " + name);
    }

    /** 같은 이름이 있으면 바꿔 넣는다(개발 중 다시 불러올 때). {@link #global()} 의 {@code uiux:} 모듈은 바꿀 수 없다. */
    public void replace(ScriptModule module) {
        checkNotReserved(module.name());
        modules.remove(module.name());
        add(module);
    }

    /** {@link #global()} 의 {@code uiux:} 모듈은 지울 수 없다({@link IllegalArgumentException}). */
    public void unregister(String name) {
        checkNotReserved(name);
        modules.remove(name);
    }

    /** 테스트 정리용: 예약과 상관없이 지운다. */
    void removeForTest(String name) { modules.remove(name); }

    public ScriptModule lookup(String name) { return name == null ? null : modules.get(name); }

    /** 등록된 모듈 이름들(이름순). */
    public List<String> names() {
        List<String> out = new ArrayList<>(modules.keySet());
        Collections.sort(out);
        return out;
    }
}
