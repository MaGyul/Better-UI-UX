package dev.magyul.betteruiux.mc26.render;


import dev.magyul.betteruiux.mc26.RemoteAccess;
import dev.magyul.betteruiux.core.net.RemoteUrl;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.render.VideoSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 요소가 아닌 곳의 영상(CSS {@code background-image: url(x.webm)}, {@code <image src="x.mp4">} 등)을 src 단위로 공유해 소리 없이 반복 재생한다.
 * {@code <video>} 요소는 {@link MediaPlayers}(요소마다 따로, 소리 포함)가 맡는다. 형식/위치는 {@link MediaSources}.
 *
 * <ul>
 *   <li>파일 위치: {@code config/better-uiux/images/<이름>}(없으면 기본 제공). 폴더 밖 경로는 거부한다.</li>
 *   <li>해독은 영상마다 백그라운드 스레드(순수 Java JCodec)에서 하고, 렌더 스레드는 재생 시각에 맞는 가장 최근 프레임만 {@link DynamicTexture} 에 올린다.</li>
 *   <li>해독은 재생 속도보다 빨리 가지 않는다(대기 프레임 4개). 몇 초 동안 그려지지 않으면 해독 스레드가 멈추고, 다시 그려지면 처음부터 재생한다.</li>
 *   <li>상한: 동시에 최대 {@value #MAX_ACTIVE}개 재생(해독 스레드는 쫓겨난 항목 것까지 전역으로 센다), 해독 크기는 가장 긴 변 {@value #MAX_SIDE}px 이하로 줄인다.
 *       계속 반복(loop) 재생한다.</li>
 *   <li>다시 열면(쉬었다 다시 그릴 때, 실패 뒤 다시 시도) 그때 고른 해독기의 크기를 쓴다: 프레임마다 크기를 실어 바뀌면 텍스처를 다시 만든다.</li>
 *   <li>실패한 영상은 그리는 동안 {@value #RETRY_MS}ms 마다(https 는 다시 받으므로 {@value #REMOTE_RETRY_MS}ms 부터 두 배씩 늘려), 그리고 FFmpeg 가 준비될 때({@link #retryFailures()}) 다시 연다.</li>
 *   <li>캐시는 {@value #MAX_ENTRIES}개 안팎. 프레임 끝({@link RenderFrames#endFrame()})에 그 프레임에 그리지 않은 것만 오래된 것부터 쫓아낸다.</li>
 * </ul>
 */
public final class ExternalVideos {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    static final int MAX_ACTIVE = 3, MAX_ENTRIES = 6, MAX_SIDE = 960, QUEUE = 4;
    private static final long IDLE_STOP_MS = 2500, RETRY_MS = 5000, REMOTE_RETRY_MS = 30_000, REMOTE_RETRY_MAX_MS = 600_000;
    private static final String PREFIX = "file:";

    private static Path baseDir;
    /** 돌고 있는 해독 스레드 수(쫓겨난 항목의 스레드도 끝날 때까지 센다). */
    private static final java.util.concurrent.atomic.AtomicInteger RUNNING = new java.util.concurrent.atomic.AtomicInteger();
    private static int created, textureSerial;
    /** 프레임 중간에 바꾼 텍스처: 이번 프레임에 모아 둔 그리기가 쓸 수 있어 프레임 끝에 닫는다. */
    private static final List<Map.Entry<Identifier, DynamicTexture>> RETIRED = new ArrayList<>();

    private ExternalVideos() {}

    public static void init(Path configBaseDir) { baseDir = configBaseDir; }

    private static String nameOf(String src) {
        return RemoteUrl.looksRemote(src) || UiPacks.isAsset(src) ? src.trim() : src.substring(PREFIX.length()).trim();
    }

    public static boolean handles(String src) { return MediaSources.handles(src) && dev.magyul.betteruiux.core.media.MediaFormats.isVideo(src); }

    /** 해독한 프레임. 크기는 프레임을 만든 해독기의 것이다(다시 열면 처음과 다를 수 있다). */
    private record Timed(int[] argb, int w, int h, long ptsMs) {}

    private enum State { OPENING, READY, FAILED }

    private static final class Entry {
        final String name;
        volatile State state = State.OPENING;
        volatile String error;
        volatile long failedAt;                                      // 실패한 때(다시 시도 타이머). 0 이면 다음에 바로 다시 연다
        volatile int failures;                                       // 열리기 전까지 연달아 실패한 수(https 다시 받기 간격을 늘린다)
        volatile dev.magyul.betteruiux.core.media.MediaDecoder.Info info;
        volatile long lastUse = System.currentTimeMillis();
        volatile boolean running, stop;
        final BlockingQueue<Timed> queue = new ArrayBlockingQueue<>(QUEUE);
        volatile long startNs = System.nanoTime();
        final List<Runnable> onReady = new ArrayList<>();
        DynamicTexture texture;
        Identifier id;
        int texW, texH;
        boolean uploaded;
        long lastFrame = RenderFrames.current();                    // 마지막으로 그린 프레임(렌더 스레드)

        Entry(String name) { this.name = name; }
    }

    private static final Map<String, Entry> CACHE = new LinkedHashMap<>(8, 0.75f, true);

    // ---- 렌더 스레드 API ----

    /** 영상의 (줄인) 크기 {w, h}. 아직 여는 중이거나 실패하면 null — 준비되면 {@code onReady} 가 렌더 스레드에서 한 번 불린다. */
    public static int[] size(String src, Runnable onReady) {
        Entry e = entry(nameOf(src));
        if (e.state == State.OPENING && onReady != null) e.onReady.add(onReady);
        return e.state == State.READY ? new int[] {e.info.width(), e.info.height()} : null;
    }

    /** 재생하지 못한 영상이면 그 까닭, 아니면 null. */
    static String failure(String src) {
        Entry e = entry(nameOf(src));
        return e.state == State.FAILED ? (e.error == null ? "?" : e.error) : null;
    }

    /** 지금 보여 줄 프레임이 올라간 텍스처. 첫 프레임이 아직 없으면 null. */
    static ExternalImages.Frame texture(String src) {
        Entry e = entry(nameOf(src));
        e.lastUse = System.currentTimeMillis();
        e.lastFrame = RenderFrames.current();
        if (e.state == State.FAILED) return null;
        if (!e.running) start(e);                                    // 상한 때문에 아직 못 열었거나, 한동안 안 그려 멈췄다면 처음부터 다시
        if (e.state != State.READY) return null;
        long playheadMs = (System.nanoTime() - e.startNs) / 1_000_000L;
        Timed latest = null;
        for (Timed t = e.queue.peek(); t != null && t.ptsMs() <= playheadMs; t = e.queue.peek()) latest = e.queue.poll();
        if (latest != null) {
            ensureTexture(e, latest.w(), latest.h());
            ExternalImages.upload(e.texture, latest.w(), latest.h(), latest.argb());
            e.uploaded = true;
        }
        return e.uploaded ? new ExternalImages.Frame(e.id, e.texW, e.texH) : null;
    }

    /** 프레임 크기의 텍스처를 둔다. 크기가 바뀌면(다른 해독기로 다시 열었거나 파일이 바뀜) 새로 만들고, 옛것은 프레임 끝에 닫는다. */
    private static void ensureTexture(Entry e, int w, int h) {
        if (e.texture != null && e.texW == w && e.texH == h) return;
        if (e.texture != null) RETIRED.add(Map.entry(e.id, e.texture));
        e.texW = w;
        e.texH = h;
        e.texture = new DynamicTexture(() -> "better_uiux:video:" + e.name, w, h, false);
        e.id = Identifier.fromNamespaceAndPath("better_uiux", "dyn/v" + hash(e.name) + "_" + (textureSerial++));
        Minecraft.getInstance().getTextureManager().register(e.id, e.texture);
    }

    private static Entry entry(String name) {
        Entry e = CACHE.get(name);
        if (e == null) {
            e = new Entry(name);
            CACHE.put(name, e);
            created++;
            start(e);
        } else if (e.state == State.FAILED && System.currentTimeMillis() - e.failedAt >= retryDelay(e)) {   // 그리는 동안에도 다시 시도한다
            e.state = State.OPENING;
            e.error = null;
            e.uploaded = false;
            start(e);
        }
        return e;
    }

    /**
     * 실패한 영상을 다시 열 때까지 기다릴 시간. 로컬 파일은 {@value #RETRY_MS}ms. https 는 다시 열 때마다 파일을 다시 받으므로
     * (성공한 것만 캐시한다) {@value #REMOTE_RETRY_MS}ms 부터 실패할 때마다 두 배로, 최대 {@value #REMOTE_RETRY_MAX_MS}ms.
     */
    private static long retryDelay(Entry e) {
        if (!RemoteUrl.looksRemote(e.name)) return RETRY_MS;
        return Math.min(REMOTE_RETRY_MAX_MS, REMOTE_RETRY_MS << Math.min(10, Math.max(0, e.failures - 1)));
    }

    /** FFmpeg 가 새로 준비됐다: 실패한 영상을 다음에 그릴 때 바로 다시 연다(렌더 스레드). */
    public static void retryFailures() {
        for (Entry x : CACHE.values()) if (x.state == State.FAILED) x.failedAt = 0;
    }

    /** 프레임 {@code ended} 를 다 그렸다: 바꾼 텍스처를 닫고, 상한을 넘으면 그 프레임에 그리지 않은 항목을 오래된 것부터 쫓아낸다. */
    static void endFrame(long ended) {
        for (Map.Entry<Identifier, DynamicTexture> r : RETIRED) close(r.getKey(), r.getValue());
        RETIRED.clear();
        if (CACHE.size() <= MAX_ENTRIES) return;
        Iterator<Entry> it = CACHE.values().iterator();
        while (CACHE.size() > MAX_ENTRIES && it.hasNext()) {
            Entry x = it.next();
            if (x.lastFrame >= ended) continue;                      // 이번 프레임에 그렸다: 상한을 넘어도 둔다(쫓아내면 다음 프레임에 또 연다)
            freeResources(x);
            it.remove();
        }
    }

    private static void close(Identifier id, DynamicTexture texture) {
        try {
            Minecraft.getInstance().getTextureManager().release(id);
            texture.close();
        } catch (RuntimeException ex) {
            // 이미 닫혔으면 무시한다
        }
    }

    private static void freeResources(Entry e) {
        e.stop = true;
        if (e.texture != null) {
            close(e.id, e.texture);
            e.texture = null;
        }
    }

    // ---- GameTest 용 ----

    /** 항목 상태(GameTest 용). 캐시에 없으면 null. */
    public record Debug(String state, boolean running, int texW, int texH, boolean uploaded, String error, int failures) {}

    public static Debug debug(String src) {
        Entry e = CACHE.get(nameOf(src));
        return e == null ? null : new Debug(e.state.name(), e.running, e.texW, e.texH, e.uploaded, e.error, e.failures);
    }

    /** 돌고 있는 해독 스레드 수(GameTest 용). */
    public static int decoderThreads() { return RUNNING.get(); }

    /** 들고 있는 항목 수(GameTest 용). */
    public static int cachedCount() { return CACHE.size(); }

    /** 지금까지 만든 항목 수(GameTest 용: 쫓아내기·다시 만들기가 반복되지 않는지). */
    public static int createdCount() { return created; }

    // ---- 해독 스레드 ----

    private static void start(Entry e) {
        if (e.running) return;
        if (RUNNING.get() >= MAX_ACTIVE) return;                     // 동시에 너무 많이 재생하지 않는다(다음 프레임에 다시 시도)
        RUNNING.incrementAndGet();
        e.running = true;
        e.stop = false;
        e.queue.clear();
        e.startNs = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        Thread t = new Thread(() -> decodeLoop(e, mc), "better-uiux-video-" + e.name);
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private static void decodeLoop(Entry e, Minecraft mc) {
        String src = e.name.startsWith("file:") || RemoteUrl.looksRemote(e.name) || UiPacks.isAsset(e.name) ? e.name : PREFIX + e.name;
        var opts = new dev.magyul.betteruiux.core.media.MediaDecoder.Options(MAX_SIDE, true, false);   // 배경 영상은 소리 없이
        try (var dec = dev.magyul.betteruiux.core.media.MediaDecoders.open(MediaSources.resolve(src, dev.magyul.betteruiux.core.net.RemoteMedia.Kind.VIDEO),
                dev.magyul.betteruiux.core.media.MediaFormats.extension(src), opts)) {
            var info = dec.info();                                   // 다시 열 때도 지금 고른 해독기의 정보(크기가 처음과 다를 수 있다)
            if (!info.hasVideo()) throw new IOException("영상 트랙이 없습니다");
            e.info = info;
            e.failures = 0;
            if (e.state != State.READY) {
                e.state = State.READY;
                mc.execute(() -> {
                    List<Runnable> callbacks = new ArrayList<>(e.onReady);
                    e.onReady.clear();
                    for (Runnable r : callbacks) r.run();
                });
            }
            double frameMs = 1000.0 / Math.max(1.0, info.fps() > 0 ? info.fps() : 30);
            long loopOffsetMs = 0, lastPts = 0;
            while (!e.stop && System.currentTimeMillis() - e.lastUse < IDLE_STOP_MS) {
                var p = dec.next();
                if (p == null) {                                     // 끝: 처음부터 반복
                    loopOffsetMs += Math.max(Math.round(info.durationSec() * 1000), Math.round(lastPts + frameMs));
                    dec.seek(0);
                    continue;
                }
                if (!(p instanceof dev.magyul.betteruiux.core.media.MediaDecoder.VideoFrame f)) continue;
                lastPts = f.ptsMs();
                Timed timed = new Timed(f.argb(), f.width(), f.height(), loopOffsetMs + f.ptsMs());
                while (!e.stop && !e.queue.offer(timed, 50, TimeUnit.MILLISECONDS)) {
                    if (System.currentTimeMillis() - e.lastUse >= IDLE_STOP_MS) break;   // 소비자가 없다(안 그리는 중)
                }
            }
        } catch (IOException | RuntimeException | LinkageError ex) {
            LOG.warn("[better-uiux] could not play video '{}': {}", e.name, ex.getMessage());
            e.error = String.valueOf(ex.getMessage());
            e.failures++;
            e.failedAt = System.currentTimeMillis();
            e.state = State.FAILED;
            mc.execute(() -> {
                List<Runnable> callbacks = new ArrayList<>(e.onReady);
                e.onReady.clear();
                for (Runnable r : callbacks) r.run();
            });
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            RUNNING.decrementAndGet();
            e.running = false;
        }
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes())).substring(0, 20);
        } catch (java.security.NoSuchAlgorithmException ex) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
