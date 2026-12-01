package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;
import dev.magyul.betteruiux.core.media.MediaFormats;

import dev.magyul.betteruiux.core.sync.SyncMessage.BundleChunk;
import dev.magyul.betteruiux.core.sync.SyncMessage.BundleManifest;
import dev.magyul.betteruiux.core.sync.SyncMessage.FileEntry;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * UI 번들(서버가 클라이언트에게 배포하는 파일 묶음)의 매니페스트 만들기/검증, 경로 검사, 조각 나누기.
 * 마인크래프트와 무관한 순수 Java 라 서버와 클라이언트가 같은 규칙을 쓰고, 단위 테스트가 된다.
 */
public final class Bundle {
    private Bundle() {}

    /** 번들에 넣을 수 있는 파일 형식: UI 파일, 이미지, 영상·소리({@link MediaFormats} 와 같은 표). */
    public static final Set<String> ALLOWED_EXTENSIONS = allowed();

    private static Set<String> allowed() {
        // fsh·glsl: 팩 GLSL 셰이더(F10f). 서버는 애드온으로 검사한 것만 싣고(ShaderBundleFilter), 클라이언트는 그리기 전에 다시 검사한다
        Set<String> s = new HashSet<>(List.of("uiml", "uicss", "uijs", "png", "jpg", "jpeg", "gif", "fsh", "glsl"));
        s.addAll(MediaFormats.VIDEO);
        s.addAll(MediaFormats.AUDIO);
        return Set.copyOf(s);
    }

    /** UI 팩의 manifest. json 은 이 이름의 파일만 번들에 넣을 수 있다. */
    public static final String PACK_MANIFEST = "manifest.json";

    /**
     * 서버의 {@code uiuxpacks/} · 모드 팩이 번들 안에서 놓이는 예약 폴더: {@code _packs/<ns>/<팩>/…}(원래 id {@code <ns>:<팩>} 으로 배포된다).
     * 클라이언트는 이미 가진 팩의 파일을 받지 않는다.
     */
    public static final String SHARED_PACKS = "_packs";

    /** {@code _packs/<ns>/<팩>/…} 경로가 가리키는 팩 id({@code <ns>:<팩>}). 그 아래의 경로가 아니면 null. */
    public static String sharedPackId(String path) {
        if (!path.startsWith(SHARED_PACKS + "/")) return null;
        String[] seg = path.split("/", 4);
        return seg.length < 4 ? null : seg[1] + ":" + seg[2];
    }

    // ---- 경로 ----

    /** 번들 안의 상대 경로 검사. @return 거부 사유(올바르면 null) */
    public static String checkPath(String path) {
        Msg why = checkPathMsg(path);
        return why == null ? null : why.text();
    }

