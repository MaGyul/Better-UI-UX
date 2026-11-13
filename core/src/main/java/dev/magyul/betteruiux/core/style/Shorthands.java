package dev.magyul.betteruiux.core.style;

import dev.magyul.betteruiux.core.layout.Colors;
import dev.magyul.betteruiux.core.layout.StyleMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * CSS 숏핸드/롱핸드 처리. 이 엔진의 {@code border} 는 "두께" 하나(+ {@code border-color}), {@code margin/padding} 은
 * 4값 문자열이므로 다음과 같이 접는다.
 * <ul>
 *   <li>{@code margin-top|right|bottom|left}, {@code padding-*} → 기존 {@code margin}/{@code padding} 4값에 해당 변만 교체</li>
 *   <li>{@code border: 1px solid red} → {@code border: 1} + {@code border-color: red} (스타일 키워드는 none/hidden 만 의미 있음)</li>
 *   <li>{@code border-width} → {@code border}</li>
 * </ul>
 */
final class Shorthands {
    private Shorthands() {}

    private static final Set<String> BORDER_STYLES = Set.of("none", "hidden", "solid", "dashed", "dotted", "double",
            "groove", "ridge", "inset", "outset");
    private static final List<String> SIDES = List.of("top", "right", "bottom", "left");
    private static final Set<String> DECORATION_STYLES = Set.of("solid", "double", "dotted", "dashed", "wavy");
    private static final Set<String> FONT_WEIGHTS = Set.of("bold", "bolder", "lighter");

    /**
     * {@code font: [italic|oblique] [bold|N] <크기>[/<줄 높이>] <글꼴 목록>} → font-style / font-weight / font-size / line-height / font-family.
     * 크기가 없으면(시스템 글꼴 이름 등) 처리하지 않는다. 숏핸드에 쓰지 않은 부분은 기본값으로 되돌린다(CSS 와 같다).
     */
    private static boolean expandFont(StyleMap m, String value) {
        List<String> t = CssMath.tokens(value);
        int sizeAt = -1;
        for (int i = 0; i < t.size() && sizeAt < 0; i++) {
            String low = t.get(i).toLowerCase(Locale.ROOT);
            String head = low.contains("/") ? low.substring(0, low.indexOf('/')) : low;
            boolean weight = head.matches("[1-9]00") && i + 1 < t.size();          // 100~900 뒤에 크기가 따로 있으면 굵기
            if (!weight && head.matches("-?([0-9]+[.]?[0-9]*|[.][0-9]+)(px|em|rem|pt|%|vw|vh)?")) sizeAt = i;
            else if (Set.of("xx-small", "x-small", "small", "medium", "large", "x-large", "xx-large", "smaller", "larger").contains(head)) sizeAt = i;
        }
        if (sizeAt < 0) return false;
        String style = "normal", weight = "normal";
        for (int i = 0; i < sizeAt; i++) {
            String low = t.get(i).toLowerCase(Locale.ROOT);
            if (low.equals("italic") || low.equals("oblique")) style = low;
            else if (FONT_WEIGHTS.contains(low) || low.matches("[1-9]00")) weight = low;
        }
        String size = t.get(sizeAt), lineHeight = "normal";
        int slash = size.indexOf('/');
        if (slash >= 0) {
            lineHeight = size.substring(slash + 1);
            size = size.substring(0, slash);
        } else if (sizeAt + 2 < t.size() && t.get(sizeAt + 1).equals("/")) {       // "12px / 1.5"
            lineHeight = t.get(sizeAt + 2);
            sizeAt += 2;
        }
        m.put("font-style", style);
        m.put("font-weight", weight);
        m.put("font-size", size);
        m.put("line-height", lineHeight);
        if (sizeAt + 1 < t.size()) m.put("font-family", String.join(" ", t.subList(sizeAt + 1, t.size())));
        return true;
    }

