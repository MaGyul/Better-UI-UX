package dev.magyul.betteruiux.core.media;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NativeFfmpegTest {
    static final String PLATFORM = "windows-x86_64";

    @TempDir Path root;

    /** 가짜 jar: 네이티브 2개 + 실행 파일 + 다른 플랫폼 파일 + 경로 밖으로 나가려는 이름. */
    static byte[] jar(String lib) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            Map<String, String> entries = new LinkedHashMap<>();
            entries.put("org/bytedeco/" + lib + "/" + PLATFORM + "/" + lib + "-1.dll", "dll-" + lib);
            entries.put("org/bytedeco/" + lib + "/" + PLATFORM + "/libfoo.so.62", "so");
            entries.put("org/bytedeco/" + lib + "/" + PLATFORM + "/ffmpeg.exe", "exe");
            entries.put("org/bytedeco/" + lib + "/linux-x86_64/other.so", "x");
            entries.put("org/bytedeco/" + lib + "/" + PLATFORM + "/../../evil.dll", "evil");
            entries.put("META-INF/MANIFEST.MF", "m");
            for (Map.Entry<String, String> e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes());
                z.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    record Served(FfmpegNatives.Artifact artifact, byte[] data) {}

    static Served served(String lib) throws IOException {
        byte[] d = jar(lib);
        Path t = Files.createTempFile("art", ".jar");
        Files.write(t, d);
        String sha = NativeFfmpeg.sha256(t);
        Files.delete(t);
        return new Served(new FfmpegNatives.Artifact(lib + ".jar", "https://repo1.maven.org/maven2/" + lib + ".jar", d.length, sha), d);
    }

    static final class FakeDownloader implements NativeFfmpeg.Downloader {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final AtomicInteger calls = new AtomicInteger();
        IOException fail;

        @Override public void download(java.net.URI uri, Path target, long maxBytes, java.util.function.LongConsumer progress) throws IOException {
            calls.incrementAndGet();
            if (fail != null) throw fail;
            byte[] d = files.get(uri.toString());
            if (d == null) throw new IOException("404");
            Files.write(target, d);
            progress.accept(d.length);
        }
    }

    final List<Path> loaded = new ArrayList<>();
    final AtomicLong now = new AtomicLong(1_000_000);

    NativeFfmpeg make(String dirName, List<Served> arts, FakeDownloader dl, NativeFfmpeg.NativeLoader loader) {
        for (Served s : arts) dl.files.put(s.artifact().url(), s.data());
        return new NativeFfmpeg(root, PLATFORM, dirName, arts.stream().map(Served::artifact).toList(), true, dl, loader, now::get);
    }

    NativeFfmpeg.NativeLoader recording() { return loaded::add; }

    @Test void installsVerifiesExtractsOnlyNativesAndLoads() throws Exception {
        FakeDownloader dl = new FakeDownloader();
        NativeFfmpeg n = make("ffmpeg-1-" + PLATFORM, List.of(served("javacpp"), served("ffmpeg")), dl, recording());
        List<NativeFfmpeg.State> seen = new ArrayList<>();
        n.addListener(() -> seen.add(n.status().state()));
        assertTrue(n.runNow());
        assertEquals(NativeFfmpeg.State.READY, n.status().state());
        Path dir = root.resolve("ffmpeg-1-" + PLATFORM);
        assertEquals(List.of(dir), loaded);
        assertTrue(Files.isRegularFile(dir.resolve("javacpp-1.dll")));
        assertTrue(Files.isRegularFile(dir.resolve("ffmpeg-1.dll")));
        assertTrue(Files.isRegularFile(dir.resolve("libfoo.so.62")));
        assertFalse(Files.exists(dir.resolve("ffmpeg.exe")), "실행 파일은 풀지 않는다");
        assertFalse(Files.exists(dir.resolve("other.so")), "다른 플랫폼 파일은 풀지 않는다");
        assertFalse(Files.exists(root.resolve("evil.dll")));
        assertFalse(Files.exists(dir.resolve("javacpp.jar.download")), "받은 jar 는 지운다");
        assertTrue(n.isInstalled(dir));
        assertTrue(seen.contains(NativeFfmpeg.State.DOWNLOADING));
        assertEquals(NativeFfmpeg.State.READY, seen.getLast());
        assertFalse(n.runNow(), "준비되면 다시 돌지 않는다");
    }

    @Test void alreadyInstalledLoadsWithoutDownloading() throws Exception {
        List<Served> arts = List.of(served("ffmpeg"));
        FakeDownloader dl = new FakeDownloader();
        make("ffmpeg-1-" + PLATFORM, arts, dl, recording()).runNow();
        FakeDownloader dl2 = new FakeDownloader();
        NativeFfmpeg again = make("ffmpeg-1-" + PLATFORM, arts, dl2, recording());
        again.runNow();
        assertEquals(NativeFfmpeg.State.READY, again.status().state());
        assertEquals(0, dl2.calls.get());
    }

    @Test void damagedInstallIsDownloadedAgain() throws Exception {
        List<Served> arts = List.of(served("ffmpeg"));
        make("ffmpeg-1-" + PLATFORM, arts, new FakeDownloader(), recording()).runNow();
        Files.writeString(root.resolve("ffmpeg-1-" + PLATFORM).resolve("ffmpeg-1.dll"), "truncated-or-changed");
        FakeDownloader dl2 = new FakeDownloader();
        make("ffmpeg-1-" + PLATFORM, arts, dl2, recording()).runNow();
        assertEquals(1, dl2.calls.get());
    }

    @Test void newVersionReplacesOldFolder() throws Exception {
        List<Served> arts = List.of(served("ffmpeg"));
        make("ffmpeg-1-" + PLATFORM, arts, new FakeDownloader(), recording()).runNow();
        assertTrue(Files.isDirectory(root.resolve("ffmpeg-1-" + PLATFORM)));
        NativeFfmpeg v2 = make("ffmpeg-2-" + PLATFORM, arts, new FakeDownloader(), recording());
        v2.runNow();
        assertEquals(NativeFfmpeg.State.READY, v2.status().state());
        assertTrue(Files.isDirectory(root.resolve("ffmpeg-2-" + PLATFORM)));
        assertFalse(Files.exists(root.resolve("ffmpeg-1-" + PLATFORM)), "옛 버전 폴더는 지운다");
    }

    @Test void hashMismatchFailsAndInstallsNothing() throws Exception {
        Served s = served("ffmpeg");
        Served bad = new Served(new FfmpegNatives.Artifact(s.artifact().fileName(), s.artifact().url(), s.artifact().size(), "00".repeat(32)), s.data());
        NativeFfmpeg n = make("ffmpeg-1-" + PLATFORM, List.of(bad), new FakeDownloader(), recording());
        n.runNow();
        assertEquals(NativeFfmpeg.State.FAILED, n.status().state());
        assertFalse(n.status().offline());
        assertTrue(loaded.isEmpty());
        assertFalse(Files.exists(root.resolve("ffmpeg-1-" + PLATFORM)));
    }

    @Test void otherHostIsRefused() throws Exception {
        Served s = served("ffmpeg");
        Served bad = new Served(new FfmpegNatives.Artifact(s.artifact().fileName(), "https://evil.example.com/x.jar", s.artifact().size(), s.artifact().sha256()), s.data());
        FakeDownloader dl = new FakeDownloader();
        NativeFfmpeg n = make("ffmpeg-1-" + PLATFORM, List.of(bad), dl, recording());
        n.runNow();
        assertEquals(NativeFfmpeg.State.FAILED, n.status().state());
        assertEquals(0, dl.calls.get());
        assertThrows(IOException.class, () -> NativeFfmpeg.checkedUri("http://repo1.maven.org/x.jar"));
        assertThrows(IOException.class, () -> NativeFfmpeg.checkedUri("https://repo1.maven.org:8443/x.jar"));
    }

    @Test void offlineFailsThenRetriesWithBackoff() throws Exception {
        FakeDownloader dl = new FakeDownloader();
        dl.fail = new IOException("x", new UnknownHostException("repo1.maven.org"));
        NativeFfmpeg n = make("ffmpeg-1-" + PLATFORM, List.of(served("ffmpeg")), dl, recording());
        n.runNow();
        assertEquals(NativeFfmpeg.State.FAILED, n.status().state());
        assertTrue(n.status().offline());
        assertFalse(n.runNow(), "바로는 다시 시도하지 않는다");
        now.addAndGet(NativeFfmpeg.FIRST_RETRY_MS);
        assertTrue(n.runNow(), "1분 뒤 다시 시도");
        assertFalse(n.runNow());
        now.addAndGet(NativeFfmpeg.FIRST_RETRY_MS);
        assertFalse(n.runNow(), "두 번째 실패 뒤에는 2분을 기다린다");
        now.addAndGet(NativeFfmpeg.FIRST_RETRY_MS);
        dl.fail = null;                                                  // 다시 온라인
        assertTrue(n.runNow());
        assertEquals(NativeFfmpeg.State.READY, n.status().state());
    }

    @Test void loadFailureIsNotRetried() throws Exception {
        NativeFfmpeg n = make("ffmpeg-1-" + PLATFORM, List.of(served("ffmpeg")), new FakeDownloader(), dir -> { throw new UnsatisfiedLinkError("nope"); });
        n.runNow();
        assertEquals(NativeFfmpeg.State.FAILED, n.status().state());
        now.addAndGet(NativeFfmpeg.MAX_RETRY_MS * 2);
        assertFalse(n.runNow());
    }

    /** 헤더와 앞부분만 보내고 본문을 멈추는 로컬 서버. */
    static com.sun.net.httpserver.HttpServer stallingServer(java.util.concurrent.CountDownLatch release) throws IOException {
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(java.net.InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), 0), 0);   // 주소는 127.0.0.1 로 묻는다(테스트 JVM 은 ::1 을 먼저 쓴다)
        server.createContext("/", ex -> {
            ex.sendResponseHeaders(200, 0);                             // chunked: 길이 상한에 걸리지 않게
            ex.getResponseBody().write(new byte[100]);
            ex.getResponseBody().flush();
            try { release.await(); } catch (InterruptedException ignored) {}
            ex.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "stalling-server");
            t.setDaemon(true);
            return t;
        }));
        server.start();
        return server;
    }

    @Test void stalledBodyFailsWithinIdleTimeoutAndIsRetried() throws Exception {
        var release = new java.util.concurrent.CountDownLatch(1);
        var server = stallingServer(release);
        try {
            java.net.URI local = java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/x.jar");
            var jdk = new NativeFfmpeg.JdkDownloader(java.time.Duration.ofMillis(300));
            AtomicInteger calls = new AtomicInteger();
            NativeFfmpeg.Downloader dl = (uri, target, max, progress) -> {
                calls.incrementAndGet();
                jdk.fetch(local, target, max, progress);
            };
            Served s = served("ffmpeg");
            NativeFfmpeg n = new NativeFfmpeg(root, PLATFORM, "ffmpeg-1-" + PLATFORM, List.of(s.artifact()), true, dl, recording(), now::get);
            assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> {
                assertTrue(n.runNow());
                assertFalse(Thread.currentThread().isInterrupted(), "감시 스레드의 interrupt 가 남지 않는다");
            }, "멈춘 본문이 작업을 막지 않는다");
            assertEquals(NativeFfmpeg.State.FAILED, n.status().state(), "DOWNLOADING 에 남지 않는다");
            assertEquals(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.media.ffmpeg.install_failed",
                    dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.net.stalled")), n.status().reason());
            assertFalse(n.runNow(), "바로는 다시 시도하지 않는다");
            now.addAndGet(NativeFfmpeg.FIRST_RETRY_MS);
            assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> assertTrue(n.runNow(), "1분 뒤 다시 시도"));
            assertEquals(2, calls.get());
            assertEquals(NativeFfmpeg.State.FAILED, n.status().state());
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    @Test void disabledAndUnsupportedNeverStart() {
        FakeDownloader dl = new FakeDownloader();
        NativeFfmpeg off = new NativeFfmpeg(root, PLATFORM, false, dl, recording(), now::get);
        assertEquals(NativeFfmpeg.State.DISABLED, off.status().state());
        assertFalse(off.runNow());
        NativeFfmpeg none = new NativeFfmpeg(root, null, true, dl, recording(), now::get);
        assertEquals(NativeFfmpeg.State.UNSUPPORTED, none.status().state());
        assertFalse(none.runNow());
        assertEquals(0, dl.calls.get());
    }

    @Test void platformNames() {
        assertEquals("windows-x86_64", FfmpegNatives.platformOf("Windows 11", "amd64"));
        assertEquals("linux-x86_64", FfmpegNatives.platformOf("Linux", "amd64"));
        assertEquals("linux-arm64", FfmpegNatives.platformOf("Linux", "aarch64"));
        assertEquals("macosx-arm64", FfmpegNatives.platformOf("Mac OS X", "aarch64"));
        assertEquals("macosx-x86_64", FfmpegNatives.platformOf("Mac OS X", "x86_64"));
        assertNull(FfmpegNatives.platformOf("Windows 11", "arm64"), "표에 없는 플랫폼");
        assertNull(FfmpegNatives.platformOf("FreeBSD", "amd64"));
    }

    @Test void pinnedTableIsWellFormed() throws Exception {
        assertEquals(5, FfmpegNatives.PLATFORMS.size());
        for (var e : FfmpegNatives.PLATFORMS.entrySet()) {
            assertEquals(2, e.getValue().size(), e.getKey());
            for (FfmpegNatives.Artifact a : e.getValue()) {
                NativeFfmpeg.checkedUri(a.url());
                assertTrue(a.url().endsWith("/" + a.fileName()));
                assertTrue(a.fileName().contains(e.getKey()));
                assertFalse(a.fileName().contains("-gpl"), "LGPL 빌드만");
                assertTrue(a.sha256().matches("[0-9a-f]{64}"));
                assertTrue(a.size() > 0);
            }
        }
    }

    @Test void nativeLibraryNames() {
        assertTrue(NativeFfmpeg.isNativeLibrary("avcodec-62.dll"));
        assertTrue(NativeFfmpeg.isNativeLibrary("libavcodec.so.62"));
        assertTrue(NativeFfmpeg.isNativeLibrary("libjniavcodec.so"));
        assertTrue(NativeFfmpeg.isNativeLibrary("libavcodec.62.dylib"));
        assertFalse(NativeFfmpeg.isNativeLibrary("ffmpeg.exe"));
        assertFalse(NativeFfmpeg.isNativeLibrary("ffprobe"));
        assertFalse(NativeFfmpeg.isNativeLibrary(".hidden.dll"));
    }
}
