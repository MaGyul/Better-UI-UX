package dev.magyul.betteruiux.core.layout;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.style.Selector;
import dev.magyul.betteruiux.core.doc.BuiltinWidgets;
import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.style.StyleResolver;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * XML 노드 트리 → {@link LayoutBox} 트리. flex 유사 모델:
 * <ul>
 *   <li>{@code row}/{@code column}: 주축 배치. width/height = px | % | auto | fill, gap, justify, align</li>
 *   <li>{@code stack}/{@code panel}/{@code screen}/기타: 자식을 anchor + x,y 오프셋으로 배치</li>
 *   <li>리프: {@code label button image spacer}</li>
 * </ul>
 * 좌표는 숫자 대신 anchor/margin/padding 으로 표현하는 것이 기본이다.
 */
public final class LayoutEngine {
    private final TextMetrics text;

    private final StyleResolver resolver;

    private final Function<String, String> interpolator;
    private Function<String, int[]> imageSizer = src -> null;

    /** 이미지의 원래 크기를 알려 주는 함수(모르면 null → 기본 16x16). width/height 가 auto 일 때 이 크기를 쓴다. */
    public void setImageSizer(Function<String, int[]> sizer) { this.imageSizer = sizer == null ? src -> null : sizer; }

    private int naturalSize(LayoutBox b, int axis) {
        String src = b.style.get("src");
        int[] size = src == null ? null : imageSizer.apply(src);
        return size == null ? 16 : Math.max(1, size[axis]);
    }
    private final Function<UiNode, UiWidget> widgets;

    public LayoutEngine(TextMetrics text) { this(text, new StyleResolver(List.of())); }

    public LayoutEngine(TextMetrics text, StyleResolver resolver) { this(text, resolver, s -> s, n -> null); }

    /**
     * @param interpolator 텍스트의 {@code {이름}} 바인딩 치환
     * @param widgets      커스텀 위젯 조회(등록되지 않은 태그는 null)
     */
    public LayoutEngine(TextMetrics text, StyleResolver resolver,
                        Function<String, String> interpolator, Function<UiNode, UiWidget> widgets) {
        this.text = text;
        this.resolver = resolver;
        this.interpolator = interpolator;
        this.widgets = widgets;
    }

    public LayoutBox layout(UiNode root, int viewW, int viewH) {
        resolver.setViewport(viewW, viewH);
        resolver.counters().clear();
        resolver.beginLayout();
        LayoutBox box = build(root, null);
        place(box, 0, 0, viewW, viewH);
        return box;
    }

    /**
     * 이미 만든 상자 트리를 스타일 해석 없이 다시 배치만 한다. 구조·속성·스타일시트·화면 크기는 그대로이고 내용의 크기만 달라졌을 때
     * (바인딩 글자, 스크롤 위치, 늦게 알게 된 이미지 크기) 쓴다. 트리의 스타일을 읽기만 하고 사각형만 고쳐 쓴다.
     */
    public void placeAgain(LayoutBox root, int viewW, int viewH) {
        place(root, 0, 0, viewW, viewH);
    }

    // ---- 트리 구성 ----

    /** 구조(박스 트리)를 먼저 모두 만든 뒤, 위에서 아래로 스타일을 해석한다(형제/조상 선택자가 구조를 참조하므로). */
    private LayoutBox build(UiNode node, LayoutBox parent) {
        LayoutBox root = buildStructure(node, parent);
        resolveStyles(root);
        return root;
    }

    /**
     * {@code ::before} / {@code ::after}: label/button 은 글자 앞뒤에 내용을 붙이고, 컨테이너는 첫/마지막 자식으로
     * 가상 label 상자를 끼운다(그 상자의 스타일은 가상 요소 규칙의 선언들). 이미지·위젯 같은 리프에는 만들지 않는다.
     */
    private void addPseudoBoxes(LayoutBox b) {
        boolean textual = b.tag().equals("label") || b.tag().equals("button");
        if (!textual && isLeaf(b)) return;
        for (String which : new String[] {"before", "after"}) {
            StyleMap ps = resolver.pseudoStyle(b, which);
            if (ps == null) continue;
            String content = ps.get("content");
            if (textual) {
                if (which.equals("before")) b.textBefore = content;
                else b.textAfter = content;
                continue;
            }
            UiNode n = new UiNode("label");
            for (var e : ps.entries().entrySet()) if (!e.getKey().equals("content")) n.attributes().put(e.getKey(), e.getValue());
            n.attributes().put("text", content);
            LayoutBox pb = new LayoutBox(n);
            pb.parent = b;
            pb.synthetic = true;
            pb.pseudo = which;
            if (which.equals("before")) b.children.add(0, pb);
            else b.children.add(pb);
            for (int i = 0; i < b.children.size(); i++) b.children.get(i).index = i;
        }
    }

    /** 레이아웃 대상이 아닌 메타 요소(스타일 정의 등). */
    private static boolean isMeta(String tag) {
        return tag.equals("style") || tag.equals("link") || tag.equals("template") || tag.equals("script")
                || tag.equals("shortcut") || tag.equals("for") || tag.equals("for-empty") || tag.equals("if") || tag.equals("else-if") || tag.equals("else");   // 지시자 표시(내용은 형제로 펼쳐진다)
    }

    private LayoutBox buildStructure(UiNode node, LayoutBox parent) {
        LayoutBox b = new LayoutBox(node);
        b.parent = parent;
        b.widget = widgets.apply(node);
        for (UiNode c : node.children()) {
            if (isMeta(c.tag())) continue;
            LayoutBox child = buildStructure(c, b);
            child.index = b.children.size();
            b.children.add(child);
        }
        return b;
    }

    private java.util.function.BiFunction<LayoutBox, StyleMap, StyleMap> styleAnimator;

    /** 스타일 해석 직후 레이아웃 속성에 전환·애니메이션을 덧입히는 훅(문서가 건다). null 이면 없음. */
    public void setStyleAnimator(java.util.function.BiFunction<LayoutBox, StyleMap, StyleMap> animator) { this.styleAnimator = animator; }

    private Selector.DynState dynState;

    /** 상태 규칙({@code :hover} 등)에 레이아웃 속성이 있으면 이 상태를 기준으로 배치에 반영한다. null 이면 반영하지 않는다. */
    public void setDynState(Selector.DynState st) { this.dynState = st; }

    /** 상태 규칙 중 지금 맞는 것의 레이아웃 속성(width, margin …)을 스타일에 덧입힌다. */
    private void overlayLayoutDyn(LayoutBox b) {
        b.layoutDyn = false;
        b.layoutDynMask = 0;
        if (b.dynRules.isEmpty()) return;
        for (LayoutBox.DynRule r : b.dynRules) b.layoutDyn |= LayoutBox.hasLayoutKey(r);
        if (!b.layoutDyn || dynState == null) return;
        b.layoutDynMask = b.layoutHitMask(dynState);
        if (b.layoutDynMask == 0) return;
        long mask = b.layoutDynMask;                                     // 그리기와 같은 캐스케이드 순서(더 높은 기준 선언은 남는다)
        b.style = b.overlayDyn(b.style, i -> i < 62 && (mask >> i & 1) != 0, LayoutBox::isLayoutKey);
    }

    private void resolveStyles(LayoutBox b) {
        resolver.resolve(b);
        overlayLayoutDyn(b);
        if (styleAnimator != null) b.style = styleAnimator.apply(b, b.style);
        if (!b.synthetic) resolver.counters().enter(b);        // counter-reset / counter-increment: ::before 가 읽기 전에
        if (!b.synthetic) addPseudoBoxes(b);
        for (LayoutBox c : b.children) resolveStyles(c);
        if (!b.synthetic) resolver.counters().leave(b);
        if (b.tag().equals("tabs") && b.widget instanceof BuiltinWidgets.Tabs tabs) {   // 선택된 탭만 보인다
            int active = tabs.active(), i = 0;
            for (LayoutBox c : b.children) {
                if (c.tag().equals("tab") && i++ != active) c.inactive = true;
            }
        }
    }

    // ---- 내재 크기 (auto) ----

    private static boolean isLeaf(LayoutBox b) {
        if (b.widget != null) return !b.widget.container();
        return switch (b.tag()) {
            case "label", "button", "image", "video", "spacer", "item", "icon", "separator" -> true;
            default -> false;
        };
    }

    /** 바인딩 치환 전의 텍스트({@code text} 속성 우선, 없으면 본문). */
    public static String rawText(LayoutBox b) {
        String t = b.style.get("text");
        return t != null ? t : b.node.text().trim();
    }

    /** 바인딩({@code {이름}})까지 치환된 표시용 텍스트. */
    public String textOf(LayoutBox b) { return interpolator.apply(displayText(b)); }

    /** 화면에 그릴 글자: {@code ::before}/{@code ::after} 내용을 앞뒤에 붙인 것(바인딩 치환 전). 에디터의 글자 칸은 {@link #rawText}. */
    public static String displayText(LayoutBox b) {
        String t = rawText(b);
        if (b.textBefore != null) t = b.textBefore + t;
        if (b.textAfter != null) t = t + b.textAfter;
        return t;
    }

    /** 안쪽 여백 + 테두리 두께(테두리는 이제 레이아웃 공간을 차지한다). */
    private Insets padding(LayoutBox b) {
        Insets def = b.tag().equals("button") ? new Insets(4, 8, 4, 8) : Insets.ZERO;
        Insets p = b.style.insets("padding", def);
        Insets bw = b.style.borderInsets(0);
        return bw == Insets.ZERO || (bw.top() | bw.right() | bw.bottom() | bw.left()) == 0 ? p
                : new Insets(p.top() + bw.top(), p.right() + bw.right(), p.bottom() + bw.bottom(), p.left() + bw.left());
    }

    private Insets margin(LayoutBox b) { return b.style.insets("margin", Insets.ZERO); }

