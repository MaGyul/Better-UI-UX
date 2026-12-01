package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.i18n.McI18n;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.mc26.sync.ServerSync;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 진짜 전용 서버(같은 JVM 의 {@code DedicatedServer}, 네트워크 접속)에 모드 있는 클라이언트가 붙어 서버 기능을 확인한다.
 * 싱글플레이 GameTest 는 내장 서버라 패킷이 메모리로 가고, 손으로 하던 전용 서버 확인(code-issues 8.16-1)을 여기로 옮겼다.
 * <ul>
 *   <li>F9d: 클라이언트에 없는 낱개 화면을 열면 클라이언트가 알리고 서버가 연 화면 목록에서 뺀다.</li>
 *   <li>F9l: {@code /serverui state}·{@code close} 가 결과를 답한다(명령 출처의 답 글을 모은다).</li>
 *   <li>F9e: 시작할 때 폴더·zip 규칙, 발행의 거절(zip 이 차지한 이름, 대소문자만 다른 경로)과 허용(팩이 아닌 zip 옆의 폴더).</li>
 * </ul>
 * 모드 없는 바닐라 클라이언트의 경우는 여기서 확인할 수 없다(테스트 클라이언트에는 늘 모드가 있다).
 * 전용 서버는 실행 폴더의 {@code eula.txt} 가 있어야 뜬다: Gradle 이 사용자가 동의한 {@code fabric/run/eula.txt} 를 복사하고, 없으면 이 시험을 건너뛴다.
 */
