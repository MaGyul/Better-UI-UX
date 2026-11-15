package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.doc.AtomicFiles;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.LongSupplier;

/**
 * 스크립트의 영구 저장소 하나({@code storage}/{@code localStorage} 또는 {@code globalStorage}). JS 원시값을 타입 그대로 담는다:
 * String, Double(-0/NaN 포함), Boolean, {@link BigInteger}, {@link #NULL}, {@link #UNDEFINED}.
 *
 * <p>데이터는 메모리가 기준이고, 디스크({@code .uidat}, {@link UidatFormat})에는 <b>디바운스 + 최대 대기</b>로 묶어 쓴다:
 * 마지막 변경 뒤 {@code debounce} 동안 조용하면 저장하고, 계속 바뀌어도 저장하지 않은 첫 변경 뒤 {@code maxWait} 가 지나면 저장한다.
 * 저장은 락 안에서 스냅샷만 복사하고, 인코딩/쓰기는 락 밖에서 한다(세대 번호로 그사이 변경을 놓치지 않는다).
 *
 * <p>크기는 실제 파일 바이트(헤더 포함)로 센다. 한도를 넘는 쓰기는 맵을 바꾸지 않고 {@code QuotaExceededError} 를 던진다.
 * 파일을 읽을 때는 설정값이 아니라 {@link UidatFormat} 의 고정 안전 상한으로만 검사하므로, 한도를 낮춰도 기존 데이터는 그대로 불러온다.
 */
public final class ScriptStorage {
    public static final Object UNDEFINED = new Object() {
        @Override public String toString() { return "undefined"; }
    };
    public static final Object NULL = new Object() {
        @Override public String toString() { return "null"; }
    };
    public static final int MAX_KEY = UidatFormat.MAX_KEY_CHARS;

    /** 저장소가 바뀌었다(다른 문서에 storage 이벤트를 보내는 데 쓴다). key 가 null 이면 clear. */
    public interface Listener {
        void changed(ScriptStorage storage, String key, Object oldValue, Object newValue, Object origin);
    }

    /** 한도와 저장 주기. */
    public record Limits(long maxBytes, int maxEntries, long debounceMillis, long maxWaitMillis) {
        public static final Limits DEFAULT = new Limits(5L * 1024 * 1024, 10_000, 1000, 5000);
    }

    private final Path file;
    private final LongSupplier clock;
    private volatile Limits limits;
    private final LinkedHashMap<String, Object> map = new LinkedHashMap<>();
    private long bytes = UidatFormat.HEADER;
    private long generation, savedGeneration;
    private long firstDirtyAt = -1, lastChangeAt = -1;
    private String loadWarning;
    private boolean overLimitWarned;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private Runnable onDirty = () -> { };

    /**
     * @param file  저장할 파일(null 이면 메모리에만 있다)
     * @param clock 밀리초 시계(저장 시점 계산용)
     */
    public ScriptStorage(Path file, Limits limits, LongSupplier clock) {
        this.file = file;
        this.limits = limits == null ? Limits.DEFAULT : limits;
        this.clock = clock == null ? System::currentTimeMillis : clock;
        if (file != null) load();
    }

    public Path file() { return file; }

    public Limits limits() { return limits; }

    public void setLimits(Limits l) { this.limits = l == null ? Limits.DEFAULT : l; }

    /** 바뀌어서 저장 예약이 필요할 때 불린다({@link StorageRegistry} 가 깨우기를 건다). */
    void setOnDirty(Runnable r) { this.onDirty = r == null ? () -> { } : r; }

    /** 불러올 때 생긴 경고(깨진 파일 복구 등). 한 번 읽으면 지워진다. */
    public synchronized String takeLoadWarning() {
        String w = loadWarning;
        loadWarning = null;
        return w;
    }

    public Runnable addListener(Listener l) {
        listeners.add(l);
        return () -> listeners.remove(l);
    }

    // ---- 읽기 ----

    private void load() {
        Path bak = sibling(".bak");
        try {
            if (Files.isRegularFile(file)) {
                put(read(file));
                return;
            }
            if (Files.isRegularFile(bak)) put(read(bak));                 // 본 파일 교체 도중 꺼졌다
        } catch (IOException | UidatFormat.FormatException first) {
            try {
                if (Files.isRegularFile(bak)) {
                    put(read(bak));
                    loadWarning = I18n.tr("better_uiux.script.storage.restored", file.getFileName());
                    generation++;                                          // 복구한 내용을 본 파일로 다시 쓴다
                    return;
                }
            } catch (IOException | UidatFormat.FormatException ignored) {
                // 아래에서 둘 다 치운다
            }
            String stamp = Long.toString(System.currentTimeMillis());
            moveAside(file, stamp);
            moveAside(bak, stamp);
            map.clear();
            bytes = UidatFormat.HEADER;
            loadWarning = I18n.tr("better_uiux.script.storage.broken", file.getFileName(), first.getMessage());
        }
    }

    private Path sibling(String suffix) { return file.resolveSibling(file.getFileName() + suffix); }

    private void moveAside(Path p, String stamp) {
        try {
            if (Files.isRegularFile(p)) Files.move(p, p.resolveSibling(p.getFileName() + ".broken-" + stamp));
        } catch (IOException ignored) {
            // 옮기지 못해도 다음 저장이 덮어쓴다
        }
    }

    private static Map<String, Object> read(Path p) throws IOException, UidatFormat.FormatException {
        if (Files.size(p) > UidatFormat.MAX_FILE) throw new UidatFormat.FormatException("too large");
        return UidatFormat.decode(Files.readAllBytes(p));
    }

