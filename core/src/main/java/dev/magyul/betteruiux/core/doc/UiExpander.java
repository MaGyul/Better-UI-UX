package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.doc.source.PackAssets;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 문서 조립 단계: 레이아웃/스타일 전에 XML 트리를 확장한다.
 * <ul>
 *   <li>{@code <include src="card" title="Hi">...</include>} — 다른 파일을 그 자리에 끼워 넣는다.
 *       {@code src} 는 {@code card} 또는 {@code card.uiml}. 나머지 속성은 매개변수가 된다.
 *       불러온 파일의 루트가 {@code fragment}/{@code screen} 이면 그 자식들만, 아니면 루트 요소 자체를 넣는다.</li>
 *   <li>{@code <template id="item" text="기본값"> ... </template>} + {@code <use template="item" text="Hi"/>} —
 *       같은 문서 안에서 반복해서 쓰는 조각. template 의 속성(id 제외)은 매개변수 기본값.</li>
 *   <li>매개변수: 속성값과 텍스트의 {@code ${이름}}, {@code ${이름:기본값}} 가 치환된다.</li>
 *   <li>{@code <slot/>}: include/use 요소의 자식(내용)이 들어갈 자리. slot 안의 내용은 비었을 때의 기본값.
 *       {@code <slot name="footer"/>} 에는 쓰는 쪽에서 {@code slot="footer"} 를 붙인 자식만 들어간다(이름 없는 slot 은 나머지).</li>
 *   <li>{@code <import src="card.uiml" as="ui-card"/>} + {@code <ui-card title="Hi">...</ui-card>} — 루트가 {@code <component>} 인 파일을
 *       태그로 쓴다. component 의 속성은 매개변수 기본값, {@code required="a,b"} 는 꼭 줘야 하는 매개변수다.
 *       쓰는 쪽의 {@code class id style} 은 component 의 뿌리 요소(하나일 때)에 붙는다. component 안의 {@code <style>} 은 문서에 한 번만 들어간다.</li>
 * </ul>
 * 문제는 예외가 아니라 경고로 모은다(해당 요소만 빠지고 문서는 계속 표시된다).
 * 펼치면서 새로 만드는 노드 수는 문서 하나 전체에서 {@value #MAX_NODES} 개까지다(include·component·use 를 합쳐서): 자기 자신을 여러 번 쓰는
 * component·template 나 여러 파일에 걸친 include 팬아웃이 단계마다 곱으로 커지는 것을 막는다.
 * 세는 것은 불러온 파일의 노드, template·component 틀의 복사본, slot 내용을 두 번째부터 복사한 것, 그리고 펼치려 한 자리마다 1(실패한 자리도)이다.
 * 이미 센 노드는 바깥 단계에서 다시 세지 않는다(slot 내용은 처음 한 번은 복사하지 않고 옮긴다).
 */
public final class UiExpander {
    private static final int MAX_DEPTH = 8;
    /** 확장 전체의 노드 예산. {@code <for>}/{@code <if>} 의 문서 상한({@link UiDirectives#MAX_NODES})과 같은 크기. */
    static final int MAX_NODES = UiDirectives.MAX_NODES;
    private static final Pattern PARAM = Pattern.compile("\\$\\{([A-Za-z0-9_.\\-]+)(?::([^}]*))?}");

    private final List<UiDiagnostic> warnings;
    private final String docFile;
    private final Set<String> reportedMissing = new LinkedHashSet<>();
    /** 지금까지 새로 만든 노드 수(펼치려 한 자리 하나도 1로 센다). */
    private int expanded;
    /** 예산이 떨어졌다: 남은 include·component·use 는 펼치지 않고 지운다(경고는 한 번). */
    private boolean overBudget;

    private UiExpander(List<UiDiagnostic> warnings, String docFile) {
        this.warnings = warnings;
        this.docFile = docFile;
    }

    /** 경고 하나. {@code at} 이 있으면 그 요소의 파일·줄을 위치로 붙인다. */
    private void warn(UiNode at, String message) {
        UiDiagnostic d = UiDiagnostic.warning(UiDiagnostic.Kind.XML, message);
        if (at != null && at.sourceLine() > 0) d = d.at(SourcePos.of(at.sourceFile() != null ? at.sourceFile() : docFile, at.sourceLine()));
        warnings.add(d);
    }

    /** @param userDir null 이면 기본 제공(클래스패스) 파일만 include 할 수 있다. */
    public static void expand(UiNode root, Path userDir, List<String> warnings) {
        expand(root, UiLocation.legacy(userDir, ""), warnings);
    }

    /** @param at 문서가 있는 위치: include 의 {@code src} 는 그것이 적힌 파일을 기준으로 찾는다(중첩 include 는 불러온 파일 기준). */
    public static void expand(UiNode root, UiLocation at, List<String> warnings) {
        List<UiDiagnostic> d = new ArrayList<>();
        expandDiagnostics(root, at, d);
        for (UiDiagnostic w : d) warnings.add(w.message());
    }

    /** {@link #expand} 와 같고, 경고를 위치가 붙은 진단으로 돌려준다. */
    public static void expandDiagnostics(UiNode root, UiLocation at, List<UiDiagnostic> warnings) {
        UiExpander x = new UiExpander(warnings, at == null ? "" : at.path());
        x.expandIncludes(root, at, new ArrayDeque<>());
        x.expandImports(root, at);
        x.expandTemplates(root);
    }

    // ---- include ----

    private void expandIncludes(UiNode tree, UiLocation at, Deque<String> stack) {
        for (UiNode inc : findTop(tree, "include")) {                  // 안쪽(슬롯 내용)의 include 는 이 include 를 펼칠 때 먼저
            if (inc.parent() == null) {
                warn(inc, I18n.tr("better_uiux.doc.include_root"));
                continue;
            }
            if (!spend(inc, 1)) {                                          // 펼치려 한 자리 하나: 찾지 못하거나 순환인 include 도 1을 쓴다
                inc.detach();
                continue;
            }
            String src = inc.attr("src");
            if (src == null || src.isBlank()) {
                warn(inc, I18n.tr("better_uiux.doc.include_no_src"));
                inc.detach();
                continue;
            }
            String file = src.endsWith(".uiml") ? src : src + ".uiml";
            UiLocation target = at.resolve(file);
            String key = target == null ? file : target.key();
            if (stack.contains(key) || stack.size() >= MAX_DEPTH) {
                warn(inc, I18n.tr(stack.contains(key) ? "better_uiux.doc.include_cycle" : "better_uiux.doc.include_too_deep", src));
                inc.detach();
                continue;
            }
            UiNode included = load(target, src, inc);
            if (included == null || !spend(inc, size(included))) {        // 불러온 파일의 노드는 여기서 한 번만 센다(바깥 include 는 다시 세지 않는다)
                inc.detach();
                continue;
            }
            stack.push(key);
            UiNode holder = wrap(included);
            expandIncludes(holder, target, stack);
            stack.pop();
            expandIncludes(inc, at, stack);                                // 슬롯 내용은 이 파일에 적혀 있다: 이 파일 기준으로 먼저 펼친 뒤 옮긴다
            // 다른 include·use·component 의 slot 내용으로 준 include: slot="이름" 은 펼친 뿌리 요소가 이어받아 바깥 fillSlots 가 보낸다
            String routeTo = isSlotContent(inc) ? inc.attr("slot") : null;

            Map<String, String> params = new HashMap<>(inc.attributes());
            params.remove("src");
            substitute(holder, params, "include '" + src + "'", inc);
            if (!fillSlots(holder, inc.childNodes(), inc)) {
                inc.detach();
                continue;
            }
            if (routeTo != null) for (UiNode r : holder.children()) r.attributes().put("slot", routeTo);
            replace(inc, new ArrayList<>(holder.childNodes()));
        }
    }

    /** include 가 다른 include·use·component 태그 바로 아래(그 slot 내용)에 있는지. */
    private static boolean isSlotContent(UiNode inc) {
        String tag = inc.parent() == null ? "" : inc.parent().tag();
        return tag.equals("include") || tag.equals("use") || COMPONENT_TAG.matcher(tag).matches() && !TagSpecs.known(tag);
    }

    private UiNode load(UiLocation target, String src, UiNode inc) {
        Optional<String> xml = Optional.empty();
        try {
            xml = target == null ? Optional.empty() : target.readText();
            if (xml.isEmpty()) {
                warn(inc, I18n.tr("better_uiux.doc.include_not_found", src));
                return null;
            }
            UiNode parsed = UiParser.parse(xml.get());
            clearSourceIndex(parsed, target.path());   // 다른 파일에서 온 노드는 메인 문서의 위치 지도와 무관하다
            PackAssets.absolutize(parsed, target);   // 팩: 끼워 넣기 전에 이 파일 기준의 상대 주소를 풀어 둔다
            return parsed;
        } catch (UiParseException e) {
            UiDiagnostic d = UiDiagnostic.warning(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.doc.include_xml_error", src, e.line()) + ": " + e.getMessage());
            warnings.add(d.at(new SourcePos(target.path(), e.line(), e.column())).withFrameFrom(xml.orElse(null)));
        } catch (IOException e) {
            warn(inc, I18n.tr("better_uiux.doc.include_read_failed", src, e.getMessage()));
        }
        return null;
    }

    private static void clearSourceIndex(UiNode n, String file) {
        n.setSourceIndex(-1);
        n.setSourceFile(file);
        for (UiNode c : n.children()) clearSourceIndex(c, file);
    }

    /** 불러온 문서의 루트가 fragment/screen 이면 자식들만, 아니면 루트 자체를 담은 임시 컨테이너. */
    private static UiNode wrap(UiNode root) {
        if (root.tag().equals("fragment") || root.tag().equals("screen")) return root;
        UiNode holder = new UiNode("fragment");
        holder.append(root);
        return holder;
    }

    // ---- import / component ----

    private static final Pattern COMPONENT_TAG = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)+");
    private static final int MAX_COMPONENTS = 64;

    /** 불러온 component: 틀(자식), 매개변수 기본값, 필수 매개변수. */
    private record Component(String tag, String file, UiNode body, Map<String, String> defaults, List<String> required, String scopeClass) {}

    /** component 파일 → {@code <style scoped>} 의 범위 클래스(파일당 하나, 처음 불러온 이름으로). */
    private final Map<String, String> scopeOf = new HashMap<>();

    private void expandImports(UiNode root, UiLocation at) {
        Map<String, Component> components = new LinkedHashMap<>();
        Set<String> styledFiles = new LinkedHashSet<>();
        List<UiNode> hoisted = new ArrayList<>();
        importAll(root, at, components, styledFiles, hoisted, new ArrayDeque<>());
        if (components.isEmpty()) return;
        UiNode firstChild = root.childNodes().isEmpty() ? null : root.childNodes().get(0);
        for (UiNode st : hoisted) root.insertBefore(st, firstChild);   // component 의 <style>: 문서의 시트보다 앞(낮은 우선순위)
        for (int pass = 0; pass < MAX_DEPTH; pass++) {
            List<UiNode> uses = new ArrayList<>();
            collectTags(root, components.keySet(), uses);
            if (uses.isEmpty()) return;
            for (UiNode use : uses) {
                if (root.isAncestorOf(use)) expandComponent(use, components.get(use.tag()));   // 바깥 태그와 함께 버려진 것은 펼치지 않는다
            }
        }
        List<UiNode> left = new ArrayList<>();
        collectTags(root, components.keySet(), left);
        for (UiNode leftover : left) {
            warn(leftover, I18n.tr("better_uiux.doc.use_too_deep"));
            leftover.detach();
        }
    }

    /** {@code tree} 안의 {@code <import>} 를 읽어 {@code components} 에 더하고 지운다. component 파일 안의 import 는 그 파일 기준. */
    private void importAll(UiNode tree, UiLocation at, Map<String, Component> components, Set<String> styledFiles,
                           List<UiNode> hoisted, Deque<String> stack) {
        for (UiNode imp : find(tree, "import")) {
            imp.detach();
            String src = imp.attr("src"), as = imp.attr("as");
            if (src == null || src.isBlank() || as == null || as.isBlank()) {
                warn(imp, I18n.tr("better_uiux.doc.import_missing"));
                continue;
            }
            as = as.trim();
            if (!COMPONENT_TAG.matcher(as).matches() || TagSpecs.known(as)) {
                warn(imp, I18n.tr("better_uiux.doc.import_bad_name", as));
                continue;
            }
            if (components.containsKey(as)) {
                if (!components.get(as).file().equals(src)) warn(imp, I18n.tr("better_uiux.doc.import_duplicate", as));
                continue;
            }
            if (components.size() >= MAX_COMPONENTS) {
                warn(imp, I18n.tr("better_uiux.doc.include_too_deep", src));
                continue;
            }
            String file = src.endsWith(".uiml") ? src : src + ".uiml";
            UiLocation target = at == null ? null : at.resolve(file);
            String key = target == null ? file : target.key();
            if (stack.contains(key) || stack.size() >= MAX_DEPTH) {
                warn(imp, I18n.tr(stack.contains(key) ? "better_uiux.doc.include_cycle" : "better_uiux.doc.include_too_deep", src));
                continue;
            }
            UiNode parsed = load(target, src, imp);
            if (parsed == null) continue;
            if (!parsed.tag().equals("component")) {
                warn(imp, I18n.tr("better_uiux.doc.import_root", src));
                continue;
            }
            stack.push(key);
            expandIncludes(parsed, target, new ArrayDeque<>(List.of(key)));
            importAll(parsed, target, components, styledFiles, hoisted, stack);   // component 안에서 쓰는 다른 component
            stack.pop();
            boolean firstUse = styledFiles.add(key);                          // 같은 파일을 다른 이름으로 불러와도 스타일·스크립트는 한 번
            for (UiNode st : new ArrayList<>(parsed.children())) {
                if (!st.tag().equals("style") && !st.tag().equals("link") && !st.tag().equals("script")) continue;
                st.detach();
                String scoped = st.tag().equals("style") ? st.attributes().remove("scoped") : null;
                if (scoped != null && !scoped.equalsIgnoreCase("false")) {       // <style scoped="true">: 이 컴포넌트의 인스턴스 안으로 좁힌다
                    String scopeTag = as;
                    String cls = scopeOf.computeIfAbsent(key, k -> "uiux-c-" + scopeTag);
                    if (firstUse) st.setText(ScopedCss.scope(st.text(), cls));
                }
                if (firstUse) hoisted.add(st);
            }
            Map<String, String> defaults = new LinkedHashMap<>(parsed.attributes());
            String req = defaults.remove("required");
            List<String> required = new ArrayList<>();
            if (req != null) for (String r : req.split("[,\\s]+")) if (!r.isBlank()) required.add(r.trim());
            components.put(as, new Component(as, src, parsed, defaults, required, scopeOf.get(key)));
        }
    }

    private static void collectTags(UiNode n, Set<String> tags, List<UiNode> out) {
        for (UiNode c : n.children()) {
            if (tags.contains(c.tag())) out.add(c);
            else collectTags(c, tags, out);                              // 안쪽은 다음 단계에서(펼친 결과 안의 것도 함께)
        }
    }

    private static final Set<String> ROOT_ATTRS = Set.of("class", "id", "style");

    private void expandComponent(UiNode use, Component c) {
        if (!spend(use, 1 + size(c.body().childNodes()))) {                  // 복사하기 전에: 틀의 복사본과 자리 하나
            use.detach();
            return;
        }
        UiNode holder = new UiNode("fragment");
        for (UiNode n : c.body().childNodes()) holder.append(n.copy());
        Map<String, String> params = new HashMap<>(c.defaults());
        for (Map.Entry<String, String> e : use.attributes().entrySet()) {
            String k = e.getKey();
            params.put(k, e.getValue());
            if (!c.defaults().containsKey(k) && !c.required().contains(k) && !ROOT_ATTRS.contains(k) && !TagSpecs.alwaysAllowed(k.toLowerCase(java.util.Locale.ROOT))
                    && reportedMissing.add("unknown/" + c.tag() + "/" + k)) {
                UiDiagnostic d = UiDiagnostic.lintWarning(UiDiagnostic.Kind.XML, I18n.tr("better_uiux.doc.component_unknown_param", c.tag(), k));
                warnings.add(at(use, d));
            }
        }
        for (String r : c.required()) {
            if (!use.attributes().containsKey(r) && reportedMissing.add("required/" + c.tag() + "/" + r + "/" + use.sourceLine())) {
                warn(use, I18n.tr("better_uiux.doc.component_required", c.tag(), r));
            }
        }
        substitute(holder, params, "<" + c.tag() + ">", use);
        if (!fillSlots(holder, use.childNodes(), use)) {
            use.detach();
            return;
        }
        List<UiNode> roots = holder.children();
        if (c.scopeClass() != null) {                                         // <style scoped>: 인스턴스의 뿌리마다 범위 클래스
            for (UiNode r : roots) r.attributes().put("class", r.attr("class") == null ? c.scopeClass() : r.attr("class") + " " + c.scopeClass());
        }
        if (roots.size() == 1) {                                              // class/id/style 는 뿌리 요소에
            UiNode r = roots.get(0);
            String cls = use.attr("class");
            if (cls != null && !cls.isBlank()) r.attributes().put("class", r.attr("class") == null ? cls : r.attr("class") + " " + cls);
            if (use.attr("id") != null) r.attributes().put("id", use.attr("id"));
            String st = use.attr("style");
            if (st != null && !st.isBlank()) r.attributes().put("style", r.attr("style") == null ? st : r.attr("style") + "; " + st);
        }
        if (use.sourceIndex() >= 0) for (UiNode root : holder.children()) root.setSourceIndex(use.sourceIndex());
        replace(use, new ArrayList<>(holder.childNodes()));
    }

    private UiDiagnostic at(UiNode n, UiDiagnostic d) {
        return n != null && n.sourceLine() > 0 ? d.at(SourcePos.of(n.sourceFile() != null ? n.sourceFile() : docFile, n.sourceLine())) : d;
    }

    // ---- template / use ----

    private void expandTemplates(UiNode root) {
        Map<String, UiNode> templates = new HashMap<>();
        for (UiNode t : find(root, "template")) {
            String id = t.attr("id");
            t.detach();
            if (id == null || id.isBlank()) {
                warn(t, I18n.tr("better_uiux.doc.template_no_id"));
            } else {
                if (templates.put(id, t) != null) warn(t, I18n.tr("better_uiux.doc.template_duplicate", id));
            }
        }
        for (int pass = 0; pass < MAX_DEPTH; pass++) {
            List<UiNode> uses = find(root, "use");
            if (uses.isEmpty()) return;
            for (UiNode use : uses) {
                if (root.isAncestorOf(use)) expandUse(use, templates);      // 바깥 use 와 함께 버려진 것(slot 에 들어가지 않은 내용)은 펼치지 않는다
            }
        }
        for (UiNode leftover : find(root, "use")) {
            warn(leftover, I18n.tr("better_uiux.doc.use_too_deep"));
            leftover.detach();
        }
    }

    private void expandUse(UiNode use, Map<String, UiNode> templates) {
        String id = use.attr("template");
        UiNode t = id == null ? null : templates.get(id);
        if (t == null) {
            warn(use, I18n.tr("better_uiux.doc.use_template_not_found", id));
            use.detach();
            return;
        }
        if (!spend(use, 1 + size(t.childNodes()))) {                          // 복사하기 전에: 틀의 복사본과 자리 하나
            use.detach();
            return;
        }
        UiNode holder = new UiNode("fragment");
        for (UiNode c : t.childNodes()) holder.append(c.copy());
        Map<String, String> params = new HashMap<>(t.attributes());
        params.remove("id");
        for (Map.Entry<String, String> e : use.attributes().entrySet()) {
            if (!e.getKey().equals("template")) params.put(e.getKey(), e.getValue());
        }
        substitute(holder, params, "template '" + id + "'", use);
        if (!fillSlots(holder, use.childNodes(), use)) {
            use.detach();
            return;
        }
        // 확장된 요소의 뿌리는 원본의 <use> 요소를 대표하게 한다: 에디터가 구조 트리에서 보여 주고 고를 수 있다(속성은 <use> 의 매개변수).
        if (use.sourceIndex() >= 0) for (UiNode root : holder.children()) root.setSourceIndex(use.sourceIndex());
        replace(use, new ArrayList<>(holder.childNodes()));
    }

    // ---- 공통 ----

    private static List<UiNode> find(UiNode tree, String tag) {
        List<UiNode> out = new ArrayList<>();
        collect(tree, tag, out);
        return out;
    }

    private static void collect(UiNode n, String tag, List<UiNode> out) {
        for (UiNode c : n.children()) {
            if (c.tag().equals(tag)) out.add(c);
            collect(c, tag, out);
        }
    }

    /** {@link #find} 와 같되 찾은 요소 안으로는 들어가지 않는다(그 안의 것은 찾은 요소를 펼칠 때 따로). */
    private static List<UiNode> findTop(UiNode tree, String tag) {
        List<UiNode> out = new ArrayList<>();
        collectTags(tree, Set.of(tag), out);
        return out;
    }

    private static int size(UiNode n) {
        return 1 + size(n.childNodes());
    }

    private static int size(List<UiNode> nodes) {
        int s = 0;
        for (UiNode c : nodes) s += size(c);
        return s;
    }

    /** slot 으로 옮겨 넣는 원본: 복사본처럼 원본 문서의 자리 번호를 지운다(펼친 결과는 원본 요소를 대표하지 않는다). */
    private static void unindex(UiNode n) {
        n.setSourceIndex(-1);
        for (UiNode c : n.children()) unindex(c);
    }

    /** {@code need} 개를 더 넣어도 예산 안인지. 처음 넘을 때 한 번 경고하고, 그 뒤의 확장은 모두 멈춘다. */
    private boolean fits(UiNode site, int need) {
        if (!overBudget && expanded + need <= MAX_NODES) return true;
        if (!overBudget) {
            overBudget = true;
            warn(site, I18n.tr("better_uiux.doc.expand_too_many_nodes", MAX_NODES));
        }
        return false;
    }

    /** 새로 만들 노드 {@code need} 개를 예산에서 쓴다. 모자라면 false(그 뒤의 확장은 모두 멈춘다). */
    private boolean spend(UiNode site, int need) {
        if (!fits(site, need)) return false;
        expanded += need;
        return true;
    }

    /** target 을 같은 위치의 replacements 로 바꾼다. */
    private static void replace(UiNode target, List<UiNode> replacements) {
        UiNode parent = target.parent();
        if (parent == null) return;
        UiNode next = target.siblingNode(1);                         // 텍스트 노드도 자리를 지킨다
        target.detach();
        for (UiNode r : replacements) parent.insertBefore(r, next);
    }

    /**
     * 트리의 모든 속성값/텍스트에서 ${이름[:기본값]} 을 치환한다.
     * 안에 든 {@code <template>} 정의는 건드리지 않는다(그 매개변수는 나중에 use 할 때 채워진다).
     * {@code <script>} 본문도 건드리지 않는다(JS 템플릿 리터럴의 {@code ${}}). {@code <style>} 본문은 치환한다.
     */
    private void substitute(UiNode n, Map<String, String> params, String where, UiNode site) {
        for (Map.Entry<String, String> e : n.attributes().entrySet()) e.setValue(subst(e.getValue(), params, where, site));
        boolean script = n.tag().equals("script");
        for (UiNode c : n.childNodes()) {
            if (c.isText()) {
                if (!script) c.setText(subst(c.text(), params, where, site));          // 텍스트 노드마다(섞인 글자의 자리를 지킨다)
            } else if (!c.tag().equals("template")) substitute(c, params, where, site);
        }
    }

    private String subst(String s, Map<String, String> params, String where, UiNode site) {
        if (s == null || !s.contains("${")) return s;
        Matcher m = PARAM.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = params.get(m.group(1));
            if (v == null) v = m.group(2);
            if (v == null) {
                if (reportedMissing.add(where + "/" + m.group(1))) {
                    warn(site, I18n.tr("better_uiux.doc.param_missing", where, m.group(1)));
                }
                v = "";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(v));
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * holder 안의 {@code <slot/>} 을 content 로 바꾼다. {@code slot="이름"} 을 붙인 자식은 같은 이름의 {@code <slot name>} 으로,
     * 나머지는 이름 없는 slot 으로 간다. 들어갈 것이 없으면 slot 의 기본 내용을 쓴다.
     * 그런 이름의 slot 이 없으면 {@code slot} 속성은 보통 속성이다({@code <item-slot slot="0">}).
     * 내용은 처음 쓰는 slot 으로는 옮기고(이미 세었거나 문서에 있던 노드), 같은 내용을 또 쓰는 slot 에만 복사한다.
     * 복사본이 노드 예산을 넘으면 옮기지도 복사하지도 않고 false. 어느 쪽이든 부른 쪽은 이 뒤에 쓰는 쪽 요소를 버린다.
     */
    private boolean fillSlots(UiNode holder, List<UiNode> content, UiNode site) {
        List<UiNode> slots = find(holder, "slot");
        if (slots.isEmpty()) return true;
        Set<String> names = new HashSet<>();
        for (UiNode s : slots) if (s.attr("name") != null) names.add(s.attr("name"));
        Map<String, List<UiNode>> named = new HashMap<>();
        List<UiNode> rest = new ArrayList<>();
        for (UiNode c : content) {
            String to = c.isText() ? null : c.attr("slot");
            if (to != null && names.contains(to)) named.computeIfAbsent(to, k -> new ArrayList<>()).add(c);
            else rest.add(c);
        }
        int need = 0;
        Set<UiNode> used = Collections.newSetFromMap(new IdentityHashMap<>());
        for (UiNode slot : slots) {
            String name = slot.attr("name");
            List<UiNode> source = name == null ? rest : named.getOrDefault(name, List.of());
            for (UiNode c : source.isEmpty() ? slot.childNodes() : source) if (!used.add(c)) need += size(c);   // 두 번째부터만 복사본
        }
        if (!spend(site, need)) return false;
        Set<UiNode> moved = Collections.newSetFromMap(new IdentityHashMap<>());
        for (UiNode slot : slots) {
            String name = slot.attr("name");
            List<UiNode> source = name == null ? rest : named.getOrDefault(name, List.of());
            if (source.isEmpty()) source = slot.childNodes();
            List<UiNode> repl = new ArrayList<>();
            for (UiNode c : source) {
                UiNode n = moved.add(c) ? c : c.copy();
                if (n == c) unindex(n);
                if (name != null && source != slot.childNodes()) n.attributes().remove("slot");
                repl.add(n);
            }
            replace(slot, repl);
        }
        return true;
    }
}
