package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.doc.TagSpec.AttrSpec;
import dev.magyul.betteruiux.core.doc.TagSpec.Kind;
import dev.magyul.betteruiux.core.doc.TagSpec.Type;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 알려진 UIML 태그와 속성 목록. 내장 태그는 여기 고정되어 있고, 모드는 {@link UiWidgets#register(String, java.util.function.Function, TagSpec)}
 * 로 자기 태그의 설명을 더한다(설명 없이 등록한 태그는 알려진 태그로만 보고 속성은 검사하지 않는다).
 *
 * <p>{@code rich-text mc-viewer mod-widgets item-slot item-grid player-model} 은 백엔드가 그리지만 문서에 내장 태그로 안내되어 있어 여기에 둔다.
 */
public final class TagSpecs {
    private TagSpecs() {}

    /** 화면에 그려지는 모든 태그가 받는 속성(CSS 속성 이름 말고). */
    public static final Map<String, AttrSpec> COMMON = specs(
            AttrSpec.of("name", Type.STRING), AttrSpec.oneOf("type", "button", "submit", "reset"),
            AttrSpec.of("id", Type.STRING), AttrSpec.of("class", Type.STRING), AttrSpec.of("style", Type.STRING),
            AttrSpec.of("tooltip", Type.STRING), AttrSpec.of("context-menu", Type.STRING), AttrSpec.of("enabled", Type.BOOL), AttrSpec.of("visible", Type.BOOL),
            AttrSpec.of("onClick", Type.ACTION),
            AttrSpec.of("container-area", Type.BOOL));   // 컨테이너 대체 화면의 GUI 영역(screen-replace-plan 5.16): 어떤 요소든 영역이 될 수 있다

    /**
     * HTML 식으로 읽는 불리언 속성({@link dev.magyul.betteruiux.core.xml.UiNode#flagValue}, 결정 D9): {@code "false"} 가 아니면 참.
     * 작성 검사와 XSD 가 {@code checked="checked"} 처럼 속성 이름을 값으로 쓴 꼴도 받는다(대소문자는 실행처럼 가리지 않는다).
     * 여기 없는 불리언은 {@code ""}·true·false 만 받는다. {@code required}(폼·{@code :required}), {@code container-area}(컨테이너 화면)도 이렇게 읽는다.
     */
    public static final Set<String> HTML_FLAGS = Set.of("checked", "readonly", "required", "container-area");

    /** 예전 레이아웃 속성의 값(CSS 검사표에 없는 것). anchor 는 {@link #anchorOk} 로 따로 검사한다. */
    public static final Map<String, List<String>> LAYOUT_VALUES = Map.of(
            "justify", List.of("start", "center", "end", "space-between", "space-around", "space-evenly", "flex-start", "flex-end", "normal", "left", "right"),
            "justify-content", List.of("start", "center", "end", "space-between", "space-around", "space-evenly", "flex-start", "flex-end", "normal", "left", "right"),
            "align", List.of("start", "center", "end", "stretch", "flex-start", "flex-end", "baseline", "first baseline", "normal"),
            "align-items", List.of("start", "center", "end", "stretch", "flex-start", "flex-end", "baseline", "first baseline", "normal"),
            "align-self", List.of("auto", "start", "center", "end", "stretch", "flex-start", "flex-end", "baseline", "first baseline", "normal"));

    private static final Set<String> ANCHOR_WORDS = Set.of("top", "bottom", "left", "right", "center", "middle");

    /** 기준점: {@code top bottom left right center} 를 {@code -} 나 공백으로 이은 값(예: {@code top-left}, {@code center}). */
    public static boolean anchorOk(String v) {
        String low = v.trim().toLowerCase(Locale.ROOT);
        if (low.isEmpty()) return false;
        for (String w : low.split("[-\\s]+")) if (!ANCHOR_WORDS.contains(w)) return false;
        return true;
    }

    /** 어떤 태그에서든 검사하지 않는 속성: 앞붙이({@code data- aria- vanilla})와 XML 스키마 연결. */
    public static boolean alwaysAllowed(String lowName) {
        return lowName.startsWith("data-") || lowName.startsWith("aria-") || lowName.startsWith("vanilla")
                || lowName.equals("nonamespaceschemalocation") || lowName.equals("schemalocation")
                || lowName.startsWith("xmlns") || lowName.startsWith("xsi:") || lowName.startsWith("bind:");
    }

    private static final Map<String, TagSpec> BUILTIN = new LinkedHashMap<>();
    private static final Map<String, TagSpec> REGISTERED = new ConcurrentHashMap<>();

    private static void builtin(TagSpec s) { BUILTIN.put(s.tag(), s); }

    static {
        AttrSpec text = AttrSpec.of("text", Type.STRING);
        AttrSpec src = AttrSpec.of("src", Type.SRC);
        AttrSpec value = AttrSpec.of("value", Type.STRING);
        AttrSpec checked = AttrSpec.of("checked", Type.BOOL);
        AttrSpec onChange = AttrSpec.of("onChange", Type.ACTION);
        AttrSpec placeholder = AttrSpec.of("placeholder", Type.STRING);
        AttrSpec required = AttrSpec.of("required", Type.BOOL);     // <form> 이 검사하는 모든 입력(UiForms.INPUTS)
        AttrSpec readonly = AttrSpec.of("readonly", Type.BOOL);     // 글자 칸만 입력을 막는다
        AttrSpec numbering = AttrSpec.oneOf("numbering", "menu", "inventory");   // 칸 번호 체계(screen-replace-plan 8.2, 기본 menu)

        // 루트와 컨테이너
        builtin(TagSpec.of("screen", Kind.CONTAINER, AttrSpec.of("pause", Type.BOOL), AttrSpec.of("use", Type.STRING), AttrSpec.of("title", Type.STRING)));
        builtin(TagSpec.of("hud", Kind.CONTAINER, AttrSpec.of("hide", Type.STRING), AttrSpec.of("use", Type.STRING)));
        for (String t : List.of("panel", "row", "column", "stack", "tabs")) builtin(TagSpec.of(t, Kind.CONTAINER));
        builtin(TagSpec.of("scroll", Kind.CONTAINER, AttrSpec.oneOf("direction", "vertical", "horizontal")));
        builtin(TagSpec.of("list", Kind.CONTAINER, AttrSpec.of("each", Type.STRING), AttrSpec.of("as", Type.STRING), AttrSpec.of("index", Type.STRING),
                AttrSpec.of("key", Type.STRING), AttrSpec.of("item-height", Type.INT)));
        builtin(TagSpec.of("grid", Kind.CONTAINER, AttrSpec.of("columns", Type.INT)));
        builtin(TagSpec.of("tab", Kind.CONTAINER, AttrSpec.of("title", Type.STRING)));
        builtin(TagSpec.of("dialog", Kind.CONTAINER, AttrSpec.of("modal", Type.BOOL)));
        builtin(TagSpec.of("popover", Kind.CONTAINER, AttrSpec.of("for", Type.STRING), AttrSpec.of("open", Type.BOOL),
                AttrSpec.oneOf("placement", "bottom", "top", "left", "right")));
        builtin(TagSpec.of("form", Kind.CONTAINER, AttrSpec.of("onSubmit", Type.ACTION)));

        // 표시
        builtin(TagSpec.of("label", Kind.LEAF, text));
        builtin(TagSpec.of("button", Kind.LEAF, text));
        builtin(TagSpec.of("image", Kind.LEAF, src, AttrSpec.of("uv", Type.STRING), AttrSpec.of("tex", Type.STRING)));
        builtin(TagSpec.of("spacer", Kind.LEAF));
        builtin(TagSpec.of("separator", Kind.LEAF));
        builtin(TagSpec.of("item", Kind.LEAF, AttrSpec.of("item", Type.STRING), AttrSpec.of("count", Type.INT), AttrSpec.of("size", Type.STRING)));
        builtin(TagSpec.of("icon", Kind.LEAF, src, AttrSpec.of("item", Type.STRING), AttrSpec.of("size", Type.STRING), AttrSpec.of("uv", Type.STRING),
                AttrSpec.of("tex", Type.STRING)));
        builtin(TagSpec.of("progress", Kind.LEAF, AttrSpec.of("value", Type.NUMBER), AttrSpec.of("min", Type.NUMBER), AttrSpec.of("max", Type.NUMBER), text));

        // 입력
        builtin(TagSpec.of("checkbox", Kind.LEAF, text, checked, required, onChange));
        builtin(TagSpec.of("toggle", Kind.LEAF, text, checked, required, onChange));
        builtin(TagSpec.of("number", Kind.LEAF, AttrSpec.of("value", Type.NUMBER), AttrSpec.of("min", Type.NUMBER), AttrSpec.of("max", Type.NUMBER),
                AttrSpec.of("step", Type.NUMBER), readonly, required, onChange, AttrSpec.of("onSubmit", Type.ACTION)));   // readonly: code-issues 8.15-6
        builtin(TagSpec.of("radio", Kind.LEAF, text, checked, AttrSpec.of("group", Type.STRING), required, onChange));
        builtin(TagSpec.of("slider", Kind.LEAF, AttrSpec.of("min", Type.NUMBER), AttrSpec.of("max", Type.NUMBER), AttrSpec.of("step", Type.NUMBER),
                AttrSpec.of("value", Type.NUMBER), text, AttrSpec.of("show-value", Type.BOOL), required, onChange));
        builtin(TagSpec.of("textfield", Kind.LEAF, value, placeholder, AttrSpec.of("maxlength", Type.INT), readonly,
                required, onChange, AttrSpec.of("onSubmit", Type.ACTION)));
        builtin(TagSpec.of("textarea", Kind.LEAF, value, placeholder, AttrSpec.of("rows", Type.INT), AttrSpec.of("maxlength", Type.INT), readonly,
                required, onChange, AttrSpec.of("onSubmit", Type.ACTION)));
        builtin(TagSpec.of("color-input", Kind.LEAF, value, AttrSpec.of("alpha", Type.BOOL), required, onChange));
        builtin(TagSpec.of("keybind", Kind.LEAF, value, placeholder, required, onChange));
        builtin(TagSpec.of("select", Kind.LEAF, AttrSpec.of("options", Type.STRING), AttrSpec.of("values", Type.STRING), value, placeholder, required, onChange));

        // 영상·소리
        for (String t : List.of("video", "audio")) {
            builtin(TagSpec.of(t, Kind.LEAF, src, AttrSpec.of("autoplay", Type.BOOL), AttrSpec.of("loop", Type.BOOL), AttrSpec.of("muted", Type.BOOL),
                    AttrSpec.of("controls", Type.BOOL), AttrSpec.of("volume", Type.NUMBER), AttrSpec.of("poster", Type.SRC), AttrSpec.of("category", Type.STRING),
                    AttrSpec.of("playbackrate", Type.NUMBER), AttrSpec.of("preservespitch", Type.BOOL)));
        }

        // 백엔드가 그리는 내장 태그
        builtin(TagSpec.of("rich-text", Kind.LEAF, text, AttrSpec.of("json", Type.STRING), AttrSpec.of("max-lines", Type.INT), AttrSpec.of("shadow", Type.BOOL)));
        builtin(TagSpec.of("mc-viewer", Kind.LEAF, AttrSpec.oneOf("light", "3d", "flat", "entity")));
        builtin(TagSpec.of("mod-widgets", Kind.LEAF, AttrSpec.of("mod", Type.STRING), AttrSpec.of("exclude", Type.STRING),
                AttrSpec.oneOf("direction", "column", "row"), AttrSpec.of("fill", Type.BOOL)));
        // items="{바인딩}": 게임 메뉴가 아니라 스크립트·Java 가 준 목록으로 칸을 채운다(F10g-3, D32)
        builtin(TagSpec.of("item-slot", Kind.LEAF, AttrSpec.of("slot", Type.INT), numbering, AttrSpec.of("frame", Type.BOOL), AttrSpec.of("items", Type.STRING), AttrSpec.of("interactive", Type.BOOL), AttrSpec.of("pickup", Type.BOOL)));
        builtin(TagSpec.of("item-grid", Kind.LEAF, AttrSpec.of("from", Type.INT), AttrSpec.of("count", Type.INT), AttrSpec.of("columns", Type.INT),
                numbering, AttrSpec.of("frame", Type.BOOL), AttrSpec.of("items", Type.STRING), AttrSpec.of("interactive", Type.BOOL), AttrSpec.of("pickup", Type.BOOL)));
        builtin(TagSpec.of("player-model", Kind.LEAF, AttrSpec.of("scale", Type.INT)));

        // 문서 조립
        builtin(TagSpec.of("style", Kind.META, AttrSpec.of("type", Type.STRING), AttrSpec.of("scoped", Type.BOOL)));
        builtin(TagSpec.of("link", Kind.META, AttrSpec.of("rel", Type.STRING), AttrSpec.of("href", Type.SRC)));
        builtin(TagSpec.of("script", Kind.META, src, AttrSpec.of("type", Type.STRING)));
        builtin(TagSpec.of("slot", Kind.META, AttrSpec.of("name", Type.STRING)));
        for (String t : List.of("template", "use", "include", "fragment", "component")) builtin(TagSpec.open(t, Kind.META));
        builtin(TagSpec.of("import", Kind.META, AttrSpec.of("src", Type.SRC), AttrSpec.of("as", Type.STRING)));

        // 런타임 지시자(UiDirectives)
        builtin(TagSpec.of("for", Kind.META, AttrSpec.of("each", Type.STRING), AttrSpec.of("as", Type.STRING), AttrSpec.of("index", Type.STRING),
                AttrSpec.of("key", Type.STRING)));
        builtin(TagSpec.of("for-empty", Kind.META));
        builtin(TagSpec.of("if", Kind.META, AttrSpec.of("test", Type.STRING)));
        builtin(TagSpec.of("else-if", Kind.META, AttrSpec.of("test", Type.STRING)));
        builtin(TagSpec.of("else", Kind.META));
        builtin(TagSpec.of("shortcut", Kind.META, AttrSpec.of("key", Type.STRING), AttrSpec.of("onPress", Type.ACTION), AttrSpec.of("enabled", Type.BOOL)));
    }

    /** 내장 또는 등록된 태그의 설명. 모르는 태그면 null(설명 없이 등록한 모드 위젯 포함). */
    public static TagSpec get(String tag) {
        if (tag == null) return null;
        TagSpec s = BUILTIN.get(tag);
        return s != null ? s : REGISTERED.get(tag);
    }

    /** 문서에 쓸 수 있는 태그인지: 내장, 설명을 등록한 모드 태그, 설명 없이 등록한 모드 위젯. */
    public static boolean known(String tag) { return get(tag) != null || UiWidgets.has(tag); }

    /** 내장 태그 설명 전부(문서 순서). 스키마 생성과 테스트에 쓴다. */
    public static Collection<TagSpec> builtins() { return java.util.Collections.unmodifiableCollection(BUILTIN.values()); }

    /** 내장 태그인지(백엔드가 그리는 태그 포함). 모드가 이 태그로 위젯을 등록할 수 없다. */
    static boolean isBuiltin(String tag) { return tag != null && BUILTIN.containsKey(tag); }

    /** 알려진 태그 이름 전부(비슷한 이름 제안용). */
    static Set<String> names() {
        Set<String> out = new java.util.TreeSet<>(BUILTIN.keySet());
        out.addAll(REGISTERED.keySet());
        out.addAll(UiWidgets.tags());
        return out;
    }

    static void register(TagSpec spec) {
        if (BUILTIN.containsKey(spec.tag())) throw new IllegalArgumentException("built-in tag: " + spec.tag());
        REGISTERED.put(spec.tag(), spec);
    }

    static void unregister(String tag) { REGISTERED.remove(tag); }

    private static Map<String, AttrSpec> specs(AttrSpec... a) {
        Map<String, AttrSpec> m = new LinkedHashMap<>();
        for (AttrSpec s : a) m.put(s.name().toLowerCase(Locale.ROOT), s);
        return java.util.Collections.unmodifiableMap(m);
    }
}
