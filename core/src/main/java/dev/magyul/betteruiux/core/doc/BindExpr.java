package dev.magyul.betteruiux.core.doc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * 바인딩 식: {@code <if test="...">}, {@code <for each="..." key="...">} 에 쓴다. JS 를 쓰지 않는 작은 재귀 하강 파서다.
 *
 * <p>지원: 숫자, 문자열({@code '..'} {@code ".."}), {@code true false null}, 경로({@code player.health}, {@code quests.0.name},
 * {@code {player.health}} 처럼 중괄호로 감싸도 된다), {@code + - * / %}, {@code == != === !== < <= > >=}, {@code && || !}, {@code ? :}, 괄호.
 * 필터: {@code 값 | 이름[:인자[:인자]]} ({@link BindFilters}). 함수 호출·대입은 없다. 경로 조각은 {@code [A-Za-z_][A-Za-z0-9_]*} 또는 숫자다({@code -} 는 빼기라 이름에 쓸 수 없다).
 *
 * <p>값: {@code Double String Boolean null List Map}(Java 바인딩의 다른 수 타입은 수로 본다). 참/거짓은 JS 와 같고,
 * <b>빈 배열·빈 객체는 거짓</b>이다(UI 에서 "목록이 있으면" 을 쓰기 쉽게). 0 으로 나누면 null.
 */
public final class BindExpr {
    private static final int MAX_LENGTH = 2048, MAX_DEPTH = 64, CACHE = 512;

