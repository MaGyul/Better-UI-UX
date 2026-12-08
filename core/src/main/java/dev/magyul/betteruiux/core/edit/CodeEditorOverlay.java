package dev.magyul.betteruiux.core.edit;

import static dev.magyul.betteruiux.core.edit.EditorColors.C_BTN;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_DIM;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_ERR;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_FIELD;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_OK;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_SEL;
import static dev.magyul.betteruiux.core.edit.EditorColors.C_TEXT;

import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.api.UiGfx;
import dev.magyul.betteruiux.core.edit.Geometry.Rect;
import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * 인게임 코드 편집기(docs/editor-code-plan.md B): 파일 하나(.uiml/.uicss/.uijs …)를 화면 전체에 띄워 글자로 고친다.
 * 줄 번호, 지금 줄 강조, 구문 강조(XML/CSS/JS), 괄호 짝, 선택·복사·붙여넣기, 되돌리기, 찾기/바꾸기(Ctrl+F/H), 줄 이동(Ctrl+G), 저장(Ctrl+S).
 *
 * <p>저장은 에디터가 넘긴 함수가 한다(문서면 비주얼 에디터의 글로 받아들이고, 연결 파일이면 파일에 쓴다). 그 함수가 오류 줄을 돌려주면 그 줄을 표시한다.
 * Esc: 찾기 칸이 열려 있으면 닫고, 저장하지 않은 변경이 있으면 한 번 알린 뒤 한 번 더 누르면 버리고 닫는다.
 */
final class CodeEditorOverlay {
    /** 저장 결과: 실패면 알릴 말과 (알면) 오류 줄(1부터, 모르면 0). */
    record SaveResult(boolean ok, String message, int errorLine) {
        static SaveResult ok(String message) { return new SaveResult(true, message, 0); }

        static SaveResult fail(String message, int line) { return new SaveResult(false, message, line); }
    }

    private final TextMetrics tm;
    private final EditorHost host;
    private final LongSupplier clock;

    private boolean open;
    private String title = "", ref;
    private CodeText text;
    private CodeLang lang = CodeLang.PLAIN;
    private String saved = "";
    /**
     * {@link #saved} 일 때의 {@link CodeText#text()}(LF 글). {@link #isDirty()} 는 매 프레임 불리므로 이것과 비교한다:
     * 섞인 줄바꿈 파일의 {@link CodeText#fileText()} 는 줄 맞추기(LCS)를 하므로 저장할 때만 부른다.
     */
    private String savedText = "";
    private Function<String, SaveResult> saver;

    private int top;              // 맨 위에 보이는 줄
    private int hscroll;          // 가로로 민 픽셀
    private int errorLine = -1;   // 0부터
    private String message = "";
    private boolean messageError, escArmed;

    /** 찾기 칸: 0 없음, 1 찾기, 2 바꾸기, 3 줄 이동. focus 0 = 본문, 1 = 첫 칸, 2 = 둘째 칸. */
    private int barMode, barFocus;
    private final FieldText query = new FieldText(), replacement = new FieldText();
    private boolean matchCase;

    private int[] states = new int[0];
    private int statesVersion = -1;

    // 그릴 때 정해지는 자리(입력이 쓴다)
    private int textX, textY, textW, textH, lineH = 10, rows = 1;
    private final List<Region> regions = new ArrayList<>();
    private Rect queryRect, replaceRect;
    private boolean dragging, scrollDragging;
    private long lastClick;
    private int lastClickX, lastClickY, clickCount;
    private final MenuOverlay menu = new MenuOverlay();
    private int mouseX, mouseY;

    CodeEditorOverlay(TextMetrics tm, EditorHost host, LongSupplier clock) {
        this.tm = tm;
        this.host = host;
        this.clock = clock;
    }

    // ---- 열기 / 닫기 ----

    /**
     * @param ref   문서에 적힌 참조(문서 자신이면 null) — 에디터가 어느 파일인지 알아보는 데 쓴다
     * @param line  처음 커서 줄(1부터)
     * @param saver 저장 함수(파일 글을 받아 결과를 돌려준다)
     */
    void open(String title, String ref, String fileText, CodeLang lang, int line, Function<String, SaveResult> saver) {
        this.open = true;
        this.title = title;
        this.ref = ref;
        this.lang = lang;
        this.text = new CodeText(fileText, lang);
        this.saved = text.fileText();
        this.savedText = text.text();
        this.saver = saver;
        this.top = 0;
        this.hscroll = 0;
        this.errorLine = -1;
        this.barMode = 0;
        this.barFocus = 0;
        this.escArmed = false;
        setMessage(I18n.tr("better_uiux.editor.code.opened", title), false);
        text.gotoLine(Math.max(1, line));
        revealLater = true;
        imeX = imeY = Integer.MIN_VALUE;
        host.textInput(true, 0, 0, 1, 10);
    }

