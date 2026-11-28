package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 스크립트와 오가는 메시지를 위한 작은 JSON 구현. 데이터 타입만 다룬다:
 * {@code Map<String,Object>}, {@code List<Object>}, {@code String}, {@code Double}, {@code Boolean}, {@code null}.
 * 입력 길이와 중첩 깊이에 상한이 있어 악의적인 메시지가 호스트를 괴롭히지 못한다.
 */
public final class Json {
    public static final int MAX_LENGTH = 1_000_000, MAX_DEPTH = 24;

    private final String s;
    private int i;

    private Json(String s) { this.s = s; }

    /** @throws IllegalArgumentException 형식이 틀리거나 상한을 넘을 때 */
    public static Object parse(String text) {
        if (text == null) throw new JsonError(-1, "better_uiux.json.empty");
        if (text.length() > MAX_LENGTH) throw new JsonError(-1, "better_uiux.json.too_long", text.length());
        Json p = new Json(text);
        p.ws();
        Object v = p.value(0);
        p.ws();
        if (p.i != text.length()) throw p.error("better_uiux.json.trailing");
        return v;
    }

    private IllegalArgumentException error(String key, Object... args) { return new JsonError(i, key, args); }

    /**
     * 문구를 읽을 때 번역하는 예외: 언어 파일을 읽는 도중에 난 오류가 번역 테이블을 다시 부르지 않게 하고,
     * 나중에 언어가 바뀌어도 그 언어로 보인다.
     */
    private static final class JsonError extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        private final int pos;
        private final String key;
        private final String[] args;

        /** @param pos 오류가 난 글자 위치(위치가 없는 오류는 음수) */
        JsonError(int pos, String key, Object... args) {
            this.pos = pos;
            this.key = key;
            this.args = new String[args.length];
            for (int k = 0; k < args.length; k++) this.args[k] = String.valueOf(args[k]);
        }

        @Override public String getMessage() {
            String reason = I18n.tr(key, (Object[]) args);
            return pos < 0 ? reason : I18n.tr("better_uiux.json.error_at", pos, reason);
        }
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private Object value(int depth) {
        if (depth > MAX_DEPTH) throw error("better_uiux.json.too_deep");
        if (i >= s.length()) throw error("better_uiux.json.value_expected");
        char c = s.charAt(i);
        switch (c) {
            case '{': return object(depth);
            case '[': return array(depth);
            case '"': return string();
            case 't': return literal("true", Boolean.TRUE);
            case 'f': return literal("false", Boolean.FALSE);
            case 'n': return literal("null", null);
            default:
                if (c == '-' || (c >= '0' && c <= '9')) return number();
                throw error("better_uiux.json.unknown_char", c);
        }
    }

    private Object literal(String word, Object v) {
        if (!s.startsWith(word, i)) throw error("better_uiux.json.expected_word", word);
        i += word.length();
        return v;
    }

    private Double number() {
        int start = i;
        if (s.charAt(i) == '-') i++;
        while (i < s.length() && "0123456789.eE+-".indexOf(s.charAt(i)) >= 0) i++;
        try {
            double d = Double.parseDouble(s.substring(start, i));
            if (Double.isNaN(d) || Double.isInfinite(d)) throw error("better_uiux.json.bad_number");
            return d;
        } catch (NumberFormatException e) {
            throw error("better_uiux.json.bad_number");
        }
    }

    private String string() {
        i++;
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (i >= s.length()) throw error("better_uiux.json.unterminated_string");
            char c = s.charAt(i++);
            if (c == '"') return sb.toString();
            if (c < 0x20) throw error("better_uiux.json.control_char");
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (i >= s.length()) throw error("better_uiux.json.bad_escape");
            char e = s.charAt(i++);
            switch (e) {
                case '"', '\\', '/' -> sb.append(e);
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (i + 4 > s.length()) throw error("better_uiux.json.bad_unicode_escape");
                    try {
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    } catch (NumberFormatException ex) {
                        throw error("better_uiux.json.bad_unicode_escape");
                    }
                    i += 4;
                }
                default -> throw error("better_uiux.json.bad_escape_char", e);
            }
        }
    }

    private List<Object> array(int depth) {
        i++;
        List<Object> out = new ArrayList<>();
        ws();
        if (i < s.length() && s.charAt(i) == ']') {
            i++;
            return out;
        }
        while (true) {
            ws();
            out.add(value(depth + 1));
            ws();
            if (i >= s.length()) throw error("better_uiux.json.unterminated_array");
            char c = s.charAt(i++);
            if (c == ']') return out;
            if (c != ',') throw error("better_uiux.json.expected_comma_or_bracket");
        }
    }

    private Map<String, Object> object(int depth) {
        i++;
        Map<String, Object> out = new LinkedHashMap<>();
        ws();
        if (i < s.length() && s.charAt(i) == '}') {
            i++;
            return out;
        }
        while (true) {
            ws();
            if (i >= s.length() || s.charAt(i) != '"') throw error("better_uiux.json.key_not_string");
            String key = string();
            ws();
            if (i >= s.length() || s.charAt(i++) != ':') throw error("better_uiux.json.expected_colon");
            ws();
            out.put(key, value(depth + 1));
            ws();
            if (i >= s.length()) throw error("better_uiux.json.unterminated_object");
            char c = s.charAt(i++);
            if (c == '}') return out;
            if (c != ',') throw error("better_uiux.json.expected_comma_or_brace");
        }
    }

    // ---- 쓰기 ----

    /** 데이터 타입(Map/List/String/Number/Boolean/null)을 JSON 글자로. 그 밖의 타입은 문자열로 바꾼다. */
    public static String write(Object v) {
        StringBuilder sb = new StringBuilder();
        write(sb, v, 0);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object v, int depth) {
        if (depth > MAX_DEPTH) throw new JsonError(-1, "better_uiux.json.too_deep");
        if (v == null) {
            sb.append("null");
        } else if (v instanceof Boolean b) {
            sb.append(b);
        } else if (v instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) sb.append("null");
            else if (d == Math.rint(d) && Math.abs(d) < 1e15) sb.append((long) d);
            else sb.append(d);
        } else if (v instanceof Map<?, ?> m) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                quote(sb, String.valueOf(e.getKey()));
                sb.append(':');
                write(sb, e.getValue(), depth + 1);
            }
            sb.append('}');
        } else if (v instanceof List<?> l) {
            sb.append('[');
            for (int k = 0; k < l.size(); k++) {
                if (k > 0) sb.append(',');
                write(sb, l.get(k), depth + 1);
            }
            sb.append(']');
        } else {
            quote(sb, String.valueOf(v));
        }
    }

    private static void quote(StringBuilder sb, String str) {
        sb.append('"');
        for (int k = 0; k < str.length(); k++) {
            char c = str.charAt(k);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}
