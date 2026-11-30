package dev.magyul.betteruiux.core.edit;

import dev.magyul.betteruiux.core.edit.XmlSource.Element;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.LayoutEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 속성 패널의 모델: 어떤 요소에 어떤 행(이름, 값, 종류, 선택지)이 보이는지. 그리기/입력과 무관한 순수 변환이다. */
final class PropertyModel {
    private PropertyModel() {}

    /** 화면에 보이는 이름이 따로 있는 속성들. 이름은 번역 키 {@code better_uiux.editor.prop.<소문자, '-' 는 '_'>} 에서 읽는다. */
    static final Set<String> LABELED = Set.of(
            "tag", "text", "onClick", "src", "width", "height", "margin", "padding", "anchor", "gap", "justify", "align", "background", "color",
            "border", "border-color", "opacity", "use", "visible", "enabled", "checked", "align-self", "onChange", "onSubmit", "value", "min", "max",
            "step", "maxlength", "placeholder", "options", "group", "columns", "title", "item", "count", "size", "min-width", "max-width",
            "min-height", "max-height", "box-sizing", "position", "z-index", "grow", "flex-shrink", "order", "flex-wrap", "grid-template-columns",
            "grid-template-rows", "grid-column", "grid-row", "font-size", "font-weight", "line-height", "letter-spacing", "text-align",
            "vertical-align", "white-space", "text-transform", "text-overflow", "text-decoration", "border-style", "border-radius", "box-shadow",
            "outline-width", "outline-color", "outline-offset", "bar-color", "fill-color", "check-color", "tooltip", "modal", "light");
    static final Set<String> COLOR_KEYS = java.util.Set.of("background", "color", "border-color", "bar-color", "fill-color", "check-color", "outline-color");

    static final Set<String> ATTR_KEYS = Set.of("id", "class", "onClick", "src", "text", "onChange", "onSubmit", "value", "checked",
            "min", "max", "step", "maxlength", "placeholder", "options", "group", "columns", "title", "item", "count", "size", "tooltip", "enabled", "modal", "light");

    enum Kind { TEXT, ENUM, BOOL, NUMBER, COLOR, HEADER }

    record PropRow(String label, String key, String value, boolean editable, Kind kind, List<String> options) {
        PropRow(String label, String key, String value, boolean editable) {
            this(label, key, value, editable, Kind.TEXT, List.of());
        }
    }

    static final Map<String, List<String>> ENUMS = Map.ofEntries(
            Map.entry("anchor", List.of("top-left", "top", "top-right", "left", "center", "right", "bottom-left", "bottom", "bottom-right")),
            Map.entry("justify", List.of("start", "center", "end", "space-between", "space-around", "space-evenly")),
            Map.entry("align", List.of("start", "center", "end", "stretch")),
            Map.entry("align-self", List.of("start", "center", "end", "stretch")),
            Map.entry("text-align", List.of("left", "center", "right")),
            Map.entry("overflow", List.of("visible", "hidden", "clip")),
            Map.entry("box-sizing", List.of("border-box", "content-box")),
            Map.entry("position", List.of("static", "relative", "absolute")),
            Map.entry("flex-wrap", List.of("nowrap", "wrap", "wrap-reverse")),
            Map.entry("font-weight", List.of("normal", "bold")),
            Map.entry("vertical-align", List.of("top", "middle", "bottom")),
            Map.entry("white-space", List.of("pre", "nowrap", "normal", "pre-wrap", "pre-line", "break-spaces")),
            Map.entry("text-transform", List.of("none", "uppercase", "lowercase", "capitalize")),
            Map.entry("text-overflow", List.of("clip", "ellipsis")),
            Map.entry("text-decoration", List.of("none", "underline", "line-through", "overline")),
            Map.entry("border-style", List.of("solid", "dashed", "dotted", "double", "none")));
    /** 값이 참/거짓인 속성과 그 기본값. */
    static final Map<String, Boolean> BOOLS = Map.of("checked", false, "enabled", true, "visible", true, "shadow", true, "modal", true);
    static final Set<String> NUMBERS = Set.of("width", "height", "gap", "border", "x", "y", "opacity", "min", "max", "step", "maxlength", "columns", "count", "size",
            "min-width", "max-width", "min-height", "max-height", "z-index", "grow", "flex-shrink", "order", "font-size",
            "letter-spacing", "outline-width", "outline-offset");

