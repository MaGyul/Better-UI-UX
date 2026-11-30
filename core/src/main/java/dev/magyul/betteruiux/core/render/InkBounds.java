package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.LayoutEngine;
import dev.magyul.betteruiux.core.layout.StyleMap;
import dev.magyul.betteruiux.core.layout.TextStyle;
import java.util.List;
import java.util.function.Function;

/**
 * 잉크 경계: 상자(와 그 자손)가 실제로 칠할 수 있는 가장 큰 사각형. 그림자·아웃라인·넘치는 글자처럼 상자 밖으로 나가는 것을 포함한다.
 * {@link UiPainter} 가 이 사각형이 보이는 영역(화면, 클립)과 겹치지 않는 가지를 스타일 계산 전에 건너뛰는 데 쓴다.
 *
 * <p>원칙은 "확실할 때만 건너뛴다"이다. 그릴 때 모양이 달라질 수 있는 상자(변환, 상태 규칙이 그림자를 바꿈, 전환·애니메이션,
 * 어디든 그릴 수 있는 위젯, 화면 전체를 어둡게 하는 dialog)는 {@link LayoutBox#inkUnbounded} 로 표시하고 건너뛰지 않는다.
 */
public final class InkBounds {
    private InkBounds() {}

    /** 그릴 때 값이 달라지면 칠하는 영역이 달라지는 속성. */
    private static final String[] INK_KEYS = {
        "translate-x", "translate-y", "scale", "rotate", "transform", "translate", "transform-origin", "box-shadow", "outline-width",
        "outline-offset", "outline-style", "overflow", "border-image-outset", "filter"};
    private static final String[] TRANSFORM_KEYS = {"translate-x", "translate-y", "scale", "rotate", "transform", "translate", "transform-origin"};

    /** 레이아웃이 끝난 트리 전체의 잉크 경계를 아래에서 위로 계산한다. */
    public static void compute(LayoutBox root, TextMetrics text, Function<String, String> interpolator) {
        if (root != null) subtree(root, text, interpolator);
    }

    private static void subtree(LayoutBox b, TextMetrics text, Function<String, String> interpolator) {
        boolean unbounded = dynamic(b);
        int[] ink = self(b, b.style, null, text, interpolator);
        boolean clips = clips(b.style, b.tag());
        boolean childUnbounded = false;
        int cx0 = Integer.MAX_VALUE, cy0 = Integer.MAX_VALUE, cx1 = Integer.MIN_VALUE, cy1 = Integer.MIN_VALUE;
        for (LayoutBox c : b.children) {
            subtree(c, text, interpolator);
            if (!c.visible()) continue;
            if (c.inkUnbounded) {
                childUnbounded = true;
                continue;
            }
            cx0 = Math.min(cx0, c.inkX0);
            cy0 = Math.min(cy0, c.inkY0);
            cx1 = Math.max(cx1, c.inkX1);
            cy1 = Math.max(cy1, c.inkY1);
        }
        if (clips) {                                   // 자식은 이 상자 밖으로 못 나간다(경계를 알 수 없는 자식도 마찬가지)
            if (childUnbounded || cx0 < cx1) union(ink, b.x, b.y, b.x + b.w, b.y + b.h);
        } else {
            if (childUnbounded) unbounded = true;
            if (cx0 < cx1 && cy0 < cy1) union(ink, cx0, cy0, cx1, cy1);
        }
        b.inkX0 = ink[0];
        b.inkY0 = ink[1];
        b.inkX1 = ink[2];
        b.inkY1 = ink[3];
        b.inkUnbounded = unbounded;
    }

    /** 이 상자가 자식을 자기 사각형으로 자르는가(그리기와 컨테이너 슬롯의 보임 검사가 같이 쓴다, screen-replace-plan 5.4). */
    public static boolean clips(StyleMap s, String tag) {
        String o = s.get("overflow");                                                // clip 도 hidden 처럼 자른다(이 엔진에는 스크롤 상자가 따로 있다, 3.2-overflow)
        return o != null && (o.trim().equalsIgnoreCase("hidden") || o.trim().equalsIgnoreCase("clip")) || tag.equals("scroll") || tag.equals("list"); }

    /** 그릴 때 칠하는 영역이 레이아웃 때와 달라질 수 있는 상자인가. */
    private static boolean dynamic(LayoutBox b) {
        if (UiPainter.modalDialog(b)) return true;                                  // 화면 전체를 어둡게 칠한다(모달일 때만, D16)
        if (b.widget != null && b.widget.paintOutset() < 0) return true;
        StyleMap s = b.style;
        if (s.has("transition") || s.has("animation")) return true;
        for (String k : TRANSFORM_KEYS) if (s.has(k)) return true;
        for (LayoutBox.DynRule r : b.dynRules) {
            if (touchesInk(r.normal()) || touchesInk(r.important())) return true;
        }
        return false;
    }

