package dev.magyul.betteruiux.core.doc;

import java.util.ArrayList;
import java.util.List;

/**
 * 컴포넌트의 {@code <style scoped>}: 시트의 선택자를 그 컴포넌트의 인스턴스 안으로 좁힌다.
 * 인스턴스의 뿌리 요소마다 범위 클래스({@code uiux-c-태그})가 붙고, 선택자 {@code S} 는
 * {@code .범위 S}(첫 부분이 인스턴스 안) 와 {@code 첫부분.범위 나머지}(첫 부분이 뿌리 자체) 두 갈래로 바뀐다.
 * {@code @media}/{@code @supports} 안의 규칙도 바꾸고, {@code @keyframes} 등 다른 @ 규칙과 규칙 본문(중첩 규칙 포함)은 그대로 둔다.
 * 안쪽에서 쓰는 다른 컴포넌트의 내용에도 걸릴 수 있다(그 컴포넌트도 인스턴스의 자손이므로).
 */
final class ScopedCss {
    private ScopedCss() {}

    static String scope(String css, String scopeClass) {
        StringBuilder out = new StringBuilder();
        rules(css, 0, css.length(), "." + scopeClass, out);
        return out.toString();
    }

    /** css[from, to) 의 규칙들을 바꿔 out 에 쓴다. */
    private static void rules(String s, int from, int to, String scope, StringBuilder out) {
        int i = from;
        while (i < to) {
            int start = i;
            // 머리(선택자 또는 @ 규칙)를 { 또는 ; 까지 읽는다(주석·문자열·괄호는 건너뛴다)
            int j = i;
            while (j < to) {
                char c = s.charAt(j);
                if (c == '/' && j + 1 < to && s.charAt(j + 1) == '*') {
                    int e = s.indexOf("*/", j + 2);
                    j = e < 0 ? to : e + 2;
                    continue;
                }
                if (c == '"' || c == '\'') {
                    j = skipString(s, j, to);
                    continue;
                }
                if (c == '(' || c == '[') {
                    j = skipBracket(s, j, to);
                    continue;
                }
                if (c == '{' || c == ';' || c == '}') break;
                j++;
            }
            String head = s.substring(start, j);
            if (j >= to || s.charAt(j) == ';' || s.charAt(j) == '}') {          // 문장(@import ...;) 또는 끝
                out.append(head);
                if (j < to) out.append(s.charAt(j));
                i = j + 1;
                continue;
            }
            int close = matchBrace(s, j, to);
            String trimmed = stripComments(head).trim();
            if (trimmed.startsWith("@")) {
                String name = trimmed.substring(1).split("[\\s(]", 2)[0].toLowerCase(java.util.Locale.ROOT);
                out.append(head).append('{');
                if (name.equals("media") || name.equals("supports")) rules(s, j + 1, close, scope, out);
                else out.append(s, j + 1, close);
                out.append('}');
            } else if (trimmed.isEmpty()) {
                out.append(head).append(s, j, Math.min(to, close + 1));
                i = close + 1;
                continue;
            } else {
                int lead = 0;
                while (lead < head.length() && Character.isWhitespace(head.charAt(lead))) lead++;
                out.append(head, 0, lead).append(selectors(trimmed, scope)).append(' ').append('{').append(s, j + 1, close).append('}');
            }
            i = Math.min(to, close + 1);
        }
    }

    /** 선택자 목록 하나를 바꾼다. */
    static String selectors(String list, String scope) {
        List<String> out = new ArrayList<>();
        for (String sel : splitTop(list, ',')) {
            String t = sel.trim();
            if (t.isEmpty()) continue;
            int end = firstCompoundEnd(t);
            String first = t.substring(0, end), rest = t.substring(end);
            out.add(scope + " " + t);
            out.add(insertBeforePseudoElement(first, scope) + rest);
        }
        return String.join(", ", out);
    }

    /** 첫 복합 선택자가 끝나는 자리(첫 결합자 앞). */
    private static int firstCompoundEnd(String t) {
        int i = 0;
        while (i < t.length()) {
            char c = t.charAt(i);
            if (c == '(' || c == '[') {
                i = skipBracket(t, i, t.length());
                continue;
            }
            if (c == '"' || c == '\'') {
                i = skipString(t, i, t.length());
                continue;
            }
            if (Character.isWhitespace(c) || c == '>' || c == '+' || c == '~') return i;
            i++;
        }
        return t.length();
    }

    /** 복합 선택자 끝에 범위를 붙인다. 가상 요소({@code ::before}, 옛 {@code :before}/{@code :after})가 있으면 그 앞에. */
    private static String insertBeforePseudoElement(String compound, String scope) {
        int depth = 0;
        for (int i = 0; i < compound.length(); i++) {
            char c = compound.charAt(i);
            if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') depth--;
            else if (depth == 0 && c == ':') {
                String r = compound.substring(i).toLowerCase(java.util.Locale.ROOT);
                if (r.startsWith("::") || r.startsWith(":before") || r.startsWith(":after")) {
                    return compound.substring(0, i) + scope + compound.substring(i);
                }
            }
        }
        return compound + scope;
    }

    private static List<String> splitTop(String s, char sep) {
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') depth--;
            else if (c == sep && depth == 0) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        out.add(s.substring(start));
        return out;
    }

    private static int skipString(String s, int i, int to) {
        char q = s.charAt(i++);
        while (i < to && s.charAt(i) != q) i += s.charAt(i) == '\\' ? 2 : 1;
        return Math.min(to, i + 1);
    }

    private static int skipBracket(String s, int i, int to) {
        char open = s.charAt(i), close = open == '(' ? ')' : ']';
        int depth = 0;
        while (i < to) {
            char c = s.charAt(i);
            if (c == '"' || c == '\'') {
                i = skipString(s, i, to);
                continue;
            }
            if (c == open) depth++;
            else if (c == close && --depth == 0) return i + 1;
            i++;
        }
        return to;
    }

    /** s[open] == '{' 의 짝 '}' 자리(없으면 to). */
    private static int matchBrace(String s, int open, int to) {
        int depth = 0;
        for (int i = open; i < to; i++) {
            char c = s.charAt(i);
            if (c == '/' && i + 1 < to && s.charAt(i + 1) == '*') {
                int e = s.indexOf("*/", i + 2);
                i = e < 0 ? to : e + 1;
                continue;
            }
            if (c == '"' || c == '\'') {
                i = skipString(s, i, to) - 1;
                continue;
            }
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i;
        }
        return to;
    }

    private static String stripComments(String s) { return s.replaceAll("(?s)/\\*.*?\\*/", ""); }
}
