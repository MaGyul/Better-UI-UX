package dev.magyul.betteruiux.core.diag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 문서 하나의 오류/경고 모음. 로드할 때 생긴 것(고정)과 실행 중 생긴 것(반복되면 횟수 증가)을 함께 갖는다.
 * 여러 스레드(스크립트, 미디어)에서 보고해도 된다.
 *
 * <p>실행 중 생긴 경고는 마지막으로 생긴 뒤 {@link #TTL_MS} 가 지나면 사라진다. 오류는 {@link #setStickyErrors} 가 켜져 있으면
 * (개발 모드의 오류 화면) 문서가 바뀌거나 닫힐 때까지 남고, 아니면 경고처럼 사라진다.
 */
public final class Diagnostics {
    public static final long TTL_MS = 6000;
    private static final int MAX_RUNTIME = 64;

    /** 화면에 보일 항목: 진단 + 몇 번 났는지. */
    public record Entry(UiDiagnostic diagnostic, int count) {
        public String key() { return diagnostic.key(); }
    }

    private static final class Slot {
        final UiDiagnostic d;
        int count;
        long last;

        Slot(UiDiagnostic d, long now) {
            this.d = d;
            this.count = 1;
            this.last = now;
        }
    }

    private final List<UiDiagnostic> load;
    private final Map<String, Slot> runtime = new LinkedHashMap<>();
    private boolean stickyErrors;
    private long version;

    public Diagnostics(List<UiDiagnostic> load) {
        this.load = List.copyOf(load);
    }

    public synchronized void setStickyErrors(boolean sticky) { this.stickyErrors = sticky; }

    /** 실행 중 생긴 오류/경고. 같은 것이 또 나면 횟수만 늘린다. */
    public synchronized void report(UiDiagnostic d, long now) {
        Slot s = runtime.get(d.key());
        if (s != null) {
            s.count++;
            s.last = now;
            return;
        }
        if (runtime.size() >= MAX_RUNTIME) {                 // 오래된 것부터 버린다
            var it = runtime.keySet().iterator();
            it.next();
            it.remove();
        }
        runtime.put(d.key(), new Slot(d, now));
        version++;
    }

    /** {@link #report} 와 같지만 이미 있으면 횟수를 늘리지 않고 살아 있는 시각만 늦춘다(매 프레임 확인하는 리소스 실패). */
    public synchronized void touch(UiDiagnostic d, long now) {
        Slot s = runtime.get(d.key());
        if (s != null) s.last = now;
        else report(d, now);
    }

    /** 새 항목이 생길 때마다 늘어난다(오류 화면이 "새 오류가 왔는지" 보는 용도). */
    public synchronized long version() { return version; }

    /**
     * 지금 보일 항목: 로드 항목, {@code extra}(배경 등 레이아웃마다 다시 만드는 경고), 실행 중 항목 순.
     * 같은 키는 하나로 합친다.
     */
    public synchronized List<Entry> snapshot(long now, Collection<UiDiagnostic> extra) {
        runtime.values().removeIf(s -> (!s.d.isError() || !stickyErrors) && now - s.last > TTL_MS);
        Map<String, Entry> out = new LinkedHashMap<>();
        for (UiDiagnostic d : load) out.merge(d.key(), new Entry(d, 1), (a, b) -> new Entry(a.diagnostic(), a.count() + 1));
        for (UiDiagnostic d : extra) out.putIfAbsent(d.key(), new Entry(d, 1));
        for (Slot s : runtime.values()) out.merge(s.d.key(), new Entry(s.d, s.count), (a, b) -> new Entry(a.diagnostic(), a.count() + b.count()));
        return new ArrayList<>(out.values());
    }

    /** 실행 중 항목을 모두 지운다(문서를 다시 읽을 때와 같은 효과를 원할 때). */
    public synchronized void clearRuntime() {
        runtime.clear();
        version++;
    }
}