    private void put(Map<String, Object> m) {
        map.clear();
        map.putAll(m);
        bytes = UidatFormat.HEADER;
        for (Map.Entry<String, Object> e : map.entrySet()) bytes += UidatFormat.entrySize(e.getKey(), e.getValue());
    }

    public synchronized boolean has(String key) { return key != null && map.containsKey(key); }

    /** 값(없으면 Java null). */
    public synchronized Object get(String key) { return key == null ? null : map.get(key); }

    public synchronized int size() { return map.size(); }

    public synchronized List<String> keys() { return new ArrayList<>(map.keySet()); }

    /** i 번째 키(없으면 null). */
    public synchronized String key(int i) {
        if (i < 0 || i >= map.size()) return null;
        int k = 0;
        for (String s : map.keySet()) if (k++ == i) return s;
        return null;
    }

    /** 지금 크기(실제 파일 바이트, 헤더 포함). */
    public synchronized long bytesUsed() { return bytes; }

    // ---- 쓰기 ----

    private static void checkValue(Object v) {
        if (!(v == UNDEFINED || v == NULL || v instanceof String || v instanceof Double || v instanceof Boolean || v instanceof BigInteger)) {
            throw new ScriptDom.DomError("TypeError", I18n.tr("better_uiux.script.storage.not_primitive"));
        }
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Double x && b instanceof Double y) return Double.doubleToRawLongBits(x) == Double.doubleToRawLongBits(y);
        return a != null && a.equals(b);
    }

    /** 값을 쓴다. @param origin 바꾼 쪽(리스너가 자기 변경을 거르는 데 쓴다) */
    public void set(String key, Object value, Object origin) {
        checkValue(value);
        if (key == null || key.length() > MAX_KEY) throw new ScriptDom.DomError("QuotaExceededError", I18n.tr("better_uiux.script.storage.key_too_long", MAX_KEY));
        Object old;
        synchronized (this) {
            old = map.get(key);
            if (same(old, value)) return;
            long delta = UidatFormat.entrySize(key, value) - (old == null ? 0 : UidatFormat.entrySize(key, old));
            Limits l = limits;
            if (delta > 0 && bytes + delta > l.maxBytes()) {
                overLimitWarned = true;
                throw new ScriptDom.DomError("QuotaExceededError", I18n.tr("better_uiux.script.storage.quota", l.maxBytes()));
            }
            if (old == null && map.size() >= l.maxEntries()) {
                throw new ScriptDom.DomError("QuotaExceededError", I18n.tr("better_uiux.script.storage.too_many", l.maxEntries()));
            }
            map.put(key, value);
            bytes += delta;
            dirty();
        }
        fire(key, old, value, origin);
    }

    public void remove(String key, Object origin) {
        Object old;
        synchronized (this) {
            if (key == null || !map.containsKey(key)) return;
            old = map.remove(key);
            bytes -= UidatFormat.entrySize(key, old);
            dirty();
        }
        fire(key, old, null, origin);
    }

    public void clear(Object origin) {
        synchronized (this) {
            if (map.isEmpty()) return;
            map.clear();
            bytes = UidatFormat.HEADER;
            dirty();
        }
        fire(null, null, null, origin);
    }

    private void dirty() {
        generation++;
        long now = clock.getAsLong();
        if (firstDirtyAt < 0) firstDirtyAt = now;
        lastChangeAt = now;
        onDirty.run();
    }

    private void fire(String key, Object old, Object now, Object origin) {
        for (Listener l : listeners) {
            try {
                l.changed(this, key, old, now, origin);
            } catch (RuntimeException ignored) {
                // 한 문서의 오류가 다른 문서에 번지지 않게
            }
        }
    }

    // ---- 저장 ----

    public synchronized boolean dirtyNow() { return generation != savedGeneration; }

    /** 다음 저장 시각(ms, 저장할 것이 없으면 -1): min(마지막 변경 + debounce, 첫 변경 + maxWait). */
    public synchronized long dueAt() {
        if (generation == savedGeneration || firstDirtyAt < 0) return -1;
        Limits l = limits;
        return Math.min(lastChangeAt + l.debounceMillis(), firstDirtyAt + Math.max(l.debounceMillis(), l.maxWaitMillis()));
    }

    /** 저장할 때가 됐으면 저장한다. @return 저장했으면 true */
    public boolean pollSave(long now) {
        long due = dueAt();
        if (due < 0 || now < due) return false;
        return save();
    }

    /** 지금 바로 저장한다(바뀐 것이 없으면 쓰지 않는다). @return 썼으면 true */
    public boolean save() {
        Map<String, Object> snapshot;
        long gen;
        synchronized (this) {
            if (generation == savedGeneration) return false;
            if (file == null) {
                savedGeneration = generation;
                firstDirtyAt = -1;
                return false;
            }
            snapshot = new LinkedHashMap<>(map);
            gen = generation;
        }
        try {
            AtomicFiles.writeBytes(file, UidatFormat.encode(snapshot), sibling(".bak"));
        } catch (IOException e) {
            synchronized (this) {
                loadWarning = I18n.tr("better_uiux.script.storage.save_failed", file.getFileName(), e.getMessage());
            }
            return false;
        }
        synchronized (this) {
            savedGeneration = gen;
            if (generation == gen) firstDirtyAt = -1;
            else {
                firstDirtyAt = clock.getAsLong();                         // 저장하는 사이에 또 바뀌었다: 다시 예약
                onDirty.run();
            }
        }
        return true;
    }

    /** 한도를 넘은 쓰기가 있었는지(문서에 한 번 경고하는 데 쓴다). 읽으면 지워진다. */
    public synchronized boolean takeOverLimit() {
        boolean w = overLimitWarned;
        overLimitWarned = false;
        return w;
    }
}
