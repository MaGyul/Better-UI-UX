package dev.magyul.betteruiux.core.display;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DisplayGeometryTest {
    private static double[] v(double x, double y, double z) { return new double[] {x, y, z}; }

    /** 4x2 블록, 원점에서 오른쪽(+x)과 위(+y)로. */
    private static double flat(double x, double y, double z) { return DisplayGeometry.distance(v(0, 0, 0), v(4, 0, 0), v(0, 2, 0), v(x, y, z)); }

    @Test
    void distanceToTheRectangleNotToItsCentre() {
        assertEquals(0, flat(1, 1, 0), 1e-9);
        assertEquals(0.4, flat(3.9, 0.1, 0.4), 1e-9, "구석 앞: 가운데에서는 멀지만 면에서는 가깝다");
        assertEquals(0.4, flat(3.9, 0.1, -0.4), 1e-9, "뒤쪽");
        assertEquals(3, flat(7, 1, 0), 1e-9, "오른쪽 변");
        assertEquals(1, flat(2, -1, 0), 1e-9, "아래 변");
        assertEquals(5, flat(-3, 6, 0), 1e-9, "모서리");
    }

    @Test
    void slantedAndDegenerateShapes() {
        // transformation 으로 기울어진 평행사변형: (0,0)-(4,0)-(6,2)-(2,2)
        double[] right = v(4, 0, 0), up = v(2, 2, 0);
        assertEquals(0, DisplayGeometry.distance(v(0, 0, 0), right, up, v(5, 1.5, 0)), 1e-9);
        assertEquals(Math.sqrt(2), DisplayGeometry.distance(v(0, 0, 0), right, up, v(0, 2, 0)), 1e-9, "기운 왼쪽 변까지");
        assertEquals(3, DisplayGeometry.distance(v(0, 0, 0), v(0, 0, 0), v(0, 0, 0), v(0, 0, 3)), 1e-9, "점");
        assertEquals(1, DisplayGeometry.distance(v(0, 0, 0), v(4, 0, 0), v(0, 0, 0), v(2, 1, 0)), 1e-9, "선분");
        assertEquals(1, DisplayGeometry.distance(v(0, 0, 0), v(4, 0, 0), v(2, 0, 0), v(7, 0, 0)), 1e-9, "두 변이 나란하다");
    }

    @Test
    void neverFartherThanASampledPoint() {
        var r = new java.util.Random(7);
        for (int i = 0; i < 300; i++) {
            double[] c = rnd(r), a = rnd(r), b = rnd(r), p = rnd(r);
            double got = DisplayGeometry.distance(c, a, b, p), best = Double.MAX_VALUE;
            for (int s = 0; s <= 40; s++) {
                for (int t = 0; t <= 40; t++) {
                    double u = s / 40.0, w = t / 40.0;
                    best = Math.min(best, Math.hypot(Math.hypot(c[0] + a[0] * u + b[0] * w - p[0], c[1] + a[1] * u + b[1] * w - p[1]), c[2] + a[2] * u + b[2] * w - p[2]));
                }
            }
            assertEquals(best, got, 0.35);
            org.junit.jupiter.api.Assertions.assertTrue(got <= best + 1e-9);
        }
    }

    private static double[] rnd(java.util.Random r) { return v(r.nextDouble() * 8 - 4, r.nextDouble() * 8 - 4, r.nextDouble() * 8 - 4); }
}
