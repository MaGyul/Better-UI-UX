package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

/**
 * {@code uiux:text} (READ): 게임의 번역과 글자 서식. 번역 키 + 인자({@code selectWorld.version} 같은 {@code %s} 키), 서식 코드(§)나
 * JSON 텍스트 컴포넌트를 색·굵기 등이 붙은 조각(span) 목록으로 바꾸기, 글자 너비.
 * span: {@code {text, color: "#RRGGBB"|null, bold, italic, underlined, strikethrough, obfuscated, font}}.
 */
public final class TextModule implements ScriptModule {
    static final String NAME = "uiux:text";
    private static final List<String> FUNCTIONS = List.of("translate", "has", "format", "strip", "width");
    private static final int MAX_TEXT = 32_768, MAX_SPANS = 2_048;

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 게임 번역: translate('selectWorld.version', 'x') → 문구(모르는 키면 키 그대로). */
                  translate(key, ...args) { return host.call('translate', String(key), args.map(String)); },
                  /** 번역 키가 있는가. */
                  has(key) { return host.call('has', String(key)); },
                  /** § 서식 문자열이나 JSON 텍스트 컴포넌트(객체 또는 JSON 문자열) → [{text, color, bold, italic, underlined, strikethrough, obfuscated, font}]. */
                  format(text) { return host.call('format', typeof text === 'string' ? text : JSON.stringify(text), typeof text !== 'string'); },
                  /** 서식 코드를 지운 글자. */
                  strip(text) { return host.call('strip', String(text)); },
                  /** 게임 글꼴로 그렸을 때의 너비(px). */
                  width(text) { return host.call('width', String(text)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) { return (fn, args) -> call(ctx, fn, args); }

    private static String limited(String s) {
        if (s.length() > MAX_TEXT) throw new IllegalArgumentException("text is too long (max " + MAX_TEXT + ")");
        return s;
    }

    private static Object call(ModuleContext ctx, String fn, List<Object> args) {
        return switch (fn) {
            case "translate" -> {
                String key = ModuleArgs.str(args, 0, "key");
                List<Object> a = ModuleArgs.at(args, 1) instanceof List<?> l ? new ArrayList<>(l) : List.of();
                yield Component.translatable(key, a.stream().limit(16).map(String::valueOf).toArray()).getString();
            }
            case "has" -> net.minecraft.locale.Language.getInstance().has(ModuleArgs.str(args, 0, "key"));
            case "format" -> {
                String text = limited(ModuleArgs.str(args, 0, "text"));
                boolean json = Boolean.TRUE.equals(ModuleArgs.at(args, 1)) || text.startsWith("{") || text.startsWith("[");
                Component c = json ? parseJson(text) : null;
                yield spans(c != null ? c : legacy(text));
            }
            case "strip" -> {
                String s = ChatFormatting.stripFormatting(limited(ModuleArgs.str(args, 0, "text")));
                yield s == null ? "" : s;
            }
            case "width" -> {
                String text = limited(ModuleArgs.str(args, 0, "text"));
                yield ctx.onRender(() -> Minecraft.getInstance().font.width(text));
            }
            default -> null;
        };
    }

    /** JSON 텍스트 컴포넌트(레지스트리가 필요 없는 부분만: 글자, 번역, 서식). 읽지 못하면 null. */
    public static Component parseJson(String json) {
        try {
            com.google.gson.JsonElement el = com.google.gson.JsonParser.parseString(json);
            return net.minecraft.network.chat.ComponentSerialization.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, el).result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** § 서식 코드 문자열 → 컴포넌트. */
    public static Component legacy(String text) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '§' && i + 1 < text.length()) {
                ChatFormatting f = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(i + 1)));
                if (f != null) {
                    if (!run.isEmpty()) {
                        out.append(Component.literal(run.toString()).withStyle(style));
                        run.setLength(0);
                    }
                    style = style.applyLegacyFormat(f);                    // 색 코드는 서식을 지우고, §r 은 모두 지운다(바닐라와 같다)
                    i++;
                    continue;
                }
            }
            run.append(ch);
        }
        if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(style));
        return out;
    }

    /** 컴포넌트 → 조각 목록(같은 서식이 이어지면 합친다). */
    static List<Object> spans(Component c) {
        List<Map<String, Object>> out = new ArrayList<>();
        c.visit((FormattedText.StyledContentConsumer<Object>) (style, text) -> {
            if (text.isEmpty()) return Optional.empty();
            Map<String, Object> span = span(style, text);
            if (!out.isEmpty()) {
                Map<String, Object> last = out.get(out.size() - 1);
                if (sameStyle(last, span)) {
                    last.put("text", last.get("text") + text);
                    return Optional.empty();
                }
            }
            if (out.size() >= MAX_SPANS) return Optional.of(Boolean.TRUE);
            out.add(span);
            return Optional.empty();
        }, Style.EMPTY);
        return new ArrayList<>(out);
    }

    private static Map<String, Object> span(Style s, String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("text", text);
        m.put("color", s.getColor() == null ? null : String.format("#%06X", s.getColor().getValue() & 0xFFFFFF));
        m.put("bold", s.isBold());
        m.put("italic", s.isItalic());
        m.put("underlined", s.isUnderlined());
        m.put("strikethrough", s.isStrikethrough());
        m.put("obfuscated", s.isObfuscated());
        m.put("font", s.getFont() instanceof net.minecraft.network.chat.FontDescription.Resource r ? r.id().toString() : null);
        return m;
    }

    private static boolean sameStyle(Map<String, Object> a, Map<String, Object> b) {
        for (String k : List.of("color", "bold", "italic", "underlined", "strikethrough", "obfuscated", "font")) {
            if (!java.util.Objects.equals(a.get(k), b.get(k))) return false;
        }
        return true;
    }
}
