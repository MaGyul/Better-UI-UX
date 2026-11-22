package dev.magyul.betteruiux.core.layout;

/**
 * {@code <player-model>} 의 크기·자리·시선(screen-replace-plan 5.15·8.3, code-issues 8.5-44). 백엔드 위젯이 쓰고 셈은 여기서 JUnit 으로 확인한다.
 * <ul>
 *   <li>{@code scale} 은 {@value #MIN_SCALE}..{@value #MAX_SCALE} 로 자른다. 전에는 아래쪽만 잘라 오타 하나({@code scale="30000"})로 모델이 화면을 덮었다.</li>
 *   <li>모델은 그림 속 그림(PiP)이라 바닐라가 pose 변환을 따르지 않고 받은 화면 좌표 상자에 그린다. 그래서 지금 변환을 상자에 직접 적용한다:
 *       이동과 같은 비율의 양수 확대(조상의 CSS {@code translate}/{@code scale}, 편집기의 화면 이동)는 상자 모서리와 모델 크기에 반영한다.
 *       회전·기울임·한쪽만 확대·뒤집기는 PiP 로 그릴 수 없어 그리지 않는다({@link #place} 가 null).
 *       {@code scale: 0} 처럼 넓이가 0 이 된 상자도 그리지 않지만 경고하지 않는다({@link #collapsed}). 옮긴 상자가 화면보다 커도 그리지 않는다({@link #fits}).</li>
 *   <li>마우스가 없으면(F8 편집기, 오류 패널 아래, HUD 마우스 키를 떼어 둔 HUD 는 -1 을 넘긴다) 상자 가운데를 본다: 바닐라 각은 {@code atan((가운데 - 마우스) / 40)} 이라
 *       가운데면 두 각이 0 이 되어 정면을 본다. 전에는 -1,-1 을 그대로 넘겨 왼쪽 위를 봤다.</li>
 * </ul>
 */
public final class PlayerModelBox {
    /** {@code scale} 의 기본값과 범위. */
    public static final int DEFAULT_SCALE = 30, MIN_SCALE = 1, MAX_SCALE = 200;
    /** 회전·기울임이 없다고 보는 허용 오차(예: {@code rotate(360deg)} 의 부동소수 찌꺼기). */
    private static final double EPS = 1e-4;

    private PlayerModelBox() {}

    /** {@code scale} 속성 값을 범위로 자른다. */
    public static int scale(int raw) { return Math.max(MIN_SCALE, Math.min(MAX_SCALE, raw)); }

    /** {@code scale} 속성 값이 범위 밖이라 잘리는가(경고용). */
    public static boolean scaleClamped(int raw) { return raw != scale(raw); }

    /** 화면 좌표의 상자 {@code (x0, y0)-(x1, y1)} 와 그 변환을 곱한 모델 크기. */
    public record Placed(int x0, int y0, int x1, int y1, int scale) {
        /** 모델이 볼 x: 실제 마우스, 없으면(음수) 상자 가운데. */
        public float lookX(int mouseX) { return mouseX < 0 ? (x0 + x1) / 2f : mouseX; }

        /** 모델이 볼 y: 실제 마우스, 없으면(음수) 상자 가운데. */
        public float lookY(int mouseY) { return mouseY < 0 ? (y0 + y1) / 2f : mouseY; }
    }

    /**
     * 요소 상자 {@code (x, y, w, h)}(변환 전 좌표)를 지금 변환 {@code pose}(null 이면 없음)로 옮긴 자리. {@code rawScale} 은 속성 값이다(여기서 자른다).
     * 변환이 이동과 같은 비율의 양수 확대뿐이 아니거나 옮긴 상자가 비면 null: 그리지 않는다.
     */
    public static Placed place(Affine pose, int x, int y, int w, int h, int rawScale) {
        Affine p = pose == null ? Affine.IDENTITY : pose;
        if (Math.abs(p.b()) > EPS || Math.abs(p.c()) > EPS) return null;              // 회전·기울임
        double s = p.a();
        if (s <= EPS || Math.abs(p.d() - s) > EPS * Math.max(1, s)) return null;      // 뒤집기·0·한쪽만 확대
        int x0 = (int) Math.round(p.x(x, y)), y0 = (int) Math.round(p.y(x, y));
        int x1 = (int) Math.round(p.x(x + w, y + h)), y1 = (int) Math.round(p.y(x + w, y + h));
        if (x1 <= x0 || y1 <= y0) return null;                                       // 빈 상자: 바닐라 PiP 가 0 크기 텍스처를 만들다 튕긴다
        int scaled = (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(scale(rawScale) * s)));
        return new Placed(x0, y0, x1, y1, scaled);
    }

    /**
     * 요소 상자를 {@code pose} 로 옮긴 모양(외접 사각형)을 반올림하면 비는가. {@link #place} 가 null 이어도 이때는 경고하지 않는다:
     * {@code scale: 0} 에서 커지는 등장 애니메이션이나 한 축이 0 인 변환은 흔하고, 그릴 것이 없을 뿐 잘못이 아니다.
     * 회전·뒤집기·기울임은 넓이가 남아 여기서 거짓이다(경고한다).
     */
    public static boolean collapsed(Affine pose, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return true;
        double[] b = (pose == null ? Affine.IDENTITY : pose).bounds(x, y, w, h);
        return Math.round(b[2]) <= Math.round(b[0]) || Math.round(b[3]) <= Math.round(b[1]);
    }

    /**
     * 옮긴 상자가 화면({@code screenW x screenH}, GUI 좌표)보다 크지 않은가. 바닐라 PiP 는 상자 크기 x GUI 배율의 텍스처를 잘라 내지 않고 만든다
     * ({@code PictureInPictureRenderer.prepare}). 그래서 {@code style="scale: 100"} 이나 아주 큰 {@code width} 하나로 수만 화소 텍스처를 만들다
     * 클라이언트가 멈추거나 튕긴다(서버가 보낸 화면도 그렇다, screen-replace-plan 8.9-7). 크면 그리지 않는다.
     */
    public static boolean fits(Placed p, int screenW, int screenH) {
        return (long) p.x1() - p.x0() <= Math.max(1, screenW) && (long) p.y1() - p.y0() <= Math.max(1, screenH);
    }
}
