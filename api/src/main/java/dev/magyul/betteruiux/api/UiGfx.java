package dev.magyul.betteruiux.api;

/**
 * 자체 렌더 API. 마인크래프트(GuiGraphics/Blaze3D)를 몰라도 UI를 그릴 수 있게 하는 최소 명령 집합.
 * 좌표는 GUI scale이 적용된 "GUI 픽셀" 단위, 색상은 0xAARRGGBB.
 * 백엔드(버전별)가 이 인터페이스를 구현한다. {@link DrawList} 는 명령을 기록만 하는 구현이다.
 */
public interface UiGfx {
    void fillRect(int x, int y, int w, int h, int argb);

    /** 위→아래 세로 그라데이션 사각형. */
    void fillGradient(int x, int y, int w, int h, int topArgb, int bottomArgb);

    /** texture 는 "namespace:path" 형태 식별자. (u,v,regionW,regionH)는 텍스처(texW x texH) 안의 영역. */
    void drawTexture(String texture, int x, int y, int w, int h,
                     float u, float v, int regionW, int regionH, int texW, int texH, int argb);

    /**
     * 텍스처를 그리되 픽셀마다 색 행렬을 적용한다({@code filter: grayscale(1)} 등). {@code colorMatrix} 는 12칸: 행마다 {r, g, b, 상수}
     * ({@code r' = m0·r + m1·g + m2·b + m3} …, 색은 0..1). 지원하지 않는 구현은 밝기만 줄이는 행렬이면 틴트로 흉내 내고, 그 밖에는 필터 없이 그린다.
     */
    default void drawTextureFiltered(String texture, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH,
                                     int argb, float[] colorMatrix) {
        float[] m = colorMatrix;
        boolean scalar = m != null && m.length == 12 && m[0] == m[5] && m[0] == m[10] && m[0] >= 0 && m[0] <= 1
                && m[1] == 0 && m[2] == 0 && m[3] == 0 && m[4] == 0 && m[6] == 0 && m[7] == 0 && m[8] == 0 && m[9] == 0 && m[11] == 0;
        if (scalar) {
            int r = Math.round((argb >> 16 & 255) * m[0]), g = Math.round((argb >> 8 & 255) * m[0]), b = Math.round((argb & 255) * m[0]);
            argb = argb & 0xFF000000 | r << 16 | g << 8 | b;
        }
        drawTexture(texture, x, y, w, h, u, v, regionW, regionH, texW, texH, argb);
    }

    /** 이 구현이 다른 {@link UiGfx} 를 감싼 것이면 맨 안쪽의 실제 구현(백엔드 전용 기능을 쓰려는 위젯용). 보통은 자기 자신. */
    default UiGfx unwrapped() { return this; }

    void drawText(String text, int x, int y, int argb, boolean shadow);

    /**
     * 기울임/글꼴을 바꿔 그리는 글자. 지원하지 않는 구현은 기본 {@link #drawText} 로 대신 그린다.
     * @param font {@code minecraft:uniform} 같은 글꼴 id(null 이면 기본)
     */
    default void drawStyledText(String text, int x, int y, int argb, boolean shadow, boolean italic, String font) {
        drawText(text, x, y, argb, shadow);
    }

