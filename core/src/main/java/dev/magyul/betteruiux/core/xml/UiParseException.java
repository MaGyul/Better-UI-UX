package dev.magyul.betteruiux.core.xml;

import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;

/** 파싱 실패. 오류 화면/에디터에 위치(줄·열·파일)와 코드 프레임을 보여주기 위해 위치와 소스를 보관한다. */
public final class UiParseException extends Exception {
    private final int line;
    private final int column;
    private final String file;
    private final String source;

    public UiParseException(String message, int line) { this(message, line, -1); }

    public UiParseException(String message, int line, int column) { this(message, line, column, null, null); }

    private UiParseException(String message, int line, int column, String file, String source) {
        super(message);
        this.line = line;
        this.column = column;
        this.file = file;
        this.source = source;
    }

    public int line() { return line; }

    /** 열(1부터, 모르면 -1). */
    public int column() { return column; }

    /** 파일 경로(모르면 null). */
    public String file() { return file; }

    /** 어느 파일의 어떤 텍스트였는지 붙인 사본(이미 붙어 있으면 그대로). */
    public UiParseException located(String file, String source) {
        if (this.file != null) return this;
        UiParseException e = new UiParseException(getMessage(), line, column, file, source);
        e.setStackTrace(getStackTrace());
        return e;
    }

    /** 오류 화면용 진단(XML 오류). */
    public UiDiagnostic diagnostic() {
        UiDiagnostic d = UiDiagnostic.error(UiDiagnostic.Kind.XML, getMessage());
        if (line > 0 || file != null) d = d.at(new SourcePos(file, line, column)).withFrameFrom(source);
        return d;
    }
}
