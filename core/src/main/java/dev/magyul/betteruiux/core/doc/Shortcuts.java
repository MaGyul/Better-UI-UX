package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * 선언형 단축키 {@code <shortcut key="ctrl+s" onPress="script:save"/>}: 포커스된 위젯이 키를 쓰지 않았을 때 문서가 찾는다.
 * {@code key} 는 수정키({@code ctrl shift alt meta})와 키 하나를 {@code +} 로 잇는다. 키는 브라우저 KeyboardEvent 의 {@code key}
 * (예: {@code s}, {@code F1}, {@code Enter}, {@code ArrowUp})나 {@code code}(예: {@code KeyS}, {@code Digit1})와 대소문자 없이 맞춘다.
 * 줄임말: {@code esc space up down left right del}.
 */
final class Shortcuts {
    private Shortcuts() {}

    /** 해석한 단축키. */
    record Spec(boolean ctrl, boolean shift, boolean alt, boolean meta, String key) {
        boolean hasCommandModifier() { return ctrl || alt || meta; }
    }

    private static final Map<String, String> ALIASES = Map.of("esc", "escape", "space", " ", "up", "arrowup", "down", "arrowdown",
            "left", "arrowleft", "right", "arrowright", "del", "delete", "return", "enter", "plus", "+");

    /** @return 해석할 수 없으면 null */
    static Spec parse(String text) {
        if (text == null || text.isBlank()) return null;
        String t = text.trim().toLowerCase(Locale.ROOT);
        boolean ctrl = false, shift = false, alt = false, meta = false;
        String key = null;
        String[] parts = t.endsWith("++") ? (t.substring(0, t.length() - 2) + "+plus").split("\\+") : t.split("\\+");
        for (String raw : parts) {
            String p = raw.trim();
            switch (p) {
                case "ctrl", "control" -> ctrl = true;
                case "shift" -> shift = true;
                case "alt", "option" -> alt = true;
                case "meta", "cmd", "command", "super" -> meta = true;
                default -> {
                    if (p.isEmpty() || key != null) return null;
                    key = ALIASES.getOrDefault(p, p);
                }
            }
        }
        return key == null ? null : new Spec(ctrl, shift, alt, meta, key);
    }

    static boolean matches(Spec s, UiKeyInfo k, boolean ctrl, boolean shift) {
        if (s.ctrl() != ctrl || s.alt() != k.alt() || s.meta() != k.meta()) return false;
        String key = k.key() == null ? "" : k.key().toLowerCase(Locale.ROOT), code = k.code() == null ? "" : k.code().toLowerCase(Locale.ROOT);
        boolean letter = s.key().length() == 1 && Character.isLetterOrDigit(s.key().charAt(0));
        // 글자 키는 Shift 와 상관없이 맞춘다(Shift+S 의 key 는 "S"). 그 밖에는 shift 도 같아야 한다.
        if (!letter && s.shift() != shift) return false;
        if (letter && s.shift() && !shift) return false;
        return s.key().equals(key) || s.key().equals(code) || (letter && code.equals((Character.isDigit(s.key().charAt(0)) ? "digit" : "key") + s.key()));
    }

    /**
     * 문서에서 맞는 단축키를 찾는다(문서 순서로 처음 것). {@code onlyCommand} 면 Ctrl/Alt/Meta 가 있는 것만(포커스된 입력이 있을 때).
     * 꺼진 것({@link #enabled})과 문서에서 떨어진 것은 건너뛴다.
     *
     * @param interpolate 속성 값의 {@code {바인딩}}·{@code {t:키}} 를 푸는 함수(문서의 것)
     */
    static UiNode find(UiNode root, UiKeyInfo k, boolean ctrl, boolean shift, boolean onlyCommand, UnaryOperator<String> interpolate) {
        for (UiNode c : root.children()) {
            if (c.tag().equals("shortcut")) {
                if (!enabled(c.attr("enabled"), interpolate)) continue;
                Spec s = parse(c.attr("key"));
                if (s != null && (!onlyCommand || s.hasCommandModifier()) && matches(s, k, ctrl, shift)) return c;
            } else {
                UiNode in = find(c, k, ctrl, shift, onlyCommand, interpolate);
                if (in != null) return in;
            }
        }
        return null;
    }

    /**
     * {@code enabled} 값이 켜짐인가. 위젯의 {@code enabled} 처럼 바인딩을 풀고 {@code "false"} 만 꺼짐으로 본다(없으면 켜짐).
     * 풀리지 않은 바인딩(아직 값이 없는 {@code {dirty}})은 꺼짐이다(code-issues 8.3-7, D11): 전에는 날것의 값을 읽어 {@code enabled="{dirty}"} 가 늘 켜짐이었다.
     */
    static boolean enabled(String raw, UnaryOperator<String> interpolate) {
        if (raw == null) return true;
        String v = raw.indexOf('{') < 0 || interpolate == null ? raw : interpolate.apply(raw);
        if (v == null) return true;
        if (raw.indexOf('{') >= 0 && UNRESOLVED.matcher(v).find()) return false;
        return !"false".equalsIgnoreCase(v.trim());
    }

    /** 풀리지 않고 남은 {@code {이름}}(문서의 interpolate 는 모르는 이름을 그대로 둔다). */
    private static final Pattern UNRESOLVED = Pattern.compile("\\{[^{}]*}");
}
