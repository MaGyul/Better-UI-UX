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
import java.util.Deque;
import java.util.HashMap;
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
 *   <li>{@code <slot/>}: include/use 요소의 자식(내용)이 들어갈 자리. slot 안의 내용은 비었을 때의 기본값.</li>
 * </ul>
 * 문제는 예외가 아니라 경고로 모은다(해당 요소만 빠지고 문서는 계속 표시된다).
 */
public final class UiExpander {
    private static final int MAX_DEPTH = 8;
    private static final Pattern PARAM = Pattern.compile("\\$\\{([A-Za-z0-9_.\\-]+)(?::([^}]*))?}");

    private final List<UiDiagnostic> warnings;
    private final String docFile;
    private final Set<String> reportedMissing = new LinkedHashSet<>();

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
        x.expandTemplates(root);
    }

    // ---- include ----

    private void expandIncludes(UiNode tree, UiLocation at, Deque<String> stack) {
        for (UiNode inc : find(tree, "include")) {
            if (inc.parent() == null) {
                warn(inc, I18n.tr("better_uiux.doc.include_root"));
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
            if (included == null) {
                inc.detach();
                continue;
            }
            stack.push(key);
            UiNode holder = wrap(included);
            expandIncludes(holder, target, stack);
            stack.pop();

            Map<String, String> params = new HashMap<>(inc.attributes());
            params.remove("src");
            substitute(holder, params, "include '" + src + "'", inc);
            fillSlots(holder, inc.childNodes());
            replace(inc, new ArrayList<>(holder.childNodes()));
        }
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
            for (UiNode use : uses) expandUse(use, templates);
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
        UiNode holder = new UiNode("fragment");
        for (UiNode c : t.childNodes()) holder.append(c.copy());
        Map<String, String> params = new HashMap<>(t.attributes());
        params.remove("id");
        for (Map.Entry<String, String> e : use.attributes().entrySet()) {
            if (!e.getKey().equals("template")) params.put(e.getKey(), e.getValue());
        }
        substitute(holder, params, "template '" + id + "'", use);
        fillSlots(holder, use.childNodes());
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
     */
    private void substitute(UiNode n, Map<String, String> params, String where, UiNode site) {
        for (Map.Entry<String, String> e : n.attributes().entrySet()) e.setValue(subst(e.getValue(), params, where, site));
        for (UiNode c : n.childNodes()) {
            if (c.isText()) c.setText(subst(c.text(), params, where, site));          // 텍스트 노드마다(섞인 글자의 자리를 지킨다)
            else if (!c.tag().equals("template")) substitute(c, params, where, site);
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

    /** holder 안의 {@code <slot/>} 을 content 의 복사본으로 바꾼다. content 가 비어 있으면 slot 의 기본 내용을 쓴다. */
    private static void fillSlots(UiNode holder, List<UiNode> content) {
        for (UiNode slot : find(holder, "slot")) {
            List<UiNode> repl = new ArrayList<>();
            List<UiNode> source = content.isEmpty() ? slot.childNodes() : content;
            for (UiNode c : source) repl.add(c.copy());
            replace(slot, repl);
        }
    }
}