    /**
     * 모서리 반지름이 (왼쪽 위, 오른쪽 위, 오른쪽 아래, 왼쪽 아래) 각각 {@code tl tr br bl} 인 둥근 사각형을 (가장자리가 부드럽게) 한 번에 그린다. 지원하지 않으면(또는 지금 못 그리면) 아무것도 그리지 않고
     * false 를 돌려주며, 호출자는 사각형 여러 개로 근사해서 그린다.
     */
    default boolean fillRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int argb) { return false; }

    /** 둥근 사각형의 테두리 고리(안쪽으로 {@code thickness} 두께, 부드러운 가장자리). 지원하지 않으면 false. */
    default boolean strokeRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int thickness, int argb) { return false; }

    /**
     * 둥근 사각형(x,y,w,h)의 바깥 그림자: 가장자리에서 {@code blur} 만큼 부드럽게 퍼진다(그림자는 사각형 밖으로 blur 만큼 더 그려진다).
     * 지원하지 않으면 false.
     */
    default boolean shadowRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int blur, int argb) { return false; }

    /**
     * 둥근 사각형을 그라디언트({@link GradientSpec}: 선형/각도/방사형/원뿔, 반복)로 채운다(부드러운 가장자리). 지원하지 않으면 false.
     */
    default boolean fillRoundGradient(int x, int y, int w, int h, int tl, int tr, int br, int bl, GradientSpec spec) { return false; }

    /**
     * 팩 GLSL 셰이더로 둥근 사각형을 채운다(F10f, {@link ShaderSpec}). 지원하지 않거나(셰이더 애드온 없음, 끔) 셰이더를 쓸 수 없으면 아무것도 그리지 않고 false.
     *
     * @param opacity 요소의 불투명도(0~1)
     */
    default boolean drawShader(ShaderSpec spec, int x, int y, int w, int h, int tl, int tr, int br, int bl, float opacity) { return false; }

    /**
     * 이미지(텍스처 전체)를 팩 GLSL 셰이더를 거쳐 그린다(CSS {@code image-shader}, F10f): 셰이더는 그 이미지를 {@code uImage} 로 아무 위치나 읽는다.
     * 지원하지 않거나 쓸 수 없으면 아무것도 그리지 않고 false(호출자가 이미지를 그대로 그린다).
     */
    default boolean drawImageShader(ShaderSpec spec, String texture, int x, int y, int w, int h, int tl, int tr, int br, int bl, float opacity) { return false; }

    /**
     * 텍스처(이미지/영상) 전체를 둥근 사각형 모양으로 잘라 그린다(부드러운 가장자리). 텍스처의 일부 영역(uv)은 지원하지 않는다.
     * 지원하지 않으면 아무것도 그리지 않고 false.
     */
    default boolean drawRoundTexture(String texture, int x, int y, int w, int h, int tl, int tr, int br, int bl, int argb) { return false; }

    /**
     * 둥근 사각형(x,y,w,h) 안쪽 그림자({@code inset}): 모양을 ({@code ox},{@code oy}) 만큼 옮기고 {@code spread} 만큼 줄인 구멍 밖이 {@code blur} 만큼
     * 부드럽게 칠해진다. 사각형 밖은 칠하지 않는다. 지원하지 않으면 false.
     */
    default boolean insetShadowRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int ox, int oy, int blur, int spread, int argb) { return false; }

    /** 이후 그리기를 사각형 안으로 제한한다. 중첩 가능, {@link #popClip()} 으로 복원. */
    void pushClip(int x, int y, int w, int h);

    void popClip();

    /**
     * 이후 그리기에 변환을 적용한다: 이동(tx,ty) → (originX,originY) 기준 확대(scale)·회전(rotateDeg, 시계방향).
     * 중첩 가능, {@link #popTransform()} 으로 복원. 입력(히트 테스트)에는 반영되지 않는다.
     */
    void pushTransform(float tx, float ty, float scale, float rotateDeg, float originX, float originY);

    void popTransform();

    /**
     * 이후 그리기에 일반 2D 아핀 변환을 적용한다: {@code x' = a·x + c·y + e}, {@code y' = b·x + d·y + f} (CSS {@code matrix()} 와 같은 순서).
     * 기울이기(skew)나 가로세로가 다른 확대처럼 {@link #pushTransform} 으로 표현할 수 없는 변환에 쓴다. {@link #popTransform()} 으로 복원한다.
     * 지원하지 않는 구현은 이동·균일 확대·회전으로 근사한다(기울이기와 축별 확대는 사라진다).
     */
    default void pushMatrix(float a, float b, float c, float d, float e, float f) {
        float scale = (float) Math.sqrt(Math.abs(a * d - b * c));
        pushTransform(e, f, scale, (float) Math.toDegrees(Math.atan2(b, a)), 0f, 0f);
    }

    /**
     * 지금까지 그려진 것(월드, 앞서 그린 배경 레이어 등)을 블러 처리한다. 이후에 그리는 것은 블러되지 않는다.
     * 게임의 "메뉴 배경 블러" 옵션이 꺼져 있으면 아무 일도 하지 않을 수 있다.
     */
    void blurBackground();

    /** 아이템 아이콘(16x16)을 그린다. {@code itemId} 는 {@code minecraft:diamond} 형식, count 가 2 이상이면 개수도 표시한다. */
    void drawItem(String itemId, int x, int y, int count);

    /**
     * 반투명 아이템({@code opacity} 0~1, 개수 글자·내구도 막대도 같이). 반투명을 그리지 못하는 구현은 절반 아래면 그리지 않고 그 위면 불투명하게 그린다.
     */
    default void drawItem(String itemId, int x, int y, int count, float opacity) {
        if (opacity >= 0.5f) drawItem(itemId, x, y, count);
    }

    /** 감싼 구현이 덧씌우는 불투명도(반투명 아이템처럼 백엔드가 직접 그리는 것에 쓴다). 보통은 1. */
    default float opacity() { return 1f; }

    /** 이번 프레임의 마우스 포인터 모양을 요청한다. 한 프레임에 여러 번 호출하면 마지막 요청이 적용된다. */
    void requestCursor(Cursor cursor);
}