    void close() {
        if (!open) return;
        open = false;
        text = null;
        host.textInput(false, 0, 0, 0, 0);
    }

    boolean isOpen() { return open; }

    String ref() { return ref; }

    boolean isDirty() { return open && !text.text().equals(savedText); }

    String text() { return open ? text.text() : ""; }

    String message() { return message; }

    /** 시험용: 지금 커서(글자 번호)와 줄(0부터). */
    int caret() { return text.caret(); }

    /** 시험용: 선택 {@code [시작, 끝]}(선택이 없으면 둘 다 커서). */
    int[] selection() { return new int[] {text.selStart(), text.selEnd()}; }

    /** 시험용: 맨 위에 보이는 줄(0부터). */
    int topLine() { return top; }

    /** 시험용: 글자 번호 {@code offset} 의 화면 자리 {@code [x, 줄 가운데 y]}(마지막으로 그린 배치 기준). */
    int[] pointOf(int offset) {
        int ln = text.lineOf(offset);
        return new int[] {textX - hscroll + xOf(text.line(ln), text.colOf(offset)), textY + (ln - top) * lineH + lineH / 2};
    }

    int errorLine() { return errorLine; }

    /**
     * 열린 파일이 밖에서 바뀌었다. 저장하지 않은 변경이 없으면 새 내용을 받아들이고(되돌리기 한 단계), 있으면 알리기만 한다.
     * 받아들였으면 true.
     */
    boolean externalChanged(String diskText) {
        if (!open || diskText == null) return false;
        String disk = diskText;
        if (disk.equals(saved)) return false;
        if (disk.replace("\r\n", "\n").equals(text.text())) {   // 글은 같다(줄바꿈만 바뀌었을 수 있다): 파일의 줄바꿈을 따른다
            text.reloadFrom(disk);
            saved = disk;
            savedText = text.text();
            return false;
        }
        if (isDirty()) {
            setMessage(I18n.tr("better_uiux.editor.code.external_conflict"), true);
            return false;
        }
        text.reloadFrom(disk);
        saved = disk;
        savedText = text.text();
        setMessage(I18n.tr("better_uiux.editor.code.external_reloaded"), false);
        return true;
    }

    /** 열린 파일이 밖에서 바뀌었지만 받아들이지 않았다(문서: 비주얼 에디터에 저장하지 않은 변경이 있다). 알리기만 한다. */
    void externalConflict() {
        if (open) setMessage(I18n.tr("better_uiux.editor.code.external_conflict"), true);
    }

    /** 저장. 실패하면 알리고 오류 줄로 간다. */
    boolean save() {
        String out = text.fileText();
        SaveResult r = saver.apply(out);
        if (r.ok()) {
            saved = out;
            savedText = text.text();
            errorLine = -1;
            escArmed = false;
            setMessage(r.message(), false);
            return true;
        }
        errorLine = r.errorLine() > 0 ? r.errorLine() - 1 : -1;
        setMessage(r.message(), true);
        if (errorLine >= 0 && errorLine < text.lineCount() && text.lineOf(text.caret()) != errorLine) {
            text.gotoLine(errorLine + 1);
            reveal();
        }
        return false;
    }

    private void setMessage(String m, boolean error) {
        message = m == null ? "" : m;
        messageError = error;
    }

    // ---- 입력 ----

    boolean charTyped(char c) {
        if (!open) return false;
        if (c < 32 || c == 127) return true;
        if (barFocus > 0) {
            (barFocus == 1 ? query : replacement).insertText(String.valueOf(c));
            if (barMode == 1 || barMode == 2) {
                if (barFocus == 1) findFromSelectionStart();
            }
            return true;
        }
        text.type(String.valueOf(c));
        afterEdit();
        return true;
    }

