package dev.magyul.betteruiux.core.style;

import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.anim.Keyframes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CSS 유사 스타일시트. 지원: {@code selector, selector { prop: value; }}, 주석 {@code /* *}{@code /}, {@code !important},
 * 변수({@code --name}, {@code var()}), {@code @keyframes}. 그 밖의 {@code @규칙}은 무시하고 경고만 남긴다.
 * 잘못된 규칙은 건너뛰고 {@link #warnings()} 에 기록하는 관대한 파서다(편집 중 깨진 CSS 한 줄이 화면 전체를 막지 않도록).
 */
public final class Stylesheet {
    public record Declaration(String prop, String value, boolean important) {}

    /** {@code media}: 이 규칙을 감싼 {@code @media}(및 {@code @import ... 미디어}) 조건들. 모두 참일 때만 적용. */
    public record Rule(Selector selector, List<Declaration> declarations, List<MediaQuery> media) {
        public Rule(Selector selector, List<Declaration> declarations) { this(selector, declarations, List.of()); }

        public boolean appliesTo(int viewW, int viewH) {
            for (MediaQuery q : media) if (!q.matches(viewW, viewH)) return false;
            return true;
        }
    }

    /** {@code @import "x.uicss" [미디어]}: 로더가 파일을 찾아 이 시트보다 앞에 끼워 넣는다. */
    public record Import(String href, List<MediaQuery> media) {}

    private static final int MAX_NESTING = 8;

    /** 엔진이 읽는 속성들(+ 위젯이 쓰는 속성). {@code @supports} 판정과 "알 수 없는 속성" 경고에 쓴다. */
    public static final java.util.Set<String> KNOWN_PROPS = java.util.Set.of(
            // 크기·배치
            "width", "height", "min-width", "max-width", "min-height", "max-height", "box-sizing", "aspect-ratio",
            "margin", "margin-top", "margin-right", "margin-bottom", "margin-left",
            "padding", "padding-top", "padding-right", "padding-bottom", "padding-left",
            "gap", "row-gap", "column-gap", "grid-gap", "justify", "justify-content", "align", "align-items", "align-self",
            "justify-self", "grow", "flex-grow", "flex-shrink", "flex-basis", "flex", "flex-wrap", "flex-direction", "align-content", "order",
            "anchor", "x", "y", "position", "top", "right", "bottom", "left", "z-index", "display", "visible", "overflow",
            "columns", "grid-template-columns", "grid-template-rows", "grid-column", "grid-row",
            "grid-template-areas", "grid-area", "grid-auto-flow", "grid-auto-rows", "grid-auto-columns",
            "grid-row-start", "grid-row-end", "grid-column-start", "grid-column-end",
            "place-items", "place-content", "place-self", "justify-items",
            // 모양
            "background", "background-color", "background-image", "border", "border-width", "border-color", "border-style",
            "border-top", "border-right", "border-bottom", "border-left",
            "border-top-width", "border-right-width", "border-bottom-width", "border-left-width",
            "border-top-color", "border-right-color", "border-bottom-color", "border-left-color",
            "border-radius", "border-top-left-radius", "border-top-right-radius", "border-bottom-right-radius",
            "border-bottom-left-radius", "box-shadow", "outline", "outline-width", "outline-color", "outline-style",
            "outline-offset", "opacity", "cursor", "backdrop", "tint", "src", "uv", "tex", "item", "count", "size",
            "translate-x", "translate-y", "scale", "rotate", "transition", "animation", "animation-play-state",
            "pointer-events", "visibility", "accent-color", "scrollbar-color", "scrollbar-width",
            "transform", "transform-origin", "translate", "filter", "backdrop-filter", "clip-path",
            "counter-reset", "counter-increment", "counter-set",
            "background-size", "background-position", "background-repeat", "background-origin", "background-clip",
            "object-fit", "object-position", "image-shader",
            "border-image", "border-image-source", "border-image-slice", "border-image-width", "border-image-outset", "border-image-repeat",
            "transition-property", "transition-duration", "transition-timing-function", "transition-delay",
            "animation-name", "animation-duration", "animation-timing-function", "animation-delay",
            "animation-iteration-count", "animation-direction", "animation-fill-mode",
            "font", "text-indent", "word-break", "overflow-wrap", "word-wrap", "text-decoration-color", "text-decoration-style",
            // 글자
            "color", "shadow", "text-shadow", "text-align", "font-size", "font-style", "font-family", "font-weight", "line-height", "letter-spacing",
            "vertical-align", "white-space", "text-transform", "text-overflow", "text-decoration", "text-decoration-line",
            "text", "content",
            // 상태·위젯
            "hover-background", "pressed-background", "disabled-background", "bar-color", "fill-color", "check-color",
            "use", "block-size", "block-tint", "enabled", "checked", "value", "min", "max", "step", "maxlength",
            "placeholder", "options", "group", "title", "tooltip", "modal", "onclick", "onchange", "onsubmit");

    /** 속성 값의 자동 완성 후보(열거형 속성은 가능한 값 전부, 그 밖에는 흔한 값). 알 수 없는 속성이면 빈 목록. */
    public static java.util.List<String> valueSuggestions(String prop) { return PropValues.suggest(prop == null ? "" : prop.trim()); }

    /**
     * 선언 하나를 검사해 사람이 읽을 경고를 돌려준다(문제가 없으면 null): 모르는 속성(비슷한 이름 제안)이거나 알려진 속성의 값이 명백히 잘못된 경우.
     * 에디터가 규칙을 고칠 때 바로 알려 주는 데 쓴다.
     */
    public static String lint(String prop, String value) {
        if (prop == null || prop.isBlank()) return null;
        String p = prop.trim();
        String hint = unknownHint(p);
        if (hint == null) return I18n.tr("better_uiux.style.unknown_property", p);
        if (!hint.isEmpty()) return I18n.tr("better_uiux.style.unknown_property_hint", p, hint);
        String bad = PropValues.check(p, value);
        return bad == null ? null : I18n.tr("better_uiux.style.bad_value", p, value.trim(), bad);
    }

    /** 모르는 속성이면 가장 비슷한 알려진 이름(편집 거리 2 이하), 없으면 null; 알려진 속성이면 빈 문자열. */
    static String unknownHint(String prop) {
        if (prop.startsWith("--") || prop.startsWith("-") || KNOWN_PROPS.contains(prop)) return "";
        return closest(prop, KNOWN_PROPS);
    }

    /** {@code word} 와 가장 비슷한 후보(편집 거리 2 이하), 없으면 null. UIML 검사(모르는 태그·속성 제안)도 쓴다. */
    public static String closest(String word, java.util.Collection<String> candidates) {
        String best = null;
        int bestD = 3;
        for (String k : candidates) {
            int d = distance(word, k);
            if (d < bestD || (d == bestD && best != null && k.compareTo(best) < 0)) {
                bestD = d;
                best = k;
            }
        }
        return best;
    }

    /** 알려진 속성의 값이 명백히 잘못되었으면 이유, 아니면(모르는 속성 포함) null. XML 속성 검사에 쓴다. */
    public static String valueProblem(String prop, String value) {
        if (prop == null || value == null) return null;
        return PropValues.check(prop.trim(), value);
    }

    /** 편집 거리(이웃한 두 글자 맞바꿈도 한 번: {@code widht → width}). */
    private static int distance(String a, String b) {
        int[] prev2 = new int[b.length() + 1], prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1], prev[j]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    cur[j] = Math.min(cur[j], prev2[j - 2] + 1);
                }
            }
            int[] t = prev2;
            prev2 = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    private final List<Rule> rules = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    /** 경고의 위치(시트 텍스트 기준 줄/열, 1부터, 모르면 0). {@link #warnings} 와 같은 순서. */
    private final List<int[]> warningPos = new ArrayList<>();
    private String text = "";            // 주석을 뺀(줄은 그대로인) 시트 텍스트
    private int[] lineStarts = {0};
    private final Map<String, Keyframes> keyframes = new LinkedHashMap<>();
    private final Map<String, CustomProperty> properties = new LinkedHashMap<>();
    private final List<Import> imports = new ArrayList<>();
    private final java.util.Set<String> warnedProps = new java.util.HashSet<>();
    private final java.util.Set<String> warnedValues = new java.util.HashSet<>();

    public List<Rule> rules() { return rules; }

    public List<Import> imports() { return imports; }

    public Map<String, Keyframes> keyframes() { return keyframes; }

    /** {@code @property} 로 등록한 사용자 정의 속성(이름 → 정의). */
    public Map<String, CustomProperty> properties() { return properties; }

    public List<String> warnings() { return warnings; }

    /**
     * 경고를 위치가 붙은 진단으로.
     *
     * @param file        시트 파일 경로(문서 안 {@code <style>} 이면 문서 경로)
     * @param lineOffset  시트 1번째 줄 앞에 있는 파일의 줄 수({@code <style>} 이 시작한 줄 - 1, 따로 된 파일이면 0)
     * @param frameSource 코드 프레임을 뽑을 파일 전체 텍스트(null 이면 프레임 없음)
     */
    public List<UiDiagnostic> diagnostics(String file, int lineOffset, String frameSource) {
        List<UiDiagnostic> out = new ArrayList<>();
        for (int i = 0; i < warnings.size(); i++) {
            int[] at = warningPos.get(i);
            int line = at[0] > 0 ? at[0] + lineOffset : 0;
            int col = at[0] == 1 && lineOffset > 0 ? 0 : at[1];                  // <style> 과 같은 줄이면 열은 정확하지 않다
            UiDiagnostic d = UiDiagnostic.warning(UiDiagnostic.Kind.CSS, warnings.get(i)).at(new SourcePos(file, line, col));
            out.add(d.withFrameFrom(frameSource));
        }
        return out;
    }

    /** 경고 하나. {@code offset} 은 주석을 뺀 시트 텍스트 안의 위치(모르면 -1). */
    private void warn(int offset, String message) {
        warnings.add(message);
        if (offset < 0) {
            warningPos.add(new int[] {0, 0});
            return;
        }
        int lo = 0, hi = lineStarts.length - 1;
        while (lo < hi) {                                     // offset 보다 작거나 같은 마지막 줄 시작
            int mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= offset) lo = mid; else hi = mid - 1;
        }
        warningPos.add(new int[] {lo + 1, offset - lineStarts[lo] + 1});
    }

    /** 공백을 건너뛴 첫 글자 위치(선택자/선언의 시작). */
    private static int skipWs(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    public static Stylesheet parse(String css) { return parse(css, List.of()); }

    /** @param baseMedia 이 시트 전체에 걸리는 조건(예: {@code @import "a.uicss" (min-width: 300px)}) */
    public static Stylesheet parse(String css, List<MediaQuery> baseMedia) {
        Stylesheet sheet = new Stylesheet();
        sheet.text = stripComments(css == null ? "" : css);
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < sheet.text.length(); i++) if (sheet.text.charAt(i) == '\n') starts.add(i + 1);
        sheet.lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
        sheet.parseBlock(sheet.text, baseMedia, 0, 0, false);
        return sheet;
    }

    /**
     * @param base      {@code s} 가 시트 텍스트의 어디서 시작하는지
     * @param synthetic {@code s} 가 중첩 규칙을 풀어 새로 만든 글자면 true: 이때 안의 경고 위치는 모두 {@code base}(원래 규칙 자리)
     */
    private void parseBlock(String s, List<MediaQuery> media, int depth, int base, boolean synthetic) {
        Stylesheet sheet = this;
        java.util.function.IntUnaryOperator at = local -> synthetic ? base : base + local;
        int i = 0, n = s.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= n) break;
            if (s.charAt(i) == '@') {                       // 블록이 없는 문장: @import / @charset / @namespace
                String word = s.substring(i, Math.min(n, i + 10)).toLowerCase();
                if (word.startsWith("@import") || word.startsWith("@charset") || word.startsWith("@namespace")) {
                    int semi = indexOfUnquoted(s, ';', i);     // 따옴표 안의 ';' '{' 는 건너뛴다(code-issues 8.12-4)
                    int brace = indexOfUnquoted(s, '{', i);
                    if (semi >= 0 && (brace < 0 || semi < brace)) {
                        sheet.statement(s.substring(i, semi).trim(), media, at.applyAsInt(i));
                        i = semi + 1;
                        continue;
                    }
                }
            }
            int open = indexOfUnquoted(s, '{', i);         // 선택자 [title="{"] 의 따옴표 안은 블록 시작이 아니다
            if (open < 0) {
                if (!s.substring(i).isBlank()) sheet.warn(at.applyAsInt(i), I18n.tr("better_uiux.style.warn.unclosed_rule", s.substring(i).trim()));
                break;
            }
            String selectorText = s.substring(i, open).trim();
            int ruleAt = at.applyAsInt(skipWs(s, i));
            int bodyAt = at.applyAsInt(open + 1);
            int close = matchingBrace(s, open);
            if (close < 0) {
                sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.missing_brace", selectorText));
                break;
            }
            String body = s.substring(open + 1, close);
            i = close + 1;
            if (selectorText.startsWith("@keyframes")) {
                sheet.parseKeyframes(selectorText.substring("@keyframes".length()).trim(), body, ruleAt, synthetic ? -1 : bodyAt);
                continue;
            }
            if (selectorText.toLowerCase().startsWith("@property")) {
                String name = selectorText.substring("@property".length()).trim();
                List<String> problems = new ArrayList<>();
                CustomProperty p = CustomProperty.parse(name, body, problems);
                if (p != null) sheet.properties.put(name, p);
                else sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.bad_property", name, String.join(", ", problems)));
                continue;
            }
            if (selectorText.toLowerCase().startsWith("@media")) {
                String cond = selectorText.substring("@media".length());
                try {
                    List<MediaQuery> inner = new ArrayList<>(media);
                    inner.add(MediaQuery.parse(cond));
                    if (depth >= MAX_NESTING) sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.media_too_deep"));
                    else sheet.parseBlock(body, inner, depth + 1, synthetic ? base : bodyAt, synthetic);
                } catch (IllegalArgumentException e) {
                    sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.media", e.getMessage()));
                }
                continue;
            }
            if (selectorText.toLowerCase().startsWith("@supports")) {
                if (depth >= MAX_NESTING) sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.supports_too_deep"));
                else if (supports(selectorText.substring("@supports".length()))) sheet.parseBlock(body, media, depth + 1, synthetic ? base : bodyAt, synthetic);
                continue;
            }
            if (selectorText.startsWith("@")) {
                sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.unsupported_at_rule", selectorText.split("[ \t\r\n]+")[0]));
                continue;
            }
            NestedCss.Split nestedSplit = NestedCss.split(body, 0);        // CSS 중첩: 본문 안의 규칙(&:hover { }, .child { }, @media { })은 따로 떼어 아래에서 평평하게 푼다
            List<Declaration> decls = parseDeclarations(nestedSplit.declarations());
            for (Declaration d : decls) {
                int propAt = body.indexOf(d.prop());
                int declAt = synthetic || propAt < 0 ? ruleAt : bodyAt + propAt;
                String hint = unknownHint(d.prop());
                if (hint != null && hint.isEmpty()) {                    // 알려진 속성: 값이 명백히 잘못됐으면 경고(값은 그대로 둔다)
                    String bad = PropValues.check(d.prop(), d.value());
                    if (bad != null && sheet.warnedValues.add(d.prop() + "=" + d.value())) {
                        sheet.warn(declAt, I18n.tr("better_uiux.style.warn.bad_value", d.prop(), d.value(), bad));
                    }
                    continue;
                }
                if (sheet.warnedProps.add(d.prop())) {
                    sheet.warn(declAt, hint == null ? I18n.tr("better_uiux.style.warn.unknown_property", d.prop()) : I18n.tr("better_uiux.style.warn.unknown_property_hint", d.prop(), hint));
                }
            }
            if (!decls.isEmpty() || nestedSplit.nested().isEmpty()) {
                for (String single : Selector.splitList(selectorText)) {
                    try {
                        sheet.rules.add(new Rule(Selector.parse(single.trim()), decls, media));
                    } catch (IllegalArgumentException e) {
                        sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.selector", e.getMessage()));
                    }
                }
            }
            for (NestedCss.Nested nst : nestedSplit.nested()) {
                if (depth >= MAX_NESTING) {
                    sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.rule_too_deep", selectorText));
                    break;
                }
                String pre = nst.prelude();
                String low = pre.toLowerCase();
                String generated;
                if (low.startsWith("@media") || low.startsWith("@supports")) {            // 규칙 안의 조건 블록: 그 안의 선언은 부모 선택자에 적용
                    generated = pre + " { " + selectorText + " { " + nst.body() + " } }";
                } else if (pre.startsWith("@")) {
                    sheet.warn(ruleAt, I18n.tr("better_uiux.style.warn.unsupported_nested_at_rule", pre.split("[ ]+")[0]));
                    continue;
                } else if (pre.isEmpty()) {
                    continue;
                } else {
                    generated = NestedCss.combine(selectorText, pre) + " { " + nst.body() + " }";
                }
                int preAt = synthetic ? -1 : body.indexOf(pre);
                sheet.parseBlock(generated, media, depth + 1, preAt < 0 ? ruleAt : bodyAt + preAt, true);   // 중첩 규칙의 경고는 그 규칙 자리로
            }
        }
    }

    /** {@code @import "a.uicss" [미디어];} 등 블록 없는 문장. */
    private void statement(String text, List<MediaQuery> media, int offset) {
        String low = text.toLowerCase();
        if (low.startsWith("@charset") || low.startsWith("@namespace")) return;
        String rest = text.substring("@import".length()).trim();
        String href;
        int end;
        if (rest.toLowerCase().startsWith("url(")) {
            int close = rest.indexOf(')');
            if (close < 0) { warn(offset, I18n.tr("better_uiux.style.warn.bad_import", text)); return; }
            href = unquote(rest.substring(4, close).trim());
            end = close + 1;
        } else if (rest.startsWith("\"") || rest.startsWith("'")) {
            int close = rest.indexOf(rest.charAt(0), 1);
            if (close < 0) { warn(offset, I18n.tr("better_uiux.style.warn.bad_import", text)); return; }
            href = rest.substring(1, close);
            end = close + 1;
        } else {
            warn(offset, I18n.tr("better_uiux.style.warn.bad_import", text));
            return;
        }
        List<MediaQuery> cond = new ArrayList<>(media);
        String cq = rest.substring(end).trim();
        if (!cq.isEmpty()) {
            try {
                cond.add(MediaQuery.parse(cq));
            } catch (IllegalArgumentException e) {
                warn(offset, I18n.tr("better_uiux.style.warn.import_media", e.getMessage()));
                return;
            }
        }
        imports.add(new Import(href, cond));
    }

    private static String unquote(String v) {
        if (v.length() >= 2 && (v.startsWith("\"") && v.endsWith("\"") || v.startsWith("'") && v.endsWith("'"))) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }

    // ---- @supports ----

    /** {@code (prop: value)}, {@code selector(S)}, {@code not}, {@code and}, {@code or} 를 지원한다. */
    static boolean supports(String condition) {
        List<String> t = CssMath.tokens(condition.trim());
        if (t.isEmpty()) return false;
        int[] pos = {0};
        boolean result = supportsTerm(t, pos);
        while (pos[0] < t.size()) {
            String op = t.get(pos[0]++).toLowerCase();
            if (pos[0] >= t.size()) return false;
            boolean next = supportsTerm(t, pos);
            if (op.equals("and")) result = result && next;
            else if (op.equals("or")) result = result || next;
            else return false;
        }
        return result;
    }

    private static boolean supportsTerm(List<String> t, int[] pos) {
        String tok = t.get(pos[0]++);
        if (tok.equalsIgnoreCase("not")) return pos[0] < t.size() && !supportsTerm(t, pos);
        String low = tok.toLowerCase();
        if (low.startsWith("selector(") && tok.endsWith(")")) {
            try {
                Selector.parse(tok.substring(9, tok.length() - 1));
                return true;
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        if (tok.startsWith("(") && tok.endsWith(")")) {
            String inner = tok.substring(1, tok.length() - 1).trim();
            int colon = topLevelColon(inner);
            if (colon > 0) {
                String prop = inner.substring(0, colon).trim().toLowerCase();
                String value = inner.substring(colon + 1).trim();
                return !value.isEmpty() && (KNOWN_PROPS.contains(prop) || prop.startsWith("--"));
            }
            return supports(inner);
        }
        return false;
    }

    private static int topLevelColon(String s) {
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == ':' && depth == 0) return i;
        }
        return -1;
    }

    /** {@code from {..} 50% {..} to {..}} 본문을 정지점 목록으로 읽는다. */
    private void parseKeyframes(String name, String body, int ruleAt, int bodyAt) {
        if (!name.matches("[A-Za-z_][A-Za-z0-9_-]*")) {
            warn(ruleAt, I18n.tr("better_uiux.style.warn.bad_keyframes_name", name));
            return;
        }
        List<Keyframes.Stop> stops = new ArrayList<>();
        int i = 0, n = body.length();
        while (i < n) {
            int open = indexOfUnquoted(body, '{', i);
            if (open < 0) break;
            int close = matchingBrace(body, open);
            if (close < 0) {
                warn(ruleAt, I18n.tr("better_uiux.style.warn.keyframes_missing_brace", name));
                break;
            }
            String stopList = body.substring(i, open).trim();
            Map<String, String> props = new LinkedHashMap<>();
            for (Declaration d : parseDeclarations(body.substring(open + 1, close))) props.put(d.prop(), d.value());
            for (String one : stopList.split(",")) {
                Double offset = stopOffset(one.trim().toLowerCase());
                if (offset == null) warn(bodyAt < 0 ? ruleAt : bodyAt + skipWs(body, i), I18n.tr("better_uiux.style.warn.keyframes_bad_stop", name, one.trim()));
                else stops.add(new Keyframes.Stop(offset, props));
            }
            i = close + 1;
        }
        if (stops.isEmpty()) warn(ruleAt, I18n.tr("better_uiux.style.warn.keyframes_no_stops", name));
        else keyframes.put(name, Keyframes.of(name, stops));
    }

    private static Double stopOffset(String s) {
        if (s.equals("from")) return 0.0;
        if (s.equals("to")) return 1.0;
        if (!s.endsWith("%")) return null;
        try {
            double v = Double.parseDouble(s.substring(0, s.length() - 1)) / 100.0;
            return v >= 0 && v <= 1 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code a: b; c: d !important} → 선언 목록. 괄호/따옴표 안의 ';' 는 구분자로 보지 않는다. */
    public static List<Declaration> parseDeclarations(String body) {
        List<Declaration> out = new ArrayList<>();
        if (body == null) return out;
        int depth = 0;
        int start = 0;
        for (int i = 0; i <= body.length(); i++) {
            char c = i < body.length() ? body.charAt(i) : ';';
            if (c == '"' || c == '\'') {
                i = stringEnd(body, i) - 1;
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth = Math.max(0, depth - 1);
            } else if (c == ';' && depth == 0) {
                addDeclaration(out, body.substring(start, i));
                start = i + 1;
            }
        }
        return out;
    }

    /** 선언의 속성 이름을 맞춘다. {@code --변수} 이름은 CSS 처럼 대소문자를 구분하므로 그대로 두고, 나머지는 소문자로 바꾼다. */
    public static String propName(String name) {
        String n = name.trim();
        return n.startsWith("--") ? n : n.toLowerCase(java.util.Locale.ROOT);
    }

    private static void addDeclaration(List<Declaration> out, String text) {
        int colon = text.indexOf(':');
        if (colon <= 0) return;
        String prop = propName(text.substring(0, colon));
        String value = text.substring(colon + 1).trim();
        boolean important = false;
        if (value.toLowerCase().endsWith("!important")) {
            important = true;
            value = value.substring(0, value.length() - "!important".length()).trim();
        }
        if (prop.isEmpty() || value.isEmpty()) return;
        out.add(new Declaration(prop, value, important));
    }

    /**
     * {@code i} 의 따옴표({@code "} 또는 {@code '})로 시작한 문자열이 끝난 다음 위치. 역슬래시 뒤 글자는 문자열의 일부로 건너뛴다.
     * 닫히지 않은 문자열은 CSS 처럼 이스케이프되지 않은 줄바꿈(그 위치를 돌려준다) 또는 글 끝에서 끝난다.
     * 에디터의 규칙 읽기({@code edit.StyleText})도 이것을 써서 엔진과 같은 곳에서 문자열을 끝낸다.
     */
    public static int stringEnd(CharSequence s, int i) {
        char quote = s.charAt(i);
        int n = s.length();
        for (int k = i + 1; k < n; k++) {
            char c = s.charAt(k);
            if (c == '\\') k++;
            else if (c == quote) return k + 1;
            else if (c == '\n') return k;
        }
        return n;
    }

    /** 주석을 지운다. 따옴표 문자열 안의 {@code /*} 는 주석이 아니므로 그대로 둔다({@code content: "/*"}). */
    private static String stripComments(String css) {
        StringBuilder sb = new StringBuilder(css.length());
        int i = 0;
        while (i < css.length()) {
            char c = css.charAt(i);
            if (c == '"' || c == '\'') {
                int end = stringEnd(css, i);
                sb.append(css, i, end);
                i = end;
            } else if (css.startsWith("/*", i)) {
                int end = css.indexOf("*/", i + 2);
                if (end < 0) break;
                for (int k = i; k < end; k++) if (css.charAt(k) == '\n') sb.append('\n');   // 줄 번호가 어긋나지 않게 줄바꿈은 남긴다
                i = end + 2;
            } else {
                sb.append(css.charAt(i++));
            }
        }
        return sb.toString();
    }

    /** {@code open} 의 '{' 를 닫는 '}' 위치. 따옴표 문자열 안의 중괄호는 세지 않는다({@code content: "}"}). */
    /** {@code from} 부터 따옴표 밖의 {@code ch} 자리(없으면 -1). */
    private static int indexOfUnquoted(String s, char ch, int from) {
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\'') i = stringEnd(s, i) - 1;
            else if (c == ch) return i;
        }
        return -1;
    }

    private static int matchingBrace(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\'') i = stringEnd(s, i) - 1;
            else if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i;
        }
        return -1;
    }
}
