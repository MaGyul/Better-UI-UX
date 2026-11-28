package dev.magyul.betteruiux.core.media;

import java.util.Locale;
import java.util.Set;

/** 영상/소리 파일 확장자 표. 서버 번들 허용 목록, {@code <video>}/{@code <audio>} 판정, 해독기 선택이 모두 이 표를 쓴다. */
public final class MediaFormats {
    /** 영상 컨테이너(소리가 함께 들어 있을 수 있다). */
    public static final Set<String> VIDEO = Set.of("mp4", "m4v", "mov", "webm", "mkv", "avi");
    /** 소리만 있는 파일. */
    public static final Set<String> AUDIO = Set.of("ogg", "oga", "opus", "mp3", "m4a", "aac", "wav", "flac");

    private MediaFormats() {}

    /** 경로/주소의 확장자(소문자). https 주소의 {@code #sha256=...} 핀과 {@code ?쿼리}는 뗀다. 없으면 "". */
    public static String extension(String src) {
        if (src == null) return "";
        String s = src.trim().toLowerCase(Locale.ROOT);
        int cut = s.indexOf('#');
        if (cut >= 0) s = s.substring(0, cut);
        cut = s.indexOf('?');
        if (cut >= 0) s = s.substring(0, cut);
        int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
        int dot = s.lastIndexOf('.');
        return dot > slash ? s.substring(dot + 1) : "";
    }

    public static boolean isVideo(String src) { return VIDEO.contains(extension(src)); }

    public static boolean isAudio(String src) { return AUDIO.contains(extension(src)); }

    public static boolean isMedia(String src) {
        String e = extension(src);
        return VIDEO.contains(e) || AUDIO.contains(e);
    }
}
