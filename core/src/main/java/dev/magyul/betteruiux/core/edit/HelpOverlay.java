package dev.magyul.betteruiux.core.edit;

import static dev.magyul.betteruiux.core.edit.EditorColors.C_SEL;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_TEXT;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.edit.Geometry.Rect;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.List;

/** F1 / ? 도움말 오버레이: 조작표를 상자 너비에 맞춰 줄바꿈하고, 작은 창에서는 휠로 스크롤한다. */
final class HelpOverlay {
    private final TextMetrics tm;

    HelpOverlay(TextMetrics tm) { this.tm = tm; }


    boolean open;

    /** 도움말 줄 수: 줄마다 번역 키 {@code better_uiux.editor.help.line1} … 를 쓴다(그릴 때 지금 언어로 읽는다). */
    private static final int HELP_LINES = 11;

    private int scroll;

    /** 도움말 줄을 상자 너비에 맞춰 줄바꿈한다(이어지는 줄은 들여쓴다). */
    private List<String> wrapHelp(int maxW) {
        List<String> out = new ArrayList<>();
        for (int n = 1; n <= HELP_LINES; n++) {
            String line = I18n.tr("better_uiux.editor.help.line" + n);
            StringBuilder cur = new StringBuilder();
            boolean first = true;
            for (int i = 0; i < line.length(); i++) {
                cur.append(line.charAt(i));
                if (tm.width(cur.toString()) > maxW && cur.length() > 1) {
                    cur.setLength(cur.length() - 1);
                    out.add(first ? cur.toString() : "  " + cur);
                    cur.setLength(0);
                    cur.append(line.charAt(i));
                    first = false;
                }
            }
            if (cur.length() > 0) out.add(first ? cur.toString() : "  " + cur);
        }
        return out;
    }

    void scrollBy(double amount) { scroll = Math.max(0, scroll - (int) Math.signum(amount) * 2); }

    void paint(UiGfx g, int viewW, int viewH, List<Region> regions) {
        if (!open) return;
        regions.add(new Region(new Rect(0, 0, viewW, viewH), () -> open = false));
        g.fillRect(0, 0, viewW, viewH, 0xB0000000);
        int w = Math.min(viewW - 16, 380);
        int lh = tm.lineHeight() + 3;
        List<String> lines = wrapHelp(w - 14);
        int rows = Math.max(1, Math.min(lines.size(), (viewH - 16 - 26) / lh));
        int h = rows * lh + 26;
        scroll = Math.max(0, Math.min(scroll, lines.size() - rows));
        int x = (viewW - w) / 2, y = Math.max(4, (viewH - h) / 2);
        g.fillRect(x - 1, y - 1, w + 2, h + 2, C_SEL);
        g.fillRect(x, y, w, h, 0xFF161820);
        String title = I18n.tr(lines.size() > rows ? "better_uiux.editor.help.title_scroll" : "better_uiux.editor.help.title");
        g.drawText(title, x + 6, y + 5, C_SEL, false);
        g.pushClip(x + 4, y + 16, w - 8, h - 18);
        try {
            for (int i = 0; i < rows; i++) g.drawText(lines.get(scroll + i), x + 6, y + 18 + i * lh, C_TEXT, false);
        } finally {
            g.popClip();
        }
        if (lines.size() > rows) {                                   // 스크롤 막대
            int trackH = h - 20, thumbH = Math.max(8, trackH * rows / lines.size());
            int thumbY = y + 16 + (trackH - thumbH) * scroll / Math.max(1, lines.size() - rows);
            g.fillRect(x + w - 4, y + 16, 2, trackH, 0x30FFFFFF);
            g.fillRect(x + w - 4, thumbY, 2, thumbH, 0xA0FFFFFF);
        }
    }
}
