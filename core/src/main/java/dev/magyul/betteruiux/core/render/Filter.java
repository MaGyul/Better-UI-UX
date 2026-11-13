package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.core.layout.Colors;
import dev.magyul.betteruiux.core.style.CssMath;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code filter} 속성. 색을 바꾸는 함수({@code brightness contrast grayscale sepia saturate hue-rotate invert})는 3x4 색 행렬 하나로,
 * {@code opacity()} 는 불투명도 배율로, {@code drop-shadow()} 는 상자 모양의 그림자로 바꾼다. {@code blur()} 는 지원하지 않는다(무시).
 *
 * @param matrix 색 행렬: 행마다 {r, g, b, 상수} (r' = m0·r + m1·g + m2·b + m3 …), 0..1 범위의 색에 적용한다. 색을 바꾸지 않으면 null
 * @param alpha  불투명도 배율
 * @param shadows {@code drop-shadow()} 들(없으면 빈 목록)
 */
record Filter(float[] matrix, float alpha, List<BoxPainter.Shadow> shadows) {
    private static final Map<String, Filter> MEMO = new ConcurrentHashMap<>();
    private static final Filter NONE = new Filter(null, 1f, List.of());

    boolean none() { return matrix == null && alpha >= 1f && shadows.isEmpty(); }

    /** {@code filter} 값을 읽는다. 없음/none/읽을 수 없는 함수뿐이면 효과 없는 필터. */
    static Filter parse(String value) {
        if (value == null) return NONE;
        Filter hit = MEMO.get(value);
        if (hit == null) {
            hit = parseText(value);
            if (MEMO.size() >= 512) MEMO.clear();
            MEMO.put(value, hit);
        }
        return hit;
    }

    private static Filter parseText(String value) {
        String v = value.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("none")) return NONE;
        float[] m = null;
        float alpha = 1f;
        List<BoxPainter.Shadow> shadows = new ArrayList<>();
        for (String tok : CssMath.tokens(v)) {
            int open = tok.indexOf('(');
            if (open <= 0 || !tok.endsWith(")")) continue;
            String name = tok.substring(0, open).trim().toLowerCase(Locale.ROOT), arg = tok.substring(open + 1, tok.length() - 1).trim();
            float[] one = null;
            switch (name) {
                case "brightness" -> {
                    float b = amount(arg, 1);
                    one = new float[] {b, 0, 0, 0, 0, b, 0, 0, 0, 0, b, 0};
                }
                case "contrast" -> {
                    float c = amount(arg, 1), o = 0.5f - 0.5f * c;
                    one = new float[] {c, 0, 0, o, 0, c, 0, o, 0, 0, c, o};
                }
                case "invert" -> {
                    float a = clamp01(amount(arg, 1)), k = 1 - 2 * a;
                    one = new float[] {k, 0, 0, a, 0, k, 0, a, 0, 0, k, a};
                }
                case "grayscale" -> one = saturation(1 - clamp01(amount(arg, 1)));
                case "saturate" -> one = saturation(Math.max(0, amount(arg, 1)));
                case "sepia" -> {
                    float a = clamp01(amount(arg, 1)), i = 1 - a;
                    one = new float[] {
                        0.393f + 0.607f * i, 0.769f - 0.769f * i, 0.189f - 0.189f * i, 0,
                        0.349f - 0.349f * i, 0.686f + 0.314f * i, 0.168f - 0.168f * i, 0,
                        0.272f - 0.272f * i, 0.534f - 0.534f * i, 0.131f + 0.869f * i, 0};
                }
                case "hue-rotate" -> one = hueRotate(angle(arg));
                case "opacity" -> alpha *= clamp01(amount(arg, 1));
                case "drop-shadow" -> {
                    List<BoxPainter.Shadow> s = BoxPainter.parseShadows(arg);
                    for (BoxPainter.Shadow sh : s) if (!sh.inset()) shadows.add(sh);
                }
                default -> { }                                 // blur() 등: 지원하지 않는다
            }
            if (one != null) m = m == null ? one : mul(one, m);     // 뒤에 쓴 함수가 나중에 적용된다
        }
        if (m != null && identity(m)) m = null;
        return m == null && alpha >= 1f && shadows.isEmpty() ? NONE : new Filter(m, alpha, List.copyOf(shadows));
    }

    /** 숫자(1 = 100%) 또는 퍼센트. 비어 있으면 {@code def}. */
    private static float amount(String arg, float def) {
        String t = arg.trim();
        if (t.isEmpty()) return def;
        try {
            return t.endsWith("%") ? Float.parseFloat(t.substring(0, t.length() - 1)) / 100f : Float.parseFloat(t);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static float angle(String arg) {
        String t = arg.trim().toLowerCase(Locale.ROOT);
        try {
            if (t.endsWith("deg")) return Float.parseFloat(t.substring(0, t.length() - 3));
            if (t.endsWith("turn")) return Float.parseFloat(t.substring(0, t.length() - 4)) * 360;
            if (t.endsWith("grad")) return Float.parseFloat(t.substring(0, t.length() - 4)) * 0.9f;
            if (t.endsWith("rad")) return (float) Math.toDegrees(Float.parseFloat(t.substring(0, t.length() - 3)));
            return t.isEmpty() ? 0 : Float.parseFloat(t);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static float clamp01(float v) { return Math.max(0f, Math.min(1f, v)); }

    /** 채도 배율 s 의 색 행렬(0 = 회색조, 1 = 그대로). */
    private static float[] saturation(float s) {
        float r = 0.2126f, g = 0.7152f, b = 0.0722f, i = 1 - s;
        return new float[] {
            r * i + s, g * i, b * i, 0,
            r * i, g * i + s, b * i, 0,
            r * i, g * i, b * i + s, 0};
    }

    private static float[] hueRotate(float deg) {
        double a = Math.toRadians(deg);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[] {
            0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0,
            0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0,
            0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0};
    }

    /** {@code a · b}: 색에는 b 가 먼저, 그다음 a 가 적용된다. */
    static float[] mul(float[] a, float[] b) {
        float[] r = new float[12];
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                float v = col == 3 ? a[row * 4 + 3] : 0;
                for (int k = 0; k < 3; k++) v += a[row * 4 + k] * b[k * 4 + col];
                r[row * 4 + col] = v;
            }
        }
        return r;
    }

    private static boolean identity(float[] m) {
        float[] id = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
        for (int i = 0; i < 12; i++) if (Math.abs(m[i] - id[i]) > 1e-4f) return false;
        return true;
    }

    /** 색 하나에 색 행렬과 불투명도 배율을 적용한다. */
    static int apply(float[] m, float alpha, int argb) {
        int a = argb >>> 24;
        if (alpha < 1f) a = Math.round(a * alpha);
        if (m == null) return a << 24 | (argb & 0xFFFFFF);
        float r = (argb >> 16 & 255) / 255f, g = (argb >> 8 & 255) / 255f, b = (argb & 255) / 255f;
        int nr = channel(m[0] * r + m[1] * g + m[2] * b + m[3]);
        int ng = channel(m[4] * r + m[5] * g + m[6] * b + m[7]);
        int nb = channel(m[8] * r + m[9] * g + m[10] * b + m[11]);
        return a << 24 | nr << 16 | ng << 8 | nb;
    }

    private static int channel(float v) { return Math.round(clamp01(v) * 255f); }

    /** 색 이름/값이 아닌 값이 섞였는지 등은 보지 않는다: 그림자 색은 {@link Colors} 가 읽는다. */
    static boolean supported(String name) {
        return switch (name) {
            case "brightness", "contrast", "invert", "grayscale", "saturate", "sepia", "hue-rotate", "opacity", "drop-shadow" -> true;
            default -> false;
        };
    }
}
