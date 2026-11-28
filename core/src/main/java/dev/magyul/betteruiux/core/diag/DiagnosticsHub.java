package dev.magyul.betteruiux.core.diag;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 문서가 없는 곳(HUD, {@code /uiux open} 실패, 서버 UI 열기 실패)의 오류를 모아 두는 전역 버퍼. {@code /uiux errors} 가 보여 준다.
 * 같은 (출처, 키) 는 하나로 합치고 횟수만 늘린다.
 */
public final class DiagnosticsHub {
    private DiagnosticsHub() {}

    public static final int CAPACITY = 50;

    /** @param source 사람이 읽는 출처("HUD 'my_hud'", "/uiux open demo" 등) */
    public record Item(String source, UiDiagnostic diagnostic, int count, long last) {}

    private static final Deque<Item> ITEMS = new ArrayDeque<>();
    private static long version;

    public static synchronized void report(String source, UiDiagnostic d, long now) {
        for (var it = ITEMS.iterator(); it.hasNext(); ) {
            Item i = it.next();
            if (i.source().equals(source) && i.diagnostic().key().equals(d.key())) {
                it.remove();
                ITEMS.addFirst(new Item(source, i.diagnostic(), i.count() + 1, now));
                version++;
                return;
            }
        }
        ITEMS.addFirst(new Item(source, d, 1, now));
        while (ITEMS.size() > CAPACITY) ITEMS.removeLast();
        version++;
    }

    /** 출처의 항목을 지운다(그 HUD 를 다시 읽는 데 성공했을 때 등). */
    public static synchronized void clear(String source) {
        if (ITEMS.removeIf(i -> i.source().equals(source))) version++;
    }

    public static synchronized void clearAll() {
        ITEMS.clear();
        version++;
    }

    /** 최근 것부터. */
    public static synchronized List<Item> items() { return new ArrayList<>(ITEMS); }

    public static synchronized List<Item> items(String source) {
        List<Item> out = new ArrayList<>();
        for (Item i : ITEMS) if (i.source().equals(source)) out.add(i);
        return out;
    }

    public static synchronized long version() { return version; }
}
