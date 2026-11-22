package dev.magyul.betteruiux.mc26.screen;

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
 * <p>표의 id 는 <b>정확한 클래스</b>로만 정한다: 바닐라 화면을 상속한 모드 화면은 바닐라 id 를 받지 않는다(그 모드가 화면을 바꾼 것이므로
 * 기본으로는 건드리지 않는다. 팩이 {@code class:...} 로 명시하면 대체할 수 있다).
 * 컨테이너 화면은 예외다({@link #containerId}): {@code AbstractContainerScreen}/{@code AbstractRecipeBookScreen} 을 바로 상속한 모드 화면도 메뉴 종류의
 * id 를 받는다. 그래서 바닐라 메뉴({@code ChestMenu} 의 {@code generic_9x3}, {@code InventoryMenu} 의 {@code minecraft:inventory})에 쓰는 모드의 직속
 * 화면은 팩의 상자·인벤토리 문서로 대체될 수 있다(screen-replace-plan 2.5). 바닐라 컨테이너 화면을 다시 상속한 모드 화면은 받지 않는다.
 */
public final class VanillaScreens {
    private VanillaScreens() {}

    /** 화면 하나: id, 클래스, 바닐라 위젯으로 칠 번역 키(이 키가 아닌 일반 Button 은 다른 모드가 붙인 것으로 본다), 새로 여는 방법. */
    public record Entry(String id, Class<? extends Screen> type, Set<String> vanillaKeys, Function<Screen, Screen> factory) {}

    private static final Map<String, Entry> BY_ID = new LinkedHashMap<>();
    private static final Map<Class<?>, Entry> BY_CLASS = new java.util.HashMap<>();

    private static void add(String id, Class<? extends Screen> type, Set<String> keys, Function<Screen, Screen> factory) {
        Entry e = new Entry(id, type, keys, factory);
        BY_ID.put(id, e);
        BY_CLASS.put(type, e);
    }

    private static Minecraft mc() { return Minecraft.getInstance(); }

    /**
     * 타이틀 화면이 떠 있는가: 바닐라 {@code TitleScreen} 이거나 그것을 대신하는 우리 화면(기본 팩이 {@code minecraft:title} 을 대체한다).
     * 로딩이 끝났는지 보는 시작 작업(타입 정의, 편집기 브리지, 개발용 자동 열기, 스모크)이 함께 쓴다. 전에는 {@code TitleScreen} 만 봐서
     * 타이틀이 대체돼 있으면 월드에 들어갈 때까지 돌지 않았다(code-issues 8.5-12).
     */
    public static boolean isTitle(Screen s) {
        return s instanceof net.minecraft.client.gui.screens.TitleScreen
                || s instanceof UiHostScreen h && h.shadow() != null && h.shadow().original instanceof net.minecraft.client.gui.screens.TitleScreen;
    }

    static {
        add("minecraft:title", net.minecraft.client.gui.screens.TitleScreen.class,
                Set.of("menu.singleplayer", "menu.multiplayer", "menu.online", "menu.options", "menu.quit", "menu.playdemo", "menu.resetdemo",
                        "options.language", "options.accessibility", "title.credits", "gui.friends.open"),
                parent -> new net.minecraft.client.gui.screens.TitleScreen());
        add("minecraft:pause", net.minecraft.client.gui.screens.PauseScreen.class,
                Set.of("menu.returnToGame", "gui.advancements", "gui.stats", "menu.sendFeedback", "menu.reportBugs", "menu.options",
                        "menu.shareToLan", "menu.playerReporting", "menu.disconnect", "menu.returnToMenu", "menu.server_links",
                        "options.worldOptions.button", "menu.game", "menu.paused", "menu.feedback", "menu.custom_options", "gui.friends.open"),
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

    /** 화면의 id: 표에 있으면 바닐라 id, 컨테이너 화면이면 메뉴 종류로({@link #containerId}), 아니면 {@code class:<클래스 이름>}. null 이면 null. */
    public static String id(Screen screen) {
        if (screen == null) return null;
        Entry e = BY_CLASS.get(screen.getClass());
        if (e != null) return e.id();
        String c = containerId(screen);
        return c != null ? c : "class:" + screen.getClass().getName();
    }

    /**
     * 컨테이너 화면의 id: 메뉴 종류의 레지스트리 id 로 {@code <이름공간>:container/<이름>}(예: {@code minecraft:container/generic_9x3},
     * 모드 메뉴는 {@code mymod:container/backpack}). 플레이어 인벤토리는 {@code minecraft:inventory}.
     * 바닐라 컨테이너 화면을 상속한 모드 화면은(그 모드가 화면을 바꾼 것이라) 메뉴 id 를 받지 않는다. 컨테이너 화면이 아니면 null.
     * 우리 대체 화면({@link UiContainerScreen})도 직속 하위 클래스지만 메뉴 id 를 주지 않는다(screen-replace-plan 2.2).
     */
    static String containerId(Screen screen) {
        if (screen instanceof UiHostScreen) return null;
        if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> acs)) return null;
        if (screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) return null;   // 크리에이티브는 아직(후순위)
        Class<?> c = screen.getClass();
        boolean vanilla = c.getName().startsWith("net.minecraft.");
        Class<?> sup = c.getSuperclass();
        boolean directModScreen = sup == net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class
                || sup == net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen.class;
        if (!vanilla && !directModScreen) return null;
        if (acs.getMenu() instanceof net.minecraft.world.inventory.InventoryMenu) return "minecraft:inventory";
        try {
            net.minecraft.resources.Identifier key = net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(acs.getMenu().getType());
            return key == null ? null : key.getNamespace() + ":container/" + key.getPath();
        } catch (RuntimeException ex) {                                    // 종류가 없는 메뉴
            return null;
        }
    }

    public static Entry entry(Screen screen) { return screen == null ? null : BY_CLASS.get(screen.getClass()); }

    public static Entry entry(String id) { return BY_ID.get(id); }

    /** 스크립트가 열 수 있는 바닐라 화면 id 들. */
    public static List<String> openable() {
        return BY_ID.values().stream().filter(e -> e.factory() != null).map(Entry::id).toList();
    }

    /** id 의 바닐라 화면을 새로 만든다(열 수 없는 화면이거나 지금 상태에서 못 만들면 null). */
    public static Screen create(String id, Screen parent) {
        Entry e = BY_ID.get(id);
        return e == null || e.factory() == null ? null : e.factory().apply(parent);
    }
}
