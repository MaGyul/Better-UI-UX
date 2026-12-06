package dev.magyul.betteruiux.mc26.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * 화면을 스스로 게임으로 닫을 때 서버의 메뉴도 함께 닫는다(screen-replace-plan 3.1, code-issues 8.5-2·8.5-13).
 * {@code setScreen(null)} 만 부르면 화면의 {@code removed()}(클라이언트 {@code menu.removed})만 돌고 닫기 패킷이 가지 않는다.
 * 그러면 서버는 상자를 연 채로 두고(다음 인벤토리 클릭이 "mismatching container" 로 버려진다), 플레이어 인벤토리 메뉴의
 * 커서·2x2 제작 칸 아이템은 서버에 남아 접속을 끊거나 죽을 때 떨어진다.
 *
 * <p>스크립트의 {@code screen.close()}·{@code game.resume()}·{@code inventory.close()} 와 부모 없는 팩 화면의 Esc 가 쓴다.
 * 서버가 보낸 닫기, 다른 모드의 {@code setScreen}, 자식 화면 열기, {@code removed()} 에서는 부르지 않는다(8.7: 서버가 이미 돌려놓았고,
 * 늦게 간 닫기 패킷이 서버가 같은 틱에 연 새 메뉴를 닫아 버린다).
 */
public final class ScreenClose {
    private ScreenClose() {}

    /**
     * 게임으로 돌아간다. {@code onClose} 가 바닐라 닫기인 컨테이너 화면(대체된 컨테이너는 원래 화면이 {@code onClose} 를 재정의하지 않았을 때)은
     * Esc 와 같은 {@code onClose()}(닫기 패킷 하나, 번들 호버 되돌리기), 그 밖에 컨테이너가 열려 있으면 {@code closeContainer()}, 아니면 커서·제작 칸을
     * 돌려놓고 {@code setScreen(null)}. 원래 화면의 {@code onClose} 는 부모 화면이나 확인 화면으로 갈 수 있어 대체돼도 부르지 않는다(screen-replace-plan 3.3).
     * 세 분기는 서로 배타적이라 닫기 패킷이 두 번 가지 않는다. 렌더 스레드에서.
     */
    public static void toGame(Minecraft mc) {
        LocalPlayer p = mc.player;
        Screen cur = mc.gui.screen();
        if (p != null && mc.getConnection() != null) {
            if (cur instanceof AbstractContainerScreen<?> acs && acs.getMenu() == p.containerMenu
                    && (cur instanceof UiContainerScreen host ? !host.closesThroughOriginal() : declaresNoOnClose(acs))) {
                acs.onClose();
                return;
            }
            if (cur instanceof AbstractContainerScreen<?> || p.hasContainerOpen()) {   // onClose 를 바꾼 모드 화면(대체돼도), 크리에이티브, 컨테이너 위 자식 화면
                p.closeContainer();
                return;
            }
            returnCursor(mc);
        }
        mc.gui.setScreen(null);
    }

    /**
     * 자식 화면(팩 하위 화면, 오류 화면)을 닫고 {@code parent} 로 돌아간다. 부모가 컨테이너 화면인데 그 메뉴가 그사이 닫혔으면(서버가 닫았다,
     * 차원 이동으로 새 플레이어) 죽은 컨테이너를 다시 보이지 않고 게임으로 간다(screen-replace-plan 3.4, code-issues 8.5-11). 렌더 스레드에서.
     */
    public static void toParent(Minecraft mc, Screen parent) {
        LocalPlayer p = mc.player;
        if (parent instanceof MenuAccess<?> ma && (p == null || ma.getMenu() != p.containerMenu)) toGame(mc);
        else mc.gui.setScreen(parent);
    }

    /**
     * 플레이어 인벤토리 메뉴가 열린 채(컨테이너 없음) 팩 화면이 스스로 닫힐 때: 커서나 2x2 제작 칸에 아이템이 있으면 서버에 닫기 패킷을 보내
     * 인벤토리로 돌려놓게 한다(서버는 닫기 패킷을 받을 때만 돌려놓는다). 비어 있으면 아무것도 보내지 않는다. 렌더 스레드에서.
     */
    /**
     * 미루지 않은 {@code setScreen(null)} 이 있었다(GuiScreenMixin → {@link ScreenClosing#deferToGame}). 원래 화면의 {@code onClose} 가
     * 게임으로 갔는지 볼 때 쓴다: 그 안에서 다른 모드의 닫기 리스너가 새 화면을 열어도 게임으로 간 것은 남는다. 렌더 스레드 전용.
     */
    static boolean wentToGame;

    public static void returnCursor(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.getConnection() == null) return;
        if (p.containerMenu != p.inventoryMenu) return;   // 서버가 막 상자를 열었다(MenuScreens 가 setScreen 전에 containerMenu 를 바꾼다)
        boolean grid = false;
        for (int k = InventoryMenu.CRAFT_SLOT_START; k < InventoryMenu.CRAFT_SLOT_END; k++) grid |= p.inventoryMenu.getSlot(k).hasItem();
        if (p.inventoryMenu.getCarried().isEmpty() && !grid) return;
        mc.getConnection().send(new ServerboundContainerClosePacket(InventoryMenu.CONTAINER_ID));
        p.inventoryMenu.removed(p);                       // AbstractContainerScreen.removed 와 같다(클라이언트에서는 결과 칸만 비운다)
    }

    /** 화면 클래스가 {@code onClose} 를 재정의하지 않았나(그러면 {@code onClose()} 가 Esc 와 같은 바닐라 닫기다). */
    private static boolean declaresNoOnClose(AbstractContainerScreen<?> acs) {
        try {
            return acs.getClass().getMethod("onClose").getDeclaringClass() == AbstractContainerScreen.class;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
