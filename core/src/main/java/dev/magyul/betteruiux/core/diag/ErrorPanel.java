package dev.magyul.betteruiux.core.diag;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.List;

/**
 * Vite 오류 화면 같은 패널: 화면 전체를 어둡게 덮고 가운데에 오류 하나(종류 · 메시지 · 위치 · 코드 프레임 · 스택)를 보인다.
 * 여러 개면 {@code < >} 로 넘긴다. 그리기와 입력만 맡고, 언제 열고 닫을지는 {@link ErrorView} 가 정한다. 백엔드와 무관(UiGfx 만 쓴다).
 */
public final class ErrorPanel {
    /** 보일 항목 하나. @param source 출처(HUD 이름 등, 없으면 null) */
    public record Item(String source, UiDiagnostic diagnostic, int count) {
        public String key() { return (source == null ? "" : source) + "#" + diagnostic.key(); }
    }

    /** 패널이 받는 키. */
    public enum Key { ESCAPE, LEFT, RIGHT, UP, DOWN, PAGE_UP, PAGE_DOWN, HOME, END, OTHER }

    /** 입력의 결과. */
    /** {@code OPEN}: 위치 줄(파일:줄)을 눌렀다 — {@link #clickedPos()} 를 편집기로 연다. */
    public enum Action { NONE, CLOSE, OPEN }

    static final int BACKDROP = 0xC0000000;
    static final int PANEL_BG = 0xF2181A20;
    static final int CODE_BG = 0xFF0E0F13;
    static final int FOCUS_BG = 0x50FF4040;
    static final int RED = 0xFFFF5C5C;
    static final int ORANGE = 0xFFFFB347;
    static final int TEXT = 0xFFE6E6E6;
    static final int DIM = 0xFF8A8F98;
    static final int LINK = 0xFF7FB2E5;
    static final int BUTTON_BG = 0xFF2A2D35;
    static final int BUTTON_HOVER = 0xFF3A3E48;
    private static final int STACK_SHOWN = 8;

    private int index;
    private int scroll;
    private boolean stackExpanded;
    private List<Item> items = List.of();
    private boolean reloadHint = true;

    /** 바닥 도움말에 "파일을 고치면 저절로 닫힘" 을 보일지(핫리로드가 없는 오류 화면이면 false). */
    public void setReloadHint(boolean on) { this.reloadHint = on; }

    // 마지막으로 그린 자리(입력 판정용)
    private int[] closeBtn = new int[4], prevBtn = new int[4], nextBtn = new int[4], moreRow = new int[4], linkRow = new int[4];
    private SourcePos shownPos, clickedPos;
    private int bodyH, contentH;
    private int lineH = 10;

    public int index() { return index; }

    public int scroll() { return scroll; }

    public List<Item> items() { return items; }

    /** 보일 항목을 바꾼다. 같은 항목이 남아 있으면 그 자리를 지킨다. */
    public void setItems(List<Item> next) {
        String current = index < items.size() ? items.get(index).key() : null;
        items = List.copyOf(next);
        int at = -1;
        for (int i = 0; current != null && i < items.size(); i++) if (items.get(i).key().equals(current)) at = i;
        if (at < 0) {
            if (index >= items.size()) index = Math.max(0, items.size() - 1);
            if (current != null) resetView();
        } else {
            index = at;
        }
    }

    private void resetView() {
        scroll = 0;
        stackExpanded = false;
    }

    public void show(int i) {
        if (items.isEmpty()) return;
        int n = Math.floorMod(i, items.size());
        if (n != index) {
            index = n;
            resetView();
        }
    }

    // ---- 그리기 ----

