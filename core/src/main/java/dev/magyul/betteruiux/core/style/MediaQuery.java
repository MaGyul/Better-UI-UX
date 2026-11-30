package dev.magyul.betteruiux.core.style;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code @media} 조건 목록(쉼표 = OR). 뷰포트는 GUI 픽셀 크기다.
 * 지원: 미디어 유형 {@code all screen}(print/speech 는 항상 거짓), {@code not}/{@code only}, {@code and},
 * 특성 {@code width height aspect-ratio orientation} 과 {@code min-/max-} 접두, 범위 문법 {@code (width >= 300px)}·{@code (300px <= width)}·
 * {@code (300px <= width < 800px)}.
 * 모르는 특성은 거짓으로 평가한다(CSS 규정).
 */
public final class MediaQuery {
    private record Feature(String name, String op, String value) {
        boolean eval(int w, int h) {
            String n = name;
            String o = op;
            if (n.startsWith("min-")) { n = n.substring(4); o = ">="; }
            else if (n.startsWith("max-")) { n = n.substring(4); o = "<="; }
            switch (n) {
                case "width": return cmp(w, length(value, w, h), o);
                case "height": return cmp(h, length(value, w, h), o);
                case "aspect-ratio": return cmp((double) w / Math.max(1, h), ratio(value), o);
                case "orientation":
                    return value.equals(w >= h ? "landscape" : "portrait");
                case "hover", "any-hover":                      // 마우스로 조작한다
                    return value.isEmpty() || value.equals("hover");
                case "pointer", "any-pointer":
                    return value.isEmpty() || value.equals("fine");
                case "prefers-reduced-motion":
                    return value.isEmpty() || value.equals("reduce") ? reducedMotion.getAsBoolean() : value.equals("no-preference") && !reducedMotion.getAsBoolean();
                case "prefers-color-scheme":                    // 게임 UI 는 어두운 바탕
                    return value.isEmpty() || value.equals("dark");
                case "gui-scale":
                    return cmp(guiScale.getAsDouble(), Double.parseDouble(value), o);
                default: throw new IllegalStateException("unknown feature");
            }
        }
    }

    private record Alt(boolean negate, boolean typeOk, List<Feature> features, boolean knownFeatures) {
        boolean eval(int w, int h) {
            boolean r = typeOk && knownFeatures;
            if (r) {
                for (Feature f : features) {
                    try {
                        if (!f.eval(w, h)) { r = false; break; }
                    } catch (RuntimeException e) {
                        r = false;
                        break;
                    }
                }
            }
            return negate != r;
        }
    }

    private static volatile java.util.function.DoubleSupplier guiScale = () -> 1;
    private static volatile java.util.function.BooleanSupplier reducedMotion = () -> false;

    /** 게임의 GUI 배율을 알려 주는 함수({@code (min-gui-scale: 3)} 같은 조건에 쓴다). 백엔드가 한 번 정한다. */
    public static void setGuiScale(java.util.function.DoubleSupplier s) { guiScale = s == null ? () -> 1 : s; }

    /** "움직임 줄이기"를 원하는지 알려 주는 함수({@code (prefers-reduced-motion: reduce)}). 정하지 않으면 항상 아니다. */
    public static void setReducedMotion(java.util.function.BooleanSupplier s) { reducedMotion = s == null ? () -> false : s; }

    private static final java.util.Set<String> FEATURES = java.util.Set.of("width", "height", "aspect-ratio", "orientation", "hover", "any-hover",
            "pointer", "any-pointer", "prefers-reduced-motion", "prefers-color-scheme", "gui-scale");

    private final List<Alt> alts;
    private final String source;

    private MediaQuery(List<Alt> alts, String source) {
        this.alts = alts;
        this.source = source;
    }

    @Override public String toString() { return source; }

    public boolean matches(int viewW, int viewH) {
        for (Alt a : alts) if (a.eval(viewW, viewH)) return true;
        return false;
    }

    public static MediaQuery parse(String text) {
        String src = text.trim();
        if (src.isEmpty()) return new MediaQuery(List.of(new Alt(false, true, List.of(), true)), "all");
        List<Alt> alts = new ArrayList<>();
        for (String one : Selector.splitList(src)) alts.add(parseAlt(one, src));
        return new MediaQuery(alts, src);
    }

