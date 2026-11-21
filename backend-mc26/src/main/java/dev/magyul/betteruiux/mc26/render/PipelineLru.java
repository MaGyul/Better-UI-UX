package dev.magyul.betteruiux.mc26.render;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 셰이더 정의로 만든 렌더 파이프라인의 캐시(키 = 정의 값 조합). 오래 안 쓴 것부터 지워 {@code keep} 개를 넘지 않게 한다.
 * <ul>
 *   <li>지우기는 프레임 끝({@link RenderFrames#endFrame()})에만, 지난 프레임에 쓰지 않은 것만 한다: 프레임 중간에 지우면 모아 둔 그리기 명령이 닫힌 파이프라인을 쓴다.
 *       한 프레임이 정말로 {@code keep} 개보다 많이 쓰면 그만큼은 둔다({@code hard} 개까지).</li>
 *   <li>지울 때 게임의 파이프라인 캐시({@code RenderSystem} 의 현재·대체 {@link PipelineCache})에서 컴파일된 것도 빼서 닫는다. 게임이 빼는 방법을 주지 않아
 *       비공개 필드를 이름으로 읽는다(26.x 는 난독화가 없다). 읽지 못하면 지우지 않고 예전처럼 {@code keep} 개에서 멈춘다(컴파일된 것이 쌓이지 않게).</li>
 *   <li>새 파이프라인은 처음 그릴 때 렌더 스레드에서 컴파일된다. 한 프레임에 {@code perFrame} 개까지만 만들어 애니메이션이 한 프레임을 오래 멈추지 않게 하고,
 *       넘으면 null(그 프레임만 근사로 그리고 다음 프레임에 만든다).</li>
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
    private int createdThisFrame;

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

    /** 지금 새로 만들어도 되는가(이번 프레임 몫과 전체 상한). */
    boolean canCreate() {
        return createdThisFrame < perFrame && cache.size() < (Compiled.releasable() ? hard : keep);
    }

    void put(String key, RenderPipeline p) {
        cache.put(key, new Entry(p, RenderFrames.current()));
        createdThisFrame++;
    }

    /** 지금 들고 있는 수(테스트·진단용). */
    int size() { return cache.size(); }

    /** 프레임 {@code ended} 를 다 그렸다: 그 프레임에 쓰지 않은 것을 오래된 것부터 {@code keep} 개가 될 때까지 지운다. */
    void endFrame(long ended) {
        createdThisFrame = 0;
        if (cache.size() <= keep || !Compiled.releasable()) return;
        Iterator<Entry> it = cache.values().iterator();
        while (cache.size() > keep && it.hasNext()) {
            Entry e = it.next();
            if (e.lastFrame >= ended) break;                // 접근 순서라 뒤의 것은 모두 더 최근에 썼다
            it.remove();
            Compiled.release(e.pipeline);
        }
    }

    /** 게임의 파이프라인 캐시에서 컴파일된 파이프라인을 빼서 닫는다. */
    static final class Compiled {
        private Compiled() {}

        private static Field current, fallback, map;
        private static boolean tried, ok;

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
            }
            return ok;
        }

        static void release(RenderPipeline p) {
            if (!releasable()) return;
            try {
                for (Field f : new Field[] {current, fallback}) {
                    Object pc = f.get(null);
                    if (pc == null) continue;
                    Object compiled = ((Map<?, ?>) map.get(pc)).remove(p);
                    if (compiled instanceof CompiledRenderPipeline c && !c.isClosed()) c.close();
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                ok = false;
                LOGGER.warn("[better-uiux] could not release a shader variant; shader variants are capped from now on", e);
            }
        }
    }
}