    public void paint(UiGfx g, TextMetrics tm, int viewW, int viewH, int mouseX, int mouseY) {
        g.fillRect(0, 0, viewW, viewH, BACKDROP);
        if (items.isEmpty()) return;
        lineH = tm.lineHeight() + 2;
        Item item = items.get(Math.min(index, items.size() - 1));
        UiDiagnostic d = item.diagnostic();
        int accent = d.isError() ? RED : ORANGE;

        int margin = Math.max(6, Math.min(viewW, viewH) / 16);
        int pw = Math.min(viewW - 2 * margin, 640);
        int px = (viewW - pw) / 2;
        int py = margin;
        int ph = viewH - 2 * margin;
        g.fillRect(px, py, pw, ph, PANEL_BG);
        g.fillRect(px, py, pw, 2, accent);

        // 머리: [종류] 오류 · 출처                       1/3 < > X
        int hy = py + 6;
        int bw = tm.width("X") + 8, bh = lineH + 2;
        closeBtn = new int[] {px + pw - 6 - bw, hy - 2, bw, bh};
        button(g, tm, closeBtn, "X", mouseX, mouseY);
        int right = closeBtn[0] - 4;
        if (items.size() > 1) {
            nextBtn = new int[] {right - bw, hy - 2, bw, bh};
            prevBtn = new int[] {nextBtn[0] - 2 - bw, hy - 2, bw, bh};
            button(g, tm, nextBtn, ">", mouseX, mouseY);
            button(g, tm, prevBtn, "<", mouseX, mouseY);
            String counter = (index + 1) + " / " + items.size();
            right = prevBtn[0] - 6 - tm.width(counter);
            g.drawText(counter, right, hy, DIM, false);
        } else {
            nextBtn = prevBtn = new int[4];
        }
        String tag = "[" + I18n.tr("better_uiux.diag.kind." + d.kind().name().toLowerCase()) + "] ";
        String title = I18n.tr(d.isError() ? "better_uiux.diag.error" : "better_uiux.diag.warning");
        g.drawText(tag, px + 8, hy, accent, false);
        int tx = px + 8 + tm.width(tag);
        g.drawText(fit(tm, title + (item.source() == null ? "" : "  ·  " + item.source()), right - 8 - tx), tx, hy, TEXT, false);

        // 본문(스크롤)
        int bodyTop = hy + lineH + 6;
        int footerY = py + ph - lineH - 4;
        bodyH = Math.max(lineH, footerY - 4 - bodyTop);
        int bx = px + 8, bwid = pw - 16;
        List<Row> rows = rows(tm, item, bwid, accent);
        contentH = rows.size() * lineH;
        clampScroll();
        g.pushClip(bx, bodyTop, bwid, bodyH);
        moreRow = new int[4];
        linkRow = new int[4];
        shownPos = item.diagnostic().pos();
        int y = bodyTop - scroll;
        for (Row r : rows) {
            if (y + lineH >= bodyTop && y <= bodyTop + bodyH) r.paint(g, tm, bx, y, bwid, lineH);
            if (r.more) moreRow = new int[] {bx, y, bwid, lineH};
            if (r.link && y + lineH >= bodyTop && y <= bodyTop + bodyH) linkRow = new int[] {bx, y, Math.min(bwid, tm.width(r.text) + 4), lineH};
            y += lineH;
        }
        g.popClip();
        if (contentH > bodyH) {                                                  // 스크롤 막대
            int barH = Math.max(8, bodyH * bodyH / contentH);
            int barY = bodyTop + (bodyH - barH) * scroll / Math.max(1, contentH - bodyH);
            g.fillRect(px + pw - 4, barY, 2, barH, DIM);
        }

        // 바닥: 도움말
        g.fillRect(px, footerY - 3, pw, 1, 0x30FFFFFF);
        g.drawText(fit(tm, I18n.tr(!reloadHint ? "better_uiux.diag.footer_plain" : items.size() > 1 ? "better_uiux.diag.footer_nav" : "better_uiux.diag.footer"), pw - 16), px + 8, footerY, DIM, false);
    }

    private static void button(UiGfx g, TextMetrics tm, int[] r, String label, int mx, int my) {
        g.fillRect(r[0], r[1], r[2], r[3], inside(r, mx, my) ? BUTTON_HOVER : BUTTON_BG);
        g.drawText(label, r[0] + (r[2] - tm.width(label)) / 2, r[1] + 2, TEXT, false);
    }

