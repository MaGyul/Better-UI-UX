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
        /** 나중에 그려지는 불투명 상자에 완전히 가려져 자손까지 건너뛴 가지 수. */
        public int occludedSubtrees;
        /** 가려져서 자기 장식만 건너뛴 상자 수. */
        public int occludedSelf;
        /** 이번 프레임에 쓴 가리개(불투명한 큰 상자) 수. */
        public int occluders;
    }

    /** 가리개: {@code seq} 번째로 그려지는 상자가 완전히 불투명하게 칠하는 화면 사각형. */
    private record Occluder(int seq, int x0, int y0, int x1, int y1) {
        long area() { return (long) (x1 - x0) * (y1 - y0); }
    }

    /** 한 프레임에 쓰는 가리개 수의 상한(상자마다 이만큼 비교한다). */
    static final int MAX_OCCLUDERS = 16;

    /** 보이는 영역(현재 변환 기준 좌표). 화면에서 시작해 클립을 만날 때마다 좁아지고, 변환을 만나면 역변환한 외접 사각형이 된다. */
    private record Cull(float x0, float y0, float x1, float y1) {
        boolean empty() { return x1 <= x0 || y1 <= y0; }

        boolean hits(int ax0, int ay0, int ax1, int ay1) { return ax0 < x1 && ax1 > x0 && ay0 < y1 && ay1 > y0; }

        Cull clip(int x, int y, int w, int h) {
            return new Cull(Math.max(x0, x), Math.max(y0, y), Math.min(x1, x + w), Math.min(y1, y + h));
        }

        /** 변환 {@code m} 안쪽 좌표로 본 영역: 역변환한 모양의 외접 사각형. */
        Cull inverse(dev.magyul.betteruiux.core.layout.Affine m) {
            dev.magyul.betteruiux.core.layout.Affine inv = m.inverse();
            if (inv == null) return new Cull(0, 0, 0, 0);                          // 넓이가 0 으로 줄어들어 아무것도 보이지 않는다
            double[] r = inv.bounds(x0, y0, x1 - x0, y1 - y0);
            return new Cull((float) r[0] - 1, (float) r[1] - 1, (float) r[2] + 1, (float) r[3] + 1);   // 반올림 여유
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

    private Function<String, int[]> textureSizer = src -> null;

    /**
     * 텍스처(파일 이미지, 게임 텍스처)의 원래 크기 {w, h} 를 알려 주는 함수(모르거나 아직 불러오는 중이면 null).
     * 배경 이미지({@code background-size}, 타일), {@code object-fit}, {@code border-image} 가 쓴다.
     */
    public void setTextureSizer(Function<String, int[]> sizer) { this.textureSizer = sizer == null ? src -> null : sizer; }

    /** {@code <video>} 요소를 그릴 텍스처 이름(요소별 재생기). null 이면 src 그대로. */
    private java.util.function.BiFunction<dev.magyul.betteruiux.core.xml.UiNode, String, String> mediaTexture;

    public void setMediaTexture(java.util.function.BiFunction<dev.magyul.betteruiux.core.xml.UiNode, String, String> f) { this.mediaTexture = f; }

    /** {@code <video poster>} 를 언제 보일지 정하는 재생 상태(없으면 poster 를 늘 보인다). */
    private Function<dev.magyul.betteruiux.core.xml.UiNode, dev.magyul.betteruiux.core.doc.UiDocument.MediaState> mediaState = n -> null;

    public void setMediaState(Function<dev.magyul.betteruiux.core.xml.UiNode, dev.magyul.betteruiux.core.doc.UiDocument.MediaState> f) {
        this.mediaState = f == null ? n -> null : f;
    }

    /** 요소 속성에 적힌 자산 주소({@code <video poster>})를 문서 위치 기준으로 푸는 함수({@link dev.magyul.betteruiux.core.doc.UiDocument#assetUrl}). */
    private java.util.function.UnaryOperator<String> assetUrl = s -> s;

    public void setAssetUrl(java.util.function.UnaryOperator<String> f) { this.assetUrl = f == null ? s -> s : f; }

    /** 본 패스({@link #paint})가 건너뛰는 상자들(동일성 집합). 호스트가 다른 층에 {@link #paintLayer} 로 따로 그린다. */
    private java.util.Set<LayoutBox> deferred = java.util.Set.of();

    /**
     * 본 패스에서 건너뛸 상자들을 정한다(그 자손도 함께). 컨테이너 화면은 열린 popover 를 바닐라 아이템 위의 층에 그린다
     * (screen-replace-plan 5.5). 가리개 찾기에서도 빠진다: 그 상자는 이 패스에 그려지지 않는다.
     */
    public void setDeferred(java.util.Set<LayoutBox> boxes) {
        this.deferred = boxes == null ? java.util.Set.of() : boxes;
        deferredPath.clear();
        for (LayoutBox b : deferred) {
            for (LayoutBox p = b.parent; p != null && deferredPath.add(p); p = p.parent) { }
        }
    }

    /** 미룬 상자들의 조상(미룬 상자 자신은 빼고). 덮개 층({@link #paintLayer})이 뿌리에서 미룬 상자까지 내려가는 길이다. */
    private final java.util.Set<LayoutBox> deferredPath = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** 지금 그리는 층: 0 은 본 패스, 1 은 덮개 층에서 조상을 지나는 중(조상은 그리지 않는다), 2 는 덮개 층의 미룬 상자 안(그대로 그린다). */
    private int layer;

    /**
     * {@link #setDeferred} 로 본 패스에서 뺀 상자들을 그린다(덮개 층). 뿌리에서 그 상자까지 내려가며 조상의 변환·불투명도·필터·잘라내기는
     * 본 패스처럼 걸고(그 프레임에 본 패스가 쓴 그리기 스타일로: 애니메이션을 두 번 진행시키지 않는다) 조상 자신과 다른 가지는 다시 그리지 않는다.
     * 그래서 덮개가 본 패스에서와 같은 자리·모양으로 그려지고 클릭 판정(조상의 paintMatrix)과도 맞는다. 컬링·가림 판정은 하지 않는다.
     */
    public void paintLayer(LayoutBox root, UiGfx g, PaintState state) {
        if (deferred.isEmpty()) return;
        layer = 1;
        try {
            paintBox(root, g, state, 1f, null, false);
        } finally {
            layer = 0;
        }
    }

    /** 전부 그린다(보이는 영역을 모를 때). */
    public void paint(LayoutBox root, UiGfx g, PaintState state) {
        stats = new Stats();
        paintBox(root, g, state, 1f, null, false);
    }

    /**
     * 사각형 (x, y, w, h) 안에 보이는 것만 그린다: 잉크 경계({@link InkBounds})가 이 영역(과 도중의 클립)에 걸치지 않는 가지는
     * 스타일 계산 없이 건너뛴다. 좌표는 문서 좌표(바깥에서 변환을 걸었다면 그 변환 전 좌표)다.
     */
    public void paint(LayoutBox root, UiGfx g, PaintState state, int x, int y, int w, int h) {
        stats = new Stats();
        findOccluders(root, state, x, y, w, h);
        try {
            paintBox(root, g, state, 1f, new Cull(x, y, x + w, y + h), !occluders.isEmpty());
        } finally {
            occluders.clear();
            frameStyles.clear();
        }
    }

    // ---- 가림(occlusion): 나중에 그려지는 불투명 상자에 완전히 덮이는 것은 그리지 않는다 ----

    private final List<Occluder> occluders = new java.util.ArrayList<>();
    /** 가리개를 찾느라 미리 계산한 그리기 스타일(같은 프레임의 본 패스가 다시 쓴다: 애니메이션을 두 번 진행시키지 않게). */
    private final java.util.Map<LayoutBox, StyleMap> frameStyles = new java.util.IdentityHashMap<>();
    private int stamp, seqCounter;
    private long minOccluderArea;

    private StyleMap styleOf(LayoutBox b, PaintState state) {
        if (!frameStyles.isEmpty()) {
            StyleMap s = frameStyles.get(b);
            if (s != null) return s;
        }
        return state.style(b);
    }

    /** 그리기 순서 번호를 매기면서 가리개(불투명한 단색 배경을 가진 큰 상자)를 모은다. */
    private void findOccluders(LayoutBox root, PaintState state, int x, int y, int w, int h) {
        stamp++;
        seqCounter = 0;
        minOccluderArea = Math.max(1L, (long) w * h / 20);                         // 보이는 영역의 5% 이상만
        scan(root, state, x, y, x + w, y + h, true);
        if (occluders.size() > MAX_OCCLUDERS) {
            occluders.sort((p, q) -> Long.compare(q.area(), p.area()));
            occluders.subList(MAX_OCCLUDERS, occluders.size()).clear();
        }
        stats.occluders = occluders.size();
    }

    private void scan(LayoutBox b, PaintState state, int cx0, int cy0, int cx1, int cy1, boolean canOcclude) {
        if (!b.visible()) return;
        if (!b.inkUnbounded && !state.inkDynamic(b) && !(b.inkX0 < cx1 && b.inkX1 > cx0 && b.inkY0 < cy1 && b.inkY1 > cy0)) return;
        b.paintStamp = stamp;
        b.paintSeq = seqCounter++;
        if (canOcclude && (hasTransformKey(b.style) || state.inkDynamic(b))) canOcclude = false;
        if (canOcclude) {
            for (LayoutBox.DynRule r : b.dynRules) {                               // 상태에 따라 클립이 생기면 가리개 크기를 믿을 수 없다
                if (r.normal().has("overflow") || r.important().has("overflow") || r.normal().has("clip-path") || r.important().has("clip-path")) canOcclude = false;
            }
        }
        if (canOcclude) addOccluder(b, state, cx0, cy0, cx1, cy1);
        if (b.style.has("clip-path")) canOcclude = false;   // 잘린 모양 안쪽은 사각형보다 작다 → 그 안에서는 가리개를 만들지 않는다
        if (InkBounds.clips(b.style, b.tag())) {
            cx0 = Math.max(cx0, b.x);
            cy0 = Math.max(cy0, b.y);
            cx1 = Math.min(cx1, b.x + b.w);
            cy1 = Math.min(cy1, b.y + b.h);
            // 둥근 클립이나 움직이는 클립 안쪽은 실제로 칠해지는 영역이 사각형보다 작을 수 있다 → 그 안에서는 가리개를 만들지 않는다
            if (canOcclude && (!b.dynRules.isEmpty() || b.style.has("transition") || b.style.has("animation")
                    || !BoxPainter.radii(b.style, b.w, b.h).none())) canOcclude = false;
        }
        for (LayoutBox c : b.paintOrder()) {
            if (!deferred.isEmpty() && deferred.contains(c)) continue;                // 이 패스에 그려지지 않는다(가리개도 아니다)
            scan(c, state, cx0, cy0, cx1, cy1, canOcclude);
        }
        b.paintEndSeq = seqCounter - 1;
    }

    /** 상자 모양으로 칠하는 배경이 있는가(drop-shadow 를 상자 모양 그림자로 그려도 어색하지 않은 경우). */
    private static boolean paintsBackground(StyleMap s, boolean button) {
        String bg = s.get("background");
        if (bg == null) return button || s.has("background-image");
        return BoxPainter.isGradient(bg) || (s.color("background", 0) >>> 24) != 0 || s.has("background-image");
    }

    /**
     * 상자가 자기 자리를 칠하는가: 배경(색·그라디언트·그림), 버튼, 글·그림·아이템 태그, 위젯(자식을 담는 틀인 스크롤·목록·탭은 배경이 있을 때만), 대화상자.
     * 테두리·그림자만 있거나 아무것도 칠하지 않는 배치용 상자는 아래가 그대로 보인다. 컨테이너 화면이 칸을 덮는 상자를 고를 때 쓴다(screen-replace-plan 5.4).
     */
    public static boolean paintsContent(LayoutBox b, StyleMap s) {
        if (hidden(s)) return false;
        if (b.synthetic) {                                                         // ::before/::after: 빈(공백뿐인) content 는 배경이 있을 때만 칠한다
            String text = b.node.attributes().get("text");
            return paintsBackground(s, false) || (text != null && !text.isBlank());
        }
        switch (b.tag()) {
            case "button", "label", "image", "video", "icon", "item" -> { return true; }
            case "dialog" -> { return modalDialog(b) || paintsBackground(s, false); }
            case "scroll", "list", "tabs" -> { return paintsBackground(s, false); }
            default -> { return b.widget != null || paintsBackground(s, false); }
        }
    }

    private static boolean hidden(StyleMap s) {
        String v = s.get("visibility");
        return v != null && (v.equalsIgnoreCase("hidden") || v.equalsIgnoreCase("collapse"));
    }

    private static boolean hasTransformKey(StyleMap s) { return dev.magyul.betteruiux.core.layout.Affine.hasTransformKey(s); }

    private static boolean plain(StyleMap s) {
        return opacity(s) >= 1f && !dev.magyul.betteruiux.core.layout.Affine.hasTransformKey(s) && !s.has("filter");
    }

    private void addOccluder(LayoutBox b, PaintState state, int cx0, int cy0, int cx1, int cy1) {
        int x0 = Math.max(cx0, b.x), y0 = Math.max(cy0, b.y), x1 = Math.min(cx1, b.x + b.w), y1 = Math.min(cy1, b.y + b.h);
        if (x1 <= x0 || y1 <= y0 || (long) (x1 - x0) * (y1 - y0) < minOccluderArea) return;
        String layoutBg = b.style.get("background");
        if (layoutBg == null && b.dynRules.isEmpty() && !b.style.has("animation")) return;      // 배경이 없으면 볼 것도 없다(스타일 계산 생략)
        // 자신과 모든 조상이 그릴 때 불투명·무변환이어야 한다(전환/애니메이션이 반영된 실제 그리기 스타일로 확인)
        for (LayoutBox a = b; a != null; a = a.parent) {
            StyleMap as = frameStyles.get(a);
            if (as == null) {
                as = state.style(a);
                frameStyles.put(a, as);
            }
            if (!plain(as)) return;
        }
        StyleMap s = frameStyles.get(b);
        String bg = s.get("background");
        if (bg == null || hidden(s) || s.has("clip-path")) return;
        if (BoxPainter.isGradient(bg)) {                                           // 모든 정지점이 불투명한 그라디언트는 상자 전체를 불투명하게 칠한다
            BoxPainter.Gradient gr = BoxPainter.parseGradient(bg);
            if (gr == null || !gr.opaque()) return;
        } else if ((s.color("background", 0) >>> 24) != 0xFF) {
            return;
        }
        BoxPainter.Radii r = BoxPainter.radii(s, b.w, b.h).fit(b.w, b.h);          // 둥근 상자는 모서리 줄을 뺀 가운데 띠만 확실히 덮는다
        y0 = Math.max(y0, b.y + Math.max(r.tl(), r.tr()));
        y1 = Math.min(y1, b.y + b.h - Math.max(r.bl(), r.br()));
        if (y1 <= y0 || (long) (x1 - x0) * (y1 - y0) < minOccluderArea) return;
        occluders.add(new Occluder(b.paintSeq, x0, y0, x1, y1));
    }

    /** {@code afterSeq} 보다 나중에 그려지는 가리개 하나가 (사각형 ∩ 보이는 영역)을 완전히 덮는가. */
    private boolean occluded(int afterSeq, int x0, int y0, int x1, int y1, Cull cull) {
        float fx0 = Math.max(x0, cull.x0()), fy0 = Math.max(y0, cull.y0()), fx1 = Math.min(x1, cull.x1()), fy1 = Math.min(y1, cull.y1());
        for (int i = 0; i < occluders.size(); i++) {
            Occluder o = occluders.get(i);
            if (o.seq() > afterSeq && o.x0() <= fx0 && o.y0() <= fy0 && o.x1() >= fx1 && o.y1() >= fy1) return true;
        }
        return false;
    }

    /**
     * @param occl 가림 판정을 할 수 있는가(가리개가 있고, 조상에 변환이 없어 화면 좌표와 같은 좌표계일 때)
     */
    private void paintBox(LayoutBox b, UiGfx g, PaintState state, float parentOpacity, Cull cull, boolean occl) {
        if (!b.visible()) return;
        if (layer == 1) {                                    // 덮개 층: 미룬 상자에서부터 그리고, 그 길이 아닌 가지는 건너뛴다
            if (deferred.contains(b)) {
                layer = 2;
                try {
                    paintBox(b, g, state, parentOpacity, cull, occl);
                } finally {
                    layer = 1;
                }
                return;
            }
            if (!deferredPath.contains(b)) return;
        }
        if (cull != null && !b.inkUnbounded && !state.inkDynamic(b)) {
            if (!cull.hits(b.inkX0, b.inkY0, b.inkX1, b.inkY1)) {
                stats.culledSubtrees++;
                return;
            }
            if (occl && b.paintStamp == stamp && occluded(b.paintEndSeq, b.inkX0, b.inkY0, b.inkX1, b.inkY1, cull)) {
                stats.occludedSubtrees++;
                return;
            }
        }
        if (layer != 1) stats.painted++;
        boolean hovered = state.hovered(b), pressed = state.pressed(b);
        StyleMap s = layer == 1 && b.paintStyle != null ? b.paintStyle : styleOf(b, state);   // 덮개 층의 조상: 본 패스가 그린 스타일 그대로
        b.paintStyle = s;                                    // 보임 검사(UiDocument.shown)가 그린 그대로 본다

        // 불투명도는 자식에게 곱해서 전달한다(CSS 의 opacity 처럼 서브트리 전체가 함께 흐려진다).
        float opacity = parentOpacity * opacity(s);

        // transform / translate / translate-x/y / scale / rotate / transform-origin: 요소(기본은 가운데 기준)와 자식에게 적용된다.
        // 클릭 판정·컬링이 쓰는 행렬(paintMatrix)을 그대로 pushMatrix 로 건다. 값을 따로 읽으면 %·em·turn·rad 에서 둘이 어긋난다.
        dev.magyul.betteruiux.core.layout.Affine matrix = dev.magyul.betteruiux.core.layout.Affine.ofBox(s, b.x, b.y, b.w, b.h);
        boolean transformed = matrix != null;
        b.paintMatrix = matrix;
        if (transformed) {
            g.pushMatrix((float) matrix.a(), (float) matrix.b(), (float) matrix.c(), (float) matrix.d(), (float) matrix.e(), (float) matrix.f());
            if (cull != null) cull = cull.inverse(matrix);
            occl = false;                                    // 가리개는 화면 좌표라 변환 안쪽과는 비교할 수 없다
        }
        try {
            paintTransformed(b, s, g, state, opacity, hovered, pressed, cull, occl);
        } finally {                                          // 그리다 던져도 변환 스택을 되돌린다(그 프레임의 나머지가 밀리지 않게)
            if (transformed) g.popTransform();
        }
    }

    /** 변환을 건 뒤: 필터, clip-path, 본체. */
    private void paintTransformed(LayoutBox b, StyleMap s, UiGfx g, PaintState state, float opacity, boolean hovered, boolean pressed,
                                  Cull cull, boolean occl) {
        String shadow = s.get("box-shadow");
        List<BoxPainter.Shadow> shadows = shadow == null ? List.of() : BoxPainter.parseShadows(shadow);
        boolean button = b.tag().equals("button");

        // filter: 이 상자와 자손이 내는 모든 색을 바꾼다(색 행렬·불투명도). drop-shadow() 는 상자 모양 그림자로 그린다.
        Filter filter = s.has("filter") ? Filter.parse(s.get("filter")) : null;
        List<BoxPainter.Shadow> dropShadows = List.of();
        if (filter != null && !filter.none()) {
            dropShadows = filter.shadows();
            if (filter.matrix() != null || filter.alpha() < 1f) g = new FilterGfx(g, filter.matrix(), filter.alpha());
        }

        // clip-path: 모양을 사각형 클립 몇 개로 바꿔, 클립마다 이 상자(와 자손)를 그린다.
        List<int[]> pathClip = s.has("clip-path") ? ClipPath.strips(s.get("clip-path"), b) : null;
        if (pathClip == null) {
            paintInside(b, s, g, state, opacity, hovered, pressed, button, shadows, dropShadows, cull, occl);
        } else {
            for (int[] st : pathClip) {
                Cull c = cull == null ? null : cull.clip(st[0], st[1], st[2], st[3]);
                if (c != null && c.empty()) continue;
                g.pushClip(st[0], st[1], st[2], st[3]);
                try {
                    paintInside(b, s, g, state, opacity, hovered, pressed, button, shadows, dropShadows, c, false);
                } finally {
                    g.popClip();
                }
            }
        }
    }

    /** 변환·필터·clip-path 가 걸린 뒤의 본체: 자기 장식, 위젯, (클립을 건) 자식들. */
    private void paintInside(LayoutBox b, StyleMap s, UiGfx g, PaintState state, float opacity, boolean hovered, boolean pressed, boolean button,
                             List<BoxPainter.Shadow> shadows, List<BoxPainter.Shadow> dropShadows, Cull cull, boolean occl) {
        // 자기 장식이 보이는가: 상자가 걸치면 그리고, 아니면 그림자·아웃라인·넘친 글자까지 따져 본다. 자식은 따로 판정한다.
        // 덮개 층의 조상은 본 패스가 이미 그렸다: 장식·위젯·덧그림 없이 자식(미룬 상자로 가는 길)만
        boolean selfVisible = layer != 1;
        if (cull != null && !modalDialog(b) && !(b.widget != null && b.widget.paintOutset() < 0)
                && !cull.hits(b.x, b.y, b.x + b.w, b.y + b.h)) {
            int[] ink = InkBounds.self(b, s, shadows, text, interpolator);
            selfVisible = cull.hits(ink[0], ink[1], ink[2], ink[3]);
            if (!selfVisible) stats.culledSelf++;
        }
        if (hidden(s)) selfVisible = false;                // visibility: hidden — 자리는 차지하지만 그리지 않는다(자식은 visible 로 되돌릴 수 있다)
        // 나중에 그려지는 불투명 상자(자손 포함)가 자기 장식을 완전히 덮으면 장식은 그리지 않는다(자식은 따로 판정).
        boolean drawSelf = selfVisible;
        if (drawSelf && occl && b.paintStamp == stamp && !modalDialog(b) && !(b.widget != null && b.widget.paintOutset() < 0)
                && occluded(b.paintSeq, b.x, b.y, b.x + b.w, b.y + b.h, cull)) {
            int[] ink = InkBounds.self(b, s, shadows, text, interpolator);
            if (occluded(b.paintSeq, ink[0], ink[1], ink[2], ink[3], cull)) {
                drawSelf = false;
                stats.occludedSelf++;
            }
        }
        if (drawSelf && !dropShadows.isEmpty() && paintsBackground(s, button)) {
            BoxPainter.shadows(g, b.x, b.y, b.w, b.h, BoxPainter.radii(s, b.w, b.h), dropShadows, opacity);
        }
        if (drawSelf) paintSelf(b, s, g, state, opacity, hovered, pressed, button, shadows);
        UiWidget.Frame frame = b.widget == null ? null : new UiWidget.Frame(
                state.mouseX(), state.mouseY(), hovered, state.nowMillis(), state.element(b));
        if (drawSelf && b.widget != null) b.widget.paint(faded(g, opacity), b.x, b.y, b.w, b.h, frame);   // 위젯(진행 막대 등)도 조상의 opacity 를 따른다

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
                try {
                    paintChildren(b, g, state, opacity, frame, c, selfVisible, occl);
                } finally {
                    g.popClip();
                }
            }
        } else if (clip) {
            if (clipVisible) {                                     // 클립 영역이 통째로 안 보이면 자식도 안 보인다
                g.pushClip(b.x, b.y, b.w, b.h);
                try {
                    paintChildren(b, g, state, opacity, frame, cull == null ? null : cull.clip(b.x, b.y, b.w, b.h), selfVisible, occl);
                } finally {
                    g.popClip();
                }
            }
        } else {
            paintChildren(b, g, state, opacity, frame, cull, selfVisible, occl);
        }
    }

    /** {@code <dialog>} 이고 {@code modal="false"} 가 아니다: 뒤를 어둡게 하고 바깥 클릭을 막는다. */
    public static boolean modalDialog(LayoutBox b) {
        return b.tag().equals("dialog") && !"false".equalsIgnoreCase(b.node.attr("modal"));
    }

    /** 상자 자신의 장식: 그림자, 배경, 테두리, 아웃라인, 글자/이미지/아이템. */
    private void paintSelf(LayoutBox b, StyleMap s, UiGfx g, PaintState state, float opacity, boolean hovered, boolean pressed,
                           boolean button, List<BoxPainter.Shadow> shadows) {
        if (modalDialog(b)) {                                // 모달 대화상자 뒤를 화면 전체에 걸쳐 어둡게(modal="false" 는 HTML 비모달 dialog 처럼 어둡게 하지 않는다, D16)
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

        // 배경: 색 → (예전 방식) background 에 직접 쓴 그라디언트 → background-image 의 층들(목록의 마지막이 맨 아래)
        String bgValue = s.get("background");
        boolean bgGradient = BoxPainter.isGradient(bgValue);
        int bgColor = bgGradient ? 0 : s.color("background", defaultBg);
        BoxPainter.fillShape(g, b.x, b.y, b.w, b.h, radii, withOpacity(bgColor, opacity));
        if (bgGradient) {
            BoxPainter.Gradient gr = BoxPainter.parseGradient(bgValue);
            if (gr != null) BoxPainter.gradient(g, b.x, b.y, b.w, b.h, radii, gr, opacity);
        }
        if (s.has("background-image")) Backgrounds.paint(g, b, s, radii, opacity, button, textureSizer);

        if (!shadows.isEmpty()) BoxPainter.insetShadows(g, b.x, b.y, b.w, b.h, radii, shadows, opacity);
        Insets bw = s.borderInsets(button ? 1 : 0);
        boolean imageBorder = s.has("border-image-source") && Backgrounds.borderImage(g, b, s, opacity, button, textureSizer);   // 9조각 이미지 테두리가 보통 테두리를 대신한다
        if (!imageBorder && (bw.top() | bw.right() | bw.bottom() | bw.left()) > 0) {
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
            case "icon" -> {                                              // 정사각 아이콘: item 이 있으면 아이템, 아니면 image 와 같은 src
                if (s.get("item") == null || s.get("item").isBlank()) paintImage(b, s, g, opacity);
                else paintItem(b, s, g, opacity);
            }
            case "item" -> paintItem(b, s, g, opacity);
            default -> { }
        }
    }

    /**
     * 위젯은 자기 색으로 직접 그리므로 조상의 불투명도를 모른다: 1 보다 작으면 지나가는 색에 곱하는 {@link FilterGfx} 로 감싸 넘긴다
     * (전에는 반투명하게 사라지는 패널 안의 진행 막대가 그대로 진하게 남았다).
     */
    private static UiGfx faded(UiGfx g, float opacity) { return opacity < 1f ? new FilterGfx(g, null, opacity) : g; }

    /**
     * 아이템 아이콘: 상자 크기에 맞춰 키우고 가운데에 놓는다(아이콘 기본 크기 16). 불투명도는 백엔드가 아이템에 곱한다(F10c, 반투명 아이템).
     * 반투명을 그리지 못하는 구현은 절반 아래에서 숨긴다({@link UiGfx#drawItem(String, int, int, int, float)}).
     */
    private void paintItem(LayoutBox b, StyleMap s, UiGfx g, float opacity) {
        String item = s.get("item");
        if (item == null || item.isBlank() || opacity <= 0f) return;
        float iconScale = Math.max(0.1f, Math.min(b.w, b.h) / 16f);
        boolean scaled = Math.abs(iconScale - 1f) > 0.01f;
        if (!scaled) {
            g.drawItem(item.trim(), b.x, b.y, Math.max(1, s.integer("count", 1)), opacity);
            return;
        }
        g.pushTransform((b.w - 16 * iconScale) / 2f, (b.h - 16 * iconScale) / 2f, iconScale, 0f, b.x, b.y);
        try {
            g.drawItem(item.trim(), b.x, b.y, Math.max(1, s.integer("count", 1)), opacity);
        } finally {
            g.popTransform();
        }
    }

    /** 반투명을 그리지 못하는 구현에서 이보다 흐리면 아이템을 그리지 않는다. */
    static final float ITEM_MIN_OPACITY = 0.5f;

    private void paintChildren(LayoutBox b, UiGfx g, PaintState state, float opacity, UiWidget.Frame frame, Cull cull, boolean over, boolean occl) {
        for (LayoutBox c : b.paintOrder()) {
            if (layer == 0 && !deferred.isEmpty() && deferred.contains(c)) continue;  // 나중 층에 따로 그린다(paintLayer). 그 층 안에서는 그대로
            paintBox(c, g, state, opacity, cull, occl);
        }
        if (over && b.widget != null) b.widget.paintOver(faded(g, opacity), b.x, b.y, b.w, b.h, frame);
    }

    private record TextCache(StyleMap style, String text, int boxW, TextStyle ts, List<String> lines) {}

    private void paintText(LayoutBox b, StyleMap s, UiGfx g, float opacity, boolean dim) {
        String t = interpolator.apply(LayoutEngine.displayText(b));
        if (t.isEmpty()) return;
        boolean button = b.tag().equals("button");
        int color = withOpacity(s.color("color", dim ? 0xFF888888 : 0xFFFFFFFF), opacity);
        String shadowValue = s.get("text-shadow", "");
        List<int[]> shadows = textShadows(shadowValue, color, opacity);     // 색·오프셋을 적은 그림자(3.2-text-shadow). 비면 게임 기본 그림자
        boolean shadow = shadows.isEmpty() && s.bool("shadow", true) && !"none".equalsIgnoreCase(shadowValue.trim());
        String align = s.get("text-align", button ? "center" : "left").toLowerCase();
        // 글자 스타일 해석과 줄 나누기는 스타일·글자·상자 폭이 그대로면 다시 하지 않는다(정적인 화면에서는 한 번만 한다).
        TextStyle ts;
        List<String> lines;
        if (b.paintCache instanceof TextCache c && c.style() == s && c.boxW() == b.w && c.text().equals(t)) {
            ts = c.ts();
            lines = c.lines();
        } else {
            ts = TextStyle.of(s, text);
            lines = ts.lines(t, ts.wraps() ? TextStyle.availableWidth(s, b.tag(), b.w) : 0);
            b.paintCache = new TextCache(s, t, b.w, ts, lines);
        }
        int lineH = ts.lineHeight();
        int totalH = lines.size() * lineH;
        String va = s.get("vertical-align", button ? "middle" : "top").toLowerCase();
        int y = switch (va) {
            case "middle", "center" -> b.y + (b.h - totalH) / 2;
            case "bottom" -> b.y + b.h - totalH;
            default -> b.y;
        };
        String deco = s.get("text-decoration", s.get("text-decoration-line", "none")).toLowerCase();
        int decoColor = s.has("text-decoration-color") ? withOpacity(s.color("text-decoration-color", color), opacity) : color;
        String decoStyle = s.get("text-decoration-style", "solid").toLowerCase();
        boolean justify = align.equals("justify") && ts.wraps();
        int justifyW = justify ? TextStyle.availableWidth(s, b.tag(), b.w) : 0;
        for (int li = 0; li < lines.size(); li++) {
            String line = lines.get(li);
            if (ts.ellipsis() && !ts.wraps()) line = ts.fit(line, b.w);
            int w = ts.width(line);
            int x = switch (align) {
                case "center" -> b.x + (b.w - w) / 2;
                case "right", "end" -> b.x + b.w - w;
                default -> b.x + (li == 0 ? ts.indent() : 0);              // text-indent: 첫 줄만 민다
            };
            // 양쪽 정렬: 마지막 줄을 뺀 줄은 낱말 사이를 벌려 폭을 채운다
            String[] words = justify && li < lines.size() - 1 ? line.trim().split(" +") : null;
            int room = justifyW - (li == 0 ? ts.indent() : 0);
            if (words != null && words.length > 1 && w < room) {
                int sum = 0;
                for (String word : words) sum += ts.width(word);
                float gap = (room - sum) / (float) (words.length - 1), wx = x;
                for (String word : words) {
                    drawShadowed(ts, g, word, Math.round(wx), y, color, shadow, shadows);
                    wx += ts.width(word) + gap;
                }
                w = room;
            } else {
                drawShadowed(ts, g, line, x, y, color, shadow, shadows);
            }
            if (!line.isEmpty() && !deco.equals("none")) {
                int th = ts.thickness();
                if (deco.contains("underline")) decoLine(g, x, y + ts.underlineOffset(), w, th, decoColor, decoStyle);
                if (deco.contains("line-through")) decoLine(g, x, y + ts.strikeOffset(), w, th, decoColor, decoStyle);
                if (deco.contains("overline")) decoLine(g, x, y, w, th, decoColor, decoStyle);
            }
            y += lineH;
        }
    }

    /** 글자 한 조각: 적은 그림자들(뒤의 것부터)을 먼저, 그 위에 글자. */
    private static void drawShadowed(TextStyle ts, UiGfx g, String text, int x, int y, int color, boolean shadow, List<int[]> shadows) {
        for (int i = shadows.size() - 1; i >= 0; i--) {
            int[] sh = shadows.get(i);
            ts.draw(g, text, x + sh[0], y + sh[1], sh[2], false);
        }
        ts.draw(g, text, x, y, color, shadow);
    }

    /**
     * {@code text-shadow: 1px 1px #000, -1px 0 red}: 그림자마다 {x, y, 색}. 흐림(세 번째 길이)은 그리지 않는다(검사기가 알린다).
     * 색이 없으면 글자 색. {@code none}·빈 값·읽을 수 없는 값이면 빈 목록(게임 기본 그림자 규칙을 따른다).
     */
    static List<int[]> textShadows(String value, int textColor, float opacity) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("none")) return List.of();
        List<int[]> out = new java.util.ArrayList<>();
        for (String one : dev.magyul.betteruiux.core.style.Selector.splitList(v)) {
            List<Float> lens = new java.util.ArrayList<>();
            Integer col = null;
            for (String tok : dev.magyul.betteruiux.core.style.CssMath.tokens(one.trim())) {
                String r = dev.magyul.betteruiux.core.style.CssMath.resolve(tok, new dev.magyul.betteruiux.core.style.CssMath.Env(0, 0));
                if (r.endsWith("px")) r = r.substring(0, r.length() - 2);
                try {
                    lens.add(Float.parseFloat(r));
                    continue;
                } catch (NumberFormatException ignored) {
                    // 색일 수 있다
                }
                Integer c = dev.magyul.betteruiux.core.layout.Colors.tryParse(tok);
                if (c == null) return List.of();
                col = c;
            }
            if (lens.size() < 2 || lens.size() > 3) return List.of();
            int c = withOpacity(col != null ? col : textColor, opacity);
            if ((c >>> 24) == 0) continue;
            out.add(new int[] {Math.round(lens.get(0)), Math.round(lens.get(1)), c});
        }
        return out;
    }

    /** 글자 장식선 한 줄: solid, double(두 줄), dashed(3칸 긋고 2칸 띄움), dotted(한 칸씩), wavy(한 칸씩 위아래로 엇갈림). */
    private static void decoLine(UiGfx g, int x, int y, int w, int th, int color, String style) {
        switch (style) {
            case "double" -> {
                BoxPainter.rect(g, x, y, w, th, color);
                BoxPainter.rect(g, x, y + 2 * th, w, th, color);
            }
            case "dashed", "dotted", "wavy" -> {
                int on = style.equals("dashed") ? 3 * th : style.equals("wavy") ? 2 * th : th, off = style.equals("dashed") ? 2 * th : style.equals("wavy") ? 0 : th;
                boolean up = false;
                for (int dx = 0; dx < w; dx += on + off) {
                    BoxPainter.rect(g, x + dx, y + (style.equals("wavy") && up ? th : 0), Math.min(on, w - dx), th, color);
                    up = !up;
                }
            }
            default -> BoxPainter.rect(g, x, y, w, th, color);
        }
    }

    private void paintImage(LayoutBox b, StyleMap s, UiGfx g, float opacity) {
        String src = s.get("src");
        if (src == null || src.isBlank()) return;
        src = src.trim();
        src = unquote(src);
        if ("video".equals(b.tag())) {
            // poster: 재생을 시작하기 전, 또는 첫 프레임이 올라오기 전까지 보인다. 시작한 뒤에는 영상도 그려야 첫 프레임이 올라온다
            String poster = b.node.attr("poster");
            dev.magyul.betteruiux.core.doc.UiDocument.MediaState st = mediaTexture == null ? null : mediaState.apply(b.node);
            boolean started = st != null && st.started();
            if (poster != null && !poster.isBlank() && (!started || !st.hasFrame())) {
                paintImageSrc(b, s, g, opacity, assetUrl.apply(unquote(poster.trim())), false);   // 속성을 바로 읽으므로 팩의 상대 경로를 여기서 푼다
                if (!started) {
                    if (mediaTexture != null) mediaTexture.apply(b.node, src);   // 재생기는 살려 둔다(그리지는 않는다)
                    return;
                }
            }
            paintImageSrc(b, s, g, opacity, src, true);
            return;
        }
        paintImageSrc(b, s, g, opacity, src, false);
    }

    /** 전체 화면 영상(F10g-1): 화면을 검게 칠하고 영상을 비율대로 가운데에 크게 그린다. 크게 그리므로 재생기가 큰 크기로 다시 해독한다(F10v). */
    public void paintFullscreenVideo(LayoutBox b, UiGfx g, int vw, int vh) {
        g.fillRect(0, 0, vw, vh, 0xFF000000);
        String src = b.style.get("src");
        if (src == null || src.isBlank()) return;
        src = unquote(src.trim());
        int[] nat = textureSizer.apply(src);
        int nw = nat != null && nat[0] > 0 ? nat[0] : Math.max(1, b.w), nh = nat != null && nat[1] > 0 ? nat[1] : Math.max(1, b.h);
        double sc = Math.min(vw / (double) nw, vh / (double) nh);
        int w = Math.max(1, (int) Math.round(nw * sc)), h = Math.max(1, (int) Math.round(nh * sc));
        String tex = mediaTexture != null ? mediaTexture.apply(b.node, src) : src;
        g.drawTexture(tex, (vw - w) / 2, (vh - h) / 2, w, h, 0, 0, w, h, w, h, 0xFFFFFFFF);
    }

    private static String unquote(String src) {
        if (src.length() >= 2 && (src.charAt(0) == '"' || src.charAt(0) == '\'') && src.charAt(src.length() - 1) == src.charAt(0)) {
            return src.substring(1, src.length() - 1);                   // CSS 에서 src: "..." 로 쓴 값
        }
        return src;
    }

    /** @param media true 면 요소별 재생기 텍스처로 그린다({@code <video>} 의 영상) */
    private void paintImageSrc(LayoutBox b, StyleMap s, UiGfx g, float opacity, String src, boolean media) {
        boolean sprite = src.startsWith("sprite:");                       // GUI 아틀라스 스프라이트: 늘이기 방식이 따로 있어 통째로만 그린다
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
        if (sprite) {
            g.drawTexture(src, ix, iy, iw, ih, 0, 0, iw, ih, iw, ih, tint);
            return;
        }
        BoxPainter.Radii r = BoxPainter.radii(s, b.w, b.h).shrink(bw.top(), bw.right(), bw.bottom(), bw.left()).fit(iw, ih);
        boolean whole = uv == null && tex == null;
        String imageShader = s.get("image-shader");
        if (whole && imageShader != null && ShaderValues.isShader(imageShader)) {   // 팩 GLSL 셰이더로 이미지를 거쳐 그린다(F10f). 못 쓰면 이미지 그대로
            ShaderValues.Parsed sp = ShaderValues.parse(imageShader);
            if (sp.spec() == null) {
                dev.magyul.betteruiux.core.doc.UiDocument.reportResource(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.shader.bad_value", sp.error()));
            } else {
                String texture = media && mediaTexture != null ? mediaTexture.apply(b.node, src) : src;
                if (g.drawImageShader(sp.spec(), texture, ix, iy, iw, ih, r.tl(), r.tr(), r.br(), r.bl(), opacity)) return;
            }
        }
        if (whole && s.has("object-fit")) {                         // object-fit: 텍스처의 어느 부분을 상자의 어디에 그릴지(원래 크기를 알아야 한다)
            int[] natural = textureSizer.apply(src);
            float[] fit = natural == null ? null : Backgrounds.objectFit(s.get("object-fit"), s.get("object-position"), ix, iy, iw, ih, natural[0], natural[1]);
            if (fit != null) {
                if (fit[2] <= 0 || fit[3] <= 0) return;
                boolean fills = Math.round(fit[0]) == ix && Math.round(fit[1]) == iy && Math.round(fit[2]) == iw && Math.round(fit[3]) == ih;
                if (!fills) r = BoxPainter.Radii.NONE;               // 상자를 다 채우지 않는 이미지는 모서리를 깎지 않는다
                ix = Math.round(fit[0]);
                iy = Math.round(fit[1]);
                iw = Math.round(fit[2]);
                ih = Math.round(fit[3]);
                u = fit[4];
                v = fit[5];
                rw = Math.round(fit[6]);
                rh = Math.round(fit[7]);
                tw = natural[0];
                th = natural[1];
                whole = false;
            }
        }
        if (media && mediaTexture != null) src = mediaTexture.apply(b.node, src);   // 크기는 원래 src 로 재고, 그리기만 요소별 재생기로
        if (r.none()) {
            g.drawTexture(src, ix, iy, iw, ih, u, v, rw, rh, tw, th, tint);
            return;
        }               // 일부 영역(uv)을 쓰지 않는 이미지는 셰이더로 한 번에 둥글게 잘라 그린다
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

    /**
     * 이 상자의 {@code opacity}(0..1): 숫자 또는 퍼센트({@code 50%} = 0.5, 검사기도 둘 다 받는다). 없거나 읽을 수 없으면 1(불투명).
     * 나중에 컨테이너 슬롯의 보임 검사 등도 같은 값을 쓸 수 있게 공개한다.
     */
    public static float opacity(StyleMap s) {
        String v = s.get("opacity");
        if (v == null) return 1f;
        String t = v.trim();
        try {
            float f = t.endsWith("%") ? Float.parseFloat(t.substring(0, t.length() - 1).trim()) / 100f : Float.parseFloat(t);
            return Float.isNaN(f) ? 1f : clamp01(f);
        } catch (NumberFormatException e) {
            return 1f;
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
