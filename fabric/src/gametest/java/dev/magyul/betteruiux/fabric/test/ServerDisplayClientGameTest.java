package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.sync.DisplayContent;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.display.CarriedDisplays;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.display.UiDisplay;
import dev.magyul.betteruiux.mc26.display.UiDisplaySpec;
import dev.magyul.betteruiux.mc26.i18n.McI18n;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.mc26.sync.ServerSync;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 서버가 Display 엔티티에 붙인 UI(F13d). 전용 서버(네트워크 접속)에서 바닐라 명령과 {@code /serverui display} 로 놓고 바꾸고 떼며,
 * 싱글플레이에서 월드를 다시 열어도 남는지 본다. 전용 서버는 {@code fabric/run/eula.txt} 가 있어야 뜬다(없으면 그 부분을 건너뛴다).
 */
public class ServerDisplayClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux-test");
    private static final double X = 0.5, Y = 200, Z = 0.5, DISTANCE = 4, EYE = 1.62;
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF;
    private static final String AT = X + " " + (Y - 0.5) + " " + Z, THE = "@e[tag=gt_sd]", ONE = "@e[tag=gt_sd,limit=1]", BRIGHT = "brightness:{sky:15,block:15}";
    /** 열리고 아직 닫히지 않은 gt_sd 문서. */
    private static final Set<UiDocument> OPEN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean listening;
    private Path ui;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ui = FabricLoader.getInstance().getConfigDir().resolve("better-uiux/server-ui");
        try {
            writeFixtures();
            ctx.runOnClient(mc -> {
                if (!listening) {
                    UiApi.onDocumentOpened((id, doc) -> { if (id.contains("gt_sd")) OPEN.add(doc); });
                    UiApi.onDocumentClosed((id, doc) -> OPEN.remove(doc));
                    listening = true;
                }
                mc.options.fov().set(70);
                mc.options.fovEffectScale().set(0.0);
                mc.options.vignette().set(false);
            });
            if (Files.isRegularFile(FabricLoader.getInstance().getGameDir().resolve("eula.txt"))) dedicated(ctx);
            else LOG.warn("[gt-server-display] eula.txt 가 없어 전용 서버 부분을 건너뛴다");
            empty(ctx, "접속을 끊은 뒤");
            singleplayer(ctx);
            empty(ctx, "월드를 나간 뒤");
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            System.clearProperty("betteruiux.displays.server");
            deleteFixtures();
            ctx.runOnClient(mc -> {
                DisplayManager.clear();
                DisplayManager.reset();
                mc.options.vignette().set(true);
            });
        }
    }

    private void dedicated(ClientGameTestContext ctx) {
        Properties props = new Properties();
        props.setProperty("server-port", "25596");                      // DedicatedServerClientGameTest 는 25597
        try (TestDedicatedServerContext server = ctx.worldBuilder().createServer(props);
             TestDedicatedServerConnection connection = server.connect()) {
            connection.waitForChunksRender();
            ctx.waitFor(mc -> ClientSync.active() && UiPacks.get("server:gt_sd") != null);
            settle(ctx, server);
            int id = summon(ctx, server);
            tagChanges(ctx, server, id);
            shape(ctx, server, id);
            tooClose(ctx, server, id);
            id = leaveAndReturn(ctx, server);
            clientSetting(ctx, id);
            reload(ctx, server, id);
            scriptsNeedConsent(ctx, server, id);
            shadersNeverAsk(ctx, server, id);
            modApi(ctx, server, id);
            run(server, "kill " + THE);
            waitFor(ctx, mc -> CarriedDisplays.count() == 0, "엔티티가 없어지면 버린다");
            empty(ctx, "엔티티를 없앤 뒤");
            commands(ctx, server);
            run(server, "summon item_display " + AT + " {Tags:[\"gt_sd\"]," + BRIGHT + ",data:{better_uiux:{ui:\"server:gt_sd\",width:80,height:40}}}");
            shows(ctx, entity(server), "index", "켜 둔 채로 접속을 끊는다");
        }
        ctx.waitTicks(10);
    }

    /** 바닐라 {@code /summon} 만으로 보인다. 여는 값과 {@code {server.키}} 도 온다. */
    private int summon(ClientGameTestContext ctx, TestServerContext server) {
        run(server, "summon item_display " + AT + " {Tags:[\"gt_sd\"],billboard:\"vertical\"," + BRIGHT
                + ",data:{keep:1,better_uiux:{ui:\"server:gt_sd\",width:80,height:40,params:{who:\"Alex\",n:3,r:0.5f,on:true}}}}");
        int id = entity(server);
        shows(ctx, id, "index", "summon");
        near(ctx.takeScreenshot("server-display-summon"), 0.3, 0.2, RED, "summon 으로 놓은 것이 보인다");
        check(ctx.computeOnClient(mc -> shown(id, "p")).equals("Alex/3/0.5/true/"), "여는 값: " + ctx.computeOnClient(mc -> shown(id, "p")));
        check(ctx.computeOnClient(mc -> CarriedDisplays.of(id).document().isServerUi()), "서버 UI 로 다룬다");
        check(ctx.computeOnClient(mc -> {
            UiApi.displays().closeAll();
            return UiApi.displays().all().isEmpty() && CarriedDisplays.of(id).isOpen();
        }), "모드의 목록에 없고 모드가 닫지 못한다");
        String name = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getName().getString());
        run(server, "serverui state " + name + " gt_sd_value hello");
        waitFor(ctx, mc -> shown(id, "v").equals("hello"), "{server.키} 가 바뀐다");
        return id;
    }

    /** {@code /data merge} 로 바꾸면 1초 안에 바뀌고, 그동안 옛 그림이 남는다. 잘못된 태그와 없는 화면도 견딘다. */
    private void tagChanges(ClientGameTestContext ctx, TestServerContext server, int id) {
        run(server, "data merge entity " + ONE + " {data:{better_uiux:{ui:\"server:gt_sd/green\"}}}");
        waitFor(ctx, mc -> {
            UiDisplay d = CarriedDisplays.of(id);
            check(d != null && DisplayManager.texture(d).target() != null, "바뀌는 동안에도 그림이 있어야 한다");
            return d.screen().equals("server:gt_sd/green");
        }, "data merge");
        ctx.waitTicks(3);
        near(ctx.takeScreenshot("server-display-merge"), 0.3, 0.2, GREEN, "바뀐 화면");
        check(ctx.computeOnClient(mc -> shown(id, "p")).equals("Alex"), "나머지 값은 그대로다");
        check(ctx.computeOnClient(mc -> DisplayManager.stats()).equals(new DisplayManager.Stats(1, 1, 1, 0)) && ctx.computeOnClient(mc -> OPEN.size()) == 1,
                "옛 문서와 텍스처는 놓는다: " + stats(ctx));

        run(server, "data merge entity " + ONE + " {data:{better_uiux:{ui:\"server:gt_sd/nosuch\"}}}");
        waitFor(ctx, mc -> CarriedDisplays.of(id).screen().endsWith("nosuch") && DisplayManager.error(CarriedDisplays.of(id)) != null, "없는 화면은 오류 판");
        for (String bad : new String[] {"5", "{ui:5}", "{width:5}", "{width:20.5}", "{params:{a:[1,2]}}"}) {
            run(server, "data modify entity " + ONE + " data.better_uiux set value " + (bad.startsWith("{") && !bad.contains("ui:") ? "{ui:\"server:gt_sd\"," + bad.substring(1) : bad));
            waitFor(ctx, mc -> CarriedDisplays.count() == 0 || CarriedDisplays.of(id) == null, "잘못된 태그 " + bad);
            run(server, "data modify entity " + ONE + " data.better_uiux set value {ui:\"server:gt_sd\",width:80,height:40}");
            shows(ctx, id, "index", "고친 뒤 " + bad);
        }
        check(ctx.computeOnClient(mc -> ClientSync.active()), "잘못된 태그로 서버 기능이 꺼지지 않는다");
    }

    /** 자리와 모양은 엔티티의 것: 크기 변환, 방향, 보이는 거리. */
    private void shape(ClientGameTestContext ctx, TestServerContext server, int id) {
        String plain = "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],";
        run(server, "data merge entity " + ONE + " {billboard:\"fixed\",transformation:{" + plain + "translation:[1f,0f,0f],scale:[0.5f,0.5f,0.5f]}}");
        ctx.waitTicks(10);
        Path shot = ctx.takeScreenshot("server-display-transformed");   // 2x1 블록이 1x0.5 로 줄고 오른쪽으로 1블록: x 0.5~1.5, 눈높이 아래 0.5
        near(shot, 0.6, -0.1, RED, "왼쪽 끝");
        near(shot, 1.4, -0.4, RED, "오른쪽 끝");
        for (double[] p : new double[][] {{0.4, -0.25}, {1.6, -0.25}, {1, 0.1}, {1, -0.6}}) far(shot, p[0], p[1], RED, "줄어든 바깥 " + p[0] + "," + p[1]);
        // 방향 다음에 변환: 엔티티를 180도 돌리고 변환도 180도 돌리면 앞을 보지만, 엔티티 기준 오른쪽(+x)으로 민 것은 화면의 왼쪽으로 간다
        run(server, "data merge entity " + ONE + " {transformation:{left_rotation:[0f,1f,0f,0f],right_rotation:[0f,0f,0f,1f],translation:[1f,0f,0f],scale:[0.5f,0.5f,0.5f]}}");
        run(server, "tp " + THE + " " + AT + " 180 0");
        ctx.waitTicks(10);
        shot = ctx.takeScreenshot("server-display-turned");
        near(shot, -0.6, -0.1, RED, "돌린 것의 오른쪽 끝");
        near(shot, -1.4, -0.4, RED, "돌린 것의 왼쪽 끝");
        far(shot, 1, -0.25, RED, "반대쪽");
        run(server, "data merge entity " + ONE + " {transformation:{" + plain + "translation:[0f,0f,0f],scale:[1f,1f,1f]}}");
        run(server, "tp " + THE + " " + AT + " 180 0");
        ctx.waitTicks(10);
        far(ctx.takeScreenshot("server-display-back"), 0.3, 0.2, RED, "뒷면은 보이지 않는다");
        run(server, "data merge entity " + ONE + " {billboard:\"center\"}");
        ctx.waitTicks(10);
        near(ctx.takeScreenshot("server-display-billboard"), 0.3, 0.2, RED, "빌보드면 방향과 상관없이 보인다");
        run(server, "data merge entity " + ONE + " {view_range:0.01f}");
        ctx.waitTicks(10);
        far(ctx.takeScreenshot("server-display-range"), 0.3, 0.2, RED, "보이는 거리 밖");
        run(server, "data merge entity " + ONE + " {billboard:\"fixed\",view_range:1f}");
        run(server, "tp " + THE + " " + AT + " 0 0");
        ctx.waitTicks(10);
        near(ctx.takeScreenshot("server-display-front"), 0.3, 0.2, RED, "되돌리면 보인다");
        check(server.computeOnServer(s -> find(s).position().distanceTo(new Vec3(X, Y - 0.5, Z)) < 1e-6), "엔티티는 제자리다");
        check(ctx.computeOnClient(mc -> CarriedDisplays.of(id).position().distanceTo(new Vec3(X, Y - 0.5, Z)) < 1e-6), "표시물도 제자리다");
    }

    /** 카메라 바로 앞에서는 그리지 않는다(시야를 가리지 못하게). */
    private void tooClose(ClientGameTestContext ctx, TestServerContext server, int id) {
        view(server, 0.7);
        ctx.waitTicks(10);
        near(ctx.takeScreenshot("server-display-close"), 0.1, 0.1, 0.7, RED, "0.7블록 앞에서는 보인다");
        view(server, 0.4);
        ctx.waitTicks(10);
        far(ctx.takeScreenshot("server-display-too-close"), 0.1, 0.1, 0.4, RED, "0.4블록 앞에서는 보이지 않는다");
        view(server, DISTANCE);
        ctx.waitTicks(10);
        shows(ctx, id, "index", "물러서면 다시");
    }

    /** 멀어지거나 다른 차원으로 가면 버리고, 돌아오면 다시 보인다. */
    private int leaveAndReturn(ClientGameTestContext ctx, TestServerContext server) {
        run(server, "tp @a 3000 200 3000 180 0");
        waitFor(ctx, mc -> CarriedDisplays.count() == 0, "멀어지면 버린다");
        empty(ctx, "멀어진 뒤");
        view(server, DISTANCE);
        waitFor(ctx, mc -> CarriedDisplays.count() == 1, "돌아온 뒤");
        shows(ctx, entity(server), "index", "돌아온 뒤");               // 청크를 다시 읽으면 엔티티 번호가 바뀐다
        run(server, "execute in minecraft:the_end run tp @a " + X + " " + (Y - EYE) + " " + (Z + DISTANCE) + " 180 0");
        waitFor(ctx, mc -> mc.level != null && mc.level.dimension() == Level.END && CarriedDisplays.count() == 0, "다른 차원");
        empty(ctx, "다른 차원에서");
        view(server, DISTANCE);
        waitFor(ctx, mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD && mc.gui.screen() == null, "돌아온다");
        waitFor(ctx, mc -> CarriedDisplays.count() == 1, "다른 차원에서 돌아온 뒤");
        int id = entity(server);
        shows(ctx, id, "index", "다른 차원에서 돌아온 뒤");
        ctx.waitTicks(40);
        near(ctx.takeScreenshot("server-display-returned"), 0.3, 0.2, RED, "돌아오면 보인다");
        return id;
    }

    /** {@code [displays] server = false}: 서버의 것만 끈다. */
    private void clientSetting(ClientGameTestContext ctx, int id) {
        System.setProperty("betteruiux.displays.server", "false");
        UiDisplay mine = ctx.computeOnClient(mc -> {
            DisplayManager.reset();
            return UiApi.displays().show(UiDisplaySpec.of("gt_sd_none").at(mc.level.dimension(), new Vec3(X, Y, Z - 2), 0, 0));
        });
        waitFor(ctx, mc -> CarriedDisplays.of(id) == null && DisplayManager.stats().displays() == 1 && mine.isOpen(), "서버의 것만 꺼진다");
        check(ctx.computeOnClient(mc -> OPEN.isEmpty()), "서버 문서가 닫힌다");
        System.clearProperty("betteruiux.displays.server");
        ctx.runOnClient(mc -> {
            mine.close();
            DisplayManager.reset();
        });
        shows(ctx, id, "index", "켜면 돌아온다");
        ctx.runOnClient(mc -> CarriedDisplays.set(Integer.MAX_VALUE, DisplayContent.of("server:gt_sd")));      // 끝내 오지 않는 엔티티
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> CarriedDisplays.count()) == 2, "잠시 기다려 본다");
        waitFor(ctx, mc -> CarriedDisplays.count() == 1, "기다리다 버린다");
    }

    /** {@code /serverui reload}: 번들이 바뀌면 다시 읽는다. */
    private void reload(ClientGameTestContext ctx, TestServerContext server, int id) {
        write("gt_sd/index.uiml", screen("#FF0000", "changed"));
        run(server, "serverui reload");
        shows(ctx, id, "changed", "번들이 바뀐 뒤");
        write("gt_sd/index.uiml", screen("#FF0000", "index"));
        run(server, "serverui reload");
        shows(ctx, id, "index", "되돌린 뒤");
    }

    /** 전용 서버의 스크립트는 허용했을 때만 돈다(이 서버는 묻지 않았다). */
    private void scriptsNeedConsent(ClientGameTestContext ctx, TestServerContext server, int id) {
        run(server, "data merge entity " + ONE + " {data:{better_uiux:{ui:\"server:gt_sd/script\"}}}");
        shows(ctx, id, "static", "스크립트가 든 화면");
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> shown(id, "t")).equals("static") && ctx.computeOnClient(mc -> DisplayManager.stats().scripts()) == 0, "허용하지 않은 스크립트는 돌지 않는다");
    }

    /** 끝남을 증명하지 못한 서버 셰이더: 표시물 때문에는 동의 창을 띄우지 않고, 허용할 때까지 그 층만 비운다. */
    private void shadersNeverAsk(ClientGameTestContext ctx, TestServerContext server, int id) {
        check(ctx.computeOnClient(mc -> !mc.isLocalServer()), "원격 서버다");
        run(server, "data merge entity " + ONE + " {data:{better_uiux:{ui:\"server:gt_sd/spin\"}}}");
        shows(ctx, id, "spin", "셰이더가 든 화면");
        waitFor(ctx, mc -> !CarriedDisplays.of(id).document().warnings().isEmpty(), "그리지 않은 까닭을 알린다");
        ctx.waitTicks(20);
        check(ctx.computeOnClient(mc -> mc.gui.screen() == null), "동의 창이 뜨면 안 된다");
        near(ctx.takeScreenshot("server-display-shader"), 0.3, 0.2, BLUE, "셰이더 층만 비고 바탕은 보인다");
    }

    /** 모드 코드({@code ServerSync.setDisplay}): 바로 바뀌고 태그에 적힌다. 다른 data 는 건드리지 않는다. */
    private void modApi(ClientGameTestContext ctx, TestServerContext server, int id) {
        DisplayContent want = DisplayContent.of("server:gt_sd/green").size(80, 40).params(Map.of("who", "Sam", "n", 7, "r", 0.25, "on", false));
        server.runOnServer(s -> ServerSync.setDisplay(find(s), want));
        shows(ctx, id, "green", "setDisplay");
        check(ctx.computeOnClient(mc -> shown(id, "p")).equals("Sam"), "여는 값");
        check(want.equals(server.computeOnServer(s -> ServerSync.display(find(s)))), "태그에서 읽으면 같다: " + server.computeOnServer(s -> ServerSync.display(find(s))));
        check(run(server, "data get entity " + ONE + " data.keep").endsWith("1"), "다른 data 는 그대로다");
        server.runOnServer(s -> ServerSync.clearDisplay(find(s)));
        waitFor(ctx, mc -> CarriedDisplays.count() == 0, "clearDisplay");
        check(server.computeOnServer(s -> ServerSync.display(find(s)) == null && !find(s).isRemoved()), "엔티티는 남는다");
    }

    /** {@code /serverui display spawn|set|clear}. */
    private void commands(ClientGameTestContext ctx, TestServerContext server) {
        String said = run(server, "serverui display spawn server:gt_sd 80 40 " + AT + " 0 0");
        check(said.equals(reply(server, "better_uiux.server.cmd.display_spawned", "server:gt_sd", 80, 40)), "spawn 의 답: " + said);
        run(server, "tag @e[type=item_display] add gt_sd");
        int id = entity(server);
        shows(ctx, id, "index", "spawn");
        near(ctx.takeScreenshot("server-display-spawn"), 0.3, 0.2, RED, "spawn 으로 놓은 것이 보인다");

        said = run(server, "serverui display set " + THE + " gt_sd_flat");
        check(said.equals(reply(server, "better_uiux.server.cmd.display_set", "gt_sd_flat", 1)), "set 의 답: " + said);
        shows(ctx, id, "flat", "낱개 화면");
        near(ctx.takeScreenshot("server-display-flat"), 0.3, 0.2, BLUE, "낱개 화면이 보인다");
        check(server.computeOnServer(s -> ServerSync.display(find(s))).equals(DisplayContent.of("gt_sd_flat").size(80, 40)), "크기는 그대로다");
        run(server, "serverui display set " + THE + " server:gt_sd/green 120 80");
        check(server.computeOnServer(s -> ServerSync.display(find(s))).equals(DisplayContent.of("server:gt_sd/green").size(120, 80)), "크기도 바꾼다");
        said = run(server, "serverui display set " + THE + " server:gt_sd/typo");
        check(said.contains(reply(server, "better_uiux.server.cmd.display_unknown_screen", "server:gt_sd/typo")), "번들에 없는 화면을 알린다: " + said);
        said = run(server, "serverui display set @a server:gt_sd");
        check(said.equals(reply(server, "better_uiux.server.cmd.display_not_display")), "Display 가 아니다: " + said);

        said = run(server, "serverui display clear @e");
        check(said.equals(reply(server, "better_uiux.server.cmd.display_cleared", 1)), "clear 의 답: " + said);
        waitFor(ctx, mc -> CarriedDisplays.count() == 0, "clear");
        said = run(server, "serverui display clear " + THE);
        check(said.equals(reply(server, "better_uiux.server.cmd.display_none")), "뗄 것이 없다: " + said);
        run(server, "kill " + THE);

        // 크기·자리·회전을 안 적으면: 160x90, 명령을 친 자리, 친 사람을 마주 본다
        run(server, "execute as @a at @s positioned " + AT + " run serverui display spawn server:gt_sd");
        run(server, "tag @e[type=item_display] add gt_sd");
        shows(ctx, entity(server), "index", "기본값으로 spawn");
        near(ctx.takeScreenshot("server-display-facing"), 0.3, 0.2, RED, "마주 본다");
        check(server.computeOnServer(s -> ServerSync.display(find(s))).equals(DisplayContent.of("server:gt_sd")), "기본 크기");
        run(server, "kill " + THE);

        List<String> offered = server.computeOnServer(s -> {
            var parsed = s.getCommands().getDispatcher().parse("serverui display spawn gt_sd", s.createCommandSourceStack());
            return s.getCommands().getDispatcher().getCompletionSuggestions(parsed).join().getList().stream().map(x -> x.getText()).toList();
        });
        check(offered.contains("gt_sd_flat"), "화면 id 를 제안한다: " + offered);
        waitFor(ctx, mc -> CarriedDisplays.count() == 0, "kill");
        empty(ctx, "명령 뒤");
    }

    /** 싱글플레이: 월드를 다시 열어도 남아 있고, 내 파일이므로 스크립트가 돈다. */
    private void singleplayer(ClientGameTestContext ctx) {
        TestWorldSave save;
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            save = world.getWorldSave();
            world.getConnection().waitForChunksRender();
            waitFor(ctx, mc -> ClientSync.active() && UiPacks.get("server:gt_sd") != null, "내장 서버");
            settle(ctx, world.getServer());
            run(world.getServer(), "serverui display spawn server:gt_sd/script 80 40 " + AT + " 0 0");
            run(world.getServer(), "tag @e[type=item_display] add gt_sd");
            int id = entity(world.getServer());
            shows(ctx, id, "scripted", "내 파일의 스크립트");
            check(ctx.computeOnClient(mc -> shown(id, "self")).equals("SecurityError server:gt_sd/script 80  true"),
                    "서버 표시물의 스크립트는 자기 자리만 읽고 놓지는 못한다: " + ctx.computeOnClient(mc -> shown(id, "self")));
        }
        empty(ctx, "월드를 나간 뒤");
        try (TestSingleplayerContext world = save.open()) {
            world.getConnection().waitForChunksRender();
            waitFor(ctx, mc -> CarriedDisplays.count() == 1, "저장한 표시물");
            shows(ctx, entity(world.getServer()), "scripted", "월드를 다시 연 뒤");
        }
    }

    // ---- 도우미 ----

    private static void settle(ClientGameTestContext ctx, TestServerContext server) {
        for (String c : new String[] {"gamerule advance_time false", "time set noon", "gamemode spectator @a"}) run(server, c);
        view(server, DISTANCE);
        ctx.waitTicks(40);
    }

    /** 표시물 앞 이만큼에서 마주 본다. */
    private static void view(TestServerContext server, double distance) {
        run(server, "execute in minecraft:overworld run tp @a " + X + " " + (Y - EYE) + " " + (Z + distance) + " 180 0");
    }

    private static Display find(MinecraftServer s) {
        for (ServerLevel l : s.getAllLevels()) for (Entity e : l.getAllEntities()) if (e instanceof Display d && d.entityTags().contains("gt_sd")) return d;
        throw new AssertionError("gt_sd 엔티티가 없다");
    }

    private static int entity(TestServerContext server) { return server.computeOnServer(s -> find(s).getId()); }

    /** 엔티티의 문서가 읽히고 그려졌으며 {@code #t} 글자가 {@code text} 다. */
    private static void shows(ClientGameTestContext ctx, int id, String text, String what) {
        waitFor(ctx, mc -> CarriedDisplays.of(id) != null && shown(id, "t").equals(text) && DisplayManager.texture(CarriedDisplays.of(id)).target() != null, what);
        ctx.waitTicks(3);
    }

    private static String shown(int id, String element) {
        UiDisplay d = CarriedDisplays.of(id);
        UiDocument doc = d == null ? null : d.document();
        if (doc == null || doc.query("#" + element) == null) return "";
        String text = doc.query("#" + element).text();
        return text == null ? "" : doc.resolveText(text);
    }

    private static void empty(ClientGameTestContext ctx, String when) {
        waitFor(ctx, mc -> DisplayManager.stats().equals(new DisplayManager.Stats(0, 0, 0, 0)) && OPEN.isEmpty() && CarriedDisplays.count() == 0, when + " 남는 것이 없어야 한다");
    }

    private static String stats(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> DisplayManager.stats() + ", 서버 표시물 " + CarriedDisplays.count() + ", 문서 " + OPEN.stream().map(UiDocument::warnings).toList());
    }

    private static void waitFor(ClientGameTestContext ctx, Predicate<Minecraft> cond, String what) {
        try {
            ctx.waitFor(cond, 400);
        } catch (AssertionError e) {
            throw new AssertionError(what + " (기다렸지만 되지 않았다): " + stats(ctx), e);
        }
    }

    /** 콘솔로 명령을 넣고 답을 돌려준다. */
    private static String run(TestServerContext server, String cmd) {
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

    private static String reply(TestServerContext server, String key, Object... args) {
        return server.computeOnServer(s -> "[better-uiux] " + McI18n.component(I18n.msg(key, args)).getString());
    }

    /** 화면 가운데에서 오른쪽·위로 몇 블록(카메라에서 {@code distance} 떨어진 면)인 곳의 색이 {@code want} 와 다른 정도. */
    private static int diff(Path shot, double right, double up, double distance, int want) {
        BufferedImage img;
        try {
            img = ImageIO.read(shot.toFile());
        } catch (IOException e) {
            throw new AssertionError(shot.toString(), e);
        }
        double f = img.getHeight() / 2.0 / Math.tan(Math.toRadians(35)) / distance;
        int got = img.getRGB((int) Math.round(img.getWidth() / 2.0 + f * right), (int) Math.round(img.getHeight() / 2.0 - f * up)), worst = 0;
        for (int s = 0; s <= 16; s += 8) worst = Math.max(worst, Math.abs((got >> s & 0xFF) - (want >> s & 0xFF)));
        return worst;
    }

    private static void near(Path shot, double right, double up, int want, String what) { near(shot, right, up, DISTANCE, want, what); }

    private static void near(Path shot, double right, double up, double distance, int want, String what) {
        int d = diff(shot, right, up, distance, want);
        check(d <= 12, what + ": 색이 " + d + " 만큼 다르다 (" + shot.getFileName() + ")");
    }

    private static void far(Path shot, double right, double up, int not, String what) { far(shot, right, up, DISTANCE, not, what); }

    private static void far(Path shot, double right, double up, double distance, int not, String what) {
        check(diff(shot, right, up, distance, not) > 100, what + ": 보이면 안 된다 (" + shot.getFileName() + ")");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    // ---- 시험용 화면 ----

    private static String screen(String color, String text) {
        return "<screen use=\"none\"><style>screen { background: " + color + "; } label { font-size: 4; }</style><column anchor=\"top-left\"><label id=\"t\" text=\"" + text
                + "\"/><label id=\"p\" text=\"{params.who}/{params.n}/{params.r}/{params.on}/{params.none}\"/><label id=\"v\" text=\"{server.gt_sd_value}\"/></column></screen>";
    }

    private void writeFixtures() throws IOException {
        deleteFixtures();
        write("gt_sd/manifest.json", "{\"format\": 1}");
        write("gt_sd/index.uiml", screen("#FF0000", "index"));
        write("gt_sd/green.uiml", "<screen use=\"none\"><style>screen { background: #00FF00; } label { font-size: 4; }</style>"
                + "<column anchor=\"top-left\"><label id=\"t\" text=\"green\"/><label id=\"p\" text=\"{params.who}\"/></column></screen>");
        write("gt_sd/script.uiml", "<screen use=\"none\"><label id=\"t\" text=\"static\"/><label id=\"self\" text=\"\"/><script><![CDATA["
                + "const display = require('uiux:display'); let write = 'allowed';"
                + "try { display.show('server:gt_sd/index', {x: 0, y: 0, z: 0}); } catch (e) { write = e.name; }"
                + "const me = display.self; document.getElementById('self').setAttribute('text', [write, me.screen, me.width, me.entity, me.distance < 10].join(' '));"
                + "document.getElementById('t').setAttribute('text', 'scripted'); ]]></script></screen>");
        write("gt_sd/fx/spin.fsh", "vec4 effect(vec2 uv, vec4 color) { float x = 0.0; while (x < 2.0) { x += uv.x * 0.0; } return vec4(x); }");
        write("gt_sd/spin.uiml", "<screen use=\"none\"><style>screen { background: #0000FF; } label { font-size: 4; } panel { background-image: shader('fx/spin.fsh'); }</style>"
                + "<panel width=\"80\" height=\"40\" anchor=\"top-left\"><label id=\"t\" text=\"spin\"/></panel></screen>");
        write("gt_sd_flat.uiml", screen("#0000FF", "flat"));
    }

    private void write(String file, String text) {
        try {
            Files.createDirectories(ui.resolve(file).getParent());
            Files.writeString(ui.resolve(file), text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void deleteFixtures() {
        try {
            Files.deleteIfExists(ui.resolve("gt_sd_flat.uiml"));
            if (!Files.isDirectory(ui.resolve("gt_sd"))) return;
            try (var files = Files.walk(ui.resolve("gt_sd"))) {
                for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
