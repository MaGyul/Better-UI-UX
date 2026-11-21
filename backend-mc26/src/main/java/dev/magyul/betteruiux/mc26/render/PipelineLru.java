package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;

/**
 * 셰이더 정의로 만든 렌더 파이프라인의 캐시(키 = 정의 값 조합). 오래 안 쓴 것부터 지워 {@code keep} 개를 넘지 않게 한다.
 * <ul>
 *   <li>지우기는 프레임 끝({@link RenderFrames#endFrame()})에만, 지난 프레임에 쓰지 않은 것만 한다: 프레임 중간에 지우면 모아 둔 그리기 명령이 닫힌 파이프라인을 쓴다.
 *       한 프레임이 정말로 {@code keep} 개보다 많이 쓰면 그만큼은 둔다({@code hard} 개까지).</li>
 *   <li>지울 때 게임의 파이프라인 캐시({@code RenderSystem} 의 현재·대체 {@link PipelineCache})에서 컴파일된 것도 빼서 닫는다. 게임이 빼는 방법을 주지 않아
 *       비공개 필드를 이름으로 읽는다(26.x 는 난독화가 없다). 읽지 못하면 지우지 않고 예전처럼 {@code keep} 개에서 멈춘다(컴파일된 것이 쌓이지 않게).
 *       NeoForge 의 파이프라인 수정자가 바꾼 파이프라인({@code <위치>/transform/...})도 함께 뺀다.</li>
 *   <li>새 파이프라인은 처음 그릴 때 렌더 스레드에서 컴파일된다. 캐시가 {@code keep} 개보다 적으면 제한 없이 만들고(예전처럼 처음 보는 화면을 바로 정확히 그린다),
 *       찬 뒤(지우며 바꿔 쓸 때)에만 한 프레임에 {@code perFrame} 개까지 만들어 애니메이션이 한 프레임을 오래 멈추지 않게 한다. 넘으면 null(그 프레임만 근사).</li>
 * </ul>
 */
final class PipelineLru {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("better-uiux");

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

    /** 지금 새로 만들어도 되는가: 전체 상한 안이고, {@code keep} 개보다 적거나 이번 프레임 몫이 남았다. 안 되면 거절 수를 센다. */
    boolean canCreate() {
        boolean ok = cache.size() < (Compiled.releasable() ? hard : keep) && (cache.size() < keep || createdThisFrame < perFrame);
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
            closed += Compiled.release(e.pipeline);
        }
    }

    /** 게임의 파이프라인 캐시에서 컴파일된 파이프라인을 빼서 닫는다. */
    static final class Compiled {
        private Compiled() {}

        /** 게임 캐시가 가장 작았을 때보다 이만큼 넘게 커지면 지운 것을 찾지 못하는 것으로 보고 재활용을 멈춘다(예: 이름을 마음대로 바꾸는 수정자). */
        private static final int LEAK_MARGIN = 1024;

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
            }
            return ok;
        }

        /** NeoForge 는 그리기 전에 수정자로 파이프라인을 바꾸고 원본 → 수정본을 따로 기억한다. 읽을 수 있으면 지울 때 거기서도 뺀다. */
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
                transforms = null;                          // 수정자가 우리 것을 바꾼 것이 보이면 그때 재활용을 멈춘다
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

        /** {@code p} 와 그 수정본을 게임 캐시에서 빼서 닫는다. 닫은 수. */
        static int release(RenderPipeline p) {
            if (!releasable()) return 0;
            int count = 0, total = 0;
            boolean modified = false;
            try {
                Object seen = null;
                for (Field f : new Field[] {current, fallback}) {
                    Object pc = f.get(null);
                    if (pc == null || pc == seen) continue;
                    seen = pc;
                    Map<?, ?> m = (Map<?, ?>) map.get(pc);
                    for (Iterator<? extends Map.Entry<?, ?>> it = m.entrySet().iterator(); it.hasNext(); ) {
                        Map.Entry<?, ?> en = it.next();
                        if (!derives(en.getKey(), p)) continue;
                        modified |= en.getKey() != p;
                        Object compiled = en.getValue();
                        it.remove();
                        if (compiled instanceof CompiledRenderPipeline c && !c.isClosed()) {
                            c.close();
                            count++;
                        }
                    }
                    total += m.size();
                }
                if (transforms != null) {
                    for (Object inner : transforms.values()) {
                        if (inner instanceof Map<?, ?> m) m.keySet().removeIf(k -> derives(k, p));
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                ok = false;
                LOGGER.warn("[better-uiux] could not release a shader variant; shader variants are capped from now on", e);
                return count;
            }
            if (modified && modifiers && transforms == null) {
                ok = false;                                 // 수정본은 뺐지만 수정자가 기억한 원본 → 수정본은 뺄 수 없다: 쌓이지 않게 멈춘다
                LOGGER.warn("[better-uiux] cannot read the pipeline modifier cache; shader variants are capped from now on");
            }
            low = Math.min(low, total);
            if (total - low > LEAK_MARGIN) {
                ok = false;                                 // 지운 것이 다른 이름으로 남아 게임 캐시가 계속 자란다
                LOGGER.warn("[better-uiux] the game's pipeline cache keeps growing ({} > {}); shader variants are capped from now on", total, low);
            }
            return count;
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
                        if (k instanceof RenderPipeline r && r.getLocation() != null && "better_uiux".equals(r.getLocation().getNamespace())
                                && r.getLocation().getPath().startsWith(prefix)) n++;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                return -1;
            }
            return n;
        }
    }
}
