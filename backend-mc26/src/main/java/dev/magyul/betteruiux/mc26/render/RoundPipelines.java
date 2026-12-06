package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/**
 * 둥근 사각형용 렌더 파이프라인(셰이더 {@code better_uiux:core/round}): 채움, 테두리 고리, 번지는 그림자. 반지름/두께/번짐은 셰이더 정의라서
 * 조합마다 파이프라인이 하나 필요하고 처음 쓸 때 만든다. 만들기에 실패하거나 이번 프레임 몫을 넘으면 null(호출자가 사각형 여러 개로 대신 그린다).
 * <p>
 * 값을 uniform 으로 넘기면 조합마다 만들 필요가 없지만, GUI 그리기({@code GuiGraphicsExtractor.blit})는 그리기마다 uniform 을 줄 수 없어 정의를 쓴다.
 * 대신 {@link PipelineLru} 가 오래 안 쓴 조합을 프레임 끝에 지워(컴파일된 것까지) 애니메이션이 지나간 뒤에도 새 조합을 정확히 그린다.
 */
public final class RoundPipelines {
    private RoundPipelines() {}

    /** 들고 있을 조합 수(넘으면 지난 프레임에 쓰지 않은 것부터 지운다), 한 프레임에 새로 만들 수, 한 프레임이 모두 쓸 때의 상한. */
    private static final int KEEP = 64, PER_FRAME = 16, HARD = 256;

    private static final PipelineLru CACHE = new PipelineLru(KEEP, PER_FRAME, HARD);
    private static boolean broken;
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("better-uiux");
    private static final Identifier SHADER = Identifier.parse("better_uiux:core/round");

    /** 흰색 1x1 텍스처(샘플러 바인딩용). */
    static final Identifier WHITE = Identifier.parse("better_uiux:textures/gui/white.png");

    /** @param thick 0 이 아니면 테두리 고리, @param blur 0 이 아니면 그림자 */
    static RenderPipeline get(int tl, int tr, int br, int bl, int thick, int blur) { return get(tl, tr, br, bl, thick, blur, 0); }

    /** @param grad 0 이 아니면 그라디언트 채움: 1 세로, 2 가로, 3 방사형, 4 원뿔(색은 Sampler0 의 가로 1줄 색 띠에서 읽는다) */
    static RenderPipeline get(int tl, int tr, int br, int bl, int thick, int blur, int grad) {
        return get(tl, tr, br, bl, thick, blur, grad, 0, 0, 0, false, null);
    }

    /** 그라디언트 파이프라인: 방식/각도/반복/방사형 모양·크기·중심/원뿔 시작 각도가 셰이더 정의라서 조합마다 하나. */
    static RenderPipeline getGradient(int tl, int tr, int br, int bl, dev.magyul.betteruiux.api.GradientSpec g) {
        return get(tl, tr, br, bl, 0, 0, g.mode() + 1, 0, 0, 0, false, g);
    }

    /** 안쪽 그림자 파이프라인: 번짐 {@code blur}, 오프셋 (ox, oy), 줄이기 spread. */
    static RenderPipeline getInset(int tl, int tr, int br, int bl, int blur, int ox, int oy, int spread) {
        return get(tl, tr, br, bl, 0, blur, 0, ox, oy, spread, true, null);
    }

