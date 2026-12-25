package dev.magyul.betteruiux.mc26.sync;


import dev.magyul.betteruiux.mc26.i18n.McI18n;
import dev.magyul.betteruiux.core.i18n.I18n;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.magyul.betteruiux.core.i18n.Msg;
import dev.magyul.betteruiux.core.sync.ActionSchema;
import dev.magyul.betteruiux.core.sync.DisplayContent;
import dev.magyul.betteruiux.core.sync.ServerScreens;
import dev.magyul.betteruiux.core.sync.SyncException;
import dev.magyul.betteruiux.core.sync.SyncLimits;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.coordinates.RotationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 명령: {@code /serverui open|close <플레이어> <id>}, {@code /serverui state <플레이어> <키> <값>},
 * {@code /serverui display spawn|set|clear}(월드에 놓인 UI) (권한 레벨 2 이상).
 */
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
                                if (ok) reply(c.getSource(), I18n.msg("better_uiux.server.cmd.opened", id));
                                else fail(c.getSource(), I18n.msg("better_uiux.server.cmd.no_client", p.getName().getString()));
                                return ok ? 1 : 0;
                            } catch (SyncException e) {
                                fail(c.getSource(), e.msg());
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
                                fail(c.getSource(), I18n.msg("better_uiux.server.cmd.no_client", p.getName().getString()));
                                return 0;
                            }
                            if (wasOpen) reply(c.getSource(), I18n.msg("better_uiux.server.cmd.closed", id));
                            else fail(c.getSource(), I18n.msg("better_uiux.server.cmd.not_open", id, p.getName().getString()));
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
                                        var session = ServerSync.session(p);
                                        if (ok) reply(c.getSource(), I18n.msg("better_uiux.server.cmd.state_set", key, p.getName().getString()));
                                        else if (session != null && session.awaitingHello()) {   // 인사 전: 값은 남았고 인사 뒤에 보낸다(code-issues 8.16-2)
                                            reply(c.getSource(), I18n.msg("better_uiux.server.cmd.state_queued", key, p.getName().getString()));
                                            return 1;
                                        } else fail(c.getSource(), I18n.msg("better_uiux.server.cmd.no_client", p.getName().getString()));
                                        return ok ? 1 : 0;
                                    } catch (SyncException e) {
                                        fail(c.getSource(), e.msg());
                                        return 0;
                                    }
                                })))))
                .then(display()));
    }

    // ---- /serverui display (F13d) ----

    private static final SimpleCommandExceptionType BAD_POSITION = new SimpleCommandExceptionType(Component.translatable("commands.summon.invalidPosition"));

    private static final SimpleCommandExceptionType NOT_ADDED = new SimpleCommandExceptionType(Component.translatable("commands.summon.failed"));

    private static Map<String, byte[]> screensOf;
    private static Set<String> screens = Set.of();

    /** 지금 번들의 화면 id(번들이 바뀔 때만 다시 만든다). */
    private static Set<String> screens() {
        Map<String, byte[]> files = ServerSync.core().bundle().files();
        if (files != screensOf) {
            screens = ServerScreens.ids(files);
            screensOf = files;
        }
        return screens;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> display() {
        return Commands.literal("display")
                .then(Commands.literal("spawn").then(screen()
                        .executes(c -> spawn(c, DisplayContent.DEFAULT_WIDTH, DisplayContent.DEFAULT_HEIGHT, null, null))
                        .then(size("width").then(size("height")
                                .executes(c -> spawn(c, width(c), height(c), null, null))
                                .then(Commands.argument("pos", Vec3Argument.vec3())
                                        .executes(c -> spawn(c, width(c), height(c), Vec3Argument.getVec3(c, "pos"), null))
                                        .then(Commands.argument("rotation", RotationArgument.rotation())
                                                .executes(c -> spawn(c, width(c), height(c), Vec3Argument.getVec3(c, "pos"),
                                                        RotationArgument.getRotation(c, "rotation").getRotation(c.getSource())))))))))
                .then(Commands.literal("set").then(Commands.argument("entities", EntityArgument.entities()).then(screen()
                        .executes(c -> set(c, 0, 0))
                        .then(size("width").then(size("height").executes(c -> set(c, width(c), height(c))))))))
                .then(Commands.literal("clear").then(Commands.argument("entities", EntityArgument.entities()).executes(c -> {
                    int n = 0;
                    for (Display d : displays(c)) {
                        if (!DisplayCarriers.has(d)) continue;
                        ServerSync.clearDisplay(d);
                        n++;
                    }
                    if (n == 0) fail(c.getSource(), I18n.msg("better_uiux.server.cmd.display_none"));
                    else reply(c.getSource(), I18n.msg("better_uiux.server.cmd.display_cleared", n));
                    return n;
                })));
    }

    /**
     * 화면 id 인자. 바닐라의 id 인자를 쓴다: 글자 인자는 {@code :} 와 {@code /} 를 따옴표 없이 받지 못하고, 인자 종류를 새로 등록하면 이 모드가 없는
     * 클라이언트가 접속하지 못한다.
     */
    private static RequiredArgumentBuilder<CommandSourceStack, Identifier> screen() {
        return Commands.argument("screen", IdentifierArgument.id())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(screens().stream().filter(s -> Identifier.tryParse(s) != null), b));   // 대문자가 든 id 는 이 인자로 못 쓴다
    }

    private static String screen(CommandContext<CommandSourceStack> c) {
        Identifier id = IdentifierArgument.getId(c, "screen");
        return id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) ? id.getPath() : id.toString();   // 이름공간을 안 적으면 낱개 화면
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> size(String name) {
        return Commands.argument(name, IntegerArgumentType.integer(SyncLimits.MIN_DISPLAY_SIZE, SyncLimits.MAX_DISPLAY_SIZE));
    }

    private static int width(CommandContext<CommandSourceStack> c) { return IntegerArgumentType.getInteger(c, "width"); }

    private static int height(CommandContext<CommandSourceStack> c) { return IntegerArgumentType.getInteger(c, "height"); }

    private static List<Display> displays(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        List<Display> out = new ArrayList<>();
        for (Entity e : EntityArgument.getEntities(c, "entities")) if (e instanceof Display d) out.add(d);
        return out;
    }

    /** @param at 없으면 명령을 친 자리 @param rotation (위아래, 좌우). 없으면 명령을 친 엔티티를 마주 본다 */
    private static int spawn(CommandContext<CommandSourceStack> c, int width, int height, Vec3 at, Vec2 rotation) throws CommandSyntaxException {
        CommandSourceStack src = c.getSource();
        String ui = screen(c);
        Msg why = DisplayContent.problem(ui, width, height, Map.of());
        if (why != null) {
            fail(src, why);
            return 0;
        }
        Vec3 pos = at != null ? at : src.getPosition();
        if (!Level.isInSpawnableBounds(BlockPos.containing(pos))) throw BAD_POSITION.create();
        Display d = EntityTypes.ITEM_DISPLAY.create(src.getLevel(), EntitySpawnReason.COMMAND);
        float yaw = rotation != null ? rotation.y : src.getEntity() != null ? Mth.wrapDegrees(src.getRotation().y + 180) : 0;
        d.snapTo(pos.x, pos.y, pos.z, yaw, rotation != null ? rotation.x : 0);
        ServerSync.setDisplay(d, new DisplayContent(ui, width, height, Map.of()));
        if (!src.getLevel().addFreshEntity(d)) throw NOT_ADDED.create();                 // 다른 모드가 막았다
        reply(src, I18n.msg("better_uiux.server.cmd.display_spawned", ui, width, height));
        noteUnknown(src, ui);
        return 1;
    }

    /** 여는 값은 그대로 둔다. {@code width} 가 0 이면 크기도. */
    private static int set(CommandContext<CommandSourceStack> c, int width, int height) throws CommandSyntaxException {
        String ui = screen(c);
        Msg why = DisplayContent.problem(ui, DisplayContent.DEFAULT_WIDTH, DisplayContent.DEFAULT_HEIGHT, Map.of());
        if (why != null) {
            fail(c.getSource(), why);
            return 0;
        }
        List<Display> targets = displays(c);
        for (Display d : targets) {
            DisplayContent old = ServerSync.display(d), base = old == null ? DisplayContent.of(ui) : old;
            ServerSync.setDisplay(d, new DisplayContent(ui, width > 0 ? width : base.width(), height > 0 ? height : base.height(), base.params()));
        }
        if (targets.isEmpty()) {
            fail(c.getSource(), I18n.msg("better_uiux.server.cmd.display_not_display"));
            return 0;
        }
        reply(c.getSource(), I18n.msg("better_uiux.server.cmd.display_set", ui, targets.size()));
        noteUnknown(c.getSource(), ui);
        return targets.size();
    }

    /** 오타를 알아채게: 서버가 배포하지 않는 화면이면 알린다(플레이어가 직접 가진 팩일 수도 있어 막지는 않는다). */
    private static void noteUnknown(CommandSourceStack src, String ui) {
        if (!screens().contains(ui)) reply(src, I18n.msg("better_uiux.server.cmd.display_unknown_screen", ui));
    }

    /** 명령을 친 쪽(다른 언어의 클라이언트일 수 있다)이 자기 언어로 보도록 번역 컴포넌트로 보낸다. */
    private static void reply(CommandSourceStack src, dev.magyul.betteruiux.core.i18n.Msg msg) {
        src.sendSuccess(() -> Component.literal("[better-uiux] ").append(McI18n.component(msg)), false);
    }

    /** 실패 답: 빨갛게, {@code sendCommandFeedback} 이 꺼져도 보인다(code-issues 8.16-2). */
    private static void fail(CommandSourceStack src, dev.magyul.betteruiux.core.i18n.Msg msg) {
        src.sendFailure(Component.literal("[better-uiux] ").append(McI18n.component(msg)));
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
