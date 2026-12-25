package dev.magyul.betteruiux.mc26.display;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.magyul.betteruiux.core.diag.DiagnosticsHub;
import dev.magyul.betteruiux.core.diag.ErrorPanel;
import dev.magyul.betteruiux.core.display.DisplayBudget;
import dev.magyul.betteruiux.core.display.DisplayGeometry;
import dev.magyul.betteruiux.core.display.SurfaceKey;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.sync.DisplayContent;
import dev.magyul.betteruiux.mc26.DocumentFiles;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.render.SurfaceRenderer;
import dev.magyul.betteruiux.mc26.render.SurfaceTexture;
import dev.magyul.betteruiux.mc26.screen.DevErrors;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 월드에 놓인 UI(UI Display, F13, docs/ui-display-plan.md). 모드는 {@link UiDisplays} 로 쓴다.
 * <ol>
 *   <li>{@link #tick}: 닫힐 것을 닫고, 바뀐 파일을 다시 읽고, 스크립트 자리를 나눈다.</li>
 *   <li>{@link #extract}: 이번 프레임에 보일 표시물의 자리와 밝기를 정하고 먼 것부터 줄 세운다.</li>
 *   <li>{@link #submit}: 이미 그려 둔 텍스처를 붙인 사각형을 월드에 낸다.</li>
 *   <li>{@link #repaint}: 주 GUI 를 그린 뒤, 보인 표면 가운데 차례가 된 것을 텍스처에 다시 그린다(다음 프레임에 보인다).</li>
 * </ol>
 * 무엇을 언제 그리는가는 {@link DisplayBudget} 이 정한다. 모두 렌더 스레드에서.
 */
public final class DisplayManager {
    private DisplayManager() {}

    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    /** GUI 1px 의 길이(블록). 바닐라 {@code text_display} 와 같다. */
    static final float PIXEL = 0.025f;
    /** 이만큼 안 보인 표면은 텍스처를 놓고, 스크립트 자리를 내줄 수 있다. */
    static final long IDLE = 10_000_000_000L;
    /** 이 안에 보였으면 지금 보이는 것으로 본다(틱은 프레임 사이에 온다). */
    static final long RECENT = 1_000_000_000L;
    /** 서버 표시물은 카메라에서 사각형까지 이만큼(블록) 안이면 그리지 않는다: 플레이어에게 태워 시야를 가리지 못하게. */
    private static final double MIN_DISTANCE = 0.5;

    /** 설정 {@code [displays]}(D51)와 문서를 읽을 때 쓰는 값. */
    record Settings(Path baseDir, boolean enabled, boolean server, int maxVisible, long maxTextureBytes, int maxFps, int maxScripted, boolean devErrors, UiScreen.Options scripts) {
        static Settings load(Path baseDir) {
            UiConfig cfg = UiConfig.load(baseDir.resolve("config.toml"));
            SurfaceRenderer.setScale(cfg.integer("displays.scale", 2, 1, 4));
            return new Settings(baseDir, cfg.bool("displays.enabled", true), cfg.bool("displays.server", true), cfg.integer("displays.maxVisible", 32, 1, 256),
                    cfg.integer("displays.maxTextureMB", 128, 1, 2048) * 1024L * 1024L, cfg.integer("displays.maxFps", 30, 1, 240),
                    cfg.integer("displays.maxScripted", 8, 0, 64), DevErrors.enabled(cfg), UiOpener.options(cfg, false));
        }
    }

    /** 이번 프레임에 보일 표시물 하나. {@code dx dy dz} 는 카메라에서 본 자리, {@code shape} 는 방향과 크기 변환, {@code size} 는 긴 변의 길이(블록). */
    private record Visible(UiSurface surface, double dx, double dy, double dz, Matrix4f shape, double size, double distance, int light) {}

    private static final List<UiDisplay> DISPLAYS = new ArrayList<>();
    private static final Map<SurfaceKey, UiSurface> SURFACES = new LinkedHashMap<>();
    private static List<Visible> visible = List.of();
    /** 그리는 중에 닫아 달라고 한 것(텍스처를 쓰는 중이라 다 그린 뒤에 닫는다). */
    private static final List<UiDisplay> CLOSE_LATER = new ArrayList<>();
    private static final DocumentFiles.Watch WATCH = new DocumentFiles.Watch("display");
    private static Settings settings;
    private static boolean painting, memoryWarned;

    /** 로더가 시작할 때 한 번. */
    public static void init() { SurfaceRenderer.setPass(DisplayManager::repaint); }

    private static Settings settings() {
        if (settings == null) settings = Settings.load(UiApi.baseDirOrNull());
        return settings;
    }

    // ---- 놓기와 닫기 ----

    /** 서버가 Display 엔티티에 붙인 UI(F13d). 문서는 보일 때 읽는다. */
    static UiDisplay carry(Display carrier, DisplayContent content) {
        UiDisplaySpec spec = UiDisplaySpec.of(content.ui()).size(content.width(), content.height()).params(content.params()).follow(carrier, Vec3.ZERO);
        return add(spec, carrier, new SurfaceKey(spec.screen, spec.width, spec.height, spec.params, true, null), null);
    }

    /** {@code [displays] server}. */
    static boolean serverOn() { return settings().server(); }

    static UiDisplay show(UiDisplaySpec spec) {
        UiDisplay d = show(spec, null);
        UiSurface s = d.surface;
        if (settings().enabled() && !s.tried()) {
            s.load(settings(), WATCH);
            if (s.scriptWaiting() && scripted() < settings().maxScripted()) s.attachScript(settings());
        }
        return d;
    }

    /**
     * 놓기만 한다. 문서는 {@link #tick} 이 하나씩 읽는다.
     *
     * @param data 이 표시물만의 {@code document.data}(없으면 null). 있으면 문서를 나눠 쓰지 않는다
     */
    static UiDisplay show(UiDisplaySpec spec, Map<String, Object> data) {
        Minecraft mc = Minecraft.getInstance();
        if (!RenderSystem.isOnRenderThread()) throw new IllegalStateException("UI displays can only be used on the render thread");
        if (mc.level == null) throw new IllegalStateException("UI displays need a world");
        if (spec.pos == null) throw new IllegalArgumentException("the display has no place: use at(...) or follow(...)");
        return add(spec, null, new SurfaceKey(spec.screen, spec.width, spec.height, spec.params, false, spec.bindings.isEmpty() && data == null ? null : new Object()), data);
    }

    private static UiDisplay add(UiDisplaySpec spec, Display carrier, SurfaceKey key, Map<String, Object> data) {
        UiSurface s = SURFACES.computeIfAbsent(key, k -> new UiSurface(k, spec.bindings, data));
        s.users++;
        UiDisplay d = new UiDisplay(spec, carrier, s, Minecraft.getInstance().getConnection());
        DISPLAYS.add(d);
        return d;
    }

    static void close(UiDisplay d) {
        if (!d.open) return;
        d.open = false;
        if (painting) {
            CLOSE_LATER.add(d);
            return;
        }
        remove(d);
    }

    private static void remove(UiDisplay d) {
        DISPLAYS.remove(d);
        UiSurface s = d.surface;
        if (--s.users > 0) return;
        SURFACES.remove(s.key());
        s.close();
        if (SURFACES.values().stream().noneMatch(o -> o.source().equals(s.source()))) DiagnosticsHub.clear(s.source());
        if (!SURFACES.isEmpty()) return;
        WATCH.close();
        visible = List.of();
        SurfaceRenderer.release();
    }

    static List<UiDisplay> displays() {
        List<UiDisplay> out = new ArrayList<>(DISPLAYS);
        out.removeIf(d -> !d.open || d.carrier != null);
        return List.copyOf(out);
    }

    /** 서버의 것까지 모두 닫고 텍스처를 놓는다. */
    public static void clear() {
        CarriedDisplays.clear();
        for (UiDisplay d : List.copyOf(DISPLAYS)) close(d);
    }

    /** 서버 번들이 바뀌었다: 서버 표시물의 문서를 새 파일로 다시 읽는다(그동안 옛 그림을 둔다). */
    public static void serverBundleChanged() { for (UiSurface s : List.copyOf(SURFACES.values())) if (s.key().server()) s.unload(); }

    /** 서버 값의 키가 새로 생겼다: 보이는 문서에도 묶는다. */
    public static void serverStateChanged() { for (UiSurface s : SURFACES.values()) if (s.document() != null) ClientSync.bindState(s.document()); }

    /** 설정과 팩 목록을 다시 읽는다(설정 저장, {@code /uiux packs reload}). 표시물은 남고 문서를 다시 읽는다. */
    public static void reset() {
        Minecraft.getInstance().execute(() -> {
            settings = null;
            memoryWarned = false;
            WATCH.close();
            for (UiSurface s : SURFACES.values()) s.unload();
            if (!SURFACES.isEmpty()) settings();                           // 배율을 바로 맞춘다
        });
    }

    // ---- 표시물 안의 문서 ----

    /**
     * {@code uiux:display} 의 {@code self}: 이 문서를 보이는 표시물. 여럿이면 가장 가까운 것이다. 표시물 안의 문서가 아니거나 월드 밖이면 null.
     */
    public static Map<String, Object> self(UiDocument doc) {
        Minecraft mc = Minecraft.getInstance();
        UiSurface s = null;
        if (doc != null) for (UiSurface o : SURFACES.values()) if (o.document() == doc) s = o;
        Entity viewer = mc.getCameraEntity();
        if (s == null || mc.level == null || viewer == null) return null;
        Vec3 eye = viewer.getEyePosition();
        UiDisplay nearest = null;
        for (UiDisplay d : DISPLAYS) {
            if (d.surface == s && d.open && !d.gone(mc) && d.in(mc.level)
                    && (nearest == null || d.position().distanceToSqr(eye) < nearest.position().distanceToSqr(eye))) nearest = d;
        }
        if (nearest == null) return null;
        Vec3 pos = nearest.position();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("screen", s.key().screen());
        m.put("width", s.width());
        m.put("height", s.height());
        m.put("x", pos.x);
        m.put("y", pos.y);
        m.put("z", pos.z);
        m.put("dimension", nearest.dimension().identifier().toString());
        m.put("distance", pos.distanceTo(eye));
        m.put("visible", System.nanoTime() - s.lastSeen < RECENT);
        Entity e = nearest.carrier != null ? null : nearest.entity();          // 서버 표시물의 엔티티는 운반체일 뿐이다
        m.put("entity", e == null ? null : Map.of("uuid", e.getStringUUID(), "name", e.getName().getString(), "type", e.typeHolder().getRegisteredName()));
        return m;
    }

    // ---- 틱 ----

    /** 클라이언트 틱마다(로더 훅). */
    public static void tick() {
        CarriedDisplays.tick();
        if (DISPLAYS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        for (UiDisplay d : List.copyOf(DISPLAYS)) if (d.open && d.gone(mc)) close(d);
        if (SURFACES.isEmpty()) return;
        Settings cfg = settings();
        if (!cfg.enabled()) {
            for (UiSurface s : SURFACES.values()) {
                if (s.tried()) s.unload();
                if (s.ready()) s.releaseTexture();
            }
            return;
        }
        boolean changed = WATCH.changed();
        long now = System.nanoTime();
        List<UiSurface> near = new ArrayList<>();
        UiSurface unread = null;
        for (UiSurface s : List.copyOf(SURFACES.values())) {               // 모드의 훅이 표시물을 놓거나 닫을 수 있다
            if (s.users == 0) continue;
            boolean seen = now - s.lastSeen < RECENT;
            if (s.tried()) {
                if (changed) s.load(cfg, WATCH);
            } else if (seen && (unread == null || s.distance < unread.distance) && !(s.key().server() && ClientSync.receivingBundle())) unread = s;
            if (s.scriptWaiting() && seen) near.add(s);
        }
        if (unread != null && unread.users > 0) unread.load(cfg, WATCH);   // 한 틱에 하나(가까운 것부터): 많은 표시물을 한꺼번에 만나도 멈추지 않는다
        near.sort(Comparator.comparingDouble(s -> s.distance));
        for (UiSurface s : near) {
            if (!s.scriptWaiting() || scripted() >= cfg.maxScripted() && !freeScript(now)) break;
            s.attachScript(cfg);
        }
    }

    private static int scripted() {
        int n = 0;
        for (UiSurface s : SURFACES.values()) if (s.scripted()) n++;
        return n;
    }

    /** 오래 안 보인 스크립트 문서 하나를 닫아 자리를 낸다. 다시 보이면 처음부터 다시 읽는다. */
    private static boolean freeScript(long now) {
        UiSurface oldest = null;
        for (UiSurface s : SURFACES.values()) if (s.scripted() && now - s.lastSeen > IDLE && (oldest == null || s.lastSeen < oldest.lastSeen)) oldest = s;
        if (oldest == null) return false;
        oldest.unload();
        return true;
    }

    // ---- 프레임 ----

    /** 월드 상태를 뽑을 때(로더 훅). */
    public static void extract(ClientLevel level, Camera camera) {
        visible = List.of();
        if (level == null || DISPLAYS.isEmpty() || !settings().enabled()) return;
        long now = System.nanoTime();
        CarriedDisplays.swap(now);
        var delta = Minecraft.getInstance().getDeltaTracker();
        List<Visible> all = new ArrayList<>();
        for (UiDisplay d : DISPLAYS) {
            if (!d.open || !d.in(level)) continue;
            Entity e = d.entity();
            Visible v = place(d, level, camera, e == null ? 1 : delta.getGameTimeDeltaPartialTick(!level.tickRateManager().isEntityFrozen(e)));
            if (v != null) all.add(v);
        }
        visible = DisplayBudget.visible(all, Visible::distance, settings().maxVisible());
        for (Visible v : visible) {                                        // 먼 것부터라 마지막에 남는 거리가 가장 가깝다
            UiSurface s = v.surface();
            double coverage = DisplayBudget.coverage(v.size(), v.distance());
            s.coverage = s.lastSeen == now ? Math.max(s.coverage, coverage) : coverage;
            s.distance = v.distance();
            s.lastSeen = now;
        }
    }

    /** 이번 프레임의 자리. 보이지 않으면 null. */
    private static Visible place(UiDisplay d, ClientLevel level, Camera camera, float partial) {
        Display c = d.carrier;
        Vec3 eye = camera.position(), pos = d.position(partial);
        Matrix4f shape = new Matrix4f();
        BlockPos lit = BlockPos.containing(pos);
        int light = d.spec.fullBright ? LightCoordsUtil.FULL_BRIGHT : -1;
        if (c == null) shape.rotation(orientation(d.spec.billboard, d.yaw(), d.pitch(), camera));
        else {                                                             // 바닐라 DisplayRenderer 와 같은 차례: 방향 다음에 transformation
            Display.RenderState state = c.renderState();
            // 모두 기본값인 엔티티(명령이 만드는 빈 item_display)는 서버가 보낼 값이 없어 게임이 끝까지 만들지 않는다. 막 나타난 것은 첫 틱을 기다린다
            if (state == null && c.tickCount < 2 || !c.shouldRender(eye.x, eye.y, eye.z)) return null;
            shape.rotation(orientation(state == null ? Display.BillboardConstraints.FIXED : state.billboardConstraints(), c.getYRot(partial), c.getXRot(partial), camera));
            if (state != null) {
                shape.mul(state.transformation().get(c.calculateInterpolationProgress(partial)).getMatrix());
                light = state.brightnessOverride();
            }
            lit = BlockPos.containing(c.getLightProbePosition(partial));
        }
        UiSurface s = d.surface;
        float w = s.width() * PIXEL, h = s.height() * PIXEL;
        Vector3f corner = shape.transformPosition(new Vector3f(-w / 2, 0, 0)), right = shape.transformDirection(new Vector3f(w, 0, 0)),
                up = shape.transformDirection(new Vector3f(0, h, 0)), front = right.cross(up, new Vector3f());
        Vec3 center = pos.add(corner.x + (right.x + up.x) / 2, corner.y + (right.y + up.y) / 2, corner.z + (right.z + up.z) / 2), toCamera = eye.subtract(center);
        double distance = toCamera.length();
        if (!(toCamera.dot(new Vec3(front)) > 0) || c == null && distance > d.spec.viewRange) return null;   // 뒷면(D53)이거나 넓이가 없거나 멀다
        if (!camera.getCullFrustum().isVisible(AABB.ofSize(center, Math.abs(right.x) + Math.abs(up.x) + 0.1,
                Math.abs(right.y) + Math.abs(up.y) + 0.1, Math.abs(right.z) + Math.abs(up.z) + 0.1))) return null;
        Vec3 at = pos.subtract(eye);
        if (c != null && DisplayGeometry.distance(new double[] {at.x + corner.x, at.y + corner.y, at.z + corner.z}, new double[] {right.x, right.y, right.z},
                new double[] {up.x, up.y, up.z}, new double[3]) < MIN_DISTANCE) return null;
        return new Visible(s, at.x, at.y, at.z, shape, Math.max(right.length(), up.length()), distance, light != -1 ? light : LightCoordsUtil.getLightCoords(level, lit));
    }

    /** 바닐라 {@code DisplayRenderer} 와 같은 방향. */
    private static Quaternionf orientation(Display.BillboardConstraints b, float entityYaw, float entityPitch, Camera camera) {
        boolean turnYaw = b == Display.BillboardConstraints.VERTICAL || b == Display.BillboardConstraints.CENTER;
        boolean turnPitch = b == Display.BillboardConstraints.HORIZONTAL || b == Display.BillboardConstraints.CENTER;
        float yaw = turnYaw ? camera.yRot() - 180 : entityYaw, pitch = turnPitch ? -camera.xRot() : entityPitch;
        return new Quaternionf().rotationYXZ((float) Math.toRadians(-yaw), (float) Math.toRadians(pitch), 0);
    }

    /** 월드에 그릴 것을 낼 때(로더 훅). {@code pose} 의 원점은 카메라다. */
    public static void submit(SubmitNodeCollector collector, PoseStack pose) {
        int order = 0;
        for (Visible v : visible) {
            UiSurface s = v.surface();
            if (!s.ready()) continue;                                      // 처음 보인 프레임: 아직 그림이 없다
            RenderType type = s.renderType();
            float w = s.width(), h = s.height();
            int light = v.light();
            pose.pushPose();
            pose.translate(v.dx(), v.dy(), v.dz());
            pose.mulPose(v.shape());
            pose.scale(PIXEL, -PIXEL, PIXEL);                              // GUI 처럼 y 가 아래로
            pose.translate(-w / 2, -h, 0);
            // 게임은 반투명 사용자 도형을 거리로 정렬하지 않는다. 차례(order)가 작은 것부터 그려지므로 먼 것에 작은 수를 준다(0 은 게임의 것)
            collector.order(++order).submitCustomGeometry(pose, type, (at, buffer) -> {
                // 렌더 대상은 아래쪽이 v = 0 이다(바닐라 Picture-in-Picture 와 같게 뒤집는다)
                buffer.addVertex(at, 0, 0, 0).setColor(-1).setUv(0, 1).setLight(light);
                buffer.addVertex(at, 0, h, 0).setColor(-1).setUv(0, 0).setLight(light);
                buffer.addVertex(at, w, h, 0).setColor(-1).setUv(1, 0).setLight(light);
                buffer.addVertex(at, w, 0, 0).setColor(-1).setUv(1, 1).setLight(light);
            });
            pose.popPose();
        }
    }

    /** 주 GUI 를 그린 직후({@link SurfaceRenderer#afterGui}): 텍스처를 나누고 차례가 된 표면을 그린다. */
    public static void repaint() {
        if (SURFACES.isEmpty()) return;
        painting = true;
        try {
            long now = System.nanoTime();
            Set<UiSurface> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Visible v : visible) if (v.surface().users > 0) seen.add(v.surface());
            visible = List.of();                                           // 월드를 그리지 않는 프레임에 옛것을 다시 쓰지 않는다
            Settings cfg = settings();

            List<DisplayBudget.Texture<UiSurface>> textures = new ArrayList<>();
            for (UiSurface s : SURFACES.values()) {
                boolean on = seen.contains(s);
                textures.add(new DisplayBudget.Texture<>(s, DisplayBudget.bytes(s.width(), s.height(), SurfaceRenderer.scale()), on, s.distance,
                        s.texture().target() != null, on ? 0 : now - s.lastSeen));
            }
            Set<UiSurface> keep = Collections.newSetFromMap(new IdentityHashMap<>());
            keep.addAll(DisplayBudget.keepTextures(textures, cfg.maxTextureBytes(), IDLE));
            for (UiSurface s : SURFACES.values()) if (!keep.contains(s) && s.texture().target() != null) s.releaseTexture();
            if (!memoryWarned && !keep.containsAll(seen)) {
                memoryWarned = true;
                LOG.warn("[better-uiux] some UI displays are not drawn: the texture limit is reached ([displays] maxTextureMB)");
            }

            List<DisplayBudget.Candidate<UiSurface>> candidates = new ArrayList<>();
            for (UiSurface s : seen) {
                if (keep.contains(s) && (s.document() != null || s.error() != null)) {
                    candidates.add(new DisplayBudget.Candidate<>(s, s.lastPaint, DisplayBudget.interval(s.coverage, cfg.maxFps()), s.distance));
                }
            }
            for (UiSurface s : DisplayBudget.choose(candidates, now, DisplayBudget.PER_FRAME)) s.paint(now, DisplayBudget.interval(s.coverage, cfg.maxFps()));
        } finally {
            painting = false;
            if (!CLOSE_LATER.isEmpty()) {
                List<UiDisplay> later = List.copyOf(CLOSE_LATER);
                CLOSE_LATER.clear();
                for (UiDisplay d : later) remove(d);
            }
        }
    }

    // ---- 오류 화면과 GameTest ----

    /** 표시물 문서가 실행 중 낸 오류/경고({@code /uiux errors} 가 함께 보여 준다. 읽기 실패는 {@link DiagnosticsHub} 에 있다). */
    public static List<ErrorPanel.Item> diagnosticItems() {
        List<ErrorPanel.Item> out = new ArrayList<>();
        for (UiSurface s : SURFACES.values()) {
            if (s.document() == null) continue;
            for (var e : s.document().diagnostics()) out.add(new ErrorPanel.Item(s.source(), e.diagnostic(), e.count()));
        }
        return out;
    }

    /** 표시물의 텍스처(GameTest 용). */
    public static SurfaceTexture texture(UiDisplay d) { return d.surface.texture(); }

    /** 표시물 대신 보이는 오류(없으면 null, GameTest 용). */
    public static String error(UiDisplay d) { return d.surface.error() == null ? null : d.surface.error().describe(); }

    /** 지금 상태(GameTest 용). {@code textures} 는 텍스처를 가진 표면, {@code scripts} 는 스크립트가 붙은 문서 수. */
    public record Stats(int displays, int surfaces, int textures, int scripts) {}

    public static Stats stats() {
        int textures = 0;
        for (UiSurface s : SURFACES.values()) if (s.texture().target() != null) textures++;
        return new Stats(DISPLAYS.size(), SURFACES.size(), textures, scripted());
    }
}
