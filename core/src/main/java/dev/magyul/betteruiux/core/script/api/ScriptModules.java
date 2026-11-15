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
 */
public final class ScriptModules {
    /** 모듈 이름 규칙: {@code 이름공간:이름}. */
    public static final Pattern NAME = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}");
    /** 함수 이름 규칙. */
    public static final Pattern FUNCTION = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]{0,63}");

    private static final ScriptModules GLOBAL = new ScriptModules();

    private final Map<String, ScriptModule> modules = new ConcurrentHashMap<>();

    public static ScriptModules global() { return GLOBAL; }

    /**
     * 모듈을 등록한다. 이름이 규칙에 맞지 않거나, 함수 이름이 잘못됐거나, 같은 이름이 이미 있으면 {@link IllegalArgumentException}.
     */
    public void register(ScriptModule module) {
        String name = module.name();
        if (name == null || !NAME.matcher(name).matches()) throw new IllegalArgumentException("invalid script module name: " + name);
        for (String f : module.functions()) {
            if (f == null || !FUNCTION.matcher(f).matches()) throw new IllegalArgumentException("invalid function name in " + name + ": " + f);
        }
        if (modules.putIfAbsent(name, module) != null) throw new IllegalArgumentException("script module already registered: " + name);
    }

    /** 같은 이름이 있으면 바꿔 넣는다(개발 중 다시 불러올 때). */
    public void replace(ScriptModule module) {
        modules.remove(module.name());
        register(module);
    }

    public void unregister(String name) { modules.remove(name); }

    public ScriptModule lookup(String name) { return name == null ? null : modules.get(name); }

    /** 등록된 모듈 이름들(이름순). */
    public List<String> names() {
        List<String> out = new ArrayList<>(modules.keySet());
        Collections.sort(out);
        return out;
    }
}
