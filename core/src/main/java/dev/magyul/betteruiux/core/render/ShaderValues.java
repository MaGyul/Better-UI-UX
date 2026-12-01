package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.api.ShaderSpec;
import dev.magyul.betteruiux.core.layout.Colors;
import dev.magyul.betteruiux.core.style.CssMath;
import dev.magyul.betteruiux.core.style.Selector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * CSS 값 {@code shader("경로", 값…)}(docs/shader-plan.md, 결정 S3)을 읽는다. 값은 {@code var()} 를 이미 푼 뒤에 온다. 인자 하나는
 * 숫자 1~4 개(공백으로, {@code calc()} 가능), 색, {@code url(…)} 이미지. 상한: 숫자류 {@link #MAX_VALUES} 개, 이미지 {@link #MAX_IMAGES} 장.
 * 셰이더 쪽 타입과 맞는지는 셰이더를 읽은 뒤 백엔드가 본다.
 */
public final class ShaderValues {
    private ShaderValues() {}

    public static final int MAX_VALUES = 16, MAX_IMAGES = 3;

    /** 값이 {@code shader(…)} 호출인가. */
    public static boolean isShader(String v) {
        if (v == null) return false;
        String t = v.trim();
        return t.length() > 8 && t.regionMatches(true, 0, "shader(", 0, 7) && t.endsWith(")");
    }

    /** 읽은 결과: 호출(틀렸으면 null)과 이유(맞으면 null). */
    public record Parsed(ShaderSpec spec, String error) {}

    private static final java.util.Map<String, Parsed> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /** {@code shader(…)} 를 읽는다. 같은 글자는 한 번만 읽는다(값은 요소마다·프레임마다 다시 온다). */
    public static Parsed parse(String value) {
        if (!isShader(value)) return new Parsed(null, "not a shader() value");
        if (CACHE.size() > 4096) CACHE.clear();
        return CACHE.computeIfAbsent(value.trim(), ShaderValues::parseText);
    }

    private static Parsed parseText(String v) {
        String inner = v.substring(v.indexOf('(') + 1, v.length() - 1);
        List<String> parts = Selector.splitList(inner);
        if (parts.isEmpty() || parts.get(0).isBlank()) return new Parsed(null, "shader() needs a file path");
        String src = unquote(parts.get(0).trim());
        if (src.isEmpty()) return new Parsed(null, "shader() needs a file path");
        String low = src.toLowerCase(Locale.ROOT);
        if (low.startsWith("http:") || low.startsWith("https:") || src.startsWith("//")) return new Parsed(null, "shader files must come from the pack, not the network");
        List<ShaderSpec.Arg> args = new ArrayList<>();
        int values = 0, images = 0;
        for (int i = 1; i < parts.size(); i++) {
            String a = parts.get(i).trim();
            String al = a.toLowerCase(Locale.ROOT);
            if (al.startsWith("url(") && a.endsWith(")")) {
                String u = Backgrounds.urlSource(a);
                if (u == null) return new Parsed(null, "argument " + i + ": image " + a + " cannot be used");
                if (++images > MAX_IMAGES) return new Parsed(null, "at most " + MAX_IMAGES + " images");
                args.add(new ShaderSpec.Image(u));
                continue;
            }
            float[] nums = numbers(a);
            if (nums != null) {
                if (++values > MAX_VALUES) return new Parsed(null, "at most " + MAX_VALUES + " number or color arguments");
                args.add(new ShaderSpec.Num(nums));
                continue;
            }
            int c = Colors.parse(a, 0x00FFFFFF);
            if (c != 0x00FFFFFF || Colors.parse(a, 0x01000000) != 0x01000000) {
                if (++values > MAX_VALUES) return new Parsed(null, "at most " + MAX_VALUES + " number or color arguments");
                args.add(new ShaderSpec.Color(c));
                continue;
            }
            return new Parsed(null, "argument " + i + " (" + a + ") is not a number, 2-4 numbers, a color or url(...)");
        }
        return new Parsed(new ShaderSpec(src, args), null);
    }

    /** 숫자 1~4 개(공백으로). {@code calc()} 는 단위 없는 결과로 푼다. 숫자가 아니면 null. */
    static float[] numbers(String a) {
        List<String> toks = CssMath.tokens(a);
        if (toks.isEmpty() || toks.size() > 4) return null;
        float[] out = new float[toks.size()];
        for (int i = 0; i < toks.size(); i++) {
            String t = toks.get(i);
            String tl = t.toLowerCase(Locale.ROOT);
            if (tl.startsWith("calc(") || tl.startsWith("min(") || tl.startsWith("max(") || tl.startsWith("clamp(")) {
                t = CssMath.resolve(t, new CssMath.Env(0, 0));
            }
            if (t.endsWith("px")) t = t.substring(0, t.length() - 2);
            else if (t.endsWith("deg")) {
                try {
                    out[i] = (float) Math.toRadians(Double.parseDouble(t.substring(0, t.length() - 3)));   // 각도는 라디안으로(GLSL 삼각함수)
                    continue;
                } catch (NumberFormatException e) {
                    return null;
                }
            } else if (t.endsWith("s") && !t.endsWith("ms")) t = t.substring(0, t.length() - 1);   // 시간은 초
            else if (t.endsWith("ms")) {
                try {
                    out[i] = (float) (Double.parseDouble(t.substring(0, t.length() - 2)) / 1000.0);
                    continue;
                } catch (NumberFormatException e) {
                    return null;
                }
            } else if (t.endsWith("%")) {
                try {
                    out[i] = (float) (Double.parseDouble(t.substring(0, t.length() - 1)) / 100.0);   // 퍼센트는 0~1
                    continue;
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            try {
                out[i] = Float.parseFloat(t);
            } catch (NumberFormatException e) {
                return null;
            }
            if (!Float.isFinite(out[i])) return null;
        }
        return out;
    }

    private static String unquote(String s) {
        if (s.length() >= 2 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.charAt(s.length() - 1) == s.charAt(0)) return s.substring(1, s.length() - 1);
        return s;
    }
}
