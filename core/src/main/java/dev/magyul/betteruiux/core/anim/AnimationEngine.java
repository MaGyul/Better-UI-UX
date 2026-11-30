package dev.magyul.betteruiux.core.anim;

import dev.magyul.betteruiux.core.layout.StyleMap;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 문서 하나의 애니메이션 상태. 그릴 때마다 {@link #apply}가 "스타일시트가 정한 목표 스타일"에
 * ① 전환(transition) ② {@code @keyframes} 애니메이션 ③ Java API 로 시작한 명령형 애니메이션을 차례로 덧입힌 스타일을 돌려준다.
 * 상태는 노드 단위로 보관하므로 재레이아웃/스타일 재계산 후에도 진행 중인 애니메이션이 이어진다.
 */
public final class AnimationEngine {
    /** 전환 한 건의 진행 상태. */
    private static final class Transition {
        String target;          // 마지막으로 본 목표값
        String from, to;
        long start;             // 지연 포함 시작 시각
        TransitionSpec spec;

        String valueAt(long now) {
            if (spec == null || from == null || to == null) return target;
            double elapsed = now - start;
            if (elapsed <= 0) return from;
            if (elapsed >= spec.durationMs()) return to;
            return Interpolator.lerp(from, to, spec.easing().apply(elapsed / spec.durationMs()));
        }
    }

    /** 노드의 {@code animation} 진행 상태. */
    private static final class KeyframeRun {
        String signature;       // animation 속성 값이 바뀌면 처음부터 다시 시작
        long start;
        long pausedAt = -1;     // animation-play-state: paused 가 시작된 시각(아니면 -1)
    }

    /** Java API 로 시작한 애니메이션. */
    public static final class Imperative {
        final UiNode node;
        final Map<String, String> from, to;
        final double durationMs, delayMs;
        final Easing easing;
        final Runnable onFinish;
        final java.util.function.BiConsumer<String, String> commit;
        long start;
        boolean cancelled, finished;

        Imperative(UiNode node, Map<String, String> from, Map<String, String> to, double durationMs, double delayMs,
                   Easing easing, Runnable onFinish, java.util.function.BiConsumer<String, String> commit) {
            this.node = node;
            this.from = from;
            this.to = to;
            this.durationMs = durationMs;
            this.delayMs = delayMs;
            this.easing = easing;
            this.onFinish = onFinish;
            this.commit = commit;
        }

        public void cancel() { cancelled = true; }

        public boolean isRunning() { return !cancelled && !finished; }
    }

    private final Function<String, Keyframes> keyframeLookup;
    private final Map<UiNode, Map<String, Transition>> transitions = new IdentityHashMap<>();
    private final Map<UiNode, KeyframeRun> runs = new IdentityHashMap<>();
    private final List<Imperative> imperatives = new ArrayList<>();
    private final Map<String, List<TransitionSpec>> transitionCache = new HashMap<>();
    private final Map<String, List<AnimationSpec>> animationCache = new HashMap<>();

    public AnimationEngine(Function<String, Keyframes> keyframeLookup) { this.keyframeLookup = keyframeLookup; }

    /** 등록 변수({@code @property})로 속성을 다시 푸는 함수({@link dev.magyul.betteruiux.core.style.StyleResolver#reexpand}). */
    public interface Reexpander {
        StyleMap reexpand(StyleMap customs, Map<String, String> templates, java.util.Collection<String> keys, Set<String> live);
    }

    private Map<String, dev.magyul.betteruiux.core.style.CustomProperty> registered = Map.of();
    private Reexpander reexpander;
    /** 기본 속성 묶음 + 등록 변수 이름(묶음마다 한 번 만든다). */
    private final Map<Set<String>, Set<String>> withCustoms = new IdentityHashMap<>();
    /** 이번 프레임에 등록 변수가 움직이는 노드: 이름 → {해석 때 값, 지금 값}. 자식이 물려받는 변수도 그리는 순서(부모 → 자식)로 넘긴다. */
    private final Map<UiNode, Map<String, String[]>> liveCustoms = new IdentityHashMap<>();

    /**
     * {@code @property} 로 등록한 변수를 움직이게 한다(F10c). 등록한 변수가 없으면 지금까지와 같은 길(비용 없음).
     */
    public void setCustomProperties(Map<String, dev.magyul.betteruiux.core.style.CustomProperty> registered, Reexpander reexpander) {
        this.registered = registered == null ? Map.of() : registered;
        this.reexpander = reexpander;
        withCustoms.clear();
    }

    private Set<String> props(Set<String> base) {
        if (registered.isEmpty()) return base;
        return withCustoms.computeIfAbsent(base, b -> {
            Set<String> s = new java.util.HashSet<>(b);
            s.addAll(registered.keySet());
            return java.util.Collections.unmodifiableSet(s);
        });
    }

    /** CSS 시간 값({@code 200ms}, {@code 0.2s}) → 밀리초. 시간 값이 아니거나 음수면 -1. */
    public static double parseTime(String value) {
        if (value == null) return -1;
        String t = value.trim();
        if (!Timing.isTime(t)) return -1;
        double ms = Timing.millis(t);
        return ms >= 0 && Double.isFinite(ms) ? ms : -1;
    }

    /** 진행 중인 애니메이션/전환이 하나라도 있는지(가장 최근 {@link #apply} 기준이 아니라 현재 등록 상태). */
    public boolean hasActiveImperative() { return !imperatives.isEmpty(); }

    /** 명령형 애니메이션을 등록한다. {@code from} 에 없는 속성은 {@code currentValue} 에서 읽는다. */
    public Imperative start(UiNode node, Map<String, String> from, Map<String, String> to,
                            double durationMs, double delayMs, Easing easing, long now,
                            Function<String, String> currentValue, Runnable onFinish,
                            java.util.function.BiConsumer<String, String> commit) {
        Map<String, String> resolvedFrom = new HashMap<>();
        for (String prop : to.keySet()) {
            String f = from.get(prop);
            if (f == null) f = currentValue.apply(prop);
            if (f == null) f = Interpolator.DEFAULTS.get(prop);
            resolvedFrom.put(prop, f == null ? to.get(prop) : f);
        }
        Imperative a = new Imperative(node, resolvedFrom, new HashMap<>(to), durationMs, delayMs, easing, onFinish, commit);
        a.start = now;
        imperatives.removeIf(old -> {
            if (old.node == node && old.to.keySet().stream().anyMatch(to::containsKey)) {
                old.cancelled = true;   // 같은 속성을 움직이는 이전 애니메이션은 대체된다
                return true;
            }
            return false;
        });
        imperatives.add(a);
        return a;
    }

    /** 지금 명령형 애니메이션이 걸려 있는 노드들(그리기에서 이 노드의 가지를 화면 밖 판정으로 건너뛰지 않게 하려고). */
    public void forEachImperativeNode(java.util.function.Consumer<UiNode> out) {
        for (Imperative a : imperatives) if (!a.cancelled) out.accept(a.node);
    }

    /**
     * 그리기 패스가 방문하지 않은 노드(화면 밖이라 건너뛴 가지)의 명령형 애니메이션 중 끝난 것을 확정한다(끝 상태 반영 + 콜백).
     * 방문한 노드는 {@link #apply} 가 이미 끝냈으므로 그리기 뒤에 부른다.
     */
    public void finishDue(long now) {
        if (imperatives.isEmpty()) return;
        List<Imperative> done = null;
        for (Iterator<Imperative> it = imperatives.iterator(); it.hasNext();) {
            Imperative a = it.next();
            if (a.cancelled) {
                it.remove();
                continue;
            }
            double elapsed = now - a.start - a.delayMs;
            if (elapsed <= 0 || (a.durationMs > 0 && elapsed < a.durationMs)) continue;
            a.finished = true;
            if (done == null) done = new ArrayList<>();
            done.add(a);
            it.remove();
        }
        if (done == null) return;
        for (Imperative a : done) {
            a.to.forEach(a.commit);
            if (a.onFinish != null) a.onFinish.run();
        }
    }

    private boolean layoutAnimating;
    /** 이번 레이아웃 패스에서 {@link #applyLayout} 에 들어온 노드들. */
    private final Set<UiNode> seenInLayout = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    /** 레이아웃 패스를 시작한다(움직이는 레이아웃 속성이 있는지 다시 모은다). */
    public void beginLayoutPass() {
        layoutAnimating = false;
        seenInLayout.clear();
    }

    /**
     * 전체 레이아웃 패스(모든 상자의 스타일을 해석한 패스)를 끝낸다. 그 패스에서 보지 못한 노드의 전환·애니메이션 상태를 버린다
     * ({@code <for>} 다시 펼치기·{@code innerHTML} 로 지운 노드, 레이아웃마다 새로 만드는 {@code ::before}/{@code ::after} 상자).
     */
    public void endLayoutPass() {
        transitions.keySet().retainAll(seenInLayout);
        runs.keySet().retainAll(seenInLayout);
        liveCustoms.keySet().retainAll(seenInLayout);
        seenInLayout.clear();
    }

    /** 전환·애니메이션 상태를 가진 노드 수(테스트용). */
    public int trackedNodes() {
        Set<UiNode> all = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        all.addAll(transitions.keySet());
        all.addAll(runs.keySet());
        return all.size();
    }

    /**
     * 문서를 처음 그리는 프레임에 부른다: 그 전에 시작한 {@code @keyframes} 와 명령형 애니메이션(화면 init 의 레이아웃, 스크립트 onInit)의 시계를
     * 이 프레임에서 시작한 것으로 맞춘다. 화면을 여는 비용(문서 읽기·레이아웃·첫 그리기의 텍스처 올리기, 십수 ms)이 애니메이션 시간을 먹어
     * 열림 애니메이션이 처음 몇 프레임을 건너뛰고 끊겨 보였다. 이제 그 비용은 화면이 보이기 전에 끝나고 애니메이션은 0 부터 매끄럽게 돈다.
     */
    public void anchorToFirstFrame(long now) {
        for (KeyframeRun run : runs.values()) {
            if (run.start < now) run.start = now;
            if (run.pausedAt >= 0 && run.pausedAt < now) run.pausedAt = now;
        }
        for (Imperative a : imperatives) if (a.start < now) a.start = now;
    }

    /**
     * 지금 진행 중인(아직 끝나지 않은) 유한한 전환·{@code @keyframes}·명령형 애니메이션 중 가장 늦게 끝나는 시각. 없으면 {@link Long#MIN_VALUE}.
     * 무한 반복과 멈춘({@code paused}) 애니메이션은 끝나지 않으므로 세지 않는다. 화면 닫힘 애니메이션이 언제 닫을지 정할 때 쓴다.
     */
    public long latestEnd(long now) {
        long end = Long.MIN_VALUE;
        for (Map<String, Transition> states : transitions.values()) {
            for (Transition t : states.values()) {
                if (t.spec == null || t.from == null) continue;
                long e = t.start + (long) Math.ceil(t.spec.durationMs());
                if (e > now) end = Math.max(end, e);
            }
        }
        for (KeyframeRun run : runs.values()) {
            if (run.pausedAt >= 0) continue;
            List<AnimationSpec> specs = animationCache.get(run.signature);
            if (specs == null) continue;
            for (AnimationSpec s : specs) {
                if (!Double.isFinite(s.iterations()) || keyframeLookup.apply(s.name()) == null) continue;
                long e = run.start + (long) Math.ceil(s.delayMs() + s.durationMs() * s.iterations());
                if (e > now) end = Math.max(end, e);
            }
        }
        for (Imperative a : imperatives) {
            if (a.cancelled || a.finished) continue;
            long e = a.start + (long) Math.ceil(a.delayMs + a.durationMs);
            if (e > now) end = Math.max(end, e);
        }
        return end;
    }

    /** 마지막 레이아웃 패스에서 레이아웃 속성이 아직 움직이는 중이었는지 → 다음 프레임에도 다시 배치해야 한다. */
    public boolean layoutActive() { return layoutAnimating; }

    /** 그리기 속성({@link Interpolator#ANIMATABLE})에 전환·애니메이션을 덧입힌다. @return 덧입혀지지 않았으면 {@code target} 그대로, 아니면 복사본. */
    public StyleMap apply(UiNode node, StyleMap target, long now) {
        return run(node, target, now, Interpolator.ANIMATABLE, false);
    }

    /** 레이아웃 속성({@link Interpolator#LAYOUT})에 전환·애니메이션을 덧입힌다(레이아웃 패스에서 호출). */
    public StyleMap applyLayout(UiNode node, StyleMap target, long now) {
        seenInLayout.add(node);
        return run(node, target, now, Interpolator.LAYOUT, true);
    }

    private StyleMap run(UiNode node, StyleMap target, long now, Set<String> props, boolean layoutPass) {
        StyleMap out = target;
        Set<String> all = props(props);
        out = applyTransitions(node, target, out, now, all, layoutPass);
        out = applyKeyframes(node, target, out, now, all, layoutPass);
        out = applyImperatives(node, out, now, all, layoutPass);
        if (!registered.isEmpty()) out = applyCustoms(node, target, out, layoutPass);
        return out;
    }

    // ---- ④ 등록 변수(@property) ----

    /**
     * 등록 변수가 해석 때 값과 다르면(전환·키프레임으로 움직이거나, 상태 규칙이 바꿨거나, 부모에게서 움직이는 값을 물려받음) 그 변수를 쓰는 속성을
     * 다시 푼다. 그리기 패스는 레이아웃이 아닌 속성을, 레이아웃 패스는 레이아웃 속성을 바꾼다(그러면 다음 프레임에도 다시 배치한다).
     */
    private StyleMap applyCustoms(UiNode node, StyleMap target, StyleMap out, boolean layoutPass) {
        Map<String, String> base = target.templateVars();
        Map<String, String[]> live = null;
        for (String name : registered.keySet()) {
            String now = out.get(name);
            if (now != null && !now.equals(base.get(name))) {
                if (live == null) live = new HashMap<>();
                live.put(name, new String[] {base.get(name), now});
            }
        }
        UiNode parent = node.parent();
        Map<String, String[]> fromParent = parent == null ? null : liveCustoms.get(parent);
        if (fromParent != null) {
            for (Map.Entry<String, String[]> e : fromParent.entrySet()) {
                dev.magyul.betteruiux.core.style.CustomProperty def = registered.get(e.getKey());
                if (def == null || !def.inherits() || live != null && live.containsKey(e.getKey())) continue;
                String mine = base.get(e.getKey());
                if (mine == null || !mine.equals(e.getValue()[0])) continue;            // 자기 값을 따로 정했다: 물려받지 않는다
                if (out == target) out = target.copy();
                out.put(e.getKey(), e.getValue()[1]);
                if (live == null) live = new HashMap<>();
                live.put(e.getKey(), new String[] {mine, e.getValue()[1]});
            }
        }
        if (live == null) {
            liveCustoms.remove(node);
            return out;
        }
        liveCustoms.put(node, live);
        Map<String, String> templates = target.templates();
        if (templates.isEmpty() || reexpander == null) return out;
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, String> e : templates.entrySet()) {
            for (String name : live.keySet()) {
                if (e.getValue().contains(name) || e.getKey().startsWith("--")) {
                    keys.add(e.getKey());
                    break;
                }
            }
        }
        if (keys.isEmpty()) return out;
        StyleMap again = reexpander.reexpand(out, templates, keys, live.keySet());
        for (Map.Entry<String, String> e : again.entries().entrySet()) {
            String k = e.getKey();
            boolean layoutKey = Interpolator.LAYOUT.contains(k);
            if (!k.startsWith("--") && layoutKey != layoutPass) continue;
            if (e.getValue().equals(out.get(k))) continue;
            if (out == target) out = target.copy();
            out.put(k, e.getValue());
            if (layoutPass && layoutKey) layoutAnimating = true;
        }
        return out;
    }

    // ---- ① 전환 ----

    private StyleMap applyTransitions(UiNode node, StyleMap target, StyleMap out, long now, Set<String> props, boolean layoutPass) {
        String spec = target.get("transition");
        if (spec == null) {
            transitions.remove(node);
            return out;
        }
        List<TransitionSpec> specs = transitionCache.computeIfAbsent(spec, TransitionSpec::parse);
        if (specs.isEmpty()) return out;
        Map<String, Transition> states = transitions.computeIfAbsent(node, n -> new HashMap<>());
        for (String prop : props) {
            TransitionSpec ts = null;
            for (TransitionSpec s : specs) if (s.covers(prop)) ts = s;   // 뒤에 오는 항목이 우선
            if (ts == null) continue;
            String tv = target.get(prop) != null ? target.get(prop) : Interpolator.DEFAULTS.get(prop);
            if (tv == null) continue;
            Transition t = states.get(prop);
            if (t == null) {
                t = new Transition();
                t.target = tv;
                states.put(prop, t);
                continue;
            }
            if (!tv.equals(t.target)) {
                String current = t.valueAt(now);
                t.from = current;
                t.to = tv;
                t.target = tv;
                t.spec = ts;
                t.start = now + (long) ts.delayMs();
            }
            String shown = t.valueAt(now);
            if (!shown.equals(tv)) {
                if (out == target) out = target.copy();
                out.put(prop, shown);
                if (layoutPass) layoutAnimating = true;
            }
        }
        return out;
    }

    // ---- ② @keyframes ----

    private StyleMap applyKeyframes(UiNode node, StyleMap target, StyleMap out, long now, Set<String> props, boolean layoutPass) {
        String value = target.get("animation");
        List<AnimationSpec> specs = value == null ? List.of() : animationCache.computeIfAbsent(value, v -> {   // 쉼표로 여러 개: animation: a 1s, b 2s
            List<AnimationSpec> list = new ArrayList<>();
            for (String part : dev.magyul.betteruiux.core.style.Selector.splitList(v)) {
                AnimationSpec s = AnimationSpec.parse(part);
                if (s != null) list.add(s);
            }
            return list;
        });
        if (specs.isEmpty()) {
            runs.remove(node);
            return out;
        }
        KeyframeRun run = runs.get(node);
        if (run == null || !value.equals(run.signature)) {
            run = new KeyframeRun();
            run.signature = value;
            run.start = now;
            runs.put(node, run);
        }
        // animation-play-state: paused 인 동안은 시간이 흐르지 않은 것처럼 멈춘다(풀면 멈춘 자리에서 이어서).
        boolean paused = target.get("animation-play-state", "running").toLowerCase().contains("paused") || value.toLowerCase().contains("paused");
        if (paused) {
            if (run.pausedAt < 0) run.pausedAt = now;
        } else if (run.pausedAt >= 0) {
            run.start += now - run.pausedAt;
            run.pausedAt = -1;
        }
        long at = paused ? run.pausedAt : now;
        for (AnimationSpec spec : specs) {                                   // 뒤의 애니메이션이 같은 속성을 덮어쓴다
            Keyframes kf = keyframeLookup.apply(spec.name());
            if (kf == null) continue;
            // 다음 프레임에도 다시 배치할지: 아직 끝나지 않은 동안만(forwards 로 끝 값을 유지하는 동안 매 프레임 배치하지 않는다).
            // 지연 중이라 값이 없어도 레이아웃 속성을 움직일 애니메이션이면 시작할 때를 놓치지 않게 다시 배치한다.
            boolean moving = layoutPass && !paused && !spec.isFinishedAt(at - run.start);
            double p = spec.progressAt(at - run.start);
            if (p < 0) {
                if (moving && touches(kf, props)) layoutAnimating = true;
                continue;
            }
            Map<String, String> values = kf.evaluate(target, p, spec.easing(), props);
            if (values.isEmpty()) continue;
            if (out == target) out = target.copy();
            out.entries().putAll(values);
            if (moving) layoutAnimating = true;
        }
        return out;
    }

    /** {@code kf} 의 정지점 중 {@code props} 의 속성을 정한 것이 있는지. */
    private static boolean touches(Keyframes kf, Set<String> props) {
        for (Keyframes.Stop s : kf.stops()) {
            for (String k : s.props().keySet()) if (props.contains(k)) return true;
        }
        return false;
    }

    // ---- ③ 명령형 ----

    private StyleMap applyImperatives(UiNode node, StyleMap out, long now, Set<String> props, boolean layoutPass) {
        if (imperatives.isEmpty()) return out;
        StyleMap result = out;
        List<Imperative> done = null;
        for (Iterator<Imperative> it = imperatives.iterator(); it.hasNext();) {
            Imperative a = it.next();
            if (a.cancelled) {
                it.remove();
                continue;
            }
            if (a.node != node) continue;
            double elapsed = now - a.start - a.delayMs;
            double p = elapsed <= 0 ? 0 : a.durationMs <= 0 ? 1 : Math.min(1, elapsed / a.durationMs);
            for (Map.Entry<String, String> e : a.to.entrySet()) {
                if (!props.contains(e.getKey())) continue;
                if (result == out) result = out.copy();
                result.put(e.getKey(), Interpolator.lerp(a.from.get(e.getKey()), e.getValue(), a.easing.apply(p)));
                if (layoutPass && p < 1) layoutAnimating = true;
            }
            if (layoutPass) continue;                        // 끝내기(확정·콜백)는 매 프레임 도는 그리기 패스에서만
            if (p >= 1) {
                a.finished = true;
                if (done == null) done = new ArrayList<>();
                done.add(a);
                it.remove();
            }
        }
        if (done != null) {
            for (Imperative a : done) {
                // 끝 상태를 인라인 스타일에 확정해 애니메이션이 끝난 뒤에도 유지되게 한다.
                a.to.forEach(a.commit);
                if (a.onFinish != null) a.onFinish.run();
            }
        }
        return result;
    }
}
