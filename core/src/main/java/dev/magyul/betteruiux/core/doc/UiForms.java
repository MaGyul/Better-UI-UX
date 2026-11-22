package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code <form>}: 안의 입력({@code name} 이 있는 것)의 값을 모으고, {@code required} 를 검사하고, 처음 값으로 되돌린다.
 * 문서({@link UiDocument})가 제출·초기화를 부른다. 모든 메서드는 문서 잠금 아래에서 불린다.
 */
final class UiForms {
    private UiForms() {}

    static final Set<String> INPUTS = Set.of("textfield", "number", "select", "slider", "checkbox", "toggle", "radio", "textarea", "color-input", "keybind");

    static UiNode closestForm(UiNode n) {
        for (UiNode p = n; p != null; p = p.parent()) if (p.tag().equals("form")) return p;
        return null;
    }

    /** 폼 안의 입력(문서 순서). 안쪽의 다른 폼은 건너뛴다. */
    static List<UiNode> inputs(UiNode form) {
        List<UiNode> out = new ArrayList<>();
        collect(form, out, true);
        return out;
    }

    private static void collect(UiNode n, List<UiNode> out, boolean top) {
        for (UiNode c : n.children()) {
            if (c.tag().equals("form") && !top) continue;
            if (INPUTS.contains(c.tag())) out.add(c);
            collect(c, out, false);
        }
    }

    private static boolean checkable(UiNode n) { return n.tag().equals("checkbox") || n.tag().equals("toggle") || n.tag().equals("radio"); }

    /** 켜졌는가: 위젯과 같이 바인딩을 푼 값을 HTML 식으로 읽는다({@link UiNode#flagValue(String, java.util.function.UnaryOperator)}, 결정 D9). */
    private static boolean on(UiDocument doc, UiNode n) { return UiNode.flagValue(n.attr("checked"), doc::interpolate); }

    /**
     * 이름 → 값. 글자 입력·선택은 글자, 수 입력·슬라이더는 수, 체크박스·스위치는 참/거짓({@code value} 가 있으면 켜졌을 때 그 글자, 꺼지면 빼고),
     * 라디오는 같은 이름 중 켜진 것의 {@code value}(없으면 null).
     */
    static Map<String, Object> values(UiDocument doc, UiNode form) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (UiNode n : inputs(form)) {
            String name = n.attr("name");
            if (name == null || name.isBlank()) continue;
            String v = n.attr("value") == null ? null : doc.interpolate(n.attr("value"));
            switch (n.tag()) {
                case "radio" -> {
                    if (on(doc, n)) out.put(name, v == null ? doc.interpolate(String.valueOf(n.attr("text"))) : v);
                    else out.putIfAbsent(name, null);
                }
                case "checkbox", "toggle" -> {
                    if (v == null) out.put(name, on(doc, n));
                    else if (on(doc, n)) out.put(name, v);
                }
                case "number", "slider" -> {
                    double d = BindExpr.num(v);
                    out.put(name, v == null || v.isBlank() || Double.isNaN(d) ? null : (Object) d);
                }
                default -> out.put(name, v == null ? "" : v);
            }
        }
        return out;
    }

    /** 비었는지(required 검사). */
    private static boolean empty(UiDocument doc, UiNode form, UiNode n) {
        if (n.tag().equals("radio")) {                                    // 같은 이름의 라디오 중 하나라도 켜져 있으면 된다
            String name = n.attr("name");
            for (UiNode o : inputs(form)) if (o.tag().equals("radio") && name != null && name.equals(o.attr("name")) && on(doc, o)) return false;
            return !on(doc, n);
        }
        if (checkable(n)) return !on(doc, n);
        String v = n.attr("value");
        return v == null || doc.interpolate(v).isBlank();
    }

    /** {@code required}: {@code checked}·{@code readonly} 처럼 바인딩을 푼 값을 HTML 식으로 읽는다({@link TagSpecs#HTML_FLAGS}, 선택자 {@code :required} 와 같다). */
    static boolean required(UiDocument doc, UiNode n) { return UiNode.flagValue(n.attr("required"), doc::interpolate); }

    /** {@code required} 를 검사해 {@code aria-invalid} 를 달고 뗀다({@code :invalid}). @return 틀린 입력(문서 순서), 없으면 빈 목록 */
    static List<UiNode> validate(UiDocument doc, UiNode form) {
        List<UiNode> bad = new ArrayList<>();
        for (UiNode n : inputs(form)) {
            boolean invalid = required(doc, n) && enabled(n) && !readOnly(doc, n) && empty(doc, form, n);
            mark(doc, n, invalid);
            if (invalid) bad.add(n);
        }
        return bad;
    }

    /** 값이 바뀐 입력이 틀렸다고 표시돼 있으면 다시 검사한다(고치는 즉시 :invalid 가 풀린다). */
    static void revalidate(UiDocument doc, UiNode n) {
        if (!"true".equals(n.attr("aria-invalid"))) return;
        UiNode form = closestForm(n);
        if (form != null) mark(doc, n, required(doc, n) && !readOnly(doc, n) && empty(doc, form, n));
    }

    private static void mark(UiDocument doc, UiNode n, boolean invalid) {
        String now = n.attr("aria-invalid");
        if (invalid && !"true".equals(now)) doc.elementOf(n).setAttr("aria-invalid", "true");
        else if (!invalid && now != null) doc.elementOf(n).setAttr("aria-invalid", null);
    }

    /** HTML 처럼 {@code readonly} 글자 칸은 {@code required} 검사에서 빠진다: 사용자가 채울 수 없는 칸이 보내기를 영영 막지 않게. */
    private static boolean readOnly(UiDocument doc, UiNode n) {
        return (n.tag().equals("textfield") || n.tag().equals("textarea")) && UiNode.flagValue(n.attr("readonly"), doc::interpolate);
    }

    private static boolean enabled(UiNode n) { return !"false".equalsIgnoreCase(String.valueOf(n.attr("enabled")).trim()); }

    /** 처음 값(위젯이 처음 만들어질 때 기록한 것)으로 되돌리고 틀림 표시를 지운다. */
    static void reset(UiDocument doc, UiNode form, Map<UiNode, String[]> initial) {
        for (UiNode n : inputs(form)) {
            String[] init = initial.get(n);
            if (init == null) continue;
            UiElement el = doc.elementOf(n);
            // 양방향({=경로})이면 속성을 바꾸는 것으로 데이터도 되돌아간다
            if (!java.util.Objects.equals(n.attr("value"), init[0])) el.setAttr("value", init[0]);
            if (!java.util.Objects.equals(n.attr("checked"), init[1])) el.setAttr("checked", init[1]);
            mark(doc, n, false);
        }
    }
}
