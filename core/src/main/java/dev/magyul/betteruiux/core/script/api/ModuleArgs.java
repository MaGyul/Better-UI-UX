package dev.magyul.betteruiux.core.script.api;

import java.util.List;
import java.util.Map;

/** 모듈 함수 인자 읽기. 잘못된 인자는 {@link IllegalArgumentException}(스크립트에는 TypeError). */
public final class ModuleArgs {
    private ModuleArgs() {}

    public static Object at(List<Object> args, int i) { return args != null && i < args.size() ? args.get(i) : null; }

    /** 문자열 인자(필수). */
    public static String str(List<Object> args, int i, String what) {
        Object v = at(args, i);
        if (!(v instanceof String s)) throw new IllegalArgumentException(what + " must be a string");
        return s;
    }

    /** 문자열 인자(없으면 def). 숫자/불리언은 글자로 바꾼다. */
    public static String optStr(List<Object> args, int i, String def) {
        Object v = at(args, i);
        if (v == null) return def;
        if (v instanceof String s) return s;
        if (v instanceof Number || v instanceof Boolean) return String.valueOf(v);
        throw new IllegalArgumentException("argument " + (i + 1) + " must be a string");
    }

    public static double num(List<Object> args, int i, String what) {
        Object v = at(args, i);
        if (!(v instanceof Number n) || Double.isNaN(n.doubleValue())) throw new IllegalArgumentException(what + " must be a number");
        return n.doubleValue();
    }

    public static int integer(List<Object> args, int i, String what) {
        double d = num(args, i, what);
        if (d != Math.rint(d) || Math.abs(d) > Integer.MAX_VALUE) throw new IllegalArgumentException(what + " must be an integer");
        return (int) d;
    }

    /** 객체 인자(없으면 빈 Map). */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> opts(List<Object> args, int i) {
        Object v = at(args, i);
        if (v == null) return Map.of();
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("argument " + (i + 1) + " must be an object");
        return (Map<String, Object>) m;
    }

    public static double optNum(Map<String, Object> m, String key, double def) {
        Object v = m.get(key);
        if (v == null) return def;
        if (!(v instanceof Number n) || Double.isNaN(n.doubleValue())) throw new IllegalArgumentException(key + " must be a number");
        return n.doubleValue();
    }
}
