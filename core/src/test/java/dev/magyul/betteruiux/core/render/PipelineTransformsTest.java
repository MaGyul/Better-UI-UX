package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** NeoForge 수정자 변환 캐시에서 지울 수정본 찾기(code-issues 8.4-4, 8.4-8, F5h final review). */
class PipelineTransformsTest {
    /** 같은 객체로만 비교하는 가짜 파이프라인(게임의 RenderPipeline 처럼). */
    private static final class Pipe {
        final String loc;

        Pipe(String loc) { this.loc = loc; }

        @Override public String toString() { return loc; }
    }

    private static final PipelineTransforms T = new PipelineTransforms("better_uiux", k -> k instanceof Pipe p ? p.loc : null);

    private static Pipe ours(String path) { return new Pipe("better_uiux:" + path); }

    /** 수정자 {@code mod} 가 {@code in} 에 적용한 수정본(NeoForge 가 주는 이름). */
    private static Pipe copy(Pipe in, String mod) { return new Pipe(in.loc + "/transform/" + mod.replace(":", "/")); }

    /** 수정자 하나의 변환 캐시(원본 → 결과, 같은 객체 비교). */
    @SafeVarargs
    private static Map<Object, Object> xform(Map.Entry<Pipe, Pipe>... es) {
        Map<Object, Object> m = new IdentityHashMap<>();
        for (Map.Entry<Pipe, Pipe> e : es) m.put(e.getKey(), e.getValue());
        return m;
    }

    private static Map<Object, Map<Object, Object>> stack(List<Map<Object, Object>> maps) {
        Map<Object, Map<Object, Object>> s = new LinkedHashMap<>();
        for (int i = 0; i < maps.size(); i++) s.put("mod" + i, maps.get(i));
        return s;
    }

    private static Set<Object> ids(Object... ps) {
        Set<Object> s = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        s.addAll(List.of(ps));
        return s;
    }

    @Test
    void chainedCopiesAreFollowedByIdentityAndDropped() {
        // 수정자 두 개를 쌓아 그리면 A -mod0-> B, B -mod1-> C 로 이어진다(NeoForge PipelineModifierStack.apply).
        // 여기의 B 는 이름으로도 A 에서 나와 맞는다. 이름으로 맞지 않고 같은 객체로만 따라가는 경우는 아래 copyWithCustomName... 이 본다(code-issues 8.12-15)
        Pipe a = ours("round_1"), b = copy(a, "x:m0"), c = copy(b, "y:m1");
        Pipe other = ours("round_2"), otherCopy = copy(other, "x:m0");
        Map<Object, Object> m0 = xform(Map.entry(a, b), Map.entry(other, otherCopy));
        Map<Object, Object> m1 = xform(Map.entry(b, c));
        Set<Object> found = T.drop(stack(List.of(m0, m1)).values(), a);
        assertEquals(ids(a, b, c), found);
        assertFalse(m0.containsKey(a));
        assertFalse(m1.containsKey(b));
        assertSame(otherCopy, m0.get(other), "다른 변형의 수정본은 그대로");
    }

    @Test
    void copyWithCustomNameInOurNamespaceIsFollowed() {
        // 수정자가 받은 이름을 쓰지 않아도 이 모드의 이름공간이면 새 수정본으로 본다
        Pipe a = ours("filter_3"), b = ours("custom_copy"), c = copy(b, "y:m1");
        Map<Object, Object> m0 = xform(Map.entry(a, b));
        Map<Object, Object> m1 = xform(Map.entry(b, c));
        assertEquals(ids(a, b, c), T.drop(List.of(m0, m1), a));
        assertTrue(m0.isEmpty() && m1.isEmpty());
    }

    @Test
    void modifierThatPassesTheOriginalOnlyDropsItsEntry() {
        Pipe a = ours("round_1");
        Map<Object, Object> m0 = xform(Map.entry(a, a));
        assertEquals(ids(a), T.drop(List.of(m0), a));
        assertTrue(m0.isEmpty());
    }

