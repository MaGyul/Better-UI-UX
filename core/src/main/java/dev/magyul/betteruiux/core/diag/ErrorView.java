package dev.magyul.betteruiux.core.diag;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 화면 하나의 오류 화면 상태(개발 모드).
 * <ul>
 *   <li>닫지 않은 오류가 있으면 패널이 저절로 열린다. 열려 있는 동안 입력은 모두 패널이 받는다(완전 차단).</li>
 *   <li>Esc/X 로 닫으면 그때 보이던 오류는 닫힌 것으로 기억한다: 같은 오류가 또 나도 다시 열지 않고, 새 오류가 오면 다시 연다.</li>
 *   <li>오류가 모두 사라지면(파일을 고쳐 핫리로드 성공) 저절로 닫힌다.</li>
 *   <li>패널이 닫혀 있고 항목(경고, 닫은 오류)이 있으면 오른쪽 아래에 배지를 그린다. 배지를 누르면 모든 항목을 보는 패널이 열린다.</li>
 * </ul>
 * 렌더 스레드에서만 쓴다.
 */
public final class ErrorView {
    private final ErrorPanel panel = new ErrorPanel();
    private final Set<String> dismissed = new HashSet<>();
    private boolean open;
    private boolean manual;                   // 배지를 눌러 연 패널(모든 항목)
    private List<ErrorPanel.Item> items = List.of();
    private int[] badge = new int[4];

    /** 지금 패널이 열려 있는지(= 입력을 막아야 하는지). */
    public boolean isOpen() { return open; }

    public ErrorPanel panel() { return panel; }

    /** 다시 읽기 등으로 오류 목록이 새로 시작될 때: 닫은 기록을 지운다(같은 오류라도 다시 보이게). */
    public void reset() {
        dismissed.clear();
        if (!manual) open = false;
    }

    /** 이번 프레임의 항목. 그리기 전에 부른다. */
    public void update(List<ErrorPanel.Item> all) {
        this.items = List.copyOf(all);
        List<ErrorPanel.Item> fresh = new ArrayList<>();
        for (ErrorPanel.Item i : all) if (i.diagnostic().isError() && !dismissed.contains(i.key())) fresh.add(i);
        if (manual && open) {
            if (all.isEmpty()) close();
            else panel.setItems(sorted(all));
            return;
        }
        if (fresh.isEmpty()) {
            open = false;
            return;
        }
        if (!open) {
            open = true;
            manual = false;
        }
        panel.setItems(fresh);
    }

    /** 오류 먼저, 그다음 경고. */
    private static List<ErrorPanel.Item> sorted(List<ErrorPanel.Item> all) {
        List<ErrorPanel.Item> out = new ArrayList<>();
        for (ErrorPanel.Item i : all) if (i.diagnostic().isError()) out.add(i);
        for (ErrorPanel.Item i : all) if (!i.diagnostic().isError()) out.add(i);
        return out;
    }

    /** 배지를 눌렀을 때와 같음: 모든 항목을 보는 패널을 연다. */
    public void openAll() {
        if (items.isEmpty()) return;
        open = true;
        manual = true;
        panel.setItems(sorted(items));
    }

    public void close() {
        for (ErrorPanel.Item i : panel.items()) if (i.diagnostic().isError()) dismissed.add(i.key());
        open = false;
        manual = false;
    }

    public void paint(UiGfx g, TextMetrics tm, int viewW, int viewH, int mouseX, int mouseY) {
        if (open) {
            panel.paint(g, tm, viewW, viewH, mouseX, mouseY);
            badge = new int[4];
            return;
        }
        int errors = 0, warnings = 0;
        for (ErrorPanel.Item i : items) {
            if (i.diagnostic().isError()) errors++;
            else warnings++;
        }
        badge = errors + warnings == 0 ? new int[4]
                : ErrorPanel.paintBadge(g, tm, viewW, viewH, ErrorPanel.badgeText(errors, warnings), errors > 0, false);
    }

    // ---- 입력: true 면 소비했다(화면으로 넘기지 않는다) ----

    private java.util.function.Consumer<SourcePos> onOpen;

    /** 오류 위치(파일:줄)를 누르면 부른다(편집기로 열기). */
    public void setOnOpen(java.util.function.Consumer<SourcePos> onOpen) { this.onOpen = onOpen; }

    public boolean mouseClicked(double x, double y) {
        if (open) {
            ErrorPanel.Action a = panel.mouseClicked(x, y);
            if (a == ErrorPanel.Action.CLOSE) close();
            else if (a == ErrorPanel.Action.OPEN && onOpen != null && panel.clickedPos() != null) onOpen.accept(panel.clickedPos());
            return true;
        }
        if (ErrorPanel.inside(badge, (int) x, (int) y)) {
            openAll();
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double amount) {
        if (!open) return false;
        panel.mouseScrolled(amount);
        return true;
    }

    public boolean keyPressed(ErrorPanel.Key k) {
        if (!open) return false;
        if (panel.keyPressed(k) == ErrorPanel.Action.CLOSE) close();
        return true;
    }

    /** 패널이 열려 있으면 다른 입력(글자, 마우스 놓기/끌기)도 모두 막는다. */
    public boolean blocksInput() { return open; }

    /** 문서의 진단 → 패널 항목. */
    public static List<ErrorPanel.Item> items(List<Diagnostics.Entry> entries, UiDiagnostic loadError) {
        List<ErrorPanel.Item> out = new ArrayList<>();
        if (loadError != null) out.add(new ErrorPanel.Item(null, loadError, 1));
        for (Diagnostics.Entry e : entries) out.add(new ErrorPanel.Item(null, e.diagnostic(), e.count()));
        return out;
    }
}
