package dev.magyul.betteruiux.core.doc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 간단한 TOML 부분집합 설정({@code [section]} + {@code key = value}). 키는 {@code section.key} 로 조회한다.
 * 파일이 없으면 기본 파일을 만든다. JVM 속성({@code -Dbetteruiux.<section>.<key>})이 파일보다 우선한다 —
 * 모드팩 제작자가 플레이어 설정과 무관하게 값을 고정할 수 있다. 속성 이름은 원래 대소문자({@code -Dbetteruiux.hotReload.enabled})와
 * 소문자({@code -Dbetteruiux.hotreload.enabled}) 둘 다 받는다(둘 다 있으면 원래 대소문자).
 */
public final class UiConfig {
    public static final String DEFAULT_TEXT = """
            # Better UI/UX 설정

            [hotReload]
            # UI 파일(uiml/uicss/uijs) 변경을 감시해 열려 있는 화면에 즉시 반영한다. 모드팩 배포 시 false 권장.
            enabled = true

            [editor]
            # 인게임 에디터(개발 중). 모드팩 배포 시 false 권장.
            enabled = false
            # 에디터의 "외부 편집기로 열기"(Ctrl+E): auto(VS Code → VSCodium → OS 기본) | system(OS 기본) | ingame(게임 안의 코드 편집기) | 명령 템플릿.
            # 템플릿 예: "code -g {file}:{line}"  ({file} {line} {dir} 을 바꿔 넣는다. 공백이 든 경로는 큰따옴표로 묶는다)
            externalEditor = "auto"
            # 스크립트 타입 정의(config/better-uiux/types/*.d.ts)와 jsconfig.json 을 써서 VS Code 가 .uijs 를 검사·자동 완성하게 한다.
            # auto(핫리로드나 에디터가 켜져 있을 때) | on | off. 언제든 /uiux types 로 다시 만들 수 있다.
            types = "auto"
            # VS Code 확장과 잇는 개발용 브리지(127.0.0.1, 토큰 필요, 찾기 파일 ~/.better-uiux/bridges/<pid>.json). auto(핫리로드나 에디터가 켜져 있을 때) | on | off
            bridge = "auto"
            # 브리지로 VS Code 가 연 화면의 스크립트에서 코드를 돌리게 할지(편집기의 "Evaluate in game"). 기본 꺼짐.
            bridgeEval = false
            # 브리지로 연결한 게임 밖 팩 폴더(| 로 구분). 게임 화면에서 허락하면 여기에 남는다. 지우면 연결이 풀린다(개발 중일 때만 쓰인다).
            linkedPacks = ""

            [errors]
            # UI 오류 화면(Vite 처럼 화면을 덮고 파일:줄, 코드, 스택을 보여 준다): auto | on | off
            # auto 면 hotReload 나 editor 가 켜져 있을 때(UI 를 만드는 중) 켜진다. off 면 화면 위쪽의 한 줄 띠만 쓴다.
            overlay = "auto"

            [hud]
            # 게임 화면(HUD)에 항상 그릴 XML 문서 id(쉼표로 구분). 예: ids = "hud_demo"  (비워 두면 HUD 없음)
            ids = ""

            [scripting]
            # UI 문서의 <script> (JavaScript, 선택 모듈 script-graal 필요). 신뢰할 수 있는 UI 만 쓰세요.
            enabled = false
            # 스크립트가 실행할 수 있는 마인크래프트 명령어의 첫 단어(쉼표로 구분). 비워 두면 명령은 모두 거부됩니다.
            commands = ""
            # 스크립트가 require('uiux:player') 처럼 불러 쓸 수 있는 내장 모듈(쉼표로 구분). * 는 전부, uiux:* 는 그 이름공간 전부,
            # 앞에 - 를 붙이면 막는다(예: "*, -uiux:chat"). 서버가 연 화면은 이 설정과 상관없이 읽기 전용 모듈만 쓸 수 있다.
            modules = "*"
            # 그 밖의 값(필요할 때 # 를 지우고 쓴다):
            # defaultHoldMillis = 250   # 취소할 수 있는 이벤트의 기본 동작이 리스너를 기다리는 시간(ms, 0~5000)
            # initWaitMillis = 300      # 화면을 처음 그리기 전에 스크립트의 onInit 을 기다리는 상한(ms, 0~2000, 0 이면 기다리지 않는다)
            # maxWorkers = 4            # 문서 하나가 동시에 돌릴 수 있는 Worker 수(0~64)
            # <mc-viewer> 가 든 문서의 한도: maxCallMillis = 1500, maxStatements = 5000000, maxHostCalls = 200000

            # [scripting.storage]
            # maxBytes = 5242880        # 팩마다 저장소 파일 크기 상한(바이트)
            # globalMaxBytes = 5242880  # globalStorage 파일 크기 상한
            # maxEntries = 10000        # 저장소 하나의 항목 수
            # debounceMillis = 1000     # 바뀐 것이 이만큼 없으면 저장
            # maxWaitMillis = 5000      # 그래도 처음 바뀐 뒤 이만큼 지나면 저장

            [screens]
            # 바닐라 화면을 UI 팩의 uiml 화면으로 바꿔 끼운다. Better UI/UX 가 화면을 덮어씌우므로 다른 모드가 붙인 버튼 같은 일부 요소가 보이지 않을 수 있다.
            enabled = false
            # 바닐라 화면을 대신할 UI 팩(쉼표로 구분, 앞의 팩이 우선). 팩 manifest.json 의 "replaces" 가 적용된다.
            # 비워 두면 모드에 들어 있는 better_uiux:vanilla(타이틀·일시정지 등). 여기에 이름으로 적은 팩과 모드에 든 팩의 대체 화면은
            # [scripting] enabled 와 상관없이 스크립트가 켜진다. "*" 로만 켠 팩은 [scripting] enabled = true 여야 스크립트가 든 화면을 대체한다.
            packs = ""
            # 대체한 화면에 다른 모드가 붙인 버튼을 둘 곳이 화면(<mod-widgets>)에 없을 때:
            # overlay(원래 자리에 그린다) | vanilla(그런 버튼이 있으면 바닐라 화면을 쓴다) | hide(숨긴다)
            foreignWidgets = "overlay"
            # 움직임 줄이기: 켜면 UI 팩의 @media (prefers-reduced-motion: reduce) 규칙이 적용된다(마인크래프트에는 이 옵션이 없다)
            # reducedMotion = false

            [shaders]
            # 팩 GLSL 셰이더(CSS shader()). shader-glsl 애드온이 있어야 그린다. 끄면 셰이더 층은 비우고 image-shader 는 이미지 그대로
            # enabled = true
            # 서버가 보낸 팩의 셰이더. 끄면 로컬 팩의 셰이더만 그린다(드라이버 버그 같은 남은 위험이 걱정될 때)
            # serverShaders = true

            [displays]
            # 월드에 놓인 UI(UI Display, 모드·스크립트·서버가 놓는다). 끄면 보이지 않는다
            # enabled = true
            # 서버가 놓은 것. 끄면 내 모드와 스크립트가 놓은 것만 보인다
            # server = true
            # 한 번에 보이는 수(1~256, 가까운 것부터)
            # maxVisible = 32
            # 텍스처에 쓰는 그래픽 메모리(MB, 1~2048)
            # maxTextureMB = 128
            # 초당 다시 그리는 횟수의 상한(1~240). 작게 보이는 것은 이보다 적게 그린다
            # maxFps = 30
            # 스크립트를 함께 돌리는 문서 수(0~64)
            # maxScripted = 8
            # 1 GUI px 를 텍스처 점 몇 개로 그릴지(1~4). 크면 가까이서 또렷하지만 메모리를 제곱으로 더 쓴다
            # scale = 2

            [media]
            # https 이미지/영상: pinned(#sha256= 핀이 있는 주소만) | on(핀 없는 주소도) | off
            remote = "pinned"
            # 여러 형식의 영상/소리(webm, mkv, ogg, opus, flac ...)를 위한 FFmpeg. auto 면 처음 실행 때 이 OS 용 네이티브(약 20~30MB)를
            # Maven Central 에서 받아 config/better-uiux/natives 에 둔다(고정 버전 + sha256 확인). off 면 받지 않고 순수 Java 해독기만 쓴다.
            ffmpeg = "auto"
            # 동시에 해독하는 <video> 수(모든 화면·HUD 합계). 0 이면 코어 수의 절반(3~8). 넘는 영상은 첫 프레임이나 마지막 그림을 보여 준다
            # maxVideos = 0

            # [server]
            # 서버에 접속할 때(클라이언트):
            # allowScripts = "ask"      # 서버가 보낸 화면의 스크립트: "ask"(서버마다 묻기) | true(늘 허용) | false(늘 거부)
            # allowOverride = false     # 서버가 server-first 를 원할 때 같은 id 의 로컬 파일보다 서버 파일을 쓸지
            # 이 컴퓨터가 서버일 때(싱글플레이, LAN, 전용 서버):
            # scripts = "off"           # 접속한 플레이어에게 스크립트 허락을 묻기: "off" | "optional" | "required"
            # scriptsMessage = ""       # 동의 창에 보일 안내(256자까지)
            # requireMod = false        # Better UI/UX 가 없는 플레이어를 받지 않기
            # requireModMessage = ""    # 그 플레이어의 접속 끊김 화면 문구
            # sharePacks = true         # uiuxpacks/ 와 모드 팩을 접속한 플레이어에게 보내기(server-ui/ 는 늘 보낸다)
            # policy = "server-first"   # 같은 id 의 파일이 양쪽에 있을 때 서버가 원하는 쪽: "server-first" | "local-first"
            """;

