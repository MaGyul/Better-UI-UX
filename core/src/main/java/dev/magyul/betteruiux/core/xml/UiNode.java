package dev.magyul.betteruiux.core.xml;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UI 트리(DOM) 노드 하나: XML 요소 또는 텍스트 노드({@link #TEXT}). 마인크래프트 클래스에 의존하지 않는다.
 * <p>
 * 자식은 두 가지로 볼 수 있다: {@link #childNodes()} 는 텍스트 노드까지 모두(문서 순서), {@link #children()} 는 요소만이다.
 * 레이아웃, 선택자, 위젯은 요소만 보고, 요소의 글자({@link #text()})는 자식 텍스트 노드들을 이어 붙인 것이다.
 * 구조를 바꿀 때는 {@link #append}, {@link #insert}, {@link #insertBefore}, {@link #detach} 를 쓴다(부모 포인터와 두 목록을 함께 갱신한다).
 */
public final class UiNode {
    /** 텍스트 노드의 tag. */
    public static final String TEXT = "#text";
    /**
     * 요소를 겹칠 수 있는 최대 층 수(맨 위 요소가 1층). {@link UiParser} 와 스크립트 DOM({@code ScriptDom})이 이보다 깊은 트리를 거절한다.
     * 스타일 계산·레이아웃·그리기가 재귀라 트리가 깊으면 렌더 스레드에서 StackOverflowError 가 나고 게임이 튕기기 때문이다.
     * <p>
     * 128 인 이유: 실제 화면은 많아야 수십 층이라 넉넉하다. 반면 잰 값(2026-11, JDK 25, JIT 전 해석 실행이 가장 나쁨)으로는 256KB 스택 스레드에서
     * {@code <column>}/{@code <row>} 사슬이 약 150층에서 넘쳤고(층마다 약 1.7KB, {@code contentW → prefW → flowLine} 재귀), 512KB 에서는 약 340층이다.
     * 렌더 스레드(메인 스레드, 보통 1MB)는 그 몇 배라 여유가 크다. 레이아웃 시간도 깊이에 따라 빠르게 늘어(약 600층에 몇 초) 그 점에서도 낮게 둔다.
     * {@code ScriptDomSecurityTest} 가 256KB 스택에서 이 깊이의 사슬을 배치·그려 본다. 파서는 파일마다, 문서 조립({@code UiDocument.parse},
     * {@code UiDocumentLoader})은 template/include/component 를 펼치면서 결과를 붙이기 전에({@code UiExpander}, 펼치는 동안의 재귀 순회도 지킨다)
     * 그리고 펼친 뒤에 한 번 더 검사한다({@link UiParser#checkDepth}).
     * <p>
     * 이 상한은 스택 넘침만 막는다. {@code <grid>} 를 겹치면 레이아웃 시간이 층마다 몇 배씩 늘어(2026-11 측정: 14층 약 1초, 16층 약 10초)
     * 이 상한보다 훨씬 얕은 문서로도 렌더 스레드가 멈출 수 있다. 그것은 따로 고쳐야 한다.
     */
    public static final int MAX_DEPTH = 128;
    private static final java.util.concurrent.atomic.AtomicInteger NEXT_UID = new java.util.concurrent.atomic.AtomicInteger();
    private final int uid = NEXT_UID.incrementAndGet();
    private final String tag;
    private final Map<String, String> attributes = new LinkedHashMap<>();
    private final List<UiNode> children = new ArrayList<>();          // 요소만
    private final List<UiNode> nodes = new ArrayList<>();             // 텍스트 노드까지 모두
    private UiNode parent;
    private String text = "";                                          // 텍스트 노드의 글자
    private Object userData;
    private int sourceIndex = -1;
    private int sourceLine;                                            // 소스 줄(1부터, 모르면 0)
    private String sourceFile;                                         // include 로 들어온 노드의 파일(메인 문서면 null)

    public UiNode(String tag) { this.tag = tag; }

    /** 새 텍스트 노드. */
    public static UiNode textNode(String data) {
        UiNode n = new UiNode(TEXT);
        n.text = data == null ? "" : data;
        return n;
    }

    public String tag() { return tag; }

    public boolean isText() { return TEXT.equals(tag); }

    /** 프로세스 안에서 유일한 번호(1부터). 스크립트가 노드를 가리킬 때 쓴다. 복사본({@link #copy})은 새 번호를 받는다. */
    public int uid() { return uid; }

    public Map<String, String> attributes() { return attributes; }

    /** 요소 자식 목록(읽기용으로 취급). 변경은 {@link #append}/{@link #insert}/{@link #detach} 로. */
    public List<UiNode> children() { return children; }

    /** 텍스트 노드까지 포함한 모든 자식(읽기용으로 취급). */
    public List<UiNode> childNodes() { return nodes; }

    public UiNode parent() { return parent; }

    /** 텍스트 노드면 그 글자, 요소면 자식 텍스트 노드들의 글자를 이어 붙인 것(자손 요소의 글자는 들어가지 않는다). */
    public String text() {
        if (isText()) return text;
        String only = null;
        StringBuilder sb = null;
        for (UiNode c : nodes) {
            if (!c.isText()) continue;
            if (only == null && sb == null) only = c.text;
            else {
                if (sb == null) sb = new StringBuilder(only);
                sb.append(c.text);
            }
        }
        return sb != null ? sb.toString() : only != null ? only : "";
    }

    /**
     * 텍스트 노드면 글자를 바꾼다. 요소면 자식 텍스트 노드를 모두 지우고 글자 하나(비어 있으면 없음)를 맨 앞에 둔다(요소 자식은 그대로).
     */
    public void setText(String text) {
        String t = text == null ? "" : text;
        if (isText()) {
            this.text = t;
            return;
        }
        for (UiNode c : new ArrayList<>(nodes)) if (c.isText()) c.detach();
        if (!t.isEmpty()) insertBefore(textNode(t), nodes.isEmpty() ? null : nodes.get(0));
    }

    /** 끝에 글자를 덧붙인다(마지막 자식이 텍스트 노드면 거기에 잇는다). 파서가 쓴다. */
    public void appendText(String t) {
        if (t == null || t.isEmpty()) return;
        UiNode last = nodes.isEmpty() ? null : nodes.get(nodes.size() - 1);
        if (last != null && last.isText()) last.text = last.text + t;
        else insertBefore(textNode(t), null);
    }

    public String attr(String name) { return attributes.get(name); }

    /** 커스텀 위젯 등이 노드에 붙여 두는 상태(리로드/재레이아웃에도 노드와 함께 유지된다). */
    public Object userData() { return userData; }

    public void setUserData(Object userData) { this.userData = userData; }

    /**
     * 원본 XML 에서 이 요소가 몇 번째(전위 순회, 0부터)인지. 확장(include/template)으로 생긴 노드나 코드로 만든 노드는 -1.
     * 에디터가 노드를 원본 텍스트 위치에 연결하는 데 쓴다.
     */
    public int sourceIndex() { return sourceIndex; }

    public void setSourceIndex(int i) { this.sourceIndex = i; }

    /** 이 요소의 시작 태그가 끝나는 줄(1부터, 모르면 0). 오류 화면의 위치 표시용. */
    public int sourceLine() { return sourceLine; }

    public void setSourceLine(int line) { this.sourceLine = line; }

    /** include 로 다른 파일에서 들어온 요소면 그 파일 경로, 메인 문서면 null. */
    public String sourceFile() { return sourceFile; }

    public void setSourceFile(String file) { this.sourceFile = file; }

    /**
     * 이 요소에 적힌 파일 참조({@code <link href>}, {@code <script src>}, {@code <import src>}, {@code <style>} 의 {@code @import})를
     * 풀 기준. UI 팩의 include·component 조각에서 온 요소만 그 조각 파일의 위치와 그 조각이 직접 적은 참조들(PackAssets 가 정하는 값)을
     * 갖고, 나머지는 null(문서 기준).
     * xml 패키지가 문서 소스에 기대지 않도록 {@code Object} 로 둔다. 복사본에도 이어진다.
     */
    public Object refBase() { return refBase; }

    public void setRefBase(Object base) { this.refBase = base; }

    private Object refBase;

    private boolean generated;

    /** 끝난 명령형 애니메이션이 확정한 값(속성 → 값, 없으면 null). 문서 소스가 아니라 실행 중의 층이라 복사본에는 이어지지 않는다. */
    private Map<String, String> animatedStyle;

    /**
     * 끝난 명령형 애니메이션({@code el.animate()...play()})이 남긴 끝 값들. 캐스케이드에서 시트의 보통 규칙 위, 인라인 {@code style=""}
     * ·시트의 {@code !important} 아래에 놓이고, {@code :hover} 같은 상태 규칙에는 원래 그 자리의 시트 값처럼 진다. 없으면 빈 맵.
     */
    public Map<String, String> animatedStyle() { return animatedStyle == null ? Map.of() : animatedStyle; }

    /** {@link #animatedStyle} 의 한 속성을 정한다(null 이면 지운다). 바뀌었으면 true. */
    public boolean setAnimatedStyle(String prop, String value) {
        if (value == null) {
            if (animatedStyle == null || animatedStyle.remove(prop) == null) return false;
            if (animatedStyle.isEmpty()) animatedStyle = null;
            return true;
        }
        if (animatedStyle == null) animatedStyle = new LinkedHashMap<>();
        return !value.equals(animatedStyle.put(prop, value));
    }

    /** {@link #animatedStyle} 을 모두 지운다. 지운 것이 있었으면 true. */
    public boolean clearAnimatedStyle() {
        if (animatedStyle == null) return false;
        animatedStyle = null;
        return true;
    }

    /** {@code <for>}/{@code <if>} 가 틀에서 펼친 복사본인지(에디터는 이런 요소를 고치면 틀의 원문을 고친다). 복사본({@link #copy})에는 이어지지 않는다. */
    public boolean generated() { return generated; }

    public void setGenerated(boolean generated) { this.generated = generated; }

    public void append(UiNode child) { insertBefore(child, null); }

    /** {@code index} 번째 요소 자식 앞에 넣는다(요소 번호 기준. 텍스트 노드면 그 요소 바로 앞에 들어간다). */
    public void insert(int index, UiNode child) {
        check(child);
        child.detach();
        int at = Math.max(0, Math.min(index, children.size()));
        insertBefore(child, at < children.size() ? children.get(at) : null);
    }

    /** {@code ref}(이 노드의 자식, 텍스트 노드여도 된다) 앞에 넣는다. ref 가 null 이면 맨 뒤. */
    public void insertBefore(UiNode child, UiNode ref) {
        check(child);
        if (child == ref) return;
        if (ref != null && ref.parent != this) throw new IllegalArgumentException("ref is not a child");
        child.detach();
        int pos = ref == null ? nodes.size() : nodes.indexOf(ref);
        nodes.add(pos, child);
        child.parent = this;
        if (!child.isText()) {
            int ei = 0;                                                // 앞에 있는 요소 수 = 요소 목록에서의 자리
            for (int i = 0; i < pos; i++) if (!nodes.get(i).isText()) ei++;
            children.add(ei, child);
        }
    }

    private void check(UiNode child) {
        if (isText()) throw new IllegalArgumentException(I18n.tr("better_uiux.xml.text_children"));
        if (child.isAncestorOf(this)) throw new IllegalArgumentException(I18n.tr("better_uiux.xml.cycle"));
    }

    /** 부모에서 떼어낸다. */
    public void detach() {
        if (parent != null) {
            parent.nodes.remove(this);
            if (!isText()) parent.children.remove(this);
            parent = null;
        }
    }

    /** 다음(+1)/이전(-1) 형제 노드(텍스트 노드 포함). 없으면 null. */
    public UiNode siblingNode(int offset) {
        if (parent == null) return null;
        int i = parent.nodes.indexOf(this) + offset;
        return i < 0 || i >= parent.nodes.size() ? null : parent.nodes.get(i);
    }

    /** this 가 other 의 조상이거나 other 자신인지. */
    public boolean isAncestorOf(UiNode other) {
        for (UiNode n = other; n != null; n = n.parent) if (n == this) return true;
        return false;
    }

    /** 맨 위 조상부터 this 까지의 요소 수(맨 위 요소는 1, 텍스트 노드는 세지 않으므로 부모의 값과 같다). 반복문이라 깊은 사슬에서도 안전하다. */
    public int depth() {
        int d = 0;
        for (UiNode n = this; n != null; n = n.parent) if (!n.isText()) d++;
        return d;
    }

    /** this 를 맨 위로 한 하위 트리의 요소 층 수(자식 없는 요소는 1, 텍스트 노드는 0). 반복문으로 센다. */
    public int height() {
        if (isText()) return 0;
        int max = 0;
        java.util.ArrayDeque<UiNode> nodesLeft = new java.util.ArrayDeque<>();
        java.util.ArrayDeque<Integer> levels = new java.util.ArrayDeque<>();
        nodesLeft.push(this);
        levels.push(1);
        while (!nodesLeft.isEmpty()) {
            UiNode n = nodesLeft.pop();
            int level = levels.pop();
            max = Math.max(max, level);
            for (UiNode c : n.children) {
                nodesLeft.push(c);
                levels.push(level + 1);
            }
        }
        return max;
    }

    /** 속성/텍스트/자식을 깊게 복사한다(부모와 userData 는 복사하지 않는다). */
    public UiNode copy() {
        if (isText()) return textNode(text);
        UiNode c = new UiNode(tag);
        c.attributes.putAll(attributes);
        c.sourceLine = sourceLine;
        c.sourceFile = sourceFile;
        c.refBase = refBase;
        for (UiNode child : nodes) c.append(child.copy());
        return c;
    }
}
