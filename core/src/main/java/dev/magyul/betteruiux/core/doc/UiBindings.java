package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 속성 바인딩: 값이 바뀌면 요소의 실제 속성을 고친다.
 * <ul>
 *   <li>{@code class.low="player.health < 6"} (또는 {@code class:low}, 결정 D25) — 식이 참이면 클래스 {@code low} 를 붙이고, 거짓이면 뗀다(다른 클래스는 건드리지 않는다).</li>
 *   <li>{@code style.width="{xp}%"} (또는 {@code style:width}) — 글자(바인딩 포함)를 인라인 스타일 {@code width} 로 둔다. 비면 지운다.</li>
 *   <li>{@code value="{=draft}"} — 양방향: 불러올 때 {@code bind:value="draft"} 로 바꿔 두고, 실제 {@code value} 는 데이터 값을 따른다.
 *       위젯(입력·슬라이더·체크박스)이나 스크립트가 속성을 바꾸면 그 값을 데이터({@code document.data})로 돌려 쓴다.</li>
 * </ul>
 * 실제 속성을 쓰므로 위젯·선택자({@code :checked}, {@code .low})·스크립트는 보통 속성과 똑같이 본다. 모든 메서드는 문서 잠금 아래에서 불린다.
 */
final class UiBindings {
    private static final Pattern TWO_WAY = Pattern.compile("\\{\\s*=\\s*([A-Za-z0-9_.\\-]+)\\s*}");

    private static final class Bound {
        final Map<String, String> classes = new LinkedHashMap<>();
        /** 클래스 이름 → 작성자가 쓴 속성 이름({@code class.low} 또는 {@code class:low}). 경고에 그대로 보인다. */
        final Map<String, String> classAttrs = new HashMap<>();
        final Map<String, String> styles = new LinkedHashMap<>();
        final Map<String, String> twoWay = new LinkedHashMap<>();
        final Set<String> appliedClasses = new HashSet<>();
        final Map<String, String> appliedStyles = new HashMap<>();
    }

    private final UiDocument doc;
    private final Map<UiNode, Bound> bound = new IdentityHashMap<>();
    private final List<UiNode> pending = new ArrayList<>();
    private final Set<String> warned = new HashSet<>();
    private long seen = Long.MIN_VALUE;
    private boolean writing;

    UiBindings(UiDocument doc) { this.doc = doc; }

    /** 노드와 자손에서 바인딩 속성을 찾는다(양방향 {@code {=경로}} 는 {@code bind:} 로 바꾼다). 찾은 것은 다음 갱신 때 적용된다. */
    void scan(UiNode n) {
        if (n.isText()) return;
        Bound b = null;
        for (Map.Entry<String, String> a : new ArrayList<>(n.attributes().entrySet())) {
            String name = a.getKey(), low = name.toLowerCase(Locale.ROOT), v = a.getValue();
            if ((low.startsWith("class:") || low.startsWith("class.")) && name.length() > 6) {   // class.이름 은 XML 접두어가 아니라 IDE 가 경고하지 않는다
                (b = b == null ? new Bound() : b).classes.put(name.substring(6), v);
                b.classAttrs.put(name.substring(6), name);
            } else if ((low.startsWith("style:") || low.startsWith("style.")) && name.length() > 6) {
                (b = b == null ? new Bound() : b).styles.put(dev.magyul.betteruiux.core.style.Stylesheet.propName(name.substring(6)), v);   // --변수 는 철자 그대로
            } else if (low.startsWith("bind:") && name.length() > 5) {
                (b = b == null ? new Bound() : b).twoWay.put(name.substring(5), v.trim());
            } else if (v != null && v.indexOf('=') > 0) {
                Matcher m = TWO_WAY.matcher(v.trim());
                if (m.matches()) {
                    n.attributes().remove(name);
                    n.attributes().put("bind:" + name, m.group(1));
                    (b = b == null ? new Bound() : b).twoWay.put(name, m.group(1));
                }
            }
        }
        if (b != null) {
            bound.put(n, b);
            pending.add(n);
        }
        for (UiNode c : n.children()) scan(c);
    }

    /** 데이터가 바뀌었으면(또는 새로 찾은 노드가 있으면) 실제 속성을 고친다. */
    void update(long version) {
        if (version != seen) {
            seen = version;
            pending.clear();
            for (Map.Entry<UiNode, Bound> e : new ArrayList<>(bound.entrySet())) {
                if (!connected(e.getKey())) bound.remove(e.getKey());
                else apply(e.getKey(), e.getValue());
            }
        } else if (!pending.isEmpty()) {
            List<UiNode> now = new ArrayList<>(pending);
            pending.clear();
            for (UiNode n : now) {
                Bound b = bound.get(n);
                if (b != null && connected(n)) apply(n, b);
            }
        }
    }

