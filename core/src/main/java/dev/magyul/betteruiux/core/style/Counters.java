package dev.magyul.betteruiux.core.style;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.StyleMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * CSS 카운터({@code counter-reset}, {@code counter-increment}, {@code counter-set}, {@code content: counter(이름)}).
 * 스타일을 문서 순서(부모 → 자식)로 해석하는 동안 {@link #enter}/{@link #leave} 로 따라가며 값을 센다.
 *
 * <p>범위: {@code counter-reset} 은 그 요소의 부모 안에서 통하는 새 카운터를 만든다(형제와 그 자손이 함께 쓴다). 부모를 벗어나면 없어지고,
 * 안쪽 요소가 같은 이름을 다시 reset 하면 중첩된다({@code counters()} 가 "1.2.3" 처럼 이어 붙인다).
 */
public final class Counters {
    private static final Object ROOT = new Object();
    private final Map<String, Deque<int[]>> stacks = new HashMap<>();
    /** 카운터를 가진 범위(부모 상자) → 그 범위에서 만든 이름과 그 인스턴스. */
    private final Map<Object, Map<String, int[]>> owned = new IdentityHashMap<>();

    public void clear() {
        stacks.clear();
        owned.clear();
    }

    /** 요소에 들어설 때: reset → increment → set 순서로 적용한다(그 뒤에 이 요소의 ::before 가 값을 읽는다). */
    public void enter(LayoutBox b) {
        StyleMap s = b.style;
        String reset = s.get("counter-reset"), inc = s.get("counter-increment"), set = s.get("counter-set");
        if (reset == null && inc == null && set == null) return;
        Object scope = b.parent == null ? ROOT : b.parent;
        for (Object[] e : pairs(reset, 0)) {
            String name = (String) e[0];
            Map<String, int[]> mine = owned.computeIfAbsent(scope, k -> new HashMap<>());
            int[] existing = mine.get(name);
            if (existing != null) {
                existing[0] = (Integer) e[1];                 // 같은 범위의 형제가 다시 reset: 값만 되돌린다
            } else {
                int[] c = {(Integer) e[1]};
                mine.put(name, c);
                stacks.computeIfAbsent(name, k -> new ArrayDeque<>()).push(c);
            }
        }
        for (Object[] e : pairs(inc, 1)) {
            int[] c = instance((String) e[0]);
            c[0] = clamp((long) c[0] + (Integer) e[1]);       // 넘치면 int 끝에서 멈춘다(음수로 감기지 않게)
        }
        for (Object[] e : pairs(set, 0)) instance((String) e[0])[0] = (Integer) e[1];
    }

    /** 요소의 자식을 다 본 뒤: 이 요소를 범위로 만든 카운터를 없앤다. */
    public void leave(LayoutBox b) {
        Map<String, int[]> mine = owned.remove(b);
        if (mine == null) return;
        for (Map.Entry<String, int[]> e : mine.entrySet()) {
            Deque<int[]> st = stacks.get(e.getKey());
            if (st != null) st.remove(e.getValue());
        }
    }

    private int[] instance(String name) {
        Deque<int[]> st = stacks.computeIfAbsent(name, k -> new ArrayDeque<>());
        if (st.isEmpty()) {                                    // reset 없이 쓰면 문서 전체에서 통하는 카운터가 생긴다
            int[] c = {0};
            owned.computeIfAbsent(ROOT, k -> new HashMap<>()).put(name, c);
            st.push(c);
        }
        return st.peek();
    }

    /** {@code 이름 [숫자] 이름 [숫자] …} → {이름, 숫자}. */
    private static List<Object[]> pairs(String v, int def) {
        List<Object[]> out = new ArrayList<>();
        if (v == null || v.isBlank() || v.trim().equalsIgnoreCase("none")) return out;
        List<String> t = CssMath.tokens(v.trim());
        for (int i = 0; i < t.size(); i++) {
            String name = t.get(i);
            int n = def;
            if (i + 1 < t.size() && t.get(i + 1).matches("[-+]?[0-9]+")) n = parseClamped(t.get(++i));
            if (!name.matches("[-+]?[0-9]+")) out.add(new Object[] {name, n});
        }
        return out;
    }

    /** 정수 글자 → int. 범위를 넘으면(long 도 넘는 긴 숫자 포함) int 끝 값으로 자른다. 던지지 않는다. */
    static int parseClamped(String digits) {
        String d = digits.startsWith("+") ? digits.substring(1) : digits;
        try {
            return clamp(Long.parseLong(d));
        } catch (NumberFormatException e) {
            return d.startsWith("-") ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        }
    }

    private static int clamp(long v) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
    }

    /** {@code counter(이름, 모양)}: 가장 안쪽 카운터의 값(없으면 0). */
    public String value(String name, String style) {
        Deque<int[]> st = stacks.get(name);
        return format(st == null || st.isEmpty() ? 0 : st.peek()[0], style);
    }

    /** {@code counters(이름, "구분자", 모양)}: 바깥쪽부터 안쪽까지 이어 붙인다("1.2.3"). */
    public String values(String name, String separator, String style) {
        Deque<int[]> st = stacks.get(name);
        if (st == null || st.isEmpty()) return format(0, style);
        StringBuilder sb = new StringBuilder();
        java.util.Iterator<int[]> it = st.descendingIterator();
        while (it.hasNext()) {
            if (sb.length() > 0) sb.append(separator);
            sb.append(format(it.next()[0], style));
        }
        return sb.toString();
    }

    static String format(int n, String style) {
        String s = style == null ? "decimal" : style.trim().toLowerCase(java.util.Locale.ROOT);
        switch (s) {
            case "decimal-leading-zero": {
                long a = Math.abs((long) n);                    // int 최솟값도 부호가 뒤집히지 않게
                return (n < 0 ? "-" : "") + (a < 10 ? "0" : "") + a;
            }
            case "lower-alpha", "lower-latin": return n < 1 ? Integer.toString(n) : alpha(n, 'a');
            case "upper-alpha", "upper-latin": return n < 1 ? Integer.toString(n) : alpha(n, 'A');
            case "lower-roman": return n < 1 || n > 3999 ? Integer.toString(n) : roman(n).toLowerCase(java.util.Locale.ROOT);
            case "upper-roman": return n < 1 || n > 3999 ? Integer.toString(n) : roman(n);
            case "disc": return "•";
            case "circle": return "◦";
            case "square": return "▪";
            case "none": return "";
            default: return Integer.toString(n);
        }
    }

    private static String alpha(int n, char first) {
        StringBuilder sb = new StringBuilder();
        while (n > 0) {
            n--;
            sb.insert(0, (char) (first + n % 26));
            n /= 26;
        }
        return sb.toString();
    }

    private static String roman(int n) {
        int[] v = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] r = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length; i++) {
            while (n >= v[i]) {
                sb.append(r[i]);
                n -= v[i];
            }
        }
        return sb.toString();
    }
}
