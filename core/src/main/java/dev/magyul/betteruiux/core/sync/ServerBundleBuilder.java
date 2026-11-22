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
 *       최상위의 {@code <이름>.zip} 은 풀어서 {@code <이름>/…} 로 싣는다(같은 이름의 폴더가 있으면 폴더가 이기고 zip 은 경고와 함께 뺀다).
 *       형식·크기·상한·대소문자 중복에 걸리는 파일은 읽기 전에 그 파일만 경고와 함께 뺀다.</li>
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
        if (serverUi != null && Files.isDirectory(serverUi)) readServerUi(serverUi, new Acc(files, warnings));
        dropBrokenPacks(files, warnings);
        if (sharePacks) addSharedPacks(packsDir, modRoots, files, warnings);
        return new Result(files, warnings);
    }

    /**
     * {@code server-ui/} 에서 모은 것과 상한 셈. 파일마다 읽기 전에 형식·크기·개수·대소문자 중복을 보고, 걸리는 파일만 경고와 함께 뺀다
     * (파일 하나 때문에 번들 전체가 꺼지지 않게).
     */
    private static final class Acc {
        final Map<String, byte[]> files;
        final List<String> warnings;
        final java.util.Set<String> lower = new java.util.HashSet<>();
        long total;

        Acc(Map<String, byte[]> files, List<String> warnings) {
            this.files = files;
            this.warnings = warnings;
        }

        /** @param label 경고에 쓸 이름 @param size 디스크(또는 zip 머리)의 크기 */
        void add(String rel, String label, long size, IoOpener open) {
            String why = Bundle.checkPath(rel);
            if (why == null && size > SyncLimits.MAX_FILE_BYTES) {
                why = "파일 크기 상한(" + SyncLimits.MAX_FILE_BYTES / (1024 * 1024) + "MB)을 넘습니다";
            }
            if (why == null && lower.contains(rel.toLowerCase(java.util.Locale.ROOT))) {
                why = "대소문자만 다른 경로가 이미 있습니다(클라이언트 캐시에서 겹칩니다)";
            }
            if (why == null && files.size() >= SyncLimits.MAX_FILES) why = "번들 파일 수 상한(" + SyncLimits.MAX_FILES + "개)을 넘습니다";
            if (why == null && total + size > SyncLimits.MAX_BUNDLE_BYTES) {
                why = "번들 크기 상한(" + SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024) + "MB)을 넘습니다";
            }
            if (why == null) {
                try (java.io.InputStream in = open.open()) {
                    byte[] data = in.readNBytes(SyncLimits.MAX_FILE_BYTES + 1);   // 크기가 그 사이 바뀌었거나 zip 머리가 틀려도 상한까지만 읽는다
                    if (data.length > SyncLimits.MAX_FILE_BYTES) {
                        why = "파일 크기 상한(" + SyncLimits.MAX_FILE_BYTES / (1024 * 1024) + "MB)을 넘습니다";
                    } else if (total + data.length > SyncLimits.MAX_BUNDLE_BYTES) {
                        why = "번들 크기 상한(" + SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024) + "MB)을 넘습니다";
                    } else {
                        files.put(rel, data);
                        lower.add(rel.toLowerCase(java.util.Locale.ROOT));
                        total += data.length;
                        return;
                    }
                } catch (IOException | RuntimeException e) {
                    why = "읽지 못했습니다: " + e.getMessage();
                }
            }
            warnings.add(label + " 은(는) 배포하지 않습니다: " + why);
        }
    }

    @FunctionalInterface
    private interface IoOpener {
        java.io.InputStream open() throws IOException;
    }

    private static void readServerUi(Path dir, Acc acc) {
        List<Path> all;
        try (var s = Files.walk(dir)) {
            all = new ArrayList<>(s.filter(Files::isRegularFile).toList());
        } catch (IOException | RuntimeException e) {
            acc.warnings.add("server-ui 를 읽지 못했습니다: " + e);
            return;
        }
        // 경로 순으로 걷는다: 대소문자 중복·상한에 걸릴 때 어느 파일이 남는지가 실행마다 같다
        all.sort(java.util.Comparator.comparing(p -> dir.relativize(p).toString().replace('\\', '/')));
        List<Path> zips = new ArrayList<>();
        for (Path p : all) {
            String rel = dir.relativize(p).toString().replace('\\', '/');
            if (rel.startsWith(Bundle.SHARED_PACKS + "/")) {
                acc.warnings.add("server-ui/" + rel + " 은(는) 배포하지 않습니다: " + Bundle.SHARED_PACKS + " 는 예약된 폴더 이름입니다");
                continue;
            }
            if (rel.indexOf('/') < 0 && rel.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
                zips.add(p);                                                       // 폴더를 먼저 싣는다: 같은 이름이면 폴더가 이긴다(로컬 팩과 같다)
                continue;
            }
            long size;
            try {
                size = Files.size(p);
            } catch (IOException e) {
                acc.warnings.add("server-ui/" + rel + " 을(를) 읽지 못했습니다: " + e.getMessage());
                continue;
            }
            acc.add(rel, "server-ui/" + rel, size, () -> Files.newInputStream(p));
        }
        for (Path p : zips) {
            String fn = p.getFileName().toString();
            String name = fn.substring(0, fn.length() - 4);
            if (Files.isDirectory(dir.resolve(name))) {
                acc.warnings.add("server-ui/" + fn + " 은(는) 배포하지 않습니다: 같은 이름의 폴더 server-ui/" + name + "/ 를 씁니다");
                continue;
            }
            readZip(p, name, acc);
        }
    }

    /** {@code server-ui/<이름>.zip}: 풀어서 {@code <이름>/…} 로 싣는다(클라이언트는 폴더 팩으로 받고, 바뀐 파일만 다시 받는다). */
    private static void readZip(Path zip, String name, Acc acc) {
        List<String> warnings = acc.warnings;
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
            List<Path> entries;
            try (var s = Files.walk(r)) {
                entries = new ArrayList<>(s.filter(Files::isRegularFile).toList());
            }
            entries.sort(java.util.Comparator.comparing(p -> r.relativize(p).toString()));
            for (Path p : entries) {
                String inner = r.relativize(p).toString().replace('\\', '/');
                long size;
                try {
                    size = Files.size(p);                                           // zip 머리의 크기: 틀려도 읽기는 상한까지만 한다
                } catch (IOException e) {
                    size = 0;
                }
                acc.add(name + "/" + inner, "server-ui/" + zip.getFileName() + "!" + inner, size, () -> Files.newInputStream(p));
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
            String why = brokenPack(name, files.get(path));
            if (why == null) continue;
            files.keySet().removeIf(k -> k.startsWith(name + "/"));
            warnings.add("server-ui/" + name + " 팩은 배포하지 않습니다: " + why);
        }
    }

    /** @return 이 팩({@code <name>/manifest.json} 의 내용)을 배포할 수 없는 이유(괜찮으면 null) */
    private static String brokenPack(String name, byte[] manifest) {
        if (!UiRef.validName(name)) return "팩 이름에는 영문/숫자/_/-/. 만 쓸 수 있습니다";
        try {
            PackManifest.parse(new String(manifest, StandardCharsets.UTF_8));
            return null;
        } catch (RuntimeException e) {
            return String.valueOf(e.getMessage());
        }
    }

    /**
     * 발행한 파일을 저장하기 전에, 그 파일이 들어가는 팩의 {@code manifest.json} 이 올바른지 본다({@link #build} 가 시작할 때 빼는 것과 같은 검사).
     * 깨진 manifest 의 팩이 저장되고 다음 재시작까지 배포되지 않게 한다.
     *
     * @param current  지금 번들의 파일들
     * @param incoming 발행한 파일들
     * @return 거절 사유(저장해도 되면 null)
     */
    public static Msg checkPublishedPacks(Map<String, byte[]> current, Map<String, byte[]> incoming) {
        for (String name : new TreeSet<>(incoming.keySet().stream().filter(k -> k.indexOf('/') > 0).map(k -> k.substring(0, k.indexOf('/'))).toList())) {
            String mf = name + "/" + PackManifest.FILE;
            byte[] manifest = incoming.containsKey(mf) ? incoming.get(mf) : current.get(mf);
            if (manifest == null) continue;                                    // 팩이 아닌 하위 폴더
            String why = brokenPack(name, manifest);
            if (why != null) return I18n.msg("better_uiux.sync.publish.broken_pack", name, why);
        }
        return null;
    }

    private static void addSharedPacks(Path packsDir, List<UiPacks.ModRoot> modRoots, Map<String, byte[]> files, List<String> warnings) {
        List<String> problems = new ArrayList<>();
        List<UiPack> packs = UiPacks.discover(packsDir, modRoots, problems);
        try {
            for (String p : problems) warnings.add("ui pack: " + p);
            long total = 0;
            for (byte[] b : files.values()) total += b.length;
            java.util.Set<String> lower = new java.util.HashSet<>();
            for (String k : files.keySet()) lower.add(k.toLowerCase(java.util.Locale.ROOT));
            for (UiPack pack : packs) {
                String prefix = Bundle.SHARED_PACKS + "/" + pack.ns() + "/" + pack.name() + "/";
                Map<String, byte[]> mine = new LinkedHashMap<>();
                java.util.Set<String> mineLower = new java.util.HashSet<>();
                long size = 0;
                String why = null;
                try {
                    for (String rel : pack.source().files(n -> true)) {
                        String path = prefix + rel;
                        if (Bundle.checkPath(path) != null) continue;     // 번들에 넣을 수 없는 형식: 그 파일만 뺀다
                        byte[] data = pack.source().read(rel, SyncLimits.MAX_FILE_BYTES);
                        if (data == null) continue;
                        String low = path.toLowerCase(java.util.Locale.ROOT);
                        if (lower.contains(low) || !mineLower.add(low)) {
                            why = "대소문자만 다른 경로가 있습니다: " + rel;          // 클라이언트 캐시에서 겹친다
                            break;
                        }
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
                lower.addAll(mineLower);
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
