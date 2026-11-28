package dev.magyul.betteruiux.core.script.api;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 어떤 모듈을 불러올 수 있는지 정한다.
 * <ul>
 *   <li>서버가 연 화면: {@link ScriptModule.Access#WRITE} 모듈은 불러올 수 없고, READ 모듈 안의 WRITE 함수도 부를 수 없다.</li>
 *   <li>사용자 설정 {@code [scripting] modules}: 허용할 모듈 목록. {@code *} 는 전부, {@code uiux:*} 는 그 이름공간 전부,
 *       앞에 {@code -} 를 붙이면 막는다(예: {@code "*, -uiux:chat"}). 비어 있으면 전부 막는다.</li>
 * </ul>
 */
public final class ModulePolicy {
    private final Set<String> allow, deny;

    private ModulePolicy(Set<String> allow, Set<String> deny) {
        this.allow = Set.copyOf(allow);
        this.deny = Set.copyOf(deny);
    }

    /** 모두 허용(설정이 없을 때의 기본). */
    public static ModulePolicy allowAll() { return new ModulePolicy(Set.of("*"), Set.of()); }

    /** 설정 문자열(쉼표/공백으로 나눈 목록)을 읽는다. null 이면 {@link #allowAll()}. */
    public static ModulePolicy parse(String spec) {
        if (spec == null) return allowAll();
        Set<String> allow = new LinkedHashSet<>(), deny = new LinkedHashSet<>();
        for (String raw : spec.split("[,\\s]+")) {
            String s = raw.trim().toLowerCase(Locale.ROOT);
            if (s.isEmpty()) continue;
            if (s.startsWith("-")) deny.add(s.substring(1));
            else allow.add(s);
        }
        return new ModulePolicy(allow, deny);
    }

    private static boolean matches(Set<String> patterns, String name) {
        for (String p : patterns) {
            if (p.equals("*") || p.equals(name)) return true;
            if (p.endsWith(":*") && name.startsWith(p.substring(0, p.length() - 1))) return true;
        }
        return false;
    }

    /** 설정이 이 모듈을 허용하는지. */
    public boolean configAllows(String name) { return !matches(deny, name) && matches(allow, name); }

    /** require 를 거부할 이유(허용이면 null). */
    public String denyRequire(ScriptModule m, ModuleOrigin origin) {
        if (!configAllows(m.name())) return I18n.tr("better_uiux.script.module.denied_config", m.name());
        if (origin.serverPack() && m.access() == ScriptModule.Access.WRITE) return I18n.tr("better_uiux.script.module.denied_server", m.name());
        return null;
    }

    /** 함수 호출을 거부할 이유(허용이면 null). */
    public String denyCall(ScriptModule m, String function, ModuleOrigin origin) {
        if (origin.serverPack() && m.access(function) == ScriptModule.Access.WRITE) {
            return I18n.tr("better_uiux.script.module.function_denied_server", m.name(), function);
        }
        return null;
    }
}
