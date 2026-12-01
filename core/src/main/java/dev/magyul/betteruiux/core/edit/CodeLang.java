package dev.magyul.betteruiux.core.edit;

import java.util.Locale;

/** 코드 에디터 색칠 언어. 파일 이름(확장자)으로 고른다. */
enum CodeLang {
    XML, CSS, JS, GLSL, PLAIN;

    /** .uiml .xml → XML, .uicss .css → CSS, .uijs .js .cjs .mjs .json → JS, .fsh .glsl → GLSL(팩 셰이더, F10f), 그 밖은 PLAIN (대소문자 무시). */
    static CodeLang of(String fileName) {
        if (fileName == null) return PLAIN;
        String f = fileName.toLowerCase(Locale.ROOT);
        int dot = f.lastIndexOf('.');
        if (dot < 0) return PLAIN;
        return switch (f.substring(dot + 1)) {
            case "uiml", "xml" -> XML;
            case "uicss", "css" -> CSS;
            case "uijs", "js", "cjs", "mjs", "json" -> JS;
            case "fsh", "glsl" -> GLSL;
            default -> PLAIN;
        };
    }
}
