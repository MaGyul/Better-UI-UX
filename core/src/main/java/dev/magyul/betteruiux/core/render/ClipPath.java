package dev.magyul.betteruiux.core.render;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.style.CssMath;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code clip-path}: {@code inset()}, {@code circle()}, {@code ellipse()} 를 사각형 클립 몇 개로 바꾼다. 페인터는 그 사각형마다 클립을 걸고
 * 상자(와 자손)를 다시 그린다 — 둥근 {@code overflow: hidden} 과 같은 방식이라 가장자리는 계단 모양이고(안티앨리어싱 없음) 띠 수는 상한이 있다.
 * {@code polygon()}/{@code path()} 는 지원하지 않는다.
 */
final class ClipPath {
    private ClipPath() {}

    /** 원/타원을 나누는 띠의 수(= 자손을 다시 그리는 횟수의 상한). */
    static final int BANDS = 12;

    /**
     * @return 보이는 영역을 덮는 사각형 {x, y, w, h} 목록. 클립이 없거나 읽을 수 없으면 null(자르지 않는다), 아무것도 보이지 않으면 빈 목록.
     */
    static List<int[]> strips(String value, LayoutBox b) {
        if (value == null) return null;
        String v = value.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("none")) return null;
        int open = v.indexOf('(');
        if (open <= 0 || !v.endsWith(")")) return null;
        String name = v.substring(0, open).trim().toLowerCase(Locale.ROOT);
        List<String> args = CssMath.tokens(v.substring(open + 1, v.length() - 1).trim().toLowerCase(Locale.ROOT).replace(",", " "));
        try {
            return switch (name) {
                case "inset" -> inset(args, b);
                case "circle" -> ellipse(args, b, true);
                case "ellipse" -> ellipse(args, b, false);
                default -> null;
            };
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double len(String tok, double ref) {
        if (tok.endsWith("%")) return Double.parseDouble(tok.substring(0, tok.length() - 1)) / 100 * ref;
        return Double.parseDouble(tok.endsWith("px") ? tok.substring(0, tok.length() - 2) : tok);
    }

    /** {@code inset(위 [오른쪽 [아래 [왼쪽]]] [round 반지름…])}. */
    private static List<int[]> inset(List<String> args, LayoutBox b) {
        int roundAt = args.indexOf("round");
        List<String> sides = roundAt < 0 ? args : args.subList(0, roundAt);
        if (sides.isEmpty() || sides.size() > 4) return null;
        String[] f = switch (sides.size()) {
            case 1 -> new String[] {sides.get(0), sides.get(0), sides.get(0), sides.get(0)};
            case 2 -> new String[] {sides.get(0), sides.get(1), sides.get(0), sides.get(1)};
            case 3 -> new String[] {sides.get(0), sides.get(1), sides.get(2), sides.get(1)};
            default -> sides.toArray(new String[0]);
        };
        int top = (int) Math.round(len(f[0], b.h)), right = (int) Math.round(len(f[1], b.w));
        int bottom = (int) Math.round(len(f[2], b.h)), left = (int) Math.round(len(f[3], b.w));
        int x = b.x + left, y = b.y + top, w = b.w - left - right, h = b.h - top - bottom;
        List<int[]> out = new ArrayList<>();
        if (w <= 0 || h <= 0) return out;
        if (roundAt >= 0 && roundAt + 1 < args.size()) {
            List<String> r = args.subList(roundAt + 1, args.size());
            int[] q = new int[4];
            for (int i = 0; i < 4; i++) {
                String tok = r.get(switch (r.size()) {
                    case 1 -> 0;
                    case 2 -> i % 2;
                    case 3 -> i == 3 ? 1 : i;
                    default -> Math.min(i, r.size() - 1);
                });
                q[i] = (int) Math.max(0, Math.round(len(tok, Math.min(w, h))));
            }
            BoxPainter.Radii radii = new BoxPainter.Radii(q[0], q[1], q[2], q[3]).fit(w, h);
            if (!radii.none()) return BoxPainter.clipStrips(x, y, w, h, radii);
        }
        out.add(new int[] {x, y, w, h});
        return out;
    }

    /** {@code circle([반지름] [at x y])} / {@code ellipse([rx ry] [at x y])}. 반지름은 px, %, closest-side(기본), farthest-side. */
    private static List<int[]> ellipse(List<String> args, LayoutBox b, boolean circle) {
        int at = args.indexOf("at");
        List<String> radii = at < 0 ? args : args.subList(0, at);
        double[] c = at < 0 ? new double[] {b.w / 2.0, b.h / 2.0}
                : Backgrounds.position(String.join(" ", args.subList(at + 1, args.size())), b.w, b.h);
        double cx = c[0], cy = c[1];
        double nearX = Math.min(cx, b.w - cx), farX = Math.max(cx, b.w - cx), nearY = Math.min(cy, b.h - cy), farY = Math.max(cy, b.h - cy);
        double rx, ry;
        if (circle) {
            String r = radii.isEmpty() ? "closest-side" : radii.get(0);
            double v = switch (r) {
                case "closest-side" -> Math.min(nearX, nearY);
                case "farthest-side" -> Math.max(farX, farY);
                default -> len(r, Math.sqrt((double) b.w * b.w + (double) b.h * b.h) / Math.sqrt(2));
            };
            rx = ry = v;
        } else {
            String a = radii.isEmpty() ? "closest-side" : radii.get(0), z = radii.size() > 1 ? radii.get(1) : a;
            rx = a.equals("closest-side") ? nearX : a.equals("farthest-side") ? farX : len(a, b.w);
            ry = z.equals("closest-side") ? nearY : z.equals("farthest-side") ? farY : len(z, b.h);
        }
        List<int[]> out = new ArrayList<>();
        if (rx <= 0 || ry <= 0) return out;
        // 세로로 BANDS 개의 띠로 나누고, 띠마다 모양 안에 완전히 들어가는 폭(띠의 위·아래 끝 중 좁은 쪽)을 쓴다 → 모양 밖으로 새지 않는다.
        int y0 = (int) Math.ceil(cy - ry), y1 = (int) Math.floor(cy + ry);
        int bands = Math.max(1, Math.min(BANDS, y1 - y0));
        for (int k = 0; k < bands; k++) {
            int a = y0 + (y1 - y0) * k / bands, z = y0 + (y1 - y0) * (k + 1) / bands;
            if (z <= a) continue;
            double half = Math.min(halfWidth(a + 0.5, cy, rx, ry), halfWidth(z - 0.5, cy, rx, ry));
            int x0 = (int) Math.ceil(cx - half), x1 = (int) Math.floor(cx + half);
            if (x1 > x0) out.add(new int[] {b.x + x0, b.y + a, x1 - x0, z - a});
        }
        return out;
    }

    private static double halfWidth(double y, double cy, double rx, double ry) {
        double t = (y - cy) / ry;
        return t * t >= 1 ? 0 : rx * Math.sqrt(1 - t * t);
    }
}
