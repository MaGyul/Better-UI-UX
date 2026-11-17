package dev.magyul.betteruiux.core.style;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.anim.Keyframes;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.StyleMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 스타일 캐스케이드. 낮은 우선순위 → 높은 우선순위:
 * <ol>
 *   <li>부모에게서 상속(color, shadow, text-align, {@code --변수})</li>
 *   <li>XML 속성 (HTML 의 presentational attribute 와 같은 위치)</li>
 *   <li>스타일시트 규칙 — {@code !important} 여부, 특이도, 선언 순서 순</li>
 *   <li>인라인 {@code style="..."}</li>
 * </ol>
 * 마지막에 {@code var(--x, 기본값)} 을 치환한다. :hover/:active 규칙은 {@link LayoutBox#overlays} 로 분리한다.
 */
public final class StyleResolver {
    private record Entry(Selector selector, List<Stylesheet.Declaration> declarations, int ordinal,
                         List<MediaQuery> media) {}

    private record Applied(Stylesheet.Declaration decl, int specificity, int ordinal) {}

    private static final Set<String> INHERITED = Set.of("color", "shadow", "text-align", "cursor", "font-style", "font-family",
            "font-size", "line-height", "letter-spacing", "font-weight", "white-space", "text-transform",
            "visibility", "pointer-events", "accent-color", "text-indent", "word-break", "overflow-wrap");
    private static final Map<String, String> ALIASES = Map.of("background-color", "background",
            "justify-content", "justify", "align-items", "align", "flex-grow", "grow");
    private static final int MAX_VAR_DEPTH = 8;

    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Keyframes> keyframes = new HashMap<>();

    public StyleResolver(List<Stylesheet> sheets) {
        int ordinal = 0;
        for (Stylesheet sheet : sheets) {
            keyframes.putAll(sheet.keyframes());   // 같은 이름이면 나중 시트가 이긴다
            for (Stylesheet.Rule r : sheet.rules()) entries.add(new Entry(r.selector(), r.declarations(), ordinal++, r.media()));
        }
    }

    private java.util.function.BinaryOperator<String> inlineAssets;

    /**
     * 요소 속성값(키, 값 → 값)을 스타일에 넣기 전에 바꾸는 함수. UI 팩 문서가 상대 이미지 주소를 푸는 데 쓴다(없으면 null).
     * {@code src}, {@code style}, 그리고 {@code url(} 이 든 값에만 불린다.
     */
    public void setInlineAssets(java.util.function.BinaryOperator<String> rewriter) { this.inlineAssets = rewriter; }

    private String asset(String key, String value) {
        return inlineAssets != null && value != null && (key.equals("src") || value.contains("url(")) ? inlineAssets.apply(key, value) : value;
    }

    /** 이름으로 {@code @keyframes} 를 찾는다(없으면 null). */
    public Keyframes keyframes(String name) { return keyframes.get(name); }

    private final Counters counters = new Counters();

    /** CSS 카운터 상태. 레이아웃이 스타일을 문서 순서로 해석하면서 요소마다 enter/leave 를 부른다. */
    public Counters counters() { return counters; }

    /** 부모가 먼저 해석돼 있어야 한다(위에서 아래로 호출). */
    public void resolve(LayoutBox box) {
        StyleMap base = new StyleMap();

        LayoutBox parent = box.parent;
        if (parent != null) {
            for (Map.Entry<String, String> e : parent.style.entries().entrySet()) {
                if (INHERITED.contains(e.getKey()) || e.getKey().startsWith("--")) base.put(e.getKey(), e.getValue());
            }
        }
        applyTagDefaults(box, base);
        for (Map.Entry<String, String> e : box.node.attributes().entrySet()) {
            if (!e.getKey().equals("style")) {
                String key = e.getKey().toLowerCase();
                put(base, key, asset(key, e.getValue()));
            }
        }

        List<Applied> staticRules = new ArrayList<>();
        List<Entry> dynamicEntries = new ArrayList<>();
        for (Entry e : entries) {
            if (!mediaOk(e.media()) || box.synthetic || e.selector().pseudoElement() != null) continue;
            if (e.selector().hasDynamic()) {                 // :hover/:active/:focus 가 어느 단계에든 있는 규칙: 그리기 때 판정
                if (e.selector().maybeMatches(box.node)) dynamicEntries.add(e);
                continue;
            }
            if (!e.selector().matches(box)) continue;
            for (Stylesheet.Declaration d : e.declarations()) {
                staticRules.add(new Applied(d, e.selector().specificity(), e.ordinal()));
            }
        }
        Set<String> sheetImportant = apply(base, staticRules);

        // inline 은 시트 규칙을 이기지만, 시트의 !important 는 inline(일반)을 이긴다. inline !important 가 최종 승자.
        String inline = box.node.attr("style");
        if (inline != null) {
            if (inlineAssets != null) inline = inlineAssets.apply("style", inline);
            for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(inline)) {
                String key = ALIASES.getOrDefault(d.prop(), d.prop());
                if (d.important() || !sheetImportant.contains(key)) put(base, d.prop(), d.value());
            }
        }
        substituteVars(base);
        finish(base, parent, null);
        box.style = base;

        List<LayoutBox.DynRule> dyn = new ArrayList<>();
        for (Entry e : dynamicEntries) {
            StyleMap normal = new StyleMap(), important = new StyleMap();
            for (Stylesheet.Declaration d : e.declarations()) put(d.important() ? important : normal, d.prop(), d.value());
            for (StyleMap m : new StyleMap[] {normal, important}) {
                substituteVars(m, base);
                finish(m, parent, base);
            }
            dyn.add(new LayoutBox.DynRule(e.selector(), normal, important, e.selector().specificity(), e.ordinal()));
        }
        dyn.sort(Comparator.comparingInt(LayoutBox.DynRule::specificity).thenComparingInt(LayoutBox.DynRule::ordinal));
        box.dynRules = dyn;
    }

    // ---- 값 후처리: 숏핸드 마무리, inherit/initial/unset, currentColor, 단위/calc ----

    private static final Set<String> LENGTH_PROPS = Set.of("width", "height", "min-width", "max-width", "min-height",
            "max-height", "margin", "padding", "gap", "x", "y", "border", "translate-x", "translate-y",
            "row-gap", "column-gap", "top", "left", "right", "bottom", "flex-basis", "border-radius",
            "border-top-left-radius", "border-top-right-radius", "border-bottom-right-radius", "border-bottom-left-radius",
            "border-top-width", "border-right-width", "border-bottom-width", "border-left-width",
            "outline-width", "outline-offset");
    private static final Set<String> COLOR_PROPS = Set.of("background", "border-color", "tint", "bar-color",
            "fill-color", "check-color", "block-tint", "hover-background", "pressed-background", "disabled-background");

    private int viewW, viewH;

    /** font-size 를 부모 기준으로 계산한 px 문자열로 바꾼다(em/%/키워드 포함). 해석 불가면 null. */
    private static String fontSize(String v, String parentPx, CssMath.Env env) {
        double parent = 8;
        try {
            if (parentPx != null) parent = Double.parseDouble(parentPx.trim());
        } catch (NumberFormatException ignored) {
            // 부모 값이 이상하면 기본 8
        }
        String t = v.trim().toLowerCase();
        switch (t) {
            case "xx-small": return "5";
            case "x-small": return "6";
            case "small": return "7";
            case "medium": return "8";
            case "large": return "10";
            case "x-large": return "12";
            case "xx-large": return "16";
            case "smaller": return CssMath.fmt(parent * 0.8);
            case "larger": return CssMath.fmt(parent * 1.25);
            default: break;
        }
        try {
            if (t.endsWith("rem")) return CssMath.fmt(Double.parseDouble(t.substring(0, t.length() - 3)) * CssMath.EM);
            if (t.endsWith("em")) return CssMath.fmt(Double.parseDouble(t.substring(0, t.length() - 2)) * parent);
            if (t.endsWith("%")) return CssMath.fmt(Double.parseDouble(t.substring(0, t.length() - 1)) / 100 * parent);
            String r = CssMath.resolve(t, env);
            if (r.endsWith("px")) r = r.substring(0, r.length() - 2);
            return CssMath.fmt(Double.parseDouble(r.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean mediaOk(List<MediaQuery> media) {
        for (MediaQuery q : media) if (!q.matches(viewW, viewH)) return false;
        return true;
    }

    /** vw/vh/vmin/vmax 와 {@code @media} 에 쓰는 뷰포트 크기(레이아웃을 시작할 때마다 갱신). */
    public void setViewport(int w, int h) {
        this.viewW = w;
        this.viewH = h;
    }

    /**
     * @param base 오버레이일 때 기준 스타일(currentColor 의 폴백), 기준 스타일 자신이면 null
     */
    private void finish(StyleMap m, LayoutBox parent, StyleMap base) {
        Shorthands.finish(m);
        dev.magyul.betteruiux.core.anim.TimingLonghands.merge(m, base);
        for (Map.Entry<String, String> e : new ArrayList<>(m.entries().entrySet())) {
            String key = e.getKey(), v = e.getValue().trim();
            String kw = v.toLowerCase();
            if (kw.equals("inherit") || kw.equals("initial") || kw.equals("unset") || kw.equals("revert")) {
                boolean inherit = kw.equals("inherit") || (kw.equals("unset") && (INHERITED.contains(key) || key.startsWith("--")));
                String pv = inherit && parent != null ? parent.style.get(key) : null;
                if (pv != null) m.put(key, pv);
                else m.entries().remove(key);
            }
        }
        String fallbackColor = base != null ? base.get("color") : null;
        for (String key : COLOR_PROPS) {
            String v = m.get(key);
            if (v != null && v.trim().equalsIgnoreCase("currentcolor")) {
                String c = m.get("color", fallbackColor);
                m.put(key, c != null ? c : "#FFFFFF");
            }
        }
        if ("currentcolor".equalsIgnoreCase(m.get("color", ""))) {
            String pc = parent != null ? parent.style.get("color") : null;
            if (pc != null) m.put("color", pc);
            else m.entries().remove("color");
        }
        CssMath.Env env = new CssMath.Env(viewW, viewH);
        String fs = m.get("font-size");
        if (fs != null) {
            String parentFs = parent != null ? parent.style.get("font-size") : null;
            String px = fontSize(fs, parentFs, env);
            if (px != null) m.put("font-size", px);
            else m.entries().remove("font-size");
        }
        for (String key : LENGTH_PROPS) {
            String v = m.get(key);
            if (v != null) m.put(key, CssMath.resolve(v, env));
        }
    }

    /**
     * {@code ::before} / {@code ::after} 의 계산된 스타일. {@code content} 가 없거나 none 이면 null.
     * 값은 {@code box.style} 의 {@code --변수} 로 치환한다(동적 의사 클래스가 붙은 가상 요소 규칙은 쓰지 않는다).
     */
    public StyleMap pseudoStyle(LayoutBox box, String which) {
        List<Applied> rules = new ArrayList<>();
        for (Entry e : entries) {
            if (!which.equals(e.selector().pseudoElement()) || !mediaOk(e.media()) || e.selector().hasDynamic()) continue;
            if (!e.selector().matches(box)) continue;
            for (Stylesheet.Declaration d : e.declarations()) rules.add(new Applied(d, e.selector().specificity(), e.ordinal()));
        }
        if (rules.isEmpty()) return null;
        StyleMap m = new StyleMap();
        apply(m, rules);
        substituteVars(m, box.style);
        String content = ContentValue.eval(m.get("content"), box.node, counters);
        if (content == null) return null;
        m.put("content", content);
        return m;
    }

    // ---- 값 출처 설명 (에디터 툴팁) ----

    /** 선언 {@code declProp} 이 계산된 속성 {@code key} 의 값에 영향을 주는지(숏핸드/롱핸드 포함). */
    static boolean affects(String declProp, String key) {
        if (declProp.equals(key)) return true;
        return switch (declProp) {
            case "border" -> key.equals("border-color") || key.equals("border-style");
            case "border-width" -> key.equals("border") || key.startsWith("border-") && key.endsWith("-width");
            case "border-color" -> key.startsWith("border-") && key.endsWith("-color");
            case "border-top", "border-right", "border-bottom", "border-left" ->
                    key.equals(declProp + "-width") || key.equals(declProp + "-color");
            case "flex" -> key.equals("grow") || key.equals("flex-shrink") || key.equals("flex-basis");
            case "outline" -> key.startsWith("outline-");
            case "margin-top", "margin-right", "margin-bottom", "margin-left" -> key.equals("margin");
            case "padding-top", "padding-right", "padding-bottom", "padding-left" -> key.equals("padding");
            default -> false;
        };
    }

    /**
     * 이 요소의 {@code prop} 값이 어디서 왔는지 사람이 읽을 문장으로 설명한다(우선순위: inline → 스타일 규칙 → XML 속성 → 태그 기본값 → 상속).
     * 값이 없으면 "지정 없음". 애니메이션이 덧입힌 값은 반영하지 않는다.
     */
    public String explain(LayoutBox box, String prop) {
        String key = ALIASES.getOrDefault(prop, prop);
        String value = box.style.get(key);
        String inlineHit = null;
        boolean inlineImportant = false;
        String inline = box.node.attr("style");
        if (inline != null) {
            for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(inline)) {
                if (affects(ALIASES.getOrDefault(d.prop(), d.prop()), key)) {
                    inlineHit = d.prop() + ": " + d.value();
                    inlineImportant = d.important();
                }
            }
        }
        record Hit(Entry entry, Stylesheet.Declaration decl) {}
        List<Hit> hits = new ArrayList<>();
        if (!box.synthetic) {
            for (Entry e : entries) {
                if (!mediaOk(e.media()) || e.selector().pseudoElement() != null || e.selector().hasDynamic()) continue;
                if (!e.selector().matches(box)) continue;
                for (Stylesheet.Declaration d : e.declarations()) {
                    if (affects(ALIASES.getOrDefault(d.prop(), d.prop()), key)) hits.add(new Hit(e, d));
                }
            }
        }
        hits.sort(Comparator.comparing((Hit h) -> h.decl().important())
                .thenComparingInt(h -> h.entry().selector().specificity())
                .thenComparingInt(h -> h.entry().ordinal()));
        Hit best = hits.isEmpty() ? null : hits.get(hits.size() - 1);
        String origin;
        if (inlineHit != null && (inlineImportant || best == null || !best.decl().important())) {
            origin = I18n.tr("better_uiux.style.origin.inline", inlineHit);
        } else if (best != null) {
            origin = I18n.tr("better_uiux.style.origin.rule", best.entry().selector(),
                    best.decl().prop() + ": " + best.decl().value() + (best.decl().important() ? " !important" : ""));
        } else if (box.node.attributes().containsKey(key)) {
            origin = I18n.tr("better_uiux.style.origin.attribute", key, box.node.attr(key));
        } else {
            StyleMap defaults = new StyleMap();
            applyTagDefaults(box, defaults);
            if (defaults.has(key)) {
                origin = I18n.tr("better_uiux.style.origin.tag_default", box.tag());
            } else if (value != null && (INHERITED.contains(key) || key.startsWith("--")) && box.parent != null
                    && box.parent.style.has(key)) {
                origin = I18n.tr("better_uiux.style.origin.inherited", box.parent.tag());
            } else {
                origin = value == null ? I18n.tr("better_uiux.style.origin.unset") : I18n.tr("better_uiux.style.origin.computed");
            }
        }
        for (LayoutBox.DynRule r : box.dynRules) {
            if (r.normal().has(key) || r.important().has(key)) {
                origin = I18n.tr("better_uiux.style.origin.with_state", origin, r.selector());
                break;
            }
        }
        return origin;
    }

    /** 내장 태그의 기본 모양(속성/스타일시트가 있으면 그것이 이긴다). */
    private static void applyTagDefaults(LayoutBox box, StyleMap base) {
        switch (box.tag()) {
            case "separator" -> {
                boolean vertical = box.parent != null && box.parent.tag().equals("row");
                base.put("width", vertical ? "1" : "fill");
                base.put("height", vertical ? "fill" : "1");
                base.put("background", "#FFFFFF66");
            }
            case "tab" -> {                                  // 탭 내용은 탭 영역 전체를 쓴다
                base.put("width", "fill");
                base.put("height", "fill");
            }
            case "popover" -> {                              // 화면 기준으로 떠 있는 상자. open 일 때만 보인다(자리는 UiPopovers 가 정한다)
                base.put("position", "fixed");
                base.put("z-index", "1000");
                base.put("background", "#161820F0");
                base.put("border", "1");
                base.put("border-color", "#8A8FA8FF");
                base.put("padding", "3");
                base.put("gap", "1");
                if (!dev.magyul.betteruiux.core.doc.UiPopovers.isOpenAttr(box.node.attr("open"))) base.put("visible", "false");
            }
            case "dialog" -> {
                base.put("anchor", "center");
                base.put("background", "#161820F0");
                base.put("border", "1");
                base.put("border-color", "#8A8FA8FF");
                base.put("padding", "8");
            }
            default -> { }
        }
    }

    /** 규칙을 우선순위 순으로 적용하고, {@code !important} 로 설정된 (별칭 해석 후) 속성 이름을 돌려준다. */
    private static Set<String> apply(StyleMap target, List<Applied> list) {
        list.sort(Comparator
                .comparing((Applied a) -> a.decl().important())
                .thenComparingInt(Applied::specificity)
                .thenComparingInt(Applied::ordinal));
        Set<String> important = new java.util.HashSet<>();
        for (Applied a : list) {
            put(target, a.decl().prop(), a.decl().value());
            if (a.decl().important()) important.add(ALIASES.getOrDefault(a.decl().prop(), a.decl().prop()));
        }
        return important;
    }

    private static void put(StyleMap m, String key, String value) {
        key = ALIASES.getOrDefault(key, key);
        if (!Shorthands.put(m, key, value)) m.put(key, value);
    }

    // ---- var() 치환 ----

    private static void substituteVars(StyleMap m) { substituteVars(m, m); }

    /** @param customSource {@code --변수} 를 찾을 맵(오버레이는 기준 스타일의 변수를 쓴다) */
    private static void substituteVars(StyleMap m, StyleMap customSource) {
        // 변수 값끼리의 참조를 먼저 풀어 둔다.
        Map<String, String> custom = new HashMap<>();
        for (Map.Entry<String, String> e : customSource.entries().entrySet()) {
            if (e.getKey().startsWith("--")) custom.put(e.getKey(), e.getValue());
        }
        for (int pass = 0; pass < MAX_VAR_DEPTH; pass++) {
            boolean changed = false;
            for (Map.Entry<String, String> e : custom.entrySet()) {
                String r = replaceVars(e.getValue(), custom);
                if (!r.equals(e.getValue())) {
                    e.setValue(r);
                    changed = true;
                }
            }
            if (!changed) break;
        }
        for (Map.Entry<String, String> e : new ArrayList<>(m.entries().entrySet())) {
            String v = e.getValue();
            if (!v.contains("var(")) continue;
            m.put(e.getKey(), e.getKey().startsWith("--") ? custom.getOrDefault(e.getKey(), replaceVars(v, custom))
                    : replaceVars(v, custom));
        }
    }

    /** {@code var(--name)} / {@code var(--name, fallback)} 를 한 단계 치환한다. 정의가 없고 fallback 도 없으면 그대로 둔다. */
    static String replaceVars(String value, Map<String, String> custom) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < value.length()) {
            int at = value.indexOf("var(", i);
            if (at < 0) {
                out.append(value, i, value.length());
                break;
            }
            out.append(value, i, at);
            int depth = 0, end = -1;
            for (int k = at + 3; k < value.length(); k++) {
                char c = value.charAt(k);
                if (c == '(') depth++;
                else if (c == ')' && --depth == 0) {
                    end = k;
                    break;
                }
            }
            if (end < 0) {
                out.append(value, at, value.length());
                break;
            }
            String inner = value.substring(at + 4, end);
            String name = inner, fallback = null;
            int comma = topLevelComma(inner);
            if (comma >= 0) {
                name = inner.substring(0, comma);
                fallback = inner.substring(comma + 1).trim();
            }
            name = name.trim();
            String resolved = custom.get(name);
            if (resolved != null) out.append(resolved);
            else if (fallback != null) out.append(fallback);
            else out.append(value, at, end + 1);
            i = end + 1;
        }
        return out.toString();
    }

    private static int topLevelComma(String s) {
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == ',' && depth == 0) return i;
        }
        return -1;
    }
}
