package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.layout.Colors;
import dev.magyul.betteruiux.core.layout.Insets;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.LayoutEngine;
import dev.magyul.betteruiux.core.layout.StyleMap;
import dev.magyul.betteruiux.core.layout.TextStyle;
import java.util.List;
import java.util.function.Function;

/** 레이아웃 결과를 {@link UiGfx} 명령으로 그린다. 입력/시간 상태는 {@link PaintState} 로 받는다. */
public final class UiPainter {
    /** 호버/눌림/마우스/시간 상태 조회. 상태 없는 정적 렌더는 {@link #NONE}. */
    public interface PaintState extends dev.magyul.betteruiux.core.style.Selector.DynState {
        PaintState NONE = new PaintState() { };

        /** 요소 단위 상태(선택자의 :hover/:active/:focus 판정에도 쓰인다). */
        @Override default boolean hovered(dev.magyul.betteruiux.core.xml.UiNode n) { return false; }

        @Override default boolean pressed(dev.magyul.betteruiux.core.xml.UiNode n) { return false; }

        /** 키보드 포커스가 있는 요소(Tab 으로 고른 버튼 등). */
        @Override default boolean focused(dev.magyul.betteruiux.core.xml.UiNode n) { return false; }

        default boolean hovered(LayoutBox b) { return hovered(b.node); }

        default boolean pressed(LayoutBox b) { return pressed(b.node); }

        default boolean focused(LayoutBox b) { return focused(b.node); }

        /** 이 박스를 그릴 때 쓸 스타일(호버/눌림/포커스 규칙 반영, 전환·애니메이션 적용 전). */
        default StyleMap style(LayoutBox b) { return b.effective(this); }

        default int mouseX() { return -1; }

        default int mouseY() { return -1; }

        default long nowMillis() { return 0; }

        /** 커스텀 위젯에 넘길 요소 핸들(문서가 없으면 null). */
        default UiElement element(LayoutBox b) { return null; }

        /**
         * 이 상자(또는 자손)가 지금 스타일시트에 없는 방식으로 움직이는 중인가(스크립트/Java 로 시작한 애니메이션).
         * true 면 레이아웃 때 구한 잉크 경계를 믿지 않고 화면 밖 판정으로 건너뛰지 않는다.
         */
        default boolean inkDynamic(LayoutBox b) { return false; }
    }

    /** 마지막 {@link #paint} 한 번의 통계(성능 측정·테스트용). */
    public static final class Stats {
        /** 스타일을 계산하고 그리기를 시도한 상자 수. */
        public int painted;
        /** 화면/클립 밖이라 자손까지 통째로 건너뛴 가지 수. */
        public int culledSubtrees;
        /** 자기 장식(배경·테두리·글자)만 건너뛴 상자 수(자식은 계속 그렸다). */
        public int culledSelf;
    }

    /** 보이는 영역(현재 변환 기준 좌표). 화면에서 시작해 클립을 만날 때마다 좁아지고, 변환을 만나면 역변환한 외접 사각형이 된다. */
    private record Cull(float x0, float y0, float x1, float y1) {
        boolean empty() { return x1 <= x0 || y1 <= y0; }

        boolean hits(int ax0, int ay0, int ax1, int ay1) { return ax0 < x1 && ax1 > x0 && ay0 < y1 && ay1 > y0; }

        Cull clip(int x, int y, int w, int h) {
            return new Cull(Math.max(x0, x), Math.max(y0, y), Math.min(x1, x + w), Math.min(y1, y + h));
        }