    private final Map<String, String> values;

    private UiConfig(Map<String, String> values) { this.values = values; }

    public static UiConfig load(Path file) {
        if (!Files.exists(file)) {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, DEFAULT_TEXT, StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                // 쓰기 실패 시 기본값으로 동작
            }
        }
        try {
            return new UiConfig(parse(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            return new UiConfig(parse(DEFAULT_TEXT));
        }
    }

    /**
     * 설정 파일의 값을 바꾼다(없으면 만든다). 다른 줄과 주석은 그대로 두고, 키는 {@code section.key} 형식이다.
     * 에디터가 패널 접힘 같은 사용자 상태를 저장하는 데 쓴다.
     */
    public static void update(Path file, Map<String, String> changes) throws IOException {
        String text = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : DEFAULT_TEXT;
        Files.createDirectories(file.getParent());
        AtomicFiles.write(file, applyChanges(text, changes));
    }

    static String applyChanges(String text, Map<String, String> changes) {
        java.util.List<String> lines = new java.util.ArrayList<>(java.util.Arrays.asList(text.split("\\R", -1)));
        for (Map.Entry<String, String> e : changes.entrySet()) {
            int dot = e.getKey().indexOf('.');
            String section = dot < 0 ? "" : e.getKey().substring(0, dot), key = dot < 0 ? e.getKey() : e.getKey().substring(dot + 1);
            String newLine = key + " = " + e.getValue();
            String current = "";
            int sectionStart = section.isEmpty() ? 0 : -1, sectionEnd = lines.size(), found = -1;
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i).trim();
                if (l.startsWith("[") && l.endsWith("]")) {
                    current = l.substring(1, l.length() - 1).trim();
                    if (current.equals(section) && sectionStart < 0) sectionStart = i + 1;
                    else if (sectionStart >= 0 && i >= sectionStart && sectionEnd == lines.size() && !section.isEmpty()) sectionEnd = i;
                    continue;
                }
                if (current.equals(section) && sectionStart >= 0 && i >= sectionStart && l.startsWith(key)
                        && l.substring(key.length()).trim().startsWith("=")) {
                    found = i;
                }
            }
            if (found >= 0) {
                lines.set(found, newLine);
            } else if (sectionStart >= 0) {
                int at = Math.min(sectionEnd, lines.size());
                while (at > sectionStart && lines.get(at - 1).trim().isEmpty()) at--;
                lines.add(at, newLine);
            } else {
                while (!lines.isEmpty() && lines.get(lines.size() - 1).trim().isEmpty()) lines.remove(lines.size() - 1);
                lines.add("");
                lines.add("[" + section + "]");
                lines.add(newLine);
                lines.add("");
            }
        }
        return String.join("\n", lines);
    }

    static Map<String, String> parse(String text) {
        Map<String, String> m = new HashMap<>();
        String section = "";
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length() - 1).trim();
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            m.put(section.isEmpty() ? key : section + "." + key, value(line.substring(eq + 1).trim()));
        }
        return m;
    }

    /**
     * {@code =} 뒤의 글을 값으로. 큰따옴표로 시작하고 닫는 따옴표 뒤가 비었거나 공백 + {@code #...}(주석)이면 따옴표 안이 값이다 —
     * 따옴표 안의 {@code " #"} 은 주석이 아니다. {@code \"} 는 닫는 따옴표로 보지 않지만 이스케이프를 풀지는 않는다(윈도 경로의
     * {@code \} 를 그대로 둔다). 따옴표가 없거나 닫히지 않거나 닫는 따옴표 뒤에 주석이 아닌 글이 있으면 예전처럼 {@code " #"} 에서
     * 자르고 바깥 따옴표를 벗긴다 — 그 글을 몰래 버리지 않는다: {@code modules = "*" -uiux:chat} 의 막기가 사라져 전부 허용되거나
     * {@code "C:\Program Files\Code.exe" -g {file}:{line}} 같은 명령 템플릿의 인자가 없어지면 안 된다.
     */
    private static String value(String value) {
        if (value.startsWith("\"")) {
            for (int i = 1; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c == '\\') i++;
                else if (c == '"') {
                    String rest = value.substring(i + 1);
                    if (rest.isEmpty() || Character.isWhitespace(rest.charAt(0)) && (rest.isBlank() || rest.strip().startsWith("#"))) {
                        return value.substring(1, i);
                    }
                    break;                                                   // 뒤에 다른 글: 아래의 예전 규칙
                }
            }
        }
        int hash = value.indexOf(" #");
        if (hash >= 0) value = value.substring(0, hash).trim();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    /**
     * 키를 고정한 JVM 속성 이름. {@code betteruiux.<키>} 를 원래 대소문자로, 없으면 소문자로 찾는다. 어느 것도 없으면 null.
     * 설정 화면이 고정된 키를 잠그고 어떤 인자인지 보여 줄 때도 쓴다.
     */
    public static String overrideProperty(String key) {
        String exact = "betteruiux." + key;
        if (System.getProperty(exact) != null) return exact;
        String lower = exact.toLowerCase(Locale.ROOT);
        return System.getProperty(lower) != null ? lower : null;
    }

    public String get(String key) {
        String prop = overrideProperty(key);
        return prop != null ? System.getProperty(prop) : values.get(key);
    }

    /** 참거짓 값: {@code true/on/yes/1} 참, {@code false/off/no/0} 거짓(대소문자·공백 무시). 그 밖은 {@code def} 와 경고(한 번). */
    public boolean bool(String key, boolean def) {
        String v = get(key);
        if (v == null) return def;
        return switch (v.trim().toLowerCase(Locale.ROOT)) {
            case "true", "on", "yes", "1" -> true;
            case "false", "off", "no", "0" -> false;
            default -> {
                warn("config " + key + ": \"" + v + "\" is not a boolean (true/false, on/off, yes/no, 1/0); using " + def);
                yield def;
            }
        };
    }

    /** {@code min}~{@code max} 로 자른 정수 값. 없거나 비어 있으면 {@code def}, 숫자가 아니면 {@code def} 와 경고(한 번). */
    public int integer(String key, int def, int min, int max) {
        String v = get(key);
        if (v == null || v.isBlank()) return def;
        try {
            return (int) Math.clamp(Long.parseLong(v.trim()), min, max);
        } catch (NumberFormatException e) {
            warn("config " + key + ": \"" + v + "\" is not a whole number; using " + def);
            return def;
        }
    }

    /**
     * 정해진 낱말 중 하나인 값(앞뒤 공백을 자르고 소문자로 맞춘다). 없거나 비어 있으면 {@code def}, {@code allowed} 밖이면 {@code def} 와 경고(한 번).
     */
    public String choice(String key, String def, Collection<String> allowed) {
        String v = get(key);
        if (v == null || v.isBlank()) return def;
        String n = v.trim().toLowerCase(Locale.ROOT);
        if (allowed.contains(n)) return n;
        warn("config " + key + ": unknown value \"" + v + "\" (expected " + String.join(" | ", allowed) + "); using " + def);
        return def;
    }

    private static volatile Consumer<String> warnings = msg -> {};
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** 잘못된 설정 값의 경고를 받을 곳(백엔드가 로그에 잇는다). 같은 경고는 한 번만 보낸다(설정은 자주 다시 읽힌다). */
    public static void setWarningSink(Consumer<String> sink) {
        warnings = sink == null ? msg -> {} : sink;
        WARNED.clear();
    }

    private static void warn(String message) {
        if (WARNED.add(message)) warnings.accept(message);
    }
}
