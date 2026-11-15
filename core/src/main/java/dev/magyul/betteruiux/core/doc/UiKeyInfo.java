package dev.magyul.betteruiux.core.doc;

/**
 * 스크립트 키 이벤트에 실을 정보. {@code key}/{@code code} 는 브라우저 KeyboardEvent 와 같은 이름을 쓴다
 * (예: key "Enter", "a", "ArrowLeft" / code "Enter", "KeyA", "ArrowLeft").
 */
public record UiKeyInfo(String key, String code, boolean alt, boolean meta) {
    /** UiKey 만 알 때의 기본값. */
    public static UiKeyInfo of(UiKey k) {
        String name = switch (k == null ? UiKey.OTHER : k) {
            case ENTER -> "Enter";
            case SPACE -> " ";
            case ESCAPE -> "Escape";
            case BACKSPACE -> "Backspace";
            case DELETE -> "Delete";
            case LEFT -> "ArrowLeft";
            case RIGHT -> "ArrowRight";
            case UP -> "ArrowUp";
            case DOWN -> "ArrowDown";
            case HOME -> "Home";
            case END -> "End";
            case TAB -> "Tab";
            case A -> "a";
            case C -> "c";
            case V -> "v";
            case X -> "x";
            case OTHER -> "Unidentified";
        };
        String code = switch (k == null ? UiKey.OTHER : k) {
            case SPACE -> "Space";
            case A -> "KeyA";
            case C -> "KeyC";
            case V -> "KeyV";
            case X -> "KeyX";
            case OTHER -> "";
            default -> name;
        };
        return new UiKeyInfo(name, code, false, false);
    }

    /** 글자 하나의 code(영문/숫자만 알 수 있다). */
    public static String codeOf(char c) {
        if (c >= 'a' && c <= 'z') return "Key" + Character.toUpperCase(c);
        if (c >= 'A' && c <= 'Z') return "Key" + c;
        if (c >= '0' && c <= '9') return "Digit" + c;
        if (c == ' ') return "Space";
        return "";
    }
}