    /**
     * {@code <video>}/{@code <audio>} 의 켬/끔 속성과 속성이 없을 때의 값(F10g-2, D31). {@code <video>} 는 속성이 없으면 자동·반복 재생 + 음소거,
     * {@code <audio>} 는 HTML 처럼 꺼짐이다({@code MediaPlayers.applyAttributes} 와 같다). 전에는 패널이 글자 칸이라 비면 꺼진 것처럼 보였다.
     */
    static final Map<String, Boolean> VIDEO_FLAGS = Map.of("autoplay", true, "loop", true, "muted", true, "controls", false, "preservespitch", true);
    static final Map<String, Boolean> AUDIO_FLAGS = Map.of("autoplay", false, "loop", false, "muted", false, "controls", false, "preservespitch", true);

    /** 이 태그에서 이 켬/끔 속성이 없을 때의 값. */
    static boolean boolDefault(String tag, String key) {
        if ("video".equals(tag) && VIDEO_FLAGS.containsKey(key)) return VIDEO_FLAGS.get(key);
        if ("audio".equals(tag) && AUDIO_FLAGS.containsKey(key)) return AUDIO_FLAGS.get(key);
        return BOOLS.getOrDefault(key, false);
    }

    /** 미디어 켬/끔 속성인가(값 규칙이 {@code MediaAttrs.flag}: false/0/off/no 만 끔). */
    static boolean mediaFlag(String tag, String key) {
        return ("video".equals(tag) || "audio".equals(tag)) && VIDEO_FLAGS.containsKey(key);
    }

    static Kind kindOf(String key) {
        if (ENUMS.containsKey(key)) return Kind.ENUM;
        if (BOOLS.containsKey(key) || VIDEO_FLAGS.containsKey(key)) return Kind.BOOL;
        if (COLOR_KEYS.contains(key)) return Kind.COLOR;
        if (NUMBERS.contains(key)) return Kind.NUMBER;
        return Kind.TEXT;
    }

    /** 고급 속성 섹션의 id(헤더 키는 "§" + id, 보이는 이름은 번역 키 {@code better_uiux.editor.section.<id>}). 처음에는 접혀 있다. */
    static final String SEC_BOX = "box", SEC_TEXT = "text", SEC_FX = "fx";
    static final Set<String> DEFAULT_COLLAPSED = Set.of("§" + SEC_BOX, "§" + SEC_TEXT, "§" + SEC_FX);

    /** 구역 머리말: 키는 "§" + id(언어와 무관해서 접힘 상태를 기억하는 데 쓴다), 보이는 글자는 {@code label}. */
    static PropRow header(String id, String label) {
        return new PropRow(label, "§" + id, "", false, Kind.HEADER, List.of());
    }

    private static PropRow section(String id) { return header(id, I18n.tr("better_uiux.editor.section." + id)); }


