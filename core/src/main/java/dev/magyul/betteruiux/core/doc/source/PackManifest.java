package dev.magyul.betteruiux.core.doc.source;

import dev.magyul.betteruiux.core.i18n.I18n;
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
 *   "dependencies": ["packs:common"],         // 참조할 수 있는 다른 팩
 *   "replaces": {"minecraft:title": "title.uiml"},   // 바닐라(또는 모드) 화면 id → 대신 보여 줄 화면. 사용자가 켠 팩만 적용된다
 *   "foreignWidgets": "overlay"               // 대체한 화면에 다른 모드가 붙인 위젯: overlay(기본) | vanilla | hide
 * }
 * }</pre>
 * 모르는 키는 무시한다. 치명적이지 않은 문제는 {@link #warnings} 에 모은다.
 */
public record PackManifest(String name, String version, String description, String entry, List<String> styles, List<String> hud,
                           List<String> dependencies, Map<String, String> replaces, String foreignWidgets, List<String> warnings) {
    /** 대체할 화면 id 규칙: {@code 이름공간:이름[/이름...]} 또는 {@code class:<클래스 이름>}. */
    public static final java.util.regex.Pattern SCREEN_ID = java.util.regex.Pattern.compile(
            "[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,96}|class:[A-Za-z_$][A-Za-z0-9_$.]{0,255}");
    /** {@code foreignWidgets} 값. */
    public static final List<String> FOREIGN_POLICIES = List.of("overlay", "vanilla", "hide");
    public static final int FORMAT = 1;
    public static final String FILE = "manifest.json", DEFAULT_ENTRY = "index.uiml";
    private static final int MAX_LIST = 64;

    /** @throws IllegalArgumentException JSON 이 아니거나 {@code format} 이 맞지 않을 때(이 팩은 불러오지 않는다) */
    public static PackManifest parse(String json) {
        if (!(Json.parse(json) instanceof Map<?, ?> m)) throw new IllegalArgumentException(I18n.tr("better_uiux.pack.manifest_not_object"));
        if (!(m.get("format") instanceof Double f) || f != FORMAT) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.pack.manifest_unsupported_format", m.get("format"), FORMAT));
        }
        List<String> warnings = new ArrayList<>();
        String entry = PackSource.normalize("", str(m, "entry", DEFAULT_ENTRY, warnings));
        if (entry == null) {
            warnings.add(I18n.tr("better_uiux.pack.manifest_bad_entry", DEFAULT_ENTRY));
            entry = DEFAULT_ENTRY;
        } else if (!entry.endsWith(".uiml")) {
            entry += ".uiml";
        }
        List<String> deps = new ArrayList<>();
        for (String d : list(m, "dependencies", warnings)) {
            UiRef r = UiRef.parse(d);
            if (r == null || !r.path().isEmpty()) warnings.add(I18n.tr("better_uiux.pack.manifest_bad_dependency", d));
            else deps.add(r.packId());
        }
        Map<String, String> replaces = replaces(m, warnings);
        String foreign = str(m, "foreignWidgets", "", warnings).trim().toLowerCase(java.util.Locale.ROOT);
        if (!foreign.isEmpty() && !FOREIGN_POLICIES.contains(foreign)) {
            warnings.add(I18n.tr("better_uiux.pack.manifest_bad_foreign", foreign, String.join(", ", FOREIGN_POLICIES)));
            foreign = "";
        }
        return new PackManifest(str(m, "name", "", warnings), str(m, "version", "", warnings), str(m, "description", "", warnings), entry,
                paths(m, "styles", "", warnings), paths(m, "hud", ".uiml", warnings), List.copyOf(deps), replaces, foreign, List.copyOf(warnings));
    }

    private static Map<String, String> replaces(Map<?, ?> m, List<String> warnings) {
        Object v = m.get("replaces");
        if (v == null) return Map.of();
        if (!(v instanceof Map<?, ?> map)) {
            warnings.add(I18n.tr("better_uiux.pack.manifest_not_object_key", "replaces"));
            return Map.of();
        }
        Map<String, String> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            if (out.size() >= MAX_LIST) {
                warnings.add(I18n.tr("better_uiux.pack.manifest_too_many", "replaces", MAX_LIST));
                break;
            }
            String screen = String.valueOf(e.getKey()).trim();
            String path = e.getValue() instanceof String s ? PackSource.normalize("", s) : null;
            if (!SCREEN_ID.matcher(screen).matches() || path == null) {
                warnings.add(I18n.tr("better_uiux.pack.manifest_bad_replace", screen));
                continue;
            }
            out.put(screen, path.endsWith(".uiml") ? path : path + ".uiml");
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    private static String str(Map<?, ?> m, String key, String def, List<String> warnings) {
        Object v = m.get(key);
        if (v == null) return def;
        if (v instanceof String s) return s;
        warnings.add(I18n.tr("better_uiux.pack.manifest_not_string", key));
        return def;
    }

    private static List<String> list(Map<?, ?> m, String key, List<String> warnings) {
        Object v = m.get(key);
        if (v == null) return List.of();
        if (!(v instanceof List<?> l)) {
            warnings.add(I18n.tr("better_uiux.pack.manifest_not_array", key));
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object o : l) {
            if (out.size() >= MAX_LIST) {
                warnings.add(I18n.tr("better_uiux.pack.manifest_too_many", key, MAX_LIST));
                break;
            }
            if (o instanceof String s && !s.isBlank()) out.add(s.trim());
            else warnings.add(I18n.tr("better_uiux.pack.manifest_non_string_item", key));
        }
        return out;
    }

    private static List<String> paths(Map<?, ?> m, String key, String ext, List<String> warnings) {
        List<String> out = new ArrayList<>();
        for (String s : list(m, key, warnings)) {
            String p = PackSource.normalize("", s);
            if (p == null) warnings.add(I18n.tr("better_uiux.pack.manifest_bad_path", key, s));
            else out.add(ext.isEmpty() || p.endsWith(ext) ? p : p + ext);
        }
        return List.copyOf(out);
    }
}
