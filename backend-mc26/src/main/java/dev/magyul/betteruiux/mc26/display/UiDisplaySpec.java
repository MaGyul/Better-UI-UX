package dev.magyul.betteruiux.mc26.display;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 월드에 놓을 UI 하나의 내용과 자리. 바뀌지 않는 값이라 메서드마다 새 것을 돌려준다.
 * <pre>{@code
 * UiDisplay d = UiApi.displays().show(UiDisplaySpec.of("mymod:shop/sign")
 *         .size(160, 90)                                   // GUI px. 40px 가 1블록
 *         .at(level.dimension(), pos, yaw, pitch)          // 또는 .follow(entity, offset)
 *         .billboard(Display.BillboardConstraints.VERTICAL)
 *         .viewRange(48)
 *         .bind("price", () -> price));
 * }</pre>
 */
public final class UiDisplaySpec {
    /** 폭과 높이의 상한(GUI px). */
    public static final int MAX_SIZE = 1024;

    final String screen;
    int width = 160, height = 90;
    ResourceKey<Level> dimension;
    Vec3 pos;
    Entity entity;
    float yaw, pitch;
    Display.BillboardConstraints billboard = Display.BillboardConstraints.FIXED;
    double viewRange = 64;
    boolean fullBright;
    Map<String, Object> params = Map.of();
    Map<String, Supplier<?>> bindings = Map.of();

    private UiDisplaySpec(String screen) { this.screen = screen; }

    /** @param screen 화면 id. {@code UiApi.open} 과 같다. 서버가 보낸 팩의 화면은 쓸 수 없다 */
    public static UiDisplaySpec of(String screen) { return new UiDisplaySpec(Objects.requireNonNull(screen, "screen")); }

    private UiDisplaySpec copy() {
        UiDisplaySpec s = new UiDisplaySpec(screen);
        s.width = width;
        s.height = height;
        s.dimension = dimension;
        s.pos = pos;
        s.entity = entity;
        s.yaw = yaw;
        s.pitch = pitch;
        s.billboard = billboard;
        s.viewRange = viewRange;
        s.fullBright = fullBright;
        s.params = params;
        s.bindings = bindings;
        return s;
    }

    /** 문서를 배치할 크기(GUI px, 기본 160x90). 월드에서는 40px 가 1블록이다. */
    public UiDisplaySpec size(int width, int height) {
        if (width < 1 || height < 1 || width > MAX_SIZE || height > MAX_SIZE) throw new IllegalArgumentException("display size must be 1.." + MAX_SIZE + ": " + width + "x" + height);
        UiDisplaySpec s = copy();
        s.width = width;
        s.height = height;
        return s;
    }

    /**
     * 정해진 자리에 둔다. {@code pos} 는 사각형의 아래 가운데다({@code text_display} 와 같다).
     *
     * @param yaw 바라보는 쪽(도). 0 이면 남쪽(+z)에서 읽힌다
     * @param pitch 위아래(도)
     */
    public UiDisplaySpec at(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch) {
        UiDisplaySpec s = copy();
        s.dimension = Objects.requireNonNull(dimension, "dimension");
        s.pos = Objects.requireNonNull(pos, "pos");
        s.entity = null;
        s.yaw = yaw;
        s.pitch = pitch;
        return s;
    }

    /** 엔티티를 따라다닌다. {@code offset} 은 월드 축 기준이고 방향은 따라 돌지 않는다. 엔티티가 없어지면 닫힌다. */
    public UiDisplaySpec follow(Entity entity, Vec3 offset) {
        UiDisplaySpec s = copy();
        s.entity = Objects.requireNonNull(entity, "entity");
        s.pos = Objects.requireNonNull(offset, "offset");
        s.dimension = null;
        return s;
    }

    /** 방향만 정한다({@link #follow} 와 함께). */
    public UiDisplaySpec facing(float yaw, float pitch) {
        UiDisplaySpec s = copy();
        s.yaw = yaw;
        s.pitch = pitch;
        return s;
    }

    /** 카메라 쪽으로 도는 방식(기본 {@code FIXED}: 돌지 않는다). */
    public UiDisplaySpec billboard(Display.BillboardConstraints billboard) {
        UiDisplaySpec s = copy();
        s.billboard = Objects.requireNonNull(billboard, "billboard");
        return s;
    }

    /** 이보다 멀면 보이지 않는다(블록, 기본 64). */
    public UiDisplaySpec viewRange(double blocks) {
        if (!(blocks > 0)) throw new IllegalArgumentException("view range must be positive: " + blocks);
        UiDisplaySpec s = copy();
        s.viewRange = blocks;
        return s;
    }

    /** 어두운 곳에서도 밝게(기본은 그 자리의 밝기를 따른다). */
    public UiDisplaySpec fullBright(boolean on) {
        UiDisplaySpec s = copy();
        s.fullBright = on;
        return s;
    }

    /** 화면에 넘기는 값: 문서에서 {@code {params.키}}, 스크립트에서 {@code require('uiux:screen').params}. 화면·크기·이 값이 같은 표시물끼리 문서 하나를 나눠 쓴다. */
    public UiDisplaySpec params(Map<String, Object> params) {
        UiDisplaySpec s = copy();
        s.params = Collections.unmodifiableMap(new LinkedHashMap<>(params));
        return s;
    }

    /** 이 표시물만의 값({@code {name}}). 하나라도 있으면 문서를 다른 표시물과 나눠 쓰지 않는다. 핫리로드 뒤에도 이어진다. */
    public UiDisplaySpec bind(String name, Supplier<?> value) {
        UiDisplaySpec s = copy();
        Map<String, Supplier<?>> m = new LinkedHashMap<>(bindings);
        m.put(Objects.requireNonNull(name, "name"), Objects.requireNonNull(value, "value"));
        s.bindings = Collections.unmodifiableMap(m);
        return s;
    }
}
