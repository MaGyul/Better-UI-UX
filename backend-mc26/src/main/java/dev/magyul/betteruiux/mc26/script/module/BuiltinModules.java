package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;

/** {@code uiux:} 내장 스크립트 모듈을 등록한다(목록과 단계는 docs/script-modules.md). */
public final class BuiltinModules {
    private BuiltinModules() {}

    private static boolean done;

    /** 클라이언트 틱마다(로더가 부른다): 모듈들이 바뀐 게임 상태를 이벤트로 알린다. 렌더 스레드에서. */
    public static void tick() {
        PlayerModule.tickAll();
        ServersModule.tickAll();
        InventoryModule.tickAll();
        HudModule.tickAll();
        ChatModule.tickAll();
    }

    public static synchronized void register() {
        if (done) return;
        done = true;
        // 한 번에 등록한다: 이 뒤로는 uiux: 모듈이 새로 들어올 길이 없다
        ScriptModules.global().registerBuiltins(java.util.List.<ScriptModule>of(new ScreenModule(), new GameModule(), new TextModule(), new SoundModule(),
                new OptionsModule(), new KeybindsModule(), new ClipboardModule(), new WorldsModule(), new ServersModule(),
                new ItemModule(), new InventoryModule(), new PlayerModule(),
                new HudModule(), new ChatModule(), new AdvancementsModule(), new DisplayModule()));
    }
}
