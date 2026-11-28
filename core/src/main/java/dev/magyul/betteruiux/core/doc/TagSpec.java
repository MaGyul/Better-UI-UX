package dev.magyul.betteruiux.core.doc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * UIML 태그 하나의 설명: 어떤 속성을 받고 값이 어떤 종류인지. 작성 검사({@link UiValidator}), 스키마 생성, 에디터 자동 완성이 같이 쓴다.
 * CSS 속성 이름(예: {@code width}, {@code gap})은 모든 화면 태그에서 XML 속성으로도 쓸 수 있어 여기에 다시 적지 않는다.
 *
 * @param attrs     이 태그만의 속성(이름은 소문자로 비교한다). CSS 속성이 아닌 것만 적는다.
 * @param openAttrs 아무 속성이나 받는다(매개변수를 받는 {@code use}/{@code include}/{@code template}). 속성 검사를 하지 않는다.
 */
public record TagSpec(String tag, Kind kind, Map<String, AttrSpec> attrs, boolean openAttrs) {
    /** CONTAINER/LEAF 는 화면에 그려지는 요소(공통 속성과 CSS 속성을 받는다), META 는 문서 조립용({@code style link script template use include slot fragment}). */
    public enum Kind { CONTAINER, LEAF, META }

    public enum Type {
        STRING, NUMBER, INT, BOOL, ENUM,
        /** {@code onClick="script:fn"} 같은 액션 이름 */
        ACTION,
        /** 파일·리소스 경로 */
        SRC
    }

    /** 속성 하나. {@code values} 는 ENUM 의 가능한 값. */
    public record AttrSpec(String name, Type type, List<String> values) {
        public AttrSpec {
            values = values == null ? List.of() : List.copyOf(values);
        }

        public static AttrSpec of(String name, Type type) { return new AttrSpec(name, type, List.of()); }

        public static AttrSpec oneOf(String name, String... values) { return new AttrSpec(name, Type.ENUM, List.of(values)); }
    }

    public TagSpec {
        Map<String, AttrSpec> m = new LinkedHashMap<>();
        if (attrs != null) for (AttrSpec a : attrs.values()) m.put(a.name().toLowerCase(Locale.ROOT), a);
        attrs = java.util.Collections.unmodifiableMap(m);
    }

    public static TagSpec of(String tag, Kind kind, AttrSpec... attrs) {
        Map<String, AttrSpec> m = new LinkedHashMap<>();
        for (AttrSpec a : attrs) m.put(a.name(), a);
        return new TagSpec(tag, kind, m, false);
    }

    /** 아무 속성이나 받는 태그(매개변수). */
    public static TagSpec open(String tag, Kind kind) { return new TagSpec(tag, kind, Map.of(), true); }

    /** 화면에 그려지는 요소인지(공통 속성·CSS 속성을 받는다). */
    public boolean visual() { return kind != Kind.META; }

    public AttrSpec attr(String name) { return name == null ? null : attrs.get(name.toLowerCase(Locale.ROOT)); }
}
