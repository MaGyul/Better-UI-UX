package dev.magyul.betteruiux.mc26.display;

import dev.magyul.betteruiux.core.sync.ClientSyncCore;
import dev.magyul.betteruiux.core.sync.DisplayContent;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 표시물(F13d)의 클라이언트 쪽: 서버가 알려 준 "이 번호의 Display 엔티티에 이 UI" 를 들고 있으면서 {@link DisplayManager} 의 표시물로 만든다.
 * 엔티티가 없어지면 버린다. 자리와 모양은 {@link DisplayManager#extract} 가 매 프레임 엔티티에서 읽는다. 렌더 스레드에서만.
 */
public final class CarriedDisplays {
    private CarriedDisplays() {}

    /** 엔티티를 기다리는 시간. 두 로더 모두 엔티티를 보낸 뒤에 알리지만, 다른 모드가 순서를 바꿀 수도 있다. */
    private static final long WAIT = 5_000_000_000L;

    private static final class Carried {
        final long since = System.nanoTime();
        DisplayContent content;
        Display entity;
        /** 보이는 것과, 내용이 바뀌어 아직 그려지지 않은 것. 새것이 그려질 때까지 옛것을 둔다. */
        UiDisplay shown, next;

        boolean gone(Minecraft mc) { return entity != null && (entity.isRemoved() || entity.level() != mc.level); }

        void close() {
            if (shown != null) shown.close();
            if (next != null) next.close();
            shown = next = null;
        }
    }

    private static final Map<Integer, Carried> ALL = new LinkedHashMap<>();

    /** 서버가 엔티티에 UI 를 붙이거나 바꿨다. */
    public static void set(int id, DisplayContent content) {
        Minecraft mc = Minecraft.getInstance();
        Carried c = ALL.get(id);
        if (c != null && c.gone(mc)) {                                     // 멀어졌다 돌아왔다: 같은 번호의 새 엔티티다
            c.close();
            c = null;
        }
        if (c == null) ALL.put(id, c = new Carried());
        if (content.equals(c.content)) return;
        c.content = content;
        if (c.next != null) c.next.close();
        c.next = c.shown == null ? null : DisplayManager.carry(c.entity, content);
        find(mc, id, c);
    }

    /** 서버가 엔티티에서 UI 를 뗐다. */
    public static void remove(int id) {
        Carried c = ALL.remove(id);
        if (c != null) c.close();
    }

    /** 접속이 끝났거나 서버 기능이 꺼졌다. */
    public static void clear() {
        for (Carried c : List.copyOf(ALL.values())) c.close();
        ALL.clear();
    }

    /** 엔티티가 없어진 것을 버리고 자리를 돌려준다. */
    public static void dropGone() {
        Minecraft mc = Minecraft.getInstance();
        ClientSyncCore core = ClientSync.core();
        long now = System.nanoTime();
        for (Iterator<Map.Entry<Integer, Carried>> it = ALL.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Carried> e = it.next();
            Carried c = e.getValue();
            if (!(c.entity == null ? now - c.since > WAIT : c.gone(mc))) continue;
            it.remove();
            c.close();
            if (core != null) core.displayGone(e.getKey());
        }
    }

    /** 틱마다. */
    static void tick() {
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        dropGone();
        boolean on = DisplayManager.serverOn();
        for (Map.Entry<Integer, Carried> e : ALL.entrySet()) {
            if (on) find(mc, e.getKey(), e.getValue());
            else e.getValue().close();                                      // [displays] server = false. 켜면 다시 만든다
        }
    }

    private static void find(Minecraft mc, int id, Carried c) {
        if (c.entity == null && mc.level != null && mc.level.getEntity(id) instanceof Display d) c.entity = d;
        if (c.entity != null && c.shown == null && DisplayManager.serverOn()) c.shown = DisplayManager.carry(c.entity, c.content);
    }

    /** 프레임마다: 새 내용이 그려졌으면(또는 옛것이 보이지 않으면) 바꾼다. */
    static void swap(long now) {
        for (Carried c : ALL.values()) {
            if (c.next == null || !c.next.surface.ready() && now - c.shown.surface.lastSeen < DisplayManager.RECENT) continue;
            c.shown.close();
            c.shown = c.next;
            c.next = null;
        }
    }

    /** 엔티티에 붙어 보이는 것(없으면 null, GameTest 용). */
    public static UiDisplay of(int id) {
        Carried c = ALL.get(id);
        return c == null ? null : c.shown;
    }

    /** 들고 있는 수(GameTest 용). */
    public static int count() { return ALL.size(); }
}
