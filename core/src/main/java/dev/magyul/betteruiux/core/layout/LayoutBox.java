package dev.magyul.betteruiux.core.layout;

import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.style.Selector;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 레이아웃 결과: 노드 하나의 최종 사각형(화면 절대 좌표, GUI 픽셀)과 해석된 스타일. */
public final class LayoutBox {
    public final UiNode node;
    public final List<LayoutBox> children = new ArrayList<>();
    public LayoutBox parent;
    /** 렌더되는 형제들 사이에서의 순서(0부터). */
    public int index;
    public int x, y, w, h;
    /** {@code ::before}/{@code ::after} 로 만든 가상 상자(문서에 없다 → 선택/클릭/편집 대상이 아니다). */
    public boolean synthetic;
    /** label/button 에 {@code ::before}/{@code ::after} 가 있으면 글자 앞뒤에 붙는 내용(없으면 null). */
    public String textBefore, textAfter;
    /** 가상 상자일 때 "before" 또는 "after". */
    public String pseudo;
    /** 커스텀 태그면 그 위젯, 아니면 null. */
    public UiWidget widget;

    /** 레이아웃 기준 스타일(상태 무관). */
    public StyleMap style = new StyleMap();
    /**
     * :hover/:active/:focus 가 들어간 규칙들(우선순위 오름차순). 규칙마다 일반/!important 선언이 따로 해석돼 있다.
     * 어떤 요소가 어떤 상태인지는 그릴 때 판정하므로 부모나 형제의 상태에 따른 규칙({@code .card:hover .title})도 된다.
     * 그리기에만 영향을 주고 레이아웃은 바꾸지 않는다.
     */
    public List<DynRule> dynRules = List.of();
    private final Map<Long, StyleMap> dynCache = new java.util.HashMap<>();

    /**
     * @param animatesLayout 이 규칙이 애니메이션({@code animation*})을 건드리고, 그 애니메이션이나 그것이 바꾸거나 멈추는 기준 스타일의
     *                       애니메이션이 레이아웃 속성을 움직이는 {@code @keyframes} 를 쓰는지. 그러면 레이아웃 속성이 없어도 상태가 바뀔 때 다시 배치한다
     */
    public record DynRule(Selector selector, StyleMap normal, StyleMap important, int specificity, int ordinal,
                          boolean animatesLayout) {}

    /**
     * {@link #style} 의 속성마다 그 값을 정한 선언의 자리. 상태 규칙의 선언은 이 자리보다 높을 때만 값을 덮는다
     * (그래서 {@code #play{background:green}} 은 {@code button:hover{background:gray}} 에 지지 않는다). 없는 속성은 어떤 규칙에도 진다.
     * 상태 규칙이 없으면 비어 있다.
     */
    public Map<String, Origin> origins = Map.of();

    /** 선언의 캐스케이드 자리: 층(시트 &lt; inline &lt; 시트 !important &lt; inline !important) → 특이도 → 선언 순서. */
    public record Origin(int tier, int specificity, int ordinal) implements Comparable<Origin> {
        public static final int SHEET = 1, INLINE = 2, SHEET_IMPORTANT = 3, INLINE_IMPORTANT = 4;

        @Override public int compareTo(Origin o) {
            if (tier != o.tier) return Integer.compare(tier, o.tier);
            if (specificity != o.specificity) return Integer.compare(specificity, o.specificity);
            return Integer.compare(ordinal, o.ordinal);
        }
    }

    /**
     * {@code base} 에 맞은 상태 규칙({@code hit})의 선언을 캐스케이드 순서대로 덧입힌다. 기준 스타일의 선언이 더 높은 자리면 그 값이 남는다.
     * {@code keys} 가 null 이 아니면 그 속성만 덧입힌다. 덮은 것이 없으면 {@code base} 그대로.
     */
    public StyleMap overlayDyn(StyleMap base, java.util.function.IntPredicate hit, java.util.function.Predicate<String> keys) {
        StyleMap m = null;
        for (int pass = 0; pass < 2; pass++) {                           // 보통 선언 → !important 순(규칙은 이미 특이도·순서 오름차순)
            int tier = pass == 0 ? Origin.SHEET : Origin.SHEET_IMPORTANT;
            for (int i = 0; i < dynRules.size(); i++) {
                if (!hit.test(i)) continue;
                DynRule r = dynRules.get(i);
                Origin rank = new Origin(tier, r.specificity(), r.ordinal());
                for (Map.Entry<String, String> e : (pass == 0 ? r.normal() : r.important()).entries().entrySet()) {
                    if (keys != null && !keys.test(e.getKey())) continue;
                    Origin own = origins.get(e.getKey());
                    if (own != null && own.compareTo(rank) > 0) continue;
                    if (m == null) m = base.copy();
                    m.put(e.getKey(), e.getValue());
                }
            }
        }
        return m == null ? base : m;
    }

