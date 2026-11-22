package dev.magyul.betteruiux.core.media;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * FFmpeg 네이티브를 필요할 때 내려받아(고정 표 {@link FfmpegNatives}, sha256 확인) 설정 폴더에 풀고 불러온다(마인크래프트 비의존).
 *
 * <ul>
 *   <li>위치: {@code <설정>/natives/ffmpeg-<버전>-<플랫폼>/}(네이티브 라이브러리만, 실행 파일은 풀지 않는다) + {@code installed.properties}.</li>
 *   <li>업데이트: 고정 버전이 바뀌면(모드 업데이트) 새 폴더를 받고 옛 {@code ffmpeg-*} 폴더는 지운다.</li>
 *   <li>오프라인/실패: {@link State#FAILED} 로 두고(부르는 쪽은 순수 Java 디코더를 쓴다) 1분 → 2분 → … 최대 30분 뒤 다시 시도한다.
 *       불러오기 자체가 실패하면(네이티브가 이 시스템과 안 맞음) 이번 실행에서는 다시 시도하지 않는다.</li>
 *   <li>상태가 바뀔 때마다 리스너를 부른다(작업 스레드에서). 렌더 스레드 일은 부르는 쪽이 넘긴다.</li>
 * </ul>
 */
public final class NativeFfmpeg {
    public enum State { DISABLED, UNSUPPORTED, MISSING, DOWNLOADING, LOADING, READY, FAILED }

    /** @param done/total 받은 바이트/전체 바이트(받는 중일 때), reason 실패 사유(번역됨), offline 연결 자체가 안 됐음 */
    public record Status(State state, long done, long total, String reason, boolean offline) {
        public boolean ready() { return state == State.READY; }
    }

    /** https 한 번 GET(리다이렉트를 따라가지 않는다)으로 {@code target} 에 쓴다. 200 이 아니거나 {@code maxBytes} 를 넘으면 IOException. */
    public interface Downloader {
        void download(URI uri, Path target, long maxBytes, LongConsumer progress) throws IOException;
    }

    /** 풀어 둔 폴더에서 네이티브를 불러온다. */
    public interface NativeLoader {
        void load(Path dir) throws Exception;
    }

    static final String MARKER = "installed.properties";
    static final long FIRST_RETRY_MS = 60_000, MAX_RETRY_MS = 30 * 60_000;
    private static final long MAX_EXTRACT_BYTES = 512L * 1024 * 1024;

    private final Path root;
    private final String platform;
    private final String dirName;
    private final List<FfmpegNatives.Artifact> artifacts;
    private final Downloader downloader;
    private final NativeLoader loader;
    private final LongSupplier clock;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private volatile Status status;
    private boolean running;                  // 작업 스레드가 도는 중(this 로 잠금)
    private boolean loadFailed;               // 불러오기 실패: 이번 실행에서는 다시 시도하지 않는다
    private long nextRetryAt;
    private long retryDelay = FIRST_RETRY_MS;

    /**
     * @param root     {@code <설정>/natives}
     * @param platform bytedeco 플랫폼 이름(표에 없으면 null → {@link State#UNSUPPORTED})
     * @param enabled  false 면 {@link State#DISABLED}(설정 {@code [media] ffmpeg = "off"})
     */
    public NativeFfmpeg(Path root, String platform, boolean enabled, Downloader downloader, NativeLoader loader, LongSupplier clock) {
        this(root, platform, platform == null ? null : FfmpegNatives.installDirName(platform),
                platform == null ? List.of() : FfmpegNatives.PLATFORMS.getOrDefault(platform, List.of()), enabled, downloader, loader, clock);
    }

    NativeFfmpeg(Path root, String platform, String dirName, List<FfmpegNatives.Artifact> artifacts, boolean enabled,
                 Downloader downloader, NativeLoader loader, LongSupplier clock) {
        this.root = root;
        this.platform = platform;
        this.dirName = dirName;
        this.artifacts = artifacts;
        this.downloader = downloader;
        this.loader = loader;
        this.clock = clock;
        State s = !enabled ? State.DISABLED : platform == null || artifacts.isEmpty() ? State.UNSUPPORTED : State.MISSING;
        String why = s == State.DISABLED ? I18n.tr("better_uiux.media.ffmpeg.disabled")
                : s == State.UNSUPPORTED ? I18n.tr("better_uiux.media.ffmpeg.unsupported_platform",
                        System.getProperty("os.name") + " " + System.getProperty("os.arch")) : null;
        this.status = new Status(s, 0, 0, why, false);
    }

    // ---- 전역 인스턴스 ----

    private static volatile NativeFfmpeg global;

    /**
     * 모드 시작 때 한 번. {@code enabled} 가 true 면 곧바로 백그라운드에서 설치/불러오기를 시작한다.
     *
     * @param listener 상태가 바뀔 때마다(작업 스레드에서) 불린다. 시작 전에 걸리므로 첫 상태 변화도 놓치지 않는다. null 가능.
     */
    public static NativeFfmpeg init(Path configBaseDir, boolean enabled, java.util.function.Consumer<Status> listener) {
        NativeFfmpeg n = new NativeFfmpeg(configBaseDir.resolve("natives"), FfmpegNatives.currentPlatform(), enabled,
                new JdkDownloader(), FfmpegLoader::load, System::currentTimeMillis);
        if (listener != null) n.addListener(() -> listener.accept(n.status()));
        global = n;
        n.request();
        return n;
    }

    /** 전역 인스턴스(초기화 전이면 null). */
    public static NativeFfmpeg get() { return global; }

    /** 전역 인스턴스가 있고 FFmpeg 를 쓸 수 있는가. */
    public static boolean available() {
        NativeFfmpeg n = global;
        return n != null && n.status.ready();
    }

    // ---- 상태 ----

    public Status status() { return status; }

    public String platform() { return platform; }

    /** 상태가 바뀌면 불린다(작업 스레드). */
    public void addListener(Runnable r) { listeners.add(r); }

    public void removeListener(Runnable r) { listeners.remove(r); }

    private void set(Status s) {
        status = s;
        for (Runnable r : listeners) {
            try {
                r.run();
            } catch (RuntimeException ignored) {
                // 리스너 오류는 설치를 막지 않는다
            }
        }
    }

    /**
     * 아직 준비되지 않았으면 백그라운드에서 설치/불러오기를 시작한다(이미 도는 중이거나, 다시 시도할 때가 아니면 아무것도 안 한다).
     * 미디어를 열 때마다 불러도 된다.
     *
     * @return 작업을 새로 시작했으면 true
     */
    public boolean request() {
        synchronized (this) {
            if (!shouldStart()) return false;
            running = true;
        }
        Thread t = new Thread(this::runGuarded, "better-uiux-ffmpeg-install");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
        return true;
    }

    /** 테스트용: 같은 스레드에서 한 번 돈다. */
    boolean runNow() {
        synchronized (this) {
            if (!shouldStart()) return false;
            running = true;
        }
        runGuarded();
        return true;
    }

    private boolean shouldStart() {
        if (running || loadFailed) return false;
        State s = status.state();
        if (s == State.MISSING) return true;
        return s == State.FAILED && clock.getAsLong() >= nextRetryAt;
    }

    private void runGuarded() {
        try {
            run();
        } finally {
            synchronized (this) { running = false; }
        }
    }

    private void run() {
        Path dir = root.resolve(dirName);
        try {
            if (!isInstalled(dir)) install(dir);
            removeOldVersions();
        } catch (IOException | RuntimeException e) {
            boolean offline = isOffline(e);
            String why = offline ? I18n.tr("better_uiux.media.ffmpeg.offline") : I18n.tr("better_uiux.media.ffmpeg.install_failed", message(e));
            synchronized (this) {
                nextRetryAt = clock.getAsLong() + retryDelay;
                retryDelay = Math.min(MAX_RETRY_MS, retryDelay * 2);
            }
            set(new Status(State.FAILED, 0, 0, why, offline));
            return;
        }
        set(new Status(State.LOADING, 0, 0, null, false));
        try {
            loader.load(dir);
        } catch (Throwable e) {                                         // UnsatisfiedLinkError 등
            synchronized (this) { loadFailed = true; }
            set(new Status(State.FAILED, 0, 0, I18n.tr("better_uiux.media.ffmpeg.load_failed", message(e)), false));
            return;
        }
        synchronized (this) { retryDelay = FIRST_RETRY_MS; }
        set(new Status(State.READY, 0, 0, null, false));
    }

    // ---- 설치 ----

    /** 표식 파일의 폴더 이름과 파일 목록(이름=크기)이 실제와 같으면 설치된 것으로 본다. */
    boolean isInstalled(Path dir) {
        Path marker = dir.resolve(MARKER);
        if (!Files.isRegularFile(marker)) return false;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(marker)) {
            p.load(in);
        } catch (IOException e) {
            return false;
        }
        if (!dirName.equals(p.getProperty("dir"))) return false;
        String files = p.getProperty("files", "");
        if (files.isBlank()) return false;
        for (String item : files.split(",")) {
            int eq = item.lastIndexOf('=');
            if (eq <= 0) return false;
            Path f = dir.resolve(item.substring(0, eq));
            try {
                if (!Files.isRegularFile(f) || Files.size(f) != Long.parseLong(item.substring(eq + 1))) return false;
            } catch (IOException | NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    private void install(Path dir) throws IOException {
        Path tmp = root.resolve(dirName + ".part");
        deleteTree(tmp);
        Files.createDirectories(tmp);
        long total = 0;
        for (FfmpegNatives.Artifact a : artifacts) total += a.size();
        long[] done = {0};
        long all = total;
        set(new Status(State.DOWNLOADING, 0, all, null, false));
        Map<String, Long> files = new LinkedHashMap<>();
        for (FfmpegNatives.Artifact a : artifacts) {
            URI uri = checkedUri(a.url());
            Path jar = tmp.resolve(a.fileName() + ".download");
            long base = done[0];
            downloader.download(uri, jar, a.size(), n -> set(new Status(State.DOWNLOADING, base + Math.min(n, a.size()), all, null, false)));
            verify(jar, a);
            extract(jar, tmp, files);
            Files.delete(jar);
            done[0] += a.size();
        }
        if (files.isEmpty()) throw new IOException(I18n.tr("better_uiux.media.ffmpeg.empty"));
        Properties p = new Properties();
        p.setProperty("dir", dirName);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : files.entrySet()) sb.append(sb.isEmpty() ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
        p.setProperty("files", sb.toString());
        try (OutputStream out = Files.newOutputStream(tmp.resolve(MARKER))) {
            p.store(out, "better-uiux FFmpeg natives");
        }
        deleteTree(dir);
        try {
            Files.move(tmp, dir, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, dir);
        }
    }

    static URI checkedUri(String url) throws IOException {
        URI u = URI.create(url);
        if (!"https".equals(u.getScheme()) || !FfmpegNatives.HOST.equals(u.getHost()) || u.getPort() != -1 || u.getUserInfo() != null)
            throw new IOException(I18n.tr("better_uiux.media.ffmpeg.bad_host", url));
        return u;
    }

    private static void verify(Path jar, FfmpegNatives.Artifact a) throws IOException {
        long size = Files.size(jar);
        if (size != a.size()) {
            Files.deleteIfExists(jar);
            throw new IOException(I18n.tr("better_uiux.media.ffmpeg.size_mismatch", a.fileName()));
        }
        String got = sha256(jar);
        if (!got.equalsIgnoreCase(a.sha256())) {
            Files.deleteIfExists(jar);
            throw new IOException(I18n.tr("better_uiux.media.ffmpeg.hash_mismatch", a.fileName()));
        }
    }

    /** jar 의 {@code org/bytedeco/<lib>/<플랫폼>/} 아래 네이티브 라이브러리만 {@code into} 에 평평하게 푼다. */
    private void extract(Path jar, Path into, Map<String, Long> files) throws IOException {
        String marker = "/" + platform + "/";
        long written = 0;
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(jar))) {
            for (ZipEntry e; (e = zin.getNextEntry()) != null; ) {
                String name = e.getName();
                if (e.isDirectory() || !name.startsWith("org/bytedeco/") || !name.contains(marker)) continue;
                String file = name.substring(name.lastIndexOf('/') + 1);
                if (!isNativeLibrary(file)) continue;                   // ffmpeg/ffprobe 실행 파일 등은 풀지 않는다
                Path out = into.resolve(file).normalize();
                if (!out.getParent().equals(into.normalize())) continue;
                long n;
                try (OutputStream os = Files.newOutputStream(out)) {
                    n = copyLimited(zin, os, MAX_EXTRACT_BYTES - written);
                }
                written += n;
                files.put(file, n);
            }
        }
    }

    static boolean isNativeLibrary(String file) {
        if (!file.matches("[A-Za-z0-9._+-]+") || file.startsWith(".")) return false;
        return file.endsWith(".dll") || file.endsWith(".dylib") || file.endsWith(".so") || file.matches(".+\\.so(\\.[0-9]+)+");
    }

    private static long copyLimited(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        for (int r; (r = in.read(buf)) > 0; ) {
            total += r;
            if (total > limit) throw new IOException(I18n.tr("better_uiux.media.ffmpeg.too_large"));
            out.write(buf, 0, r);
        }
        return total;
    }

    /** 지금 버전이 아닌 {@code ffmpeg-*} 폴더(옛 버전, 남은 .part)를 지운다. 지우지 못한 것(다른 실행이 쓰는 중 등)은 다음에 다시. */
    private void removeOldVersions() {
        if (!Files.isDirectory(root)) return;
        List<Path> old = new ArrayList<>();
        try (Stream<Path> s = Files.list(root)) {
            s.filter(p -> {
                String n = p.getFileName().toString();
                return n.startsWith("ffmpeg-") && !n.equals(dirName);
            }).forEach(old::add);
        } catch (IOException e) {
            return;
        }
        for (Path p : old) {
            try {
                deleteTree(p);
            } catch (IOException ignored) {
                // 다음 실행에서 다시 지운다
            }
        }
    }

    static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            for (Path x : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(x);
        }
    }

    static String sha256(Path f) throws IOException {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (InputStream in = Files.newInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            for (int r; (r = in.read(buf)) > 0; ) md.update(buf, 0, r);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    static boolean isOffline(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof UnknownHostException || t instanceof ConnectException || t instanceof NoRouteToHostException
                    || t instanceof HttpConnectTimeoutException || t instanceof SocketTimeoutException
                    || t instanceof HttpTimeoutException) return true;
        }
        return false;
    }

    private static String message(Throwable e) {
        String m = e.getMessage();
        return m == null || m.isBlank() ? e.getClass().getSimpleName() : m;
    }

    // ---- 기본 다운로더 ----

    /**
     * JDK HttpClient: 리다이렉트 안 따라감, 연결 15초, 응답을 상한까지만 파일로.
     * 요청 시간 제한은 응답 헤더까지만 덮으므로, 본문은 {@code idleTimeout} 동안 한 바이트도 안 오면 끊는다(멈춘 내려받기가 작업을 영원히 막지 않게).
     */
    public static final class JdkDownloader implements Downloader {
        private final HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        private final long idleTimeoutMs;

        public JdkDownloader() { this(Duration.ofSeconds(30)); }

        /** 테스트용: 본문이 멈췄다고 볼 시간. */
        JdkDownloader(Duration idleTimeout) { this.idleTimeoutMs = Math.max(1, idleTimeout.toMillis()); }

        @Override
        public void download(URI uri, Path target, long maxBytes, LongConsumer progress) throws IOException {
            checkedUri(uri.toString());
            fetch(uri, target, maxBytes, progress);
        }

        /** 주소 검사 없이 받는다(테스트가 로컬 서버를 쓴다). */
        void fetch(URI uri, Path target, long maxBytes, LongConsumer progress) throws IOException {
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).header("User-Agent", "better-uiux").GET().build();
            HttpResponse<InputStream> r;
            try {
                r = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(I18n.tr("better_uiux.net.interrupted"));
            }
            try (InputStream in = r.body()) {
                if (r.statusCode() != 200) throw new IOException(I18n.tr("better_uiux.net.status", r.statusCode()));
                if (r.headers().firstValueAsLong("Content-Length").orElse(-1) > maxBytes) throw new IOException(I18n.tr("better_uiux.net.too_large"));
                try (OutputStream out = Files.newOutputStream(target)) {
                    copyWithIdleTimeout(in, out, maxBytes, progress, idleTimeoutMs);
                }
            }
        }
    }

    /**
     * {@code in} 을 {@code out} 으로 옮긴다. {@code idleMs} 동안 한 바이트도 안 오면 감시 스레드가 읽는 스레드를 깨우고
     * 스트림을 닫아, 멈춘 읽기 대신 IOException(멈춤)을 던진다.
     */
    static long copyWithIdleTimeout(InputStream in, OutputStream out, long maxBytes, LongConsumer progress, long idleMs) throws IOException {
        java.util.concurrent.atomic.AtomicLong lastByte = new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
        java.util.concurrent.atomic.AtomicBoolean stalled = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        Thread reader = Thread.currentThread();
        long idleNanos = idleMs * 1_000_000L;
        Thread watchdog = new Thread(() -> {
            long step = Math.max(1, Math.min(1000, idleMs / 4));
            try {
                while (!done.get()) {
                    Thread.sleep(step);
                    if (done.get()) return;
                    if (System.nanoTime() - lastByte.get() > idleNanos) {
                        stalled.set(true);
                        reader.interrupt();
                        try { in.close(); } catch (IOException ignored) {}
                        return;
                    }
                }
            } catch (InterruptedException ignored) {}
        }, "better-uiux-ffmpeg-download-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        long total = 0;
        try {
            byte[] buf = new byte[64 * 1024];
            long lastReport = 0;
            for (int n; (n = in.read(buf)) > 0; ) {
                lastByte.set(System.nanoTime());
                total += n;
                if (total > maxBytes) throw new IOException(I18n.tr("better_uiux.net.too_large"));
                out.write(buf, 0, n);
                if (total - lastReport >= 256 * 1024) {
                    lastReport = total;
                    progress.accept(total);
                }
            }
            if (stalled.get()) throw new IOException(I18n.tr("better_uiux.net.stalled"));    // 닫혀서 끝난 것처럼 보인 경우
            progress.accept(total);
            return total;
        } catch (IOException | RuntimeException e) {
            if (stalled.get()) {
                IOException s = new IOException(I18n.tr("better_uiux.net.stalled"));
                if (!s.getMessage().equals(e.getMessage())) s.initCause(e);
                throw s;
            }
            throw e;
        } finally {
            done.set(true);
            watchdog.interrupt();
            boolean interrupted = false;
            while (watchdog.isAlive()) {
                try { watchdog.join(); } catch (InterruptedException e) { interrupted = true; }
            }
            // 감시 스레드가 건 interrupt 는 지우고, 원래 있던 것만 되살린다
            if (stalled.get()) Thread.interrupted();
            else if (interrupted) reader.interrupt();
        }
    }
}
