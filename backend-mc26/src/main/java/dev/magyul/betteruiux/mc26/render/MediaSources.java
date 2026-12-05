package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.media.MediaDecoder;
import dev.magyul.betteruiux.core.media.MediaDecoders;
import dev.magyul.betteruiux.core.media.MediaFormats;
import dev.magyul.betteruiux.core.net.RemoteMedia;
import dev.magyul.betteruiux.core.net.RemoteUrl;
import dev.magyul.betteruiux.core.render.VideoSource;
import dev.magyul.betteruiux.mc26.RemoteAccess;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 영상/소리 {@code src} 를 해독기가 읽을 로컬 파일로 바꾸고({@link #resolve}), 크기·길이 같은 정보를 미리 알아 둔다({@link #info}).
 *
 * <ul>
 *   <li>{@code file:이름} → {@code config/better-uiux/images/이름}(없으면 모드에 든 기본 파일을 캐시로 꺼낸다). 폴더 밖 경로는 거부.</li>
 *   <li>UI 팩 자산({@code uipack://...})과 https 주소 → 받은 내용을 {@code config/better-uiux/cache/media/<해시>.<확장자>} 에 둔다.</li>
 * </ul>
 * FFmpeg 는 파일 경로만 읽게 해 두었으므로(안전 설정) 메모리의 바이트를 그대로 넘기지 않고 이렇게 파일로 떨군다.
 */
public final class MediaSources {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final String PREFIX = "file:";
    static final long CACHE_LIMIT_BYTES = 512L * 1024 * 1024;
    private static final long RETRY_MS = 5000, REMOTE_RETRY_MS = 30_000, REMOTE_RETRY_MAX_MS = 600_000;

    private static volatile Path baseDir;
    private static final ExecutorService PROBE = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "better-uiux-media-probe");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private MediaSources() {}

    public static void init(Path configBaseDir) { baseDir = configBaseDir; }

    /** 이 src 를 영상/소리로 다루는가(확장자로 판단: file:, UI 팩, https). */
    public static boolean handles(String src) {
        if (src == null) return false;
        String s = src.trim();
        if (!(s.startsWith(PREFIX) || UiPacks.isAsset(s) || RemoteUrl.looksRemote(s))) return false;
        return MediaFormats.isMedia(s);
    }

    // ---- 파일로 ----

    /** src → 로컬 파일. 원격 주소의 크기 상한은 확장자로 정한다(태그를 모를 때: 크기 알아보기). 백그라운드 스레드에서만 부른다. */
    public static Path resolve(String src) throws IOException {
        return resolve(src, MediaFormats.isAudio(src.trim()) ? RemoteMedia.Kind.AUDIO : RemoteMedia.Kind.VIDEO);
    }

    /**
     * src → 로컬 파일. 원격 주소의 크기 상한은 태그를 따른다(결정 D21): {@code <audio src="https://….webm">} 은 소리 상한이다.
     * 네트워크/디스크를 기다리므로 백그라운드 스레드에서만 부른다.
     */
    public static Path resolve(String src, RemoteMedia.Kind kind) throws IOException {
        String s = src.trim();
        String ext = MediaFormats.extension(s);
        if (RemoteUrl.looksRemote(s)) return cache(RemoteAccess.fetch(s, kind), ext);
        if (UiPacks.isAsset(s)) return cache(UiPacks.readAsset(s, VideoSource.MAX_BYTES), ext);
        if (!s.startsWith(PREFIX)) throw new IOException("지원하지 않는 주소: " + s);
        String name = s.substring(PREFIX.length()).trim();
        if (!safe(name)) throw new IOException("허용되지 않는 파일 이름: " + name);
        Path base = baseDir;
        if (base != null) {
            Path images = base.resolve("images").normalize();
            Path f = images.resolve(name).normalize();
            if (f.startsWith(images) && Files.isRegularFile(f)) {
                if (Files.size(f) > VideoSource.MAX_BYTES) throw new IOException("파일이 너무 큽니다");
                return f;
            }
        }
        try (InputStream in = MediaSources.class.getResourceAsStream("/assets/better_uiux/images/" + name)) {   // 모드에 든 기본 파일
            if (in == null) throw new IOException("파일을 찾을 수 없습니다: " + name);
            byte[] data = in.readNBytes(VideoSource.MAX_BYTES + 1);
            if (data.length > VideoSource.MAX_BYTES) throw new IOException("파일이 너무 큽니다");
            return cache(data, ext);
        }
    }

    static boolean safe(String name) {
        return !name.isBlank() && name.length() <= 160 && !name.contains("..") && !name.startsWith("/") && !name.startsWith("\\")
                && name.matches("[A-Za-z0-9_./ -]+");
    }

    /** 캐시 폴더의 확인·쓰기·옮기기·정리를 한 번에 하나씩(code-issues 8.10-10). */
    private static final Object CACHE_LOCK = new Object();

    /**
     * 내용 해시 이름으로 캐시 폴더에 쓴다(이미 있으면 그대로). 같은 내용을 두 재생기가 함께 풀면 전에는 둘 다 쓰고 뒤의 것이
     * 앞의 것이 막 연 파일 위로 옮겨(REPLACE_EXISTING) Windows 에서 "다른 프로세스가 사용 중" 으로 열기가 실패할 수 있었다.
     * 이제 확인부터 옮기기까지 잠그고, 있는 파일은 바꾸지 않는다.
     */
    static Path cache(byte[] data, String ext) throws IOException {
        synchronized (CACHE_LOCK) {
            return cacheLocked(data, ext);
        }
    }

    private static Path cacheLocked(byte[] data, String ext) throws IOException {
        Path base = baseDir;
        if (base == null) throw new IOException("미디어 캐시가 초기화되지 않았습니다");
        Path dir = base.resolve("cache").resolve("media");
        Files.createDirectories(dir);
        String safeExt = ext.matches("[a-z0-9]{1,5}") ? ext : "bin";
        Path f = dir.resolve(sha1(data) + "." + safeExt);
        if (Files.isRegularFile(f) && Files.size(f) == data.length) {
            try {
                Files.setLastModifiedTime(f, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));   // 최근에 씀(정리 순서)
            } catch (IOException ignored) {
                // 시각을 못 바꿔도 쓰는 데는 문제없다
            }
            return f;
        }
        Path tmp = Files.createTempFile(dir, ".dl", ".tmp");
        Files.write(tmp, data);
        try {
            // 같은 이름의 크기가 다른 파일(끊긴 예전 쓰기 등)만 바꾼다: 이름이 내용 해시라 크기가 같으면 위에서 이미 돌려줬다
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // 그 파일을 재생기가 열어 두어 Windows 가 덮어쓰기를 거부했다(다른 게임 인스턴스가 같은 폴더를 쓰는 등)
            Files.deleteIfExists(tmp);
            if (Files.isRegularFile(f) && Files.size(f) == data.length) return f;
            throw e;
        }
        trim(dir, f);
        return f;
    }

    private static void trim(Path dir, Path keep) {
        try (Stream<Path> s = Files.list(dir)) {
            List<Path> files = new ArrayList<>(s.filter(Files::isRegularFile).toList());
            long total = 0;
            for (Path p : files) total += Files.size(p);
            if (total <= CACHE_LIMIT_BYTES) return;
            files.sort(java.util.Comparator.comparingLong(p -> {
                try { return Files.getLastModifiedTime(p).toMillis(); } catch (IOException e) { return 0L; }
            }));
            for (Path p : files) {
                if (total <= CACHE_LIMIT_BYTES) break;
                if (p.equals(keep)) continue;
                long n = Files.size(p);
                try {
                    Files.deleteIfExists(p);
                    total -= n;
                } catch (IOException ignored) {
                    // 쓰는 중인 파일(Windows) 등은 다음에
                }
            }
        } catch (IOException ignored) {
            // 정리 실패는 무시
        }
    }

    private static String sha1(byte[] d) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(d)).substring(0, 24);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- 정보(크기/길이) ----

    private record Probe(MediaDecoder.Info info, long failedAt, List<Runnable> waiting, int failures) {}

    /**
     * 실패한 알아보기를 다시 할 때까지의 시간. 파일·팩은 {@value #RETRY_MS}ms, https 는 다시 내려받으므로 {@value #REMOTE_RETRY_MS}ms 부터
     * 두 배씩, 최대 {@value #REMOTE_RETRY_MAX_MS}ms({@code ExternalVideos} 와 같다, code-issues 8.12-9).
     */
    static long retryMs(String src, int failures) {
        if (!RemoteUrl.looksRemote(src)) return RETRY_MS;
        return Math.min(REMOTE_RETRY_MAX_MS, REMOTE_RETRY_MS << Math.min(10, Math.max(0, failures - 1)));
    }

    private static final Map<String, Probe> INFO = new ConcurrentHashMap<>();

    /**
     * 영상/소리 정보(축소한 영상 크기, 길이 ...). 아직 모르면 null 을 돌려주고 백그라운드에서 알아본 뒤 {@code onReady} 를 렌더 스레드에서 한 번 부른다.
     * 실패하면 null(파일은 5초, https 는 30초부터 두 배씩 늘려 다시 알아본다).
     */
    public static MediaDecoder.Info info(String src, Runnable onReady) {
        String key = src.trim();
        Probe p = INFO.get(key);
        if (p != null && p.info() != null) return p.info();
        if (p != null && p.failedAt() == 0) {                          // 알아보는 중
            if (onReady != null) synchronized (p.waiting()) { p.waiting().add(onReady); }
            return null;
        }
        if (p != null && System.currentTimeMillis() - p.failedAt() < retryMs(key, p.failures())) return null;
        int failed = p == null ? 0 : p.failures();
        Probe fresh = new Probe(null, 0, new ArrayList<>(), failed);
        if (onReady != null) fresh.waiting().add(onReady);
        INFO.put(key, fresh);
        PROBE.execute(() -> {
            MediaDecoder.Info info = null;
            try (MediaDecoder d = MediaDecoders.open(resolve(key), MediaFormats.extension(key), new MediaDecoder.Options(PLAYER_MAX_SIDE, true, true))) {
                info = d.info();
            } catch (IOException | RuntimeException | LinkageError e) {
                LOG.warn("[better-uiux] could not open media '{}': {}", key, e.getMessage());
            }
            INFO.put(key, new Probe(info, info == null ? System.currentTimeMillis() : 0, List.of(), info == null ? failed + 1 : 0));
            List<Runnable> run;
            synchronized (fresh.waiting()) { run = new ArrayList<>(fresh.waiting()); }
            Minecraft.getInstance().execute(() -> run.forEach(Runnable::run));
        });
        return null;
    }

    /** 영상 크기 {w, h}(크기를 정하지 않은 {@code <video>} 의 자리). 소리만 있거나 모르면 null. */
    public static int[] size(String src, Runnable onReady) {
        MediaDecoder.Info i = info(src, onReady);
        return i == null || !i.hasVideo() ? null : new int[] {i.width(), i.height()};
    }

    /** FFmpeg 가 새로 준비되면(이전에 "FFmpeg 필요" 로 실패한 것도) 다시 알아보게 한다. */
    public static void forgetFailures() { INFO.values().removeIf(p -> p.info() == null && p.failedAt() != 0); }

    /** 해독 크기 상한(가장 긴 변). */
    public static final int PLAYER_MAX_SIDE = 960;
}
