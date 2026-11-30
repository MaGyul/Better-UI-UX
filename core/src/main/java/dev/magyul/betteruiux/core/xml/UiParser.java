package dev.magyul.betteruiux.core.xml;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.Deque;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/** JDK 내장 StAX 기반 UI XML 파서. 외부 엔티티/DTD는 비활성화한다(보안). */
public final class UiParser {
    private UiParser() {}

    private static final java.util.regex.Pattern LONE_AMP = java.util.regex.Pattern.compile("&(?!(?:amp|lt|gt|quot|apos|#[0-9]+|#x[0-9a-fA-F]+);)");

    /** StAX 메시지 앞의 "ParseError at [row,col]:[3,5]
Message: " 를 뗀다(위치는 따로 보여 준다). */
    static String cleanMessage(String m) {
        if (m == null) return "";
        int at = m.indexOf("Message:");
        return (at >= 0 ? m.substring(at + "Message:".length()) : m).trim();
    }

    private static final java.util.Set<String> EXPR_ATTRS = java.util.Set.of("test", "each", "key");

    /**
     * XML 이 허용하지 않지만 UI 문서에서는 그대로 쓰게 해 주는 두 가지를 엔티티로 바꿔 준다(이미 엔티티로 쓴 것은 그대로).
     * <ul>
     *   <li>지시자의 식 속성({@code <if test="hp < 6 && on">}, {@code each}, {@code key}) 값의 {@code <} 와 단독 {@code &} → {@code &lt;} / {@code &amp;}.</li>
     *   <li>CDATA 로 감싸지 않은 {@code <style>}·{@code <script>} 본문의 단독 {@code &}(CSS 중첩 {@code &:hover}, JS {@code a && b})와
     *       날것의 {@code <}({@code a < b}, {@code syntax: '<length>'}) → {@code &amp;} / {@code &lt;}. CDATA 로 감싼 것처럼 읽힌다(HTML 과 같다).
     *       이미 엔티티로 쓴 {@code &lt;} 와 본문 속 XML 주석 {@code <!-- -->} 은 그대로 둔다(예전 문서가 같게 읽힌다).</li>
     * </ul>
     *
     * <p>시작 태그를 따라가는 한 번의 훑기로 한다. 주석·CDATA·처리 명령과 {@code <script>} 의 본문은 그대로 옮기고, style 본문은 진짜 {@code <style>} 시작
     * 태그 뒤만 본다(예전에는 정규식이 문서 전체에 돌아 CDATA 스크립트의 {@code const key = "<b>"} 가 {@code "&lt;b>"} 로, 스크립트 문자열이나 주석 속의
     * {@code "<style>a & b</style>"} 의 {@code &} 가 {@code &amp;} 로 바뀌었다. code-issues 8.3-10).
     */
    static String escapeLenientXml(String xml) {
        if (xml.indexOf('&') < 0 && xml.indexOf("test") < 0 && xml.indexOf("each") < 0 && xml.indexOf("key") < 0
                && xml.indexOf("<script") < 0 && xml.indexOf("<style") < 0) return xml;
        int n = xml.length();
        StringBuilder out = new StringBuilder(n + 16);
        int i = 0;
        while (i < n) {
            int lt = xml.indexOf('<', i);
            if (lt < 0) { out.append(xml, i, n); break; }
            out.append(xml, i, lt);
            int markupEnd = skipMarkup(xml, lt);
            if (markupEnd >= 0) { out.append(xml, lt, markupEnd); i = markupEnd; continue; }
            if (lt + 1 >= n || !isNameStart(xml.charAt(lt + 1))) { out.append('<'); i = lt + 1; continue; }   // 끝 태그나 태그가 아닌 '<'
            int nameEnd = lt + 1;
            while (nameEnd < n && isNameChar(xml.charAt(nameEnd))) nameEnd++;
            String name = xml.substring(lt + 1, nameEnd);
            i = copyStartTag(xml, lt, nameEnd, out);
            boolean selfClosing = i >= 2 && xml.charAt(i - 1) == '>' && xml.charAt(i - 2) == '/';
            if (!selfClosing && (name.equals("script") || name.equals("style"))) {
                int bodyEnd = rawBodyEnd(xml, i, name);
                String body = xml.substring(i, bodyEnd);
                if (!body.contains("<![CDATA[")) body = escapeRawText(body);
                out.append(body);
                i = bodyEnd;
            }
        }
        return out.toString();
    }

