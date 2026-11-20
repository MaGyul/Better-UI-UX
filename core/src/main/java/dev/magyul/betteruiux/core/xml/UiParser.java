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

    private static final java.util.regex.Pattern STYLE_BLOCK = java.util.regex.Pattern.compile("(<style(?:[ \t\r\n][^>]*)?>)(.*?)(</style>)", java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern LONE_AMP = java.util.regex.Pattern.compile("&(?!(?:amp|lt|gt|quot|apos|#[0-9]+|#x[0-9a-fA-F]+);)");

    /**
     * {@code <style>} 안의 CSS 중첩({@code &:hover { }})에 쓰는 {@code &} 가 XML 에서는 엔티티 시작이라 파싱이 깨진다. CDATA 로 감싸지 않은
     * style 블록 안의 단독 {@code &} 를 {@code &amp;} 로 바꿔 준다(이미 엔티티인 것과 CDATA 블록은 그대로).
     */
    static String escapeStyleAmpersands(String xml) {
        if (xml.indexOf('&') < 0) return xml;
        java.util.regex.Matcher m = STYLE_BLOCK.matcher(xml);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String body = m.group(2);
            if (!body.contains("<![CDATA[")) body = LONE_AMP.matcher(body).replaceAll("&amp;");
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(m.group(1) + body + m.group(3)));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** StAX 메시지 앞의 "ParseError at [row,col]:[3,5]
Message: " 를 뗀다(위치는 따로 보여 준다). */
    static String cleanMessage(String m) {
        if (m == null) return "";
        int at = m.indexOf("Message:");
        return (at >= 0 ? m.substring(at + "Message:".length()) : m).trim();
    }

    private static final java.util.regex.Pattern EXPR_ATTR = java.util.regex.Pattern.compile("(\\s(?:test|each|key)\\s*=\\s*)(\"[^\"]*\"|'[^']*')");

    /**
     * 지시자의 식 속성({@code <if test="hp < 6 && on">}, {@code each}, {@code key})에 XML 이 허용하지 않는 {@code <} 와 단독 {@code &} 를 그대로 쓸 수 있게
     * {@code &lt;} / {@code &amp;} 로 바꿔 준다(이미 엔티티로 쓴 것은 그대로).
     */
    static String escapeExpressionAttrs(String xml) {
        if (xml.indexOf("test") < 0 && xml.indexOf("each") < 0 && xml.indexOf("key") < 0) return xml;
        java.util.regex.Matcher m = EXPR_ATTR.matcher(xml);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = m.group(2);
            String body = v.substring(1, v.length() - 1);
            if (body.indexOf('<') >= 0 || body.indexOf('&') >= 0) {
                body = LONE_AMP.matcher(body).replaceAll("&amp;").replace("<", "&lt;");
            }
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(m.group(1) + v.charAt(0) + body + v.charAt(0)));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static UiNode parse(String xml) throws UiParseException {
        xml = escapeExpressionAttrs(escapeStyleAmpersands(xml));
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
