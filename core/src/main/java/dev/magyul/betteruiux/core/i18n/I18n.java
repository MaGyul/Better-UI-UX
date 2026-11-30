package dev.magyul.betteruiux.core.i18n;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 사용자에게 보이는 문구의 번역. core 는 마인크래프트를 모르므로 자기 언어 파일({@code assets/better_uiux/lang})을 직접 읽고,
 * 백엔드가 게임의 언어 테이블({@link #setTranslator})과 고른 언어({@link #setLocale})를 넣어 준다.
 * <p>찾는 순서: 넣어 준 테이블 → 내장 파일(지금 언어) → 내장 파일(en_us) → 키의 모드 언어 파일({@code assets/<모드id>/lang}, 지금 언어 → en_us) → 키 그대로.
 * 모드 id 는 키의 첫 마디({@code mymod.shop.title}), 없으면 둘째 마디({@code item.mymod.x})다(5.5-i18n-fallback).
 * 서식은 마인크래프트와 같다: {@code %s}(차례대로), {@code %1$s}(자리 지정), {@code %%}.
 * <p>언어를 넣지 않았으면 시스템 속성 {@code betteruiux.lang}, 그것도 없으면 {@code en_us}.
 */
public final class I18n {
    private I18n() {}

    public static final String FALLBACK = "en_us";
    /** 인자 하나를 그대로 보여 주는 키: 번역할 수 없는 글자를 {@link Msg} 에 실을 때 쓴다. */
    public static final String LITERAL = "better_uiux.literal";

    private static final Map<String, Map<String, String>> BUILTIN = new ConcurrentHashMap<>();
    private static volatile Translator translator;
    private static volatile String locale = normalize(System.getProperty("betteruiux.lang", FALLBACK));
    private static volatile int generation;

    private static String normalize(String l) {
        String s = l == null ? "" : l.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return LangTable.validLocale(s) ? s : FALLBACK;
    }

    /** 지금 언어({@code ko_kr} ...). */
    public static String locale() { return locale; }

    /** 언어를 바꾼다. 실제로 바뀌었으면 {@link #generation} 이 오른다. */
    public static void setLocale(String l) {
        String n = normalize(l);
        if (n.equals(locale)) return;
        locale = n;
        generation++;
    }

    /** 게임의 언어 테이블(리소스팩이 덮어쓴 문구 포함). null 이면 내장 파일만 쓴다. */
    public static void setTranslator(Translator t) {
        translator = t;
        generation++;
    }

    /** 언어 테이블의 내용이 바뀌었음을 알린다(리소스 다시 읽기). */
    public static void invalidate() { generation++; }

    /** 언어나 테이블이 바뀔 때마다 오르는 값: 번역한 문구를 붙들고 있는 쪽이 다시 만들 때를 안다. */
    public static int generation() { return generation; }

    private static Map<String, String> builtin(String l) { return BUILTIN.computeIfAbsent(l, LangTable::builtin); }

    /** 서식을 적용하지 않은 번역문. 모르는 키면 null. */
    public static String lookup(String key) {
        if (key == null) return null;
        Translator t = translator;
        if (t != null) {
            try {
                String v = t.get(key);
                if (v != null) return v;
            } catch (RuntimeException ignored) {
                // 게임 쪽 테이블이 준비되지 않았으면 내장 파일로
            }
        }
        String v = builtin(locale).get(key);
        if (v == null) v = builtin(FALLBACK).get(key);
        if (v == null) v = modPattern(key, locale);
        return v != null ? v : modPattern(key, FALLBACK);
    }

    private static final Map<String, Map<String, String>> MODS = new ConcurrentHashMap<>();

    /** 키의 모드 언어 파일({@code assets/<모드id>/lang/<언어>.json}, 클래스 경로)에서 찾는다. 첫 마디, 그다음 둘째 마디를 모드 id 로 본다. */
    private static String modPattern(String key, String lang) {
        String[] parts = key.split("\\.", 3);
        for (int i = 0; i < Math.min(2, parts.length - 1); i++) {
            String ns = parts[i];
            if (ns.equals("better_uiux") || !ns.matches("[a-z0-9_\\-]{1,64}")) continue;
            String v = MODS.computeIfAbsent(ns + "/" + lang, k -> LangTable.mod(ns, lang)).get(key);
            if (v != null) return v;
        }
        return null;
    }

    public static boolean has(String key) { return lookup(key) != null; }

    /** 지금 언어로 번역한 문구. 모르는 키면 키를 그대로 돌려준다. */
    public static String tr(String key, Object... args) {
        String p = lookup(key);
        return p == null ? key : format(p, args);
    }

    /** 영어(기준 언어) 문구: 번역 테이블이 없는 상대(모드가 없는 클라이언트, 서버 콘솔)에게 보일 문구. */
    public static String english(String key, Object... args) {
        return format(englishPattern(key), args);
    }

    /** 영어(기준 언어) 문구의 서식 적용 전 모양: 내장 파일, 없으면 키의 모드 en_us 파일. 모르는 키면 키 그대로. */
    public static String englishPattern(String key) {
        if (key == null) return "";
        String p = builtin(FALLBACK).get(key);
        if (p == null) p = modPattern(key, FALLBACK);
        return p == null ? key : p;
    }

    public static Msg msg(String key, Object... args) { return Msg.of(key, args); }

    /** 문서 글자 안의 번역 표시: {@code {t:키}}. */
    public static final String TOKEN_OPEN = "{t:";

    /**
     * 글자 안의 {@code {t:키}} 를 문구로 바꾼다. 모르는 키는 키만 남긴다(마인크래프트와 같다). 키로 쓸 수 없는 글자가 들었으면 그대로 둔다.
     *
     * @param lookup 키 → 문구(모르면 null)
     */
    public static String expandTokens(String s, java.util.function.Function<String, String> lookup) {
        if (s == null || !s.contains(TOKEN_OPEN)) return s;
        StringBuilder out = new StringBuilder(s.length() + 16);
        int i = 0;
        while (i < s.length()) {
            int open = s.indexOf(TOKEN_OPEN, i);
            if (open < 0) break;
            int close = s.indexOf('}', open + TOKEN_OPEN.length());
            if (close < 0) break;
            String key = s.substring(open + TOKEN_OPEN.length(), close).trim();
            out.append(s, i, open);
            if (key.matches("[A-Za-z0-9_.\\-]+")) {
                String v = lookup.apply(key);
                out.append(v != null ? v : key);
            } else {
                out.append(s, open, close + 1);
            }
            i = close + 1;
        }
        out.append(s, i, s.length());
        return out.toString();
    }

    /** {@code %s} / {@code %1$s} / {@code %%} 치환. 인자가 모자란 자리는 그대로 둔다. */
    public static String format(String pattern, Object... args) {
        if (pattern.indexOf('%') < 0) return pattern;
        StringBuilder out = new StringBuilder(pattern.length() + 16);
        int next = 0, n = pattern.length();
        for (int i = 0; i < n; i++) {
            char c = pattern.charAt(i);
            if (c != '%' || i + 1 >= n) { out.append(c); continue; }
            char d = pattern.charAt(i + 1);
            if (d == '%') { out.append('%'); i++; continue; }
            if (d == 's') {
                if (next < args.length) out.append(args[next]); else out.append("%s");
                next++;
                i++;
                continue;
            }
            int j = i + 1;
            while (j < n && Character.isDigit(pattern.charAt(j))) j++;
            if (j > i + 1 && j + 1 < n && pattern.charAt(j) == '$' && pattern.charAt(j + 1) == 's') {
                int idx = Integer.parseInt(pattern.substring(i + 1, j)) - 1;
                if (idx >= 0 && idx < args.length) out.append(args[idx]); else out.append(pattern, i, j + 2);
                i = j + 1;
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }
}
