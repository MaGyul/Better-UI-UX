package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.doc.source.UiLocation;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 에디터에서 새로 만든 화면의 "아직 파일이 아닌" 원문. File &gt; 새 화면은 파일을 바로 만들지 않고 여기에 틀을 두며,
 * 처음 저장할 때 비로소 파일이 생긴다(변경 없이 닫거나 다른 화면으로 가면 아무 파일도 남지 않는다).
 */
public final class NewDocs {
    private static final Map<String, String> PENDING = new ConcurrentHashMap<>();

    private NewDocs() {}

    public static void put(UiLocation loc, String text) { PENDING.put(loc.key(), text); }

    /** 저장 전인 새 화면의 원문(없으면 null). */
    public static String get(UiLocation loc) { return PENDING.get(loc.key()); }

    public static boolean has(UiLocation loc) { return PENDING.containsKey(loc.key()); }

    public static void remove(UiLocation loc) { PENDING.remove(loc.key()); }
}
