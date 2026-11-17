package dev.magyul.betteruiux.core.doc;

import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_ACCENT;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_BG;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_BORDER;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_BORDER_HOT;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_DIM;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_FOCUS;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.C_TEXT;
import static dev.magyul.betteruiux.core.doc.BuiltinWidgets.outline;

import dev.magyul.betteruiux.api.Cursor;
import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.layout.LayoutBox;

/**
 * 2차 내장 위젯(docs/uiml-extras-plan.md): {@code toggle}(스위치), {@code number}(± 가 달린 수 입력).
 * {@link BuiltinWidgets.Base} 를 같이 쓴다(속성 읽기·바인딩·글자 스타일·포커스).
 */
final class MoreWidgets {
    private MoreWidgets() {}

    // ---- toggle ----

    /** 켜고 끄는 스위치. 값 모델은 checkbox 와 같다({@code checked}, onChange, 양방향 {@code checked="{=x}"}). */
    static final class Toggle extends BuiltinWidgets.Base {
        private static final int TW = 20, TH = 10, GAP = 4;

        Toggle(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        private String label() { return attr("text", ""); }

        @Override public int intrinsicWidth() { return TW + (label().isEmpty() ? 0 : GAP + tm.width(label())); }

        @Override public int intrinsicHeight() { return Math.max(TH, tm.lineHeight()); }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.POINTER : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean on = flag("checked"), en = enabled();
            int ty = y + (h - TH) / 2;
            int track = !en ? 0xFF3A3A44 : on ? accent("check-color", C_ACCENT) : style("background", 0xFF2A2D3A);
            int border = !en ? C_DIM : f.hovered() ? C_BORDER_HOT : style("border-color", C_BORDER);
            if (!g.fillRoundRect(x, ty, TW, TH, TH / 2, TH / 2, TH / 2, TH / 2, border)) g.fillRect(x, ty, TW, TH, border);
            if (!g.fillRoundRect(x + 1, ty + 1, TW - 2, TH - 2, TH / 2 - 1, TH / 2 - 1, TH / 2 - 1, TH / 2 - 1, track)) g.fillRect(x + 1, ty + 1, TW - 2, TH - 2, track);
            int k = TH - 4, kx = on ? x + TW - 2 - k : x + 2;
            int knob = en ? 0xFFFFFFFF : 0xFFAAAAAA;
            if (!g.fillRoundRect(kx, ty + 2, k, k, k / 2, k / 2, k / 2, k / 2, knob)) g.fillRect(kx, ty + 2, k, k, knob);
            if (!label().isEmpty()) {
                drawStyled(g, label(), x + TW + GAP, y + (h - styledLine()) / 2, en ? style("color", C_TEXT) : C_DIM, true);
            }
            if (focused()) outline(g, x - 2, ty - 2, TW + 4, TH + 4, C_FOCUS);
        }

        @Override public boolean mousePressed(UiElement e, int x, int y, int button) { return button == 0 && enabled(); }

        @Override
        public void mouseReleased(UiElement e, int x, int y, int button) {
            LayoutBox b = box();
            if (button == 0 && enabled() && b != null && b.contains(x, y)) flip();
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            if (key != UiKey.ENTER && key != UiKey.SPACE && key != UiKey.LEFT && key != UiKey.RIGHT) return false;
            if (key == UiKey.LEFT && !flag("checked") || key == UiKey.RIGHT && flag("checked")) return true;   // 이미 그쪽
            flip();
            return true;
        }

        @Override
        public boolean charTyped(UiElement e, char c) {
            if (c != ' ') return false;
            flip();
            return true;
        }

        private void flip() {
            if (!enabled()) return;
            el.setAttr("checked", flag("checked") ? null : "true");
            changed();
        }
    }

    // ---- number ----

    /**
     * 수 입력: 글자 칸 + 오른쪽의 −/+ 단추. {@code value min max step}, 휠·↑↓(Shift ×10)·PageUp 없이 Home/End(최소·최대),
     * 포커스가 있으면 숫자를 쳐서 고치고 Enter 나 포커스를 잃을 때 범위·간격에 맞춰 확정한다. {@code onChange}(값이 바뀔 때), {@code onSubmit}(Enter).
     */
    static final class NumberInput extends BuiltinWidgets.Base {
        private static final int BTN = 10;
        private final TextEditModel model = new TextEditModel();
        private boolean editing;

