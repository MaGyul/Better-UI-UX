package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;

/** {@code uiux:} 내장 스크립트 모듈을 등록한다(목록과 단계는 docs/script-modules.md). */
final class BuiltinModules {
    private BuiltinModules() {}

    private static boolean done;

    static synchronized void register() {
        if (done) return;
        done = true;
        for (ScriptModule m : new ScriptModule[] {new ScreenModule(), new GameModule(), new TextModule(), new SoundModule(),
                new OptionsModule(), new KeybindsModule(), new ClipboardModule(), new WorldsModule(), new ServersModule(),
                new ItemModule(), new InventoryModule(), new PlayerModule()}) {
            ScriptModules.global().replace(m);
        }
    }
}