        /** {@link UiGfx#pushTransform} 과 같은 변환(이동 → origin 기준 회전 → 확대)을 거꾸로 적용한 영역의 외접 사각형. */
        Cull inverse(float tx, float ty, float scale, float rotateDeg, float ox, float oy) {
            if (scale == 0f) return new Cull(0, 0, 0, 0);                          // 점으로 줄어들어 아무것도 보이지 않는다
            double a = Math.toRadians(-rotateDeg), cos = Math.cos(a), sin = Math.sin(a);
            float nx0 = Float.MAX_VALUE, ny0 = Float.MAX_VALUE, nx1 = -Float.MAX_VALUE, ny1 = -Float.MAX_VALUE;
            float[][] corners = {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}};
            for (float[] c : corners) {
                double px = c[0] - tx - ox, py = c[1] - ty - oy;
                float qx = (float) ((px * cos - py * sin) / scale + ox), qy = (float) ((px * sin + py * cos) / scale + oy);
                nx0 = Math.min(nx0, qx);
                ny0 = Math.min(ny0, qy);
                nx1 = Math.max(nx1, qx);
                ny1 = Math.max(ny1, qy);
            }
            return new Cull(nx0 - 1, ny0 - 1, nx1 + 1, ny1 + 1);                    // 반올림 여유
        }
    }

    private final TextMetrics text;
    private final Function<String, String> interpolator;

    public UiPainter(TextMetrics text) { this(text, s -> s); }

    /** @param interpolator 텍스트의 {@code {이름}} 바인딩 치환 */
    public UiPainter(TextMetrics text, Function<String, String> interpolator) {
        this.text = text;
        this.interpolator = interpolator;
    }

    private Stats stats = new Stats();

    public Stats lastStats() { return stats; }

    /** 전부 그린다(보이는 영역을 모를 때). */
    public void paint(LayoutBox root, UiGfx g, PaintState state) {
        stats = new Stats();
        paintBox(root, g, state, 1f, null);
    }

    /**
     * 사각형 (x, y, w, h) 안에 보이는 것만 그린다: 잉크 경계({@link InkBounds})가 이 영역(과 도중의 클립)에 걸치지 않는 가지는
     * 스타일 계산 없이 건너뛴다. 좌표는 문서 좌표(바깥에서 변환을 걸었다면 그 변환 전 좌표)다.
     */
    public void paint(LayoutBox root, UiGfx g, PaintState state, int x, int y, int w, int h) {
        stats = new Stats();
        paintBox(root, g, state, 1f, new Cull(x, y, x + w, y + h));
    }

    private void paintBox(LayoutBox b, UiGfx g, PaintState state, float parentOpacity, Cull cull) {
        if (!b.visible()) return;
        if (cull != null && !b.inkUnbounded && !state.inkDynamic(b) && !cull.hits(b.inkX0, b.inkY0, b.inkX1, b.inkY1)) {
            stats.culledSubtrees++;
            return;
        }
        stats.painted++;
        boolean hovered = state.hovered(b), pressed = state.pressed(b);
        StyleMap s = state.style(b);

        // 불투명도는 자식에게 곱해서 전달한다(CSS 의 opacity 처럼 서브트리 전체가 함께 흐려진다).
        float opacity = parentOpacity * clamp01(number(s, "opacity", 1f));

        // transform: translate-x/translate-y/scale/rotate(도). 요소의 중심 기준이며 자식에게도 적용된다.
        float tx = number(s, "translate-x", 0f), ty = number(s, "translate-y", 0f);
        float scale = number(s, "scale", 1f), rotate = number(s, "rotate", 0f);
        boolean transformed = tx != 0f || ty != 0f || scale != 1f || rotate != 0f;
        if (transformed) {
            g.pushTransform(tx, ty, scale, rotate, b.x + b.w / 2f, b.y + b.h / 2f);
            if (cull != null) cull = cull.inverse(tx, ty, scale, rotate, b.x + b.w / 2f, b.y + b.h / 2f);
        }
        String shadow = s.get("box-shadow");
        List<BoxPainter.Shadow> shadows = shadow == null ? List.of() : BoxPainter.parseShadows(shadow);
        boolean button = b.tag().equals("button");

        // 자기 장식이 보이는가: 상자가 걸치면 그리고, 아니면 그림자·아웃라인·넘친 글자까지 따져 본다. 자식은 따로 판정한다.
        boolean selfVisible = true;
        if (cull != null && !b.tag().equals("dialog") && !(b.widget != null && b.widget.paintOutset() < 0)
                && !cull.hits(b.x, b.y, b.x + b.w, b.y + b.h)) {
            int[] ink = InkBounds.self(b, s, shadows, text, interpolator);
            selfVisible = cull.hits(ink[0], ink[1], ink[2], ink[3]);
            if (!selfVisible) stats.culledSelf++;
        }
        if (selfVisible) paintSelf(b, s, g, state, opacity, hovered, pressed, button, shadows);
        UiWidget.Frame frame = b.widget == null ? null : new UiWidget.Frame(
                state.mouseX(), state.mouseY(), hovered, state.nowMillis(), state.element(b));
        if (selfVisible && b.widget != null) b.widget.paint(g, b.x, b.y, b.w, b.h, frame);

        boolean clip = InkBounds.clips(s, b.tag());
        boolean clipVisible = cull == null || cull.hits(b.x, b.y, b.x + b.w, b.y + b.h);
        List<int[]> strips = null;
        if (clip && clipVisible) {
            BoxPainter.Radii radii = BoxPainter.radii(s, b.w, b.h);
            if (!radii.none()) {      // 둥근 상자의 자식 클립: 모서리 행 묶음마다 사각형 클립을 걸고 자식을 다시 그린다(BoxPainter.clipStrips)
                Insets cb = s.borderInsets(button ? 1 : 0);
                int iw = b.w - cb.horizontal(), ih = b.h - cb.vertical();
                if (iw > 0 && ih > 0) {
                    strips = BoxPainter.clipStrips(b.x + cb.left(), b.y + cb.top(), iw, ih,
                            radii.shrink(cb.top(), cb.right(), cb.bottom(), cb.left()).fit(iw, ih));
                }
            }
        }
        if (strips != null) {
            for (int[] st : strips) {
                Cull c = cull == null ? null : cull.clip(st[0], st[1], st[2], st[3]);
                if (c != null && c.empty()) continue;             // 이 띠는 보이지 않는다
                g.pushClip(st[0], st[1], st[2], st[3]);
                paintChildren(b, g, state, opacity, frame, c, selfVisible);
                g.popClip();
            }
        } else if (clip) {
            if (clipVisible) {                                     // 클립 영역이 통째로 안 보이면 자식도 안 보인다
                g.pushClip(b.x, b.y, b.w, b.h);
                paintChildren(b, g, state, opacity, frame, cull == null ? null : cull.clip(b.x, b.y, b.w, b.h), selfVisible);
                g.popClip();
            }
        } else {
            paintChildren(b, g, state, opacity, frame, cull, selfVisible);
        }

        if (transformed) g.popTransform();
    }

    /** 상자 자신의 장식: 그림자, 배경, 테두리, 아웃라인, 글자/이미지/아이템. */
    private void paintSelf(LayoutBox b, StyleMap s, UiGfx g, PaintState state, float opacity, boolean hovered, boolean pressed,
                           boolean button, List<BoxPainter.Shadow> shadows) {
        if (b.tag().equals("dialog")) {                      // 대화상자 뒤를 화면 전체에 걸쳐 어둡게
            LayoutBox r = b;
            while (r.parent != null) r = r.parent;
            fill(g, r.x, r.y, r.w, r.h, s.color("backdrop", 0x90000000), opacity);
        }
        // 버튼 기본색: 스타일시트/속성에 background 가 있으면 그것이 우선, 없으면 상태별 기본색
        int defaultBg = 0;
        if (button) {
            if (!b.enabled()) defaultBg = s.color("disabled-background", 0xFF333333);
            else if (pressed) defaultBg = s.color("pressed-background", 0xFF333333);
            else if (hovered) defaultBg = s.color("hover-background", 0xFF777777);
            else defaultBg = 0xFF555555;
        }
        BoxPainter.Radii radii = BoxPainter.radii(s, b.w, b.h);
        if (!shadows.isEmpty()) BoxPainter.shadows(g, b.x, b.y, b.w, b.h, radii, shadows, opacity);

        String bgValue = s.get("background"), bgImage = s.get("background-image");
        String gradientSrc = BoxPainter.isGradient(bgValue) ? bgValue : BoxPainter.isGradient(bgImage) ? bgImage : null;
        int bgColor = BoxPainter.isGradient(bgValue) ? 0 : s.color("background", defaultBg);
        BoxPainter.fillShape(g, b.x, b.y, b.w, b.h, radii, withOpacity(bgColor, opacity));
        if (gradientSrc != null) {
            BoxPainter.Gradient gr = BoxPainter.parseGradient(gradientSrc);
            if (gr != null) BoxPainter.gradient(g, b.x, b.y, b.w, b.h, radii, gr, opacity);
        }

        if (!shadows.isEmpty()) BoxPainter.insetShadows(g, b.x, b.y, b.w, b.h, radii, shadows, opacity);
        Insets bw = s.borderInsets(button ? 1 : 0);
        if ((bw.top() | bw.right() | bw.bottom() | bw.left()) > 0) {
            int bc = s.color("border-color", 0xFF000000);
            int[] colors = {
                withOpacity(s.color("border-top-color", bc), opacity), withOpacity(s.color("border-right-color", bc), opacity),
                withOpacity(s.color("border-bottom-color", bc), opacity), withOpacity(s.color("border-left-color", bc), opacity)};
            BoxPainter.ring(g, b.x, b.y, b.w, b.h, radii, bw, colors, s.get("border-style", "solid").toLowerCase());
        }
        int outlineW = "none".equalsIgnoreCase(s.get("outline-style", "")) ? 0 : Math.max(0, s.integer("outline-width", 0));
        if (outlineW > 0) {
            int off = s.integer("outline-offset", 0), grow = off + outlineW;
            int oc = withOpacity(s.color("outline-color", s.color("color", 0xFFFFFFFF)), opacity);
            BoxPainter.ring(g, b.x - grow, b.y - grow, b.w + 2 * grow, b.h + 2 * grow, radii.grow(grow),
                    new Insets(outlineW, outlineW, outlineW, outlineW), new int[] {oc, oc, oc, oc},
                    s.get("outline-style", "solid").toLowerCase());
        }

        if (button && state.focused(b)) {                    // Tab 으로 고른 버튼 표시
            int fc = 0xFFFFFF55;
            fill(g, b.x - 1, b.y - 1, b.w + 2, 1, fc, opacity);
            fill(g, b.x - 1, b.y + b.h, b.w + 2, 1, fc, opacity);
            fill(g, b.x - 1, b.y, 1, b.h, fc, opacity);
            fill(g, b.x + b.w, b.y, 1, b.h, fc, opacity);
        }
        switch (b.tag()) {
            case "label", "button" -> paintText(b, s, g, opacity, button && !b.enabled());
            case "image", "video" -> paintImage(b, s, g, opacity);
            case "item" -> {
                String item = s.get("item");
                if (item != null && !item.isBlank()) {
                    // 상자 크기에 맞춰 키우고 가운데에 놓는다(아이콘 기본 크기 16)
                    float iconScale = Math.max(0.1f, Math.min(b.w, b.h) / 16f);
                    boolean scaled = Math.abs(iconScale - 1f) > 0.01f;
                    if (scaled) g.pushTransform((b.w - 16 * iconScale) / 2f, (b.h - 16 * iconScale) / 2f, iconScale, 0f, b.x, b.y);
                    g.drawItem(item.trim(), b.x, b.y, Math.max(1, s.integer("count", 1)));
                    if (scaled) g.popTransform();
                }
            }
            default -> { }
        }
    }

    private void paintChildren(LayoutBox b, UiGfx g, PaintState state, float opacity, UiWidget.Frame frame, Cull cull, boolean over) {
        for (LayoutBox c : b.paintOrder()) paintBox(c, g, state, opacity, cull);
        if (over && b.widget != null) b.widget.paintOver(g, b.x, b.y, b.w, b.h, frame);
    }

    private void paintText(LayoutBox b, StyleMap s, UiGfx g, float opacity, boolean dim) {
        String t = interpolator.apply(LayoutEngine.displayText(b));
        if (t.isEmpty()) return;
        boolean button = b.tag().equals("button");
        int color = withOpacity(s.color("color", dim ? 0xFF888888 : 0xFFFFFFFF), opacity);
        boolean shadow = s.bool("shadow", true) && !"none".equalsIgnoreCase(s.get("text-shadow", ""));
        String align = s.get("text-align", button ? "center" : "left").toLowerCase();
        TextStyle ts = TextStyle.of(s, text);
        int availW = TextStyle.availableWidth(s, b.tag(), b.w);
        List<String> lines = ts.lines(t, ts.wraps() ? availW : 0);
        int lineH = ts.lineHeight();
        int totalH = lines.size() * lineH;
        String va = s.get("vertical-align", button ? "middle" : "top").toLowerCase();
        int y = switch (va) {
            case "middle", "center" -> b.y + (b.h - totalH) / 2;
            case "bottom" -> b.y + b.h - totalH;
            default -> b.y;
        };
        String deco = s.get("text-decoration", s.get("text-decoration-line", "none")).toLowerCase();
        for (String line : lines) {
            if (ts.ellipsis() && !ts.wraps()) line = ts.fit(line, b.w);
            int w = ts.width(line);
            int x = switch (align) {
                case "center" -> b.x + (b.w - w) / 2;
                case "right", "end" -> b.x + b.w - w;
                default -> b.x;
            };
            ts.draw(g, line, x, y, color, shadow);
            if (!line.isEmpty() && !deco.equals("none")) {
                int th = ts.thickness();
                if (deco.contains("underline")) BoxPainter.rect(g, x, y + ts.underlineOffset(), w, th, color);
                if (deco.contains("line-through")) BoxPainter.rect(g, x, y + ts.strikeOffset(), w, th, color);
                if (deco.contains("overline")) BoxPainter.rect(g, x, y, w, th, color);
            }
            y += lineH;
        }
    }

    private void paintImage(LayoutBox b, StyleMap s, UiGfx g, float opacity) {
        String src = s.get("src");
        if (src == null || src.isBlank()) return;
        float u = 0, v = 0;
        int rw = b.w, rh = b.h, tw = b.w, th = b.h;
        int[] uv = ints(s.get("uv"), 4);
        if (uv != null) {
            u = uv[0];
            v = uv[1];
            rw = uv[2];
            rh = uv[3];
        }
        int[] tex = ints(s.get("tex"), 2);
        if (tex != null) {
            tw = tex[0];
            th = tex[1];
        }
        int tint = withOpacity(s.color("tint", 0xFFFFFFFF), opacity);
        Insets bw = s.borderInsets(0);                                      // 테두리 안쪽에만 그린다
        int ix = b.x + bw.left(), iy = b.y + bw.top(), iw = b.w - bw.horizontal(), ih = b.h - bw.vertical();
        if (iw <= 0 || ih <= 0) return;
        BoxPainter.Radii r = BoxPainter.radii(s, b.w, b.h).shrink(bw.top(), bw.right(), bw.bottom(), bw.left()).fit(iw, ih);
        if (r.none()) {
            g.drawTexture(src, ix, iy, iw, ih, u, v, rw, rh, tw, th, tint);
            return;
        }
        boolean whole = uv == null && tex == null;               // 일부 영역(uv)을 쓰지 않는 이미지는 셰이더로 한 번에 둥글게 잘라 그린다
        if (whole && g.drawRoundTexture(src, ix, iy, iw, ih, r.tl(), r.tr(), r.br(), r.bl(), tint)) return;
        // 둥근 모서리: 이미지를 같은 모양의 행 묶음으로 잘라 그린다(모서리 행만 따로, 가운데는 한 번). 원본 영역도 같은 비율로 자른다.
        int[][] sp = BoxPainter.spans(iw, ih, r);
        float sx = rw / (float) iw, sy = rh / (float) ih;
        int start = 0;
        for (int i = 1; i <= ih; i++) {
            if (i == ih || sp[0][i] != sp[0][start] || sp[1][i] != sp[1][start]) {
                int l = sp[0][start], rr = sp[1][start], w = iw - l - rr, h = i - start;
                if (w > 0 && h > 0) {
                    g.drawTexture(src, ix + l, iy + start, w, h, u + l * sx, v + start * sy,
                            Math.max(1, Math.round(w * sx)), Math.max(1, Math.round(h * sy)), tw, th, tint);
                }
                start = i;
            }
        }
    }

    private static float number(StyleMap s, String key, float def) {
        String v = s.get(key);
        if (v == null) return def;
        try {
            return Float.parseFloat(v.trim().replace("px", "").replace("deg", ""));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static float clamp01(float v) { return Math.max(0f, Math.min(1f, v)); }

    private static int[] ints(String s, int n) {
        if (s == null) return null;
        String[] p = s.trim().split("[\\s,]+");
        if (p.length != n) return null;
        int[] r = new int[n];
        try {
            for (int i = 0; i < n; i++) r[i] = Math.round(Float.parseFloat(p[i]));
        } catch (NumberFormatException e) {
            return null;
        }
        return r;
    }

    private static void fill(UiGfx g, int x, int y, int w, int h, int argb, float opacity) {
        int c = withOpacity(argb, opacity);
        if ((c >>> 24) == 0 || w <= 0 || h <= 0) return;
        g.fillRect(x, y, w, h, c);
    }

    private static int withOpacity(int argb, float opacity) {
        if (opacity >= 1f) return argb;
        int a = Math.round((argb >>> 24) * opacity);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** 색상 파서 공개용(에디터 등). */
    public static int parseColor(String s, int def) { return Colors.parse(s, def); }
}
