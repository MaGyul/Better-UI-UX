package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.display.DisplayOptions;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.mc26.display.DisplayManager;
import dev.magyul.betteruiux.mc26.display.ScriptDisplays;
import java.util.List;

/**
 * {@code uiux:display} (READ, {@code show move set close} 는 WRITE): 월드에 UI 를 놓는다(UI Display, F13c). 놓은 문서가 닫히면 함께 닫힌다.
 * 표시물 안의 문서는 {@code self} 로 자기 자리를 안다.
 */
public final class DisplayModule implements ScriptModule {
    static final String NAME = "uiux:display";
    private static final List<String> WRITES = List.of("show", "move", "set", "close"), FUNCTIONS = List.of("begin", "show", "move", "set", "close", "closed", "self");

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public Access access(String fn) { return WRITES.contains(fn) ? Access.WRITE : Access.READ; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                host.call('begin');                    // 스크립트가 다시 시작됐으면 앞의 것이 놓은 표시물을 치운다
                class Display {
                  #id; #screen;
                  constructor(id, screen) { this.#id = id; this.#screen = screen; Object.freeze(this); }
                  /** 놓을 때 준 화면 id 나 경로. */
                  get screen() { return this.#screen; }
                  /** 닫혔는가: close() 했거나, 월드를 나갔거나, 따라갈 엔티티가 없거나 없어졌다. */
                  get closed() { return host.call('closed', this.#id); }
                  /** 옮긴다: {x, y, z, yaw, pitch, dimension}. 적지 않은 것은 그대로다. */
                  move(place) { host.call('move', this.#id, place); }
                  /** 그 문서의 document.data 를 바꾼다: set('price', 3) 또는 set({price: 3}). show 할 때 data 를 준 것만. */
                  set(name, value) { host.call('set', this.#id, name !== null && typeof name === 'object' ? name : {[String(name)]: value}); }
                  close() { host.call('close', this.#id); }
                }
                const out = {
                  /** 월드에 놓는다: show('./sign.uiml', {x, y, z, width: 160, height: 90, data: {price: 3}}). 로컬 팩만. */
                  show(screen, options) { return new Display(host.call('show', String(screen), options), String(screen)); },
                  /** 이 문서를 보이는 표시물: {screen, width, height, x, y, z, dimension, distance, visible, entity}. 표시물 안이 아니면 null. */
                  get self() { return host.call('self'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        ScriptDisplays displays = new ScriptDisplays(ctx.document(), ctx::onRenderLater);
        return new ScriptModule.Session() {
            @Override
            public Object call(String fn, List<Object> args) {
                return switch (fn) {
                    case "begin" -> {
                        displays.closeAll(false);
                        yield null;
                    }
                    case "show" -> displays.show(ModuleArgs.str(args, 0, "screen").trim(), DisplayOptions.read(ModuleArgs.opts(args, 1)));
                    case "move" -> {
                        displays.move(id(args), DisplayOptions.Place.read(ModuleArgs.opts(args, 1)));
                        yield null;
                    }
                    case "set" -> {
                        displays.set(id(args), DisplayOptions.data(ModuleArgs.opts(args, 1)));
                        yield null;
                    }
                    case "close" -> {
                        displays.close(id(args));
                        yield null;
                    }
                    case "closed" -> displays.closed(id(args));
                    case "self" -> ctx.onRender(() -> DisplayManager.self(ctx.document()));
                    default -> null;
                };
            }

            private int id(List<Object> args) { return ModuleArgs.integer(args, 0, "id"); }

            @Override
            public void close() { displays.closeAll(true); }
        };
    }
}
