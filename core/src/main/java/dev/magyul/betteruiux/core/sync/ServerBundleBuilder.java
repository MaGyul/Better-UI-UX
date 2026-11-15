package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;

import dev.magyul.betteruiux.core.doc.source.PackManifest;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.doc.source.UiRef;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest;
import dev.magyul.betteruiux.core.sync.SyncMessage.FileEntry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 서버가 배포할 번들의 내용을 모은다(마인크래프트 비의존).
 * <ul>
 *   <li>{@code server-ui/**}: 평면 서버 화면과, {@code manifest.json} 이 있는 폴더(= UI 팩, 클라이언트에서 {@code server:<폴더>}).
 *       최상위의 {@code <이름>.zip} 은 풀어서 {@code <이름>/…} 로 싣는다.</li>
 *   <li>서버의 {@code uiuxpacks/} 와 모드의 {@code uiux/} 팩: {@code _packs/<ns>/<팩>/…} 아래에 싣는다. 클라이언트는 자기에게 없는 팩만 받는다.</li>
 * </ul>
 * 번들 상한(파일 수, 전체 크기)은 둘을 합쳐서 센다. 상한을 넘기는 팩은 반쯤 싣지 않고 통째로 뺀다.
 */
public final class ServerBundleBuilder {
    private ServerBundleBuilder() {}

    /** @param warnings 빼거나 건너뛴 것들(서버 로그용) */
    public record Result(Map<String, byte[]> files, List<String> warnings) {}

    /**
     * @param serverUi   {@code config/better-uiux/server-ui}(없어도 된다)
     * @param sharePacks 서버의 uiuxpacks/모드 팩도 실을지({@code [server] sharePacks})
     * @param packsDir   서버 게임 폴더의 {@code uiuxpacks}(null 이면 없음)
     */
    public static Result build(Path serverUi, boolean sharePacks, Path packsDir, List<UiPacks.ModRoot> modRoots) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        if (serverUi != null && Files.isDirectory(serverUi)) readServerUi(serverUi, files, warnings);
        dropBrokenPacks(files, warnings);
        if (sharePacks) addSharedPacks(packsDir, modRoots, files, warnings);
        return new Result(files, warnings);
    }

    private static void readServerUi(Path dir, Map<String, byte[]> files, List<String> warnings) {
        try (var s = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                String rel = dir.relativize(p).toString().replace('\\', '/');
                if (rel.startsWith(Bundle.SHARED_PACKS + "/")) {
                    warnings.add("server-ui/" + rel + " 은(는) 배포하지 않습니다: " + Bundle.SHARED_PACKS + " 는 예약된 폴더 이름입니다");
                    continue;
                }
                if (rel.indexOf('/') < 0 && rel.toLowerCase().endsWith(".zip")) {
                    readZip(p, rel.substring(0, rel.length() - 4), files, warnings);
                    continue;
                }
                String why = Bundle.checkPath(rel);
                if (why != null) {
                    warnings.add("server-ui/" + rel + " 은(는) 배포하지 않습니다: " + why);
                    continue;
                }
                files.put(rel, Files.readAllBytes(p));
            }
        } catch (IOException | RuntimeException e) {
            warnings.add("server-ui 를 읽지 못했습니다: " + e);
        }
    }

    /** {@code server-ui/<이름>.zip}: 풀어서 {@code <이름>/…} 로 싣는다(클라이언트는 폴더 팩으로 받고, 바뀐 파일만 다시 받는다). */
    private static void readZip(Path zip, String name, Map<String, byte[]> files, List<String> warnings) {
        if (!UiRef.validName(name)) {
            warnings.add("server-ui/" + zip.getFileName() + " 은(는) 배포하지 않습니다: 팩 이름에는 영문/숫자/_/-/. 만 쓸 수 있습니다");
            return;
        }
        try (FileSystem fs = FileSystems.newFileSystem(zip, (ClassLoader) null)) {
            Path root = fs.getPath("/");
            if (!Files.isRegularFile(root.resolve(PackManifest.FILE))) {      // 폴더째 압축한 zip
                List<Path> top;
                try (var s = Files.list(root)) {
                    top = s.toList();
                }
                if (top.size() == 1 && Files.isRegularFile(top.get(0).resolve(PackManifest.FILE))) root = top.get(0);
            }
            if (!Files.isRegularFile(root.resolve(PackManifest.FILE))) {
                warnings.add("server-ui/" + zip.getFileName() + " 은(는) 배포하지 않습니다: manifest.json 이 없습니다");
                return;
            }
            Path r = root;
            try (var s = Files.walk(r)) {
                for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                    String rel = name + "/" + r.relativize(p).toString().replace('\\', '/');
                    if (Bundle.checkPath(rel) == null) files.put(rel, Files.readAllBytes(p));
                }
            }
        } catch (IOException | RuntimeException e) {
            warnings.add("server-ui/" + zip.getFileName() + " 을(를) 읽지 못했습니다: " + e.getMessage());
        }
    }

    /** {@code <폴더>/manifest.json} 이 있는데 형식이 틀린 팩은 통째로 뺀다(클라이언트가 팩으로 불러올 수 없다). */
    private static void dropBrokenPacks(Map<String, byte[]> files, List<String> warnings) {
        for (String path : new TreeSet<>(files.keySet())) {
            int slash = path.indexOf('/');
            if (slash < 0 || !path.substring(slash + 1).equals(PackManifest.FILE)) continue;
            String name = path.substring(0, slash);
            String why = null;
            if (!UiRef.validName(name)) {
                why = "팩 이름에는 영문/숫자/_/-/. 만 쓸 수 있습니다";
            } else {
                try {
                    PackManifest.parse(new String(files.get(path), StandardCharsets.UTF_8));
                } catch (RuntimeException e) {
                    why = e.getMessage();
                }
            }
            if (why == null) continue;
            files.keySet().removeIf(k -> k.startsWith(name + "/"));
            warnings.add("server-ui/" + name + " 팩은 배포하지 않습니다: " + why);
        }
    }

    private static void addSharedPacks(Path packsDir, List<UiPacks.ModRoot> modRoots, Map<String, byte[]> files, List<String> warnings) {
        List<String> problems = new ArrayList<>();
        List<UiPack> packs = UiPacks.discover(packsDir, modRoots, problems);
        try {
            for (String p : problems) warnings.add("ui pack: " + p);
            long total = 0;
            for (byte[] b : files.values()) total += b.length;
            for (UiPack pack : packs) {
                String prefix = Bundle.SHARED_PACKS + "/" + pack.ns() + "/" + pack.name() + "/";
                Map<String, byte[]> mine = new LinkedHashMap<>();
                long size = 0;
                String why = null;
                try {
                    for (String rel : pack.source().files(n -> true)) {
                        String path = prefix + rel;
                        if (Bundle.checkPath(path) != null) continue;     // 번들에 넣을 수 없는 형식: 그 파일만 뺀다
                        byte[] data = pack.source().read(rel, SyncLimits.MAX_FILE_BYTES);
                        if (data == null) continue;
                        mine.put(path, data);
                        size += data.length;
                    }
                } catch (IOException e) {
                    why = e.getMessage();
                }
                if (why == null && files.size() + mine.size() > SyncLimits.MAX_FILES) why = "번들 파일 수 상한(" + SyncLimits.MAX_FILES + "개)을 넘습니다";
                if (why == null && total + size > SyncLimits.MAX_BUNDLE_BYTES) {
                    why = "번들 크기 상한(" + SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024) + "MB)을 넘습니다";
                }
                if (why != null) {
                    warnings.add(pack.id() + " 팩은 배포하지 않습니다: " + why);
                    continue;
                }
                files.putAll(mine);
                total += size;
            }
        } finally {
            UiPacks.close(packs);
        }
    }

    /**
     * 발행을 받기 전에 목록만 보고 확인한다: 예약 폴더에는 쓸 수 없고, 받은 뒤의 번들이 상한을 넘으면 저장해도 배포할 수 없다.
     *
     * @param current 지금 번들의 파일들
     * @return 거절 사유(받아도 되면 null)
     */
    public static Msg checkPublish(Map<String, byte[]> current, BundleManifest incoming) {
        long total = 0;
        int count = current.size();
        for (byte[] b : current.values()) total += b.length;
        for (FileEntry f : incoming.files()) {
            if (f.path().equals(Bundle.SHARED_PACKS) || f.path().startsWith(Bundle.SHARED_PACKS + "/")) {
                return I18n.msg("better_uiux.sync.publish.reserved_folder", Bundle.SHARED_PACKS);
            }
            byte[] old = current.get(f.path());
            if (old == null) count++;
            else total -= old.length;
            total += f.size();
        }
        if (count > SyncLimits.MAX_FILES) return I18n.msg("better_uiux.sync.publish.over_file_limit", SyncLimits.MAX_FILES);
        if (total > SyncLimits.MAX_BUNDLE_BYTES) {
            return I18n.msg("better_uiux.sync.publish.over_size_limit", SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024));
        }
        return null;
    }
}
