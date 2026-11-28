package dev.magyul.betteruiux.core.media;

import java.nio.file.Path;

/**
 * 내려받아 풀어 둔 폴더에서 JavaCPP/FFmpeg 네이티브를 불러온다. bytedeco 클래스를 처음 건드리는 곳이 여기여야 한다:
 * JavaCPP {@code Loader} 는 처음 쓰일 때 설정(시스템 속성)을 읽어 두므로, 그 전에 경로를 정해야 한다.
 *
 * <p>클래스패스에는 네이티브가 없으므로 {@code pathsFirst} 로 우리 폴더를 먼저 찾게 하고, JavaCPP 캐시도 사용자 홈(~/.javacpp)이 아니라
 * 설정 폴더 옆에 둔다(실제로는 아무것도 복사하지 않는다).
 */
final class FfmpegLoader {
    private FfmpegLoader() {}

    static synchronized void load(Path dir) {
        String d = dir.toAbsolutePath().toString();
        System.setProperty("org.bytedeco.javacpp.pathsFirst", "true");
        System.setProperty("org.bytedeco.javacpp.platform.preloadpath", d);
        System.setProperty("org.bytedeco.javacpp.platform.linkpath", d);
        System.setProperty("org.bytedeco.javacpp.cachedir", dir.resolveSibling("javacpp-cache").toAbsolutePath().toString());
        System.setProperty("org.bytedeco.javacpp.cachedir.nosubdir", "true");
        load(org.bytedeco.ffmpeg.global.avutil.class);
        load(org.bytedeco.ffmpeg.global.swresample.class);
        load(org.bytedeco.ffmpeg.global.avcodec.class);
        load(org.bytedeco.ffmpeg.global.avformat.class);
        load(org.bytedeco.ffmpeg.global.swscale.class);
        org.bytedeco.ffmpeg.global.avutil.av_log_set_level(org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR);   // 열 때마다 스트림 정보를 stderr 에 찍지 않게
    }

    private static void load(Class<?> c) {
        String path = org.bytedeco.javacpp.Loader.load(c);
        if (path == null) throw new UnsatisfiedLinkError("JavaCPP: " + c.getSimpleName());
    }
}
