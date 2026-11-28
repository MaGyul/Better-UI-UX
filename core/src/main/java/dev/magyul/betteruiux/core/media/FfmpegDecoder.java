package dev.magyul.betteruiux.core.media;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Path;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;

/**
 * FFmpeg(bytedeco javacv {@link FFmpegFrameGrabber}) 해독기. {@link NativeFfmpeg} 가 준비된 뒤에만 연다.
 *
 * <p>안전: 로컬 파일만 읽고({@code protocol_whitelist=file}), 컨테이너는 {@link #FORMATS} 만 허용한다(그 밖의 형식 탐지기를 거치지 않는다).
 */
public final class FfmpegDecoder implements MediaDecoder {
    /** 허용하는 FFmpeg 디먹서 이름. */
    static final String FORMATS = "mov,mp4,m4a,matroska,webm,avi,ogg,mp3,wav,flac,aac";
    static final int MAX_SOURCE_SIDE = 4096;

    private final FFmpegFrameGrabber grab;
    private final Options opts;
    private final Info info;

    private FfmpegDecoder(FFmpegFrameGrabber grab, Options opts, Info info) {
        this.grab = grab;
        this.opts = opts;
        this.info = info;
    }

    public static FfmpegDecoder open(Path file, Options opts) throws IOException {
        FFmpegFrameGrabber g = new FFmpegFrameGrabber(file.toAbsolutePath().toString());
        g.setOption("protocol_whitelist", "file");
        g.setOption("format_whitelist", FORMATS);
        g.setVideoOption("threads", "2");
        g.setAudioChannels(Info.CHANNELS);
        g.setSampleFormat(avutil.AV_SAMPLE_FMT_S16);
        g.setPixelFormat(avutil.AV_PIX_FMT_BGRA);
        try {
            g.start();
            boolean video = opts.video() && g.hasVideo() && g.getImageWidth() > 0;
            boolean audio = opts.audio() && g.hasAudio() && g.getSampleRate() > 0;
            if (!video && !audio) throw new IOException(I18n.tr("better_uiux.media.no_tracks"));
            int w = 0, h = 0;
            if (video) {
                int sw = g.getImageWidth(), sh = g.getImageHeight();
                if (sw > MAX_SOURCE_SIDE || sh > MAX_SOURCE_SIDE) throw new IOException(I18n.tr("better_uiux.render.video.bad_size", sw, sh));
                double scale = Math.min(1.0, opts.maxSide() / (double) Math.max(sw, sh));
                w = Math.max(1, (int) Math.round(sw * scale));
                h = Math.max(1, (int) Math.round(sh * scale));
                g.setImageWidth(w);                                    // 다음 프레임부터 이 크기로 변환한다(swscale)
                g.setImageHeight(h);
            }
            double fps = video && g.getFrameRate() > 0 ? g.getFrameRate() : 0;
            double dur = Math.max(0, g.getLengthInTime() / 1e6);
            String name = "ffmpeg:" + (video ? g.getVideoCodecName() : "-") + "/" + (audio ? g.getAudioCodecName() : "-");
            return new FfmpegDecoder(g, new Options(opts.maxSide(), video, audio),
                    new Info(w, h, fps, dur, video, audio, audio ? g.getSampleRate() : 0, name));
        } catch (IOException e) {
            closeQuietly(g);
            throw e;
        } catch (Exception | LinkageError e) {
            closeQuietly(g);
            throw new IOException(I18n.tr("better_uiux.media.cannot_open", e.getMessage()), e);
        }
    }

    @Override public Info info() { return info; }

    @Override
    public Packet next() throws IOException {
        try {
            for (;;) {
                Frame f = grab.grabFrame(opts.audio(), opts.video(), true, false, false);
                if (f == null) return null;
                long pts = Math.max(0, f.timestamp / 1000);
                if (f.image != null && opts.video()) return toVideo(f, pts);
                if (f.samples != null && opts.audio()) {
                    AudioChunk a = toAudio(f, pts);
                    if (a != null) return a;
                }
            }
        } catch (FFmpegFrameGrabber.Exception e) {
            throw new IOException(I18n.tr("better_uiux.media.decode_failed", e.getMessage()), e);
        }
    }

    private VideoFrame toVideo(Frame f, long pts) {
        int w = f.imageWidth, h = f.imageHeight;
        ByteBuffer src = ((ByteBuffer) f.image[0]).duplicate().order(ByteOrder.LITTLE_ENDIAN);
        int stride = f.imageStride;                                    // 줄 하나의 바이트 수(BGRA, 줄 끝 여백 포함)
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            src.position(y * stride);
            IntBuffer row = src.slice().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();   // 메모리 B,G,R,A → 정수 0xAARRGGBB
            row.get(out, y * w, w);
        }
        for (int i = 0; i < out.length; i++) out[i] |= 0xFF000000;      // 영상은 불투명
        return new VideoFrame(w, h, out, pts);
    }

    private static AudioChunk toAudio(Frame f, long pts) {
        if (!(f.samples[0] instanceof ShortBuffer sb)) return null;
        ShortBuffer s = sb.duplicate();
        int n = s.remaining() & ~1;                                    // 스테레오 짝수
        if (n == 0) return null;
        short[] pcm = new short[n];
        s.get(pcm);
        return new AudioChunk(pcm, pts);
    }

    @Override
    public void seek(double sec) throws IOException {
        try {
            grab.setTimestamp(Math.max(0, (long) (sec * 1e6)));
        } catch (FFmpegFrameGrabber.Exception e) {
            throw new IOException(I18n.tr("better_uiux.media.decode_failed", e.getMessage()), e);
        }
    }

    @Override public void close() { closeQuietly(grab); }

    private static void closeQuietly(FFmpegFrameGrabber g) {
        try {
            g.close();
        } catch (Exception ignored) {
            // 닫기 실패는 무시
        }
    }
}
