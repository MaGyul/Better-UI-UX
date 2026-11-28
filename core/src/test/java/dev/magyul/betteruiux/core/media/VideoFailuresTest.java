package dev.magyul.betteruiux.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VideoFailuresTest {

    /** code-issues 8.7-7 재검토: 키프레임 하나만 내고 늘 터지는 파일도 세 번째에 포기한다(전에는 프레임 하나로 0 이 되어 2초마다 끝없이 다시 열었다). */
    @Test
    void oneFrameThenFailStillGivesUp() {
        VideoFailures v = new VideoFailures();
        long now = 0, pos = 5000;
        assertEquals(VideoFailures.Outcome.WARN, attempt(v, pos, 1, now));
        assertEquals(1, v.count());
        assertTrue(v.waiting(now + VideoFailures.RETRY_MS - 1));
        assertFalse(v.waiting(now + VideoFailures.RETRY_MS));
        now += VideoFailures.RETRY_MS;
        pos += VideoFailures.RETRY_MS;                                     // 쉬는 동안 시계가 흘러 다음 시도는 더 뒤에서 연다
        assertEquals(VideoFailures.Outcome.QUIET, attempt(v, pos, 1, now));
        assertEquals(2, v.count());
        now += VideoFailures.RETRY_MS * 2;
        pos += VideoFailures.RETRY_MS * 2;
        assertEquals(VideoFailures.Outcome.GAVE_UP, attempt(v, pos, 1, now));
        assertEquals(VideoFailures.MAX, v.count());
    }

    /** 몇 장(멈춘 채 대기열만큼)으로는 끊지 않고, 1초 넘게 해독하면 0 으로 돌아간다. 반복 재생의 가끔 깨진 패킷은 쌓이지 않는다. */
    @Test
    void realProgressResetsAndWarnsOnce() {
        VideoFailures v = new VideoFailures();
        assertEquals(VideoFailures.Outcome.WARN, v.failed(0));
        v.seeked();
        for (int i = 0; i < 4; i++) v.offered(1000 + i * 33L);
        assertEquals(1, v.count());
        v.offered(1000 + VideoFailures.PROGRESS_MS);
        assertEquals(0, v.count());
        assertFalse(v.waiting(1));
        for (int round = 0; round < 10; round++) {                         // 회차마다 한 번 깨진다: 늘 첫 실패, WARN 은 처음 한 번뿐
            assertEquals(VideoFailures.Outcome.QUIET, v.failed(round));
            assertEquals(1, v.count());
            v.seeked();
            v.offered(round * 4000L);
            v.offered(round * 4000L + 1500);
            assertEquals(0, v.count());
        }
        v.reset();
        assertEquals(VideoFailures.Outcome.WARN, v.failed(0));
    }

    /** 시간 이동하면 나아간 거리를 새 위치부터 잰다(이동 전 거리와 더하지 않는다). */
    @Test
    void seekRestartsProgress() {
        VideoFailures v = new VideoFailures();
        v.failed(0);
        v.seeked();
        v.offered(0);
        v.offered(900);
        v.seeked();
        v.offered(10_000);
        v.offered(10_200);
        assertEquals(1, v.count());
    }

    private static VideoFailures.Outcome attempt(VideoFailures v, long fromMs, int frames, long nowMs) {
        v.seeked();
        for (int i = 0; i < frames; i++) v.offered(fromMs + i * 33L);
        return v.failed(nowMs);
    }
}