    private static Alt parseAlt(String one, String whole) {
        List<String> t = CssMath.tokens(one.trim());
        if (t.isEmpty()) throw new IllegalArgumentException(I18n.tr("better_uiux.style.media.empty", whole));
        int i = 0;
        boolean negate = false;
        String first = t.get(0).toLowerCase(Locale.ROOT);
        if (first.equals("not")) { negate = true; i++; }
        else if (first.equals("only")) i++;
        boolean typeOk = true;
        List<Feature> features = new ArrayList<>();
        boolean known = true;
        boolean expectCond = false;
        for (; i < t.size(); i++) {
            String tok = t.get(i);
            String low = tok.toLowerCase(Locale.ROOT);
            if (low.equals("and")) { expectCond = true; continue; }
            if (low.startsWith("(")) {
                List<Feature> f = parseFeature(tok.substring(1, tok.length() - (tok.endsWith(")") ? 1 : 0)).trim(), whole);
                if (f == null) known = false;
                else features.addAll(f);
                expectCond = false;
            } else if (i == (negate || first.equals("only") ? 1 : 0)) {
                typeOk = low.equals("all") || low.equals("screen");
            } else {
                throw new IllegalArgumentException(I18n.tr("better_uiux.style.media.invalid", whole));
            }
        }
        if (expectCond) throw new IllegalArgumentException(I18n.tr("better_uiux.style.media.and_without_condition", whole));
        return new Alt(negate, typeOk, features, known);
    }

    /**
     * {@code min-width: 300px} / {@code width >= 300px} / {@code 300px <= width} / {@code 300px <= width < 800px} / {@code orientation: landscape}.
     * 모르는 특성이면 null. 값이 앞에 오면 연산자를 뒤집고, 양쪽 범위는 두 조건이 된다(8.4-14).
     */
    private static List<Feature> parseFeature(String body, String whole) {
        int colon = body.indexOf(':');
        if (colon > 0) {
            String name = body.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = body.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
            return known(name) ? List.of(new Feature(name, "=", value)) : null;
        }
        List<String> parts = new ArrayList<>();     // 값, 연산자, 값, 연산자, 값 …
        int from = 0;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c != '<' && c != '>' && c != '=') continue;
            String op = i + 1 < body.length() && body.charAt(i + 1) == '=' && c != '=' ? c + "=" : String.valueOf(c);
            parts.add(body.substring(from, i).trim().toLowerCase(Locale.ROOT));
            parts.add(op);
            i += op.length() - 1;
            from = i + 1;
        }
        parts.add(body.substring(from).trim().toLowerCase(Locale.ROOT));
        if (parts.size() == 1) {
            String bare = parts.get(0);
            if (bare.equals("width") || bare.equals("height")) return List.of(new Feature(bare, ">", "0"));
            if (FEATURES.contains(bare)) return List.of(new Feature(bare, "=", ""));      // (hover) 처럼 값 없이 쓰면 "그 기능이 있는가"
            return null;
        }
        for (int i = 0; i < parts.size(); i += 2) {
            if (parts.get(i).isEmpty()) throw new IllegalArgumentException(I18n.tr("better_uiux.style.media.invalid", whole));
        }
        if (parts.size() == 3) {
            String a = parts.get(0), op = parts.get(1), b = parts.get(2);
            if (known(a)) return List.of(new Feature(a, op, b));
            if (known(b)) return List.of(new Feature(b, flip(op), a));
            return null;
        }
        if (parts.size() == 5) {
            String lo = parts.get(0), op1 = parts.get(1), name = parts.get(2), op2 = parts.get(3), hi = parts.get(4);
            boolean less = op1.startsWith("<") && op2.startsWith("<");
            boolean more = op1.startsWith(">") && op2.startsWith(">");
            if (!less && !more) throw new IllegalArgumentException(I18n.tr("better_uiux.style.media.invalid", whole));
            if (!known(name) || name.startsWith("min-") || name.startsWith("max-")) return null;
            return List.of(new Feature(name, flip(op1), lo), new Feature(name, op2, hi));
        }
        throw new IllegalArgumentException(I18n.tr("better_uiux.style.media.invalid", whole));
    }

    private static boolean known(String name) {
        String base = name.startsWith("min-") || name.startsWith("max-") ? name.substring(4) : name;
        return FEATURES.contains(base);
    }

    /** {@code 300px < width} 는 {@code width > 300px}. */
    private static String flip(String op) {
        return switch (op) {
            case "<" -> ">";
            case "<=" -> ">=";
            case ">" -> "<";
            case ">=" -> "<=";
            default -> op;
        };
    }

    private static boolean cmp(double actual, double target, String op) {
        return switch (op) {
            case ">=" -> actual >= target;
            case "<=" -> actual <= target;
            case ">" -> actual > target;
            case "<" -> actual < target;
            default -> Math.abs(actual - target) < 1e-9;
        };
    }

    private static double length(String v, int w, int h) {
        String r = CssMath.resolve(v.trim(), new CssMath.Env(w, h));
        if (r.endsWith("px")) r = r.substring(0, r.length() - 2);
        return Double.parseDouble(r.trim());
    }

    private static double ratio(String v) {
        int slash = v.indexOf('/');
        if (slash < 0) return Double.parseDouble(v.trim());
        return Double.parseDouble(v.substring(0, slash).trim()) / Double.parseDouble(v.substring(slash + 1).trim());
    }
}