    /** 처리했으면 true(호출자는 일반 put 을 하지 않는다). */
    static boolean put(StyleMap m, String key, String value) {
        if (key.equals("transition") || key.equals("animation")) {            // 숏핸드는 앞서 쓴 롱핸드를 지운다(뒤에 쓴 롱핸드는 다시 덮어쓴다)
            m.entries().keySet().removeIf(k -> k.startsWith(key + "-") && dev.magyul.betteruiux.core.anim.TimingLonghands.isLonghand(k));
            return false;
        }
        if (key.startsWith("place-") && !value.contains("var(")) {              // place-items / place-content / place-self: <세로> [<가로>]
            List<String> t = CssMath.tokens(value);
            if (t.isEmpty() || t.size() > 2) return false;
            String block = t.get(0), inline = t.size() > 1 ? t.get(1) : t.get(0);
            switch (key) {
                case "place-items" -> { m.put("align", block); m.put("justify-items", inline); }
                case "place-content" -> { m.put("align-content", block); m.put("justify", inline); }
                case "place-self" -> { m.put("align-self", block); m.put("justify-self", inline); }
                default -> { return false; }
            }
            return true;
        }
        if (key.equals("word-wrap")) {                                         // overflow-wrap 의 옛 이름
            m.put("overflow-wrap", value);
            return true;
        }
        if (key.equals("font") && !value.contains("var(")) return expandFont(m, value);
        if (key.equals("text-decoration") && !value.contains("var(")) {
            StringBuilder lines = new StringBuilder();
            for (String tok : CssMath.tokens(value)) {
                String low = tok.toLowerCase(Locale.ROOT);
                if (DECORATION_STYLES.contains(low)) m.put("text-decoration-style", low);
                else if (Set.of("none", "underline", "overline", "line-through").contains(low)) lines.append(lines.length() > 0 ? " " : "").append(low);
                else if (isColor(tok)) m.put("text-decoration-color", tok);
                else lines.append(lines.length() > 0 ? " " : "").append(tok);          // 모르는 값은 그대로 둔다(검사에서 알려 준다)
            }
            m.put("text-decoration", lines.length() == 0 ? "none" : lines.toString());
            return true;
        }
        for (String box : new String[] {"margin", "padding"}) {
            if (key.startsWith(box + "-")) {
                int side = SIDES.indexOf(key.substring(box.length() + 1));
                if (side >= 0) {
                    List<String> v = new ArrayList<>(four(m.get(box)));
                    v.set(side, value.trim());
                    m.put(box, String.join(" ", v));
                    return true;
                }
            }
        }
        if (key.equals("flex") && !value.contains("var(")) {
            expandFlex(m, value);
            return true;
        }
        if (key.equals("border-width") || key.equals("border-color")) {
            List<String> t = CssMath.tokens(value);
            if (t.size() <= 1 || value.contains("var(")) {
                if (key.equals("border-width")) {
                    m.put("border", value);
                    return true;
                }
                return false;                                     // 색 하나는 그대로 border-color
            }
            List<String> f = four(value);
            String suffix = key.equals("border-width") ? "-width" : "-color";
            for (int i = 0; i < 4; i++) m.put("border-" + SIDES.get(i) + suffix, f.get(i));
            return true;
        }
        for (String side : SIDES) {
            if (key.equals("border-" + side) && !value.contains("var(")) {
                String[] r = parseLine(CssMath.tokens(value));
                m.put("border-" + side + "-width", r[0]);
                if (r[2] != null) m.put("border-" + side + "-color", r[2]);
                return true;
            }
        }
        if (key.equals("outline") && !value.contains("var(")) {
            String[] r = parseLine(CssMath.tokens(value));
            m.put("outline-width", r[0]);
            if (r[1] != null) m.put("outline-style", r[1]);
            if (r[2] != null) m.put("outline-color", r[2]);
            return true;
        }
        if (key.equals("border") && !value.contains("var(")) {
            List<String> t = CssMath.tokens(value);
            if (t.size() > 1 || (t.size() == 1 && isColor(t.get(0)))) {
                expandBorder(m, t);
                return true;
            }
        }
        return false;
    }

