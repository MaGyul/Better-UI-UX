package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * 런타임 구조 지시자 {@code <for>} / {@code <if>}: 바인딩 값이 바뀔 때마다 다시 펼친다({@link UiExpander} 는 불러올 때 한 번).
 *
 * <pre>{@code
 * <for each="{quests}" as="q" index="i" key="{q.id}"><label text="{i}. {q.name}"/></for>
 * <for-empty><label text="없음"/></for-empty>
 * <if test="player.health < 6">...</if><else-if test="...">...</else-if><else>...</else>
 * }</pre>
 *
 * <ul>
 *   <li>지시자 요소는 트리에 <b>빈 표시(marker)</b>로 남고(레이아웃·선택자에서는 없는 것으로 본다), 내용(틀)은 떼어 둔다.
 *       펼친 결과는 표시 바로 뒤의 형제로 들어간다. 그래서 {@code row > label} 같은 선택자가 그대로 맞는다.</li>
 *   <li>반복 변수({@code q}, {@code i})는 펼칠 때 한 번 <b>블록 별칭</b>({@code __uiux3})으로 바꿔 쓴다. 별칭은 문서가
 *       {@code quests.4} 처럼 실제 경로로 푼다. 순서가 바뀌거나 앞 항목이 지워져도 별칭만 고치고 노드는 그대로 쓴다
 *       ({@code key} 가 같으면 포커스·입력 중인 글자·스크립트가 쥔 참조가 유지된다).</li>
 *   <li>항목 안의 값만 바뀌면 다시 펼치지 않는다(경로 바인딩이라 글자만 바뀐다). 개수나 key 가 바뀔 때만 구조를 고친다.</li>
 * </ul>
 * 모든 메서드는 문서 잠금 아래에서 불린다.
 */
final class UiDirectives {
    static final Set<String> TAGS = Set.of("for", "for-empty", "if", "else-if", "else");
    static final int MAX_ITEMS = 1000, MAX_NODES = 10_000;
    private static final Pattern PATH = Pattern.compile("[A-Za-z0-9_.\\-]+");

    private final UiDocument doc;
    private final List<Directive> top;
    private long seenVersion = Long.MIN_VALUE;
    private int aliasCounter;
    private int liveNodes;
    /** 마지막 갱신에서 예산이 모자라 못 만든 틀 중 가장 작은 노드 수(없으면 -1). */
    private int starvedNeed = -1;
    private final Set<String> warned = new HashSet<>();
    /** 문서를 만드는 중(파일 이름을 아직 모름)에 난 경고: 첫 갱신 때 보낸다. */
    private List<Object[]> pending = new ArrayList<>();
    /** 가상 목록({@code <list>}): 데이터가 그대로여도 스크롤하면 보이는 범위를 다시 본다. */
    private final List<ForDirective> windowed = new ArrayList<>();

    private UiDirectives(UiDocument doc) {
        this.doc = doc;
        this.top = new ArrayList<>();
    }

    /** 트리에서 지시자를 찾아 틀을 떼어 둔다. 지시자가 없으면 null(비용 없음). */
    static UiDirectives attach(UiDocument doc, UiNode root) {
        if (!hasDirective(root)) return null;
        UiDirectives d = new UiDirectives(doc);
        d.top.addAll(d.scan(root));
        return d;
    }

    private static boolean hasDirective(UiNode n) {
        for (UiNode c : n.children()) if (TAGS.contains(c.tag()) || c.tag().equals("list") || hasDirective(c)) return true;
        return false;
    }

    /** 바인딩 값이 바뀌었으면(또는 처음이면) 지시자를 다시 평가한다. */
    void update(long version) {
        if (pending != null) {
            for (Object[] w : pending) doc.directiveWarning((UiNode) w[0], (String) w[1]);
            pending = null;
        }
        if (version == seenVersion) {                             // 값은 그대로: 가상 목록만 스크롤에 맞춰 보이는 범위를 다시 본다
            windowed.removeIf(w -> w.disposed);
            for (ForDirective w : new ArrayList<>(windowed)) if (doc.rootNode().isAncestorOf(w.marker)) w.update();
            if (!roomForStarved()) return;                        // 스크롤로 자리가 났으면 예산에 걸렸던 것을 다시 해 본다
        }
        seenVersion = version;
        for (int pass = 0; pass < 2; pass++) {                    // 예산에 걸린 지시자 뒤에서 자리가 나면(문서 순서) 한 번 더 돈다
            starvedNeed = -1;
            for (Directive d : top) d.update();
            if (!roomForStarved()) break;
        }
    }