        NumberInput(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        private double min() { return num("min", Double.NEGATIVE_INFINITY); }

        private double max() { return num("max", Double.POSITIVE_INFINITY); }

        private double step() { return Math.max(1e-9, num("step", 1)); }

        private double value() {
            double v = num("value", Double.NaN);
            if (Double.isNaN(v)) v = Double.isInfinite(min()) ? 0 : min();
            return clamp(v);
        }

        private double clamp(double v) { return Math.max(min(), Math.min(max(), v)); }

        /** 간격에 맞춘다(기준은 min, 없으면 0). */
        private double snap(double v) {
            double base = Double.isInfinite(min()) ? 0 : min(), st = step();
            double n = Math.round((v - base) / st) * st + base;
            return clamp(Math.round(n * 1e9) / 1e9);
        }

        @Override public int intrinsicWidth() { return 60; }

        @Override public int intrinsicHeight() { return Math.max(BTN * 2, tm.lineHeight() + 6); }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.TEXT : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean en = enabled();
            int border = !en ? C_DIM : focused() ? C_FOCUS : f.hovered() ? C_BORDER_HOT : style("border-color", C_BORDER);
            g.fillRect(x, y, w, h, border);
            g.fillRect(x + 1, y + 1, w - 2, h - 2, style("background", C_BG));
            String text = editing ? model.text() : fmt(value());
            int ty = y + (h - styledLine()) / 2;
            drawStyled(g, text, x + 4, ty, en ? style("color", C_TEXT) : C_DIM, false);
            if (editing && focused() && (f.nowMillis() / 500) % 2 == 0) {
                int cx = x + 4 + styledWidth(text.substring(0, Math.min(text.length(), model.cursor())));
                g.fillRect(cx, ty - 1, 1, styledLine() + 1, C_TEXT);
            }
            int bx = x + w - BTN - 1, half = (h - 2) / 2;
            int hot = f.hovered() && en ? 0xFF3A3F55 : 0xFF2A2D3A;
            g.fillRect(bx, y + 1, BTN, half, f.mouseY() < y + 1 + half && f.mouseX() >= bx ? hot : 0xFF2A2D3A);
            g.fillRect(bx, y + 1 + half, BTN, h - 2 - half, f.mouseY() >= y + 1 + half && f.mouseX() >= bx ? hot : 0xFF2A2D3A);
            g.fillRect(bx, y + 1, 1, h - 2, border);
            int arrow = en ? C_TEXT : C_DIM;
            g.fillRect(bx + BTN / 2 - 2, y + 1 + half / 2, 5, 1, arrow);                         // +
            g.fillRect(bx + BTN / 2, y + 1 + half / 2 - 2, 1, 5, arrow);
            g.fillRect(bx + BTN / 2 - 2, y + 1 + half + (h - 2 - half) / 2, 5, 1, arrow);        // −
        }

        /** {@code n} 칸 움직인다(HTML 처럼 간격에 맞지 않는 값에서는 그 방향의 다음 맞는 값으로). */
        private void stepBy(int n) {
            double base = Double.isInfinite(min()) ? 0 : min(), st = step();
            double k = (value() - base) / st;
            double nk = n > 0 ? Math.floor(k + 1e-9) + n : Math.ceil(k - 1e-9) + n;
            set(base + nk * st);
        }

        private void set(double v) {
            double nv = snap(v);
            String text = fmt(nv);
            if (!text.equals(el.attr("value"))) {
                el.setAttr("value", text);
                changed();
            }
        }

        private void commit() {
            if (!editing) return;
            editing = false;
            String t = model.text().trim();
            try {
                if (!t.isEmpty() && !t.equals("-")) set(Double.parseDouble(t));
            } catch (NumberFormatException ignored) {
                // 숫자가 아니면 전 값으로 돌아간다
            }
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            LayoutBox b = box();
            if (b != null && x >= b.x + b.w - BTN - 1) {
                commit();
                stepBy(y < b.y + b.h / 2 ? 1 : -1);
            }
            return true;
        }

        @Override
        public boolean mouseScrolled(UiElement e, int x, int y, double amount) {
            if (!enabled() || amount == 0) return false;
            commit();
            stepBy(amount > 0 ? 1 : -1);
            return true;
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            int times = shift ? 10 : 1;
            switch (key) {
                case UP -> { commit(); stepBy(times); return true; }
                case DOWN -> { commit(); stepBy(-times); return true; }
                case HOME -> {
                    if (editing) { model.home(shift); return true; }
                    if (!Double.isInfinite(min())) set(min());
                    return true;
                }
                case END -> {
                    if (editing) { model.end(shift); return true; }
                    if (!Double.isInfinite(max())) set(max());
                    return true;
                }
                case ENTER -> {
                    commit();
                    doc.fireSubmit(el);
                    return true;
                }
                case BACKSPACE -> {
                    startEdit();
                    model.backspace(ctrl);
                    return true;
                }
                case DELETE -> {
                    startEdit();
                    model.delete(ctrl);
                    return true;
                }
                case LEFT -> { startEdit(); model.left(shift, ctrl); return true; }
                case RIGHT -> { startEdit(); model.right(shift, ctrl); return true; }
                case ESCAPE -> {
                    if (!editing) return false;
                    editing = false;                                   // 고치던 글자를 버린다
                    return true;
                }
                default -> { return false; }
            }
        }

        @Override
        public boolean charTyped(UiElement e, char c) {
            if (!enabled() || !(Character.isDigit(c) || c == '.' || c == '-' || c == 'e' || c == 'E')) return c != ' ' && !Character.isISOControl(c);
            startEdit();
            model.insert(String.valueOf(c), 32);
            return true;
        }

        /** 처음 고칠 때: 지금 값을 글자로 두고 전체 선택(바로 치면 바뀐다). */
        private void startEdit() {
            if (editing) return;
            editing = true;
            model.set(fmt(value()));
            model.selectAll();
        }

        @Override
        public void focusChanged(UiElement e, boolean focused) {
            if (!focused) commit();
        }
    }
}
