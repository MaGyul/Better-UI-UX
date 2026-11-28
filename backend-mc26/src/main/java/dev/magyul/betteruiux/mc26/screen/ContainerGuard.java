package dev.magyul.betteruiux.mc26.screen;

import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * 컨테이너 위에 연 화면이 그대로 게임으로 닫힐 때 서버의 메뉴도 닫는다(screen-replace-plan 3.2, code-issues 8.5-11).
 * 우리 API 가 컨테이너 위에 바닐라 화면(일시정지 등)을 열면, 그 화면의 "게임으로 돌아가기" 와 Esc 는 {@code setScreen(null)} 만 부른다.
 * 컨테이너 화면의 {@code removed()} 는 이미 돌았고 아무도 {@code closeContainer} 를 부르지 않아, 화면은 없는데 {@code containerMenu} 는 상자로
 * 남는다(서버는 상자를 연 채로 두고, 다음 인벤토리 클릭이 "mismatching container" 로 버려진다). 바닐라는 이런 상태를 만들지 않는다.
 *
 * <p>무장: 대체된 컨테이너 화면이 닫히지 않고 지워질 때({@code removed()} 인데 메뉴가 아직 열려 있음), 우리 API 가 컨테이너가 열린 동안 화면을 열 때.
 * 플레이어 인벤토리 메뉴는 무장하지 않는다(Esc·E 가 이미 닫기 패킷을 보냈다). 해제: 대체된 컨테이너 화면이 다시 보이거나 스스로 닫힐 때,
 * 메뉴가 바뀌었을 때(서버가 닫았거나 새로 열었다).
 *
 * <p>{@link #tick} 은 클라이언트 틱 시작에서 부른다. 틱 끝은 키 처리 뒤라, 같은 틱에 다른 상자를 여는 사용 패킷 뒤로 닫기 패킷이 가서
 * 서버가 새 상자를 닫는다. 모두 렌더 스레드에서.
 */
public final class ContainerGuard {
    private ContainerGuard() {}

    /** 무장한 메뉴(약한 참조: 버려진 메뉴를 붙잡지 않는다). 없으면 null. */
    private static WeakReference<AbstractContainerMenu> armed;

    /** {@code menu} 가 닫히지 않고 화면만 없어지면 닫는다. 플레이어 인벤토리 메뉴는 무장하지 않는다. */
    public static void arm(AbstractContainerMenu menu) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (menu == null || p == null || menu == p.inventoryMenu) return;
        armed = new WeakReference<>(menu);
    }

    /** 우리 API 가 화면을 열기 직전: 컨테이너가 열려 있으면 그 메뉴를 무장한다. */
    public static void armIfOpen(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p != null && p.hasContainerOpen()) arm(p.containerMenu);
    }

    /** 컨테이너가 다시 보이거나 스스로 닫혔다. */
    public static void disarm() { armed = null; }

    /** 무장한 메뉴가 있는가(GameTest 용). */
    public static boolean isArmed() { return armed != null; }

    /** 클라이언트 틱 시작: 화면이 없는데 무장한 메뉴가 아직 열려 있으면 Esc 처럼 서버에 닫기를 보내고 클라이언트 메뉴를 되돌린다. */
    public static void tick(Minecraft mc) {
        if (armed == null) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.getConnection() == null || p.containerMenu != armed.get() || !p.hasContainerOpen()) {
            armed = null;                                                  // 서버가 닫았거나 새로 열었다, 차원 이동으로 새 플레이어, 접속 끊김
            return;
        }
        if (mc.gui.screen() != null) return;                               // 아직 위에 화면이 있다(돌아올 수 있다)
        // closeContainer() 는 쓰지 않는다: 그 안의 setScreen(null) 이 저장된 채팅 화면을 되살릴 수 있고, 클라이언트 menu.removed 는 이미 돌았다
        mc.getConnection().send(new ServerboundContainerClosePacket(p.containerMenu.containerId));
        p.containerMenu = p.inventoryMenu;
        armed = null;
    }
}
