package dev.magyul.betteruiux.mc26.sync;


import dev.magyul.betteruiux.mc26.i18n.McI18n;
import dev.magyul.betteruiux.core.i18n.I18n;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.magyul.betteruiux.core.sync.ActionSchema;
import dev.magyul.betteruiux.core.sync.SyncException;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** 서버 명령: {@code /serverui open|close <플레이어> <id>}, {@code /serverui state <플레이어> <키> <값>} (권한 레벨 2 이상). */
public final class ServerCommands {
    private ServerCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("serverui").requires(Perms.requires(Perms.Node.SERVERUI))
                // server-ui/ 와 [server] 설정을 다시 읽어 접속 중인 클라이언트에 새 목록을 알린다. 발행과 같은 권한(D27, 2.6-reload)
                .then(Commands.literal("reload").requires(Perms.requires(Perms.Node.PUBLISH)).executes(c -> {
                    var r = ServerSync.reload();
                    reply(c.getSource(), r);
                    return ServerSync.bundleLoaded() ? 1 : 0;
                }))
                .then(Commands.literal("open").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", StringArgumentType.greedyString()).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            String id = StringArgumentType.getString(c, "id").trim();   // 팩 화면 id(packs:shop/pages/buy)도 받는다
                            try {
                                boolean ok = ServerSync.open(p, id, Map.of());
                                reply(c.getSource(), ok ? I18n.msg("better_uiux.server.cmd.opened", id) : I18n.msg("better_uiux.server.cmd.no_client", p.getName().getString()));
                                return ok ? 1 : 0;
                            } catch (SyncException e) {
                                reply(c.getSource(), e.msg());
                                return 0;
                            }
                        }))))
                .then(Commands.literal("close").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", StringArgumentType.greedyString()).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            String id = StringArgumentType.getString(c, "id").trim();
                            var s = ServerSync.session(p);
                            boolean wasOpen = s != null && s.openUis().contains(id);
                            if (!ServerSync.close(p, id)) {
                                reply(c.getSource(), I18n.msg("better_uiux.server.cmd.no_client", p.getName().getString()));
                                return 0;
                            }
                            reply(c.getSource(), wasOpen ? I18n.msg("better_uiux.server.cmd.closed", id)
                                    : I18n.msg("better_uiux.server.cmd.not_open", id, p.getName().getString()));
                            return wasOpen ? 1 : 0;
                        }))))
                .then(Commands.literal("state").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("key", StringArgumentType.word())
                                .then(Commands.argument("value", StringArgumentType.greedyString()).executes(c -> {
                                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                    String raw = StringArgumentType.getString(c, "value");
                                    Object v = raw;
                                    try { v = Long.parseLong(raw); } catch (NumberFormatException ignored) { }
                                    String key = StringArgumentType.getString(c, "key");
                                    try {
                                        boolean ok = ServerSync.set(p, key, v);
                                        reply(c.getSource(), ok ? I18n.msg("better_uiux.server.cmd.state_set", key, p.getName().getString())
                                                : I18n.msg("better_uiux.server.cmd.no_client", p.getName().getString()));
                                        return ok ? 1 : 0;
                                    } catch (SyncException e) {
                                        reply(c.getSource(), e.msg());
                                        return 0;
                                    }
                                }))))));
    }

    /** 명령을 친 쪽(다른 언어의 클라이언트일 수 있다)이 자기 언어로 보도록 번역 컴포넌트로 보낸다. */
    private static void reply(CommandSourceStack src, dev.magyul.betteruiux.core.i18n.Msg msg) {
        src.sendSuccess(() -> Component.literal("[better-uiux] ").append(McI18n.component(msg)), false);
    }

    /** 샘플 서버 동작(XML 의 {@code onClick="server:demo:ping"}): 눌린 횟수를 {@code {server.clicks}} 로 돌려준다. */
    public static void registerDemoActions() {
        int[] clicks = {0};
        ServerSync.registerAction("demo:ping", ActionSchema.none(), (player, uiId, args) -> {
            var s = ServerSync.session(player);
            if (s == null) return;
            try { s.set("clicks", (long) ++clicks[0]); } catch (SyncException ignored) { }
        });
        ServerSync.registerAction("demo:say",
                ActionSchema.none().with("text", ActionSchema.Arg.string(64)).with("n", ActionSchema.Arg.integer(1, 5).optional()),
                (player, uiId, args) -> {
                    var s = ServerSync.session(player);
                    if (s == null) return;
                    try { s.set("said", String.valueOf(args.get("text")) + " x" + args.getOrDefault("n", 1L)); } catch (SyncException ignored) { }
                });
    }
}
