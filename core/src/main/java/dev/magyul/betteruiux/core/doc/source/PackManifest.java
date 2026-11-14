package dev.magyul.betteruiux.core.doc.source;

import dev.magyul.betteruiux.core.script.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 팩의 {@code manifest.json}. 어떤 방식(모드/zip/폴더)으로 불러오든 이 파일을 먼저 읽어 구조를 판단한다.
 * <pre>{@code
 * {
 *   "format": 1,                              // 필수
 *   "name": "Test Pack", "version": "1.0.0", "description": "...",
 *   "entry": "index.uiml",                    // packs:<팩> 만 썼을 때 여는 화면(기본 index.uiml)
 *   "styles": ["assets/css/main.uicss"],      // 팩의 모든 화면에 가장 낮은 우선순위로 깔리는 시트
 *   "hud": ["hud/main.uiml"],                 // HUD 로 켤 화면
 *   "dependencies": ["packs:common"]          // 참조할 수 있는 다른 팩
 * }
 * }</pre>
 * 모르는 키는 무시한다. 치명적이지 않은 문제는 {@link #warnings} 에 모은다.
 */
public record PackManifest(String name, String version, String description, String entry, List<String> styles, List<String> hud,
                           List<String> dependencies, List<String> warnings) {
    public static final int FORMAT = 1;
    public static final String FILE = "manifest.json", DEFAULT_ENTRY = "index.uiml";
    private static final int MAX_LIST = 64;

    /** @throws IllegalArgumentException JSON 이 아니거나 {@code format} 이 맞지 않을 때(이 팩은 불러오지 않는다) */
    public static PackManifest parse(String json) {
        if (!(Json.parse(json) instanceof Map<?, ?> m)) throw new IllegalArgumentException("manifest.json 은 객체여야 합니다");
        if (!(m.get("format") instanceof Double f) || f != FORMAT) {
            throw new IllegalArgumentException("지원하지 않는 format: " + m.get("format") + " (지원: " + FORMAT + ")");
        }
        List<String> warnings = new ArrayList<>();
        String entry = PackSource.normalize("", str(m, "entry", DEFAULT_ENTRY, warnings));
        if (entry == null) {
            warnings.add("entry 경로가 올바르지 않아 " + DEFAULT_ENTRY + " 를 씁니다");
            entry = DEFAULT_ENTRY;
        } else if (!entry.endsWith(".uiml")) {
            entry += ".uiml";
        }
        List<String> deps = new ArrayList<>();
        for (String d : list(m, "dependencies", warnings)) {
            UiRef r = UiRef.parse(d);
            if (r == null || !r.path().isEmpty()) warnings.add("dependencies: '" + d + "' 는 <ns>:<팩> 형식이 아닙니다");
            else deps.add(r.packId());
        }
        return new PackManifest(str(m, "name", "", warnings), str(m, "version", "", warnings), str(m, "description", "", warnings), entry,
                paths(m, "styles", "", warnings), paths(m, "hud", ".uiml", warnings), List.copyOf(deps), List.copyOf(warnings));
    }

    private static String str(Map<?, ?> m, String key, String def, List<String> warnings) {
        Object v = m.get(key);
        if (v == null) return def;
        if (v instanceof String s) return s;
        warnings.add(key + ": 문자열이어야 합니다");
        return def;
    }

    private static List<String> list(Map<?, ?> m, String key, List<String> warnings) {
        Object v = m.get(key);
        if (v == null) return List.of();
        if (!(v instanceof List<?> l)) {
            warnings.add(key + ": 배열이어야 합니다");
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object o : l) {
            if (out.size() >= MAX_LIST) {
                warnings.add(key + ": 항목이 너무 많습니다(최대 " + MAX_LIST + ")");
                break;
            }
            if (o instanceof String s && !s.isBlank()) out.add(s.trim());
            else warnings.add(key + ": 문자열이 아닌 항목을 건너뜁니다");
        }
        return out;
    }

    private static List<String> paths(Map<?, ?> m, String key, String ext, List<String> warnings) {
        List<String> out = new ArrayList<>();
        for (String s : list(m, key, warnings)) {
            String p = PackSource.normalize("", s);
            if (p == null) warnings.add(key + ": '" + s + "' 는 올바른 경로가 아닙니다");
            else out.add(ext.isEmpty() || p.endsWith(ext) ? p : p + ext);
        }
        return List.copyOf(out);
    }
}
