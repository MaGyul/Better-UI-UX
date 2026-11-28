package dev.magyul.betteruiux.core.media;

/**
 * 음높이를 그대로 두고 빠르기만 바꾼다(WSOLA: 파형 유사도로 고른 조각을 겹쳐 붙이기). {@code <audio>/<video>} 의 {@code playbackRate} 에 쓴다.
 *
 * <p>입력(16비트, 채널이 섞인 PCM)을 {@link #put} 으로 넣고 {@link #take} 로 꺼낸다. 출력 길이는 입력의 약 {@code 1 / rate} 배이다.
 * 조각 길이 40ms(그 절반씩 겹침), 이음매 찾기 ±12ms. 이음매는 앞 조각이 자연스럽게 이어졌을 소리와 가장 닮은 곳을 고른다
 * (거친 찾기 뒤 가까이서 다시 찾는다). 분석 위치는 항상 {@code 출력 위치 × rate} 근처라 길게 재생해도 어긋남이 쌓이지 않는다.
 *
 * <p>스레드 하나에서만 쓴다(소리 스트림의 읽기 스레드).
 */
public final class TimeStretch {
    private final int channels;
    private final double rate;
    private final int hop, window, delta;     // 출력 간격(= 겹치는 길이), 조각 길이(= 2 × hop), 이음매를 찾는 폭(프레임)
    private final float[] hann;

    /** 입력 버퍼(채널 섞임, 앞에 hop 프레임의 0 을 깔았다): inBase 는 in[0] 의 프레임 번호. */
    private float[] in = new float[0];
    private int inLen;                        // 프레임
    private long inBase;
    private boolean inputEnded;

    /** 다음 조각의 순번과 앞 조각의 시작(입력 프레임 번호). */
    private long step;
    private long prevStart = -1;

    /** 겹쳐 더하는 중인 출력(window 프레임). 앞 hop 프레임이 다 더해지면 내보낸다. */
    private final float[] acc;
    private float[] out = new float[0];
    private int outLen, outPos;               // 내보낼 출력(프레임 단위가 아니라 샘플 단위)
    private boolean drained;

