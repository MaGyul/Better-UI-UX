package dev.magyul.betteruiux.core.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class TimeStretchTest {
    private static final int SR = 44100;

    /** 스테레오 사인파(두 채널 같은 소리). */
    private static short[] sine(double hz, double seconds) {
        int frames = (int) (SR * seconds);
        short[] s = new short[frames * 2];
        for (int i = 0; i < frames; i++) {
            short v = (short) Math.round(Math.sin(2 * Math.PI * hz * i / SR) * 12000);
            s[i * 2] = v;
            s[i * 2 + 1] = v;
        }
        return s;
    }

    /** 작은 덩어리로 넣고 꺼낸다(소리 스트림처럼). */
    private static short[] run(short[] input, double rate, int chunk) {
        TimeStretch t = new TimeStretch(SR, 2, rate);
        short[] out = new short[0];
        int outLen = 0;
        short[] buf = new short[4096];
        for (int off = 0; off < input.length; off += chunk) {
            t.put(input, off, Math.min(chunk, input.length - off));
            for (int n; (n = t.take(buf, 0, buf.length)) > 0; ) {
                if (outLen + n > out.length) out = Arrays.copyOf(out, Math.max(outLen + n, out.length * 2));
                System.arraycopy(buf, 0, out, outLen, n);
                outLen += n;
            }
        }
        t.endOfInput();
        for (int n; (n = t.take(buf, 0, buf.length)) > 0; ) {
            if (outLen + n > out.length) out = Arrays.copyOf(out, Math.max(outLen + n, out.length * 2));
            System.arraycopy(buf, 0, out, outLen, n);
            outLen += n;
        }
        assertTrue(t.drained(), "입력이 끝나면 다 내보낸다");
        return Arrays.copyOf(out, outLen);
    }

    /** 왼쪽 채널의 0 을 지나는 횟수로 구한 주파수(가운데 부분만). */
    private static double frequency(short[] s) {
        int frames = s.length / 2, from = frames / 4, to = frames * 3 / 4, crossings = 0;
        for (int i = from + 1; i < to; i++) if ((s[(i - 1) * 2] < 0) != (s[i * 2] < 0)) crossings++;
        return crossings / 2.0 / ((to - from) / (double) SR);
    }

    private static double rms(short[] s, int fromFrame, int toFrame) {
        double sum = 0;
        for (int i = fromFrame; i < toFrame; i++) sum += (double) s[i * 2] * s[i * 2];
        return Math.sqrt(sum / Math.max(1, toFrame - fromFrame));
    }

    @Test
    void doubleSpeedHalvesTheLengthAndKeepsThePitch() {
        short[] out = run(sine(440, 4), 2.0, 1500);
        double seconds = out.length / 2.0 / SR;
        assertEquals(2.0, seconds, 0.06, "4초를 2배속이면 약 2초");
        assertEquals(440, frequency(out), 6, "음높이는 그대로");
    }

    @Test
    void halfSpeedDoublesTheLengthAndKeepsThePitch() {
        short[] out = run(sine(440, 2), 0.5, 777);
        assertEquals(4.0, out.length / 2.0 / SR, 0.06, "2초를 0.5배속이면 약 4초");
        assertEquals(440, frequency(out), 6, "음높이는 그대로");
    }

    @Test
    void loudnessStaysEvenAcrossJoins() {
        short[] out = run(sine(300, 3), 1.5, 2048);
        int frames = out.length / 2;
        double whole = rms(out, frames / 4, frames * 3 / 4);
        assertEquals(12000 / Math.sqrt(2), whole, 12000 * 0.08, "이음매에서 소리가 줄거나 커지지 않는다(사인 RMS)");
        for (int at = frames / 4; at < frames * 3 / 4 - 441; at += 441) {   // 10ms 마다 고르게
            assertEquals(whole, rms(out, at, at + 441), whole * 0.15, "10ms 구간 " + at);
        }
    }

    @Test
    void startStaysInTime() {
        short[] in = new short[SR * 2 * 2];                                // 0.5초 조용하다가 소리
        short[] tone = sine(500, 1.5);
        System.arraycopy(tone, 0, in, SR, tone.length);
        short[] out = run(in, 2.0, 1024);
        int first = 0;
        while (first < out.length / 2 && Math.abs(out[first * 2]) < 2000) first++;
        assertEquals(0.25, first / (double) SR, 0.03, "0.5초에 시작한 소리는 2배속에서 약 0.25초에");
    }
}
