package dev.magyul.betteruiux.mc26.sync;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;
import dev.magyul.betteruiux.core.sync.DisplayContent;
import dev.magyul.betteruiux.core.sync.ServerSyncCore;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 서버 표시물(F13d)의 서버 쪽: 바닐라 Display 엔티티의 저장되는 {@code data} 태그에 적힌 {@code better_uiux:{ui,width,height,params}} 를 읽어
 * 그 엔티티를 보고 있는 플레이어에게 알린다. {@code data} 는 바닐라가 클라이언트에 보내지 않는다. 클라이언트 클래스를 참조하지 않는다. 서버 스레드에서만.
 */
final class DisplayCarriers {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    /** {@code data} 안의 우리 묶음. */
    static final String KEY = "better_uiux";

    /** 누군가 보고 있는 Display. */
    private static final class Carrier {
        final Display entity;
        final Set<UUID> watchers = new HashSet<>();
        /** 마지막으로 읽은 태그. 바뀌면 게임이 새 객체를 넣으므로 참조만 비교한다. */
        CustomData read;
        DisplayContent content;

        Carrier(Display entity) { this.entity = entity; }
    }

    private static final Map<Integer, Carrier> CARRIERS = new LinkedHashMap<>();
    /** 잘못된 태그를 이미 알린 엔티티(가까이 갈 때마다 되풀이하지 않게). */
    private static final Map<UUID, String> WARNED = new HashMap<>();

    private DisplayCarriers() {}

    // ---- 태그 ----

    /** 태그의 내용. UI 가 없으면 null. @throws IllegalArgumentException 우리 묶음이 있지만 쓸 수 없을 때(까닭) */
    static DisplayContent read(Display d) {
        CustomData data = d.get(DataComponents.CUSTOM_DATA);
        Tag ours = data == null || data.isEmpty() ? null : data.copyTag().get(KEY);
        if (ours == null) return null;
        if (!(ours instanceof CompoundTag tag)) throw bad(I18n.msg("better_uiux.server.display.not_compound"));
        String ui = tag.getString("ui").orElseThrow(() -> bad(I18n.msg("better_uiux.server.display.no_ui")));
        Map<String, Object> params = new LinkedHashMap<>();
        if (tag.contains("params")) {
            CompoundTag given = tag.getCompound("params").orElseThrow(() -> bad(I18n.msg("better_uiux.sync.display.bad_param", "params")));
            for (Map.Entry<String, Tag> e : given.entrySet()) params.put(e.getKey(), value(e.getValue()));
        }
        return new DisplayContent(ui, size(tag, "width", DisplayContent.DEFAULT_WIDTH), size(tag, "height", DisplayContent.DEFAULT_HEIGHT), params);
    }

    /** 우리 묶음이 있는가(잘못된 것이라도). */
    static boolean has(Display d) {
        CustomData data = d.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(KEY);
    }

    private static IllegalArgumentException bad(Msg why) { return new IllegalArgumentException(why.text()); }

    private static int size(CompoundTag tag, String key, int fallback) {
        if (!tag.contains(key)) return fallback;
        if (tag.get(key) instanceof NumericTag n && n.doubleValue() == n.intValue()) return n.intValue();
        throw bad(I18n.msg("better_uiux.server.display.not_number", key));
    }

    /** NBT 값 → 문서에 넘길 값. 쓸 수 없는 것은 그대로 두어 {@link DisplayContent} 가 거절하게 한다. */
    private static Object value(Tag t) {
        if (t instanceof ByteTag b && (b.byteValue() == 0 || b.byteValue() == 1)) return b.byteValue() == 1;   // NBT 에는 참·거짓이 따로 없다
        return t.asString().<Object>map(s -> s).or(() -> t.asNumber()).orElse(t);
    }

