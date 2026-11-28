package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.AtlasTextures;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * CSS 의 게임 리소스 이미지: {@code minecraft("block/dirt")}, 애니메이션 텍스처({@code block/water_still}, 블록 아틀라스의 현재 프레임),
 * GUI 스프라이트 {@code sprite("widget/button")}(크기를 GUI 아틀라스에서 읽고, border-image 조각은 아틀라스에서 잘라 그린다). 실제 화면 픽셀로 확인한다.
 */
@SuppressWarnings("UnstableApiUsage")
public class AtlasTexturesClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        writeFixture();
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            atlasLookups(ctx);
            open(ctx, "gt_atlas");
            ctx.waitTicks(10);
            List<String> warnings = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).document().warnings());
            check(warnings.isEmpty(), "경고 없이 읽혀야 한다: " + warnings);
            drawCommands(ctx);
            pixels(ctx);
        }
    }

    /** 아틀라스 찾기: 물은 애니메이션 스프라이트(한 프레임 16x16), 흙은 애니메이션이 아니라 낱장, 버튼은 GUI 스프라이트(200x20). */
    private void atlasLookups(ClientGameTestContext ctx) {
        int[] water = ctx.computeOnClient(mc -> {
            var s = AtlasTextures.animated("minecraft:textures/block/water_still.png");
            return s == null ? null : AtlasTextures.size(s);
        });
        check(water != null && water[0] == 16 && water[1] == 16, "water_still 은 블록 아틀라스의 애니메이션 스프라이트(16x16)여야 한다: " + str(water));
        boolean dirtAnimated = ctx.computeOnClient(mc -> AtlasTextures.animated("minecraft:textures/block/dirt.png") != null);
        check(!dirtAnimated, "dirt 는 애니메이션이 아니라 낱장 텍스처로 그린다");
        int[] button = ctx.computeOnClient(mc -> {
            var s = AtlasTextures.gui("sprite:minecraft:widget/button");
            return s == null ? null : AtlasTextures.size(s);
        });
        check(button != null && button[0] == 200 && button[1] == 20, "widget/button 은 GUI 아틀라스의 200x20 스프라이트: " + str(button));
        check(ctx.computeOnClient(mc -> AtlasTextures.gui("sprite:minecraft:no/such_sprite")) == null, "없는 스프라이트는 null");
    }

    /** 그리기 명령: 원래 크기를 알아서 타일이 맞게 깔린다(물은 띠 전체가 아니라 16x16 한 프레임 기준). */
    private void drawCommands(ClientGameTestContext ctx) {
        List<DrawCommand> cmds = paint(ctx);
        List<DrawCommand.DrawTexture> dirt = textures(cmds, "minecraft:textures/block/dirt.png");
        check(dirt.size() == 6 * 3, "dirt: 96x48 에 16px 타일 6x3 장: " + dirt.size());
        List<DrawCommand.DrawTexture> water = textures(cmds, "minecraft:textures/block/water_still.png");
        check(water.size() == 6 * 3, "water_still: 한 프레임(16x16) 기준으로 6x3 장: " + water.size());
        check(water.stream().allMatch(t -> t.w() == 16 && t.h() == 16), "water_still 타일은 16x16");
        List<DrawCommand.DrawTexture> tiled = textures(cmds, "sprite:minecraft:widget/button").stream()
                .filter(t -> t.y() == box(ctx, "btnrow").y).toList();
        check(tiled.size() == 2 && tiled.get(0).w() == 200, "sprite 원래 크기(200x20)로 400px 에 2장: " + tiled.size());
    }

    private void pixels(ClientGameTestContext ctx) {
        Path shot1 = ctx.takeScreenshot("atlas-1");
        ctx.waitTicks(15);
        Path shot2 = ctx.takeScreenshot("atlas-2");
        BufferedImage a = read(shot1), b = read(shot2);
        int s = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        double sx = a.getWidth() / (double) ctx.computeOnClient(mc -> mc.getWindow().getWidth());

        LayoutBox dirt = box(ctx, "dirt");
        int[] d = px(a, sx, dirt.x + 8, dirt.y + 8, s);
        int[] dAvg = avg(a, sx, dirt, s);
        check(dAvg[0] > dAvg[2] + 25 && dAvg[0] > 70, "dirt 는 갈색이어야 한다: 평균 " + hex(dAvg) + " (한 점 " + hex(d) + ")");

        LayoutBox water = box(ctx, "water");
        int[] w1 = avg(a, sx, water, s);
        check(!isNear(w1, 0x10, 0x10, 0x10, 30), "water_still 이 그려져야 한다: " + hex(w1));
        java.util.Set<Integer> shades = new java.util.HashSet<>();
        for (int y = water.y + 1; y < water.y + 17; y++) for (int x = water.x + 1; x < water.x + 17; x++) {
            int[] c = px(a, sx, x, y, s);
            shades.add(c[0] << 16 | c[1] << 8 | c[2]);
        }
        check(shades.size() >= 4, "water_still 은 무늬가 보여야 한다(아틀라스의 여백이 아니라 스프라이트 칸을 읽는다): 색 " + shades.size() + "가지");
        long diff = diff(a, b, sx, water, s);
        check(diff > 0, "water_still 은 시간이 지나면 다른 프레임이 보여야 한다(바뀐 픽셀 수 " + diff + ")");
        long dirtDiff = diff(a, b, sx, dirt, s);
        check(dirtDiff == 0, "dirt 는 그대로여야 한다(바뀐 픽셀 수 " + dirtDiff + ")");

        LayoutBox btn = box(ctx, "btn");
        int[] bc = px(a, sx, btn.x + btn.w / 2, btn.y + btn.h / 2, s);
        check(Math.abs(bc[0] - bc[1]) < 16 && Math.abs(bc[1] - bc[2]) < 16 && bc[0] > 60 && bc[0] < 230, "sprite(widget/button) 가운데는 회색: " + hex(bc));
        LayoutBox frame = box(ctx, "frame");
        int[] fc = px(a, sx, frame.x + frame.w / 2, frame.y + frame.h / 2, s);
        check(Math.abs(fc[0] - fc[1]) < 16 && Math.abs(fc[1] - fc[2]) < 16 && fc[0] > 60, "border-image: sprite(...) fill 가운데는 버튼 가운데(회색): " + hex(fc));
        int[] fe = px(a, sx, frame.x + frame.w / 2, frame.y, s), fe2 = px(a, sx, frame.x + frame.w / 2, frame.y + 2, s);
        check(isNear(fe, 0, 0, 0, 12), "border-image: sprite(...) 위쪽 변의 맨 바깥 줄은 버튼의 검은 외곽선: " + hex(fe));
        check(fe2[0] > 60 && Math.abs(fe2[0] - fe2[2]) < 16, "border-image: sprite(...) 외곽선 안쪽은 버튼의 회색: " + hex(fe2));
    }

    // ---- 준비/도우미 ----

    private void writeFixture() {
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.writeString(base.resolve("ui/gt_atlas.uiml"), """
                    <screen>
                      <style>
                        screen { background: #101010; }
                        #dirt { width: 96; height: 48; background: minecraft("block/dirt") repeat; }
                        #water { width: 96; height: 48; background-image: minecraft('block/water_still'); }
                        #btn { width: 120; height: 20; background: sprite("widget/button") no-repeat; background-size: 100% 100%; }
                        #btnrow { width: 400; height: 20; background-image: sprite("widget/button"); }
                        #frame { width: 80; height: 30; border-image: sprite("widget/button") 3 fill; }
                      </style>
                      <column gap="8" anchor="top-left" x="20" y="20">
                        <row gap="8"><panel id="dirt"/><panel id="water"/></row>
                        <panel id="btn"/>
                        <panel id="btnrow"/>
                        <panel id="frame"/>
                      </column>
                    </screen>
                    """);
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
    }

    private void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, false));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id));
        ctx.waitTicks(5);
    }

    private List<DrawCommand> paint(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            ((UiScreen) mc.gui.screen()).document().paint(l, -1, -1);
            return l.commands();
        });
    }

    private static List<DrawCommand.DrawTexture> textures(List<DrawCommand> cmds, String texture) {
        return cmds.stream().filter(c -> c instanceof DrawCommand.DrawTexture t && t.texture().equals(texture)).map(c -> (DrawCommand.DrawTexture) c).toList();
    }

    private LayoutBox box(ClientGameTestContext ctx, String id) {
        LayoutBox b = ctx.computeOnClient(mc -> findBox(((UiScreen) mc.gui.screen()).document().layout(), id));
        check(b != null, "요소 #" + id + " 없음");
        return b;
    }

    private static LayoutBox findBox(LayoutBox root, String id) {
        if (id.equals(root.id())) return root;
        for (LayoutBox c : root.children) {
            LayoutBox f = findBox(c, id);
            if (f != null) return f;
        }
        return null;
    }

    private static BufferedImage read(Path p) {
        try {
            return ImageIO.read(p.toFile());
        } catch (IOException e) {
            throw new AssertionError("스크린샷을 읽지 못했다: " + p + " " + e, e);
        }
    }

    private static int[] px(BufferedImage img, double sx, int gx, int gy, int s) {
        int x = (int) Math.min(img.getWidth() - 1, Math.round((gx * s + s / 2.0) * sx)), y = (int) Math.min(img.getHeight() - 1, Math.round((gy * s + s / 2.0) * sx));
        int p = img.getRGB(x, y);
        return new int[] {p >> 16 & 0xFF, p >> 8 & 0xFF, p & 0xFF};
    }

    /** 상자 안 GUI 픽셀마다 한 점씩 읽은 평균 색. */
    private static int[] avg(BufferedImage img, double sx, LayoutBox b, int s) {
        long r = 0, g = 0, bl = 0, n = 0;
        for (int y = b.y + 1; y < b.y + b.h - 1; y++) {
            for (int x = b.x + 1; x < b.x + b.w - 1; x++) {
                int[] c = px(img, sx, x, y, s);
                r += c[0];
                g += c[1];
                bl += c[2];
                n++;
            }
        }
        return new int[] {(int) (r / n), (int) (g / n), (int) (bl / n)};
    }

    /** 두 스크린샷에서 상자 안 GUI 픽셀 중 색이 다른 점의 수. */
    private static long diff(BufferedImage a, BufferedImage b, double sx, LayoutBox box, int s) {
        long n = 0;
        for (int y = box.y + 1; y < box.y + box.h - 1; y++) {
            for (int x = box.x + 1; x < box.x + box.w - 1; x++) {
                int[] p = px(a, sx, x, y, s), q = px(b, sx, x, y, s);
                if (p[0] != q[0] || p[1] != q[1] || p[2] != q[2]) n++;
            }
        }
        return n;
    }

    private static boolean isNear(int[] c, int r, int g, int b, int tol) {
        return Math.abs(c[0] - r) <= tol && Math.abs(c[1] - g) <= tol && Math.abs(c[2] - b) <= tol;
    }

    private static String hex(int[] c) { return String.format("#%02X%02X%02X", c[0], c[1], c[2]); }

    private static String str(int[] a) { return a == null ? "null" : a[0] + "x" + a[1]; }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
