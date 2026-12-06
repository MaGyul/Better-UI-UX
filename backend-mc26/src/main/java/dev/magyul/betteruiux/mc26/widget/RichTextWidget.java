package dev.magyul.betteruiux.mc26.widget;


import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.script.module.TextModule;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.UiWidget;
import dev.magyul.betteruiux.core.layout.Colors;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * {@code <rich-text>}: 게임의 서식 글자(색, 굵게, 기울임, 밑줄, 취소선, 난독화, 글꼴)를 그대로 그린다. 서버 MOTD, 채팅, 아이템 이름에 쓴다.
 * <pre>{@code
 * <rich-text text="§aGreen §lbold§r normal"/>          // § 서식 코드
 * <rich-text json='{"text":"Hi","color":"gold"}'/>    // JSON 텍스트 컴포넌트(json 이 있으면 text 보다 우선)
 * }</pre>
 * 서식이 없는 부분의 색은 CSS {@code color}, {@code shadow="false"} 면 그림자를 끈다. 상자 너비에서 줄을 바꾸고({@code \n} 도 줄바꿈),
 * {@code max-lines} 를 넘는 줄은 그리지 않는다.
 */
public final class RichTextWidget implements UiWidget {
    private final UiElement el;
    private String cachedKey;
    private Component cached = Component.empty();

    public RichTextWidget(UiElement el) { this.el = el; }

    @Override public boolean takesPress(UiElement e, int x, int y, int button) { return false; }   // 표시만 한다

    private Component component() {
        String json = el.attr("json"), text = el.attr("text");
        String key = (json == null ? "t" : "j") + (json != null ? json : text == null ? "" : text);
        if (!key.equals(cachedKey)) {
            cachedKey = key;
            Component c = json != null ? TextModule.parseJson(json) : null;
            cached = c != null ? c : TextModule.legacy(text == null ? "" : text);
        }
        return cached;
    }

    private static Font font() { return Minecraft.getInstance().font; }

    private int maxLines() {
        try {
            String v = el.attr("max-lines");
            return v == null ? Integer.MAX_VALUE : Math.max(1, Integer.parseInt(v.trim()));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private List<FormattedCharSequence> lines(int width) {
        List<FormattedCharSequence> l = font().split(component(), Math.max(1, width));
        int max = maxLines();
        return l.size() > max ? l.subList(0, max) : l;
    }

    @Override
    public int intrinsicWidth() {
        int w = 0;
        for (FormattedCharSequence s : lines(Integer.MAX_VALUE / 2)) w = Math.max(w, font().width(s));
        return w;
    }

    @Override
    public int intrinsicHeight() { return Math.max(1, lines(Integer.MAX_VALUE / 2).size()) * font().lineHeight; }

    @Override
    public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
        if (!(gfx.unwrapped() instanceof McGfx mc)) return;
        String c = frame.element() == null ? null : frame.element().style("color");
        int color = c == null ? 0xFFFFFFFF : Colors.parse(c, 0xFFFFFFFF);
        // 글자 그리기(UiPainter)와 같은 읽기: 계산된 스타일의 shadow(상속, 시트로도 끈다), StyleMap.bool 규칙(code-issues 8.15-3)
        String sv = el.style("shadow");
        boolean shadow = dev.magyul.betteruiux.core.layout.StyleMap.boolValue(sv != null ? sv : el.attr("shadow"), true);
        boolean center = "center".equalsIgnoreCase(String.valueOf(frame.element() == null ? null : frame.element().style("text-align")).trim());
        int lh = font().lineHeight, cy = y;
        for (FormattedCharSequence line : lines(w)) {
            if (cy + lh > y + h + 1) break;
            int lx = center ? x + (w - font().width(line)) / 2 : x;
            mc.graphics().text(font(), line, lx, cy, color, shadow);
            cy += lh;
        }
    }
}
