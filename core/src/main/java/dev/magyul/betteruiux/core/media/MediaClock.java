package dev.magyul.betteruiux.core.media;

import java.util.function.LongSupplier;

/**
 * 재생 시계(벽시계 기준): 재생/일시정지/시간 이동. 영상 프레임은 이 시각에 맞춰 고르고, 소리는 이 시각에서 시작한다.
 *
 * <p>소리 장치의 시계를 직접 읽지 않는 이유: 마인크래프트의 스트리밍 소리는 몇 초 앞까지 미리 읽어 두므로 "읽어 간 샘플 수"가
 * 실제 재생 위치가 아니다. 대신 소리를 시작/이동할 때마다 이 시계와 같은 위치에서 새로 시작해 어긋남이 쌓이지 않게 한다.
 * 반복 재생(loop)의 회차 계산은 부르는 쪽(플레이어)이 한다: 이 시계는 계속 늘어나는 위치만 준다.
 */
public final class MediaClock {
    private final LongSupplier nanos;
    private boolean playing;
    private long baseMs;          // 마지막으로 시작/이동/정지한 때의 위치
    private long startNanos;      // 그때의 시각(재생 중일 때만 의미가 있다)
    private double rate = 1;      // 배속(playbackRate): 흐른 벽시계 시간에 곱한다
    private boolean suspended;    // 재생 중이지만 시계를 세운다(게임이 그 소리 범주를 멈춘 동안, code-issues 8.7-8)

    public MediaClock(LongSupplier nanos) { this.nanos = nanos; }

    public MediaClock() { this(System::nanoTime); }

    public synchronized boolean playing() { return playing; }

    public synchronized void play() {
        if (playing) return;
        startNanos = nanos.getAsLong();
        playing = true;
    }

    public synchronized void pause() {
        if (!playing) return;
        baseMs = position();
        playing = false;
    }

    /** 위치를 {@code ms} 로 옮긴다(재생 중이면 거기서 계속 재생). */
    public synchronized void seek(long ms) {
        baseMs = Math.max(0, ms);
        startNanos = nanos.getAsLong();
    }

    /**
     * 재생 상태({@link #playing()})는 그대로 두고 시계만 세우거나 다시 움직인다. 게임이 일시 정지로 그 범주의 소리를 멈춘 동안 영상·끝 감지가
     * 소리보다 앞서 가지 않게 한다(code-issues 8.7-8). 스크립트에는 멈춤이 아니다(pause 이벤트 없음).
     */
    public synchronized void setSuspended(boolean s) {
        if (s == suspended) return;
        baseMs = position();
        startNanos = nanos.getAsLong();
        suspended = s;
    }

    public synchronized boolean suspended() { return suspended; }

    /** 배속을 바꾼다(지금 위치에서 이어서 새 빠르기로). */
    public synchronized void setRate(double r) {
        if (!(r > 0) || r == rate) return;
        baseMs = position();
        startNanos = nanos.getAsLong();
        rate = r;
    }

    public synchronized double rate() { return rate; }

    /** 지금 위치(ms). */
    public synchronized long positionMs() { return position(); }

    private long position() {
        return playing && !suspended ? baseMs + (long) Math.floor((nanos.getAsLong() - startNanos) / 1_000_000.0 * rate) : baseMs;
    }
}