    /** 본문 한 줄. */
    private static final class Row {
        String text = "";
        int color = TEXT;
        int bg;
        String gutter;           // 코드 프레임의 줄 번호 칸
        int gutterW;
        int caretCol;            // >0 이면 이 줄은 ^ 표시 줄: 그 앞 글자 폭만큼 들여 찍는다
        String caretLine;
        boolean more;
        /** 위치 줄(누르면 편집기로 연다). */
        boolean link;

        void paint(UiGfx g, TextMetrics tm, int x, int y, int w, int lineH) {
            if (bg != 0) g.fillRect(x, y, w, lineH, bg);
            int tx = x + 2;
            if (gutter != null) {
                g.drawText(gutter, tx + gutterW - tm.width(gutter), y + 1, DIM, false);
                tx += gutterW + 4;
                g.fillRect(tx - 3, y, 1, lineH, 0x40FFFFFF);
            }
            if (caretCol > 0) {
                String before = caretLine.substring(0, Math.min(caretLine.length(), caretCol - 1));
                g.drawText("^", tx + tm.width(before), y + 1, color, false);
                return;
            }
            g.drawText(text, tx, y + 1, color, false);
        }
    }

    private List<Row> rows(TextMetrics tm, Item item, int width, int accent) {
        UiDiagnostic d = item.diagnostic();
        List<Row> out = new ArrayList<>();
        for (String line : wrap(tm, d.message(), width - 4)) out.add(row(line, accent, 0));
        if (item.count() > 1) out.add(row(I18n.tr("better_uiux.diag.repeated", item.count()), DIM, 0));
        if (d.pos() != null && !d.pos().toString().isEmpty()) {
            out.add(row("", TEXT, 0));
            Row link = row(fitPath(tm, d.pos().toString(), width - 4), LINK, 0);
            link.link = true;
            out.add(link);
        }
        CodeFrame f = d.frame();
        if (f != null && !f.lines().isEmpty()) {
            out.add(row("", TEXT, 0));
            int gw = tm.width(String.valueOf(f.lines().get(f.lines().size() - 1).number()));
            for (CodeFrame.Line l : f.lines()) {
                Row r = row(l.text(), l.focus() ? TEXT : DIM, l.focus() ? FOCUS_BG : CODE_BG);
                r.gutter = String.valueOf(l.number());
                r.gutterW = gw;
                out.add(r);
                if (l.focus() && f.column() > 0) {
                    Row c = row("", accent, CODE_BG);
                    c.gutter = "";
                    c.gutterW = gw;
                    c.caretCol = f.column();
                    c.caretLine = l.text();
                    out.add(c);
                }
            }
        }
        if (!d.stack().isEmpty()) {
            out.add(row("", TEXT, 0));
            out.add(row(I18n.tr("better_uiux.diag.stack"), DIM, 0));
            int shown = stackExpanded ? d.stack().size() : Math.min(STACK_SHOWN, d.stack().size());
            for (int i = 0; i < shown; i++) out.add(row("  " + fit(tm, d.stack().get(i), width - 12), TEXT, 0));
            if (shown < d.stack().size()) {
                Row more = row("  " + I18n.tr("better_uiux.diag.stack_more", d.stack().size() - shown), LINK, 0);
                more.more = true;
                out.add(more);
            }
        }
        return out;
    }

    private static Row row(String text, int color, int bg) {
        Row r = new Row();
        r.text = text;
        r.color = color;
        r.bg = bg;
        return r;
    }

