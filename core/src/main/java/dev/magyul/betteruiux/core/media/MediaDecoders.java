package dev.magyul.betteruiux.core.media;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 해독기 고르기: FFmpeg 가 준비돼 있으면 FFmpeg, 아니면(또는 FFmpeg 가 그 파일을 못 열면) 순수 Java.
 * FFmpeg 가 아직 없으면 설치를 다시 시도하게 한다({@link NativeFfmpeg#request()} — 오프라인이면 기다릴 시간이 지났을 때만).
 */
public final class MediaDecoders {
    /** FFmpeg 를 쓸 수 있는가(테스트에서 바꾼다). */
    interface FfmpegGate {
        boolean available();

        void request();
    }

    static volatile FfmpegGate gate = new FfmpegGate() {
        @Override public boolean available() { return NativeFfmpeg.available(); }

        @Override public void request() {
            NativeFfmpeg n = NativeFfmpeg.get();
            if (n != null) n.request();
        }
    };

    private MediaDecoders() {}

    /**
     * @param file 로컬 파일(팩/원격 미디어는 부르는 쪽이 캐시 파일로 떨궈 둔다)
     * @param ext  확장자(소문자, {@link MediaFormats#extension})
     * @throws JavaDecoders.NeedsFfmpegException FFmpeg 가 없어서 열 수 없는 형식
     */
    public static MediaDecoder open(Path file, String ext, MediaDecoder.Options opts) throws IOException {
        FfmpegGate g = gate;
        if (g.available()) {
            try {
                return FfmpegDecoder.open(file, opts);
            } catch (IOException | LinkageError e) {
                if (!JavaDecoders.supports(ext)) throw e instanceof IOException io ? io : new IOException(e.getMessage(), e);
                // 순수 Java 로 한 번 더 시도한다
            }
        } else {
            g.request();
        }
        return JavaDecoders.open(file, ext, opts);
    }
}
