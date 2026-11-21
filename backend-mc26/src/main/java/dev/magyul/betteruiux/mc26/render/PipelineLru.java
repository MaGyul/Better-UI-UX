package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;

/**
 * 셰이더 정의로 만든 렌더 파이프라인의 캐시(키 = 정의 값 조합). 오래 안 쓴 것부터 지워 {@code keep} 개를 넘지 않게 한다.
 * <ul>
 *   <li>지우기는 프레임 끝({@link RenderFrames#endFrame()})에만, 지난 프레임에 쓰지 않은 것만 한다: 프레임 중간에 지우면 모아 둔 그리기 명령이 닫힌 파이프라인을 쓴다.
 *       한 프레임이 정말로 {@code keep} 개보다 많이 쓰면 그만큼은 둔다({@code hard} 개까지).</li>
 *   <li>지울 때 게임의 파이프라인 캐시({@code RenderSystem} 의 현재·대체 {@link PipelineCache})에서 컴파일된 것도 빼서 닫는다. 게임이 빼는 방법을 주지 않아
 *       비공개 필드를 이름으로 읽는다(26.x 는 난독화가 없다). 읽지 못하면 지우지 않고 예전처럼 {@code keep} 개에서 멈춘다(컴파일된 것이 쌓이지 않게).
 *       NeoForge 의 파이프라인 수정자가 바꾼 파이프라인(수정자 변환 캐시에 적힌 수정본, 이름이 {@code <위치>/transform/...} 인 것)도 함께 뺀다.
 *       NeoForge 인데 그 변환 캐시를 읽지 못하면 수정본을 찾을 수 없으니 처음부터 {@code keep} 개에서 멈춘다.</li>
 *   <li>새 파이프라인은 처음 그릴 때 렌더 스레드에서 컴파일된다. 캐시가 {@code keep} 개보다 적거나 최근({@link #QUIET_FRAMES} 프레임 안)에 지운 적이 없으면
 *       한 프레임에 {@code keep} 개까지 만들고(예전처럼 처음 보는 화면을 바로 정확히 그린다), 지우며 바꿔 쓰는 동안(애니메이션)에만 한 프레임에 {@code perFrame} 개까지
 *       만들어 한 프레임을 오래 멈추지 않게 한다. 넘으면 null(그 프레임만 근사).</li>
 * </ul>
 */
final class PipelineLru {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("better-uiux");

    /** 마지막으로 지운 뒤 이만큼 프레임이 지나면 바꿔 쓰는 중(애니메이션)이 아닌 것으로 보고 한 프레임 몫을 {@code keep} 개로 되돌린다. */
    static final int QUIET_FRAMES = 60;

    private static final class Entry {
        final RenderPipeline pipeline;
        long lastFrame;

        Entry(RenderPipeline pipeline, long frame) {
            this.pipeline = pipeline;
            this.lastFrame = frame;
        }
    }

    private final int keep, perFrame, hard;
    private final LinkedHashMap<String, Entry> cache = new LinkedHashMap<>(16, 0.75f, true);
    private int createdThisFrame, denied, closed;
    /** 마지막으로 지운 프레임. */
    private long lastEvicted = Long.MIN_VALUE / 2;

    PipelineLru(int keep, int perFrame, int hard) {
        this.keep = keep;
        this.perFrame = perFrame;
        this.hard = hard;
    }

    /** 만들어 둔 파이프라인. 있으면 이번 프레임에 쓴 것으로 적는다. */
    RenderPipeline get(String key) {
        Entry e = cache.get(key);
        if (e == null) return null;
        e.lastFrame = RenderFrames.current();
        return e.pipeline;
    }

    /**
     * 지금 새로 만들어도 되는가: 전체 상한 안이고, {@code keep} 개보다 적거나 이번 프레임 몫이 남았다(최근에 지웠으면 {@code perFrame}, 아니면 {@code keep}).
     * 안 되면 거절 수를 센다.
     */
    boolean canCreate() {
        boolean recycling = RenderFrames.current() - lastEvicted <= QUIET_FRAMES;
        boolean ok = cache.size() < (Compiled.releasable() ? hard : keep)
                && (cache.size() < keep || createdThisFrame < (recycling ? perFrame : keep));
        if (!ok) denied++;
        return ok;
    }

    void put(String key, RenderPipeline p) {
        cache.put(key, new Entry(p, RenderFrames.current()));
        createdThisFrame++;
    }

