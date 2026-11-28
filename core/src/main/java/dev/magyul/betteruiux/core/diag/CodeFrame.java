package dev.magyul.betteruiux.core.diag;

import java.util.ArrayList;
import java.util.List;

/**
 * 오류 줄 주변의 소스 몇 줄(Vite 오류 화면의 코드 프레임). 오류가 생길 때 소스를 들고 있는 쪽에서 만들어 둔다
 * (나중에 파일이 바뀌어도 그때의 내용이 남도록).
 *
 * @param column 오류 줄에서 {@code ^} 를 찍을 열(1부터, 0 이면 표시하지 않음)
 */
public record CodeFrame(List<Line> lines, int column) {
    public record Line(int number, String text, boolean focus) {}

    public static final int CONTEXT = 2;
    private static final int MAX_LINE_CHARS = 200;

    public CodeFrame {
        lines = List.copyOf(lines);
    }

    /** {@code source} 의 {@code line} 줄(1부터) 앞뒤 {@link #CONTEXT} 줄. 줄이 범위 밖이면 null. */
    public static CodeFrame capture(String source, int line, int column) {
        if (source == null || line <= 0) return null;
        String[] all = source.split("\r\n|\r|\n", -1);
        if (line > all.length) return null;
        List<Line> out = new ArrayList<>();
        for (int i = Math.max(1, line - CONTEXT); i <= Math.min(all.length, line + CONTEXT); i++) {
            String t = all[i - 1].replace("\t", "    ");
            if (t.length() > MAX_LINE_CHARS) t = t.substring(0, MAX_LINE_CHARS) + "…";
            out.add(new Line(i, t, i == line));
        }
        return new CodeFrame(out, Math.min(displayColumn(all[line - 1], column), MAX_LINE_CHARS + 1));
    }

    /** 탭을 공백 4칸으로 바꾼 것을 반영한 표시 열. */
    public static int displayColumn(String rawLine, int column) {
        if (column <= 0 || rawLine == null) return column;
        int shown = 0;
        for (int i = 0; i < Math.min(rawLine.length(), column - 1); i++) shown += rawLine.charAt(i) == '\t' ? 4 : 1;
        return shown + 1;
    }

    /** 텍스트로(로그용): 줄번호 | 내용, 오류 줄에는 {@code >} 와 {@code ^}. */
    public String render() {
        int width = String.valueOf(lines.isEmpty() ? 0 : lines.get(lines.size() - 1).number()).length();
        StringBuilder sb = new StringBuilder();
        for (Line l : lines) {
            String num = String.format("%" + width + "d", l.number());
            sb.append(l.focus() ? "> " : "  ").append(num).append(" | ").append(l.text()).append('\n');
            if (l.focus() && column > 0) sb.append("  ").append(" ".repeat(width)).append(" | ").append(" ".repeat(column - 1)).append("^\n");
        }
        return sb.toString();
    }
}
