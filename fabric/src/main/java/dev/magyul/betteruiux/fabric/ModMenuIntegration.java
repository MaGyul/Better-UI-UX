package dev.magyul.betteruiux.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.magyul.betteruiux.mc26.config.ConfigScreen;

/** ModMenu(선택 의존성)의 모드 목록에서 설정 버튼을 누르면 설정 화면을 연다. ModMenu 가 없으면 이 클래스는 불리지 않는다. */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ConfigScreen::create;
    }
}
