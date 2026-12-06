package dev.magyul.betteruiux.core.doc;

import dev.magyul.betteruiux.api.Cursor;
import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.layout.TextStyle;
import dev.magyul.betteruiux.core.xml.UiNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 내장 입력 태그: {@code checkbox radio slider progress textfield scroll tabs select}, 그리고 {@code audio}/{@code video} 의 컨트롤 바.
 * 모두 {@link UiWidget} 이라 모드가 등록하는 커스텀 위젯과 같은 방식으로 그려지고 입력을 받는다.
 * 값은 XML 속성({@code checked value ...})에 그대로 저장되어 {@code query("#id").attr("value")} 로 읽을 수 있고,
 * 바뀌면 {@code onChange} 액션과 {@link UiEvent.Type#CHANGE} 이벤트가 발생한다.
 */
public final class BuiltinWidgets {
    private BuiltinWidgets() {}

    /** 위젯으로 구현된 내장 태그. */
    public static final Set<String> TAGS = Set.of("checkbox", "radio", "slider", "progress", "textfield", "scroll", "tabs", "select", "audio", "video",
            "toggle", "number", "textarea", "color-input", "keybind", "list");

    static boolean has(String tag) { return TAGS.contains(tag); }

    static UiWidget create(UiElement el, UiDocument doc, TextMetrics tm) {
        return switch (el.tag()) {
            case "checkbox" -> new Checkbox(el, doc, tm, false);
            case "radio" -> new Checkbox(el, doc, tm, true);
            case "slider" -> new Slider(el, doc, tm);
            case "progress" -> new Progress(el, doc, tm);
            case "textfield" -> new TextField(el, doc, tm);
            case "scroll", "list" -> new Scroll(el, doc, tm);
            case "tabs" -> new Tabs(el, doc, tm);
            case "select" -> new Select(el, doc, tm);
            case "audio", "video" -> new MediaControls(el, doc, tm);
            case "toggle" -> new MoreWidgets.Toggle(el, doc, tm);
            case "number" -> new MoreWidgets.NumberInput(el, doc, tm);
            case "textarea" -> new MoreWidgets.TextArea(el, doc, tm);
            case "color-input" -> new MoreWidgets.ColorInput(el, doc, tm);
            case "keybind" -> new MoreWidgets.Keybind(el, doc, tm);
            default -> null;
        };
    }

    // ---- 공통 ----

    static final int C_BORDER = 0xFF8A8FA8, C_BORDER_HOT = 0xFFFFFFFF, C_BG = 0xFF101018, C_TEXT = 0xFFFFFFFF, C_DIM = 0xFF888888,
            C_ACCENT = 0xFF55FF55, C_FILL = 0xFF2E5FA8, C_FOCUS = 0xFFFFFF55;

    static void outline(UiGfx g, int x, int y, int w, int h, int c) {
        g.fillRect(x, y, w, 1, c);
        g.fillRect(x, y + h - 1, w, 1, c);
        g.fillRect(x, y, 1, h, c);
        g.fillRect(x + w - 1, y, 1, h, c);
    }

    abstract static class Base implements UiWidget {
        final UiElement el;
        final UiDocument doc;
        final TextMetrics tm;

        /** 내장 위젯은 상자 안(+포커스 테두리 2px)에만 그린다. */
        @Override public int paintOutset() { return 4; }

        /** 내장 입력 위젯은 켜져 있을 때 상자 어디든 왼쪽 누름만 받는다. 아닌 위젯(scroll, tabs, progress, 미디어)은 따로 답한다. */
        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return button == 0 && enabled(); }

        Base(UiElement el, UiDocument doc, TextMetrics tm) {
            this.el = el;
            this.doc = doc;
            this.tm = tm;
        }

        String attr(String name, String def) {
            String v = el.attr(name);
            return v == null ? def : doc.interpolate(v);
        }

        double num(String name, double def) {
            try {
                return Double.parseDouble(attr(name, "").trim());
            } catch (NumberFormatException e) {
                return def;
            }
        }

        boolean flag(String name) { return UiNode.boolAttr(attr(name, null), name, false); }   // lint 의 BOOL 과 같게(code-issues 8.15-3)

        /** {@code checked}: HTML 식({@link UiNode#flagValue}, 결정 D9). 선택자·폼·내레이터와 같게 읽는다. */
        boolean checked() { return UiNode.flagValue(attr("checked", null)); }

        /** {@code readonly}(글자 입력 칸): 캐럿·선택·복사는 되고 고치기(글자, 붙여넣기, 잘라내기, 지우기, IME)만 막는다. HTML 식으로 읽는다. */
        boolean readOnly() { return UiNode.flagValue(attr("readonly", null)); }

        boolean enabled() { return !"false".equalsIgnoreCase(attr("enabled", "true").trim()); }

        LayoutBox box() { return el.box(); }

        int style(String key, int def) { return box() == null ? def : box().style.color(key, def); }

        /** 위젯 강조색: 전용 속성({@code check-color} 등)이 있으면 그것, 없으면 {@code accent-color}, 둘 다 없으면 기본색. */
        int accent(String key, int def) { return style(key, style("accent-color", def)); }

        /** 위젯 글자 스타일: font-size, font-weight, letter-spacing, text-transform 을 따른다(그리기에만 반영, 위젯 크기는 그대로). */
        TextStyle textStyle() { return TextStyle.of(box() == null ? new dev.magyul.betteruiux.core.layout.StyleMap() : box().style, tm); }

        void drawStyled(UiGfx g, String text, int x, int y, int color, boolean shadow) {
            TextStyle ts = textStyle();
            ts.draw(g, ts.transform(text), x, y, color, shadow);
        }

        int styledWidth(String text) {
            TextStyle ts = textStyle();
            return ts.width(ts.transform(text));
        }

        int styledLine() { return textStyle().lineHeight(); }

        boolean focused() { return doc.isFocused(el); }

        void changed() { doc.fireChange(el); }

        static String fmt(double v) {
            if (v == Math.rint(v) && Math.abs(v) < 1e9) return Long.toString((long) v);
            String s = String.format(java.util.Locale.ROOT, "%.3f", v);
            s = s.replaceAll("0+$", "");
            return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
        }
    }

    // ---- checkbox / radio ----

    public static final class Checkbox extends Base {
        private static final int BOX = 10, GAP = 4;
        private final boolean radio;

        Checkbox(UiElement el, UiDocument doc, TextMetrics tm, boolean radio) {
            super(el, doc, tm);
            this.radio = radio;
        }

        private String label() { return attr("text", ""); }

        @Override public int intrinsicWidth() { return BOX + (label().isEmpty() ? 0 : GAP + tm.width(label())); }

        @Override public int intrinsicHeight() { return Math.max(BOX, tm.lineHeight()); }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.POINTER : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean on = checked(), en = enabled();
            int by = y + (h - BOX) / 2;
            int border = !en ? C_DIM : f.hovered() ? C_BORDER_HOT : style("border-color", C_BORDER);
            g.fillRect(x, by, BOX, BOX, border);
            g.fillRect(x + 1, by + 1, BOX - 2, BOX - 2, style("background", C_BG));
            if (on) {
                int c = en ? accent("check-color", C_ACCENT) : C_DIM;
                if (radio) g.fillRect(x + 3, by + 3, BOX - 6, BOX - 6, c);
                else g.fillRect(x + 2, by + 2, BOX - 4, BOX - 4, c);
            }
            if (!label().isEmpty()) {
                drawStyled(g, label(), x + BOX + GAP, y + (h - styledLine()) / 2, en ? style("color", C_TEXT) : C_DIM, true);
            }
            if (focused()) outline(g, x - 2, by - 2, BOX + 4, BOX + 4, C_FOCUS);
        }

        @Override public boolean mousePressed(UiElement e, int x, int y, int button) { return button == 0 && enabled(); }

        @Override
        public void mouseReleased(UiElement e, int x, int y, int button) {
            LayoutBox b = box();
            if (button == 0 && enabled() && b != null && b.contains(x, y)) toggle();
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            if (key != UiKey.ENTER && key != UiKey.SPACE) return false;
            toggle();
            return true;
        }

        /**
         * Space 의 글자는 바꾸지 않고 삼키기만 한다: Space 는 두 백엔드 모두 {@link #keyPressed} 로 와서 이미 바꿨다. SDL 글 입력이 켜져 있으면
         * (포커스를 가진 채 남은 연결 {@code EditBox} 등) 같은 누름의 {@code ' '} 가 뒤따라 와, 전에는 한 번 더 바뀌었다(screen-replace-plan 4.7, code-issues 8.5-27).
         * 삼키는 것은 그 글자가 다른 입력 칸에 들어가지 않게.
         */
        @Override
        public boolean charTyped(UiElement e, char c) { return c == ' '; }

        private void toggle() {
            if (!enabled()) return;
            boolean on = checked();
            if (radio) {
                if (on) return;
                String group = el.attr("group");
                for (UiElement other : doc.queryAll("radio")) {
                    if (other != el && group != null && group.equals(other.attr("group"))) other.setAttr("checked", null);
                }
                el.setAttr("checked", "true");
            } else {
                el.setAttr("checked", on ? null : "true");
            }
            changed();
        }
    }

    // ---- slider ----

    public static final class Slider extends Base {
        private boolean dragging;
        private double startValue;

        Slider(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        private double min() { return num("min", 0); }

        private double max() { return Math.max(min(), num("max", 100)); }

        private double step() { return Math.max(0.0001, num("step", 1)); }

        private double value() { return Math.max(min(), Math.min(max(), num("value", min()))); }

        @Override public int intrinsicWidth() { return 100; }

        @Override public int intrinsicHeight() { return Math.max(12, tm.lineHeight() + 4); }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.POINTER : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean en = enabled();
            double range = max() - min();
            double ratio = range <= 0 ? 0 : (value() - min()) / range;
            g.fillRect(x, y, w, h, !en ? C_DIM : f.hovered() || dragging ? C_BORDER_HOT : style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, style("background", C_BG));
            int fillW = (int) Math.round((w - 2) * ratio);
            g.fillRect(x + 1, y + 1, fillW, h - 2, en ? accent("fill-color", C_FILL) : 0xFF444455);
            int tx = x + 1 + Math.max(0, Math.min(w - 5, fillW - 2));
            g.fillRect(tx, y, 4, h, en ? 0xFFFFFFFF : C_DIM);
            String label = attr("text", "");
            // show-value="false": 글자에 값이 이미 들어 있을 때(바닐라 옵션 슬라이더처럼 "시야: 70") 숫자를 덧붙이지 않는다
            String shown = "false".equalsIgnoreCase(attr("show-value", "true").trim()) ? label : (label.isEmpty() ? "" : label + ": ") + fmt(value());
            drawStyled(g, shown, x + (w - styledWidth(shown)) / 2, y + (h - styledLine()) / 2 + 1, en ? style("color", C_TEXT) : C_DIM, true);
            if (focused()) outline(g, x - 1, y - 1, w + 2, h + 2, C_FOCUS);
        }

        private void setFromX(int mx) {
            LayoutBox b = box();
            if (b == null || b.w <= 2) return;
            double ratio = Math.max(0, Math.min(1, (mx - b.x - 1) / (double) (b.w - 2)));
            double raw = min() + ratio * (max() - min());
            double snapped = min() + Math.round((raw - min()) / step()) * step();
            setValue(snapped);
        }

        private boolean setValue(double v) {
            double clamped = Math.max(min(), Math.min(max(), v));
            if (Math.abs(clamped - value()) < 1e-9 && el.attr("value") != null) return false;
            el.setAttr("value", fmt(clamped));
            return true;
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            dragging = true;
            startValue = value();
            setFromX(x);
            return true;
        }

        @Override public void mouseDragged(UiElement e, int x, int y) { if (dragging) setFromX(x); }

        @Override
        public void mouseReleased(UiElement e, int x, int y, int button) {
            if (!dragging) return;
            dragging = false;
            if (Math.abs(value() - startValue) > 1e-9) changed();
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            double d = switch (key) {
                case LEFT, DOWN -> -step() * (shift ? 10 : 1);
                case RIGHT, UP -> step() * (shift ? 10 : 1);
                case HOME -> min() - value();
                case END -> max() - value();
                default -> Double.NaN;
            };
            if (Double.isNaN(d)) return false;
            if (setValue(value() + d)) changed();
            return true;
        }

        @Override
        public boolean mouseScrolled(UiElement e, int x, int y, double amount) {
            if (!enabled() || !focused()) return false;
            if (setValue(value() + Math.signum(amount) * step())) changed();
            return true;
        }
    }

    // ---- progress ----

    public static final class Progress extends Base {
        Progress(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return false; }   // 표시만 한다

        @Override public int intrinsicWidth() { return 100; }

        @Override public int intrinsicHeight() { return attr("text", "").isEmpty() ? 8 : Math.max(10, tm.lineHeight() + 2); }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            double min = num("min", 0), max = Math.max(min + 1e-9, num("max", 100)), v = Math.max(min, Math.min(max, num("value", min)));
            double ratio = (v - min) / (max - min);
            g.fillRect(x, y, w, h, style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, style("background", C_BG));
            g.fillRect(x + 1, y + 1, (int) Math.round((w - 2) * ratio), h - 2, accent("bar-color", C_ACCENT));
            String label = attr("text", "");
            if (!label.isEmpty()) drawStyled(g, label, x + (w - styledWidth(label)) / 2, y + (h - styledLine()) / 2 + 1, style("color", C_TEXT), true);
        }
    }

    // ---- textfield ----

    public static final class TextField extends Base {
        private final TextEditModel model = new TextEditModel();
        private boolean loaded, dragging;
        private int viewStart, textX;
        private long lastClick;
        private int lastClickIndex = -1;

        TextField(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        /** 입력 글자의 폭: font-size / font-weight / letter-spacing 을 반영(text-transform 은 제외). */
        private int tw(String text) { return textStyle().width(text); }

        private int maxLen() { return (int) Math.max(1, num("maxlength", 256)); }

        /** 이 위젯이 마지막으로 쓰거나 읽은 value. 속성이 이것과 다르면 바깥(스크립트, 바인딩, Java API)이 바꾼 것이다. */
        private String synced;

        /**
         * XML 의 value 가 바뀌었으면 모델에 반영한다. 포커스가 있어도 바깥에서 바꾼 값은 받는다(Enter 로 보낸 뒤 스크립트가 칸을 비우는 경우).
         * 사용자가 친 글자는 곧바로 속성에 쓰이므로({@link #commit}) 덮어쓰지 않는다.
         */
        private void sync() {
            String v = el.attr("value");
            if (v == null) v = "";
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

        @Override public int intrinsicWidth() { return 120; }

        @Override public int intrinsicHeight() { return styledLine() + 6; }

        @Override public boolean focusable() { return enabled(); }

        /** {@code readonly} 칸은 글자 키를 받지 않는다: 바닐라 {@code EditBox} 의 {@code canConsumeInput}(고칠 수 없으면 false)과 같다. */
        @Override public boolean acceptsText() { return !readOnly(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.TEXT : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            sync();
            boolean foc = focused(), en = enabled();
            g.fillRect(x, y, w, h, foc ? C_BORDER_HOT : f.hovered() && en ? 0xFFC0C4D8 : style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, en ? style("background", 0xFF000000) : 0xFF1A1A22);
            String s = model.text();
            int maxW = w - 8, cur = model.cursor();
            viewStart = Math.min(viewStart, cur);
            while (viewStart < cur && tw(s.substring(viewStart, cur)) > maxW) viewStart++;
            int end = s.length();
            while (end > cur && tw(s.substring(viewStart, end)) > maxW) end--;
            textX = x + 4;
            int ty = y + (h - styledLine()) / 2 + 1;
            if (s.isEmpty() && !foc) {
                String ph = attr("placeholder", "");
                if (!ph.isEmpty()) textStyle().draw(g, ph, textX, ty, C_DIM, false);
                return;
            }
            if (foc && model.hasSelection()) {
                int a = Math.max(viewStart, model.selStart()), b = Math.min(end, model.selEnd());
                if (b > a) {
                    int x1 = textX + tw(s.substring(viewStart, a)), x2 = textX + tw(s.substring(viewStart, b));
                    g.fillRect(x1, y + 2, x2 - x1, h - 4, 0xFF3A62B0);
                }
            }
            textStyle().draw(g, s.substring(viewStart, end), textX, ty, en ? style("color", C_TEXT) : C_DIM, false);   // text-transform 은 편집 중 글자 위치가 어긋나지 않게 적용하지 않는다
            if (foc && (f.nowMillis() / 500) % 2 == 0) {
                g.fillRect(textX + tw(s.substring(viewStart, cur)), y + 2, 1, h - 4, C_TEXT);
            }
        }

        /** 화면 x 에 가장 가까운 글자 사이. */
        private int indexAt(int mx) {
            String s = model.text();
            int rel = mx - textX, best = viewStart, prev = 0;
            for (int i = viewStart + 1; i <= s.length(); i++) {
                int w = tw(s.substring(viewStart, i));
                if (rel < w) return (rel - prev < w - rel) ? i - 1 : i;
                prev = w;
                best = i;
            }
            return best;
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            sync();
            doc.focus(el);
            int idx = indexAt(x);
            long now = System.nanoTime();
            boolean dbl = now - lastClick < 350_000_000L && Math.abs(idx - lastClickIndex) <= 1;
            lastClick = now;
            lastClickIndex = idx;
            if (dbl) {
                model.selectWordAt(idx);
            } else {
                model.placeCursor(idx, false);
                dragging = true;
            }
            return true;
        }

        @Override public void mouseDragged(UiElement e, int x, int y) { if (dragging) model.placeCursor(indexAt(x), true); }

        @Override public void mouseReleased(UiElement e, int x, int y, int button) { dragging = false; }

        /**
         * {@code readonly} 이면 고치는 키(Backspace, Delete, Ctrl+X, Ctrl+V)는 받기만 하고 글을 바꾸지 않는다(HTML 처럼 잘라내기는 복사도 하지 않는다).
         * 캐럿 이동·선택·Ctrl+A·Ctrl+C·Enter(보내기)는 그대로 된다. 전에는 {@code readonly} 가 {@code :read-only} 선택자만 바꿨다(code-issues {@code 3.1-readonly}).
         */
        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            sync();
            boolean edited = false, ro = readOnly();
            switch (key) {
                case ENTER -> {
                    commit();
                    doc.fireSubmit(el);
                    return true;
                }
                case BACKSPACE -> edited = !ro && model.backspace(ctrl);
                case DELETE -> edited = !ro && model.delete(ctrl);
                case LEFT -> model.left(shift, ctrl);
                case RIGHT -> model.right(shift, ctrl);
                case HOME -> model.home(shift);
                case END -> model.end(shift);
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
            return true;
        }

        /** {@code readonly} 칸은 글자를 받지 않는다(넘겨서 호스트가 바닐라 키로 쓴다: 고칠 수 없는 {@code EditBox} 와 같다). */
        @Override
        public boolean charTyped(UiElement e, char c) {
            if (c < 32 || c == 127 || readOnly()) return false;
            sync();
            if (model.insert(String.valueOf(c), maxLen())) commit();
            return true;
        }

        /** 글 입력(IME)은 고칠 수 있는 칸에서만 켠다: {@code readonly} 칸에 조합창이 뜨지 않게. */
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
            LayoutBox b = box();
            if (b == null) return null;
            String s = model.text();
            int cur = Math.min(model.cursor(), s.length()), start = Math.min(viewStart, cur);
            return new int[] {textX + tw(s.substring(start, cur)), b.y, b.h};
        }
    }

    // ---- scroll (스크롤 컨테이너: 세로, direction="horizontal" 이면 가로) ----

    public static final class Scroll extends Base {
        private static final int STEP = 12;

        /** 막대 굵기: {@code scrollbar-width: auto(4) | thin(2) | none(0) | <px>}. */
        private int barW() {
            LayoutBox b = box();
            return b == null ? 4 : barW(b.style);
        }

        private static int barW(dev.magyul.betteruiux.core.layout.StyleMap s) {
            String v = s.get("scrollbar-width");
            if (v == null) return 4;
            return switch (v.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "auto" -> 4;
                case "thin" -> 2;
                case "none" -> 0;
                default -> Math.max(0, Math.min(32, s.integer("scrollbar-width", 4)));
            };
        }

        /** 내용 옆에 비워 둘 폭(막대 + 1px). 막대가 없으면 0. 레이아웃 중에 불리므로 그 상자의 스타일을 받는다. */
        public static int barSpace(dev.magyul.betteruiux.core.layout.StyleMap s) { return barW(s) > 0 ? barW(s) + 1 : 0; }

        /** {@code scrollbar-color: <손잡이> <바탕>} (하나만 쓰면 손잡이). */
        private int[] barColors() {
            int thumb = 0xC0C0C4D8, track = 0x40000000;
            LayoutBox b = box();
            String v = b == null ? null : b.style.get("scrollbar-color");
            if (v != null && !v.trim().equalsIgnoreCase("auto")) {
                List<String> t = dev.magyul.betteruiux.core.style.CssMath.tokens(v);
                if (!t.isEmpty()) thumb = dev.magyul.betteruiux.core.layout.Colors.parse(t.get(0), thumb);
                if (t.size() > 1) track = dev.magyul.betteruiux.core.layout.Colors.parse(t.get(1), track);
            }
            return new int[] {thumb, track};
        }
        private int scrollY, contentH, viewH;
        private boolean dragBar;
        private int dragGrab;

        Scroll(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        @Override public boolean container() { return true; }

        /** {@code direction="horizontal"}: 자식을 가로로 놓고 가로로 스크롤한다(막대는 아래, 휠도 가로). */
        public boolean horizontal() {
            String d = el.attr("direction");
            return d != null && (d.trim().equalsIgnoreCase("horizontal") || d.trim().equalsIgnoreCase("row") || d.trim().equalsIgnoreCase("x"));
        }

        /** 스크롤 위치(축 방향: 세로면 y, 가로면 x). */
        public int scrollY() { return scrollY; }

        /** 스크롤 위치를 정한다(다음 레이아웃에서 범위 안으로 보정된다). */
        public void setScrollY(int v) { scrollY = Math.max(0, v); }

        /** 내용이 보이는 높이보다 길어 스크롤할 수 있는지. */
        public boolean canScroll() { return scrollable(); }

        /** 위치를 dy 만큼 옮긴다(양수 = 아래로). 실제로 움직였으면 true. */
        public boolean scrollBy(int dy) {
            int before = scrollY;
            setScroll(scrollY + dy);
            return scrollY != before;
        }

        /** 레이아웃이 알려 주는 내용/보이는 높이. 스크롤 위치를 범위 안으로 되돌린다. */
        public void setContent(int contentH, int viewH) {
            this.contentH = contentH;
            this.viewH = viewH;
            scrollY = Math.max(0, Math.min(scrollY, Math.max(0, contentH - viewH)));
        }

        private boolean scrollable() { return contentH > viewH && viewH > 0; }

        private void setScroll(int v) {
            int clamped = Math.max(0, Math.min(v, Math.max(0, contentH - viewH)));
            if (clamped == scrollY) return;
            scrollY = clamped;
            doc.markPlaceDirty();                    // 스크롤은 자식 위치만 바꾼다
        }

        private int thumbH() { return Math.max(10, (int) ((long) viewH * viewH / Math.max(1, contentH))); }

        @Override public void paint(UiGfx g, int x, int y, int w, int h, Frame f) { }

        @Override
        public void paintOver(UiGfx g, int x, int y, int w, int h, Frame f) {
            if (!scrollable()) return;
            int bw = barW();
            if (bw <= 0) return;
            int[] colors = barColors();
            int inset = bw >= 3 ? 1 : 0;
            int length = horizontal() ? w : h;                               // 막대가 놓이는 변의 길이
            int th = thumbH(), range = Math.max(1, length - th), maxScroll = Math.max(1, contentH - viewH);
            int at = range * scrollY / maxScroll;
            int thumb = dragBar ? 0xFFFFFFFF : colors[0];
            if (horizontal()) {
                g.fillRect(x, y + h - bw, w, bw, colors[1]);
                g.fillRect(x + at, y + h - bw + inset, th, bw - 2 * inset, thumb);
            } else {
                g.fillRect(x + w - bw, y, bw, h, colors[1]);
                g.fillRect(x + w - bw + inset, y + at, bw - 2 * inset, th, thumb);
            }
        }

        @Override public Cursor cursor() { return null; }

        @Override
        public boolean mouseScrolled(UiElement e, int x, int y, double amount) {
            if (!scrollable()) return false;
            int before = scrollY;
            setScroll(scrollY - (int) Math.signum(amount) * STEP);
            return scrollY != before || true;
        }

        /** 스크롤 막대 위의 왼쪽 누름만 받는다: 몸통의 누름은 안의 요소(또는 그 바깥)의 것이다. */
        @Override
        public boolean takesPress(UiElement e, int x, int y, int button) {
            LayoutBox b = box();
            if (button != 0 || b == null || !scrollable() || barW() <= 0) return false;
            return horizontal() ? y >= b.y + b.h - barW() - 1 : x >= b.x + b.w - barW() - 1;
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (!takesPress(e, x, y, button)) return false;
            LayoutBox b = box();
            boolean hz = horizontal();
            int length = hz ? b.w : b.h, start = hz ? b.x : b.y, p = hz ? x : y;
            int th = thumbH(), range = Math.max(1, length - th), maxScroll = Math.max(1, contentH - viewH);
            int tStart = start + range * scrollY / maxScroll;
            dragBar = true;
            dragGrab = p >= tStart && p < tStart + th ? p - tStart : th / 2;
            drag(p);
            return true;
        }

        private void drag(int p) {
            LayoutBox b = box();
            if (b == null) return;
            boolean hz = horizontal();
            int length = hz ? b.w : b.h, start = hz ? b.x : b.y;
            int th = thumbH(), range = Math.max(1, length - th), maxScroll = Math.max(1, contentH - viewH);
            setScroll(Math.round((float) (p - dragGrab - start) * maxScroll / range));
        }

        @Override public void mouseDragged(UiElement e, int x, int y) { if (dragBar) drag(horizontal() ? x : y); }

        @Override public void mouseReleased(UiElement e, int x, int y, int button) { dragBar = false; }
    }

    // ---- tabs ----

    public static final class Tabs extends Base {
        private int active;

        Tabs(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        @Override public boolean container() { return true; }

        public int headerHeight() { return tm.lineHeight() + 7; }

        private List<UiElement> tabs() {
            List<UiElement> r = new ArrayList<>();
            for (UiElement c : el.children()) if (c.tag().equals("tab")) r.add(c);
            return r;
        }

        /** 머리글 안의 x(요소 왼쪽 기준)에 있는 탭 번호, 없으면 -1. */
        public int tabAt(int relX) {
            List<UiElement> tabs = tabs();
            for (int i = 0; i < tabs.size(); i++) {
                int[] s = slot(i);
                if (relX >= s[0] && relX < s[0] + s[1]) return i;
            }
            return -1;
        }

        /** 보이는 탭을 정한다(에디터가 선택한 요소가 있는 탭을 보여 줄 때). */
        public void setActive(int i) {
            active = Math.max(0, i);
            doc.markDirty();
        }

        /** 지금 보이는 탭 번호(범위 안으로 보정). */
        public int active() {
            int n = tabs().size();
            return n == 0 ? 0 : Math.max(0, Math.min(active, n - 1));
        }

        private String title(UiElement tab, int i) {
            String t = tab.attr("title");
            if (t == null) t = tab.id();
            return t == null ? I18n.tr("better_uiux.doc.tab_default", i + 1) : doc.interpolate(t);
        }

        private int[] slot(int i) {
            int x = 0;
            List<UiElement> tabs = tabs();
            for (int k = 0; k < i; k++) x += tm.width(title(tabs.get(k), k)) + 14;
            return new int[] {x, tm.width(title(tabs.get(i), i)) + 14};
        }

        @Override public boolean focusable() { return false; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            List<UiElement> tabs = tabs();
            int hh = headerHeight();
            g.fillRect(x, y + hh - 1, w, 1, C_BORDER);
            for (int i = 0; i < tabs.size(); i++) {
                int[] s = slot(i);
                boolean on = i == active(), hot = f.hovered() && f.mouseY() >= y && f.mouseY() < y + hh && f.mouseX() >= x + s[0] && f.mouseX() < x + s[0] + s[1];
                g.fillRect(x + s[0], y, s[1], hh, on ? 0xFF3A3F55 : hot ? 0xFF2A2D3E : 0xFF1A1C28);
                g.fillRect(x + s[0], y, s[1], 1, on ? C_ACCENT : C_BORDER);
                drawStyled(g, title(tabs.get(i), i), x + s[0] + 7, y + (hh - styledLine()) / 2 + 1, on ? style("color", C_TEXT) : C_DIM, true);
            }
        }

        /** 왼쪽 누름 아래의 머리글 탭 번호, 없으면 -1(머리글 밖, 탭 사이 빈 곳, 본문). */
        private int tabUnder(int x, int y, int button) {
            LayoutBox b = box();
            if (button != 0 || b == null || y >= b.y + headerHeight()) return -1;
            return tabAt(x - b.x);
        }

        @Override public boolean takesPress(UiElement e, int x, int y, int button) { return tabUnder(x, y, button) >= 0; }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            int i = tabUnder(x, y, button);
            if (i < 0) return false;
            if (i != active()) {
                active = i;
                doc.markDirty();
                changed();
            }
            return true;
        }

        @Override public Cursor cursor() { return null; }

        @Override
        public boolean mouseScrolled(UiElement e, int x, int y, double amount) { return false; }
    }

    // ---- select (드롭다운) ----

    public static final class Select extends Base {
        private boolean open;
        private int hoverRow = -1, keyRow = -1;

        Select(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        /** 보여 줄 문구들({@code options}). {@code {t:키}} 로 번역할 수 있다. */
        private List<String> options() { return list("options"); }

        /**
         * 문구마다의 값({@code values}): {@code value} 속성에는 이 값이 들어간다. 문구를 번역해도 값(스크립트/서버가 읽는 것)은 그대로다.
         * {@code values} 가 없거나 개수가 다르면 문구가 곧 값이다.
         */
        private List<String> values() {
            List<String> labels = options();
            if (el.attr("values") == null) return labels;
            List<String> v = list("values");
            return v.size() == labels.size() ? v : labels;
        }

        private List<String> list(String name) {
            List<String> r = new ArrayList<>();
            for (String s : attr(name, "").split(",")) if (!s.isBlank()) r.add(s.trim());
            return r;
        }

        /** 지금 값에 해당하는 문구(값 목록에 없으면 값 그대로). */
        private String display() {
            String v = attr("value", "");
            int i = values().indexOf(v);
            List<String> labels = options();
            return i >= 0 && i < labels.size() ? labels.get(i) : v;
        }

        private int rowH() { return styledLine() + 4; }

        @Override
        public int intrinsicWidth() {
            int w = styledWidth(display());
            for (String o : options()) w = Math.max(w, styledWidth(o));
            return w + 22;
        }

        @Override public int intrinsicHeight() { return styledLine() + 6; }

        @Override public boolean focusable() { return enabled(); }

        @Override public Cursor cursor() { return enabled() ? Cursor.POINTER : null; }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            boolean en = enabled();
            g.fillRect(x, y, w, h, !en ? C_DIM : f.hovered() || open ? C_BORDER_HOT : style("border-color", C_BORDER));
            g.fillRect(x + 1, y + 1, w - 2, h - 2, style("background", 0xFF202230));
            String v = display();
            drawStyled(g, v.isEmpty() ? attr("placeholder", "") : v, x + 5, y + (h - styledLine()) / 2 + 1, v.isEmpty() || !en ? C_DIM : style("color", C_TEXT), false);
            g.drawText(open ? "^" : "v", x + w - 10, y + (h - tm.lineHeight()) / 2 + 1, C_DIM, false);
            if (focused()) outline(g, x - 1, y - 1, w + 2, h + 2, C_FOCUS);
        }

        private int[] popupRect() {
            LayoutBox b = box();
            if (b == null) return new int[] {0, 0, 0, 0};
            int h = options().size() * rowH() + 2, y = b.y + b.h;
            if (y + h > doc.viewHeight() && b.y - h >= 0) y = b.y - h;
            return new int[] {b.x, y, b.w, h};
        }

        @Override public boolean popupOpen() { return open; }

        @Override
        public void paintPopup(UiGfx g, Frame f) {
            if (!open) return;
            int[] r = popupRect();
            List<String> opts = options(), vals = values();
            g.fillRect(r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, C_BORDER_HOT);
            g.fillRect(r[0], r[1], r[2], r[3], 0xFF161820);
            hoverRow = -1;
            for (int i = 0; i < opts.size(); i++) {
                int ry = r[1] + 1 + i * rowH();
                boolean hot = f.mouseX() >= r[0] && f.mouseX() < r[0] + r[2] && f.mouseY() >= ry && f.mouseY() < ry + rowH();
                if (hot) hoverRow = i;
                if (hot || i == keyRow) g.fillRect(r[0], ry, r[2], rowH(), 0xFF3A4A80);
                else if (vals.get(i).equals(attr("value", ""))) g.fillRect(r[0], ry, r[2], rowH(), 0xFF262A40);
                drawStyled(g, opts.get(i), r[0] + 5, ry + 2 + (rowH() - 4 - styledLine()) / 2 + 1, C_TEXT, false);
            }
        }

        @Override
        public boolean popupPressed(UiElement e, int x, int y) {
            int[] r = popupRect();
            if (x < r[0] || x >= r[0] + r[2] || y < r[1] || y >= r[1] + r[3]) return false;
            int row = (y - r[1] - 1) / rowH();
            List<String> opts = values();
            if (row >= 0 && row < opts.size()) choose(opts.get(row));
            return true;
        }

        @Override public void closePopup() { open = false; }

        @Override
        public boolean popupKey(UiElement e, UiKey key) {
            List<String> opts = values();
            if (opts.isEmpty()) {
                open = false;
                return true;
            }
            int cur = keyRow >= 0 ? keyRow : Math.max(0, opts.indexOf(attr("value", "")));
            switch (key) {
                case UP -> keyRow = Math.max(0, cur - 1);
                case DOWN -> keyRow = Math.min(opts.size() - 1, cur + 1);
                case ENTER, SPACE -> {
                    choose(opts.get(cur));
                    open = false;
                }
                case ESCAPE -> open = false;
                default -> { return true; }
            }
            return true;
        }

        private void choose(String v) {
            if (!v.equals(el.attr("value"))) {
                el.setAttr("value", v);
                changed();
            }
        }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !enabled()) return false;
            open = true;
            keyRow = -1;
            doc.openPopup(el);
            return true;
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            List<String> opts = values();
            if (opts.isEmpty()) return false;
            int cur = opts.indexOf(attr("value", ""));
            switch (key) {
                case UP -> choose(opts.get(Math.max(0, cur <= 0 ? 0 : cur - 1)));
                case DOWN -> choose(opts.get(Math.min(opts.size() - 1, cur + 1)));
                case ENTER, SPACE -> {
                    open = true;
                    keyRow = Math.max(0, cur);
                    doc.openPopup(el);
                }
                default -> { return false; }
            }
            return true;
        }
    }

    // ---- audio / video 컨트롤 바 ----

    /**
     * {@code controls} 속성이 있는 {@code <audio>}/{@code <video>} 의 컨트롤 바: [재생/일시정지][스피커][볼륨 게이지][시간][진행 바][전체 화면(영상)].
     * {@code <audio>} 는 막대 자체가 요소이고, {@code <video>} 는 영상 아래쪽에 겹쳐(마우스를 올렸거나 멈췄을 때) 그린다.
     * 재생 상태는 {@link UiDocument.MediaHost} 가 알려 주고, 음소거/볼륨은 요소 속성({@code muted}, {@code volume})으로 바꾼다.
     * 볼륨 게이지는 스피커 위에 마우스를 올리면 펼쳐진다(F10g-1). 끌어서 0~1, 0 보다 크게 올리면 음소거가 풀린다.
     * 영상의 전체 화면 버튼은 그 영상을 화면 전체(문서 맨 위, 검은 바탕, 비율 유지)로 그린다. Esc·버튼·{@code f} 로 돌아온다.
     *
     * <p>키(포커스가 있을 때): Space/Enter 재생·멈춤, ←/→ 5초, ↑/↓ 볼륨 0.1, Home/End 처음/끝, {@code m} 음소거, {@code k} 재생·멈춤, {@code f} 전체 화면. 휠(스피커·게이지 위) 볼륨.
     */
    public static final class MediaControls extends Base {
        static final int BTN = 14, MIN_TRACK = 20, VOL_W = 40;
        private boolean dragging, volDragging, volOpen;
        private double dragRatio = -1;

        MediaControls(UiElement el, UiDocument doc, TextMetrics tm) { super(el, doc, tm); }

        private boolean video() { return "video".equals(el.tag()); }

        /** {@code controls} 가 있고 끄는 값이 아니다. */
        boolean controls() { return MediaAttrs.flag(el.attr("controls"), false); }

        /** 이 영상이 지금 전체 화면인가. */
        boolean fullscreen() { return video() && doc.fullscreenNode() == el.node(); }

        int barH() { return Math.max(BTN, styledLine() + 5); }

        @Override public int intrinsicWidth() { return video() ? 0 : 160; }

        @Override public int intrinsicHeight() { return video() ? 0 : barH(); }

        @Override public boolean focusable() { return controls() && enabled(); }

        @Override public Cursor cursor() { return controls() ? Cursor.POINTER : null; }

        private UiDocument.MediaState state() {
            UiDocument.MediaHost h = doc.mediaHost();
            return h == null ? null : h.state(el.node());
        }

        private void control(String action, double value) {
            UiDocument.MediaHost h = doc.mediaHost();
            if (h != null) h.control(el.node(), action, value);
        }

        /** 막대 영역 {x, y, w, h}. 영상이면 아래쪽. */
        private int[] bar(int x, int y, int w, int h) {
            int bh = Math.min(h, barH());
            return video() ? new int[] {x, y + h - bh, w, bh} : new int[] {x, y, w, h};
        }

        private boolean barVisible(UiDocument.MediaState st, boolean hovered) {
            if (!video()) return true;
            return hovered || dragging || volDragging || focused() || st == null || !st.playing();
        }

        static String time(long ms) {
            long s = Math.max(0, ms) / 1000;
            long h = s / 3600, m = s / 60 % 60, sec = s % 60;
            return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(java.util.Locale.ROOT, "%d:%02d", m, sec);
        }

        /**
         * 막대 안의 구역. 볼륨 게이지는 펼쳤을 때만 폭이 있고({@code volW} 0 이면 닫힘), 전체 화면 버튼은 영상만({@code fsX} -1 이면 없음).
         * 진행 바가 너무 좁으면 시간 글자를 뺀다.
         */
        public record Layout(int playX, int muteX, int volX, int volW, int timeX, String time, int trackX, int trackW, int fsX) {}

        public Layout layout(int[] r, UiDocument.MediaState st) {
            int pad = 2;
            int playX = r[0] + pad, muteX = playX + BTN + 2;
            int fsX = video() ? r[0] + r[2] - pad - BTN : -1;
            int right = fsX >= 0 ? fsX - 4 : r[0] + r[2] - pad;
            int volX = muteX + BTN + 2, volW = volOpen || volDragging ? VOL_W : 0;
            String t;
            if (st == null) t = "";
            else if (st.failed()) t = I18n.tr("better_uiux.media.controls.error");
            else if (!st.ready()) t = "...";
            else {
                long pos = dragging && dragRatio >= 0 ? Math.round(dragRatio * st.durationMs()) : st.positionMs();
                t = time(pos) + (st.durationMs() > 0 ? " / " + time(st.durationMs()) : "");
            }
            int timeX = volX + volW + (volW > 0 ? 4 : 2);
            int tw = t.isEmpty() ? 0 : styledWidth(t) + 6;
            int trackX = timeX + tw, trackW = right - trackX;
            if (trackW < MIN_TRACK) {                                      // 좁다: 시간을 빼고 진행 바만
                t = "";
                trackX = timeX;
                trackW = right - trackX;
            }
            return new Layout(playX, muteX, volX, volW, timeX, t, trackX, Math.max(0, trackW), fsX);
        }

        @Override
        public void paint(UiGfx g, int x, int y, int w, int h, Frame f) {
            if (!controls() || fullscreen() && !painting) return;           // 전체 화면이면 문서 맨 위에서 따로 그린다(paintFullscreen)
            UiDocument.MediaState st = state();
            if (!barVisible(st, f.hovered())) {
                volOpen = false;
                return;
            }
            int[] r = bar(x, y, w, h);
            if (r[2] < BTN * 3 + 8 || r[3] < 6) return;
            boolean en = enabled() && st != null && st.ready() && !st.failed();
            g.fillRect(r[0], r[1], r[2], r[3], video() ? 0xB0101018 : style("background", C_BG));
            if (!video()) outline(g, r[0], r[1], r[2], r[3], f.hovered() || dragging ? C_BORDER_HOT : style("border-color", C_BORDER));
            Layout l = layout(r, st);
            int fg = en ? style("color", C_TEXT) : C_DIM;
            int cy = r[1] + r[3] / 2;
            if (st != null && st.playing()) {                               // 멈춤 ❚❚
                g.fillRect(l.playX() + 3, cy - 4, 3, 9, fg);
                g.fillRect(l.playX() + 8, cy - 4, 3, 9, fg);
            } else {                                                        // 재생 ▶ (세로줄로)
                for (int i = 0; i < 5; i++) g.fillRect(l.playX() + 4 + i, cy - 4 + i, 1, 9 - 2 * i, fg);
            }
            boolean muted = st != null ? st.muted() : MediaAttrs.flag(el.attr("muted"), video());
            float vol = st == null ? MediaAttrs.volume(el.attr("volume")) : st.volume();
            int mx = l.muteX();                                             // 스피커
            g.fillRect(mx + 2, cy - 2, 3, 5, fg);
            for (int i = 0; i < 4; i++) g.fillRect(mx + 5 + i, cy - 2 - i, 1, 5 + 2 * i, fg);
            if (muted || vol <= 0) {
                for (int i = 0; i < 5; i++) {
                    g.fillRect(mx + 10 + i, cy - 2 + i, 1, 1, 0xFFFF5555);
                    g.fillRect(mx + 14 - i, cy - 2 + i, 1, 1, 0xFFFF5555);
                }
            } else {
                int bars = vol < 0.34f ? 1 : vol < 0.67f ? 2 : 3;
                for (int i = 0; i < bars; i++) g.fillRect(mx + 10 + 2 * i, cy - 1 - i, 1, 3 + 2 * i, fg);
            }
            if (l.volW() > 0) {                                             // 볼륨 게이지
                int vy = cy - 1;
                g.fillRect(l.volX(), vy, l.volW(), 3, 0xFF3A3F55);
                int vw = Math.round(l.volW() * (muted ? 0 : Math.max(0, Math.min(1, vol))));
                g.fillRect(l.volX(), vy, vw, 3, en ? accent("fill-color", C_FILL) : 0xFF444455);
                g.fillRect(l.volX() + Math.max(0, Math.min(l.volW() - 3, vw - 1)), cy - 3, 3, 7, fg);
            }
            if (!l.time().isEmpty()) drawStyled(g, l.time(), l.timeX(), cy - styledLine() / 2 + 1, fg, true);
            if (l.trackW() > 0) {
                int ty = cy - 1;
                g.fillRect(l.trackX(), ty, l.trackW(), 3, 0xFF3A3F55);
                double ratio = dragging && dragRatio >= 0 ? dragRatio
                        : st == null || st.durationMs() <= 0 ? 0 : Math.min(1, st.positionMs() / (double) st.durationMs());
                int fillW = (int) Math.round(l.trackW() * ratio);
                g.fillRect(l.trackX(), ty, fillW, 3, en ? accent("fill-color", C_FILL) : 0xFF444455);
                int kx = l.trackX() + Math.max(0, Math.min(l.trackW() - 3, fillW - 1));
                g.fillRect(kx, cy - 3, 3, 7, fg);
            }
            if (l.fsX() >= 0) paintFullscreenIcon(g, l.fsX(), cy, fg, fullscreen());
            if (focused()) outline(g, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, C_FOCUS);
            // 다음 프레임의 게이지: 스피커·게이지 위에 마우스가 있으면 펼친다(펼친 뒤의 폭으로 판단해 깜박이지 않게)
            boolean overBar = f.mouseY() >= r[1] && f.mouseY() < r[1] + r[3];
            volOpen = overBar && f.mouseX() >= l.muteX() && f.mouseX() < l.muteX() + BTN + 2 + VOL_W + 4;
        }

        /** 전체 화면 아이콘: 네 모서리 꺾쇠(전체 화면이면 안쪽으로). */
        private static void paintFullscreenIcon(UiGfx g, int x, int cy, int c, boolean in) {
            int l = x + 3, r = x + 10, t = cy - 4, b = cy + 3;
            int k = 3;
            if (!in) {
                g.fillRect(l, t, k, 1, c); g.fillRect(l, t, 1, k, c);
                g.fillRect(r - k + 1, t, k, 1, c); g.fillRect(r, t, 1, k, c);
                g.fillRect(l, b, k, 1, c); g.fillRect(l, b - k + 1, 1, k, c);
                g.fillRect(r - k + 1, b, k, 1, c); g.fillRect(r, b - k + 1, 1, k, c);
            } else {
                g.fillRect(l, t + k - 1, k, 1, c); g.fillRect(l + k - 1, t, 1, k, c);
                g.fillRect(r - k + 1, t + k - 1, k, 1, c); g.fillRect(r - k + 1, t, 1, k, c);
                g.fillRect(l, b - k + 1, k, 1, c); g.fillRect(l + k - 1, b - k + 1, 1, k, c);
                g.fillRect(r - k + 1, b - k + 1, k, 1, c); g.fillRect(r - k + 1, b - k + 1, 1, k, c);
            }
        }

        /** {@link #paintFullscreenBar} 가 그리는 중(전체 화면이면 보통 그리기에서는 막대를 그리지 않는다). */
        private boolean painting;

        /** 전체 화면의 컨트롤 바(문서가 화면 전체 영상 위에 부른다). 막대는 화면 아래에 붙는다. */
        public void paintFullscreenBar(UiGfx g, int vw, int vh, Frame f) {
            painting = true;
            try {
                paint(g, 0, 0, vw, vh, f);
            } finally {
                painting = false;
            }
        }

        private int[] barOfBox() {
            if (fullscreen()) return bar(0, 0, doc.viewWidth(), doc.viewHeight());   // 전체 화면: 문서 좌표 그대로 화면 아래
            LayoutBox b = box();
            return b == null ? null : bar(b.x, b.y, b.w, b.h);
        }

        /** 조작 막대 위, 영상이면 화면 어디든(누르면 재생/멈춤) 왼쪽 누름을 받는다. */
        @Override
        public boolean takesPress(UiElement e, int x, int y, int button) {
            if (button != 0 || !controls() || !enabled()) return false;
            int[] r = barOfBox();
            return r != null && (video() || inBar(r, x, y));
        }

        private static boolean inBar(int[] r, int x, int y) { return y >= r[1] && y < r[1] + r[3] && x >= r[0] && x < r[0] + r[2]; }

        @Override
        public boolean mousePressed(UiElement e, int x, int y, int button) {
            if (button != 0 || !controls() || !enabled()) return false;
            UiDocument.MediaState st = state();
            int[] r = barOfBox();
            if (r == null) return false;
            boolean inBar = inBar(r, x, y);
            if (!inBar) {                                                  // 영상 위를 누르면 재생/멈춤(브라우저와 같다)
                if (video()) {
                    toggle(st);
                    return true;
                }
                return false;
            }
            Layout l = layout(r, st);
            if (x < l.playX() + BTN) {
                toggle(st);
            } else if (x < l.muteX() + BTN) {
                toggleMute(st);
            } else if (l.volW() > 0 && x >= l.volX() - 2 && x < l.volX() + l.volW() + 2) {
                volDragging = true;
                setVolume(volRatioAt(l, x));
            } else if (l.fsX() >= 0 && x >= l.fsX()) {
                doc.toggleFullscreen(el.node());
            } else if (l.trackW() > 0 && x >= l.trackX() - 2 && x < l.trackX() + l.trackW() + 2 && st != null && st.durationMs() > 0) {
                dragging = true;
                dragRatio = ratioAt(l, x);
            }
            return true;
        }

        private static double ratioAt(Layout l, int x) { return Math.max(0, Math.min(1, (x - l.trackX()) / (double) Math.max(1, l.trackW()))); }

        private static double volRatioAt(Layout l, int x) { return Math.max(0, Math.min(1, (x - l.volX()) / (double) Math.max(1, l.volW()))); }

        /** 볼륨을 바꾼다(0~1, 0.05 단위). 0 보다 크게 올리면 음소거를 푼다. */
        private void setVolume(double v) {
            double c = Math.round(Math.max(0, Math.min(1, v)) * 20) / 20.0;
            el.setAttr("volume", fmt(c));
            UiDocument.MediaState st = state();
            boolean muted = st != null ? st.muted() : MediaAttrs.flag(el.attr("muted"), video());
            if (c > 0 && muted) el.setAttr("muted", "false");
        }

        @Override
        public void mouseDragged(UiElement e, int x, int y) {
            int[] r = barOfBox();
            if (r == null) return;
            if (volDragging) {
                setVolume(volRatioAt(layout(r, state()), x));
                return;
            }
            if (dragging) dragRatio = ratioAt(layout(r, state()), x);
        }

        @Override
        public void mouseReleased(UiElement e, int x, int y, int button) {
            if (volDragging) {
                volDragging = false;
                return;
            }
            if (!dragging) return;
            dragging = false;
            UiDocument.MediaState st = state();
            if (st != null && st.durationMs() > 0 && dragRatio >= 0) control("seek", dragRatio * st.durationMs());   // 끌기가 끝날 때 한 번만 옮긴다(소리 다시 시작 비용)
            dragRatio = -1;
        }

        @Override
        public boolean mouseScrolled(UiElement e, int x, int y, double amount) {
            if (!controls() || !enabled()) return false;
            int[] r = barOfBox();
            if (r == null) return false;
            Layout l = layout(r, state());
            if (x < l.muteX() || x >= l.volX() + l.volW() + 2 || y < r[1] || y >= r[1] + r[3]) return false;
            setVolume(MediaAttrs.volume(el.attr("volume")) + (amount > 0 ? 0.1 : -0.1));
            return true;
        }

        @Override
        public boolean keyPressed(UiElement e, UiKey key, boolean ctrl, boolean shift) {
            if (!controls() || !enabled()) return false;
            UiDocument.MediaState st = state();
            switch (key) {
                case SPACE, ENTER -> toggle(st);
                case LEFT -> {
                    if (st != null) control("seek", Math.max(0, st.positionMs() - 5000));
                }
                case RIGHT -> {
                    if (st != null) control("seek", st.positionMs() + 5000);
                }
                case UP -> setVolume(MediaAttrs.volume(el.attr("volume")) + 0.1);
                case DOWN -> setVolume(MediaAttrs.volume(el.attr("volume")) - 0.1);
                case HOME -> control("seek", 0);
                case END -> {
                    if (st != null && st.durationMs() > 0) control("seek", st.durationMs());
                }
                default -> {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean charTyped(UiElement e, char c) {
            if (!controls() || !enabled()) return false;
            UiDocument.MediaState st = state();
            switch (Character.toLowerCase(c)) {
                case 'k' -> toggle(st);
                case 'm' -> toggleMute(st);
                case 'f' -> {
                    if (!video()) return false;
                    doc.toggleFullscreen(el.node());
                }
                default -> {
                    return false;
                }
            }
            return true;
        }

        private void toggle(UiDocument.MediaState st) { control(st != null && st.playing() ? "pause" : "play", 0); }

        private void toggleMute(UiDocument.MediaState st) {
            boolean muted = st != null ? st.muted() : MediaAttrs.flag(el.attr("muted"), video());
            el.setAttr("muted", muted ? "false" : "true");
        }
    }

    /** {@code <audio>}/{@code <video>} 속성 해석(백엔드 재생기와 같은 규칙). */
    public static final class MediaAttrs {
        private MediaAttrs() {}

        /** 값 {@code false/0/off/no} 는 끔, 그 밖(빈 값 포함)은 켬, 없으면 {@code absentDefault}. */
        public static boolean flag(String value, boolean absentDefault) {
            if (value == null) return absentDefault;
            String s = value.trim().toLowerCase(java.util.Locale.ROOT);
            return !(s.equals("false") || s.equals("0") || s.equals("off") || s.equals("no"));
        }

        /** 0~1, 없거나 잘못되면 1. */
        public static float volume(String value) {
            if (value == null || value.isBlank()) return 1;
            try {
                float f = Float.parseFloat(value.trim());
                return Float.isNaN(f) ? 1 : Math.max(0, Math.min(1, f));
            } catch (NumberFormatException e) {
                return 1;
            }
        }
    }
}
