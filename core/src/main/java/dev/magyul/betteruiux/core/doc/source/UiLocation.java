package dev.magyul.betteruiux.core.doc.source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** 소스 안의 파일 하나. 문서/시트/include 는 자기 위치를 들고 다니며 그 기준으로 다른 파일을 찾는다. */
public record UiLocation(UiSource source, String path) {
    public static UiLocation legacy(Path userDir, String path) { return new UiLocation(new LegacyDirSource(userDir), path); }

    public Optional<String> readText() throws IOException {
        java.util.Map<String, UiSource> seen = READS.get();
        if (seen != null) seen.putIfAbsent(source.key(), source);
        return source.readText(path);
    }

    /** 문서를 읽는 동안 파일을 읽은 소스(핫리로드가 다른 팩의 include 도 감시한다, 8.3-9). 읽는 스레드에서만 쓴다. */
    private static final ThreadLocal<java.util.Map<String, UiSource>> READS = new ThreadLocal<>();

    /** 이 스레드에서 읽기 기록을 시작한다. 이미 기록 중이면(중첩) 그 기록을 그대로 쓴다. 돌려준 값을 {@link #endTracking} 에 넘긴다. */
    public static java.util.Map<String, UiSource> beginTracking() {
        java.util.Map<String, UiSource> prev = READS.get();
        if (prev == null) READS.set(new java.util.LinkedHashMap<>());
        return prev;
    }

    /** 기록을 끝내고 그동안 읽은 소스를 돌려준다(중첩이면 바깥 기록은 계속된다). */
    public static java.util.List<UiSource> endTracking(java.util.Map<String, UiSource> prev) {
        java.util.Map<String, UiSource> now = READS.get();
        if (prev == null) READS.remove();
        return now == null ? java.util.List.of() : java.util.List.copyOf(now.values());
    }

    /** 이 파일 안에 적힌 참조가 가리키는 위치(허용되지 않으면 null). */
    public UiLocation resolve(String ref) { return source.resolve(path, ref); }

    public String key() { return source.key() + "|" + path; }

    /** 화면을 여는 id. */
    public String id() { return source.idOf(path); }

    /** 기본 파일 시스템에 실제 파일로 있는가(기본 제공본이나 zip 안의 파일은 false). */
    public boolean onDisk() { return source.file(path).map(Files::isRegularFile).orElse(false); }
}
