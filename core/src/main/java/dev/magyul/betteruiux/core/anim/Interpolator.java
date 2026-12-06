package dev.magyul.betteruiux.core.anim;

import dev.magyul.betteruiux.core.layout.Colors;
import dev.magyul.betteruiux.core.style.CssMath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 스타일 값(문자열) 보간. 색상은 채널별, 숫자는 선형, 공백으로 나뉜 여러 값({@code margin: 4 8}, {@code box-shadow})은 항목별,
 * 그 외는 50% 지점에서 값이 바뀐다(이산).
 */
public final class Interpolator {
    private Interpolator() {}

    /** 값이 없을 때 쓰는 기본값(전환/키프레임의 암묵적 시작·끝). 색상류는 기본값이 없다. */
    public static final Map<String, String> DEFAULTS = Map.ofEntries(
            Map.entry("opacity", "1"), Map.entry("translate-x", "0"), Map.entry("translate-y", "0"),
            Map.entry("scale", "1"), Map.entry("rotate", "0"), Map.entry("transform", "none"), Map.entry("translate", "0px 0px"),
            Map.entry("transform-origin", "50% 50%"), Map.entry("filter", "none"),
            Map.entry("margin", "0"), Map.entry("padding", "0"), Map.entry("gap", "0"), Map.entry("row-gap", "0"),
            Map.entry("column-gap", "0"), Map.entry("x", "0"), Map.entry("y", "0"), Map.entry("font-size", "8"),
            Map.entry("letter-spacing", "0"), Map.entry("border-radius", "0"), Map.entry("outline-width", "0"),
            Map.entry("outline-offset", "0"), Map.entry("min-width", "0"), Map.entry("min-height", "0"));

    /** 그리기 때 적용되는 전환/애니메이션 속성(레이아웃을 바꾸지 않는다). */
    public static final Set<String> ANIMATABLE = Set.of(
            "opacity", "translate-x", "translate-y", "scale", "rotate",
            "background", "color", "border-color", "tint", "border",
            "border-radius", "box-shadow", "outline-color", "outline-width", "outline-offset",
            "transform", "translate", "transform-origin", "filter", "background-image", "image-shader");

    /** 레이아웃을 바꾸는 전환/애니메이션 속성: 움직이는 동안 매 프레임 다시 배치한다. */
    public static final Set<String> LAYOUT = Set.of(
            "width", "height", "min-width", "max-width", "min-height", "max-height", "margin", "padding",
            "gap", "row-gap", "column-gap", "x", "y", "font-size", "letter-spacing", "line-height");

    public static String lerp(String a, String b, double t) {
        if (a.equals(b)) return b;
        t = Math.max(0, Math.min(1, t));
        Integer ca = Colors.tryParse(a), cb = Colors.tryParse(b);
        if (ca != null && cb != null) return color(ca, cb, t);
        Double na = number(a), nb = number(b);
        if (na != null && nb != null) return format(na + (nb - na) * t);
        String one = single(a, b, t);
        if (one != null) return one;
        String sh = shaders(a, b, t);
        if (sh != null) return sh;
        String fn = functions(a, b, t);
        if (fn != null) return fn;
        String multi = multi(a, b, t);
        if (multi != null) return multi;
        return t < 0.5 ? a : b;
    }

