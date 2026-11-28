package dev.magyul.betteruiux.core.media;

/**
 * 영상 해독 실패 세기(재생기 하나에 하나). 실패하면 {@link #RETRY_MS} × 횟수만큼 쉬었다 다시 열고, {@link #MAX} 번 연달아 실패하면 포기한다.
 *
 * <p>"연달아"를 끊는 것은 실제로 나아간 해독뿐이다: 한 번 열어(또는 시간 이동한 뒤) 미디어 시간으로 {@link #PROGRESS_MS} 넘게
 * 프레임을 내야 0 으로 돌아간다. 프레임 하나만 내고 실패하는 파일(키프레임은 되고 다음 프레임에서 늘 터지는 경우)이 매번
 * 첫 실패로 세어져 포기하지 않고 2초마다 다시 열며 WARN 을 남기지 않게 하기 위해서다. 반복 재생 중 가끔 깨진 패킷은
 * 그 사이에 충분히 나아가므로 쌓이지 않는다. WARN 은 다시 불러올 때({@link #reset})까지 처음 한 번만 낸다(포기할 때는 부르는 쪽이 따로 낸다).
 *
 * <p>{@link #seeked}/{@link #offered}/{@link #failed} 는 영상 스레드(한 번에 하나)가, 나머지는 렌더 스레드가 부른다.
 */
public final class VideoFailures {
    public static final long RETRY_MS = 2000;
    public static final int MAX = 3;
    /** 실패 횟수를 0 으로 돌리려면 한 번에 이만큼(미디어 시간) 해독해야 한다. */
    public static final long PROGRESS_MS = 1000;

    /** {@link #failed} 의 결과: 부르는 쪽이 로그와 상태를 정한다. */
    public enum Outcome { WARN, QUIET, GAVE_UP }

    private volatile int count;
    private volatile long retryAtMs;
    private volatile boolean warned;
    private volatile long firstPtsMs = -1, lastPtsMs = -1;

    /** 처음부터(새로 불러올 때). */
    public void reset() {
        count = 0;
        retryAtMs = 0;
        warned = false;
        firstPtsMs = lastPtsMs = -1;
    }

    public int count() { return count; }

    /** 실패한 뒤 쉬는 중인가(이때는 영상 스레드를 다시 띄우지 않는다). */
    public boolean waiting(long nowMs) { return nowMs < retryAtMs; }

    /** 영상 스레드: 새로 열었거나 시간 이동했다(나아간 거리를 여기서부터 잰다). */
    public void seeked() { firstPtsMs = lastPtsMs = -1; }

    /** 영상 스레드: 프레임 하나를 냈다({@code ptsMs} 는 반복 회차를 더한, 늘어나기만 하는 시각). */
    public void offered(long ptsMs) {
        if (firstPtsMs < 0) firstPtsMs = ptsMs;
        lastPtsMs = ptsMs;
        if (count != 0 && lastPtsMs - firstPtsMs >= PROGRESS_MS) {
            count = 0;
            retryAtMs = 0;
        }
    }

    /** 영상 스레드: 해독이 실패했다. 횟수를 늘리고 다음 시도를 미룬다. */
    public Outcome failed(long nowMs) {
        firstPtsMs = lastPtsMs = -1;
        int n = count + 1;
        count = n;
        if (n >= MAX) return Outcome.GAVE_UP;
        retryAtMs = nowMs + RETRY_MS * n;
        if (warned) return Outcome.QUIET;
        warned = true;
        return Outcome.WARN;
    }
}
