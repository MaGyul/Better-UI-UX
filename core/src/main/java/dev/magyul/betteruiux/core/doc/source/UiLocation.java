package dev.magyul.betteruiux.core.doc.source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** 소스 안의 파일 하나. 문서/시트/include 는 자기 위치를 들고 다니며 그 기준으로 다른 파일을 찾는다. */
public record UiLocation(UiSource source, String path) {
    public static UiLocation legacy(Path userDir, String path) { return new UiLocation(new LegacyDirSource(userDir), path); }

    public Optional<String> readText() throws IOException { return source.readText(path); }

    /** 이 파일 안에 적힌 참조가 가리키는 위치(허용되지 않으면 null). */
    public UiLocation resolve(String ref) { return source.resolve(path, ref); }

    public String key() { return source.key() + "|" + path; }

    /** 화면을 여는 id. */
    public String id() { return source.idOf(path); }

    /** 기본 파일 시스템에 실제 파일로 있는가(기본 제공본이나 zip 안의 파일은 false). */
    public boolean onDisk() { return source.file(path).map(Files::isRegularFile).orElse(false); }
}