    /**
     * {@code st} 에서 맞는 상태 규칙의 전환·애니메이션 속성({@code transition*}, {@code animation*})만 {@code base} 에 덧입힌다.
     * 레이아웃 단계의 애니메이션 엔진이 그리기 단계와 같은 전환·애니메이션을 보게 해, 다시 배치할 때마다 처음부터 돌지 않게 한다.
     * {@link #effective} 의 캐시를 쓰지 않는다(레이아웃 중에는 {@link #style} 이 아직 바뀐다).
     */
    public StyleMap withDynTiming(StyleMap base, Selector.DynState st) {
        if (dynRules.isEmpty()) return base;
        return overlayDyn(base, i -> dynRules.get(i).selector().matches(node, st), LayoutBox::isTimingKey);
    }

    private static boolean isTimingKey(String k) {
        // --변수도: 상태 규칙이 바꾼 @property 변수의 전환이 레이아웃 속성(width: var(--w))도 움직인다(F10c)
        return k.equals("transition") || k.equals("animation") || k.startsWith("transition-") || k.startsWith("animation-") || k.startsWith("--");
    }

    /**
     * 잉크 경계: 이 상자와 자손이 칠할 수 있는 가장 큰 사각형 [x0,x1) x [y0,y1) (그림자·아웃라인·넘치는 글자 포함).
     * {@code inkUnbounded} 면 알 수 없다(변환·애니메이션 등) → 화면 밖 판정으로 건너뛰지 않는다. 레이아웃 뒤
     * {@code render.InkBounds.compute} 가 채우며, 채우기 전에는 "알 수 없음"이다.
     */
    public int inkX0, inkY0, inkX1, inkY1;
    public boolean inkUnbounded = true;
    /**
     * 그리기 순서 번호(페인터가 프레임마다 매긴다): 이 상자가 {@code paintSeq}, 자손까지가 {@code paintEndSeq}.
     * {@code paintStamp} 가 페인터의 이번 프레임 값과 같을 때만 유효하다. 가림(occlusion) 판정에 쓴다.
     */
    public int paintSeq, paintEndSeq, paintStamp;
    /** 페인터가 이 상자에 붙여 두는 계산 결과(글자 줄 나누기 등). 페인터만 읽고 쓴다. */
    public Object paintCache;
    /**
     * 마지막으로 그릴 때 이 상자(와 자손)에 걸린 변환(없으면 null). 화면에 보이는 그대로 마우스를 판정하려고 히트 테스트가 역변환에 쓴다.
     */
    public Affine paintMatrix;
    /**
     * 마지막으로 그릴 때 쓴 스타일(전환·애니메이션·{@code :hover} 같은 상태 규칙이 반영된 값). 아직 그리지 않았으면 null.
     * 레이아웃 키가 아닌 {@code opacity}·{@code visibility} 는 {@link #style} 에 닿지 않으므로, 보임 검사가 화면에 그린 그대로 판정하려고 쓴다.
     */
    public StyleMap paintStyle;

    LayoutBox(UiNode node) { this.node = node; }

    public String tag() { return node.tag(); }

    public String id() { return node.attr("id"); }

    public boolean contains(int px, int py) { return px >= x && px < x + w && py >= y && py < y + h; }

    /** 선택되지 않은 탭의 내용(보이지 않지만 에디터의 구조 트리에는 나온다). */
    public boolean inactive;

    public boolean visible() {
        if (inactive || !style.bool("visible", true) || "none".equals(style.get("display"))) return false;
        // controls 가 없는 <audio> 는 HTML 처럼 자리를 차지하지 않고 그려지지도 않는다(소리는 재생기가 따로 낸다)
        return !"audio".equals(node.tag()) || dev.magyul.betteruiux.core.doc.BuiltinWidgets.MediaAttrs.flag(node.attr("controls"), false);
    }

    public boolean enabled() { return style.bool("enabled", true); }

    /** 그리기(와 히트 테스트의 역순) 순서: {@code z-index} 오름차순, 같으면 문서 순서. */
    public List<LayoutBox> paintOrder() {
        if (order != null && orderCount == children.size()) return order;      // 레이아웃이 끝난 뒤에는 자식도 z-index 도 바뀌지 않는다(바뀌면 트리를 새로 만든다)
        boolean any = false;
        for (LayoutBox c : children) if (c.style.has("z-index") || sticky(c)) { any = true; break; }
        List<LayoutBox> r = children;
        if (any) {
            int n = children.size();
            int[] z = new int[n];
            Integer[] idx = new Integer[n];
            for (int i = 0; i < n; i++) {
                z[i] = children.get(i).style.integer("z-index", sticky(children.get(i)) ? 1 : 0);   // 붙어 있는 요소는 지나가는 형제 위에 그린다
                idx[i] = i;
            }
            java.util.Arrays.sort(idx, (p, q) -> z[p] != z[q] ? Integer.compare(z[p], z[q]) : Integer.compare(p, q));
            r = new ArrayList<>(n);
            for (Integer i : idx) r.add(children.get(i));
        }
        order = r;
        orderCount = children.size();
        return r;
    }

