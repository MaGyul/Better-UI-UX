package dev.magyul.betteruiux.core.layout;

import dev.magyul.betteruiux.core.style.CssMath;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 2D 아핀 변환: {@code x' = a·x + c·y + e}, {@code y' = b·x + d·y + f} (CSS {@code matrix(a, b, c, d, e, f)} 와 같은 순서).
 * 좌표계는 화면과 같이 y 가 아래로 증가하므로 양의 회전은 시계 방향이다.
 */
public record Affine(double a, double b, double c, double d, double e, double f) {
    public static final Affine IDENTITY = new Affine(1, 0, 0, 1, 0, 0);

    public static Affine translate(double x, double y) { return new Affine(1, 0, 0, 1, x, y); }

    public static Affine scale(double sx, double sy) { return new Affine(sx, 0, 0, sy, 0, 0); }

    public static Affine rotate(double deg) {
        double r = Math.toRadians(deg), cos = Math.cos(r), sin = Math.sin(r);
        return new Affine(cos, sin, -sin, cos, 0, 0);
    }

    public static Affine skew(double xDeg, double yDeg) {
        return new Affine(1, Math.tan(Math.toRadians(yDeg)), Math.tan(Math.toRadians(xDeg)), 1, 0, 0);
    }

    /** {@code this · o}: 점에는 {@code o} 가 먼저, 그다음 {@code this} 가 적용된다. */
    public Affine mul(Affine o) {
        return new Affine(a * o.a + c * o.b, b * o.a + d * o.b, a * o.c + c * o.d, b * o.c + d * o.d, a * o.e + c * o.f + e, b * o.e + d * o.f + f);
    }

    public boolean isIdentity() { return a == 1 && b == 0 && c == 0 && d == 1 && e == 0 && f == 0; }

    public double x(double px, double py) { return a * px + c * py + e; }

    public double y(double px, double py) { return b * px + d * py + f; }

    /** 역변환. 넓이가 0 이 되는 변환(scale 0 등)이면 null. */
    public Affine inverse() {
        double det = a * d - b * c;
        if (Math.abs(det) < 1e-12) return null;
        return new Affine(d / det, -b / det, -c / det, a / det, (c * f - d * e) / det, (b * e - a * f) / det);
    }

    /** 사각형 (x, y, w, h) 를 변환한 모양의 외접 사각형 {x0, y0, x1, y1}. */
    public double[] bounds(double x, double y, double w, double h) {
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        double[][] corners = {{x, y}, {x + w, y}, {x + w, y + h}, {x, y + h}};
        for (double[] p : corners) {
            double qx = x(p[0], p[1]), qy = y(p[0], p[1]);
            x0 = Math.min(x0, qx);
            y0 = Math.min(y0, qy);
            x1 = Math.max(x1, qx);
            y1 = Math.max(y1, qy);
        }
        return new double[] {x0, y0, x1, y1};
    }

    // ---- 스타일에서 읽기 ----

    /** 이 스타일에 변환 속성이 하나라도 있는가(값이 기본값이어도 true). */
    public static boolean hasTransformKey(StyleMap s) {
        return s.has("transform") || s.has("translate") || s.has("translate-x") || s.has("translate-y") || s.has("scale") || s.has("rotate")
                || s.has("transform-origin");
    }

    /**
     * {@code transform} 없이 예전 속성만으로 표현되는가: 이동({@code translate-x/y}), 균일 {@code scale}, {@code rotate}, 상자 가운데 기준.
     * 이 경우 그리기 쪽은 {@code pushTransform} 한 번으로 충분하다.
     */
    public static boolean simple(StyleMap s) {
        if (s.has("transform") || s.has("translate") || s.has("transform-origin")) return false;
        String sc = s.get("scale");
        return sc == null || CssMath.tokens(sc).size() <= 1;
    }

    /**
     * 상자 (x, y, w, h) 에 스타일 {@code s} 가 주는 변환(화면 좌표 → 화면 좌표). 변환이 없으면 null.
     * 순서는 CSS 와 같다: {@code translate} → {@code rotate} → {@code scale} → {@code transform} 의 함수들(왼쪽부터), 모두 {@code transform-origin} 기준.
     */
    public static Affine ofBox(StyleMap s, int x, int y, int w, int h) {
        if (!hasTransformKey(s)) return null;
        double tx = length(s.get("translate-x"), w, 0), ty = length(s.get("translate-y"), h, 0);
        String tr = s.get("translate");
        if (tr != null && !tr.trim().equalsIgnoreCase("none")) {
            List<String> t = CssMath.tokens(tr);
            if (!t.isEmpty()) tx += length(t.get(0), w, 0);
            if (t.size() > 1) ty += length(t.get(1), h, 0);
        }
        double sx = 1, sy = 1;
        String sc = s.get("scale");
        if (sc != null && !sc.trim().equalsIgnoreCase("none")) {
            List<String> t = CssMath.tokens(sc);
            if (!t.isEmpty()) sx = sy = factor(t.get(0), 1);
            if (t.size() > 1) sy = factor(t.get(1), sx);
        }
        String ro = s.get("rotate");
        double rot = ro == null || ro.trim().equalsIgnoreCase("none") ? 0 : angle(ro, 0);
        Affine fn = functions(s.get("transform"), w, h);
        Affine m = IDENTITY;
        if (tx != 0 || ty != 0) m = m.mul(translate(tx, ty));
        if (rot != 0) m = m.mul(rotate(rot));
        if (sx != 1 || sy != 1) m = m.mul(scale(sx, sy));
        if (fn != null) m = m.mul(fn);
        if (m.isIdentity()) return null;
        double[] o = origin(s.get("transform-origin"), w, h);
        double ox = x + o[0], oy = y + o[1];
        return translate(ox, oy).mul(m).mul(translate(-ox, -oy));
    }