    /** 이번 갱신에서 예산에 걸려 못 만든 것 중 가장 작은 것이 지금은 들어가는지. */
    private boolean roomForStarved() {
        return starvedNeed >= 0 && liveNodes + starvedNeed <= MAX_NODES;
    }

    // ---- 찾기: 표시만 남기고 틀을 떼어 둔다 ----

    /** {@code parent} 의 자손에서 지시자를 찾는다(지시자의 틀 안은 펼칠 때 찾는다). */
    private List<Directive> scan(UiNode parent) {
        List<Directive> out = new ArrayList<>();
        List<UiNode> kids = new ArrayList<>(parent.children());
        Set<UiNode> used = new HashSet<>();
        for (int i = 0; i < kids.size(); i++) {
            UiNode c = kids.get(i);
            if (used.contains(c)) continue;
            switch (c.tag()) {
                case "for" -> {
                    UiNode empty = i + 1 < kids.size() && kids.get(i + 1).tag().equals("for-empty") ? kids.get(i + 1) : null;
                    if (empty != null) used.add(empty);
                    out.add(new ForDirective(c, empty));
                }
                case "if" -> {
                    List<UiNode> chain = new ArrayList<>(List.of(c));
                    for (int j = i + 1; j < kids.size(); j++) {
                        String t = kids.get(j).tag();
                        if (!t.equals("else-if") && !t.equals("else")) break;
                        chain.add(kids.get(j));
                        used.add(kids.get(j));
                        if (t.equals("else")) break;
                    }
                    out.add(new IfDirective(chain));
                }
                case "list" -> out.add(new ForDirective(c, null, true));   // 가상 목록: 상자는 그대로 두고 보이는 줄만 만든다
                case "else-if", "else", "for-empty" -> {
                    warn(c, I18n.tr("better_uiux.doc.directive_orphan", c.tag(), c.tag().equals("for-empty") ? "<for>" : "<if>"));
                    takeTemplate(c);                                   // 내용을 보이지 않게 한다
                }
                default -> out.addAll(scan(c));
            }
        }
        return out;
    }

    /** 표시의 내용을 떼어 틀로 돌려준다. */
    private static List<UiNode> takeTemplate(UiNode marker) {
        List<UiNode> t = new ArrayList<>(marker.childNodes());
        for (UiNode n : t) n.detach();
        return t;
    }

