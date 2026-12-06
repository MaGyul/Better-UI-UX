package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.config.ConfigScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 위키 미리보기 이미지(F11h, D38): 고정 시드의 일반 월드(숲·물가·마을)에서 기능별 화면을 찍어 {@code wiki/images/<쪽>-<이름>.png}(1280x720)로 쓴다.
 * 검사하지 않고 그림만 만든다. 전체 GameTest 에서는 빠지고 {@code ./gradlew :fabric:runClientGameTest -PgameTests=WikiShots} 로만 돈다(영어 UI).
 * UI 가 바뀌면 다시 돌려 같은 구도로 다시 찍는다. 설정 파일은 끝나면 되돌린다.
 */
@SuppressWarnings("UnstableApiUsage")
public class WikiShotsClientGameTest implements FabricClientGameTest {
    /** 시드 1234567: 처음 찾은 마을(608, -240)의 남쪽 40 블록 위에서 북쪽을 보면 숲·물가·모래·마을이 한 화면에 든다(2026-12-06 조사). */
    private static final String SEED = "1234567";
    private static final int CAM_X = 608, CAM_Z = -200;
    private static final float CAM_YAW = 180, CAM_PITCH = 20;
    private static final int OUT_W = 1280, OUT_H = 720;

    private Path base, out;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        out = Path.of(System.getProperty("betteruiux.wikiImages", "wiki-images"));
        Path cfg = base.resolve("config.toml");
        String saved = read(cfg);
        try {
            Files.createDirectories(out);
            Files.createDirectories(base.resolve("ui"));
            Files.createDirectories(base.resolve("images"));
            writeFixtures(ctx);
            config(Map.of("scripting.enabled", "true", "hotReload.enabled", "true", "editor.enabled", "true", "screens.enabled", "true", "screens.packs", "\"better_uiux:vanilla\""));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            try (TestSingleplayerContext world = ctx.worldBuilder().adjustSettings(s -> {
                s.setWorldType(s.getNormalPresetList().get(0));
                s.setSeed(SEED);
                s.setGenerateStructures(true);
            }).create()) {
                world.getConnection().waitForChunksRender();
                stage(ctx, world);
                inventory(ctx, world);
                chest(ctx, world);
                slideMenu(ctx);
                hud(ctx);
                builtInTags(ctx);
                media(ctx);
                shaders(ctx);
                mcViewer(ctx);
                editor(ctx);
                errorOverlay(ctx);
                configuration(ctx);
            }
            title(ctx);                                                      // 월드 생성 중이 아니라 끝에(첫 실행의 무거운 부하에서 스크립트가 시간 초과로 오류 화면을 띄운다)
            config(Map.of("screens.enabled", "false"));
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));      // GameTest 는 바닐라 타이틀 화면에서 끝나야 한다
            ctx.waitFor(mc -> mc.gui.screen() instanceof TitleScreen);
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            try {
                if (saved == null) Files.deleteIfExists(cfg);
                else Files.writeString(cfg, saved);
            } catch (IOException e) {
                System.err.println("[wiki-shots] config.toml 을 되돌리지 못했다: " + e);
            }
        }
    }

    // ---- 장면 ----

    /** 카메라 자리: 공중에 떠서(서바이벌 비행) 마을 쪽을 본다. 시각·날씨 고정. */
    private static void stage(ClientGameTestContext ctx, TestSingleplayerContext world) {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(3);                                    // 1920x1080 에서 640x360: 큰 화면도 들어가고 1280x720 으로 줄여도 읽힌다
            mc.resizeGui();
        });
        world.getServer().runCommand("time set 1000");
        world.getServer().runCommand("weather clear");
        world.getServer().runCommand("gamemode survival @a");
        int y = world.getServer().computeOnServer(server -> {
            server.overworld().getChunk(CAM_X >> 4, CAM_Z >> 4);
            return server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, CAM_X, CAM_Z);
        });
        world.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
        world.getServer().runCommand("tp @a " + CAM_X + " " + (y + 12) + " " + CAM_Z + " " + CAM_YAW + " " + CAM_PITCH);
        world.getServer().runCommand("clear @a");
        for (String item : new String[] {"diamond_sword", "iron_pickaxe", "bow", "arrow 32", "torch 48", "bread 12", "oak_log 24", "cobblestone 64",
                "map", "shield"}) {
            world.getServer().runCommand("give @a minecraft:" + item);
        }
        world.getServer().runOnServer(server -> {                          // 손은 비운다(칼이 화면을 가리지 않게): 첫 칸을 가방으로
            var inv = player(server).getInventory();
            inv.setItem(17, inv.getItem(0));
            inv.setItem(0, ItemStack.EMPTY);
        });
        world.getConnection().waitForChunksRender();
        waitMillis(ctx, 15000);                                              // 일반 월드는 주변 청크를 만드는 동안 FPS 가 크게 떨어진다(애니메이션이 덜 끝난 채 찍힌다)
    }

    private void title(ClientGameTestContext ctx) {
        for (int i = 0; i < 3; i++) {
            ctx.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
            waitDoc(ctx, mc -> "minecraft:title".equals(replaced(mc)));
            waitMillis(ctx, 1500);
            if (!ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.errorPanelOpen())) break;
        }
        shot(ctx, "Replacing-Vanilla-Screens-title");
    }

    private void inventory(ClientGameTestContext ctx, TestSingleplayerContext world) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
        waitDoc(ctx, mc -> "minecraft:inventory".equals(replaced(mc)));
        waitMillis(ctx, 600);
        shot(ctx, "Replacing-Vanilla-Screens-inventory");
        close(ctx);
    }

    private void chest(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            SimpleContainer box = new SimpleContainer(27);
            Object[][] items = {{Items.GOLDEN_APPLE, 3}, {Items.EMERALD, 17}, {Items.ENCHANTED_BOOK, 1}, {Items.IRON_INGOT, 24}, {Items.REDSTONE, 40},
                    {Items.OAK_SAPLING, 6}, {Items.LANTERN, 4}, {Items.CAKE, 1}, {Items.DIAMOND, 9}};
            int[] at = {0, 2, 4, 9, 11, 13, 15, 22, 26};
            for (int i = 0; i < items.length; i++) box.setItem(at[i], new ItemStack((net.minecraft.world.item.Item) items[i][0], (Integer) items[i][1]));
            player(server).openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, box), Component.literal("Chest")));
        });
        waitDoc(ctx, mc -> replaced(mc) != null && replaced(mc).startsWith("minecraft:container/generic_9x3"));
        waitMillis(ctx, 600);
        shot(ctx, "Replacing-Vanilla-Screens-chest");
        close(ctx);
    }

    private void slideMenu(ClientGameTestContext ctx) {
        config(Map.of("screens.packs", "\"better_uiux:slide_menu\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> mc.pauseGame(false));
        waitDoc(ctx, mc -> "minecraft:pause".equals(replaced(mc)));
        waitMillis(ctx, 2500);
        shot(ctx, "Home-slide-menu");
        close(ctx);
        config(Map.of("screens.packs", "\"better_uiux:vanilla\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
    }

    private void hud(ClientGameTestContext ctx) {
        config(Map.of("hud.ids", "\"wiki_hud\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        waitMillis(ctx, 1500);
        shot(ctx, "HUD-demo");
        config(Map.of("hud.ids", "\"\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.waitTicks(5);
    }

    private void builtInTags(ClientGameTestContext ctx) {
        openId(ctx, "better_uiux:api_demo/extras");
        waitMillis(ctx, 800);
        shot(ctx, "Built-in-Tags-widgets");
        close(ctx);
    }

    private void media(ClientGameTestContext ctx) {
        openUi(ctx, "wiki_media", false);
        waitMillis(ctx, 2500);
        shot(ctx, "Images-Video-Audio-player");
        close(ctx);
    }

    private void shaders(ClientGameTestContext ctx) {
        // 예제 팩은 애드온 jar 의 uiux/shader_demo. 개발 실행에서는 애드온이 모드로 잡히지 않으므로 클래스패스에서 팩 폴더로 옮긴다(ShaderProto 와 같다)
        Path demo = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/shader_demo");
        try {
            for (String f : new String[] {"manifest.json", "index.uiml", "fx/flow.fsh", "fx/water.fsh", "fx/spotlight.fsh", "fx/border.fsh", "fx/ripple.fsh",
                    "fx/wave.fsh", "fx/dissolve.fsh", "fx/mask.fsh"}) {
                try (InputStream in = WikiShotsClientGameTest.class.getClassLoader().getResourceAsStream("uiux/shader_demo/" + f)) {
                    if (in == null) throw new AssertionError("애드온 리소스에 예제 팩 파일이 없다: " + f);
                    Files.createDirectories(demo.resolve(f).getParent());
                    Files.write(demo.resolve(f), in.readAllBytes());
                }
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        ctx.runOnClient(mc -> UiApi.open("packs:shader_demo/index"));
        waitDoc(ctx, mc -> mc.gui.screen() instanceof UiScreen);
        int[] spot = ctx.computeOnClient(mc -> {                             // "빛이 마우스를 따라온다" 칸 위에 마우스
            var e = doc(mc).query("#spot");
            return new int[] {e.x() + e.width() * 2 / 3, e.y() + e.height() / 3};
        });
        double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(spot[0] * gs, spot[1] * gs);
        waitMillis(ctx, 1500);
        shot(ctx, "Shaders-demo");
        close(ctx);
    }

    private void mcViewer(ClientGameTestContext ctx) {
        openUi(ctx, "wiki_mcv", false);
        ctx.waitTicks(80);                                                   // 스크립트 런타임 준비와 월드 만들기는 비동기
        shot(ctx, "MC-Viewer-scene");
        close(ctx);
    }

    private void editor(ClientGameTestContext ctx) {
        openUi(ctx, "wiki_card", true);
        ctx.runOnClient(mc -> {
            var ed = ((UiScreen) mc.gui.screen()).editor();
            int idx = ed.document().layout().children.stream().filter(b -> "card".equals(b.id())).findFirst().orElseThrow().node.sourceIndex();
            ed.select(idx);
        });
        waitMillis(ctx, 500);
        shot(ctx, "In-Game-Editor-editing");
        close(ctx);
    }

    private void errorOverlay(ClientGameTestContext ctx) {
        openUi(ctx, "wiki_err", false);
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.errorPanelOpen());
        waitMillis(ctx, 400);
        shot(ctx, "Error-Overlay-panel");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(5);
        close(ctx);
    }

    private void configuration(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(ConfigScreen.create(null)));
        waitDoc(ctx, mc -> mc.gui.screen() instanceof UiScreen s && ConfigScreen.SCREEN_ID.equals(s.uiId()));
        waitMillis(ctx, 600);
        shot(ctx, "Configuration-screen");
        close(ctx);
    }

    // ---- 파일 ----

    private void writeFixtures(ClientGameTestContext ctx) throws IOException {
        copy(ctx, "/assets/better_uiux/images/demo.mp4", base.resolve("images/wiki_demo.mp4"));
        copy(ctx, "/assets/better_uiux/images/demo.png", base.resolve("images/wiki_demo.png"));
        Files.writeString(base.resolve("ui/wiki_media.uiml"), """
                <screen>
                  <style>
                    .card { background: #101018D0; border-radius: 8; padding: 10; gap: 8; }
                    .title { font-size: 1.5em; color: #FFE080; }
                  </style>
                  <column class="card" anchor="center" width="360">
                    <label class="title" text="Video, image and sound"/>
                    <video src="file:wiki_demo.mp4" poster="file:wiki_demo.png" controls="" autoplay="true" loop="true" muted="true" width="fill" height="180"/>
                    <row gap="8">
                      <image src="file:wiki_demo.png" width="96" height="54" border-radius="6"/>
                      <column gap="4" width="fill">
                        <label text="&lt;video&gt;, &lt;image&gt; and &lt;audio&gt; with controls"/>
                        <label text="MP4, WebM, PNG, GIF, OGG, MP3 ..." color="#A0A0B0"/>
                      </column>
                    </row>
                  </column>
                </screen>
                """);
        Files.writeString(base.resolve("ui/wiki_mcv.uiml"), """
                <screen>
                  <script src="wiki_mcv.uijs"/>
                  <style>.card { background: #101018D0; border-radius: 8; padding: 8; gap: 6; }</style>
                  <column class="card" anchor="center">
                    <label text="&lt;mc-viewer&gt;: a tiny world inside the UI"/>
                    <mc-viewer id="view" width="300" height="200"/>
                  </column>
                </screen>
                """);
        Files.writeString(base.resolve("ui/wiki_mcv.uijs"), """
                function onInit() {
                  var w = mcv.createWorld(9, 7, 9, '#view');
                  w.fill(0, 0, 0, 8, 0, 8, 'grass_block');
                  w.fill(2, 1, 2, 6, 3, 6, 'oak_planks');
                  w.fill(3, 1, 3, 5, 3, 5, 'air');
                  w.fill(2, 1, 2, 2, 3, 2, 'oak_log');
                  w.fill(6, 1, 2, 6, 3, 2, 'oak_log');
                  w.fill(2, 1, 6, 2, 3, 6, 'oak_log');
                  w.fill(6, 1, 6, 6, 3, 6, 'oak_log');
                  w.fill(2, 4, 2, 6, 4, 6, 'spruce_slab');
                  w.setBlock(4, 1, 6, 'oak_door[facing=south,half=lower]');
                  w.setBlock(4, 2, 6, 'oak_door[facing=south,half=upper]');
                  w.setBlock(2, 2, 4, 'glass_pane[north=true,south=true]');
                  w.setBlock(6, 2, 4, 'glass_pane[north=true,south=true]');
                  w.setBlock(7, 1, 7, 'poppy');
                  w.setBlock(1, 1, 7, 'dandelion');
                  w.setBlock(7, 1, 1, 'oak_leaves[persistent=true]');
                  w.spawnEntity(1.5, 1, 4.5, 'sheep');
                  var cam = w.getCamera();
                  cam.setYaw(215); cam.setPitch(28); cam.setZoom(1.1);
                }
                """);
        Files.writeString(base.resolve("ui/wiki_card.uiml"), """
                <screen>
                  <style>
                    #card { background: #182030E0; border-radius: 10; padding: 12; gap: 8; }
                    .title { font-size: 1.5em; color: #80D0FF; }
                  </style>
                  <column id="card" anchor="center" width="260">
                    <label class="title" text="Welcome back!"/>
                    <label text="Pick up where you left off." color="#B0B8C8"/>
                    <progress width="fill" height="8" value="0.65" max="1" bar-color="#50C878FF"/>
                    <row gap="6">
                      <button text="Continue" width="114"/>
                      <button text="Settings" width="114"/>
                    </row>
                  </column>
                </screen>
                """);
        Files.writeString(base.resolve("ui/wiki_hud.uiml"), """
                <hud>
                  <style>
                    .box { background: #101018A0; padding: 4; border-radius: 4; }
                  </style>
                  <column class="box" anchor="top-left" margin="6" gap="3" width="132">
                    <progress width="fill" height="9" value="{player.health}" max="{player.maxHealth}" bar-color="#E04040FF"/>
                    <progress width="fill" height="7" value="{player.food}" max="20" bar-color="#D0A040FF"/>
                    <label text="{player.x}, {player.y}, {player.z}"/>
                  </column>
                </hud>
                """);
        Files.writeString(base.resolve("ui/wiki_err.uiml"), "<screen>\n  <column anchor=\"center\">\n    <label text=\"Hello\">\n  </column>\n</screen>\n");
    }

    private static void copy(ClientGameTestContext ctx, String resource, Path to) {
        for (int i = 0; ; i++) {
            try (InputStream in = WikiShotsClientGameTest.class.getResourceAsStream(resource)) {
                if (in == null) throw new AssertionError("리소스 없음: " + resource);
                Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (IOException e) {
                if (i >= 20) throw new AssertionError("복사하지 못했다: " + to + ": " + e, e);
                ctx.waitTicks(5);
            }
        }
    }

    /** 찍어서 1280x720 으로 줄여 위키 그림 폴더에 쓴다. */
    private void shot(ClientGameTestContext ctx, String name) {
        ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));     // 발전 과제 알림 같은 채팅을 지운다
        ctx.waitTicks(2);
        Path raw = ctx.takeScreenshot("wiki-" + name);
        try {
            BufferedImage src = ImageIO.read(raw.toFile());
            BufferedImage dst = new BufferedImage(OUT_W, OUT_H, BufferedImage.TYPE_INT_RGB);
            var g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, OUT_W, OUT_H, null);
            g.dispose();
            Path to = out.resolve(name + ".png");
            ImageIO.write(quantize(dst), "png", to.toFile());                 // 256 색 팔레트 PNG: 한 장 약 0.2~0.5MB(트루컬러는 0.5~1.3MB)
            System.out.println("[wiki-shots] " + to + " " + Files.size(to) / 1024 + " KB");
        } catch (IOException e) {
            throw new AssertionError("그림을 쓰지 못했다: " + name + ": " + e, e);
        }
    }

    /** 256 색으로 줄인다(5비트 히스토그램의 median cut + 반 세기 Floyd–Steinberg 디더링). 위키 저장소가 커지지 않게. */
    static BufferedImage quantize(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int[] hist = new int[32768];
        for (int p : px) hist[((p >> 19) & 31) << 10 | ((p >> 11) & 31) << 5 | ((p >> 3) & 31)]++;
        java.util.List<int[]> boxes = new java.util.ArrayList<>();          // 상자: 히스토그램 칸 번호 목록
        int[] all = java.util.stream.IntStream.range(0, 32768).filter(i -> hist[i] > 0).toArray();
        boxes.add(all);
        while (boxes.size() < 256) {
            int best = -1, bestRange = 0, bestCh = 0;
            for (int b = 0; b < boxes.size(); b++) {
                int[] box = boxes.get(b);
                if (box.length < 2) continue;
                for (int ch = 0; ch < 3; ch++) {
                    int lo = 31, hi = 0, sh = 10 - ch * 5;
                    for (int c : box) { int v = (c >> sh) & 31; lo = Math.min(lo, v); hi = Math.max(hi, v); }
                    if (hi - lo > bestRange) { bestRange = hi - lo; best = b; bestCh = ch; }
                }
            }
            if (best < 0) break;
            int sh = 10 - bestCh * 5;
            int[] box = boxes.remove(best);
            Integer[] sorted = java.util.Arrays.stream(box).boxed().sorted(java.util.Comparator.comparingInt(c -> (c >> sh) & 31)).toArray(Integer[]::new);
            long total = 0, half = 0;
            for (int c : box) total += hist[c];
            int cut = 0;
            while (cut < sorted.length - 1 && (half += hist[sorted[cut]]) < total / 2) cut++;
            cut = Math.max(1, Math.min(sorted.length - 1, cut));
            boxes.add(java.util.Arrays.stream(sorted, 0, cut).mapToInt(Integer::intValue).toArray());
            boxes.add(java.util.Arrays.stream(sorted, cut, sorted.length).mapToInt(Integer::intValue).toArray());
        }
        int n = boxes.size();
        byte[] r = new byte[n], g = new byte[n], b = new byte[n];
        int[][] pal = new int[n][3];
        for (int i = 0; i < n; i++) {
            long sr = 0, sg = 0, sb = 0, cnt = 0;
            for (int c : boxes.get(i)) {
                long k = hist[c];
                sr += k * (((c >> 10) & 31) * 8 + 4); sg += k * (((c >> 5) & 31) * 8 + 4); sb += k * ((c & 31) * 8 + 4); cnt += k;
            }
            pal[i][0] = (int) (sr / cnt); pal[i][1] = (int) (sg / cnt); pal[i][2] = (int) (sb / cnt);
            r[i] = (byte) pal[i][0]; g[i] = (byte) pal[i][1]; b[i] = (byte) pal[i][2];
        }
        int[] near = new int[32768];                                          // 칸 → 가장 가까운 팔레트 색(디더링한 값도 이 표로 찾는다)
        java.util.Arrays.fill(near, -1);
        java.awt.image.IndexColorModel cm = new java.awt.image.IndexColorModel(8, n, r, g, b);
        BufferedImage outImg = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, cm);
        var raster = outImg.getRaster();
        float[] err = new float[(w + 2) * 3 * 2];                             // 두 줄치 오차
        for (int y = 0; y < h; y++) {
            int cur = (y & 1) * (w + 2) * 3, nxt = ((y + 1) & 1) * (w + 2) * 3;
            java.util.Arrays.fill(err, nxt, nxt + (w + 2) * 3, 0);
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                int e = cur + (x + 1) * 3;
                int cr = clamp(((p >> 16) & 255) + Math.round(err[e])), cg = clamp(((p >> 8) & 255) + Math.round(err[e + 1])), cb = clamp((p & 255) + Math.round(err[e + 2]));
                int key = (cr >> 3) << 10 | (cg >> 3) << 5 | (cb >> 3);
                int idx = near[key];
                if (idx < 0) {
                    int bd = Integer.MAX_VALUE;
                    for (int i = 0; i < n; i++) {
                        int dr = pal[i][0] - cr, dg = pal[i][1] - cg, db = pal[i][2] - cb, d = dr * dr * 2 + dg * dg * 4 + db * db * 3;
                        if (d < bd) { bd = d; idx = i; }
                    }
                    near[key] = idx;
                }
                raster.setSample(x, y, 0, idx);
                float er = (cr - pal[idx][0]) * 0.5f, eg = (cg - pal[idx][1]) * 0.5f, eb = (cb - pal[idx][2]) * 0.5f;   // 반만 퍼뜨린다: 띠는 줄고 파일은 덜 커진다
                float[] q = {er, eg, eb};
                for (int c = 0; c < 3; c++) {
                    err[e + 3 + c] += q[c] * 7 / 16;
                    err[nxt + x * 3 + c] += q[c] * 3 / 16;
                    err[nxt + (x + 1) * 3 + c] += q[c] * 5 / 16;
                    err[nxt + (x + 2) * 3 + c] += q[c] / 16;
                }
            }
        }
        return outImg;
    }

    private static int clamp(int v) { return v < 0 ? 0 : Math.min(255, v); }

    // ---- 도우미 ----

    private void openUi(ClientGameTestContext ctx, String id, boolean edit) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, edit));
        waitDoc(ctx, mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id) && (!edit || s.editor() != null));
    }

    private static void openId(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiApi.open(id));
        waitDoc(ctx, mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id));
    }

    private static void close(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitFor(mc -> mc.gui.screen() == null);
        ctx.waitTicks(5);
    }

    private static void waitDoc(ClientGameTestContext ctx, Predicate<Minecraft> cond) {
        ctx.waitFor(mc -> cond.test(mc) && doc(mc) != null && !doc(mc).layoutPending(), 600);
    }

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiHostScreen h ? h.document() : null; }

    private static String replaced(Minecraft mc) { return mc.gui.screen() instanceof UiHostScreen h ? h.replacedScreenId() : null; }

    private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().get(0); }

    /** 애니메이션은 실제 시간으로 흐르므로 시간을 기다린다. */
    private static void waitMillis(ClientGameTestContext ctx, long ms) {
        long end = System.nanoTime() + ms * 1_000_000L;
        while (System.nanoTime() < end) ctx.waitTick();
    }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static String read(Path f) {
        try {
            return Files.isRegularFile(f) ? Files.readString(f) : null;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
