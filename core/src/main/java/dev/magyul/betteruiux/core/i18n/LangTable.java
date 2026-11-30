package dev.magyul.betteruiux.core.i18n;

import dev.magyul.betteruiux.core.script.Json;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** 언어 파일({@code <언어>.json}: 키 → 문구인 평평한 JSON 객체, 마인크래프트 lang 파일과 같은 형식) 읽기. */
public final class LangTable {
    private LangTable() {}

    /** 언어 이름으로 쓸 수 있는 글자(파일 이름이 된다): {@code ko_kr}, {@code en_us} ... */
    public static boolean validLocale(String locale) { return locale != null && locale.matches("[a-z0-9_]{1,16}"); }

    /**
     * @return 키 → 문구. 글자가 아닌 값은 건너뛴다
     * @throws IllegalArgumentException JSON 이 아니거나 최상위가 객체가 아닐 때
     */
    public static Map<String, String> parse(String json) {
        Object v = Json.parse(json);
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("lang: top level must be an object");
        Map<String, String> out = new HashMap<>();
        for (Map.Entry<?, ?> e : m.entrySet()) if (e.getValue() instanceof String s) out.put(String.valueOf(e.getKey()), s);
        return out;
    }

    /** 이 모드에 든 언어 파일({@code assets/better_uiux/lang/<언어>.json}). 없거나 읽지 못하면 빈 표. */
    /** 모드의 언어 파일({@code /assets/<ns>/lang/<locale>.json}): 스레드 문맥 클래스 로더, 그다음 이 클래스의 로더에서 찾는다. 없으면 빈 맵. */
    static Map<String, String> mod(String ns, String locale) {
        if (!validLocale(locale)) return Map.of();
        String path = "assets/" + ns + "/lang/" + locale + ".json";
        for (ClassLoader cl : new ClassLoader[] {Thread.currentThread().getContextClassLoader(), LangTable.class.getClassLoader()}) {
            if (cl == null) continue;
            try (InputStream in = cl.getResourceAsStream(path)) {
                if (in != null) return Map.copyOf(parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            } catch (IOException | RuntimeException e) {
                return Map.of();
            }
        }
        return Map.of();
    }

    static Map<String, String> builtin(String locale) {
        if (!validLocale(locale)) return Map.of();
        try (InputStream in = LangTable.class.getResourceAsStream("/assets/better_uiux/lang/" + locale + ".json")) {
            if (in == null) return Map.of();
            return Map.copyOf(parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }
}
