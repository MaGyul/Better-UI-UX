package dev.magyul.betteruiux.core.display;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 월드에 놓인 UI 의 예산(F13b, D51). 상태가 없는 순수 함수라 단위 시험한다. 시각과 주기는 나노초, 거리는 블록이다.
 */
public final class DisplayBudget {
    private DisplayBudget() {}

    /** 한 프레임에 다시 그리는 표면 수(F13a 에서 잰 값으로 정했다). */
    public static final int PER_FRAME = 8;

    /** 느려도 이만큼은 갱신한다(초당). 1.5초 넘게 안 그린 문서의 영상을 정리하는 안전망에 걸리지 않는 값이기도 하다. */
    static final int MIN_FPS = 2;

    /** 텍스처 점 하나의 바이트 수: 색 4 + 깊이 4. */
    static final int BYTES_PER_TEXEL = 8;

    /**
     * 화면에서 차지하는 비율(대략): 긴 변의 길이(블록)를 그 거리에서 화면 높이에 보이는 길이로 나눈 값. 시야각은 기본값 70도로 본다.
     */
    public static double coverage(double longestSide, double distance) {
        return longestSide / (2 * Math.max(distance, 0.5) * 0.7002);       // tan(35도)
    }

    /** 이만큼 보일 때의 갱신 주기(나노초). 크게 보일수록 자주. */
    public static long interval(double coverage, int maxFps) {
        int divide = coverage >= 0.25 ? 1 : coverage >= 0.10 ? 2 : coverage >= 0.04 ? 4 : 8;
        int fps = Math.max(Math.min(MIN_FPS, Math.max(1, maxFps)), maxFps / divide);
        return 1_000_000_000L / fps;
    }

    /**
     * 다시 그릴 후보 하나.
     *
     * @param last 마지막으로 그린 시각. 아직 그린 적이 없으면 {@link #NEVER}
     */
    public record Candidate<T>(T item, long last, long interval, double distance) {}

    public static final long NEVER = Long.MIN_VALUE;

    /**
     * 이번 프레임에 다시 그릴 것(그릴 차례대로, 많아야 {@code max}). 그린 적이 없는 것을 가까운 순으로 먼저, 그다음 자기 주기에 비해 오래 밀린 것부터 고른다.
     * 밀린 비율은 기다릴수록 커지므로 어느 것도 계속 밀리지 않는다. 프레임 간격이 주기에 딱 떨어지지 않아 한 프레임씩 늦는 일이 없게 주기의 90% 가 지나면 차례로 본다.
     */
    public static <T> List<T> choose(List<Candidate<T>> candidates, long now, int max) {
        List<Candidate<T>> due = new ArrayList<>();
        for (Candidate<T> c : candidates) if (c.last() == NEVER || now - c.last() >= c.interval() * 0.9) due.add(c);
        due.sort(Comparator.<Candidate<T>>comparingDouble(c -> -lateness(c, now)).thenComparingDouble(Candidate::distance));
        List<T> out = new ArrayList<>();
        for (int i = 0; i < due.size() && i < max; i++) out.add(due.get(i).item());
        return out;
    }

    private static double lateness(Candidate<?> c, long now) {
        return c.last() == NEVER ? Double.POSITIVE_INFINITY : (double) (now - c.last()) / c.interval();
    }

    /** 가까운 것부터 {@code max} 개만 남긴다. 결과는 먼 것부터(월드에 그리는 차례). 거리가 같으면 받은 차례를 지킨다. */
    public static <T> List<T> visible(List<T> all, java.util.function.ToDoubleFunction<T> distance, int max) {
        List<T> near = new ArrayList<>(all);
        near.sort(Comparator.comparingDouble(distance));
        List<T> kept = new ArrayList<>(near.subList(0, Math.min(Math.max(0, max), near.size())));
        kept.sort(Comparator.comparingDouble(distance).reversed());
        return kept;
    }

    /** 이 크기(GUI px)와 배율의 텍스처가 쓰는 바이트 수(색 + 깊이). */
    public static long bytes(int width, int height, int scale) {
        return (long) width * scale * height * scale * BYTES_PER_TEXEL;
    }

    /** 텍스처를 가질 표면 하나. {@code idle} 은 안 보인 지 얼마나 되었는가(보이는 중이면 0). */
    public record Texture<T>(T item, long bytes, boolean visible, double distance, boolean held, long idle) {}

    /**
     * 텍스처를 가질 표면. 보이는 것을 가까운 순으로 상한까지 채우고(큰 것 하나가 안 들어가면 건너뛰고 다음을 본다), 남는 자리에 이미 가진 안 보이는 것을
     * 최근에 보인 순으로 {@code maxIdle} 까지 둔다. 여기 없는 표면은 텍스처를 놓는다.
     */
    public static <T> List<T> keepTextures(List<Texture<T>> all, long maxBytes, long maxIdle) {
        List<Texture<T>> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.<Texture<T>, Boolean>comparing(t -> !t.visible())
                .thenComparingDouble(t -> t.visible() ? t.distance() : t.idle()));
        List<T> out = new ArrayList<>();
        long used = 0;
        for (Texture<T> t : sorted) {
            if (!t.visible() && (!t.held() || t.idle() > maxIdle)) continue;
            if (used + t.bytes() > maxBytes) continue;
            used += t.bytes();
            out.add(t.item());
        }
        return out;
    }
}
