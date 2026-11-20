package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.doc.UiDataSources;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 내장 읽기 전용 데이터 소스: 문서 어디서나 {@code {player.health}} 처럼 쓸 수 있는 값들. 플레이어/월드가 없으면(타이틀 화면 등) 빈 값이나 0.
 * 쓰기는 지원하지 않는다(값을 바꾸려면 등록된 액션만 가능). 레지스트리는 {@link UiDataSources} 이고, 모드는 {@link UiApi#registerDataSource} 로 자기 값을 추가한다.
 *
 * <p>내장 값: fps, player.{health,maxHealth,food,saturation,air,maxAir,armor,xpLevel,xpProgress,slot,x,y,z,yaw,pitch,name,gamemode},
 * world.{time,day,dimension}.
 */
public final class DataSources {
    private DataSources() {}

    /** UiApi.init 이 한 번 부른다: 내장 소스를 붙이고, 늦게 등록한 소스는 렌더 스레드에서 열린 문서에 붙게 한다. */
    static void registerBuiltins() {
        UiDataSources.setDocumentThread(r -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) r.run();                                   // 아직 게임이 없다: 열린 문서도 없다
            else mc.execute(r);
        });
        Map<String, Supplier<?>> out = new HashMap<>();
        out.put("fps", () -> Minecraft.getInstance().getFps());
        player(out, "player.health", p -> num(p.getHealth()));
        player(out, "player.maxHealth", p -> num(p.getMaxHealth()));
        player(out, "player.food", p -> p.getFoodData().getFoodLevel());
        player(out, "player.saturation", p -> num(p.getFoodData().getSaturationLevel()));
        player(out, "player.air", LocalPlayer::getAirSupply);
        player(out, "player.maxAir", LocalPlayer::getMaxAirSupply);
        player(out, "player.armor", LocalPlayer::getArmorValue);
        player(out, "player.xpLevel", p -> p.experienceLevel);
        player(out, "player.xpProgress", p -> Math.round(p.experienceProgress * 100));
        player(out, "player.slot", p -> p.getInventory().getSelectedSlot() + 1);
        player(out, "player.x", p -> (int) Math.floor(p.getX()));
        player(out, "player.y", p -> (int) Math.floor(p.getY()));
        player(out, "player.z", p -> (int) Math.floor(p.getZ()));
        player(out, "player.yaw", p -> Math.round(p.getYRot()));
        player(out, "player.pitch", p -> Math.round(p.getXRot()));
        player(out, "player.name", p -> p.getName().getString());
        out.put("player.gamemode", () -> {
            var mc = Minecraft.getInstance();
            return mc.gameMode == null ? "" : mc.gameMode.getPlayerMode().getName();
        });
        out.put("world.time", () -> {
            var level = Minecraft.getInstance().level;
            return level == null ? 0 : level.getDefaultClockTime() % 24000L;
        });
        out.put("world.day", () -> {
            var level = Minecraft.getInstance().level;
            return level == null ? 0 : level.getDefaultClockTime() / 24000L;
        });
        out.put("world.dimension", () -> {
            var level = Minecraft.getInstance().level;
            return level == null ? "" : level.dimension().identifier().toString();
        });
        UiDataSources.registerBuiltins(out);                           // 값을 읽다 난 예외는 빈 값으로 보인다
    }

    private static void player(Map<String, Supplier<?>> out, String name, Function<LocalPlayer, Object> read) {
        out.put(name, () -> {
            LocalPlayer p = Minecraft.getInstance().player;
            return p == null ? "" : read.apply(p);
        });
    }

    /** 정수면 정수로, 아니면 소수 한 자리로(예: 20, 14.5). */
    private static Object num(double d) {
        return d == Math.rint(d) ? (Object) (long) d : (Object) (Math.round(d * 10.0) / 10.0);
    }
}
