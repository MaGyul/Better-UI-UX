package dev.magyul.betteruiux.mc26.render;


import dev.magyul.betteruiux.mc26.RemoteAccess;
import dev.magyul.betteruiux.core.net.RemoteUrl;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.render.ImageDecoder;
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
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 외부 이미지(png/jpg/bmp/gif)를 마인크래프트 동적 텍스처로 올린다. 문서에서는 {@code <image src="file:이름.png"/>} 로 쓴다.
 *
 * <ul>
 *   <li>파일은 {@code config/better-uiux/images/<이름>}, 없으면 기본 제공 {@code assets/better_uiux/images/<이름>}. 폴더 밖 경로는 거부한다.</li>
 *   <li>해독은 백그라운드 스레드({@link ImageDecoder}), 텍스처 올리기는 렌더 스레드. 준비되면 알림 콜백으로 문서가 다시 배치된다.</li>
 *   <li>GIF 는 시간에 따라 프레임이 바뀌며, 프레임이 바뀔 때만 한 번 올린다(공식 {@link DynamicTexture} 경로만 사용).</li>
 *   <li>캐시: 최대 {@value #MAX_ENTRIES}개, 전체 {@code MAX_PIXEL_BUDGET} 픽셀-프레임. 넘으면 프레임 끝({@link RenderFrames#endFrame()})에
 *       그 프레임에 그리지 않은 것만 오래 안 쓴 것부터 텍스처를 닫는다(한 화면이 상한보다 많이 그리면 그 동안은 다 둔다).
 *       쫓아낸 이미지의 크기는 기억해 두어, 배치만 묻는(스크롤 밖 등 그리지 않는) 이미지는 다시 해독하지 않는다.
 *       파일이 바뀌면(수정 시각) 다시 불러온다.</li>
 *   <li>실패한 https 이미지는 {@code REMOTE_RETRY_MS} 마다, 그리고 {@code [media] remote} 가 바뀌면 다시 받는다(stamp 가 늘 0 이라 파일처럼 알 수 없다).</li>
 * </ul>
 */
public final class ExternalImages {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    static final int MAX_ENTRIES = 32;
    private static final long MAX_PIXEL_BUDGET = 32_000_000L;
    private static final long RECHECK_MS = 2000, REMOTE_RETRY_MS = 30_000;
    private static final int MAX_WAITING = 16;
    private static final String PREFIX = "file:";

    private static Path baseDir;
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "better-uiux-image-decoder");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private enum State { LOADING, READY, FAILED }

    private static final class Entry {
        final String name;
        State state = State.LOADING;
        long stamp;                       // 불러온 파일의 수정 시각
        long checkedAt;                   // 마지막으로 수정 시각을 확인한 때
        ImageDecoder.Decoded image;
        String error;                     // 실패 까닭(오류 화면용)
        DynamicTexture texture;
        Identifier id;
        int shownFrame = -1;
        long startMs = System.currentTimeMillis();
        long failedAt;                    // 실패한 때(https 다시 받기 타이머)
        String remoteMode;                // https: 받을 때의 [media] remote
        long lastFrame = RenderFrames.current();   // 마지막으로 그린 프레임
        final List<Runnable> onReady = new ArrayList<>();

        Entry(String name) { this.name = name; }

        long cost() { return image == null ? 0 : (long) image.width() * image.height() * image.frames().size(); }
    }

    /** 최근에 쓴 순서(접근 순서)로 유지한다. */
    private static final Map<String, Entry> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    /** 쫓아낸 이미지의 크기(배치용, 픽셀은 버렸다). 최대 {@value #MAX_KNOWN}개. */
    private static final Map<String, Known> KNOWN = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Known> eldest) { return size() > MAX_KNOWN; }
    };
    private static final int MAX_KNOWN = 1024;
    private record Known(int w, int h, long stamp, long checkedAt) {}
    private static int loads;
    private static String remoteMode;
    private static long remoteModeAt;

    private ExternalImages() {}

    public static void init(Path configBaseDir) { baseDir = configBaseDir; }

    public static boolean handles(String src) { return src != null && (src.startsWith(PREFIX) || UiPacks.isAsset(src) || RemoteUrl.looksRemote(src)); }

    /** 캐시/읽기에 쓰는 이름: file: 이면 접두사를 뗀 이름, https 와 팩 이미지(uipack://)는 주소 전체. */
    private static String nameOf(String src) {
        return RemoteUrl.looksRemote(src) || UiPacks.isAsset(src) ? src.trim() : src.substring(PREFIX.length()).trim();
    }

    /** 이미지의 원래 크기 {w, h}. 아직 불러오는 중이거나 실패했으면 null({@code onReady} 는 준비되면 렌더 스레드에서 한 번 불린다). */
    public static int[] size(String src, Runnable onReady) {
        if (!handles(src)) return null;
        String name = nameOf(src);
        if (!CACHE.containsKey(name)) {                              // 쫓아낸 이미지: 배치는 기억해 둔 크기로 한다(그릴 때만 다시 해독한다)
            int[] known = knownSize(name);
            if (known != null) return known;
        }
        Entry e = entry(name, onReady);
        if (e.state == State.READY) return new int[] {e.image.width(), e.image.height()};
        // 쫓겨난 뒤 다시 보여 해독하는 동안에도 기억해 둔 크기로 놓는다: 아니면 스크롤할 때 아래 내용이 잠깐 올라갔다 내려온다(code-issues 8.12-8 b)
        return e.state == State.LOADING ? knownSize(name) : null;
    }

    /**
     * 쫓아낸 이미지의 기억해 둔 크기. 파일이 바뀌었으면(수정 시각, {@code RECHECK_MS} 에 한 번 확인) 잊고 null.
     * 배치는 그리지 않는(스크롤 밖에서 잘린) 이미지의 크기도 다시 배치할 때마다 묻는다: 그때마다 항목을 다시 만들면
     * 해독 → 준비 알림 → 다시 배치 → 프레임 끝에 또 쫓아냄이 끝없이 돈다.
     */
    private static int[] knownSize(String name) {
        Known k = KNOWN.get(name);
        if (k == null) return null;
        long now = System.currentTimeMillis();
        if (now - k.checkedAt() > RECHECK_MS) {
            if (fileStamp(name) != k.stamp()) {
                KNOWN.remove(name);
                return null;
            }
            KNOWN.put(name, new Known(k.w(), k.h(), k.stamp(), now));
        }
        return new int[] {k.w(), k.h()};
    }

    /** 불러오지 못한 이미지면 그 까닭, 아니면(불러오는 중, 성공) null. GameTest 도 쓴다. */
    public static String failure(String src) {
        if (!handles(src)) return null;
        Entry e = CACHE.get(nameOf(src));
        return e != null && e.state == State.FAILED ? e.error : null;
    }

    /** 지금 그릴 텍스처 id 와 이미지 크기. 준비되지 않았으면 null(그 자리는 비어 있다). */
    static Frame texture(String src) {
        if (!handles(src)) return null;
        Entry e = entry(nameOf(src), null);
        e.lastFrame = RenderFrames.current();
        if (e.state != State.READY) return null;
        if (e.texture == null) {
            e.texture = new DynamicTexture(() -> "better_uiux:" + e.name, e.image.width(), e.image.height(), false);
            e.id = Identifier.fromNamespaceAndPath("better_uiux", "dyn/" + hash(e.name + "@" + e.stamp));
            Minecraft.getInstance().getTextureManager().register(e.id, e.texture);
            e.shownFrame = -1;
        }
        int frame = e.image.frameAt(System.currentTimeMillis() - e.startMs);
        if (frame != e.shownFrame) {                                 // 프레임이 바뀔 때만 올린다
            upload(e, frame);
            e.shownFrame = frame;
        }
        return new Frame(e.id, e.image.width(), e.image.height());
    }

    record Frame(Identifier id, int width, int height) {}

    private static void upload(Entry e, int frame) {
        upload(e.texture, e.image.width(), e.image.height(), e.image.frames().get(frame));
    }

    /** ARGB 픽셀을 동적 텍스처에 올린다(렌더 스레드). 이미지와 영상이 함께 쓴다. */
    static void upload(DynamicTexture texture, int w, int h, int[] argb) {
        var pixels = texture.getPixels();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) pixels.setPixel(x, y, argb[y * w + x]);
        }
        texture.upload();
    }

    private static Entry entry(String name, Runnable onReady) {
        Entry e = CACHE.get(name);
        long now = System.currentTimeMillis();
        if (e != null && e.state != State.LOADING && now - e.checkedAt > RECHECK_MS) {
            e.checkedAt = now;
            if (fileStamp(name) != e.stamp || retryRemote(e, now)) {   // 파일이 바뀌었거나 실패한 https 를 다시 받을 때: 버리고 다시 불러온다
                discard(name, e);
                Entry fresh = new Entry(name);
                if (e.state == State.FAILED) fresh.onReady.addAll(e.onReady);   // 실패 동안 크기를 물은 문서: 이번에 되면 다시 배치한다
                e = fresh;
                e.checkedAt = now;
                CACHE.put(name, e);
                load(e);
            }
        }
        if (e == null) {
            e = new Entry(name);
            e.checkedAt = now;
            CACHE.put(name, e);
            load(e);
        }
        if (onReady != null && (e.state == State.LOADING || e.state == State.FAILED && e.onReady.size() < MAX_WAITING)) e.onReady.add(onReady);
        return e;
    }

    /** 실패한 https 항목을 다시 받을 때인가: 타이머가 지났거나 {@code [media] remote} 가 실패할 때와 다르다. */
    private static boolean retryRemote(Entry e, long now) {
        if (e.state != State.FAILED || !RemoteUrl.looksRemote(e.name)) return false;
        if (now - e.failedAt >= REMOTE_RETRY_MS) return true;
        if (remoteMode == null || now - remoteModeAt > RECHECK_MS) {   // 설정 파일은 RECHECK_MS 에 한 번만 읽는다
            remoteMode = RemoteAccess.currentMode();
            remoteModeAt = now;
        }
        return !remoteMode.equals(e.remoteMode);
    }

    private static void load(Entry e) {
        Minecraft mc = Minecraft.getInstance();
        DECODER.execute(() -> {
            ImageDecoder.Decoded decoded = null;
            long stamp = 0;
            String why = null;
            String mode = RemoteUrl.looksRemote(e.name) ? RemoteAccess.currentMode() : null;
            try {
                byte[] bytes = readBytes(e.name);
                stamp = fileStamp(e.name);
                decoded = ImageDecoder.decode(bytes);
            } catch (IOException | RuntimeException ex) {
                LOG.warn("[better-uiux] could not load image '{}': {}", e.name, ex.getMessage());
                why = String.valueOf(ex.getMessage());
            }
            String failure = decoded == null && why == null ? "?" : why;
            ImageDecoder.Decoded result = decoded;
            long st = stamp;
            mc.execute(() -> {
                e.image = result;
                e.stamp = st;
                e.state = result == null ? State.FAILED : State.READY;
                e.error = failure;
                e.remoteMode = mode;
                e.startMs = System.currentTimeMillis();
                e.failedAt = result == null ? e.startMs : 0;
                List<Runnable> callbacks = new ArrayList<>(e.onReady);
                e.onReady.clear();
                for (Runnable r : callbacks) r.run();
            });
        });
        loads++;
    }

    /**
     * 프레임 {@code ended} 를 다 그렸다: 상한을 넘으면 그 프레임에 그리지 않은 항목을 오래 안 쓴 것부터 닫는다.
     * 그 프레임에 그린 것은 상한을 넘어도 둔다(쫓아내면 다음 프레임에 또 해독해 끝없이 돈다). 불러오는 중인 것도 둔다.
     */
    static void endFrame(long ended) {
        for (Entry x : RETIRED) release(x);                         // 파일이 바뀌어 버린 항목: 그 프레임의 그리기가 다 쓴 뒤에 닫는다
        RETIRED.clear();
        long total = 0;
        for (Entry x : CACHE.values()) total += x.cost();
        Iterator<Entry> it = CACHE.values().iterator();
        while ((CACHE.size() > MAX_ENTRIES || total > MAX_PIXEL_BUDGET) && it.hasNext()) {
            Entry x = it.next();
            if (x.state == State.LOADING || x.lastFrame >= ended) continue;
            if (x.state == State.READY) KNOWN.put(x.name, new Known(x.image.width(), x.image.height(), x.stamp, System.currentTimeMillis()));
            total -= x.cost();
            release(x);
            it.remove();
        }
    }

    /** 들고 있는 항목 수(GameTest 용). */
    public static int cachedCount() { return CACHE.size(); }

    /** 지금까지 시작한 불러오기 수(GameTest 용: 쫓아내기·다시 해독이 반복되지 않는지). */
    public static int loadCount() { return loads; }

    /**
     * 파일이 바뀌어 다시 불러올 항목을 뺀다. 텍스처는 프레임 끝({@link #endFrame})에 닫는다: 같은 프레임에 앞서 줄 선 그리기가
     * 그 텍스처를 쓸 수 있다(영상과 같다, code-issues 8.12-8 a).
     */
    private static void discard(String name, Entry e) {
        if (e.texture != null) RETIRED.add(e);
        CACHE.remove(name);
    }

    /** 프레임 끝에 닫을, 버린 항목. 렌더 스레드만 쓴다. */
    private static final List<Entry> RETIRED = new ArrayList<>();

    private static void release(Entry e) {
        if (e.texture != null) {
            Minecraft.getInstance().getTextureManager().release(e.id);
            e.texture.close();
            e.texture = null;
        }
    }

    // ---- 파일 ----

    private static boolean safe(String name) {
        return !name.isBlank() && name.length() <= 160 && !name.contains("..") && !name.startsWith("/") && !name.startsWith("\\")
                && name.matches("[A-Za-z0-9_./ -]+");
    }

    private static Path file(String name) {
        return baseDir == null || !safe(name) ? null : baseDir.resolve("images").resolve(name).normalize();
    }

    private static long fileStamp(String name) {
        if (UiPacks.isAsset(name)) return UiPacks.assetStamp(name);
        try {
            Path f = file(name);
            return f != null && Files.isRegularFile(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
        } catch (IOException ex) {
            return 0;
        }
    }

    private static byte[] readBytes(String name) throws IOException {
        if (RemoteUrl.looksRemote(name)) return RemoteAccess.fetch(name, dev.magyul.betteruiux.core.net.RemoteMedia.Kind.IMAGE);
        if (UiPacks.isAsset(name)) return UiPacks.readAsset(name, ImageDecoder.MAX_BYTES);          // UI 팩 안의 이미지
        if (!safe(name)) throw new IOException("허용되지 않는 이미지 이름");
        Path f = file(name);
        if (f != null && f.startsWith(baseDir.resolve("images").normalize()) && Files.isRegularFile(f)) {
            if (Files.size(f) > ImageDecoder.MAX_BYTES) throw new IOException("파일이 너무 큽니다");
            return Files.readAllBytes(f);
        }
        try (InputStream in = ExternalImages.class.getResourceAsStream("/assets/better_uiux/images/" + name)) {
            if (in == null) throw new IOException("파일을 찾을 수 없습니다");
            return in.readNBytes(ImageDecoder.MAX_BYTES + 1);
        }
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes())).substring(0, 20);
        } catch (java.security.NoSuchAlgorithmException e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
