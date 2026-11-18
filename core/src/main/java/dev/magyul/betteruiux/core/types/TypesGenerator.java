package dev.magyul.betteruiux.core.types;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * 스크립트용 타입 정의({@code .d.ts})와 {@code jsconfig.json} 을 만든다. VS Code(TypeScript 언어 서비스)가 이것을 보고
 * {@code .uijs} 의 자동 완성과 "없는 함수/변수" 오류를 보여 준다(설계: docs/editor-code-plan.md C1).
 *
 * <p>마인크래프트 없이도 돌아간다: 게임은 등록된 모듈과 레지스트리 스냅샷을 넘기고, VS Code 확장 빌드는 기준 타입(빈 레지스트리)을 만든다.
 *
 * <p>만드는 파일({@link #files}):
 * <ul>
 *   <li>{@code uiux-dom.d.ts}, {@code uiux-globals.d.ts}: 손으로 쓴 리소스(DOM·전역)</li>
 *   <li>{@code uiux-modules.d.ts}: {@code require('ns:name')} 모듈마다 {@code declare module}. 타입이 없는 모듈은 함수 이름으로 any 타입을 만든다</li>
 *   <li>{@code uiux-registry.d.ts}: {@code Uiux.ItemId} 등 게임 id 의 리터럴 유니온(+ 아무 문자열)</li>
 *   <li>{@code uiux-css.json}: 스타일 속성과 값 후보(편집기 확장용)</li>
 * </ul>
 */
public final class TypesGenerator {
    private TypesGenerator() { }

    /** 형식 버전. 머리 줄 {@code // @uiux-types N} 으로 쓰고, VS Code 확장이 호환을 판단한다. */
    public static final int FORMAT = 1;

    public static final String DOM = "uiux-dom.d.ts", GLOBALS = "uiux-globals.d.ts", MODULES = "uiux-modules.d.ts",
            REGISTRY = "uiux-registry.d.ts", CSS = "uiux-css.json", JSCONFIG = "jsconfig.json";

    /** 생성한 jsconfig.json 의 표시. 이 줄이 없는 jsconfig.json 은 사용자가 쓴 것이라 건드리지 않는다. */
    public static final String GENERATED_MARK = "@uiux-generated";

    private static final String RES = "/dev/magyul/betteruiux/core/types/";

    /** 모듈 하나: 이름({@code ns:name}), 손으로 쓴 본문(없으면 null), 함수 이름들(본문이 없을 때 any 타입을 만든다). */
    public record ModuleTypes(String name, String body, List<String> functions) {
        public ModuleTypes {
            functions = List.copyOf(functions);
        }
    }

    /** 게임 id 스냅샷(빈 목록이면 그 타입은 {@code string}). */
    public record Registry(Collection<String> items, Collection<String> blocks, Collection<String> sounds, Collection<String> entities,
                           Collection<String> langKeys) {
        public static final Registry EMPTY = new Registry(List.of(), List.of(), List.of(), List.of(), List.of());
    }

    /** 만들 내용. {@code cssValues} 는 속성 → 값 후보. */
    public record Input(List<ModuleTypes> modules, Registry registry, Collection<String> cssProps, Map<String, List<String>> cssValues) { }

    /** 파일 이름 → 내용(순서 고정). */
    public static Map<String, String> files(Input in) {
        Map<String, String> out = new LinkedHashMap<>();
        out.put(DOM, header("DOM") + resource(DOM));
        out.put(GLOBALS, header("전역") + resource(GLOBALS));
        out.put(MODULES, header("require 모듈") + modules(in.modules()));
        out.put(REGISTRY, header("게임 id") + registry(in.registry()));
        out.put(CSS, css(in.cssProps(), in.cssValues()));
        return out;
    }

    /**
     * {@code dir} 에 파일을 쓴다. 내용이 같으면 쓰지 않는다(VS Code 가 쓸데없이 다시 분석하지 않게).
     *
     * @return 새로 쓰거나 바꾼 파일 수
     */
    public static int write(Path dir, Input in) throws IOException {
        Files.createDirectories(dir);
        int changed = 0;
        for (Map.Entry<String, String> e : files(in).entrySet()) {
            if (writeIfChanged(dir.resolve(e.getKey()), e.getValue())) changed++;
        }
        return changed;
    }

    /**
     * 스크립트 폴더({@code root}: 사용자 UI 폴더나 폴더 팩)에 {@code jsconfig.json} 을 둔다. 사용자가 쓴 파일(표시 줄이 없는 것)은 건드리지 않는다.
     *
     * @return 새로 쓰거나 바꿨으면 true
     */
    public static boolean writeJsconfig(Path root, Path typesDir) throws IOException {
        Path f = root.resolve(JSCONFIG);
        if (Files.exists(f)) {
            String old = Files.readString(f, StandardCharsets.UTF_8);
            if (!old.contains(GENERATED_MARK)) return false;
        }
        Files.createDirectories(root);
        return writeIfChanged(f, jsconfig(root, typesDir));
    }

    /**
     * jsconfig.json 내용. TypeScript 의 jsconfig 는 주석을 허용한다. 브라우저 {@code dom} lib 와 {@code @types/*} 는 빼고 우리 타입만 쓴다.
     * {@code strict} 는 끈다(기존 스크립트에 암시적 any 오류가 쏟아지지 않게, TS 5.9/6.0 기본값 차이도 없앤다).
     */
    public static String jsconfig(Path root, Path typesDir) {
        String types = typesPath(root, typesDir);
        return "// " + GENERATED_MARK + " " + FORMAT + " — Better UI/UX 가 만든 파일입니다. 직접 고치려면 이 줄을 지우세요(그러면 다시 만들지 않습니다).\n"
                + "{\n"
                + "  \"compilerOptions\": {\n"
                + "    \"target\": \"es2024\",\n"
                + "    \"lib\": [\"es2024\", \"esnext.disposable\"],\n"          // 런타임에 using/DisposableStack 이 있다(GraalJS explicit-resource-management)
                + "    \"module\": \"commonjs\",\n"
                + "    \"allowJs\": true,\n"
                + "    \"checkJs\": true,\n"
                + "    \"noEmit\": true,\n"
                + "    \"strict\": false,\n"
                + "    \"types\": []\n"
                + "  },\n"
                + "  \"include\": [\"**/*.uijs\", \"**/*.js\", \"**/*.cjs\", " + jsonString(types + "/*.d.ts") + "],\n"
                + "  \"exclude\": [\"node_modules\"]\n"
                + "}\n";
    }

    /** jsconfig 에서 타입 폴더를 가리키는 경로(가능하면 상대 경로, 구분자는 /). */
    static String typesPath(Path root, Path typesDir) {
        Path a = root.toAbsolutePath().normalize(), b = typesDir.toAbsolutePath().normalize();
        try {
            if (a.getRoot() != null && a.getRoot().equals(b.getRoot())) {
                String rel = a.relativize(b).toString().replace('\\', '/');
                return rel.isEmpty() ? "." : rel;
            }
        } catch (IllegalArgumentException ignored) {
            // 다른 드라이브: 절대 경로
        }
        return b.toString().replace('\\', '/');
    }

    /** 번역 스냅샷 파일(D3): 게임이 꺼져 있어도 편집기 확장이 번역 키·값을 쓸 수 있게. */
    public static final String LANG = "uiux-lang.json";

    /**
     * 번역 스냅샷을 쓴다: {@code {"format":1, "locale":"ko_kr", "values":{키: 지금 언어 값}, "en_us":{키: 영어 값}}}.
     * 지금 언어가 en_us 면 {@code en_us} 는 빼고 {@code values} 만. 키는 정렬한다.
     *
     * @return 새로 쓰거나 바꿨으면 true
     */
    public static boolean writeLang(Path dir, String locale, Map<String, String> values, Map<String, String> english) throws IOException {
        Files.createDirectories(dir);
        return writeIfChanged(dir.resolve(LANG), lang(locale, values, english));
    }

    static String lang(String locale, Map<String, String> values, Map<String, String> english) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"format\": ").append(FORMAT).append(",\n  \"locale\": ").append(jsonString(locale)).append(",\n  \"values\": ");
        object(sb, values);
        if (!"en_us".equals(locale)) {
            sb.append(",\n  \"en_us\": ");
            object(sb, english);
        }
        return sb.append("\n}\n").toString();
    }

    private static void object(StringBuilder sb, Map<String, String> m) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<String, String> e : new java.util.TreeMap<>(m).entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            sb.append(first ? "\n" : ",\n").append("    ").append(jsonString(e.getKey())).append(": ").append(jsonString(e.getValue()));
            first = false;
        }
        sb.append(first ? "}" : "\n  }");
    }

    // ---- 내용 만들기 ----

    private static String header(String what) {
        return "// @uiux-types " + FORMAT + " — Better UI/UX 가 만든 타입 정의(" + what + "). 고치지 마세요: 게임이 다시 만듭니다.\n\n";
    }

    /** 손으로 쓴 리소스(없으면 빈 선언). */
    static String resource(String name) {
        try (InputStream in = TypesGenerator.class.getResourceAsStream(RES + name)) {
            if (in == null) return "// (" + name + " 리소스가 없습니다)\n";
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "// (" + name + " 를 읽지 못했습니다: " + e.getMessage() + ")\n";
        }
    }

    /** 모듈 이름 규칙(ScriptModules.NAME 과 같다). 따옴표 안에 그대로 넣어도 안전하다. */
    private static final Pattern MODULE_NAME = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}");
    private static final Pattern IDENT = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]{0,63}");
    /** 선언 이름으로 쓸 수 없는 JS 예약어(속성 이름으로는 된다: {@code worlds.delete(...)}). */
    static final java.util.Set<String> RESERVED = java.util.Set.of("break", "case", "catch", "class", "const", "continue", "debugger", "default",
            "delete", "do", "else", "enum", "export", "extends", "false", "finally", "for", "function", "if", "import", "in", "instanceof", "new",
            "null", "return", "super", "switch", "this", "throw", "true", "try", "typeof", "var", "void", "while", "with", "implements", "interface",
            "let", "package", "private", "protected", "public", "static", "yield", "await");
    /** 자동 객체의 이벤트 메서드(15-require.js 의 emitter). */
    private static final String[] EVENT_METHODS = {"on", "addEventListener", "off", "removeEventListener", "once"};

    static String modules(List<ModuleTypes> modules) {
        StringBuilder sb = new StringBuilder();
        List<ModuleTypes> sorted = new ArrayList<>(modules);
        sorted.sort(java.util.Comparator.comparing(ModuleTypes::name));
        for (ModuleTypes m : sorted) {
            if (!MODULE_NAME.matcher(m.name()).matches()) continue;
            sb.append("declare module \"").append(m.name()).append("\" {\n");
            if (m.body() != null && !m.body().isBlank()) {
                for (String line : m.body().strip().split("\r?\n", -1)) sb.append(line.isEmpty() ? "" : "    " + line).append('\n');
            } else {
                sb.append("    // 이 모듈은 타입 정의를 주지 않아 함수 이름만 압니다.\n");
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (String f : m.functions()) {
                    if (!IDENT.matcher(f).matches() || !seen.add(f)) continue;
                    if (List.of(EVENT_METHODS).contains(f) || f.startsWith("removeAll")) continue;
                    if (RESERVED.contains(f)) {                    // 예: delete — 이름으로 선언할 수 없어 별칭으로 내보낸다
                        sb.append("    function _").append(f).append("(...args: any[]): any;\n");
                        sb.append("    export { _").append(f).append(" as ").append(f).append(" };\n");
                        continue;
                    }
                    sb.append("    export function ").append(f).append("(...args: any[]): any;\n");
                }
                for (String ev : EVENT_METHODS) {
                    sb.append("    export function ").append(ev).append("(type: string, listener: (event: any) => void): void;\n");
                }
                sb.append("    export function removeAllListeners(type?: string): void;\n");
                sb.append("    export function removeAllEventListeners(type?: string): void;\n");
            }
            sb.append("}\n\n");
        }
        return sb.toString();
    }

    /** 리터럴이 이보다 많으면 VS Code 가 느려지므로 그 타입은 string 으로 둔다. */
    static final int MAX_UNION = 20_000;

    static String registry(Registry r) {
        StringBuilder sb = new StringBuilder();
        sb.append("/** 게임 id(이 게임에 등록된 값 + 아무 문자열). 다른 모드팩에서는 목록이 다를 수 있어 모르는 값도 허용한다. */\n");
        sb.append("declare namespace Uiux {\n");
        union(sb, "아이템 id(예: minecraft:stone)", "ItemId", r.items());
        union(sb, "블록 id", "BlockId", r.blocks());
        union(sb, "소리 id(예: minecraft:ui.button.click)", "SoundId", r.sounds());
        union(sb, "엔티티 종류 id", "EntityTypeId", r.entities());
        union(sb, "번역 키(예: menu.singleplayer)", "LangKey", r.langKeys());
        sb.append("}\n");
        return sb.toString();
    }

    private static void union(StringBuilder sb, String doc, String name, Collection<String> values) {
        TreeSet<String> v = new TreeSet<>();
        for (String s : values) if (s != null && !s.isEmpty() && s.length() < 256) v.add(s);
        sb.append("    /** ").append(doc).append(" */\n");
        if (v.isEmpty() || v.size() > MAX_UNION) {
            sb.append("    type ").append(name).append(" = string;\n");
            return;
        }
        sb.append("    type ").append(name).append(" =\n");
        for (String s : v) sb.append("        | ").append(jsonString(s)).append('\n');
        sb.append("        | (string & {});\n");
    }

    static String css(Collection<String> props, Map<String, List<String>> values) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"format\": ").append(FORMAT).append(",\n  \"properties\": {");
        boolean first = true;
        for (String p : new TreeSet<>(props)) {
            sb.append(first ? "\n" : ",\n").append("    ").append(jsonString(p)).append(": [");
            first = false;
            List<String> vs = values.getOrDefault(p, List.of());
            for (int i = 0; i < vs.size(); i++) sb.append(i == 0 ? "" : ", ").append(jsonString(vs.get(i)));
            sb.append(']');
        }
        sb.append(first ? "}\n}\n" : "\n  }\n}\n");
        return sb.toString();
    }

    /** JSON/JS 문자열 리터럴. */
    static String jsonString(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20 || c == ' ' || c == ' ') sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    private static boolean writeIfChanged(Path f, String text) throws IOException {
        if (Files.exists(f) && Files.readString(f, StandardCharsets.UTF_8).equals(text)) return false;
        Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return true;
    }
}
