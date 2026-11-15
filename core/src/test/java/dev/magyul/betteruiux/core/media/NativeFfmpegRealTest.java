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
    }

    private static boolean isNonEmptyDir(Path p) {
        try (var s = Files.list(p)) {
            return s.findAny().isPresent();
        } catch (java.io.IOException e) {
            return false;
        }
    }
}
