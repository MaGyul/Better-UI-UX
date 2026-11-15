package dev.magyul.betteruiux.core.media;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

/**
 * 실제 bytedeco 네이티브 jar 로 설치 → 불러오기 → 해독까지 확인한다(네트워크 없이, 미리 받아 둔 jar 폴더에서 "다운로드").
 * 기본으로는 건너뛴다. 돌리려면: {@code ./gradlew :core:test --tests '*NativeFfmpegRealTest' -PffmpegJars=<jar 폴더> [-PffmpegMedia=<파일,...>]}
 */
class NativeFfmpegRealTest {
    @TempDir(cleanup = CleanupMode.NEVER) Path root;   // 불러온 DLL 은 Windows 에서 지울 수 없다

    @Test void installsAndLoadsRealNatives() throws Exception {
        String jars = System.getProperty("betteruiux.ffmpeg.jars", "");
        assumeTrue(!jars.isBlank(), "-PffmpegJars 가 없어서 건너뜀");
        String platform = FfmpegNatives.currentPlatform();
        assumeTrue(platform != null);
        Path from = Path.of(jars);
        NativeFfmpeg.Downloader local = (uri, target, max, progress) -> {
            String name = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
            Files.copy(from.resolve(name), target);
            progress.accept(Files.size(target));
        };
        NativeFfmpeg n = new NativeFfmpeg(root, platform, true, local, FfmpegLoader::load, System::currentTimeMillis);
        assertTrue(n.runNow());
        assertEquals(NativeFfmpeg.State.READY, n.status().state(), String.valueOf(n.status().reason()));
        assertTrue(org.bytedeco.ffmpeg.global.avformat.avformat_version() > 0);
        assertFalse(isNonEmptyDir(root.resolve("javacpp-cache")), "네이티브를 다른 곳으로 복사하지 않는다");

        String media = System.getProperty("betteruiux.ffmpeg.media", "");
        for (String f : media.isBlank() ? new String[0] : media.split(",")) {
            try (var g = new org.bytedeco.javacv.FFmpegFrameGrabber(f)) {
                g.setOption("protocol_whitelist", "file");
                g.start();
                assertNotNull(g.grab(), f);
            }
        }

        // FfmpegDecoder: 순수 Java 로는 안 되는 webm(VP8/VP9 + Opus/Vorbis) 포함, 모든 픽스처
        for (String file : new String[] {"vp9_opus.webm", "vp8_opus.webm", "vp8_vorbis.webm", "h264_aac.mp4"}) {
            try (MediaDecoder d = FfmpegDecoder.open(JavaDecodersTest.fixture(file), MediaDecoder.Options.DEFAULT)) {
                JavaDecodersTest.Decoded r = JavaDecodersTest.decodeAll(d);
                assertTrue(r.info().decoder().startsWith("ffmpeg:"), file);
                assertEquals(64, r.info().width(), file);
                assertEquals(36, r.info().height(), file);
                assertEquals(6, r.video().size(), file);
                assertEquals(0xFF, r.video().getFirst().argb()[0] >>> 24, file);
                assertEquals(440, JavaDecodersTest.frequency(r.pcm(), r.info().sampleRate()), 15, file);
            }
        }
        for (String file : new String[] {"a.wav", "a.mp3", "a.m4a", "a.ogg", "a.opus", "a.flac"}) {
            try (MediaDecoder d = FfmpegDecoder.open(JavaDecodersTest.fixture(file), MediaDecoder.Options.DEFAULT)) {
                JavaDecodersTest.Decoded r = JavaDecodersTest.decodeAll(d);
                assertFalse(r.info().hasVideo(), file);
                assertEquals(0.5, r.samples() / (double) r.info().sampleRate(), 0.08, file);
                assertEquals(440, JavaDecodersTest.frequency(r.pcm(), r.info().sampleRate()), 15, file);
            }
        }
        // 축소: 가장 긴 변 32 → 32×18
        try (MediaDecoder d = FfmpegDecoder.open(JavaDecodersTest.fixture("vp9_opus.webm"), new MediaDecoder.Options(32, true, false))) {
            MediaDecoder.Packet p = d.next();
            assertInstanceOf(MediaDecoder.VideoFrame.class, p);
            assertEquals(32, ((MediaDecoder.VideoFrame) p).width());
            assertEquals(18, ((MediaDecoder.VideoFrame) p).height());
            assertFalse(d.info().hasAudio());
            d.seek(0.25);
            MediaDecoder.Packet q = d.next();
            assertTrue(q.ptsMs() >= 240 && q.ptsMs() <= 340, "seek: " + q.ptsMs());
        }
        // 허용하지 않은 형식(이미지 파일 등)은 열지 않는다
        Path png = root.resolve("x.mp4");
        Files.write(png, new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'});
        assertThrows(java.io.IOException.class, () -> FfmpegDecoder.open(png, MediaDecoder.Options.DEFAULT));
        // 선택기: FFmpeg 가 준비돼 있으면 webm 도 연다
        NativeFfmpeg.Status st = n.status();
        assertTrue(st.ready());
    }

    private static boolean isNonEmptyDir(Path p) {
        try (var s = Files.list(p)) {
            return s.findAny().isPresent();
        } catch (java.io.IOException e) {
            return false;
        }
    }
}
