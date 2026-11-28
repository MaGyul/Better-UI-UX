package dev.magyul.betteruiux.core.xml;

import dev.magyul.betteruiux.core.diag.SourcePos;
import dev.magyul.betteruiux.core.diag.UiDiagnostic;

/** 파싱 실패. 오류 화면/에디터에 위치(줄·열·파일)와 코드 프레임을 보여주기 위해 위치와 소스를 보관한다. */
public final class UiParseException extends Exception {
    private final int line;
    private final int column;
    private final String file;
    private final String source;
    private final boolean tooDeep;

    public UiParseException(String message, int line) { this(message, line, -1); }

    public UiParseException(String message, int line, int column) { this(message, line, column, null, null, false); }

    private UiParseException(String message, int line, int column, String file, String source, boolean tooDeep) {
        super(message);
        this.line = line;
        this.column = column;
        this.file = file;
        this.source = source;
        this.tooDeep = tooDeep;
    }

    /** 요소가 {@link UiNode#MAX_DEPTH} 보다 깊게 겹쳐 거절한 것. */
    static UiParseException tooDeep(String message, int line, int column) { return tooDeep(message, line, column, null); }

    /** @param file 넘친 요소가 있던 파일(include 로 들어온 요소, 메인 문서면 null: 그때는 {@link #located} 로 붙인다) */
    static UiParseException tooDeep(String message, int line, int column, String file) { return new UiParseException(message, line, column, file, null, true); }

    /** 문법 오류가 아니라 깊이 상한({@link UiNode#MAX_DEPTH})에 걸린 것인지(스크립트 DOM 은 이때 다른 오류 이름을 쓴다). */
    public boolean tooDeep() { return tooDeep; }

    public int line() { return line; }

    /** 열(1부터, 모르면 -1). */
    public int column() { return column; }

    /** 파일 경로(모르면 null). */
    public String file() { return file; }

    /** 어느 파일의 어떤 텍스트였는지 붙인 사본(이미 붙어 있으면 그대로). */
    public UiParseException located(String file, String source) {
        if (this.file != null) return this;
        UiParseException e = new UiParseException(getMessage(), line, column, file, source, tooDeep);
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
