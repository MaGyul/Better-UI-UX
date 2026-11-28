package dev.magyul.betteruiux.core.render;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 셰이더 변형 파이프라인을 지울 때 NeoForge 파이프라인 수정자 변환 캐시(수정자마다 원본 → 결과)에서 함께 지울 것을 찾는다. 게임 클래스를 모르는 순수 로직이라
 * 단위 테스트로 확인한다(backend-mc26 {@code PipelineLru} 가 쓴다). 파이프라인은 같은 객체인지로만 비교한다.
 * <p>
 * 수정자는 받은 파이프라인을 그대로 돌려주거나(통과), 새 수정본을 만들거나({@code <위치>/transform/<수정자>} 이름), 이미 있는 다른 파이프라인(바닐라 등, 공유)을
 * 돌려줄 수 있다. 지우는 것은 원본과 그 <b>새 수정본</b>(수정본의 수정본까지)뿐이다: 공유 파이프라인은 다른 곳이 쓰므로 그 컴파일된 것을 닫으면 다음 그리기에서
 * 렌더 스레드가 다시 컴파일하며 멈춘다.
 */
public final class PipelineTransforms {
    private final String namespace;
    private final Function<Object, String> location;

    /**
     * @param namespace 이 모드의 이름공간(이 이름공간의 결과는 이름이 원본에서 나오지 않아도 새 수정본으로 볼 수 있다)
     * @param location  파이프라인의 위치 {@code 이름공간:경로}(모르면 null)
     */
    public PipelineTransforms(String namespace, Function<Object, String> location) {
        this.namespace = namespace;
        this.location = location;
    }

    /** {@code k} 가 {@code p} 이거나 {@code p} 에서 나온 수정본(같은 위치 또는 {@code <위치>/...})인가. */
    public boolean derives(Object k, Object p) {
        if (k == p) return true;
        if (k == null || p == null) return false;
        String a = location.apply(k), b = location.apply(p);
        return a != null && b != null && (a.equals(b) || a.startsWith(b + "/"));
    }

    /** 이 모드의 파이프라인인가(위치의 이름공간). */
    public boolean ours(Object k) {
        String a = k == null ? null : location.apply(k);
        return a != null && a.startsWith(namespace + ":");
    }

    /**
     * 변환 캐시 {@code maps}(수정자마다 원본 → 결과)에서 {@code p} 와 그 새 수정본을 원본으로 하는 항목을 모두 빼고, {@code p} 와 찾은 새 수정본(같은 객체 비교 집합)을 돌려준다.
     * 결과는 그 항목의 원본에서 이름이 나왔거나({@link #derives}) 이 모드의 이름공간이고, 다른 데서 쓰지 않을 때만 새 수정본이다:
     * 지우지 않는 다른 항목의 결과이면 공유이고, 이름이 원본에서 나오지 않았는데 같은 수정자의 원본이기도 하면 바로 그리는 기존 파이프라인이다.
     * 원본을 그대로 돌려주는 항목과 공유 결과를 돌려주는 항목도 빠지지만 그 결과는 돌려주지 않는다.
     */
    public Set<Object> drop(Collection<?> maps, Object p) {
        Set<Object> found = Collections.newSetFromMap(new IdentityHashMap<>());
        found.add(p);
        if (maps == null) return found;
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Object inner : maps) {
                if (!(inner instanceof Map<?, ?> m)) continue;
                for (Map.Entry<?, ?> en : m.entrySet()) {
                    Object k = en.getKey(), v = en.getValue();
                    if (!dropped(k, p, found) || v == null || v == k || found.contains(v)) continue;
                    if (fresh(maps, m, k, v, p, found)) grew |= found.add(v);
                }
            }
        }
        for (Object inner : maps) {
            if (!(inner instanceof Map<?, ?> m)) continue;
            for (Iterator<? extends Map.Entry<?, ?>> it = m.entrySet().iterator(); it.hasNext(); ) {
                if (dropped(it.next().getKey(), p, found)) it.remove();
            }
        }
        return found;
    }

    /** 원본이 {@code k} 인 항목을 지우는가. */
    private boolean dropped(Object k, Object p, Set<Object> found) {
        return found.contains(k) || derives(k, p);
    }

    /** 수정자 캐시 {@code own} 의 항목 {@code k → v} 의 결과가 그 항목만 쓰는 새 수정본인가. */
    private boolean fresh(Collection<?> maps, Map<?, ?> own, Object k, Object v, Object p, Set<Object> found) {
        boolean named = derives(v, k);
        if (!named && !ours(v)) return false;               // 다른 이름공간의 기존 파이프라인(바닐라 등)
        if (!named && containsKey(own, v)) return false;    // 같은 수정자로 바로 그린 적이 있는 기존 파이프라인
        for (Object inner : maps) {
            if (!(inner instanceof Map<?, ?> m)) continue;
            for (Map.Entry<?, ?> en : m.entrySet()) {
                if (en.getValue() == v && !dropped(en.getKey(), p, found)) return false;   // 남는 항목도 쓴다: 공유
            }
        }
        return true;
    }

    private static boolean containsKey(Map<?, ?> m, Object v) {
        for (Object k : m.keySet()) if (k == v) return true;
        return false;
    }

    /**
     * 셰이더 변형을 지우며 바꿔 써도 되는가: 게임 캐시를 읽을 수 있고, 수정자가 있는 로더(NeoForge)이면 그 변환 캐시도 읽을 수 있다.
     * 수정본은 이름을 마음대로 지을 수 있어 변환 캐시 없이는 찾지 못하므로 쌓이지 않게 처음부터 멈춘다.
     */
    public static boolean recyclable(boolean gameCache, boolean modifiers, boolean transforms) {
        return gameCache && (!modifiers || transforms);
    }
}
