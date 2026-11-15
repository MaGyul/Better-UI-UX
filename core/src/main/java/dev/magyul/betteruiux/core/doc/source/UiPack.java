package dev.magyul.betteruiux.core.doc.source;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;

/** 불러온 UI 팩 하나: {@code <ns>:<name>} 과 그 루트, manifest. {@link UiPacks} 가 만든다. */
public final class UiPack {
    /** {@code SERVER}: 접속한 서버가 배포해 캐시에 받아 둔 팩(읽기 전용, 접속을 끊으면 사라진다). */
    public enum Kind { FOLDER, ZIP, MOD, SERVER }

    private final String ns, name;
    private final Kind kind;
    private final Path origin, root;
    private final PackManifest manifest;
    private final FileSystem zip;
    private final long stamp;
    private final boolean onDisk, writable;
    private final PackSource source = new PackSource(this);

    /**
     * @param origin 팩이 온 곳(폴더, zip 파일, 모드의 uiux/&lt;폴더&gt;)
     * @param root   manifest.json 이 있는 폴더(zip 은 그 안의 경로)
     * @param zip    이 팩이 열어 둔 zip 파일 시스템(없으면 null)
     * @param stamp  zip 파일의 지문(바뀌지 않았으면 다시 열지 않는다)
     */
    UiPack(String ns, String name, Kind kind, Path origin, Path root, PackManifest manifest, FileSystem zip, long stamp) {
        this.ns = ns;
        this.name = name;
        this.kind = kind;
        this.origin = origin;
        this.root = root;
        this.manifest = manifest;
        this.zip = zip;
        this.stamp = stamp;
        this.onDisk = root.getFileSystem() == FileSystems.getDefault();
        this.writable = onDisk && kind != Kind.SERVER && Files.isWritable(root);
    }

    public String ns() { return ns; }

    public String name() { return name; }

    /** {@code <ns>:<name>} */
    public String id() { return ns + ":" + name; }

    public Kind kind() { return kind; }

    public Path origin() { return origin; }

    public Path root() { return root; }

    public PackManifest manifest() { return manifest; }

    /** 기본 파일 시스템의 폴더인가(감시/편집 가능). zip 이나 jar 안이면 false. */
    public boolean onDisk() { return onDisk; }

    public boolean writable() { return writable; }

    public PackSource source() { return source; }

    /**
     * manifest 의 표시용 글자({@code name}, {@code description})에 든 {@code {t:키}} 를 지금 언어로 바꾼다:
     * 이 팩의 {@code lang/<언어>.json} → (없으면 en_us) → 모드의 문구.
     */
    public String localized(String text) {
        if (text == null || !text.contains(dev.magyul.betteruiux.core.i18n.I18n.TOKEN_OPEN)) return text;
        String locale = dev.magyul.betteruiux.core.i18n.I18n.locale();
        java.util.Map<String, String> now = source.lang(locale);
        java.util.Map<String, String> fallback = locale.equals(dev.magyul.betteruiux.core.i18n.I18n.FALLBACK) ? now : source.lang(dev.magyul.betteruiux.core.i18n.I18n.FALLBACK);
        return dev.magyul.betteruiux.core.i18n.I18n.expandTokens(text, key -> {
            String v = now.get(key);
            if (v == null) v = fallback.get(key);
            return v != null ? v : dev.magyul.betteruiux.core.i18n.I18n.lookup(key);
        });
    }

    long stamp() { return stamp; }

    void close() {
        if (zip == null) return;
        try {
            zip.close();
        } catch (IOException | RuntimeException ignored) {
            // 이미 닫힘
        }
    }
}
