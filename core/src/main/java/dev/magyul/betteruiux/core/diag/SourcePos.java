package dev.magyul.betteruiux.core.diag;

/**
 * 오류가 난 위치. {@code file} 은 사람이 읽는 경로(팩 안 경로, 스크립트 이름 등), 줄/열은 1부터(모르면 0).
 */
public record SourcePos(String file, int line, int column) {
    public SourcePos {
        if (file == null) file = "";
        if (line < 0) line = 0;
        if (column < 0) column = 0;
    }

    public static SourcePos of(String file, int line) { return new SourcePos(file, line, 0); }

    /** 줄 번호를 {@code delta} 만큼 옮긴다(문서 안 {@code <style>}/{@code <script>} 의 시작 줄 더하기). */
    public SourcePos shift(int delta) { return line <= 0 ? this : new SourcePos(file, line + delta, column); }

    public SourcePos withFile(String f) { return new SourcePos(f, line, column); }

    /** {@code file:line:col} (모르는 부분은 뺀다). */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(file);
        if (line > 0) {
            if (!sb.isEmpty()) sb.append(':');
            sb.append(line);
            if (column > 0) sb.append(':').append(column);
        }
        return sb.toString();
    }
}
