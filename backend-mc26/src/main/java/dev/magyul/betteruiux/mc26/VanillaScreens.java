package dev.magyul.betteruiux.mc26;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 바닐라 화면 ↔ 화면 id({@code minecraft:title} ...). 대체(팩 manifest 의 {@code replaces})와 스크립트의
 * {@code openVanilla(id)} 가 이 표를 쓴다. 표에 없는 화면은 {@code class:<클래스 이름>} 이 id 다.
 *
 * <p>id 는 <b>정확한 클래스</b>로만 정한다: 바닐라 화면을 상속한 모드 화면은 바닐라 id 를 받지 않는다(그 모드가 화면을 바꾼 것이므로
 * 기본으로는 건드리지 않는다. 팩이 {@code class:...} 로 명시하면 대체할 수 있다).
 */
public final class VanillaScreens {
    private VanillaScreens() {}

    /** 화면 하나: id, 클래스, 바닐라 위젯으로 칠 번역 키(이 키가 아닌 일반 Button 은 다른 모드가 붙인 것으로 본다), 새로 여는 방법. */
    record Entry(String id, Class<? extends Screen> type, Set<String> vanillaKeys, Function<Screen, Screen> factory) {}

    private static final Map<String, Entry> BY_ID = new LinkedHashMap<>();
    private static final Map<Class<?>, Entry> BY_CLASS = new java.util.HashMap<>();

    private static void add(String id, Class<? extends Screen> type, Set<String> keys, Function<Screen, Screen> factory) {
        Entry e = new Entry(id, type, keys, factory);
        BY_ID.put(id, e);
        BY_CLASS.put(type, e);
    }

    private static Minecraft mc() { return Minecraft.getInstance(); }

    static {
        add("minecraft:title", net.minecraft.client.gui.screens.TitleScreen.class,
                Set.of("menu.singleplayer", "menu.multiplayer", "menu.online", "menu.options", "menu.quit", "menu.playdemo", "menu.resetdemo",
                        "options.language", "options.accessibility", "title.credits"),
                parent -> new net.minecraft.client.gui.screens.TitleScreen());
        add("minecraft:pause", net.minecraft.client.gui.screens.PauseScreen.class,
                Set.of("menu.returnToGame", "gui.advancements", "gui.stats", "menu.sendFeedback", "menu.reportBugs", "menu.options",
                        "menu.shareToLan", "menu.playerReporting", "menu.disconnect", "menu.returnToMenu", "menu.server_links",
                        "options.worldOptions.button", "menu.game", "menu.paused", "menu.feedback", "menu.custom_options"),
                parent -> new net.minecraft.client.gui.screens.PauseScreen(true));
        add("minecraft:options", net.minecraft.client.gui.screens.options.OptionsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.OptionsScreen(parent, mc().options));
        add("minecraft:select_world", net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class, Set.of(),
                net.minecraft.client.gui.screens.worldselection.SelectWorldScreen::new);
        add("minecraft:multiplayer", net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class, Set.of(),
                net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen::new);
        add("minecraft:realms", com.mojang.realmsclient.RealmsMainScreen.class, Set.of(), com.mojang.realmsclient.RealmsMainScreen::new);
        add("minecraft:language", net.minecraft.client.gui.screens.options.LanguageSelectScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.LanguageSelectScreen(parent, mc().options, mc().getLanguageManager()));
        add("minecraft:accessibility", net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen(parent, mc().options));
        add("minecraft:credits", net.minecraft.client.gui.screens.CreditsAndAttributionScreen.class, Set.of(),
                net.minecraft.client.gui.screens.CreditsAndAttributionScreen::new);
        add("minecraft:advancements", net.minecraft.client.gui.screens.advancements.AdvancementsScreen.class, Set.of(), parent -> {
            var conn = mc().getConnection();
            return conn == null ? null : new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(conn.getAdvancements(), parent);
        });
        add("minecraft:stats", net.minecraft.client.gui.screens.achievement.StatsScreen.class, Set.of(),
                parent -> mc().player == null ? null : new net.minecraft.client.gui.screens.achievement.StatsScreen(parent, mc().player.getStats()));
        add("minecraft:chat", net.minecraft.client.gui.screens.ChatScreen.class, Set.of(), null);
        // 옵션 하위 화면
        add("minecraft:video_settings", net.minecraft.client.gui.screens.options.VideoSettingsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(parent, mc(), mc().options));
        add("minecraft:sound_options", net.minecraft.client.gui.screens.options.SoundOptionsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.SoundOptionsScreen(parent, mc().options));
        add("minecraft:controls", net.minecraft.client.gui.screens.options.controls.ControlsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.controls.ControlsScreen(parent, mc().options));
        add("minecraft:keybinds", net.minecraft.client.gui.screens.options.controls.KeyBindsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(parent, mc().options));
        add("minecraft:mouse_settings", net.minecraft.client.gui.screens.options.MouseSettingsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.MouseSettingsScreen(parent, mc().options));
        add("minecraft:chat_options", net.minecraft.client.gui.screens.options.ChatOptionsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.ChatOptionsScreen(parent, mc().options));
        add("minecraft:skin_customization", net.minecraft.client.gui.screens.options.SkinCustomizationScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(parent, mc().options));
        add("minecraft:online_options", net.minecraft.client.gui.screens.options.OnlineOptionsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.OnlineOptionsScreen(parent, mc().options));
        add("minecraft:font_options", net.minecraft.client.gui.screens.options.FontOptionsScreen.class, Set.of(),
                parent -> new net.minecraft.client.gui.screens.options.FontOptionsScreen(parent, mc().options));
    }

    /** 화면의 id: 표에 있으면 바닐라 id, 없으면 {@code class:<클래스 이름>}. null 이면 null. */
    public static String id(Screen screen) {
        if (screen == null) return null;
        Entry e = BY_CLASS.get(screen.getClass());
        return e != null ? e.id() : "class:" + screen.getClass().getName();
    }

    static Entry entry(Screen screen) { return screen == null ? null : BY_CLASS.get(screen.getClass()); }

    static Entry entry(String id) { return BY_ID.get(id); }

    /** 스크립트가 열 수 있는 바닐라 화면 id 들. */
    public static List<String> openable() {
        return BY_ID.values().stream().filter(e -> e.factory() != null).map(Entry::id).toList();
    }

    /** id 의 바닐라 화면을 새로 만든다(열 수 없는 화면이거나 지금 상태에서 못 만들면 null). */
    static Screen create(String id, Screen parent) {
        Entry e = BY_ID.get(id);
        return e == null || e.factory() == null ? null : e.factory().apply(parent);
    }
}