    /**
     * CDATA 없는 {@code <script>}·{@code <style>} 본문을 XML 이 받는 글로: 단독 {@code &} → {@code &amp;}, 날것의 {@code <} → {@code &lt;}.
     * 본문 속 XML 주석({@code <!-- -->})은 주석으로 남긴다(그 안의 CSS·JS 는 예전처럼 빠진다). 줄 수는 바뀌지 않는다.
     */
    static String escapeRawText(String body) {
        if (body.indexOf('<') < 0 && body.indexOf('&') < 0 && !body.contains("]]>")) return body;
        StringBuilder out = new StringBuilder(body.length() + 16);
        int i = 0, n = body.length();
        while (i < n) {
            int lt = body.indexOf('<', i);
            String chunk = body.substring(i, lt < 0 ? n : lt);
            out.append(LONE_AMP.matcher(chunk).replaceAll("&amp;").replace("]]>", "]]&gt;"));   // XML 은 글에 ]]> 를 허용하지 않는다
            if (lt < 0) break;
            if (body.startsWith("<!--", lt)) {
                int e = pastEnd(body, lt + 4, "-->");
                out.append(body, lt, e);
                i = e;
            } else {
                out.append("&lt;");
                i = lt + 1;
            }
        }
        return out.toString();
    }

    /** {@code at} 의 {@code <} 가 주석·CDATA·처리 명령·선언({@code <!…>})이면 그 끝 다음 위치, 아니면 -1. */
    private static int skipMarkup(String xml, int at) {
        if (xml.startsWith("<!--", at)) return pastEnd(xml, at + 4, "-->");
        if (xml.startsWith("<![CDATA[", at)) return pastEnd(xml, at + 9, "]]>");
        if (xml.startsWith("<?", at)) return pastEnd(xml, at + 2, "?>");
        if (xml.startsWith("<!", at)) return pastEnd(xml, at + 2, ">");
        return -1;
    }

    private static int pastEnd(String xml, int from, String end) {
        int e = xml.indexOf(end, from);
        return e < 0 ? xml.length() : e + end.length();
    }

    /** {@code <script>}·{@code <style>} 본문이 끝나는 곳(제 끝 태그의 {@code <}). 본문 안 CDATA·주석 속의 {@code </script>} 는 끝으로 보지 않는다. */
    private static int rawBodyEnd(String xml, int from, String name) {
        int n = xml.length();
        int p = from;
        while (true) {
            int lt = xml.indexOf('<', p);
            if (lt < 0) return n;
            if (xml.startsWith("<![CDATA[", lt) || xml.startsWith("<!--", lt)) { p = skipMarkup(xml, lt); continue; }
            int after = lt + 2 + name.length();
            if (xml.startsWith("</" + name, lt) && (after >= n || !isNameChar(xml.charAt(after)))) return lt;
            p = lt + 1;
        }
    }

    /**
     * 시작 태그 하나({@code at} 의 {@code <} 부터 {@code >} 까지)를 {@code out} 에 옮기며 식 속성 값만 고친다. 따옴표 안의 {@code >} 는 태그 끝이 아니다.
     * 태그 끝 다음 위치를 돌려준다.
     */
    private static int copyStartTag(String xml, int at, int nameEnd, StringBuilder out) {
        int n = xml.length();
        out.append(xml, at, nameEnd);
        int i = nameEnd;
        while (i < n) {
            char c = xml.charAt(i);
            if (c == '>') { out.append(c); return i + 1; }
            if (c == '"' || c == '\'') {                       // 이름 없는 값(잘못된 문서): 그대로 옮기고 파서가 알린다
                int e = pastEnd(xml, i + 1, String.valueOf(c));
                out.append(xml, i, e);
                i = e;
                continue;
            }
            if (!isNameStart(c)) { out.append(c); i++; continue; }
            int attrStart = i;
            while (i < n && isNameChar(xml.charAt(i))) i++;
            String attr = xml.substring(attrStart, i);
            int j = i;
            while (j < n && Character.isWhitespace(xml.charAt(j))) j++;
            if (j >= n || xml.charAt(j) != '=') { out.append(xml, attrStart, i); continue; }
            j++;
            while (j < n && Character.isWhitespace(xml.charAt(j))) j++;
            if (j >= n || (xml.charAt(j) != '"' && xml.charAt(j) != '\'')) { out.append(xml, attrStart, j); i = j; continue; }
            char q = xml.charAt(j);
            int close = xml.indexOf(q, j + 1);
            if (close < 0) { out.append(xml, attrStart, n); return n; }
            String body = xml.substring(j + 1, close);
            if (EXPR_ATTRS.contains(attr) && (body.indexOf('<') >= 0 || body.indexOf('&') >= 0)) {
                body = LONE_AMP.matcher(body).replaceAll("&amp;").replace("<", "&lt;");
            }
            out.append(xml, attrStart, j + 1).append(body).append(q);
            i = close + 1;
        }
        return n;
    }

    private static boolean isNameStart(char c) {
        return Character.isLetter(c) || c == '_' || c == ':';
    }

    private static boolean isNameChar(char c) {
        return isNameStart(c) || Character.isDigit(c) || c == '-' || c == '.';
    }

