package dev.magyul.betteruiux.core.doc;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 바인딩 필터: {@code {player.health | round}}, {@code {coins | number}}, {@code {name | default:'-'}}.
 * 모드는 {@link #register} 로 더한다(내장 이름은 덮어쓸 수 없다). 모르는 필터는 값을 그대로 돌려준다(작성 검사가 경고한다).
 */
public final class BindFilters {
    private BindFilters() {}

    /** 필터 하나: 입력 값과 인자({@code :} 뒤의 값들)로 새 값을 만든다. 예외를 던지면 결과는 null. */
    @FunctionalInterface
    public interface Filter {
        Object apply(Object input, List<Object> args);
    }

    private static final Map<String, Filter> BUILTIN = Map.ofEntries(
            Map.entry("round", (v, a) -> round(v, a, Math::round)),
            Map.entry("floor", (v, a) -> num(v, Math::floor)),
            Map.entry("ceil", (v, a) -> num(v, Math::ceil)),
            Map.entry("abs", (v, a) -> num(v, Math::abs)),
            Map.entry("fixed", (v, a) -> fixed(BindExpr.num(v), digits(a, 0))),
            Map.entry("number", BindFilters::grouped),
            Map.entry("percent", (v, a) -> fixed(BindExpr.num(v) * 100, digits(a, 0)) + "%"),
            Map.entry("upper", (v, a) -> UiDocument.dataText(v).toUpperCase(Locale.ROOT)),
            Map.entry("lower", (v, a) -> UiDocument.dataText(v).toLowerCase(Locale.ROOT)),
            Map.entry("trim", (v, a) -> UiDocument.dataText(v).trim()),
            Map.entry("length", (v, a) -> v instanceof List<?> l ? (double) l.size() : v instanceof Map<?, ?> m ? (double) m.size()
                    : (double) UiDocument.dataText(v).length()),
            Map.entry("default", (v, a) -> v == null || (v instanceof CharSequence s && s.length() == 0) ? (a.isEmpty() ? "" : a.get(0)) : v),
            Map.entry("join", (v, a) -> {
                if (!(v instanceof List<?> l)) return v;
                StringBuilder sb = new StringBuilder();
                String sep = a.isEmpty() ? ", " : UiDocument.dataText(a.get(0));
                for (int i = 0; i < l.size(); i++) sb.append(i == 0 ? "" : sep).append(UiDocument.dataText(l.get(i)));
                return sb.toString();
            }),
            Map.entry("json", (v, a) -> dev.magyul.betteruiux.core.script.Json.write(v)),
            Map.entry("count", BindFilters::count),
            Map.entry("clock", BindFilters::clock));

    private static final Map<String, Filter> REGISTERED = new ConcurrentHashMap<>();

    /** @throws IllegalArgumentException 이름이 내장 필터와 같거나 형식이 틀렸을 때 */
    public static void register(String name, Filter filter) {
        if (name == null || !name.matches("[A-Za-z_][A-Za-z0-9_-]*") || BUILTIN.containsKey(name)) {
            throw new IllegalArgumentException("invalid filter name: " + name);
        }
        REGISTERED.put(name, filter);
    }

    public static void unregister(String name) { REGISTERED.remove(name); }

    public static boolean has(String name) { return BUILTIN.containsKey(name) || REGISTERED.containsKey(name); }

    /** 내장 필터 이름(문서·자동 완성용). */
    public static Set<String> builtinNames() { return new java.util.TreeSet<>(BUILTIN.keySet()); }

    static Object apply(String name, Object input, List<Object> args) {
        Filter f = BUILTIN.get(name);
        if (f == null) f = REGISTERED.get(name);
        if (f == null) return input;
        try {
            return f.apply(input, args);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Object num(Object v, java.util.function.DoubleUnaryOperator op) {
        double d = BindExpr.num(v);
        return Double.isNaN(d) ? v : op.applyAsDouble(d);
    }

    private static Object round(Object v, List<Object> a, java.util.function.DoubleFunction<Long> op) {
        double d = BindExpr.num(v);
        if (Double.isNaN(d)) return v;
        int n = digits(a, 0);
        double scale = Math.pow(10, n);
        return op.apply(d * scale) / scale;
    }

    private static int digits(List<Object> a, int def) {
        if (a.isEmpty()) return def;
        double d = BindExpr.num(a.get(0));
        return Double.isNaN(d) ? def : (int) Math.max(0, Math.min(10, d));
    }

    private static String fixed(double d, int n) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return "";
        return String.format(Locale.ROOT, "%." + n + "f", d);
    }

    /** 천 단위 쉼표: {@code 1234567.5 → 1,234,567.5}. 인자로 소수 자리 수를 줄 수 있다. */
    private static Object grouped(Object v, List<Object> a) {
        double d = BindExpr.num(v);
        if (Double.isNaN(d) || Double.isInfinite(d)) return v;
        String text = a.isEmpty() ? UiDocument.dataText(d) : fixed(d, digits(a, 0));
        boolean neg = text.startsWith("-");
        if (neg) text = text.substring(1);
        int dot = text.indexOf('.');
        String whole = dot < 0 ? text : text.substring(0, dot), frac = dot < 0 ? "" : text.substring(dot);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < whole.length(); i++) {
            if (i > 0 && (whole.length() - i) % 3 == 0) sb.append(',');
            sb.append(whole.charAt(i));
        }
        return (neg ? "-" : "") + sb + frac;
    }

    /** 목록의 항목 수. 인자로 필드 이름을 주면 그 필드가 참인 항목만 센다: {@code {quests | count:'done'}}. */
    private static Object count(Object v, List<Object> a) {
        if (!(v instanceof List<?> l)) return 0.0;
        if (a.isEmpty()) return (double) l.size();
        String field = UiDocument.dataText(a.get(0));
        int n = 0;
        for (Object item : l) if (BindExpr.truthy(UiDocument.walk(item, field))) n++;
        return (double) n;
    }

    /** 게임 시각(틱 0~23999, 0 = 오전 6시) → {@code HH:MM}. */
    private static Object clock(Object v, List<Object> a) {
        double d = BindExpr.num(v);
        if (Double.isNaN(d)) return v;
        long t = Math.floorMod((long) d + 6000, 24000);
        long minutes = t * 60 / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