    boolean keyPressed(EditorKey key, boolean ctrl, boolean shift) {
        if (!open) return false;
        if (key == EditorKey.ESCAPE) {
            if (barMode != 0) {
                closeBar();
                return true;
            }
            if (isDirty() && !escArmed) {
                escArmed = true;
                setMessage(I18n.tr("better_uiux.editor.code.unsaved_close"), true);
                return true;
            }
            close();
            return true;
        }
        if (ctrl) {
            switch (key) {
                case S -> save();
                case F -> openBar(1);
                case H -> openBar(2);
                case G -> openBar(3);
                default -> { }
            }
            if (key == EditorKey.S || key == EditorKey.F || key == EditorKey.H || key == EditorKey.G) return true;
        }
        if (barFocus > 0) return barKey(key, ctrl, shift);
        escArmed = false;
        switch (key) {
            case ENTER -> {
                text.newline();
                afterEdit();
            }
            case BACKSPACE -> {
                text.backspace(ctrl);
                afterEdit();
            }
            case DELETE -> {
                text.delete(ctrl);
                afterEdit();
            }
            case TAB -> {
                if (shift) text.unindent();
                else text.indent();
                afterEdit();
            }
            case LEFT -> text.moveLeft(shift, ctrl);
            case RIGHT -> text.moveRight(shift, ctrl);
            case UP -> text.moveVertical(-1, shift);
            case DOWN -> text.moveVertical(1, shift);
            case PAGE_UP -> {
                text.moveVertical(-Math.max(1, rows - 1), shift);
                top = Math.max(0, top - Math.max(1, rows - 1));
            }
            case PAGE_DOWN -> {
                text.moveVertical(Math.max(1, rows - 1), shift);
                top = Math.min(Math.max(0, text.lineCount() - 1), top + Math.max(1, rows - 1));
            }
            case HOME -> text.home(shift, ctrl);
            case END -> text.end(shift, ctrl);
            case A -> {
                if (ctrl) text.selectAll();
            }
            case C -> {
                if (ctrl) host.setClipboard(text.copyText());
            }
            case X -> {
                if (ctrl) {
                    host.setClipboard(text.cut());
                    afterEdit();
                }
            }
            case V -> {
                if (ctrl) {
                    text.paste(host.clipboard());
                    afterEdit();
                }
            }
            case Z -> {
                if (ctrl) {
                    if (shift) text.redo();
                    else text.undo();
                    afterEdit();
                }
            }
            case Y -> {
                if (ctrl) {
                    text.redo();
                    afterEdit();
                }
            }
            case D -> {
                if (ctrl) {
                    text.duplicateLines();
                    afterEdit();
                }
            }
            default -> {
                return true;                                // Shift 같은 처리 안 한 키는 화면을 커서로 되돌리지 않는다(Shift+휠 가로 스크롤 중 Shift 키 반복)
            }
        }
        reveal();
        return true;                                        // 열려 있는 동안 모든 키를 먹는다(비주얼 에디터 단축키가 돌지 않게)
    }

    private void afterEdit() {
        escArmed = false;
        if (errorLine >= 0) errorLine = -1;
        reveal();
    }

    private void openBar(int mode) {
        barMode = mode;
        barFocus = 1;
        if (mode == 3) {
            query.setAllSelected(Integer.toString(text.lineOf(text.caret()) + 1));
        } else if (text.hasSelection() && !text.selectedText().contains("\n")) {
            query.setAllSelected(text.selectedText());
        } else {
            query.setAllSelected(query.buf.toString());
        }
    }

    private void closeBar() {
        barMode = 0;
        barFocus = 0;
    }

    private boolean barKey(EditorKey key, boolean ctrl, boolean shift) {
        FieldText f = barFocus == 1 ? query : replacement;
        switch (key) {
            case ENTER -> {
                if (barMode == 3) {
                    try {
                        text.gotoLine(Integer.parseInt(query.buf.toString().trim()));
                        closeBar();
                    } catch (NumberFormatException e) {
                        setMessage(I18n.tr("better_uiux.editor.code.bad_line"), true);
                    }
                } else if (barMode == 2 && barFocus == 2) {
                    if (ctrl) {
                        int n = text.replaceAll(query.buf.toString(), replacement.buf.toString(), matchCase);
                        setMessage(I18n.tr("better_uiux.editor.code.replaced_all", n), false);
                    } else {
                        text.replaceNext(query.buf.toString(), replacement.buf.toString(), matchCase);
                    }
                    afterEdit();
                } else if (!text.find(query.buf.toString(), !shift, matchCase)) {
                    setMessage(I18n.tr("better_uiux.editor.code.not_found", query.buf.toString()), true);
                }
            }
            case TAB -> barFocus = barMode == 2 ? (barFocus == 1 ? 2 : 1) : barFocus;
            case BACKSPACE -> {
                if (f.hasSelection()) f.deleteSelection();
                else if (f.cursor > 0) f.deleteRange(ctrl ? f.wordLeft(f.cursor) : f.cursor - 1, f.cursor);
                if (barFocus == 1 && barMode != 3) findFromSelectionStart();
            }
            case DELETE -> {
                if (f.hasSelection()) f.deleteSelection();
                else if (f.cursor < f.buf.length()) f.deleteRange(f.cursor, ctrl ? f.wordRight(f.cursor) : f.cursor + 1);
            }
            case LEFT -> {
                f.cursor = Math.max(0, ctrl ? f.wordLeft(f.cursor) : f.cursor - 1);
                if (!shift) f.anchor = f.cursor;
            }
            case RIGHT -> {
                f.cursor = Math.min(f.buf.length(), ctrl ? f.wordRight(f.cursor) : f.cursor + 1);
                if (!shift) f.anchor = f.cursor;
            }
            case HOME -> {
                f.cursor = 0;
                if (!shift) f.anchor = 0;
            }
            case END -> {
                f.cursor = f.buf.length();
                if (!shift) f.anchor = f.cursor;
            }
            case A -> {
                if (ctrl) {
                    f.anchor = 0;
                    f.cursor = f.buf.length();
                }
            }
            case V -> {
                if (ctrl) f.insertText(host.clipboard());
            }
            case C -> {
                if (ctrl && f.hasSelection()) host.setClipboard(f.selectedText());
            }
            case DOWN, UP -> barFocus = 0;                   // 본문으로 돌아가기
            default -> { }
        }
        reveal();
        return true;
    }

