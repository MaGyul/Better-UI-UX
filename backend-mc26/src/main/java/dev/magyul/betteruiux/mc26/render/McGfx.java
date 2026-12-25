package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.api.UiGfx;
import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link UiGfx} → 마인크래프트 26.3 GUI 렌더 상태 수집기({@link GuiGraphicsExtractor}) 변환.
 * 공식 GUI 경로만 사용하므로 Vulkan/OpenGL 어느 렌더러에서도 동일하게 동작한다(직접 GL 호출 없음).
 */
public final class McGfx implements UiGfx {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private final GuiGraphicsExtractor g;
    private final Font font;

    public McGfx(GuiGraphicsExtractor g, Font font) {
        this.g = g;
        this.font = font;
    }

    /** 게임의 그리기 객체(바닐라 위젯을 그대로 그릴 때). */
    public GuiGraphicsExtractor graphics() { return g; }

    /** 창이 아니라 UI Display 의 표면(텍스처)에 그리는가(F13): 뒤 흐림이 없고, 마우스가 없고, 팩 셰이더를 그리지 않는다. */
    public boolean surface() { return g instanceof SurfaceGraphics; }

    /** {@code sprite:<id>} 이미지: GUI 아틀라스의 스프라이트(버튼, 슬롯 ...). 스프라이트의 늘이기 방식(nine-slice/tile)을 따른다. */
    static boolean isSprite(String src) { return src != null && src.startsWith("sprite:"); }

    /**
     * 스프라이트의 일부 영역(u, v, regionW, regionH; texW x texH 기준)을 그린다. 전체면 스프라이트의 늘이기 방식(nine-slice/tile)을 따르고,
     * 일부면(border-image 조각 등) 아틀라스의 그 칸에서 잘라 그린다.
     */
    private void drawSprite(RenderPipeline pipeline, String src, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH, int argb) {
        if (u != 0 || v != 0 || regionW != texW || regionH != texH) {
            net.minecraft.client.renderer.texture.TextureAtlasSprite s = AtlasTextures.gui(src);
            if (s != null) {
                AtlasTextures.blit(g, pipeline, s, x, y, w, h, u, v, regionW, regionH, texW, texH, argb);
                return;
            }
        }
        drawSprite(src, x, y, w, h, argb);
    }

