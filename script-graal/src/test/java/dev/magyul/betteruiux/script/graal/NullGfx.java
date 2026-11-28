package dev.magyul.betteruiux.script.graal;

import dev.magyul.betteruiux.api.UiGfx;
import java.lang.reflect.Proxy;

/** 아무것도 그리지 않는 그래픽(테스트에서 paint 를 불러 프레임을 돌리는 용도). */
final class NullGfx {
    private NullGfx() {}

    static UiGfx create() {
        return (UiGfx) Proxy.newProxyInstance(UiGfx.class.getClassLoader(), new Class<?>[] {UiGfx.class}, (p, m, a) -> {
            if (m.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(p, m, a);
            Class<?> r = m.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class || r == short.class || r == byte.class) return 0;
            if (r == long.class) return 0L;
            if (r == float.class) return 0f;
            if (r == double.class) return 0.0;
            if (r == char.class) return '\0';
            return null;
        });
    }
}
