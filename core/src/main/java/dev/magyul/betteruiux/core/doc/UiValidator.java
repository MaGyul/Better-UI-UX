package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.TagSpec.AttrSpec;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * UIML 작성 검사: 모르는 태그·속성(비슷한 이름 제안)과 명백히 잘못된 값(참/거짓, 숫자, 정해진 값)을 경고로 알려 준다.
 * {@link UiExpander} 로 조립한 다음, 레이아웃 전에 한 번 돈다. 동작은 바꾸지 않는다(경고만, {@link UiDiagnostic#lint()}).
 *
 * <ul>
 *   <li>화면 태그는 {@link TagSpecs#COMMON} 과 모든 CSS 속성 이름({@link Stylesheet#KNOWN_PROPS})을 속성으로 받는다.</li>
 *   <li>{@code data-* aria-* vanilla*} 와 스키마 연결 속성은 검사하지 않는다.</li>
 *   <li>설명 없이 등록한 모드 위젯, 매개변수를 받는 태그({@code use include template fragment})는 속성을 검사하지 않는다.</li>
 *   <li>바인딩/매개변수가 든 값({@code {..}}, {@code ${..}})은 값 검사를 건너뛴다.</li>
 *   <li>속성 이름은 소문자로 찾되, 실행이 읽지 않는 철자({@code maxLength})와 XML 도구가 거절하는 {@code class:}·{@code style:} 는 알린다.</li>
 * </ul>
 */
public final class UiValidator {
    private final String docFile;
    private final String xml;
    private final List<UiDiagnostic> out;
    private final Set<String> seen = new HashSet<>();

    private UiValidator(String docFile, String xml, List<UiDiagnostic> out) {
        this.docFile = docFile == null ? "" : docFile;
        this.xml = xml;
        this.out = out;
    }

    /**
     * @param docFile 문서 파일(위치 표시용)
     * @param xml     문서 원문(이 문서에 적힌 요소의 코드 프레임용, 없으면 null)
     */
    public static void validate(UiNode root, String docFile, String xml, List<UiDiagnostic> out) {
        if (root == null) return;
        new UiValidator(docFile, xml, out).visit(root);
    }

    private void visit(UiNode n) {
        if (n.isText()) return;
        String tag = n.tag();
        TagSpec spec = TagSpecs.get(tag);
        if (spec == null && !UiWidgets.has(tag)) {
            String hint = Stylesheet.closest(tag, TagSpecs.names());
            warn(n, hint == null ? I18n.tr("better_uiux.xml.unknown_tag", tag) : I18n.tr("better_uiux.xml.unknown_tag_hint", tag, hint));
        } else if (spec != null && !spec.openAttrs()) {
            for (Map.Entry<String, String> a : n.attributes().entrySet()) checkAttr(n, spec, a.getKey(), a.getValue());
        }
        for (UiNode c : n.children()) visit(c);
    }

    private void checkAttr(UiNode n, TagSpec spec, String name, String value) {
        String low = name.toLowerCase(Locale.ROOT);
        checkFilters(n, low, value);
        if (TagSpecs.alwaysAllowed(low)) return;
        if (spec.visual() && (low.startsWith("class:") || low.startsWith("class.")) && low.length() > 6) {         // class.이름="식"
            colonPrefix(n, name);
            return;
        }
        if (spec.visual() && (low.startsWith("style:") || low.startsWith("style.")) && low.length() > 6) {         // style.속성="글자"
            String prop = low.substring(6);
            if (!prop.startsWith("--") && !Stylesheet.KNOWN_PROPS.contains(prop)) {
                String hint = Stylesheet.closest(prop, Stylesheet.KNOWN_PROPS);
                warn(n, hint == null ? I18n.tr("better_uiux.xml.unknown_attr", n.tag(), name)
                        : I18n.tr("better_uiux.xml.unknown_attr_hint", n.tag(), name, name.substring(0, 5) + "." + hint));   // 권하는 점 표기로
            } else {
                colonPrefix(n, name);
            }
            return;
        }
        AttrSpec a = spec.attr(low);
        boolean common = a == null && spec.visual() && TagSpecs.COMMON.containsKey(low);
        if (common) a = TagSpecs.COMMON.get(low);
        boolean css = spec.visual() && Stylesheet.KNOWN_PROPS.contains(low);
        if (a == null && !css) {
            String hint = Stylesheet.closest(low, own(spec));        // 이 태그만의 속성을 먼저(stpe → step, size 가 아니라)
            if (hint == null) hint = Stylesheet.closest(low, candidates(spec));
            warn(n, hint == null ? I18n.tr("better_uiux.xml.unknown_attr", n.tag(), name)
                    : I18n.tr("better_uiux.xml.unknown_attr_hint", n.tag(), name, hint));
            return;
        }
        // 이름은 소문자로 찾았지만 위젯은 정해진 철자만 읽는다(maxLength, readOnly 는 무시된다, 결정 D10). 선언한 철자와 그 소문자
        // (onClick·onclick 은 둘 다 읽는다)만 받는다. 선언하지 않은 CSS 속성 이름(Color)은 스타일로 들어가며 소문자로 바뀌어 그대로 동작한다.
        // 소문자 꼴은 내장 태그와 공통 속성만 받는다: 두 철자를 다 읽는 것은 내장 위젯이고, 모드 위젯은 UiElement.attr 로 선언한 철자만 읽는다.
        boolean lowerOk = common || TagSpecs.isBuiltin(n.tag());
        if (a != null && !name.equals(a.name()) && !(lowerOk && name.equals(a.name().toLowerCase(Locale.ROOT)))) {
            warn(n, I18n.tr("better_uiux.xml.attr_case", n.tag(), name, a.name()));
            return;
        }
        if (value == null || value.contains("{")) return;          // {바인딩}, ${매개변수}: 그릴 때/조립할 때 정해진다
        String problem = a != null ? problem(a, value) : cssProblem(low, value);
        if (problem == null && n.tag().equals("shortcut") && low.equals("key") && Shortcuts.parse(value) == null) {
            problem = I18n.tr("better_uiux.xml.value.shortcut");
        }
        if (problem != null) warn(n, I18n.tr("better_uiux.xml.bad_value", n.tag(), name, value, problem));
    }

    /** 값 안의 {@code {식 | 필터}} 와 지시자 식에서 모르는 필터를 찾는다. */
    private void checkFilters(UiNode n, String low, String value) {
        if (value == null || value.indexOf('|') < 0) return;
        List<String> bodies = new java.util.ArrayList<>();
        int i = 0;
        while (true) {
            int open = value.indexOf('{', i);
            if (open < 0) break;
            int close = value.indexOf('}', open + 1);
            if (close < 0) break;
            bodies.add(value.substring(open + 1, close));
            i = close + 1;
        }
        boolean exprAttr = low.equals("test") || low.equals("each") || low.equals("key") || low.startsWith("class:") || low.startsWith("class.");
        if (bodies.isEmpty() && exprAttr) bodies.add(value);                          // test="hp | round" 처럼 중괄호 없는 식(보통 글자는 아님)
        for (String body : bodies) {
            BindExpr e = BindExpr.tryParse(body.trim());
            if (e == null) continue;
            for (String f : e.filters()) {
                if (BindFilters.has(f)) continue;
                String hint = Stylesheet.closest(f, BindFilters.builtinNames());
                warn(n, hint == null ? I18n.tr("better_uiux.xml.unknown_filter", f) : I18n.tr("better_uiux.xml.unknown_filter_hint", f, hint));
            }
        }
    }

    /**
     * {@code class:이름}·{@code style:속성}: 게임은 받지만 XML 도구(XSD, IDE)는 {@code class:} 를 선언하지 않은 네임스페이스 접두어로 보고
     * 오류를 낸다. 뜻이 같은 점 표기({@code class.이름})가 표준이다(결정 D25). 점 표기는 그대로 지나간다.
     */
    private void colonPrefix(UiNode n, String name) {
        if (name.charAt(5) != ':') return;
        warn(n, I18n.tr("better_uiux.xml.colon_prefix", n.tag(), name, name.substring(0, 5) + "." + name.substring(6)));
    }

    private static Set<String> own(TagSpec spec) {
        Set<String> c = new TreeSet<>();
        for (AttrSpec a : spec.attrs().values()) c.add(a.name());
        return c;
    }

    /** 이 태그에서 쓸 수 있는 속성 이름 전부(비슷한 이름 제안용). */
    private static Set<String> candidates(TagSpec spec) {
        Set<String> c = new TreeSet<>();
        for (AttrSpec a : spec.attrs().values()) c.add(a.name());
        if (spec.visual()) {
            for (AttrSpec a : TagSpecs.COMMON.values()) c.add(a.name());
            c.addAll(Stylesheet.KNOWN_PROPS);
        }
        return c;
    }

    /**
     * HTML 식으로 읽는 불리언 속성({@link TagSpecs#HTML_FLAGS}, {@link UiNode#flagValue}): 엔진은 {@code "false"} 가 아닌 값을 모두 참으로 읽으므로,
     * 흔한 꼴({@code ""}, true, false, 속성 이름)이 아닌 값({@code checked="no"}, {@code "0"})은 "참으로 읽힌다" 고 알린다(결정 D9).
     * 속성 이름 값은 HTML 식 불리언만 받는다({@code frame="frame"} 은 아니다): XSD({@link UimlSchema})와 같다. 대소문자는 둘 다 가리지 않는다.
     */
    static String problem(AttrSpec a, String value) {
        String v = value.trim();
        boolean flag = TagSpecs.HTML_FLAGS.contains(a.name());
        return switch (a.type()) {
            case BOOL -> v.isEmpty() || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("false") || flag && v.equalsIgnoreCase(a.name()) ? null
                    : flag && UiNode.flagValue(v) ? I18n.tr("better_uiux.xml.value.flag_true") : I18n.tr("better_uiux.xml.value.bool");
            case NUMBER -> number(v) ? null : I18n.tr("better_uiux.xml.value.number");
            case INT -> v.matches("[+-]?\\d+") ? null : I18n.tr("better_uiux.xml.value.int");
            case ENUM -> oneOf(v, a.values());
            default -> null;
        };
    }

    private static String cssProblem(String prop, String value) {
        if (prop.equals("anchor")) return TagSpecs.anchorOk(value) ? null : I18n.tr("better_uiux.xml.value.anchor");
        List<String> legacy = TagSpecs.LAYOUT_VALUES.get(prop);
        if (legacy != null) return oneOf(value.trim(), legacy);
        return Stylesheet.valueProblem(prop, value);
    }

    private static String oneOf(String v, List<String> values) {
        String low = v.toLowerCase(Locale.ROOT);
        if (values.contains(low) || Set.of("inherit", "initial", "unset").contains(low) || low.contains("var(")) return null;
        String allowed = String.join(", ", values);
        String hint = Stylesheet.closest(low, values);
        return hint == null ? I18n.tr("better_uiux.style.value.allowed", allowed) : I18n.tr("better_uiux.xml.value.enum_hint", hint, allowed);
    }

    private static boolean number(String v) {
        if (v.isEmpty()) return false;
        try {
            return Double.isFinite(Double.parseDouble(v));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void warn(UiNode at, String message) {
        String file = at.sourceFile() != null ? at.sourceFile() : docFile;
        UiDiagnostic d = UiDiagnostic.lintWarning(UiDiagnostic.Kind.XML, message);
        if (at.sourceLine() > 0) {
            d = d.at(SourcePos.of(file, at.sourceLine()));
            if (at.sourceFile() == null) d = d.withFrameFrom(xml);
        }
        if (seen.add(d.key())) out.add(d);                          // 템플릿을 여러 번 써도 같은 자리의 경고는 한 번만
    }
}