    private void drawSprite(String src, int x, int y, int w, int h, int argb) {
        Identifier id = Identifier.tryParse(src.substring("sprite:".length()));
        if (id == null) {
            LOG.warn("[better-uiux] invalid sprite id '{}'", src);
            reportBadId("sprite", src);
            return;
        }
        g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h, argb);
    }

    private static java.lang.reflect.Field renderStateField;
    private static boolean renderStateFieldFailed;

    /**
     * 위젯이 GUI 의 Picture-in-Picture(오프스크린으로 그려 GUI 에 붙이는 3D) 상태를 올린다.
     * {@link GuiGraphicsExtractor} 가 이를 위한 공개 메서드를 주지 않아(엔티티/책/배너 전용만 있다) 비공개 필드 {@code guiRenderState} 를
     * 이름으로 읽는다. 26.x 는 난독화가 없어 이름이 고정이고, 실패하면 한 번만 경고하고 그리지 않는다.
     */
    public void addPictureInPicture(net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState state) {
        if (renderStateFieldFailed) return;
        try {
            if (renderStateField == null) {
                renderStateField = GuiGraphicsExtractor.class.getDeclaredField("guiRenderState");
                renderStateField.setAccessible(true);
            }
            ((net.minecraft.client.renderer.state.gui.GuiRenderState) renderStateField.get(g)).addPicturesInPictureState(state);
        } catch (ReflectiveOperationException | RuntimeException e) {
            renderStateFieldFailed = true;
            LOG.warn("[better-uiux] cannot draw <mc-viewer> (GuiGraphicsExtractor.guiRenderState not readable): {}", e.toString());
        }
    }

    /** 외부 이미지/영상을 쓸 수 없으면 지금 그리는 문서에 경고로 남긴다(오류 화면의 RESOURCE). */
    private static void reportExternalFailure(String texture) {
        String src = texture, why;
        if (MediaPlayers.handles(texture)) {
            String[] f = MediaPlayers.failure(texture);
            if (f == null) return;
            src = f[0];
            why = f[1];
        } else {
            why = ExternalVideos.handles(texture) ? ExternalVideos.failure(texture) : ExternalImages.failure(texture);
        }
        if (why != null) dev.magyul.betteruiux.core.doc.UiDocument.reportResource(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.diag.resource_failed", src, why));
    }

    private static void reportBadId(String what, String id) {
        dev.magyul.betteruiux.core.doc.UiDocument.reportResource(dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.diag.resource_bad_id", what, id));
    }

    @Override
    public void fillRect(int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + h, argb);
    }

    @Override
    public void fillGradient(int x, int y, int w, int h, int topArgb, int bottomArgb) {
        g.fillGradient(x, y, x + w, y + h, topArgb, bottomArgb);
    }

    /** 외부 이미지/영상(file:, UI 팩, https) 또는 요소별 재생기({@code media:번호})의 동적 텍스처인가. */
    static boolean isExternal(String texture) { return MediaPlayers.handles(texture) || ExternalImages.handles(texture); }

    @Override
    public boolean drawShader(dev.magyul.betteruiux.api.ShaderSpec spec, int x, int y, int w, int h, int tl, int tr, int br, int bl, float opacity) {
        return ShaderDraws.draw(g, spec, x, y, w, h, new int[] {tl, tr, br, bl}, opacity);   // 팩 GLSL 셰이더(F10f)
    }

    @Override
    public boolean drawImageShader(dev.magyul.betteruiux.api.ShaderSpec spec, String texture, int x, int y, int w, int h, int tl, int tr, int br, int bl, float opacity) {
        return ShaderDraws.draw(g, spec, texture, x, y, w, h, new int[] {tl, tr, br, bl}, opacity);   // image-shader(F10f)
    }

    static ExternalImages.Frame externalFrame(String texture, int w, int h) {
        if (MediaPlayers.handles(texture)) return MediaPlayers.frame(texture, w, h);   // <video> 요소(요소마다 따로 재생). 그린 크기로 해독 크기를 고른다(F10v)
        return ExternalVideos.handles(texture) ? ExternalVideos.texture(texture) : ExternalImages.texture(texture);   // 배경 영상 등(src 공유, 무음)
    }

    @Override
    public void drawTexture(String texture, int x, int y, int w, int h,
                            float u, float v, int regionW, int regionH, int texW, int texH, int argb) {
        if (PlayerHeads.handles(texture)) {                          // head:self — 플레이어 얼굴(객체 글자, 알파가 먹는다)
            PlayerHeads.draw(g, font, texture, x, y, w, h, argb);
            return;
        }
        if (isSprite(texture)) {
            drawSprite(RenderPipelines.GUI_TEXTURED, texture, x, y, w, h, u, v, regionW, regionH, texW, texH, argb);
            return;
        }
        net.minecraft.client.renderer.texture.TextureAtlasSprite anim = AtlasTextures.animated(texture);
        if (anim != null) {                                          // 애니메이션 블록/아이템 텍스처: 아틀라스의 현재 프레임
            AtlasTextures.blit(g, RenderPipelines.GUI_TEXTURED, anim, x, y, w, h, u, v, regionW, regionH, texW, texH, argb);
            return;
        }
        if (isExternal(texture)) {                       // file:이름.png / .gif / .mp4 — 외부 이미지·영상(동적 텍스처)
            ExternalImages.Frame f = externalFrame(texture, w, h);
            if (f == null) {                                         // 아직 불러오는 중이거나 실패: 그 자리는 비워 둔다
                reportExternalFailure(texture);
                return;
            }
            boolean fitWhole = u == 0 && v == 0 && regionW == w && regionH == h && texW == w && texH == h;   // uv/tex 를 따로 안 줬으면 이미지 전체를 상자에 맞춘다
            if (fitWhole) g.blit(RenderPipelines.GUI_TEXTURED, f.id(), x, y, 0, 0, w, h, f.width(), f.height(), f.width(), f.height(), argb);
            else g.blit(RenderPipelines.GUI_TEXTURED, f.id(), x, y, u, v, w, h, regionW, regionH, texW, texH, argb);
            return;
        }
        Identifier id;
        try {
            id = Identifier.parse(texture);
        } catch (RuntimeException e) {
            LOG.warn("[better-uiux] invalid texture id '{}'", texture);
            reportBadId("texture", texture);
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, regionW, regionH, texW, texH, argb);
    }

    /** 색 필터를 입힌 텍스처: 색 행렬을 셰이더 정의로 가진 파이프라인으로 그린다. 파이프라인을 못 만들면 기본 동작(필터 없이 또는 틴트로). */
    @Override
    public void drawTextureFiltered(String texture, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH,
                                    int argb, float[] colorMatrix) {
        if (PlayerHeads.handles(texture)) {                          // 색 행렬은 입힐 수 없다(틴트·불투명도만)
            PlayerHeads.draw(g, font, texture, x, y, w, h, argb);
            return;
        }
        if (isSprite(texture)) {                                     // 스프라이트는 아틀라스 좌표가 따로라 필터 파이프라인을 쓰지 않는다(틴트만)
            drawSprite(texture, x, y, w, h, argb);
            return;
        }
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = FilterPipelines.get(colorMatrix);
        if (p == null) {
            UiGfx.super.drawTextureFiltered(texture, x, y, w, h, u, v, regionW, regionH, texW, texH, argb, colorMatrix);
            return;
        }
        net.minecraft.client.renderer.texture.TextureAtlasSprite anim = AtlasTextures.animated(texture);
        if (anim != null) {
            AtlasTextures.blit(g, p, anim, x, y, w, h, u, v, regionW, regionH, texW, texH, argb);
            return;
        }
        if (isExternal(texture)) {
            ExternalImages.Frame f = externalFrame(texture, w, h);
            if (f == null) return;
            boolean fitWhole = u == 0 && v == 0 && regionW == w && regionH == h && texW == w && texH == h;
            if (fitWhole) g.blit(p, f.id(), x, y, 0, 0, w, h, f.width(), f.height(), f.width(), f.height(), argb);
            else g.blit(p, f.id(), x, y, u, v, w, h, regionW, regionH, texW, texH, argb);
            return;
        }
        Identifier id = Identifier.tryParse(texture);
        if (id == null) return;
        g.blit(p, id, x, y, u, v, w, h, regionW, regionH, texW, texH, argb);
    }

    @Override
    public boolean drawRoundTexture(String texture, int x, int y, int w, int h, int tl, int tr, int br, int bl, int argb) {
        if (PlayerHeads.handles(texture)) {                          // 얼굴은 모서리를 깎지 않고 그린다
            PlayerHeads.draw(g, font, texture, x, y, w, h, argb);
            return true;
        }
        if (isSprite(texture)) {                                     // 스프라이트는 모서리를 깎지 않고 통째로 그린다
            drawSprite(texture, x, y, w, h, argb);
            return true;
        }
        if (AtlasTextures.animated(texture) != null) return false;  // 아틀라스 칸은 UV 0..1 셰이더로 깎을 수 없다: 호출자가 클립으로 다시 그린다
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = RoundPipelines.get(tl, tr, br, bl, 0, 0);
        if (p == null || w <= 0 || h <= 0) return false;
        Identifier id;
        if (isExternal(texture)) {
            ExternalImages.Frame f = externalFrame(texture, w, h);
            if (f == null) return true;                              // 아직 불러오는 중: 그 자리는 비워 둔다(근사로 그려도 비어 있다)
            id = f.id();
        } else {
            try {
                id = Identifier.parse(texture);
            } catch (RuntimeException e) {
                return false;
            }
        }
        g.blit(p, id, x, y, 0f, 0f, w, h, 1, 1, 1, 1, argb);        // UV 0..1 로 텍스처 전체를 사각형에 맞춘다(셰이더가 모양대로 자른다)
        return true;
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        g.text(font, text, x, y, argb, shadow);
    }

    @Override
    public boolean fillRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int argb) {
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = RoundPipelines.get(tl, tr, br, bl, 0, 0);
        if (p == null || w <= 0 || h <= 0) return false;
        g.blit(p, RoundPipelines.WHITE, x, y, 0f, 0f, w, h, 1, 1, 1, 1, argb);      // 1x1 흰 텍스처를 사각형 전체(UV 0..1)에 입힌다
        return true;
    }

    @Override
    public boolean fillRoundGradient(int x, int y, int w, int h, int tl, int tr, int br, int bl, dev.magyul.betteruiux.api.GradientSpec spec) {
        if (w <= 0 || h <= 0 || spec == null || spec.mode() < 0 || spec.mode() > 4) return false;
        int alpha = Math.round(Math.max(0f, Math.min(1f, spec.opacity())) * 255f);
        if (alpha == 0) return true;                                 // 다 투명하다: 그릴 것이 없다
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = RoundPipelines.getGradient(tl, tr, br, bl, spec);
        Identifier lut = p == null ? null : GradientTextures.get(spec.colors(), spec.stops());
        if (lut == null) return false;
        g.blit(p, lut, x, y, 0f, 0f, w, h, 1, 1, 1, 1, alpha << 24 | 0xFFFFFF);   // 불투명도는 띠가 아니라 정점 색으로 곱한다(셰이더: 띠 색 × 정점 색)
        return true;
    }

    @Override
    public boolean insetShadowRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int ox, int oy, int blur, int spread, int argb) {
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = RoundPipelines.getInset(tl, tr, br, bl, blur, ox, oy, spread);
        if (p == null || w <= 0 || h <= 0) return false;
        g.blit(p, RoundPipelines.WHITE, x, y, 0f, 0f, w, h, 1, 1, 1, 1, argb);
        return true;
    }

    @Override
    public boolean strokeRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int thickness, int argb) {
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = RoundPipelines.get(tl, tr, br, bl, thickness, 0);
        if (p == null || thickness <= 0 || w <= 0 || h <= 0) return false;
        g.blit(p, RoundPipelines.WHITE, x, y, 0f, 0f, w, h, 1, 1, 1, 1, argb);
        return true;
    }

    @Override
    public boolean shadowRoundRect(int x, int y, int w, int h, int tl, int tr, int br, int bl, int blur, int argb) {
        com.mojang.renderpearl.api.pipeline.RenderPipeline p = RoundPipelines.get(tl, tr, br, bl, 0, blur);
        if (p == null || blur <= 0 || w <= 0 || h <= 0) return false;
        g.blit(p, RoundPipelines.WHITE, x - blur, y - blur, 0f, 0f, w + 2 * blur, h + 2 * blur, 1, 1, 1, 1, argb);   // 그림자는 사방으로 blur 만큼 더 크게
        return true;
    }

    @Override
    public void drawStyledText(String text, int x, int y, int argb, boolean shadow, boolean italic, String fontId) {
        g.text(font, styled(text, italic, fontId), x, y, argb, shadow);
    }

    /** 기울임/글꼴 스타일을 입힌 글자. 글꼴 id 가 올바르지 않으면 기본 글꼴. */
    static net.minecraft.network.chat.Component styled(String text, boolean italic, String fontId) {
        net.minecraft.network.chat.Style style = net.minecraft.network.chat.Style.EMPTY.withItalic(italic ? Boolean.TRUE : null);
        Identifier id = fontId == null ? null : Identifier.tryParse(fontId);
        if (id != null) style = style.withFont(new net.minecraft.network.chat.FontDescription.Resource(id));
        return net.minecraft.network.chat.Component.literal(text).withStyle(style);
    }

    @Override
    public void pushClip(int x, int y, int w, int h) {
        g.enableScissor(x, y, x + w, y + h);
    }

    @Override
    public void popClip() {
        g.disableScissor();
    }

    /**
     * 이동 → (origin 기준) 회전 → 확대. GUI 의 행렬 스택(pose)을 쓰므로 이후 그리는 모든 요소와 가위(clip)에 적용된다.
     * 회전은 양수가 시계방향(GUI 좌표계는 y 가 아래로 증가).
     */
    @Override
    public void pushTransform(float tx, float ty, float scale, float rotateDeg, float originX, float originY) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(tx, ty);
        pose.translate(originX, originY);
        pose.rotate((float) Math.toRadians(rotateDeg));
        pose.scale(scale, scale);
        pose.translate(-originX, -originY);
    }

    @Override
    public void popTransform() {
        g.pose().popMatrix();
    }

    /** 일반 아핀 변환: GUI 의 행렬 스택(2D, 3x2)에 그대로 곱한다. */
    @Override
    public void pushMatrix(float a, float b, float c, float d, float e, float f) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.mul(new org.joml.Matrix3x2f(a, b, c, d, e, f));
    }

    /**
     * 앞서 그린 레이어까지 블러한다. 26.x 의 블러는 "이전 stratum(레이어)" 전체에 적용되므로,
     * 이 호출 직전까지 그린 배경(예: block 타일)이 블러 대상이 되도록 먼저 stratum 을 나눈다.
     * 게임의 "메뉴 배경 블러" 옵션이 0 이면 vanilla 와 같이 블러하지 않는다.
     */
    /**
     * 26.3 이 지원하는 포인터는 화살표/I빔/십자/손가락/상하·좌우 조절/이동(전체)/금지 뿐이다.
     * 대각선 조절 포인터는 없으므로 모서리 손잡이는 호출하는 쪽에서 십자(CROSSHAIR)를 요청한다.
     */
    @Override
    public void requestCursor(dev.magyul.betteruiux.api.Cursor cursor) {
        g.requestCursor(switch (cursor) {
            case POINTER -> CursorTypes.POINTING_HAND;
            case TEXT -> CursorTypes.IBEAM;
            case CROSSHAIR -> CursorTypes.CROSSHAIR;
            case RESIZE_H -> CursorTypes.RESIZE_EW;
            case RESIZE_V -> CursorTypes.RESIZE_NS;
            case MOVE -> CursorTypes.RESIZE_ALL;
            case NOT_ALLOWED -> CursorTypes.NOT_ALLOWED;
            case DEFAULT -> CursorType.DEFAULT;
        });
    }

    @Override
    public void drawItem(String itemId, int x, int y, int count) {
        Identifier id = Identifier.tryParse(itemId == null ? "" : itemId.trim());
        if (id == null) {
            LOG.warn("[better-uiux] invalid item id '{}'", itemId);
            reportBadId("item", String.valueOf(itemId));
            return;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id);
        if (item.isEmpty()) {
            LOG.warn("[better-uiux] unknown item '{}'", itemId);
            reportBadId("item", itemId);
            return;
        }
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item.get(), Math.max(1, count));
        g.item(stack, x, y);
        if (count > 1) g.itemDecorations(font, stack, x, y);
    }

    /** 반투명 아이템: 아이템 아틀라스에서 붙일 때 이 불투명도를 곱한다(믹스인, {@link ItemAlpha}). */
    @Override
    public void drawItem(String itemId, int x, int y, int count, float opacity) {
        if (opacity <= 0f) return;
        ItemAlpha.run(opacity, () -> drawItem(itemId, x, y, count));
    }

    @Override
    public void blurBackground() {
        g.nextStratum();
        if (surface()) return;                                              // 게임의 흐림은 언제나 주 화면에 걸린다
        if (Minecraft.getInstance().options.getMenuBackgroundBlurriness() >= 1.0F) {
            try {
                g.blurBeforeThisStratum();
            } catch (IllegalStateException e) {                                  // "한 프레임에 한 번만": 이미 다른 것이 blur 했다. 튕기지 않고 건너뛴다
            }
        }
    }
}
