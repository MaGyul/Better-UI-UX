package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.script.ScriptStorage;
import dev.magyul.betteruiux.core.script.StorageLocations;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.hud.HudManager;
import dev.magyul.betteruiux.mc26.script.WorldStorage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * F12a(D41, D42): 월드별 저장소. 월드 A 에서 Java({@code doc.worldData()}, {@code UiApi.worldData(modId)})로 쓴 값은 스크립트
 * {@code worldStorage} 에 보이고({@code storage} 이벤트), 나가면 A 의 세이브 폴더에 저장된다. 월드 B 에는 없다. 월드를 넘어 살아 있는 HUD 문서는
 * 들어가고 나갈 때마다 {@code storage} 이벤트({@code key === null})를 받는다. 월드 밖에서는 {@code worldStorage === null}.
 */
@SuppressWarnings("UnstableApiUsage")
public class WorldStorageClientGameTest implements FabricClientGameTest {
    private static final String HUD_ID = "packs:gt_world/hud";
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        Path packs = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks");
        write(packs.resolve("gt_world/manifest.json"), "{\"format\": 1}");
        // #r = 값:세계 바뀜 이벤트 수:지금 월드 안인가
        write(packs.resolve("gt_world/hud.uiml"), """
                <hud>
                  <label id="r" anchor="top-left" x="4" y="40" text="-"/>
                  <script><![CDATA[
                let swaps = 0;
                const show = () => document.getElementById('r').setAttribute('text',
                    [worldStorage === null ? 'none' : String(worldStorage.getItem('v')), swaps, worldStorage !== null].join(':'));
                window.addEventListener('storage', e => {
                  if (e.key === null && e.storageArea === worldStorage) swaps++;
                  show();
                });
                show();
                  ]]></script>
                </hud>
                """);
        config(Map.of("scripting.enabled", "true", "hud.ids", "\"" + HUD_ID + "\""));
        ctx.runOnClient(mc -> UiApi.reloadPacks());
        Path saveA;
        try {
            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                waitUntil(ctx, mc -> WorldStorage.current() != null && result().endsWith(":true"), "월드 A 에서 HUD 가 worldStorage 를 본다: " + ctx.computeOnClient(mc -> result()));
                saveA = ctx.computeOnClient(mc -> WorldStorage.current().saveDir());
                check(saveA != null, "싱글플레이는 세이브 폴더가 월드 키");
                ctx.runOnClient(mc -> {
                    hud().worldData().orElseThrow().set("v", "A");
                    UiApi.worldData("gt_mod").orElseThrow().set("m", 1);
                });
                waitUntil(ctx, mc -> result().startsWith("A:"), "Java 가 쓴 값이 스크립트에 storage 이벤트로 간다: " + ctx.computeOnClient(mc -> result()));
            }
            waitUntil(ctx, mc -> mc.level == null, "월드 A 를 나간다");
            waitUntil(ctx, mc -> WorldStorage.current() == null, "월드 밖");
            check(ctx.computeOnClient(mc -> UiApi.worldData("gt_mod").isEmpty() && (hud() == null || hud().worldData().isEmpty())), "월드 밖에서는 빈 값");
            Path fileA = saveA.resolve("better-uiux").resolve(StorageLocations.safe("packs:gt_world") + ".uidat");
            Path modA = saveA.resolve("better-uiux/mods/gt_mod.uidat");
            for (int i = 0; i < 100 && !(Files.isRegularFile(fileA) && Files.isRegularFile(modA)); i++) ctx.waitTick();
            check(Files.isRegularFile(fileA), "나갈 때 세이브 폴더에 쓴다: " + fileA);
            check("A".equals(new ScriptStorage(fileA, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis).get("v")), "월드 A 파일에 값");
            check(Double.valueOf(1).equals(new ScriptStorage(modA, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis).get("m")), "모드 저장소(D42)도 세이브 폴더에");

            try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                waitUntil(ctx, mc -> WorldStorage.current() != null && result().endsWith(":true"), "월드 B 에서 HUD 가 worldStorage 를 본다: " + ctx.computeOnClient(mc -> result()));
                Path saveB = ctx.computeOnClient(mc -> WorldStorage.current().saveDir());
                check(!saveA.equals(saveB), "다른 세이브: " + saveA + " / " + saveB);
                waitUntil(ctx, mc -> result().startsWith("null:"), "월드 B 에는 A 의 값이 없다: " + ctx.computeOnClient(mc -> result()));
                check(ctx.computeOnClient(mc -> UiApi.worldData("gt_mod").orElseThrow().get("m") == null), "모드 저장소도 월드마다");
                int swaps = Integer.parseInt(ctx.computeOnClient(mc -> result()).split(":")[1]);
                check(swaps >= 2, "살아 있는 HUD 는 월드를 오갈 때마다 storage 이벤트를 받는다: " + ctx.computeOnClient(mc -> result()));
            }
        } finally {
            config(Map.of("scripting.enabled", "false", "hud.ids", "\"\""));
            ctx.runOnClient(mc -> {
                UiApi.reloadPacks();
                mc.gui.setScreen(new TitleScreen());
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static UiDocument hud() {
        try {
            Field f = HudManager.class.getDeclaredField("DOCS");
            f.setAccessible(true);
            return ((Map<String, UiDocument>) f.get(null)).get(HUD_ID);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String result() {
        UiDocument d = hud();
        UiElement r = d == null ? null : d.query("#r");
        return r == null ? "-" : r.attr("text");
    }

    private static void waitUntil(ClientGameTestContext ctx, Predicate<Minecraft> cond, String what) {
        for (int i = 0; i < 200; i++) {
            if (ctx.computeOnClient(cond::test)) return;
            ctx.waitTick();
        }
        throw new AssertionError(what);
    }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void write(Path p, String text) {
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, text);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
