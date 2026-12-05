package dev.magyul.betteruiux.core.doc.source;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UI 팩 레지스트리. 팩은 세 곳에서 온다:
 * <ul>
 *   <li>{@code <게임 폴더>/uiuxpacks/<폴더>} → {@code packs:<폴더>}</li>
 *   <li>{@code <게임 폴더>/uiuxpacks/<이름>.zip} → {@code packs:<이름>}</li>
 *   <li>모드 리소스 {@code uiux/<폴더>} → {@code <modid>:<폴더>}</li>
 *   <li>접속한 서버가 배포한 팩({@link #setServerRoot}) → {@code server:<폴더>} 또는 원래 id</li>
 * </ul>
 * 어느 쪽이든 {@code manifest.json} 이 있어야 팩으로 본다. 화면은 {@code <ns>:<pack>}(manifest 의 entry) 또는
 * {@code <ns>:<pack>/path/file.uiml} 로 연다.
 */
public final class UiPacks {
    /** 팩 안의 이미지/영상 주소: {@code uipack://<ns>/<pack>/<path>}. 로더가 상대 주소를 이 형태로 바꿔 둔다. */
    public static final String SCHEME = "uipack://";
    private static final int MAX_MANIFEST_BYTES = 256 * 1024;

    /** 모드가 가진 {@code uiux} 폴더(그 아래 폴더 하나가 팩 하나). 로더(Fabric/NeoForge)가 모아서 넘긴다. */
    public record ModRoot(String modId, Path dir) {}

    private static volatile Map<String, UiPack> packs = Map.of();
    private static Path packsDir;
    private static List<ModRoot> modRoots = List.of();

    private UiPacks() {}

    private static Path serverRoot;
    private static volatile java.util.Set<String> serverOffered = java.util.Set.of();

    /**
     * 팩을 (다시) 찾는다. 바뀌지 않은 zip 은 다시 열지 않고, 없어지거나 바뀐 zip 은 닫는다.
     *
     * @param dir {@code <게임 폴더>/uiuxpacks}(없으면 만든다). null 이면 모드 팩만.
     * @return 건너뛴 팩과 manifest 경고(로그용)
     */
    public static synchronized List<String> rescan(Path dir, List<ModRoot> roots) {
        packsDir = dir;
        modRoots = List.copyOf(roots);
        return rebuild();
    }

    /** 마지막에 준 위치로 다시 찾는다({@code /uiux packs reload}). */
    public static synchronized List<String> rescan() { return rebuild(); }

    /**
     * 접속한 서버가 배포한 팩을 등록한다(클라이언트). 캐시 폴더({@code server-cache/<서버>/files})에서
     * {@code <폴더>/manifest.json} 은 {@code server:<폴더>}, {@code _packs/<ns>/<팩>/manifest.json} 은 원래 id {@code <ns>:<팩>} 이 된다.
     * 같은 id 의 로컬 팩이 있으면 로컬 것이 쓰인다. 서버 팩은 읽기 전용이고 manifest 의 {@code hud} 는 무시한다.
     *
     * @param filesDir null 이면 서버 팩을 모두 지운다(접속 종료)
     * @param offered  서버가 지금 배포하는 {@code _packs} 팩 id(캐시에 남은 옛 팩을 걸러 내고, 서버 팩이 참조할 수 있는 팩을 정한다)
     */
    public static synchronized List<String> setServerRoot(Path filesDir, java.util.Set<String> offered) {
        serverRoot = filesDir;
        serverOffered = filesDir == null ? java.util.Set.of() : java.util.Set.copyOf(offered);
        return rebuild();
    }

    /** 접속한 서버가 배포하는 팩 id 인가(로컬 팩이 대신 쓰이는 경우 포함). */
    public static boolean offeredByServer(String id) { return serverOffered.contains(id); }

    /**
     * 팩을 찾기만 하고 등록하지 않는다(서버가 배포할 팩을 읽을 때 쓴다: 싱글플레이에서는 서버와 클라이언트가 같은 레지스트리를 보기 때문).
     * 돌려준 팩은 다 쓴 뒤 {@link #close} 로 닫는다.
     */
    public static List<UiPack> discover(Path dir, List<ModRoot> roots, List<String> problems) {
        Map<String, UiPack> found = new LinkedHashMap<>();
        discoverInto(found, dir, roots, Map.of(), problems);
        return new ArrayList<>(found.values());
    }

    /** {@link #discover} 가 돌려준 팩들을 닫는다(열어 둔 zip). */
    public static void close(Collection<UiPack> discovered) {
        for (UiPack p : discovered) p.close();
    }

    /** 편집기 브리지로 연결한 게임 밖 폴더 팩(docs/editor-code-plan.md D2). 같은 id 의 uiuxpacks 팩보다 먼저 쓰인다. */
    private static List<Path> linked = List.of();

    /**
     * 게임 밖 폴더를 개발 팩({@code packs:<폴더 이름>})으로 연결한다(전부 바꾼다). 폴더에 {@code manifest.json} 이 있어야 한다.
     * 폴더 이름이 id 로 쓸 수 없는 글자를 가지면 소문자로 바꾸고 나머지는 {@code _} 로 바꾼다.
     *
     * @return 건너뛴 폴더와 manifest 경고(로그용)
     */
    public static synchronized List<String> setLinked(List<Path> dirs) {
        linked = List.copyOf(dirs);
        return rebuild();
    }

    /** 연결된 폴더들. */
    public static synchronized List<Path> linked() { return linked; }

    /** 게임 밖 폴더를 팩 이름으로: 소문자, 쓸 수 없는 글자는 {@code _}. */
    public static String linkedName(Path dir) {
        String n = dir.getFileName() == null ? "linked" : dir.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        n = n.replaceAll("[^a-z0-9_.-]", "_");
        if (n.length() > 64) n = n.substring(0, 64);
        return n.isEmpty() || !UiRef.validName(n) ? "linked" : n;
    }

    private static List<String> rebuild() {
        Map<String, UiPack> old = packs;
        Map<String, UiPack> next = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (Path d : linked) {                                       // 연결한 폴더가 먼저(같은 id 의 uiuxpacks 팩은 중복으로 빠진다)
            if (Files.isDirectory(d)) add(next, folder(UiRef.PACKS_NS, linkedName(d), UiPack.Kind.FOLDER, d, problems), problems);
            else problems.add(I18n.tr("better_uiux.pack.linked_missing", d));
        }
        discoverInto(next, packsDir, modRoots, old, problems);
        if (serverRoot != null) serverPacks(next, problems);
        for (UiPack p : next.values()) {
            for (String w : p.manifest().warnings()) problems.add(p.id() + ": " + w);
            for (String d : p.manifest().dependencies()) {
                if (!next.containsKey(d)) problems.add(I18n.tr("better_uiux.pack.dependency_missing", p.id(), d));
            }
        }
        packs = Collections.unmodifiableMap(next);
        for (UiPack p : old.values()) if (next.get(p.id()) != p) p.close();
        return problems;
    }

    private static void discoverInto(Map<String, UiPack> next, Path dir, List<ModRoot> roots, Map<String, UiPack> old, List<String> problems) {
        if (dir != null) {
            try {
                Files.createDirectories(dir);
                for (Path p : children(dir)) {
                    String fn = fileName(p);
                    if (Files.isDirectory(p)) add(next, folder(UiRef.PACKS_NS, fn, UiPack.Kind.FOLDER, p, problems), problems);
                    else if (fn.toLowerCase().endsWith(".zip")) add(next, zip(fn.substring(0, fn.length() - 4), p, old, problems), problems);
                }
            } catch (IOException | RuntimeException e) {
                problems.add(dir + ": " + e);
            }
        }
        for (ModRoot r : roots) {
            if (!UiRef.validNs(r.modId()) || UiRef.reservedNs(r.modId())) {
                problems.add(I18n.tr("better_uiux.pack.mod_namespace_reserved", r.modId()));
                continue;
            }
            try {
                if (!Files.isDirectory(r.dir())) continue;
                for (Path p : children(r.dir())) {
                    if (Files.isDirectory(p)) add(next, folder(r.modId(), fileName(p), UiPack.Kind.MOD, p, problems), problems);
                }
            } catch (IOException | RuntimeException e) {
                problems.add(r.modId() + ": " + e);
            }
        }
    }

    /** 서버 번들 캐시에서 팩을 찾는다. manifest 가 없는 폴더는 팩이 아니라 평면 서버 화면의 하위 폴더일 뿐이라 조용히 넘어간다. */
    private static void serverPacks(Map<String, UiPack> next, List<String> problems) {
        try {
            if (!Files.isDirectory(serverRoot)) return;
            for (Path p : children(serverRoot)) {
                String name = fileName(p);
                if (name.equals(SHARED_DIR) || !Files.isRegularFile(p.resolve(PackManifest.FILE))) continue;
                add(next, folder(UiRef.SERVER_NS, name, UiPack.Kind.SERVER, p, problems), problems);
            }
            Path shared = serverRoot.resolve(SHARED_DIR);
            if (!Files.isDirectory(shared)) return;
            for (Path nsDir : children(shared)) {
                String ns = fileName(nsDir);
                if (!Files.isDirectory(nsDir) || !UiRef.validNs(ns) || UiRef.SERVER_NS.equals(ns)) continue;
                for (Path p : children(nsDir)) {
                    String id = ns + ":" + fileName(p);
                    // 로컬에 같은 id 의 팩이 있으면 그것을 쓴다. 서버가 더 이상 배포하지 않는 팩(캐시에 남은 것)은 등록하지 않는다
                    if (next.containsKey(id) || !serverOffered.contains(id) || !Files.isRegularFile(p.resolve(PackManifest.FILE))) continue;
                    add(next, folder(ns, fileName(p), UiPack.Kind.SERVER, p, problems), problems);
                }
            }
        } catch (IOException | RuntimeException e) {
            problems.add(serverRoot + ": " + e);
        }
    }

    /** 번들 안에서 서버의 uiuxpacks/모드 팩이 놓이는 폴더({@code dev.magyul.betteruiux.core.sync.Bundle#SHARED_PACKS} 와 같다). */
    private static final String SHARED_DIR = "_packs";

    private static List<Path> children(Path dir) throws IOException {
        try (var s = Files.list(dir)) {
            return s.sorted().toList();
        }
    }

    private static String fileName(Path p) {
        String n = p.getFileName().toString();
        return n.endsWith("/") ? n.substring(0, n.length() - 1) : n;      // zip 파일 시스템은 폴더 이름 끝에 / 를 붙이기도 한다
    }

    private static void add(Map<String, UiPack> next, UiPack p, List<String> problems) {
        if (p == null) return;
        if (next.putIfAbsent(p.id(), p) != null) {
            problems.add(I18n.tr("better_uiux.pack.duplicate", p.id(), p.origin().getFileName()));
            p.close();
        }
    }

    private static PackManifest manifest(Path root, String label, List<String> problems) {
        Path f = root.resolve(PackManifest.FILE);
        try {
            if (!Files.isRegularFile(f)) {
                problems.add(I18n.tr("better_uiux.pack.manifest_missing", label));
                return null;
            }
            if (Files.size(f) > MAX_MANIFEST_BYTES) throw new IOException(I18n.tr("better_uiux.pack.manifest_too_large"));
            return PackManifest.parse(Files.readString(f, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            problems.add(I18n.tr("better_uiux.pack.manifest_unreadable", label, e.getMessage()));
            return null;
        }
    }

    private static UiPack folder(String ns, String name, UiPack.Kind kind, Path dir, List<String> problems) {
        String label = ns + ":" + name;
        if (!UiRef.validName(name)) {
            problems.add(I18n.tr("better_uiux.pack.invalid_name", label));
            return null;
        }
        PackManifest m = manifest(dir, label, problems);
        return m == null ? null : new UiPack(ns, name, kind, dir, dir, m, null, 0);
    }

    private static UiPack zip(String name, Path file, Map<String, UiPack> old, List<String> problems) {
        String label = UiRef.PACKS_NS + ":" + name;
        if (!UiRef.validName(name)) {
            problems.add(I18n.tr("better_uiux.pack.invalid_name", label));
            return null;
        }
        FileSystem fs = null;
        try {
            long stamp = Files.getLastModifiedTime(file).toMillis() * 31 + Files.size(file);
            UiPack prev = old.get(label);
            if (prev != null && prev.kind() == UiPack.Kind.ZIP && prev.stamp() == stamp && prev.origin().equals(file)) return prev;
            fs = FileSystems.newFileSystem(file, (ClassLoader) null);
            Path root = fs.getPath("/");
            if (!Files.isRegularFile(root.resolve(PackManifest.FILE))) {   // 폴더째 압축한 zip: 최상위 폴더 하나 안에 manifest 가 있다
                List<Path> top = children(root);
                if (top.size() == 1 && Files.isRegularFile(top.get(0).resolve(PackManifest.FILE))) root = top.get(0);
            }
            PackManifest m = manifest(root, label, problems);
            if (m != null) return new UiPack(UiRef.PACKS_NS, name, UiPack.Kind.ZIP, file, root, m, fs, stamp);
        } catch (IOException | RuntimeException e) {
            problems.add(I18n.tr("better_uiux.pack.zip_unopenable", label, e.getMessage()));
        }
        if (fs != null) {
            try {
                fs.close();
            } catch (IOException ignored) {
                // 버리는 파일 시스템
            }
        }
        return null;
    }

    // ---- 조회 ----

    /** @param id {@code <ns>:<pack>} @return 없으면 null */
    public static UiPack get(String id) { return packs.get(id); }

    /** 불러온 팩 전부(찾은 순서). */
    public static Collection<UiPack> all() { return packs.values(); }

    /**
     * 팩 id({@code <ns>:<pack>[/<path>]})를 화면 파일 위치로 바꾼다. 경로가 없으면 manifest 의 entry,
     * {@code .uiml} 을 생략했으면 {@code <path>.uiml}, 그것이 없고 폴더면 {@code <path>/index.uiml}.
     * 파일이 실제로 있는지는 보장하지 않는다(없으면 읽을 때 알게 된다).
     *
     * @return 팩 id 가 아니거나, 그런 팩이 없거나, 경로가 올바르지 않으면 null
     */
    public static UiLocation locate(String id) {
        UiRef r = UiRef.parse(id);
        UiPack p = r == null ? null : packs.get(r.packId());
        if (p == null) return null;
        if (r.path().isEmpty()) return new UiLocation(p.source(), p.manifest().entry());
        String path = PackSource.normalize("", r.path());
        if (path == null) return null;
        if (!path.endsWith(".uiml")) {
            String file = path + ".uiml", index = path + "/index.uiml";
            path = !p.source().exists(file) && p.source().exists(index) ? index : file;
        }
        return new UiLocation(p.source(), path);
    }

    /** 팩들의 manifest {@code hud} 에 적힌 화면 id. */
    public static List<String> hudIds() {
        List<String> out = new ArrayList<>();
        for (UiPack p : packs.values()) {
            if (p.kind() == UiPack.Kind.SERVER) continue;                // 서버가 접속만으로 HUD 를 띄우게 하지 않는다
            for (String h : p.manifest().hud()) out.add(p.source().idOf(h));
        }
        return out;
    }

    /** 화면 하나를 대신할 팩 화면. {@code foreignWidgets} 는 manifest 값(비어 있으면 설정을 따른다). */
    /**
     * @param explicit 팩을 {@code [screens] packs} 에 이름으로 적었는가({@code *} 로만 들어온 팩은 false). 스크립트 신뢰 규칙 C 가 본다
     *                 (screen-replace-plan 7-4: 이름으로 켠 팩과 모드 jar 팩은 그 자체로 허락, {@code *} 로 들어온 팩은 {@code [scripting] enabled} 가 필요)
     */
    public record Replacement(UiPack pack, UiLocation location, String foreignWidgets, boolean explicit) {
        /** 대체 화면의 스크립트를 {@code [scripting] enabled} 없이 켜도 되는가: 이름으로 켠 팩이거나 모드 jar 팩. */
        public boolean trustedForScripts() { return explicit || pack.kind() == UiPack.Kind.MOD; }
    }

    /**
     * 화면 id({@code minecraft:title}, {@code class:...})를 대신할 화면을 켜진 팩에서 찾는다. 팩 순서({@code active})가 우선순위다.
     * 서버 팩은 화면을 대체할 수 없다(접속만으로 사용자의 화면을 바꾸지 않는다).
     *
     * @param active 사용자가 켠 팩 id 목록({@code "*"} 는 전부, 찾은 순서)
     */
    public static Replacement replacement(String screenId, List<String> active) {
        if (screenId == null || active == null || active.isEmpty()) return null;
        List<UiPack> order = new ArrayList<>();
        java.util.Set<UiPack> named = new java.util.HashSet<>();
        for (String id : active) {
            if (id.equals("*")) {
                for (UiPack p : packs.values()) if (!order.contains(p)) order.add(p);
            } else {
                UiPack p = packs.get(id);
                if (p != null) {
                    named.add(p);
                    if (!order.contains(p)) order.add(p);
                }
            }
        }
        for (UiPack p : order) {
            if (p.kind() == UiPack.Kind.SERVER) continue;
            String path = p.manifest().replaces().get(screenId);
            if (path != null) return new Replacement(p, new UiLocation(p.source(), path), p.manifest().foreignWidgets(), named.contains(p));
        }
        return null;
    }

    // ---- 이미지/영상 ----

    public static boolean isAsset(String src) { return src != null && src.startsWith(SCHEME); }

    private record Asset(PackSource source, String path) {}

    private static Asset asset(String url) {
        if (!isAsset(url)) return null;
        String rest = url.substring(SCHEME.length());
        int a = rest.indexOf('/'), b = a < 0 ? -1 : rest.indexOf('/', a + 1);
        if (b < 0) return null;
        UiPack p = packs.get(rest.substring(0, a) + ":" + rest.substring(a + 1, b));
        return p == null ? null : new Asset(p.source(), rest.substring(b + 1));
    }

    /** @throws IOException 팩이나 파일이 없거나 {@code maxBytes} 보다 클 때 */
    public static byte[] readAsset(String url, long maxBytes) throws IOException {
        Asset a = asset(url);
        byte[] bytes = a == null ? null : a.source().read(a.path(), maxBytes);
        if (bytes == null) throw new IOException(I18n.tr("better_uiux.pack.asset_not_found"));
        return bytes;
    }

    /** 자산이 디스크의 파일이면 그 경로(폴더 팩·연결한 팩). zip·모드 팩이거나 없으면 빈 값. 편집기 진단이 파일을 가리키는 데 쓴다. */
    public static java.util.Optional<Path> assetFile(String url) {
        Asset a = asset(url);
        return a == null ? java.util.Optional.empty() : a.source().file(a.path());
    }

    /** 파일의 수정 시각(바뀌면 다시 불러오는 데 쓴다). 없으면 0. */
    public static long assetStamp(String url) {
        Asset a = asset(url);
        return a == null ? 0 : a.source().stamp(a.path());
    }
}