    private BindExpr expr(UiNode marker, String attr, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return BindExpr.parse(value.trim());
        } catch (IllegalArgumentException e) {
            warn(marker, I18n.tr("better_uiux.doc.directive_bad_expr", marker.tag(), attr, value, e.getMessage()));
            return null;
        }
    }

    private void warnOnce(UiNode at, String key, String message) {
        if (warned.add(key)) warn(at, message);
    }

    private void warn(UiNode at, String message) {
        if (pending != null) pending.add(new Object[] {at, message});
        else doc.directiveWarning(at, message);
    }

    // ---- 지시자 ----

    private abstract static class Directive {
        abstract void update();

        abstract void dispose();
    }

    /** 펼친 내용 한 묶음: 최상위 노드들과 그 안의 지시자, 반복 블록이면 별칭. */
    private final class Block {
        final List<UiNode> nodes;
        final List<Directive> nested;
        final String itemAlias, indexAlias;
        final int size;
        int index;
        boolean fresh = true;

        Block(List<UiNode> template, Map<String, String> vars, String itemAlias, String indexAlias, int index) {
            this.itemAlias = itemAlias;
            this.indexAlias = indexAlias;
            this.index = index;
            UiNode holder = new UiNode("fragment");
            int count = 0;
            for (UiNode t : template) {
                UiNode c = copyWithSource(t);
                if (!vars.isEmpty()) rewriteTree(c, vars);
                holder.append(c);
                count += size(c);
            }
            this.nested = scan(holder);                                // 틀 안의 <for>/<if> (반복 변수를 이미 별칭으로 바꾼 뒤)
            this.nodes = new ArrayList<>(holder.childNodes());
            for (UiNode n : nodes) n.detach();
            this.size = count;
            liveNodes += count;
        }

        void updateNested() { for (Directive d : nested) d.update(); }

        void dispose() {
            for (Directive d : nested) d.dispose();
            for (UiNode n : nodes) if (n.parent() != null) doc.removeNode(n);
            if (itemAlias != null) doc.removeAlias(itemAlias);
            if (indexAlias != null) doc.removeAlias(indexAlias);
            liveNodes -= size;
        }
    }

    /** {@code cursor} 바로 뒤부터 블록들의 노드를 차례로 놓는다(이미 그 자리면 건드리지 않는다). @return 마지막으로 놓은 노드 */
    private UiNode place(UiNode cursor, List<Block> blocks) {
        UiNode parent = cursor.parent();
        if (parent == null) return cursor;
        for (Block b : blocks) {
            for (UiNode n : b.nodes) {
                if (!b.fresh && n.parent() != parent) continue;         // 스크립트가 떼어 낸 노드는 다시 넣지 않는다
                UiNode next = cursor.siblingNode(1);
                if (next != n) doc.insertNode(parent, n, next);
                cursor = n;
            }
            b.fresh = false;
        }
        return cursor;
    }

    private final class IfDirective extends Directive {
        private record Branch(UiNode marker, BindExpr test, List<UiNode> template) {}

        private final List<Branch> branches = new ArrayList<>();
        private int active = -2;
        private Block content;

        IfDirective(List<UiNode> chain) {
            for (UiNode m : chain) {
                BindExpr t = m.tag().equals("else") ? null : expr(m, "test", m.attr("test"));
                if (t == null && !m.tag().equals("else") && m.attr("test") == null) {
                    warn(m, I18n.tr("better_uiux.doc.directive_missing", m.tag(), "test"));
                }
                branches.add(new Branch(m, t, takeTemplate(m)));
            }
        }

        @Override void update() {
            int pick = -1;
            for (int i = 0; i < branches.size(); i++) {
                Branch b = branches.get(i);
                if (b.marker().tag().equals("else") || (b.test() != null && b.test().test(doc::lookup))) {
                    pick = i;
                    break;
                }
            }
            if (pick != active) {
                if (content != null) content.dispose();
                content = null;
                if (pick < 0) {
                    active = pick;
                } else if (budget(branches.get(pick).marker(), branches.get(pick).template())) {
                    content = new Block(branches.get(pick).template(), Map.of(), null, null, 0);
                    place(branches.get(branches.size() - 1).marker(), List.of(content));
                    active = pick;
                } else {
                    active = -2;                                       // 예산이 모자라 못 만들었다: 다음 갱신에서 다시 해 본다
                }
            }
            if (content != null) content.updateNested();
        }

        @Override void dispose() {
            if (content != null) content.dispose();
            content = null;
            active = -2;
        }
    }

    private final class ForDirective extends Directive {
        private final UiNode marker, emptyMarker;
        private final List<UiNode> template, emptyTemplate;
        private final BindExpr each, key;
        private final String listPath, asVar, indexVar;
        private List<String> keys = null;
        private List<Block> blocks = new ArrayList<>();
        private Block empty;
        /** 가상 목록이면 위/아래 빈 자리(spacer)와 항목 높이. */
        private final UiNode topSpacer, bottomSpacer;
        private final int itemH;
        private int from;
        boolean disposed;

        ForDirective(UiNode marker, UiNode emptyMarker) { this(marker, emptyMarker, false); }

        ForDirective(UiNode marker, UiNode emptyMarker, boolean virtual) {
            this.marker = marker;
            this.emptyMarker = emptyMarker;
            this.template = takeTemplate(marker);
            this.emptyTemplate = emptyMarker == null ? List.of() : takeTemplate(emptyMarker);
            this.each = expr(marker, "each", marker.attr("each"));
            if (marker.attr("each") == null) warn(marker, I18n.tr("better_uiux.doc.directive_missing", "for", "each"));
            this.key = expr(marker, "key", marker.attr("key"));
            this.listPath = each == null ? null : each.singlePath();
            String as = marker.attr("as");
            this.asVar = as == null || as.isBlank() ? "item" : as.trim();
            String idx = marker.attr("index");
            this.indexVar = idx == null || idx.isBlank() ? null : idx.trim();
            if (virtual) {
                int h;
                try {
                    h = Integer.parseInt(String.valueOf(marker.attr("item-height")).trim());
                } catch (NumberFormatException e) {
                    h = 0;
                }
                if (h <= 0) {
                    warn(marker, I18n.tr("better_uiux.doc.directive_missing", "list", "item-height"));
                    h = 16;
                }
                this.itemH = h;
                this.topSpacer = spacer("top");
                this.bottomSpacer = spacer("bottom");
                marker.append(topSpacer);
                marker.append(bottomSpacer);
                windowed.add(this);
            } else {
                this.itemH = 0;
                this.topSpacer = this.bottomSpacer = null;
            }
        }

        private UiNode spacer(String which) {
            UiNode s = new UiNode("spacer");
            s.attributes().put("data-list-spacer", which);
            s.attributes().put("height", "0");
            return s;
        }

        private boolean virtual() { return topSpacer != null; }

        /** 가상 목록의 보이는 범위 [처음, 끝) ± 여유 3줄. 아직 배치 전이면 앞의 20줄. */
        private int[] window(int n) {
            LayoutBox b = doc.boxOf(marker);
            int view = b == null || b.h <= 0 ? 20 * itemH : b.h;
            int off = b != null && b.widget instanceof BuiltinWidgets.Scroll s ? s.scrollY() : 0;
            int first = Math.max(0, off / itemH - 3), last = Math.min(n, (off + view) / itemH + 1 + 3);
            return new int[] {Math.min(first, last), last};
        }

        private void setSpacer(UiNode s, int h) {
            String v = String.valueOf(Math.max(0, h));
            if (!v.equals(s.attr("height"))) doc.elementOf(s).setAttr("height", v);
        }

        @Override void update() {
            Object v = each == null ? null : each.eval(doc::lookup);
            List<?> items;
            if (v instanceof List<?> l) {
                items = l;
            } else {
                if (v != null) warnOnce(marker, "notlist|" + System.identityHashCode(this), I18n.tr("better_uiux.doc.for_not_list", marker.attr("each")));
                items = List.of();
            }
            if (!virtual() && items.size() > MAX_ITEMS) {
                warnOnce(marker, "max|" + System.identityHashCode(this), I18n.tr("better_uiux.doc.for_too_many", items.size(), MAX_ITEMS));
                items = items.subList(0, MAX_ITEMS);
            }
            int start = 0, end = items.size();
            if (virtual()) {
                int[] w = window(items.size());
                start = w[0];
                end = w[1];
            }
            List<String> next = keysOf(items, start, end);
            if (!next.equals(keys) || start != from) {
                keys = reconcile(items, next, start);                      // 실제로 만든 블록의 키만(예산에 걸린 것은 다음 갱신에서 다시 해 본다)
                from = start;
            } else if (listPath == null) {
                for (Block b : blocks) doc.setAlias(b.itemAlias, new Object[] {items.get(b.index)});   // 계산한 목록: 값이 바뀌었을 수 있다
            }
            if (virtual()) {
                setSpacer(topSpacer, start * itemH);
                setSpacer(bottomSpacer, (items.size() - end) * itemH);
            } else {
                showEmpty(items.isEmpty());
            }
            for (Block b : blocks) b.updateNested();
            if (empty != null) empty.updateNested();
        }

        private List<String> keysOf(List<?> items, int start, int end) {
            List<String> out = new ArrayList<>(Math.max(0, end - start));
            Set<String> seen = new HashSet<>();
            for (int n = start; n < end; n++) {
                String k;
                if (key == null) {
                    k = "#" + n;
                } else {
                    Object item = items.get(n);
                    int idx = n;
                    Function<String, Object> scope = p -> {
                        int dot = p.indexOf('.');
                        String head = dot < 0 ? p : p.substring(0, dot);
                        if (head.equals(asVar)) return dot < 0 ? item : UiDocument.walk(item, p.substring(dot + 1));
                        if (head.equals(indexVar)) return (double) idx;
                        return doc.lookup(p);
                    };
                    k = "=" + UiDocument.dataText(key.eval(scope));
                }
                if (!seen.add(k)) {
                    warnOnce(marker, "dup|" + System.identityHashCode(this), I18n.tr("better_uiux.doc.for_duplicate_key", k.substring(1)));
                    k = k + "#" + n;
                    seen.add(k);
                }
                out.add(k);
            }
            return out;
        }

        /** @return {@code blocks} 와 같은 차례의 키(예산이 모자라 못 만든 항목은 빠진다) */
        private List<String> reconcile(List<?> items, List<String> next, int start) {
            Map<String, Block> old = new LinkedHashMap<>();
            for (int i = 0; i < blocks.size(); i++) old.put(keys.get(i), blocks.get(i));
            Set<String> wanted = new HashSet<>(next);
            old.entrySet().removeIf(e -> {                                 // 없어진 항목을 먼저 지워 새 블록의 예산을 비운다
                boolean gone = !wanted.contains(e.getKey());
                if (gone) e.getValue().dispose();
                return gone;
            });
            List<Block> now = new ArrayList<>(next.size());
            List<String> built = new ArrayList<>(next.size());
            for (int i = 0; i < next.size(); i++) {
                int n = start + i;                                         // 목록 안의 번호(가상 목록은 보이는 범위의 처음부터)
                Block b = old.remove(next.get(i));
                if (b == null) {
                    if (!budget(marker, template)) continue;              // 이 항목만 건너뛴다(뒤의 기존 블록은 그대로 쓴다)
                    String alias = "__uiux" + (++aliasCounter);
                    String indexAlias = indexVar == null ? null : alias + "i";
                    Map<String, String> vars = new HashMap<>();
                    vars.put(asVar, alias);
                    if (indexVar != null) vars.put(indexVar, indexAlias);
                    setAliases(alias, indexAlias, items, n);
                    b = new Block(template, vars, alias, indexAlias, n);
                    if (virtual()) {                                       // 가상 목록: 항목마다 같은 높이(스크롤 길이 계산이 맞게)
                        for (UiNode r : b.nodes) if (!r.isText() && r.attr("height") == null) r.attributes().put("height", String.valueOf(itemH));
                    }
                } else if (b.index != n || listPath == null) {
                    b.index = n;
                    setAliases(b.itemAlias, b.indexAlias, items, n);
                }
                now.add(b);
                built.add(next.get(i));
            }
            blocks = now;
            place(virtual() ? topSpacer : marker, blocks);
            return built;
        }

        private void setAliases(String alias, String indexAlias, List<?> items, int n) {
            doc.setAlias(alias, listPath != null ? new UiDocument.AliasPath(listPath + "." + n) : new Object[] {items.get(n)});
            if (indexAlias != null) doc.setAlias(indexAlias, new Object[] {(double) n});
        }

        private void showEmpty(boolean on) {
            if (on && empty == null && !emptyTemplate.isEmpty()) {
                if (!budget(marker, emptyTemplate)) return;                // <for-empty> 도 문서 상한을 본다(code-issues 8.12-6)
                empty = new Block(emptyTemplate, Map.of(), null, null, 0);
                place(emptyMarker != null && emptyMarker.parent() != null ? emptyMarker : marker, List.of(empty));
            } else if (!on && empty != null) {
                empty.dispose();
                empty = null;
            }
        }

        @Override void dispose() {
            disposed = true;
            for (Block b : blocks) b.dispose();
            blocks = new ArrayList<>();
            keys = null;
            if (empty != null) empty.dispose();
            empty = null;
        }
    }

    /** 펼친 노드가 문서 상한을 넘지 않는지. 넘으면 경고하고 false. */
    private boolean budget(UiNode marker, List<UiNode> template) {
        int need = 0;
        for (UiNode t : template) need += size(t);
        if (liveNodes + need <= MAX_NODES) return true;
        if (starvedNeed < 0 || need < starvedNeed) starvedNeed = need;
        warnOnce(marker, "nodes", I18n.tr("better_uiux.doc.directive_too_many_nodes", MAX_NODES));
        return false;
    }

    /** 펼칠 때 생기는 노드 수. 안쪽 지시문은 틀을 빼고 표시 하나만 남으므로 그 안은 세지 않는다(펼칠 때 따로 센다, code-issues 8.12-6). */
    private static int size(UiNode n) {
        int s = 1;
        if (!n.isText() && TAGS.contains(n.tag())) return s;
        for (UiNode c : n.childNodes()) s += size(c);
        return s;
    }

    /** 깊은 복사 + 원문 위치(sourceIndex)도 옮긴다(에디터가 펼친 노드를 틀의 원문으로 찾는다). */
    private static UiNode copyWithSource(UiNode t) {
        UiNode c = t.copy();
        carrySource(t, c);
        return c;
    }

    private static void carrySource(UiNode from, UiNode to) {
        to.setSourceIndex(from.sourceIndex());
        to.setGenerated(true);
        List<UiNode> a = from.childNodes(), b = to.childNodes();
        for (int i = 0; i < a.size() && i < b.size(); i++) carrySource(a.get(i), b.get(i));
    }

    // ---- 반복 변수 → 블록 별칭 ----

    /**
     * 노드 트리의 속성·글자에서 반복 변수를 별칭으로 바꾼다. 안쪽 {@code <for>} 가 같은 이름을 쓰면 그 안에서는 안쪽 변수다
     * ({@code each} 는 바깥 범위, {@code key}·내용은 안쪽 범위).
     */
    static void rewriteTree(UiNode n, Map<String, String> vars) {
        if (n.isText()) {
            String t = rewriteText(n.text(), vars);
            if (!t.equals(n.text())) n.setText(t);
            return;
        }
        Map<String, String> inner = vars;
        boolean loop = n.tag().equals("for") || n.tag().equals("list");
        if (loop) {
            inner = new HashMap<>(vars);
            String as = n.attr("as");
            inner.remove(as == null || as.isBlank() ? "item" : as.trim());
            String idx = n.attr("index");
            if (idx != null) inner.remove(idx.trim());
        }
        for (Map.Entry<String, String> a : n.attributes().entrySet()) {
            String name = a.getKey(), v = a.getValue();
            String r;
            String low = name.toLowerCase(java.util.Locale.ROOT);
            if (low.startsWith("class:") || low.startsWith("class.")) r = rewriteExpr(v, vars);   // class:done="q.done"
            else if (low.startsWith("bind:")) r = java.util.Objects.requireNonNullElse(mapPath(v.trim(), vars), v);
            else if (loop && name.equals("each")) r = rewriteExpr(v, vars);
            else if (loop && name.equals("key")) r = rewriteExpr(v, inner);
            else if ((n.tag().equals("if") || n.tag().equals("else-if")) && name.equals("test")) r = rewriteExpr(v, vars);
            else r = rewriteText(v, vars);
            if (!r.equals(v)) a.setValue(r);
        }
        if (inner.isEmpty()) return;
        for (UiNode c : n.childNodes()) rewriteTree(c, inner);
    }

    private static String mapPath(String p, Map<String, String> vars) {
        int dot = p.indexOf('.');
        String alias = vars.get(dot < 0 ? p : p.substring(0, dot));
        return alias == null ? null : dot < 0 ? alias : alias + p.substring(dot);
    }

    static String rewriteExpr(String v, Map<String, String> vars) {
        if (v == null || vars.isEmpty()) return v;
        BindExpr e = BindExpr.tryParse(v.trim());
        return e == null ? v : e.rewrite(p -> mapPath(p, vars));
    }

    /** 글자 안의 {@code {경로}}(또는 {@code {식}}) 에서 반복 변수를 바꾼다. {@code {t:키}} 처럼 식이 아닌 것은 그대로. */
    static String rewriteText(String s, Map<String, String> vars) {
        if (s == null || s.indexOf('{') < 0 || vars.isEmpty()) return s;
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int open = s.indexOf('{', i);
            if (open < 0) break;
            int close = s.indexOf('}', open + 1);
            if (close < 0) break;
            String body = s.substring(open + 1, close);
            String r = null;
            if (PATH.matcher(body).matches()) {
                String m = mapPath(body, vars);
                if (m != null) r = m;
            } else if (body.startsWith("=") && PATH.matcher(body.substring(1).trim()).matches()) {   // 양방향 {=q.name}
                String m = mapPath(body.substring(1).trim(), vars);
                if (m != null) r = "=" + m;
            } else if (!body.startsWith("t:")) {   // 번역 {t:키} 만 빼고 식으로 본다({q.price | fixed:2}, {q.name | default:'-'})
                BindExpr e = BindExpr.tryParse(body);
                if (e != null) {
                    String w = e.rewrite(p -> mapPath(p, vars));
                    if (!w.equals(body)) r = w;
                }
            }
            out.append(s, i, open + 1).append(r != null ? r : body).append('}');
            i = close + 1;
        }
        out.append(s, i, s.length());
        return out.toString();
    }
}
