package dev.magyul.betteruiux.mc26.script.module;


import dev.magyul.betteruiux.mc26.hud.HudLayers;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * {@code uiux:hud} (READ, {@code hide}/{@code show} 는 WRITE): 인게임 HUD 정보와 바닐라 레이어 숨기기.
 * 보스바, 사이드바(스코어보드), 탭 목록, 핫바, 제목/액션바. 제목과 액션바는 바뀔 때 이벤트 {@code title} / {@code actionbar} 로 온다.
 */
public final class HudModule implements ScriptModule {
    static final String NAME = "uiux:hud";
    private static final List<String> FUNCTIONS = List.of("layers", "hidden", "hide", "show", "bossbars", "sidebar", "tabList", "hotbar", "title", "actionbar");
    private static final Set<Session> SESSIONS = new CopyOnWriteArraySet<>();

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public Access access(String fn) { return fn.equals("hide") || fn.equals("show") ? Access.WRITE : Access.READ; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 그려진 적 있는 HUD 레이어 id(minecraft:hotbar ...). */
                  layers() { return host.call('layers'); },
                  /** 지금 숨겨진 레이어. */
                  hidden() { return host.call('hidden'); },
                  /** 바닐라(또는 모드) HUD 레이어를 숨긴다/다시 보인다(로컬 팩만). 이 화면이 닫히면 저절로 다시 보인다. 모르는 레이어면 false. */
                  hide(layer) { return host.call('hide', String(layer)); },
                  show(layer) { host.call('show', String(layer)); },
                  /** [{name, nameSpans, progress, color, overlay}] */
                  bossbars() { return host.call('bossbars'); },
                  /** 사이드바: {title, titleSpans, entries: [{name, nameSpans, score}]} 또는 null. */
                  sidebar() { return host.call('sidebar'); },
                  /** 탭 목록: [{name, displayName, latency, gameMode}] */
                  tabList() { return host.call('tabList'); },
                  /** 핫바: {selected, slots: [아이템 또는 null] x9} */
                  hotbar() { return host.call('hotbar'); },
                  /** 지금 제목 {title, subtitle}(조각 목록, 없으면 null). */
                  title() { return host.call('title'); },
                  /** 지금 액션바 메시지(조각 목록, 없으면 null). */
                  actionbar() { return host.call('actionbar'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    private static Object hudField(String name) {
        try {
            Field f = net.minecraft.client.gui.Hud.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(Minecraft.getInstance().gui.hud);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static List<Object> spans(Object c) { return c instanceof Component comp ? TextModule.spans(comp) : null; }

    /** 렌더 스레드에서. */
    static Map<String, Object> titleNow() {
        Object title = hudField("title"), sub = hudField("subtitle"), time = hudField("titleTime");
        if (!(time instanceof Integer t) || t <= 0 || title == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", spans(title));
        m.put("subtitle", spans(sub));
        return m;
    }

    static List<Object> actionbarNow() {
        Object msg = hudField("overlayMessageString"), time = hudField("overlayMessageTime");
        return time instanceof Integer t && t > 0 ? spans(msg) : null;
    }

    /** 틱마다: 제목/액션바가 바뀌었으면 알린다. 렌더 스레드에서. */
    static void tickAll() {
        if (SESSIONS.isEmpty()) return;
        Map<String, Object> t = titleNow();
        List<Object> a = actionbarNow();
        for (Session s : SESSIONS) {
            if (!Objects.equals(t, s.lastTitle)) {
                s.lastTitle = t;
                s.ctx.emit("title", t);
            }
            if (!Objects.equals(a, s.lastActionbar)) {
                s.lastActionbar = a;
                s.ctx.emit("actionbar", a);
            }
        }
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Session s = new Session(ctx);
        SESSIONS.add(s);
        return s;
    }

    private static final class Session implements ScriptModule.Session {
        final ModuleContext ctx;
        Map<String, Object> lastTitle;
        List<Object> lastActionbar;
        /** {@link #close} 뒤(렌더 스레드에 줄 선 숨기기가 늦게 와도 숨기지 않는다). {@code this} 로 잠근다. */
        private boolean closed;

        Session(ModuleContext ctx) { this.ctx = ctx; }

        @Override
        @SuppressWarnings("unchecked")
        public Object call(String fn, List<Object> args) {
            Minecraft mc = Minecraft.getInstance();
            return switch (fn) {
                case "layers" -> HudLayers.seen();
                case "hidden" -> HudLayers.hiddenLayers();
                case "hide", "show" -> {
                    String layer = ModuleArgs.str(args, 0, "layer").trim();
                    if (net.minecraft.resources.Identifier.tryParse(layer) == null) {
                        throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.hud.bad_layer", layer));
                    }
                    if (fn.equals("show")) {
                        HudLayers.show(this, layer);
                        yield null;
                    }
                    // 그려진 레이어는 등록부를 건드리지 않으니 바로 숨긴다. 아니면 Fabric 이 HUD 등록부를 고치므로(감싸기) 렌더 스레드에서
                    // 한다(code-issues 8.1-12). 모르는 레이어는 받지 않는다(false)
                    if (HudLayers.wasSeen(layer)) yield hideOwned(layer);
                    yield ctx.onRender(() -> hideOwned(layer));
                }
                case "bossbars" -> ctx.onRender(() -> {
                    List<Object> out = new ArrayList<>();
                    try {
                        Field f = net.minecraft.client.gui.components.BossHealthOverlay.class.getDeclaredField("events");
                        f.setAccessible(true);
                        Object overlay = hudField("bossOverlay");
                        for (var e : ((Map<?, net.minecraft.world.BossEvent>) f.get(overlay)).values()) {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("name", e.getName().getString());
                            m.put("nameSpans", TextModule.spans(e.getName()));
                            m.put("progress", (double) e.getProgress());
                            m.put("color", e.getColor().getName());
                            m.put("overlay", e.getOverlay().getName());
                            out.add(m);
                        }
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        // 읽을 수 없으면 빈 목록
                    }
                    return out;
                });
                case "sidebar" -> ctx.onRender(() -> {
                    if (mc.level == null) return null;
                    var board = mc.level.getScoreboard();
                    var obj = board.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
                    if (obj == null) return null;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("title", obj.getDisplayName().getString());
                    m.put("titleSpans", TextModule.spans(obj.getDisplayName()));
                    List<Object> entries = new ArrayList<>();
                    for (var e : board.listPlayerScores(obj)) {
                        if (e.isHidden()) continue;
                        Map<String, Object> d = new LinkedHashMap<>();
                        d.put("name", e.ownerName().getString());
                        d.put("nameSpans", TextModule.spans(e.ownerName()));
                        d.put("score", e.value());
                        entries.add(d);
                    }
                    entries.sort((a, b) -> Integer.compare((Integer) ((Map<String, Object>) b).get("score"), (Integer) ((Map<String, Object>) a).get("score")));
                    m.put("entries", entries.size() > 15 ? entries.subList(0, 15) : entries);
                    return m;
                });
                case "tabList" -> ctx.onRender(() -> {
                    List<Object> out = new ArrayList<>();
                    var conn = mc.getConnection();
                    if (conn == null) return out;
                    for (var p : conn.getListedOnlinePlayers()) {
                        Map<String, Object> d = new LinkedHashMap<>();
                        d.put("name", p.getProfile().name());
                        d.put("displayName", p.getTabListDisplayName() == null ? p.getProfile().name() : p.getTabListDisplayName().getString());
                        d.put("latency", p.getLatency());
                        d.put("gameMode", p.getGameMode() == null ? null : p.getGameMode().getName());
                        out.add(d);
                    }
                    return out;
                });
                case "hotbar" -> ctx.onRender(() -> {
                    if (mc.player == null) return null;
                    var inv = mc.player.getInventory();
                    List<Object> slots = new ArrayList<>();
                    for (int i = 0; i < 9; i++) slots.add(ItemModule.describe(inv.getItem(i)));
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("selected", inv.getSelectedSlot());
                    m.put("slots", slots);
                    return m;
                });
                case "title" -> ctx.onRender(HudModule::titleNow);
                case "actionbar" -> ctx.onRender(HudModule::actionbarNow);
                default -> null;
            };
        }

        /** 닫힌 뒤에 온 숨기기(렌더 스레드에 늦게 온 작업)는 숨기지 않는다: 다시 보일 주인이 없다. */
        private synchronized boolean hideOwned(String layer) {
            return !closed && HudLayers.hideKnown(this, layer);
        }

        @Override
        public void close() {
            SESSIONS.remove(this);
            synchronized (this) {
                closed = true;
            }
            HudLayers.release(this);
        }
    }
}
