package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.server.LanServer;
import net.minecraft.client.server.LanServerDetection;

/**
 * {@code uiux:servers} (WRITE): 멀티플레이 서버 목록(servers.dat). 목록 읽기/고치기, 핑(MOTD, 인원, 지연, 아이콘), LAN 찾기, 접속.
 * 핑 결과는 이벤트 {@code ping}(항목), LAN 목록은 이벤트 {@code lan}([{motd, address}])으로 온다.
 * MOTD 와 버전은 {@code uiux:text.format} 과 같은 조각(span) 목록이다(&lt;rich-text&gt; 의 json 에 그대로 넣을 수도 있게 원문 JSON 도 준다).
 */
public final class ServersModule implements ScriptModule {
    static final String NAME = "uiux:servers";
    private static final List<String> FUNCTIONS = List.of("list", "add", "edit", "remove", "move", "ping", "pingAll", "lan", "join", "connect");
    /** 핑은 이름 풀이(DNS)에서 막힐 수 있어 따로 돌린다(바닐라 멀티플레이 화면도 그렇다). */
    private static final ExecutorService PING = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "better-uiux-server-ping");
        t.setDaemon(true);
        return t;
    });
    private static final Set<Session> SESSIONS = new CopyOnWriteArraySet<>();

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** [{index, name, ip, state, motd, motdJson, status, ping, online, max, version, compatible, icon}]. state: initial, pinging, unreachable, incompatible, successful. */
                  list() { return host.call('list'); },
                  add(name, ip) { return host.call('add', String(name), String(ip)); },
                  edit(index, name, ip) { return host.call('edit', index, String(name), String(ip)); },
                  remove(index) { host.call('remove', index); },
                  /** 순서를 옮긴다(from → to). */
                  move(from, to) { host.call('move', from, to); },
                  /** 서버 하나를 핑한다. 결과는 'ping' 이벤트(항목). */
                  ping(index) { host.call('ping', index); },
                  pingAll() { host.call('pingAll'); },
                  /** LAN 월드 찾기를 켜고 끈다. 찾으면 'lan' 이벤트([{motd, address}]). */
                  lan(on) { host.call('lan', on !== false); },
                  /** 목록의 서버(번호)에 접속한다. */
                  join(index) { host.call('join', index); },
                  /** 주소로 바로 접속한다(목록에 없는 서버, LAN 월드). */
                  connect(address) { host.call('connect', String(address)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    /** 틱마다(UiScreen.tick): 핑 연결 처리, LAN 목록 확인. 렌더 스레드에서. */
    static void tickAll() {
        for (Session s : SESSIONS) s.tick();
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Session s = new Session(ctx);
        SESSIONS.add(s);
        return s;
    }

    private static final class Session implements ScriptModule.Session {
        private final ModuleContext ctx;
        private final Minecraft mc = Minecraft.getInstance();
        private ServerList servers;
        private final ServerStatusPinger pinger = new ServerStatusPinger();
        private final Map<ServerData, FaviconTexture> icons = new IdentityHashMap<>();
        private final Map<ServerData, byte[]> uploaded = new IdentityHashMap<>();
        private LanServerDetection.LanServerList lanList;
        private LanServerDetection.LanServerDetector lanDetector;
        private final List<LanServer> lanServers = new ArrayList<>();

        Session(ModuleContext ctx) { this.ctx = ctx; }

        /** 렌더 스레드에서. */
        private ServerList servers() {
            if (servers == null) {
                servers = new ServerList(mc);
                servers.load();
            }
            return servers;
        }

        private ServerData at(Object index) {
            if (!(index instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.intValue() < 0 || n.intValue() >= servers().size()) {
                throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.servers.bad_index", String.valueOf(index)));
            }
            return servers().get(n.intValue());
        }

        private String icon(ServerData d) {
            byte[] bytes = d.getIconBytes();
            if (bytes == null) return null;
            FaviconTexture t = icons.computeIfAbsent(d, x -> FaviconTexture.forServer(mc.getTextureManager(), x.ip));
            if (uploaded.get(d) != bytes) {
                try {
                    t.upload(com.mojang.blaze3d.platform.NativeImage.read(bytes));
                    uploaded.put(d, bytes);
                } catch (Exception e) {
                    t.clear();
                    return null;
                }
            }
            return t.textureLocation().toString();
        }

        private static String json(net.minecraft.network.chat.Component c) {
            try {
                return net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, c)
                        .result().map(Object::toString).orElse(null);
            } catch (RuntimeException e) {
                return null;
            }
        }

        private Map<String, Object> describe(int index, ServerData d) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", index);
            m.put("name", d.name);
            m.put("ip", d.ip);
            m.put("state", d.state().name().toLowerCase(java.util.Locale.ROOT));
            m.put("motd", d.motd == null ? List.of() : TextModule.spans(d.motd));
            m.put("motdJson", d.motd == null ? null : json(d.motd));
            m.put("status", d.status == null ? "" : d.status.getString());
            m.put("ping", (double) d.ping);
            m.put("online", d.players == null ? null : d.players.online());
            m.put("max", d.players == null ? null : d.players.max());
            m.put("version", d.version == null ? "" : d.version.getString());
            m.put("compatible", d.protocol == net.minecraft.SharedConstants.getCurrentVersion().protocolVersion());
            m.put("icon", icon(d));
            return m;
        }

        private int indexOf(ServerData d) {
            ServerList l = servers();
            for (int i = 0; i < l.size(); i++) if (l.get(i) == d) return i;
            return -1;
        }

        private void ping(ServerData d) {
            d.setState(ServerData.State.PINGING);
            d.motd = net.minecraft.network.chat.Component.translatable("multiplayer.status.pinging");
            d.ping = -1;
            PING.execute(() -> {
                try {
                    pinger.pingServer(d, () -> mc.execute(() -> servers().save()), () -> mc.execute(() -> emitPing(d)),
                            net.minecraft.server.network.EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
                } catch (Exception e) {                                          // 이름을 못 찾음 등: 바닐라처럼 "연결 불가"
                    mc.execute(() -> {
                        d.setState(ServerData.State.UNREACHABLE);
                        d.ping = -1;
                        d.motd = net.minecraft.network.chat.Component.translatable("multiplayer.status.cannot_resolve").withStyle(net.minecraft.ChatFormatting.DARK_RED);
                        emitPing(d);
                    });
                }
            });
        }

        private void emitPing(ServerData d) {
            int i = indexOf(d);
            if (i >= 0) ctx.emit("ping", describe(i, d));
        }

        void tick() {
            pinger.tick();
            if (lanList != null) {
                List<LanServer> dirty = lanList.takeDirtyServers();
                if (dirty != null) {
                    lanServers.clear();
                    lanServers.addAll(dirty);
                    List<Object> out = new ArrayList<>();
                    for (LanServer s : lanServers) out.add(Map.of("motd", s.getMotd(), "address", s.getAddress()));
                    ctx.emit("lan", out);
                }
            }
        }

        private void connect(String address, ServerData data) {
            if (!net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(address)) {
                throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.servers.bad_address", address));
            }
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.gui.screen(), mc,
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address), data, false, null);
        }

        private static String checkName(String s) {
            String t = s.trim();
            if (t.isEmpty() || t.length() > 128) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.servers.bad_name"));
            return t;
        }

        @Override
        public Object call(String fn, List<Object> args) {
            return switch (fn) {
                case "list" -> ctx.onRender(() -> {
                    List<Object> out = new ArrayList<>();
                    for (int i = 0; i < servers().size(); i++) out.add(describe(i, servers().get(i)));
                    return out;
                });
                case "add" -> {
                    String name = checkName(ModuleArgs.str(args, 0, "name")), ip = ModuleArgs.str(args, 1, "ip").trim();
                    yield ctx.onRender(() -> {
                        ServerData d = new ServerData(name, ip, ServerData.Type.OTHER);
                        servers().add(d, false);
                        servers().save();
                        return describe(servers().size() - 1, d);
                    });
                }
                case "edit" -> {
                    Object index = ModuleArgs.at(args, 0);
                    String name = checkName(ModuleArgs.str(args, 1, "name")), ip = ModuleArgs.str(args, 2, "ip").trim();
                    yield ctx.onRender(() -> {
                        ServerData d = at(index);
                        d.name = name;
                        d.ip = ip;
                        servers().save();
                        return describe(indexOf(d), d);
                    });
                }
                case "remove" -> {
                    Object index = ModuleArgs.at(args, 0);
                    ctx.onRender(() -> {
                        ServerData d = at(index);
                        servers().remove(d);
                        servers().save();
                        FaviconTexture t = icons.remove(d);
                        if (t != null) t.close();
                        return null;
                    });
                    yield null;
                }
                case "move" -> {
                    Object from = ModuleArgs.at(args, 0), to = ModuleArgs.at(args, 1);
                    ctx.onRender(() -> {
                        int a = indexOf(at(from)), b = indexOf(at(to));
                        while (a < b) servers().swap(a, ++a);                // 한 칸씩 밀어 순서를 지킨다
                        while (a > b) servers().swap(a, --a);
                        servers().save();
                        return null;
                    });
                    yield null;
                }
                case "ping" -> {
                    Object index = ModuleArgs.at(args, 0);
                    ctx.onRender(() -> {
                        ping(at(index));
                        return null;
                    });
                    yield null;
                }
                case "pingAll" -> {
                    ctx.onRender(() -> {
                        for (int i = 0; i < servers().size(); i++) ping(servers().get(i));
                        return null;
                    });
                    yield null;
                }
                case "lan" -> {
                    boolean on = !Boolean.FALSE.equals(ModuleArgs.at(args, 0));
                    ctx.onRender(() -> {
                        if (on && lanDetector == null) {
                            lanList = new LanServerDetection.LanServerList();
                            try {
                                lanDetector = new LanServerDetection.LanServerDetector(lanList);
                                lanDetector.start();
                            } catch (java.io.IOException e) {
                                lanList = null;
                                throw new dev.magyul.betteruiux.core.script.ScriptDom.DomError("OperationError", String.valueOf(e.getMessage()));
                            }
                        } else if (!on) {
                            stopLan();
                        }
                        return null;
                    });
                    yield null;
                }
                case "join" -> {
                    Object index = ModuleArgs.at(args, 0);
                    ctx.onRender(() -> {
                        ServerData d = at(index);
                        connect(d.ip, d);
                        return null;
                    });
                    yield null;
                }
                case "connect" -> {
                    String address = ModuleArgs.str(args, 0, "address").trim();
                    ctx.onRender(() -> {
                        ServerData d = servers().get(address);
                        if (d == null) d = new ServerData(net.minecraft.network.chat.Component.translatable("selectServer.defaultName").getString(), address, ServerData.Type.OTHER);
                        connect(address, d);
                        return null;
                    });
                    yield null;
                }
                default -> null;
            };
        }

        private void stopLan() {
            if (lanDetector != null) lanDetector.interrupt();
            lanDetector = null;
            lanList = null;
            lanServers.clear();
        }

        @Override
        public void close() {
            SESSIONS.remove(this);
            ctx.onRenderLater(() -> {
                pinger.removeAll();
                stopLan();
                icons.values().forEach(FaviconTexture::close);
                icons.clear();
            });
        }
    }
}
