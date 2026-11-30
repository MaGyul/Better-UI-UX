package dev.magyul.betteruiux.core.media;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MediaDecodersTest {
    final MediaDecoders.FfmpegGate original = MediaDecoders.gate;
    final AtomicInteger requests = new AtomicInteger();

    @AfterEach void restore() { MediaDecoders.gate = original; }

    void gate(boolean available) {
        MediaDecoders.gate = new MediaDecoders.FfmpegGate() {
            @Override public boolean available() { return available; }

            @Override public void request() { requests.incrementAndGet(); }
        };
    }

    @Test void withoutFfmpegUsesJavaAndAsksForInstall() throws Exception {
        gate(false);
        try (MediaDecoder d = MediaDecoders.open(JavaDecodersTest.fixture("a.ogg"), "ogg", MediaDecoder.Options.DEFAULT)) {
            assertTrue(d.info().decoder().startsWith("java:"));
        }
        assertEquals(1, requests.get(), "오프라인 재시도 차례면 다시 받게 한다");
        assertThrows(JavaDecoders.NeedsFfmpegException.class,
                () -> MediaDecoders.open(JavaDecodersTest.fixture("vp9_opus.webm"), "webm", MediaDecoder.Options.DEFAULT));
    }

    @Test void clockPlaysPausesAndSeeks() {
        AtomicLong t = new AtomicLong();
        MediaClock c = new MediaClock(t::get);
        assertFalse(c.playing());
        t.addAndGet(500_000_000L);
        assertEquals(0, c.positionMs(), "정지 중에는 가지 않는다");
        c.play();
        t.addAndGet(250_000_000L);
        assertEquals(250, c.positionMs());
        c.pause();
        t.addAndGet(1_000_000_000L);
        assertEquals(250, c.positionMs());
        c.seek(1000);
        assertEquals(1000, c.positionMs());
        c.play();
        t.addAndGet(100_000_000L);
        assertEquals(1100, c.positionMs());
        c.seek(-5);
        assertEquals(0, c.positionMs());
    }

    @Test void suspendedClockHoldsItsPositionButStaysPlaying() {
        AtomicLong t = new AtomicLong();
        MediaClock c = new MediaClock(t::get);
        c.play();
        t.addAndGet(1_000_000_000L);
        c.setSuspended(true);
        t.addAndGet(2_000_000_000L);
        assertEquals(1000, c.positionMs(), "세운 동안은 가지 않는다");
        assertEquals(true, c.playing(), "재생 상태는 그대로");
        c.setSuspended(false);
        t.addAndGet(500_000_000L);
        assertEquals(1500, c.positionMs(), "풀면 멈춘 곳부터");
        c.setRate(2);
        c.setSuspended(true);
        c.pause();
        c.setSuspended(false);
        t.addAndGet(1_000_000_000L);
        assertEquals(1500, c.positionMs(), "멈춘 시계는 풀어도 가지 않는다");
    }

    @Test void clockFollowsThePlaybackRate() {
        AtomicLong t = new AtomicLong();
        MediaClock c = new MediaClock(t::get);
        c.play();
        t.addAndGet(1_000_000_000L);
        c.setRate(2);
        assertEquals(1000, c.positionMs(), "배속을 바꿔도 위치는 이어진다");
        t.addAndGet(500_000_000L);
        assertEquals(2000, c.positionMs(), "2배속: 0.5초에 1초");
        c.pause();
        c.setRate(0.5);
        t.addAndGet(1_000_000_000L);
        assertEquals(2000, c.positionMs(), "멈춘 동안은 배속과 상관없이 그대로");
        c.play();
        t.addAndGet(1_000_000_000L);
        assertEquals(2500, c.positionMs(), "0.5배속: 1초에 0.5초");
        c.setRate(0);
        assertEquals(0.5, c.rate(), "0 이하는 받지 않는다");
    }
}
