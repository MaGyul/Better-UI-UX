package dev.magyul.betteruiux.core.doc.source;

import dev.magyul.betteruiux.core.doc.AtomicFiles;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * UI 팩 하나의 파일들. 폴더 팩, zip 팩, 모드 팩 모두 {@link Path} 루트 하나로 읽는다(zip/jar 는 그 파일 시스템의 경로).
 *
 * <p>참조 규칙(웹과 같다): {@code a.uicss} / {@code ../a.uicss} 는 참조가 적힌 파일의 폴더 기준, {@code /a.uicss} 는 팩 루트 기준,
 * {@code ns:pack/a.uicss} 는 다른 팩(자기 자신이거나 manifest 의 {@code dependencies} 에 적힌 팩만). 팩 밖으로 나가는 경로는 거부한다.
 */
public final class PackSource implements UiSource {
    static final int MAX_PATH = 200, MAX_TEXT_BYTES = 4 * 1024 * 1024, MAX_LISTED = 512, MAX_WALK_DEPTH = 8;
    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9_.\\- ]+");

    private final UiPack pack;
    private Path realRoot;

    PackSource(UiPack pack) { this.pack = pack; }

    public UiPack pack() { return pack; }

    /**
     * 참조를 팩 루트 기준 경로({@code a/b/c.uiml})로 정규화한다. {@code .}/{@code ..} 를 풀고, 루트 밖으로 나가거나 허용하지 않는 글자가 있으면 null.
     *
     * @param baseDir 상대 참조의 기준 폴더("" 는 루트). {@code ref} 가 {@code /} 로 시작하면 쓰지 않는다.
     */
    public static String normalize(String baseDir, String ref) {
        if (ref == null) return null;
        String r = ref.trim();
        if (r.isEmpty() || r.length() > MAX_PATH) return null;
        Deque<String> parts = new ArrayDeque<>();
        if (!r.startsWith("/") && baseDir != null && !baseDir.isEmpty()) for (String s : baseDir.split("/")) parts.addLast(s);
        for (String seg : r.split("/")) {
            if (seg.isEmpty() || seg.equals(".")) continue;
            if (seg.equals("..")) {
                if (parts.pollLast() == null) return null;
                continue;
            }
            if (!SEGMENT.matcher(seg).matches() || seg.startsWith(" ") || seg.endsWith(" ") || seg.endsWith(".")) return null;
            parts.addLast(seg);
        }
        if (parts.isEmpty()) return null;
        String out = String.join("/", parts);
        return out.length() > MAX_PATH ? null : out;
    }

    static String dirOf(String path) {
        int i = path == null ? -1 : path.lastIndexOf('/');
        return i < 0 ? "" : path.substring(0, i);
    }

    /** 정규화된 경로의 실제 파일(없을 수 있다). 경로가 올바르지 않거나 심볼릭 링크로 팩 밖을 가리키면 null. */
    private Path target(String path) {
        String n = normalize("", path);
        if (n == null) return null;
        Path f = pack.root().resolve(n);
        if (pack.onDisk() && Files.exists(f)) {
            try {
                if (realRoot == null) realRoot = pack.root().toRealPath();
                if (!f.toRealPath().startsWith(realRoot)) return null;
            } catch (IOException e) {
                return null;
            }
        }
        return f;
    }

    /** @return 파일이 없으면 null @throws IOException {@code maxBytes} 보다 크거나 읽지 못할 때 */
    public byte[] read(String path, long maxBytes) throws IOException {
        if (dev.magyul.betteruiux.core.script.StorageRegistry.isStorageFile(path)) return null;   // 저장소 파일은 팩의 자원으로 읽을 수 없다
        try {
            Path f = target(path);
            if (f == null || !Files.isRegularFile(f)) return null;
            if (Files.size(f) > maxBytes) throw new IOException(I18n.tr("better_uiux.pack.file_too_large", path));
            return Files.readAllBytes(f);
        } catch (RuntimeException e) {                       // 다시 스캔하면서 닫힌 zip 등
            throw new IOException(I18n.tr("better_uiux.pack.unreadable", e), e);
        }
    }

    /** 수정 시각(없으면 0). zip/jar 안의 파일은 팩 자체의 지문을 돌려준다. */
    public long stamp(String path) {
        if (!pack.onDisk()) return pack.stamp();
        try {
            Path f = target(path);
            return f != null && Files.isRegularFile(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    public boolean exists(String path) {
        try {
            Path f = target(path);
            return f != null && Files.isRegularFile(f);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override public String key() { return "pack:" + pack.id(); }

    @Override public Optional<String> readText(String path) throws IOException {
        byte[] b = read(path, MAX_TEXT_BYTES);
        return b == null ? Optional.empty() : Optional.of(new String(b, StandardCharsets.UTF_8));
    }

    @Override public UiLocation resolve(String fromPath, String ref) {
        if (ref == null) return null;
        String r = ref.trim();
        if (r.indexOf(':') < 0) {
            String p = normalize(dirOf(fromPath), r);
            return p == null ? null : new UiLocation(this, p);
        }
        UiRef x = UiRef.parse(r);
        if (x == null) return null;
        UiPack other = x.packId().equals(pack.id()) ? pack
                : pack.manifest().dependencies().contains(x.packId()) ? UiPacks.get(x.packId()) : null;
        // 서버가 보낸 팩은 그 서버가 배포한 팩만 참조할 수 있다(클라이언트의 로컬 파일을 끌어다 쓰지 못하게)
        if (other != null && other != pack && pack.kind() == UiPack.Kind.SERVER
                && other.kind() != UiPack.Kind.SERVER && !UiPacks.offeredByServer(other.id())) other = null;
        // 거꾸로 로컬 팩은 서버가 보낸 팩을 참조하지 못한다: 의존 팩이 로컬에 없으면 서버가 같은 id 로 배포한 팩이 잡히는데, 그 컴포넌트의 <script> 가
        // 로컬 문서로 끌어올려져 로컬 신뢰로 돌 수 있었다(code-issues 8.10-2). 그 의존은 없는 것으로 본다(로컬에 설치하면 된다)
        if (other != null && other != pack && pack.kind() != UiPack.Kind.SERVER && other.kind() == UiPack.Kind.SERVER) other = null;
        String p = other == null ? null : normalize("", x.path());
        return p == null ? null : new UiLocation(other.source(), p);
    }

    @Override public String idOf(String path) {
        return pack.id() + "/" + (path.endsWith(".uiml") ? path.substring(0, path.length() - 5) : path);
    }

    @Override public List<String> screenIds() {
        return files(n -> n.endsWith(".uiml")).stream().map(this::idOf).toList();
    }

    /** 팩 안의 파일 경로들(루트 기준, 정렬됨). 너무 많으면 앞의 {@value #MAX_LISTED} 개만. */
    public List<String> files(Predicate<String> nameFilter) {
        Path root = pack.root();
        try (var s = Files.walk(root, MAX_WALK_DEPTH)) {
            List<String> out = new ArrayList<>();
            for (Path p : (Iterable<Path>) s::iterator) {
                if (!Files.isRegularFile(p)) continue;
                String rel = root.relativize(p).toString().replace('\\', '/');
                if (normalize("", rel) == null || !nameFilter.test(rel.toLowerCase())) continue;
                if (dev.magyul.betteruiux.core.script.StorageRegistry.isStorageFile(rel)) continue;   // 스크립트 저장소는 업로드/배포/목록에서 뺀다
                out.add(rel);
                if (out.size() >= MAX_LISTED) break;
            }
            out.sort(null);
            return out;
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    @Override public boolean writable() { return pack.writable(); }

    @Override public void write(String path, String text) throws IOException {
        if (!pack.writable()) throw new IOException(I18n.tr("better_uiux.pack.read_only", pack.id()));
        String n = normalize("", path);
        if (n == null) throw new IOException(I18n.tr("better_uiux.pack.invalid_file_path", path));
        Path f = pack.root().resolve(n);
        if (!insideReal(f.getParent())) throw new IOException(I18n.tr("better_uiux.pack.outside_pack", path));
        AtomicFiles.write(f, text);
    }

    /**
     * 폴더가 실제로도 팩 안인가(읽기의 {@link #target} 과 같은 검사): 있는 가장 가까운 조상 폴더의 실제 경로를 본다.
     * 팩 안 하위 폴더가 다른 곳을 가리키는 심볼릭 링크·정션이면 거짓.
     */
    private boolean insideReal(Path dir) {
        if (!pack.onDisk()) return true;
        try {
            if (realRoot == null) realRoot = pack.root().toRealPath();
            Path d = dir;
            while (d != null && !Files.exists(d, java.nio.file.LinkOption.NOFOLLOW_LINKS)) d = d.getParent();   // 아직 없는 폴더는 AtomicFiles 가 그 아래에 만든다(끊긴 링크는 실제 경로를 못 구해 거절)
            return d != null && d.toRealPath().startsWith(realRoot);
        } catch (IOException e) {
            return false;
        }
    }

    @Override public Optional<Path> file(String path) {
        String n = pack.onDisk() ? normalize("", path) : null;
        return n == null ? Optional.empty() : Optional.of(pack.root().resolve(n));
    }

    @Override public Optional<Path> watchRoot() { return pack.onDisk() ? Optional.of(pack.root()) : Optional.empty(); }

    @Override public boolean watchRecursive() { return true; }

    @Override public List<String> globalStyles() { return pack.manifest().styles(); }

    @Override public boolean rewritesAssets() { return true; }

    @Override public String assetUrl(String fromPath, String ref) {
        if (ref == null) return null;
        String r = ref.trim();
        // 콜론이 있으면 게임 텍스처/file:/원격/이미 바꾼 주소, { 와 $ 는 바인딩·매개변수: 그대로 둔다
        if (r.isEmpty() || r.indexOf(':') >= 0 || r.startsWith("//") || r.indexOf('{') >= 0 || r.indexOf('$') >= 0) return null;
        String p = normalize(dirOf(fromPath), r);
        return p == null ? null : UiPacks.SCHEME + pack.ns() + "/" + pack.name() + "/" + p;
    }

    @Override public String absoluteRef(String fromPath, String ref) {
        if (ref == null || ref.indexOf(':') >= 0 || ref.indexOf('$') >= 0) return null;
        String p = normalize(dirOf(fromPath), ref);
        return p == null ? null : pack.id() + "/" + p;
    }
}