    /** {@code margin} 의 각 변이 {@code auto} 인지 {top,right,bottom,left}. auto 가 없으면 null. */
    private static boolean[] autoMargins(LayoutBox c) {
        String m = c.style.get("margin");
        if (m == null || !m.toLowerCase().contains("auto")) return null;
        List<String> t = dev.magyul.betteruiux.core.style.CssMath.tokens(m);
        String[] f = switch (t.size()) {
            case 1 -> new String[] {t.get(0), t.get(0), t.get(0), t.get(0)};
            case 2 -> new String[] {t.get(0), t.get(1), t.get(0), t.get(1)};
            case 3 -> new String[] {t.get(0), t.get(1), t.get(2), t.get(1)};
            case 4 -> new String[] {t.get(0), t.get(1), t.get(2), t.get(3)};
            default -> null;
        };
        if (f == null) return null;
        boolean[] r = new boolean[4];
        boolean any = false;
        for (int i = 0; i < 4; i++) any |= r[i] = f[i].equalsIgnoreCase("auto");
        return any ? r : null;
    }

    private static boolean isAbsolute(LayoutBox c) {
        String p = c.style.get("position", "");
        return p.equalsIgnoreCase("absolute") || p.equalsIgnoreCase("fixed");
    }

    /** 흐름에 참여하는 보이는 자식(absolute 제외), {@code order} 순(안정 정렬). */
    private List<LayoutBox> visibleChildren(LayoutBox b) {
        List<LayoutBox> r = new ArrayList<>();
        boolean ordered = false;
        for (LayoutBox c : b.children) {
            if (!c.visible() || isAbsolute(c)) continue;
            r.add(c);
            ordered |= c.style.has("order");
        }
        if (ordered) r.sort(java.util.Comparator.comparingInt(c -> c.style.integer("order", 0)));
        return r;
    }

    /**
     * {@code b} 를 기준 상자로 삼는 absolute/fixed 후손. 기준 상자는 {@code fixed} 면 최상위(화면) 상자, 아니면 가장 가까운
     * {@code position} 이 지정된(relative/absolute/fixed) 조상이고, 그런 조상이 없으면 바로 위 부모다.
     */
    private static List<LayoutBox> absoluteChildren(LayoutBox b) {
        List<LayoutBox> r = new ArrayList<>();
        collectAbsolutes(b, b, r);
        return r;
    }

    private static void collectAbsolutes(LayoutBox cb, LayoutBox at, List<LayoutBox> out) {
        for (LayoutBox c : at.children) {
            if (!c.visible()) continue;
            if (isAbsolute(c)) {
                if (containingBlock(c) == cb) out.add(c);
                if (cb.parent == null) collectFixed(c, out);             // absolute/fixed 상자 안의 fixed 후손도 기준은 화면(최상위)
            } else {
                collectAbsolutes(cb, c, out);
            }
        }
    }

    /** absolute/fixed 상자 {@code at} 안의 모든 fixed 후손(더 깊은 것까지). 기준이 화면이라 최상위 상자가 배치한다. */
    private static void collectFixed(LayoutBox at, List<LayoutBox> out) {
        for (LayoutBox c : at.children) {
            if (!c.visible()) continue;
            if (c.style.get("position", "").equalsIgnoreCase("fixed")) out.add(c);
            collectFixed(c, out);
        }
    }

    private static LayoutBox containingBlock(LayoutBox c) {
        if (c.style.get("position", "").equalsIgnoreCase("fixed")) {
            LayoutBox root = c;
            while (root.parent != null) root = root.parent;
            return root;
        }
        for (LayoutBox a = c.parent; a != null; a = a.parent) {
            String p = a.style.get("position", "");
            if (p.equalsIgnoreCase("relative") || p.equalsIgnoreCase("absolute") || p.equalsIgnoreCase("fixed")) return a;
        }
        return c.parent;
    }

    /** 1 = 가로 흐름(row, display:flex), 2 = 세로 흐름(column, flex-direction:column), 0 = 흐름 아님. */
    /** 격자 컨테이너인가: {@code <grid>} 태그이거나 {@code display: grid} 인 일반 컨테이너(리프·scroll·tabs 제외). */
    private static boolean isGrid(LayoutBox b) {
        if (b.tag().equals("grid")) return true;
        String d = b.style.get("display", "");
        if (!d.equalsIgnoreCase("grid") && !d.equalsIgnoreCase("inline-grid")) return false;
        return !isLeaf(b) && !b.tag().equals("scroll") && !b.tag().equals("list") && !b.tag().equals("tabs");
    }

    private static int axisOf(LayoutBox b) {
        if (isGrid(b)) return 0;
        switch (b.tag()) {
            case "row": return 1;
            case "column", "form", "popover": return 2;                // popover 는 메뉴처럼 세로로 쌓는다
            case "scroll": case "list": case "grid": case "tabs": return 0;
            default: break;
        }
        String d = b.style.get("display", "");
        if (!d.equalsIgnoreCase("flex") && !d.equalsIgnoreCase("inline-flex")) return 0;
        return b.style.get("flex-direction", "row").toLowerCase().startsWith("column") ? 2 : 1;
    }