    private static final Map<String, BindExpr> PARSED = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, BindExpr> e) { return size() > CACHE; }
    });

    /** 경로 토큰의 원문 위치: 고쳐 쓰기({@link #rewrite})에 쓴다. */
    private record Span(int start, int end, String path) {}

    private sealed interface Node permits Lit, Path, Un, Bin, Cond, Filt {}

    private record Lit(Object value) implements Node {}

    private record Path(String path) implements Node {}

    private record Un(char op, Node a) implements Node {}

    private record Bin(String op, Node a, Node b) implements Node {}

    private record Cond(Node test, Node yes, Node no) implements Node {}

    private record Filt(String name, Node input, List<Node> args) implements Node {}

    private final String source;
    private final Node root;
    private final List<Span> spans;
    private final List<String> filters;

    private BindExpr(String source, Node root, List<Span> spans, List<String> filters) {
        this.source = source;
        this.root = root;
        this.spans = List.copyOf(spans);
        this.filters = List.copyOf(filters);
    }

    /** 식에 쓴 필터 이름(원문 순서). */
    public List<String> filters() { return filters; }

    /** @throws IllegalArgumentException 식이 아니면(메시지는 사람이 읽을 이유) */
    public static BindExpr parse(String src) {
        if (src == null) throw new IllegalArgumentException("empty expression");
        BindExpr cached = PARSED.get(src);
        if (cached != null) return cached;
        if (src.length() > MAX_LENGTH) throw new IllegalArgumentException("expression too long");
        Parser p = new Parser(src);
        Node n = p.pipe(0);
        p.ws();
        if (p.i < src.length()) throw p.error("unexpected '" + src.charAt(p.i) + "'");
        BindExpr e = new BindExpr(src, n, p.spans, p.filters);
        PARSED.put(src, e);
        return e;
    }

    /** 식으로 읽히면 그것, 아니면 null. */
    public static BindExpr tryParse(String src) {
        try {
            return parse(src);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public String source() { return source; }

    /** 식 안의 경로 전부(원문 순서). */
    public List<String> paths() {
        List<String> out = new ArrayList<>();
        for (Span s : spans) out.add(s.path());
        return out;
    }

    /** 식이 경로 하나뿐인지({@code quests}, {@code {quests}}). 그렇다면 그 경로, 아니면 null. */
    public String singlePath() { return root instanceof Path p ? p.path() : null; }

    /**
     * 경로를 바꾼 원문. {@code map} 이 null 을 돌려주면 그 경로는 그대로 둔다. 중괄호로 감쌌던 경로는 바뀐 글자로 통째로 바뀐다.
     * 돌려준 글자는 그대로 끼워 넣으므로 경로나 숫자여야 한다.
     */
    public String rewrite(UnaryOperator<String> map) {
        if (spans.isEmpty()) return source;
        StringBuilder sb = new StringBuilder();
        int at = 0;
        for (Span s : spans) {
            String r = map.apply(s.path());
            if (r == null) continue;
            sb.append(source, at, s.start()).append(r);
            at = s.end();
        }
        sb.append(source, at, source.length());
        return sb.toString();
    }

    /** @param lookup 경로 → 값(모르면 null) */
    public Object eval(Function<String, Object> lookup) { return eval(root, lookup, 0); }

    public boolean test(Function<String, Object> lookup) { return truthy(eval(lookup)); }

    // ---- 값 규칙 ----

    public static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) {
            double d = n.doubleValue();
            return d != 0 && !Double.isNaN(d);
        }
        if (v instanceof CharSequence s) return s.length() > 0;
        if (v instanceof List<?> l) return !l.isEmpty();
        if (v instanceof Map<?, ?> m) return !m.isEmpty();
        return true;
    }

    /** 수로: 수, 수 모양의 글자, 참/거짓(1/0). 아니면 NaN. */
    static double num(Object v) {
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof Boolean b) return b ? 1 : 0;
        if (v == null) return 0;
        if (v instanceof CharSequence s) {
            String t = s.toString().trim();
            if (t.isEmpty()) return 0;
            try {
                return Double.parseDouble(t);
            } catch (NumberFormatException e) {
                return Double.NaN;
            }
        }
        return Double.NaN;
    }

    private static boolean numeric(Object v) { return v instanceof Number || v instanceof Boolean; }

    private static Object eval(Node n, Function<String, Object> lookup, int depth) {
        if (depth > MAX_DEPTH) return null;
        int d = depth + 1;
        if (n instanceof Lit l) return l.value();
        if (n instanceof Path p) {
            Object v = lookup.apply(p.path());
            return v instanceof Number num && !(v instanceof Double) ? num.doubleValue() : v;
        }
        if (n instanceof Un u) {
            Object a = eval(u.a(), lookup, d);
            return switch (u.op()) {
                case '!' -> !truthy(a);
                case '-' -> -num(a);
                default -> num(a);
            };
        }
        if (n instanceof Cond c) return truthy(eval(c.test(), lookup, d)) ? eval(c.yes(), lookup, d) : eval(c.no(), lookup, d);
        if (n instanceof Filt f) {
            Object in = eval(f.input(), lookup, d);
            List<Object> args = new ArrayList<>(f.args().size());
            for (Node a : f.args()) args.add(eval(a, lookup, d));
            return BindFilters.apply(f.name(), in, args);
        }
        Bin b = (Bin) n;
        switch (b.op()) {
            case "&&": {
                Object a = eval(b.a(), lookup, d);
                return truthy(a) ? eval(b.b(), lookup, d) : a;
            }
            case "||": {
                Object a = eval(b.a(), lookup, d);
                return truthy(a) ? a : eval(b.b(), lookup, d);
            }
            default:
        }
        Object a = eval(b.a(), lookup, d), c = eval(b.b(), lookup, d);
        return switch (b.op()) {
            case "+" -> (a instanceof CharSequence || c instanceof CharSequence) ? UiDocument.dataText(a) + UiDocument.dataText(c) : num(a) + num(c);
            case "-" -> num(a) - num(c);
            case "*" -> num(a) * num(c);
            case "/" -> num(c) == 0 ? null : num(a) / num(c);
            case "%" -> num(c) == 0 ? null : num(a) % num(c);
            case "==", "===" -> same(a, c);
            case "!=", "!==" -> !same(a, c);
            default -> compare(b.op(), a, c);
        };
    }

    private static boolean same(Object a, Object b) {
        if (a == null || b == null) return a == b;
        if (numeric(a) || numeric(b)) return num(a) == num(b);
        return UiDocument.dataText(a).equals(UiDocument.dataText(b));
    }

    private static boolean compare(String op, Object a, Object b) {
        int c;
        if (a instanceof CharSequence && b instanceof CharSequence) {
            c = a.toString().compareTo(b.toString());
        } else {
            double x = num(a), y = num(b);
            if (Double.isNaN(x) || Double.isNaN(y)) return false;
            c = Double.compare(x, y);
        }
        return switch (op) {
            case "<" -> c < 0;
            case "<=" -> c <= 0;
            case ">" -> c > 0;
            default -> c >= 0;
        };
    }

    // ---- 파서 ----

    private static final class Parser {
        final String s;
        int i;
        final List<Span> spans = new ArrayList<>();
        final List<String> filters = new ArrayList<>();

        Parser(String s) { this.s = s; }

        /** {@code 식 | 필터[:인자]...} (가장 낮은 우선순위, {@code ||} 와 구분한다). */
        Node pipe(int depth) {
            Node n = expr(depth + 1);
            while (true) {
                ws();
                if (i >= s.length() || s.charAt(i) != '|' || (i + 1 < s.length() && s.charAt(i + 1) == '|')) return n;
                i++;
                ws();
                int start = i;
                if (i >= s.length() || !identStart(s.charAt(i))) throw error("expected a filter name");
                while (i < s.length() && (identPart(s.charAt(i)) || s.charAt(i) == '-')) i++;
                String name = s.substring(start, i);
                filters.add(name);
                List<Node> args = new ArrayList<>();
                while (eat(":")) args.add(unary(depth + 1));
                n = new Filt(name, n, args);
            }
        }

        IllegalArgumentException error(String m) { return new IllegalArgumentException(m + " (" + (i + 1) + ")"); }

        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        boolean eat(String t) {
            ws();
            if (s.startsWith(t, i)) {
                i += t.length();
                return true;
            }
            return false;
        }

        Node expr(int depth) {
            if (depth > MAX_DEPTH) throw error("too deep");
            Node test = or(depth + 1);
            if (eat("?")) {
                Node yes = expr(depth + 1);
                if (!eat(":")) throw error("expected ':'");
                return new Cond(test, yes, expr(depth + 1));
            }
            return test;
        }

        Node or(int depth) {
            Node a = and(depth);
            while (eat("||")) a = new Bin("||", a, and(depth));
            return a;
        }

        Node and(int depth) {
            Node a = eq(depth);
            while (eat("&&")) a = new Bin("&&", a, eq(depth));
            return a;
        }

        Node eq(int depth) {
            Node a = cmp(depth);
            while (true) {
                String op = eat("===") ? "===" : eat("!==") ? "!==" : eat("==") ? "==" : eat("!=") ? "!=" : null;
                if (op == null) return a;
                a = new Bin(op, a, cmp(depth));
            }
        }

        Node cmp(int depth) {
            Node a = add(depth);
            while (true) {
                String op = eat("<=") ? "<=" : eat(">=") ? ">=" : eat("<") ? "<" : eat(">") ? ">" : null;
                if (op == null) return a;
                a = new Bin(op, a, add(depth));
            }
        }

        Node add(int depth) {
            Node a = mul(depth);
            while (true) {
                String op = eat("+") ? "+" : eat("-") ? "-" : null;
                if (op == null) return a;
                a = new Bin(op, a, mul(depth));
            }
        }

        Node mul(int depth) {
            Node a = unary(depth);
            while (true) {
                String op = eat("*") ? "*" : eat("/") ? "/" : eat("%") ? "%" : null;
                if (op == null) return a;
                a = new Bin(op, a, unary(depth));
            }
        }

        Node unary(int depth) {
            if (depth > MAX_DEPTH) throw error("too deep");
            ws();
            if (i < s.length()) {
                char c = s.charAt(i);
                if (c == '!' && !s.startsWith("!=", i)) {
                    i++;
                    return new Un('!', unary(depth + 1));
                }
                if (c == '-' || c == '+') {
                    i++;
                    return new Un(c, unary(depth + 1));
                }
            }
            return primary(depth);
        }

        Node primary(int depth) {
            ws();
            if (i >= s.length()) throw error("unexpected end");
            char c = s.charAt(i);
            if (c == '(') {
                i++;
                Node n = pipe(depth + 1);                               // 괄호 안에서는 필터도 쓸 수 있다: (xs | count) > 0
                if (!eat(")")) throw error("expected ')'");
                return n;
            }
            if (c == '\'' || c == '"') return new Lit(string(c));
            if (Character.isDigit(c) || (c == '.' && i + 1 < s.length() && Character.isDigit(s.charAt(i + 1)))) return new Lit(number());
            if (c == '{') {                                           // {경로}: 문서의 바인딩 표기 그대로
                int start = i++;
                ws();
                String p = pathText();
                ws();
                if (i >= s.length() || s.charAt(i) != '}') throw error("expected '}'");
                i++;
                spans.add(new Span(start, i, p));
                return new Path(p);
            }
            if (identStart(c)) {
                int start = i;
                String p = pathText();
                switch (p) {
                    case "true": return new Lit(Boolean.TRUE);
                    case "false": return new Lit(Boolean.FALSE);
                    case "null", "undefined": return new Lit(null);
                    default:
                }
                spans.add(new Span(start, i, p));
                return new Path(p);
            }
            throw error("unexpected '" + c + "'");
        }

        String pathText() {
            int start = i;
            if (i >= s.length() || !identStart(s.charAt(i))) throw error("expected a name");
            while (true) {
                if (i < s.length() && Character.isDigit(s.charAt(i))) {
                    while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
                } else {
                    if (i >= s.length() || !identStart(s.charAt(i))) throw error("expected a name");
                    while (i < s.length() && identPart(s.charAt(i))) i++;
                }
                if (i + 1 < s.length() && s.charAt(i) == '.' && (identStart(s.charAt(i + 1)) || Character.isDigit(s.charAt(i + 1)))) {
                    i++;
                    continue;
                }
                return s.substring(start, i);
            }
        }

        static boolean identStart(char c) { return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_'; }

        static boolean identPart(char c) { return identStart(c) || (c >= '0' && c <= '9'); }

        String string(char q) {
            StringBuilder sb = new StringBuilder();
            i++;
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == q) return sb.toString();
                if (c == '\\' && i < s.length()) {
                    char e = s.charAt(i++);
                    sb.append(switch (e) {
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        default -> e;
                    });
                } else {
                    sb.append(c);
                }
            }
            throw error("unterminated string");
        }

        Double number() {
            int start = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                i++;
                if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
                while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
            }
            try {
                return Double.parseDouble(s.substring(start, i));
            } catch (NumberFormatException e) {
                throw error("bad number");
            }
        }
    }
}