    /** 찾는 글이 바뀌면 지금 고른 자리부터 다시 찾는다(입력하는 동안 따라간다). */
    private void findFromSelectionStart() {
        String q = query.buf.toString();
        if (q.isEmpty()) return;
        text.setCaret(text.selStart(), false);
        if (!text.find(q, true, matchCase)) setMessage(I18n.tr("better_uiux.editor.code.not_found", q), true);
        else setMessage("", false);
    }

    boolean mouseMoved(int x, int y) {
        mouseX = x;
        mouseY = y;
        return open;
    }

    boolean mousePressed(int x, int y, int button) { return mousePressed(x, y, button, false); }

    /**
     * 마우스 누르기. 왼쪽: 누를 것(단추·칸·메뉴), 스크롤 막대, 본문(한 번 커서, 두 번 낱말, 세 번 줄, Shift 는 선택 넓히기, 누른 채 끌면 선택).
     * 오른쪽: 본문에서 잘라내기·복사·붙여넣기·모두 선택 메뉴.
     */
    boolean mousePressed(int x, int y, int button, boolean shift) {
        if (!open) return false;
        mouseX = x;
        mouseY = y;
        if (button == 2 && !menu.isOpen() && inText(x, y)) {           // 오른쪽(26.x SDL: 2): 선택 밖을 누르면 커서를 먼저 옮긴다
            int off = offsetAt(x, y);
            if (off < text.selStart() || off > text.selEnd() || text.selStart() == text.selEnd()) text.setCaret(off, false);
            barFocus = 0;
            openContextMenu(x, y);
            return true;
        }
        if (button != 0) return true;
        for (int i = regions.size() - 1; i >= 0; i--) {
            Region r = regions.get(i);
            // 첫 영역은 화면 전체를 덮는 막이(action 없음)라 본문 클릭까지 먹었다(F11d). 누를 것만 여기서 받고 본문은 아래로
            if (r.action() != null && r.rect().contains(x, y)) {
                r.action().run();
                return true;
            }
        }
        if (onScrollbar(x, y)) {
            scrollDragging = true;
            scrollTo(y);
            return true;
        }
        if (inText(x, y)) {
            barFocus = 0;
            escArmed = false;
            int off = offsetAt(x, y);
            long now = clock.getAsLong();
            boolean again = now - lastClick < 350_000_000L && Math.abs(x - lastClickX) <= 3 && Math.abs(y - lastClickY) <= 3;
            clickCount = again ? clickCount % 3 + 1 : 1;
            lastClick = now;
            lastClickX = x;
            lastClickY = y;
            if (shift && clickCount == 1) {
                text.setCaret(off, true);
                dragging = true;
            } else if (clickCount == 2) {
                text.selectWord(off);
            } else if (clickCount == 3) {
                int ln = text.lineOf(off);
                text.select(text.lineStart(ln), ln + 1 < text.lineCount() ? text.lineStart(ln + 1) : text.lineEnd(ln));
            } else {
                text.setCaret(off, false);
                dragging = true;
            }
        }
        return true;
    }

    private void openContextMenu(int x, int y) {
        boolean sel = text.selStart() < text.selEnd();
        List<MenuOverlay.Item> items = new ArrayList<>();
        if (sel) items.add(new MenuOverlay.Item("cut", I18n.tr("better_uiux.editor.code.menu.cut")));
        if (sel) items.add(new MenuOverlay.Item("copy", I18n.tr("better_uiux.editor.code.menu.copy")));
        items.add(new MenuOverlay.Item("paste", I18n.tr("better_uiux.editor.code.menu.paste")));
        items.add(new MenuOverlay.Item("all", I18n.tr("better_uiux.editor.code.menu.select_all")));
        menu.openItems(new Rect(x, y, 1, 1), items, this::contextAction);
    }

    /** 오른쪽 클릭 메뉴의 항목(키보드 Ctrl+X/C/V/A 와 같다). */
    void contextAction(String id) {
        switch (id) {
            case "cut" -> {
                host.setClipboard(text.cut());
                afterEdit();
            }
            case "copy" -> host.setClipboard(text.copyText());
            case "paste" -> {
                text.paste(host.clipboard());
                afterEdit();
            }
            case "all" -> text.selectAll();
            default -> { }
        }
    }

