package dev.magyul.betteruiux.core.media;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.render.VideoSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * 순수 Java 해독기(FFmpeg 를 못 쓸 때: 오프라인, {@code [media] ffmpeg = "off"}, 미지원 OS, 불러오기 실패).
 *
 * <table>
 *   <tr><th>파일</th><th>영상</th><th>소리</th></tr>
 *   <tr><td>mp4 m4v mov</td><td>H.264 (JCodec)</td><td>AAC (JAAD 포크를 옮겨 담은 shaded-jaad, 패킷은 JCodec MP4 디먹서)</td></tr>
 *   <tr><td>m4a</td><td>-</td><td>AAC</td></tr>
 *   <tr><td>mp3</td><td>-</td><td>MP3 (JCodec)</td></tr>
 *   <tr><td>wav</td><td>-</td><td>PCM 8/16/24/32비트, float32</td></tr>
 *   <tr><td>ogg oga opus</td><td>-</td><td>Vorbis (JOrbis), Opus (Concentus)</td></tr>
 *   <tr><td>flac</td><td>-</td><td>FLAC (jFLAC)</td></tr>
 * </table>
 *
 * webm/mkv/avi/aac(ADTS) 는 FFmpeg 가 있어야 한다(JCodec 의 VP8 해독기는 키프레임만 풀고, MKV 디먹서는 소리 트랙 정보를 주지 않는다):
 * 이때는 {@link NeedsFfmpegException}.
 */
public final class JavaDecoders {
    public static final Set<String> SUPPORTED = Set.of("mp4", "m4v", "mov", "m4a", "mp3", "wav", "ogg", "oga", "opus", "flac");
    /** 순수 Java 로 읽을 파일 크기 상한(파일 전체를 메모리에 올린다). */
    public static final int MAX_BYTES = VideoSource.MAX_BYTES;

    private JavaDecoders() {}

    /** 이 확장자(소문자)를 순수 Java 로 열 수 있는가. */
    public static boolean supports(String ext) { return SUPPORTED.contains(ext); }

    /** FFmpeg 가 있어야 하는 형식. */
    public static final class NeedsFfmpegException extends IOException {
        public NeedsFfmpegException(String ext) { super(I18n.tr("better_uiux.media.needs_ffmpeg", ext)); }
    }

    public static MediaDecoder open(Path file, String ext, MediaDecoder.Options opts) throws IOException {
        if (!supports(ext)) throw new NeedsFfmpegException(ext);
        long size = Files.size(file);
        if (size > MAX_BYTES) throw new IOException(I18n.tr("better_uiux.render.video.file_too_large", size / (1024 * 1024), MAX_BYTES / (1024 * 1024)));
        return open(bytes(file, size), ext, opts);
    }

    /**
     * 같은 파일(경로·크기·수정 시각)의 바이트는 한 벌을 나눠 쓴다. 해독기는 읽기만 한다. 재생기마다 정보·영상·소리 해독기를 따로 열어,
     * 같은 영상을 여러 개 두면 파일 전체를 그만큼 여러 번 올려 OutOfMemoryError 가 났다(2026-11-30, 에디터에서 영상을 많이 복제해 저장).
     * 약한 참조라 그 파일을 쓰는 해독기가 모두 닫히면 사라진다. 같은 파일을 동시에 여는 것은 파일별 잠금으로 기다려 한 번만 읽는다.
     * 메모리가 모자라면 해독기가 아니라 {@link IOException} 으로 알린다(그 재생기만 실패, 게임은 계속).
     */
    static byte[] bytes(Path file, long size) throws IOException {
        Path key = file.toAbsolutePath().normalize();
        java.nio.file.attribute.FileTime time = Files.getLastModifiedTime(file);
        Object lock;
        synchronized (SHARED) {
            lock = LOCKS.computeIfAbsent(key, k -> new Object());
        }
        synchronized (lock) {
            Shared s;
            synchronized (SHARED) {
                s = SHARED.get(key);
            }
            byte[] b = s != null && s.size == size && s.time.equals(time) ? s.data.get() : null;
            if (b != null) return b;
            try {
                b = Files.readAllBytes(file);
            } catch (OutOfMemoryError e) {
                throw new IOException(I18n.tr("better_uiux.render.video.out_of_memory", size / (1024 * 1024)));
            }
            synchronized (SHARED) {
                SHARED.put(key, new Shared(size, time, new java.lang.ref.WeakReference<>(b)));
                SHARED.values().removeIf(x -> x.data.get() == null);
                LOCKS.keySet().retainAll(SHARED.keySet());
                LOCKS.put(key, lock);
            }
            return b;
        }
    }

    private record Shared(long size, java.nio.file.attribute.FileTime time, java.lang.ref.WeakReference<byte[]> data) { }

    private static final java.util.Map<Path, Shared> SHARED = new java.util.HashMap<>();
    private static final java.util.Map<Path, Object> LOCKS = new java.util.HashMap<>();

    /** 지금 나눠 쓰는 파일 바이트 벌 수(시험용). */
    static int sharedCount() {
        synchronized (SHARED) {
            SHARED.values().removeIf(x -> x.data.get() == null);
            return SHARED.size();
        }
    }

