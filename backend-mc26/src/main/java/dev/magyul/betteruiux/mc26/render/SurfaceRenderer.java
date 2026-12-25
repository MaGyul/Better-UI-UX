package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * GUI 그림을 창이 아니라 텍스처에 그린다(UI Display, F13, docs/ui-display-plan.md).
 * <p>주 GUI 와 따로인 {@link GuiRenderState}·{@link GuiRenderer} 를 하나 두고 모든 표면이 차례로 쓴다. {@code GuiRenderer} 는 그릴 곳과 투영·자르기·아이템 크기를
 * 주 화면({@code mainRenderTarget})과 창 상태({@code windowRenderState})에서 읽으므로, 그리는 동안만 표면의 것으로 바꾼다(대상은 믹스인 {@link #target}).
 * 아이템 아틀라스는 GUI 배율이 바뀌면 통째로 다시 만들어지기 때문에 배율은 모든 표면이 같다(D50).</p>
 * <p>주 GUI 를 그린 직후({@link #afterGui})에만 그린다. 렌더 스레드에서만 쓴다.</p>
 */
public final class SurfaceRenderer {
    private SurfaceRenderer() {}

    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    /** 두 번째 {@link GuiRenderer} 를 만든다. Picture-in-Picture 렌더러 목록의 형이 로더마다 달라 로더가 넘긴다. */
    public interface Factory {
        GuiRenderer create(GuiRenderState state, FeatureRenderDispatcher features);
    }

    /** 1 GUI px 의 텍스처 점 수(D50). */
    private static int scale = 2;

    private static Factory factory;
    private static GuiRenderState state;
    private static GuiRenderer renderer;
    /** 지금 그리는 표면(없으면 null). */
    private static RenderTarget drawing;
    private static Runnable pass;
    private static int failures;
    private static long lastPassNanos;
    private static int lastPassSurfaces, surfaces;
    private static long drawn;

    /** 이만큼 잇따라 실패하면 이번 실행에서는 더 그리지 않는다(매 프레임 같은 오류를 내지 않게). */
    private static final int MAX_FAILURES = 5;

    /** 로더가 시작할 때 한 번. */
    public static void install(Factory f) { factory = f; }

    /** 주 GUI 를 그린 뒤 표면을 그리는 일({@code DisplayManager}). */
    public static void setPass(Runnable r) { pass = r; }

    public static int scale() { return scale; }

    /** 다음 그리기부터 쓰는 배율(1~4). */
    public static void setScale(int s) { scale = Math.clamp(s, 1, 4); }

    /** 지금 표면을 그리는 중인가. */
    public static boolean active() { return drawing != null; }

    /** {@code GuiRenderer.draw} 믹스인: 표면을 그리는 중이면 그 대상, 아니면 원래(주 화면). */
    public static RenderTarget target(RenderTarget main) { return drawing != null ? drawing : main; }

    /** {@code GameRenderer.render} 믹스인: 주 GUI 를 다 그린 직후. */
    public static void afterGui() {
        if (pass == null || factory == null || failures >= MAX_FAILURES) return;
        long start = System.nanoTime();
        surfaces = 0;
        pass.run();
        if (surfaces == 0) return;
        if (renderer != null) renderer.endFrame();                         // 아이템 아틀라스의 이번 프레임 끝
        lastPassSurfaces = surfaces;
        lastPassNanos = System.nanoTime() - start;
    }

    /**
     * 표면 하나를 새로 그린다. {@link #afterGui} 안에서만 부른다.
     *
     * @param width 표면의 폭(GUI px), {@code height} 높이
     * @return 그렸으면 true. 실패하면 false 이고 텍스처의 내용은 비었거나 옛것일 수 있다
     */
    public static boolean draw(SurfaceTexture texture, int width, int height, Consumer<McGfx> painter) {
        if (factory == null || failures >= MAX_FAILURES) return false;
        if (drawing != null) throw new IllegalStateException("a surface is already being drawn");
        Minecraft mc = Minecraft.getInstance();
        WindowRenderState window = mc.gameRenderer.gameRenderState().windowRenderState;
        int w = window.width, h = window.height, s = window.guiScale;
        try {
            if (renderer == null) {
                state = new GuiRenderState();
                renderer = factory.create(state, mc.gameRenderer.featureRenderDispatcher());
            }
            RenderTarget t = texture.ensure(width * scale, height * scale);
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(t.getColorTexture(), GuiRenderer.CLEAR_COLOR, t.getDepthTexture(), 0.0);
            window.width = t.width;
            window.height = t.height;
            window.guiScale = scale;
            drawing = t;
            PackShaders.beginSurface();
            painter.accept(new McGfx(new SurfaceGraphics(mc, state, width, height), mc.font));
            mc.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);  // 앞 표면의 엔티티·3D 미리보기가 바꿨을 수 있다
            renderer.render();
            failures = 0;
            surfaces++;
            drawn++;
            return true;
        } catch (RuntimeException e) {
            failures++;
            LOG.warn("[better-uiux] could not draw a UI display surface ({}/{}{})", failures, MAX_FAILURES, failures >= MAX_FAILURES ? ", giving up" : "", e);
            discard();                                                     // 반쯤 모은 상태를 다음 표면에 넘기지 않는다
            return false;
        } finally {
            drawing = null;
            window.width = w;
            window.height = h;
            window.guiScale = s;
        }
    }

    private static void discard() {
        GuiRenderer r = renderer;
        renderer = null;
        state = null;
        if (r == null) return;
        try {
            r.close();
        } catch (RuntimeException e) {
            LOG.debug("[better-uiux] closing the surface renderer failed", e);
        }
    }

    /** 표면이 하나도 없을 때: 두 번째 렌더러가 쥔 버퍼와 아이템 아틀라스를 놓는다(다음에 그릴 때 다시 만든다). */
    public static void release() {
        if (drawing == null) discard();
    }

    /** 표면을 그린 마지막 프레임에 걸린 CPU 시간(나노초)과 그 표면 수(GameTest 용). */
    public static long lastPassNanos() { return lastPassNanos; }

    public static int lastPassSurfaces() { return lastPassSurfaces; }

    /** 지금까지 그린 표면 수(GameTest 용). */
    public static long drawn() { return drawn; }

    /** 잇따라 실패한 횟수(GameTest 용). */
    public static int failures() { return failures; }
}
