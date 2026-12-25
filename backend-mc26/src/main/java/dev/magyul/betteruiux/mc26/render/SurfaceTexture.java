package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/**
 * UI Display 의 표면 텍스처: 색(RGBA8, 알파가 미리 곱해진 색)과 깊이를 가진 렌더 대상을 게임의 텍스처로 등록한다. 월드의 RenderType 이 이 id 로 찾는다.
 * 렌더 스레드에서만 쓴다.
 */
public final class SurfaceTexture extends AbstractTexture {
    private static int next;

    private final Identifier id = Identifier.fromNamespaceAndPath("better_uiux", "ui_display/" + next++);
    private TextureTarget target;
    private boolean registered;

    public Identifier id() { return id; }

    /** 그려진 표면(아직 안 그렸으면 null). */
    public RenderTarget target() { return target; }

    /** 줄일 때는 부드럽게, 키울 때는 점 그대로(게임의 글자·텍스처와 같은 느낌). 가장자리는 반대쪽 색이 묻지 않게 고정한다. */
    public static GpuSampler surfaceSampler() {
        return RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.NEAREST, false);
    }

    /** 이 크기(텍스처 점)의 대상을 준비한다. 크기가 바뀌면 새로 만든다. */
    RenderTarget ensure(int width, int height) {
        if (target != null && target.width == width && target.height == height) return target;
        free();
        // 깊이 형식은 주 화면과 같게: GUI 파이프라인과 (NeoForge 의) 스텐실 설정이 주 화면을 기준으로 한다
        GpuFormat depth = Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture().getFormat();
        target = new TextureTarget("Better UI/UX " + id.getPath(), width, height, GpuFormat.RGBA8_UNORM, depth);
        texture = target.getColorTexture();
        textureView = target.getColorTextureView();
        sampler = surfaceSampler();
        if (!registered) {
            registered = true;
            Minecraft.getInstance().getTextureManager().register(id, this);
        }
        return target;
    }

    private void free() {
        if (target != null) target.destroyBuffers();                       // 색·깊이 텍스처와 뷰는 대상의 것이라 여기서만 닫는다
        target = null;
        texture = null;
        textureView = null;
    }

    /** 등록을 풀고 닫는다. */
    public void release() {
        if (registered) Minecraft.getInstance().getTextureManager().release(id);   // close() 를 부른다
        else free();
        registered = false;
    }

    @Override
    public void close() { free(); }
}