    private static boolean touchesInk(StyleMap m) {
        if (m.has("transition") || m.has("animation")) return true;
        for (String k : INK_KEYS) if (m.has(k)) return true;
        return false;
    }

    /**
     * 상자 하나가(자식 제외) 스타일 {@code s} 로 칠하는 영역 {x0, y0, x1, y1}(변환 적용 전 좌표).
     *
     * @param shadows 이미 해석한 {@code box-shadow}(null 이면 여기서 해석)
     */
    static int[] self(LayoutBox b, StyleMap s, List<BoxPainter.Shadow> shadows, TextMetrics text, Function<String, String> interpolator) {
        int[] r = {b.x, b.y, b.x + b.w, b.y + b.h};
        String tag = b.tag();
        if (tag.equals("button")) grow(r, b, 1);                                    // 포커스 표시
        if (tag.equals("item")) grow(r, b, 2);                                      // 개수 글자
        if (b.widget != null) grow(r, b, Math.max(0, b.widget.paintOutset()));
        if (shadows == null) {
            String v = s.get("box-shadow");
            shadows = v == null ? List.of() : BoxPainter.parseShadows(v);
        }
        String filter = s.get("filter");
        if (filter != null && filter.contains("drop-shadow")) {
            List<BoxPainter.Shadow> all = new java.util.ArrayList<>(shadows);
            all.addAll(Filter.parse(filter).shadows());
            shadows = all;
        }
        for (BoxPainter.Shadow sh : shadows) {
            if (sh.inset()) continue;
            int e = Math.max(0, sh.spread()) + Math.max(0, sh.blur());
            union(r, b.x + sh.ox() - e, b.y + sh.oy() - e, b.x + b.w + sh.ox() + e, b.y + b.h + sh.oy() + e);
        }
        int outlineW = "none".equalsIgnoreCase(s.get("outline-style", "")) ? 0 : Math.max(0, s.integer("outline-width", 0));
        if (outlineW > 0) grow(r, b, Math.max(0, s.integer("outline-offset", 0) + outlineW));
        String outset = s.get("border-image-outset");
        if (outset != null) {                                           // 이미지 테두리가 상자 밖으로 나가는 만큼(가장 큰 값으로 넉넉하게)
            int max = 0;
            for (String tok : dev.magyul.betteruiux.core.style.CssMath.tokens(outset)) {
                try {
                    max = Math.max(max, Math.round(Float.parseFloat(tok.toLowerCase().replace("px", ""))));
                } catch (NumberFormatException e) {
                    max = Math.max(max, 64);
                }
            }
            grow(r, b, max);
        }
        if (tag.equals("label") || tag.equals("button")) textInk(r, b, s, text, interpolator);
        return r;
    }

    /** 글자는 상자보다 넓거나 높을 수 있다(고정 폭 + 줄바꿈 없음 등). 정렬과 무관하게 양쪽으로 넘칠 수 있는 만큼 넓힌다. */
    private static void textInk(int[] r, LayoutBox b, StyleMap s, TextMetrics text, Function<String, String> interpolator) {
        String t = interpolator.apply(LayoutEngine.displayText(b));
        if (t == null || t.isEmpty()) return;
        TextStyle ts = TextStyle.of(s, text);
        List<String> lines = ts.lines(t, ts.wraps() ? TextStyle.availableWidth(s, b.tag(), b.w) : 0);
        int w = 0;
        for (String line : lines) w = Math.max(w, ts.width(line));
        int h = lines.size() * ts.lineHeight();
        int pad = 2 * (int) Math.ceil(ts.scale()) + 2;                              // 글자 그림자, 밑줄, 기울임
        int overW = Math.max(0, w - b.w) + pad, overH = Math.max(0, h - b.h) + pad;
        union(r, b.x - overW, b.y - overH, b.x + b.w + overW, b.y + b.h + overH);
    }

    private static void grow(int[] r, LayoutBox b, int d) {
        if (d > 0) union(r, b.x - d, b.y - d, b.x + b.w + d, b.y + b.h + d);
    }

    private static void union(int[] r, int x0, int y0, int x1, int y1) {
        r[0] = Math.min(r[0], x0);
        r[1] = Math.min(r[1], y0);
        r[2] = Math.max(r[2], x1);
        r[3] = Math.max(r[3], y1);
    }
}