    /** 엔티티의 {@code data} 태그에 쓴다(다른 내용은 그대로). {@code content} 가 null 이면 우리 묶음만 뺀다. */
    static void write(Display d, DisplayContent content) {
        CustomData old = d.get(DataComponents.CUSTOM_DATA);
        d.setComponent(DataComponents.CUSTOM_DATA, (old == null ? CustomData.EMPTY : old).update(data -> {
            if (content == null) {
                data.remove(KEY);
                return;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString("ui", content.ui());
            tag.putInt("width", content.width());
            tag.putInt("height", content.height());
            if (!content.params().isEmpty()) {
                CompoundTag params = new CompoundTag();
                content.params().forEach((k, v) -> {
                    switch (v) {
                        case String s -> params.putString(k, s);
                        case Long n -> params.putLong(k, n);
                        case Double n -> params.putDouble(k, n);
                        default -> params.putBoolean(k, (Boolean) v);
                    }
                });
                tag.put("params", params);
            }
            data.put(KEY, tag);
        }));
        Carrier c = CARRIERS.get(d.getId());
        if (c != null) update(c);
    }

    // ---- 누가 보고 있는가 ----

    static void startTracking(ServerPlayer p, Entity e) {
        if (!(e instanceof Display d)) return;
        Carrier c = CARRIERS.get(d.getId());
        if (c == null) CARRIERS.put(d.getId(), c = new Carrier(d));
        c.watchers.add(p.getUUID());
        var s = ServerSync.session(p);
        if (s != null) s.forgetDisplay(d.getId());                          // 클라이언트의 엔티티는 새것이다: 같은 내용이라도 다시 보낸다
        refresh(c);
        if (s != null) send(c, s);
    }

    static void stopTracking(ServerPlayer p, Entity e) {
        Carrier c = CARRIERS.get(e.getId());
        if (c == null) return;
        c.watchers.remove(p.getUUID());
        if (c.watchers.isEmpty()) CARRIERS.remove(e.getId());
        var s = ServerSync.session(p);
        if (s != null) s.forgetDisplay(e.getId());
    }

    static void clear() {
        CARRIERS.clear();
        WARNED.clear();
    }

    /**
     * 1초에 한 번: {@code /data merge} 처럼 알림 없이 바뀐 것과, 한도 때문에 못 보낸 것. 나간 플레이어도 여기서 뺀다: 접속 종료 이벤트는
     * 네트워크 스레드에서 오기도 해서 그때는 이 목록을 건드리지 않는다(보통은 {@link #stopTracking} 이 먼저 뺀다).
     */
    static void check() {
        CARRIERS.values().removeIf(c -> {
            c.watchers.removeIf(id -> ServerSync.session(id) == null);
            return c.watchers.isEmpty();
        });
        for (Carrier c : CARRIERS.values()) update(c);
    }

    private static void update(Carrier c) {
        refresh(c);
        for (UUID id : c.watchers) {
            var s = ServerSync.session(id);
            if (s != null) send(c, s);
        }
    }

    private static void send(Carrier c, ServerSyncCore.ServerSession s) {
        if (c.content == null) s.clearDisplay(c.entity.getId());
        else s.showDisplay(c.entity.getId(), c.content);
    }

    /** 태그가 바뀌었으면 다시 읽는다. 쓸 수 없는 태그는 UI 가 없는 것으로 보고 로그에 남긴다. */
    private static void refresh(Carrier c) {
        CustomData now = c.entity.get(DataComponents.CUSTOM_DATA);
        if (now == c.read) return;
        c.read = now;
        try {
            c.content = read(c.entity);
            WARNED.remove(c.entity.getUUID());
        } catch (IllegalArgumentException e) {
            c.content = null;
            if (WARNED.size() > 256) WARNED.clear();
            if (e.getMessage().equals(WARNED.put(c.entity.getUUID(), e.getMessage()))) return;
            LOG.warn("[better-uiux] ignoring the {} data of {} {} at {}: {}", KEY, c.entity.typeHolder().getRegisteredName(), c.entity.getUUID(),
                    c.entity.blockPosition().toShortString(), e.getMessage());
        }
    }
}
