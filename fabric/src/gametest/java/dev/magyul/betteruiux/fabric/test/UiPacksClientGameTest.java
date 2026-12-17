package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.edit.EditorController;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * UI 팩(manifest.json)을 실제 게임에서 확인한다: 폴더 팩 / zip 팩({@code <게임 폴더>/uiuxpacks}) / 모드 팩(이 테스트 모드의 {@code uiux/gt_modpack}),
 * 상대 경로(스타일·스크립트·이미지), 핫리로드, 에디터 저장(폴더)과 읽기 전용(zip), {@code /uiux open <팩 id>} 명령.
 * 실행: {@code ./gradlew :fabric:runClientGameTest} — 스크린샷은 {@code fabric/build/run/clientGameTest/screenshots}.
 */
@SuppressWarnings("UnstableApiUsage")
public class UiPacksClientGameTest implements FabricClientGameTest {
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        writeFixtures();
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            ctx.waitTicks(3);
            packsAreDiscovered();
            folderPackEntry(ctx);
            subfolderAndFile(ctx);
            zipAndModPacks(ctx);
            hotReload(ctx);
            editorSavesFolderPackButNotZip(ctx);
            commands(ctx);
            brokenHudRetriesOnlyOnChange(ctx);
            serverOpensPackScreens(ctx);
            consentWindow(ctx);
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
        }
    }

    // ---- 시나리오 ----

    private void packsAreDiscovered() {
        Map<String, UiPack> byId = new LinkedHashMap<>();
        for (UiPack p : UiApi.packs()) byId.put(p.id(), p);
        check(byId.containsKey("packs:gt_folder") && byId.containsKey("packs:gt_zip") && byId.containsKey("better-uiux-test:gt_modpack"),
                "세 방식의 팩이 모두 보여야 한다: " + byId.keySet());
        check(byId.get("packs:gt_folder").kind() == UiPack.Kind.FOLDER && byId.get("packs:gt_folder").writable(), "폴더 팩은 편집할 수 있다");
        check(byId.get("packs:gt_zip").kind() == UiPack.Kind.ZIP && !byId.get("packs:gt_zip").writable(), "zip 팩은 읽기 전용이다");
        check(byId.get("better-uiux-test:gt_modpack").kind() == UiPack.Kind.MOD, "모드 리소스의 uiux/<폴더> 는 모드 팩이다");
        check(!byId.containsKey("packs:gt_nomanifest"), "manifest.json 이 없는 폴더는 팩이 아니다");
        check(byId.containsKey("better_uiux:consent") && byId.get("better_uiux:consent").kind() == UiPack.Kind.MOD, "모드 자신의 팩(동의 창)도 모드 팩으로 보인다");
    }

    /** packs:<팩> 은 manifest 의 entry 를 연다. 스타일(assets/css), 스크립트(assets/js), 이미지(assets/img)는 팩 안의 상대 경로. */
    private void folderPackEntry(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_folder", "packs:gt_folder/index");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        check("#FF5555FF".equals(style(ctx, "title", "color")), "assets/css/main.uicss 의 색: " + style(ctx, "title", "color"));
        check("7".equals(style(ctx, "title", "padding")), "manifest 의 styles(base.uicss): " + style(ctx, "title", "padding"));
        ctx.waitFor(mc -> "script ok".equals(text(mc, "#status")));                    // assets/js/main.uijs 의 onInit
        ctx.waitFor(mc -> box(mc, "img") != null && box(mc, "img").w == 6 && box(mc, "img").h == 4);   // 이미지가 불려 원래 크기로 놓인다
        check("uipack://packs/gt_folder/assets/img/dot.png".equals(style(ctx, "img", "src")), "이미지 주소: " + style(ctx, "img", "src"));
        ctx.takeScreenshot("packs-1-folder-entry");
    }

    /** packs:<팩>/<폴더> 는 그 폴더의 index.uiml, packs:<팩>/<파일>.uiml 은 그 파일. 하위 폴더에서는 ../ 로 올라간다. */
    private void subfolderAndFile(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_folder/folder_test", "packs:gt_folder/folder_test/index");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        check("folder".equals(ctx.computeOnClient(mc -> text(mc, "#title"))), "folder_test/index.uiml 이 열려야 한다");
        check("#FF5555FF".equals(style(ctx, "title", "color")), "../assets/css/main.uicss: " + style(ctx, "title", "color"));
        ctx.waitFor(mc -> "script ok".equals(text(mc, "#status")));                    // ../assets/js/main.uijs
        ctx.takeScreenshot("packs-2-subfolder");

        open(ctx, "packs:gt_folder/file_test.uiml", "packs:gt_folder/file_test");
        check("file".equals(ctx.computeOnClient(mc -> text(mc, "#x"))), "file_test.uiml 이 열려야 한다");
    }

    private void zipAndModPacks(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_zip", "packs:gt_zip/index");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        check("#FF5555FF".equals(style(ctx, "title", "color")), "zip 안의 스타일: " + style(ctx, "title", "color"));
        ctx.waitFor(mc -> box(mc, "img") != null && box(mc, "img").w == 6);            // zip 안의 이미지
        ctx.takeScreenshot("packs-3-zip");

        open(ctx, "better-uiux-test:gt_modpack", "better-uiux-test:gt_modpack/index");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        check("mod pack".equals(ctx.computeOnClient(mc -> text(mc, "#title"))), "모드 팩 화면이 열려야 한다");
        check("#55FF55FF".equals(style(ctx, "title", "color")), "모드 팩의 스타일: " + style(ctx, "title", "color"));
        ctx.takeScreenshot("packs-4-mod");
    }

    /**
     * 폴더 팩은 하위 폴더의 파일을 고쳐도 바로 다시 읽는다. 자식 화면에 갔다 돌아와도 계속 다시 읽는다(code-issues 8.5-5).
     */
    private void hotReload(ClientGameTestContext ctx) {
        open(ctx, "packs:gt_folder", "packs:gt_folder/index");
        write(packs.resolve("gt_folder/assets/css/main.uicss"), "#title { color: #5555FFFF; }\n");
        ctx.waitFor(mc -> "#5555FFFF".equals(styleOf(mc, "title", "color")));
        ctx.takeScreenshot("packs-5-hot-reload");

        // 자식 화면(옵션)에 갔다 돌아와도 감시가 돈다
        UiScreen first = (UiScreen) ctx.computeOnClient(mc -> mc.gui.screen());
        ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(mc.gui.screen(), mc.options)));
        ctx.waitTicks(3);
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        ctx.waitFor(mc -> mc.gui.screen() == first);
        write(packs.resolve("gt_folder/assets/css/main.uicss"), "#title { color: #FF55FFFF; }\n");
        ctx.waitFor(mc -> "#FF55FFFF".equals(styleOf(mc, "title", "color")));
        write(packs.resolve("gt_folder/assets/css/main.uicss"), "#title { color: #5555FFFF; }\n");   // 뒤 시험이 보는 처음 색으로
        ctx.waitFor(mc -> "#5555FFFF".equals(styleOf(mc, "title", "color")));
    }

    private void editorSavesFolderPackButNotZip(ClientGameTestContext ctx) {
        openEditor(ctx, "packs:gt_folder/file_test");
        boolean saved = ctx.computeOnClient(mc -> {
            EditorController ed = ((UiScreen) mc.gui.screen()).editor();
            ed.select(ed.document().layout().children.stream().filter(b -> "x".equals(b.id())).findFirst().orElseThrow().node.sourceIndex());
            ed.add("label");
            return ed.save();
        });
        String file = read(packs.resolve("gt_folder/file_test.uiml"));
        check(saved && file.split("<label", -1).length == 3, "폴더 팩은 팩 안의 파일에 저장된다: " + file);
        ctx.takeScreenshot("packs-6-editor-folder");

        openEditor(ctx, "packs:gt_zip/index");
        String status = ctx.computeOnClient(mc -> {
            EditorController ed = ((UiScreen) mc.gui.screen()).editor();
            return ed.save() + " " + ed.status();
        });
        check(status.startsWith("false") && status.contains("읽기 전용"), "zip 팩은 저장할 수 없다: " + status);
        ctx.takeScreenshot("packs-7-editor-zip-readonly");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    /** /uiux open 은 : 와 / 가 든 팩 id 를 받는다. /uiux packs 는 목록을 보여 준다. */
    private void commands(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.player.connection.sendCommand("uiux open packs:gt_folder/folder_test/index.uiml"));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("packs:gt_folder/folder_test/index"));
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.runOnClient(mc -> mc.player.connection.sendCommand("uiux packs reload"));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> UiApi.packs().size()) >= 3, "다시 찾은 뒤에도 팩이 남아 있어야 한다");
        ctx.runOnClient(mc -> mc.player.connection.sendCommand("uiux packs"));
        ctx.waitTicks(5);
        ctx.takeScreenshot("packs-8-command-list");
    }

    /**
     * code-issues 8.5-4: 불러오지 못한 HUD({@code [hud] ids} 의 없는 id, 파싱 오류)는 매 프레임 다시 읽지 않는다. 전에는 문서가 하나도 없으면
     * 프레임마다 다시 읽어 읽기 오류(DiagnosticsHub)를 지웠다 다시 적었다(그때마다 시각이 바뀐다). 이제는 감시자가 파일 바뀜을 알릴 때만
     * 다시 읽고, 고친 파일은 그때 바로 불린다.
     */
    private void brokenHudRetriesOnlyOnChange(ClientGameTestContext ctx) {
        String id = "gt_hudretry", source = "HUD '" + id + "'";
        Path file = base.resolve("ui/" + id + ".uiml");
        try {
            Files.createDirectories(file.getParent());                    // 감시할 폴더(없는 파일을 나중에 만든다)
            Files.deleteIfExists(file);
            dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), Map.of("hud.ids", "\"" + id + "\""));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        try {
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.waitFor(mc -> lastHudError(source) != null);
            long missing = lastHudError(source).last();
            ctx.waitTicks(30);
            var still = lastHudError(source);
            // HudManager 는 보고하기 전에 그 출처를 지우므로 count() 는 늘 1 이다(code-issues 8.16-5). 다시 읽었는지는 보고 시각(last)으로 본다
            check(still != null && still.last() == missing, "없는 HUD 를 매 프레임 다시 읽지 않는다: " + missing + " → " + still);

            write(file, "<hud><label text=\"broken\"</hud>\n");                // 감시자가 알린다: 한 번 다시 읽고 파싱 오류
            ctx.waitFor(mc -> lastHudError(source) != null && lastHudError(source).last() != missing);
            ctx.waitTicks(5);
            long broken = lastHudError(source).last();
            ctx.waitTicks(30);
            check(lastHudError(source).last() == broken, "파싱 오류인 HUD 도 매 프레임 다시 읽지 않는다: " + lastHudError(source));

            write(file, "<hud>\n  <label id=\"ok\" anchor=\"top-left\" text=\"ok\"/>\n</hud>\n");   // 고친 파일은 감시자가 알릴 때 불린다
            ctx.waitFor(mc -> hudLoaded(id));
            check(lastHudError(source) == null, "다시 읽었으니 읽기 오류는 지운다: " + lastHudError(source));
        } finally {
            try {
                dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), Map.of("hud.ids", "\"\""));
                Files.deleteIfExists(file);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            ctx.waitTicks(2);
        }
    }

    /** 그 HUD 의 읽기 오류(없으면 null). */
    private static dev.magyul.betteruiux.core.diag.DiagnosticsHub.Item lastHudError(String source) {
        var items = dev.magyul.betteruiux.core.diag.DiagnosticsHub.items(source);
        return items.isEmpty() ? null : items.get(0);
    }

    /** HudManager 가 그 HUD 문서를 불러왔는가. */
    @SuppressWarnings("unchecked")
    private static boolean hudLoaded(String id) {
        try {
            var f = dev.magyul.betteruiux.mc26.hud.HudManager.class.getDeclaredField("DOCS");
            f.setAccessible(true);
            return ((Map<String, ?>) f.get(null)).containsKey(id);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 서버 동기화(싱글플레이의 내장 서버): 서버가 배포한 팩({@code server-ui/gt_srvpack} → {@code server:gt_srvpack})과 내가 가진 팩의 화면을 서버가 연다.
     * 싱글플레이는 패킷을 메모리로 넘기므로 패킷 크기/수신 제한은 여기서 확인되지 않는다(전용 서버 자동 시험 PackSelfTest 가 본다).
     */
    private void serverOpensPackScreens(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> dev.magyul.betteruiux.mc26.sync.ClientSync.active());
        ctx.waitFor(mc -> dev.magyul.betteruiux.core.doc.source.UiPacks.get("server:gt_srvpack") != null);
        UiPack srv = ctx.computeOnClient(mc -> dev.magyul.betteruiux.core.doc.source.UiPacks.get("server:gt_srvpack"));
        check(srv.kind() == UiPack.Kind.SERVER && !srv.writable(), "서버가 보낸 팩은 읽기 전용이다");
        // 서버의 uiuxpacks 는 싱글플레이에서 내 것과 같다: 이미 가진 팩이라 받지 않고 로컬 것을 그대로 쓴다
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.core.doc.source.UiPacks.get("packs:gt_folder").kind()) == UiPack.Kind.FOLDER,
                "이미 가진 팩은 서버 것으로 바뀌지 않는다");
        Path cache = base.resolve("server-cache/singleplayer/files");
        check(Files.isRegularFile(cache.resolve("gt_srvpack/index.uiml")), "서버 팩이 캐시에 받아졌다");
        check(!Files.exists(cache.resolve("_packs/packs/gt_folder")), "이미 가진 팩의 파일은 받지 않는다");
        check(!Files.exists(cache.resolve("_packs/better_uiux")), "모드 자신의 팩은 서버가 배포하지 않는다");

        serverOpen(ctx, "server:gt_srvpack");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        check("server pack".equals(ctx.computeOnClient(mc -> text(mc, "#title"))), "서버 팩 화면이 열려야 한다");
        check("#55FFFFFF".equals(style(ctx, "title", "color")), "서버 팩의 상대 경로 스타일: " + style(ctx, "title", "color"));
        ctx.waitFor(mc -> box(mc, "img") != null && box(mc, "img").w == 6);            // 번들에 실려 온 이미지
        ctx.takeScreenshot("packs-9-server-pack");
        // 다시 읽은 서버 화면의 새 문서에도 표시가 붙는다(code-issues 8.10-8: 핫리로드 경로)
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.reloadNow() && s.document().isServerUi()),
                "다시 읽은 서버 화면의 문서도 isServerUi 여야 한다");

        actionAfterRespawn(ctx, "server:gt_srvpack");

        serverOpen(ctx, "server:gt_srvpack/opener");
        ctx.waitFor(mc -> !"-".equals(text(mc, "#r")));
        String opened = ctx.computeOnClient(mc -> text(mc, "#r"));
        check(opened.equals("SecurityError"), "서버 화면의 스크립트는 팩 id 로 로컬 화면을 열 수 없다: " + opened);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.isServerUi()), "서버 화면이 그대로여야 한다");

        serverOpen(ctx, "packs:gt_folder");                                             // 내가 가진 팩을 서버가 연다: id 는 서버가 보낸 그대로
        check("index".equals(ctx.computeOnClient(mc -> text(mc, "#title"))), "로컬 팩 화면이 서버 화면으로 열려야 한다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.sync.ClientSync.active()), "서버 기능이 유지된다");

        serverScriptsOffAndF8(ctx);
    }

    /**
     * 5-script-consent-msg: 서버 화면의 스크립트가 꺼졌으면 그 까닭(여기서는 {@code [server] allowScripts = false})을 알리고,
     * 서버 화면에는 맞지 않는 {@code [scripting] enabled = true} 를 켜라고 하지 않는다. 5-f8-not-editable: 서버 화면에서 F8 은
     * "편집할 수 없다" 고 안내하고(전에는 "에디터가 꺼져 있다") 화면은 그대로다.
     */
    private void serverScriptsOffAndF8(ClientGameTestContext ctx) {
        Path config = base.resolve("config.toml");
        String before = Files.exists(config) ? read(config) : null;
        try {
            dev.magyul.betteruiux.core.doc.UiConfig.update(config, Map.of("server.allowScripts", "false", "editor.enabled", "true"));
            serverOpen(ctx, "server:gt_srvpack/opener");
            java.util.List<String> warned = warnings(ctx);
            String want = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.script.host.server_setting_off",
                    "config/better-uiux/config.toml", "[server] allowScripts = \"ask\"");
            check(warned.stream().anyMatch(w -> w.contains(want)), "서버 화면 스크립트가 꺼진 까닭(동의 설정)을 알려야 한다: " + warned);
            check(warned.stream().noneMatch(w -> w.contains("[scripting]")), "서버 화면에서 [scripting] 을 켜라고 하지 않는다: " + warned);
            check("-".equals(ctx.computeOnClient(mc -> text(mc, "#r"))), "꺼진 스크립트는 돌지 않는다");

            Object host = ctx.computeOnClient(mc -> mc.gui.screen());
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F8);
            ctx.waitTicks(2);
            String said = lastChat(ctx);
            check(said.contains(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.host.editor.not_editable")), "서버 화면의 F8 은 편집할 수 없다고 안내해야 한다: " + said);
            check(!said.contains("[editor] enabled"), "에디터가 켜져 있으면 꺼져 있다고 하지 않는다: " + said);
            check(ctx.computeOnClient(mc -> mc.gui.screen() == host && ((UiScreen) host).editor() == null), "서버 화면은 에디터 없이 그대로 열려 있어야 한다");
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            if (before != null) write(config, before);
            else {
                try { Files.deleteIfExists(config); } catch (IOException e) { throw new AssertionError(e); }
            }
            ctx.runOnClient(mc -> mc.gui.setScreen(null));
            ctx.waitTicks(2);
        }
    }

    /** 채팅의 가장 새 메시지(없으면 빈 글). */
    @SuppressWarnings("unchecked")
    private static String lastChat(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            try {
                var f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
                f.setAccessible(true);
                var all = (java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage>) f.get(mc.gui.hud.getChat());
                return all.isEmpty() ? "" : all.get(0).content().getString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    /**
     * 리스폰하면 서버의 {@code ServerPlayer} 가 새 객체로 바뀐다: 그 뒤에 온 서버 동작의 처리기와 {@code ServerSync.player} 는 지금 살아 있는
     * 플레이어를 받아야 한다(접속 때의 지워진 객체가 아니라). 클라이언트 패킷 대신 서버 스레드에서 같은 동작 메시지를 세션에 넣는다.
     */
    private void actionAfterRespawn(ClientGameTestContext ctx, String uiId) {
        java.util.List<String> got = new java.util.concurrent.CopyOnWriteArrayList<>();
        ctx.runOnClient(mc -> {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                dev.magyul.betteruiux.mc26.sync.ServerSync.registerAction("gt:who", dev.magyul.betteruiux.core.sync.ActionSchema.none(),
                        java.util.Set.of(uiId), (player, ui, args) -> {
                            var live = server.getPlayerList().getPlayer(player.getUUID());
                            got.add((player == live) + "," + player.isRemoved() + "," + ui);
                        });
                var old = server.getPlayerList().getPlayers().get(0);
                var fresh = server.getPlayerList().respawn(old, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
                if (fresh == old || !old.isRemoved()) got.add("respawn did not replace the player");
                if (dev.magyul.betteruiux.mc26.sync.ServerSync.player(fresh.getUUID()) != fresh) got.add("ServerSync.player is stale");
                dev.magyul.betteruiux.mc26.sync.ServerSync.session(fresh).onMessage(
                        new dev.magyul.betteruiux.core.sync.SyncMessage.Action(uiId, "gt:who", Map.of()));
            });
        });
        ctx.waitFor(mc -> !got.isEmpty());
        ctx.waitTicks(3);
        check(got.equals(java.util.List.of("true,false," + uiId)), "리스폰 뒤 동작 처리기는 살아 있는 플레이어와 보낸 화면을 받는다: " + got);
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.sync.ClientSync.active()), "리스폰 뒤에도 서버 기능이 유지된다");
    }

    private void serverOpen(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                try {
                    dev.magyul.betteruiux.mc26.sync.ServerSync.open(server.getPlayerList().getPlayers().get(0), id, Map.of());
                } catch (dev.magyul.betteruiux.core.sync.SyncException e) {
                    throw new AssertionError(e);
                }
            });
        });
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.isServerUi() && s.uiId().equals(id));
        ctx.waitTicks(3);
        // 문서에도 서버 화면 표시가 붙어 모드의 클라이언트 액션을 막는다(code-issues 8.10-8: ClientSync 열기 → UiScreen.bind)
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.document().isServerUi()), "서버 화면의 문서는 isServerUi 여야 한다: " + id);
    }

    /** 스크립트 동의 창(이 모드의 모드 팩 better_uiux:consent): 필수/선택에 따라 안내와 거절 버튼이 달라지고, 누르면 답이 서버로 간다. */
    private void consentWindow(ClientGameTestContext ctx) {
        java.util.List<Integer> replies = new java.util.concurrent.CopyOnWriteArrayList<>();
        var required = new dev.magyul.betteruiux.core.sync.ScriptConsent.Request(dev.magyul.betteruiux.core.sync.ScriptConsent.Mode.REQUIRED, "상점 화면에 필요합니다");
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.onRequest(
                dev.magyul.betteruiux.core.sync.ScriptConsent.encodeRequest(required), b -> replies.add((int) b[0])));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(dev.magyul.betteruiux.mc26.script.ScriptConsentClient.SCREEN_ID));
        ctx.waitTicks(3);
        check(warnings(ctx).isEmpty(), "동의 창에 경고가 없어야 한다: " + warnings(ctx));
        String mode = ctx.computeOnClient(mc -> text(mc, "#mode"));
        check(mode.contains("허용해야 접속") && mode.contains("접속할 수 없습니다"), "필수 서버 안내: " + mode);
        check("거부하고 나가기".equals(ctx.computeOnClient(mc -> text(mc, "#deny"))), "필수 서버의 거절 버튼 글자");
        check(ctx.computeOnClient(mc -> text(mc, "#message")).contains("상점 화면에 필요합니다"), "서버의 안내 문구가 보여야 한다");
        check("#FF5555FF".equals(style(ctx, "mode", "color")), "필수 안내는 눈에 띄는 색: " + style(ctx, "mode", "color"));
        ctx.takeScreenshot("packs-10-consent-required");
        // 5-f8-not-editable: 동의 창의 F8 은 "편집할 수 없다" 고 안내하고 창은 답을 기다린 채 그대로다
        Object consent = ctx.computeOnClient(mc -> mc.gui.screen());
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F8);
        ctx.waitTicks(2);
        String said = lastChat(ctx);
        check(said.contains(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.host.editor.not_editable")), "동의 창의 F8 은 편집할 수 없다고 안내해야 한다: " + said);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == consent) && replies.isEmpty(), "F8 뒤에도 동의 창이 답 없이 그대로다: " + replies);
        clickElement(ctx, "allow");
        ctx.waitFor(mc -> replies.size() == 1);
        check(replies.get(0) == dev.magyul.betteruiux.core.sync.ScriptConsent.ACCEPTED, "허용을 누르면 허용으로 답한다: " + replies);
        check(ctx.computeOnClient(mc -> !(mc.gui.screen() instanceof UiScreen)), "답한 뒤 창이 닫히고 이전 화면으로 돌아간다");

        var optional = new dev.magyul.betteruiux.core.sync.ScriptConsent.Request(dev.magyul.betteruiux.core.sync.ScriptConsent.Mode.OPTIONAL, "");
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.script.ScriptConsentClient.onRequest(
                dev.magyul.betteruiux.core.sync.ScriptConsent.encodeRequest(optional), b -> replies.add((int) b[0])));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(dev.magyul.betteruiux.mc26.script.ScriptConsentClient.SCREEN_ID));
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> text(mc, "#mode")).contains("거부해도 접속"), "선택 서버 안내");
        check("거부".equals(ctx.computeOnClient(mc -> text(mc, "#deny"))), "선택 서버의 거절 버튼 글자");
        ctx.takeScreenshot("packs-11-consent-optional");
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);   // Esc 는 거절과 같다
        ctx.waitFor(mc -> replies.size() == 2);
        check(replies.get(1) == dev.magyul.betteruiux.core.sync.ScriptConsent.DECLINED, "Esc 는 거절로 답한다: " + replies);
        check(ctx.computeOnClient(mc -> !(mc.gui.screen() instanceof UiScreen)), "거절한 뒤에도 창이 닫힌다");
    }

    /** 지금 화면의 요소(id) 가운데를 눌렀다 뗀다. */
    private void clickElement(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> {
            UiDocument d = ((UiScreen) mc.gui.screen()).document();
            LayoutBox b = d.findById(id);
            if (b == null) throw new AssertionError("요소 #" + id + " 없음");
            d.mousePressed(b.x + b.w / 2, b.y + b.h / 2, 0);
            d.mouseReleased(b.x + b.w / 2, b.y + b.h / 2, 0);
        });
    }

    // ---- 테스트 파일 ----

    private void writeFixtures() {
        try {
            Files.createDirectories(base);
            Files.writeString(base.resolve("config.toml"), "[editor]\nenabled = true\n[scripting]\nenabled = true\n");
            Map<String, byte[]> files = new LinkedHashMap<>();
            files.put("manifest.json", utf8("""
                    {
                      "format": 1,
                      "name": "GameTest Pack",
                      "version": "1.0.0",
                      "entry": "index.uiml",
                      "styles": ["assets/css/base.uicss"]
                    }
                    """));
            files.put("assets/css/base.uicss", utf8("#title { color: #AAAAAAFF; padding: 7; }\n"));
            files.put("assets/css/main.uicss", utf8("#title { color: #FF5555FF; }\n"));
            files.put("assets/js/main.uijs", utf8("function onInit() { (document.querySelector('#status').textContent = 'script ok'); }\n"));
            files.put("assets/img/dot.png", png());
            files.put("index.uiml", utf8("""
                    <screen use="dim">
                      <link href="assets/css/main.uicss"/>
                      <script src="assets/js/main.uijs"/>
                      <panel anchor="center" width="200" height="90" padding="8" background="#181A24E0">
                        <column gap="4">
                          <label id="title" text="index"/>
                          <label id="status" text="waiting"/>
                          <image id="img" src="assets/img/dot.png"/>
                        </column>
                      </panel>
                    </screen>
                    """));
            files.put("file_test.uiml", utf8("<screen>\n  <label id=\"x\" anchor=\"center\" text=\"file\"/>\n</screen>\n"));
            files.put("folder_test/index.uiml", utf8("""
                    <screen use="dim">
                      <link href="../assets/css/main.uicss"/>
                      <script src="../assets/js/main.uijs"/>
                      <panel anchor="center" width="200" height="60" padding="8" background="#181A24E0">
                        <column gap="4">
                          <label id="title" text="folder"/>
                          <label id="status" text="waiting"/>
                        </column>
                      </panel>
                    </screen>
                    """));

            Path folder = packs.resolve("gt_folder");
            deleteTree(folder);                                           // 지난 실행에서 고친 파일(핫리로드/에디터 시나리오)을 되돌린다
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                Path f = folder.resolve(e.getKey());
                Files.createDirectories(f.getParent());
                Files.write(f, e.getValue());
            }
            // 서버가 배포하는 팩(내장 서버는 시작할 때 번들을 읽으므로 월드를 만들기 전에 써 둔다)
            Path srv = base.resolve("server-ui/gt_srvpack");
            deleteTree(srv);
            Map<String, byte[]> server = new LinkedHashMap<>();
            server.put("manifest.json", utf8("{\"format\": 1, \"name\": \"GameTest Server Pack\"}"));
            server.put("css/main.uicss", utf8("#title { color: #55FFFFFF; }\n"));
            server.put("img/dot.png", png());
            // 서버 화면의 스크립트가 로컬 팩 화면(로컬 권한)을 열려고 한다: 막혀야 한다(code-issues 8.1-5)
            server.put("opener.uiml", utf8("""
                    <screen>
                      <label id="r" text="-"/>
                      <script><![CDATA[
                    const screen = require('uiux:screen');
                    try { screen.open('packs:gt_folder/index'); document.getElementById('r').setAttribute('text', 'opened'); }
                    catch (e) { document.getElementById('r').setAttribute('text', String(e.name)); }
                      ]]></script>
                    </screen>
                    """));
            server.put("index.uiml", utf8("""
                    <screen use="dim">
                      <link href="css/main.uicss"/>
                      <panel anchor="center" width="200" height="70" padding="8" background="#181A24E0">
                        <column gap="4">
                          <label id="title" text="server pack"/>
                          <image id="img" src="img/dot.png"/>
                          <button text="닫기" onClick="close"/>
                        </column>
                      </panel>
                    </screen>
                    """));
            for (Map.Entry<String, byte[]> e : server.entrySet()) {
                Path f = srv.resolve(e.getKey());
                Files.createDirectories(f.getParent());
                Files.write(f, e.getValue());
            }
            Files.createDirectories(packs.resolve("gt_nomanifest"));
            Files.writeString(packs.resolve("gt_nomanifest/index.uiml"), "<screen/>");

            // zip 은 게임이 시작하면서 이미 열어 두었을 수 있다(지난 실행의 파일): 내용이 같으면 그대로 둔다
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (ZipOutputStream z = new ZipOutputStream(buf)) {
                for (Map.Entry<String, byte[]> e : files.entrySet()) {
                    ZipEntry entry = new ZipEntry(e.getKey());
                    entry.setTime(0);
                    z.putNextEntry(entry);
                    z.write(e.getValue());
                    z.closeEntry();
                }
            }
            Path zip = packs.resolve("gt_zip.zip");
            if (!Files.isRegularFile(zip) || !Arrays.equals(Files.readAllBytes(zip), buf.toByteArray())) Files.write(zip, buf.toByteArray());
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
    }

    private static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    /** 6×4 빨간 PNG. */
    private static byte[] png() throws IOException {
        BufferedImage img = new BufferedImage(6, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 6; x++) img.setRGB(x, y, 0xFFFF5555);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (var s = Files.walk(dir)) {
            for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }

    private static void write(Path file, String text) {
        try {
            Files.writeString(file, text);
        } catch (IOException e) {
            throw new AssertionError(file + " 에 쓰지 못했다: " + e, e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new AssertionError(file + " 를 읽지 못했다: " + e, e);
        }
    }

    // ---- 도우미 ----

    /** @param docId 열린 화면의 id(팩 화면은 정규화된다: packs:x → packs:x/index) */
    private void open(ClientGameTestContext ctx, String id, String docId) {
        ctx.runOnClient(mc -> UiOpener.open(id, base));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(docId));
        ctx.waitTicks(3);
    }

    private void openEditor(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, true));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id) && s.editor() != null);
        ctx.waitTicks(3);
    }

    private static <T> T doc(net.minecraft.client.Minecraft mc, Function<UiDocument, T> f) {
        return mc.gui.screen() instanceof UiScreen s ? f.apply(s.document()) : null;
    }

    private static LayoutBox box(net.minecraft.client.Minecraft mc, String id) { return doc(mc, d -> d.findById(id)); }

    private static String styleOf(net.minecraft.client.Minecraft mc, String id, String prop) {
        LayoutBox b = box(mc, id);
        return b == null ? null : b.style.get(prop);
    }

    private static String text(net.minecraft.client.Minecraft mc, String selector) {
        UiElement el = doc(mc, d -> d.query(selector));
        return el == null ? null : el.text();
    }

    private String style(ClientGameTestContext ctx, String id, String prop) { return ctx.computeOnClient(mc -> styleOf(mc, id, prop)); }

    private java.util.List<String> warnings(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> doc(mc, UiDocument::warnings)); }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
