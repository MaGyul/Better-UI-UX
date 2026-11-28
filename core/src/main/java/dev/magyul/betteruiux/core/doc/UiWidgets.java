package dev.magyul.betteruiux.core.doc;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * 커스텀 위젯 태그 레지스트리. 내장 태그({@link TagSpecs#builtins()}: label, button, rich-text, item-slot, ...)와 이미 등록된 태그는
 * 다시 등록할 수 없다(모드끼리 같은 태그도). 백엔드가 그리는 내장 태그({@link #BACKEND_TAGS})는 {@link #registerBuiltins} 가 한 번만 붙인다.
 */
public final class UiWidgets {
    /** 백엔드가 그리는 내장 태그. 이 태그에는 {@link #registerBuiltins} 만 위젯을 붙인다. */
    public static final Set<String> BACKEND_TAGS = Set.of("rich-text", "mc-viewer", "mod-widgets", "item-slot", "item-grid", "player-model");

    private static final Map<String, Function<UiElement, UiWidget>> FACTORIES = new ConcurrentHashMap<>();
    /** 백엔드 태그를 이미 붙였는지. 붙인 뒤에는 그 길이 닫힌다. */
    private static final AtomicBoolean BUILTINS_DONE = new AtomicBoolean();

    private UiWidgets() {}

    /** @throws IllegalArgumentException 태그가 내장 태그와 같거나, 이미 등록됐거나, 형식이 올바르지 않을 때 */
    public static void register(String tag, Function<UiElement, UiWidget> factory) {
        if (tag == null || !tag.matches("[a-z][a-z0-9-]*") || TagSpecs.isBuiltin(tag)) {
            throw new IllegalArgumentException("사용할 수 없는 위젯 태그: " + tag);
        }
        if (FACTORIES.putIfAbsent(tag, factory) != null) throw new IllegalArgumentException("이미 등록된 위젯 태그: " + tag);
    }

    /**
     * Better UI/UX 백엔드 전용(UiApi.init 이 한 번 부른다): 백엔드가 그리는 내장 태그({@link #BACKEND_TAGS})의 위젯을 한꺼번에 붙인다.
     * 모드는 {@link #register} 를 쓴다. 한 번 부르면 이 길은 닫히고, 붙인 태그는 바꾸거나 지울 수 없다.
     * {@link #register} 는 이 태그들을 거절하므로 모드가 먼저 태그를 차지해 둘 수도 없다.
     *
     * @throws IllegalArgumentException {@link #BACKEND_TAGS} 밖의 태그가 있을 때(아무것도 붙이지 않는다)
     * @throws IllegalStateException 이미 불렀을 때
     */
    public static void registerBuiltins(Map<String, Function<UiElement, UiWidget>> factories) {
        for (String tag : factories.keySet()) {
            if (!BACKEND_TAGS.contains(tag)) throw new IllegalArgumentException("백엔드 내장 태그가 아님: " + tag);
            if (factories.get(tag) == null) throw new IllegalArgumentException("위젯 팩토리가 없음: " + tag);
        }
        if (!BUILTINS_DONE.compareAndSet(false, true)) throw new IllegalStateException("백엔드 내장 위젯은 이미 붙였습니다");
        FACTORIES.putAll(factories);
    }

    /**
     * {@link #register(String, Function)} 와 같고, 태그가 받는 속성의 설명도 함께 등록한다. 작성 검사가 이 태그의 모르는 속성·잘못된 값을 알려 준다.
     * 설명 없이 등록한 태그는 속성을 검사하지 않는다.
     */
    public static void register(String tag, Function<UiElement, UiWidget> factory, TagSpec spec) {
        if (spec != null && !spec.tag().equals(tag)) throw new IllegalArgumentException("TagSpec tag mismatch: " + spec.tag() + " != " + tag);
        register(tag, factory);   // 내장·이미 있는 태그면 여기서 거부되어 남의 설명을 건드리지 않는다
        if (spec != null) TagSpecs.register(spec);
    }

    /**
     * 등록한 태그를 지운다. 등록할 때 넘긴 그 {@code factory} 객체를 넘겨야 지워진다(다른 모드의 태그를 지우고 차지할 수 없다).
     * 내장 태그는 지우지 않는다.
     *
     * @return 지웠으면 true
     */
    public static boolean unregister(String tag, Function<UiElement, UiWidget> factory) {
        if (tag == null || factory == null || TagSpecs.isBuiltin(tag)) return false;
        if (!FACTORIES.remove(tag, factory)) return false;
        TagSpecs.unregister(tag);
        return true;
    }

    /** 테스트 정리용: 백엔드 태그의 위젯을 지우고 {@link #registerBuiltins} 를 다시 열어 둔다. */
    static void resetBuiltinsForTest() {
        BACKEND_TAGS.forEach(FACTORIES::remove);
        BUILTINS_DONE.set(false);
    }

    static boolean has(String tag) { return FACTORIES.containsKey(tag); }

    static java.util.Set<String> tags() { return java.util.Set.copyOf(FACTORIES.keySet()); }

    /** 노드에 붙은 위젯을 돌려주고, 없으면 만들어 붙인다. 등록되지 않은 태그면 null. */
    static UiWidget instance(UiElement element) {
        Function<UiElement, UiWidget> f = FACTORIES.get(element.tag());
        if (f == null) return null;
        Object existing = element.node().userData();
        if (existing instanceof UiWidget w) return w;
        UiWidget w = f.apply(element);
        element.node().setUserData(w);
        return w;
    }
}
