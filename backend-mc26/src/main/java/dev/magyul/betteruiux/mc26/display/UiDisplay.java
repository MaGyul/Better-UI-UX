package dev.magyul.betteruiux.mc26.display;

import dev.magyul.betteruiux.core.doc.UiDocument;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 월드에 놓인 UI 하나({@code UiApi.displays().show(...)}). 충돌하지 않고 누를 수 없다. {@link #close()} 하거나, 월드를 나가거나, 따라가던 엔티티가 없어지면 닫힌다.
 * 렌더 스레드에서만 쓴다.
 */
public final class UiDisplay implements AutoCloseable {
    final UiDisplaySpec spec;
    final UiSurface surface;
    /** 서버가 UI 를 붙인 Display 엔티티(F13d). 자리와 모양을 모두 이 엔티티에서 읽는다. 모드가 놓은 것이면 null. */
    final Display carrier;
    /** 놓을 때의 접속. 접속이 바뀌면 닫힌다. */
    final Object connection;
    private ResourceKey<Level> dimension;
    /** 자리. 엔티티를 따라가면 엔티티에서 떨어진 만큼. */
    private Vec3 pos;
    private Entity entity;
    private float yaw, pitch;
    /** 스크립트 스레드도 읽는다({@code uiux:display} 의 {@code closed}). */
    volatile boolean open = true;

    UiDisplay(UiDisplaySpec spec, Display carrier, UiSurface surface, Object connection) {
        this.carrier = carrier;
        this.spec = spec;
        this.surface = surface;
        this.connection = connection;
        this.dimension = spec.dimension;
        this.pos = spec.pos;
        this.entity = spec.entity;
        this.yaw = spec.yaw;
        this.pitch = spec.pitch;
    }

    /** 화면 id. */
    public String screen() { return spec.screen; }

    public boolean isOpen() { return open; }

    /** 같은 차원의 다른 자리로 옮긴다. 엔티티를 따라가고 있었으면 그 차원에 멈춰 선다. */
    public void move(Vec3 pos, float yaw, float pitch) { move(dimension(), pos, yaw, pitch); }

    public void move(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch) {
        this.dimension = Objects.requireNonNull(dimension, "dimension");
        this.pos = Objects.requireNonNull(pos, "pos");
        this.entity = null;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    /** 지금 자리(사각형의 아래 가운데). */
    public Vec3 position() { return position(1); }

    Vec3 position(float partialTick) { return entity == null ? pos : entity.getPosition(partialTick).add(pos); }

    Entity entity() { return entity; }

    float yaw() { return yaw; }

    float pitch() { return pitch; }

    ResourceKey<Level> dimension() { return entity != null ? entity.level().dimension() : dimension; }

    boolean in(Level level) { return entity != null ? entity.level() == level : level.dimension().equals(dimension); }

    /** 따라가던 엔티티가 없어졌거나 접속이 바뀌었는가. */
    boolean gone(Minecraft mc) {
        return mc.level == null || mc.getConnection() != connection || entity != null && (entity.isRemoved() || entity.level() != mc.level);
    }

    /**
     * 지금 보이는 문서. 읽지 못했으면 null 이다. 같은 화면의 표시물과 함께 쓰고 핫리로드하면 다른 것으로 바뀌므로 간직하지 않는다.
     * 이 표시물만의 값은 {@link UiDisplaySpec#bind} 로 준다.
     */
    public UiDocument document() { return surface.document(); }

    @Override
    public void close() { DisplayManager.close(this); }
}
