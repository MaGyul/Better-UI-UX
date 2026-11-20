package dev.magyul.betteruiux.core.script.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 내장 스크립트 모듈 레지스트리. 등록만 하고, 문서마다의 세션은 {@link ModuleSessions} 가 들고 있다.
 * 보통은 {@link #global()} 하나를 쓴다(테스트는 따로 만들어 쓴다).
 *
 * <p>{@link #global()} 에서는 {@code uiux:} 이름공간이 Better UI/UX 전용이다: {@link #register} 로 {@code uiux:} 모듈을 만들 수 없고,
 * 내장 모듈은 {@link #registerBuiltins} 한 번으로만 들어간다. 또 {@link #global()} 의 모듈은 {@link #replace}·{@link #unregister} 로
 * 바꾸거나 지울 수 없다(다른 모드의 모듈도). 따로 만든 레지스트리(테스트)는 막지 않는다.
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
    /** {@link #registerBuiltins} 를 이미 불렀는지. */
    private boolean builtinsDone;

    /** 예약 없는 새 레지스트리(테스트용). */
    public ScriptModules() { this(false); }

    private ScriptModules(boolean reserveUiux) { this.reserveUiux = reserveUiux; }

    public static ScriptModules global() { return GLOBAL; }

    /**
     * 모듈을 등록한다. 이름이 규칙에 맞지 않거나, 함수 이름이 잘못됐거나, 같은 이름이 이미 있거나,
     * {@link #global()} 에 {@code uiux:} 이름을 넣으려 하면 {@link IllegalArgumentException}.
     */
    public void register(ScriptModule module) {
        String name = module.name();                                       // 이름은 한 번만 읽는다: 부를 때마다 바뀌는 name() 으로 검사를 비켜 가지 못하게
        checkNotReserved(name);
        add(module, name);
    }

    /**
     * Better UI/UX 백엔드 전용(BuiltinModules 가 한 번 부른다): {@code uiux:} 내장 모듈을 한꺼번에 등록한다. 모드는 {@link #register} 를 쓴다.
     * 레지스트리마다 한 번만 부를 수 있고, 부른 뒤에는 새 {@code uiux:} 모듈이 들어올 길이 없다.
     * {@link #register} 는 {@code uiux:} 를 거절하므로 모드가 먼저 내장 이름을 차지해 둘 수도 없다.
     *
     * @throws IllegalArgumentException 이름이 {@code uiux:} 가 아니거나, 규칙에 맞지 않거나, 겹치거나, 이미 있을 때(아무것도 등록하지 않는다)
     * @throws IllegalStateException 이미 불렀을 때
     */
    public synchronized void registerBuiltins(Collection<? extends ScriptModule> builtins) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.Map<String, ScriptModule> checked = new java.util.LinkedHashMap<>();   // 검사한 이름 그대로 넣는다(두 번 읽지 않는다)
        for (ScriptModule m : java.util.List.copyOf(builtins)) {
            String name = m.name();
            if (name == null || !name.startsWith(RESERVED_PREFIX)) throw new IllegalArgumentException("not a built-in script module: " + name);
            check(m, name);
            if (!seen.add(name) || modules.containsKey(name)) throw new IllegalArgumentException("script module already registered: " + name);
            checked.put(name, m);
        }
        if (builtinsDone) throw new IllegalStateException("built-in script modules are already registered");
        builtinsDone = true;
        modules.putAll(checked);
    }

    private void checkNotReserved(String name) {
        if (reserveUiux && name != null && name.startsWith(RESERVED_PREFIX)) {
            throw new IllegalArgumentException("the uiux: namespace is reserved for Better UI/UX: " + name);
        }
    }

    /** {@link #global()} 의 모듈은 바꾸거나 지울 수 없다(남의 모듈을 지우고 같은 이름을 차지하지 못하게). */
    private void checkMutable(String name) {
        if (reserveUiux) throw new IllegalStateException("script modules in the global registry cannot be replaced or removed: " + name);
    }

    private static void check(ScriptModule module) { check(module, module.name()); }

    private static void check(ScriptModule module, String name) {
        if (name == null || !NAME.matcher(name).matches()) throw new IllegalArgumentException("invalid script module name: " + name);
        for (String f : module.functions()) {
            if (f == null || !FUNCTION.matcher(f).matches()) throw new IllegalArgumentException("invalid function name in " + name + ": " + f);
        }
    }

    private void add(ScriptModule module) { add(module, module.name()); }

    private void add(ScriptModule module, String name) {
        check(module, name);
        if (modules.putIfAbsent(name, module) != null) throw new IllegalArgumentException("script module already registered: " + name);
    }

    /**
     * 같은 이름이 있으면 바꿔 넣는다(개발 중 다시 불러올 때, 따로 만든 레지스트리에서).
     * {@link #global()} 에서는 {@link IllegalStateException}: 등록한 쪽을 알 수 없어 다른 모드의 모듈을 바꿔치기할 수 있기 때문이다.
     */
    public void replace(ScriptModule module) {
        String name = module.name();
        checkMutable(name);
        modules.remove(name);
        add(module, name);
    }

    /** 모듈을 지운다(따로 만든 레지스트리에서). {@link #global()} 에서는 {@link #replace} 와 같은 까닭으로 {@link IllegalStateException}. */
    public void unregister(String name) {
        checkMutable(name);
        modules.remove(name);
    }

    /** 테스트 정리용: 막는 것과 상관없이 지우고 {@link #registerBuiltins} 를 다시 열어 둔다. */
    synchronized void resetForTest(String... names) {
        for (String n : names) modules.remove(n);
        builtinsDone = false;
    }

    public ScriptModule lookup(String name) { return name == null ? null : modules.get(name); }

    /** 등록된 모듈 이름들(이름순). */
    public List<String> names() {
        List<String> out = new ArrayList<>(modules.keySet());
        Collections.sort(out);
        return out;
    }
}