    private boolean connected(UiNode n) { return doc.rootNode().isAncestorOf(n); }

    private void apply(UiNode n, Bound b) {
        if (!b.classes.isEmpty()) applyClasses(n, b);
        for (Map.Entry<String, String> s : b.styles.entrySet()) {
            String text = doc.interpolate(s.getValue());
            // 값 하나만 받는다: 데이터(스크립트가 dataSet 으로 쓸 수 있다)에 든 ';' '{' '}' 로 선언을 더 끼워 넣지 못하게 한다
            String v = text == null || text.isBlank() || text.contains("{") || text.contains("}") || text.contains(";") ? null : text.trim();
            // 스크립트 데이터가 있는 문서: 값에 든 이미지 주소는 스크립트가 직접 쓴 스타일과 같은 검사를 지나야 한다(url(file:…) 등, code-issues 8.10-3)
            if (v != null && !v.equals(s.getValue().trim()) && doc.hasScriptData()
                    && !dev.magyul.betteruiux.core.script.ScriptDom.safeStyleValue(v)) {
                if (warned.add("url|" + s.getKey() + "|" + v)) doc.directiveWarning(n, I18n.tr("better_uiux.doc.bound_style_unsafe_image", n.tag(), s.getKey(), v));
                v = null;
            }
            if (java.util.Objects.equals(v, b.appliedStyles.get(s.getKey())) && b.appliedStyles.containsKey(s.getKey())) continue;
            b.appliedStyles.put(s.getKey(), v);
            String fv = v;
            write(() -> doc.elementOf(n).setStyle(s.getKey(), fv));
        }
        for (Map.Entry<String, String> t : b.twoWay.entrySet()) {
            String attr = t.getKey();
            Object v = doc.lookup(t.getValue());
            if (v == null && !attr.equalsIgnoreCase("checked")) continue;           // 아직 값이 없으면 속성을 그대로 둔다(위젯 기본값)
            String text = attr.equalsIgnoreCase("checked") ? (BindExpr.truthy(v) ? "true" : null) : UiDocument.dataText(v);
            if (!java.util.Objects.equals(text, n.attr(attr))) write(() -> doc.elementOf(n).setAttr(attr, text));
        }
    }

    private void applyClasses(UiNode n, Bound b) {
        Set<String> want = new LinkedHashSet<>();
        for (Map.Entry<String, String> c : b.classes.entrySet()) {
            BindExpr e = BindExpr.tryParse(c.getValue() == null ? "" : c.getValue().trim());
            if (e == null) {
                if (warned.add("class|" + c.getValue())) {
                    doc.directiveWarning(n, I18n.tr("better_uiux.doc.directive_bad_expr", n.tag(), b.classAttrs.getOrDefault(c.getKey(), "class." + c.getKey()), c.getValue(), "?"));
                }
                continue;
            }
            if (e.test(doc::lookup)) want.add(c.getKey());
        }
        String cur = n.attr("class");
        List<String> classes = new ArrayList<>();
        if (cur != null) for (String s : cur.trim().split("\\s+")) if (!s.isEmpty()) classes.add(s);
        List<String> before = new ArrayList<>(classes);
        classes.removeIf(s -> b.appliedClasses.contains(s) && !want.contains(s));
        for (String w : want) if (!classes.contains(w)) classes.add(w);
        b.appliedClasses.clear();
        b.appliedClasses.addAll(want);
        if (!classes.equals(before)) {
            String v = classes.isEmpty() ? null : String.join(" ", classes);
            write(() -> doc.elementOf(n).setAttr("class", v));
        }
    }

    private void write(Runnable r) {
        writing = true;
        try {
            r.run();
        } finally {
            writing = false;
        }
    }

    /** 속성이 바뀌었다: 양방향으로 묶인 속성이면 값을 데이터로 돌려 쓴다(이 클래스가 쓴 것은 빼고). */
    void written(UiNode n, String name, String value) {
        if (writing) return;
        Bound b = bound.get(n);
        if (b == null) return;
        String path = b.twoWay.get(name);
        if (path == null) return;
        Object v;
        if (name.equalsIgnoreCase("checked") || name.equalsIgnoreCase("open")) {
            v = UiNode.flagValue(value);                                    // 위젯·선택자와 같은 HTML 식(결정 D9)
        } else if ((n.tag().equals("slider") || n.tag().equals("progress") || n.tag().equals("number")) && name.equals("value")) {
            double d = BindExpr.num(value);
            v = Double.isNaN(d) ? (Object) value : (Object) d;
        } else {
            v = value == null ? "" : value;
        }
        if (!doc.writePath(path, v) && warned.add("ro|" + path)) {
            doc.directiveWarning(n, I18n.tr("better_uiux.doc.bind_readonly", name, path));
        }
    }
}