    /** {@code transform} 의 함수 목록을 왼쪽부터 합성한다. {@code none}/없음/읽을 수 없는 값이면 null(변환 없음). */
    public static Affine functions(String value, int w, int h) {
        if (value == null) return null;
        String v = value.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("none")) return null;
        Affine m = IDENTITY;
        for (String tok : CssMath.tokens(v)) {
            int open = tok.indexOf('(');
            if (open <= 0 || !tok.endsWith(")")) return null;
            String name = tok.substring(0, open).trim().toLowerCase(Locale.ROOT);
            List<String> args = args(tok.substring(open + 1, tok.length() - 1));
            Affine one = function(name, args, w, h);
            if (one == null) return null;
            m = m.mul(one);
        }
        return m.isIdentity() ? null : m;
    }

    private static List<String> args(String body) {
        List<String> out = new ArrayList<>();
        for (String p : body.split(",")) {
            for (String q : p.trim().split("\\s+")) if (!q.isEmpty()) out.add(q);
        }
        return out;
    }

    private static Affine function(String name, List<String> a, int w, int h) {
        try {
            switch (name) {
                case "translate": return translate(length(arg(a, 0), w, 0), a.size() > 1 ? length(a.get(1), h, 0) : 0);
                case "translatex": return translate(length(arg(a, 0), w, 0), 0);
                case "translatey": return translate(0, length(arg(a, 0), h, 0));
                case "scale": {
                    double sx = factor(arg(a, 0), 1);
                    return scale(sx, a.size() > 1 ? factor(a.get(1), sx) : sx);
                }
                case "scalex": return scale(factor(arg(a, 0), 1), 1);
                case "scaley": return scale(1, factor(arg(a, 0), 1));
                case "rotate", "rotatez": return rotate(angle(arg(a, 0), 0));
                case "skew": return skew(angle(arg(a, 0), 0), a.size() > 1 ? angle(a.get(1), 0) : 0);
                case "skewx": return skew(angle(arg(a, 0), 0), 0);
                case "skewy": return skew(0, angle(arg(a, 0), 0));
                case "matrix": {
                    if (a.size() != 6) return null;
                    double[] n = new double[6];
                    for (int i = 0; i < 6; i++) n[i] = Double.parseDouble(a.get(i));
                    return new Affine(n[0], n[1], n[2], n[3], n[4], n[5]);
                }
                default: return null;                     // 3D 함수 등은 지원하지 않는다
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String arg(List<String> a, int i) {
        if (i >= a.size()) throw new IllegalArgumentException("인자가 모자랍니다");
        return a.get(i);
    }

    /** {@code transform-origin}: 키워드(left/center/right/top/bottom), px, %. 기본은 가운데. 상자 왼쪽 위에서 잰 {x, y}. */
    public static double[] origin(String value, int w, int h) {
        double ox = w / 2.0, oy = h / 2.0;
        if (value == null || value.isBlank()) return new double[] {ox, oy};
        List<String> t = CssMath.tokens(value.trim().toLowerCase(Locale.ROOT));
        boolean xSet = false;
        for (int i = 0; i < t.size() && i < 2; i++) {
            String k = t.get(i);
            switch (k) {
                case "left" -> { ox = 0; xSet = true; }
                case "right" -> { ox = w; xSet = true; }
                case "top" -> oy = 0;
                case "bottom" -> oy = h;
                case "center" -> { if (i == 0) xSet = true; }
                default -> {
                    if (i == 0 && !xSet) {
                        ox = length(k, w, ox);
                        xSet = true;
                    } else {
                        oy = length(k, h, oy);
                    }
                }
            }
        }
        return new double[] {ox, oy};
    }

    /** 길이: 숫자(px), {@code px}, {@code %}({@code ref} 기준), {@code em/rem}(8px). 읽을 수 없으면 {@code def}. */
    private static double length(String v, double ref, double def) {
        if (v == null) return def;
        String t = v.trim().toLowerCase(Locale.ROOT);
        try {
            if (t.endsWith("%")) return Double.parseDouble(t.substring(0, t.length() - 1)) / 100 * ref;
            if (t.endsWith("px")) return Double.parseDouble(t.substring(0, t.length() - 2));
            if (t.endsWith("rem")) return Double.parseDouble(t.substring(0, t.length() - 3)) * 8;
            if (t.endsWith("em")) return Double.parseDouble(t.substring(0, t.length() - 2)) * 8;
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 배율: 숫자 또는 퍼센트. */
    private static double factor(String v, double def) {
        String t = v.trim();
        try {
            return t.endsWith("%") ? Double.parseDouble(t.substring(0, t.length() - 1)) / 100 : Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 각도(도): {@code deg}(기본, 단위 없어도), {@code turn}, {@code grad}, {@code rad}. */
    private static double angle(String v, double def) {
        String t = v.trim().toLowerCase(Locale.ROOT);
        try {
            if (t.endsWith("deg")) return Double.parseDouble(t.substring(0, t.length() - 3));
            if (t.endsWith("turn")) return Double.parseDouble(t.substring(0, t.length() - 4)) * 360;
            if (t.endsWith("grad")) return Double.parseDouble(t.substring(0, t.length() - 4)) * 0.9;
            if (t.endsWith("rad")) return Math.toDegrees(Double.parseDouble(t.substring(0, t.length() - 3)));
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
