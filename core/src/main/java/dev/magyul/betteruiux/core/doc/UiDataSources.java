package dev.magyul.betteruiux.core.doc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * 읽기 전용 데이터 소스 레지스트리: 문서 어디서나 {@code {player.health}} 처럼 쓸 수 있는 값들.
 * 내장 이름({@link #BUILTIN_NAMES}, {@code server.*})과 이미 등록된 이름은 다시 등록할 수 없다(모드끼리 같은 이름도).
 * 문서가 열린 뒤에 등록한 소스도 열려 있는 문서(HUD 포함)에 붙는다.
 */
public final class UiDataSources {
    /** 백엔드가 붙이는 내장 소스 이름. 이 이름에는 {@link #registerBuiltins} 만 소스를 붙인다. */
    public static final Set<String> BUILTIN_NAMES = Set.of("fps",
            "player.health", "player.maxHealth", "player.food", "player.saturation", "player.air", "player.maxAir", "player.armor",
            "player.xpLevel", "player.xpProgress", "player.slot", "player.x", "player.y", "player.z", "player.yaw", "player.pitch",
            "player.name", "player.gamemode", "world.time", "world.day", "world.dimension");

    private static final Map<String, Supplier<?>> SOURCES = new ConcurrentHashMap<>();
    /** 소스를 붙인 문서들. 닫힌 문서는 GC 가 치운다. */
    private static final Map<UiDocument, Boolean> DOCS = Collections.synchronizedMap(new WeakHashMap<>());
    /** 백엔드 내장 소스를 이미 붙였는지. 붙인 뒤에는 그 길이 닫힌다. */
    private static final AtomicBoolean BUILTINS_DONE = new AtomicBoolean();
    /** 문서를 만지는 스레드(렌더 스레드)로 넘기는 곳. 백엔드가 정한다. */
    private static volatile Executor documentThread = Runnable::run;

    private UiDataSources() {}

    private static void checkName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_.\\-]+")) throw new IllegalArgumentException("데이터 소스 이름이 올바르지 않습니다: " + name);
    }

    /**
     * 모드의 소스를 등록한다. 이미 열린 문서에도 붙는다(그 문서에 같은 이름의 바인딩이 이미 있으면 그대로 둔다).
     *
     * @throws IllegalArgumentException 이름이 {@code [A-Za-z0-9_.-]} 가 아니거나, 내장 이름({@code player.health}, {@code server.*} 등)이거나, 이미 등록됐을 때
     */
    public static void register(String name, Supplier<?> value) {
        checkName(name);
        if (BUILTIN_NAMES.contains(name) || name.startsWith("server.")) throw new IllegalArgumentException("내장 데이터 소스 이름은 쓸 수 없습니다: " + name);
        if (value == null) throw new IllegalArgumentException("데이터 소스 값이 없음: " + name);
        Supplier<?> safe = safe(value);
        if (SOURCES.putIfAbsent(name, safe) != null) throw new IllegalArgumentException("이미 등록된 데이터 소스: " + name);
        documentThread.execute(() -> {                                 // 2.5: 늦게 등록한 소스도 열린 문서에서 보인다
            for (UiDocument doc : openDocuments()) doc.bindIfAbsent(name, safe);
        });
    }

    /**
     * Better UI/UX 백엔드 전용(UiApi.init 이 한 번 부른다): 내장 소스({@link #BUILTIN_NAMES})를 한꺼번에 붙인다.
     * 모드는 {@link #register} 를 쓴다. 한 번 부르면 이 길은 닫힌다.
     *
     * @throws IllegalArgumentException {@link #BUILTIN_NAMES} 밖의 이름이 있을 때(아무것도 붙이지 않는다)
     * @throws IllegalStateException 이미 불렀을 때
     */
    public static void registerBuiltins(Map<String, Supplier<?>> sources) {
        for (Map.Entry<String, Supplier<?>> e : sources.entrySet()) {
            if (!BUILTIN_NAMES.contains(e.getKey())) throw new IllegalArgumentException("내장 데이터 소스가 아님: " + e.getKey());
            if (e.getValue() == null) throw new IllegalArgumentException("데이터 소스 값이 없음: " + e.getKey());
        }
        if (!BUILTINS_DONE.compareAndSet(false, true)) throw new IllegalStateException("내장 데이터 소스는 이미 붙였습니다");
        sources.forEach((name, value) -> SOURCES.put(name, safe(value)));
    }

    /** 백엔드 전용: 늦게 등록한 소스를 열린 문서에 붙일 때 쓸 스레드(렌더 스레드). */
    public static void setDocumentThread(Executor executor) { documentThread = executor == null ? Runnable::run : executor; }

    /** 모든 데이터 소스를 문서의 바인딩으로 등록하고, 나중에 등록되는 소스도 받게 기억한다(값은 문서가 그려질 때마다 읽는다). */
    public static void bindTo(UiDocument doc) {
        DOCS.put(doc, Boolean.TRUE);
        SOURCES.forEach(doc::bind);
    }

    private static List<UiDocument> openDocuments() {
        synchronized (DOCS) {
            return new ArrayList<>(DOCS.keySet());
        }
    }

    /** 값을 읽다 난 예외는 빈 값으로 보인다. */
    private static Supplier<Object> safe(Supplier<?> value) {
        return () -> {
            try {
                return value.get();
            } catch (RuntimeException e) {
                return "";
            }
        };
    }

    /** 테스트 정리용: 모드 소스 하나를 지운다. */
    static void unregisterForTest(String name) { SOURCES.remove(name); }
}
