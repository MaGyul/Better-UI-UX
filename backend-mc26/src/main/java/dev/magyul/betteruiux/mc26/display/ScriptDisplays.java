package dev.magyul.betteruiux.mc26.display;

import dev.magyul.betteruiux.core.display.DisplayOptions;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 스크립트 문서 하나가 놓은 표시물들(F13c, {@code uiux:display}). 그 문서가 닫히면 모두 닫힌다.
 * 메서드는 스크립트 스레드에서 부른다. 잘못된 것은 그 자리에서 알리고, 게임을 만지는 일은 {@code later} 로 렌더 스레드에 차례로 넘긴다: 부를 때마다
 * 렌더 스레드를 기다리면 한 프레임에 하나꼴이라 많이 놓는 스크립트가 시간 한도에 걸린다.
 */
public final class ScriptDisplays {
    /** 문서 하나가 놓을 수 있는 수. */
    public static final int MAX = 64;

    private static final class Slot {
        /** 자기만의 문서가 있다({@code data} 를 주었다). */
        final boolean data;
        /** 아직 놓지 않았으면 null. 렌더 스레드가 쓴다. */
        volatile UiDisplay display;
        volatile boolean closed;

        Slot(boolean data) { this.data = data; }

        boolean isClosed() {
            UiDisplay d = display;
            return closed || d != null && !d.isOpen();
        }

        /** 렌더 스레드에서. */
        void close() {
            closed = true;
            if (display != null) display.close();
        }
    }

    private final UiDocument owner;
    private final Consumer<Runnable> later;
    private final Map<Integer, Slot> slots = new LinkedHashMap<>();
    private int next = 1;
    private boolean ended;

    /** @param later 렌더 스레드에서 차례대로 실행한다(기다리지 않는다) */
    public ScriptDisplays(UiDocument owner, Consumer<Runnable> later) {
        this.owner = owner;
        this.later = later;
    }

    /** 놓는다. 문서는 놓은 다음 틱부터 하나씩 읽는다. @return 번호 */
    public synchronized int show(String ref, DisplayOptions o) {
        if (ended) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.closed"));
        if (Minecraft.getInstance().level == null) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.display.no_world"));
        if (UiSurface.shows(owner)) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.display.nested"));
        slots.values().removeIf(Slot::isClosed);
        if (slots.size() >= MAX) throw new DomError("QuotaExceededError", I18n.tr("better_uiux.script.module.display.too_many", MAX));
        ResourceKey<Level> dimension = dimension(o.place().dimension());
        UiDisplaySpec spec = UiDisplaySpec.of(screen(ref)).size(o.width(), o.height()).viewRange(o.viewRange()).fullBright(o.fullBright()).params(o.params())
                .billboard(Display.BillboardConstraints.valueOf(o.billboard().toUpperCase(Locale.ROOT)));
        Slot slot = new Slot(o.data() != null);
        int id = next++;
        slots.put(id, slot);
        later.accept(() -> place(slot, spec, dimension, o));
        return id;
    }

    /** 렌더 스레드에서. 놓지 못하면 닫힌 채로 남는다. */
    private void place(Slot slot, UiDisplaySpec spec, ResourceKey<Level> dimension, DisplayOptions o) {
        if (slot.closed) return;
        try {
            slot.display = create(spec, dimension, o);
        } finally {
            if (slot.display == null) slot.closed = true;
        }
    }

