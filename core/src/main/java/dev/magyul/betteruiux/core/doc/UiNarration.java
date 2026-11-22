package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.xml.UiNode;

/**
 * 화면 낭독(내레이터)에 넘길 글: 이름({@code aria-label} → 글자 → {@code placeholder} → {@code tooltip}) + 역할·상태
 * (버튼, 켜짐/꺼짐, 값). 문서가 포커스가 바뀔 때와 누를 수 있는 요소에 마우스가 올라갈 때 부르고, 백엔드가 게임 내레이터에 넘긴다.
 * {@code aria-hidden="true"} 인 요소와 그 자손은 읽지 않는다.
 */
final class UiNarration {
    private UiNarration() {}

    /** 이 요소가 혼자 읽힐 만한지(누를 수 있거나 입력이거나 이름을 따로 붙였다). */
    static boolean narratable(UiDocument doc, LayoutBox b) {
        if (b == null) return false;
        UiNode n = b.node;
        return n.attr("aria-label") != null || b.tag().equals("button") || b.widget != null && b.widget.focusable()
                || b.style.get("onclick") != null;
    }

    /** 가장 가까운 읽을 만한 조상(자기 포함). */
    static LayoutBox target(UiDocument doc, LayoutBox from) {
        for (LayoutBox b = from; b != null; b = b.parent) {
            if ("true".equals(b.node.attr("aria-hidden"))) return null;
            if (narratable(doc, b)) return b;
        }
        return null;
    }

    static String text(UiDocument doc, UiNode n) {
        for (UiNode p = n; p != null; p = p.parent()) if ("true".equals(p.attr("aria-hidden"))) return null;
        String name = first(doc, n.attr("aria-label"), n.attr("text"), deepText(n), n.attr("placeholder"), n.attr("tooltip"));
        String tag = n.tag();
        String state = switch (tag) {
            case "checkbox", "toggle", "radio" -> I18n.tr(on(doc, n) ? "better_uiux.narration.on" : "better_uiux.narration.off");
            case "slider", "number", "progress", "textfield", "textarea", "color-input", "keybind" -> {
                String v = n.attr("value");
                yield v == null || v.isBlank() ? null : strip(doc.interpolate(v));
            }
            case "select" -> {
                String v = n.attr("value");
                yield v == null ? null : strip(doc.interpolate(v));
            }
            default -> null;
        };
        String role = switch (tag) {
            case "button" -> I18n.tr("better_uiux.narration.role.button");
            case "checkbox", "toggle" -> I18n.tr("better_uiux.narration.role.checkbox");
            case "radio" -> I18n.tr("better_uiux.narration.role.radio");
            case "slider", "number" -> I18n.tr("better_uiux.narration.role.slider");
            case "textfield", "textarea" -> I18n.tr("better_uiux.narration.role.textfield");
            case "select" -> I18n.tr("better_uiux.narration.role.select");
            default -> n.attr("onClick") != null || n.attr("onclick") != null ? I18n.tr("better_uiux.narration.role.button") : null;
        };
        StringBuilder sb = new StringBuilder();
        if (name != null) sb.append(name);
        if (role != null) sb.append(sb.length() > 0 ? ", " : "").append(role);
        if (state != null) sb.append(sb.length() > 0 ? ", " : "").append(state);
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 켜졌는가: 위젯·폼과 같이 바인딩을 푼 값을 HTML 식으로 읽는다({@link UiNode#flagValue(String, java.util.function.UnaryOperator)}, 결정 D9). */
    private static boolean on(UiDocument doc, UiNode n) { return UiNode.flagValue(n.attr("checked"), doc::interpolate); }

    private static String first(UiDocument doc, String... values) {
        for (String v : values) {
            if (v == null) continue;
            String t = strip(doc.interpolate(v)).trim();
            if (!t.isEmpty() && !t.contains("{")) return t;
        }
        return null;
    }

    /** 자손 label/button 의 글자를 이어 붙인다(stack 으로 만든 단추). */
    private static String deepText(UiNode n) {
        StringBuilder sb = new StringBuilder();
        collect(n, sb, 0);
        return sb.length() == 0 ? null : sb.toString();
    }

    private static void collect(UiNode n, StringBuilder sb, int depth) {
        if (depth > 6) return;
        for (UiNode c : n.childNodes()) {
            if (c.isText()) {
                if (!c.text().isBlank()) sb.append(sb.length() > 0 ? " " : "").append(c.text().trim());
            } else if (!"true".equals(c.attr("aria-hidden"))) {
                String t = c.attr("aria-label") != null ? c.attr("aria-label") : c.attr("text");
                if (t != null && !t.isBlank() && (c.tag().equals("label") || c.tag().equals("button") || c.tag().equals("rich-text") || c.attr("aria-label") != null)) {
                    sb.append(sb.length() > 0 ? " " : "").append(t.trim());
                } else {
                    collect(c, sb, depth + 1);
                }
            }
        }
    }

    /** 게임 서식(§ 코드)을 뺀다. */
    static String strip(String s) { return s == null ? "" : s.replaceAll("§.", ""); }
}
