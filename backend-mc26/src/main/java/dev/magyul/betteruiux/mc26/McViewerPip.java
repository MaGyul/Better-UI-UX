package dev.magyul.betteruiux.mc26;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.magyul.betteruiux.core.mcv.McvBlock;
import dev.magyul.betteruiux.core.mcv.McvView;
import dev.magyul.betteruiux.core.mcv.McvWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * {@code <mc-viewer>} 를 그리는 Picture-in-Picture 렌더러. 바닐라가 엔티티/책/배너를 GUI 에 그리는 것과 같은 경로라서
 * 오프스크린 텍스처, 투영, 깊이, 라이팅을 마인크래프트가 맡고, 우리는 {@link #renderToTexture} 에서 월드를 제출(submit)하기만 한다.
 *
 * <p>카메라는 PoseStack 변환으로 표현된다(바닐라 PiP 의 투영은 정사영). 그래서 지금은 등각(ortho) 시점만 지원한다.
 */
public final class McViewerPip extends PictureInPictureRenderer<McViewerRenderState> {
    /**
     * 블록 하나(상태 문자열)를 그릴 때 필요한 것들. 리소스가 다시 불러와지면 버린다.
     * {@code faceMask} 는 면에 붙은(이웃에 가려질 수 있는) 사각형이 있는 방향, {@code hasUnculled} 는 어느 면에도 안 붙은 사각형이 있는지,
     * {@code byMask} 는 "보이는 면" 조합마다 만들어 둔 가려진 면을 뺀 모델 부위다.
     */
    private record Resolved(List<BlockStateModelPart> parts, boolean translucent, int[] tints, BlockState state,
                            List<net.minecraft.client.color.block.BlockTintSource> tintSources, int faceMask, boolean hasUnculled,
                            List<BlockStateModelPart>[] byMask) {
        /** 보이는 면({@code visible}, 방향 순번의 비트)만 남긴 모델 부위. 가려진 면이 없으면 원래 부위 그대로. */
        List<BlockStateModelPart> culled(int visible) {
            if ((faceMask & ~visible) == 0) return parts;
            List<BlockStateModelPart> c = byMask[visible];
            if (c == null) {
                c = new ArrayList<>(parts.size());
                for (BlockStateModelPart p : parts) c.add(new CulledPart(p, visible));
                byMask[visible] = c;
            }
            return c;
        }
    }

    /** 가려진 면의 사각형을 내놓지 않는 모델 부위(바닐라 청크 메시가 하는 면 컬링과 같다). */
    private record CulledPart(BlockStateModelPart part, int visible) implements BlockStateModelPart {
        @Override
        public List<net.minecraft.client.resources.model.geometry.BakedQuad> getQuads(Direction direction) {
            return direction == null || (visible & 1 << direction.ordinal()) != 0 ? part.getQuads(direction) : List.of();
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean useAmbientOcclusion() { return part.useAmbientOcclusion(); }

        @Override
        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() { return part.particleMaterial(); }

        @Override
        public int materialFlags() { return part.materialFlags(); }
    }

    /** 그릴 블록 한 칸(메시 캐시의 항목). {@code parts} 가 null 이면 모델은 안 그린다(유체·블록 엔티티만). */
    private static final class Entry {
        final int x, y, z;
        final Resolved r;
        final McvBlock block;
        final List<BlockStateModelPart> parts;
        final boolean fluid, blockEntity;
        int[] tints;                                                  // 바이옴 색조(처음 그릴 때 계산해 둔다)

        Entry(int x, int y, int z, Resolved r, McvBlock block, List<BlockStateModelPart> parts, boolean fluid, boolean blockEntity) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.block = block;
            this.parts = parts;
            this.fluid = fluid;
            this.blockEntity = blockEntity;
        }
    }

    /**
     * 월드 하나의 "그릴 목록". 블록·보기 영역·바이옴이 바뀌었을 때({@link McvWorld#blockRevision})만 다시 만든다:
     * 매 프레임 월드 전체를 복사하고 블록마다 상태를 찾고 이웃을 확인하던 일을 바뀔 때 한 번으로 줄인다.
     */
    private static final class Mesh {
        long revision = -1;
        BlockStateModelSet models;
        Object tintsFor;                                              // tints 를 계산한 바이옴 레지스트리(바뀌면 다시 계산)
        Entry[] entries = new Entry[0];
    }

    private static final Direction[] DIRECTIONS = Direction.values();
    private final Map<McvWorld, Mesh> meshes = new java.util.WeakHashMap<>();

    private Mesh mesh(McvWorld w, BlockStateModelSet models) {
        Mesh m = meshes.computeIfAbsent(w, k -> new Mesh());
        long revision = w.blockRevision();                           // 훑기 전에 읽는다: 훑는 동안 바뀌면 다음 프레임에 다시 만든다
        if (m.revision == revision && m.models == models) return m;
        List<Entry> out = new ArrayList<>();
        w.forEachBlock((x, y, z, b) -> {
            if (!w.inView(x + 0.5, y + 0.5, z + 0.5)) return;
            Resolved r = resolve(models, b);
            if (r == null) return;
            List<BlockStateModelPart> parts = null;
            if (!r.parts().isEmpty()) {
                int visible = visibleFaces(w, models, r, x, y, z);
                if (r.hasUnculled() || (r.faceMask() & visible) != 0) parts = r.culled(visible);   // 모든 면이 가려진 블록은 통째로 건너뛴다
            }
            boolean fluid = !r.state().getFluidState().isEmpty(), blockEntity = r.state().getBlock() instanceof net.minecraft.world.level.block.EntityBlock;
            if (parts != null || fluid || blockEntity) out.add(new Entry(x, y, z, r, b, parts, fluid, blockEntity));
        });
        m.entries = out.toArray(new Entry[0]);
        m.revision = revision;
        m.models = models;
        m.tintsFor = null;
        return m;
    }

    /** 이웃에 가려지지 않은 면(방향 순번의 비트). 판단은 바닐라 {@code Block.shouldRenderFace}(유리끼리 맞닿은 면, 반블록 등 포함). */
    private int visibleFaces(McvWorld w, BlockStateModelSet models, Resolved r, int x, int y, int z) {
        int visible = 0;
        for (Direction d : DIRECTIONS) {
            int bit = 1 << d.ordinal();
            if ((r.faceMask() & bit) == 0) continue;
            int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
            McvBlock n = w.getBlock(nx, ny, nz);                      // 월드 밖은 공기
            Resolved nr = n.isAir() || !w.inView(nx + 0.5, ny + 0.5, nz + 0.5) ? null : resolve(models, n);   // 보기 영역 밖 이웃은 안 그려지므로 가리지 않는다
            if (nr == null || Block.shouldRenderFace(r.state(), nr.state(), d)) visible |= bit;
        }
        return visible;
    }

    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private final McViewerEntities entities = new McViewerEntities();
    private final McViewerBlockEntities blockEntities = new McViewerBlockEntities();
    private final Map<String, Resolved> cache = new HashMap<>();
    private BlockStateModelSet cachedFor;

    @Override
    public Class<McViewerRenderState> getRenderStateClass() { return McViewerRenderState.class; }

    @Override
    protected String getTextureLabel() { return "better_uiux mc-viewer"; }

    @Override
    protected float getTranslateY(int height, int guiScale) { return height / 2f; }

    @Override
    protected void renderToTexture(McViewerRenderState s, PoseStack pose, SubmitNodeCollector collector) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.lighting().setupFor(lighting(s.light()));
        BlockStateModelSet models = mc.getModelManager().getBlockStateModelSet();
        if (models != cachedFor) {
            cache.clear();
            lastBlock = null;
            lastResolved = null;
            cachedFor = models;
        }
        McvWorld w = s.world();
        Quaternionf billboard;                                       // 이름표처럼 화면을 향하는 것들이 쓰는 방향
        PoseStack stack;
        if (s.perspective() != null) {
            stack = new PoseStack();                                 // 기본 클래스의 변환은 정사영용 픽셀 변환이라 쓰지 않고 직접 만든다
            billboard = setupPerspective(s, stack);
        } else {
            stack = pose;
            // 화면 y 는 아래로 자라고 월드 y 는 위로 자란다: 바닐라 GUI 엔티티와 같게 Z 로 뒤집은 뒤 카메라 회전을 건다.
            stack.rotate(Axis.ZP.rotationDegrees(180f));
            stack.rotate(Axis.XP.rotationDegrees(-s.pitch()));       // pitch 양수 = 위에서 내려다봄
            stack.rotate(Axis.YP.rotationDegrees(s.yaw()));
            double[] c = McvView.center(w);                          // 투영/레이캐스트(McvView)와 같은 중심
            stack.translate((float) -c[0], (float) -c[1], (float) -c[2]);
            billboard = new Quaternionf().rotateY((float) Math.toRadians(-s.yaw())).rotateX((float) Math.toRadians(s.pitch())).rotateY((float) Math.PI);
        }

        Mesh mesh = mesh(w, models);
        McViewerTintGetter tintGetter = tintGetter(w);                              // 바이옴 틴트와 유체(이웃 블록을 읽는다)가 쓴다. 가상 레벨이 준비 중이면 null
        if (tintGetter != null && mesh.tintsFor != biomeRegistryFor) {              // 레지스트리가 바뀌었으면(레벨 전환) 색조를 다시 계산한다
            for (Entry e : mesh.entries) e.tints = null;
            mesh.tintsFor = biomeRegistryFor;
        }
        boolean beReady = blockEntities.begin(w, billboard);
        for (Entry e : mesh.entries) {
            Resolved r = e.r;
            if (e.parts != null) {
                int[] tints = e.tints;
                if (tints == null) {
                    tints = biomeTints(r, tintGetter, w, e.x, e.y, e.z);
                    if (tintGetter != null) e.tints = tints;                         // 준비 전(기본 색)에는 담아 두지 않는다
                }
                stack.pushPose();
                stack.translate(e.x, e.y, e.z);
                collector.submitBlockModel(stack, r.translucent() ? Sheets.translucentBlockItemSheet() : Sheets.cutoutBlockItemSheet(),
                        e.parts, tints, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                stack.popPose();
            }
            if (tintGetter != null && e.fluid) submitFluid(collector, stack, tintGetter, r.state(), e.x, e.y, e.z);   // 물·용암(·물에 잠긴 블록의 물)
            if (beReady && e.blockEntity) blockEntities.render(w, r.state(), e.block, e.x, e.y, e.z, stack, collector);   // 상자·표지판 같은 블록 엔티티
        }
        if (beReady) blockEntities.end();
        entities.render(w, billboard, stack, collector);
    }

    // 원근 투영용(정사영은 기본 클래스가 쓰는 것을 그대로 쓴다)
    private final Projection perspectiveProjection = new Projection();
    private final ProjectionMatrixBuffer perspectiveBuffer = new ProjectionMatrixBuffer("better_uiux mc-viewer perspective");

    @Override
    public void close() {
        super.close();
        perspectiveBuffer.close();
    }

    /**
     * 원근 카메라를 건다: 투영 행렬을 시야각/가로세로 비로 다시 설정하고(렌더 패스가 시작되기 전이라 이 값이 쓰인다),
     * 뷰 행렬은 {@code lookAt(눈, 눈 + 앞, 위)} 로 PoseStack 에 넣는다. 눈과 기저는 core 의 {@link McvView} 와 같은 식이다(그래야 project/raycast 가 맞는다).
     * 돌려주는 값은 이름표 같은 것이 화면을 향하도록 하는 방향(뷰 회전의 역)이다.
     */
    private Quaternionf setupPerspective(McViewerRenderState s, PoseStack stack) {
        McViewerRenderState.Perspective p = s.perspective();
        double[][] b = McvView.basis(s.yaw(), s.pitch());           // {오른쪽, 위, 앞}
        float ex = (float) p.eyeX(), ey = (float) p.eyeY(), ez = (float) p.eyeZ();
        Matrix4f view = new Matrix4f().lookAt(ex, ey, ez, ex + (float) b[2][0], ey + (float) b[2][1], ez + (float) b[2][2],
                (float) b[1][0], (float) b[1][1], (float) b[1][2]);
        // 바닐라 조명 방향은 GUI 의 "y 가 아래로 자라는" 뷰 공간 기준이라, 보통(y 위) 뷰 행렬을 그대로 쓰면 위아래 조명이 뒤집힌다.
        // 정사영 경로가 하는 것처럼 뷰에 Z 180° 회전을 넣고, 투영 행렬에 같은 회전을 곱해 화면은 그대로 두고 조명만 바로잡는다.
        stack.rotate(Axis.ZP.rotationDegrees(180f));
        stack.mulPose(view);
        perspectiveProjection.setupPerspective(0.05f, 4000f, p.fov(), Math.max(1, s.x1() - s.x0()), Math.max(1, s.y1() - s.y0()));
        Matrix4f projection = perspectiveProjection.getMatrix(new Matrix4f()).rotateZ((float) Math.PI);
        RenderSystem.setProjectionMatrix(perspectiveBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);
        return view.getUnnormalizedRotation(new Quaternionf()).conjugate();
    }

    /**
     * 조명 방식. 한 번의 렌더에는 조명 하나만 쓸 수 있어서 블록과 엔티티가 같은 조명을 나눠 쓴다.
     * "3d"(기본): 블록의 면마다 밝기 차이가 뚜렷하다. "flat": 전체가 더 밝고 평평하다(엔티티가 많은 장면에 적합, 블록 입체감은 줄어든다).
     * "entity": 바닐라가 인벤토리의 엔티티를 그릴 때 쓰는 방식.
     */
    static Lighting.Entry lighting(String name) {
        if (name == null) return Lighting.Entry.ITEMS_3D;
        return switch (name.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "flat" -> Lighting.Entry.ITEMS_FLAT;
            case "entity" -> Lighting.Entry.ENTITY_IN_UI;
            default -> Lighting.Entry.ITEMS_3D;
        };
    }

    private McvBlock lastBlock;                                       // fill 처럼 같은 블록 객체가 이어질 때 문자열을 다시 만들지 않는다
    private Resolved lastResolved;

    @SuppressWarnings("unchecked")
    private Resolved resolve(BlockStateModelSet models, McvBlock b) {
        if (b == lastBlock) return lastResolved;
        String key = b.stateString();
        Resolved cached = cache.get(key);
        if (cached != null || cache.containsKey(key)) {
            lastBlock = b;
            lastResolved = cached;
            return cached;
        }
        Resolved r = null;
        BlockState state = toState(b);
        if (state != null && !state.isAir()) {
            BlockStateModel model = models.get(state);
            List<BlockStateModelPart> parts = new ArrayList<>();
            // 모델이 없는 블록(물·용암 같은 유체 블록은 렌더 모양이 INVISIBLE)은 "없는 모델(보라색 격자)"을 그리지 않는다. 유체는 따로 그린다.
            if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.INVISIBLE) model.collectParts(RandomSource.create(42L), parts);
            int faceMask = 0;
            boolean hasUnculled = false;
            for (BlockStateModelPart part : parts) {
                for (Direction d : DIRECTIONS) if (!part.getQuads(d).isEmpty()) faceMask |= 1 << d.ordinal();
                hasUnculled |= !part.getQuads(null).isEmpty();
            }
            r = new Resolved(parts, model.hasMaterialFlag(net.minecraft.client.resources.model.geometry.BakedQuad.FLAG_TRANSLUCENT),
                    tints(state), state, Minecraft.getInstance().getBlockColors().getTintSources(state), faceMask, hasUnculled, new List[64]);
        }
        cache.put(key, r);
        lastBlock = b;
        lastResolved = r;
        return r;
    }

    // ---- 유체(물·용암) ----

    private FluidRenderer fluidRenderer;
    private FluidStateModelSet fluidModelsFor;
    private final Map<McvBlock, BlockState> stateCache = new HashMap<>();

    /** 뷰어 월드의 블록 → 블록 상태(문자열 파싱이 비싸서 캐시한다). 레지스트리가 바뀌어 모델 목록이 새로 만들어지면 같이 버린다. */
    private BlockState cachedState(McvBlock b) {
        BlockState s = stateCache.get(b);
        if (s == null && !stateCache.containsKey(b)) {
            s = toState(b);
            stateCache.put(b, s);
        }
        return s;
    }

    /**
     * 유체 블록 하나를 그린다. 바닐라 {@link FluidRenderer}(청크 메시를 만들 때 쓰는 것)가 이웃 유체/블록을 보고 면을 자르고 윗면 높이와
     * 흐름 방향을 정해 사각형을 내보내면, 그것을 {@code submitCustomGeometry} 로 받아 그린다. 물은 반투명, 용암은 불투명 패스다.
     * 렌더러는 위치를 청크 구역 안 좌표({@code pos & 15})로 쓰므로 구역 원점으로 옮겨 놓고 그린다. 조명은 최대 밝기로 고정한다.
     */
    private void submitFluid(SubmitNodeCollector collector, PoseStack stack, McViewerTintGetter getter, BlockState state, int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        FluidStateModelSet models = mc.getModelManager().getFluidStateModelSet();
        if (models != fluidModelsFor) {
            fluidRenderer = new FluidRenderer(models);
            fluidModelsFor = models;
        }
        net.minecraft.world.level.material.FluidState fluid = state.getFluidState();
        net.minecraft.client.renderer.chunk.ChunkSectionLayer layer = models.get(fluid).layer();
        net.minecraft.client.renderer.rendertype.RenderType type = switch (layer) {
            case TRANSLUCENT -> net.minecraft.client.renderer.rendertype.RenderTypes.translucentMovingBlock();
            case CUTOUT -> net.minecraft.client.renderer.rendertype.RenderTypes.cutoutMovingBlock();
            default -> net.minecraft.client.renderer.rendertype.RenderTypes.solidMovingBlock();
        };
        BlockPos pos = new BlockPos(x, y, z);
        FluidRenderer renderer = fluidRenderer;
        stack.pushPose();
        stack.translate(x - (x & 15), y - (y & 15), z - (z & 15));
        collector.submitCustomGeometry(stack, type, (pose, vc) -> {
            McViewerFullBrightConsumer consumer = new McViewerFullBrightConsumer(vc, pose);
            renderer.tesselate(getter, pos, l -> consumer, state, fluid);
        });
        stack.popPose();
    }

    // ---- 바이옴 색조 ----

    private final Map<String, Holder<Biome>> biomeHolders = new HashMap<>();
    private Object biomeRegistryFor;                                  // biomeHolders 를 만든 레지스트리(레벨이 바뀌면 다시 만든다)
    private final java.util.Set<String> warnedBiomes = new java.util.HashSet<>();

    /**
     * 이 월드의 바이옴(월드 기본 + 영역)을 위치마다 돌려주는 틴트 getter. 바이옴 레지스트리가 아직 준비 중이면(가상 레벨을 불러오는 동안) null 이라
     * 그 프레임은 기본 색으로 그린다.
     */
    private McViewerTintGetter tintGetter(McvWorld w) {
        Level level = McViewerFakeWorld.current();
        if (level == null) return null;
        var lookup = level.registryAccess().lookup(Registries.BIOME);
        if (lookup.isEmpty()) return null;
        if (biomeRegistryFor != lookup.get()) {
            biomeHolders.clear();
            biomeRegistryFor = lookup.get();
        }
        var registry = lookup.get();
        Holder<Biome> plains = registry.get(net.minecraft.world.level.biome.Biomes.PLAINS).orElse(null);
        return new McViewerTintGetter(pos -> {
            String id = w.biomeAt(pos.getX(), pos.getY(), pos.getZ());
            if (id == null) return null;
            Holder<Biome> h = biomeHolders.get(id);
            if (h == null && !biomeHolders.containsKey(id)) {
                try {
                    h = registry.get(ResourceKey.create(Registries.BIOME, Identifier.parse(id))).orElse(null);
                } catch (RuntimeException e) {
                    h = null;
                }
                if (h == null && warnedBiomes.add(id)) LOG.warn("[better-uiux] <mc-viewer> 알 수 없는 바이옴: {}", id);
                biomeHolders.put(id, h);
            }
            return h;
        }, plains, level instanceof McViewerFakeLevel fl ? fl.getLightEngine() : level.getLightEngine(), w, this::cachedState);
    }

    /**
     * 블록의 색조. 바이옴이 정해진 위치의 틴트 블록(잔디, 잎 ...)은 그 바이옴의 색을 쓰고, 그 밖에는 기본 색을 쓴다.
     * 틴트 소스는 바닐라 것({@code BlockTintSource.colorInWorld})을 그대로 쓰므로 잔디 색 변형(늪, 어두운 숲)과 모드의 틴트도 따라간다.
     */
    private static int[] biomeTints(Resolved r, McViewerTintGetter getter, McvWorld w, int x, int y, int z) {
        if (getter == null || r.tintSources().isEmpty() || w.biomeAt(x, y, z) == null) return r.tints();
        BlockPos pos = new BlockPos(x, y, z);
        int[] out = new int[r.tintSources().size()];
        for (int i = 0; i < out.length; i++) out[i] = 0xFF000000 | r.tintSources().get(i).colorInWorld(r.state(), getter, pos);
        return out;
    }

    /** 잔디/잎/물 같은 블록의 색조(틴트). 바이옴이 없으면 이 기본 색을 쓴다. */
    private static int[] tints(BlockState state) {
        List<net.minecraft.client.color.block.BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(state);
        int[] out = new int[sources.size()];
        for (int i = 0; i < out.length; i++) out[i] = 0xFF000000 | sources.get(i).color(state);
        return out;
    }

    /** "minecraft:oak_stairs[facing=east]" → 실제 블록 상태. 모르는 블록이면 null(그리지 않는다). */
    static BlockState toState(McvBlock b) {
        Identifier id;
        try {
            id = Identifier.parse(b.id());
        } catch (RuntimeException e) {
            return null;
        }
        Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);
        if (block.isEmpty()) return null;
        BlockState state = block.get().defaultBlockState();
        for (Map.Entry<String, String> e : b.state().entrySet()) {
            Property<?> prop = block.get().getStateDefinition().getProperty(e.getKey());
            if (prop != null) state = withValue(state, prop, e.getValue());
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> prop, String value) {
        return prop.getValue(value).map(v -> state.setValue(prop, v)).orElse(state);
    }
}