public class DedicatedServerClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux-test");
    private Path base, packs;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        Path game = FabricLoader.getInstance().getGameDir();
        if (!Files.isRegularFile(game.resolve("eula.txt"))) {
            LOG.warn("[gt-dedicated] eula.txt 가 없어 전용 서버 시험을 건너뛴다(fabric/run/eula.txt 에 eula=true 가 있어야 한다)");
            return;
        }
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        packs = game.resolve("uiuxpacks");
        try {
            writeFixtures();
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            Properties props = new Properties();
            props.setProperty("server-port", "25597");                  // 다른 서버(25565, 스모크 25598/25599)와 겹치지 않게
            try (TestDedicatedServerContext server = ctx.worldBuilder().createServer(props);
                 TestDedicatedServerConnection connection = server.connect()) {
                connection.waitForChunksRender();
                ctx.waitFor(mc -> ClientSync.active() && UiPacks.get("server:gt_ded") != null);
                String name = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getName().getString());
                startupBundle(ctx);
                missingFlatScreen(ctx, server, name);
                commandReplies(ctx, server, name);
                paramsAndCloseHook(ctx, server, name);
                reloadCommand(ctx, server);
                serverShaders(ctx, server, name);
                publish(ctx, server, name);
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            cleanup();
            ctx.runOnClient(mc -> UiApi.reloadPacks());
        }
    }

    /** F9e(시작): 올바른 팩 zip 은 팩이 아닌 같은 이름 폴더를 이기고, 그냥 압축 파일 옆의 폴더는 남는다. */
    private void startupBundle(ClientGameTestContext ctx) {
        Path cache = ctx.computeOnClient(mc -> ClientSync.cacheFiles());
        check(Files.isRegularFile(cache.resolve("gt_dedzip/index.uiml")), "팩 zip 이 실려 와야 한다: " + cache);
        check(!Files.exists(cache.resolve("gt_dedzip/logo.png")), "zip 에 진 폴더의 파일은 섞이지 않는다");
        check(Files.isRegularFile(cache.resolve("gt_dedicons/coin.png")), "팩이 아닌 zip 옆의 그림 폴더는 남는다");
        check(ctx.computeOnClient(mc -> UiPacks.get("server:gt_dedzip") != null), "zip 팩이 서버 팩으로 보여야 한다");
    }

    /** F9d: 번들을 다 받은 클라이언트에 없는 낱개 화면을 열면 안내하고, 서버는 그 화면을 연 것으로 두지 않는다. */
    private void missingFlatScreen(ClientGameTestContext ctx, TestDedicatedServerContext server, String name) {
        String said = command(server, "serverui open " + name + " gt_nosuch");
        check(said.equals(reply(server, "better_uiux.server.cmd.opened", "gt_nosuch")), "열기 명령의 답: " + said);
        String missing = I18n.tr("better_uiux.client.server_screen_missing", "gt_nosuch");
        ctx.waitFor(mc -> chat(mc).stream().anyMatch(m -> m.contains(missing)));
        server.waitFor(s -> !ServerSync.session(player(s)).openUis().contains("gt_nosuch"));
        check(!ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen), "없는 화면은 열리지 않는다");
    }

    /** F9l: {@code /serverui state}·{@code close} 가 결과를 답하고, 값과 닫기가 클라이언트에 닿는다. */
    private void commandReplies(ClientGameTestContext ctx, TestDedicatedServerContext server, String name) {
        String said = command(server, "serverui state " + name + " gt_key gt-value");
        check(said.equals(reply(server, "better_uiux.server.cmd.state_set", "gt_key", name)), "state 명령의 답: " + said);
        ctx.waitFor(mc -> "gt-value".equals(String.valueOf(ClientSync.stateValue("gt_key"))));

        said = command(server, "serverui close " + name + " gt_notopen");
        check(said.equals(reply(server, "better_uiux.server.cmd.not_open", "gt_notopen", name)), "열리지 않은 화면 닫기의 답: " + said);

        command(server, "serverui open " + name + " server:gt_ded");
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.isServerUi() && s.uiId().equals("server:gt_ded"));
        said = command(server, "serverui close " + name + " server:gt_ded");
        check(said.equals(reply(server, "better_uiux.server.cmd.closed", "server:gt_ded")), "닫기 명령의 답: " + said);
        ctx.waitFor(mc -> mc.gui.screen() == null);
        server.waitFor(s -> ServerSync.session(player(s)).openUis().isEmpty());
    }

    /**
     * F10d(D26, 5.5-close-hook): {@code ServerSync.open} 의 params 가 {@code {params.키}} 로 보이고(넘기지 않은 키는 빈 값), 닫으면 모드의
     * {@code onDocumentClosed} 훅이 그 화면 id 로 불린다.
     */
    private void paramsAndCloseHook(ClientGameTestContext ctx, TestDedicatedServerContext server, String name) {
        List<String> closed = new java.util.concurrent.CopyOnWriteArrayList<>();
        ctx.runOnClient(mc -> UiApi.onDocumentClosed((id, doc) -> closed.add(id)));
        server.runOnServer(s -> {
            try {
                ServerSync.open(player(s), "server:gt_ded", Map.of("who", "Alex", "n", 3));
            } catch (dev.magyul.betteruiux.core.sync.SyncException e) {
                throw new AssertionError(e);
            }
        });
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.isServerUi() && s.uiId().equals("server:gt_ded"));
        String shown = ctx.computeOnClient(mc -> {
            var d = ((UiScreen) mc.gui.screen()).document();
            return d.resolveText(d.query("#p").text());
        });
        check(shown.equals("Alex-3-"), "params 가 {params.키} 로 보여야 한다(넘기지 않은 키는 빈 값): " + shown);
        check(ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().openParams().get("who")).equals("Alex"), "문서가 params 를 들고 있어야 한다(screen.params)");
        command(server, "serverui close " + name + " server:gt_ded");
        ctx.waitFor(mc -> mc.gui.screen() == null);
        check(closed.contains("server:gt_ded"), "닫힘 훅이 그 화면 id 로 불려야 한다: " + closed);
    }

    /** F10d(2.6-reload, D27): {@code /serverui reload} 가 새로 놓은 server-ui 팩을 다시 읽어 접속 중인 클라이언트에 보낸다. */
    private void reloadCommand(ClientGameTestContext ctx, TestDedicatedServerContext server) {
        try {
            write(base.resolve("server-ui/gt_ded2/manifest.json"), "{\"format\": 1}");
            write(base.resolve("server-ui/gt_ded2/index.uiml"), "<screen/>");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        check(!ctx.computeOnClient(mc -> UiPacks.get("server:gt_ded2") != null), "다시 읽기 전에는 새 팩이 없다");
        String said = command(server, "serverui reload");
        String expected = reply(server, "better_uiux.server.cmd.reloaded", "X", "Y");
        String prefix = expected.substring(0, expected.indexOf('X'));
        check(said.startsWith(prefix), "다시 읽기 명령의 답: " + said);
        ctx.waitFor(mc -> UiPacks.get("server:gt_ded2") != null);
    }

    /**
     * F10f(S4·S5): 서버 팩의 셰이더. 증명된 반복만 있는 팩·증명 못 한 반복이 있는 팩은 보내고(후자는 서버가 기억한다), 확실한 무한 반복이 있는 팩은
     * 보내지 않는다. 클라이언트는 증명 못 한 반복이 든 서버 셰이더를 처음 그리려 할 때 동의 창을 띄우고, 허용하면 원래 화면으로 돌아와 그린다.
     */
    private void serverShaders(ClientGameTestContext ctx, TestDedicatedServerContext server, String name) {
        try {
            Files.deleteIfExists(base.resolve("server-shader-consent.toml"));
            write(base.resolve("server-ui/gt_shd/manifest.json"), "{\"format\": 1}");
            write(base.resolve("server-ui/gt_shd/fx/ok.fsh"), "vec4 effect(vec2 uv, vec4 color) { for (int i = 0; i < 4; i++) color.g -= 0.1; return color; }");
            write(base.resolve("server-ui/gt_shd/fx/spin.fsh"), "vec4 effect(vec2 uv, vec4 color) { float x = 0.0; while (x < 2.0) { x += uv.x * 0.0; } return vec4(x); }");
            write(base.resolve("server-ui/gt_shd/index.uiml"), "<screen use=\"none\"><row anchor=\"center\" gap=\"8\">"
                    + "<panel id=\"ok\" width=\"60\" height=\"40\" style=\"background-image: shader('fx/ok.fsh')\"/>"
                    + "<panel id=\"spin\" width=\"60\" height=\"40\" style=\"background-image: shader('fx/spin.fsh')\"/></row></screen>");
            write(base.resolve("server-ui/gt_shdinf/manifest.json"), "{\"format\": 1}");
            write(base.resolve("server-ui/gt_shdinf/fx/forever.fsh"), "vec4 effect(vec2 uv, vec4 color) { while (true) { color.r += 0.1; } return color; }");
            write(base.resolve("server-ui/gt_shdinf/index.uiml"), "<screen/>");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        command(server, "serverui reload");
        ctx.waitFor(mc -> UiPacks.get("server:gt_shd") != null);
        check(!ctx.computeOnClient(mc -> UiPacks.get("server:gt_shdinf") != null), "확실한 무한 반복이 있는 팩은 보내지 않는다");
        java.util.Set<String> unproven = server.computeOnServer(s -> ServerSync.unprovenShaders());
        check(unproven.stream().anyMatch(p -> p.endsWith("gt_shd/fx/spin.fsh")) && unproven.stream().noneMatch(p -> p.endsWith("ok.fsh")),
                "서버는 증명 못 한 반복이 있는 셰이더만 기억한다: " + unproven);
        command(server, "serverui open " + name + " server:gt_shd");
        ctx.waitFor(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen s
                && s.uiId().equals(dev.magyul.betteruiux.mc26.script.ShaderConsent.SCREEN_ID), 200);
        ctx.takeScreenshot("dedicated-shader-consent");
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.script.ShaderConsent.answer(true));
        ctx.waitFor(mc -> mc.gui.screen() instanceof dev.magyul.betteruiux.mc26.screen.UiScreen s && s.uiId().equals("server:gt_shd"));
        check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.script.ShaderConsent.allowed()), "허용하면 이 접속에서 그린다");
        ctx.waitTicks(10);
        ctx.takeScreenshot("dedicated-shader-allowed");
        String remembered = "";
        try {
            remembered = Files.readString(base.resolve("server-shader-consent.toml"));
        } catch (IOException ignored) {
        }
        check(remembered.contains("allow"), "선택을 서버마다 기억한다: " + remembered);
        command(server, "serverui close " + name + " server:gt_shd");
    }

    /** F9e(발행): zip 이 차지한 이름과 대소문자만 다른 경로는 거절하고, 팩이 아닌 zip 옆의 폴더로는 받는다. */
    private void publish(ClientGameTestContext ctx, TestDedicatedServerContext server, String name) {
        server.runCommand("op " + name);                                  // 발행 권한(OWNERS)

        String zipRefused = I18n.tr("better_uiux.client.publish.failed",
                I18n.tr("better_uiux.sync.publish.zip_exists", "gt_dedzip", "gt_dedzip.zip"));
        ctx.runOnClient(mc -> ClientSync.publishUi("packs:gt_dedzip"));
        ctx.waitFor(mc -> chat(mc).stream().anyMatch(m -> m.contains(zipRefused)));
        check(!Files.exists(base.resolve("server-ui/gt_dedzip/manifest.json")), "거절한 발행은 저장하지 않는다");

        String failed = I18n.tr("better_uiux.client.publish.failed", "\u0000").split("\u0000")[0];
        ctx.runOnClient(mc -> ClientSync.publishUi("packs:GT_DED"));
        ctx.waitFor(mc -> chat(mc).stream().anyMatch(m -> m.contains(failed) && m.contains("GT_DED/") && m.contains("gt_ded/")));
        check(read(base.resolve("server-ui/gt_ded/index.uiml")).contains("dedicated"), "대소문자만 다른 발행은 저장하지 않는다");

        String done = I18n.tr("better_uiux.client.publish.done", "\u0000").split("\u0000")[0];
        ctx.runOnClient(mc -> ClientSync.publishUi("packs:gt_dedicons"));
        ctx.waitFor(mc -> chat(mc).stream().anyMatch(m -> m.contains(done)));
        check(Files.isRegularFile(base.resolve("server-ui/gt_dedicons/index.uiml")), "팩이 아닌 zip 옆의 폴더로 발행한 파일이 저장돼야 한다");
        check(Files.isRegularFile(base.resolve("server-ui/gt_dedicons/coin.png")), "원래 그림은 그대로다");

        // F10d(2.6-collect-refs): 낱개 화면이 다른 팩(packs:…)의 스타일·include 를 써도 그 참조는 건너뛰고 화면은 발행된다
        try {
            write(base.resolve("ui/gt_dedref.uiml"), "<screen><link rel=\"style\" href=\"packs:gt_dedicons/x.uicss\"/>"
                    + "<include src=\"packs:gt_dedicons/part\"/><label text=\"ref\"/></screen>");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        check(ctx.computeOnClient(mc -> ClientSync.publishUi("gt_dedref")), "다른 팩을 참조하는 낱개 화면도 발행을 시작해야 한다");
        server.waitFor(s -> Files.isRegularFile(base.resolve("server-ui/gt_dedref.uiml")));
    }

    // ---- 도움 ----

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    /** 서버 스레드에서 명령을 실행하고 그 출처가 받은 답 글을 모아 돌려준다(콘솔 출처를 따로 만들어 답을 잡는다). */
    private static String command(TestDedicatedServerContext server, String cmd) {
        return server.computeOnServer(s -> {
            List<String> out = new ArrayList<>();
            CommandSource capture = new CommandSource() {
                @Override public void sendSystemMessage(Component c) { out.add(c.getString()); }
                @Override public boolean acceptsSuccess() { return true; }
                @Override public boolean acceptsFailure() { return true; }
                @Override public boolean shouldInformAdmins() { return false; }
            };
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSource(capture), cmd);
            return String.join("\n", out);
        });
    }

    /** 명령의 답과 같은 방식(번역 컴포넌트 + 영어 예비)으로 만든 기대 글. */
    private static String reply(TestDedicatedServerContext server, String key, Object... args) {
        return server.computeOnServer(s -> "[better-uiux] " + McI18n.component(I18n.msg(key, args)).getString());
    }

    @SuppressWarnings("unchecked")
    /** 채팅의 모든 메시지(클라이언트 스레드에서, {@code waitFor} 조건 안에서 부른다). */
    private static List<String> chat(net.minecraft.client.Minecraft mc) {
        try {
            var f = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
            f.setAccessible(true);
            var all = (List<net.minecraft.client.multiplayer.chat.GuiMessage>) f.get(mc.gui.hud.getChat());
            List<String> out = new ArrayList<>();
            for (var m : all) out.add(m.content().getString());
            return out;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private void writeFixtures() throws IOException {
        cleanup();
        Path ui = base.resolve("server-ui");
        write(ui.resolve("gt_ded/manifest.json"), "{\"format\": 1, \"name\": \"GameTest Dedicated\"}");
        write(ui.resolve("gt_ded/index.uiml"), "<screen><label id=\"t\" text=\"dedicated\"/><label id=\"p\" text=\"{params.who}-{params.n}-{params.none}\"/></screen>");
        write(ui.resolve("gt_dedzip/logo.png"), "png");                    // 팩이 아닌 폴더: 같은 이름의 팩 zip 이 이긴다
        zip(ui.resolve("gt_dedzip.zip"), Map.of("manifest.json", "{\"format\": 1}", "index.uiml", "<screen/>"));
        write(ui.resolve("gt_dedicons/coin.png"), "png");                  // 그림 폴더 옆의 그냥 압축 파일(팩 아님)
        zip(ui.resolve("gt_dedicons.zip"), Map.of("coin.png", "png"));
        // 발행할 클라이언트 팩
        write(packs.resolve("gt_dedzip/manifest.json"), "{\"format\": 1}");
        write(packs.resolve("gt_dedzip/index.uiml"), "<screen/>");
        write(packs.resolve("GT_DED/manifest.json"), "{\"format\": 1}");
        write(packs.resolve("GT_DED/index.uiml"), "<screen/>");
        write(packs.resolve("gt_dedicons/manifest.json"), "{\"format\": 1}");
        write(packs.resolve("gt_dedicons/index.uiml"), "<screen/>");
    }

    private void cleanup() {
        Path ui = base.resolve("server-ui");
        deleteTree(base.resolve("ui/gt_dedref.uiml"));
        deleteTree(ui.resolve("gt_dedref.uiml"));
        for (String n : List.of("gt_ded", "gt_ded2", "GT_DED", "gt_dedzip", "gt_dedicons", "gt_shd", "gt_shdinf")) {
            deleteTree(ui.resolve(n));
            deleteTree(packs.resolve(n));
        }
        for (String n : List.of("gt_dedzip.zip", "gt_dedicons.zip")) deleteTree(ui.resolve(n));
    }

    private static String read(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void write(Path p, String text) throws IOException {
        Files.createDirectories(p.getParent());
        Files.writeString(p, text, StandardCharsets.UTF_8);
    }

    private static void zip(Path file, Map<String, String> entries) throws IOException {
        Files.createDirectories(file.getParent());
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(file))) {
            for (var e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
    }

    private static void deleteTree(Path p) {
        if (!Files.exists(p)) return;
        try (var s = Files.walk(p)) {
            for (Path q : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(q);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