    private boolean onScrollbar(int x, int y) {
        return text.lineCount() > rows && x >= textX + textW && y >= textY && y < textY + textH;
    }

    /** 스크롤 막대의 {@code y} 가 손잡이 가운데가 되게 굴린다. */
    private void scrollTo(int y) {
        int max = Math.max(0, text.lineCount() - rows);
        int thumbH = Math.max(8, textH * rows / Math.max(1, text.lineCount()));
        int span = Math.max(1, textH - thumbH);
        top = Math.max(0, Math.min(max, Math.round((float) (y - textY - thumbH / 2) * max / span)));
    }

    boolean mouseDragged(int x, int y) {
        if (!open) return false;
        mouseX = x;
        mouseY = y;
        if (scrollDragging) {
            scrollTo(y);
        } else if (dragging) {
            if (y < textY) top = Math.max(0, top - 1);                 // 위/아래로 끌면 굴린다
            else if (y >= textY + textH) top = Math.min(Math.max(0, text.lineCount() - rows), top + 1);
            text.setCaret(offsetAt(x, Math.max(textY, Math.min(textY + textH - 1, y))), true);
            int cx = xOf(text.line(text.lineOf(text.caret())), text.colOf(text.caret()));   // 옆으로 끌면 가로로 민다
            if (x >= textX + textW) hscroll = Math.max(hscroll, cx - textW + 12);
            else if (x < textX) hscroll = Math.max(0, Math.min(hscroll, cx - 12));
        }
        return true;
    }

    boolean mouseReleased(int x, int y, int button) {
        if (!open) return false;
        dragging = false;
        scrollDragging = false;
        return true;
    }

    /**
     * 휠: 세로는 세 줄씩. Shift+휠이나 가로 휠(터치패드)은 가로로 민다. Shift 를 누른 동안은 세로 값만 본다: 어떤 마우스 드라이버는 Shift+휠에
     * 가로 휠 이벤트를 하나 더 보내는데, 둘 다 쓰면 한 칸 갔다가 바로 되돌아온다(NeoForge 손 시험).
     */
    boolean mouseScrolled(int x, int y, double amountX, double amountY, boolean shift) {
        if (!open) return false;
        if (shift && amountY == 0) return true;
        double h = shift ? amountY : amountX;
        if (h != 0) {
            hscroll = Math.max(0, Math.min(maxHscroll(), hscroll - (int) Math.signum(h) * Math.max(12, textW / 6)));
            return true;
        }
        top = Math.max(0, Math.min(Math.max(0, text.lineCount() - rows), top - (int) Math.signum(amountY) * 3));
        return true;
    }

    /** 보이는 줄 가운데 가장 긴 줄을 끝까지 볼 수 있는 가로 밀기. */
    private int maxHscroll() {
        int widest = 0;
        for (int ln = top, end = Math.min(text.lineCount(), top + Math.max(1, rows)); ln < end; ln++) widest = Math.max(widest, tm.width(display(text.line(ln))));
        return Math.max(hscroll, Math.max(0, widest - textW + 20));
    }

    // ---- 좌표 ----

    private boolean inText(int x, int y) { return x >= textX && x < textX + textW && y >= textY && y < textY + textH; }

    private int tabWidth() { return text.indentUnit.equals("\t") ? 4 : text.indentUnit.length(); }