    /**
     * 함수 목록({@code transform: translate(10px) rotate(45deg)})을 함수별·인자별로 보간한다. 두 값의 함수 이름과 인자 개수·단위가 같아야 하고,
     * 한쪽이 {@code none} 이면 다른 쪽과 같은 모양의 "변환 없음"으로 본다. 해당하지 않으면 null.
     */
    private static String functions(String a, String b, double t) {
        boolean noneA = a.trim().equalsIgnoreCase("none"), noneB = b.trim().equalsIgnoreCase("none");
        if (noneA && noneB) return null;
        if (!(noneA ? b : a).contains("(")) return null;
        List<String> ta = noneA ? null : CssMath.tokens(a), tb = noneB ? null : CssMath.tokens(b);
        List<String> ref = ta != null ? ta : tb;
        if (ta != null && tb != null && ta.size() != tb.size()) return null;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < ref.size(); i++) {
            String[] fa = ta == null ? null : fnParts(ta.get(i)), fb = tb == null ? null : fnParts(tb.get(i));
            String[] some = fa != null ? fa : fb;
            if (some == null || (ta != null && fa == null) || (tb != null && fb == null)) return null;
            if (fa == null) fa = identity(fb);
            if (fb == null) fb = identity(fa);
            if (!fa[0].equalsIgnoreCase(fb[0]) || fa.length != fb.length) return null;
            if (out.length() > 0) out.append(' ');
            out.append(fa[0]).append('(');
            for (int k = 1; k < fa.length; k++) {
                Double x = unitNumber(fa[k]), y = unitNumber(fb[k]);
                String ux = unit(fa[k]), uy = unit(fb[k]);
                if (x == null || y == null) return null;
                if (!ux.equals(uy)) {                              // 0 은 단위가 없어도 된다
                    if (x == 0 && ux.isEmpty()) ux = uy;
                    else if (y == 0 && uy.isEmpty()) uy = ux;
                    else if (angle(ux) && angle(uy)) {             // deg ↔ turn 등: 도로 맞춘다(code-issues 8.14-5)
                        x = toDeg(x, ux);
                        y = toDeg(y, uy);
                        ux = uy = "deg";
                    } else return null;
                }
                if (k > 1) out.append(", ");
                out.append(format(x + (y - x) * t)).append(ux);
            }
            out.append(')');
        }
        return out.toString();
    }

    /**
     * 경로와 인자 개수가 같은 두 {@code shader("경로", 값…)} 를 인자마다 보간한다(F10f): 색은 색끼리, 숫자(1~4 개, 단위 같음)는 숫자끼리,
     * 그 밖({@code url()} 이미지 등)은 중간에서 바뀐다. 해당하지 않으면 null(값 전체가 중간에서 바뀐다).
     */
    private static String shaders(String a, String b, double t) {
        if (!dev.magyul.betteruiux.core.render.ShaderValues.isShader(a) || !dev.magyul.betteruiux.core.render.ShaderValues.isShader(b)) return null;
        List<String> pa = dev.magyul.betteruiux.core.style.Selector.splitList(a.trim().substring(a.trim().indexOf('(') + 1, a.trim().length() - 1));
        List<String> pb = dev.magyul.betteruiux.core.style.Selector.splitList(b.trim().substring(b.trim().indexOf('(') + 1, b.trim().length() - 1));
        if (pa.isEmpty() || pa.size() != pb.size() || !pa.get(0).trim().equals(pb.get(0).trim())) return null;
        StringBuilder out = new StringBuilder("shader(").append(pa.get(0).trim());
        for (int i = 1; i < pa.size(); i++) {
            String x = pa.get(i).trim(), y = pb.get(i).trim();
            out.append(", ");
            Integer cx = Colors.tryParse(x), cy = Colors.tryParse(y);
            if (cx != null && cy != null) {
                out.append(color(cx, cy, t));
                continue;
            }
            List<String> tx = CssMath.tokens(x), ty = CssMath.tokens(y);
            boolean numeric = tx.size() == ty.size() && !tx.isEmpty();
            for (int k = 0; numeric && k < tx.size(); k++) {
                numeric = unitNumber(tx.get(k)) != null && unitNumber(ty.get(k)) != null && unit(tx.get(k)).equals(unit(ty.get(k)));
            }
            if (!numeric) {
                out.append(t < 0.5 ? x : y);
                continue;
            }
            for (int k = 0; k < tx.size(); k++) {
                double u = unitNumber(tx.get(k)), v = unitNumber(ty.get(k));
                if (k > 0) out.append(' ');
                out.append(format(u + (v - u) * t)).append(unit(tx.get(k)));
            }
        }
        return out.append(')').toString();
    }

    /** {@code name(a, b)} → {name, a, b}. 함수 꼴이 아니면 null. */
    private static String[] fnParts(String tok) {
        int open = tok.indexOf('(');
        if (open <= 0 || !tok.endsWith(")")) return null;
        List<String> out = new ArrayList<>();
        out.add(tok.substring(0, open).trim());
        for (String p : tok.substring(open + 1, tok.length() - 1).split(",")) {
            for (String q : p.trim().split("\\s+")) if (!q.isEmpty()) out.add(q);
        }
        return out.toArray(new String[0]);
    }

    /** 같은 함수의 "변환 없음" 인자: scale 은 1, matrix 는 단위 행렬, 그 밖(이동/회전/기울이기)은 0. */
    private static String[] identity(String[] fn) {
        String[] r = fn.clone();
        String name = fn[0].toLowerCase(java.util.Locale.ROOT);
        for (int k = 1; k < r.length; k++) {
            boolean unit1 = name.startsWith("scale") || (name.equals("matrix") && (k == 1 || k == 4))
                    || name.equals("brightness") || name.equals("contrast") || name.equals("saturate") || name.equals("opacity");
            String one = unit1 ? "1" : "0";
            r[k] = one + unit(fn[k]);
        }
        return r;
    }

    /** 공백으로 나뉜 값을 항목별로 보간한다(개수가 다르면 1~4값을 CSS 규칙대로 4개로 펼쳐 맞춘다). 못 하면 null. */
    private static String multi(String a, String b, double t) {
        List<String> ta = CssMath.tokens(a), tb = CssMath.tokens(b);
        if (ta.size() < 2 && tb.size() < 2) return null;
        if (ta.size() != tb.size()) {
            if (ta.size() > 4 || tb.size() > 4) return null;
            ta = expand4(ta);
            tb = expand4(tb);
            if (ta == null || tb == null) return null;
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < ta.size(); i++) {
            String x = ta.get(i), y = tb.get(i);
            Integer cx = Colors.tryParse(x), cy = Colors.tryParse(y);
            if (cx != null && cy != null) {
                out.add(color(cx, cy, t));
                continue;
            }
            Double nx = unitNumber(x), ny = unitNumber(y);
            String ux = unit(x), uy = unit(y);
            // 0 은 단위가 없어도 된다(CSS 와 같다, functions() 와 같은 규칙): translate: 0 -8px → 0 0 이 전에는 중간에서 툭 바뀌었다
            if (nx != null && ny != null && !ux.equals(uy)) {
                if (nx == 0 && ux.isEmpty()) ux = uy;
                else if (ny == 0 && uy.isEmpty()) uy = ux;
            }
            if (nx == null || ny == null || !ux.equals(uy)) {
                if (!x.equals(y)) return null;                       // 항목 하나라도 보간 불가면 전체를 이산으로
                out.add(x);
                continue;
            }
            out.add(format(nx + (ny - nx) * t) + ux);
        }
        return String.join(" ", out);
    }

    private static List<String> expand4(List<String> t) {
        for (String s : t) if (Colors.tryParse(s) != null || unitNumber(s) == null) return null;       // 색이 섞인 값은 펼치지 않는다
        return switch (t.size()) {
            case 1 -> List.of(t.get(0), t.get(0), t.get(0), t.get(0));
            case 2 -> List.of(t.get(0), t.get(1), t.get(0), t.get(1));
            case 3 -> List.of(t.get(0), t.get(1), t.get(2), t.get(1));
            case 4 -> t;
            default -> null;
        };
    }

    private static String color(int a, int b, double t) {
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= (int) Math.round(ca + (cb - ca) * t) << shift;
        }
        return Colors.toCssFull(out);
    }

    private static Double number(String s) {
        if (!looksNumeric(s)) return null;               // 여러 값(box-shadow 등)이나 이름 값에서 예외를 던지지 않게 먼저 걸러 낸다
        try {
            return Double.parseDouble(s.trim().replace("px", "").replace("deg", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 숫자 하나(부호·소수점·지수, 뒤에 px/deg)로만 이루어졌을 법한 글자인가. 가운데 공백이나 쉼표, 괄호가 있으면 아니다. */
    private static boolean looksNumeric(String s) {
        String t = s.trim();
        if (t.isEmpty()) return false;
        char c0 = t.charAt(0);
        if (!(c0 >= '0' && c0 <= '9') && c0 != '-' && c0 != '+' && c0 != '.') return false;
        for (int i = 1; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == ' ' || c == ',' || c == '(' || c == '#' || c == '%') return false;
        }
        return true;
    }

    /** 숫자 + 선택적 단위({@code px % deg}). */
    /**
     * 단위가 붙은 숫자 하나끼리(code-issues 8.14-5): 단위가 같으면 그 단위로({@code opacity: 50%} → {@code 100%}, {@code 10em} → {@code 20em}),
     * 둘 다 각도면 도로 바꿔 보간한다({@code 90deg} ↔ {@code 0.5turn}). 해당하지 않으면 null.
     */
    private static String single(String a, String b, double t) {
        String ta = a.trim(), tb = b.trim();
        if (ta.isEmpty() || tb.isEmpty() || ta.indexOf(' ') >= 0 || tb.indexOf(' ') >= 0 || ta.contains("(") || tb.contains("(")) return null;
        String ua = unit(ta), ub = unit(tb);
        if (ua.isEmpty() && ub.isEmpty()) return null;
        Double x = unitNumber(ta), y = unitNumber(tb);
        if (x == null || y == null) return null;
        if (ua.equals(ub)) return format(x + (y - x) * t) + ua;
        if (angle(ua) && angle(ub)) {
            double dx = toDeg(x, ua), dy = toDeg(y, ub);
            return format(dx + (dy - dx) * t) + "deg";
        }
        return null;
    }

    private static boolean angle(String u) { return u.equals("deg") || u.equals("turn") || u.equals("rad") || u.equals("grad"); }

    private static double toDeg(double v, String u) {
        return switch (u) {
            case "turn" -> v * 360;
            case "rad" -> Math.toDegrees(v);
            case "grad" -> v * 0.9;
            default -> v;
        };
    }

    private static Double unitNumber(String s) {
        String u = unit(s);
        try {
            return Double.parseDouble(s.substring(0, s.length() - u.length()).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String unit(String s) {
        String t = s.trim();
        if (t.endsWith("px")) return "px";
        if (t.endsWith("deg")) return "deg";
        if (t.endsWith("%")) return "%";
        if (t.endsWith("turn")) return "turn";
        if (t.endsWith("grad")) return "grad";
        if (t.endsWith("rad")) return "rad";
        if (t.endsWith("rem")) return "rem";
        if (t.endsWith("em")) return "em";
        return "";
    }

    private static String format(double v) {
        if (v == Math.rint(v)) return Long.toString((long) v);
        if (Double.isNaN(v) || Double.isInfinite(v) || Math.abs(v) >= 1e12) return String.format(java.util.Locale.ROOT, "%.4f", v);
        // 소수 4자리로 반올림하고 끝의 0 을 뗀다(0.5000 → 0.5). 애니메이션 중에는 프레임마다 속성마다 불리므로 String.format 을 쓰지 않는다.
        long scaled = Math.round(Math.abs(v) * 10000);
        if (scaled == 0) return "0";
        StringBuilder sb = new StringBuilder(16);
        if (v < 0) sb.append('-');
        sb.append(scaled / 10000);
        int frac = (int) (scaled % 10000);
        if (frac != 0) {
            String f = Integer.toString(10000 + frac).substring(1);
            int end = f.length();
            while (f.charAt(end - 1) == '0') end--;
            sb.append('.').append(f, 0, end);
        }
        return sb.toString();
    }
}
