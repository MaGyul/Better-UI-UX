package dev.magyul.betteruiux.fabric;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.sync.SyncPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric 클라이언트 진입점. 현재: {@code /uiux open <id>} 로 XML 화면을 연다. */
public final class BetterUiuxFabricClient implements ClientModInitializer {
    public static final String MOD_ID = "better_uiux";

    @Override
    public void onInitializeClient() {
        Path baseDir = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        // UI 팩: <게임 폴더>/uiuxpacks 의 폴더/zip(packs:<이름>)과 모드 리소스의 uiux/<폴더>(<modid>:<폴더>)
        UiApi.init(baseDir, FabricLoader.getInstance().getGameDir().resolve("uiuxpacks"), BetterUiuxFabric.modRoots());
        // 스크립트 동의: 서버가 설정 단계에서 물으면 확인 창을 띄우고(또는 기억한 선택으로) 답한다.
        // (개발용 -Dbetteruiux.noclientsync=true 는 이 채널도 받지 않는다: 이 모드가 없는 클라이언트 흉내)
        if (!Boolean.getBoolean("betteruiux.noclientsync")) {
            net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking.registerGlobalReceiver(dev.magyul.betteruiux.mc26.sync.ConsentPayload.TYPE,
                    (payload, context) -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.onRequest(payload.data(), context.packetListener(), null,
                            reply -> context.responseSender().sendPacket(new dev.magyul.betteruiux.mc26.sync.ConsentPayload(reply))));
        }
        // 이번 접속의 동의(요청을 받았나, 허용했나)는 새 접속(로그인)이 시작될 때와 설정 단계에서 끊길 때 지운다(play 단계의 끊김은 ClientSync.onDisconnect).
        net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents.INIT.register(          // 새 접속(설정 단계로 되돌리는 것은 아니다)
                (handler, client) -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.onConnectionStart());
        net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents.DISCONNECT.register(
                (handler, client) -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.onDisconnect());
        // <mc-viewer>: 가상 월드를 GUI Picture-in-Picture 로 그리는 렌더러를 등록한다.
        net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry.register(ctx -> new dev.magyul.betteruiux.mc26.viewer.McViewerPip());
        // UI Display(F13): 표면을 그리는 두 번째 GuiRenderer. Fabric API 는 등록된 PiP 렌더러를 주 GuiRenderer 에만 넣어 주므로 여기서 직접 넘긴다.
        dev.magyul.betteruiux.mc26.render.SurfaceRenderer.install((state, features) -> new net.minecraft.client.gui.render.GuiRenderer(state, features, java.util.List.of(
                new net.minecraft.client.gui.render.pip.GuiEntityRenderer(net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher()),
                new dev.magyul.betteruiux.mc26.viewer.McViewerPip())));
        dev.magyul.betteruiux.mc26.display.DisplayManager.init();
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.END_EXTRACTION.register(
                c -> dev.magyul.betteruiux.mc26.display.DisplayManager.extract(c.level(), c.camera()));
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(
                c -> dev.magyul.betteruiux.mc26.display.DisplayManager.submit(c.submitNodeCollector(), c.poseStack()));
        // 서버 동기화(채널은 공통 진입점이 등록): 접속하면 인사를 보내고, 서버 메시지는 렌더 스레드에서 처리한다.
        ClientSync.init(baseDir);
        ClientSync.setSender(ClientPlayNetworking::send);
        // 개발용(-Dbetteruiux.noclientsync=true): 서버 동기화 채널을 받지 않는 클라이언트를 흉내 낸다(이 모드가 없는 클라이언트가 접속해도 서버가 멀쩡한지 확인).
        if (!Boolean.getBoolean("betteruiux.noclientsync")) {
            ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) -> ClientSync.onPayload(payload));
        }
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(SyncPayload.TYPE) && !Boolean.getBoolean("betteruiux.noclientsync")) ClientSync.onJoin();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientSync.onDisconnect());
        // XML HUD: 설정(config.toml 의 [hud] ids)에 적은 문서를 인게임 HUD 맨 위에 그린다.
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), HudManager::render);
        // HUD 마우스 키(기본 왼쪽 Alt, 조작 설정에서 바꾼다): 누르는 동안 HUD 문서가 마우스를 받는다. 버튼·휠은 MouseHandlerMixin 이 넘긴다
        net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                dev.magyul.betteruiux.mc26.hud.HudInput.keyMapping(net.minecraft.client.KeyMapping.Category.register(dev.magyul.betteruiux.mc26.hud.HudInput.CATEGORY_ID)));
        ClientTickEvents.END_CLIENT_TICK.register(dev.magyul.betteruiux.mc26.hud.HudInput::tick);
        // 바닐라 화면 대체(Gui.setScreen mixin): 원래 화면(그림자)의 모드 이벤트를 대신 일으키고, init 직후 바닐라 위젯 목록을 다른 모드보다 먼저 찍는다.
        dev.magyul.betteruiux.mc26.screen.ScreenHooks.install(new FabricScreenHooks());
        Identifier early = Identifier.fromNamespaceAndPath(MOD_ID, "shadow_snapshot");
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register(early,
                (client, screen, w, h) -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.earlyPostInit(screen));
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.addPhaseOrdering(early, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        // 개발용 자동 열기: 타이틀 화면이 뜬 뒤 한 번만 연다(시작 시점에 열면 타이틀 화면이 덮어쓴다).
        boolean[] opened = {false};
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!opened[0] && dev.magyul.betteruiux.mc26.screen.VanillaScreens.isTitle(client.gui.screen())) {   // 대체된 타이틀도(code-issues 8.5-12)
                opened[0] = true;
                UiOpener.autoOpenIfRequested(baseDir);
            }
        });
        // 컨테이너 위에 연 화면이 게임으로 닫히면 서버에서도 닫는다. 틱 시작에서: 틱 끝은 키 처리 뒤라 같은 틱에 연 다른 상자를 닫는다(screen-replace-plan 3.2)
        ClientTickEvents.START_CLIENT_TICK.register(dev.magyul.betteruiux.mc26.screen.ContainerGuard::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> ClientSync.tick());
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.magyul.betteruiux.mc26.script.WorldStorage.tick());   // 월드별 저장소(F12a): 월드를 오가는지 본다
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.magyul.betteruiux.mc26.script.module.BuiltinModules.tick());   // require('uiux:...') 모듈의 이벤트
        dev.magyul.betteruiux.mc26.render.MediaSoundInstance.setFactory(FabricMediaSound::new);   // <video>/<audio> 소리
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.magyul.betteruiux.mc26.render.MediaPlayers.tick());   // 안 그려지는 문서의 소리 정리
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.magyul.betteruiux.mc26.display.DisplayManager.tick());   // UI Display: 월드를 나가거나 엔티티가 없어지면 닫는다
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.magyul.betteruiux.mc26.script.TypesWriter.tick());   // 스크립트 타입 정의(로딩 뒤 한 번)
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.magyul.betteruiux.mc26.bridge.GameBridge.tick());   // 편집기 브리지(개발 중일 때)
        FabricHudLayers.install();                                     // 바닐라 HUD 레이어 숨기기(<hud hide>, uiux:hud.hide)
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal("uiux")
                        .then(ClientCommands.literal("open")                         // 팩 화면 id 에는 : 와 / 가 들어가므로 word() 로는 받을 수 없다
                                .then(ClientCommands.argument("id", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(UiApi.screenIds(), builder))
                                        .executes(ctx -> {
                                            UiApi.open(StringArgumentType.getString(ctx, "id").trim());
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("bridge")                       // 편집기 브리지 상태(포트, 연결 수, 찾기 파일)
                                .executes(ctx -> UiApi.bridgeCommand()))
                        .then(ClientCommands.literal("types")                        // 스크립트 타입 정의(.d.ts)와 jsconfig.json 다시 만들기
                                .executes(ctx -> UiApi.typesCommand()))
                        .then(ClientCommands.literal("errors")                       // 최근 UI 오류(HUD, 열기 실패)를 오류 화면으로
                                .executes(ctx -> UiApi.errorsCommand()))
                        .then(ClientCommands.literal("screens")                      // 지금 화면 id, 대체 여부, 다른 모드가 붙인 위젯
                                .executes(ctx -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.command()))
                        .then(ClientCommands.literal("packs")                        // 불러온 UI 팩 목록 / 다시 찾기
                                .executes(ctx -> UiApi.packsCommand(false))
                                .then(ClientCommands.literal("reload").executes(ctx -> UiApi.packsCommand(true))))
                        .then(ClientCommands.literal("publish")                      // 평면 화면 id 또는 폴더 팩(packs:<팩>: 팩 전체를 올린다)
                                .then(ClientCommands.argument("id", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(UiApi.screenIds(), builder))
                                        .executes(ctx -> ClientSync.publishUi(StringArgumentType.getString(ctx, "id").trim()) ? 1 : 0)))
                        .then(ClientCommands.literal("consent")                      // 서버 스크립트 동의: 기억한 서버 목록 / 지우기
                                .executes(ctx -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.command(false, null))
                                .then(ClientCommands.literal("reset")
                                        .executes(ctx -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.command(true, null))
                                        .then(ClientCommands.argument("server", StringArgumentType.greedyString())
                                                .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                                        dev.magyul.betteruiux.mc26.script.ScriptConsentClient.rememberedServers(), builder))
                                                .executes(ctx -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.command(true, StringArgumentType.getString(ctx, "server"))))))
                        .then(ClientCommands.literal("editor")                       // 열린 화면 없는 빈 에디터: 안에서 편집할 화면을 고른다
                                .executes(ctx -> {
                                    UiApi.editor();
                                    return 1;
                                }))
                        .then(ClientCommands.literal("edit")                         // 팩 화면 id 에는 : 와 / 가 들어가므로 word() 로는 받을 수 없다
                                .then(ClientCommands.argument("id", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(UiApi.screenIds(), builder))
                                        .executes(ctx -> {
                                            UiApi.edit(StringArgumentType.getString(ctx, "id").trim());
                                            return 1;
                                        })))));
    }
}
