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
 *       최상위의 {@code <이름>.zip} 은 풀어서 {@code <이름>/…} 로 싣는다(같은 이름의 폴더가 올바른 팩이면 폴더가 이기고 zip 은 경고와 함께 뺀다.
 *       팩이 아닌 폴더나 manifest 가 깨진 폴더면 로컬 팩처럼 zip 이 이기고 그 폴더의 파일을 뺀다. 단 zip 이 팩으로 실릴 때만: 아니면 폴더를 그대로 둔다).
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
     * (파일 하나 때문에 번들 전체가 꺼지지 않게). 단, 팩의 {@code manifest.json} 을 싣지 못하면(상한·읽기 실패·형식 틀림) 그 팩은 통째로 뺀다:
     * manifest 없는 반쪽 팩이 평면 하위 폴더로 배포되지 않게. 그래서 {@code manifest.json} 을 팩의 다른 파일보다 먼저 넣어야 한다({@link #ORDER}).
     */
    static final class Acc {
        final Map<String, byte[]> files;
        final List<String> warnings;
        final java.util.Set<String> lower = new java.util.HashSet<>();
        /** manifest.json 을 싣지 못한 팩 이름(정확히 그 이름): 나머지 파일도 싣지 않는다(경고는 manifest 때 한 번) */
        final java.util.Set<String> deadPacks = new java.util.HashSet<>();
        long total;

        Acc(Map<String, byte[]> files, List<String> warnings) {
            this.files = files;
            this.warnings = warnings;
        }

        /** @param label 경고에 쓸 이름 @param size 디스크(또는 zip 머리)의 크기 */
        void add(String rel, String label, long size, IoOpener open) {
            String pack = rel.indexOf('/') > 0 ? rel.substring(0, rel.indexOf('/')) : null;
            if (pack != null && deadPacks.contains(pack)) return;
            boolean manifest = isPackManifest(rel);
            String why = Bundle.checkPath(rel);
            if (why == null && size > SyncLimits.MAX_FILE_BYTES) {
                why = "over the file size limit (" + SyncLimits.MAX_FILE_BYTES / (1024 * 1024) + " MB)";
            }
            if (why == null && lower.contains(rel.toLowerCase(java.util.Locale.ROOT))) {
                why = "a path differing only in case already exists (it would clash in the client cache)";
            }
            if (why == null && files.size() >= SyncLimits.MAX_FILES) why = "over the bundle file count limit (" + SyncLimits.MAX_FILES + ")";
            if (why == null && total + size > SyncLimits.MAX_BUNDLE_BYTES) {
                why = "over the bundle size limit (" + SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024) + " MB)";
            }
            if (why == null) {
                try (java.io.InputStream in = open.open()) {
                    byte[] data = in.readNBytes(SyncLimits.MAX_FILE_BYTES + 1);   // 크기가 그 사이 바뀌었거나 zip 머리가 틀려도 상한까지만 읽는다
                    if (data.length > SyncLimits.MAX_FILE_BYTES) {
                        why = "over the file size limit (" + SyncLimits.MAX_FILE_BYTES / (1024 * 1024) + " MB)";
                    } else if (total + data.length > SyncLimits.MAX_BUNDLE_BYTES) {
                        why = "over the bundle size limit (" + SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024) + " MB)";
                    } else if (manifest && (why = brokenPack(pack, data)) != null) {
                        deadPacks.add(pack);                                         // 깨진 manifest: 팩의 나머지 파일이 자리를 먹지 않게 바로 뺀다
                        warnings.add("server-ui/" + pack + " pack is not served: " + why);
                        return;
                    } else {
                        files.put(rel, data);
                        lower.add(rel.toLowerCase(java.util.Locale.ROOT));
                        total += data.length;
                        return;
                    }
                } catch (IOException | RuntimeException e) {
                    why = "could not read: " + e.getMessage();
                }
            }
            warnings.add(label + " is not served: " + why);
            if (manifest) {
                deadPacks.add(pack);
                warnings.add("server-ui/" + pack + " pack is not served: its manifest.json could not be included");
            }
        }

        /** {@code <name>/…}(대소문자 무시)의 파일을 모두 뺀다. @return 뺀 파일들({@link #restore} 로 되돌릴 수 있다) */
        Map<String, byte[]> removePack(String name) {
            String low = name.toLowerCase(java.util.Locale.ROOT) + "/";
            Map<String, byte[]> removed = new LinkedHashMap<>();
            for (var it = files.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                String k = e.getKey().toLowerCase(java.util.Locale.ROOT);
                if (!k.startsWith(low)) continue;
                it.remove();
                lower.remove(k);
                total -= e.getValue().length;
                removed.put(e.getKey(), e.getValue());
            }
            deadPacks.removeIf(d -> d.equalsIgnoreCase(name));
            return removed;
        }

        /** {@link #removePack} 로 뺀 파일을 되돌린다(그 사이 같은 자리에 아무것도 싣지 않았을 때만 쓴다). */
        void restore(Map<String, byte[]> removed) {
            for (var e : removed.entrySet()) {
                files.put(e.getKey(), e.getValue());
                lower.add(e.getKey().toLowerCase(java.util.Locale.ROOT));
                total += e.getValue().length;
            }
        }

        /** @return 실린 {@code <name>/manifest.json}(대소문자 무시)이 있는 팩 폴더 이름(없으면 null). 실린 manifest 는 이미 형식 검사를 통과했다 */
        String loadedPack(String name) {
            for (String k : files.keySet()) {
                if (isPackManifest(k) && k.substring(0, k.indexOf('/')).equalsIgnoreCase(name)) return k.substring(0, k.indexOf('/'));
            }
            return null;
        }
    }

    /** {@code <팩>/manifest.json} 인지(팩 바로 아래). */
    static boolean isPackManifest(String rel) {
        int slash = rel.indexOf('/');
        return slash > 0 && rel.substring(slash + 1).equals(PackManifest.FILE);
    }

    /** 걷는 순서: 팩의 manifest.json 이 먼저(팩을 실을지 먼저 정하고 상한에서도 앞선다), 그다음 경로 순(실행마다 같은 결과). */
    static final java.util.Comparator<String> ORDER =
            java.util.Comparator.comparing((String rel) -> !isPackManifest(rel)).thenComparing(java.util.Comparator.naturalOrder());

    @FunctionalInterface
    interface IoOpener {
        java.io.InputStream open() throws IOException;
    }

    private static void readServerUi(Path dir, Acc acc) {
        List<Path> all;
        try (var s = Files.walk(dir)) {
            all = new ArrayList<>(s.filter(Files::isRegularFile).toList());
        } catch (IOException | RuntimeException e) {
            acc.warnings.add("could not read server-ui: " + e);
            return;
        }
        // 정해진 순서로 걷는다: 대소문자 중복·상한에 걸릴 때 어느 파일이 남는지가 실행마다 같다
        all.sort(java.util.Comparator.comparing((Path p) -> dir.relativize(p).toString().replace('\\', '/'), ORDER));
        List<Path> zips = new ArrayList<>();
        for (Path p : all) {
            String rel = dir.relativize(p).toString().replace('\\', '/');
            if (rel.toLowerCase(java.util.Locale.ROOT).startsWith(Bundle.SHARED_PACKS + "/")) {
                acc.warnings.add("server-ui/" + rel + " is not served: " + Bundle.SHARED_PACKS + " is a reserved folder name");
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
                acc.warnings.add("server-ui/" + rel + " could not be read: " + e.getMessage());
                continue;
            }
            acc.add(rel, "server-ui/" + rel, size, () -> Files.newInputStream(p));
        }
        for (Path p : zips) {
            String fn = p.getFileName().toString();
            String name = fn.substring(0, fn.length() - 4);
            if (name.equalsIgnoreCase(Bundle.SHARED_PACKS)) {                   // 풀면 예약 폴더 _packs/ 로 들어간다
                acc.warnings.add("server-ui/" + fn + " is not served: " + Bundle.SHARED_PACKS + " is a reserved folder name");
                continue;
            }
            // 로컬 팩과 같게: 같은 이름(대소문자 무시)의 폴더가 올바른 팩(manifest.json 이 실렸다)일 때만 폴더가 이긴다.
            // 팩이 아니거나 manifest 가 깨진 폴더면 zip 이 이기고, 폴더의 파일은 zip 팩에 섞이지 않게 뺀다(재시작해도 같은 결과)
            String folder = acc.loadedPack(name);
            if (folder != null) {
                acc.warnings.add("server-ui/" + fn + " is not served: the pack folder server-ui/" + folder + "/ of the same name is used");
                continue;
            }
            // 폴더의 파일은 잠시 빼고 zip 을 읽는다. zip 이 팩으로 실리지 않으면(manifest 없음, 이름 틀림, 깨진 zip, manifest 가 상한·형식에 걸림)
            // 폴더를 되돌린다: 평면 화면이 쓰는 그림 폴더 옆의 그냥 압축 파일 때문에 폴더가 사라지면 안 된다.
            // zip 의 manifest.json 이 맨 먼저 실리므로, 그게 안 실렸으면 zip 의 다른 파일도 실리지 않았다
            Map<String, byte[]> removed = acc.removePack(name);
            readZip(p, name, acc);
            if (!acc.files.containsKey(name + "/" + PackManifest.FILE)) {
                acc.restore(removed);
            } else if (!removed.isEmpty()) {
                acc.warnings.add("server-ui/" + name + "/: " + removed.size() + " files are not served: it is not a valid pack, so server-ui/" + fn + " of the same name is used");
            }
        }
    }

    /** {@code server-ui/<이름>.zip}: 풀어서 {@code <이름>/…} 로 싣는다(클라이언트는 폴더 팩으로 받고, 바뀐 파일만 다시 받는다). */
    private static void readZip(Path zip, String name, Acc acc) {
        List<String> warnings = acc.warnings;
        if (!UiRef.validName(name)) {
            warnings.add("server-ui/" + zip.getFileName() + " is not served: pack names may only use letters, digits, _, -, .");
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
                warnings.add("server-ui/" + zip.getFileName() + " is not served: it has no manifest.json");
                return;
            }
            Path r = root;
            List<Path> entries;
            try (var s = Files.walk(r)) {
                entries = new ArrayList<>(s.filter(Files::isRegularFile).toList());
            }
            entries.sort(java.util.Comparator.comparing((Path p) -> name + "/" + r.relativize(p).toString().replace('\\', '/'), ORDER));   // manifest.json 이 먼저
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
            warnings.add("server-ui/" + zip.getFileName() + " could not be read: " + e.getMessage());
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
            warnings.add("server-ui/" + name + " pack is not served: " + why);
        }
    }

    /** @return 이 팩({@code <name>/manifest.json} 의 내용)을 배포할 수 없는 이유(괜찮으면 null) */
    private static String brokenPack(String name, byte[] manifest) {
        if (!UiRef.validName(name)) return "pack names may only use letters, digits, _, -, .";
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
        Msg dup = caseDuplicate(current.keySet(), incoming.keySet());         // 목록 확인 뒤 다른 발행이 번들을 바꿨을 수 있다: 저장 전에 다시 본다
        if (dup != null) return dup;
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
                            why = "a path differing only in case exists: " + rel;          // 클라이언트 캐시에서 겹친다
                            break;
                        }
                        mine.put(path, data);
                        size += data.length;
                    }
                } catch (IOException e) {
                    why = e.getMessage();
                }
                if (why == null && files.size() + mine.size() > SyncLimits.MAX_FILES) why = "over the bundle file count limit (" + SyncLimits.MAX_FILES + ")";
                if (why == null && total + size > SyncLimits.MAX_BUNDLE_BYTES) {
                    why = "over the bundle size limit (" + SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024) + " MB)";
                }
                if (why != null) {
                    warnings.add(pack.id() + " pack is not served: " + why);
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
     * 발행을 받기 전에 목록만 보고 확인한다: 예약 폴더에는 쓸 수 없고, 받은 뒤의 번들이 상한을 넘거나 대소문자만 다른 경로가 생기면 저장해도 배포할 수 없다.
     *
     * @param current 지금 번들의 파일들
     * @return 거절 사유(받아도 되면 null)
     */
    public static Msg checkPublish(Map<String, byte[]> current, BundleManifest incoming) {
        long total = 0;
        int count = current.size();
        for (byte[] b : current.values()) total += b.length;
        for (FileEntry f : incoming.files()) {
            String low = f.path().toLowerCase(java.util.Locale.ROOT);
            if (low.equals(Bundle.SHARED_PACKS) || low.startsWith(Bundle.SHARED_PACKS + "/")) {
                return I18n.msg("better_uiux.sync.publish.reserved_folder", Bundle.SHARED_PACKS);
            }
            byte[] old = current.get(f.path());
            if (old == null) count++;
            else total -= old.length;
            total += f.size();
        }
        Msg dup = caseDuplicate(current.keySet(), incoming.files().stream().map(FileEntry::path).toList());
        if (dup != null) return dup;
        if (count > SyncLimits.MAX_FILES) return I18n.msg("better_uiux.sync.publish.over_file_limit", SyncLimits.MAX_FILES);
        if (total > SyncLimits.MAX_BUNDLE_BYTES) {
            return I18n.msg("better_uiux.sync.publish.over_size_limit", SyncLimits.MAX_BUNDLE_BYTES / (1024 * 1024));
        }
        return null;
    }

    /**
     * 발행할 파일이 지금 번들(또는 같이 발행하는 파일)과 대소문자만 다른지 본다. 그대로 저장하면 Linux 에서는 저장한 뒤 번들 검사에서 걸려 실패로 끝나고,
     * Windows 에서는 있던 파일을 새 이름으로 덮어쓴다.
     */
    static Msg caseDuplicate(java.util.Collection<String> current, java.util.Collection<String> incoming) {
        Map<String, String> byLower = new java.util.HashMap<>();
        for (String k : current) byLower.put(k.toLowerCase(java.util.Locale.ROOT), k);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String p : incoming) {
            String low = p.toLowerCase(java.util.Locale.ROOT);
            String old = byLower.get(low);
            if (old != null && !old.equals(p)) return I18n.msg("better_uiux.sync.publish.case_duplicate", p, old);
            if (!seen.add(low)) return I18n.msg("better_uiux.sync.publish.case_duplicate", p, p);
            byLower.putIfAbsent(low, p);
        }
        return null;
    }

    /**
     * 발행할 파일이 {@code server-ui/<이름>.zip} 과 같은 이름(대소문자 무시)의 폴더에 들어가는데, 지금 그 이름을 zip 이 차지하고 있는지 본다.
     * 그러면 지금 번들에는 zip 의 파일과 섞여 배포되지만, 재시작하면 폴더나 zip 한쪽만 남아 발행한 사람이 모르게 파일이 사라진다.
     * 그래서 받지 않는다(zip 을 지우거나 이름을 바꾸게). 폴더가 이미 올바른 팩으로 이기고 있으면(zip 은 시작할 때 빠졌다) 받는다:
     * 지금 번들도 재시작한 뒤의 번들도 폴더의 파일이다(manifest 를 깨뜨리는 발행은 {@link #checkPublishedPacks} 가 거절한다).
     *
     * @param serverUi {@code config/better-uiux/server-ui}
     * @param current  지금 번들의 파일들
     * @return 거절 사유(받아도 되면 null)
     */
    public static Msg checkPublishZips(Path serverUi, Map<String, byte[]> current, java.util.Collection<String> paths) {
        if (serverUi == null || !Files.isDirectory(serverUi)) return null;
        java.util.Set<String> zips = new java.util.HashSet<>();
        Map<String, Path> folders = new java.util.HashMap<>();
        try (var s = Files.list(serverUi)) {
            for (Path p : s.toList()) {
                String fn = p.getFileName().toString();
                if (fn.toLowerCase(java.util.Locale.ROOT).endsWith(".zip") && Files.isRegularFile(p)) {
                    zips.add(fn.substring(0, fn.length() - 4).toLowerCase(java.util.Locale.ROOT));
                } else if (Files.isDirectory(p)) {
                    folders.put(fn.toLowerCase(java.util.Locale.ROOT), p);
                }
            }
        } catch (IOException e) {
            return null;                                                       // 목록을 못 읽으면 저장할 때 다시 걸린다
        }
        for (String p : paths) {
            int slash = p.indexOf('/');
            if (slash <= 0) continue;
            String low = p.substring(0, slash).toLowerCase(java.util.Locale.ROOT);
            // zip 이 팩으로 실리지 않았으면(manifest 없음·이름 틀림·깨진 zip) 그 이름은 폴더 것이다: 지금도 재시작한 뒤에도 폴더의 파일만 간다
            if (!zips.contains(low) || !packLoaded(low, current) || folderWins(folders.get(low), current)) continue;
            return I18n.msg("better_uiux.sync.publish.zip_exists", p.substring(0, slash), p.substring(0, slash) + ".zip");
        }
        return null;
    }

    /** 지금 번들에 {@code <low>/manifest.json}(대소문자 무시)이 있는지: 그 이름으로 팩(폴더나 zip)이 실렸다. */
    private static boolean packLoaded(String low, Map<String, byte[]> current) {
        String key = low + "/" + PackManifest.FILE;
        for (String k : current.keySet()) if (k.toLowerCase(java.util.Locale.ROOT).equals(key)) return true;
        return false;
    }

    /** 폴더의 {@code manifest.json} 이 올바르고 지금 번들의 그 팩 manifest 가 바로 그 파일이면 폴더가 zip 을 이기고 있다. */
    private static boolean folderWins(Path folder, Map<String, byte[]> current) {
        if (folder == null) return false;
        Path mf = folder.resolve(PackManifest.FILE);
        try {
            if (!Files.isRegularFile(mf) || Files.size(mf) > SyncLimits.MAX_FILE_BYTES) return false;
            String name = folder.getFileName().toString();
            byte[] disk = Files.readAllBytes(mf);                              // 크기를 위에서 확인했다
            return brokenPack(name, disk) == null && java.util.Arrays.equals(disk, current.get(name + "/" + PackManifest.FILE));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
