package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.api.Cursor;
import dev.magyul.betteruiux.api.GradientSpec;
import dev.magyul.betteruiux.api.UiGfx;

/**
 * {@code filter} 가 걸린 가지를 그릴 때 쓰는 {@link UiGfx}: 지나가는 모든 색에 색 행렬과 불투명도 배율을 적용해 아래 구현에 넘긴다.
 * 단색·그라디언트·글자·그림자는 색만 바꾸면 정확하고, 텍스처(이미지)는 픽셀마다 바꿔야 하므로 {@link UiGfx#drawTextureFiltered} 로 넘긴다.
 * 필터가 겹치면(부모와 자식) 프록시가 겹쳐서 안쪽 것부터 차례로 적용된다.
 */
final class FilterGfx implements UiGfx {
    private final UiGfx g;
    private final float[] m;
    private final float alpha;

    FilterGfx(UiGfx g, float[] matrix, float alpha) {
        this.g = g;
        this.m = matrix;
        this.alpha = alpha;
    }

    private int c(int argb) { return Filter.apply(m, alpha, argb); }

    /** 텍스처의 틴트는 불투명도만 여기서 바꾸고, 색은 픽셀 단위로 바꾸게 행렬을 넘긴다. */
    private int tint(int argb) { return Filter.apply(null, alpha, argb); }

    @Override public UiGfx unwrapped() { return g.unwrapped(); }

    @Override public void fillRect(int x, int y, int w, int h, int argb) { g.fillRect(x, y, w, h, c(argb)); }

    @Override public void fillGradient(int x, int y, int w, int h, int topArgb, int bottomArgb) { g.fillGradient(x, y, w, h, c(topArgb), c(bottomArgb)); }

    @Override
    public void drawTexture(String texture, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH, int argb) {
        if (m == null) g.drawTexture(texture, x, y, w, h, u, v, regionW, regionH, texW, texH, tint(argb));
        else g.drawTextureFiltered(texture, x, y, w, h, u, v, regionW, regionH, texW, texH, tint(argb), m);
    }

    @Override
    public void drawTextureFiltered(String texture, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH, int argb, float[] matrix) {
        g.drawTextureFiltered(texture, x, y, w, h, u, v, regionW, regionH, texW, texH, tint(argb), m == null ? matrix : Filter.mul(m, matrix));
    }

    @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { g.drawText(text, x, y, c(argb), shadow); }

    @Override
    public void drawStyledText(String text, int x, int y, int argb, boolean shadow, boolean italic, String font) {
        g.drawStyledText(text, x, y, c(argb), shadow, italic, font);
    }

    @Override public boolean fillRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int argb) {
        return g.fillRoundRect(x, y, w, h, tl, tr, br, bl, c(argb));
    }

    @Override public boolean strokeRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int thickness, int argb) {
        return g.strokeRoundRect(x, y, w, h, tl, tr, br, bl, thickness, c(argb));
    }

    @Override public boolean shadowRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int blur, int argb) {
        return g.shadowRoundRect(x, y, w, h, tl, tr, br, bl, blur, c(argb));
    }

    /** 그라디언트는 색 행렬만 색에 굽고, 불투명도는 {@link GradientSpec#opacity()} 에 곱한다(필터 opacity 를 움직여도 색 띠가 그대로다). */
    @Override public boolean fillRoundGradient(int x, int y, int w, int h, int tl, int tr, int br, int bl, GradientSpec spec) {
        GradientSpec s = spec;
        if (m != null) {
            int[] colors = spec.colors().clone();
            for (int i = 0; i < colors.length; i++) colors[i] = Filter.apply(m, 1f, colors[i]);
            s = s.withColors(colors);
        }
        if (alpha < 1f) s = s.withOpacity(s.opacity() * alpha);
        return g.fillRoundGradient(x, y, w, h, tl, tr, br, bl, s);
    }

    /** 둥글게 자른 텍스처는 필터를 입힐 수 없어 false 를 돌려준다 → 호출자가 사각형 조각(필터 적용)으로 나누어 그린다. */
    @Override public boolean drawRoundTexture(String texture, int x, int y, int w, int h, int tl, int tr, int br, int bl, int argb) {
        return m == null && g.drawRoundTexture(texture, x, y, w, h, tl, tr, br, bl, tint(argb));
    }

    @Override public boolean insetShadowRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int ox, int oy, int blur, int spread, int argb) {
        return g.insetShadowRoundRect(x, y, w, h, tl, tr, br, bl, ox, oy, blur, spread, c(argb));
    }

    @Override public void pushClip(int x, int y, int w, int h) { g.pushClip(x, y, w, h); }

    @Override public void popClip() { g.popClip(); }

    @Override public void pushTransform(float tx, float ty, float scale, float rotateDeg, float originX, float originY) {
        g.pushTransform(tx, ty, scale, rotateDeg, originX, originY);
    }

    @Override public void popTransform() { g.popTransform(); }

    @Override public void pushMatrix(float a, float b, float c, float d, float e, float f) { g.pushMatrix(a, b, c, d, e, f); }

    @Override public void blurBackground() { g.blurBackground(); }

    /** 아이템은 이 불투명도를 곱해 안쪽 구현에 넘긴다(반투명을 못 그리는 구현은 절반 아래에서 숨긴다). */
    @Override public void drawItem(String itemId, int x, int y, int count) { g.drawItem(itemId, x, y, count, alpha); }

    @Override public void drawItem(String itemId, int x, int y, int count, float opacity) { g.drawItem(itemId, x, y, count, alpha * opacity); }

    @Override public float opacity() { return alpha * g.opacity(); }

    @Override public void requestCursor(Cursor cursor) { g.requestCursor(cursor); }
}
