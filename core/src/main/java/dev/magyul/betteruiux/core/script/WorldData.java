package dev.magyul.betteruiux.core.script;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

/**
 * 월드 저장소의 Java 쪽(F12a, D42). 문서의 것은 {@code UiDocument.worldData()}(스크립트 {@code worldStorage} 와 같은 파일), 모드의 것은
 * {@code UiApi.worldData(modId)}. 값은 스크립트 저장소처럼 원시값만: {@link String}, {@link Number}(double 로), {@link Boolean},
 * {@link BigInteger}, 그리고 null. Java 가 바꾸면 그 저장소를 쓰는 스크립트에 {@code storage} 이벤트가 간다.
 * 월드를 나가면 이 객체는 낡는다: 다시 얻어서 쓴다.
 */
public final class WorldData {
    /** Java 가 바꾼 변경의 출처(스크립트 런타임의 것과 달라 스크립트가 이벤트를 받는다). */
    private static final Object JAVA = new Object();

    private final ScriptStorage store;

    public WorldData(ScriptStorage store) { this.store = Objects.requireNonNull(store); }

    /** 값(없거나 null·undefined 면 null). 숫자는 {@link Double}, 큰 정수는 {@link BigInteger}. */
    public Object get(String key) {
        Object v = store.get(key);
        return v == ScriptStorage.NULL || v == ScriptStorage.UNDEFINED ? null : v;
    }

    public String getString(String key, String fallback) { return get(key) instanceof String s ? s : fallback; }

    public double getNumber(String key, double fallback) { return get(key) instanceof Double d ? d : fallback; }

    public boolean getBoolean(String key, boolean fallback) { return get(key) instanceof Boolean b ? b : fallback; }

    public boolean has(String key) { return store.has(key); }

    /**
     * 값을 쓴다. null 은 지운다.
     *
     * @throws IllegalArgumentException 원시값이 아니거나 한도(크기·개수·키 길이)를 넘으면
     */
    public void set(String key, Object value) {
        if (value == null) {
            remove(key);
            return;
        }
        Object v;
        if (value instanceof String || value instanceof Boolean || value instanceof BigInteger) v = value;
        else if (value instanceof Number n) v = n.doubleValue();
        else throw new IllegalArgumentException("not a primitive: " + value.getClass().getName());
        try {
            store.set(key, v, JAVA);
        } catch (RuntimeException e) {
            throw e instanceof IllegalArgumentException iae ? iae : new IllegalArgumentException(e.getMessage(), e);
        }
    }

    public void remove(String key) { store.remove(key, JAVA); }

    public void clear() { store.clear(JAVA); }

    public List<String> keys() { return store.keys(); }

    public int size() { return store.size(); }
}