    private UiDisplay create(UiDisplaySpec spec, ResourceKey<Level> dimension, DisplayOptions o) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        DisplayOptions.Place p = o.place();
        // 뒷면은 보이지 않으므로 방향을 적지 않으면 놓을 때의 플레이어를 마주 본다
        float yaw = p.yaw() != null ? p.yaw() : Mth.wrapDegrees(mc.player.getYRot() + 180), pitch = p.pitch() != null ? p.pitch() : 0;
        if (o.entity() == null) {
            return DisplayManager.show(spec.at(dimension != null ? dimension : mc.level.dimension(), new Vec3(p.x(), p.y(), p.z()), yaw, pitch), o.data());
        }
        Entity e = find(mc.level, o.entity());
        if (e == null) {
            owner.warn(I18n.tr("better_uiux.script.module.display.no_entity", o.entity()));
            return null;
        }
        return DisplayManager.show(spec.follow(e, new Vec3(o.offset()[0], o.offset()[1], o.offset()[2])).facing(yaw, pitch), o.data());
    }

    /** 옮긴다. 적지 않은 것은 그대로 두고, 엔티티를 따라가고 있었으면 멈춰 선다. 닫힌 뒤면 아무 일도 하지 않는다. */
    public synchronized void move(int id, DisplayOptions.Place p) {
        ResourceKey<Level> dimension = dimension(p.dimension());
        Slot slot = slots.get(id);
        if (slot != null) later.accept(() -> {
            if (slot.isClosed()) return;
            UiDisplay d = slot.display;
            Vec3 at = d.position();
            d.move(dimension != null ? dimension : d.dimension(), new Vec3(p.x() != null ? p.x() : at.x, p.y() != null ? p.y() : at.y, p.z() != null ? p.z() : at.z),
                    p.yaw() != null ? p.yaw() : d.yaw(), p.pitch() != null ? p.pitch() : d.pitch());
        });
    }

    /** 표시물 문서의 {@code document.data} 를 바꾼다. 닫힌 뒤면 아무 일도 하지 않는다. */
    public synchronized void set(int id, Map<String, Object> values) {
        Slot slot = slots.get(id);
        if (slot == null) return;
        if (!slot.data) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.display.no_data"));
        later.accept(() -> { if (!slot.isClosed()) slot.display.surface.setData(values); });
    }

    public synchronized void close(int id) {
        Slot slot = slots.remove(id);
        if (slot != null) later.accept(slot::close);
    }

    /** 닫혔는가(없는 번호도). */
    public synchronized boolean closed(int id) {
        Slot slot = slots.get(id);
        return slot == null || slot.isClosed();
    }

    /**
     * 지금 있는 것을 모두 닫는다. 아무 스레드에서나.
     *
     * @param end 더는 놓지 못하게 한다(문서가 닫혔다)
     */
    public synchronized void closeAll(boolean end) {
        ended |= end;
        if (slots.isEmpty()) return;
        List<Slot> old = List.copyOf(slots.values());
        slots.clear();
        later.accept(() -> old.forEach(Slot::close));
    }

    // ---- 옵션 → 게임 ----

    /** 화면 id. 이름공간이 없으면 띄운 문서 기준의 상대 경로다. */
    private String screen(String ref) {
        if (ref.contains(":")) return ref;
        UiLocation from = ScriptBridge.locationOf(owner), to = from == null ? null : from.resolve(ref);
        if (to == null && from != null && ref.startsWith("./")) to = from.resolve(ref.substring(2));   // 낱개 화면의 폴더는 파일 이름만 받는다
        if (to == null) throw new DomError("NotFoundError", I18n.tr("better_uiux.script.module.display.bad_screen", ref));
        return to.id();
    }

    private static ResourceKey<Level> dimension(String name) {
        if (name == null) return null;
        Identifier id = Identifier.tryParse(name);
        if (id == null) throw new IllegalArgumentException("invalid dimension: " + name);
        return ResourceKey.create(Registries.DIMENSION, id);
    }

    /** UUID 나 플레이어 이름으로. 이 클라이언트에 없으면 null. */
    private static Entity find(ClientLevel level, String who) {
        UUID uuid = null;
        try {
            uuid = UUID.fromString(who);
        } catch (IllegalArgumentException e) {
            for (var p : level.players()) if (p.getGameProfile().name().equalsIgnoreCase(who)) return p;
        }
        if (uuid != null) for (Entity e : level.entitiesForRendering()) if (e.getUUID().equals(uuid)) return e;
        return null;
    }
}
