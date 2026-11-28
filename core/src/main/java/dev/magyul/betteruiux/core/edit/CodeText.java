package dev.magyul.betteruiux.core.edit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * 인게임 코드 편집기의 글과 커서(docs/editor-code-plan.md B). 위치는 글자 번호(0부터)이고 줄은 {@code '\n'} 으로 나눈다.
 * 안에서는 줄바꿈을 LF 로 다루고 {@link #fileText()} 에서 파일의 줄바꿈으로 되돌린다(저장할 때 파일 전체가 바뀐 것처럼 보이지 않게).
 * 줄바꿈이 섞인 파일이면 손대지 않은 줄은 원래 줄바꿈을 지키고, 새로 생긴 줄은 파일에 많은 쪽을 쓴다.
 *
 * <p>되돌리기: 이어서 친 글자는 한 단계로 묶는다(공백·줄바꿈에서 끊는다). 지우기도 같다. 그 밖의 편집은 한 번이 한 단계.
 */
final class CodeText {
    private static final int MAX_UNDO = 500;

    private String text;
    /** 마지막으로 읽은 파일의 줄들(LF 기준)과, 줄마다 그 뒤 줄바꿈이 CRLF 였는지(마지막 줄은 늘 false). */
    private String[] baseLines;
    private boolean[] baseCrlf;
    /** 파일 줄바꿈: 0 모두 LF(또는 줄바꿈 없음), 1 모두 CRLF, 2 섞임. */
    private int eolMode;
    /** 섞인 파일에서 새로 생긴 줄에 쓸 줄바꿈(파일에 많은 쪽). */
    private boolean preferCrlf;
    /** 섞인 파일의 {@link #fileText()} 결과(글이 바뀌기 전까지). */
    private String fileCache;
    private int fileCacheVersion = -1;
    private int caret, anchor;
    /** 위/아래로 움직일 때 지키는 열(글자 번호). -1 이면 지금 열. */
    private int goalCol = -1;
    private int[] lineStarts;
    /** 들여쓰기 한 단계(파일에서 감지: 탭 또는 공백 2/4). */
    final String indentUnit;
    final CodeLang lang;
    /** 글이 바뀔 때마다 1 씩 는다(강조 상태 다시 계산 판단용). */
    private int version;

    private record Snap(String text, int caret, int anchor) {}

    private final Deque<Snap> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    /** 마지막 편집 종류(되돌리기 묶기): 0 없음, 1 글자 입력, 2 뒤로 지우기, 3 앞으로 지우기. */
    private int lastKind;
    private int lastEnd = -1;

    CodeText(String fileText, CodeLang lang) {
        this.text = adoptBase(fileText == null ? "" : fileText);
        this.lang = lang;
        this.indentUnit = detectIndent(this.text);
        reindex();
    }

    // ---- 읽기 ----

    String text() { return text; }

    /**
     * 저장할 글(파일의 줄바꿈으로). 섞인 파일이면 줄마다 {@link #matchBase} 로 찾은 원래 줄의 줄바꿈을 쓰고(옮긴 줄 포함),
     * 원래 줄을 찾지 못한 새 줄은 파일에 많은 쪽을 쓴다.
     */
    String fileText() {
        if (eolMode == 0) return text;
        if (eolMode == 1) return text.replace("\n", "\r\n");
        if (fileCacheVersion == version) return fileCache;
        String[] cur = text.split("\n", -1);
        int[] match = matchBase(cur);
        int m = baseLines.length;
        StringBuilder sb = new StringBuilder(text.length() + m);
        for (int i = 0; i < cur.length; i++) {
            sb.append(cur[i]);
            if (i == cur.length - 1) break;
            int j = match[i];
            boolean crlf = j >= 0 && j < m - 1 ? baseCrlf[j] : preferCrlf;   // 원래 마지막 줄은 뒤에 줄바꿈이 없었다
            sb.append(crlf ? "\r\n" : "\n");
        }
        fileCache = sb.toString();
        fileCacheVersion = version;
        return fileCache;
    }

    /** 줄 짝 찾기(LCS) 표의 최대 칸 수. 넘으면 짝 찾기 없이 같은 글·자리로만 맞춘다. */
    private static final long MAX_DIFF_CELLS = 1L << 20;

    /**
     * 지금 줄마다 같은 줄로 보이는 파일 줄 번호(없으면 -1). 앞뒤로 그대로인 줄을 먼저 맞추고, 가운데는 가장 긴 공통 줄(LCS)로,
     * 남은 줄은 같은 글인 남은 원래 줄(옮긴 줄)로, 그래도 남으면 공통 줄 사이 틈의 남은 줄 수가 같을 때 차례로(고친 줄) 맞춘다.
     */
    private int[] matchBase(String[] cur) {
        String[] base = baseLines;
        int n = cur.length, m = base.length, pre = 0, suf = 0;
        int[] match = new int[n];
        java.util.Arrays.fill(match, -1);
        while (pre < n && pre < m && cur[pre].equals(base[pre])) {
            match[pre] = pre;
            pre++;
        }
        while (suf < n - pre && suf < m - pre && cur[n - 1 - suf].equals(base[m - 1 - suf])) {
            match[n - 1 - suf] = m - 1 - suf;
            suf++;
        }
        int cn = n - pre - suf, bn = m - pre - suf;
        if (cn == 0 || bn == 0) return match;
        boolean[] used = new boolean[bn], anchor = new boolean[cn];
        if ((long) (cn + 1) * (bn + 1) <= MAX_DIFF_CELLS) {
            int w = bn + 1;
            int[] len = new int[(cn + 1) * w];                         // len[i*w+j]: cur[pre+i..] 와 base[pre+j..] 의 LCS 길이
            for (int i = cn - 1; i >= 0; i--) {
                for (int j = bn - 1; j >= 0; j--) {
                    len[i * w + j] = cur[pre + i].equals(base[pre + j]) ? len[(i + 1) * w + j + 1] + 1
                            : Math.max(len[(i + 1) * w + j], len[i * w + j + 1]);
                }
            }
            for (int i = 0, j = 0; i < cn && j < bn; ) {
                if (cur[pre + i].equals(base[pre + j])) {
                    match[pre + i] = pre + j;
                    used[j] = true;
                    anchor[i] = true;
                    i++;
                    j++;
                } else if (len[(i + 1) * w + j] >= len[i * w + j + 1]) {
                    i++;
                } else {
                    j++;
                }
            }
        }
        java.util.Map<String, Deque<Integer>> free = new java.util.HashMap<>();   // 옮긴 줄: 짝 없는 원래 줄 가운데 같은 글
        for (int j = 0; j < bn; j++) if (!used[j]) free.computeIfAbsent(base[pre + j], k -> new ArrayDeque<>()).add(j);
        for (int i = 0; i < cn; i++) {
            if (match[pre + i] >= 0) continue;
            Deque<Integer> q = free.get(cur[pre + i]);
            if (q == null || q.isEmpty()) continue;
            int j = q.poll();
            match[pre + i] = pre + j;
            used[j] = true;
        }
        int ci = 0, bj = 0;                                             // 고친 줄: 공통 줄 사이 틈마다 남은 수가 같으면 차례로
        while (ci <= cn) {
            int ce = ci;
            while (ce < cn && !anchor[ce]) ce++;
            int be = ce < cn ? match[pre + ce] - pre : bn;
            int left = 0, right = 0;
            for (int i = ci; i < ce; i++) if (match[pre + i] < 0) left++;
            for (int j = bj; j < be; j++) if (!used[j]) right++;
            if (left == right && left > 0) {
                for (int i = ci, j = bj; i < ce; i++) {
                    if (match[pre + i] >= 0) continue;
                    while (used[j]) j++;
                    match[pre + i] = pre + j;
                    used[j++] = true;
                }
            }
            ci = ce + 1;
            bj = be + 1;
        }
        return match;
    }

    int caret() { return caret; }

    int anchor() { return anchor; }

    int version() { return version; }

    boolean hasSelection() { return caret != anchor; }

    int selStart() { return Math.min(caret, anchor); }

    int selEnd() { return Math.max(caret, anchor); }

    String selectedText() { return text.substring(selStart(), selEnd()); }

    int lineCount() { return lineStarts.length; }

    int lineStart(int line) { return lineStarts[clampLine(line)]; }

    /** 줄 끝(줄바꿈 앞). */
    int lineEnd(int line) {
        int l = clampLine(line);
        return l + 1 < lineStarts.length ? lineStarts[l + 1] - 1 : text.length();
    }

    String line(int line) { return text.substring(lineStart(line), lineEnd(line)); }

    int lineOf(int offset) {
        int lo = 0, hi = lineStarts.length - 1, off = clamp(offset);
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= off) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    int colOf(int offset) { return clamp(offset) - lineStart(lineOf(offset)); }

    int offsetAt(int line, int col) {
        int l = clampLine(line);
        return Math.min(lineStart(l) + Math.max(0, col), lineEnd(l));
    }

    // ---- 커서 ----

    void setCaret(int offset, boolean extend) {
        caret = clamp(offset);
        if (!extend) anchor = caret;
        goalCol = -1;
        breakGroup();
    }

    void select(int from, int to) {
        anchor = clamp(from);
        caret = clamp(to);
        goalCol = -1;
        breakGroup();
    }

    void selectAll() { select(0, text.length()); }

    /** 그 위치의 낱말(식별자 글자 묶음)을 고른다(두 번 누르기). */
    void selectWord(int offset) {
        int o = clamp(offset), s = o, e = o;
        while (s > 0 && isWord(text.charAt(s - 1))) s--;
        while (e < text.length() && isWord(text.charAt(e))) e++;
        if (s == e && e < text.length()) e++;
        select(s, e);
    }

    void moveLeft(boolean extend, boolean word) {
        if (!extend && hasSelection()) {
            setCaret(selStart(), false);
            return;
        }
        setCaret(word ? wordLeft(caret) : prevChar(caret), extend);
    }

    void moveRight(boolean extend, boolean word) {
        if (!extend && hasSelection()) {
            setCaret(selEnd(), false);
            return;
        }
        setCaret(word ? wordRight(caret) : nextChar(caret), extend);
    }

    /** 위/아래로 {@code lines} 줄(음수면 위). 열은 처음 움직이기 시작한 열을 지킨다. */
    void moveVertical(int lines, boolean extend) {
        int col = goalCol >= 0 ? goalCol : colOf(caret);
        int target = lineOf(caret) + lines;
        int to = target < 0 ? 0 : target >= lineCount() ? text.length() : offsetAt(target, col);
        caret = clamp(to);
        if (!extend) anchor = caret;
        goalCol = col;
        breakGroup();
    }

    /** Home: 줄의 첫 글자(공백 뒤)와 줄 맨 앞을 오간다. Ctrl 이면 글 맨 앞. */
    void home(boolean extend, boolean doc) {
        if (doc) {
            setCaret(0, extend);
            return;
        }
        int ln = lineOf(caret), start = lineStart(ln), first = start;
        while (first < lineEnd(ln) && isBlank(text.charAt(first))) first++;
        setCaret(caret == first ? start : first, extend);
    }

    void end(boolean extend, boolean doc) { setCaret(doc ? text.length() : lineEnd(lineOf(caret)), extend); }

    // ---- 편집 ----

    /** 입력한 글(한 글자 또는 IME 확정 글). 고른 영역을 바꾼다. 닫는 괄호를 공백뿐인 줄에 치면 한 단계 내어 쓴다. */
    void type(String s) {
        if (s.isEmpty()) return;
        boolean group = s.length() == 1 && !hasSelection() && lastKind == 1 && lastEnd == caret && !Character.isWhitespace(s.charAt(0));
        if (!group) snapshot();
        if (!hasSelection() && s.length() == 1 && "}])".indexOf(s.charAt(0)) >= 0) {
            int ls = lineStart(lineOf(caret));
            String before = text.substring(ls, caret);
            if (!before.isEmpty() && before.isBlank()) {
                int cut = Math.min(before.length(), unitWidth(before));
                replace(caret - cut, caret, "");
            }
        }
        replaceSelection(s);
        lastKind = 1;
        lastEnd = caret;
    }

    /** 붙여넣기(줄바꿈은 LF 로). 한 단계. */
    void paste(String s) {
        if (s == null || s.isEmpty()) return;
        snapshot();
        replaceSelection(s.replace("\r\n", "\n").replace('\r', '\n'));
        breakGroup();
    }

    /**
     * Enter: 지금 줄의 들여쓰기를 이어 간다. 여는 괄호({@code { [ (}) 나 XML 여는 태그 뒤면 한 단계 더 들여 쓰고,
     * 바로 뒤에 짝이 되는 닫는 것이 있으면 그것을 다음 줄로 내린다.
     */
    void newline() {
        snapshot();
        int ln = lineOf(selStart()), ls = lineStart(ln);
        String lineBefore = text.substring(ls, selStart());
        String indent = leading(lineBefore.isBlank() ? lineBefore : text.substring(ls, lineEnd(ln)));
        if (indent.length() > lineBefore.length()) indent = lineBefore;
        String trimmed = lineBefore.stripTrailing();
        boolean opens = !trimmed.isEmpty() && ("{[(".indexOf(trimmed.charAt(trimmed.length() - 1)) >= 0
                || lang == CodeLang.XML && opensXmlTag(trimmed));
        String after = text.substring(selEnd(), lineEnd(lineOf(selEnd())));
        String afterTrim = after.stripLeading();
        boolean closes = opens && !afterTrim.isEmpty() && ("}])".indexOf(afterTrim.charAt(0)) >= 0 || lang == CodeLang.XML && afterTrim.startsWith("</"));
        if (opens && closes) {
            String inner = "\n" + indent + indentUnit;
            replaceSelection(inner + "\n" + indent);
            caret = anchor = caret - indent.length() - 1;
        } else {
            replaceSelection("\n" + indent + (opens ? indentUnit : ""));
        }
        breakGroup();
    }

    /** Backspace. 고른 영역이 있으면 지운다. Ctrl 이면 낱말. 공백뿐인 줄 앞이면 들여쓰기 한 단계만큼. */
    void backspace(boolean word) {
        if (hasSelection()) {
            snapshot();
            replaceSelection("");
            breakGroup();
            return;
        }
        if (caret == 0) return;
        if (!(lastKind == 2 && lastEnd == caret)) snapshot();
        int from;
        if (word) {
            from = wordLeft(caret);
        } else {
            String before = text.substring(lineStart(lineOf(caret)), caret);
            from = !before.isEmpty() && before.isBlank() ? caret - Math.max(1, Math.min(before.length(), unitWidth(before))) : prevChar(caret);
        }
        replace(from, caret, "");
        lastKind = 2;
        lastEnd = caret;
    }

    /** Delete. Ctrl 이면 낱말. */
    void delete(boolean word) {
        if (hasSelection()) {
            snapshot();
            replaceSelection("");
            breakGroup();
            return;
        }
        if (caret >= text.length()) return;
        if (!(lastKind == 3 && lastEnd == caret)) snapshot();
        replace(caret, word ? wordRight(caret) : nextChar(caret), "");
        lastKind = 3;
        lastEnd = caret;
    }

    /** Tab: 여러 줄을 골랐으면 그 줄들을 들여 쓰고, 아니면 들여쓰기 한 단계를 넣는다. */
    void indent() {
        snapshot();
        if (hasSelection() && lineOf(selStart()) != lineOf(selEnd())) {
            shiftLines(true);
        } else {
            replaceSelection(indentUnit);
        }
        breakGroup();
    }

    /** Shift+Tab: 고른 줄(없으면 지금 줄)의 들여쓰기를 한 단계 줄인다. */
    void unindent() {
        snapshot();
        shiftLines(false);
        breakGroup();
    }

    /** Ctrl+D: 지금 줄(고른 줄들)을 아래에 복제한다. */
    void duplicateLines() {
        snapshot();
        int first = lineOf(selStart()), last = lineOf(selEnd());
        int s = lineStart(first), e = lineEnd(last);
        String block = text.substring(s, e);
        int c = caret, a = anchor, shift = block.length() + 1;
        replace(e, e, "\n" + block);
        caret = c + shift;
        anchor = a + shift;
        breakGroup();
    }

    /** 복사할 글: 고른 영역, 없으면 지금 줄 전체(+줄바꿈). */
    String copyText() {
        if (hasSelection()) return selectedText();
        return line(lineOf(caret)) + "\n";
    }

    /** 잘라내기: 고른 영역, 없으면 지금 줄 전체. 잘라낸 글을 돌려준다. */
    String cut() {
        String out = copyText();
        snapshot();
        if (hasSelection()) {
            replaceSelection("");
        } else {
            int ln = lineOf(caret), s = lineStart(ln), e = Math.min(text.length(), lineEnd(ln) + 1);
            if (e == text.length() && s > 0 && e == lineEnd(ln)) s--;   // 마지막 줄: 앞의 줄바꿈을 지운다
            replace(s, e, "");
        }
        breakGroup();
        return out;
    }

    boolean undo() {
        if (undo.isEmpty()) return false;
        redo.push(new Snap(text, caret, anchor));
        restore(undo.pop());
        return true;
    }

    boolean redo() {
        if (redo.isEmpty()) return false;
        undo.push(new Snap(text, caret, anchor));
        restore(redo.pop());
        return true;
    }

    /** 밖에서 바뀐 파일로 바꾼다(되돌리기 한 단계). 커서는 같은 줄·열 근처로. 줄바꿈은 새 파일에서 다시 정한다(글이 같아도). */
    void reloadFrom(String fileText) {
        String t = adoptBase(fileText);
        if (t.equals(text)) return;
        int ln = lineOf(caret), col = colOf(caret);
        snapshot();
        text = t;
        reindex();
        caret = anchor = offsetAt(Math.min(ln, lineCount() - 1), col);
        breakGroup();
    }

    // ---- 찾기 / 바꾸기 / 줄 이동 ----

    /** 커서 뒤(앞)에서 다음 일치를 골라 준다(끝에 닿으면 처음부터). 없으면 false. */
    boolean find(String query, boolean forward, boolean matchCase) {
        if (query == null || query.isEmpty()) return false;
        String hay = matchCase ? text : text.toLowerCase(Locale.ROOT), q = matchCase ? query : query.toLowerCase(Locale.ROOT);
        int at;
        if (forward) {
            at = hay.indexOf(q, selEnd());
            if (at < 0) at = hay.indexOf(q);
        } else {
            at = selStart() > 0 ? hay.lastIndexOf(q, selStart() - 1) : -1;
            if (at < 0) at = hay.lastIndexOf(q);
        }
        if (at < 0) return false;
        select(at, at + query.length());
        return true;
    }

    /** 지금 고른 것이 찾는 글이면 바꾸고 다음을 찾는다. 고른 것이 아니면 다음 일치만 고른다. @return 바꿨으면 true */
    boolean replaceNext(String query, String replacement, boolean matchCase) {
        if (query == null || query.isEmpty()) return false;
        String sel = selectedText();
        boolean hit = matchCase ? sel.equals(query) : sel.equalsIgnoreCase(query);
        if (hit) {
            snapshot();
            replaceSelection(replacement);
            breakGroup();
        }
        find(query, true, matchCase);
        return hit;
    }

    /** 모두 바꾸기(한 단계). @return 바꾼 수 */
    int replaceAll(String query, String replacement, boolean matchCase) {
        if (query == null || query.isEmpty()) return 0;
        String hay = matchCase ? text : text.toLowerCase(Locale.ROOT), q = matchCase ? query : query.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        int from = 0, n = 0, at;
        while ((at = hay.indexOf(q, from)) >= 0) {
            sb.append(text, from, at).append(replacement);
            from = at + q.length();
            n++;
        }
        if (n == 0) return 0;
        sb.append(text, from, text.length());
        snapshot();
        int ln = lineOf(caret);
        text = sb.toString();
        reindex();
        caret = anchor = lineStart(Math.min(ln, lineCount() - 1));
        breakGroup();
        return n;
    }

    /** 일치하는 수(찾기 칸에 보인다). */
    int count(String query, boolean matchCase) {
        if (query == null || query.isEmpty()) return 0;
        String hay = matchCase ? text : text.toLowerCase(Locale.ROOT), q = matchCase ? query : query.toLowerCase(Locale.ROOT);
        int n = 0, at = 0;
        while ((at = hay.indexOf(q, at)) >= 0) {
            n++;
            at += q.length();
        }
        return n;
    }

    /** 줄 이동(1부터). */
    void gotoLine(int oneBased) { setCaret(lineStart(Math.max(0, Math.min(lineCount() - 1, oneBased - 1))), false); }

    /**
     * 커서 바로 앞(없으면 바로 뒤)의 괄호와 짝이 되는 괄호 위치들 {@code [여기, 짝]}. 없으면 null.
     * 문자열·주석은 구분하지 않는다(눈으로 보는 도움).
     */
    int[] matchingBracket() {
        int at = -1;
        if (caret > 0 && "()[]{}".indexOf(text.charAt(caret - 1)) >= 0) at = caret - 1;
        else if (caret < text.length() && "()[]{}".indexOf(text.charAt(caret)) >= 0) at = caret;
        if (at < 0) return null;
        char c = text.charAt(at);
        int k = "()[]{}".indexOf(c);
        char open = "([{".charAt(k / 2), close = ")]}".charAt(k / 2);
        int dir = k % 2 == 0 ? 1 : -1, depth = 0;
        for (int i = at; i >= 0 && i < text.length(); i += dir) {
            char x = text.charAt(i);
            if (x == open) depth += dir;
            else if (x == close) depth -= dir;
            if (depth == 0) return new int[] {at, i};
        }
        return null;
    }

    // ---- 안쪽 ----

    private void shiftLines(boolean in) {
        int first = lineOf(selStart()), last = lineOf(selEnd());
        if (last > first && selEnd() == lineStart(last)) last--;          // 다음 줄 맨 앞까지 고른 것은 그 줄을 빼고
        int c = caret, a = anchor, cl = lineOf(c), al = lineOf(a), cc = colOf(c), ac = colOf(a);
        StringBuilder sb = new StringBuilder(text.substring(0, lineStart(first)));
        int newCaret = -1, newAnchor = -1;
        for (int ln = first; ln <= last; ln++) {
            String l = line(ln), nl;
            if (in) {
                nl = l.isBlank() ? l : indentUnit + l;
            } else {
                int cut = leading(l).isEmpty() ? 0 : Math.min(leading(l).length(), unitWidth(leading(l)));
                nl = l.substring(cut);
            }
            int change = nl.length() - l.length(), start = sb.length();
            if (ln == cl) newCaret = start + Math.max(0, cc + change);
            if (ln == al) newAnchor = start + Math.max(0, ac + change);
            sb.append(nl);
            if (ln < last) sb.append('\n');
        }
        int tail = sb.length() - lineEnd(last);                      // 뒤쪽 글이 밀린 만큼
        sb.append(text.substring(lineEnd(last)));
        text = sb.toString();
        reindex();
        caret = clamp(newCaret >= 0 ? newCaret : cl > last ? c + tail : c);
        anchor = clamp(newAnchor >= 0 ? newAnchor : al > last ? a + tail : a);
    }

    /** 줄 앞 공백에서 한 단계로 지울 너비(탭 단위면 1글자, 공백이면 들여쓰기 칸에 맞춰). */
    private int unitWidth(String leadingWs) {
        if (leadingWs.endsWith("\t")) return 1;
        int u = indentUnit.equals("\t") ? 4 : indentUnit.length();
        int spaces = 0;
        for (int i = leadingWs.length() - 1; i >= 0 && leadingWs.charAt(i) == ' '; i--) spaces++;
        int r = spaces % u;
        return Math.max(1, Math.min(spaces, r == 0 ? u : r));
    }

    private static boolean opensXmlTag(String trimmed) {
        if (!trimmed.endsWith(">") || trimmed.endsWith("/>") || trimmed.endsWith("-->") || trimmed.endsWith("?>")) return false;
        int lt = trimmed.lastIndexOf('<');
        if (lt < 0 || lt + 1 >= trimmed.length()) return false;
        char c = trimmed.charAt(lt + 1);
        return c != '/' && c != '!' && c != '?';
    }

    /** 파일 글의 줄과 줄마다의 줄바꿈을 기억하고, 줄바꿈을 LF 로 바꾼 글을 돌려준다. */
    private String adoptBase(String fileText) {
        String[] parts = fileText.split("\n", -1);
        boolean[] crlf = new boolean[parts.length];
        int crlfs = 0;
        for (int i = 0; i < parts.length - 1; i++) {
            if (parts[i].endsWith("\r")) {
                parts[i] = parts[i].substring(0, parts[i].length() - 1);
                crlf[i] = true;
                crlfs++;
            }
        }
        int lfs = parts.length - 1 - crlfs;
        baseLines = parts;
        baseCrlf = crlf;
        eolMode = crlfs == 0 ? 0 : lfs == 0 ? 1 : 2;
        preferCrlf = crlfs > lfs;
        fileCacheVersion = -1;
        return String.join("\n", parts);
    }

    private void replaceSelection(String s) {
        int a = selStart(), b = selEnd();
        replace(a, b, s);
    }

    private void replace(int from, int to, String s) {
        text = text.substring(0, from) + s + text.substring(to);
        caret = anchor = from + s.length();
        goalCol = -1;
        reindex();
    }

    private void snapshot() {
        undo.push(new Snap(text, caret, anchor));
        while (undo.size() > MAX_UNDO) undo.removeLast();
        redo.clear();
    }

    private void restore(Snap s) {
        text = s.text();
        caret = clamp(s.caret());
        anchor = clamp(s.anchor());
        goalCol = -1;
        reindex();
        breakGroup();
    }

    private void breakGroup() {
        lastKind = 0;
        lastEnd = -1;
    }

    private void reindex() {
        int n = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') n++;
        int[] starts = new int[n];
        int k = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') starts[k++] = i + 1;
        lineStarts = starts;
        version++;
    }

    private int prevChar(int o) {
        if (o <= 0) return 0;
        return o >= 2 && Character.isLowSurrogate(text.charAt(o - 1)) && Character.isHighSurrogate(text.charAt(o - 2)) ? o - 2 : o - 1;
    }

    private int nextChar(int o) {
        if (o >= text.length()) return text.length();
        return o + 1 < text.length() && Character.isHighSurrogate(text.charAt(o)) && Character.isLowSurrogate(text.charAt(o + 1)) ? o + 2 : o + 1;
    }

    private int wordLeft(int o) {
        int i = o;
        while (i > 0 && isBlank(text.charAt(i - 1)) && text.charAt(i - 1) != '\n') i--;
        if (i > 0 && text.charAt(i - 1) == '\n') return i == o ? i - 1 : i;
        if (i > 0 && isWord(text.charAt(i - 1))) {
            while (i > 0 && isWord(text.charAt(i - 1))) i--;
        } else if (i > 0) {
            while (i > 0 && !isWord(text.charAt(i - 1)) && !isBlank(text.charAt(i - 1))) i--;
        }
        return i;
    }

    private int wordRight(int o) {
        int i = o, n = text.length();
        if (i < n && text.charAt(i) == '\n') return i + 1;
        if (i < n && isWord(text.charAt(i))) {
            while (i < n && isWord(text.charAt(i))) i++;
        } else {
            while (i < n && !isWord(text.charAt(i)) && !isBlank(text.charAt(i))) i++;
        }
        while (i < n && isBlank(text.charAt(i)) && text.charAt(i) != '\n') i++;
        return i;
    }

    static boolean isWord(char c) { return Character.isLetterOrDigit(c) || c == '_' || c == '$'; }

    private static boolean isBlank(char c) { return c == ' ' || c == '\t' || c == '\r' || c == '\n'; }

    private static String leading(String s) {
        int i = 0;
        while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\t')) i++;
        return s.substring(0, i);
    }

    /** 파일의 들여쓰기 단위: 탭으로 시작하는 줄이 더 많으면 탭, 아니면 들여 쓴 줄들의 가장 작은 공백 수(2~8, 없으면 2). */
    static String detectIndent(String text) {
        int tabs = 0, spaces = 0, min = Integer.MAX_VALUE;
        for (String l : text.split("\n", -1)) {
            if (l.startsWith("\t")) tabs++;
            else if (l.startsWith(" ") && !l.isBlank()) {
                int n = leading(l).length();
                spaces++;
                if (n >= 2) min = Math.min(min, n);
            }
        }
        if (tabs > spaces) return "\t";
        int u = min == Integer.MAX_VALUE ? 2 : Math.max(2, Math.min(8, min));
        return " ".repeat(u);
    }

    private int clamp(int o) { return Math.max(0, Math.min(text.length(), o)); }

    private int clampLine(int l) { return Math.max(0, Math.min(lineStarts.length - 1, l)); }
}