    /** 선택한 요소의 속성 행들. {@code srcEl}/{@code srcSource} 는 원본 XML 의 그 요소(없으면 null). */
    static List<PropRow> rows(LayoutBox b, Element srcEl, XmlSource srcSource) {
        List<PropRow> rows = new ArrayList<>();
        if (srcEl != null && srcEl.tag.equals("use")) {         // 템플릿 사용: <use> 의 속성(매개변수)을 그대로 고친다
            rows.add(new PropRow(label("tag"), "", "use  #" + b.node.sourceIndex(), false));
            for (XmlSource.Attr a : srcEl.attrs()) rows.add(new PropRow(a.name, a.name, srcSource.attrValue(srcEl, a.name), true));
            return rows;
        }
        String tag = b.tag();
        boolean root = b.parent == null;
        rows.add(new PropRow(label("tag"), "", tag + "  #" + b.node.sourceIndex(), false));
        if (b.node.generated()) rows.add(new PropRow(I18n.tr("better_uiux.editor.prop.generated"), "", I18n.tr("better_uiux.editor.prop.generated_hint"), false));
        rows.add(attr(b, "id"));
        rows.add(attr(b, "class"));
        if (tag.equals("label") || tag.equals("button")) rows.add(new PropRow(label("text"), "text", LayoutEngine.rawText(b), true));
        if (tag.equals("button")) rows.add(attr(b, "onClick"));
        if (tag.equals("image") || tag.equals("video") || tag.equals("audio")) rows.add(attr(b, "src"));
        widgetRows(b, tag, rows);
        rows.add(section("layout"));
        if (!root) {
            rows.add(style(b, "width"));
            rows.add(style(b, "height"));
            rows.add(style(b, "margin"));
            if (!LayoutQueries.isFlow(b.parent)) {
                rows.add(style(b, "anchor"));
                rows.add(style(b, "x"));
                rows.add(style(b, "y"));
            }
        }
        if (!tag.equals("label") && !tag.equals("image") && !tag.equals("spacer")) rows.add(style(b, "padding"));
        if (tag.equals("row") || tag.equals("column")) {
            rows.add(style(b, "gap"));
            rows.add(style(b, "justify"));
            rows.add(style(b, "align"));
        }
        if (!root) rows.add(style(b, "visible"));
        rows.add(section("look"));
        rows.add(style(b, "background"));
        if (tag.equals("label") || tag.equals("button")) rows.add(style(b, "color"));
        rows.add(style(b, "border"));
        rows.add(style(b, "border-color"));
        rows.add(style(b, "opacity"));
        if (root) rows.add(style(b, "use"));
        else rows.add(attr(b, "tooltip"));

        // 고급 CSS 속성: 기본으로 접혀 있다(EditorController.collapsedSections)
        rows.add(section(SEC_BOX));
        rows.add(style(b, "min-width"));
        rows.add(style(b, "max-width"));
        rows.add(style(b, "min-height"));
        rows.add(style(b, "max-height"));
        rows.add(style(b, "box-sizing"));
        if (!root) {
            rows.add(style(b, "position"));
            rows.add(style(b, "z-index"));
            if (LayoutQueries.isFlow(b.parent) && !b.parent.tag().equals("grid")) {
                rows.add(style(b, "grow"));
                rows.add(style(b, "flex-shrink"));
                rows.add(style(b, "align-self"));
                rows.add(style(b, "order"));
            }
            if (b.parent.tag().equals("grid")) {
                rows.add(style(b, "grid-column"));
                rows.add(style(b, "grid-row"));
            }
        }
        if (tag.equals("row") || tag.equals("column")) rows.add(style(b, "flex-wrap"));
        if (tag.equals("grid")) {
            rows.add(style(b, "grid-template-columns"));
            rows.add(style(b, "grid-template-rows"));
        }
        if (tag.equals("label") || tag.equals("button")) {
            rows.add(section(SEC_TEXT));
            rows.add(style(b, "font-size"));
            rows.add(style(b, "font-weight"));
            rows.add(style(b, "line-height"));
            rows.add(style(b, "letter-spacing"));
            rows.add(style(b, "text-align"));
            rows.add(style(b, "vertical-align"));
            rows.add(style(b, "white-space"));
            rows.add(style(b, "text-transform"));
            rows.add(style(b, "text-overflow"));
            rows.add(style(b, "text-decoration"));
        }
        rows.add(section(SEC_FX));
        rows.add(style(b, "border-style"));
        rows.add(style(b, "border-radius"));
        rows.add(style(b, "box-shadow"));
        rows.add(style(b, "outline-width"));
        rows.add(style(b, "outline-color"));
        rows.add(style(b, "outline-offset"));
        return b.node.generated() ? sourceValues(rows, srcEl, srcSource) : rows;
    }

