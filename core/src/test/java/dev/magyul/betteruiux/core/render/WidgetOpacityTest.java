package dev.magyul.betteruiux.core.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.layout.FixedMetrics;
import org.junit.jupiter.api.Test;

/**
 * 조상의 {@code opacity} 가 위젯(진행 막대)에도 곱해지고, 반투명으로 그릴 수 없는 아이템은 절반 아래에서 그리지 않는다.
 * 사이드 메뉴가 페이드인/아웃할 때 진행 막대와 머리 아이템만 진하게 남던 문제.
 */
class WidgetOpacityTest {
    private static DrawList paint(String panelStyle) throws Exception {
        UiDocument d = UiDocument.parse("<screen><panel style=\"" + panelStyle + "\" width=\"100\" height=\"40\">"
                + "<progress value=\"50\" max=\"100\" width=\"80\" height=\"4\" style=\"background: #FF0000FF; color: #00FF00FF\"/>"
                + "<icon item=\"minecraft:player_head\" size=\"16\"/></panel></screen>", new FixedMetrics());
        d.setAnimationsEnabled(false);
        d.layout(200, 100);
        DrawList l = new DrawList();
        d.paint(l, -1, -1);
        return l;
    }

    /** 진행 막대가 그린 색(빨강 바탕·초록 채움) 중 가장 진한 알파. */
    private static int maxBarAlpha(DrawList l) {
        int max = 0;
        for (DrawCommand c : l.commands()) {
            int argb = switch (c) {
                case DrawCommand.FillRect f -> f.argb();
                case DrawCommand.FillRoundRect f -> f.argb();
                default -> 0;
            };
            int rgb = argb & 0xFFFFFF;
            if (rgb == 0xFF0000 || rgb == 0x00FF00) max = Math.max(max, argb >>> 24);
        }
        return max;
    }

    private static boolean drewItem(DrawList l) {
        return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawItem);
    }

    @Test
    void opaqueDrawsBarAndItem() throws Exception {
        DrawList l = paint("opacity: 1");
        assertTrue(maxBarAlpha(l) == 0xFF, "불투명이면 막대가 진하게: " + maxBarAlpha(l));
        assertTrue(drewItem(l));
    }

    @Test
    void ancestorOpacityFadesWidget() throws Exception {
        DrawList l = paint("opacity: 0.3");
        int a = maxBarAlpha(l);
        assertTrue(a > 0 && a < 0x60, "조상의 opacity 0.3 이 진행 막대에도 곱해져야 한다: " + a);
        assertFalse(drewItem(l), "절반 아래면 아이템을 그리지 않는다");
    }

    @Test
    void itemStaysAboveHalf() throws Exception {
        assertTrue(drewItem(paint("opacity: 0.6")));
    }
}