    public static UiNode parse(String xml) throws UiParseException {
        xml = escapeLenientXml(xml);
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_COALESCING, true); // CDATA(<style> 안의 CSS 등)를 일반 텍스트와 합친다
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        f.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);   // class:이름, style:속성, bind:속성 을 선언 없이 쓴다(속성 이름은 접두어:이름 그대로)
        try {
            // JDK 기본 상한(jdk.xml.maxElementDepth, 설정에 따라 100 등)보다 아래 우리 상한이 먼저 걸리게 한다(같은 문서가 JDK 설정에 따라 갈리지 않게)
            f.setProperty("jdk.xml.maxElementDepth", UiNode.MAX_DEPTH + 1);
        } catch (IllegalArgumentException ignored) {
            // 이 속성을 모르는 다른 StAX 구현: 아래 우리 검사만으로 충분하다
        }
        try {
            XMLStreamReader r = f.createXMLStreamReader(new StringReader(xml));
            Deque<UiNode> stack = new ArrayDeque<>();
            UiNode root = null;
            int counter = 0;
            while (r.hasNext()) {
                switch (r.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        UiNode n = new UiNode(r.getLocalName());
                        n.setSourceIndex(counter++);
                        if (r.getLocation() != null) n.setSourceLine(r.getLocation().getLineNumber());
                        for (int i = 0; i < r.getAttributeCount(); i++) {
                            String prefix = r.getAttributePrefix(i);
                            String local = r.getAttributeLocalName(i);
                            n.attributes().put(prefix == null || prefix.isEmpty() ? local : prefix + ":" + local, r.getAttributeValue(i));
                        }
                        if (stack.size() >= UiNode.MAX_DEPTH) {          // 레이아웃·그리기 재귀가 렌더 스레드 스택을 넘기지 않게(UiNode.MAX_DEPTH)
                            int line = r.getLocation() != null ? r.getLocation().getLineNumber() : -1;
                            int column = r.getLocation() != null ? r.getLocation().getColumnNumber() : -1;
                            throw UiParseException.tooDeep(I18n.tr("better_uiux.xml.too_deep", UiNode.MAX_DEPTH), line, column);
                        }
                        if (stack.isEmpty()) root = n; else stack.peek().append(n);
                        stack.push(n);
                    }
                    case XMLStreamConstants.CHARACTERS -> {
                        // 글자는 텍스트 노드가 된다. 공백뿐인 글자(들여쓰기)는 버린다(레이아웃에 영향이 없고 DOM 을 깔끔하게 둔다).
                        if (!stack.isEmpty() && !r.isWhiteSpace()) stack.peek().appendText(r.getText());
                    }
                    case XMLStreamConstants.END_ELEMENT -> stack.pop();
                    default -> { }
                }
            }
            if (root == null) throw new UiParseException(I18n.tr("better_uiux.xml.empty_document"), -1);
            return root;
        } catch (XMLStreamException e) {
            int line = e.getLocation() != null ? e.getLocation().getLineNumber() : -1;
            int column = e.getLocation() != null ? e.getLocation().getColumnNumber() : -1;
            throw new UiParseException(cleanMessage(e.getMessage()), line, column);
        }
    }

    /**
     * 이미 만든 트리가 {@link UiNode#MAX_DEPTH} 층을 넘지 않는지 본다. {@link #parse} 는 파일마다 따로 검사하므로, template/use·include·component 를
     * 펼치며 겹쳐 붙은 깊이(파일 하나하나는 상한 아래여도 합치면 넘는다)는 문서를 조립한 뒤 이것으로 잡는다. 반복문이라 깊은 트리에서도 안전하다.
     *
     * @throws UiParseException {@link UiParseException#tooDeep()} 인 오류(넘친 첫 요소의 줄과, include 로 들어온 요소면 그 파일)
     */
    public static void checkDepth(UiNode root) throws UiParseException {
        if (root == null || root.isText()) return;
        Deque<UiNode> nodesLeft = new ArrayDeque<>();
        Deque<Integer> levels = new ArrayDeque<>();
        nodesLeft.push(root);
        levels.push(1);
        while (!nodesLeft.isEmpty()) {
            UiNode n = nodesLeft.pop();
            int level = levels.pop();
            if (level > UiNode.MAX_DEPTH) throw tooDeep(n);
            for (UiNode c : n.children()) {
                nodesLeft.push(c);
                levels.push(level + 1);
            }
        }
    }

    /** 요소 {@code n} 이 상한을 넘었다는 {@link UiParseException#tooDeep()} 오류(그 요소의 줄과, include 로 들어온 요소면 그 파일). 문서 조립 단계(UiExpander)도 쓴다. */
    public static UiParseException tooDeep(UiNode n) {
        return UiParseException.tooDeep(I18n.tr("better_uiux.xml.too_deep", UiNode.MAX_DEPTH),
                n.sourceLine() > 0 ? n.sourceLine() : -1, -1, n.sourceFile());
    }
}
