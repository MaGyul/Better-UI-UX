package dev.magyul.betteruiux.mc26.render;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * UI Display 의 사각형을 월드에 그리는 파이프라인(F13). 바닐라 월드 글자({@code WORLD_TEXT_SNIPPET}: 깊이 검사·쓰기, 밝기, 안개, 뒷면 안 그림)에 조각 셰이더만 바꾼다.
 * "투명도 개선"(OIT)이 켜져 있으면 게임이 OIT 파이프라인 세트로 그리고, 세트가 없는 RenderType 은 예외가 나므로 둘을 함께 만든다.
 */
public final class DisplayPipelines {
    private DisplayPipelines() {}

    private static final Identifier FRAGMENT = Identifier.parse("better_uiux:core/ui_display");
    /** 이보다 옅은 점은 버린다(깊이도 쓰지 않는다). */
    private static final float ALPHA_CUTOUT = 0.02f;

    private static RenderPipeline.Builder base() {
        return RenderPipeline.builder(RenderPipelines.WORLD_TEXT_SNIPPET).withFragmentShader(FRAGMENT).withShaderDefine("ALPHA_CUTOUT", ALPHA_CUTOUT);
    }

    private static final RenderPipeline PIPELINE = base().withLocation(Identifier.parse("better_uiux:ui_display"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build();

    // 이름 하나로 받는 builder 는 바닐라의 것이다(NeoForge 는 Identifier 를 받는 것을 더했지만 Fabric 에는 없다). 위치는 minecraft:pipeline/oit_*_better_uiux_ui_display
    @SuppressWarnings("deprecation")
    private static final OitPipelineSet OIT = OitPipelineSet.builder("better_uiux_ui_display", base()).build();

    /** 이 표면을 그리는 RenderType. 텍스처마다 하나 만들어 들고 있는다. */
    public static RenderType renderType(SurfaceTexture texture) {
        return RenderType.create("better_uiux_ui_display", RenderSetup.builder(PIPELINE)
                .setOitPipelines(OIT)
                .withTexture("Sampler0", texture.id(), SurfaceTexture::surfaceSampler)
                .useLightmap()
                .createRenderSetup());
    }
}