    @Test
    void sharedVanillaReplacementIsNeverClosedNorChased() {
        // 수정자가 기존 파이프라인(바닐라 GUI)을 돌려준다: 그것도, 그것의 수정본도 지우지 않는다
        Pipe a = ours("round_1"), gui = new Pipe("minecraft:pipeline/gui"), guiCopy = copy(gui, "y:m1");
        Pipe vanillaOther = new Pipe("minecraft:pipeline/gui_textured");
        Map<Object, Object> m0 = xform(Map.entry(a, gui), Map.entry(vanillaOther, gui));
        Map<Object, Object> m1 = xform(Map.entry(gui, guiCopy));
        Set<Object> found = T.drop(List.of(m0, m1), a);
        assertEquals(ids(a), found);
        assertFalse(m0.containsKey(a), "우리 원본의 항목은 지운다");
        assertSame(gui, m0.get(vanillaOther), "다른 원본의 항목은 남는다");
        assertSame(guiCopy, m1.get(gui), "공유 파이프라인의 수정본 항목은 남는다");
    }

    @Test
    void sharedReplacementOfOursIsKeptWhileOthersStillUseIt() {
        // 수정자가 이 모드의 기존 파이프라인 S 를 돌려준다
        Pipe a = ours("round_1"), b = ours("round_2"), s = ours("round_base");
        // 다른 변형 b 도 S 로 바뀐다: 공유
        Map<Object, Object> shared = xform(Map.entry(a, s), Map.entry(b, s));
        assertEquals(ids(a), T.drop(List.of(shared), a));
        assertSame(s, shared.get(b));
        // S 를 같은 수정자로 바로 그린 적이 있다(S 가 그 수정자의 원본): 기존 파이프라인
        Pipe sCopy = copy(s, "x:m0");
        Map<Object, Object> direct = xform(Map.entry(a, s), Map.entry(s, sCopy));
        assertEquals(ids(a), T.drop(List.of(direct), a));
        assertSame(sCopy, direct.get(s));
    }

    @Test
    void copiesOfTheSameLocationAreDroppedByName() {
        // 원본 객체가 이미 바뀌었어도(다시 만든 같은 이름) 이름이 원본에서 나온 항목은 지운다
        Pipe a = ours("round_1"), again = ours("round_1"), copyOfAgain = copy(again, "x:m0");
        Map<Object, Object> m0 = xform(Map.entry(again, copyOfAgain));
        assertEquals(ids(a, copyOfAgain), T.drop(List.of(m0), a));
        assertTrue(m0.isEmpty());
    }

    @Test
    void nothingToChaseWithoutATransformCache() {
        Pipe a = ours("round_1");
        assertEquals(ids(a), T.drop(null, a));
    }

    @Test
    void namesDeriveOnlyUnderTheSameLocation() {
        Pipe a = ours("round_1");
        assertTrue(T.derives(copy(a, "x:m"), a));
        assertFalse(T.derives(ours("round_12"), a));
        assertFalse(T.derives(new Pipe("other:round_1/transform/x"), a));
        assertTrue(T.ours(a));
        assertFalse(T.ours(new Pipe("minecraft:pipeline/gui")));
        assertFalse(T.ours(new Object()));
    }

    @Test
    void recyclingStopsWhenTheModifierCacheCannotBeRead() {
        assertTrue(PipelineTransforms.recyclable(true, false, false), "Fabric: 수정자 없음");
        assertTrue(PipelineTransforms.recyclable(true, true, true), "NeoForge: 변환 캐시를 읽었다");
        assertFalse(PipelineTransforms.recyclable(true, true, false), "NeoForge: 변환 캐시를 못 읽었다");
        assertFalse(PipelineTransforms.recyclable(false, false, false), "게임 캐시를 못 읽었다");
    }
}
