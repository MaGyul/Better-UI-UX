package dev.magyul.betteruiux.mc26.script.module;


import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.CommandPolicy;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;

/**
 * {@code uiux:chat} (WRITE): 채팅. 받은 메시지 기록, 새 메시지 이벤트 {@code message}, 보내기, 명령어 자동 완성.
 * 명령어({@code /} 로 시작)는 문서의 명령 허용 목록({@code [scripting] commands})과 한도를 스크립트 명령과 같이 쓴다.
 * 일반 채팅은 채팅 한도(한 번에 5개, 그 뒤 초당 1개, 모든 문서가 같이 씀)를 쓴다. 둘 다 제어 문자와 {@code §} 는 거절한다.
 * 메시지: {@code {text, spans, json}}.
 */
public final class ChatModule implements ScriptModule {
    static final String NAME = "uiux:chat";
    private static final List<String> FUNCTIONS = List.of("history", "sent", "send", "suggest", "draft");
    private static final Set<Session> SESSIONS = new CopyOnWriteArraySet<>();
    static final int MAX_LENGTH = 256;

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 받은 메시지(최근 것이 앞): [{text, spans, json}]. */
                  history(limit) { return host.call('history', limit === undefined ? 100 : limit); },
                  /** 내가 보낸 글(위/아래 화살표 기록). */
                  sent() { return host.call('sent'); },
                  /** 채팅을 보낸다. '/' 로 시작하면 명령어([scripting] commands 허용 목록). */
                  send(text) { host.call('send', String(text)); },
                  /** 명령어 자동 완성(Promise): suggest('/gamem') → [{text, start, end, tooltip}]. */
                  suggest(text, cursor) { return host.call('suggest', String(text), cursor === undefined ? String(text).length : cursor); },
                  /** 대체한 채팅 화면이 처음 가지고 열렸을 글('/' 키로 열면 '/'). 없으면 ''. */
                  draft() { return host.call('draft'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @SuppressWarnings("unchecked")
    private static List<GuiMessage> allMessages() {
        try {
            Field f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
            f.setAccessible(true);
            return (List<GuiMessage>) f.get(Minecraft.getInstance().gui.hud.getChat());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return List.of();
        }
    }

    private static Map<String, Object> describe(GuiMessage m) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("text", m.content().getString());
        d.put("spans", TextModule.spans(m.content()));
        try {
            d.put("json", net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, m.content())
                    .result().map(Object::toString).orElse(null));
        } catch (RuntimeException e) {
            d.put("json", null);
        }
        return d;
    }

    /** 틱마다: 새 메시지를 알린다(목록 맨 앞이 새 메시지). 렌더 스레드에서. */
    static void tickAll() {
        if (SESSIONS.isEmpty()) return;
        List<GuiMessage> all = allMessages();
        GuiMessage newest = all.isEmpty() ? null : all.get(0);
        for (Session s : SESSIONS) {
            if (s.newest == newest) continue;
            List<Object> fresh = new ArrayList<>();
            for (GuiMessage m : all) {                                        // 지난번 맨 앞 메시지까지가 새 것
                if (m == s.newest || fresh.size() >= 50) break;
                fresh.add(describe(m));
            }
            s.newest = newest;
            for (int i = fresh.size() - 1; i >= 0; i--) s.ctx.emit("message", fresh.get(i));   // 오래된 것부터
        }
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Session s = new Session(ctx);
        ctx.onRenderLater(() -> {
            synchronized (s) {
                if (s.closed) return;                                       // 그 전에 문서가 닫혔다: 넣으면 영원히 남는다
                List<GuiMessage> all = allMessages();
                s.newest = all.isEmpty() ? null : all.get(0);               // 지금까지의 것은 history() 로 읽는다
                SESSIONS.add(s);
            }
        });
        return s;
    }

    private static final class Session implements ScriptModule.Session {
        final ModuleContext ctx;
        GuiMessage newest;
        boolean closed;                                                     // this 로 잠근다(렌더 스레드의 추가와 close 사이)

        Session(ModuleContext ctx) { this.ctx = ctx; }

        @Override
        public Object call(String fn, List<Object> args) {
            Minecraft mc = Minecraft.getInstance();
            return switch (fn) {
                case "history" -> {
                    int limit = Math.max(1, Math.min(500, (int) ModuleArgs.num(args, 0, "limit")));
                    yield ctx.onRender(() -> {
                        List<Object> out = new ArrayList<>();
                        for (GuiMessage m : allMessages()) {
                            if (out.size() >= limit) break;
                            out.add(describe(m));
                        }
                        return out;
                    });
                }
                case "draft" -> ctx.onRender(() -> {
                    if (mc.gui.screen() instanceof UiHostScreen h && h.shadow() != null
                            && h.shadow().original instanceof net.minecraft.client.gui.screens.ChatScreen chat) {
                        try {
                            Field f = net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredField("initial");
                            f.setAccessible(true);
                            Object v = f.get(chat);
                            return v == null ? "" : v.toString();
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            return "";
                        }
                    }
                    return "";
                });
                case "sent" -> ctx.onRender(() -> new ArrayList<Object>(mc.gui.hud.getChat().getRecentChat()));
                case "send" -> {
                    String text = ModuleArgs.str(args, 0, "text").trim();
                    if (text.isEmpty()) yield null;
                    if (text.length() > MAX_LENGTH) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.chat.too_long", MAX_LENGTH));
                    if (text.startsWith("/")) ctx.admitCommand(text.substring(1));   // 문서의 허용 목록·한도(스크립트 명령과 같은 창). 일반 채팅은 채팅 한도
                    else ctx.admitChat(text);
                    ctx.onRender(() -> {
                        var conn = mc.getConnection();
                        if (conn == null) throw new DomError("InvalidStateError", I18n.tr("better_uiux.script.module.chat.not_connected"));
                        mc.gui.hud.getChat().addRecentChat(text);
                        if (text.startsWith("/")) conn.sendCommand(CommandPolicy.normalize(text.substring(1)));
                        else conn.sendChat(text);
                        return null;
                    });
                    yield null;
                }
                case "suggest" -> {
                    String text = ModuleArgs.str(args, 0, "text");
                    int cursor = Math.max(0, Math.min(text.length(), (int) ModuleArgs.num(args, 1, "cursor")));
                    ModuleContext.Async a = ctx.async();
                    ctx.onRender(() -> {
                        var conn = mc.getConnection();
                        if (conn == null || !text.startsWith("/")) {
                            a.resolve(List.of());
                            return null;
                        }
                        var reader = new com.mojang.brigadier.StringReader(text);
                        reader.skip();                                         // '/'
                        var parse = conn.getCommands().parse(reader, conn.getSuggestionsProvider());
                        conn.getCommands().getCompletionSuggestions(parse, cursor).whenComplete((sugg, err) -> {
                            if (err != null) {
                                a.reject("OperationError", String.valueOf(err.getMessage()));
                                return;
                            }
                            List<Object> out = new ArrayList<>();
                            for (var s : sugg.getList()) {
                                Map<String, Object> d = new LinkedHashMap<>();
                                d.put("text", s.getText());
                                d.put("start", s.getRange().getStart());
                                d.put("end", s.getRange().getEnd());
                                d.put("tooltip", s.getTooltip() == null ? null : s.getTooltip().getString());
                                out.add(d);
                                if (out.size() >= 100) break;
                            }
                            a.resolve(out);
                        });
                        return null;
                    });
                    yield a.marker();
                }
                default -> null;
            };
        }

        @Override
        public synchronized void close() {
            closed = true;
            SESSIONS.remove(this);
        }
    }
}