    /** 새 입력/레이아웃 태그에 맞는 속성 행. */
    static void widgetRows(LayoutBox b, String tag, List<PropRow> rows) {
        switch (tag) {
            case "icon" -> {
                rows.add(attr(b, "src"));
                rows.add(attr(b, "item"));
                rows.add(attr(b, "size"));
            }
            case "color-input" -> {
                rows.add(attr(b, "value"));
                rows.add(attr(b, "alpha"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
            }
            case "keybind" -> {
                rows.add(attr(b, "value"));
                rows.add(attr(b, "placeholder"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
            }
            case "textarea" -> {
                rows.add(attr(b, "value"));
                rows.add(attr(b, "placeholder"));
                rows.add(numRow(b, "rows"));
                rows.add(numRow(b, "maxlength"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
                rows.add(attr(b, "onSubmit"));
            }
            case "number" -> {
                rows.add(attr(b, "value"));
                rows.add(numRow(b, "min"));
                rows.add(numRow(b, "max"));
                rows.add(numRow(b, "step"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
                rows.add(attr(b, "onSubmit"));
            }
            case "checkbox", "radio", "toggle" -> {
                rows.add(style(b, "check-color"));
                rows.add(attr(b, "text"));
                rows.add(attr(b, "checked"));
                if (tag.equals("radio")) rows.add(attr(b, "group"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
            }
            case "slider" -> {
                rows.add(style(b, "fill-color"));
                rows.add(attr(b, "value"));
                rows.add(numRow(b, "min"));
                rows.add(numRow(b, "max"));
                rows.add(numRow(b, "step"));
                rows.add(attr(b, "text"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
            }
            case "progress" -> {
                rows.add(style(b, "bar-color"));
                rows.add(attr(b, "value"));
                rows.add(numRow(b, "min"));
                rows.add(numRow(b, "max"));
                rows.add(attr(b, "text"));
            }
            case "textfield" -> {
                rows.add(attr(b, "value"));
                rows.add(attr(b, "placeholder"));
                rows.add(numRow(b, "maxlength"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
                rows.add(attr(b, "onSubmit"));
            }
            case "select" -> {
                rows.add(attr(b, "options"));
                rows.add(attr(b, "value"));
                rows.add(attr(b, "enabled"));
                rows.add(attr(b, "onChange"));
            }
            case "item" -> {
                rows.add(attr(b, "item"));
                rows.add(numRow(b, "count"));
                rows.add(numRow(b, "size"));
            }
            case "grid" -> rows.add(numRow(b, "columns"));
            case "tab" -> rows.add(attr(b, "title"));
            case "dialog" -> rows.add(attr(b, "modal"));
            case "mc-viewer" -> rows.add(attr(b, "light"));
            case "video", "audio" -> {
                rows.add(attr(b, "controls"));
                rows.add(attr(b, "autoplay"));
                rows.add(attr(b, "loop"));
                rows.add(attr(b, "muted"));
                rows.add(numRow(b, "volume"));
                rows.add(numRow(b, "playbackrate"));
                rows.add(attr(b, "preservespitch"));
                rows.add(attr(b, "category"));
                if (tag.equals("video")) rows.add(attr(b, "poster"));
            }
            default -> { }
        }
    }

    static PropRow numRow(LayoutBox b, String key) {
        String v = b.node.attr(key);
        return new PropRow(label(key), key, v == null ? "" : v, true, Kind.NUMBER, List.of());
    }

    /** 속성 행에 보이는 이름(지금 언어). 따로 이름이 없는 속성은 속성 이름 그대로. */
    static String label(String key) {
        if (!LABELED.contains(key)) return key;
        return I18n.tr("better_uiux.editor.prop." + key.toLowerCase(java.util.Locale.ROOT).replace('-', '_'));
    }

    static PropRow attr(LayoutBox b, String key) {
        String v = b.node.attr(key);
        Kind kind = kindOf(key);
        List<String> options = ENUMS.getOrDefault(key, List.of());
        if (kind == Kind.TEXT) {                                   // 표에 없는 속성은 태그 설명(TagSpecs)의 값 종류를 따른다
            dev.magyul.betteruiux.core.doc.TagSpec spec = dev.magyul.betteruiux.core.doc.TagSpecs.get(b.tag());
            dev.magyul.betteruiux.core.doc.TagSpec.AttrSpec a = spec == null ? null : spec.attr(key);
            if (a != null) {
                switch (a.type()) {
                    case BOOL -> kind = Kind.BOOL;
                    case NUMBER, INT -> kind = Kind.NUMBER;
                    case ENUM -> {
                        kind = Kind.ENUM;
                        options = a.values();
                    }
                    default -> { }
                }
            }
        }
        return new PropRow(label(key), key, v == null ? "" : v, true, kind, options);
    }

    /** {@code <for>} 로 펼친 요소: 속성 값은 런타임 값(반복 변수가 내부 별칭으로 바뀐 것) 대신 틀의 원문 값을 보여 준다. */
    static List<PropRow> sourceValues(List<PropRow> rows, Element srcEl, XmlSource srcSource) {
        if (srcEl == null || srcSource == null) return rows;
        List<PropRow> out = new ArrayList<>(rows.size());
        for (PropRow r : rows) {
            String key = r.key();
            if (!key.isEmpty() && !key.startsWith("§") && r.editable() && srcEl.attr(key) != null) {
                out.add(new PropRow(r.label(), key, srcSource.attrValue(srcEl, key), true, r.kind(), r.options()));
            } else {
                out.add(r);
            }
        }
        return out;
    }

    static PropRow style(LayoutBox b, String key) {
        String v = b.style.get(key);
        return new PropRow(label(key), key, v == null ? "" : v, true, kindOf(key), ENUMS.getOrDefault(key, List.of()));
    }

}
