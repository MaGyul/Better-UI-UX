package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code <popover for="#btn" open="{=menuOpen}" placement="bottom">}: 요소 옆에 뜨는 상자. 오른쪽 클릭 메뉴({@code context-menu="#id"})도 이것을 쓴다.
 * <ul>
 *   <li>문서를 만들 때 문서 맨 끝으로 옮겨진다(맨 위에 그려지고, 조상의 잘라내기에 잘리지 않고, 클릭을 먼저 받는다). 그래서 선택자에서 부모가 바뀐다.</li>
 *   <li>{@code open} 이 {@code true}(또는 빈 값)일 때만 보인다(스타일 기본값). 위치는 레이아웃 뒤에 붙을 요소의 상자나 오른쪽 클릭 자리에서 계산해
 *       인라인 {@code left/top}(화면 기준 {@code position: fixed})으로 둔다. 화면 밖으로 나가면 반대쪽으로 뒤집고 화면 안으로 민다.</li>
 *   <li>바깥을 누르거나 Esc 를 누르면 닫힌다({@code open="false"}, 양방향이면 데이터도).</li>
 * </ul>
 */
public final class UiPopovers {
    private UiPopovers() {}

    static final int GAP = 2;

    static boolean isPopover(UiNode n) { return !n.isText() && n.tag().equals("popover"); }

    static boolean isOpen(UiNode n) { return isOpenAttr(n.attr("open")); }

    /** {@code open} 속성 값이 열림인지(true, 빈 값, open). */
    public static boolean isOpenAttr(String v) {
        if (v == null) return false;
        v = v.trim();
        return v.isEmpty() || v.equalsIgnoreCase("true") || v.equalsIgnoreCase("open");
    }

    /** 문서 맨 끝으로 옮긴다(루트의 직접 자식이면 그대로). */
    static void portal(UiNode root) {
        List<UiNode> found = new ArrayList<>();
        collect(root, found);
        for (UiNode p : found) {
            if (p.parent() == root) continue;
            p.detach();
            root.append(p);
        }
    }

    private static void collect(UiNode n, List<UiNode> out) {
        for (UiNode c : n.children()) {
            if (isPopover(c)) out.add(c);
            else collect(c, out);
        }
    }

    /** 열린 popover 들(문서 순서, 뒤의 것이 위). */
    static List<UiNode> open(UiNode root) {
        List<UiNode> all = new ArrayList<>(), out = new ArrayList<>();
        collect(root, all);
        for (UiNode p : all) if (isOpen(p)) out.add(p);
        return out;
    }

    /**
     * 열린 popover 의 자리를 계산해 인라인 left/top 으로 둔다.
     * @param points 오른쪽 클릭으로 연 popover 의 마우스 자리
     * @return 하나라도 자리가 바뀌었으면 true(다시 배치해야 한다)
     */
    static boolean position(UiDocument doc, Map<UiNode, int[]> points, int viewW, int viewH) {
        boolean changed = false;
        for (UiNode p : open(doc.rootNode())) {
            LayoutBox pb = doc.boxOf(p);
            if (pb == null || !pb.visible()) continue;
            int w = pb.w, h = pb.h, x, y;
            int[] at = points.get(p);
            LayoutBox anchor = anchor(doc, p);
            String placement = String.valueOf(p.attr("placement")).trim().toLowerCase(java.util.Locale.ROOT);
            if (at != null) {                                              // 오른쪽 클릭: 마우스 자리의 오른쪽 아래
                x = at[0];
                y = at[1];
                if (x + w > viewW) x = at[0] - w;
                if (y + h > viewH) y = at[1] - h;
            } else if (anchor != null) {
                int ax = anchor.x, ay = anchor.y, aw = anchor.w, ah = anchor.h;
                switch (placement) {
                    case "top" -> { x = ax; y = ay - h - GAP; if (y < 0) y = ay + ah + GAP; }
                    case "left" -> { x = ax - w - GAP; y = ay; if (x < 0) x = ax + aw + GAP; }
                    case "right" -> { x = ax + aw + GAP; y = ay; if (x + w > viewW) x = ax - w - GAP; }
                    default -> { x = ax; y = ay + ah + GAP; if (y + h > viewH) y = ay - h - GAP; }   // bottom
                }
            } else {                                                       // 붙을 곳이 없으면 화면 가운데
                x = (viewW - w) / 2;
                y = (viewH - h) / 2;
            }
            x = Math.max(0, Math.min(x, viewW - w));
            y = Math.max(0, Math.min(y, viewH - h));
            UiElement el = doc.elementOf(p);
            String sx = String.valueOf(x), sy = String.valueOf(y);
            if (!sx.equals(el.inlineStyle("left")) || !sy.equals(el.inlineStyle("top"))) {
                el.setStyle("left", sx);
                el.setStyle("top", sy);
                changed = true;
            }
        }
        return changed;
    }

    /** {@code for="#id"}(선택자)가 가리키는 요소의 상자. */
    static LayoutBox anchor(UiDocument doc, UiNode p) {
        String sel = p.attr("for");
        if (sel == null || sel.isBlank()) return null;
        try {
            UiElement a = doc.query(sel.trim());
            return a == null ? null : doc.boxOf(a.node());
        } catch (RuntimeException e) {
            return null;                                                  // 잘못된 선택자
        }
    }

    static boolean contains(LayoutBox b, int x, int y) { return b != null && b.visible() && x >= b.x && y >= b.y && x < b.x + b.w && y < b.y + b.h; }
}
