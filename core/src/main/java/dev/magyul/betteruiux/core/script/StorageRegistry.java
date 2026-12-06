package dev.magyul.betteruiux.core.script;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * 프로세스 안의 스크립트 저장소들. 같은 파일은 인스턴스 하나를 나눠 쓴다(같은 팩의 문서가 여러 개 열려도 데이터가 하나).
 * 바뀐 저장소는 전용 데몬 스레드가 {@link ScriptStorage#dueAt()} 에 맞춰 저장한다.
 */
public final class StorageRegistry {
    /** 파일 이름. 팩 폴더에 놓일 때 이 이름(과 이 이름으로 시작하는 .bak/.tmp/.broken-*)은 팩 파일이 아니다. */
    public static final String FILE_NAME = "storage.uidat";

    private static final Map<Path, ScriptStorage> STORES = new HashMap<>();
    private static final Map<ScriptStorage, ScheduledFuture<?>> WAKES = new HashMap<>();
    private static volatile ScriptStorage.Limits localLimits = ScriptStorage.Limits.DEFAULT, globalLimits = ScriptStorage.Limits.DEFAULT;
    private static ScheduledExecutorService saver;

    private StorageRegistry() {}

    /** 이 이름이 저장소 파일(또는 그 백업/임시/깨진 파일)인지. 팩 감시·업로드·require 에서 뺄 때 쓴다. */
    public static boolean isStorageFile(String fileName) {
        if (fileName == null) return false;
        int slash = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        String n = fileName.substring(slash + 1);
        return n.startsWith(FILE_NAME) || n.endsWith(".uidat");
    }

    /** config 의 {@code [scripting.storage]} 값. 이미 열린 저장소에도 바로 적용된다. */
    public static synchronized void configure(ScriptStorage.Limits local, ScriptStorage.Limits global) {
        localLimits = local == null ? ScriptStorage.Limits.DEFAULT : local;
        globalLimits = global == null ? ScriptStorage.Limits.DEFAULT : global;
        for (Map.Entry<Path, ScriptStorage> e : STORES.entrySet()) e.getValue().setLimits(isGlobal(e.getKey()) ? globalLimits : localLimits);
    }

    private static final java.util.Set<Path> GLOBAL_FILES = new java.util.HashSet<>();

    private static boolean isGlobal(Path p) { return GLOBAL_FILES.contains(p); }

    /** 팩 저장소({@code storage}). */
    public static ScriptStorage local(Path file) { return open(file, false); }

    /** 전역 저장소({@code globalStorage}). */
    public static ScriptStorage global(Path file) { return open(file, true); }

    /** 월드 저장소({@code worldStorage}, F12a). 한도는 팩 저장소와 같다. */
    public static ScriptStorage world(Path file) { return open(file, false); }

    /** 고른 저장소를 지금 저장하고 잊는다(월드를 나갈 때: 다음에 같은 파일을 열면 디스크에서 다시 읽는다). */
    public static void close(Predicate<Path> which) {
        List<ScriptStorage> list = new ArrayList<>();
        synchronized (StorageRegistry.class) {
            var it = STORES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Path, ScriptStorage> e = it.next();
                if (!which.test(e.getKey())) continue;
                list.add(e.getValue());
                it.remove();
                GLOBAL_FILES.remove(e.getKey());
            }
        }
        for (ScriptStorage s : list) s.save();
    }

    private static synchronized ScriptStorage open(Path file, boolean global) {
        Path key = file.toAbsolutePath().normalize();
        if (global) GLOBAL_FILES.add(key);
        ScriptStorage s = STORES.get(key);
        if (s == null) {
            s = new ScriptStorage(key, global ? globalLimits : localLimits, System::currentTimeMillis);
            ScriptStorage store = s;
            s.setOnDirty(() -> schedule(store));
            STORES.put(key, s);
            if (s.dirtyNow()) schedule(s);                                 // .bak 에서 복구했다: 본 파일로 다시 쓴다
        }
        return s;
    }

    private static synchronized void schedule(ScriptStorage s) {
        long due = s.dueAt();
        if (due < 0) return;
        ScheduledFuture<?> old = WAKES.get(s);
        if (old != null && !old.isDone() && old.getDelay(TimeUnit.MILLISECONDS) <= due - System.currentTimeMillis()) return;
        if (old != null) old.cancel(false);
        if (saver == null) {
            saver = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "better-uiux-storage");
                t.setDaemon(true);
                return t;
            });
        }
        WAKES.put(s, saver.schedule(() -> wake(s), Math.max(0, due - System.currentTimeMillis()), TimeUnit.MILLISECONDS));
    }

    private static void wake(ScriptStorage s) {
        if (!s.pollSave(System.currentTimeMillis()) && s.dirtyNow()) schedule(s);
    }

    /** 고른 저장소를 지금 바로 저장한다(문서를 닫을 때, 서버를 떠날 때). */
    public static void flush(Predicate<Path> which) {
        List<ScriptStorage> list;
        synchronized (StorageRegistry.class) {
            list = new ArrayList<>();
            for (Map.Entry<Path, ScriptStorage> e : STORES.entrySet()) if (which.test(e.getKey())) list.add(e.getValue());
        }
        for (ScriptStorage s : list) s.save();
    }

    /** 모든 저장소를 지금 바로 저장한다(게임 종료). */
    public static void flushAll() { flush(p -> true); }

    /** 테스트용: 열린 저장소를 모두 저장하고 잊는다. */
    public static synchronized void resetForTests() {
        for (ScriptStorage s : STORES.values()) s.save();
        STORES.clear();
        GLOBAL_FILES.clear();
        WAKES.values().forEach(f -> f.cancel(false));
        WAKES.clear();
    }
}
