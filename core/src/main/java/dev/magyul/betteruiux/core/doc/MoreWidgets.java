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
            boolean on = checked(), en = enabled();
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
            if (key == UiKey.LEFT && !checked() || key == UiKey.RIGHT && checked()) return true;   // 이미 그쪽
            flip();
            return true;
        }

        /** Space 의 글자는 삼키기만 한다: 바꾸기는 {@link #keyPressed} 가 한다(체크박스와 같다, screen-replace-plan 4.7, code-issues 8.5-27). */
        @Override
        public boolean charTyped(UiElement e, char c) { return c == ' '; }

        private void flip() {
            if (!enabled()) return;
            el.setAttr("checked", checked() ? null : "true");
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
        private int textX;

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

        /** 숫자를 글로 친다(숫자·{@code . - e}). 포커스가 있으면 E·숫자 키가 컨테이너 단축키로 가지 않는다(screen-replace-plan 4.2). */
        @Override public boolean acceptsText() { return !readOnly(); }   // 읽기 전용 칸은 키를 컨테이너에 넘긴다(code-issues 8.14-12)

        @Override public Cursor cursor() { return enabled() ? Cursor.TEXT : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean en = enabled();
            int border = !en ? C_DIM : focused() ? C_FOCUS : f.hovered() ? C_BORDER_HOT : style("border-color", C_BORDER);
            g.fillRect(x, y, w, h, border);
            g.fillRect(x + 1, y + 1, w - 2, h - 2, style("background", C_BG));
            String text = editing ? model.text() : fmt(value());
            int ty = y + (h - styledLine()) / 2;
            textX = x + 4;
            drawStyled(g, text, textX, ty, en ? style("color", C_TEXT) : C_DIM, false);
            if (editing && focused() && (f.nowMillis() / 500) % 2 == 0) {
                int cx = textX + styledWidth(text.substring(0, Math.min(text.length(), model.cursor())));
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
            if (readOnly()) return;                                    // readonly: 단추·휠·화살표·Home/End 도 값을 바꾸지 않는다(code-issues 8.15-6)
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
                    if (readOnly()) return true;
                    startEdit();
                    model.backspace(ctrl);
                    return true;
                }
                case DELETE -> {
                    if (readOnly()) return true;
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
            if (!enabled() || readOnly() || !(Character.isDigit(c) || c == '.' || c == '-' || c == 'e' || c == 'E')) return c != ' ' && !Character.isISOControl(c);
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
            // 글자는 SDL 글 입력이 켜져 있어야 온다: textfield 처럼 켜고 끈다(전에는 켜지 않아 다른 칸이 켜 두지 않으면 숫자를 칠 수 없었다, screen-replace-plan 4.2).
            // 읽기 전용 칸은 textfield 처럼 켜지 않는다: 조합창이 뜨지 않게
            boolean typing = focused && !readOnly();
            LayoutBox b = box();
            if (b != null) doc.textInput(typing, b.x, b.y, b.w, b.h);
            else doc.textInput(typing, 0, 0, 0, 0);
        }

        /**
         * IME 조합창을 띄울 글자 커서 위치 {x, y, 높이}(textfield 와 같다, code-issues 8.14-16). 고치는 중이 아니면 값 글자의 끝:
         * 조합을 확정하면 {@link #startEdit} 가 값을 고르고 바꾸지만, 조합하는 동안은 그 자리에 붙어 보인다. 읽기 전용이면 null.
         */
        int[] caret() {
            LayoutBox b = box();
            if (b == null || readOnly()) return null;
            String text = editing ? model.text() : fmt(value());
            int cur = editing ? Math.min(model.cursor(), text.length()) : text.length();
            return new int[] {textX + styledWidth(text.substring(0, cur)), b.y, b.h};
        }
    }

    // ---- textarea ----

    /**
     * 여러 줄 입력. 긴 줄은 단어 단위로 접고(자동 줄바꿈), 세로로 스크롤한다. Enter 는 줄바꿈, Ctrl+Enter 는 {@code onSubmit}.
     * ↑/↓ 는 보이는 줄 단위(같은 x 근처), Home/End 는 보이는 줄의 처음/끝(Ctrl 이면 글 전체). 선택·복사·붙여넣기는 textfield 와 같다.
     * {@code rows}(기본 4)가 기본 높이, {@code maxlength}(기본 2048).
     */
    static final class TextArea extends BuiltinWidgets.Base {
        private static final int PAD = 4;
        private final TextEditModel model = new TextEditModel();
        private boolean loaded, dragging;
        private String synced;
        private int scroll;                                   // 위로 넘긴 픽셀
        private int innerX, innerY, innerW, innerH;
        private long lastClick;
        private int lastClickIndex = -1;
        /** 보이는 줄 [시작, 끝) (끝은 줄바꿈 글자 앞, 접힌 줄은 다음 줄 시작). */
        private int[][] lines = new int[0][];
        private int linesWidth = -1;
        private String linesText;

        TextArea(UiElement el, UiDocument doc, TextMetrics tm) {
            super(el, doc, tm);
            model.multiline = true;
        }

        private int tw(String s) { return textStyle().width(s); }

        private int maxLen() { return (int) Math.max(1, num("maxlength", 2048)); }

        private int rows() { return (int) Math.max(1, Math.min(50, num("rows", 4))); }

        private void sync() {
            String v = el.attr("value");
            if (v == null) v = "";
            v = doc.interpolate(v);
            if (!loaded || (!v.equals(model.text()) && (!focused() || !v.equals(synced)))) {
                model.set(v);
                loaded = true;
            }
            synced = v;
        }

        private void commit() {
            String v = model.text();
            if (!v.equals(el.attr("value"))) {
                el.setAttr("value", v);
                changed();
            }
            synced = el.attr("value") == null ? "" : el.attr("value");
        }

        @Override public int intrinsicWidth() { return 160; }

        @Override public int intrinsicHeight() { return rows() * styledLine() + PAD * 2; }

        @Override public boolean focusable() { return enabled(); }

        /** {@code readonly} 칸은 글자 키를 받지 않는다(textfield 와 같다, 바닐라 {@code EditBox} 의 {@code canConsumeInput}). */
        @Override public boolean acceptsText() { return !readOnly(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.TEXT : null; }

        /** 글을 보이는 줄로 나눈다(너비가 같고 글이 같으면 다시 계산하지 않는다). */
        private void wrap(int width) {
            String s = model.text();
            if (width == linesWidth && s.equals(linesText)) return;
            java.util.List<int[]> out = new java.util.ArrayList<>();
            int start = 0;
            while (true) {
                int nl = s.indexOf('\n', start);
                int end = nl < 0 ? s.length() : nl;
                int a = start;
                do {                                                  // 한 줄을 너비에 맞춰 접는다
                    int b = a;
                    while (b < end && tw(s.substring(a, b + 1)) <= width) b++;
                    if (b < end) {
                        int sp = s.lastIndexOf(' ', b - 1);
                        if (sp >= a && sp > a) b = sp + 1;            // 단어 앞에서 접는다
                        if (b == a) b = a + 1;                        // 한 글자도 안 들어가면 한 글자
                    }
                    out.add(new int[] {a, b});
                    a = b;
                } while (a < end);
                if (nl < 0) break;
                start = nl + 1;
            }
            if (out.isEmpty() || (s.endsWith("\n") && out.get(out.size() - 1)[0] != s.length())) out.add(new int[] {s.length(), s.length()});
            lines = out.toArray(new int[0][]);
            linesWidth = width;
            linesText = s;
        }

        /** 글자 위치가 있는 보이는 줄 번호. */
        private int lineOf(int pos) {
            for (int i = lines.length - 1; i >= 0; i--) if (pos >= lines[i][0]) return i;
            return 0;
        }

        private int lineEnd(int i) {
            String s = model.text();
            int e = lines[i][1];
            return e > lines[i][0] && e <= s.length() && i + 1 < lines.length && lines[i + 1][0] == e && e > 0 && s.charAt(e - 1) == ' ' ? e - 1 : e;
        }

        private int xOf(int pos) {
            int i = lineOf(pos);
            return tw(model.text().substring(lines[i][0], Math.max(lines[i][0], Math.min(pos, lineEnd(i)))));
        }

        /** (줄, x) 에 가장 가까운 글자 사이. */
        private int indexAt(int line, int x) {
            line = Math.max(0, Math.min(lines.length - 1, line));
            String s = model.text();
            int a = lines[line][0], e = lineEnd(line), prev = 0;
            for (int i = a + 1; i <= e; i++) {
                int w = tw(s.substring(a, i));
                if (x < w) return (x - prev < w - x) ? i - 1 : i;
                prev = w;
            }
            return e;
        }

        private int indexAtPoint(int mx, int my) {
            return indexAt((my - innerY + scroll) / Math.max(1, styledLine()), mx - innerX);
        }

        /** 커서가 보이게 스크롤을 맞춘다. */
        private void keepCursorVisible() {
            int lh = styledLine(), cy = lineOf(model.cursor()) * lh;
            if (cy < scroll) scroll = cy;
            if (cy + lh > scroll + innerH) scroll = cy + lh - innerH;
            clampScroll();
        }

        private void clampScroll() { scroll = Math.max(0, Math.min(scroll, Math.max(0, lines.length * styledLine() - innerH))); }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            sync();
            boolean foc = focused(), en = enabled();
            g.fillRect(x, y, w, h, foc ? C_BORDER_HOT : f.hovered() && en ? 0xFFC0C4D8 : style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, en ? style("background", 0xFF000000) : 0xFF1A1A22);
            innerX = x + PAD;
            innerY = y + PAD;
            innerW = Math.max(8, w - PAD * 2 - 3);
            innerH = Math.max(1, h - PAD * 2);
            wrap(innerW);
            clampScroll();
            String s = model.text();
            int lh = styledLine();
            if (s.isEmpty() && !foc) {
                String ph = attr("placeholder", "");
                if (!ph.isEmpty()) textStyle().draw(g, ph, innerX, innerY, C_DIM, false);
                return;
            }
            g.pushClip(x + 1, y + 1, w - 2, h - 2);
            try {
                int first = scroll / lh, last = Math.min(lines.length - 1, (scroll + innerH) / lh);
                int color = en ? style("color", C_TEXT) : C_DIM;
                for (int i = first; i <= last; i++) {
                    int ly = innerY + i * lh - scroll, a = lines[i][0], e = lineEnd(i);
                    if (foc && model.hasSelection()) {
                        int sa = Math.max(a, model.selStart()), sb = Math.min(e, model.selEnd());
                        boolean nl = model.selEnd() > e && model.selStart() <= e;   // 줄 끝을 넘어 이어지는 선택
                        if (sb > sa || nl) {
                            int x1 = innerX + tw(s.substring(a, Math.max(a, sa))), x2 = innerX + tw(s.substring(a, Math.max(a, sb))) + (nl ? 3 : 0);
                            g.fillRect(x1, ly, Math.max(1, x2 - x1), lh, 0xFF3A62B0);
                        }
                    }
                    textStyle().draw(g, s.substring(a, e), innerX, ly + 1, color, false);
                }
                if (foc && (f.nowMillis() / 500) % 2 == 0) {
                    int cl = lineOf(model.cursor());
                    g.fillRect(innerX + xOf(model.cursor()), innerY + cl * lh - scroll, 1, lh, C_TEXT);
                }
            } finally {                                                // 그리다 던져도 클립 스택을 되돌린다(code-issues 8.4-7)
                g.popClip();
            }
            int total = lines.length * lh;
            if (total > innerH) {                                      // 얇은 세로 막대
                int th = Math.max(6, innerH * innerH / total), ty = innerY + (innerH - th) * scroll / Math.max(1, total - innerH);
                g.fillRect(x + w - 3, ty, 2, th, 0xA0C0C4D8);
            }
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            sync();
            doc.focus(el);
            int idx = indexAtPoint(x, y);
            long now = System.nanoTime();
            boolean dbl = now - lastClick < 350_000_000L && Math.abs(idx - lastClickIndex) <= 1;
            lastClick = now;
            lastClickIndex = idx;
            if (dbl) model.selectWordAt(idx);
            else {
                model.placeCursor(idx, false);
                dragging = true;
            }
            return true;
        }

        @Override public void mouseDragged(UiElement e, int x, int y) { if (dragging) model.placeCursor(indexAtPoint(x, y), true); }

        @Override public void mouseReleased(UiElement e, int x, int y, int button) { dragging = false; }

        @Override
        public boolean mouseScrolled(UiElement e, int x, int y, double amount) {
            int before = scroll;
            scroll -= (int) Math.signum(amount) * styledLine() * 2;
            clampScroll();
            return scroll != before || lines.length * styledLine() > innerH;
        }

        /** 보이는 줄을 dl 만큼 옮긴다(같은 x 근처). */
        private void vertical(int dl, boolean shift) {
            int cur = model.cursor(), line = lineOf(cur), x = xOf(cur);
            int target = line + dl;
            int idx = target < 0 ? 0 : target >= lines.length ? model.length() : indexAt(target, x);
            model.placeCursor(idx, shift);
        }

        /** {@code readonly} 이면 고치는 키(Enter 줄바꿈, Backspace, Delete, Ctrl+X, Ctrl+V)는 글을 바꾸지 않는다. 이동·선택·복사·Ctrl+Enter 는 된다(textfield 와 같다). */
        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            sync();
            if (innerW > 0) wrap(innerW);
            boolean edited = false, ro = readOnly();
            switch (key) {
                case ENTER -> {
                    if (ctrl) {
                        commit();
                        doc.fireSubmit(el);
                        return true;
                    }
                    edited = !ro && model.insert("\n", maxLen());
                }
                case BACKSPACE -> edited = !ro && model.backspace(ctrl);
                case DELETE -> edited = !ro && model.delete(ctrl);
                case LEFT -> model.left(shift, ctrl);
                case RIGHT -> model.right(shift, ctrl);
                case UP -> vertical(-1, shift);
                case DOWN -> vertical(1, shift);
                case HOME -> {
                    if (ctrl) model.home(shift);
                    else model.placeCursor(lines.length == 0 ? 0 : lines[lineOf(model.cursor())][0], shift);
                }
                case END -> {
                    if (ctrl) model.end(shift);
                    else model.placeCursor(lines.length == 0 ? model.length() : lineEnd(lineOf(model.cursor())), shift);
                }
                case A -> {
                    if (!ctrl) return false;
                    model.selectAll();
                }
                case C -> {
                    if (!ctrl) return false;
                    if (model.hasSelection()) doc.setClipboard(model.selected());
                }
                case X -> {
                    if (!ctrl) return false;
                    if (!ro && model.hasSelection()) {
                        doc.setClipboard(model.selected());
                        model.deleteSelection();
                        edited = true;
                    }
                }
                case V -> {
                    if (!ctrl) return false;
                    edited = !ro && model.insert(doc.clipboard(), maxLen());
                }
                default -> { return false; }
            }
            if (edited) commit();
            if (innerW > 0) {
                wrap(innerW);
                keepCursorVisible();
            }
            return true;
        }

        @Override
        public boolean charTyped(UiElement e, char c) {
            if (c < 32 || c == 127 || readOnly()) return false;
            sync();
            if (model.insert(String.valueOf(c), maxLen())) commit();
            if (innerW > 0) {
                wrap(innerW);
                keepCursorVisible();
            }
            return true;
        }

        /** 글 입력(IME)은 고칠 수 있는 칸에서만 켠다(textfield 와 같다). */
        @Override
        public void focusChanged(UiElement e, boolean focused) {
            if (focused) sync();
            else dragging = false;
            boolean typing = focused && !readOnly();
            LayoutBox b = box();
            if (b != null) doc.textInput(typing, b.x, b.y, b.w, b.h);
            else doc.textInput(typing, 0, 0, 0, 0);
        }

        /** IME 조합창을 띄울 글자 커서 위치 {x, y, 높이}. */
        int[] caret() {
            if (lines.length == 0) return null;
            int lh = styledLine();
            return new int[] {innerX + xOf(model.cursor()), innerY + lineOf(model.cursor()) * lh - scroll, lh};
        }
    }

    // ---- color-input ----

    /**
     * 색 입력: 색 칸 + {@code #RRGGBB} 글자. 누르면(또는 Enter/Space) 팝업이 열려 채도·명도 판, 색상 막대, ({@code alpha="true"} 면) 투명도 막대를
     * 누르거나 끌어서 고른다. 값은 {@code value="#RRGGBB"}(투명도가 있으면 {@code #RRGGBBAA}). 바깥을 누르거나 Esc/Enter 로 닫는다.
     */
    static final class ColorInput extends BuiltinWidgets.Base {
        private static final int PW = 100, SV_H = 60, BAR_H = 8, GAP = 4;
        private boolean open;
        private float hue, sat, val, alpha = 1f;
        /** 끄는 중인 곳: 0 판, 1 색상, 2 투명도. */
        private int dragPart = -1;

        ColorInput(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        private boolean withAlpha() { return flag("alpha"); }

        private int argb() {
            String v = attr("value", "#FFFFFF").trim();
            return dev.magyul.betteruiux.core.layout.Colors.parse(v, 0xFFFFFFFF);
        }

        @Override public int intrinsicWidth() { return 70; }

        @Override public int intrinsicHeight() { return Math.max(12, tm.lineHeight() + 4); }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.POINTER : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean en = enabled();
            g.fillRect(x, y, w, h, !en ? C_DIM : f.hovered() || open ? C_BORDER_HOT : style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, style("background", 0xFF202230));
            int sw = h - 4;
            checker(g, x + 2, y + 2, sw, sw);
            g.fillRect(x + 2, y + 2, sw, sw, argb());
            drawStyled(g, hex(argb(), withAlpha()), x + sw + 6, y + (h - styledLine()) / 2 + 1, en ? style("color", C_TEXT) : C_DIM, false);
            if (focused()) outline(g, x - 1, y - 1, w + 2, h + 2, C_FOCUS);
        }

        private static void checker(UiGfx g, int x, int y, int w, int h) {
            for (int cy = 0; cy < h; cy += 3) {
                for (int cx = 0; cx < w; cx += 3) {
                    g.fillRect(x + cx, y + cy, Math.min(3, w - cx), Math.min(3, h - cy), ((cx + cy) / 3 % 2 == 0) ? 0xFF999999 : 0xFF666666);
                }
            }
        }

        static String hex(int argb, boolean alpha) {
            String rgb = String.format(java.util.Locale.ROOT, "#%06X", argb & 0xFFFFFF);
            return alpha ? rgb + String.format(java.util.Locale.ROOT, "%02X", (argb >>> 24) & 0xFF) : rgb;
        }

        private void openPicker() {
            if (!enabled()) return;
            int c = argb();
            float[] hsv = rgbToHsv((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
            if (hsv[1] > 0.001f) hue = hsv[0];                             // 회색이면 고르던 색상을 그대로 둔다
            sat = hsv[1];
            val = hsv[2];
            alpha = ((c >>> 24) & 0xFF) / 255f;
            open = true;
            doc.openPopup(el);
        }

        private int[] popupRect() {
            LayoutBox b = box();
            if (b == null) return new int[] {0, 0, 0, 0};
            int h = GAP + SV_H + GAP + BAR_H + (withAlpha() ? GAP + BAR_H : 0) + GAP, w = PW + GAP * 2, y = b.y + b.h + 1;
            if (y + h > doc.viewHeight() && b.y - h - 1 >= 0) y = b.y - h - 1;
            int x = Math.min(b.x, Math.max(0, doc.viewWidth() - w));
            return new int[] {x, y, w, h};
        }

        @Override public boolean popupOpen() { return open; }

        @Override public boolean popupStaysOpen() { return true; }

        @Override
        public void paintPopup(UiGfx g, Frame f) {
            if (!open) return;
            int[] r = popupRect();
            g.fillRect(r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, C_BORDER_HOT);
            g.fillRect(r[0], r[1], r[2], r[3], 0xFF161820);
            int px = r[0] + GAP, py = r[1] + GAP;
            for (int i = 0; i < PW; i += 2) {                                 // 채도(→) · 명도(↓) 판
                int top = 0xFF000000 | hsvToRgb(hue, i / (float) (PW - 1), 1f);
                g.fillGradient(px + i, py, 2, SV_H, top, 0xFF000000);
            }
            int mx = px + Math.round(sat * (PW - 1)), my = py + Math.round((1 - val) * (SV_H - 1));
            outline(g, mx - 2, my - 2, 5, 5, 0xFFFFFFFF);
            int hy = py + SV_H + GAP;
            for (int i = 0; i < PW; i++) g.fillRect(px + i, hy, 1, BAR_H, 0xFF000000 | hsvToRgb(i / (float) PW, 1f, 1f));
            g.fillRect(px + Math.round(hue * (PW - 1)), hy - 1, 1, BAR_H + 2, 0xFFFFFFFF);
            if (withAlpha()) {
                int ay = hy + BAR_H + GAP, rgb = hsvToRgb(hue, sat, val);
                checker(g, px, ay, PW, BAR_H);
                for (int i = 0; i < PW; i += 2) g.fillRect(px + i, ay, 2, BAR_H, (Math.round(255f * i / (PW - 1)) << 24) | rgb);
                g.fillRect(px + Math.round(alpha * (PW - 1)), ay - 1, 1, BAR_H + 2, 0xFFFFFFFF);
            }
        }

        private int partAt(int x, int y) {
            int[] r = popupRect();
            int px = r[0] + GAP, py = r[1] + GAP, hy = py + SV_H + GAP, ay = hy + BAR_H + GAP;
            if (x < px - 2 || x > px + PW + 2) return -1;
            if (y >= py && y < py + SV_H) return 0;
            if (y >= hy - 1 && y < hy + BAR_H + 1) return 1;
            if (withAlpha() && y >= ay - 1 && y < ay + BAR_H + 1) return 2;
            return -1;
        }

        private void pick(int part, int x, int y) {
            int[] r = popupRect();
            int px = r[0] + GAP, py = r[1] + GAP;
            float fx = Math.max(0, Math.min(1, (x - px) / (float) (PW - 1)));
            switch (part) {
                case 0 -> {
                    sat = fx;
                    val = 1 - Math.max(0, Math.min(1, (y - py) / (float) (SV_H - 1)));
                }
                case 1 -> hue = Math.min(fx, 0.999f);
                case 2 -> alpha = fx;
                default -> { return; }
            }
            int a = withAlpha() ? Math.round(alpha * 255) : 0xFF;
            String v = hex((a << 24) | hsvToRgb(hue, sat, val), withAlpha());
            if (!v.equalsIgnoreCase(el.attr("value"))) {
                el.setAttr("value", v);
                changed();
            }
        }

        @Override
        public boolean popupPressed(UiElement e, int x, int y) {
            int[] r = popupRect();
            if (x < r[0] || x >= r[0] + r[2] || y < r[1] || y >= r[1] + r[3]) return false;
            dragPart = partAt(x, y);
            pick(dragPart, x, y);
            return true;
        }

        @Override public void popupDragged(UiElement e, int x, int y) { pick(dragPart, x, y); }

        @Override public void closePopup() { open = false; }

        @Override
        public boolean popupKey(UiElement e, UiKey key) {
            if (key == UiKey.ESCAPE || key == UiKey.ENTER) {
                open = false;
                return false;                                                  // 문서가 팝업을 닫는다
            }
            return true;
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            openPicker();
            return true;
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            if (key != UiKey.ENTER && key != UiKey.SPACE) return false;
            openPicker();
            return true;
        }

        static float[] rgbToHsv(int r, int g, int b) {
            float rf = r / 255f, gf = g / 255f, bf = b / 255f;
            float max = Math.max(rf, Math.max(gf, bf)), min = Math.min(rf, Math.min(gf, bf)), d = max - min, h = 0;
            if (d > 0) {
                if (max == rf) h = ((gf - bf) / d) % 6;
                else if (max == gf) h = (bf - rf) / d + 2;
                else h = (rf - gf) / d + 4;
                h /= 6;
                if (h < 0) h += 1;
            }
            return new float[] {h, max == 0 ? 0 : d / max, max};
        }

        static int hsvToRgb(float h, float s, float v) {
            float c = v * s, hp = (h % 1f) * 6, x = c * (1 - Math.abs(hp % 2 - 1)), m = v - c, r, g, b;
            switch ((int) hp) {
                case 0 -> { r = c; g = x; b = 0; }
                case 1 -> { r = x; g = c; b = 0; }
                case 2 -> { r = 0; g = c; b = x; }
                case 3 -> { r = 0; g = x; b = c; }
                case 4 -> { r = x; g = 0; b = c; }
                default -> { r = c; g = 0; b = x; }
            }
            return (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
        }
    }

    // ---- keybind ----

    /**
     * 키 하나 입력: 누르면(또는 Enter/Space) 다음 키를 기다려 {@code value} 를 {@code ctrl+k}, {@code shift+f1} 처럼 둔다
     * ({@code <shortcut key>} 와 같은 형식). 기다리는 중 Esc 는 취소, Backspace/Delete 는 지운다. 수정키만 누르면 계속 기다린다.
     */
    static final class Keybind extends BuiltinWidgets.Base {
        private boolean capturing;

        Keybind(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        @Override public int intrinsicWidth() { return 80; }

        @Override public int intrinsicHeight() { return Math.max(12, tm.lineHeight() + 6); }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.POINTER : null; }

        /** {@code ctrl+shift+k} → {@code Ctrl + Shift + K}. */
        static String pretty(String v) {
            if (v == null || v.isBlank()) return "";
            StringBuilder sb = new StringBuilder();
            for (String p : v.split("\\+")) {
                if (p.isEmpty()) continue;
                if (sb.length() > 0) sb.append(" + ");
                sb.append(p.length() == 1 ? p.toUpperCase(java.util.Locale.ROOT) : Character.toUpperCase(p.charAt(0)) + p.substring(1));
            }
            return sb.toString();
        }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean en = enabled();
            g.fillRect(x, y, w, h, !en ? C_DIM : capturing ? C_FOCUS : f.hovered() ? C_BORDER_HOT : style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, capturing ? 0xFF2A2D10 : style("background", 0xFF202230));
            String v = attr("value", "");
            String text = capturing ? dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.widget.keybind.waiting") : v.isBlank() ? attr("placeholder", "") : pretty(v);
            int color = !en ? C_DIM : capturing ? C_FOCUS : v.isBlank() ? C_DIM : style("color", C_TEXT);
            int tw = styledWidth(text);
            drawStyled(g, text, x + Math.max(3, (w - tw) / 2), y + (h - styledLine()) / 2 + 1, color, false);
            if (focused() && !capturing) outline(g, x - 1, y - 1, w + 2, h + 2, C_FOCUS);
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            capturing = !capturing;
            return true;
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            if (!capturing) {
                if (key != UiKey.ENTER && key != UiKey.SPACE) return false;
                capturing = true;
                return true;
            }
            if (key == UiKey.TAB) {                                            // Tab 은 포커스 이동(기다림을 끝낸다)
                capturing = false;
                return false;
            }
            if (key == UiKey.ESCAPE) {
                capturing = false;
                return true;
            }
            if (key == UiKey.BACKSPACE || key == UiKey.DELETE) {
                capturing = false;
                set(null);
                return true;
            }
            UiKeyInfo k = doc.currentKey();
            String name = k == null || k.key() == null ? "" : k.key().toLowerCase(java.util.Locale.ROOT);
            if (name.isEmpty() || name.equals("unidentified") || name.equals("shift") || name.equals("control") || name.equals("alt")
                    || name.equals("meta")) {
                return true;                                                   // 수정키만: 계속 기다린다
            }
            if (name.equals(" ")) name = "space";
            if (name.equals("+")) name = "plus";
            if (name.startsWith("arrow")) name = name.substring(5);
            StringBuilder sb = new StringBuilder();
            if (ctrl) sb.append("ctrl+");
            if (k.alt()) sb.append("alt+");
            if (k.meta()) sb.append("meta+");
            if (shift && !(name.length() == 1 && !Character.isLetterOrDigit(name.charAt(0)))) sb.append("shift+");
            sb.append(name);
            capturing = false;
            set(sb.toString());
            return true;
        }

        @Override public boolean charTyped(UiElement e, char c) { return capturing; }   // 기다리는 중의 글자는 삼킨다

        @Override
        public void focusChanged(UiElement e, boolean focused) {
            if (!focused) capturing = false;
        }

        private void set(String v) {
            if (java.util.Objects.equals(v, el.attr("value"))) return;
            el.setAttr("value", v);
            changed();
        }

        boolean capturing() { return capturing; }
    }
}
