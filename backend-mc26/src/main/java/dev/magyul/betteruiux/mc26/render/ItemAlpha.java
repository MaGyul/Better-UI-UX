package dev.magyul.betteruiux.mc26.render;

/**
 * 반투명 아이템(F10c). 26.3 GUI 는 아이템을 아이템 아틀라스 텍스처에 먼저 그리고 그 조각을 붙이는데, 붙일 때 색이 {@code 0xFFFFFFFF} 로 고정이라
 * 불투명했다. 아이템을 그리는 동안 {@link #run} 으로 불투명도를 정하면 믹스인이 그 아이템의 그리기 상태({@code GuiItemRenderState})에 적어 두고,
 * 아틀라스에서 붙일 때 미리 곱한 색({@code GUI_TEXTURED_PREMULTIPLIED_ALPHA})으로, 개수 글자·내구도 막대·쿨다운은 색의 알파로 곱한다.
 * 렌더 스레드에서만 쓴다. 큰 아이템(아틀라스 밖, {@code OversizedItemRenderer})은 불투명하다.
 */
public final class ItemAlpha {
    private static float current = 1f;

    private ItemAlpha() {}

    /** 지금 그리는 아이템의 불투명도(정하지 않았으면 1). */
    public static float current() { return current; }

    /** {@code body} 가 그리는 아이템을 {@code opacity} 로(겹치면 곱한다). */
    public static void run(float opacity, Runnable body) {
        float prev = current;
        current = prev * Math.max(0f, Math.min(1f, opacity));
        try {
            body.run();
        } finally {
            current = prev;
        }
    }

    /** 장식(글자·막대)의 색에 지금 불투명도를 곱한다. */
    public static int apply(int argb) {
        if (current >= 1f) return argb;
        int a = Math.round((argb >>> 24) * current);
        return a << 24 | argb & 0xFFFFFF;
    }

    /** 아틀라스 조각을 붙일 때의 색: 미리 곱한 알파 파이프라인이라 RGB 도 같은 값을 곱한다. */
    public static int premultiplied(float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255);
        return a << 24 | a << 16 | a << 8 | a;
    }

    /** 믹스인이 그리기 상태에 불투명도를 적는 자리. */
    public interface Holder {
        float betteruiux$alpha();

        void betteruiux$setAlpha(float alpha);
    }
}