    /** {@link #checkPath} 와 같지만 사유를 번역 전의 모양으로 돌려준다(다른 언어를 쓰는 상대에게 보낼 때). */
    public static Msg checkPathMsg(String path) {
        if (path == null || path.isEmpty()) return I18n.msg("better_uiux.sync.path.empty");
        if (path.length() > SyncLimits.MAX_PATH) return I18n.msg("better_uiux.sync.path.too_long");
        if (path.startsWith("/") || path.contains("\\") || path.contains(":")) return I18n.msg("better_uiux.sync.path.bad_char", path);
        String[] segments = path.split("/", -1);
        for (String s : segments) {
            if (s.isEmpty() || s.equals(".") || s.equals("..")) return I18n.msg("better_uiux.sync.path.bad", path);
            if (!s.matches("[A-Za-z0-9_.\\- ]+")) return I18n.msg("better_uiux.sync.path.bad_char", path);
            if (s.endsWith(".") || s.endsWith(" ")) return I18n.msg("better_uiux.sync.path.bad", path);
            if (windowsDevice(s)) return I18n.msg("better_uiux.sync.path.reserved_name", path);
        }
        String last = segments[segments.length - 1];
        int dot = last.lastIndexOf('.');
        String ext = dot < 0 ? "" : last.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext) && !last.equals(PACK_MANIFEST) && !isLangFile(segments)) return I18n.msg("better_uiux.sync.path.bad_type", path);
        return null;
    }

    /**
     * Windows 의 예약 장치 이름인가({@code CON}, {@code PRN}, {@code AUX}, {@code NUL}, {@code COM1}~{@code COM9}, {@code LPT1}~{@code LPT9}).
     * 대소문자를 가리지 않고, 확장자가 붙어도({@code nul.png}, {@code con.tar.gz}) 이름 끝의 공백·점을 떼고 본다: Windows 는 그런 이름을 장치로 열어
     * 클라이언트 캐시에 저장하지 못한다(그러면 {@code bundle.hash} 를 못 써서 접속할 때마다 번들을 다시 받는다).
     */
    static boolean windowsDevice(String segment) {
        int dot = segment.indexOf('.');
        String base = dot < 0 ? segment : segment.substring(0, dot);
        int end = base.length();
        while (end > 0 && (base.charAt(end - 1) == ' ' || base.charAt(end - 1) == '.')) end--;
        base = base.substring(0, end).toUpperCase(Locale.ROOT);
        return switch (base.length()) {
            case 3 -> base.equals("CON") || base.equals("PRN") || base.equals("AUX") || base.equals("NUL");
            case 4 -> (base.startsWith("COM") || base.startsWith("LPT")) && base.charAt(3) >= '1' && base.charAt(3) <= '9';
            default -> false;
        };
    }

    /** 언어 파일인가: {@code lang} 폴더 바로 아래의 {@code <언어>.json}({@code lang/ko_kr.json}, {@code <팩>/lang/en_us.json} ...). */
    private static boolean isLangFile(String[] segments) {
        if (segments.length < 2 || !segments[segments.length - 2].equals("lang")) return false;
        String last = segments[segments.length - 1];
        return last.endsWith(".json") && dev.magyul.betteruiux.core.i18n.LangTable.validLocale(last.substring(0, last.length() - 5));
    }

    // ---- 해시 ----

    public static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 번들 해시: 경로 순으로 정렬한 "경로\0sha256(hex)\0크기\n" 의 SHA-256. 내용이 같으면 서버/클라이언트가 같은 값을 얻는다. */
    public static String bundleHash(List<FileEntry> files) {
        Map<String, FileEntry> sorted = new TreeMap<>();
        for (FileEntry f : files) sorted.put(f.path(), f);
        StringBuilder sb = new StringBuilder();
        for (FileEntry f : sorted.values()) {
            sb.append(f.path()).append('\0').append(HexFormat.of().formatHex(f.sha256())).append('\0').append(f.size()).append('\n');
        }
        return HexFormat.of().formatHex(sha256(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    // ---- 매니페스트 ----

    /** 파일 내용들로 매니페스트를 만든다(서버). 검사에 걸리면 {@link SyncException}. */
    public static BundleManifest manifestOf(Map<String, byte[]> files) throws SyncException {
        List<FileEntry> entries = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : new TreeMap<>(files).entrySet()) {
            entries.add(new FileEntry(e.getKey(), sha256(e.getValue()), e.getValue().length));
        }
        BundleManifest m = new BundleManifest(bundleHash(entries), entries);
        validate(m);
        return m;
    }

    /** 받은 매니페스트를 검증한다(클라이언트): 경로, 크기 상한, 파일 수, 중복, 선언한 번들 해시가 실제 내용과 같은지. */
    public static void validate(BundleManifest m) throws SyncException {
        if (m.files().size() > SyncLimits.MAX_FILES) throw new SyncException(I18n.msg("better_uiux.sync.bundle.too_many_files", m.files().size()));
        Set<String> seen = new HashSet<>();
        long total = 0;
        for (FileEntry f : m.files()) {
            String why = checkPath(f.path());
            if (why != null) throw new SyncException(why);
            if (!seen.add(f.path().toLowerCase(Locale.ROOT))) throw new SyncException(I18n.msg("better_uiux.sync.bundle.duplicate_path", f.path()));
            if (f.sha256().length != 32) throw new SyncException(I18n.msg("better_uiux.sync.bundle.bad_hash_length", f.path()));
            if (f.size() < 0 || f.size() > SyncLimits.MAX_FILE_BYTES) throw new SyncException(I18n.msg("better_uiux.sync.bundle.file_too_large", f.path(), f.size()));
            total += f.size();
            if (total > SyncLimits.MAX_BUNDLE_BYTES) throw new SyncException(I18n.msg("better_uiux.sync.bundle.too_large", total));
        }
        if (!bundleHash(m.files()).equals(m.hash())) throw new SyncException(I18n.msg("better_uiux.sync.bundle.hash_mismatch"));
    }

    /**
     * 캐시에 이미 있는 파일(경로 → sha256)을 빼고 받아야 할 경로만 고른다.
     * @param cached 캐시의 현재 상태(없는 파일은 키 없음)
     */
    public static List<String> missing(BundleManifest m, Map<String, byte[]> cached) {
        List<String> need = new ArrayList<>();
        for (FileEntry f : m.files()) {
            byte[] have = cached.get(f.path());
            if (have == null || !Arrays.equals(have, f.sha256())) need.add(f.path());
        }
        return need;
    }

    // ---- 조각 ----

    public static int chunkCount(long size) { return (int) Math.max(1, (size + SyncLimits.CHUNK - 1) / SyncLimits.CHUNK); }

    /** 파일을 조각으로 나눈다(서버). */
    public static List<BundleChunk> chunks(String path, byte[] data) {
        int total = chunkCount(data.length);
        List<BundleChunk> out = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            int from = i * SyncLimits.CHUNK, to = Math.min(data.length, from + SyncLimits.CHUNK);
            out.add(new BundleChunk(path, i, total, Arrays.copyOfRange(data, from, to)));
        }
        return out;
    }
}