    private static boolean sticky(LayoutBox c) { return "sticky".equalsIgnoreCase(c.style.get("position")); }

    private List<LayoutBox> order;
    private int orderCount = -1;

    /** 상태 규칙(:hover 등) 중 레이아웃에 영향을 주는 속성을 가진 것이 있는지(레이아웃 때 한 번 정해진다). */
    public boolean layoutDyn;
    /** 마지막 레이아웃 때 맞았던 레이아웃 상태 규칙의 비트마스크(바뀌면 다시 배치해야 한다). */
    public long layoutDynMask;

    /** 레이아웃에 영향을 주는 속성을 가진 상태 규칙 중 {@code st} 에서 맞는 것의 비트마스크. */
    public long layoutHitMask(Selector.DynState st) {
        long mask = 0;
        for (int i = 0; i < dynRules.size() && i < 62; i++) {
            DynRule r = dynRules.get(i);
            if (hasLayoutKey(r) && r.selector().matches(node, st)) mask |= 1L << i;
        }
        return mask;
    }

    /** 맞고 안 맞고에 따라 배치가 달라지는 상태 규칙인지(레이아웃 속성, 또는 레이아웃 속성을 움직이는 애니메이션). */
    static boolean hasLayoutKey(DynRule r) {
        if (r.animatesLayout()) return true;
        for (String k : r.normal().entries().keySet()) if (isLayoutKey(k)) return true;
        for (String k : r.important().entries().keySet()) if (isLayoutKey(k)) return true;
        return false;
    }

    /** 값이 바뀌면 다시 배치해야 하는 속성(그리기 전용 속성이 아닌 것 중 크기/배치/글자 크기 관련). */
    public static boolean isLayoutKey(String k) {
        if (dev.magyul.betteruiux.core.anim.Interpolator.LAYOUT.contains(k)) return true;
        return switch (k) {
            case "display", "position", "top", "right", "bottom", "left", "anchor", "x", "y", "flex-direction", "flex-wrap", "flex-basis",
                 "flex-shrink", "grow", "order", "justify", "align", "align-self", "align-content", "justify-self", "columns",
                 "grid-template-columns", "grid-template-rows", "grid-column", "grid-row", "grid-template-areas", "grid-area",
                 "grid-auto-flow", "grid-auto-rows", "grid-auto-columns", "justify-items", "box-sizing", "aspect-ratio", "border",
                 "border-top-width", "border-right-width", "border-bottom-width", "border-left-width", "white-space", "text-transform",
                 "font-weight", "visible", "margin", "padding", "text-indent", "word-break", "overflow-wrap", "font", "font-family",
                 "font-style", "scrollbar-width", "counter-reset", "counter-increment", "counter-set", "content" -> true;
            default -> false;
        };
    }

    /** 호버/눌림 상태를 반영한 그리기용 스타일(이 요소 자신의 상태만 아는 단순 형태). 규칙이 없으면 {@link #style} 그대로. */
    public StyleMap effective(boolean hovered, boolean active) {
        if (dynRules.isEmpty()) return style;
        return effective(new Selector.DynState() {
            @Override public boolean hovered(UiNode n) { return hovered && n == node; }

            @Override public boolean pressed(UiNode n) { return active && n == node; }

            @Override public boolean focused(UiNode n) { return false; }
        });
    }

    /** 문서 전체의 상태({@code st})를 반영한 그리기용 스타일. 맞은 규칙 조합별로 결과를 캐시한다. */
    public StyleMap effective(Selector.DynState st) {
        if (dynRules.isEmpty()) return style;
        long version = st.stateVersion();
        if (version >= 0 && version == effVersion && st == effState && style == effBase) return effResult;   // 상태가 그대로면 선택자를 다시 맞추지 않는다
        StyleMap r = match(st);
        effVersion = version;
        effState = st;
        effBase = style;
        effResult = r;
        return r;
    }

    private long effVersion = -1;
    private Selector.DynState effState;
    private StyleMap effBase, effResult;

    private StyleMap match(Selector.DynState st) {
        int n = dynRules.size();
        long mask = 0;
        boolean[] hit = new boolean[n];
        boolean any = false;
        for (int i = 0; i < n; i++) {
            if (dynRules.get(i).selector().matches(node, st)) {
                hit[i] = true;
                any = true;
                if (i < 62) mask |= 1L << i;
            }
        }
        if (!any) return style;
        boolean cacheable = n <= 62;
        if (cacheable) {
            StyleMap cached = dynCache.get(mask);
            if (cached != null) return cached;
        }
        StyleMap m = overlayDyn(style, i -> hit[i], null);
        if (cacheable) dynCache.put(mask, m);
        return m;
    }
}
