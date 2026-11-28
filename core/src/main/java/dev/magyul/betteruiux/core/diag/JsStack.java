package dev.magyul.betteruiux.core.diag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** JS {@code err.stack} 글자("Error: msg\n    at fn (file.js:3:5)") 를 프레임 목록과 첫 위치로 나눈다. */
public final class JsStack {
    private JsStack() {}

    public record Parsed(List<String> frames, SourcePos top) {}

    private static final Pattern LOC = Pattern.compile("\\(?([^()\\s]*?):(\\d+)(?::(\\d+))?\\)?\\s*$");

    /** {@code stack} 의 "at ..." 줄만 프레임으로. 첫 프레임 중 위치가 있는 것(내부 런타임 파일 제외)이 {@code top}. */
    public static Parsed parse(String stack) {
        List<String> frames = new ArrayList<>();
        SourcePos top = null;
        if (stack == null) return new Parsed(frames, null);
        for (String raw : stack.split("\r?\n")) {
            String line = raw.trim();
            if (!line.startsWith("at ")) continue;
            frames.add(line);
            if (top == null) {
                SourcePos p = location(line);
                if (p != null && !internal(p.file())) top = p;
            }
        }
        return new Parsed(frames, top);
    }

    /** 한 줄의 {@code file:line:col}. 없으면 null. */
    public static SourcePos location(String frame) {
        Matcher m = LOC.matcher(frame);
        if (!m.find()) return null;
        int line = Integer.parseInt(m.group(2));
        int col = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return new SourcePos(m.group(1), line, col);
    }

    /** 모드가 스크립트 앞에 넣는 런타임 파일(prelude 등)과 이름 없는 소스는 사용자 위치로 치지 않는다. */
    public static boolean internal(String file) {
        return file.isEmpty() || file.startsWith("uiux:") || file.startsWith("better-uiux:") || file.startsWith("<") || file.matches("\\d\\d-[a-z-]+\\.js");
    }
}
