package dev.magyul.betteruiux.fabric;

import dev.magyul.betteruiux.core.sync.SyncLimits;
import dev.magyul.betteruiux.mc26.sync.Perms;
import dev.magyul.betteruiux.mc26.sync.ServerCommands;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner;
import net.fabricmc.fabric.api.permission.v1.PermissionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionNode;
import dev.magyul.betteruiux.mc26.sync.ConsentPayload;
import dev.magyul.betteruiux.mc26.sync.ServerConsent;
import dev.magyul.betteruiux.mc26.sync.ServerSync;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import dev.magyul.betteruiux.mc26.sync.SyncPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Fabric 공통 진입점(전용 서버/클라이언트 모두). 서버 동기화 채널을 등록한다.
 * 이 모드가 없는 쪽과는 채널이 없어서 서로 아무것도 보내지 않는다(서버 기능만 꺼진다).
 */
public final class BetterUiuxFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(SyncPayload.TYPE, toPlay(SyncPayload.CODEC));
        PayloadTypeRegistry.serverboundPlay().registerLarge(SyncPayload.TYPE, toPlay(SyncPayload.CODEC), SyncLimits.MAX_MESSAGE + 8);

        // 스크립트 동의(설정 단계: 월드에 들어오기 전). 서버가 [server] scripts 를 켰으면 묻고, requireMod 면 이 모드가 없는 클라이언트를 내보낸다.
        PayloadTypeRegistry.clientboundConfiguration().register(ConsentPayload.TYPE, ConsentPayload.CODEC);
        PayloadTypeRegistry.serverboundConfiguration().register(ConsentPayload.TYPE, ConsentPayload.CODEC);
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            ServerConsent.Task task = ServerConsent.configure(handler, server, ServerConfigurationNetworking.canSend(handler, ConsentPayload.TYPE));
            if (task != null) handler.addTask(task);
        });
        ServerConfigurationNetworking.registerGlobalReceiver(ConsentPayload.TYPE, (payload, context) -> context.server().execute(() -> {
            if (ServerConsent.onReply(context.packetListener(), payload.data())) context.packetListener().completeTask(ServerConsent.TASK);
        }));
        // 설정 단계에서 끊김(다른 설정 작업 실패, 시간 초과, 킥): 그 접속의 동의 작업과 답을 잊는다(같은 계정의 다른 접속은 그대로). play 단계의 끊김은 ServerSync.onDisconnect 가 지운다.
        ServerConfigurationConnectionEvents.DISCONNECT.register((handler, server) -> ServerConsent.forget(handler.getOwner()));
        // 서버의 UI 팩(uiuxpacks/ 와 모드의 uiux/): 이 팩이 없는 클라이언트에 배포한다.
        ServerSync.setPackSources(FabricLoader.getInstance().getGameDir().resolve("uiuxpacks"), modRoots());

        ServerSync.setSender((player, payload) -> {
            if (ServerPlayNetworking.canSend(player, SyncPayload.TYPE)) ServerPlayNetworking.send(player, payload);
        });
        ServerPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) -> ServerSync.onPayload(context.player(), payload));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerSync.onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ServerSync.onDisconnect(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(server -> ServerSync.tick());
        // 월드에 놓인 UI(F13d): 플레이어가 Display 엔티티를 보기 시작하면 붙은 UI 를 알린다
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> ServerSync.onStartTracking(player, entity));
        EntityTrackingEvents.STOP_TRACKING.register((entity, player) -> ServerSync.onStopTracking(player, entity));
        // 권한: Fabric API 의 permission-api-v1(LuckPerms 등 권한 플러그인이 제공). 값이 없으면 기본 권한 레벨.
        Perms.setChecker((player, node) -> ((PermissionContextOwner) player).checkPermission(node.id, node.level));
        if (System.getProperty("betteruiux.perm.file") != null) PermissionEvents.ON_REQUEST.register(new DevPermissions());
        ServerCommands.registerDemoActions();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> ServerCommands.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> ServerSync.loadBundle(FabricLoader.getInstance().getConfigDir().resolve("better-uiux")));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ServerSync.onServerStopped());
    }

    private static java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> modRoots;

    /** 모드들의 {@code uiux} 리소스 폴더(→ {@code <modid>:<폴더>} 팩). 클라이언트는 직접 열고, 서버는 없는 클라이언트에 배포한다. */
    public static synchronized java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> modRoots() {
        if (modRoots == null) {
            java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> out = new java.util.ArrayList<>();
            for (net.fabricmc.loader.api.ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                mod.findPath("uiux").filter(java.nio.file.Files::isDirectory)
                        .ifPresent(dir -> out.add(new dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot(mod.getMetadata().getId(), dir)));
            }
            modRoots = java.util.List.copyOf(out);
        }
        return modRoots;
    }

    /** 공용 코덱(ByteBuf)을 play 단계 버퍼용 코덱으로 본다. */
    private static net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, SyncPayload> toPlay(
            net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, SyncPayload> c) {
        return net.minecraft.network.codec.StreamCodec.of((buf, v) -> c.encode(buf, v), buf -> c.decode(buf));
    }

    /**
     * 개발용 가짜 권한 제공자(-Dbetteruiux.perm.file=경로): 파일의 {@code allow <노드>} / {@code deny <노드>} 줄을 매번 읽어 답한다.
     * 권한 플러그인이 있을 때와 같은 경로(PermissionEvents.ON_REQUEST)로 확인되는지 자동 시험에서 보려는 것이다.
     */
    private static final class DevPermissions implements PermissionEvents.OnRequest {
        @Override
        public <T> T handlePermissionRequest(PermissionContext ctx, PermissionNode<T> node) {
            try {
                var file = java.nio.file.Path.of(System.getProperty("betteruiux.perm.file"));
                if (!java.nio.file.Files.exists(file)) return null;
                for (String line : java.nio.file.Files.readAllLines(file)) {
                    String[] t = line.trim().split("\\s+");
                    if (t.length == 2 && t[1].equals(node.key().toString())) return node.cast(t[0].equals("allow"));
                }
            } catch (java.io.IOException | RuntimeException e) {
                // 파일을 못 읽으면 판단하지 않는다(기본 규칙)
            }
            return null;
        }
    }
}