    /** {@code aspect-ratio}: {@code 16/9}, {@code 1.5}, {@code auto 4/3}. 없으면 0. */
    private static double ratio(LayoutBox c) {
        String v = c.style.get("aspect-ratio");
        if (v == null) return 0;
        v = v.toLowerCase().replace("auto", "").trim();
        try {
            int slash = v.indexOf('/');
            double r = slash < 0 ? Double.parseDouble(v)
                    : Double.parseDouble(v.substring(0, slash).trim()) / Double.parseDouble(v.substring(slash + 1).trim());
            return r > 0 && Double.isFinite(r) ? r : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String norm(String v) {
        return switch (v) {
            case "flex-start", "baseline", "first baseline", "normal" -> "start";
            case "flex-end" -> "end";
            default -> v;
        };
    }

    private int maxLineWidth(String s) {
        int w = 0;
        for (String line : s.split("\n", -1)) w = Math.max(w, text.width(line));
        return w;
    }

    private int lineCount(String s) { return s.split("\n", -1).length; }

    private int prefW(LayoutBox b) {
        Size s = b.style.size("width", Size.AUTO);
        double r = ratio(b);
        Size hs = b.style.size("height", Size.AUTO);
        int v = switch (s.kind()) {
            case PX -> Math.round(s.value()) + adj(b, true);
            case AUTO -> r > 0 && hs.kind() == Size.Kind.PX ? (int) Math.round((hs.value() + adj(b, false)) * r)
                    : contentW(b) + padding(b).horizontal();
            default -> 0;
        };
        return clamp(b, true, v, 0);
    }

    private int prefH(LayoutBox b) {
        Size s = b.style.size("height", Size.AUTO);
        double r = ratio(b);
        Size ws = b.style.size("width", Size.AUTO);
        int v = switch (s.kind()) {
            case PX -> Math.round(s.value()) + adj(b, false);
            case AUTO -> r > 0 && ws.kind() == Size.Kind.PX ? (int) Math.round((ws.value() + adj(b, true)) / r)
                    : contentH(b) + padding(b).vertical();
            default -> 0;
        };
        return clamp(b, false, v, 0);
    }

    /** {@code box-sizing: content-box} 면 width/height 에 안쪽 여백을 더한다(기본은 border-box: 여백 포함). */
    private int adj(LayoutBox c, boolean horiz) {
        if (!"content-box".equalsIgnoreCase(c.style.get("box-sizing", ""))) return 0;
        Insets p = padding(c);
        return horiz ? p.horizontal() : p.vertical();
    }

    /** {@code min-/max-width/height}(px 또는 %) 적용. min 이 max 보다 우선한다. */
    private int clamp(LayoutBox c, boolean horiz, int v, int avail) {
        int a = adj(c, horiz);
        Integer max = limit(c.style.size(horiz ? "max-width" : "max-height", Size.AUTO), avail, a);
        Integer min = limit(c.style.size(horiz ? "min-width" : "min-height", Size.AUTO), avail, a);
        int r = v;
        if (max != null) r = Math.min(r, max);
        if (min != null) r = Math.max(r, min);
        return r;
    }

    private static Integer limit(Size s, int avail, int adj) {
        return switch (s.kind()) {
            case PX -> Math.round(s.value()) + adj;
            case PERCENT -> Math.round(s.percentOf(avail)) + adj;
            default -> null;
        };
    }

    /**
     * 내용이 잘리지 않는 최소 크기 {너비, 높이} (자식들의 합/최댓값 + 간격 + 안쪽 여백). fill/% 크기의 자식은 0 으로 본다.
     * 에디터가 row/column 을 내용보다 작게 줄이지 못하게 막는 데 쓴다.
     */
    public int[] minimumSize(LayoutBox b) {
        Insets pad = padding(b);
        return new int[] {contentW(b) + pad.horizontal(), contentH(b) + pad.vertical()};
    }

    /** 폭이 정해진 뒤의 높이: 줄바꿈하는 label/button 은 그 폭에서 몇 줄이 되는지 반영한다. 아니면 {@link #prefH}. */
    private int prefHFor(LayoutBox c, int width) {
        if (c.widget == null && isFlowContainer(c) && width >= 0) return containerHeightAt(c, width);
        if (c.widget != null || !(c.tag().equals("label") || c.tag().equals("button"))) return prefH(c);
        if (c.style.size("height", Size.AUTO).kind() != Size.Kind.AUTO || ratio(c) > 0) return prefH(c);
        TextStyle ts = TextStyle.of(c.style, text);
        if (!ts.wraps()) return prefH(c);
        int avail = TextStyle.availableWidth(c.style, c.tag(), width);
        int h = ts.height(ts.lines(textOf(c), avail).size()) + padding(c).vertical();
        return clamp(c, false, h, 0);
    }

    /**
     * 줄바꿈하는 글자(label/button, white-space: normal 등)의 상자 폭은 쓸 수 있는 폭을 넘지 않게 한다. 그래야 높이를 센 폭과
     * 그릴 때 줄바꿈하는 폭(상자 폭)이 같아져 글자가 상자 밖으로 한 줄로 삐져나오지 않는다. 그 밖의 요소는 {@code w} 그대로.
     */
    private int wrapCap(LayoutBox c, int w, int avail) {
        if (c.widget != null || !(c.tag().equals("label") || c.tag().equals("button"))) return w;
        if (c.style.size("width", Size.AUTO).kind() != Size.Kind.AUTO || avail <= 0) return w;
        return TextStyle.of(c.style, text).wraps() ? Math.min(w, avail) : w;
    }

    private int outerW(LayoutBox b) { return prefW(b) + margin(b).horizontal(); }

    /**
     * 내용 크기를 잴 때 자식 하나의 바깥 너비(F12d). {@code width="fill"} 은 평소 0 으로 재지만(남는 공간을 나눠 가진다), 너비가 auto 인
     * 부모가 자기 크기를 정할 때는 내용 너비로 잰다(CSS flex 처럼). 그러지 않으면 auto 행 안의 fill 자식들이 0 폭으로 겹친다.
     */
    private int intrinsicOuterW(LayoutBox c) {
        if (c.style.size("width", Size.AUTO).kind() == Size.Kind.FILL) return fillContent(c, true) + margin(c).horizontal();
        return outerW(c);
    }

    /** fill 자식의 내용 크기(auto 였다면의 크기, min/max 적용). */
    private int fillContent(LayoutBox c, boolean horiz) {
        return horiz ? clamp(c, true, contentW(c) + padding(c).horizontal(), 0) : clamp(c, false, contentH(c) + padding(c).vertical(), 0);
    }

    private int outerH(LayoutBox b) { return prefH(b) + margin(b).vertical(); }

    private int contentW(LayoutBox b) {
        if (b.widget != null && !b.widget.container() && !b.tag().equals("video")) return b.widget.intrinsicWidth();   // <video> 는 컨트롤 위젯이 있어도 영상 크기
        switch (b.tag()) {
            case "label", "button": return TextStyle.of(b.style, text).maxWidth(textOf(b));
            case "image", "video": return naturalSize(b, 0);
            case "item", "icon": return Math.max(1, b.style.integer("size", 16));
            case "spacer", "separator": return 0;
            default: break;
        }
        if (isGrid(b)) return gridPlan(b, -1, -1).totalW();
        List<LayoutBox> kids = visibleChildren(b);
        int gap = b.style.integer("gap", 0);
        int v = 0;
        if (axisOf(b) == 1) {
            for (LayoutBox c : kids) v += intrinsicOuterW(c);
            if (!kids.isEmpty()) v += b.style.integer("column-gap", gap) * (kids.size() - 1);
        } else {
            for (LayoutBox c : kids) v = Math.max(v, intrinsicOuterW(c));
        }
        return v;
    }

    private int contentH(LayoutBox b) {
        if (b.widget != null && !b.widget.container() && !b.tag().equals("video")) return b.widget.intrinsicHeight();
        switch (b.tag()) {
            case "label", "button": {
                TextStyle ts = TextStyle.of(b.style, text);
                return ts.height(ts.lines(textOf(b), 0).size());
            }
            case "image", "video": return naturalSize(b, 1);
            case "item", "icon": return Math.max(1, b.style.integer("size", 16));
            case "spacer", "separator": return 0;
            default: break;
        }
        if (isGrid(b)) return gridPlan(b, -1, -1).totalH();
        Size ws = b.style.size("width", Size.AUTO);               // 너비가 정해진 컨테이너는 그 너비로 줄바꿈한 높이를 쓴다
        int hint = ws.kind() == Size.Kind.PX ? Math.max(0, Math.round(ws.value()) + adj(b, true) - padding(b).horizontal()) : -1;
        return contentHFor(b, hint);
    }

    private boolean isFlowContainer(LayoutBox b) {
        return !isLeaf(b) && !isGrid(b) && !b.tag().equals("tabs");
    }

    /** 높이가 auto 인 컨테이너를 (테두리 상자) 너비 {@code w} 로 놓았을 때의 높이: 줄바꿈하는 글자 때문에 늘어나는 것을 반영한다. */
    private int containerHeightAt(LayoutBox c, int w) {
        if (c.style.size("height", Size.AUTO).kind() != Size.Kind.AUTO || ratio(c) > 0) return prefH(c);
        Insets pad = padding(c);
        return clamp(c, false, contentHFor(c, Math.max(0, w - pad.horizontal())) + pad.vertical(), 0);
    }

    /** 자식 내용의 높이(자식 영역 너비가 {@code innerW}; 음수면 모른다고 보고 줄바꿈 없이 센다). */
    /** 가로 스크롤의 내용 너비: 자식의 바깥 너비 + 사이 간격. */
    private int contentWFor(LayoutBox b) {
        List<LayoutBox> kids = visibleChildren(b);
        int v = 0;
        for (LayoutBox c : kids) v += prefW(c) + margin(c).horizontal();
        if (!kids.isEmpty()) v += b.style.integer("column-gap", b.style.integer("gap", 0)) * (kids.size() - 1);
        return v;
    }

    private static boolean horizontalScroll(LayoutBox b) { return b.widget instanceof BuiltinWidgets.Scroll s && s.horizontal(); }

    private int contentHFor(LayoutBox b, int innerW) {
        List<LayoutBox> kids = visibleChildren(b);
        int gap = b.style.integer("gap", 0);
        int v = 0;
        String align = norm(b.style.get("align", "start"));
        if (horizontalScroll(b)) {                                           // 가로 스크롤: 가장 높은 자식 + 막대
            for (LayoutBox c : kids) v = Math.max(v, childOuterH(c, -1, align));
            return v + BuiltinWidgets.Scroll.barSpace(b.style);
        }
        if (axisOf(b) == 2 || b.tag().equals("scroll") || b.tag().equals("list")) {
            for (LayoutBox c : kids) v += c.style.size("height", Size.AUTO).kind() == Size.Kind.FILL
                    ? fillContent(c, false) + margin(c).vertical() : childOuterH(c, innerW, align);   // auto 높이 열 안의 height="fill" 도 내용 높이로(F12d)
            if (!kids.isEmpty()) v += b.style.integer("row-gap", gap) * (kids.size() - 1);
        } else if (axisOf(b) == 1) {
            for (LayoutBox c : kids) v = Math.max(v, childOuterH(c, innerW < 0 ? -1 : Math.min(prefW(c), innerW), align));
        } else {
            for (LayoutBox c : kids) v = Math.max(v, childOuterH(c, innerW, align));
        }
        return v;
    }

    /** 자식 하나의 바깥 높이. {@code avail} 은 세로 쌓기에서 자식이 쓸 수 있는 너비(row 에서는 자식의 너비 자체). */
    private int childOuterH(LayoutBox c, int avail, String align) {
        if (avail < 0) return outerH(c);
        int w = axisOf(c.parent) == 1 ? avail : guessWidth(c, avail, align);
        return prefHFor(c, w) + margin(c).vertical();
    }

    // ---- 배치 ----

    private void place(LayoutBox b, int x, int y, int w, int h) {
        if ("relative".equalsIgnoreCase(b.style.get("position", ""))) {          // 원래 자리 기준으로 밀기
            x += b.style.integer("left", 0) - b.style.integer("right", 0);
            y += b.style.integer("top", 0) - b.style.integer("bottom", 0);
        }
        b.x = x;
        b.y = y;
        b.w = Math.max(0, w);
        b.h = Math.max(0, h);
        if (isLeaf(b)) return;
        Insets pad = padding(b);
        int cx = x + pad.left(), cy = y + pad.top();
        int cw = Math.max(0, b.w - pad.horizontal()), ch = Math.max(0, b.h - pad.vertical());
        int axis = axisOf(b);
        if (axis != 0) {
            flow(b, axis == 1, cx, cy, cw, ch);
            placeAbsolutes(b);
            return;
        }
        if (isGrid(b)) {
            grid(b, cx, cy, cw, ch);
            placeAbsolutes(b);
            return;
        }
        switch (b.tag()) {
            case "scroll", "list" -> {
                if (b.widget instanceof BuiltinWidgets.Scroll hs && hs.horizontal()) {     // 가로 스크롤: 가로로 흐르고 x 로 민다, 막대는 아래
                    int content = contentWFor(b), bar = 0;
                    hs.setContent(content, cw);
                    if (content > cw) bar = BuiltinWidgets.Scroll.barSpace(b.style);
                    flow(b, true, cx - hs.scrollY(), cy, Math.max(cw, content), Math.max(0, ch - bar));
                    break;
                }
                int content = contentHFor(b, cw), bar = 0, offset = 0;
                if (b.widget instanceof BuiltinWidgets.Scroll sw) {
                    sw.setContent(content, ch);
                    offset = sw.scrollY();
                    if (content > ch) bar = BuiltinWidgets.Scroll.barSpace(b.style);      // 스크롤 막대 자리(scrollbar-width)
                }
                flow(b, false, cx, cy - offset, Math.max(0, cw - bar), Math.max(ch, content));
                // position: sticky (scroll 의 직접 자식): 스크롤로 밀려 나가려 하면 top/bottom 만큼 떨어진 자리에 붙는다
                for (LayoutBox c : visibleChildren(b)) {
                    if (!"sticky".equalsIgnoreCase(c.style.get("position", ""))) continue;
                    int ny = c.y;
                    if (c.style.has("top")) ny = Math.max(ny, cy + c.style.integer("top", 0));
                    if (c.style.has("bottom")) ny = Math.min(ny, cy + ch - c.h - c.style.integer("bottom", 0));
                    if (ny != c.y) shift(c, 0, ny - c.y);
                }
            }
            case "tabs" -> {
                int header = b.widget instanceof BuiltinWidgets.Tabs t ? t.headerHeight() : 0;
                stack(b, cx, cy + header, cw, Math.max(0, ch - header));
            }
            default -> stack(b, cx, cy, cw, ch);
        }
        placeAbsolutes(b);
    }

    /** 상자와 모든 자손을 (dx, dy) 만큼 옮긴다. */
    private static void shift(LayoutBox b, int dx, int dy) {
        b.x += dx;
        b.y += dy;
        for (LayoutBox c : b.children) shift(c, dx, dy);
    }

    /** {@code position:absolute|fixed}: 부모 상자를 기준으로 top/right/bottom/left 로 배치(없는 축은 anchor + x/y). */
    private void placeAbsolutes(LayoutBox b) {
        for (LayoutBox c : absoluteChildren(b)) {
            Insets m = margin(c);
            int bw = b.w, bh = b.h;
            Integer l = edge(c, "left", bw), r = edge(c, "right", bw), t = edge(c, "top", bh), bo = edge(c, "bottom", bh);
            Size ws = c.style.size("width", Size.AUTO), hs = c.style.size("height", Size.AUTO);
            int w = ws.kind() == Size.Kind.AUTO && l != null && r != null ? bw - l - r - m.horizontal()
                    : resolve(ws, bw - m.horizontal(), prefW(c), adj(c, true));
            int h = hs.kind() == Size.Kind.AUTO && t != null && bo != null ? bh - t - bo - m.vertical()
                    : resolve(hs, bh - m.vertical(), prefH(c), adj(c, false));
            w = clamp(c, true, Math.max(0, w), bw);
            h = clamp(c, false, Math.max(0, h), bh);
            int[] base = anchorPosition(b.x, b.y, bw, bh, m, c.style.get("anchor", "top-left"), w, h);
            int px = l != null ? b.x + l + m.left() : r != null ? b.x + bw - r - w - m.right() : base[0] + c.style.integer("x", 0);
            int py = t != null ? b.y + t + m.top() : bo != null ? b.y + bh - bo - h - m.bottom() : base[1] + c.style.integer("y", 0);
            place(c, px, py, w, h);
        }
    }

    private static Integer edge(LayoutBox c, String key, int full) {
        if (!c.style.has(key)) return null;
        Size s = c.style.size(key, Size.AUTO);
        return switch (s.kind()) {
            case PX -> Math.round(s.value());
            case PERCENT -> Math.round(s.percentOf(full));
            default -> null;
        };
    }

    // ---- grid ----

    /** 트랙 하나: kind 는 'p'(px) 'f'(fr) 'a'(auto) '%'(퍼센트) 'c'({@code fit-content(L)}: 내용 크기, 많아야 L. v 가 음수면 -퍼센트). */
    record Track(char kind, float v) {}

    private record GridPlan(int[] colW, int[] rowH, int[] col, int[] row, int[] cspan, int[] rspan, int totalW, int totalH) {}

    /** {@code 100px 1fr auto 20% repeat(3, 1fr) minmax(10px, 1fr)} → 트랙 목록(해석 불가면 빈 목록). */
    static List<Track> parseTracks(String s) { return parseTracks(s, -1, 0, 1, null); }

    /**
     * 트랙 목록. {@code [이름]} 은 그 자리의 줄 이름으로 {@code names}(이름 → 줄 번호, 1부터)에 담는다.
     * {@code repeat(auto-fill | auto-fit, …)} 은 쓸 수 있는 폭 {@code avail} 에 들어가는 만큼 되풀이한다(폭을 모르면 항목 수만큼).
     * 트랙은 모두 합쳐 {@link #MAX_GRID_LINE} 개까지만 만든다(겹친 repeat() 나 긴 목록도 그 뒤는 버린다).
     * repeat()·minmax() 가 {@link #MAX_TRACK_NEST} 겹보다 깊이 겹치면 목록 전체를 무효(빈 목록)로 본다(서버가 보낸 깊은 겹침으로 스택이 넘치지 않게).
     *
     * @param avail 컨테이너의 안쪽 크기(모르면 음수), @param gap 트랙 사이 간격, @param itemCount 놓을 항목 수(auto-fit 이 빈 트랙을 접는 기준)
     */
    static List<Track> parseTracks(String s, int avail, int gap, int itemCount, java.util.Map<String, Integer> names) { return parseTracks(s, avail, gap, itemCount, names, 0); }

    /** repeat()·minmax() 를 겹쳐 쓸 수 있는 깊이. */
    static final int MAX_TRACK_NEST = 8;

    private static List<Track> parseTracks(String s, int avail, int gap, int itemCount, java.util.Map<String, Integer> names, int nest) {
        List<Track> out = new ArrayList<>();
        if (s == null || s.isBlank() || s.trim().equalsIgnoreCase("none")) return out;
        for (String tok : dev.magyul.betteruiux.core.style.CssMath.tokens(s.trim())) {
            String t = tok.toLowerCase();
            try {
                if (t.startsWith("[") && t.endsWith("]")) {
                    if (names != null) for (String name : t.substring(1, t.length() - 1).trim().split("\\s+")) if (!name.isEmpty()) names.putIfAbsent(name, out.size() + 1);
                } else if (t.startsWith("repeat(") && t.endsWith(")")) {
                    if (nest >= MAX_TRACK_NEST) return new ArrayList<>();
                    List<String> parts = dev.magyul.betteruiux.core.style.Selector.splitList(t.substring(7, t.length() - 1));
                    if (parts.size() != 2) return new ArrayList<>();
                    List<Track> inner = parseTracks(parts.get(1), -1, gap, itemCount, null, nest + 1);
                    if (inner.isEmpty()) return new ArrayList<>();
                    String how = parts.get(0).trim();
                    int count;
                    if (how.equals("auto-fill") || how.equals("auto-fit")) {
                        int min = 0;
                        for (int m : trackMins(parts.get(1))) min += m;
                        int unit = min + gap * inner.size();
                        count = avail >= 0 && unit > 0 ? Math.max(1, (avail + gap) / unit) : Math.max(1, (itemCount + inner.size() - 1) / inner.size());
                        if (how.equals("auto-fit")) count = Math.min(count, Math.max(1, (itemCount + inner.size() - 1) / inner.size()));   // 빈 트랙은 접는다
                    } else {
                        count = Integer.parseInt(how);
                    }
                    count = Math.min(64, count);
                    for (int i = 0; i < count && out.size() < MAX_GRID_LINE; i++) out.addAll(inner);
                } else if (t.startsWith("minmax(") && t.endsWith(")")) {
                    if (nest >= MAX_TRACK_NEST) return new ArrayList<>();
                    List<String> parts = dev.magyul.betteruiux.core.style.Selector.splitList(t.substring(7, t.length() - 1));
                    if (parts.size() != 2) return new ArrayList<>();
                    List<Track> max = parseTracks(parts.get(1), -1, 0, 1, null, nest + 1);
                    if (max.size() != 1) return new ArrayList<>();
                    out.add(max.get(0));
                } else if (t.startsWith("fit-content(") && t.endsWith(")")) {          // 3.2-grid-tracks
                    String lim = t.substring(12, t.length() - 1).trim();
                    if (lim.endsWith("%")) out.add(new Track('c', -Float.parseFloat(lim.substring(0, lim.length() - 1)) / 100f));
                    else out.add(new Track('c', Float.parseFloat(lim.endsWith("px") ? lim.substring(0, lim.length() - 2) : lim)));
                } else if (t.equals("auto") || t.equals("min-content") || t.equals("max-content")) {
                    out.add(new Track('a', 0));
                } else if (t.endsWith("fr")) {
                    out.add(new Track('f', Float.parseFloat(t.substring(0, t.length() - 2))));
                } else if (t.endsWith("%")) {
                    out.add(new Track('%', Float.parseFloat(t.substring(0, t.length() - 1)) / 100f));
                } else {
                    out.add(new Track('p', Float.parseFloat(t.endsWith("px") ? t.substring(0, t.length() - 2) : t)));
                }
            } catch (NumberFormatException e) {
                return new ArrayList<>();
            }
            if (out.size() > MAX_GRID_LINE) out.subList(MAX_GRID_LINE, out.size()).clear();
        }
        return out;
    }

    /** 트랙마다 "적어도 이만큼"(px): 고정 크기는 그 값, {@code minmax(100px, 1fr)} 은 최소값, 그 밖(auto, fr)은 0. auto-fill 의 개수 계산용. */
    private static List<Integer> trackMins(String list) {
        List<Integer> out = new ArrayList<>();
        for (String tok : dev.magyul.betteruiux.core.style.CssMath.tokens(list.trim().toLowerCase())) {
            String t = tok;
            if (t.startsWith("minmax(") && t.endsWith(")")) {
                List<String> parts = dev.magyul.betteruiux.core.style.Selector.splitList(t.substring(7, t.length() - 1));
                t = parts.isEmpty() ? "" : parts.get(0).trim();
            }
            int v = 0;
            try {
                if (!t.endsWith("fr") && !t.endsWith("%")) v = Math.round(Float.parseFloat(t.endsWith("px") ? t.substring(0, t.length() - 2) : t));
            } catch (NumberFormatException e) {
                v = 0;
            }
            out.add(Math.max(0, v));
        }
        return out;
    }

    /** grid 줄 번호와 span 의 상한. 더 큰 값은 이 값으로 자른다(브라우저도 비슷한 수에서 자른다). 서버가 보낸 큰 값으로 줄·트랙 배열이 끝없이 커지지 않게 한다. */
    static final int MAX_GRID_LINE = 1000;

    /** {@code span 2} / {@code 3} / {@code 2 / span 2} / {@code 1 / 3} → {시작 줄(0 = 자동), 칸 수}. */
    static int[] gridLine(String v) { return gridLine(v, null, 0); }

    /**
     * 줄 지정: 숫자(음수는 끝에서부터), {@code [이름]} 으로 붙인 줄 이름, {@code span N}, {@code auto}.
     *
     * @param names 줄 이름 → 번호(없으면 null), @param count 명시된 트랙 수(음수 줄 번호의 기준; 0 이면 음수를 쓰지 않는다)
     */
    static int[] gridLine(String v, java.util.Map<String, Integer> names, int count) {
        if (v == null || v.isBlank()) return new int[] {0, 1};
        String[] p = v.toLowerCase().split("/");
        try {
            String a = p[0].trim();
            int aSpan = a.startsWith("span") ? Math.max(1, gridInt(a.substring(4).trim())) : 0;
            int start = aSpan > 0 || a.equals("auto") || a.isEmpty() ? 0 : lineNo(a, names, count);
            if (p.length == 1) return aSpan > 0 ? new int[] {0, aSpan} : new int[] {start, 1};
            String z = p[1].trim();
            if (z.startsWith("span")) return new int[] {start, Math.max(1, gridInt(z.substring(4).trim()))};
            if (z.equals("auto") || z.isEmpty()) return new int[] {start, Math.max(1, aSpan)};
            int end = lineNo(z, names, count);
            if (start == 0) {                                  // 끝 줄만 정해졌다: 끝에서 칸 수만큼 거슬러 올라간 곳이 시작
                int span = Math.max(1, aSpan);
                return new int[] {Math.max(1, end - span), span};
            }
            return new int[] {start, Math.max(1, end - start)};
        } catch (NumberFormatException e) {
            return new int[] {0, 1};
        }
    }

    private static int lineNo(String t, java.util.Map<String, Integer> names, int count) {
        if (names != null && names.containsKey(t)) return names.get(t);
        int n = gridInt(t);
        if (n < 0 && count > 0) n = count + 2 + n;             // -1 = 마지막 줄
        return Math.max(1, Math.min(MAX_GRID_LINE, n));
    }

    /** 줄 번호·span 의 정수. ±{@link #MAX_GRID_LINE} 로 자르고, int 를 넘는 숫자도 같은 끝으로 자른다. 숫자가 아니면 {@link NumberFormatException}. */
    private static int gridInt(String t) {
        try {
            return Math.max(-MAX_GRID_LINE, Math.min(MAX_GRID_LINE, Integer.parseInt(t)));
        } catch (NumberFormatException e) {
            if (t.matches("[+-]?\\d+")) return t.startsWith("-") ? -MAX_GRID_LINE : MAX_GRID_LINE;
            throw e;
        }
    }

    /** {@code grid-template-areas} 로 정한 이름 붙은 영역. */
    private record Areas(java.util.Map<String, int[]> rects, int rows, int cols) {}

    /** {@code "head head" "side main"} → 이름마다 {행, 열, 행 수, 열 수}(0부터). 읽을 수 없으면 null. */
    static java.util.Map<String, int[]> parseAreaRects(String v) {
        Areas a = parseAreas(v);
        return a == null ? null : a.rects();
    }

    private static Areas parseAreas(String v) {
        if (v == null || v.isBlank() || v.trim().equalsIgnoreCase("none")) return null;
        List<String[]> rows = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"([^\"]*)\"|'([^']*)'").matcher(v);
        while (m.find() && rows.size() < MAX_GRID_LINE) {     // 행·열 모두 MAX_GRID_LINE 까지만 본다
            String row = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            if (!row.isEmpty()) {
                String[] names = row.split("\\s+");
                rows.add(names.length > MAX_GRID_LINE ? java.util.Arrays.copyOf(names, MAX_GRID_LINE) : names);
            }
        }
        if (rows.isEmpty()) return null;
        int cols = 0;
        for (String[] r : rows) cols = Math.max(cols, r.length);
        java.util.Map<String, int[]> rects = new java.util.LinkedHashMap<>();
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < rows.get(r).length; c++) {
                String name = rows.get(r)[c];
                if (name.startsWith(".")) continue;            // 빈 칸
                int[] q = rects.get(name);
                if (q == null) rects.put(name, new int[] {r, c, r, c});
                else {
                    q[0] = Math.min(q[0], r);
                    q[1] = Math.min(q[1], c);
                    q[2] = Math.max(q[2], r);
                    q[3] = Math.max(q[3], c);
                }
            }
        }
        for (int[] q : rects.values()) {                       // {r0, c0, r1, c1} → {r0, c0, 행 수, 열 수}
            q[2] = q[2] - q[0] + 1;
            q[3] = q[3] - q[1] + 1;
        }
        return new Areas(rects, rows.size(), cols);
    }

    private static boolean isGridTag(LayoutBox b) { return b.tag().equals("grid"); }

    /** {@code grid-auto-rows/columns}: 저절로 생기는 트랙의 크기(첫 값만 쓴다). 없으면 내용 크기. */
    private static Track autoTrack(String v) {
        List<Track> t = parseTracks(v);
        return t.isEmpty() ? new Track('a', 0) : t.get(0);
    }

    /**
     * 격자 하나의 칸 배치에 쓰는 일의 양(칸 검사·칸 채우기·자리 후보 수의 합) 상한. 보통 격자는 이 값에 한참 못 미친다.
     * 붐비는 큰 격자에 항목이 많으면 자리 찾기가 항목마다 격자 전체를 훑을 수 있다. 이 값을 다 쓰면 그 뒤 항목은 더 찾지 않고
     * 자리가 없을 때와 같은 곳에 겹쳐 놓는다(서버가 보낸 화면이 배치에서 오래 멈추지 않게).
     */
    static final int MAX_GRID_WORK = 10_000_000;

    private static boolean gridFree(List<boolean[]> occ, int r, int c, int rs, int cs, int[] work) { return gridHit(occ, r, c, rs, cs, work) < 0; }

    /**
     * 그 자리에서 이미 찬 첫 줄(주 방향 번호). 다 비었으면 -1. 그 줄까지에서 시작하는 자리는 모두 겹치므로 다음 후보는 그 다음 줄이다.
     * 일의 양 {@code work[0]} 을 칸마다 하나씩 쓰고, 다 쓰면 {@link #MAX_GRID_LINE}(어디에도 자리가 없음)을 돌려준다.
     */
    private static int gridHit(List<boolean[]> occ, int r, int c, int rs, int cs, int[] work) {
        for (int i = r; i < Math.min(r + rs, occ.size()); i++) {
            for (int j = c; j < c + cs; j++) {
                if (--work[0] < 0) return MAX_GRID_LINE;
                if (occ.get(i)[j]) return i;
            }
        }
        return work[0] < 0 ? MAX_GRID_LINE : -1;
    }

    /**
     * 칸을 채운다. fill[줄] 은 그 줄에서 찬 칸 수(꽉 찬 줄은 자동 배치가 한 번에 건너뛴다).
     * 일의 양을 다 쓴 뒤로는 줄만 늘린다(그 뒤로는 자리를 찾지 않으므로 칸을 채울 까닭이 없다).
     */
    private static void gridMark(List<boolean[]> occ, int[] fill, int nc, int r, int c, int rs, int cs, int[] work) {
        while (occ.size() < r + rs) occ.add(new boolean[nc]);
        for (int i = r; i < r + rs && work[0] > 0; i++) {
            boolean[] line = occ.get(i);
            work[0] -= cs;
            for (int j = c; j < c + cs; j++) {
                if (!line[j]) fill[i]++;
                line[j] = true;
            }
        }
    }

    /** 칸 배치와 트랙 크기를 계산한다. avail 이 음수면 크기를 모르는 것(내용 크기 측정). */
    private GridPlan gridPlan(LayoutBox b, int availW, int availH) {
        List<LayoutBox> items = visibleChildren(b);
        int gapAll = b.style.integer("gap", b.style.integer("grid-gap", 0));
        int colGap = b.style.integer("column-gap", gapAll), rowGap = b.style.integer("row-gap", gapAll);
        int n = items.size();
        java.util.Map<String, Integer> colNames = new java.util.HashMap<>(), rowNames = new java.util.HashMap<>();
        Areas areas = parseAreas(b.style.get("grid-template-areas"));
        Track autoCol = autoTrack(b.style.get("grid-auto-columns")), autoRow = autoTrack(b.style.get("grid-auto-rows"));
        List<Track> cols = parseTracks(b.style.get("grid-template-columns"), availW, colGap, n, colNames);
        if (cols.isEmpty()) {
            cols = new ArrayList<>();
            int count = areas != null ? areas.cols() : Math.max(1, Math.min(MAX_GRID_LINE, b.style.integer("columns", isGridTag(b) ? 2 : 1)));
            for (int i = count; i > 0; i--) cols.add(autoCol);
        }
        List<Track> rowTracks = parseTracks(b.style.get("grid-template-rows"), availH, rowGap, n, rowNames);
        String flow = b.style.get("grid-auto-flow", "row").toLowerCase();
        boolean byColumn = flow.contains("column"), dense = flow.contains("dense");
        int explicitRows = Math.max(rowTracks.size(), areas != null ? areas.rows() : 0);
        // 자동 배치는 "주 방향으로 줄을 늘려 가며, 부 방향의 정해진 칸 수 안에서" 놓는다: 행 흐름이면 부 방향이 열, 열 흐름이면 행.
        // 격자 전체는 두 방향 모두 MAX_GRID_LINE 칸까지다(브라우저처럼). 주 방향 줄도 그 안에서만 늘어난다.
        int minor = byColumn ? Math.max(1, explicitRows) : cols.size();
        int[] col = new int[n], row = new int[n], cs = new int[n], rs = new int[n];
        List<boolean[]> occ = new ArrayList<>();
        int[] fill = new int[MAX_GRID_LINE];
        int[] work = {MAX_GRID_WORK};
        int curMaj = 0, curMin = 0;
        for (int i = 0; i < n; i++) {
            LayoutBox c = items.get(i);
            String colSpec = c.style.get("grid-column"), rowSpec = c.style.get("grid-row");
            String area = c.style.get("grid-area");
            if (area != null && !area.isBlank()) {
                String[] parts = area.split("/");
                int[] rect = areas == null || parts.length != 1 ? null : areas.rects().get(area.trim());
                if (rect != null) {
                    rowSpec = (rect[0] + 1) + " / span " + rect[2];
                    colSpec = (rect[1] + 1) + " / span " + rect[3];
                } else if (parts.length > 1) {                // grid-area: 행 시작 / 열 시작 [/ 행 끝 [/ 열 끝]]
                    rowSpec = parts[0].trim() + (parts.length > 2 ? " / " + parts[2].trim() : "");
                    colSpec = parts[1].trim() + (parts.length > 3 ? " / " + parts[3].trim() : "");
                }
            }
            int[] gc = gridLine(colSpec, colNames, cols.size()), gr = gridLine(rowSpec, rowNames, explicitRows);
            int majStart = (byColumn ? gc[0] : gr[0]) - 1, minStart = (byColumn ? gr[0] : gc[0]) - 1;
            int majSpan = Math.max(1, Math.min(MAX_GRID_LINE, byColumn ? gc[1] : gr[1])), minSpan = Math.max(1, Math.min(minor, byColumn ? gr[1] : gc[1]));
            int maj, min;
            if (majStart >= 0 && minStart >= 0) {
                maj = majStart;
                min = Math.min(minStart, minor - minSpan);
            } else if (minStart >= 0) {
                min = Math.min(minStart, minor - minSpan);
                maj = 0;
                for (int hit; maj + majSpan <= MAX_GRID_LINE && (hit = gridHit(occ, maj, min, majSpan, minSpan, work)) >= 0; ) maj = hit + 1;
                maj = Math.min(maj, MAX_GRID_LINE - majSpan);  // 자리가 없으면 마지막 자리에 겹쳐 놓는다
            } else if (majStart >= 0) {
                maj = majStart;
                min = 0;
                boolean found = false;
                while (!found && min + minSpan <= minor && work[0] > 0) found = gridFree(occ, maj, min++, majSpan, minSpan, work);
                min = found ? min - 1 : 0;                     // 들어갈 칸이 없으면(일의 양을 다 써도) 첫 칸에 겹쳐 놓는다
            } else {
                maj = dense ? 0 : curMaj;                      // dense: 앞쪽의 빈 칸부터 다시 찾는다
                min = dense ? 0 : curMin;
                for (;;) {
                    if (maj + majSpan > MAX_GRID_LINE || --work[0] < 0) { maj = MAX_GRID_LINE - majSpan; min = 0; break; }   // 격자가 다 찼다(또는 일의 양을 다 썼다): 마지막 자리에 겹쳐 놓는다
                    if (min + minSpan > minor || min == 0 && maj < occ.size() && fill[maj] == minor) { maj++; min = 0; continue; }   // 꽉 찬 줄은 통째로 건너뛴다
                    if (gridFree(occ, maj, min, majSpan, minSpan, work)) break;
                    min++;
                }
                curMaj = maj;
                curMin = min + minSpan;
                if (curMin >= minor) { curMaj++; curMin = 0; }
            }
            if (maj >= MAX_GRID_LINE) {                        // 격자 밖이면 마지막 줄 한 칸으로 옮기고, 걸치면 끝 줄에서 자른다(CSS 의 격자 크기 제한)
                maj = MAX_GRID_LINE - 1;
                majSpan = 1;
            } else {
                majSpan = Math.min(majSpan, MAX_GRID_LINE - maj);
            }
            gridMark(occ, fill, minor, maj, min, majSpan, minSpan, work);
            col[i] = byColumn ? maj : min;
            row[i] = byColumn ? min : maj;
            cs[i] = byColumn ? majSpan : minSpan;
            rs[i] = byColumn ? minSpan : majSpan;
        }
        if (byColumn) {                                        // 열 흐름: 열이 필요한 만큼 늘어난다(grid-auto-columns 크기)
            cols = new ArrayList<>(cols);
            while (cols.size() < occ.size()) cols.add(autoCol);
        }
        int nc = cols.size();
        int nr = Math.max(byColumn ? minor : occ.size(), explicitRows);
        List<Track> rowsT = new ArrayList<>(rowTracks);
        while (rowsT.size() < nr) rowsT.add(autoRow);

        int[] colW = sizeTracks(cols, colGap, availW, items, col, cs, true, null);
        int[] itemW = new int[n];                                    // 칸 너비(줄바꿈하는 글자의 높이를 정하는 데 쓴다)
        for (int i = 0; i < n; i++) {
            LayoutBox c = items.get(i);
            int cell = colGap * (cs[i] - 1);
            for (int k = col[i]; k < Math.min(nc, col[i] + cs[i]); k++) cell += colW[k];
            Insets m = margin(c);
            Size ws = c.style.size("width", Size.AUTO);
            itemW[i] = ws.kind() == Size.Kind.FILL ? Math.max(0, cell - m.horizontal()) : Math.min(prefW(c), Math.max(0, cell - m.horizontal()));
        }
        int[] rowH = sizeTracks(rowsT, rowGap, availH, items, row, rs, false, itemW);
        int totalW = 0, totalH = 0;
        for (int w : colW) totalW += w;
        for (int h : rowH) totalH += h;
        if (n > 0) {
            totalW += colGap * (nc - 1);
            totalH += rowGap * (nr - 1);
        } else {
            totalW = 0;
            totalH = 0;
        }
        return new GridPlan(colW, rowH, col, row, cs, rs, totalW, totalH);
    }

    private int[] sizeTracks(List<Track> tracks, int gap, int avail, List<LayoutBox> items, int[] start, int[] span, boolean horiz, int[] itemW) {
        int nt = tracks.size();
        int[] content = new int[nt];
        for (int pass = 0; pass < 2; pass++) {               // 0: 한 칸짜리, 1: 여러 칸에 걸친 것
            for (int i = 0; i < items.size(); i++) {
                if ((pass == 0) != (span[i] == 1)) continue;
                LayoutBox c = items.get(i);
                int need = horiz ? outerW(c) : itemW != null ? prefHFor(c, itemW[i]) + margin(c).vertical() : outerH(c);
                int s = start[i], e = Math.min(nt, s + span[i]);
                if (pass == 0) {
                    content[s] = Math.max(content[s], need);
                } else {
                    int have = gap * (e - s - 1);
                    for (int k = s; k < e; k++) have += content[k];
                    if (need > have) {
                        int share = (need - have + (e - s) - 1) / (e - s);
                        for (int k = s; k < e; k++) content[k] += share;
                    }
                }
            }
        }
        int[] size = new int[nt];
        float totalFr = 0;
        int fixed = gap * Math.max(0, nt - 1);
        for (int k = 0; k < nt; k++) {
            Track t = tracks.get(k);
            switch (t.kind()) {
                case 'p' -> size[k] = Math.round(t.v());
                case '%' -> size[k] = avail >= 0 ? Math.round(t.v() * avail) : content[k];
                case 'c' -> {
                    int cap = t.v() >= 0 ? Math.round(t.v()) : avail >= 0 ? Math.round(-t.v() * avail) : Integer.MAX_VALUE;
                    size[k] = Math.min(content[k], cap);
                }
                case 'f' -> {
                    if (avail >= 0) totalFr += Math.max(0.0001f, t.v());
                    else size[k] = content[k];
                }
                default -> size[k] = content[k];
            }
            if (t.kind() != 'f' || avail < 0) fixed += size[k];
        }
        if (totalFr > 0) {
            int remaining = Math.max(0, avail - fixed), given = 0, last = -1;
            for (int k = 0; k < nt; k++) if (tracks.get(k).kind() == 'f') last = k;
            for (int k = 0; k < nt; k++) {
                if (tracks.get(k).kind() != 'f') continue;
                float fr = Math.max(0.0001f, tracks.get(k).v());
                size[k] = k == last ? remaining - given : Math.round(remaining * fr / totalFr);
                given += size[k];
            }
        }
        return size;
    }

    private void grid(LayoutBox b, int cx, int cy, int cw, int ch) {
        List<LayoutBox> items = visibleChildren(b);
        if (items.isEmpty()) return;
        int gapAll = b.style.integer("gap", b.style.integer("grid-gap", 0));
        int colGap = b.style.integer("column-gap", gapAll), rowGap = b.style.integer("row-gap", gapAll);
        GridPlan p = gridPlan(b, cw, ch);
        int[] colX = new int[p.colW().length], rowY = new int[p.rowH().length];
        // 트랙 전체가 컨테이너보다 작으면 justify-content / align-content 로 남는 공간을 나눈다
        int[] spreadX = spread(norm(b.style.get("justify", "start")), cw - p.totalW(), colX.length);
        int[] spreadY = spread(norm(b.style.get("align-content", "start")), ch - p.totalH(), rowY.length);
        int x = cx + spreadX[0];
        for (int k = 0; k < colX.length; k++) {
            colX[k] = x;
            x += p.colW()[k] + colGap + spreadX[1];
        }
        int y = cy + spreadY[0];
        for (int k = 0; k < rowY.length; k++) {
            rowY[k] = y;
            y += p.rowH()[k] + rowGap + spreadY[1];
        }
        // 칸 안 정렬의 기본값: <grid> 태그는 예전대로 start, display:grid 인 일반 요소는 CSS 처럼 stretch
        String defJustify = norm(b.style.get("justify-items", isGridTag(b) ? "start" : "stretch"));
        String defAlign = norm(b.style.get("align", isGridTag(b) ? "start" : "stretch"));
        for (int i = 0; i < items.size(); i++) {
            LayoutBox c = items.get(i);
            Insets mg = margin(c);
            int c0 = p.col()[i], c1 = Math.min(colX.length, c0 + p.cspan()[i]);
            int r0 = p.row()[i], r1 = Math.min(rowY.length, r0 + p.rspan()[i]);
            int cellW = colX[c1 - 1] + p.colW()[c1 - 1] - colX[c0];
            int cellH = rowY[r1 - 1] + p.rowH()[r1 - 1] - rowY[r0];
            int w = wrapCap(c, clamp(c, true, resolve(c.style.size("width", Size.AUTO), cellW - mg.horizontal(), prefW(c), adj(c, true)), cellW - mg.horizontal()), cellW - mg.horizontal());
            int h = clamp(c, false, resolve(c.style.size("height", Size.AUTO), cellH - mg.vertical(), prefHFor(c, w), adj(c, false)), cellH - mg.vertical());
            String js = norm(c.style.get("justify-self", defJustify));
            String as = norm(c.style.get("align-self", defAlign));
            if (js.equals("auto")) js = defJustify;
            if (as.equals("auto")) as = defAlign;
            if (js.equals("stretch") && c.style.size("width", Size.AUTO).kind() == Size.Kind.AUTO) w = clamp(c, true, cellW - mg.horizontal(), cellW - mg.horizontal());
            if (as.equals("stretch") && c.style.size("height", Size.AUTO).kind() == Size.Kind.AUTO) h = clamp(c, false, cellH - mg.vertical(), cellH - mg.vertical());
            int px = colX[c0] + mg.left() + switch (js) {
                case "center" -> (cellW - mg.horizontal() - w) / 2;
                case "end" -> cellW - mg.horizontal() - w;
                default -> 0;
            };
            int py = rowY[r0] + mg.top() + switch (as) {
                case "center" -> (cellH - mg.vertical() - h) / 2;
                case "end" -> cellH - mg.vertical() - h;
                default -> 0;
            };
            place(c, px, py, w, h);
        }
    }

    /** 남는 공간 {@code free} 를 나누는 방식 → {첫 트랙 앞의 여백, 트랙 사이에 더할 간격}. */
    private static int[] spread(String how, int free, int count) {
        if (free <= 0 || count <= 0) return new int[] {0, 0};
        return switch (how) {
            case "center" -> new int[] {free / 2, 0};
            case "end" -> new int[] {free, 0};
            case "space-between" -> new int[] {0, count > 1 ? free / (count - 1) : 0};
            case "space-around" -> new int[] {free / count / 2, free / count};
            case "space-evenly" -> new int[] {free / (count + 1), free / (count + 1)};
            default -> new int[] {0, 0};
        };
    }

    private void flow(LayoutBox b, boolean horiz, int cx, int cy, int cw, int ch) {
        List<LayoutBox> items = visibleChildren(b);
        if (items.isEmpty()) return;
        if (reversed(b)) java.util.Collections.reverse(items);            // row-reverse / column-reverse
        int gap = b.style.integer("gap", 0);
        int mainGap = b.style.integer(horiz ? "column-gap" : "row-gap", gap);
        int crossGap = b.style.integer(horiz ? "row-gap" : "column-gap", gap);
        boolean wrap = b.style.get("flex-wrap", "nowrap").toLowerCase().startsWith("wrap");
        if (!wrap) {
            flowLine(b, items, horiz, cx, cy, cw, ch, mainGap);
            return;
        }
        int mainAvail = horiz ? cw : ch;
        List<List<LayoutBox>> lines = new ArrayList<>();
        List<LayoutBox> line = new ArrayList<>();
        int used = 0;
        for (LayoutBox c : items) {
            Insets m = margin(c);
            int outer = baseMain(c, horiz, mainAvail) + (horiz ? m.horizontal() : m.vertical());
            if (!line.isEmpty() && used + mainGap + outer > mainAvail) {
                lines.add(line);
                line = new ArrayList<>();
                used = 0;
            }
            used += (line.isEmpty() ? 0 : mainGap) + outer;
            line.add(c);
        }
        if (!line.isEmpty()) lines.add(line);
        int crossAvail = horiz ? ch : cw;
        int[] lineCross = new int[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            for (LayoutBox c : lines.get(i)) {
                Insets m = margin(c);
                Size cs = c.style.size(horiz ? "height" : "width", Size.AUTO);
                int size = switch (cs.kind()) {
                    case PX -> Math.round(cs.value()) + adj(c, !horiz);
                    case PERCENT -> Math.round(cs.percentOf(crossAvail)) + adj(c, !horiz);
                    default -> horiz ? prefH(c) : prefW(c);
                };
                lineCross[i] = Math.max(lineCross[i], clamp(c, !horiz, size, crossAvail) + (horiz ? m.vertical() : m.horizontal()));
            }
        }
        boolean reverse = b.style.get("flex-wrap", "").equalsIgnoreCase("wrap-reverse");
        int total = crossGap * (lines.size() - 1);
        for (int v : lineCross) total += v;
        int free = Math.max(0, crossAvail - total), offset = 0, between = 0;
        int nl = lines.size();
        switch (norm(b.style.get("align-content", "start"))) {                  // 줄들이 교차축에서 남는 공간을 나누는 방식
            case "center" -> offset = free / 2;
            case "end" -> offset = free;
            case "space-between" -> {
                if (nl > 1) between = free / (nl - 1);
            }
            case "space-around" -> {
                between = free / nl;
                offset = between / 2;
            }
            case "space-evenly" -> {
                between = free / (nl + 1);
                offset = between;
            }
            default -> { }
        }
        for (int k = 0; k < lines.size(); k++) {
            int i = reverse ? lines.size() - 1 - k : k;
            if (horiz) flowLine(b, lines.get(i), true, cx, cy + offset, cw, lineCross[i], mainGap);
            else flowLine(b, lines.get(i), false, cx + offset, cy, lineCross[i], ch, mainGap);
            offset += lineCross[i] + crossGap + between;
        }
    }

    private static boolean reversed(LayoutBox b) {
        return b.style.get("flex-direction", "").toLowerCase().endsWith("-reverse");
    }

    /** 줄바꿈 판단용 기본 주축 크기(basis/지정 크기/내용). */
    private int baseMain(LayoutBox c, boolean horiz, int mainAvail) {
        Size s = c.style.size(horiz ? "width" : "height", Size.AUTO);
        int v = switch (s.kind()) {
            case PX -> Math.round(s.value()) + adj(c, horiz);
            case PERCENT -> Math.round(s.percentOf(mainAvail)) + adj(c, horiz);
            default -> basis(c, horiz, mainAvail, horiz ? prefW(c) : prefH(c));
        };
        return clamp(c, horiz, v, mainAvail);
    }

    /** 세로 흐름에서 항목의 폭이 (교차축 정렬까지 고려해) 얼마가 될지 미리 가늠한다. 줄바꿈 높이 계산용. */
    private int guessWidth(LayoutBox c, int crossAvail, String align) {
        Insets m = margin(c);
        int room = Math.max(0, crossAvail - m.horizontal());
        Size ws = c.style.size("width", Size.AUTO);
        int w = switch (ws.kind()) {
            case PX -> Math.round(ws.value()) + adj(c, true);
            case PERCENT -> Math.round(ws.percentOf(crossAvail)) + adj(c, true);
            case FILL -> room;
            case AUTO -> align.equals("stretch") ? room : Math.min(prefW(c), room);
        };
        return clamp(c, true, w, crossAvail);
    }

    private int basis(LayoutBox c, boolean horiz, int mainAvail, int fallback) {
        if (!c.style.has("flex-basis")) return fallback;
        Size bs = c.style.size("flex-basis", Size.AUTO);
        return switch (bs.kind()) {
            case PX -> Math.round(bs.value()) + adj(c, horiz);
            case PERCENT -> Math.round(bs.percentOf(mainAvail)) + adj(c, horiz);
            default -> fallback;
        };
    }

    private static float number(LayoutBox c, String key, float def) {
        String v = c.style.get(key);
        if (v == null) return def;
        try {
            return Float.parseFloat(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * 크기가 auto 인 컨테이너의 fill 자식 나누기(F12d): 내용 크기를 바닥으로 삼고(CSS 의 min-width: auto), 남는 공간은 무게대로 나눈다.
     * 공간이 내용 합보다 작으면 내용 크기에 비례해 줄인다(넘치지 않는다). 크기가 정해진 컨테이너는 지금처럼 무게대로만 나눈다.
     */
    private void fillWithFloors(List<LayoutBox> items, boolean horiz, int[] main, float[] weight, int free, int mainAvail) {
        int n = items.size();
        int[] floor = new int[n];
        long sumFloor = 0;
        for (int i = 0; i < n; i++) {
            if (weight[i] <= 0) continue;
            floor[i] = fillContent(items.get(i), horiz);
            sumFloor += floor[i];
        }
        int lastFill = -1;
        for (int i = 0; i < n; i++) if (weight[i] > 0) lastFill = i;
        if (sumFloor >= free) {                                             // 모자라거나 딱 맞다: 내용 크기에 비례
            int given = 0;
            for (int i = 0; i < n; i++) {
                if (weight[i] <= 0) continue;
                int share = i == lastFill ? free - given : sumFloor == 0 ? 0 : (int) (free * (long) floor[i] / sumFloor);
                main[i] = clamp(items.get(i), horiz, Math.max(0, share), mainAvail);
                given += main[i];
            }
            return;
        }
        boolean[] frozen = new boolean[n];                                  // 무게대로 나눈 몫이 내용보다 작으면 내용 크기로 묶고 다시 나눈다
        int pool = free;
        for (boolean changed = true; changed; ) {
            changed = false;
            float total = 0;
            for (int i = 0; i < n; i++) if (weight[i] > 0 && !frozen[i]) total += weight[i];
            for (int i = 0; i < n; i++) {
                if (weight[i] <= 0 || frozen[i] || pool * weight[i] / total >= floor[i]) continue;
                frozen[i] = true;
                main[i] = floor[i];
                pool -= floor[i];
                changed = true;
            }
        }
        float total = 0;
        int lastFree = -1;
        for (int i = 0; i < n; i++) if (weight[i] > 0 && !frozen[i]) {
            total += weight[i];
            lastFree = i;
        }
        int given = 0;
        for (int i = 0; i < n; i++) {
            if (weight[i] <= 0 || frozen[i]) continue;
            int share = i == lastFree ? pool - given : Math.round(pool * weight[i] / total);
            main[i] = clamp(items.get(i), horiz, Math.max(0, share), mainAvail);
            given += main[i];
        }
    }

    /** 한 줄(wrap 이 없으면 전체)을 주축으로 배치한다. 사각형 (cx,cy,cw,ch) 이 이 줄의 영역. */
    private void flowLine(LayoutBox b, List<LayoutBox> items, boolean horiz, int cx, int cy, int cw, int ch, int gap) {
        int n = items.size();
        int mainAvail = horiz ? cw : ch, crossAvail = horiz ? ch : cw;
        String mainKey = horiz ? "width" : "height", crossKey = horiz ? "height" : "width";

        int[] main = new int[n];
        float[] weight = new float[n], grow = new float[n], shrink = new float[n];
        boolean[][] autos = new boolean[n][];
        int used = gap * (n - 1);
        float totalWeight = 0, totalGrow = 0, totalShrink = 0;
        int autoMainCount = 0;
        for (int i = 0; i < n; i++) {
            LayoutBox c = items.get(i);
            Insets m = margin(c);
            int mm = horiz ? m.horizontal() : m.vertical();
            autos[i] = autoMargins(c);
            if (autos[i] != null) {
                boolean[] a = autos[i];
                autoMainCount += horiz ? (a[3] ? 1 : 0) + (a[1] ? 1 : 0) : (a[0] ? 1 : 0) + (a[2] ? 1 : 0);
            }
            Size s = c.style.size(mainKey, Size.AUTO);
            switch (s.kind()) {
                case PX -> main[i] = Math.round(s.value()) + adj(c, horiz);
                case PERCENT -> main[i] = Math.round(s.percentOf(mainAvail)) + adj(c, horiz);
                case AUTO -> main[i] = basis(c, horiz, mainAvail, horiz ? prefW(c) : prefHFor(c, guessWidth(c, crossAvail, norm(c.style.get("align-self", b.style.get("align", "start"))))));
                case FILL -> {
                    float g = s.value();
                    if (c.style.has("grow")) g = number(c, "grow", g);
                    weight[i] = Math.max(0.0001f, g);
                    totalWeight += weight[i];
                }
            }
            if (s.kind() != Size.Kind.FILL) {
                main[i] = clamp(c, horiz, main[i], mainAvail);
                grow[i] = Math.max(0, number(c, "grow", 0));
                shrink[i] = Math.max(0, number(c, "flex-shrink", 0));
                totalGrow += grow[i];
                totalShrink += shrink[i] * main[i];
            }
            used += main[i] + mm;
        }
        int free = mainAvail - used;
        boolean contentSized = b.style.size(mainKey, Size.AUTO).kind() == Size.Kind.AUTO;
        if (totalWeight > 0 && contentSized) {
            free = Math.max(0, free);
            fillWithFloors(items, horiz, main, weight, free, mainAvail);
            free = 0;
        } else if (totalWeight > 0) {
            free = Math.max(0, free);
            int given = 0, lastFill = -1;
            for (int i = 0; i < n; i++) if (weight[i] > 0) lastFill = i;
            for (int i = 0; i < n; i++) {
                if (weight[i] <= 0) continue;
                int share = i == lastFill ? free - given : Math.round(free * weight[i] / totalWeight);
                main[i] = clamp(items.get(i), horiz, Math.max(0, share), mainAvail);
                given += main[i];
            }
            free = 0;
        } else if (free > 0 && totalGrow > 0) {
            int left = free;
            for (int i = 0; i < n; i++) {
                if (grow[i] <= 0) continue;
                int extra = Math.round(free * grow[i] / totalGrow);
                int before = main[i];
                main[i] = clamp(items.get(i), horiz, before + Math.min(extra, left), mainAvail);
                left -= main[i] - before;
            }
            free = Math.max(0, left);
        } else if (free < 0 && totalShrink > 0) {
            int overflow = -free;
            for (int i = 0; i < n; i++) {
                if (shrink[i] <= 0) continue;
                int dec = Math.round(overflow * shrink[i] * main[i] / totalShrink);
                int before = main[i];
                main[i] = clamp(items.get(i), horiz, Math.max(0, before - dec), mainAvail);
                free += before - main[i];
            }
            free = Math.max(0, free);
        } else {
            free = Math.max(0, free);
        }

        String justify = norm(b.style.get("justify", "start"));
        if (reversed(b)) justify = justify.equals("start") ? "end" : justify.equals("end") ? "start" : justify;   // 시작/끝이 뒤바뀐다
        int cursor = 0, betweenExtra = 0, autoShare = 0;
        if (autoMainCount > 0 && free > 0) {
            autoShare = free / autoMainCount;                 // auto 여백이 남는 공간을 나눠 가진다
        } else {
            switch (justify) {
                case "center" -> cursor = free / 2;
                case "end" -> cursor = free;
                case "space-between" -> {
                    if (n > 1) betweenExtra = free / (n - 1);
                }
                case "space-around" -> {
                    betweenExtra = free / n;
                    cursor = betweenExtra / 2;
                }
                case "space-evenly" -> {
                    betweenExtra = free / (n + 1);
                    cursor = betweenExtra;
                }
                default -> { }
            }
        }
        String align = norm(b.style.get("align", "start"));
        for (int i = 0; i < n; i++) {
            LayoutBox c = items.get(i);
            Insets m = margin(c);
            boolean[] au = autos[i];
            int mLead = horiz ? m.left() : m.top(), mTrail = horiz ? m.right() : m.bottom();
            if (au != null) {
                if (horiz ? au[3] : au[0]) mLead += autoShare;
                if (horiz ? au[1] : au[2]) mTrail += autoShare;
            }
            int mCrossLead = horiz ? m.top() : m.left(), mCrossTrail = horiz ? m.bottom() : m.right();
            boolean autoCrossLead = au != null && (horiz ? au[0] : au[3]);
            boolean autoCrossTrail = au != null && (horiz ? au[2] : au[1]);
            String a = norm(c.style.get("align-self", align));

            Size cs = c.style.size(crossKey, Size.AUTO);
            int crossSize = switch (cs.kind()) {
                case PX -> Math.round(cs.value()) + adj(c, !horiz);
                case PERCENT -> Math.round(cs.percentOf(crossAvail)) + adj(c, !horiz);
                case FILL -> Math.max(0, crossAvail - mCrossLead - mCrossTrail);
                case AUTO -> a.equals("stretch") && !autoCrossLead && !autoCrossTrail
                        ? Math.max(0, crossAvail - mCrossLead - mCrossTrail)
                        : (horiz ? prefHFor(c, main[i]) : wrapCap(c, prefW(c), crossAvail - mCrossLead - mCrossTrail));
            };
            double ar = ratio(c);
            if (ar > 0 && cs.kind() == Size.Kind.AUTO) {
                crossSize = (int) Math.round(horiz ? main[i] / ar : main[i] * ar);
            }
            crossSize = clamp(c, !horiz, crossSize, crossAvail);
            int crossOuter = crossSize + mCrossLead + mCrossTrail;
            int crossFree = crossAvail - crossOuter;
            int crossPos;
            if (autoCrossLead && autoCrossTrail) crossPos = crossFree / 2;
            else if (autoCrossLead) crossPos = crossFree;
            else if (autoCrossTrail) crossPos = 0;
            else crossPos = switch (a) {
                case "center" -> crossFree / 2;
                case "end" -> crossFree;
                default -> 0;
            };
            int mainPos = cursor + mLead;
            int px = horiz ? cx + mainPos : cx + crossPos + mCrossLead;
            int py = horiz ? cy + crossPos + mCrossLead : cy + mainPos;
            place(c, px, py, horiz ? main[i] : crossSize, horiz ? crossSize : main[i]);
            cursor += mLead + main[i] + mTrail + gap + betweenExtra;
        }
    }

    private void stack(LayoutBox b, int cx, int cy, int cw, int ch) {
        for (LayoutBox c : visibleChildren(b)) {
            Insets m = margin(c);
            int w = clamp(c, true, resolve(c.style.size("width", Size.AUTO), cw - m.horizontal(), prefW(c), adj(c, true)), cw - m.horizontal());
            w = wrapCap(c, w, cw - m.horizontal());
            int h = clamp(c, false, resolve(c.style.size("height", Size.AUTO), ch - m.vertical(), prefHFor(c, w), adj(c, false)), ch - m.vertical());
            double ar = ratio(c);
            if (ar > 0) {
                boolean wAuto = c.style.size("width", Size.AUTO).kind() == Size.Kind.AUTO;
                boolean hAuto = c.style.size("height", Size.AUTO).kind() == Size.Kind.AUTO;
                if (hAuto && !wAuto) h = clamp(c, false, (int) Math.round(w / ar), ch - m.vertical());
                else if (wAuto && !hAuto) w = clamp(c, true, (int) Math.round(h * ar), cw - m.horizontal());
            }
            int[] base = anchorPosition(cx, cy, cw, ch, m, c.style.get("anchor", "top-left"), w, h);
            place(c, base[0] + c.style.integer("x", 0), base[1] + c.style.integer("y", 0), w, h);
        }
    }

    /**
     * anchor 로 정해지는 자식의 왼쪽 위 좌표(x/y 오프셋을 더하기 전). 부모 안쪽 영역 (cx,cy,cw,ch) 기준.
     * 에디터가 드래그 결과를 x/y 오프셋으로 되돌릴 때 같은 공식을 쓰도록 공개한다.
     */
    public static int[] anchorPosition(int cx, int cy, int cw, int ch, Insets m, String anchor, int w, int h) {
        String a = anchor == null ? "top-left" : anchor.toLowerCase();
        boolean left = a.contains("left"), right = a.contains("right");
        boolean top = a.contains("top"), bottom = a.contains("bottom");
        // 가로 가운데는 게임의 가운데 정렬(drawCenteredString, 버튼 글자)과 같은 반올림: 가운데 - 폭/2. 홀수 폭이 1px 어긋나지 않게
        int px = left ? cx + m.left() : right ? cx + cw - w - m.right() : cx + cw / 2 - w / 2;
        int py = top ? cy + m.top() : bottom ? cy + ch - h - m.bottom() : cy + (ch - h) / 2;
        return new int[] {px, py};
    }

    private static int resolve(Size s, int avail, int auto, int adj) {
        return switch (s.kind()) {
            case PX -> Math.round(s.value()) + adj;
            case PERCENT -> Math.round(s.percentOf(avail)) + adj;
            case FILL -> Math.max(0, avail);
            case AUTO -> auto;
        };
    }
}