    /** 탭을 공백으로 편 줄(그리기용). */
    private String display(String line) {
        if (line.indexOf('\t') < 0) return line.replace("\r", "");
        StringBuilder sb = new StringBuilder();
        int tw = tabWidth();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\t') sb.append(" ".repeat(tw - sb.length() % tw));
            else if (c != '\r') sb.append(c);
        }
        return sb.toString();
    }

    /** 줄의 열(글자 번호) 앞까지의 너비. */
    private int xOf(String line, int col) { return tm.width(display(line.substring(0, Math.max(0, Math.min(col, line.length()))))); }

    private int offsetAt(int x, int y) {
        int ln = Math.max(0, Math.min(text.lineCount() - 1, top + (y - textY) / lineH));
        String line = text.line(ln);
        int target = x - textX + hscroll, col = 0;
        while (col < line.length()) {
            int a = xOf(line, col), b = xOf(line, col + 1);
            if (target < (a + b) / 2) break;
            col++;
        }
        return text.offsetAt(ln, col);
    }

    private boolean revealLater;

    /** 커서가 보이게 굴린다. */
    private void reveal() {
        if (!open) return;
        int ln = text.lineOf(text.caret());
        if (ln < top) top = ln;
        else if (ln >= top + rows) top = ln - rows + 1;
        String line = text.line(ln);
        int cx = xOf(line, text.colOf(text.caret()));
        if (cx - hscroll > textW - 12) hscroll = cx - textW + 40;
        else if (cx - hscroll < 0) hscroll = Math.max(0, cx - 20);
    }

    /** IME 조합 창 자리: {@code [x, y, h]}. */
    int[] caretScreen() {
        if (!open) return null;
        if (barFocus > 0) {
            Rect r = barFocus == 1 ? queryRect : replaceRect;
            if (r != null) {
                FieldText f = barFocus == 1 ? query : replacement;
                return new int[] {r.x() + 2 + tm.width(f.buf.substring(0, Math.min(f.cursor, f.buf.length()))), r.y(), r.h()};
            }
        }
        int ln = text.lineOf(text.caret());
        int x = textX - hscroll + xOf(text.line(ln), text.colOf(text.caret()));
        int y = textY + (ln - top) * lineH;
        return new int[] {x, y, lineH};
    }

    // ---- 그리기 ----

    private static final int BG = 0xFF0E0F16, GUTTER = 0xFF14151F, CUR_LINE = 0xFF1C1F2E, SELECTION = 0xFF2F4B86,
            ERR_LINE = 0x60FF3030, BRACKET = 0xFF8090C0, HEADER = 0xFF1A1C28;

    private static int color(CodeHighlighter.Kind k) {
        return switch (k) {
            case KEYWORD -> 0xFFC792EA;
            case STRING -> 0xFFC3E88D;
            case NUMBER -> 0xFFF78C6C;
            case COMMENT -> 0xFF6A7390;
            case TAG -> 0xFF82AAFF;
            case ATTR -> 0xFFFFCB6B;
            case PUNCT -> 0xFF89DDFF;
            case PROPERTY -> 0xFF80CBC4;
            case SELECTOR -> 0xFFFFCB6B;
            case AT_RULE -> 0xFFC792EA;
            case LITERAL -> 0xFFFF5370;
            case ENTITY -> 0xFFF78C6C;
            default -> 0xFFE0E4F0;
        };
    }

    void paint(UiGfx g, int viewW, int viewH) {
        if (!open) return;
        regions.clear();
        lineH = tm.lineHeight() + 2;
        g.fillRect(0, 0, viewW, viewH, BG);
        regions.add(new Region(new Rect(0, 0, viewW, viewH), null));

        // 머리: 제목, 저장/닫기
        int headH = lineH + 4;
        g.fillRect(0, 0, viewW, headH, HEADER);
        String dirty = isDirty() ? " ●" : "";
        int bx = viewW - 4;
        bx = button(g, bx, 2, headH - 4, I18n.tr("better_uiux.editor.code.close"), this::requestClose);
        bx = button(g, bx, 2, headH - 4, I18n.tr("better_uiux.editor.code.save"), this::save);
        String head = I18n.tr("better_uiux.editor.code.title", title) + dirty;  // 좁은 창(F12d): 단추와 겹치지 않게 줄인다(바뀜 표시는 남긴다)
        if (tm.width(head) > bx - 12) head = fit(I18n.tr("better_uiux.editor.code.title", title), bx - 12 - tm.width(dirty)) + dirty;
        if (bx - 12 > 0) g.drawText(head, 6, 3, C_TEXT, false);
        int y = headH;

        // 찾기 칸
        queryRect = replaceRect = null;
        if (barMode != 0) {
            int bh = lineH + 4;
            g.fillRect(0, y, viewW, bh, 0xFF181A26);
            String label = I18n.tr(barMode == 3 ? "better_uiux.editor.code.goto" : "better_uiux.editor.code.find");
            g.drawText(label, 6, y + 3, C_DIM, false);
            int fx = 6 + tm.width(label) + 6, fw = Math.min(180, Math.max(60, viewW / 4));
            queryRect = field(g, fx, y + 2, fw, bh - 4, query, barFocus == 1, () -> barFocus = 1);
            int after = fx + fw + 6;
            if (barMode != 3) {
                String q = query.buf.toString();
                String cnt = q.isEmpty() ? "" : I18n.tr("better_uiux.editor.code.matches", text.count(q, matchCase));
                g.drawText(cnt, after, y + 3, C_DIM, false);
                after += tm.width(cnt) + 8;
                after = toggle(g, after, y + 2, bh - 4, "Aa", matchCase, () -> matchCase = !matchCase) + 8;
            }
            if (barMode == 2) {
                String rl = I18n.tr("better_uiux.editor.code.replace");
                g.drawText(rl, after, y + 3, C_DIM, false);
                int rx = after + tm.width(rl) + 6;
                replaceRect = field(g, rx, y + 2, fw, bh - 4, replacement, barFocus == 2, () -> barFocus = 2);
                int ax = rx + fw + 6;
                ax = buttonLeft(g, ax, y + 2, bh - 4, I18n.tr("better_uiux.editor.code.replace_one"), () -> {
                    text.replaceNext(query.buf.toString(), replacement.buf.toString(), matchCase);
                    afterEdit();
                });
                buttonLeft(g, ax + 4, y + 2, bh - 4, I18n.tr("better_uiux.editor.code.replace_all"), () -> {
                    int n = text.replaceAll(query.buf.toString(), replacement.buf.toString(), matchCase);
                    setMessage(I18n.tr("better_uiux.editor.code.replaced_all", n), false);
                    afterEdit();
                });
            }
            y += bh;
        }

        // 바닥 줄: 위치, 언어, 들여쓰기, 알림
        int footH = lineH + 2;
        int footY = viewH - footH;
        g.fillRect(0, footY, viewW, footH, HEADER);
        int ln = text.lineOf(text.caret()), col = text.colOf(text.caret());
        String pos = I18n.tr("better_uiux.editor.code.position", ln + 1, col + 1, lang.name(),
                text.indentUnit.equals("\t") ? I18n.tr("better_uiux.editor.code.indent_tab") : I18n.tr("better_uiux.editor.code.indent_spaces", text.indentUnit.length()));
        pos = fit(pos, Math.max(0, viewW - 12));                           // 좁은 창(F12d): 창 밖으로 나가지 않게
        g.drawText(pos, 6, footY + 2, C_DIM, false);
        int mx = 6 + tm.width(pos) + 12;
        if (!message.isEmpty() && viewW - mx - 6 >= tm.width("…") * 4) {
            g.drawText(fit(message, viewW - mx - 6), mx, footY + 2, messageError ? C_ERR : C_OK, false);
        }

        // 본문
        int digits = Math.max(3, Integer.toString(text.lineCount()).length());
        int gutterW = tm.width("9".repeat(digits)) + 10;
        textX = gutterW + 4;
        textY = y + 2;
        textW = viewW - textX - 4;
        textH = footY - textY - 2;
        rows = Math.max(1, textH / lineH);
        if (revealLater) {
            revealLater = false;
            int target = text.lineOf(text.caret());
            top = Math.max(0, target - rows / 3);
            reveal();
        }
        top = Math.max(0, Math.min(top, Math.max(0, text.lineCount() - 1)));
        g.fillRect(0, y, gutterW, footY - y, GUTTER);
        ensureStates();
        int[] bracket = text.matchingBracket();
        int selS = text.selStart(), selE = text.selEnd();
        g.pushClip(0, textY, viewW, textH);
        try {
            for (int i = 0; i < rows + 1 && top + i < text.lineCount(); i++) {
                int line = top + i, ly = textY + i * lineH;
                int ls = text.lineStart(line), le = text.lineEnd(line);
                String raw = text.line(line);
                if (line == ln) g.fillRect(textX - 2, ly - 1, textW + 2, lineH, CUR_LINE);
                if (line == errorLine) g.fillRect(0, ly - 1, viewW, lineH, ERR_LINE);
                String num = Integer.toString(line + 1);
                g.drawText(num, gutterW - 5 - tm.width(num), ly, line == ln ? C_TEXT : line == errorLine ? C_ERR : C_DIM, false);
                g.pushClip(textX, textY, textW, textH);
                try {
                    int baseX = textX - hscroll;
                    if (selS < selE && selS <= le && selE >= ls) {                 // 선택 영역
                        int a = Math.max(selS, ls) - ls, b = Math.min(selE, le) - ls;
                        int x0 = baseX + xOf(raw, a), x1 = baseX + xOf(raw, b) + (selE > le ? 4 : 0);
                        g.fillRect(x0, ly - 1, Math.max(1, x1 - x0), lineH, SELECTION);
                    }
                    if (bracket != null) {
                        for (int b : bracket) {
                            if (b >= ls && b < le) {
                                int bx0 = baseX + xOf(raw, b - ls), bw = Math.max(2, xOf(raw, b - ls + 1) - xOf(raw, b - ls));
                                g.fillRect(bx0 - 1, ly + lineH - 3, bw + 1, 1, BRACKET);
                            }
                        }
                    }
                    CodeHighlighter.Line toks = CodeHighlighter.tokenize(lang, raw, line < states.length ? states[line] : 0);
                    for (CodeHighlighter.Span s : toks.spans()) {
                        String part = raw.substring(s.start(), s.end());
                        if (part.isBlank()) continue;
                        int sx = baseX + xOf(raw, s.start());
                        if (sx > textX + textW) break;
                        String shown = display(raw.substring(0, s.end())).substring(display(raw.substring(0, s.start())).length());
                        if (sx + tm.width(shown) < textX) continue;
                        g.drawText(shown, sx, ly, color(s.kind()), false);
                    }
                    if (line == ln && barFocus == 0) {                              // 커서
                        int cx = baseX + xOf(raw, col);
                        g.fillRect(cx, ly - 1, 1, lineH, C_SEL);
                    }
                } finally {
                    g.popClip();
                }
            }
        } finally {
            g.popClip();
        }
        if (text.lineCount() > rows) {                                      // 세로 막대
            int trackH = textH, thumbH = Math.max(8, trackH * rows / text.lineCount());
            int thumbY = textY + (trackH - thumbH) * Math.min(top, Math.max(1, text.lineCount() - rows)) / Math.max(1, text.lineCount() - rows);
            g.fillRect(viewW - 3, textY, 2, trackH, 0x30FFFFFF);
            g.fillRect(viewW - 3, thumbY, 2, thumbH, 0xA0FFFFFF);
        }
        menu.paint(g, tm, viewW, viewH, lineH + 2, mouseX, mouseY, regions);   // 오른쪽 클릭 메뉴(맨 위)
        int[] c = caretScreen();                                            // IME 조합 창 자리: 커서가 움직였을 때만 알린다
        if (c != null && (c[0] != imeX || c[1] != imeY)) {
            imeX = c[0];
            imeY = c[1];
            host.textInput(true, c[0], c[1], 1, c[2]);
        }
    }

    private int imeX = Integer.MIN_VALUE, imeY = Integer.MIN_VALUE;

    private void requestClose() { keyPressed(EditorKey.ESCAPE, false, false); }

    private void ensureStates() {
        if (statesVersion == text.version()) return;
        String[] lines = text.text().split("\n", -1);
        states = CodeHighlighter.states(lang, lines);
        statesVersion = text.version();
    }

    private String fit(String s, int w) {
        if (tm.width(s) <= w) return s;
        String e = "…";
        int n = s.length();
        while (n > 0 && tm.width(s.substring(0, n)) + tm.width(e) > w) n--;
        return s.substring(0, n) + e;
    }

    /** 오른쪽 끝에서 왼쪽으로 쌓는 단추. @return 다음 단추의 오른쪽 끝 */
    private int button(UiGfx g, int right, int y, int h, String label, Runnable action) {
        int w = tm.width(label) + 10, x = right - w;
        Rect r = new Rect(x, y, w, h);
        g.fillRect(x, y, w, h, r.contains(mouseX, mouseY) ? 0xFF4A5070 : C_BTN);
        g.drawText(label, x + 5, y + (h - tm.lineHeight()) / 2 + 1, C_TEXT, false);
        regions.add(new Region(r, action));
        return x - 4;
    }

    /** 왼쪽에서 오른쪽으로 쌓는 단추. @return 단추 오른쪽 끝 */
    private int buttonLeft(UiGfx g, int x, int y, int h, String label, Runnable action) {
        int w = tm.width(label) + 10;
        Rect r = new Rect(x, y, w, h);
        g.fillRect(x, y, w, h, r.contains(mouseX, mouseY) ? 0xFF4A5070 : C_BTN);
        g.drawText(label, x + 5, y + (h - tm.lineHeight()) / 2 + 1, C_TEXT, false);
        regions.add(new Region(r, action));
        return x + w;
    }

    private int toggle(UiGfx g, int x, int y, int h, String label, boolean on, Runnable action) {
        int w = tm.width(label) + 8;
        Rect r = new Rect(x, y, w, h);
        g.fillRect(x, y, w, h, on ? 0xFF3A62B0 : C_BTN);
        g.drawText(label, x + 4, y + (h - tm.lineHeight()) / 2 + 1, C_TEXT, false);
        regions.add(new Region(r, action));
        return x + w;
    }

    private Rect field(UiGfx g, int x, int y, int w, int h, FieldText f, boolean focused, Runnable focus) {
        Rect r = new Rect(x, y, w, h);
        g.fillRect(x - 1, y - 1, w + 2, h + 2, focused ? C_SEL : 0xFF3A3F55);
        g.fillRect(x, y, w, h, C_FIELD);
        String s = f.buf.toString();
        int ty = y + (h - tm.lineHeight()) / 2 + 1;
        if (focused && f.hasSelection()) {
            int a = tm.width(s.substring(0, f.selectionStart())), b = tm.width(s.substring(0, f.selectionEnd()));
            g.fillRect(x + 2 + a, y + 1, Math.max(1, b - a), h - 2, SELECTION);
        }
        g.drawText(fit(s, w - 4), x + 2, ty, C_TEXT, false);
        if (focused) g.fillRect(x + 2 + tm.width(s.substring(0, Math.min(f.cursor, s.length()))), y + 1, 1, h - 2, C_SEL);
        regions.add(new Region(r, focus));
        return r;
    }
}
