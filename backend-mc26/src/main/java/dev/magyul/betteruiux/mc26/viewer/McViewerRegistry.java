package dev.magyul.betteruiux.mc26.viewer;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.mcv.McvHost;
import java.util.Map;
import java.util.WeakHashMap;

/** 문서 → 그 문서의 스크립트가 만든 가상 월드들({@link McvHost}). {@code <mc-viewer>} 위젯이 자기 문서의 월드를 찾는 데 쓴다. */
public final class McViewerRegistry {
    /** 문서의 월드들과, 월드가 틱을 진행할 때 스크립트의 onTick 으로 알려 주는 쪽. */
    record Entry(McvHost host, ScriptEvents events) { }

    /** 위젯이 스크립트로 보내는 신호들. */
    public interface ScriptEvents {
        void tick(int world, long tick);

        void call(String fn, java.util.Map<String, Object> event);

        /** 자주 오는 신호(포인터 이동, 휠): 스크립트가 아직 앞의 것을 처리하지 못했으면 쌓지 않고 최신 것으로 바꾼다({@code sumKeys} 는 더해서 넘긴다). */
        default void callLatest(String fn, java.util.Map<String, Object> event, String... sumKeys) { call(fn, event); }
    }

    private static final Map<UiDocument, Entry> HOSTS = new WeakHashMap<>();

    private McViewerRegistry() {}

    public static synchronized void put(UiDocument doc, McvHost host, ScriptEvents events) {
        HOSTS.put(doc, new Entry(host, events));
    }

    public static synchronized void remove(UiDocument doc) { HOSTS.remove(doc); }

    static synchronized McvHost get(UiDocument doc) {
        Entry e = HOSTS.get(doc);
        return e == null ? null : e.host();
    }

    static synchronized ScriptEvents events(UiDocument doc) {
        Entry e = HOSTS.get(doc);
        return e == null ? null : e.events();
    }
}
