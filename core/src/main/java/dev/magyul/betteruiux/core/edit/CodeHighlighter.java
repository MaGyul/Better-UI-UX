package dev.magyul.betteruiux.core.edit;

import java.util.ArrayList;
import java.util.List;

/**
 * 코드 에디터용 줄 단위 문법 색칠기. 줄 하나와 시작 상태를 받아 조각(span)과 끝 상태를 돌려준다.
 * 손으로 짠 스캐너라 정규식이나 부분 문자열을 만들지 않는다(span 목록만 할당).
 *
 * <p>상태(int) 인코딩 — 0 은 언제나 "보통":
 * <ul>
 *   <li>JS: bit0-3 = 모드(0 보통, 1 블록 주석, 2 템플릿 문자열, 3 템플릿 안 ${...} 식, 4 ${...} 식 안 블록 주석),
 *       bit4+ = ${...} 식 안의 중괄호 깊이.</li>
 *   <li>CSS: bit0 = 블록 주석 안, bit1 = 선언 값(`:` 뒤 `;` 전) 안, bit2+ = 중괄호 깊이.</li>
 *   <li>XML: bit0-3 = 모드(0 본문, 1 주석, 2 CDATA, 3 태그 안, 4 따옴표 속성값, 5 script/style 본문, 6 &lt;!...&gt; 선언),
 *       bit4 = `=` 뒤 값 기다림, bit5 = 속성값 따옴표가 ', bit6 = 지금 시작 태그가 script/style,
 *       bit7 = 그 대상이 style(아니면 script), bit8 = &lt;? ?&gt; 처리 지시문.</li>
 *   <li>GLSL: bit0 = 블록 주석 안.</li>
 *   <li>PLAIN: 항상 0.</li>
 * </ul>
 */
final class CodeHighlighter {
    enum Kind { TEXT, KEYWORD, STRING, NUMBER, COMMENT, TAG, ATTR, PUNCT, PROPERTY, SELECTOR, AT_RULE, LITERAL, ENTITY }

    /** 줄 안의 [start, end) 조각. */
    record Span(int start, int end, Kind kind) {}

    record Line(List<Span> spans, int endState) {}

    private CodeHighlighter() {}

    /** 한 줄 색칠. 조각은 겹치지 않고 0..length 를 빈틈없이 덮는다(빈 줄은 빈 목록). */
    static Line tokenize(CodeLang lang, String line, int state) {
        List<Span> out = new ArrayList<>();
        int end = run(lang, line, state, out);
        return new Line(out, end);
    }

    /** 줄마다 시작 상태. [i] = i 번째 줄 시작 상태, 길이 = 줄 수 + 1(마지막은 파일 끝 상태). */
    static int[] states(CodeLang lang, String[] lines) {
        int[] st = new int[lines.length + 1];
        for (int i = 0; i < lines.length; i++) st[i + 1] = run(lang, lines[i], st[i], null);
        return st;
    }

    private static int run(CodeLang lang, String s, int state, List<Span> out) {
        int len = s.length();
        int n = len;
        if (n > 0 && s.charAt(n - 1) == '\r') n--;
        int end = switch (lang) {
            case JS -> js(s, n, state, out);
            case CSS -> css(s, n, state, out);
            case XML -> xml(s, n, state, out);
            case GLSL -> glsl(s, n, state, out);
            case PLAIN -> { add(out, 0, n, Kind.TEXT); yield 0; }
        };
        add(out, n, len, Kind.TEXT);
        return end;
    }

    /** 조각 추가. 바로 앞 조각과 종류가 같으면 이어 붙인다. */
    private static void add(List<Span> out, int s, int e, Kind k) {
        if (out == null || e <= s) return;
        int last = out.size() - 1;
        if (last >= 0) {
            Span p = out.get(last);
            if (p.kind() == k && p.end() == s) {
                out.set(last, new Span(p.start(), e, k));
                return;
            }
        }
        out.add(new Span(s, e, k));
    }