    /** 지금 들고 있는 수(테스트·진단용). */
    int size() { return cache.size(); }

    /** 만들지 못하고 근사로 넘긴 횟수(테스트·진단용). */
    int denied() { return denied; }

    /** 지우며 닫은 컴파일된 파이프라인 수(테스트·진단용). */
    int closed() { return closed; }

    /** 프레임 {@code ended} 를 다 그렸다: 그 프레임에 쓰지 않은 것을 오래된 것부터 {@code keep} 개가 될 때까지 지운다. */
    void endFrame(long ended) {
        createdThisFrame = 0;
        if (cache.size() <= keep || !Compiled.releasable()) return;
        Iterator<Entry> it = cache.values().iterator();
        while (cache.size() > keep && it.hasNext() && Compiled.releasable()) {
            Entry e = it.next();
            if (e.lastFrame >= ended) break;                // 접근 순서라 뒤의 것은 모두 더 최근에 썼다
            it.remove();
            lastEvicted = ended;
            closed += Compiled.release(e.pipeline);
        }
    }

    /** 게임의 파이프라인 캐시에서 컴파일된 파이프라인을 빼서 닫는다. */
    static final class Compiled {
        private Compiled() {}

        /**
         * 게임 캐시에 든 이 모드의 파이프라인(위치가 {@code better_uiux:...} 인 것, 그 이름의 수정본 포함)이 가장 적었을 때보다 이만큼 넘게 많아지면 지운 것을 찾지 못하는 것으로 보고
         * 재활용을 멈춘다. 바닐라·다른 모드의 파이프라인은 세지 않는다: 큰 모드팩이 나중에 수천 개를 컴파일해도 재활용이 꺼지지 않는다.
         */
        private static final int LEAK_MARGIN = 1024;
        private static final String NAMESPACE = "better_uiux";

        private static Field current, fallback, map;
        private static boolean tried, ok;
        /** NeoForge 의 수정자 변환 캐시(수정자 → (원본 → 수정본)). Fabric 이면 null 이고 {@link #modifiers} 도 false. */
        private static Map<?, ?> transforms;
        private static boolean modifiers;
        private static int low = Integer.MAX_VALUE;

        static boolean releasable() {
            if (!tried) {
                tried = true;
                try {
                    current = RenderSystem.class.getDeclaredField("currentPipelineCache");
                    fallback = RenderSystem.class.getDeclaredField("fallbackPipelineCache");
                    map = PipelineCache.class.getDeclaredField("cache");
                    current.setAccessible(true);
                    fallback.setAccessible(true);
                    map.setAccessible(true);
                    ok = Map.class.isAssignableFrom(map.getType());
                } catch (ReflectiveOperationException | RuntimeException e) {
                    ok = false;
                }
                if (!ok) LOGGER.warn("[better-uiux] cannot read the game's pipeline cache; shader variants are capped instead of recycled");
                findTransforms();
                if (ok && modifiers && transforms == null) {
                    ok = false;                             // 수정본은 이름을 마음대로 지을 수 있어 변환 캐시 없이는 찾지 못한다: 쌓이지 않게 처음부터 멈춘다
                    LOGGER.warn("[better-uiux] cannot read the pipeline modifier cache; shader variants are capped instead of recycled");
                }
            }
            return ok;
        }

        /** NeoForge 는 그리기 전에 수정자로 파이프라인을 바꾸고 원본 → 수정본을 따로 기억한다. 읽을 수 있으면 지울 때 거기서 수정본을 찾아 함께 뺀다. */
        private static void findTransforms() {
            Field stack;
            try {
                stack = RenderSystem.class.getDeclaredField("PIPELINE_MODIFIERS");
            } catch (NoSuchFieldException | RuntimeException e) {
                return;                                     // 수정자가 없는 로더(Fabric)
            }
            modifiers = true;
            try {
                stack.setAccessible(true);
                Object s = stack.get(null);
                Field f = s.getClass().getDeclaredField("modifierTransformCache");
                f.setAccessible(true);
                if (f.get(s) instanceof Map<?, ?> m) transforms = m;
            } catch (ReflectiveOperationException | RuntimeException e) {
                transforms = null;
            }
        }