    private static RenderPipeline get(int tl, int tr, int br, int bl, int thick, int blur, int grad, int ox, int oy, int spread, boolean inset,
                                      dev.magyul.betteruiux.api.GradientSpec gs) {
        if (broken || thick < 0 || thick > 32 || blur < 0 || blur > 48) return null;
        for (int r : new int[] {tl, tr, br, bl}) if (r < 0 || r > 64) return null;
        if (!inset && tl + tr + br + bl == 0 && thick == 0 && blur == 0 && grad == 0) return null;   // 둥글지도 번지지도 않는 단색 채움은 사각형 하나면 된다
        if (inset && (Math.abs(ox) > 64 || Math.abs(oy) > 64 || spread < -32 || spread > 64)) return null;
        int angle = gs == null ? 0 : ((gs.angleDeg() % 360) + 360) % 360, rep = gs != null && gs.repeating() ? 1 : 0;
        int rs = gs == null ? 0 : Math.round(gs.repStart() * 1000), rl = gs == null ? 1000 : Math.max(1, Math.round(gs.repLen() * 1000));
        int shape = gs == null ? 0 : gs.shape(), size = gs == null ? 0 : gs.size();
        int cxm = gs == null ? 500 : Math.round(gs.cx() * 1000), cym = gs == null ? 500 : Math.round(gs.cy() * 1000);
        int from = gs == null ? 0 : Math.round(gs.fromDeg());
        String key = tl + "," + br + "," + tr + "," + bl + "," + thick + "," + blur + "," + grad + (inset ? ",i" + ox + "," + oy + "," + spread : "")
                + (gs == null ? "" : ",g" + angle + "," + rep + "," + rs + "," + rl + "," + shape + "," + size + "," + cxm + "," + cym + "," + from);
        RenderPipeline p = CACHE.get(key);
        if (p != null) return p;
        if (!CACHE.canCreate()) return null;
        try {
            p = RenderPipeline.builder()
                    .withLocation(Identifier.parse("better_uiux:round_" + key.replace(',', '_').replace('-', 'm')))
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withShaderDefine("RTL", tl)
                    .withShaderDefine("RTR", tr)
                    .withShaderDefine("RBR", br)
                    .withShaderDefine("RBL", bl)
                    .withShaderDefine("THICK", thick)
                    .withShaderDefine("BLUR", inset ? 0 : blur)
                    .withShaderDefine("IBLUR", inset ? blur : 0)
                    .withShaderDefine("GRAD", grad)
                    .withShaderDefine("ANGLE", angle)
                    .withShaderDefine("REPEAT", rep)
                    .withShaderDefine("RSTART", rs)
                    .withShaderDefine("RLEN", rl)
                    .withShaderDefine("RSHAPE", shape)
                    .withShaderDefine("RSIZE", size)
                    .withShaderDefine("RCX", cxm)
                    .withShaderDefine("RCY", cym)
                    .withShaderDefine("CFROM", from)
                    .withShaderDefine("INSET", inset ? 1 : 0)
                    .withShaderDefine("OX", ox)
                    .withShaderDefine("OY", oy)
                    .withShaderDefine("SPREAD", spread)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build();
        } catch (RuntimeException e) {
            broken = true;                                  // 한 번 실패하면 다시 시도하지 않는다
            LOGGER.warn("[better-uiux] could not build the rounded-rectangle pipeline; drawing an approximation", e);
            return null;
        }
        CACHE.put(key, p);
        LOGGER.debug("[better-uiux] rounded-rectangle pipeline built: {}", key);
        return p;
    }

    /** 지금 들고 있는 조합 수(GameTest 용). */
    public static int cachedCount() { return CACHE.size(); }

    /** 이번 프레임 몫·상한 때문에 만들지 못하고 근사로 넘긴 횟수(GameTest 용). */
    public static int deniedCount() { return CACHE.denied(); }

    /** 지우며 게임 캐시에서 빼서 닫은 컴파일된 파이프라인 수(GameTest 용). */
    public static int closedCount() { return CACHE.closed(); }

    /** 게임 캐시에 지금 컴파일되어 있는 둥근 모양 파이프라인 수, 읽지 못하면 -1(GameTest 용). */
    public static int compiledCount() { return PipelineLru.Compiled.count("round_"); }

    static void endFrame(long ended) { CACHE.endFrame(ended); }

    /** 이번 프레임에 새로 만든 조합 수(느린 프레임 진단용). */
    static int createdThisFrame() { return CACHE.createdThisFrame(); }
}
