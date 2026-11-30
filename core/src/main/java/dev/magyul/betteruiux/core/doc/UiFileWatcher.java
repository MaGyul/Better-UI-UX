package dev.magyul.betteruiux.core.doc;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.HashMap;
import java.util.Map;

/**
 * UI 폴더의 파일 변경 감시(핫리로드). 감시 스레드는 "변경 있음" 표시만 하고, 실제 리로드는 호출한 쪽(렌더 스레드)이
 * {@link #pollChanged}로 확인해서 수행한다. 에디터가 저장 중 여러 이벤트를 연달아 내므로 조용해질 때까지 기다린다(디바운스).
 */
public final class UiFileWatcher implements AutoCloseable {
    private final WatchService service;
    private final Thread thread;
    private volatile boolean dirty;
    private volatile long lastEventNanos;

    /** 하위 폴더까지 감시할 때의 깊이/폴더 수 상한(팩 하나를 감시하는 데는 충분하다). */
    private static final int MAX_DEPTH = 8, MAX_DIRS = 256;
    /** 감시 중인 폴더(하위 폴더 감시에서 새로 생긴 폴더를 등록할 때 쓴다). 감시 스레드와 생성자만 만진다. */
    private final Map<WatchKey, Path> dirs = new HashMap<>();
    /** 하위 폴더까지 보는 폴더(그 안에 새로 생긴 폴더도 등록한다). */
    private final java.util.Set<WatchKey> recursiveKeys = new java.util.HashSet<>();

    /** @param roots 감시할 폴더 → 하위 폴더까지 보는가 */
    private UiFileWatcher(Map<Path, Boolean> roots) throws IOException {
        this.service = FileSystems.getDefault().newWatchService();
        try {
            for (Map.Entry<Path, Boolean> r : roots.entrySet()) {
                if (r.getValue()) registerTree(r.getKey());
                else register(r.getKey(), false);
            }
        } catch (IOException | RuntimeException e) {
            service.close();
            throw e instanceof IOException io ? io : new IOException(e);
        }
        this.thread = new Thread(this::run, "better-uiux-file-watcher");
        this.thread.setDaemon(true);
        this.thread.start();
    }

    private void register(Path dir, boolean recursive) throws IOException {
        if (dirs.size() >= MAX_DIRS) return;
        WatchKey key = dir.register(service, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY,
                StandardWatchEventKinds.ENTRY_DELETE);
        dirs.put(key, dir);
        if (recursive) recursiveKeys.add(key);
    }

    private void registerTree(Path dir) throws IOException {
        try (var s = Files.walk(dir, MAX_DEPTH)) {
            for (Path p : (Iterable<Path>) s.filter(Files::isDirectory)::iterator) register(p, true);
        }
    }

    /** 폴더가 없으면 만든다. */
    public static UiFileWatcher start(Path dir) throws IOException { return start(dir, false); }

    /** @param recursive 하위 폴더까지 감시한다(UI 팩: 화면/스타일/스크립트가 폴더로 나뉘어 있다) */
    public static UiFileWatcher start(Path dir, boolean recursive) throws IOException {
        Files.createDirectories(dir);
        return new UiFileWatcher(Map.of(dir, recursive));
    }

    /**
     * 여러 폴더를 한 감시기로 본다(문서가 다른 팩·의존 팩의 파일을 include 했을 때, 8.3-9). 첫 폴더는 없으면 만들고, 나머지는 있는 것만 본다.
     *
     * @param roots 폴더 → 하위 폴더까지 보는가(순서대로)
     */
    public static UiFileWatcher start(Map<Path, Boolean> roots) throws IOException {
        Map<Path, Boolean> ok = new java.util.LinkedHashMap<>();
        boolean first = true;
        for (Map.Entry<Path, Boolean> r : roots.entrySet()) {
            if (first) Files.createDirectories(r.getKey());
            first = false;
            if (Files.isDirectory(r.getKey())) ok.put(r.getKey(), r.getValue());
        }
        return new UiFileWatcher(ok);
    }

    /**
     * 문서를 다시 읽어야 하는 폴더: 문서가 있는 소스의 폴더 다음에 문서를 읽으며 파일을 읽은 다른 소스(include·컴포넌트·스타일시트의 다른 팩)의 폴더.
     * zip/jar 안의 팩처럼 감시할 수 없는 소스는 빠진다.
     */
    public static Map<Path, Boolean> rootsOf(dev.magyul.betteruiux.core.doc.source.UiLocation loc, UiDocument doc) {
        Map<Path, Boolean> roots = new java.util.LinkedHashMap<>();
        loc.source().watchRoot().ifPresent(p -> roots.put(p, loc.source().watchRecursive()));
        if (doc != null) {
            for (dev.magyul.betteruiux.core.doc.source.UiSource s : doc.readSources()) {
                s.watchRoot().ifPresent(p -> roots.putIfAbsent(p, s.watchRecursive()));
            }
        }
        return roots;
    }

    private void run() {
        try {
            while (true) {
                WatchKey key = service.take();
                for (WatchEvent<?> ev : key.pollEvents()) {
                    if (ev.kind() == StandardWatchEventKinds.OVERFLOW || relevant(ev.context()) || newFolder(key, ev)) {
                        lastEventNanos = System.nanoTime();
                        dirty = true;
                    }
                }
                if (!key.reset()) {
                    dirs.remove(key);
                    recursiveKeys.remove(key);
                    if (dirs.isEmpty()) break;                         // 하위 폴더 하나가 지워진 것은 감시를 끝낼 이유가 아니다
                }
            }
        } catch (InterruptedException | ClosedWatchServiceException ignored) {
            // 종료
        }
    }

    /** 하위 폴더 감시: 새로 생긴 폴더도 등록한다(그 안에 이미 파일이 있을 수 있으니 변경으로 친다). */
    private boolean newFolder(WatchKey key, WatchEvent<?> ev) {
        if (!recursiveKeys.contains(key) || ev.kind() != StandardWatchEventKinds.ENTRY_CREATE || !(ev.context() instanceof Path name)) return false;
        Path parent = dirs.get(key);
        if (parent == null) return false;
        Path created = parent.resolve(name);
        if (!Files.isDirectory(created)) return false;
        try {
            registerTree(created);
        } catch (IOException | RuntimeException ignored) {
            // 등록하지 못한 폴더는 감시하지 않을 뿐이다
        }
        return true;
    }

    private static boolean relevant(Object ctx) {
        if (!(ctx instanceof Path p)) return true;
        String n = p.getFileName().toString().toLowerCase();
        if (dev.magyul.betteruiux.core.script.StorageRegistry.isStorageFile(n)) return false;   // 스크립트 저장소(storage.uidat)는 팩 파일이 아니다
        return n.endsWith(".uiml") || n.endsWith(".uicss") || n.endsWith(".uijs") || n.endsWith(".json")   // json: manifest, lang/<언어>.json
                || n.endsWith(".js") || n.endsWith(".cjs");                                               // require() 모듈
    }

    /**
     * 마지막 변경 이후 {@code quietMillis} 동안 추가 변경이 없으면 true 를 한 번 반환하고 표시를 지운다.
     */
    public boolean pollChanged(long quietMillis) {
        if (!dirty) return false;
        if ((System.nanoTime() - lastEventNanos) / 1_000_000 < quietMillis) return false;
        dirty = false;
        return true;
    }

    @Override
    public void close() {
        try {
            service.close();
        } catch (IOException ignored) {
            // 이미 닫힘
        }
        thread.interrupt();
    }
}
