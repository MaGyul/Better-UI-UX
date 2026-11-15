package dev.magyul.betteruiux.core.media;

import java.io.IOException;

/**
 * 영상/소리 파일 하나를 시간 순서대로 해독한다. 영상 프레임과 소리 조각이 표시 시각(pts) 순으로 섞여 나온다.
 * 구현: {@link FfmpegDecoder}(네이티브, 거의 모든 형식), {@link JavaDecoders}(순수 Java 대체).
 *
 * <p>한 인스턴스는 한 스레드에서만 쓴다. 출력 형식은 구현과 상관없이 같다:
 * 영상은 {@code 0xAARRGGBB}(가장 긴 변 {@link Options#maxSide()} 이하로 축소), 소리는 16비트 스테레오 인터리브 PCM(원본 샘플레이트).
 */
public interface MediaDecoder extends AutoCloseable {
    /**
     * @param width/height 축소한 영상 크기(영상이 없으면 0), fps 평균 프레임 속도, durationSec 길이(모르면 0)
     * @param sampleRate   소리 샘플레이트(소리가 없으면 0). 채널은 늘 2(스테레오)다.
     */
    record Info(int width, int height, double fps, double durationSec, boolean hasVideo, boolean hasAudio, int sampleRate, String decoder) {
        public static final int CHANNELS = 2;
    }

    /** 해독 결과 하나. */
    sealed interface Packet permits VideoFrame, AudioChunk {
        long ptsMs();
    }

    record VideoFrame(int width, int height, int[] argb, long ptsMs) implements Packet {}

    /** @param pcm 16비트 스테레오 인터리브(L, R, L, R ...) — 샘플 수 = {@code pcm.length / 2} */
    record AudioChunk(short[] pcm, long ptsMs) implements Packet {}

    /**
     * @param maxSide 영상 해독 크기의 가장 긴 변 상한
     * @param video   false 면 영상 트랙을 해독하지 않는다
     * @param audio   false 면 소리 트랙을 해독하지 않는다(음소거된 배경 영상 등: CPU 절약)
     */
    record Options(int maxSide, boolean video, boolean audio) {
        public static final Options DEFAULT = new Options(960, true, true);

        public Options {
            maxSide = Math.max(16, Math.min(4096, maxSide));
        }
    }

    Info info();

    /** 다음 프레임/조각. 끝이면 null. */
    Packet next() throws IOException;

    /** {@code sec} 초 근처로 옮긴다(이후 {@link #next()} 는 그 시각 이후 것부터). 0 이면 처음으로. */
    void seek(double sec) throws IOException;

    @Override
    void close();
}
