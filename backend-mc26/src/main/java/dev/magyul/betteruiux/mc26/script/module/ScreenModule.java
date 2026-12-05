package dev.magyul.betteruiux.mc26.script.module;


import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.ScreenClose;
import dev.magyul.betteruiux.mc26.screen.ShadowScreen;
import dev.magyul.betteruiux.mc26.screen.UiHostScreen;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.script.ScriptDom.DomError;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;

/**
 * {@code uiux:screen}: 스크립트가 있는 화면 자신. 닫기/뒤로, 다른 팩 화면 열기, 대체한 원래 화면의 정보와
 * 다른 모드가 붙인 위젯(외래 위젯) 다루기. 이벤트: {@code resize} {width, height}, {@code foreign} [위젯...],
 * {@code vanilla}(원래 화면의 위젯·목록 줄 구성이 바뀜: 목록을 다 읽음, 서버 추가 등. {@code vanilla()} 로 다시 읽어 줄을 만든다).
 */
public final class ScreenModule implements ScriptModule {
    static final String NAME = "uiux:screen";
    private static final List<String> FUNCTIONS = List.of("info", "back", "close", "open", "foreignWidgets", "press", "vanilla", "vanillaValue");
    /** 열린 세션들(화면 크기 변화를 알린다). */
    private static final List<Session> SESSIONS = new CopyOnWriteArrayList<>();

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public Access access(String fn) { return fn.equals("press") ? Access.WRITE : Access.READ; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 이 화면의 정보: {id, replaces, title, width, height, pause, open, params}. */
                  get info() { return host.call('info'); },
                  get id() { return host.call('info').id; },
                  /** 대신하고 있는 원래 화면의 id(minecraft:title ...). 대체 화면이 아니면 null. */
                  get replaces() { return host.call('info').replaces; },
                  get width() { return host.call('info').width; },
                  get height() { return host.call('info').height; },
                  /** 이 화면을 연 서버가 넘긴 값(ServerSync.open 의 params). 없으면 빈 객체. */
                  get params() { return host.call('info').params; },
                  /** 원래 화면이 닫히던 대로 닫는다(부모 화면으로, 게임으로). */
                  back() { host.call('back'); },
                  /** 화면을 닫는다(게임으로, 월드 밖이면 타이틀 화면으로). 열린 컨테이너는 Esc 처럼 서버에서도 닫는다. */
                  close() { host.call('close'); },
                  /** 다른 화면을 연다: 팩 화면 id(packs:x/y) 또는 이 문서 기준 상대 경로('./other.uiml'). 닫으면 이 화면으로 돌아온다. 서버가 연 화면에서는 팩 id 를 쓸 수 없다(SecurityError). */
                  open(ref) { host.call('open', String(ref)); },
                  /** 다른 모드가 원래 화면에 붙인 위젯: [{id, mod, kind, text, key, active, x, y, width, height}]. */
                  foreignWidgets() { return host.call('foreignWidgets'); },
                  /**
                   * 대체한 원래 화면의 위젯과 목록 줄(vanilla="index:n" / "entry:n" 으로 묶을 때 쓴다):
                   * {widgets: [{index, type, kind, key, text, active, visible, x, y, width, height, list, entry, value}],
                   *  entries: [{index, type, list, label, x, y, width, height}]}. kind: list, slider, edit, checkbox, cycle, icon, button, text, other.
                   * 대체 화면이 아니면 null.
                   */
                  vanilla() { return host.call('vanilla'); },
                  /** 원래 화면의 값 하나(경로: 'tabs.size', 'tabs.0.type', 'selectedTab.title'): 글자, 숫자, 참/거짓, 열거형 이름, 아이템 id, 목록. 그 밖은 null. */
                  vanillaValue(path) { return host.call('vanillaValue', String(path)); },
                  /** 외래 위젯 하나를 누른다(로컬 팩만). 눌렀으면 true. */
                  press(id) { return host.call('press', id); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    /** 화면 크기가 바뀌었을 때(UiScreen 이 부른다). */
    public static void resized(UiDocument doc, int width, int height) {
        for (Session s : SESSIONS) if (s.ctx.document() == doc) s.ctx.emit("resize", Map.of("width", width, "height", height));
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Session s = new Session(ctx);
        SESSIONS.add(s);
        ctx.onRenderLater(() -> {
            UiHostScreen screen = s.screen();
            ShadowScreen sh = screen == null ? null : screen.shadow();
            if (sh != null) sh.setOnForeignChanged(() -> ctx.emit("foreign", foreignList(sh)));
            ShadowScreen bound = ShadowScreen.of(ctx.document());
            if (bound != null) bound.binding.setOnStructureChanged(() -> ctx.emit("vanilla", Map.of()));   // 원래 화면의 위젯·줄 구성이 바뀜
        });
        return s;
    }

    static List<Object> foreignList(ShadowScreen sh) {
        List<Object> out = new ArrayList<>();
        for (ShadowScreen.Foreign f : sh.foreign()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", f.id());
            m.put("mod", f.mod());
            m.put("kind", f.kind());
            m.put("text", f.text());
            m.put("key", f.key());
            m.put("active", f.widget().active);
            m.put("x", f.widget().getX());
            m.put("y", f.widget().getY());
            m.put("width", f.widget().getWidth());
            m.put("height", f.widget().getHeight());
            out.add(m);
        }
        return out;
    }

    private static final class Session implements ScriptModule.Session {
        final ModuleContext ctx;

        Session(ModuleContext ctx) { this.ctx = ctx; }

        /** 이 문서를 보여 주는 화면(지금 열려 있지 않으면 null). 렌더 스레드에서. */
        UiHostScreen screen() {
            if (Minecraft.getInstance().gui.screen() instanceof UiHostScreen s && s.document() == ctx.document()) return s;
            return null;
        }

        private UiHostScreen requireScreen() {
            UiHostScreen s = screen();
            if (s == null) throw new DomError("InvalidStateError", dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.script.module.screen_closed"));
            return s;
        }

        @Override
        public Object call(String fn, List<Object> args) {
            return switch (fn) {
                case "info" -> ctx.onRender(() -> {
                    UiHostScreen s = screen();
                    net.minecraft.client.gui.screens.Screen g = (net.minecraft.client.gui.screens.Screen) s;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", s == null ? null : s.uiId());
                    m.put("replaces", s == null ? null : s.replacedScreenId());
                    m.put("title", g == null ? "" : g.getTitle().getString());
                    m.put("width", g == null ? 0 : g.width);
                    m.put("height", g == null ? 0 : g.height);
                    m.put("pause", s != null && s.isPauseScreen());
                    m.put("open", s != null);
                    m.put("params", new LinkedHashMap<>(ctx.document().openParams()));   // 서버가 화면을 열며 넘긴 값(D26)
                    return m;
                });
                case "back" -> {
                    ctx.onRender(() -> {
                        requireScreen().onClose();
                        return null;
                    });
                    yield null;
                }
                case "close" -> {
                    ctx.onRender(() -> {
                        requireScreen();
                        ScreenClose.toGame(Minecraft.getInstance());   // 열린 컨테이너는 서버에서도 닫는다(code-issues 8.5-2)
                        return null;
                    });
                    yield null;
                }
                case "open" -> {
                    String ref = ModuleArgs.str(args, 0, "ref").trim();
                    // 팩 id(packs:x/y)로 여는 화면은 로컬 출처라 WRITE 모듈과 로컬 명령 허용 목록을 쓴다. 서버 화면이 READ 인 open 으로 그것을 열면
                    // 권한이 올라가므로(game.openScreen 은 WRITE) 서버 화면에서는 팩 id 를 받지 않는다(code-issues 8.1-5)
                    if (ref.contains(":") && ctx.origin().serverPack()) {
                        throw new dev.magyul.betteruiux.core.script.ScriptDom.DomError("SecurityError",
                                dev.magyul.betteruiux.core.i18n.I18n.tr("better_uiux.script.module.function_denied_server", NAME, "open(\"" + ref + "\")"));
                    }
                    ctx.onRender(() -> {
                        UiHostScreen parent = requireScreen();
                        String id = ref.contains(":") ? ref : parent.location().resolve(ref).id();
                        // 사용자 동작 없이 연 하위 화면은 실제 입력 없이 인벤토리를 바꾸지 못한다(code-issues 8.1-14)
                        UiOpener.openChild(id, (net.minecraft.client.gui.screens.Screen) parent,
                                dev.magyul.betteruiux.mc26.screen.UserActivation.allowed(ctx.document()));
                        return null;
                    });
                    yield null;
                }
                case "foreignWidgets" -> ctx.onRender(() -> {
                    UiHostScreen s = screen();
                    ShadowScreen sh = s == null ? null : s.shadow();
                    return sh == null ? List.of() : foreignList(sh);
                });
                case "vanillaValue" -> {
                    String p = ModuleArgs.str(args, 0, "path");
                    yield ctx.onRender(() -> {
                        ShadowScreen sh = ShadowScreen.of(ctx.document());
                        return sh == null ? null : dev.magyul.betteruiux.mc26.screen.VanillaBinding.plain(
                                dev.magyul.betteruiux.mc26.screen.VanillaBinding.path(sh.original, p), 0);
                    });
                }
                case "vanilla" -> ctx.onRender(() -> {
                    ShadowScreen sh = ShadowScreen.of(ctx.document());
                    if (sh == null) return null;
                    sh.binding.rememberStructure();                    // 읽은 구성이 기준: 그 뒤에 바뀌면 'vanilla' 이벤트가 간다
                    return dev.magyul.betteruiux.mc26.screen.VanillaBinding.describe(sh.original);
                });
                case "press" -> {
                    int id = ModuleArgs.integer(args, 0, "id");
                    yield ctx.onRender(() -> {
                        ShadowScreen sh = requireScreen().shadow();
                        return sh != null && sh.press(id);
                    });
                }
                default -> null;
            };
        }

        @Override
        public void close() { SESSIONS.remove(this); }
    }
}
