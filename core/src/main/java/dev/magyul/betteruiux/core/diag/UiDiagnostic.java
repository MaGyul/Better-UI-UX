package dev.magyul.betteruiux.core.diag;

import java.util.ArrayList;
import java.util.List;

/**
 * UI 오류/경고 하나. 개발 모드의 오류 화면({@link ErrorPanel})과 비개발 모드의 띠, 로그가 모두 이것을 쓴다.
 *
 * @param pos   위치(모르면 null)
 * @param stack 스택 프레임(위가 가장 안쪽), 없으면 빈 목록
 * @param frame 오류 줄 주변 소스(없으면 null)
 */
public record UiDiagnostic(Severity severity, Kind kind, String message, SourcePos pos, List<String> stack, CodeFrame frame) {
    public enum Severity { ERROR, WARNING }

    /** 오류의 출처. 오류 화면 머리의 꼬리표가 된다. */
    public enum Kind { XML, CSS, SCRIPT, RUNTIME, RESOURCE, SCREEN }

    private static final int MAX_STACK = 40;

    public UiDiagnostic {
        if (message == null) message = "";
        stack = stack == null ? List.of() : List.copyOf(stack.size() > MAX_STACK ? stack.subList(0, MAX_STACK) : stack);
    }

    public static UiDiagnostic error(Kind kind, String message) { return new UiDiagnostic(Severity.ERROR, kind, message, null, List.of(), null); }

    public static UiDiagnostic warning(Kind kind, String message) { return new UiDiagnostic(Severity.WARNING, kind, message, null, List.of(), null); }

    public boolean isError() { return severity == Severity.ERROR; }

    public UiDiagnostic at(SourcePos p) { return new UiDiagnostic(severity, kind, message, p, stack, frame); }

    public UiDiagnostic withStack(List<String> s) { return new UiDiagnostic(severity, kind, message, pos, s, frame); }

    public UiDiagnostic withFrame(CodeFrame f) { return new UiDiagnostic(severity, kind, message, pos, stack, f); }

    /** 위치가 있고 소스를 알면 코드 프레임을 붙인다. */
    public UiDiagnostic withFrameFrom(String source) {
        if (frame != null || pos == null || pos.line() <= 0 || source == null) return this;
        return withFrame(CodeFrame.capture(source, pos.line(), pos.column()));
    }

    /** 같은 오류인지 가르는 키(반복되면 횟수만 늘린다). */
    public String key() { return severity + "|" + kind + "|" + message + "|" + (pos == null ? "" : pos); }

    /** 자바 예외의 스택(가장 안쪽부터, 원인 포함). */
    public static List<String> javaStack(Throwable t, int max) {
        List<String> out = new ArrayList<>();
        for (Throwable c = t; c != null && out.size() < max; c = c.getCause() == c ? null : c.getCause()) {
            if (c != t) out.add("Caused by: " + c);
            for (StackTraceElement e : c.getStackTrace()) {
                if (out.size() >= max) break;
                out.add("at " + e);
            }
        }
        return out;
    }

    /** 로그 한 덩어리: 메시지, 위치, 코드 프레임, 스택. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(kind).append("] ").append(message);
        if (pos != null && !pos.toString().isEmpty()) sb.append("\n  at ").append(pos);
        if (frame != null) sb.append('\n').append(frame.render().stripTrailing());
        for (String s : stack) sb.append("\n    ").append(s);
        return sb.toString();
    }
}
