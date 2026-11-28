package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.mc26.render.McGfx;

/** 편집기 브리지의 요소 강조: 소스 번호가 같은 요소에 2초 동안 외곽선을 그린다. {@link UiScreen} 과 {@link UiContainerScreen} 이 함께 쓴다. */
final class BridgeHighlight {
    private int index = -1;
    private long until;

    void set(int sourceIndex) {
        index = sourceIndex;
        until = System.currentTimeMillis() + 2000;
    }

    /** 지금 그릴 강조가 있는가. */
    boolean active() { return index >= 0 && System.currentTimeMillis() <= until; }

    void paint(McGfx gfx, UiDocument doc) {
        if (!active() || doc.layout() == null) return;
        java.util.ArrayDeque<dev.magyul.betteruiux.core.layout.LayoutBox> stack = new java.util.ArrayDeque<>();
        stack.push(doc.layout());
        while (!stack.isEmpty()) {
            var b = stack.pop();
            if (b.node != null && b.node.sourceIndex() == index && b.w > 0 && b.h > 0) {
                gfx.fillRect(b.x, b.y, b.w, b.h, 0x30FF55FF);
                gfx.fillRect(b.x - 1, b.y - 1, b.w + 2, 1, 0xFFFF55FF);
                gfx.fillRect(b.x - 1, b.y + b.h, b.w + 2, 1, 0xFFFF55FF);
                gfx.fillRect(b.x - 1, b.y, 1, b.h, 0xFFFF55FF);
                gfx.fillRect(b.x + b.w, b.y, 1, b.h, 0xFFFF55FF);
            }
            for (var c : b.children) stack.push(c);
        }
    }
}
