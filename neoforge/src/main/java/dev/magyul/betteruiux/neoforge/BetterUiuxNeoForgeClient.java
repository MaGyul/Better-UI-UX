package dev.magyul.betteruiux.neoforge;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.sync.SyncPayload;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge 클라이언트 진입점. 현재: {@code /uiux open <id>} 로 XML 화면을 연다. */
@Mod(value = BetterUiuxNeoForgeClient.MOD_ID, dist = Dist.CLIENT)
public final class BetterUiuxNeoForgeClient {
    public static final String MOD_ID = "better_uiux";

    public BetterUiuxNeoForgeClient(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        Path baseDir = FMLPaths.CONFIGDIR.get().resolve("better-uiux");
        // UI 팩: <게임 폴더>/uiuxpacks 의 폴더/zip(packs:<이름>)과 모드 리소스의 uiux/<폴더>(<modid>:<폴더>)
        UiApi.init(baseDir, FMLPaths.GAMEDIR.get().resolve("uiuxpacks"), BetterUiuxNeoForge.modRoots());
        // 모드 목록의 "설정" 버튼: 설정 화면(모드 팩 better_uiux:config)을 연다.
        container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                (mod, parent) -> dev.magyul.betteruiux.mc26.config.ConfigScreen.create(parent));
        // <mc-viewer>: 가상 월드를 GUI Picture-in-Picture 로 그리는 렌더러를 등록한다.
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent e) ->
                e.register(dev.magyul.betteruiux.mc26.viewer.McViewerRenderState.class, dev.magyul.betteruiux.mc26.viewer.McViewerPip::new));
        // UI Display(F13): 표면을 그리는 두 번째 GuiRenderer(PiP 렌더러는 바닐라 엔티티 것과 우리 것만).
        dev.magyul.betteruiux.mc26.render.SurfaceRenderer.install((state, features) -> new net.minecraft.client.gui.render.GuiRenderer(state, features, java.util.List.of(
                new net.neoforged.neoforge.client.gui.PictureInPictureRendererRegistration<>(net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState.class,
                        () -> new net.minecraft.client.gui.render.pip.GuiEntityRenderer(Minecraft.getInstance().getEntityRenderDispatcher())),
                new net.neoforged.neoforge.client.gui.PictureInPictureRendererRegistration<>(dev.magyul.betteruiux.mc26.viewer.McViewerRenderState.class,
                        dev.magyul.betteruiux.mc26.viewer.McViewerPip::new))));
        dev.magyul.betteruiux.mc26.display.DisplayManager.init();
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent e) ->
                dev.magyul.betteruiux.mc26.display.DisplayManager.extract(e.getLevel(), e.getCamera()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent e) ->
                dev.magyul.betteruiux.mc26.display.DisplayManager.submit(e.getSubmitNodeCollector(), e.getPoseStack()));
        // 서버 동기화(채널은 공통 진입점이 등록): 접속하면 인사를 보내고, 서버가 보낸 것은 렌더 스레드에서 처리한다.
        ClientSync.init(baseDir);
        ClientSync.setSender(p -> ClientPacketDistributor.sendToServer(p));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            var conn = Minecraft.getInstance().getConnection();
            if (conn != null && conn.hasChannel(SyncPayload.TYPE)) ClientSync.onJoin();
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientSync.onDisconnect());
        // XML HUD: 설정(config.toml 의 [hud] ids)에 적은 문서를 인게임 HUD 맨 위에 그린다.
        modBus.addListener((RegisterGuiLayersEvent e) ->
                e.registerAboveAll(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), HudManager::render));
        // HUD 마우스 키(기본 왼쪽 Alt, 조작 설정에서 바꾼다): 누르는 동안 HUD 문서가 마우스를 받는다.
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> {
            net.minecraft.client.KeyMapping.Category category = new net.minecraft.client.KeyMapping.Category(dev.magyul.betteruiux.mc26.hud.HudInput.CATEGORY_ID);
            e.registerCategory(category);
            e.register(dev.magyul.betteruiux.mc26.hud.HudInput.keyMapping(category));
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.hud.HudInput.tick(Minecraft.getInstance()));
        // 프레임 끝(GameRenderer.render 직후): GUI 를 다 그렸으니 캐시가 쓰지 않은 그라디언트 띠·셰이더 조합을 정리한다
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> dev.magyul.betteruiux.mc26.render.RenderFrames.endFrame());
        // 버튼은 바닐라 처리(마우스 잡기·화면·키 상태) 전에 오는 Pre 에서 가로챈다. 휠은 믹스인(MouseHandlerMixin)이 onScroll 처음에서 받는다:
        // MouseScrollingEvent 는 핫바 휠 값이 한 칸이 되었을 때만 불려서 한 칸보다 작은 휠을 놓친다
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre e) -> {
            if (dev.magyul.betteruiux.mc26.hud.HudInput.onButton(e.getMouseButtonInfo(), e.getAction())) e.setCanceled(true);
        });
        // 바닐라 화면 대체: 다른 모드가 화면을 바꾼 뒤(LOW)에 보고 바닐라 클래스일 때만 바꾼다. init 직후(HIGHEST) 바닐라 위젯 목록을 찍는다.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, (net.neoforged.neoforge.client.event.ScreenEvent.Opening e) -> {
            net.minecraft.client.gui.screens.Screen cur = e.getCurrentScreen();
            net.minecraft.client.gui.screens.Screen next = dev.magyul.betteruiux.mc26.screen.ScreenReplacer.intercept(e.getNewScreen());
            // 원래 화면의 init 이 이미 다른 화면을 열었으면(intercept 가 대체를 포기함) 이 열기를 취소한다. Gui.setScreen 은 Opening 전에
            // 옛 화면을 잡아 두므로, 그대로 두면 안쪽에서 연 화면을 removed() 없이 덮어쓴다(screen-replace-plan 2.1 의 3).
            if (Minecraft.getInstance().gui.screen() != cur) {
                e.setCanceled(true);
                return;
            }
            if (next != e.getNewScreen()) e.setNewScreen(next);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.client.event.ScreenEvent.Init.Post e) ->
                dev.magyul.betteruiux.mc26.screen.ScreenReplacer.earlyPostInit(e.getScreen()));
        dev.magyul.betteruiux.mc26.screen.ScreenHooks.install(new dev.magyul.betteruiux.mc26.screen.ScreenHooks.Impl() {
            @Override public void afterExtract(net.minecraft.client.gui.screens.Screen s, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float d) {
                NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.Render.Post(s, g, mx, my, d));
            }

            @Override public void foreground(net.minecraft.client.gui.screens.Screen s, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float d) {
                NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.Render.Foreground(s, g, mx, my, d));   // 레시피 책 분기(screen-replace-plan 5.15)
            }

            @Override public void removed(net.minecraft.client.gui.screens.Screen s) {
                NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.Closing(s));
            }
        });
        // 개발용 자동 열기: 타이틀 화면이 뜬 뒤 한 번만 연다.
        boolean[] opened = {false};
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            if (!opened[0] && dev.magyul.betteruiux.mc26.screen.VanillaScreens.isTitle(Minecraft.getInstance().gui.screen())) {   // 대체된 타이틀도(code-issues 8.5-12)
                opened[0] = true;
                UiOpener.autoOpenIfRequested(baseDir);
            }
        });
        NeoSmoke.install(baseDir);                                  // -Dbetteruiux.smoke=true 일 때만 동작하는 개발용 스모크
        NeoMediaSmoke.install(baseDir);                             // -Dbetteruiux.smoke.media=true 일 때만(미디어 재생 확인)
        // 컨테이너 위에 연 화면이 게임으로 닫히면 서버에서도 닫는다. 틱 시작에서: 틱 끝은 키 처리 뒤라 같은 틱에 연 다른 상자를 닫는다(screen-replace-plan 3.2)
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> dev.magyul.betteruiux.mc26.screen.ContainerGuard.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> ClientSync.tick());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.script.WorldStorage.tick());   // 월드별 저장소(F12a): 월드를 오가는지 본다
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.script.module.BuiltinModules.tick());   // require('uiux:...') 모듈의 이벤트
        dev.magyul.betteruiux.mc26.render.MediaSoundInstance.setFactory(NeoMediaSound::new);   // <video>/<audio> 소리
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.render.MediaPlayers.tick());   // 안 그려지는 문서의 소리 정리
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.display.DisplayManager.tick());   // UI Display: 월드를 나가거나 엔티티가 없어지면 닫는다
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.script.TypesWriter.tick());   // 스크립트 타입 정의(로딩 뒤 한 번)
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> dev.magyul.betteruiux.mc26.bridge.GameBridge.tick());   // 편집기 브리지(개발 중일 때)
        // 바닐라(와 모드) HUD 레이어 숨기기(<hud hide>, uiux:hud.hide)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) -> {
            if (dev.magyul.betteruiux.mc26.hud.HudLayers.hidden(e.getName())) e.setCanceled(true);
        });
        // NeoForge 는 모든 레이어를 그리기 전에 묻기 때문에 감쌀 것이 없다. 아직 그려지지 않은 바닐라 레이어도 스크립트가 숨길 수 있게 알려 준다
        java.util.Set<String> vanillaLayers = new java.util.HashSet<>();
        for (java.lang.reflect.Field f : net.neoforged.neoforge.client.gui.VanillaGuiLayers.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != Identifier.class) continue;
            try {
                vanillaLayers.add(f.get(null).toString());
            } catch (ReflectiveOperationException ignored) {
                // 읽을 수 없으면 그려진 뒤에 알게 된다
            }
        }
        // 필드 모양이 바뀌어 하나도 못 읽었으면 조용히 비지 않게 알리고, minecraft: 레이어는 그려지기 전에도 숨길 수 있게 둔다
        boolean noVanillaLayers = vanillaLayers.isEmpty();
        if (noVanillaLayers) org.slf4j.LoggerFactory.getLogger("better_uiux").warn(
                "[better-uiux] could not read NeoForge VanillaGuiLayers ids; treating every minecraft: layer as a vanilla HUD layer");
        dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.install(new dev.magyul.betteruiux.mc26.hud.HudLayers.HudHooks.Impl() {
            @Override public boolean ensureWrapped(String layer) {
                return vanillaLayers.contains(layer) || (noVanillaLayers && layer.startsWith("minecraft:"));
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) ->
                e.getDispatcher().register(Commands.literal("uiux")
                        .then(Commands.literal("open")                         // 팩 화면 id 에는 : 와 / 가 들어가므로 word() 로는 받을 수 없다
                                .then(Commands.argument("id", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(UiApi.screenIds(), builder))
                                        .executes(ctx -> {
                                            UiApi.open(StringArgumentType.getString(ctx, "id").trim());
                                            return 1;
                                        })))
                        .then(Commands.literal("bridge")                       // 편집기 브리지 상태(포트, 연결 수, 찾기 파일)
                                .executes(ctx -> UiApi.bridgeCommand()))
                        .then(Commands.literal("types")                        // 스크립트 타입 정의(.d.ts)와 jsconfig.json 다시 만들기
                                .executes(ctx -> UiApi.typesCommand()))
                        .then(Commands.literal("errors")                       // 최근 UI 오류(HUD, 열기 실패)를 오류 화면으로
                                .executes(ctx -> UiApi.errorsCommand()))
                        .then(Commands.literal("screens")                      // 지금 화면 id, 대체 여부, 다른 모드가 붙인 위젯
                                .executes(ctx -> dev.magyul.betteruiux.mc26.screen.ScreenReplacer.command()))
                        .then(Commands.literal("packs")                        // 불러온 UI 팩 목록 / 다시 찾기
                                .executes(ctx -> UiApi.packsCommand(false))
                                .then(Commands.literal("reload").executes(ctx -> UiApi.packsCommand(true))))
                        .then(Commands.literal("publish")                      // 평면 화면 id 또는 폴더 팩(packs:<팩>: 팩 전체를 올린다)
                                .then(Commands.argument("id", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(UiApi.screenIds(), builder))
                                        .executes(ctx -> ClientSync.publishUi(StringArgumentType.getString(ctx, "id").trim()) ? 1 : 0)))
                        .then(Commands.literal("consent")                      // 서버 스크립트 동의: 기억한 서버 목록 / 지우기
                                .executes(ctx -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.command(false, null))
                                .then(Commands.literal("reset")
                                        .executes(ctx -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.command(true, null))
                                        .then(Commands.argument("server", StringArgumentType.greedyString())
                                                .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                                        dev.magyul.betteruiux.mc26.script.ScriptConsentClient.rememberedServers(), builder))
                                                .executes(ctx -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.command(true, StringArgumentType.getString(ctx, "server"))))))
                        .then(Commands.literal("editor")                       // 열린 화면 없는 빈 에디터: 안에서 편집할 화면을 고른다
                                .executes(ctx -> {
                                    UiApi.editor();
                                    return 1;
                                }))
                        .then(Commands.literal("edit")                         // 팩 화면 id 에는 : 와 / 가 들어가므로 word() 로는 받을 수 없다
                                .then(Commands.argument("id", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(UiApi.screenIds(), builder))
                                        .executes(ctx -> {
                                            UiApi.edit(StringArgumentType.getString(ctx, "id").trim());
                                            return 1;
                                        })))));
    }
}
