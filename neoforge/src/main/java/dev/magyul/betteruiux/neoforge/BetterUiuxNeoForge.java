package dev.magyul.betteruiux.neoforge;

import dev.magyul.betteruiux.mc26.sync.Perms;
import dev.magyul.betteruiux.mc26.sync.ServerCommands;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;
import dev.magyul.betteruiux.mc26.sync.ConsentPayload;
import dev.magyul.betteruiux.mc26.sync.ServerConsent;
import dev.magyul.betteruiux.mc26.sync.ServerSync;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import dev.magyul.betteruiux.mc26.sync.SyncPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * NeoForge 공통 진입점(전용 서버/클라이언트 모두). 서버 동기화 채널을 등록한다.
 * 채널은 {@code optional()} 이라 이 모드가 없는 클라이언트도 이 서버에 접속할 수 있다(그 클라이언트에는 서버 기능만 꺼진다).
 */
@Mod(BetterUiuxNeoForgeClient.MOD_ID)
public final class BetterUiuxNeoForge {
    private static java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> modRoots;

    /** 모드들의 {@code uiux} 리소스 폴더(→ {@code <modid>:<폴더>} 팩). 클라이언트는 직접 열고, 서버는 없는 클라이언트에 배포한다. */
    public static synchronized java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> modRoots() {
        if (modRoots == null) {
            java.util.List<dev.magyul.betteruiux.core.doc.source.UiPacks.ModRoot> out = new java.util.ArrayList<>();
            for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
                if (info.getMods().isEmpty()) continue;
                var contents = info.getFile().getContents();
                boolean[] hasUiux = {false};
                contents.visitContent("uiux", (path, resource) -> hasUiux[0] = true);   // uiux/ 가 있는 모드만 연다
                if (hasUiux[0]) out.addAll(dev.magyul.betteruiux.mc26.PackRoots.fromContentRoots(info.getMods().get(0).getModId(), contents.getContentRoots()));
            }
            modRoots = java.util.List.copyOf(out);
        }
        return modRoots;
    }

    public BetterUiuxNeoForge(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1").optional();
            // 같은 채널 id 를 양방향으로 한 번만 등록한다(방향은 flow 로 구분).
            r.playBidirectional(SyncPayload.TYPE, SyncPayload.CODEC,
                    // 이 버전의 인자 순서: (서버가 받을 때, 클라이언트가 받을 때). 바뀌면 서버에서 클라이언트 클래스가 불려 바로 드러난다.
                    (payload, ctx) -> ctx.enqueueWork(() -> ServerSync.onPayload((ServerPlayer) ctx.player(), payload)),
                    (payload, ctx) -> ctx.enqueueWork(() -> NeoClientHooks.onPayload(payload)));
            // 스크립트 동의(설정 단계: 월드에 들어오기 전). 서버가 받을 때는 답, 클라이언트가 받을 때는 요청이다.
            r.configurationBidirectional(ConsentPayload.TYPE, ConsentPayload.CODEC,
                    (payload, ctx) -> ctx.enqueueWork(() -> {
                        if (ServerConsent.onReply((ServerCommonPacketListenerImpl) ctx.listener(), payload.data())) ctx.finishCurrentTask(ServerConsent.TASK);
                    }),
                    (payload, ctx) -> NeoClientHooks.onConsent(payload, ctx));
        });
        // 설정 단계가 시작될 때: [server] scripts 를 켰으면 묻고, requireMod 면 이 모드가 없는 클라이언트를 내보낸다.
        modBus.addListener((RegisterConfigurationTasksEvent e) -> {
            if (!(e.getListener() instanceof ServerCommonPacketListenerImpl listener)) return;
            ServerConsent.Task task = ServerConsent.configure(listener, net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer(),
                    e.getListener().hasChannel(ConsentPayload.TYPE));
            if (task != null) e.register(task);
        });
        // 서버의 UI 팩(uiuxpacks/ 와 모드의 uiux/): 이 팩이 없는 클라이언트에 배포한다.
        ServerSync.setPackSources(FMLPaths.GAMEDIR.get().resolve("uiuxpacks"), modRoots());
        // 권한: NeoForge PermissionAPI 노드를 등록한다(권한 플러그인이 값을 주지 않으면 기본 권한 레벨).
        java.util.Map<Perms.Node, PermissionNode<Boolean>> nodes = new java.util.EnumMap<>(Perms.Node.class);
        for (Perms.Node n : Perms.Node.values()) {
            nodes.put(n, new PermissionNode<>(n.id, PermissionTypes.BOOLEAN, (player, uuid, ctx) -> player != null && Perms.byLevel(player, n)));
        }
        NeoForge.EVENT_BUS.addListener((PermissionGatherEvent.Nodes e) -> e.addNodes(new java.util.ArrayList<PermissionNode<?>>(nodes.values())));
        Perms.setChecker((player, node) -> PermissionAPI.getPermission(player, nodes.get(node)));
        ServerCommands.registerDemoActions();
        ServerSync.setSender((player, payload) -> {
            if (player.connection.hasChannel(SyncPayload.TYPE)) PacketDistributor.sendToPlayer(player, payload);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerSync.onJoin(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerSync.onDisconnect(p);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> ServerSync.tick());
        // 월드에 놓인 UI(F13d): 플레이어가 Display 엔티티를 보기 시작하면 붙은 UI 를 알린다
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerSync.onStartTracking(p, e.getTarget());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StopTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ServerSync.onStopTracking(p, e.getTarget());
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> ServerCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent e) -> ServerSync.loadBundle(FMLPaths.CONFIGDIR.get().resolve("better-uiux")));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> ServerSync.onServerStopped());
    }
}
