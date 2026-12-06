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
 * 마지막에 {@code var(--x, 기본값)} 을 치환한다. :hover/:active 규칙은 {@link LayoutBox#dynRules} 로 분리하고, 그릴 때 같은 순서
 * (important, 특이도, 선언 순서, inline 은 그 뒤)로 기준 스타일과 섞는다({@link LayoutBox#origins}).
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
    /** {@code var()} 가 다른 변수를 거쳐 들어갈 수 있는 깊이(그 변수에서 잰 참조 사슬 길이). 넘으면 그 {@code --변수} 는 무효. */
    static final int MAX_VAR_DEPTH = 32;
    /** {@code var(--a, var(--b, ...))} 처럼 fallback 이 겹칠 수 있는 깊이. 넘으면 그 값은 무효(재귀가 스택을 다 쓰지 않게 한다). */
    static final int MAX_VAR_FALLBACK_DEPTH = 8;
    /** {@code var()} 를 푼 값의 최대 길이(글자). 넘으면 무효. 서로를 여러 번 부르는 변수 사슬이 메모리를 다 쓰지 않게 한다. */
    static final int MAX_VAR_LENGTH = 16 * 1024;
    /**
     * 레이아웃 한 번에서 {@code var()} 치환으로 새로 만들 수 있는 글자 수의 합. 다 쓰면 그 뒤로 새 문자열을 만들어야 하는 값은 무효.
     * 요소마다 긴 변수를 다시 펼쳐 메모리를 다 쓰지 않게 한다(값 전체가 {@code var()} 하나면 복사하지 않으니 세지 않는다).
     */
    static final int MAX_VAR_TOTAL = 4 * 1024 * 1024;

    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Keyframes> keyframes = new HashMap<>();
    private final Map<String, CustomProperty> registered = new java.util.LinkedHashMap<>();

    public StyleResolver(List<Stylesheet> sheets) {
        int ordinal = 0;
        for (Stylesheet sheet : sheets) {
            keyframes.putAll(sheet.keyframes());   // 같은 이름이면 나중 시트가 이긴다
            for (CustomProperty p : sheet.properties().values()) registered.putIfAbsent(p.name(), p);   // @property 는 처음 것이 이긴다(CSS 와 같다)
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

    /** {@code @property} 로 등록한 변수(이름 → 정의). 없으면 비어 있다. */
    public Map<String, CustomProperty> registered() { return java.util.Collections.unmodifiableMap(registered); }

    /**
     * 움직이는 등록 변수로 속성을 다시 푼다(애니메이션 엔진이 프레임마다 부른다, F10c). {@code customs} 의 {@code --변수} 값(움직이는 값 포함)으로
     * {@code templates} 의 원래 글을 풀고, 줄임 속성을 나누고 길이 단위를 px 로 바꾼 결과를 돌려준다. 풀리지 않는 속성은 빠진다.
     *
     * @param keys 다시 풀 키(템플릿의 키)
     * @param live 지금 움직이는 등록 변수 이름: 그 값은 {@code customs} 의 것을 쓰고, 다른 {@code --변수} 는 원래 글로 다시 푼다
     */
    public StyleMap reexpand(StyleMap customs, Map<String, String> templates, java.util.Collection<String> keys, Set<String> live) {
        Map<String, String> raw = new HashMap<>();
        for (Map.Entry<String, String> e : customs.entries().entrySet()) if (e.getKey().startsWith("--")) raw.put(e.getKey(), e.getValue());
        for (Map.Entry<String, String> e : templates.entrySet()) {
            if (e.getKey().startsWith("--") && !live.contains(e.getKey())) raw.put(e.getKey(), e.getValue());
        }
        long saved = varChars;
        varChars = 0;                                     // 프레임마다 새로 푸는 값은 레이아웃 예산과 따로 센다
        try {
            Vars vars = new Vars(raw);
            StyleMap out = new StyleMap();
            for (String key : keys) {
                String tpl = templates.get(key);
                if (tpl == null) continue;
                String r = key.startsWith("--") ? vars.get(key) : vars.replace(tpl, true, 0);
                if (r != null) out.put(key, r);
            }
            Shorthands.finish(out);
            CssMath.Env env = new CssMath.Env(viewW, viewH);
            for (Map.Entry<String, String> e : out.entries().entrySet()) e.setValue(CssMath.resolve(e.getValue(), env));
            return out;
        } finally {
            varChars = saved;
        }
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
                if (INHERITED.contains(e.getKey()) || e.getKey().startsWith("--") && inheritsVar(e.getKey())) base.put(e.getKey(), e.getValue());
            }
        }
        applyTagDefaults(box, base);
        for (Map.Entry<String, String> e : box.node.attributes().entrySet()) {
            if (!e.getKey().equals("style")) {
                String key = e.getKey().toLowerCase();
                // <player-model scale="30"> 의 scale 은 모델 크기다(CSS scale 이 아니다). 전에는 CSS scale: 30 도 걸렸는데 모델(그림 속 그림)이 변환을
                // 따르지 않아 보이지 않았다. 모델이 변환을 따르게 되면서 30배로 커지므로 이 속성은 스타일로 옮기지 않는다(code-issues 8.5-44)
                // 같은 까닭으로 백엔드 태그(item-slot·item-grid·player-model)가 따로 선언한 속성(columns·count·frame·scale…)은 백엔드가 속성으로 읽는다.
                // 스타일로 옮기면 CSS 이름과 겹치는 것(columns·count)이 엉뚱한 스타일 항목이 되므로 건너뛴다(code-issues 8.15-8)
                if (backendAttr(box.tag(), key)) continue;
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
        List<Stylesheet.Declaration> inlineApplied = new ArrayList<>();
        String inline = box.node.attr("style");
        if (inline != null) {
            if (inlineAssets != null) inline = inlineAssets.apply("style", inline);
            for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(inline)) {
                String key = ALIASES.getOrDefault(d.prop(), d.prop());
                if (d.important() || !sheetImportant.contains(key)) {
                    put(base, d.prop(), d.value());
                    inlineApplied.add(d);
                }
            }
        }
        Map<String, String> templates = registered.isEmpty() ? Map.of() : templatesOf(base);
        substituteVars(base);
        if (!registered.isEmpty() && checkRegistered(base) && !templates.isEmpty()) {
            // 타입이 맞지 않아 초기값으로 바뀐 등록 변수: 그 변수를 쓴 속성을 바뀐 값으로 다시 푼다
            base.entries().putAll(reexpand(base, templates, templates.keySet(), registered.keySet()).entries());
        }
        finish(base, parent, null);
        if (!registered.isEmpty()) {
            Map<String, String> vars = new HashMap<>();
            for (String name : registered.keySet()) {
                String v = base.get(name);
                if (v != null) vars.put(name, v);
            }
            base.setTemplates(templates, vars);
        }
        box.style = base;
        box.origins = dynamicEntries.isEmpty() ? Map.of() : origins(base, staticRules, inlineApplied);

        List<LayoutBox.DynRule> dyn = new ArrayList<>();
        for (Entry e : dynamicEntries) {
            StyleMap normal = new StyleMap(), important = new StyleMap();
            for (Stylesheet.Declaration d : e.declarations()) put(d.important() ? important : normal, d.prop(), d.value());
            for (StyleMap m : new StyleMap[] {normal, important}) {
                substituteVars(m, base);
                finish(m, parent, base);
            }
            dyn.add(new LayoutBox.DynRule(e.selector(), normal, important, e.selector().specificity(), e.ordinal(),
                    animatesLayout(normal, base) || animatesLayout(important, base)));
        }
        dyn.sort(Comparator.comparingInt(LayoutBox.DynRule::specificity).thenComparingInt(LayoutBox.DynRule::ordinal));
        box.dynRules = dyn;
    }

    /** {@code animation} 값마다 그 {@code @keyframes} 가 레이아웃 속성을 움직이는지(시트가 같으면 답도 같다). */
    private final Map<String, Boolean> animatesLayoutCache = new HashMap<>();
    /** {@link #animatesLayoutCache} 의 최대 크기. 키가 {@code var()} 를 푼 값이라 바인딩이 바뀌는 대로 늘 수 있어, 넘으면 비운다. */
    static final int MAX_ANIMATES_LAYOUT_CACHE = 256;

    /**
     * 상태 규칙의 덧입힘 {@code m} 이 맞고 안 맞고에 따라 레이아웃 속성({@link dev.magyul.betteruiux.core.anim.Interpolator#LAYOUT})을
     * 움직이는 애니메이션이 바뀌는지. {@code m} 이 애니메이션을 건드리면({@code animation*}) 자기 애니메이션뿐 아니라 그것이 멈추거나 바꾸는
     * 기준 스타일의 애니메이션도 본다({@code #b:hover { animation: none }} 이 레이아웃을 움직이는 기본 애니메이션을 멈추면, 벗어날 때
     * 다시 배치해야 그 애니메이션이 다시 돈다).
     */
    private boolean animatesLayout(StyleMap m, StyleMap base) {
        boolean touches = false;
        for (String k : m.entries().keySet()) {
            if (k.equals("animation") || k.startsWith("animation-")) {
                touches = true;
                break;
            }
        }
        return touches && (movesLayout(m.get("animation")) || movesLayout(base.get("animation")));
    }

    /** {@code animation} 값의 어느 항목이든 레이아웃 속성을 움직이는 {@code @keyframes} 를 쓰는지. */
    private boolean movesLayout(String value) {
        if (value == null || value.isBlank()) return false;
        Boolean cached = animatesLayoutCache.get(value);
        if (cached != null) return cached;
        boolean r = false;
        search:
        for (String part : Selector.splitList(value)) {
            dev.magyul.betteruiux.core.anim.AnimationSpec spec = dev.magyul.betteruiux.core.anim.AnimationSpec.parse(part);
            Keyframes kf = spec == null ? null : keyframes.get(spec.name());
            if (kf == null) continue;
            for (Keyframes.Stop s : kf.stops()) {
                for (String k : s.props().keySet()) {
                    if (dev.magyul.betteruiux.core.anim.Interpolator.LAYOUT.contains(k)) {
                        r = true;
                        break search;
                    }
                }
            }
        }
        if (animatesLayoutCache.size() >= MAX_ANIMATES_LAYOUT_CACHE) animatesLayoutCache.clear();
        animatesLayoutCache.put(value, r);
        return r;
    }

    /** {@link #animatesLayoutCache} 의 크기(테스트용). */
    int animatesLayoutCacheSize() { return animatesLayoutCache.size(); }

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

    /** 이 요소의 글꼴 크기(px): 자기 값, 없으면 부모 값, 그것도 없으면 8. */
    private static double emOf(String own, LayoutBox parent) {
        String v = own != null ? own : parent != null ? parent.style.get("font-size") : null;
        if (v == null) return CssMath.EM;
        try {
            double d = Double.parseDouble(v.trim());
            return d > 0 ? d : CssMath.EM;
        } catch (NumberFormatException e) {
            return CssMath.EM;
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
        double em = emOf(m.get("font-size"), parent);
        if (em != CssMath.EM) env = new CssMath.Env(viewW, viewH, em);   // 1em = 이 요소의 글꼴 크기(8.4-13)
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

    private static final Set<String> BACKEND_ATTR_TAGS = Set.of("item-slot", "item-grid", "player-model");

    /** 백엔드 태그가 자기 속성으로 선언한 이름인가(공통 속성은 아니다). 이런 속성은 스타일로 옮기지 않는다. */
    static boolean backendAttr(String tag, String key) {
        if (!BACKEND_ATTR_TAGS.contains(tag) || dev.magyul.betteruiux.core.doc.TagSpecs.COMMON.containsKey(key)) return false;
        dev.magyul.betteruiux.core.doc.TagSpec spec = dev.magyul.betteruiux.core.doc.TagSpecs.get(tag);
        return spec != null && spec.attrs().containsKey(key);
    }

    private static void put(StyleMap m, String key, String value) {
        key = ALIASES.getOrDefault(key, key);
        if (!Shorthands.put(m, key, value)) m.put(key, value);
    }

    /**
     * 기준 스타일의 속성마다 그 값을 정한 선언의 자리(층·구체성·순서). 상태 규칙({@code :hover} 등)이 이 자리보다 높을 때만 그 값을 덮는다.
     * 상속·태그 기본값·XML 속성에서 온 값은 자리가 없다(어떤 규칙에도 진다). {@code statics} 는 {@link #apply} 가 정렬해 둔 순서다.
     */
    private static Map<String, LayoutBox.Origin> origins(StyleMap base, List<Applied> statics, List<Stylesheet.Declaration> inline) {
        Map<String, LayoutBox.Origin> r = new HashMap<>();
        for (Applied a : statics) {
            mark(r, a.decl(), new LayoutBox.Origin(a.decl().important() ? LayoutBox.Origin.SHEET_IMPORTANT : LayoutBox.Origin.SHEET,
                    a.specificity(), a.ordinal()));
        }
        for (Stylesheet.Declaration d : inline) {
            mark(r, d, new LayoutBox.Origin(d.important() ? LayoutBox.Origin.INLINE_IMPORTANT : LayoutBox.Origin.INLINE, 0, 0));
        }
        // 숏핸드를 마무리하며 생긴 속성(border → border-color 등)은 그 숏핸드의 자리를 따른다
        for (String key : base.entries().keySet()) {
            if (r.containsKey(key)) continue;
            LayoutBox.Origin best = null;
            for (Map.Entry<String, LayoutBox.Origin> e : r.entrySet()) {
                if (affects(e.getKey(), key) && (best == null || e.getValue().compareTo(best) > 0)) best = e.getValue();
            }
            if (best != null) r.put(key, best);
        }
        return r;
    }

    /** 선언 하나가 쓰는 속성들(숏핸드를 펼친 것 포함)에 자리를 적는다. 낮은 자리부터 부르므로 나중 것이 덮는다. */
    private static void mark(Map<String, LayoutBox.Origin> r, Stylesheet.Declaration d, LayoutBox.Origin o) {
        StyleMap probe = new StyleMap();
        put(probe, d.prop(), d.value());
        r.put(ALIASES.getOrDefault(d.prop(), d.prop()), o);
        for (String k : probe.entries().keySet()) r.put(k, o);
    }

    // ---- var() 치환 ----

    /** 이번 레이아웃에서 {@code var()} 치환으로 새로 만든 글자 수({@link #MAX_VAR_TOTAL} 까지). */
    private long varChars;

    /**
     * 이번 레이아웃에서 읽은 {@code var()} 호출: (값, {@code var(} 위치) → 이름과 다듬은 fallback.
     * 요소마다 같은 선언을 다시 잘라 복사하지 않고 같은 문자열을 쓴다. 담은 글자는 예산({@link #varChars})에서 쓴다.
     */
    private final Map<CallAt, Call> calls = new HashMap<>();

    private record CallAt(String value, int at) {}

    /** @param end 닫는 괄호 위치, @param fallback 다듬은 fallback(없으면 null), @param nested fallback 에 {@code var(} 가 있는지 */
    private record Call(int end, String name, String fallback, boolean nested) {}

    /** 레이아웃(위에서 아래로 스타일 해석) 한 번을 시작할 때 부른다. {@code var()} 치환 글자 예산과 호출 캐시를 되돌린다. */
    public void beginLayout() {
        varChars = 0;
        calls.clear();
    }

    private void substituteVars(StyleMap m) { substituteVars(m, m); }

    /** 등록 변수를 물려받는가({@code inherits: false} 면 아니다). 등록하지 않은 변수는 늘 물려받는다. */
    private boolean inheritsVar(String name) {
        CustomProperty p = registered.get(name);
        return p == null || p.inherits();
    }

    /**
     * 등록 변수의 초기값을 채우고, 등록 변수를 (다른 변수를 거쳐서라도) 쓰는 속성의 원래 글을 모은다(움직일 때 다시 풀 것).
     * 이 요소에 등록 변수가 없으면 초기값으로 둔다.
     */
    private Map<String, String> templatesOf(StyleMap m) {
        for (CustomProperty p : registered.values()) {
            if (!m.has(p.name()) && p.initial() != null) m.put(p.name(), p.initial());
        }
        Set<String> live = new java.util.HashSet<>(registered.keySet());
        boolean grew = true;
        for (int round = 0; grew && round < MAX_VAR_DEPTH; round++) {   // 등록 변수를 쓰는 --변수도 움직인다
            grew = false;
            for (Map.Entry<String, String> e : m.entries().entrySet()) {
                if (e.getKey().startsWith("--") && !live.contains(e.getKey()) && CustomProperty.refersTo(e.getValue(), live)) grew |= live.add(e.getKey());
            }
        }
        Map<String, String> out = null;
        for (Map.Entry<String, String> e : m.entries().entrySet()) {
            if (registered.containsKey(e.getKey()) || !CustomProperty.refersTo(e.getValue(), live)) continue;
            if (out == null) out = new HashMap<>();
            out.put(e.getKey(), e.getValue());
        }
        return out == null ? Map.of() : out;
    }

    /** 풀린 등록 변수 값을 타입대로 계산한다. 맞지 않으면 초기값(없으면 지운다): CSS 의 "계산 시점에 무효". */
    private boolean checkRegistered(StyleMap m) {
        CssMath.Env env = new CssMath.Env(viewW, viewH);
        boolean invalid = false;
        for (CustomProperty p : registered.values()) {
            String v = m.get(p.name());
            if (v == null) continue;
            String c = p.computed(v, env);
            if (c == null) {
                invalid = true;
                c = p.initial();
            }
            if (c == null) m.entries().remove(p.name());
            else m.put(p.name(), c);
        }
        return invalid;
    }

    /**
     * {@code var()} 를 푼다. CSS 처럼 순환하는 {@code --변수}(자기 참조 포함), 정의 없는 변수를 fallback 없이 부르는 {@code --변수},
     * 풀린 길이가 {@link #MAX_VAR_LENGTH} 를 넘는 값, 참조 깊이가 {@link #MAX_VAR_DEPTH} 를 넘는 {@code --변수},
     * fallback 이 {@link #MAX_VAR_FALLBACK_DEPTH} 보다 깊이 겹친 값, 레이아웃 예산({@link #MAX_VAR_TOTAL})을 넘긴 값은 무효로 보고
     * 맵에서 지운다(그 변수는 정의되지 않은 것처럼 되어 {@code var()} 의 fallback 이 쓰인다).
     * 그래서 풀린 {@code --변수} 값에는 {@code var()} 가 남지 않고, 자식이 다시 펼치지 않는다.
     * @param customSource {@code --변수} 를 찾을 맵(오버레이는 기준 스타일의 변수를 쓴다)
     */
    private void substituteVars(StyleMap m, StyleMap customSource) {
        boolean any = false;
        for (String v : m.entries().values()) {
            if (v.contains("var(")) {
                any = true;
                break;
            }
        }
        if (!any) return;
        Map<String, String> raw = new HashMap<>();
        for (Map.Entry<String, String> e : customSource.entries().entrySet()) {
            if (e.getKey().startsWith("--")) raw.put(e.getKey(), e.getValue());
        }
        Vars vars = new Vars(raw);
        boolean own = m == customSource;
        for (Map.Entry<String, String> e : new ArrayList<>(m.entries().entrySet())) {
            String key = e.getKey(), v = e.getValue();
            if (!v.contains("var(")) continue;
            String r = !key.startsWith("--") ? vars.replace(v, true, 0) : own ? vars.get(key) : vars.replace(v, false, 0);
            if (r == null) m.entries().remove(key);
            else m.put(key, r);
        }
    }

    /**
     * 한 요소의 {@code --변수} 들. 값은 처음 쓰일 때 한 번만 푼다. 순환과 참조 깊이는 푸는 순서와 상관없도록 미리 참조 그래프에서 정한다
     * (fallback 안의 참조도 간선이다). 그래서 실제로 푸는 재귀는 깊이 {@link #MAX_VAR_DEPTH} 를 넘지 않는다.
     */
    private final class Vars {
        private final Map<String, String> raw;
        private final Map<String, String> resolved = new HashMap<>();
        private final Set<String> invalid;
        private int depth;   // 지금 푸는 중인 get() 깊이(안전망)

        Vars(Map<String, String> raw) {
            this.raw = raw;
            this.invalid = unusable(raw);
        }

        /** 풀린 값. 정의가 없거나 무효(순환, 너무 김, 너무 깊음)면 null. */
        String get(String name) {
            String done = resolved.get(name);
            if (done != null) return done;
            String v = raw.get(name);
            if (v == null || invalid.contains(name) || name.indexOf('(') >= 0) return null;   // '(' 가 든 이름은 그래프에 없다
            if (!v.contains("var(")) return v;
            if (depth >= MAX_VAR_DEPTH) return null;   // 그래프가 막으니 닿지 않는다(스택 안전망, 기억하지 않는다)
            depth++;
            String r = replace(v, false, 0);
            depth--;
            if (r == null) {
                invalid.add(name);
                return null;
            }
            resolved.put(name, r);
            return r;
        }

        /**
         * {@code var(--name)} / {@code var(--name, fallback)} 를 끝까지 치환한다. 결과가 {@link #MAX_VAR_LENGTH} 를 넘거나
         * 레이아웃 예산이 모자라면 null(무효). 값 전체가 {@code var()} 하나면 풀린 문자열을 그대로 돌려준다(복사하지 않는다).
         * @param keepUnknown 정의가 없고 fallback 도 없을 때 {@code var()} 를 그대로 둘지(일반 속성). false 면 null(사용자 정의 속성)
         * @param nest        지금 몇 겹의 fallback 안인지
         */
        String replace(String value, boolean keepUnknown, int nest) {
            StringBuilder out = new StringBuilder();
            int i = 0;
            while (i < value.length()) {
                int at = value.indexOf("var(", i);
                if (at < 0) {
                    out.append(value, i, value.length());
                    break;
                }
                out.append(value, i, at);
                Call call = call(value, at);
                if (call == null) {
                    out.append(value, at, value.length());
                    break;
                }
                if (call.end() < 0) return null;   // 호출 캐시가 예산을 넘었다
                int end = call.end();
                String fallback = call.fallback();
                String resolved = get(call.name());
                if (resolved == null && fallback != null) {
                    if (!call.nested()) resolved = fallback;   // 캐시의 같은 문자열: 요소마다 복사하지 않는다
                    else if (nest >= MAX_VAR_FALLBACK_DEPTH) return null;   // fallback 이 너무 깊이 겹쳤다
                    else resolved = replace(fallback, keepUnknown, nest + 1);
                }
                if (resolved != null) {
                    if (at == 0 && end == value.length() - 1 && resolved.length() <= MAX_VAR_LENGTH) return resolved;   // 값 전체가 var() 하나: 복사하지 않는다
                    out.append(resolved);
                }
                else if (fallback == null && keepUnknown) out.append(value, at, end + 1);
                else return null;
                if (out.length() > limit()) return null;
                i = end + 1;
            }
            if (out.length() > limit()) return null;
            varChars += out.length();
            return out.toString();
        }

        /**
         * {@code value} 의 {@code at} 에서 시작하는 {@code var()} 호출. 닫는 괄호가 없으면 null.
         * 처음 읽을 때 이름과 fallback 을 잘라 캐시에 담고 그 길이를 예산에서 쓴다. 예산이 모자라면 {@code end} 가 -1 이다.
         */
        private Call call(String value, int at) {
            CallAt key = new CallAt(value, at);
            Call c = calls.get(key);
            if (c != null) return c;
            int depth = 0, end = -1;
            for (int k = at + 3; k < value.length(); k++) {
                char ch = value.charAt(k);
                if (ch == '(') depth++;
                else if (ch == ')' && --depth == 0) {
                    end = k;
                    break;
                }
            }
            if (end < 0) return null;
            String inner = value.substring(at + 4, end);
            String name = inner, fallback = null;
            int comma = topLevelComma(inner);
            if (comma >= 0) {
                name = inner.substring(0, comma);
                fallback = inner.substring(comma + 1).trim();
            }
            name = name.trim();
            long size = name.length() + (fallback == null ? 0 : fallback.length());
            if (size > MAX_VAR_TOTAL - varChars) return new Call(-1, name, null, false);
            varChars += size;
            c = new Call(end, name, fallback, fallback != null && fallback.contains("var("));
            calls.put(key, c);
            return c;
        }

        /** 지금 새로 만들 수 있는 값의 최대 길이: 값 하나의 상한과 남은 레이아웃 예산 중 작은 것. */
        private int limit() { return (int) Math.min(MAX_VAR_LENGTH, MAX_VAR_TOTAL - varChars); }
    }

    /**
     * 참조 그래프에서 처음부터 쓸 수 없는 {@code --변수}: 순환(자기 참조 포함)에 든 이름과, 참조 깊이가 {@link #MAX_VAR_DEPTH} 를 넘는 이름.
     * 깊이는 그 변수에서 잰다: {@code var()} 가 없는 값은 0, 나머지는 쓸 수 있는 참조 중 가장 깊은 것 + 1.
     * Tarjan 강결합 요소를 반복문으로 구한다(재귀 없음). 강결합 요소는 그것이 닿는 요소들 뒤에 나오므로 깊이를 바로 정할 수 있다.
     */
    private static Set<String> unusable(Map<String, String> raw) {
        Map<String, List<String>> refs = new HashMap<>();
        for (Map.Entry<String, String> e : raw.entrySet()) {
            if (e.getValue().contains("var(")) refs.put(e.getKey(), references(e.getValue(), raw));
        }
        Set<String> bad = new java.util.HashSet<>();
        if (refs.isEmpty()) return bad;
        Map<String, Integer> index = new HashMap<>(), low = new HashMap<>(), height = new HashMap<>();
        java.util.ArrayDeque<String> scc = new java.util.ArrayDeque<>(), path = new java.util.ArrayDeque<>();
        java.util.ArrayDeque<int[]> pos = new java.util.ArrayDeque<>();
        Set<String> onScc = new java.util.HashSet<>();
        int counter = 0;
        for (String root : refs.keySet()) {
            if (index.containsKey(root)) continue;
            index.put(root, counter);
            low.put(root, counter++);
            scc.push(root);
            onScc.add(root);
            path.push(root);
            pos.push(new int[1]);
            while (!path.isEmpty()) {
                String v = path.peek();
                List<String> out = refs.get(v);
                int[] p = pos.peek();
                if (p[0] < out.size()) {
                    String w = out.get(p[0]++);
                    if (!refs.containsKey(w)) continue;                       // var() 없는 값: 잎
                    if (!index.containsKey(w)) {
                        index.put(w, counter);
                        low.put(w, counter++);
                        scc.push(w);
                        onScc.add(w);
                        path.push(w);
                        pos.push(new int[1]);
                    } else if (onScc.contains(w)) {
                        low.put(v, Math.min(low.get(v), index.get(w)));
                    }
                    continue;
                }
                path.pop();
                pos.pop();
                if (!path.isEmpty()) low.put(path.peek(), Math.min(low.get(path.peek()), low.get(v)));
                if (!low.get(v).equals(index.get(v))) continue;
                List<String> comp = new ArrayList<>();
                String w;
                do {
                    w = scc.pop();
                    onScc.remove(w);
                    comp.add(w);
                } while (!w.equals(v));
                if (comp.size() > 1 || out.contains(v)) {
                    bad.addAll(comp);
                    continue;
                }
                int h = 1;
                for (String r : out) {
                    if (refs.containsKey(r) && !bad.contains(r)) h = Math.max(h, height.get(r) + 1);
                }
                if (h > MAX_VAR_DEPTH) bad.add(v);
                else height.put(v, h);
            }
        }
        return bad;
    }

    /** 값 안 모든 {@code var(이름} 의 이름 중 {@code raw} 에 있는 것(fallback 안까지). 이름에 '(' 가 있거나 닫히지 않은 것은 뺀다. */
    private static List<String> references(String value, Map<String, String> raw) {
        List<String> out = new ArrayList<>();
        int at = value.indexOf("var(");
        while (at >= 0) {
            int s = at + 4, k = s;
            while (k < value.length() && ",()".indexOf(value.charAt(k)) < 0) k++;
            if (k < value.length() && value.charAt(k) != '(') {
                String name = value.substring(s, k).trim();
                if (raw.containsKey(name)) out.add(name);
            }
            at = value.indexOf("var(", s);
        }
        return out;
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