    /** 폭에 맞춰 줄을 나눈다(글자 단위, 공백에서 끊을 수 있으면 공백에서). */
    static List<String> wrap(TextMetrics tm, String text, int width) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\r?\n", -1)) {
            String rest = para;
            while (!rest.isEmpty() && tm.width(rest) > width) {
                int end = 1;
                while (end < rest.length() && tm.width(rest.substring(0, end + 1)) <= width) end++;
                int space = rest.lastIndexOf(' ', end);
                if (space > 0 && space > end / 2) end = space;
                out.add(rest.substring(0, end));
                rest = rest.substring(end).stripLeading();
            }
            out.add(rest);
        }
        return out;
    }

    /**
     * 경로를 폭에 맞춘다: 가운데 폴더를 줄여 첫 마디(드라이브·뿌리)와 파일 이름·줄 번호는 남긴다({@code C:\...\shaders\bad.fsh:4}).
     * 파일 이름마저 넘치면 끝을 남기고 앞을 줄인다.
     */
    static String fitPath(TextMetrics tm, String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (tm.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int first = -1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '/' || c == '\\') {
                first = i;
                break;
            }
        }
        if (first >= 0) {
            String head = text.substring(0, first + 1);
            for (int i = first + 1; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c != '/' && c != '\\') continue;
                String s = head + ellipsis + text.substring(i);
                if (tm.width(s) <= maxWidth) return s;
            }
        }
        int start = 0;
        while (start < text.length() && tm.width(ellipsis + text.substring(start)) > maxWidth) start++;
        return ellipsis + text.substring(start);
    }

    static String fit(TextMetrics tm, String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (tm.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int end = text.length();
        while (end > 0 && tm.width(text.substring(0, end) + ellipsis) > maxWidth) end--;
        return text.substring(0, end) + ellipsis;
    }

    private void clampScroll() { scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - bodyH))); }

    // ---- 입력 ----

    public Action mouseClicked(double mx, double my) {
        int x = (int) mx, y = (int) my;
        if (inside(closeBtn, x, y)) return Action.CLOSE;
        if (inside(prevBtn, x, y)) show(index - 1);
        else if (inside(nextBtn, x, y)) show(index + 1);
        else if (inside(moreRow, x, y)) stackExpanded = true;
        else if (inside(linkRow, x, y) && shownPos != null) {
            clickedPos = shownPos;
            return Action.OPEN;
        }
        return Action.NONE;
    }

    /** 마지막으로 누른 위치({@link Action#OPEN}). */
    public SourcePos clickedPos() { return clickedPos; }

    /** 마지막으로 그린 위치 줄(파일:줄)의 자리 {x, y, w, h}. 보이지 않았으면 너비가 0 이다(GameTest 용). */
    public int[] linkArea() { return linkRow.clone(); }

    public void mouseScrolled(double amount) {
        scroll -= (int) Math.round(amount * lineH * 3);
        clampScroll();
    }

    public Action keyPressed(Key k) {
        switch (k) {
            case ESCAPE -> { return Action.CLOSE; }
            case LEFT -> show(index - 1);
            case RIGHT -> show(index + 1);
            case UP -> scroll -= lineH;
            case DOWN -> scroll += lineH;
            case PAGE_UP -> scroll -= Math.max(lineH, bodyH - lineH);
            case PAGE_DOWN -> scroll += Math.max(lineH, bodyH - lineH);
            case HOME -> scroll = 0;
            case END -> scroll = Integer.MAX_VALUE / 2;
            default -> { }
        }
        clampScroll();
        return Action.NONE;
    }

    static boolean inside(int[] r, int x, int y) { return r[2] > 0 && x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]; }

    // ---- 배지 ----

    /**
     * 작은 알림 배지(오류 화면이 닫혀 있을 때). 그린 사각형을 돌려준다(클릭 판정용).
     *
     * @param top true 면 오른쪽 위(HUD), false 면 오른쪽 아래(화면)
     */
    public static int[] paintBadge(UiGfx g, TextMetrics tm, int viewW, int viewH, String text, boolean error, boolean top) {
        int w = tm.width(text) + 10, h = tm.lineHeight() + 5;
        int x = viewW - w - 4, y = top ? 4 : viewH - h - 4;
        g.fillRect(x, y, w, h, error ? 0xE0A01818 : 0xE0A06010);
        g.fillRect(x, y, 2, h, error ? RED : ORANGE);
        g.drawText(text, x + 6, y + 3, 0xFFFFFFFF, false);
        return new int[] {x, y, w, h};
    }

    /** 오류 n 개, 경고 m 개 → 배지 글자. */
    public static String badgeText(int errors, int warnings) {
        List<String> parts = new ArrayList<>();
        if (errors > 0) parts.add(I18n.tr("better_uiux.diag.badge_errors", errors));
        if (warnings > 0) parts.add(I18n.tr("better_uiux.diag.badge_warnings", warnings));
        return String.join(" · ", parts);
    }
}
