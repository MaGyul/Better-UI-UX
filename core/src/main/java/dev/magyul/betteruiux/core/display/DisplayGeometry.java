package dev.magyul.betteruiux.core.display;

/** 월드에 놓인 사각형(F13)의 계산. 점과 벡터는 {@code {x, y, z}} 다. */
public final class DisplayGeometry {
    private DisplayGeometry() {}

    /**
     * 점에서 평행사변형(모서리 {@code corner} 에서 {@code right} 와 {@code up} 으로 뻗은)까지의 가장 짧은 거리.
     * {@code transformation} 이 사각형을 기울일 수 있으므로 두 변이 직각이라고 보지 않는다. 넓이가 0 이어도 된다.
     */
    public static double distance(double[] corner, double[] right, double[] up, double[] point) {
        double[] d = {point[0] - corner[0], point[1] - corner[1], point[2] - corner[2]};
        double rr = dot(right, right), uu = dot(up, up), ru = dot(right, up), dr = dot(d, right), du = dot(d, up), det = rr * uu - ru * ru;
        if (det > 1e-12 * rr * uu) {
            double s = (dr * uu - du * ru) / det, t = (du * rr - dr * ru) / det;
            if (s >= 0 && s <= 1 && t >= 0 && t <= 1) return length(d, right, s, up, t);                 // 점의 발이 안쪽에 있다
        }
        double best = Double.POSITIVE_INFINITY;
        for (int side = 0; side <= 1; side++) {                                                         // 아니면 네 변 가운데 가장 가까운 곳
            best = Math.min(best, length(d, right, unit((dr - side * ru) / rr), up, side));
            best = Math.min(best, length(d, right, side, up, unit((du - side * ru) / uu)));
        }
        return best;
    }

    private static double unit(double v) { return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v)); }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    private static double length(double[] d, double[] right, double s, double[] up, double t) {
        double x = d[0] - right[0] * s - up[0] * t, y = d[1] - right[1] * s - up[1] * t, z = d[2] - right[2] * s - up[2] * t;
        return Math.sqrt(x * x + y * y + z * z);
    }
}
