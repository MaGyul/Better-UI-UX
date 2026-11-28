package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.List;

/** 로드 오류/경고를 화면 위쪽에 띠로 표시한다(개발 모드 오류 화면을 끈 경우, {@code [errors] overlay = "off"}). */
public final class ErrorOverlay {
    private ErrorOverlay() {}

    public record Message(boolean error, String text) {}

    private static final int MAX_LINES = 6;

    /** 읽기 오류(없으면 null)와 문서 진단 → 띠 목록. 위치가 있으면 메시지 뒤에 붙인다. */
    public static List<Message> messages(dev.magyul.betteruiux.core.diag.UiDiagnostic loadError, List<dev.magyul.betteruiux.core.diag.Diagnostics.Entry> entries) {
        List<Message> out = new java.util.ArrayList<>();
        if (loadError != null) out.add(message(loadError));
        for (var e : entries) if (!e.diagnostic().lint()) out.add(message(e.diagnostic()));   // 작성 검사 경고는 로그에만(개발 모드는 오류 화면 배지)
        return out;
    }

    private static Message message(dev.magyul.betteruiux.core.diag.UiDiagnostic d) {
        String at = d.pos() == null ? "" : d.pos().toString();
        return new Message(d.isError(), at.isEmpty() ? d.message() : d.message() + " (" + at + ")");
    }

    public static void paint(UiGfx g, TextMetrics tm, int viewW, List<Message> messages) {
        int y = 0;
        int lineH = tm.lineHeight() + 4;
        int shown = Math.min(messages.size(), MAX_LINES);
        for (int i = 0; i < shown; i++) {
            Message m = messages.get(i);
            String text = I18n.tr(m.error() ? "better_uiux.doc.overlay_error" : "better_uiux.doc.overlay_warning", m.text().replace('\n', ' '));
            g.fillRect(0, y, viewW, lineH, m.error() ? 0xE0801010 : 0xE0806010);
            g.drawText(fit(tm, text, viewW - 8), 4, y + 2, 0xFFFFFFFF, false);
            y += lineH;
        }
        if (messages.size() > shown) {
            g.fillRect(0, y, viewW, lineH, 0xE0303030);
            g.drawText("... +" + (messages.size() - shown), 4, y + 2, 0xFFFFFFFF, false);
        }
    }

    private static String fit(TextMetrics tm, String text, int maxWidth) {
        if (tm.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int end = text.length();
        while (end > 0 && tm.width(text.substring(0, end) + ellipsis) > maxWidth) end--;
        return text.substring(0, end) + ellipsis;
    }
}
