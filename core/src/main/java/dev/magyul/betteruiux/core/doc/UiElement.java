package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.style.Selector;
import dev.magyul.betteruiux.core.style.StyleResolver;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 모드/스크립트가 문서 요소를 읽고 바꾸는 핸들(DOM 의 Element 에 해당). {@link UiDocument#query} 로 얻는다.
 * 변경은 다음 프레임에 스타일/레이아웃이 다시 계산되어 반영된다. 마인크래프트 렌더 스레드에서 호출할 것.
 */
public final class UiElement {
    private final UiDocument doc;
    private final UiNode node;

    UiElement(UiDocument doc, UiNode node) {
        this.doc = doc;
        this.node = node;
    }

    public UiNode node() { return node; }

    public UiDocument document() { return doc; }

    public String tag() { return node.tag(); }

    public String id() { return node.attr("id"); }

    @Override public boolean equals(Object o) { return o instanceof UiElement e && e.node == node && e.doc == doc; }

    @Override public int hashCode() { return System.identityHashCode(node); }

    // ---- 속성 / 텍스트 / 클래스 ----

    public String attr(String name) { return node.attr(name); }

    /**
     * @param value null 이면 속성을 제거한다. {@code style} 을 통째로 바꾸거나 지우면(스크립트의 {@code style.cssText},
     *              {@code removeAttribute('style')} 등) 끝난 애니메이션이 확정한 끝 값({@link UiNode#animatedStyle()})도 지운다.
     */
    public UiElement setAttr(String name, String value) {
        doc.lock().lock();
        try {
            String old = node.attr(name);
            if (value == null) node.attributes().remove(name);
            else node.attributes().put(name, value);
            if (name.equals("style")) node.clearAnimatedStyle();
            doc.markDirty();
            if (!java.util.Objects.equals(old, value)) {
                doc.notifyAttribute(node, name, old);
                doc.attributeWritten(node, name, value);           // value="{=draft}" 같은 양방향 바인딩이면 데이터로 돌려 쓴다
            }
        } finally {
            doc.lock().unlock();
        }
        return this;
    }

    /** label/button 의 텍스트({@code text} 속성 우선, 없으면 본문). */
    public String text() {
        String t = node.attr("text");
        return t != null ? t : node.text().trim();
    }

    public UiElement setText(String text) { return setAttr("text", text); }

    public boolean hasClass(String name) { return classes().contains(name); }

    public UiElement addClass(String name) {
        List<String> c = classes();
        if (!c.contains(name)) {
            c.add(name);
            writeClasses(c);
        }
        return this;
    }

    public UiElement removeClass(String name) {
        List<String> c = classes();
        if (c.remove(name)) writeClasses(c);
        return this;
    }

    public UiElement toggleClass(String name, boolean on) { return on ? addClass(name) : removeClass(name); }

    private List<String> classes() {
        String cls = node.attr("class");
        List<String> c = new ArrayList<>();
        if (cls != null && !cls.isBlank()) c.addAll(List.of(cls.trim().split("\\s+")));
        return c;
    }

    private void writeClasses(List<String> c) { setAttr("class", c.isEmpty() ? null : String.join(" ", c)); }

    // ---- 스타일 ----

    /** 인라인 스타일(가장 높은 우선순위)을 설정한다. @param value null 이면 해당 속성 제거. */
    public UiElement setStyle(String prop, String value) {
        doc.lock().lock();
        try {
            return setStyleLocked(prop, value);
        } finally {
            doc.lock().unlock();
        }
    }

    private UiElement setStyleLocked(String prop, String value) {
        String old = node.attr("style");
        setStyleRaw(prop, value);
        if (!java.util.Objects.equals(old, node.attr("style"))) doc.notifyAttribute(node, "style", old);
        return this;
    }

    private void setStyleRaw(String prop, String value) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(node.attr("style"))) m.put(d.prop(), d.value());
        String key = Stylesheet.propName(prop);          // --변수 는 대소문자를 구분한다
        // 직접 적은 값이 애니메이션이 확정한 끝 값을 대신한다(지워도 되살아나지 않는다). 별칭(background-color → background)과
        // 이 속성이 통째로 덮는 롱핸드(padding → padding-left, border-width → border)의 끝 값도 함께 지운다
        for (Map.Entry<String, String> e : List.copyOf(node.animatedStyle().entrySet())) {
            if (StyleResolver.replaces(key, value != null ? value : e.getValue(), e.getKey(), e.getValue())) {
                node.setAnimatedStyle(e.getKey(), null);
            }
        }
        String canonical = StyleResolver.canonicalProp(key);
        m.keySet().removeIf(k -> !k.equals(key) && StyleResolver.canonicalProp(k).equals(canonical));   // 같은 속성의 다른 이름
        if (value == null) {
            m.remove(key);
        } else {
            // 뒤에 있는 선언이 이 속성을 (일부라도) 덮으면 맨 뒤로 옮겨 새 값이 이기게 한다(padding-left: 4 뒤의 padding 등)
            boolean after = false, covered = false;
            for (Map.Entry<String, String> e : m.entrySet()) {
                if (after && StyleResolver.overlaps(key, value, e.getKey(), e.getValue())) covered = true;
                if (e.getKey().equals(key)) after = true;
            }
            if (covered) m.remove(key);
            m.put(key, value);
        }
        if (m.isEmpty()) {
            node.attributes().remove("style");
        } else {
            StringBuilder sb = new StringBuilder();
            m.forEach((k, v) -> sb.append(k).append(": ").append(v).append("; "));
            node.attributes().put("style", sb.toString().trim());
        }
        doc.markDirty();
        
    }

    /**
     * 끝난 애니메이션의 끝 값을 요소의 애니메이션 층({@link UiNode#animatedStyle()})에 확정한다. 인라인 스타일과 달리 {@code :hover} 같은
     * 상태 규칙을 막지 않는다. @param value null 이면 지운다
     */
    void setAnimatedStyle(String prop, String value) {
        doc.lock().lock();
        try {
            if (node.setAnimatedStyle(Stylesheet.propName(prop), value)) doc.markDirty();
        } finally {
            doc.lock().unlock();
        }
    }

    /** 인라인 스타일({@code style=""})에 적힌 값(없으면 null). */
    public String inlineStyle(String prop) {
        String p = Stylesheet.propName(prop);
        for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(node.attr("style"))) if (d.prop().equals(p)) return d.value();
        return null;
    }

    /** 해석된(computed) 스타일 값. 레이아웃 전이면 null. */
    public String style(String prop) {
        LayoutBox b = box();
        return b == null ? null : b.style.get(prop);
    }

    public UiElement setVisible(boolean visible) { return setStyle("visible", visible ? null : "false"); }

    public UiElement setEnabled(boolean enabled) { return setAttr("enabled", enabled ? null : "false"); }

    // ---- 트리 ----

    public UiElement parent() { return node.parent() == null ? null : doc.element(node.parent()); }

    public List<UiElement> children() {
        List<UiElement> r = new ArrayList<>();
        for (UiNode c : node.children()) r.add(doc.element(c));
        return r;
    }

    public UiElement appendChild(UiElement child) { return insertBefore(child, null); }

    /** {@code child} 를 {@code ref} 앞에 넣는다(ref 가 null 이면 맨 뒤). 다른 곳에 붙어 있던 요소는 옮겨진다. */
    public UiElement insertBefore(UiElement child, UiElement ref) {
        doc.insertNode(node, child.node, ref == null ? null : ref.node);
        return child;
    }

    /** XML 조각({@code <label text="x"/>})을 파싱해 자식으로 붙이고 새 요소를 돌려준다. */
    public UiElement appendChild(String xml) throws UiParseException {
        UiNode n = UiParser.parse(xml);
        return insertBefore(doc.element(n), null);
    }

    /** 문서에서 이 요소를 제거한다. */
    public void remove() {
        doc.removeNode(node);
    }

    public UiElement query(String selector) { return doc.queryFrom(node, selector, false).stream().findFirst().orElse(null); }

    public List<UiElement> queryAll(String selector) { return doc.queryFrom(node, selector, false); }

    /** 이 요소 또는 조상 중 선택자에 맞는 가장 가까운 요소. */
    public UiElement closest(String selector) {
        Selector s = Selector.parse(selector);
        for (UiNode n = node; n != null; n = n.parent()) if (s.matches(n)) return doc.element(n);
        return null;
    }

    // ---- 애니메이션 ----

    /** Java 로 이 요소를 움직이는 빌더. CSS 의 transition/@keyframes 와 함께 쓸 수 있다. */
    public UiAnimation animate() { return new UiAnimation(doc, this); }

    // ---- 이벤트 ----

    /** @return 핸들러 등록 해제 함수 */
    public Runnable on(UiEvent.Type type, UiEvent.Handler handler) { return doc.addHandler(node, null, type, handler); }

    // ---- 레이아웃 결과 ----

    /** 마지막 레이아웃 결과. 아직 레이아웃되지 않았거나 문서에서 제거됐으면 null. */
    public LayoutBox box() { return doc.boxOf(node); }

    public int x() { LayoutBox b = box(); return b == null ? 0 : b.x; }

    public int y() { LayoutBox b = box(); return b == null ? 0 : b.y; }

    public int width() { LayoutBox b = box(); return b == null ? 0 : b.w; }

    public int height() { LayoutBox b = box(); return b == null ? 0 : b.h; }
}
