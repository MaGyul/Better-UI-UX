package dev.magyul.betteruiux.core.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.display.DisplayBudget.Candidate;
import dev.magyul.betteruiux.core.display.DisplayBudget.Texture;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DisplayBudgetTest {
    private static final long MS = 1_000_000L, SECOND = 1000 * MS;

    @Test void refreshRateFollowsApparentSize() {
        assertEquals(SECOND / 30, DisplayBudget.interval(0.5, 30));
        assertEquals(SECOND / 15, DisplayBudget.interval(0.2, 30));
        assertEquals(SECOND / 7, DisplayBudget.interval(0.05, 30));
        assertEquals(SECOND / 3, DisplayBudget.interval(0.01, 30));
        assertEquals(SECOND / 2, DisplayBudget.interval(0.01, 10), "적어도 초당 2번");
        assertEquals(SECOND, DisplayBudget.interval(0.01, 1), "maxFps 가 더 작으면 그것을 따른다");
        assertTrue(DisplayBudget.coverage(4, 4) > DisplayBudget.coverage(4, 40), "멀수록 작게 보인다");
        assertTrue(Double.isFinite(DisplayBudget.coverage(4, 0)));
    }

    @Test void firstPaintGoesNearestFirstThenTheMostOverdue() {
        long now = 10 * SECOND;
        List<Candidate<String>> c = List.of(
                new Candidate<>("late", now - 200 * MS, 33 * MS, 5),
                new Candidate<>("very late", now - 400 * MS, 33 * MS, 50),
                new Candidate<>("not due", now - 10 * MS, 33 * MS, 1),
                new Candidate<>("new far", DisplayBudget.NEVER, 33 * MS, 30),
                new Candidate<>("new near", DisplayBudget.NEVER, 33 * MS, 3));
        assertEquals(List.of("new near", "new far", "very late", "late"), DisplayBudget.choose(c, now, 8));
        assertEquals(List.of("new near", "new far"), DisplayBudget.choose(c, now, 2), "상한");
        assertEquals(List.of(), DisplayBudget.choose(c, now, 0));
    }

    /** 자리보다 표면이 많아도 어느 것도 계속 밀리지 않는다. */
    @Test void nothingStarves() {
        int n = 32, perFrame = 4;
        long frame = 16_666_667L;
        Map<Integer, Long> last = new HashMap<>();
        Map<Integer, Long> worst = new HashMap<>();
        for (int f = 1; f <= 600; f++) {
            long now = f * frame;
            List<Candidate<Integer>> c = new ArrayList<>();
            for (int i = 0; i < n; i++) c.add(new Candidate<>(i, last.getOrDefault(i, DisplayBudget.NEVER), SECOND / (i % 2 == 0 ? 30 : 3), i));
            List<Integer> chosen = DisplayBudget.choose(c, now, perFrame);
            assertTrue(chosen.size() <= perFrame);
            for (int i : chosen) {
                if (last.containsKey(i)) worst.merge(i, now - last.get(i), Math::max);
                last.put(i, now);
            }
        }
        assertEquals(n, worst.size(), "모두 여러 번 그려진다");
        for (var e : worst.entrySet()) assertTrue(e.getValue() < SECOND, e.getKey() + " 가 " + e.getValue() / MS + "ms 밀렸다");
    }

    /** 60fps 화면에서 초당 30번은 두 프레임마다 한 번이다(프레임 시각이 조금 흔들려도). */
    @Test void cadenceSurvivesFrameJitter() {
        long last = DisplayBudget.NEVER;
        int painted = 0;
        for (int f = 0; f < 120; f++) {
            long now = SECOND + f * 16_666_667L + (f % 3 - 1) * 400_000L;
            if (!DisplayBudget.choose(List.of(new Candidate<>("a", last, SECOND / 30, 1)), now, 8).isEmpty()) {
                last = now;
                painted++;
            }
        }
        assertEquals(60, painted);
    }

    @Test void visibleKeepsTheNearestAndDrawsFarFirst() {
        assertEquals(List.of(3.0, 2.0, 1.0), DisplayBudget.visible(List.of(9.0, 1.0, 3.0, 2.0, 5.0), d -> d, 3));
        assertEquals(List.of(), DisplayBudget.visible(List.of(1.0), d -> d, 0));
        assertEquals(List.of(2.0, 1.0), DisplayBudget.visible(List.of(1.0, 2.0), d -> d, 32));
    }

    @Test void texturesGoToTheNearestWithinTheLimit() {
        assertEquals(320L * 2 * 180 * 2 * 8, DisplayBudget.bytes(320, 180, 2));
        List<Texture<String>> t = List.of(
                new Texture<>("far", 40, true, 30, true, 0),
                new Texture<>("near", 40, true, 2, false, 0),
                new Texture<>("huge", 500, true, 1, false, 0),
                new Texture<>("hidden recent", 20, false, 0, true, 2 * SECOND),
                new Texture<>("hidden older", 20, false, 0, true, 5 * SECOND),
                new Texture<>("hidden long ago", 1, false, 0, true, 11 * SECOND),
                new Texture<>("hidden without texture", 1, false, 0, false, SECOND));
        assertEquals(List.of("near", "far", "hidden recent"), DisplayBudget.keepTextures(t, 100, 10 * SECOND));
        assertEquals(List.of("near"), DisplayBudget.keepTextures(t, 50, 10 * SECOND), "모자라면 안 보이는 것부터, 그다음 먼 것을 놓는다");
        assertEquals(List.of("huge", "near", "far", "hidden recent", "hidden older"), DisplayBudget.keepTextures(t, 1000, 10 * SECOND));
    }

    @Test void surfacesAreSharedOnlyWhenEverythingMatches() {
        SurfaceKey a = new SurfaceKey("m:p/sign", 160, 90, Map.of("shop", 1), false, null);
        assertEquals(a, new SurfaceKey("m:p/sign", 160, 90, new HashMap<>(Map.of("shop", 1)), false, null));
        assertEquals(new SurfaceKey("m:p/sign", 160, 90, null, false, null), new SurfaceKey("m:p/sign", 160, 90, Map.of(), false, null));
        assertNotEquals(a, new SurfaceKey("m:p/sign", 160, 90, Map.of("shop", 2), false, null));
        assertNotEquals(a, new SurfaceKey("m:p/sign", 160, 91, Map.of("shop", 1), false, null));
        assertNotEquals(a, new SurfaceKey("m:p/other", 160, 90, Map.of("shop", 1), false, null));
        assertNotEquals(a, new SurfaceKey("m:p/sign", 160, 90, Map.of("shop", 1), false, new Object()));
        assertNotEquals(a, new SurfaceKey("m:p/sign", 160, 90, Map.of("shop", 1), true, null));                  // 서버가 놓은 것과 나눠 쓰지 않는다
    }
}
