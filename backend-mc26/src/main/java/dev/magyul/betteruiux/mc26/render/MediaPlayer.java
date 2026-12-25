package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.core.media.JavaDecoders;
import dev.magyul.betteruiux.core.media.MediaClock;
import dev.magyul.betteruiux.core.media.MediaDecoder;
import dev.magyul.betteruiux.core.media.MediaDecoders;
import dev.magyul.betteruiux.core.media.MediaFormats;
import dev.magyul.betteruiux.core.media.NativeFfmpeg;
import dev.magyul.betteruiux.core.media.VideoFailures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 요소 하나({@code <video>} 또는 {@code <audio>})의 재생기. 문서마다, 요소마다 따로 있다({@link MediaPlayers}).
 *
 * <ul>
 *   <li>시계: {@link MediaClock}(벽시계). 반복 재생이면 "몇 번째 회차인가"는 영상 스레드가 프레임 시각에 더해서 센다.</li>
 *   <li>영상: 백그라운드 스레드가 영상만 해독해 대기열(4장)에 넣고, 렌더 스레드는 시계에 맞는 가장 최근 프레임만 텍스처에 올린다.
 *       1초 넘게 그려지지 않으면(숨김, 화면 밖) 해독을 쉬었다가 다시 그려질 때 지금 위치로 맞춘다.
 *       해독이 실패하면 {@link #VIDEO_RETRY_MS} × 횟수만큼 쉬었다 다시 열고, {@link #MAX_VIDEO_FAILURES} 번 연달아(사이에 1초 넘게 해독하지 못하고) 실패하면
 *       {@link State#FAILED} 로 두고
 *       파일(크기·수정 시각)이 바뀔 때까지 다시 열지 않는다.</li>
 *   <li>소리: 재생 중이고 음소거가 아니면 지금 위치에서 시작하는 {@link MediaSoundInstance}. 일시정지/시간 이동/음소거 해제마다 새로 시작한다
 *       (엔진이 몇 초를 미리 채워 두므로 이어 붙이지 않는다).</li>
 * </ul>
 * 렌더 스레드에서만 쓴다(영상 스레드와는 volatile/대기열로만 주고받는다).
 */
final class MediaPlayer {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    static final int QUEUE = 4, MAX_SOUNDS = 4;   // 동시에 해독하는 영상 수는 MediaPlayers.maxVideos()(F10v)
    static final long IDLE_VIDEO_MS = 1000;
    /** 영상 해독이 실패한 뒤 다시 열기까지(실패 횟수만큼 곱한다), 그리고 포기한 뒤 파일이 바뀌었나 보는 간격. */
    static final long VIDEO_RETRY_MS = VideoFailures.RETRY_MS;
    static final int MAX_VIDEO_FAILURES = VideoFailures.MAX;
    /** 소리 스트림을 다 읽은 뒤 엔진이 미리 채운 버퍼(1초 4개)를 다 들려주기까지(여유 포함). 이만큼 지나면 끝난 소리의 칸을 돌려준다. */
    static final long FINISHED_TAIL_MS = 6000;
    private static final AtomicInteger VIDEO_THREADS = new AtomicInteger();
    private static final AtomicInteger SOUNDS = new AtomicInteger();
    private static final AtomicInteger IDS = new AtomicInteger();

    enum State { LOADING, READY, FAILED }

    final String key;                                   // 텍스처 이름("media:<번호>")
    final boolean video;                                // <video>(true) / <audio>(false)
    final String src;
    final String ext;

    // 속성(렌더 스레드)
    boolean loop, muted, autoplay;
    /** 배속(0.25~4, 기본 1)과 음높이 유지(기본 true). {@link #setPlaybackRate}, {@link #setPreservesPitch} 로 바꾼다. */
    private double playbackRate = 1;
    private boolean preservesPitch = true;
    static final double MIN_RATE = 0.25, MAX_RATE = 4;
    float volume = 1;
    SoundSource category = SoundSource.UI;

    private final MediaClock clock = new MediaClock();
    private volatile State state = State.LOADING;
    private volatile MediaDecoder.Info info;
    private volatile Path file;
    private volatile String error;
    private volatile boolean needsFfmpeg;
    private boolean autoplayDone, ended, released, started, playRequested, seeked;
    long lastTimeupdateMs;                              // 스크립트 timeupdate 를 마지막으로 낸 시각(MediaPlayers)

    // 영상
    /** @param gen 해독할 때의 탐색 세대: 시간 이동 뒤 늦게 들어온 옛 프레임을 버린다. */
    private record Timed(int[] argb, int w, int h, long ptsMs, int gen) {}

    private final BlockingQueue<Timed> frames = new ArrayBlockingQueue<>(QUEUE);
    private volatile boolean videoRunning, videoWanted, videoStop;
    private final AtomicInteger seekGen = new AtomicInteger();
    private volatile long seekTargetMs;
    private volatile boolean videoEnded;
    private DynamicTexture texture;
    private Identifier textureId;
    private int texW, texH;
    private boolean uploaded;
    private long shownPtsMs = -1;                       // 텍스처에 올린 프레임의 시각(확인용)
    private long lastPaintMs;
    /** 영상 스레드가 연 해독 크기(긴 변 px). 그린 크기에 맞춰 단계로 바꾼다({@link #SIDES}, F10v). */
    private volatile int decodeSide = MediaSources.PLAYER_MAX_SIDE;
    /** 이번 프레임·지난 프레임에 그린 크기(화면 px, 긴 변)와 넓이. {@link #noteDraw} 가 모은다. */
    private int drawSideNow, drawSide;
    private long drawArea, drawAreaNow, smallerSinceMs;
    /** 해독 자리를 받았는가({@link MediaPlayers} 가 틱마다 정한다). 못 받으면 해독하지 않고 첫 프레임이나 마지막 그림을 보여 준다(F10v). */
    private volatile boolean slotAllowed = true;
    /** 자리를 못 받은 영상의 첫 프레임(한 장만 작은 크기로 해독, F10v). */
    private volatile Timed thumb;
    private volatile boolean thumbBusy, restartAfterStop;
    /** 해독 크기 단계. 그린 크기 이상의 가장 작은 것(960 이 최대). */
    static final int[] SIDES = {160, 240, 320, 480, 640, MediaSources.PLAYER_MAX_SIDE};
    private static final long DOWNSIZE_AFTER_MS = 2000;
    private static final java.util.concurrent.ExecutorService THUMBS = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "better-uiux-video-thumb");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private final VideoFailures videoFailures = new VideoFailures();   // 연달아 난 영상 해독 실패(영상 스레드가 세고, 1초 넘게 해독하면 0)
    private volatile String failedStamp;                // 포기했을 때의 파일 상태({@link #stamp}). 바뀌면 다시 연다
    private long nextStampCheckMs;

    // 소리
    private MediaSoundInstance sound;
    private boolean soundCounted;
    private long soundStartedMs;
    private long soundFinishedMs;                       // 스트림을 다 읽은 것을 처음 본 시각(0 = 아직)

    MediaPlayer(boolean video, String src) {
        this.key = "media:" + IDS.incrementAndGet();
        this.video = video;
        this.src = src.trim();
        this.ext = MediaFormats.extension(this.src);
        startLoading();
    }

    private void startLoading() {
        state = State.LOADING;
        error = null;
        needsFfmpeg = false;
        failedStamp = null;
        videoFailures.reset();
        uploaded = false;                                              // 다시 열면 새 파일의 첫 장부터(옛 그림을 새 프레임으로 치지 않는다)
        shownPtsMs = -1;
        Minecraft mc = Minecraft.getInstance();
        Thread t = new Thread(() -> {
            try {
                Path f = MediaSources.resolve(src, video ? dev.magyul.betteruiux.core.net.RemoteMedia.Kind.VIDEO : dev.magyul.betteruiux.core.net.RemoteMedia.Kind.AUDIO);   // 크기 상한은 태그를 따른다(D21)
                MediaDecoder.Info i;
                try (MediaDecoder d = MediaDecoders.open(f, ext, new MediaDecoder.Options(MediaSources.PLAYER_MAX_SIDE, video, true))) {
                    i = d.info();
                }
                file = f;
                info = i;
                state = State.READY;
            } catch (JavaDecoders.NeedsFfmpegException e) {
                needsFfmpeg = true;
                fail(e);
            } catch (IOException | RuntimeException | LinkageError e) {
                fail(e);
            }
        }, "better-uiux-media-open");
        t.setDaemon(true);
        t.start();
    }

    private void fail(Throwable e) {
        error = e.getMessage();
        Path f = file;
        if (f != null) failedStamp = stamp(f);                         // 다시 열다 실패(파일이 지워짐 등): 파일이 바뀌면 또 연다
        state = State.FAILED;
        LOG.warn("[better-uiux] could not play {} '{}': {}", video ? "video" : "audio", src, e.getMessage());
    }

    // ---- 상태(스크립트 API 가 쓴다) ----

    State state() { return state; }

    String error() { return error; }

    MediaDecoder.Info info() { return info; }

    boolean paused() { return !clock.playing(); }

    boolean ended() { return ended; }

    /** 시간 이동이 있었으면 true 를 한 번 돌려준다(seeked 이벤트). */
    boolean takeSeeked() {
        boolean s = seeked;
        seeked = false;
        return s;
    }

    /** 한 번이라도 재생했는가(poster 를 걷어 낸다). */
    boolean started() { return started; }

    /** 컨트롤 바/poster/스크립트에 줄 상태. */
    dev.magyul.betteruiux.core.doc.UiDocument.MediaState mediaState() {
        State s = state;
        return new dev.magyul.betteruiux.core.doc.UiDocument.MediaState(s == State.READY, s == State.FAILED, !paused(), started, ended,
                uploaded, currentMs(), durationMs(), muted, volume, error, (float) playbackRate);
    }

    double durationSec() {
        MediaDecoder.Info i = info;
        return i == null ? Double.NaN : i.durationSec();
    }

    private long durationMs() {
        MediaDecoder.Info i = info;
        return i == null ? 0 : Math.round(i.durationSec() * 1000);
    }

    /** 미디어 안의 위치(ms). 반복 재생이면 길이로 나눈 나머지. */
    long currentMs() {
        long p = clock.positionMs(), d = durationMs();
        if (d <= 0) return p;
        return loop ? p % d : Math.min(p, d);
    }

    // ---- 조작(렌더 스레드) ----

    void play() {
        if (released) return;
        if (state != State.READY) {                                    // 아직 여는 중: 준비되면 재생한다(시계를 미리 돌리지 않는다)
            playRequested = true;
            return;
        }
        if (ended) {                                                   // 끝난 뒤 다시 재생하면 처음부터
            ended = false;
            seek(0);
        }
        started = true;
        clock.play();
        restartSound();
    }

    void pause() {
        playRequested = false;
        autoplayDone = true;                                           // 여는 중에 멈추면 autoplay 도 하지 않는다
        clock.pause();
        stopSound();
    }

    void seek(long ms) {
        long target = Math.max(0, ms), d = durationMs();
        if (d > 0 && !loop) target = Math.min(target, d);
        ended = false;
        seeked = true;
        clock.seek(target);
        requestVideoSeek(target);
        if (clock.playing()) restartSound();
    }

    /**
     * 반복 여부를 바꾼다(속성·스크립트 {@code el.loop}). 전에는 재생 중에 반복을 켜면 시계는 처음으로 돌아가는데 반복하지 않는 스트림이 끝나
     * 소리가 다시 나지 않았다(깨끗한 인스턴스 확인 2026-11-28).
     * <ul>
     *   <li>소리가 아직 끝까지 읽지 않았으면 스트림의 반복 여부만 바꾼다: 다시 만들지 않으므로 끊기지 않는다.</li>
     *   <li>이미 끝까지 읽은 스트림(반복 아님)에 반복을 켜면 지금 위치에서 다시 만든다(끝 몇 초 안에서 켠 때만).</li>
     *   <li>끄면 시계를 미디어 안의 위치로 되돌린다(반복 중에는 시계가 길이를 넘어 계속 간다). 엔진은 최대 4초를 미리 채우므로 스트림이 그 사이
     *       처음으로 돌아갔을 수 있다: 시계가 끝날 때 그랬으면 소리를 멈춘다({@link #frame}).</li>
     * </ul>
     */
    void setLoop(boolean l) {
        if (l == loop) return;
        long pos = currentMs();
        loop = l;
        if (!l) clock.seek(pos);
        if (sound != null && !sound.finished()) {
            sound.setLoop(l);
            wrapsAtLoopOff = l ? -1 : sound.wraps();
        } else if (clock.playing()) {
            restartSound();
        }
    }

    /** 반복을 끈 때의 소리 스트림 회차(-1 = 해당 없음). 시계가 끝날 때 이보다 많이 돌았으면 미리 채운 다음 회차를 자른다. */
    private int wrapsAtLoopOff = -1;

    /**
     * 배속을 바꾼다(속성 {@code playbackrate}, 스크립트 {@code el.playbackRate}). 범위 밖은 0.25~4 로 자른다. 시계가 새 빠르기로 가고(영상은 시계를 따른다),
     * 소리는 지금 위치에서 새 빠르기로 다시 만든다: 엔진이 미리 채운 몇 초는 옛 빠르기라 그대로 두면 소리가 화면과 어긋난다.
     */
    void setPlaybackRate(double r) {
        double v = Double.isFinite(r) ? Math.max(MIN_RATE, Math.min(MAX_RATE, r)) : 1;
        if (v == playbackRate) return;
        playbackRate = v;
        clock.setRate(v);
        if (clock.playing()) restartSound();
    }

    double playbackRate() { return playbackRate; }

    /** 음높이 유지(속성 {@code preservespitch}, 스크립트 {@code el.preservesPitch}). 끄면 배속에 따라 음높이도 바뀐다(테이프처럼). */
    void setPreservesPitch(boolean p) {
        if (p == preservesPitch) return;
        preservesPitch = p;
        if (clock.playing() && playbackRate != 1) restartSound();
    }

    /**
     * 이 배속에서 소리를 내는가. 음높이 유지는 범위 전체(0.25~4), 끄면 엔진이 받는 0.5~2 만(브라우저도 범위를 넘으면 소리를 끈다).
     */
    private boolean audibleRate() { return preservesPitch || playbackRate >= 0.5 && playbackRate <= 2; }

    /** 볼륨(속성 {@code volume}). 소리가 나는 중이면 엔진 채널에 바로 넣는다: 게임이 일시 정지해 틱이 멈춘 동안에도 적용된다(8.7-8). */
    void setVolume(float v) {
        if (v == volume) return;
        volume = v;
        if (sound != null) sound.pushVolume();
    }

    void setMuted(boolean m) {
        if (m == muted) return;
        muted = m;
        if (m) stopSound();
        else if (clock.playing()) restartSound();
    }

    // ---- 프레임마다(렌더 스레드) ----

    void frame() {
        if (released) return;
        long now = System.currentTimeMillis();
        if (state == State.FAILED) {
            stopSound();
            if (needsFfmpeg && NativeFfmpeg.available()) startLoading();  // FFmpeg 가 준비되면 다시
            else if (failedStamp != null && now >= nextStampCheckMs) {   // 해독을 포기했다: 파일이 바뀌면 다시
                nextStampCheckMs = now + VIDEO_RETRY_MS;
                Path f = file;
                if (f != null && !failedStamp.equals(stamp(f))) startLoading();
            }
            return;
        }
        if (state != State.READY) return;
        // 게임이 일시 정지하면 엔진은 음악·UI 범주 말고는 소리를 멈춘다(pauseAllExcept(MUSIC, UI)). 그 범주면 시계도 세워 영상·끝 감지가
        // 소리보다 앞서 가지 않게 한다(code-issues 8.7-8). 재생 상태는 그대로다(스크립트에 pause 를 보내지 않는다)
        clock.setSuspended(gameHoldsCategory());
        if (!autoplayDone) {
            autoplayDone = true;
            if (autoplay) playRequested = true;
        }
        if (playRequested) {                                           // autoplay, 또는 여는 동안 누른 재생
            playRequested = false;
            play();
        }
        // 끝(반복 아님): 길이를 아는 경우 시계로, 모르는 경우 영상/소리 끝으로
        if (clock.playing() && !loop) {
            long d = durationMs();
            boolean over = d > 0 ? clock.positionMs() >= d
                    : (!info.hasVideo() || videoEnded && frames.isEmpty()) && (sound == null || sound.finished());
            if (over) {
                if (d > 0) clock.seek(d);
                clock.pause();
                ended = true;
                // 반복을 끈 스트림: 시계가 끝나면 멈춘다. 엔진이 최대 4초를 미리 채우므로 끄기 전에 이미 다음 회차로 넘어가 채웠을 수 있다(그때는 회차 수로도
                // 알 수 없다: 짧은 소리는 끄기 전에 넘어갔다). 시계와 소리는 맞춰 가므로 끝에서 멈춰도 이번 회차의 소리는 자르지 않는다
                if (sound != null && wrapsAtLoopOff >= 0) stopSound();
                // 소리는 멈추지 않는다: 엔진이 미리 채운 마지막 부분까지 들려주고 스스로 끝난다
            }
        }
        // 엔진이 더 이상 내지 않는 소리(끝까지 들려줌, 버림)는 전역 소리 칸을 돌려준다. 끝나자마자 stopSound() 하면 미리 채운 마지막 버퍼(최대 4초)가
        // 잘리므로 엔진이 활성으로 보지 않을 때까지 기다린다. sound 는 남겨 둔다: 끝난 소리를 지금 위치에서 다시 시작하지 않게.
        // 게임이 멈춘 동안 엔진은 MUSIC 말고는 끝난 채널을 치우지 않아(SoundEngine.tickMusicWhenPaused) 끝까지 난 UI 소리도 계속 활성이다:
        // 스트림을 다 읽은 지 FINISHED_TAIL_MS 가 지나면 엔진이 뭐라 하든 돌려준다(멈춘 카테고리의 소리는 다시 이어질 때 칸 없이 남은 부분을 낸다)
        if (soundCounted && soundFinishedMs == 0 && sound.finished()) soundFinishedMs = now;
        if (soundCounted && now - soundStartedMs > 1000 && (!Minecraft.getInstance().getSoundManager().isActive(sound)
                || soundFinishedMs > 0 && now - soundFinishedMs > FINISHED_TAIL_MS)) {
            SOUNDS.decrementAndGet();
            soundCounted = false;
        }
        if (clock.playing() && !clock.suspended() && wantsSound()) {
            boolean dropped = sound != null && now - soundStartedMs > 1000 && !sound.finished()
                    && !Minecraft.getInstance().getSoundManager().isActive(sound);   // 엔진이 버렸으면(채널 부족, 장치 변경 등) 다시
            if (sound == null || dropped) restartSound();
        }
        if (video && info.hasVideo()) {
            // 이번 프레임에 그린 크기(F10v): 해독 크기 단계가 바뀌면 다시 연다. 커지면 바로, 작아지면 2초 동안 그대로일 때
            drawSide = drawSideNow;
            drawArea = drawAreaNow;
            drawSideNow = 0;
            drawAreaNow = 0;
            int want = wantedSide();
            if (videoRunning && !videoStop && want != decodeSide) {
                if (want > decodeSide) {
                    stopVideoForRestart();
                } else if (smallerSinceMs == 0) {
                    smallerSinceMs = now;
                } else if (now - smallerSinceMs >= DOWNSIZE_AFTER_MS) {
                    stopVideoForRestart();
                }
            } else {
                smallerSinceMs = 0;
            }
            videoWanted = now - lastPaintMs < IDLE_VIDEO_MS;
            if (videoWanted && !videoRunning) startVideoThread();
        }
    }

    /** 게임이 일시 정지로 이 재생기의 소리 범주를 멈추고 있는가({@code Minecraft.runTick} 의 {@code pauseAllExcept(MUSIC, UI)} 와 같은 조건). */
    private boolean gameHoldsCategory() {
        return category != SoundSource.MUSIC && category != SoundSource.UI && Minecraft.getInstance().isPaused();
    }

    private boolean wantsSound() {
        MediaDecoder.Info i = info;
        return i != null && i.hasAudio() && !muted && volume > 0 && audibleRate();
    }

    // ---- 영상 ----

    /** 이번 프레임에 보여 줄 텍스처(그릴 때 McGfx 가 부른다). 첫 프레임이 아직 없으면 null. */
    ExternalImages.Frame texture() {
        lastPaintMs = System.currentTimeMillis();
        if (state != State.READY || !info.hasVideo()) return null;
        if (!videoRunning && !videoStop && slotAllowed) startVideoThread();
        if (!videoRunning && !uploaded) {                              // 해독 자리가 없거나 아직 빈 자리를 기다린다: 빈칸 대신 첫 프레임 한 장(F10v)
            Timed t = thumb;
            if (t != null) {
                ensureTexture(t.w(), t.h());
                ExternalImages.upload(texture, t.w(), t.h(), t.argb());
                uploaded = true;
                shownPtsMs = t.ptsMs();
            } else {
                requestThumbnail();
            }
        }
        long playhead = clock.positionMs();
        int gen = seekGen.get();
        Timed latest = null;
        // 탐색 전 세대의 프레임(비운 대기열에 늦게 들어온 것)은 시각과 상관없이 버린다: 그대로 두면 시계가 옛 위치에 닿을 때까지 그림이 멈춘다
        for (Timed t = frames.peek(); t != null && (t.gen() != gen || t.ptsMs() <= playhead); t = frames.peek()) {
            frames.poll();                                             // 꺼내는 것은 렌더 스레드뿐이라 peek 한 그것이다
            if (t.gen() == gen) latest = t;
        }
        if (latest == null && !uploaded) latest = frames.peek() != null && !clock.playing() ? frames.poll() : null;   // 멈춘 채 시작: 첫 장은 보여 준다
        if (latest != null) {
            ensureTexture(latest.w(), latest.h());
            ExternalImages.upload(texture, latest.w(), latest.h(), latest.argb());
            uploaded = true;
            shownPtsMs = latest.ptsMs();
        }
        return uploaded ? new ExternalImages.Frame(textureId, texW, texH) : null;
    }

    int[] size() {
        MediaDecoder.Info i = info;
        return i == null || !i.hasVideo() ? null : new int[] {i.width(), i.height()};
    }

    private void ensureTexture(int w, int h) {
        if (texture != null && texW == w && texH == h) return;
        releaseTexture();
        texW = w;
        texH = h;
        texture = new DynamicTexture(() -> "better_uiux:" + key, w, h, false);
        textureId = Identifier.fromNamespaceAndPath("better_uiux", "dyn/m" + key.substring("media:".length()));
        Minecraft.getInstance().getTextureManager().register(textureId, texture);
    }

    private void releaseTexture() {
        if (texture == null) return;
        Minecraft.getInstance().getTextureManager().release(textureId);
        texture.close();
        texture = null;
        uploaded = false;
    }

    private void requestVideoSeek(long targetMs) {
        seekTargetMs = targetMs;
        seekGen.incrementAndGet();
        frames.clear();
        videoEnded = false;
    }

    /** 그릴 때마다(McGfx): 이 영상을 그린 크기(GUI px). 해독 크기와 해독 자리의 우선순위에 쓴다(F10v). 렌더 스레드에서. */
    void noteDraw(int w, int h) {
        double scale = SurfaceRenderer.active() ? SurfaceRenderer.scale() : Minecraft.getInstance().getWindow().getGuiScale();
        drawSideNow = Math.max(drawSideNow, (int) Math.ceil(Math.max(w, h) * scale));
        drawAreaNow = Math.max(drawAreaNow, (long) Math.max(0, w) * Math.max(0, h));
    }

    /** 그린 크기에 맞는 해독 크기 단계. 아직 안 그렸으면 지금 크기. */
    int wantedSide() {
        if (drawSide <= 0) return decodeSide;
        for (int s : SIDES) if (s >= drawSide) return s;
        return MediaSources.PLAYER_MAX_SIDE;
    }

    int decodeSide() { return decodeSide; }

    /** 해독 자리를 원하는가: 불러왔고, 영상이 있고, 최근에 그렸다. 재생 중이면 우선({@link MediaPlayers#rankVideos}). */
    boolean wantsVideoSlot() { return state == State.READY && video && info != null && info.hasVideo() && videoWanted && !released; }

    long drawArea() { return drawArea; }

    boolean decoding() { return videoRunning; }

    boolean slotAllowed() { return slotAllowed; }

    /** {@link MediaPlayers} 가 정한 해독 자리. 빼앗기면 해독을 멈추고(마지막 그림은 남는다) 다시 받으면 지금 위치부터 연다. */
    void setSlotAllowed(boolean allowed) {
        if (allowed == slotAllowed) return;
        slotAllowed = allowed;
        if (!allowed && videoRunning) stopVideoForRestart();
    }

    /** 영상 스레드를 멈추고, 끝나면 다시 열 수 있게 둔다(크기 바꾸기·자리 내주기). */
    private void stopVideoForRestart() {
        restartAfterStop = true;
        videoStop = true;
    }

    /** 자리가 없는 영상의 첫 프레임을 작은 크기로 한 장만 해독한다(한 번에 하나씩, 따로 스레드 하나). */
    private void requestThumbnail() {
        if (thumbBusy || thumb != null || file == null || released) return;
        thumbBusy = true;
        Path f = file;
        long at = currentMs();
        int side = Math.min(wantedSide(), 320);
        THUMBS.execute(() -> {
            try (MediaDecoder d = MediaDecoders.open(f, ext, new MediaDecoder.Options(side, true, false))) {
                if (at > 0) d.seek(at / 1000.0);
                for (int i = 0; i < 240; i++) {                        // 첫 영상 프레임(소리 패킷은 건너뛴다)
                    MediaDecoder.Packet p = d.next();
                    if (p == null) break;
                    if (p instanceof MediaDecoder.VideoFrame vf) {
                        thumb = new Timed(vf.argb(), vf.width(), vf.height(), vf.ptsMs(), -1);
                        break;
                    }
                }
            } catch (IOException | RuntimeException | LinkageError e) {
                LOG.debug("[better-uiux] video '{}' first frame failed: {}", src, e.toString());
            } finally {
                thumbBusy = false;
            }
        });
    }

    private void startVideoThread() {
        if (videoRunning || released || file == null || state != State.READY || !slotAllowed) return;   // 해독 자리가 없으면 열지 않는다(F10v)
        if (videoFailures.waiting(System.currentTimeMillis())) return;       // 실패한 뒤 쉬는 중(프레임마다 새 스레드를 띄우지 않는다)
        if (VIDEO_THREADS.get() >= MediaPlayers.maxVideos()) return;   // 동시에 너무 많이 해독하지 않는다(다음 프레임에 다시)
        decodeSide = wantedSide();
        smallerSinceMs = 0;
        VIDEO_THREADS.incrementAndGet();
        videoRunning = true;
        videoStop = false;
        requestVideoSeek(clock.positionMs());                          // 쉬었다 다시 시작하면 지금 위치부터
        Thread t = new Thread(this::videoLoop, "better-uiux-video-" + key);
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private void videoLoop() {
        try (MediaDecoder d = MediaDecoders.open(file, ext, new MediaDecoder.Options(decodeSide, true, false))) {
            double frameMs = 1000.0 / Math.max(1.0, d.info().fps() > 0 ? d.info().fps() : 30);
            long dur = Math.round(d.info().durationSec() * 1000);
            int gen = -1;
            long offset = 0, lastPts = 0;
            while (!videoStop && videoWanted) {
                int g = seekGen.get();
                if (g != gen) {                                        // 시간 이동: 회차와 미디어 안 위치로 나눠 옮긴다
                    gen = g;
                    long target = seekTargetMs;
                    long inMedia = loop && dur > 0 ? target % dur : target;
                    offset = target - inMedia;
                    d.seek(inMedia / 1000.0);
                    videoEnded = false;
                    videoFailures.seeked();
                }
                MediaDecoder.Packet p = d.next();
                if (p == null) {
                    if (loop) {
                        offset += Math.max(dur, Math.round(lastPts + frameMs));
                        d.seek(0);
                        continue;
                    }
                    videoEnded = true;
                    while (!videoStop && videoWanted && seekGen.get() == gen) TimeUnit.MILLISECONDS.sleep(50);   // 끝: 시간 이동을 기다린다
                    continue;
                }
                if (!(p instanceof MediaDecoder.VideoFrame f)) continue;
                lastPts = f.ptsMs();
                Timed t = new Timed(f.argb(), f.width(), f.height(), offset + f.ptsMs(), gen);
                while (!videoStop && videoWanted && seekGen.get() == gen) {
                    if (!frames.offer(t, 50, TimeUnit.MILLISECONDS)) continue;
                    videoFailures.offered(t.ptsMs());                  // 1초 넘게 해독하면 실패를 0 으로(프레임 하나로는 끊지 않는다)
                    break;
                }
            }
        } catch (IOException | RuntimeException | LinkageError e) {
            videoFailed(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            videoRunning = false;
            VIDEO_THREADS.decrementAndGet();
            if (restartAfterStop) {                                    // 크기를 바꾸거나 자리를 내주려고 멈췄다: 다음 그리기에서 다시 열 수 있게
                restartAfterStop = false;
                videoStop = false;
            }
        }
    }

    /** 영상 스레드에서: 실패를 세고 다음 시도를 미룬다. {@link #MAX_VIDEO_FAILURES} 번째면 포기한다(WARN 은 불러온 뒤 처음과 포기할 때만). */
    private void videoFailed(Throwable e) {
        VideoFailures.Outcome o = videoFailures.failed(System.currentTimeMillis());   // 영상 스레드는 한 번에 하나뿐이다
        int n = videoFailures.count();
        if (o == VideoFailures.Outcome.GAVE_UP) {
            Path f = file;
            failedStamp = f == null ? "" : stamp(f);
            error = e.getMessage();
            state = State.FAILED;
            LOG.warn("[better-uiux] video '{}' failed to decode {} times; stopped until the file changes: {}", src, n, e.getMessage());
            return;
        }
        if (o == VideoFailures.Outcome.WARN) LOG.warn("[better-uiux] video '{}' decode error (reopening shortly): {}", src, e.getMessage());
        else LOG.debug("[better-uiux] video '{}' decode error #{}: {}", src, n, e.getMessage());
    }

    /** 파일이 바뀌었는지 볼 표시(크기:수정 시각). 없으면 "missing". */
    private static String stamp(Path f) {
        try {
            return Files.size(f) + ":" + Files.getLastModifiedTime(f).toMillis();
        } catch (IOException | RuntimeException e) {
            return "missing";
        }
    }

    // ---- 소리 ----

    private void restartSound() {
        stopSound();
        wrapsAtLoopOff = -1;
        if (clock.suspended()) return;                                 // 게임이 이 범주를 멈춘 동안은 만들지 않는다: 풀리면 frame() 이 지금 위치에서 만든다
        if (!clock.playing() || !wantsSound() || file == null) return;
        if (SOUNDS.get() >= MAX_SOUNDS) return;                        // 동시에 너무 많이 내지 않는다(다음 프레임에 다시)
        MediaDecoder.Info i = info;
        double tempo = playbackRate != 1 && preservesPitch ? playbackRate : 1;
        float pitch = playbackRate != 1 && !preservesPitch ? (float) playbackRate : 1f;
        var stream = new MediaSoundInstance.PcmStream(file, src, currentMs() / 1000.0, loop, i.sampleRate(), tempo, pitch,
                () -> currentMs() / 1000.0);                           // 해독기를 연 순간의 위치로 탐색한다(code-issues 8.7-5)
        MediaSoundInstance s = MediaSoundInstance.create(category, stream, () -> muted ? 0 : volume);
        if (s == null) return;
        sound = s;
        soundStarts++;
        soundStartedMs = System.currentTimeMillis();
        soundFinishedMs = 0;
        SOUNDS.incrementAndGet();
        soundCounted = true;
        Minecraft.getInstance().getSoundManager().play(s);
    }

    private void stopSound() {
        if (sound == null) return;
        sound.halt();
        Minecraft.getInstance().getSoundManager().stop(sound);
        sound = null;
        if (soundCounted) SOUNDS.decrementAndGet();
        soundCounted = false;
    }

    // ---- 확인용 ----

    /** 엔진이 이 재생기의 소리를 실제로 내고 있는가. */
    boolean soundActive() { return sound != null && Minecraft.getInstance().getSoundManager().isActive(sound); }

    boolean textureReady() { return uploaded; }

    /** 텍스처에 올린 프레임의 시각(ms, 반복 회차 포함). 아직 없으면 -1. */
    long shownPtsMs() { return shownPtsMs; }

    int videoFailures() { return videoFailures.count(); }

    private int soundStarts;

    /** 소리 객체의 지금 볼륨(없으면 -1, GameTest 용). */
    float soundVolume() { return sound == null ? -1 : sound.getVolume(); }

    int soundStarts() { return soundStarts; }

    static int soundCount() { return SOUNDS.get(); }

    // ---- 정리 ----

    void release() {
        if (released) return;
        released = true;
        videoStop = true;
        stopSound();
        releaseTexture();
        frames.clear();
    }

    static SoundSource category(String name) {
        if (name == null || name.isBlank()) return SoundSource.UI;
        String n = name.trim().toLowerCase(Locale.ROOT);
        for (SoundSource s : SoundSource.values()) if (s.getName().equals(n) || s.name().toLowerCase(Locale.ROOT).equals(n)) return s;
        return SoundSource.UI;
    }
}
