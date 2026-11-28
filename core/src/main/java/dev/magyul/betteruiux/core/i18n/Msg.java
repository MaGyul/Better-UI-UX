package dev.magyul.betteruiux.core.i18n;

import java.util.List;

/**
 * 아직 번역하지 않은 문구: 번역 키와 인자. 받는 쪽의 언어로 보여 줘야 하는 문구(서버 → 클라이언트)를 실어 보낼 때 쓴다.
 * 인자는 이미 글자로 바꾼 값이다.
 */
public record Msg(String key, List<String> args) {
    public Msg {
        key = key == null ? "" : key;
        args = args == null ? List.of() : List.copyOf(args);
    }

    public static Msg of(String key, Object... args) {
        String[] s = new String[args.length];
        for (int i = 0; i < args.length; i++) s[i] = String.valueOf(args[i]);
        return new Msg(key, List.of(s));
    }

    /** 번역 키가 아닌 이미 완성된 글자(JDK 예외 문구 등)를 그대로 싣는다. */
    public static Msg literal(String text) { return new Msg(I18n.LITERAL, List.of(text == null ? "" : text)); }

    public boolean isEmpty() { return key.isEmpty(); }

    /** 지금 언어로 번역한 문구. */
    public String text() { return isEmpty() ? "" : I18n.tr(key, args.toArray()); }

    /** 영어(기준 언어) 문구: 번역 테이블이 없는 상대에게 보일 예비 문구. */
    public String english() { return isEmpty() ? "" : I18n.english(key, args.toArray()); }

    @Override public String toString() { return text(); }
}
