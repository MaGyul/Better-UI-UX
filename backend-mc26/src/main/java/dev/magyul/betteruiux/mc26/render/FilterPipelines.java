package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/**
 * 색 필터용 렌더 파이프라인(셰이더 {@code better_uiux:core/filter}): 텍스처 색에 3x4 색 행렬을 적용한다. 행렬 값은 셰이더 정의(천분율 정수)라서
 * 서로 다른 필터마다 파이프라인이 하나 필요하고 처음 쓸 때 만든다. 값은 1/50 단위로 반올림해 조합 수를 줄인다(움직이는 필터가 파이프라인을 끝없이 만들지 않게).
 * 오래 안 쓴 것은 {@link PipelineLru} 가 프레임 끝에 지운다. 만들기에 실패하거나 이번 프레임 몫을 넘으면 null(호출자는 필터 없이 그린다).
 */
public final class FilterPipelines {
    private FilterPipelines() {}

    private static final PipelineLru CACHE = new PipelineLru(48, 8, 128);
    private static boolean broken;
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("better-uiux");
    private static final Identifier VERTEX = Identifier.parse("better_uiux:core/round");
    private static final Identifier FRAGMENT = Identifier.parse("better_uiux:core/filter");

    static RenderPipeline get(float[] matrix) {
        if (broken || matrix == null || matrix.length != 12) return null;
        int[] q = new int[12];
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            q[i] = Math.round(Math.max(-8f, Math.min(8f, matrix[i])) * 50f) * 20;      // 천분율, 20 단위
            key.append(i == 0 ? "" : "_").append(q[i] < 0 ? "m" + -q[i] : Integer.toString(q[i]));
        }
        RenderPipeline p = CACHE.get(key.toString());
        if (p != null) return p;
        if (!CACHE.canCreate()) return null;
        try {
            RenderPipeline.Builder b = RenderPipeline.builder()
                    .withLocation(Identifier.parse("better_uiux:filter_" + key))
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexShader(VERTEX)
                    .withFragmentShader(FRAGMENT);
            for (int i = 0; i < 12; i++) b = b.withShaderDefine("M" + i, q[i]);
            p = b.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build();
        } catch (RuntimeException e) {
            broken = true;
            LOGGER.warn("[better-uiux] could not build the color filter pipeline; images are drawn without filters", e);
            return null;
        }
        CACHE.put(key.toString(), p);
        LOGGER.debug("[better-uiux] color filter pipeline built: {}", key);
        return p;
    }

    static void endFrame(long ended) { CACHE.endFrame(ended); }

    /** 이번 프레임에 새로 만든 조합 수(느린 프레임 진단용). */
    static int createdThisFrame() { return CACHE.createdThisFrame(); }

    /** 지금 들고 있는 조합 수(GameTest 용). */
    public static int cachedCount() { return CACHE.size(); }

    /** 이번 프레임 몫·상한 때문에 만들지 못하고 필터 없이 넘긴 횟수(GameTest 용). */
    public static int deniedCount() { return CACHE.denied(); }

    /** 지우며 게임 캐시에서 빼서 닫은 컴파일된 파이프라인 수(GameTest 용). */
    public static int closedCount() { return CACHE.closed(); }

    /** 게임 캐시에 지금 컴파일되어 있는 색 필터 파이프라인 수, 읽지 못하면 -1(GameTest 용). */
    public static int compiledCount() { return PipelineLru.Compiled.count("filter_"); }
}
