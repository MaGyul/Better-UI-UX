package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 팩 GLSL 셰이더(F10f, docs/shader-plan.md) 0단계 시제품: 렌더 길이 되는지 본다.
 * <ul>
 *   <li>(a) 소스: 팩 셰이더의 조각 셰이더는 이 모드의 {@link ShaderSource}(이름공간 {@code better_uiux_pack})가 내놓는다. 그 밖의 셰이더·include 는 게임의 것을 그대로.
 *       {@code GpuDevice.compilePipeline} 으로 직접 컴파일하고 게임의 {@link PipelineCache} 에 넣어 GUI 그리기가 찾게 한다.</li>
 *   <li>(b) 값: 프레임마다 요소 기록(vec4 {@link #VEC4_PER_RECORD} 개)을 uniform 블록 {@code UiuxShader} 하나에 모은다. 요소 번호는 정점 색의 빨강(0..255),
 *       불투명도는 알파에 싣는다. GUI 는 같은 파이프라인·텍스처의 요소를 한 번에 그리므로 번호로 자기 기록을 찾는다. 블록은 {@code GuiRenderer.executeDraw}
 *       믹스인이 그리기 직전에 묶는다({@link #bind}).</li>
 *   <li>(c) 텍스처: 바닐라 {@link BlitRenderState} 의 {@link TextureSetup}(3장)을 그대로 쓴다.</li>
 * </ul>
 */
public final class PackShaders {
    private PackShaders() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("better-uiux");

    /** 팩 셰이더 조각 셰이더의 이름공간(이 모드의 ShaderSource 만 안다). */
    static final String NAMESPACE = "better_uiux_pack";
    /** 팩 셰이더 파이프라인의 위치 앞부분({@code better_uiux:packshader/<키>}). */
    static final String PIPELINE_PREFIX = "packshader/";
    /** 요소 기록 하나의 vec4 수, 한 프레임 최대 요소 수(블록 크기 = 16 * 2 * 128 = 4KB). */
    /** 기록 하나 = 머리 vec4 3 개(시간·크기 / 마우스·상한·호버 / 모서리 반지름) + 인자 {@link #ARGS} 개. 블록은 16KB(GL 이 보장하는 최소) 안에. */
    static final int HEADER = 4, ARGS = 16, VEC4_PER_RECORD = HEADER + ARGS, MAX_RECORDS = 48;
    static final int UBO_SIZE = 16 * VEC4_PER_RECORD * MAX_RECORDS;

    /** 모드 uniform 블록 하나: 요소 기록 배열. */
    static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform("UiuxShader", UniformType.UNIFORM_BUFFER).build();

    /** 키 → 조각 셰이더 소스(앞뒤를 붙인 것). */
    private static final Map<String, String> SOURCES = new HashMap<>();
    private static final Map<String, RenderPipeline> PIPELINES = new HashMap<>();
    private static final Map<String, String> ERRORS = new HashMap<>();

    /** 시제품 GameTest 용: 팩 화면이 문서를 그린 뒤 부른다(기본 null). */
    public static volatile Consumer<GuiGraphicsExtractor> testOverlay;

    /** 시제품의 넣는 값 이름(제작자 코드가 쓴다). */
    private static final String PRELUDE = """
            #version 330
            #extension GL_ARB_separate_shader_objects : require
            layout(std140) uniform DynamicTransforms {
                mat4 ModelViewMat;
                mat4 TextureMat;
                vec4 ColorModulator;
                vec3 ModelOffset;
            };
            layout(std140) uniform UiuxShader {
                vec4 uiuxRec[%d];
            };
            uniform sampler2D Sampler0;
            uniform sampler2D Sampler1;
            uniform sampler2D Sampler2;
            layout(location = 0) in vec2 texCoord0;
            layout(location = 1) in vec4 vertexColor;
            layout(location = 0) out vec4 fragColor;
            float uTime;
            vec2 uSize;
            vec2 uPixel;
            vec2 uMouse;
            float uHover;
            float uOpacity;
            vec4 uRadii;
            float uHoverTime;
            float uPressed;
            int uIterMax;
            int _uiuxIter = 0;
            int _uiuxBase = 0;
            #define uiuxArg(k) uiuxRec[_uiuxBase + %d + (k)]
            #define uImage Sampler0

            // ---- 도우미(docs/shader-plan.md S1) ----
            float hash12(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }
            float noise2(vec2 p) {
                vec2 i = floor(p), f = fract(p);
                vec2 u = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x), mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
            }
            float fbm(vec2 p) {
                float v = 0.0, a = 0.5;
                for (int i = 0; i < 5; i++) { v += a * noise2(p); p = p * 2.0 + vec2(17.0, 9.0); a *= 0.5; }
                return v;
            }
            float sdCircle(vec2 p, float r) { return length(p) - r; }
            float sdRoundBox(vec2 p, vec2 halfSize, float r) {
                vec2 q = abs(p) - halfSize + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }
            vec3 hsv2rgb(vec3 c) {
                vec3 p = abs(fract(c.xxx + vec3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
                return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
            }
            vec3 rgb2hsv(vec3 c) {
                vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
                vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
                vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
                float d = q.x - min(q.w, q.y);
                return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1e-10)), d / (q.x + 1e-10), q.x);
            }
            mat2 rot2(float a) { float s = sin(a), c = cos(a); return mat2(c, -s, s, c); }
            float easeInOut(float t) { t = clamp(t, 0.0, 1.0); return t * t * (3.0 - 2.0 * t); }
            
            """.formatted(VEC4_PER_RECORD * MAX_RECORDS, HEADER);

    private static final String MAIN = """

            float _uiuxCover(vec2 p) {
                float r = p.x < 0.0 ? (p.y < 0.0 ? uRadii.x : uRadii.w) : (p.y < 0.0 ? uRadii.y : uRadii.z);
                vec2 q = abs(p) - uSize * 0.5 + r;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
                float px = max(abs(dFdx(p.x)), 1e-4);
                return clamp(0.5 - d / px, 0.0, 1.0);
            }

            void main() {
                _uiuxBase = int(vertexColor.r * 255.0 + 0.5) * %d;
                vec4 a = uiuxRec[_uiuxBase];
                vec4 b = uiuxRec[_uiuxBase + 1];
                uRadii = uiuxRec[_uiuxBase + 2];
                vec4 d = uiuxRec[_uiuxBase + 3];
                uHoverTime = d.x;
                uPressed = d.y;
                uTime = a.x;
                uSize = a.yz;
                uPixel = texCoord0 * uSize;
                uOpacity = vertexColor.a;
                uMouse = b.xy;
                uIterMax = int(b.z);
                uHover = b.w;
                vec4 c = effect(texCoord0, a.w > 0.5 ? texture(Sampler0, texCoord0) : vec4(1.0));   // image-shader 면 그 픽셀의 이미지 색
                c.a *= uOpacity * _uiuxCover((texCoord0 - 0.5) * uSize);
                if (c.a <= 0.0) discard;
                fragColor = c * ColorModulator;
            }
            """.formatted(VEC4_PER_RECORD);

    /** 모드의 ShaderSource: 팩 셰이더는 우리 소스, 나머지는 게임의 것. */
    private static final ShaderSource SOURCE = new ShaderSource() {
        @Override
        public String getShader(Identifier id, ShaderType type) {
            if (NAMESPACE.equals(id.getNamespace())) return SOURCES.get(id.getPath());
            ShaderSource game = gameSource();
            return game == null ? null : game.getShader(id, type);
        }

        @Override
        public CachedIncludeSource getInclude(Identifier id) {
            ShaderSource game = gameSource();
            return game == null ? null : game.getInclude(id);
        }

        @Override
        public void close() {}
    };

    private static Field currentCache, cacheSource;

    private static PipelineCache currentCache() {
        try {
            if (currentCache == null) {
                currentCache = RenderSystem.class.getDeclaredField("currentPipelineCache");
                currentCache.setAccessible(true);
            }
            return (PipelineCache) currentCache.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static ShaderSource gameSource() {
        try {
            PipelineCache pc = currentCache();
            if (pc == null) return null;
            if (cacheSource == null) {
                cacheSource = PipelineCache.class.getDeclaredField("shaderSource");
                cacheSource.setAccessible(true);
            }
            return (ShaderSource) cacheSource.get(pc);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * {@code key} 의 제작자 코드({@code effect()} 와 그 위의 함수·상수)로 파이프라인을 만든다. 실패하면 null 이고 {@link #error} 에 이유.
     * 게임 캐시가 비면(F3+T) 다음 그리기에서 다시 컴파일한다.
     */
    public static RenderPipeline pipeline(String key, String userCode) { return pipeline(key, userCode, userCode); }

    /**
     * {@code checkCode} 는 제작자 줄을 지킨 원본(문법·타입 오류를 그 줄로 알린다), {@code userCode} 는 애드온이 다시 쓴 코드에 값 연결 {@code #define} 을
     * 붙인 것(실제로 그린다). 원본이 통과했는데 다시 쓴 코드가 실패하면 모드 쪽 잘못이다.
     */
    public static RenderPipeline pipeline(String key, String userCode, String checkCode) {
        String full = PRELUDE + userCode + MAIN;
        if (ERRORS.containsKey(key) && full.equals(SOURCES.get(key))) return null;   // 같은 소스는 다시 컴파일하지 않는다(고치면 다시)
        RenderPipeline p = PIPELINES.get(key);
        if (p != null && full.equals(SOURCES.get(key))) {
            PipelineCache pc = currentCache();
            if (pc == null || RenderSystem.getCompiledPipelineNullable(p) != null) return p;
        }
        SOURCES.put(key, full);
        p = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("better_uiux", PIPELINE_PREFIX + key))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                .withBindGroupLayout(LAYOUT)
                .withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
                .withFragmentShader(Identifier.fromNamespaceAndPath(NAMESPACE, key))
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build();
        try {
            check(key, PRELUDE + checkCode + MAIN);                        // CPU 에서 원본을 먼저 컴파일해 제작자 줄의 오류 문구를 받는다(장치는 로그에만 남긴다)
            if (!checkCode.equals(userCode)) check(key, full);
            CompiledRenderPipeline c = RenderSystem.getDevice().compilePipeline(p, SOURCE, Util.backgroundExecutor()).join().finishCompile();
            if (c == null) throw new IllegalStateException("compilePipeline returned no pipeline");
            PipelineCache pc = currentCache();
            if (pc == null) throw new IllegalStateException("no pipeline cache");
            pc.insert(p, c);
            ERRORS.remove(key);
            PIPELINES.put(key, p);
            return p;
        } catch (RuntimeException e) {
            ERRORS.put(key, userLines(key, rootMessage(e)));
            PIPELINES.remove(key);
            LOG.warn("[better-uiux] pack shader '{}' did not compile: {}", key, e.toString());
            return null;
        }
    }

    /** GLSL → SPIR-V 컴파일러(CPU, 게임 것과 같은 shaderc). 문법·타입 오류를 GPU 에 가기 전에 문구로 받는다. */
    private static com.mojang.renderpearl.frontend.shaders.GlslCompiler validator;

    private static void check(String key, String full) {
        if (validator == null) validator = new com.mojang.renderpearl.frontend.shaders.GlslCompiler(false, false);
        try (var spv = validator.compileToSpv(NAMESPACE + ":" + key, full, ShaderType.FRAGMENT, net.minecraft.client.renderer.ShaderDefines.EMPTY, SOURCE)) {
            spv.spv();
        } catch (com.mojang.renderpearl.util.ShaderCompileException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /** 붙인 앞부분의 줄 수: 컴파일러가 알리는 줄에서 빼면 제작자 코드의 줄이다. */
    static final int PRELUDE_LINES = (int) PRELUDE.lines().count();

    /** {@code better_uiux_pack:<키>:<줄>} 을 {@code <키>:<제작자 줄>} 로 바꾼다. */
    static String userLines(String key, String message) {
        var m = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(NAMESPACE + ":" + key) + ":([0-9]+)").matcher(message);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(key + ":" + (Integer.parseInt(m.group(1)) - PRELUDE_LINES)));
        m.appendTail(out);
        return out.toString();
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String msg = t.getMessage();
        return msg == null ? t.toString() : msg;
    }

    /** 마지막 컴파일 오류(없으면 null). GameTest 용. */
    public static String error(String key) { return ERRORS.get(key); }

    // ---- 프레임 값 ----

    private static final List<float[]> RECORDS = new ArrayList<>();
    private static boolean uploaded;
    private static MappableRingBuffer ubo;
    private static int draws;

    /** 지금 그리는 UI Display 표면(F13)의 값과 그 버퍼. 표면마다 비우고 다시 쓴다(주 GUI 의 고리 버퍼는 한 프레임에 한 번만 올린다). */
    private static final List<float[]> SURFACE_RECORDS = new ArrayList<>();
    private static com.mojang.renderpearl.api.buffers.GpuBuffer surfaceUbo;
    private static boolean surfaceUploaded;

    /** 표면 하나를 그리기 시작할 때. */
    static void beginSurface() {
        SURFACE_RECORDS.clear();
        surfaceUploaded = false;
    }

    /** 이번 프레임에 셰이더로 그린 요소 수가 묶인 횟수(GameTest 용). */
    public static int boundDraws() { return draws; }

    private static Field renderState, scissorStack;
    private static java.lang.reflect.Method scissorPeek;

    /**
     * 셰이더 사각형 하나를 올린다(x, y, w, h 는 GUI 좌표, 지금 pose·scissor 를 따른다). 이번 프레임 요소가 {@link #MAX_RECORDS} 를 넘거나 올릴 수 없으면 false.
     */
    public static boolean draw(GuiGraphicsExtractor g, RenderPipeline p, int x, int y, int w, int h, float opacity, float mouseX, float mouseY, int iterMax) {
        return draw(g, p, x, y, w, h, opacity, mouseX, mouseY, iterMax, new int[4], new float[ARGS * 4], null, false);
    }

    /**
     * @param radii 모서리 반지름 tl, tr, br, bl(GUI px)
     * @param args 인자 값 {@link #ARGS} 개 × vec4
     * @param textures 텍스처 칸 3 개(null 이면 흰 1x1)
     */
    public static boolean draw(GuiGraphicsExtractor g, RenderPipeline p, int x, int y, int w, int h, float opacity, float mouseX, float mouseY, int iterMax,
                               int[] radii, float[] args, TextureSetup textures, boolean image) {
        return draw(g, p, x, y, w, h, opacity, mouseX, mouseY, iterMax, radii, args, textures, image, 0f, false);
    }

    /** @param hoverTime 호버가 마지막으로 바뀐 뒤 지난 초, @param pressed 요소 위에서 왼쪽 단추를 누르고 있다 */
    public static boolean draw(GuiGraphicsExtractor g, RenderPipeline p, int x, int y, int w, int h, float opacity, float mouseX, float mouseY, int iterMax,
                               int[] radii, float[] args, TextureSetup textures, boolean image, float hoverTime, boolean pressed) {
        if (p == null) return false;
        boolean surface = SurfaceRenderer.active();
        List<float[]> records = surface ? SURFACE_RECORDS : RECORDS;
        if (!surface && uploaded) {                                        // 새 프레임의 첫 요소: 지난 프레임 기록을 비운다
            RECORDS.clear();
            uploaded = false;
            if (ubo != null) ubo.rotate();
        }
        if (records.size() >= MAX_RECORDS) return false;
        int index = records.size();
        float time = (System.nanoTime() % 3_600_000_000_000L) / 1e9f;
        float[] rec = new float[VEC4_PER_RECORD * 4];
        float mx = mouseX < 0 ? -1 : mouseX - x, my = mouseY < 0 ? -1 : mouseY - y;
        boolean hover = mx >= 0 && my >= 0 && mx < w && my < h;
        float[] head = {time, w, h, image ? 1 : 0, hover ? mx : -1, hover ? my : -1, iterMax, hover ? 1 : 0, radii[0], radii[1], radii[2], radii[3],
                hoverTime, pressed && hover ? 1 : 0, 0, 0};
        System.arraycopy(head, 0, rec, 0, head.length);
        System.arraycopy(args, 0, rec, HEADER * 4, Math.min(args.length, ARGS * 4));
        records.add(rec);
        try {
            if (renderState == null) {
                renderState = GuiGraphicsExtractor.class.getDeclaredField("guiRenderState");
                renderState.setAccessible(true);
                scissorStack = GuiGraphicsExtractor.class.getDeclaredField("scissorStack");
                scissorStack.setAccessible(true);
            }
            var white = Minecraft.getInstance().getTextureManager().getTexture(RoundPipelines.WHITE);
            TextureSetup ts = textures != null ? textures
                    : new TextureSetup(white.getTextureView(), white.getTextureView(), white.getTextureView(), white.getSampler(), white.getSampler(), white.getSampler());
            int alpha = Math.round(Math.clamp(opacity, 0f, 1f) * 255f);
            int color = alpha << 24 | index << 16;                         // 빨강 = 요소 번호, 알파 = 불투명도
            Object stack = scissorStack.get(g);                            // 비공개 클래스라 메서드도 이름으로
            if (scissorPeek == null) {
                scissorPeek = stack.getClass().getDeclaredMethod("peek");
                scissorPeek.setAccessible(true);
            }
            var scissor = (net.minecraft.client.gui.navigation.ScreenRectangle) scissorPeek.invoke(stack);
            ((GuiRenderState) renderState.get(g)).addBlitToCurrentLayer(new BlitRenderState(p, ts, new Matrix3x2f(g.pose()), x, y, x + w, y + h,
                    0f, 1f, 0f, 1f, color, scissor));
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[better-uiux] cannot draw a pack shader: {}", e.toString());
            records.remove(records.size() - 1);
            return false;
        }
    }

    /** 이 파이프라인이 팩 셰이더인가(위치로). */
    static boolean ours(RenderPipeline p) {
        Identifier loc = p == null ? null : p.getLocation();
        return loc != null && "better_uiux".equals(loc.getNamespace()) && loc.getPath().startsWith(PIPELINE_PREFIX);
    }

    // ---- GPU 시간(S4 의 uIterMax 조절에 쓴다) ----

    /** 결과를 기다리는 프레임 수(고리), 한 프레임에 잴 팩 셰이더 그리기 수. */
    private static final int TIMING_FRAMES = 4, TIMED_DRAWS = 32;
    private static com.mojang.renderpearl.api.commands.GpuQueryPool timing;
    private static boolean timingBroken;
    private static final int[] TIMED = new int[TIMING_FRAMES];
    private static int timingFrame;
    private static long lastNanos = -1;
    private static int lastLatency = -1;

    /** 마지막으로 읽힌 한 프레임의 팩 셰이더 GPU 시간(나노초, 아직 없으면 -1), 그 결과가 몇 프레임 늦게 왔는지. GameTest 용. */
    public static long lastGpuNanos() { return lastNanos; }

    public static int lastLatencyFrames() { return lastLatency; }

    // ---- 반복 상한 조절(S4) ----

    /** 상한의 시작값(측정이 오기 전에도 안전), 고정 최대(측정이 늦는 동안의 안전판), 최저. */
    static final int ITER_START = 256, ITER_MAX = 16384, ITER_MIN = 16;
    private static int iterMax = ITER_START;

    /** 지금 반복 상한(픽셀마다 모든 반복이 함께 쓰는 횟수). */
    public static int iterMax() { return iterMax; }

    /** 예산: 목표 프레임 시간(최대 FPS 설정, 무제한이면 60)의 20%. 안이면 10% 올리고 넘으면 절반. */
    private static void tune(long nanos) {
        int fps = 60;
        try {
            int limit = Minecraft.getInstance().options.framerateLimit().get();
            if (limit > 0 && limit < 260) fps = limit;
        } catch (RuntimeException ignored) {
        }
        long budget = 1_000_000_000L / fps / 5;
        if (nanos <= budget) iterMax = Math.min(ITER_MAX, Math.max(iterMax + 1, (int) (iterMax * 1.1f)));
        else iterMax = Math.max(ITER_MIN, iterMax / 2);
    }

    /** 고리의 다음 칸으로: 그 칸에 남은 지난 결과를 읽는다(모두 왔으면 합). */
    private static void advanceTiming() {
        timingFrame++;
        int slot = timingFrame % TIMING_FRAMES;
        int n = TIMED[slot];
        if (n > 0 && timing != null) {
            long sum = 0;
            boolean all = true;
            OptionalLongs:
            for (int k = 0; k < n; k++) {
                var a = timing.getValue(slot * TIMED_DRAWS * 2 + 2 * k);
                var b = timing.getValue(slot * TIMED_DRAWS * 2 + 2 * k + 1);
                if (a.isEmpty() || b.isEmpty()) {
                    all = false;
                    break OptionalLongs;
                }
                sum += Math.max(0, b.getAsLong() - a.getAsLong());
            }
            if (all) {
                lastNanos = sum;
                lastLatency = TIMING_FRAMES;
                tune(sum);
            }
        }
        TIMED[slot] = 0;
    }

    private static int timedBase() { return (timingFrame % TIMING_FRAMES) * TIMED_DRAWS * 2; }

    /** {@code GuiRenderer.draw} 믹스인이 그리기 패스를 열기 전에 부른다: 이번 프레임 기록이 있으면 블록에 올린다(패스 안에서는 매핑하지 않는다). */
    public static void beforeDraw() {
        if (SurfaceRenderer.active()) {                                    // UI Display 표면(F13): 시간 고리는 한 프레임에 한 칸만 넘어가야 하므로 주 GUI 의 칸에 더한다
            uploadSurface();
            return;
        }
        advanceTiming();
        if (uploaded || RECORDS.isEmpty()) return;
        if (ubo == null) ubo = new MappableRingBuffer(() -> "Better UI/UX pack shader values", 130, UBO_SIZE);   // 130 = USAGE_UNIFORM | USAGE_MAP_WRITE
        try (var view = ubo.currentBuffer().map(false, true)) {
            put(Std140Builder.intoBuffer(view.data()), RECORDS);
        }
        uploaded = true;
    }

    private static void put(Std140Builder b, List<float[]> records) {
        for (float[] r : records) for (int k = 0; k < r.length; k += 4) b.putVec4(r[k], r[k + 1], r[k + 2], r[k + 3]);
    }

    /** 이 쓰기는 그리기 명령과 같은 줄에 차례로 들어간다: 한 프레임에 여러 표면이 같은 버퍼를 써도 서로 섞이지 않는다(바닐라 전역 유니폼과 같은 방식). */
    private static void uploadSurface() {
        if (SURFACE_RECORDS.isEmpty()) return;
        if (surfaceUbo == null) surfaceUbo = RenderSystem.getDevice().createBuffer(() -> "Better UI/UX display shader values", 136, UBO_SIZE);   // 136 = USAGE_UNIFORM | USAGE_COPY_DST
        int size = SURFACE_RECORDS.size() * VEC4_PER_RECORD * 16;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            Std140Builder b = Std140Builder.onStack(stack, size);
            put(b, SURFACE_RECORDS);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(surfaceUbo.slice(0, size), b.get());
        }
        surfaceUploaded = true;
    }

    /** {@code GuiRenderer.executeDraw} 믹스인이 그리기 직전에 부른다: 팩 셰이더면 블록을 묶는다. */
    public static void bind(RenderPipeline p, RenderPass pass) {
        if (!ours(p)) return;
        if (SurfaceRenderer.active()) {
            if (!surfaceUploaded) return;
            pass.setUniform("UiuxShader", surfaceUbo);
        } else {
            if (ubo == null || !uploaded) return;
            pass.setUniform("UiuxShader", ubo.currentBuffer());
        }
        draws++;
        int slot = timingFrame % TIMING_FRAMES;
        if (timingBroken || TIMED[slot] >= TIMED_DRAWS) return;
        try {
            if (timing == null) timing = RenderSystem.getDevice().createTimestampQueryPool(TIMING_FRAMES * TIMED_DRAWS * 2);
            pass.writeTimestamp(timing, timedBase() + 2 * TIMED[slot]);
            timingOpen = true;
        } catch (RuntimeException e) {
            timingBroken = true;
            LOG.warn("[better-uiux] GPU timestamps are not available; pack shader loop caps stay at their start value: {}", e.toString());
        }
    }

    private static boolean timingOpen;

    /** {@code GuiRenderer.executeDraw} 믹스인이 그리기 바로 뒤에 부른다: 이 그리기의 끝 시각. */
    public static void afterDraw(RenderPipeline p, RenderPass pass) {
        if (!timingOpen || !ours(p)) return;
        timingOpen = false;
        int slot = timingFrame % TIMING_FRAMES;
        try {
            pass.writeTimestamp(timing, timedBase() + 2 * TIMED[slot] + 1);
            TIMED[slot]++;
        } catch (RuntimeException e) {
            timingBroken = true;
        }
    }
}