    static MediaDecoder open(byte[] data, String ext, MediaDecoder.Options opts) throws IOException {
        switch (ext) {
            case "mp4", "m4v", "mov" -> {
                VideoSource video = opts.video() ? openVideoOrNull(data, opts.maxSide()) : null;
                JavaAudioTracks.Track audio = opts.audio() && JavaAudioTracks.Mp4Aac.hasAudio(data) ? new JavaAudioTracks.Mp4Aac(data) : null;
                if (video == null && audio == null) {
                    if (opts.video()) VideoSource.open(data, opts.maxSide()).close();   // 영상이 왜 안 열리는지 알려 준다
                    throw new IOException(I18n.tr("better_uiux.media.no_tracks"));
                }
                return new Mux(data, opts.maxSide(), video, audio, "java:" + (video != null ? "h264" : "-") + "/" + (audio != null ? "aac" : "-"));
            }
            default -> {
                if (!opts.audio()) throw new IOException(I18n.tr("better_uiux.media.no_tracks"));
                JavaAudioTracks.Track t = switch (ext) {
                    case "m4a" -> new JavaAudioTracks.Mp4Aac(data);
                    case "mp3" -> new JavaAudioTracks.Mp3(data);
                    case "wav" -> new JavaAudioTracks.Wav(data);
                    case "flac" -> new JavaAudioTracks.Flac(data);
                    default -> new JavaAudioTracks.Ogg(data);
                };
                return new Mux(data, opts.maxSide(), null, t, "java:-/" + t.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
            }
        }
    }

    private static VideoSource openVideoOrNull(byte[] data, int maxSide) {
        try {
            return VideoSource.open(data, maxSide);
        } catch (IOException e) {
            return null;                                               // 영상 트랙이 없거나(소리만 있는 mp4) H.264 가 아님
        }
    }

    /** 영상(선택) + 소리(선택)를 표시 시각 순으로 섞는다. 시간 이동은 처음부터 다시 열고 앞부분을 버린다. */
    static final class Mux implements MediaDecoder {
        private final byte[] data;
        private final int maxSide;
        private final Info info;
        private VideoSource video;
        private JavaAudioTracks.Track audio;
        private long videoIndex;
        private VideoFrame pendingVideo;
        private AudioChunk pendingAudio;
        private boolean videoDone, audioDone;

        Mux(byte[] data, int maxSide, VideoSource video, JavaAudioTracks.Track audio, String name) {
            this.data = data;
            this.maxSide = maxSide;
            this.video = video;
            this.audio = audio;
            VideoSource.Info vi = video == null ? null : video.info();
            double dur = Math.max(vi == null ? 0 : vi.durationSec(), audio == null ? 0 : audio.durationSec());
            this.info = new Info(vi == null ? 0 : vi.width(), vi == null ? 0 : vi.height(), vi == null ? 0 : vi.fps(), dur,
                    video != null, audio != null, audio == null ? 0 : audio.sampleRate(), name);
            videoDone = video == null;
            audioDone = audio == null;
        }

        @Override public Info info() { return info; }

        private double frameMs() { return 1000.0 / Math.max(1.0, info.fps()); }

        @Override
        public Packet next() throws IOException {
            if (pendingVideo == null && !videoDone) {
                VideoSource.Frame f = video.next();
                if (f == null) videoDone = true;
                else pendingVideo = new VideoFrame(f.width(), f.height(), f.argb(), Math.round(videoIndex++ * frameMs()));
            }
            if (pendingAudio == null && !audioDone) {
                pendingAudio = audio.next();
                if (pendingAudio == null) audioDone = true;
            }
            Packet out;
            if (pendingVideo != null && (pendingAudio == null || pendingVideo.ptsMs() <= pendingAudio.ptsMs())) {
                out = pendingVideo;
                pendingVideo = null;
            } else {
                out = pendingAudio;
                pendingAudio = null;
            }
            return out;
        }

        @Override
        public void seek(double sec) throws IOException {
            long target = Math.max(0, Math.round(sec * 1000));
            pendingVideo = null;
            pendingAudio = null;
            if (video != null) {
                video.close();
                video = VideoSource.open(data, maxSide);
                videoIndex = 0;
                videoDone = false;
                while (Math.round((videoIndex + 1) * frameMs()) <= target) {     // 목표 직전 프레임까지 색 변환 없이 건너뛴다
                    if (!video.skip()) {
                        videoDone = true;
                        break;
                    }
                    videoIndex++;
                }
            }
            if (audio != null) {
                audio = audio.reopen();
                audioDone = false;
                for (;;) {
                    AudioChunk a = audio.next();
                    if (a == null) {
                        audioDone = true;
                        break;
                    }
                    long frames = a.pcm().length / 2;
                    long endMs = a.ptsMs() + frames * 1000 / Math.max(1, info.sampleRate());
                    if (endMs <= target) continue;
                    int drop = (int) Math.min(frames, Math.max(0, (target - a.ptsMs()) * info.sampleRate() / 1000));
                    short[] rest = java.util.Arrays.copyOfRange(a.pcm(), drop * 2, a.pcm().length);
                    if (rest.length > 0) pendingAudio = new AudioChunk(rest, a.ptsMs() + drop * 1000L / Math.max(1, info.sampleRate()));
                    break;
                }
            }
        }

        @Override
        public void close() {
            if (video != null) video.close();
        }
    }
}
