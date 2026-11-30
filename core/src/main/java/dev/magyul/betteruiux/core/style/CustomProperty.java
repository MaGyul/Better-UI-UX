package dev.magyul.betteruiux.core.style;

import dev.magyul.betteruiux.core.layout.Colors;
import java.util.List;
import java.util.Locale;

/**
 * {@code @property --이름 { syntax: '<length>'; inherits: false; initial-value: 0px }} 로 등록한 사용자 정의 속성(F10c).
 * 등록한 변수는 타입대로 전환·{@code @keyframes} 로 움직이고, 그 변수를 쓰는 속성이 프레임마다 따라간다.
 * 타입이 맞지 않는 값은 무효라 초기값을 쓴다. {@code inherits: false} 면 부모 값을 물려받지 않는다.
 *
 * @param syntax  {@code *} 또는 {@code <number> | <length> | 낱말} 처럼 {@code |} 로 나눈 목록(소문자)
 * @param initial 초기값(이미 계산한 값). {@code *} 이면 없을 수 있다(null)
 */
public record CustomProperty(String name, String syntax, boolean inherits, String initial) {
    private static final List<String> TYPES = List.of("<number>", "<integer>", "<length>", "<percentage>", "<length-percentage>", "<color>",
            "<angle>", "<time>");

    public boolean universal() { return syntax.equals("*"); }

    /**
     * {@code @property} 본문을 읽는다. 잘못됐으면 {@code problems} 에 까닭을 넣고 null(규칙 전체를 무시한다, CSS 와 같다).
     */
    static CustomProperty parse(String name, String body, List<String> problems) {
        if (!name.startsWith("--") || name.length() < 3) {
            problems.add("name");
            return null;
        }
        String syntax = null, inherits = null, initial = null;
        for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(body)) {
            switch (d.prop().toLowerCase(Locale.ROOT)) {
                case "syntax" -> syntax = unquote(d.value());
                case "inherits" -> inherits = d.value().trim().toLowerCase(Locale.ROOT);
                case "initial-value" -> initial = d.value().trim();
                default -> { }
            }
        }
        if (syntax == null) {
            problems.add("syntax");
            return null;
        }
        syntax = syntax.trim().toLowerCase(Locale.ROOT);
        if (!syntax.equals("*")) {
            for (String part : syntax.split("\\|")) {
                String p = part.trim();
                if (p.isEmpty() || p.startsWith("<") && !TYPES.contains(p) || !p.startsWith("<") && !p.matches("[a-z][a-z0-9-]*")) {
                    problems.add("syntax");
                    return null;
                }
            }
        }
        if (!"true".equals(inherits) && !"false".equals(inherits)) {
            problems.add("inherits");
            return null;
        }
        CustomProperty draft = new CustomProperty(name, syntax, inherits.equals("true"), null);
        if (!draft.universal()) {
            String computed = initial == null || initial.contains("var(") ? null : draft.computed(initial, new CssMath.Env(0, 0));
            if (computed == null) {
                problems.add("initial-value");
                return null;
            }
            initial = computed;
        }
        return new CustomProperty(name, syntax, draft.inherits, initial);
    }

    private static String unquote(String v) {
        String t = v.trim();
        if (t.length() >= 2 && (t.charAt(0) == '"' || t.charAt(0) == '\'') && t.charAt(t.length() - 1) == t.charAt(0)) return t.substring(1, t.length() - 1);
        return t;
    }

    /**
     * 이 타입으로 계산한 값(길이는 px 숫자로, 다른 값은 그대로). 타입에 맞지 않으면 null(무효).
     *
     * @param env 길이 단위를 풀 뷰포트·글꼴 크기
     */
    public String computed(String value, CssMath.Env env) {
        if (value == null) return null;
        String v = value.trim();
        if (universal()) return v;
        String low = v.toLowerCase(Locale.ROOT);
        for (String part : syntax.split("\\|")) {
            String type = part.trim();
            String r = switch (type) {
                case "<number>" -> number(low) != null ? CssMath.fmt(number(low)) : null;
                case "<integer>" -> low.matches("[+-]?[0-9]+") ? String.valueOf(Long.parseLong(low.replace("+", ""))) : null;
                case "<length>" -> length(low, env);
                case "<percentage>" -> low.endsWith("%") && number(low.substring(0, low.length() - 1)) != null ? low : null;
                case "<length-percentage>" -> low.endsWith("%") && number(low.substring(0, low.length() - 1)) != null ? low
                        : low.startsWith("calc(") && low.contains("%") ? low : length(low, env);
                case "<color>" -> Colors.tryParse(v) != null ? v : null;
                case "<angle>" -> unit(low, "deg", "rad", "grad", "turn") || low.equals("0") ? low : null;
                case "<time>" -> unit(low, "ms", "s") ? low : null;
                default -> low.equals(type) ? low : null;          // 낱말
            };
            if (r != null) return r;
        }
        return null;
    }

    private static String length(String low, CssMath.Env env) {
        String r = CssMath.resolve(low, env);
        if (r.endsWith("px")) r = r.substring(0, r.length() - 2);
        Double n = number(r);
        return n == null ? null : CssMath.fmt(n);
    }

    private static boolean unit(String low, String... units) {
        for (String u : units) {
            if (low.endsWith(u) && number(low.substring(0, low.length() - u.length())) != null) {
                // "1s" 가 "ms" 앞에서 걸리지 않게: 단위 앞이 숫자여야 한다
                return true;
            }
        }
        return false;
    }

    private static Double number(String s) {
        try {
            if (s.isEmpty() || !s.matches("[+-]?([0-9]+[.]?[0-9]*|[.][0-9]+)([eE][+-]?[0-9]+)?")) return null;
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code value} 가 이 이름들 중 하나를 {@code var()} 로 쓰는가(대충: 이름이 들어 있는가). */
    static boolean refersTo(String value, java.util.Collection<String> names) {
        if (value == null || !value.contains("var(")) return false;
        for (String n : names) if (value.contains(n)) return true;
        return false;
    }
}
