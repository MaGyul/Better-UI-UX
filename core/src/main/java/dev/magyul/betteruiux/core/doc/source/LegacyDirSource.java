package dev.magyul.betteruiux.core.doc.source;

import dev.magyul.betteruiux.core.doc.AtomicFiles;
import dev.magyul.betteruiux.core.doc.UiSources;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * 기존 방식: {@code config/better-uiux/ui} 평면 폴더(없으면 클래스패스 기본 제공). 파일 이름 규칙과 우선순위는 {@link UiSources} 그대로이고,
 * 참조는 어느 파일에 적혀 있든 같은 폴더의 이름으로 해석한다.
 */
public final class LegacyDirSource implements UiSource {
    private final Path userDir;

    /** @param userDir null 이면 기본 제공(클래스패스) 파일만 읽는다. */
    public LegacyDirSource(Path userDir) { this.userDir = userDir; }

    public Path userDir() { return userDir; }

    @Override public String key() { return userDir == null ? "builtin" : "dir:" + userDir.toAbsolutePath().normalize(); }

    @Override public Optional<String> readText(String path) throws IOException { return UiSources.loadFile(userDir, path); }

    /** 평면 폴더는 하위 폴더를 읽지 않지만 언어 파일만은 {@code <ui 폴더>/lang/<언어>.json} 에 둔다. */
    @Override public Optional<String> readLang(String locale) throws IOException {
        if (userDir == null) return Optional.empty();
        java.nio.file.Path f = userDir.resolve("lang").resolve(locale + ".json");
        if (!java.nio.file.Files.isRegularFile(f) || java.nio.file.Files.size(f) > 1_000_000) return Optional.empty();
        return Optional.of(java.nio.file.Files.readString(f, java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override public UiLocation resolve(String fromPath, String ref) {
        return UiSources.validName(ref) ? new UiLocation(this, ref) : null;
    }

    /** 스크립트는 예전부터 하위 폴더를 허용했다(폴더 밖으로 나가는 이름은 거부). */
    @Override public Optional<String> readScript(String fromPath, String name) throws IOException {
        if (name == null || name.isBlank() || name.length() > 128 || name.contains("..") || name.startsWith("/") || name.startsWith("\\")
                || !name.matches("[A-Za-z0-9_./-]+")) return Optional.empty();
        if (userDir != null) {
            Path f = userDir.resolve(name).normalize();
            if (f.startsWith(userDir.normalize()) && Files.isRegularFile(f)) return Optional.of(Files.readString(f, StandardCharsets.UTF_8));
        }
        try (InputStream in = UiSources.class.getClassLoader().getResourceAsStream("assets/better_uiux/ui/" + name)) {
            return in == null ? Optional.empty() : Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Override public String idOf(String path) { return path.endsWith(".uiml") ? path.substring(0, path.length() - 5) : path; }

    @Override public List<String> screenIds() {
        if (userDir == null || !Files.isDirectory(userDir)) return List.of();
        try (var s = Files.list(userDir)) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".uiml"))
                    .map(n -> n.substring(0, n.length() - 5)).filter(UiSources::validId).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    @Override public boolean writable() { return userDir != null; }

    @Override public void write(String path, String text) throws IOException {
        if (userDir == null || !UiSources.validName(path)) throw new IOException(I18n.tr("better_uiux.pack.invalid_file_name", path));
        AtomicFiles.write(userDir.resolve(path), text);
    }

    @Override public Optional<Path> file(String path) {
        return userDir == null || !UiSources.validName(path) ? Optional.empty() : Optional.of(userDir.resolve(path));
    }

    @Override public Optional<Path> watchRoot() { return Optional.ofNullable(userDir); }
}