        /** {@code k} 가 {@code p} 이거나 {@code p} 에서 나온 수정본(같은 위치 또는 {@code <위치>/...})인가. */
        private static boolean derives(Object k, RenderPipeline p) {
            if (k == p) return true;
            if (!(k instanceof RenderPipeline r)) return false;
            Identifier a = r.getLocation(), b = p.getLocation();
            if (a == null || b == null || !a.getNamespace().equals(b.getNamespace())) return false;
            String path = a.getPath();
            return path.equals(b.getPath()) || path.startsWith(b.getPath() + "/");
        }

        /** 이 모드의 파이프라인인가(위치의 이름공간). */
        private static boolean ours(Object k) {
            return k instanceof RenderPipeline r && r.getLocation() != null && NAMESPACE.equals(r.getLocation().getNamespace());
        }

        /**
         * NeoForge 수정자 변환 캐시에서 {@code p} 와 그 수정본(수정본의 수정본까지)을 빼고, 빼낸 수정본을 {@code found} 에 더한다.
         * 수정본의 이름은 수정자가 정하므로 이름이 아니라 이 캐시로 찾는다.
         */
        private static void dropTransforms(RenderPipeline p, Set<Object> found) {
            if (transforms == null) return;
            boolean grew = true;
            while (grew) {
                grew = false;
                for (Object inner : transforms.values()) {
                    if (!(inner instanceof Map<?, ?> m)) continue;
                    for (Iterator<? extends Map.Entry<?, ?>> it = m.entrySet().iterator(); it.hasNext(); ) {
                        Map.Entry<?, ?> en = it.next();
                        if (!found.contains(en.getKey()) && !derives(en.getKey(), p)) continue;
                        if (en.getValue() != null) grew |= found.add(en.getValue());
                        it.remove();
                    }
                }
            }
        }

        /** {@code p} 와 그 수정본을 게임 캐시에서 빼서 닫는다. 닫은 수. */
        static int release(RenderPipeline p) {
            if (!releasable()) return 0;
            int count = 0, own = 0;
            try {
                Set<Object> found = Collections.newSetFromMap(new IdentityHashMap<>());
                found.add(p);
                dropTransforms(p, found);
                Object seen = null;
                for (Field f : new Field[] {current, fallback}) {
                    Object pc = f.get(null);
                    if (pc == null || pc == seen) continue;
                    seen = pc;
                    Map<?, ?> m = (Map<?, ?>) map.get(pc);
                    for (Iterator<? extends Map.Entry<?, ?>> it = m.entrySet().iterator(); it.hasNext(); ) {
                        Map.Entry<?, ?> en = it.next();
                        if (!found.contains(en.getKey()) && !derives(en.getKey(), p)) {
                            if (ours(en.getKey())) own++;
                            continue;
                        }
                        Object compiled = en.getValue();
                        it.remove();
                        if (compiled instanceof CompiledRenderPipeline c && !c.isClosed()) {
                            c.close();
                            count++;
                        }
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                ok = false;
                LOGGER.warn("[better-uiux] could not release a shader variant; shader variants are capped from now on", e);
                return count;
            }
            if (leaking(own)) {
                ok = false;                                 // 지운 것이 우리 이름으로 계속 남아 게임 캐시의 우리 파이프라인이 계속 늘어난다
                LOGGER.warn("[better-uiux] the game's pipeline cache keeps growing with this mod's pipelines ({} > {}); shader variants are capped from now on", own, low);
            }
            return count;
        }

        /** 지운 뒤 게임 캐시에 남은 이 모드의 파이프라인 수 {@code own} 이 가장 적었을 때보다 {@link #LEAK_MARGIN} 개 넘게 많은가. */
        private static boolean leaking(int own) {
            low = Math.min(low, own);
            return own - low > LEAK_MARGIN;
        }

        /** 게임 캐시에 지금 컴파일되어 있는 이 모드의 파이프라인 수(위치가 {@code better_uiux:<prefix>...}, 수정본 포함). 읽지 못하면 -1(GameTest 용). */
        static int count(String prefix) {
            if (!releasable()) return -1;
            int n = 0;
            try {
                Object seen = null;
                for (Field f : new Field[] {current, fallback}) {
                    Object pc = f.get(null);
                    if (pc == null || pc == seen) continue;
                    seen = pc;
                    for (Object k : ((Map<?, ?>) map.get(pc)).keySet()) {
                        if (ours(k) && ((RenderPipeline) k).getLocation().getPath().startsWith(prefix)) n++;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                return -1;
            }
            return n;
        }
    }
}
