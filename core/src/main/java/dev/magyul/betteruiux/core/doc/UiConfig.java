package dev.magyul.betteruiux.core.doc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * 간단한 TOML 부분집합 설정({@code [section]} + {@code key = value}). 키는 {@code section.key} 로 조회한다.
 * 파일이 없으면 기본 파일을 만든다. JVM 속성({@code -Dbetteruiux.<section>.<key>})이 파일보다 우선한다 —
 * 모드팩 제작자가 플레이어 설정과 무관하게 값을 고정할 수 있다.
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

            [screens]
            # 바닐라 화면을 UI 팩의 uiml 화면으로 바꿔 끼운다. Better UI/UX 가 화면을 덮어씌우므로 다른 모드가 붙인 버튼 같은 일부 요소가 보이지 않을 수 있다.
            enabled = false
            # 바닐라 화면을 대신할 UI 팩(쉼표로 구분, 앞의 팩이 우선). 팩 manifest.json 의 "replaces" 가 적용된다.
            # 비워 두면 모드에 들어 있는 better_uiux:vanilla(타이틀·일시정지 등). 대체 화면은 [scripting] enabled 와 상관없이 스크립트가 켜진다.
            packs = ""
            # 대체한 화면에 다른 모드가 붙인 버튼을 둘 곳이 화면(<mod-widgets>)에 없을 때:
            # overlay(원래 자리에 그린다) | vanilla(그런 버튼이 있으면 바닐라 화면을 쓴다) | hide(숨긴다)
            foreignWidgets = "overlay"

            [media]
            # https 이미지/영상: pinned(#sha256= 핀이 있는 주소만) | on(핀 없는 주소도) | off
            remote = "pinned"
            # 여러 형식의 영상/소리(webm, mkv, ogg, opus, flac ...)를 위한 FFmpeg. auto 면 처음 실행 때 이 OS 용 네이티브(약 20~30MB)를
            # Maven Central 에서 받아 config/better-uiux/natives 에 둔다(고정 버전 + sha256 확인). off 면 받지 않고 순수 Java 해독기만 쓴다.
            ffmpeg = "auto"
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
            String value = line.substring(eq + 1).trim();
            int hash = value.indexOf(" #");
            if (hash >= 0) value = value.substring(0, hash).trim();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length() - 1);
            }
            m.put(section.isEmpty() ? key : section + "." + key, value);
        }
        return m;
    }

    public String get(String key) {
        String sys = System.getProperty("betteruiux." + key.toLowerCase());
        return sys != null ? sys : values.get(key);
    }

    public boolean bool(String key, boolean def) {
        String v = get(key);
        return v == null ? def : v.equalsIgnoreCase("true");
    }
}