    public TimeStretch(int sampleRate, int channels, double rate) {
        if (channels < 1) throw new IllegalArgumentException("channels");
        if (!(rate > 0)) throw new IllegalArgumentException("rate");
        this.channels = channels;
        this.rate = rate;
        this.hop = Math.max(32, (int) Math.round(sampleRate * 0.020));
        this.window = hop * 2;
        this.delta = Math.max(8, (int) Math.round(sampleRate * 0.012));
        this.hann = new float[window];
        for (int i = 0; i < window; i++) hann[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / window));   // hann[i] + hann[i + hop] = 1
        this.acc = new float[window * channels];
        appendSilence(hop);                   // 첫 조각의 앞 절반(창이 올라가는 부분)이 비게: 출력 hop 프레임을 버리면 시작이 맞는다
    }

    public double rate() { return rate; }

    /** 입력을 넣는다({@code len} 은 샘플 수, 채널 수의 배수). */
    public void put(short[] pcm, int off, int len) {
        int frames = len / channels;
        ensureIn(inLen + frames);
        for (int i = 0; i < frames * channels; i++) in[inLen * channels + i] = pcm[off + i] / 32768f;
        inLen += frames;
        process();
    }

    /** 입력이 끝났다: 남은 것을 내보낸다. */
    public void endOfInput() {
        inputEnded = true;
        process();
    }

    /** 꺼낼 수 있는 출력 샘플 수. */
    public int available() { return outLen - outPos; }

    /** 입력이 끝났고 출력도 다 꺼냈는가. */
    public boolean drained() { return drained && available() == 0; }

    /** 출력을 꺼낸다. @return 꺼낸 샘플 수 */
    public int take(short[] dst, int off, int max) {
        int n = Math.min(max, available());
        for (int i = 0; i < n; i++) {
            float v = out[outPos + i] * 32767f;
            dst[off + i] = (short) Math.max(-32768, Math.min(32767, Math.round(v)));
        }
        outPos += n;
        if (outPos == outLen) outPos = outLen = 0;
        return n;
    }

    // ---- 처리 ----

    private void process() {
        while (true) {
            long nominal = Math.round(step * hop * rate);
            long lastNeeded = nominal + delta + window;                     // 찾기 범위 끝의 조각까지
            boolean full = inBase + inLen >= lastNeeded;
            if (!full && !inputEnded) return;
            if (!full && nominal >= inBase + inLen) {                         // 입력 끝: 남은 겹침을 내보낸다
                if (!drained) {
                    emit(hop);
                    drained = true;
                }
                return;
            }
            long start = step == 0 ? 0 : best(nominal);
            addSegment(start);
            emit(hop);
            prevStart = start;
            step++;
            trim(Math.min(prevStart + hop, Math.round(step * hop * rate) - delta));
        }
    }

    /** 앞 조각이 이어졌을 소리(prevStart + hop 부터)와 가장 닮은 조각의 시작. */
    private long best(long nominal) {
        long template = prevStart + hop;
        long lo = Math.max(inBase, nominal - delta), hi = Math.min(nominal + delta, inBase + inLen - window);
        if (hi < lo) return Math.max(inBase, Math.min(nominal, inBase + inLen - window));
        if (template + hop > inBase + inLen || template < inBase) return lo + (hi - lo) / 2;
        long bestK = nominal < lo || nominal > hi ? lo : nominal;
        double bestC = Double.NEGATIVE_INFINITY;
        for (long k = lo; k <= hi; k += 4) {                               // 거친 찾기: 4 칸마다, 4 샘플마다
            double c = similarity(template, k, 4);
            if (c > bestC) {
                bestC = c;
                bestK = k;
            }
        }
        long center = bestK;
        bestC = similarity(template, center, 1);                          // 가까이서 다시(모든 샘플로)
        for (long k = Math.max(lo, center - 3); k <= Math.min(hi, center + 3); k++) {
            if (k == center) continue;
            double c = similarity(template, k, 1);
            if (c > bestC) {
                bestC = c;
                bestK = k;
            }
        }
        return bestK;
    }

    /** 정규화한 상관(겹치는 hop 프레임, 채널을 더한 값으로). */
    private double similarity(long a, long b, int stride) {
        int ia = (int) (a - inBase), ib = (int) (b - inBase);
        double xy = 0, xx = 1e-9, yy = 1e-9;
        for (int i = 0; i < hop; i += stride) {
            float x = 0, y = 0;
            for (int c = 0; c < channels; c++) {
                x += in[(ia + i) * channels + c];
                y += in[(ib + i) * channels + c];
            }
            xy += x * y;
            xx += x * x;
            yy += y * y;
        }
        return xy / Math.sqrt(xx * yy);
    }

    private void addSegment(long start) {
        int s = (int) (start - inBase);
        for (int i = 0; i < window; i++) {
            float w = hann[i];
            int frame = s + i;
            for (int c = 0; c < channels; c++) acc[i * channels + c] += frame < inLen ? w * in[frame * channels + c] : 0f;
        }
    }

    /** 다 더해진 앞 n 프레임을 내보내고 겹침 버퍼를 민다. 처음 hop 프레임(깔아 둔 0)은 버린다. */
    private void emit(int n) {
        int samples = n * channels;
        if (step > 0 || drained) {
            ensureOut(outLen + samples);
            System.arraycopy(acc, 0, out, outLen, samples);
            outLen += samples;
        }
        System.arraycopy(acc, samples, acc, 0, acc.length - samples);
        java.util.Arrays.fill(acc, acc.length - samples, acc.length, 0f);
    }

    private void appendSilence(int frames) {
        ensureIn(inLen + frames);
        inLen += frames;                                                 // new float[] 는 0 으로 차 있다(ensureIn 이 뒤를 비운다)
    }

    /** 입력에서 {@code keepFrom} 앞은 버린다. */
    private void trim(long keepFrom) {
        int drop = (int) Math.max(0, Math.min(inLen, keepFrom - inBase));
        if (drop < 4096) return;                                         // 자주 옮기지 않게
        System.arraycopy(in, drop * channels, in, 0, (inLen - drop) * channels);
        java.util.Arrays.fill(in, (inLen - drop) * channels, inLen * channels, 0f);
        inLen -= drop;
        inBase += drop;
    }

    private void ensureIn(int frames) {
        if (in.length >= frames * channels) return;
        float[] n = new float[Math.max(frames * channels, in.length * 2 + 4096)];
        System.arraycopy(in, 0, n, 0, inLen * channels);
        in = n;
    }

    private void ensureOut(int samples) {
        if (outPos > 0 && outPos == outLen) outPos = outLen = 0;
        if (out.length >= samples) return;
        float[] n = new float[Math.max(samples, out.length * 2 + 4096)];
        System.arraycopy(out, outPos, n, 0, outLen - outPos);
        outLen -= outPos;
        outPos = 0;
        out = n;
    }
}
