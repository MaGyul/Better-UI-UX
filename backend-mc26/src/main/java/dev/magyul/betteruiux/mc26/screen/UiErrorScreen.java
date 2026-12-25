package dev.magyul.betteruiux.mc26.screen;

import dev.magyul.betteruiux.core.diag.DiagnosticsHub;
import dev.magyul.betteruiux.core.diag.ErrorPanel;
import dev.magyul.betteruiux.mc26.render.McGfx;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 문서 없이 오류만 보이는 화면({@code /uiux open} 실패, {@code /uiux errors}). 닫으면(Esc, X) 이전 화면으로 돌아간다.
 * 항목을 주지 않으면 {@link DiagnosticsHub} 의 최근 오류를 모두 보인다.
 */
public final class UiErrorScreen extends Screen {
    private final Screen parent;
    private final List<ErrorPanel.Item> fixed;
    private final ErrorPanel panel = new ErrorPanel();

    /** @param items 보일 항목(null 이면 전역 버퍼 전체를 계속 따라간다) */
    public UiErrorScreen(Screen parent, List<ErrorPanel.Item> items) {
        super(Component.literal("better-uiux errors"));
        this.parent = parent;
        this.fixed = items == null ? null : List.copyOf(items);
        panel.setReloadHint(false);                                       // 문서가 없어 핫리로드로 닫히지 않는다
    }

    /** {@code /uiux errors}: 최근 오류 전부. */
    public static UiErrorScreen hub(Screen parent) { return new UiErrorScreen(parent, null); }

    private List<ErrorPanel.Item> items() {
        if (fixed != null) return fixed;
        List<ErrorPanel.Item> out = new ArrayList<>();
        for (DiagnosticsHub.Item i : DiagnosticsHub.items()) out.add(new ErrorPanel.Item(i.source(), i.diagnostic(), i.count()));
        out.addAll(dev.magyul.betteruiux.mc26.hud.HudManager.diagnosticItems());   // HUD 문서가 실행 중 낸 오류/경고
        out.addAll(dev.magyul.betteruiux.mc26.display.DisplayManager.diagnosticItems());   // 월드에 놓인 문서의 것
        List<ErrorPanel.Item> errorsFirst = new ArrayList<>();
        for (ErrorPanel.Item i : out) if (i.diagnostic().isError()) errorsFirst.add(i);
        for (ErrorPanel.Item i : out) if (!i.diagnostic().isError()) errorsFirst.add(i);
        return errorsFirst;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        List<ErrorPanel.Item> items = items();
        panel.setItems(items);
        McGfx gfx = new McGfx(graphics, this.font);
        McTextMetrics tm = new McTextMetrics(this.font);
        panel.paint(gfx, tm, this.width, this.height, mouseX, mouseY);
        if (items.isEmpty()) {
            String none = dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.diag.none");
            gfx.drawText(none, (this.width - tm.width(none)) / 2, this.height / 2, 0xFFFFFFFF, false);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) { }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (panel.keyPressed(DevErrors.key(event)) == ErrorPanel.Action.CLOSE) onClose();
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (panel.mouseClicked(event.x(), event.y()) == ErrorPanel.Action.CLOSE) onClose();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        panel.mouseScrolled(scrollY);
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() { ScreenClose.toParent(this.minecraft, parent); }   // 그사이 닫힌 컨테이너 부모면 게임으로(screen-replace-plan 3.4)
}
