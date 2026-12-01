package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.layout.Insets;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.StyleMap;
import dev.magyul.betteruiux.core.style.CssMath;
import dev.magyul.betteruiux.core.style.Selector;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * 배경 이미지 층({@code background-image} 의 쉼표 목록: {@code url(...)} 과 그라디언트)과 {@code border-image}(9조각),
 * 그리고 {@code object-fit} 계산. "텍스처의 어느 영역을 화면의 어디에 그릴지"를 여기서 정하고 그리기는 {@link UiGfx#drawTexture} 만 쓴다.
 *
 * <p>이미지 주소: {@code url(이름.png)} 은 문서 폴더의 파일({@code file:이름.png}), {@code url(네임스페이스:경로)} 는 게임 텍스처.
 * {@code minecraft("block/dirt")} 는 게임 텍스처의 짧은 꼴({@code minecraft:textures/block/dirt.png}, {@link #minecraftTexture}),
 * {@code sprite("widget/button")} 은 GUI 아틀라스 스프라이트({@code sprite:minecraft:widget/button}, {@link #guiSprite}).
 * 원격 주소(http/https)는 배경에 쓸 수 없다(그리지 않는다).
 */
final class Backgrounds {
    private Backgrounds() {}

    /** 한 층에 그릴 수 있는 타일 수의 상한(작은 이미지를 큰 상자에 깔 때 명령 수가 폭주하지 않게). */
    static final int MAX_TILES = 1024;

    /** {@code url("a.png")} → 텍스처 이름. url() 이 아니거나 쓸 수 없는 주소면 null. */
    static String urlSource(String value) {
        if (value == null) return null;
        String v = value.trim();
        String low0 = v.toLowerCase(Locale.ROOT);
        if (low0.startsWith("minecraft(") && v.endsWith(")")) return minecraftTexture(unquote(v.substring(10, v.length() - 1)));
        if (low0.startsWith("sprite(") && v.endsWith(")")) return guiSprite(unquote(v.substring(7, v.length() - 1)));
        if (!low0.startsWith("url(") || !v.endsWith(")")) return null;
        String inner = unquote(v.substring(4, v.length() - 1));
        if (inner.isEmpty()) return null;
        String low = inner.toLowerCase(Locale.ROOT);
        if (low.startsWith("http:") || low.startsWith("https:") || low.startsWith("//")) return null;      // 원격 이미지는 허용하지 않는다
        return inner.indexOf(':') >= 0 ? inner : "file:" + inner;
    }

    private static String unquote(String s) {
        String inner = s.trim();
        if (inner.length() >= 2 && (inner.charAt(0) == '"' || inner.charAt(0) == '\'') && inner.charAt(inner.length() - 1) == inner.charAt(0)) {
            inner = inner.substring(1, inner.length() - 1).trim();
        }
        return inner;
    }

    private static final java.util.regex.Pattern MC_NS = java.util.regex.Pattern.compile("[a-z0-9_.-]{1,64}");
    private static final java.util.regex.Pattern MC_PATH = java.util.regex.Pattern.compile("[a-z0-9_./-]{1,256}");

    /**
     * {@code minecraft("block/dirt")} 의 경로 → 게임 텍스처 id({@code minecraft:textures/block/dirt.png}).
     * {@code "ns:경로"} 면 그 네임스페이스, 이미 {@code textures/} 로 시작하거나 {@code .png} 로 끝나면 다시 붙이지 않는다. 쓸 수 없는 값이면 null.
     */
    public static String minecraftTexture(String path) {
        String[] np = nsPath(path);
        if (np == null) return null;
        String ns = np[0], p = np[1];
        if (!p.startsWith("textures/")) p = "textures/" + p;
        if (!p.endsWith(".png")) p = p + ".png";
        return ns + ":" + p;
    }

    /** {@code sprite("widget/button")} 의 이름 → GUI 아틀라스 스프라이트({@code sprite:minecraft:widget/button}). 쓸 수 없는 값이면 null. */
    public static String guiSprite(String name) {
        String[] np = nsPath(name);
        return np == null ? null : "sprite:" + np[0] + ":" + np[1];
    }

    /** {@code "[ns:]경로"} → {ns(기본 minecraft), 경로}. 리소스 이름으로 쓸 수 없으면 null. */
    private static String[] nsPath(String value) {
        if (value == null) return null;
        String p = value.trim(), ns = "minecraft";
        int colon = p.indexOf(':');
        if (colon >= 0) {
            ns = p.substring(0, colon);
            p = p.substring(colon + 1);
        }
        while (p.startsWith("/")) p = p.substring(1);
        if (!MC_NS.matcher(ns).matches() || !MC_PATH.matcher(p).matches() || p.contains("..")) return null;
        return new String[] {ns, p};
    }

    private static List<String> list(String v) {
        List<String> out = new ArrayList<>();
        if (v == null || v.isBlank()) return out;
        for (String p : Selector.splitList(v)) out.add(p.trim());
        return out;
    }

    private static String pick(List<String> values, int i, String def) { return values.isEmpty() ? def : values.get(i % values.size()); }

    /** 상자의 테두리 상자 / 안쪽 여백 상자 / 내용 상자 {x, y, w, h}. */
    private static int[] box(LayoutBox b, StyleMap s, String which, boolean button) {
        Insets bw = s.borderInsets(button ? 1 : 0);
        int x = b.x, y = b.y, w = b.w, h = b.h;
        if (!which.startsWith("border")) {
            x += bw.left();
            y += bw.top();
            w -= bw.horizontal();
            h -= bw.vertical();
            if (which.startsWith("content")) {
                Insets p = s.insets("padding", button ? new Insets(4, 8, 4, 8) : Insets.ZERO);
                x += p.left();
                y += p.top();
                w -= p.horizontal();
                h -= p.vertical();
            }
        }
        return new int[] {x, y, Math.max(0, w), Math.max(0, h)};
    }

    /**
     * {@code background-image} 의 층들을 아래(목록의 마지막)부터 그린다. 색과 예전 방식의 {@code background: 그라디언트} 는 호출자가 먼저 그린다.
     *
     * @param sizer 텍스처의 원래 크기(모르면 null → 그 층은 아직 그리지 않는다)
     */
    static void paint(UiGfx g, LayoutBox b, StyleMap s, BoxPainter.Radii radii, float opacity, boolean button, Function<String, int[]> sizer) {
        List<String> images = list(s.get("background-image"));
        if (images.isEmpty()) return;
        List<String> sizes = list(s.get("background-size")), positions = list(s.get("background-position")), repeats = list(s.get("background-repeat"));
        int[] area = box(b, s, s.get("background-origin", "padding-box").trim().toLowerCase(Locale.ROOT), button);
        String clipBox = s.get("background-clip", "border-box").trim().toLowerCase(Locale.ROOT);
        int[] clip = box(b, s, clipBox, button);
        BoxPainter.Radii clipRadii = radii;
        if (!clipBox.startsWith("border")) {
            clipRadii = radii.shrink(clip[1] - b.y, b.x + b.w - clip[0] - clip[2], b.y + b.h - clip[1] - clip[3], clip[0] - b.x).fit(clip[2], clip[3]);
        }
        for (int i = images.size() - 1; i >= 0; i--) {
            String image = images.get(i);
            if (image.equalsIgnoreCase("none")) continue;
            if (ShaderValues.isShader(image)) {                                // 팩 GLSL 셰이더(F10f): 그리지 못하면(애드온 없음 등) 이 층은 비운다
                ShaderValues.Parsed sp = ShaderValues.parse(image);
                if (sp.spec() == null) dev.magyul.betteruiux.core.doc.UiDocument.reportResource(
                        dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.shader.bad_value", sp.error()));
                else g.drawShader(sp.spec(), clip[0], clip[1], clip[2], clip[3], clipRadii.tl(), clipRadii.tr(), clipRadii.br(), clipRadii.bl(), opacity);
                continue;
            }
            if (BoxPainter.isGradient(image)) {
                BoxPainter.Gradient gr = BoxPainter.parseGradient(image);
                if (gr != null) BoxPainter.gradient(g, clip[0], clip[1], clip[2], clip[3], clipRadii, gr, opacity);
                continue;
            }
            String src = urlSource(image);
            int[] natural = src == null ? null : sizer.apply(src);
            if (natural == null || natural[0] <= 0 || natural[1] <= 0) continue;
            tiles(g, src, natural, area, clip, clipRadii, pick(sizes, i, "auto"), pick(positions, i, "0% 0%"), pick(repeats, i, "repeat"), opacity);
        }
    }

    private static void tiles(UiGfx g, String src, int[] natural, int[] area, int[] clip, BoxPainter.Radii radii,
                              String size, String position, String repeat, float opacity) {
        if (area[2] <= 0 || area[3] <= 0 || clip[2] <= 0 || clip[3] <= 0) return;
        int[] tile = tileSize(size, natural[0], natural[1], area[2], area[3]);
        int tw = tile[0], th = tile[1];
        if (tw <= 0 || th <= 0) return;
        String rep = repeat.trim().toLowerCase(Locale.ROOT);
        List<String> rt = CssMath.tokens(rep);
        String modeX, modeY;                                                   // 가로·세로 각각 repeat | no-repeat | space | round
        if (rt.size() >= 2) {
            modeX = rt.get(0);
            modeY = rt.get(1);
        } else {
            modeX = rep.equals("repeat-y") ? "no-repeat" : rep.equals("repeat-x") ? "repeat" : rep;
            modeY = rep.equals("repeat-x") ? "no-repeat" : rep.equals("repeat-y") ? "repeat" : rep;
        }
        // round: 상자에 정수 개가 꼭 맞게 타일 크기를 늘이거나 줄인다(3.2-background-repeat)
        if (modeX.equals("round")) tw = Math.max(1, (int) Math.round(area[2] / (double) Math.max(1, Math.round(area[2] / (double) tw))));
        if (modeY.equals("round")) th = Math.max(1, (int) Math.round(area[3] / (double) Math.max(1, Math.round(area[3] / (double) th))));
        double[] pos = position(position, area[2] - tw, area[3] - th);
        int x0 = area[0] + (int) Math.round(pos[0]), y0 = area[1] + (int) Math.round(pos[1]);
        int nx = 1, ny = 1, sx = tw, sy = th;
        // space: 잘리지 않는 만큼만 깔고 남는 자리를 사이에 고르게 나눈다(두 장도 안 들어가면 한 장을 위치대로)
        int fitX = area[2] / tw, fitY = area[3] / th;
        if (modeX.equals("space") && fitX >= 2) {
            nx = fitX;
            sx = tw + (area[2] - fitX * tw) / (fitX - 1);
            x0 = area[0];
        } else if (modeX.equals("repeat") || modeX.equals("round")) {
            x0 -= (int) Math.ceil((x0 - clip[0]) / (double) tw) * tw;          // 클립 왼쪽 끝 바로 앞(또는 그 자리)에서 시작
            nx = (int) Math.ceil((clip[0] + clip[2] - x0) / (double) tw);
        }
        if (modeY.equals("space") && fitY >= 2) {
            ny = fitY;
            sy = th + (area[3] - fitY * th) / (fitY - 1);
            y0 = area[1];
        } else if (modeY.equals("repeat") || modeY.equals("round")) {
            y0 -= (int) Math.ceil((y0 - clip[1]) / (double) th) * th;
            ny = (int) Math.ceil((clip[1] + clip[3] - y0) / (double) th);
        }
        if ((long) nx * ny > MAX_TILES) {                                      // 너무 잘게 깔리면 한 장만 그린다
            nx = Math.min(nx, 1);
            ny = Math.min(ny, 1);
            if (nx * ny == 0) return;
        }
        int tint = Math.round(255 * Math.max(0f, Math.min(1f, opacity))) << 24 | 0xFFFFFF;
        if ((tint >>> 24) == 0) return;
        boolean inside = x0 >= clip[0] && y0 >= clip[1] && x0 + (nx - 1) * sx + tw <= clip[0] + clip[2] && y0 + (ny - 1) * sy + th <= clip[1] + clip[3];
        if (radii.none()) {
            if (inside) {
                drawTiles(g, src, natural, x0, y0, tw, th, sx, sy, nx, ny, tint, clip);
                return;
            }
            g.pushClip(clip[0], clip[1], clip[2], clip[3]);
            try {
                drawTiles(g, src, natural, x0, y0, tw, th, sx, sy, nx, ny, tint, clip);
            } finally {                                      // 그리다 던져도 클립 스택을 되돌린다
                g.popClip();
            }
            return;
        }
        // 둥근 모서리: 한 장이 클립 상자를 꼭 채우면 셰이더로 한 번에, 아니면 모서리 행 묶음마다 사각형 클립을 걸고 다시 그린다.
        if (nx == 1 && ny == 1 && x0 == clip[0] && y0 == clip[1] && tw == clip[2] && th == clip[3]
                && g.drawRoundTexture(src, x0, y0, tw, th, radii.tl(), radii.tr(), radii.br(), radii.bl(), tint)) return;
        for (int[] st : BoxPainter.clipStrips(clip[0], clip[1], clip[2], clip[3], radii)) {
            g.pushClip(st[0], st[1], st[2], st[3]);
            try {
                drawTiles(g, src, natural, x0, y0, tw, th, sx, sy, nx, ny, tint, st);
            } finally {
                g.popClip();
            }
        }
    }

    /** @param sx,sy 타일 사이 간격(보통 타일 크기, {@code space} 면 더 크다) */
    private static void drawTiles(UiGfx g, String src, int[] natural, int x0, int y0, int tw, int th, int sx, int sy, int nx, int ny, int tint, int[] within) {
        for (int j = 0; j < ny; j++) {
            int y = y0 + j * sy;
            if (y >= within[1] + within[3] || y + th <= within[1]) continue;
            for (int i = 0; i < nx; i++) {
                int x = x0 + i * sx;
                if (x >= within[0] + within[2] || x + tw <= within[0]) continue;
                g.drawTexture(src, x, y, tw, th, 0, 0, natural[0], natural[1], natural[0], natural[1], tint);
            }
        }
    }

    /** {@code background-size}: auto / cover / contain / {@code <w> [<h>]}(px, %, auto). */
    static int[] tileSize(String size, int nw, int nh, int aw, int ah) {
        String v = size == null ? "auto" : size.trim().toLowerCase(Locale.ROOT);
        if (v.equals("cover") || v.equals("contain")) {
            double sx = aw / (double) nw, sy = ah / (double) nh;
            double sc = v.equals("cover") ? Math.max(sx, sy) : Math.min(sx, sy);
            return new int[] {(int) Math.max(1, Math.round(nw * sc)), (int) Math.max(1, Math.round(nh * sc))};
        }
        List<String> t = CssMath.tokens(v);
        double w = t.isEmpty() ? -1 : len(t.get(0), aw, -1), h = t.size() > 1 ? len(t.get(1), ah, -1) : -1;
        if (w < 0 && h < 0) return new int[] {nw, nh};
        if (w < 0) w = h * nw / nh;                                // 한쪽이 auto 면 비율을 지킨다
        if (h < 0) h = w * nh / nw;
        return new int[] {(int) Math.max(1, Math.round(w)), (int) Math.max(1, Math.round(h))};
    }

    /** 길이(px, 숫자) 또는 퍼센트({@code ref} 기준). {@code auto} 나 읽을 수 없는 값은 {@code def}. */
    private static double len(String tok, double ref, double def) {
        String t = tok.trim().toLowerCase(Locale.ROOT);
        try {
            if (t.endsWith("%")) return Double.parseDouble(t.substring(0, t.length() - 1)) / 100 * ref;
            if (t.endsWith("px")) return Double.parseDouble(t.substring(0, t.length() - 2));
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /**
     * {@code background-position} / {@code object-position}: 키워드, px, %(남는 공간의 비율), {@code right 10px bottom 5px} 같은 가장자리 기준.
     *
     * @param freeW 영역 폭 − 이미지 폭(음수일 수 있다), @param freeH 높이도 같다
     * @return 영역의 왼쪽 위에서 이미지 왼쪽 위까지의 {x, y}
     */
    static double[] position(String value, double freeW, double freeH) {
        double fx = 0, fy = 0, ox = 0, oy = 0;                     // 위치 = 비율 × 남는 공간 + 오프셋
        boolean xSet = false, ySet = false;
        List<String> t = CssMath.tokens(value == null ? "" : value.trim().toLowerCase(Locale.ROOT));
        for (int i = 0; i < t.size(); i++) {
            String k = t.get(i);
            String next = i + 1 < t.size() && !isKeyword(t.get(i + 1)) ? t.get(i + 1) : null;   // 키워드 뒤의 길이 = 그 가장자리에서 떨어진 거리
            switch (k) {
                case "left" -> { fx = 0; xSet = true; if (next != null && t.size() > 2) { ox = lenAbs(next, freeW); i++; } }
                case "right" -> { fx = 1; xSet = true; if (next != null && t.size() > 2) { ox = -lenAbs(next, freeW); i++; } }
                case "top" -> { fy = 0; ySet = true; if (next != null && t.size() > 2) { oy = lenAbs(next, freeH); i++; } }
                case "bottom" -> { fy = 1; ySet = true; if (next != null && t.size() > 2) { oy = -lenAbs(next, freeH); i++; } }
                case "center" -> {
                    if (!xSet && (i == 0 || ySet)) { fx = 0.5; xSet = true; }
                    else { fy = 0.5; ySet = true; }
                }
                default -> {
                    boolean pct = k.endsWith("%");
                    double v = len(k, 1, 0);                        // 퍼센트면 0..1 비율
                    if (!xSet) {
                        if (pct) fx = v; else ox = v;
                        xSet = true;
                    } else {
                        if (pct) fy = v; else oy = v;
                        ySet = true;
                    }
                }
            }
        }
        if (xSet && !ySet && t.size() == 1) fy = 0.5;              // 값이 하나면 다른 축은 가운데
        if (ySet && !xSet) fx = 0.5;
        return new double[] {fx * freeW + ox, fy * freeH + oy};
    }

    private static boolean isKeyword(String s) {
        return s.equals("left") || s.equals("right") || s.equals("top") || s.equals("bottom") || s.equals("center");
    }

    private static double lenAbs(String tok, double free) { return tok.endsWith("%") ? len(tok, 1, 0) * free : len(tok, 1, 0); }

    // ---- object-fit ----

    /**
     * {@code <image>}/{@code <video>} 를 상자 (x, y, w, h) 에 맞추는 방법.
     *
     * @return {화면 x, y, w, h, 텍스처 u, v, 영역 w, h} — 텍스처 좌표는 원래 크기(nw x nh) 기준. {@code fill} 이면 null(상자에 꽉 채워 그린다).
     */
    static float[] objectFit(String fit, String position, int x, int y, int w, int h, int nw, int nh) {
        String f = fit == null ? "fill" : fit.trim().toLowerCase(Locale.ROOT);
        if (f.equals("fill") || w <= 0 || h <= 0 || nw <= 0 || nh <= 0) return null;
        double scale = switch (f) {
            case "contain" -> Math.min(w / (double) nw, h / (double) nh);
            case "cover" -> Math.max(w / (double) nw, h / (double) nh);
            case "scale-down" -> Math.min(1, Math.min(w / (double) nw, h / (double) nh));
            default -> 1;                                           // none
        };
        double iw = nw * scale, ih = nh * scale;                    // 화면에 놓이는 이미지 전체의 크기
        double[] pos = position(position == null ? "50% 50%" : position, w - iw, h - ih);
        double ix = x + pos[0], iy = y + pos[1];
        double dx0 = Math.max(x, ix), dy0 = Math.max(y, iy), dx1 = Math.min(x + w, ix + iw), dy1 = Math.min(y + h, iy + ih);   // 상자 안에 보이는 부분
        if (dx1 <= dx0 || dy1 <= dy0) return new float[] {x, y, 0, 0, 0, 0, 1, 1};
        return new float[] {(float) Math.round(dx0), (float) Math.round(dy0), (float) Math.round(dx1 - dx0), (float) Math.round(dy1 - dy0),
            (float) ((dx0 - ix) / scale), (float) ((dy0 - iy) / scale), (float) Math.max(1, Math.round((dx1 - dx0) / scale)), (float) Math.max(1, Math.round((dy1 - dy0) / scale))};
    }

    // ---- border-image ----

    /**
     * {@code border-image}: 이미지를 9조각(모서리 4, 변 4, 가운데)으로 잘라 테두리에 입힌다. 모서리는 그대로, 변은 늘이거나(stretch) 되풀이한다(repeat/round).
     *
     * @return 그렸으면 true(호출자는 보통 테두리를 그리지 않는다). 이미지가 없거나 아직 크기를 모르면 false.
     */
    static boolean borderImage(UiGfx g, LayoutBox b, StyleMap s, float opacity, boolean button, Function<String, int[]> sizer) {
        String src = urlSource(s.get("border-image-source"));
        if (src == null) return false;
        int[] natural = sizer.apply(src);
        if (natural == null || natural[0] <= 0 || natural[1] <= 0) return false;
        int nw = natural[0], nh = natural[1];
        // 자르는 선(이미지 가장자리에서 안쪽으로): 위, 오른쪽, 아래, 왼쪽
        boolean fill = false;
        List<String> st = new ArrayList<>();
        for (String tok : CssMath.tokens(s.get("border-image-slice", "100%").toLowerCase(Locale.ROOT))) {
            if (tok.equals("fill")) fill = true;
            else st.add(tok);
        }
        int[] slice = four(st, new double[] {nh, nw, nh, nw}, new int[] {nh, nw, nh, nw});
        slice[0] = Math.min(slice[0], nh);
        slice[2] = Math.min(slice[2], nh - Math.min(slice[0], nh));
        slice[3] = Math.min(slice[3], nw);
        slice[1] = Math.min(slice[1], nw - Math.min(slice[3], nw));
        // 화면에서의 테두리 두께: border-image-width(px) → 없으면 border 두께 → 그것도 0 이면 자른 크기 그대로
        Insets bw = s.borderInsets(button ? 1 : 0);
        int[] def = {bw.top(), bw.right(), bw.bottom(), bw.left()};
        if ((def[0] | def[1] | def[2] | def[3]) == 0) def = slice.clone();
        String wv = s.get("border-image-width");
        int[] width = wv == null ? def : four(CssMath.tokens(wv.toLowerCase(Locale.ROOT)), new double[] {b.h, b.w, b.h, b.w}, def);
        int[] out = four(CssMath.tokens(s.get("border-image-outset", "0").toLowerCase(Locale.ROOT)), new double[] {0, 0, 0, 0}, new int[4]);
        int x = b.x - out[3], y = b.y - out[0], w = b.w + out[1] + out[3], h = b.h + out[0] + out[2];
        int top = Math.min(width[0], h), bottom = Math.min(width[2], h - top), left = Math.min(width[3], w), right = Math.min(width[1], w - left);
        List<String> rt = CssMath.tokens(s.get("border-image-repeat", "stretch").toLowerCase(Locale.ROOT));
        String repH = rt.isEmpty() ? "stretch" : rt.get(0), repV = rt.size() > 1 ? rt.get(1) : repH;
        int tint = Math.round(255 * Math.max(0f, Math.min(1f, opacity))) << 24 | 0xFFFFFF;
        if ((tint >>> 24) == 0) return true;
        int midW = w - left - right, midH = h - top - bottom, srcMidW = nw - slice[3] - slice[1], srcMidH = nh - slice[0] - slice[2];
        // 모서리
        piece(g, src, natural, x, y, left, top, 0, 0, slice[3], slice[0], tint);
        piece(g, src, natural, x + w - right, y, right, top, nw - slice[1], 0, slice[1], slice[0], tint);
        piece(g, src, natural, x, y + h - bottom, left, bottom, 0, nh - slice[2], slice[3], slice[2], tint);
        piece(g, src, natural, x + w - right, y + h - bottom, right, bottom, nw - slice[1], nh - slice[2], slice[1], slice[2], tint);
        // 변: 위·아래는 가로로, 왼쪽·오른쪽은 세로로 늘이거나 되풀이
        edge(g, src, natural, x + left, y, midW, top, slice[3], 0, srcMidW, slice[0], repH, true, tint);
        edge(g, src, natural, x + left, y + h - bottom, midW, bottom, slice[3], nh - slice[2], srcMidW, slice[2], repH, true, tint);
        edge(g, src, natural, x, y + top, left, midH, 0, slice[0], slice[3], srcMidH, repV, false, tint);
        edge(g, src, natural, x + w - right, y + top, right, midH, nw - slice[1], slice[0], slice[1], srcMidH, repV, false, tint);
        if (fill) piece(g, src, natural, x + left, y + top, midW, midH, slice[3], slice[0], srcMidW, srcMidH, tint);
        return true;
    }

    private static void piece(UiGfx g, String src, int[] natural, int x, int y, int w, int h, int u, int v, int rw, int rh, int tint) {
        if (w <= 0 || h <= 0 || rw <= 0 || rh <= 0) return;
        g.drawTexture(src, x, y, w, h, u, v, rw, rh, natural[0], natural[1], tint);
    }

    /** 변 하나. {@code along} 이 true 면 가로 방향으로 되풀이한다. 타일의 다른 방향 크기는 테두리 두께에 맞춘다. */
    private static void edge(UiGfx g, String src, int[] natural, int x, int y, int w, int h, int u, int v, int rw, int rh, String repeat, boolean along, int tint) {
        if (w <= 0 || h <= 0 || rw <= 0 || rh <= 0) return;
        if (repeat.equals("stretch")) {
            piece(g, src, natural, x, y, w, h, u, v, rw, rh, tint);
            return;
        }
        int len = along ? w : h, thick = along ? h : w;
        double scale = thick / (double) (along ? rh : rw);          // 두께에 맞춘 배율로 길이 방향 타일 크기를 정한다
        double tile = Math.max(1, (along ? rw : rh) * scale);
        if (repeat.equals("round") || repeat.equals("space")) tile = len / (double) Math.max(1, Math.round(len / tile));   // 개수가 정수가 되게 타일 크기를 조정
        int count = (int) Math.ceil(len / tile - 1e-6);
        if (count > MAX_TILES) {
            piece(g, src, natural, x, y, w, h, u, v, rw, rh, tint);
            return;
        }
        boolean overflow = Math.abs(count * tile - len) > 0.5;
        if (overflow) g.pushClip(x, y, w, h);
        try {
            for (int i = 0; i < count; i++) {
                int a = (int) Math.round(i * tile), z = (int) Math.round((i + 1) * tile);
                if (along) piece(g, src, natural, x + a, y, z - a, h, u, v, rw, rh, tint);
                else piece(g, src, natural, x, y + a, w, z - a, u, v, rw, rh, tint);
            }
        } finally {
            if (overflow) g.popClip();
        }
    }

    /** 1~4개 값(위 오른쪽 아래 왼쪽; px 또는 %)을 넷으로 펼친다. {@code auto} 나 읽을 수 없는 값은 {@code def}. */
    private static int[] four(List<String> t, double[] ref, int[] def) {
        if (t.isEmpty() || t.size() > 4) return def.clone();
        String[] f = switch (t.size()) {
            case 1 -> new String[] {t.get(0), t.get(0), t.get(0), t.get(0)};
            case 2 -> new String[] {t.get(0), t.get(1), t.get(0), t.get(1)};
            case 3 -> new String[] {t.get(0), t.get(1), t.get(2), t.get(1)};
            default -> t.toArray(new String[0]);
        };
        int[] r = new int[4];
        for (int i = 0; i < 4; i++) r[i] = (int) Math.max(0, Math.round(len(f[i], ref[i], def[i])));
        return r;
    }
}