    /** [from, n) 안에서 needle 위치, 없으면 -1. */
    private static int find(String s, String needle, int from, int n) {
        int k = s.indexOf(needle, from);
        return k >= 0 && k + needle.length() <= n ? k : -1;
    }

    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\r' || c == '\f' || c == '\u000B' || c == ' ';
    }

    private static boolean isDigit(char c) { return c >= '0' && c <= '9'; }

    private static boolean isHex(char c) { return isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'); }

    private static boolean isAlnum(char c) { return isDigit(c) || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'); }

    /** 따옴표 문자열 끝(닫는 따옴표 다음, 안 닫히면 n). from 은 여는 따옴표 다음. */
    private static int quoted(String s, int from, int n, char q) {
        int j = from;
        while (j < n) {
            char c = s.charAt(j);
            if (c == '\\') { j += 2; continue; }
            j++;
            if (c == q) return j;
        }
        return n;
    }

    // ---------------------------------------------------------------- JS

    private static final int JS_NORMAL = 0, JS_BLOCK = 1, JS_TEMPLATE = 2, JS_TEXPR = 3, JS_TEXPR_BLOCK = 4;

    private static final String[] KEYWORDS = {
            "let", "const", "var", "function", "return", "if", "else", "for", "while", "do", "switch", "case", "break",
            "continue", "new", "delete", "typeof", "instanceof", "in", "of", "class", "extends", "super", "this", "try",
            "catch", "finally", "throw", "async", "await", "yield", "import", "export", "default", "static", "get", "set",
            "void", "debugger", "with"};
    /** 뒤에 정규식이 올 수 있는 키워드. */
    private static final String[] EXPR_KEYWORDS = {
            "return", "typeof", "instanceof", "in", "of", "new", "delete", "void", "throw", "case", "do", "else", "yield", "await"};
    private static final String[] LITERALS = {"true", "false", "null", "undefined", "NaN", "Infinity"};
    private static final String[][] KW_BY_CHAR = bucket(KEYWORDS);
    private static final String[][] EXPR_BY_CHAR = bucket(EXPR_KEYWORDS);
    private static final String[][] LIT_BY_CHAR = bucket(LITERALS);

    private static String[][] bucket(String[] words) {
        String[][] b = new String[128][];
        for (String w : words) {
            int c = w.charAt(0);
            String[] old = b[c] == null ? new String[0] : b[c];
            String[] nw = java.util.Arrays.copyOf(old, old.length + 1);
            nw[old.length] = w;
            b[c] = nw;
        }
        return b;
    }

    private static boolean inBucket(String[][] b, String s, int from, int to) {
        char c = s.charAt(from);
        if (c >= 128 || b[c] == null) return false;
        int len = to - from;
        for (String w : b[c]) if (w.length() == len && s.regionMatches(from, w, 0, len)) return true;
        return false;
    }

    private static int js(String s, int n, int state, List<Span> out) {
        int mode = state & 0xF;
        if (mode > JS_TEXPR_BLOCK) mode = JS_NORMAL;
        int depth = state >>> 4;
        boolean regexOk = true; // 여기서 식이 시작될 수 있나(정규식 / 판정)
        boolean afterDot = false; // 바로 앞이 `.` → 키워드도 속성 이름
        int i = 0;
        while (i < n) {
            if (mode == JS_BLOCK || mode == JS_TEXPR_BLOCK) {
                int e = find(s, "*/", i, n);
                if (e < 0) { add(out, i, n, Kind.COMMENT); i = n; break; }
                add(out, i, e + 2, Kind.COMMENT);
                i = e + 2;
                mode = mode == JS_BLOCK ? JS_NORMAL : JS_TEXPR;
                continue;
            }
            if (mode == JS_TEMPLATE) {
                int st = i;
                while (i < n) {
                    char c = s.charAt(i);
                    if (c == '\\') { i += 2; continue; }
                    if (c == '`') { i++; mode = JS_NORMAL; depth = 0; break; }
                    if (c == '$' && i + 1 < n && s.charAt(i + 1) == '{') { i += 2; mode = JS_TEXPR; depth = 0; break; }
                    i++;
                }
                if (i > n) i = n;
                add(out, st, i, Kind.STRING);
                regexOk = mode == JS_TEXPR;
                afterDot = false;
                continue;
            }
            char c = s.charAt(i);
            if (isSpace(c)) {
                int j = i + 1;
                while (j < n && isSpace(s.charAt(j))) j++;
                add(out, i, j, Kind.TEXT);
                i = j;
                continue;
            }
            char nx = i + 1 < n ? s.charAt(i + 1) : 0;
            if (c == '/' && nx == '/') { add(out, i, n, Kind.COMMENT); i = n; break; }
            if (c == '/' && nx == '*') {
                int e = find(s, "*/", i + 2, n);
                if (e < 0) {
                    add(out, i, n, Kind.COMMENT);
                    i = n;
                    mode = mode == JS_TEXPR ? JS_TEXPR_BLOCK : JS_BLOCK;
                    break;
                }
                add(out, i, e + 2, Kind.COMMENT);
                i = e + 2;
                continue;
            }
            if (c == '/') {
                int e = regexOk ? regexEnd(s, i + 1, n) : -1;
                if (e > 0) {
                    add(out, i, e, Kind.STRING);
                    i = e;
                    regexOk = false;
                } else {
                    int j = nx == '=' ? i + 2 : i + 1;
                    add(out, i, j, Kind.PUNCT);
                    i = j;
                    regexOk = true;
                }
                afterDot = false;
                continue;
            }
            if (c == '\'' || c == '"') {
                int e = quoted(s, i + 1, n, c);
                add(out, i, e, Kind.STRING);
                i = e;
                regexOk = false;
                afterDot = false;
                continue;
            }
            if (c == '`') {
                if (mode == JS_TEXPR) { // 식 안 템플릿은 그 줄 안에서만
                    int e = quoted(s, i + 1, n, '`');
                    add(out, i, e, Kind.STRING);
                    i = e;
                    regexOk = false;
                } else {
                    add(out, i, i + 1, Kind.STRING);
                    i++;
                    mode = JS_TEMPLATE;
                }
                afterDot = false;
                continue;
            }
            if (isDigit(c) || (c == '.' && isDigit(nx))) {
                int e = jsNumber(s, i, n);
                add(out, i, e, Kind.NUMBER);
                i = e;
                regexOk = false;
                afterDot = false;
                continue;
            }
            if (c == '$' || c == '_' || Character.isJavaIdentifierStart(c)) {
                int j = i + 1;
                while (j < n && (Character.isJavaIdentifierPart(s.charAt(j)))) j++;
                Kind k = Kind.TEXT;
                regexOk = false;
                if (!afterDot) {
                    if (inBucket(KW_BY_CHAR, s, i, j)) {
                        k = Kind.KEYWORD;
                        regexOk = inBucket(EXPR_BY_CHAR, s, i, j);
                    } else if (inBucket(LIT_BY_CHAR, s, i, j)) {
                        k = Kind.LITERAL;
                    }
                }
                add(out, i, j, k);
                i = j;
                afterDot = false;
                continue;
            }
            // 구두점/연산자
            if (c == '{') {
                if (mode == JS_TEXPR) depth++;
                regexOk = true;
            } else if (c == '}') {
                if (mode == JS_TEXPR) {
                    if (depth == 0) { // ${...} 끝 → 템플릿으로
                        add(out, i, i + 1, Kind.STRING);
                        i++;
                        mode = JS_TEMPLATE;
                        afterDot = false;
                        continue;
                    }
                    depth--;
                }
                regexOk = true;
            } else {
                regexOk = c != ')' && c != ']';
            }
            afterDot = c == '.';
            add(out, i, i + 1, Kind.PUNCT);
            i++;
        }
        if (mode != JS_TEXPR && mode != JS_TEXPR_BLOCK) depth = 0;
        return mode | (Math.min(depth, 0xFFFF) << 4);
    }

    /** 정규식 리터럴 끝(플래그 포함), 그 줄에서 안 닫히면 -1. from 은 여는 / 다음. */
    private static int regexEnd(String s, int from, int n) {
        int j = from;
        boolean cls = false;
        if (j >= n) return -1;
        while (j < n) {
            char c = s.charAt(j);
            if (c == '\\') { j += 2; continue; }
            if (c == '[') cls = true;
            else if (c == ']') cls = false;
            else if (c == '/' && !cls) {
                if (j == from) return -1; // `//` 는 주석에서 걸러지지만 안전하게
                j++;
                while (j < n && Character.isLetter(s.charAt(j))) j++;
                return j;
            }
            j++;
        }
        return -1;
    }

    private static int jsNumber(String s, int i, int n) {
        int j = i;
        char c1 = i + 1 < n ? s.charAt(i + 1) : 0;
        if (s.charAt(i) == '0' && "xXbBoO".indexOf(c1) >= 0 && c1 != 0) {
            j += 2;
            while (j < n && (isHex(s.charAt(j)) || s.charAt(j) == '_')) j++;
        } else {
            while (j < n && (isDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
            if (j < n && s.charAt(j) == '.') {
                j++;
                while (j < n && (isDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
            }
            if (j < n && (s.charAt(j) == 'e' || s.charAt(j) == 'E')) {
                int k = j + 1;
                if (k < n && (s.charAt(k) == '+' || s.charAt(k) == '-')) k++;
                if (k < n && isDigit(s.charAt(k))) {
                    j = k;
                    while (j < n && (isDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                }
            }
        }
        if (j < n && s.charAt(j) == 'n') j++;
        return j;
    }

    // ---------------------------------------------------------------- CSS

    private static final int C_UNDECIDED = 0, C_SEL = 1, C_PROP = 2, C_VAL = 3, C_AT = 4;

    private static boolean cssIdent(char c) {
        return isAlnum(c) || c == '-' || c == '_' || c >= 128 || c == '\\';
    }

    // ---- GLSL(팩 셰이더, F10f) ----

    /** GLSL 키워드와 타입. */
    private static final java.util.Set<String> GLSL_KEYWORDS = java.util.Set.of(
            "if", "else", "for", "while", "do", "break", "continue", "return", "discard", "switch", "case", "default",
            "const", "uniform", "in", "out", "inout", "struct", "precision", "highp", "mediump", "lowp", "true", "false",
            "void", "bool", "int", "uint", "float", "double", "vec2", "vec3", "vec4", "ivec2", "ivec3", "ivec4", "uvec2", "uvec3", "uvec4",
            "bvec2", "bvec3", "bvec4", "mat2", "mat3", "mat4", "sampler2D");

    /** 모드가 넣는 값·도우미(docs/shader-plan.md S1): 제작자가 선언하지 않고 쓰는 이름. */
    private static final java.util.Set<String> GLSL_PROVIDED = java.util.Set.of(
            "effect", "uTime", "uSize", "uPixel", "uMouse", "uHover", "uHoverTime", "uPressed", "uOpacity", "uRadii", "uImage", "uIterMax",
            "noise2", "fbm", "hash12", "sdCircle", "sdRoundBox", "hsv2rgb", "rgb2hsv", "rot2", "easeInOut");

    private static int glsl(String s, int n, int state, List<Span> out) {
        boolean block = (state & 1) != 0;
        int i = 0;
        if (block) {
            int e = find(s, "*/", 0, n);
            if (e < 0) {
                add(out, 0, n, Kind.COMMENT);
                return 1;
            }
            add(out, 0, e + 2, Kind.COMMENT);
            i = e + 2;
        }
        int first = i;
        while (first < n && isSpace(s.charAt(first))) first++;
        if (first < n && s.charAt(first) == '#') {                         // 전처리 줄(#define, #if …)
            add(out, i, n, Kind.AT_RULE);
            return 0;
        }
        while (i < n) {
            char c = s.charAt(i);
            char nx = i + 1 < n ? s.charAt(i + 1) : 0;
            if (isSpace(c)) {
                int j = i + 1;
                while (j < n && isSpace(s.charAt(j))) j++;
                add(out, i, j, Kind.TEXT);
                i = j;
            } else if (c == '/' && nx == '/') {
                add(out, i, n, Kind.COMMENT);
                return 0;
            } else if (c == '/' && nx == '*') {
                int e = find(s, "*/", i + 2, n);
                if (e < 0) {
                    add(out, i, n, Kind.COMMENT);
                    return 1;
                }
                add(out, i, e + 2, Kind.COMMENT);
                i = e + 2;
            } else if (isDigit(c) || c == '.' && isDigit(nx)) {
                int j = i + 1;
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.'
                        || (s.charAt(j) == '-' || s.charAt(j) == '+') && (s.charAt(j - 1) == 'e' || s.charAt(j - 1) == 'E'))) j++;
                add(out, i, j, Kind.NUMBER);
                i = j;
            } else if (Character.isLetter(c) || c == '_') {
                int j = i + 1;
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                String w = s.substring(i, j);
                add(out, i, j, GLSL_KEYWORDS.contains(w) ? Kind.KEYWORD : GLSL_PROVIDED.contains(w) ? Kind.LITERAL : Kind.TEXT);
                i = j;
            } else {
                add(out, i, i + 1, Kind.PUNCT);
                i++;
            }
        }
        return 0;
    }

    private static int css(String s, int n, int state, List<Span> out) {
        boolean comment = (state & 1) != 0;
        int depth = state >>> 2;
        int ctx = (state & 2) != 0 ? C_VAL : C_UNDECIDED;
        int i = 0;
        while (i < n) {
            if (comment) {
                int e = find(s, "*/", i, n);
                if (e < 0) { add(out, i, n, Kind.COMMENT); i = n; break; }
                add(out, i, e + 2, Kind.COMMENT);
                i = e + 2;
                comment = false;
                continue;
            }
            char c = s.charAt(i);
            if (isSpace(c)) {
                int j = i + 1;
                while (j < n && isSpace(s.charAt(j))) j++;
                add(out, i, j, Kind.TEXT);
                i = j;
                continue;
            }
            char nx = i + 1 < n ? s.charAt(i + 1) : 0;
            if (c == '/' && nx == '*') {
                int e = find(s, "*/", i + 2, n);
                if (e < 0) { add(out, i, n, Kind.COMMENT); i = n; comment = true; break; }
                add(out, i, e + 2, Kind.COMMENT);
                i = e + 2;
                continue;
            }
            // 공통 구조 문자
            if (c == '{') { add(out, i, i + 1, Kind.PUNCT); i++; depth++; ctx = C_UNDECIDED; continue; }
            if (c == '}') { add(out, i, i + 1, Kind.PUNCT); i++; if (depth > 0) depth--; ctx = C_UNDECIDED; continue; }
            if (c == ';') { add(out, i, i + 1, Kind.PUNCT); i++; ctx = C_UNDECIDED; continue; }
            if (c == '\'' || c == '"') {
                if (ctx == C_UNDECIDED) ctx = depth == 0 ? C_SEL : C_VAL;
                int e = quoted(s, i + 1, n, c);
                add(out, i, e, Kind.STRING);
                i = e;
                continue;
            }
            if (ctx == C_UNDECIDED) {
                if (c == '@') {
                    int j = i + 1;
                    while (j < n && cssIdent(s.charAt(j))) j++;
                    add(out, i, j, Kind.AT_RULE);
                    i = j;
                    ctx = C_AT;
                    continue;
                }
                ctx = depth == 0 ? C_SEL : cssDecide(s, i, n);
            }
            switch (ctx) {
                case C_SEL -> {
                    if (c == ',' || c == '>' || c == '+' || c == '~' || c == ':' || c == '(' || c == ')') {
                        add(out, i, i + 1, Kind.PUNCT);
                        i++;
                    } else {
                        int j = i + 1;
                        while (j < n) {
                            char d = s.charAt(j);
                            if (isSpace(d) || "{},>+~:()'\";/".indexOf(d) >= 0) break;
                            j++;
                        }
                        add(out, i, j, Kind.SELECTOR);
                        i = j;
                    }
                }
                case C_PROP -> {
                    if (cssIdent(c) || c == '*') {
                        int j = i + 1;
                        while (j < n && cssIdent(s.charAt(j))) j++;
                        add(out, i, j, Kind.PROPERTY);
                        i = j;
                    } else {
                        add(out, i, i + 1, c == ':' ? Kind.PUNCT : Kind.TEXT);
                        i++;
                        if (c == ':') ctx = C_VAL;
                    }
                }
                default -> i = cssValue(s, i, n, out); // C_VAL, C_AT
            }
        }
        int st = (Math.min(depth, 0x3FFFFFFF) << 2);
        if (comment) st |= 1;
        if (ctx == C_VAL) st |= 2;
        return st;
    }

    /** 블록 안 문장 시작: 같은 줄에서 `{` 가 먼저 나오면 중첩 선택자, `;`/`}` 나 `:` 가 있으면 선언. */
    private static int cssDecide(String s, int i, int n) {
        boolean colon = false;
        for (int j = i; j < n; j++) {
            char c = s.charAt(j);
            if (c == '{') return C_SEL;
            if (c == ';' || c == '}') return C_PROP;
            if (c == ':') colon = true;
            else if (c == '\'' || c == '"') j = quoted(s, j + 1, n, c) - 1;
            else if (c == '/' && j + 1 < n && s.charAt(j + 1) == '*') break;
        }
        return colon ? C_PROP : C_SEL;
    }

    /** 값 토큰 하나를 칠하고 다음 위치를 돌려준다. */
    private static int cssValue(String s, int i, int n, List<Span> out) {
        char c = s.charAt(i);
        char nx = i + 1 < n ? s.charAt(i + 1) : 0;
        char nx2 = i + 2 < n ? s.charAt(i + 2) : 0;
        boolean prevIdent = i > 0 && cssIdent(s.charAt(i - 1));
        if (c == '!' && Character.isLetter(nx)) {
            int j = i + 1;
            while (j < n && cssIdent(s.charAt(j))) j++;
            add(out, i, j, Kind.KEYWORD);
            return j;
        }
        if (c == '#' && cssIdent(nx)) {
            int j = i + 1;
            while (j < n && cssIdent(s.charAt(j))) j++;
            add(out, i, j, Kind.NUMBER);
            return j;
        }
        boolean num = isDigit(c) || (c == '.' && isDigit(nx))
                || (!prevIdent && (c == '-' || c == '+') && (isDigit(nx) || (nx == '.' && isDigit(nx2))));
        if (num) {
            int j = i + 1;
            while (j < n && (isDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
            while (j < n && (Character.isLetter(s.charAt(j)) || s.charAt(j) == '%')) j++;
            add(out, i, j, Kind.NUMBER);
            return j;
        }
        if (cssIdent(c)) {
            int j = i + 1;
            while (j < n && cssIdent(s.charAt(j))) j++;
            add(out, i, j, j < n && s.charAt(j) == '(' ? Kind.KEYWORD : Kind.TEXT);
            return j;
        }
        add(out, i, i + 1, Kind.PUNCT);
        return i + 1;
    }

    // ---------------------------------------------------------------- XML

    private static final int X_TEXT = 0, X_COMMENT = 1, X_CDATA = 2, X_TAG = 3, X_ATTVAL = 4, X_RAW = 5, X_DECL = 6;
    private static final int F_AWAIT = 1 << 4, F_SQUOTE = 1 << 5, F_RAWTAG = 1 << 6, F_STYLE = 1 << 7, F_PI = 1 << 8;

    private static boolean xmlNameStart(char c) {
        return Character.isLetter(c) || c == '_' || c == ':';
    }

    private static boolean xmlName(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.';
    }

    private static int xml(String s, int n, int state, List<Span> out) {
        int mode = state & 0xF;
        int flags = state & ~0xF;
        if (mode > X_DECL) { mode = X_TEXT; flags = 0; }
        int i = 0;
        while (i < n) {
            switch (mode) {
                case X_COMMENT -> {
                    int e = find(s, "-->", i, n);
                    if (e < 0) { add(out, i, n, Kind.COMMENT); i = n; }
                    else { add(out, i, e + 3, Kind.COMMENT); i = e + 3; mode = X_TEXT; }
                }
                case X_CDATA -> {
                    int e = find(s, "]]>", i, n);
                    if (e < 0) { add(out, i, n, Kind.STRING); i = n; }
                    else { add(out, i, e + 3, Kind.STRING); i = e + 3; mode = X_TEXT; }
                }
                case X_DECL -> {
                    int e = find(s, ">", i, n);
                    if (e < 0) { add(out, i, n, Kind.TAG); i = n; }
                    else { add(out, i, e + 1, Kind.TAG); i = e + 1; mode = X_TEXT; }
                }
                case X_RAW -> {
                    String close = (flags & F_STYLE) != 0 ? "</style" : "</script";
                    int e = -1;
                    for (int k = i; k + close.length() <= n; k++) {
                        if (s.charAt(k) == '<' && s.regionMatches(true, k, close, 0, close.length())) { e = k; break; }
                    }
                    if (e < 0) { add(out, i, n, Kind.TEXT); i = n; }
                    else { add(out, i, e, Kind.TEXT); i = e; mode = X_TEXT; flags = 0; }
                }
                case X_ATTVAL -> {
                    char q = (flags & F_SQUOTE) != 0 ? '\'' : '"';
                    int e = s.indexOf(q, i);
                    if (e < 0 || e >= n) { add(out, i, n, Kind.STRING); i = n; }
                    else { add(out, i, e + 1, Kind.STRING); i = e + 1; mode = X_TAG; flags &= ~(F_AWAIT | F_SQUOTE); }
                }
                case X_TAG -> {
                    char c = s.charAt(i);
                    char nx = i + 1 < n ? s.charAt(i + 1) : 0;
                    if (isSpace(c)) {
                        int j = i + 1;
                        while (j < n && isSpace(s.charAt(j))) j++;
                        add(out, i, j, Kind.TEXT);
                        i = j;
                    } else if (c == '/' && nx == '>') {
                        add(out, i, i + 2, Kind.PUNCT); i += 2; mode = X_TEXT; flags = 0;
                    } else if (c == '?' && nx == '>' && (flags & F_PI) != 0) {
                        add(out, i, i + 2, Kind.PUNCT); i += 2; mode = X_TEXT; flags = 0;
                    } else if (c == '>') {
                        add(out, i, i + 1, Kind.PUNCT);
                        i++;
                        if ((flags & F_RAWTAG) != 0) { mode = X_RAW; flags &= F_STYLE; }
                        else { mode = X_TEXT; flags = 0; }
                    } else if (c == '<') { // 안 닫힌 태그 — 본문으로 복구
                        mode = X_TEXT;
                        flags = 0;
                    } else if (c == '=') {
                        add(out, i, i + 1, Kind.PUNCT); i++; flags |= F_AWAIT;
                    } else if (c == '"' || c == '\'') {
                        int e = s.indexOf(c, i + 1);
                        if (e < 0 || e >= n) {
                            add(out, i, n, Kind.STRING);
                            i = n;
                            mode = X_ATTVAL;
                            flags = (flags & ~F_SQUOTE) | (c == '\'' ? F_SQUOTE : 0);
                        } else {
                            add(out, i, e + 1, Kind.STRING);
                            i = e + 1;
                            flags &= ~F_AWAIT;
                        }
                    } else if ((flags & F_AWAIT) != 0) { // 따옴표 없는 값
                        int j = i + 1;
                        while (j < n) {
                            char d = s.charAt(j);
                            if (isSpace(d) || d == '>' || d == '<' || (d == '/' && j + 1 < n && s.charAt(j + 1) == '>')) break;
                            j++;
                        }
                        add(out, i, j, Kind.STRING);
                        i = j;
                        flags &= ~F_AWAIT;
                    } else if (xmlName(c)) {
                        int j = i + 1;
                        while (j < n && xmlName(s.charAt(j))) j++;
                        add(out, i, j, Kind.ATTR);
                        i = j;
                    } else {
                        add(out, i, i + 1, Kind.PUNCT);
                        i++;
                    }
                }
                default -> { // X_TEXT
                    char c = s.charAt(i);
                    if (c == '<') {
                        char nx = i + 1 < n ? s.charAt(i + 1) : 0;
                        if (s.startsWith("<!--", i)) {
                            int e = find(s, "-->", i + 4, n);
                            if (e < 0) { add(out, i, n, Kind.COMMENT); i = n; mode = X_COMMENT; }
                            else { add(out, i, e + 3, Kind.COMMENT); i = e + 3; }
                        } else if (s.startsWith("<![CDATA[", i)) {
                            int e = find(s, "]]>", i + 9, n);
                            if (e < 0) { add(out, i, n, Kind.STRING); i = n; mode = X_CDATA; }
                            else { add(out, i, e + 3, Kind.STRING); i = e + 3; }
                        } else if (nx == '!') {
                            int e = find(s, ">", i + 2, n);
                            if (e < 0) { add(out, i, n, Kind.TAG); i = n; mode = X_DECL; }
                            else { add(out, i, e + 1, Kind.TAG); i = e + 1; }
                        } else if (nx == '?') {
                            add(out, i, i + 2, Kind.PUNCT);
                            i += 2;
                            int j = i;
                            while (j < n && xmlName(s.charAt(j))) j++;
                            add(out, i, j, Kind.TAG);
                            i = j;
                            mode = X_TAG;
                            flags = F_PI;
                        } else if (nx == '/' && i + 2 < n && xmlNameStart(s.charAt(i + 2))) {
                            add(out, i, i + 2, Kind.PUNCT);
                            int j = i + 3;
                            while (j < n && xmlName(s.charAt(j))) j++;
                            add(out, i + 2, j, Kind.TAG);
                            i = j;
                            mode = X_TAG;
                            flags = 0;
                        } else if (xmlNameStart(nx)) {
                            add(out, i, i + 1, Kind.PUNCT);
                            int j = i + 2;
                            while (j < n && xmlName(s.charAt(j))) j++;
                            add(out, i + 1, j, Kind.TAG);
                            int len = j - i - 1;
                            flags = 0;
                            if (len == 6 && s.regionMatches(true, i + 1, "script", 0, 6)) flags = F_RAWTAG;
                            else if (len == 5 && s.regionMatches(true, i + 1, "style", 0, 5)) flags = F_RAWTAG | F_STYLE;
                            i = j;
                            mode = X_TAG;
                        } else {
                            add(out, i, i + 1, Kind.TEXT);
                            i++;
                        }
                    } else if (c == '&') {
                        int j = i + 1;
                        if (j < n && s.charAt(j) == '#') j++;
                        int st = j;
                        while (j < n && isAlnum(s.charAt(j))) j++;
                        if (j > st && j < n && s.charAt(j) == ';') { add(out, i, j + 1, Kind.ENTITY); i = j + 1; }
                        else { add(out, i, i + 1, Kind.TEXT); i++; }
                    } else {
                        int j = i + 1;
                        while (j < n && s.charAt(j) != '<' && s.charAt(j) != '&') j++;
                        add(out, i, j, Kind.TEXT);
                        i = j;
                    }
                }
            }
        }
        return mode | flags;
    }
}