    /** {@code var()} 치환이 끝난 뒤, 값이 여러 토큰인 {@code border} 를 마저 푼다(명시된 롱핸드가 있으면 그것을 존중). */
    static void finish(StyleMap m) {
        for (String axis : new String[] {"row", "column"}) {                   // grid-row-start/end → grid-row 의 해당 부분만 덮어쓴다
            String start = m.get("grid-" + axis + "-start"), end = m.get("grid-" + axis + "-end");
            if (start == null && end == null) continue;
            String[] cur = m.get("grid-" + axis, "auto").split("/");
            if (start == null) start = cur[0].trim();
            if (end == null) end = cur.length > 1 ? cur[1].trim() : "auto";
            m.put("grid-" + axis, start + " / " + end);
        }
        String b = m.get("border");
        if (b == null) return;
        List<String> t = CssMath.tokens(b);
        if (t.size() > 1 || (t.size() == 1 && isColor(t.get(0)))) {
            boolean hadColor = m.has("border-color");
            String keep = m.get("border-color");
            expandBorder(m, t);
            if (hadColor) m.put("border-color", keep);
        }
    }

    /** {@code flex: none | auto | N | N M | N basis | N M basis | basis} → grow / flex-shrink / flex-basis. */
    private static void expandFlex(StyleMap m, String value) {
        List<String> t = CssMath.tokens(value);
        String grow = "0", shrink = "1", basis = null;
        if (t.size() == 1 && t.get(0).equalsIgnoreCase("none")) {
            shrink = "0";
        } else if (t.size() == 1 && t.get(0).equalsIgnoreCase("auto")) {
            grow = "1";
        } else if (t.size() == 1 && isPlain(t.get(0))) {
            grow = t.get(0);                                  // flex: 1  ==  1 1 0
            basis = "0";
        } else if (t.size() == 1) {
            basis = t.get(0);                                 // flex: 100px
        } else if (t.size() == 2) {
            grow = t.get(0);
            if (isPlain(t.get(1))) shrink = t.get(1);
            else basis = t.get(1);
        } else if (t.size() >= 3) {
            grow = t.get(0);
            shrink = t.get(1);
            basis = t.get(2);
        }
        m.put("grow", grow);
        m.put("flex-shrink", shrink);
        if (basis != null) m.put("flex-basis", basis);
    }

    private static boolean isPlain(String tok) {
        try {
            Double.parseDouble(tok);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** {@code 2px solid red} 류를 {width, style, color} 로 읽는다(style 이 none/hidden 이면 width 0). 없는 항목은 null(width 는 "1"). */
    private static String[] parseLine(List<String> tokens) {
        String width = null, style = null, color = null;
        for (String tok : tokens) {
            String low = tok.toLowerCase(Locale.ROOT);
            if (BORDER_STYLES.contains(low)) style = low;
            else if (isColor(tok)) color = tok;
            else width = switch (low) {
                case "thin" -> "1";
                case "medium" -> "2";
                case "thick" -> "3";
                default -> tok;
            };
        }
        if (style != null && (style.equals("none") || style.equals("hidden"))) width = "0";
        return new String[] {width != null ? width : "1", style, color};
    }

    private static boolean isColor(String tok) {
        return Colors.tryParse(tok) != null || tok.equalsIgnoreCase("currentcolor");
    }

    private static void expandBorder(StyleMap m, List<String> tokens) {
        String width = null, style = null, color = null;
        for (String tok : tokens) {
            String low = tok.toLowerCase(Locale.ROOT);
            if (BORDER_STYLES.contains(low)) style = low;
            else if (isColor(tok)) color = tok;
            else width = switch (low) {
                case "thin" -> "1";
                case "medium" -> "2";
                case "thick" -> "3";
                default -> tok;
            };
        }
        if (style != null && (style.equals("none") || style.equals("hidden"))) width = "0";
        m.put("border", width != null ? width : "1");
        if (color != null) m.put("border-color", color);
        if (style != null) m.put("border-style", style);
    }

    /** 1~4값을 top right bottom left 4값으로 펼친다(없으면 0). */
    private static List<String> four(String v) {
        if (v == null || v.isBlank()) return List.of("0", "0", "0", "0");
        List<String> t = CssMath.tokens(v);
        return switch (t.size()) {
            case 1 -> List.of(t.get(0), t.get(0), t.get(0), t.get(0));
            case 2 -> List.of(t.get(0), t.get(1), t.get(0), t.get(1));
            case 3 -> List.of(t.get(0), t.get(1), t.get(2), t.get(1));
            case 4 -> t;
            default -> List.of("0", "0", "0", "0");
        };
    }
}
