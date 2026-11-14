package dev.magyul.betteruiux.core.mcv;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <b>레드스톤</b> 시뮬레이션(옵트인: {@link McvWorld#setRedstone}). 블록 상태({@code lit}, {@code powered}, {@code power}, {@code open} ...)를
 * 바닐라와 같은 규칙으로 바꿔 주고, 그리기는 평소대로 블록 상태를 따른다(켜진 횃불·램프, 밝아지는 가루, 열리는 문).
 *
 * <ul>
 *   <li><b>전원</b>: 레드스톤 블록, 레드스톤 횃불(받친 블록이 켜지면 2틱 뒤 꺼진다 = NOT), 레버, 버튼(돌 20틱 / 나무 30틱 뒤 풀림),
 *       압력판(엔티티가 올라서면 켜짐).</li>
 *   <li><b>가루</b>({@code redstone_wire}): 한 칸에 1씩 약해지며 15칸까지 전달, 한 칸 위아래로 오르내리고, 연결 모양(north/south/east/west)도 맞춘다.</li>
 *   <li><b>리피터</b>: 뒤에서 받은 신호를 {@code delay × 2}틱 뒤 앞으로 15로 내보낸다(한 방향).</li>
 *   <li><b>비교기</b>: 뒤의 신호를 옆의 신호와 비교(compare: 뒤 ≥ 옆이면 그대로) 하거나 뺀다(subtract). 세기가 유지된다. 2틱 지연.</li>
 *   <li><b>관측기</b>: 바라보는 칸의 블록이 바뀌면 2틱 뒤 뒤쪽으로 2틱짜리 신호를 낸다.</li>
 *   <li><b>받는 쪽</b>: 레드스톤 램프(꺼질 때 4틱 지연), 문·다락문·울타리 문({@code open}), 피스톤/끈끈이 피스톤(블록 12개까지 밀고 당김).</li>
 *   <li><b>강한/약한 신호</b>: 횃불(위쪽)·리피터(앞쪽)·레버·버튼(붙은 블록)·압력판(아래)은 단단한 블록을 "켜고", 켜진 블록은 옆의 부품을 켠다.
 *       가루가 켠 블록은 다른 가루를 켜지 않는다(바닐라와 같다).</li>
 * </ul>
 *
 * 변경은 "바뀐 칸 주변(거리 2)의 부품"만 다시 계산하는 방식으로 퍼진다. 한 틱에 {@value #MAX_UPDATES_PER_TICK}번까지 계산하고 남은 것은 다음 틱으로 넘긴다
 * (횃불 시계처럼 끝없이 도는 회로가 게임을 멈추지 않게). 호퍼·디스펜서·TNT·레일·횃불 과열·준연결(QC)은 없고, 비교기는 상자 같은 보관함의 양을 읽지 않는다.
 */
final class McvRedstone {
    static final int MAX_UPDATES_PER_TICK = 20_000, MAX_PENDING = 200_000, MAX_WIRE_NETWORK = 8192, PISTON_LIMIT = 12;

    private static final int NONE = 0, WIRE = 1, TORCH = 2, WALL_TORCH = 3, RBLOCK = 4, LEVER = 5, BUTTON = 6, PLATE = 7, REPEATER = 8,
            LAMP = 9, DOOR = 10, TRAPDOOR = 11, GATE = 12, PISTON = 13, STICKY_PISTON = 14, PISTON_HEAD = 15, COMPARATOR = 16, OBSERVER = 17;
    // 방향 순번: 아래, 위, 북(−z), 남(+z), 서(−x), 동(+x). 반대 방향은 순번 ^ 1.
    private static final int DOWN = 0, UP = 1;
    private static final int[] DX = {0, 0, 0, 0, -1, 1}, DY = {-1, 1, 0, 0, 0, 0}, DZ = {0, 0, -1, 1, 0, 0};
    private static final String[] NAMES = {"down", "up", "north", "south", "west", "east"};
    private static final int[] HORIZONTAL = {2, 3, 4, 5};
    private static final Map<String, Integer> KINDS = new ConcurrentHashMap<>();
    private static final String[] NOT_CONDUCTORS = {"glass", "leaves", "slab", "stairs", "fence", "_wall", "ice", "glowstone", "sea_lantern", "carpet", "torch"};
    private static final String[] IMMOVABLE = {"obsidian", "bedrock", "reinforced_deepslate", "respawn_anchor", "chest", "furnace", "hopper", "dispenser",
            "dropper", "spawner", "beacon", "sign", "banner", "shulker_box", "barrel", "enchanting_table", "brewing_stand", "jukebox", "lectern",
            "_bed", "skull", "_head", "end_portal", "barrier", "command_block"};

    private final McvWorld world;
    private final Set<Long> dirty = ConcurrentHashMap.newKeySet();     // 다시 계산할 부품 칸
    private final Map<Long, Long> scheduled = new ConcurrentHashMap<>();   // 칸 → 처리할 틱(횃불·리피터·버튼·램프·피스톤의 지연)
    private final Set<Long> plates = ConcurrentHashMap.newKeySet();
    private final Map<Long, Integer> comparatorOut = new ConcurrentHashMap<>();   // 비교기가 내는 세기(블록 상태에는 켜짐 여부만 있다)
    private volatile long now;
    private volatile Thread wireThread;                                // 가루 묶음을 적용하는 동안: 그 변경으로는 가루를 다시 계산하지 않는다

    McvRedstone(McvWorld world) { this.world = world; }

    // ---- 블록 읽기 ----

    static int kind(McvBlock b) {
        if (b.isAir()) return NONE;
        return KINDS.computeIfAbsent(b.id(), id -> {
            String n = id.substring(id.indexOf(':') + 1);
            if (n.equals("redstone_wire")) return WIRE;
            if (n.equals("redstone_torch")) return TORCH;
            if (n.equals("redstone_wall_torch")) return WALL_TORCH;
            if (n.equals("redstone_block")) return RBLOCK;
            if (n.equals("lever")) return LEVER;
            if (n.endsWith("_button")) return BUTTON;
            if (n.endsWith("_pressure_plate")) return PLATE;
            if (n.equals("repeater")) return REPEATER;
            if (n.equals("comparator")) return COMPARATOR;
            if (n.equals("observer")) return OBSERVER;
            if (n.equals("redstone_lamp")) return LAMP;
            if (n.endsWith("_trapdoor")) return TRAPDOOR;
            if (n.endsWith("_door")) return DOOR;
            if (n.endsWith("_fence_gate")) return GATE;
            if (n.equals("piston")) return PISTON;
            if (n.equals("sticky_piston")) return STICKY_PISTON;
            if (n.equals("piston_head")) return PISTON_HEAD;
            return NONE;
        });
    }

    private static boolean is(McvBlock b, String prop) { return "true".equals(b.state().get(prop)); }

    private static int dirOf(String name) {
        if (name != null) for (int i = 0; i < 6; i++) if (NAMES[i].equals(name)) return i;
        return 2;                                                       // 기본값 north(바닐라의 기본 상태)
    }

    private static int facing(McvBlock b) { return dirOf(b.state().get("facing")); }

    private McvBlock at(int x, int y, int z) { return world.getBlock(x, y, z); }

    private boolean inBounds(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < world.sizeX() && y < world.sizeY() && z < world.sizeZ();
    }

    /** 신호를 전달하는 단단한 블록인지(바닐라의 redstone conductor). 백엔드가 진짜 값을 주고, 없으면 이름으로 어림한다. */
    boolean conductor(McvBlock b) {
        if (b.isAir() || McvFluids.isFluid(b)) return false;
        int k = kind(b);
        if (k != NONE && k != LAMP) return false;
        McvCollisionShapes shapes = world.collisionShapes();
        if (shapes != null) return shapes.conductor(b);
        for (String s : NOT_CONDUCTORS) if (b.id().contains(s)) return false;
        return true;
    }

    /** 부품이 붙어 있는(받치는) 블록 쪽 방향. */
    private static int attachDir(McvBlock b, int k) {
        if (k == TORCH) return DOWN;
        if (k == WALL_TORCH) return facing(b) ^ 1;
        String face = b.state().get("face");                            // 레버·버튼
        if ("floor".equals(face)) return DOWN;
        if ("ceiling".equals(face)) return UP;
        return facing(b) ^ 1;
    }

    private static int wirePower(McvBlock b) {
        try {
            return Math.max(0, Math.min(15, Integer.parseInt(b.state().getOrDefault("power", "0"))));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static boolean sourceOn(McvBlock b, int k) {
        return switch (k) {
            case TORCH, WALL_TORCH -> !"false".equals(b.state().get("lit"));
            case LEVER, BUTTON, REPEATER, COMPARATOR, OBSERVER -> is(b, "powered");
            case PLATE -> is(b, "powered") || wirePower(b) > 0;         // 무게 압력판은 power 를 쓴다
            default -> false;
        };
    }

    /** 이 블록이 {@code dir} 쪽 이웃에게 주는 신호(약한 신호 포함). 비교기는 위치마다 세기가 달라 {@link #emitAt} 을 쓴다. */
    private int emit(McvBlock b, int dir) {
        int k = kind(b);
        switch (k) {
            case OBSERVER:
                return sourceOn(b, k) && dir == (facing(b) ^ 1) ? 15 : 0;
            case RBLOCK:
                return 15;
            case TORCH, WALL_TORCH:
                return sourceOn(b, k) && dir != attachDir(b, k) ? 15 : 0;
            case LEVER, BUTTON, PLATE:
                return sourceOn(b, k) ? 15 : 0;
            case REPEATER:
                return sourceOn(b, k) && dir == (facing(b) ^ 1) ? 15 : 0;
            case WIRE: {
                int p = wirePower(b);
                if (p == 0 || dir == UP) return 0;
                return dir == DOWN || !"none".equals(b.state().getOrDefault(NAMES[dir], "none")) ? p : 0;
            }
            default:
                return 0;
        }
    }

    /** 이 블록이 {@code dir} 쪽의 단단한 블록을 "켜는" 신호(강한 신호). */
    private int strong(McvBlock b, int dir) {
        int k = kind(b);
        return switch (k) {
            case TORCH, WALL_TORCH -> sourceOn(b, k) && dir == UP ? 15 : 0;
            case LEVER, BUTTON -> sourceOn(b, k) && dir == attachDir(b, k) ? 15 : 0;
            case PLATE -> sourceOn(b, k) && dir == DOWN ? 15 : 0;
            case REPEATER, WIRE, OBSERVER -> emit(b, dir);
            default -> 0;
        };
    }

    /** (x,y,z) 의 블록 {@code b} 가 {@code dir} 쪽으로 주는 신호(비교기는 계산해 둔 세기). */
    private int emitAt(int x, int y, int z, McvBlock b, int dir) {
        if (kind(b) != COMPARATOR) return emit(b, dir);
        return is(b, "powered") && dir == (facing(b) ^ 1) ? comparatorOut.getOrDefault(McvWorld.key(x, y, z), 0) : 0;
    }

    private int strongAt(int x, int y, int z, McvBlock b, int dir) {
        return kind(b) == COMPARATOR ? emitAt(x, y, z, b, dir) : strong(b, dir);
    }

    /** 단단한 블록 (x,y,z) 가 켜진 세기. {@code forWire} 면 가루가 켠 것은 세지 않는다. */
    private int blockPower(int x, int y, int z, boolean forWire) {
        int best = 0;
        for (int d = 0; d < 6 && best < 15; d++) {
            McvBlock n = at(x + DX[d], y + DY[d], z + DZ[d]);
            if (n.isAir() || forWire && kind(n) == WIRE) continue;
            best = Math.max(best, strongAt(x + DX[d], y + DY[d], z + DZ[d], n, d ^ 1));
        }
        return best;
    }

    /** {@code from} 쪽 이웃 하나가 (x,y,z) 에 주는 신호. */
    private int from(int x, int y, int z, int d, boolean forWire) {
        int nx = x + DX[d], ny = y + DY[d], nz = z + DZ[d];
        McvBlock n = at(nx, ny, nz);
        if (n.isAir()) return 0;
        int k = kind(n);
        if (forWire && k == WIRE) return 0;
        int p = emitAt(nx, ny, nz, n, d ^ 1);
        return p < 15 && conductor(n) ? Math.max(p, blockPower(nx, ny, nz, forWire)) : p;
    }

    /** (x,y,z) 칸이 이웃에게서 받는 신호(0~15). 스크립트의 {@code world.getPower} 도 이 값을 준다. */
    int received(int x, int y, int z) { return received(x, y, z, false, -1); }

    private int received(int x, int y, int z, boolean forWire, int skipDir) {
        int best = 0;
        for (int d = 0; d < 6 && best < 15; d++) if (d != skipDir) best = Math.max(best, from(x, y, z, d, forWire));
        return best;
    }

    // ---- 변경 알림 ----

    /** 블록이 바뀌었다: 그 주변(거리 2 까지: 신호는 단단한 블록 하나를 건너 전달된다)의 부품을 다시 계산하게 한다. */
    void blockChanged(int x, int y, int z) {
        long k = McvWorld.key(x, y, z);
        if (inBounds(x, y, z) && kind(at(x, y, z)) == PLATE) plates.add(k);
        else plates.remove(k);
        if (inBounds(x, y, z) && kind(at(x, y, z)) != COMPARATOR) comparatorOut.remove(k);
        for (int d = 0; d < 6; d++) {                                   // 이 칸을 바라보는 관측기를 깨운다
            int ox = x + DX[d], oy = y + DY[d], oz = z + DZ[d];
            McvBlock o = at(ox, oy, oz);
            if (kind(o) == OBSERVER && facing(o) == (d ^ 1) && !is(o, "powered")) schedule(ox, oy, oz, 2);
        }
        boolean skipWires = Thread.currentThread() == wireThread;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > 2) continue;
                    mark(x + dx, y + dy, z + dz, skipWires);
                }
            }
        }
    }

    private void mark(int x, int y, int z, boolean skipWires) {
        if (!inBounds(x, y, z) || dirty.size() >= MAX_PENDING) return;
        int k = kind(at(x, y, z));
        if (k == NONE || k == RBLOCK || k == PISTON_HEAD || k == WIRE && skipWires) return;
        dirty.add(McvWorld.key(x, y, z));
    }

    /** 켤 때: 이미 놓여 있는 부품을 모두 한 번 계산한다. */
    void scheduleAll() {
        world.forEachBlock((x, y, z, b) -> {
            int k = kind(b);
            if (k == PLATE) plates.add(McvWorld.key(x, y, z));
            if (k != NONE && k != RBLOCK && k != PISTON_HEAD) dirty.add(McvWorld.key(x, y, z));
        });
    }

    void clear() {
        dirty.clear();
        scheduled.clear();
        plates.clear();
        comparatorOut.clear();
    }

    int pending() { return dirty.size() + scheduled.size(); }

    private void schedule(int x, int y, int z, int delay) {
        if (scheduled.size() < MAX_PENDING) scheduled.putIfAbsent(McvWorld.key(x, y, z), now + delay);
    }

    // ---- 틱 ----

    void tick(long tick) {
        now = tick;
        try {
            pressPlates();
            if (!scheduled.isEmpty()) {
                List<Long> due = new ArrayList<>();
                for (Map.Entry<Long, Long> e : scheduled.entrySet()) if (e.getValue() <= tick) due.add(e.getKey());
                due.sort(null);
                for (Long k : due) scheduled.remove(k);
                for (Long k : due) {
                    int[] p = McvWorld.unkey(k);
                    scheduledTick(p[0], p[1], p[2]);
                }
            }
            int budget = MAX_UPDATES_PER_TICK;
            while (!dirty.isEmpty() && budget > 0) {
                List<Long> batch = new ArrayList<>(dirty);
                batch.sort(null);                                       // 해시 순서에 기대지 않게
                for (Long k : batch) {
                    if (!dirty.remove(k)) continue;
                    if (budget-- <= 0) {
                        dirty.add(k);
                        break;
                    }
                    int[] p = McvWorld.unkey(k);
                    update(p[0], p[1], p[2]);
                }
            }
        } catch (IllegalArgumentException e) {
            clear();                                                    // 블록 수 상한 등: 더 진행하지 않는다
        }
    }

    /** 압력판: 그 칸에 발을 디딘 엔티티가 있으면 켜진다. */
    private void pressPlates() {
        if (plates.isEmpty()) return;
        for (Long k : new ArrayList<>(plates)) {
            int[] p = McvWorld.unkey(k);
            McvBlock b = at(p[0], p[1], p[2]);
            if (kind(b) != PLATE) {
                plates.remove(k);
                continue;
            }
            boolean pressed = false;
            for (McvEntity e : world.entityValues()) {
                double half = e.bodyWidth() / 2;
                if (e.x() + half > p[0] && e.x() - half < p[0] + 1 && e.z() + half > p[2] && e.z() - half < p[2] + 1
                        && e.y() >= p[1] - 1e-6 && e.y() < p[1] + 0.25) {
                    pressed = true;
                    break;
                }
            }
            boolean weighted = b.state().containsKey("power");
            if (pressed != sourceOn(b, PLATE)) {
                world.setBlock(p[0], p[1], p[2], weighted ? b.with("power", pressed ? "15" : "0") : b.with("powered", Boolean.toString(pressed)));
            }
        }
    }

    private boolean torchPowered(int x, int y, int z, McvBlock b, int k) {
        int a = attachDir(b, k);
        return from(x, y, z, a, false) > 0;
    }

    private int repeaterInput(int x, int y, int z, McvBlock b) {
        int f = facing(b);
        McvBlock back = at(x + DX[f], y + DY[f], z + DZ[f]);
        return Math.max(from(x, y, z, f, false), kind(back) == WIRE ? wirePower(back) : 0);
    }

    /** 비교기가 내야 할 세기: 뒤의 신호를 양옆(가루·레드스톤 블록·리피터·비교기) 중 센 쪽과 비교하거나 뺀다. */
    private int comparatorTarget(int x, int y, int z, McvBlock b) {
        int f = facing(b), input = repeaterInput(x, y, z, b), side = 0;
        for (int d : HORIZONTAL) {
            if (d == f || d == (f ^ 1)) continue;
            int nx = x + DX[d], nz = z + DZ[d];
            McvBlock n = at(nx, y, nz);
            int k = kind(n);
            if (k == WIRE) side = Math.max(side, wirePower(n));
            else if (k == RBLOCK) side = 15;
            else if (k == REPEATER || k == COMPARATOR) side = Math.max(side, emitAt(nx, y, nz, n, d ^ 1));
        }
        if ("subtract".equals(b.state().get("mode"))) return Math.max(0, input - side);
        return input >= side ? input : 0;
    }

    private boolean consumerPowered(int x, int y, int z, McvBlock b, int k) {
        if (k == PISTON || k == STICKY_PISTON) return received(x, y, z, false, facing(b)) > 0;   // 머리 쪽에서는 받지 않는다
        if (received(x, y, z) > 0) return true;
        if (k == DOOR) {                                                // 문은 위아래 두 칸이 하나다
            int oy = "upper".equals(b.state().get("half")) ? y - 1 : y + 1;
            return kind(at(x, oy, z)) == DOOR && received(x, oy, z) > 0;
        }
        return false;
    }

    /** 주변이 바뀐 부품 하나를 다시 계산한다. 바로 바뀌는 것은 바꾸고, 지연이 있는 것은 예약한다. */
    private void update(int x, int y, int z) {
        McvBlock b = at(x, y, z);
        int k = kind(b);
        switch (k) {
            case WIRE -> recalcWires(x, y, z);
            case TORCH, WALL_TORCH -> {
                if (sourceOn(b, k) == torchPowered(x, y, z, b, k)) schedule(x, y, z, 2);
            }
            case REPEATER -> {
                if (repeaterInput(x, y, z, b) > 0 != is(b, "powered")) schedule(x, y, z, 2 * delay(b));
            }
            case COMPARATOR -> {
                int target = comparatorTarget(x, y, z, b);
                if (target != (is(b, "powered") ? comparatorOut.getOrDefault(McvWorld.key(x, y, z), 0) : 0)) schedule(x, y, z, 2);
            }
            case LAMP -> {
                boolean on = received(x, y, z) > 0;
                if (on && !is(b, "lit")) world.setBlock(x, y, z, b.with("lit", "true"));
                else if (!on && is(b, "lit")) schedule(x, y, z, 4);
            }
            case DOOR, TRAPDOOR, GATE -> {
                boolean on = consumerPowered(x, y, z, b, k);
                if (on == is(b, "powered")) return;
                world.setBlock(x, y, z, b.with("powered", Boolean.toString(on)).with("open", Boolean.toString(on)));
                if (k == DOOR) {
                    int oy = "upper".equals(b.state().get("half")) ? y - 1 : y + 1;
                    McvBlock other = at(x, oy, z);
                    if (kind(other) == DOOR) world.setBlock(x, oy, z, other.with("powered", Boolean.toString(on)).with("open", Boolean.toString(on)));
                }
            }
            case PISTON, STICKY_PISTON -> {
                if (consumerPowered(x, y, z, b, k) != is(b, "extended")) schedule(x, y, z, 2);
            }
            default -> { }
        }
    }

    private static int delay(McvBlock b) {
        try {
            return Math.max(1, Math.min(4, Integer.parseInt(b.state().getOrDefault("delay", "1"))));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private void scheduledTick(int x, int y, int z) {
        McvBlock b = at(x, y, z);
        int k = kind(b);
        switch (k) {
            case TORCH, WALL_TORCH -> {
                boolean lit = !torchPowered(x, y, z, b, k);
                if (lit != sourceOn(b, k)) world.setBlock(x, y, z, b.with("lit", Boolean.toString(lit)));
            }
            case REPEATER -> {
                boolean in = repeaterInput(x, y, z, b) > 0, on = is(b, "powered");
                if (on && !in) {
                    world.setBlock(x, y, z, b.with("powered", "false"));
                } else if (!on) {                                       // 짧은 신호도 한 번은 켜졌다 꺼진다
                    world.setBlock(x, y, z, b.with("powered", "true"));
                    if (!in) schedule(x, y, z, 2 * delay(b));
                }
            }
            case BUTTON -> {
                if (is(b, "powered")) world.setBlock(x, y, z, b.with("powered", "false"));
            }
            case COMPARATOR -> {
                int target = comparatorTarget(x, y, z, b);
                long key = McvWorld.key(x, y, z);
                boolean on = target > 0;
                if (on) comparatorOut.put(key, target);
                else comparatorOut.remove(key);
                if (on != is(b, "powered")) world.setBlock(x, y, z, b.with("powered", Boolean.toString(on)));
                else blockChanged(x, y, z);                              // 켜진 채 세기만 바뀌었다: 블록 상태는 같으니 주변을 직접 깨운다
            }
            case OBSERVER -> {
                boolean on = is(b, "powered");
                world.setBlock(x, y, z, b.with("powered", Boolean.toString(!on)));
                if (!on) scheduled.put(McvWorld.key(x, y, z), now + 2);    // 2틱 뒤에 다시 꺼진다
            }
            case LAMP -> {
                if (is(b, "lit") && received(x, y, z) == 0) world.setBlock(x, y, z, b.with("lit", "false"));
            }
            case PISTON, STICKY_PISTON -> movePiston(x, y, z, b, k);
            default -> { }
        }
    }

    // ---- 가루 ----

    /** 가루 (x,y,z) 와 신호로 이어진 가루들(옆, 한 칸 위/아래 대각). */
    private void wireNeighbors(int x, int y, int z, List<int[]> out) {
        boolean roofed = conductor(at(x, y + 1, z));
        for (int d : HORIZONTAL) {
            int nx = x + DX[d], nz = z + DZ[d];
            McvBlock side = at(nx, y, nz);
            if (kind(side) == WIRE) out.add(new int[] {nx, y, nz});
            else if (conductor(side)) {
                if (!roofed && kind(at(nx, y + 1, nz)) == WIRE) out.add(new int[] {nx, y + 1, nz});
            } else if (kind(at(nx, y - 1, nz)) == WIRE) out.add(new int[] {nx, y - 1, nz});
        }
    }

    /** 가루가 {@code d} 쪽으로 뻗는 모양: side / up / none. */
    private String wireSide(int x, int y, int z, int d) {
        int nx = x + DX[d], nz = z + DZ[d];
        McvBlock side = at(nx, y, nz);
        int k = kind(side);
        if (k == WIRE || k == RBLOCK || k == TORCH || k == WALL_TORCH || k == LEVER || k == BUTTON || k == PLATE) return "side";
        if (k == REPEATER && (facing(side) == d || facing(side) == (d ^ 1))) return "side";
        if (k == COMPARATOR || k == OBSERVER && facing(side) == d) return "side";
        if (conductor(side)) return !conductor(at(x, y + 1, z)) && kind(at(nx, y + 1, nz)) == WIRE ? "up" : "none";
        return kind(at(nx, y - 1, nz)) == WIRE ? "side" : "none";
    }

    private McvBlock shaped(int x, int y, int z, McvBlock b, int power) {
        String[] sides = new String[6];
        int count = 0, only = -1;
        for (int d : HORIZONTAL) {
            sides[d] = wireSide(x, y, z, d);
            if (!sides[d].equals("none")) {
                count++;
                only = d;
            }
        }
        if (count == 0) for (int d : HORIZONTAL) sides[d] = "side";      // 혼자면 십자
        else if (count == 1) sides[only ^ 1] = "side";                   // 한쪽만 이어지면 곧은 줄
        Map<String, String> state = new HashMap<>(b.state());
        for (int d : HORIZONTAL) state.put(NAMES[d], sides[d]);
        state.put("power", Integer.toString(power));
        return state.equals(b.state()) ? b : new McvBlock(b.id(), state, b.nbt());
    }

    /** 이 가루가 속한 묶음 전체의 세기와 모양을 다시 계산한다(전원에서 한 칸에 1씩 약해진다). */
    private void recalcWires(int sx, int sy, int sz) {
        Map<Long, int[]> net = new HashMap<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        int[] start = {sx, sy, sz};
        net.put(McvWorld.key(sx, sy, sz), start);
        queue.add(start);
        List<int[]> nb = new ArrayList<>(8);
        while (!queue.isEmpty() && net.size() < MAX_WIRE_NETWORK) {
            int[] p = queue.poll();
            nb.clear();
            wireNeighbors(p[0], p[1], p[2], nb);
            for (int[] n : nb) if (net.putIfAbsent(McvWorld.key(n[0], n[1], n[2]), n) == null) queue.add(n);
        }
        Map<Long, Integer> power = new HashMap<>();
        @SuppressWarnings("unchecked")
        List<int[]>[] buckets = new List[16];
        for (int i = 0; i < 16; i++) buckets[i] = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : net.entrySet()) {
            int[] p = e.getValue();
            int ext = received(p[0], p[1], p[2], true, -1);
            power.put(e.getKey(), ext);
            buckets[ext].add(p);
        }
        for (int level = 15; level > 1; level--) {
            for (int i = 0; i < buckets[level].size(); i++) {
                int[] p = buckets[level].get(i);
                if (power.get(McvWorld.key(p[0], p[1], p[2])) != level) continue;
                nb.clear();
                wireNeighbors(p[0], p[1], p[2], nb);
                for (int[] n : nb) {
                    long nk = McvWorld.key(n[0], n[1], n[2]);
                    Integer cur = power.get(nk);
                    if (cur != null && cur < level - 1) {
                        power.put(nk, level - 1);
                        buckets[level - 1].add(n);
                    }
                }
            }
        }
        List<Long> keys = new ArrayList<>(net.keySet());
        keys.sort(null);
        wireThread = Thread.currentThread();
        try {
            for (Long k : keys) {
                int[] p = net.get(k);
                McvBlock b = at(p[0], p[1], p[2]);
                McvBlock next = shaped(p[0], p[1], p[2], b, power.get(k));
                if (next != b) world.setBlock(p[0], p[1], p[2], next);
                dirty.remove(k);                                        // 이 묶음은 방금 계산했다
            }
        } finally {
            wireThread = null;
        }
    }

    // ---- 피스톤 ----

    private static boolean immovable(McvBlock b) {
        if (b.nbt() != null) return true;
        int k = kind(b);
        if (k == PISTON_HEAD || (k == PISTON || k == STICKY_PISTON) && is(b, "extended")) return true;
        for (String s : IMMOVABLE) if (b.id().contains(s)) return true;
        return false;
    }

    /** 밀려나며 부서지는 칸(공기, 유체, 충돌 상자가 없는 블록). */
    private boolean yields(McvBlock b) {
        if (b.isAir() || McvFluids.isFluid(b)) return true;
        if (b.nbt() != null || kind(b) != NONE) return false;
        McvCollisionShapes shapes = world.collisionShapes();
        return shapes != null && shapes.boxes(b).length == 0;
    }

    private void movePiston(int x, int y, int z, McvBlock b, int k) {
        boolean want = consumerPowered(x, y, z, b, k), extended = is(b, "extended");
        if (want == extended) return;
        int f = facing(b);
        int hx = x + DX[f], hy = y + DY[f], hz = z + DZ[f];
        if (want) {
            List<McvBlock> line = new ArrayList<>();
            int qx = hx, qy = hy, qz = hz;
            while (true) {
                if (!inBounds(qx, qy, qz)) return;                      // 월드 끝에 막혔다
                McvBlock q = at(qx, qy, qz);
                if (yields(q)) break;
                if (immovable(q) || line.size() >= PISTON_LIMIT) return;
                line.add(q);
                qx += DX[f];
                qy += DY[f];
                qz += DZ[f];
            }
            pushEntities(hx, hy, hz, f, line.size());
            for (int i = line.size() - 1; i >= 0; i--) {
                world.setBlock(hx + DX[f] * (i + 1), hy + DY[f] * (i + 1), hz + DZ[f] * (i + 1), line.get(i));
            }
            world.setBlock(hx, hy, hz, new McvBlock("minecraft:piston_head",
                    Map.of("facing", NAMES[f], "type", k == STICKY_PISTON ? "sticky" : "normal", "short", "false"), null));
            world.setBlock(x, y, z, b.with("extended", "true"));
        } else {
            world.setBlock(x, y, z, b.with("extended", "false"));
            if (kind(at(hx, hy, hz)) == PISTON_HEAD) world.setBlock(hx, hy, hz, McvBlock.AIR);
            if (k == STICKY_PISTON) {                                   // 끈끈이: 앞의 블록 하나를 끌어온다
                int px = hx + DX[f], py = hy + DY[f], pz = hz + DZ[f];
                McvBlock pulled = at(px, py, pz);
                if (inBounds(px, py, pz) && !yields(pulled) && !immovable(pulled)) {
                    world.setBlock(hx, hy, hz, pulled);
                    world.setBlock(px, py, pz, McvBlock.AIR);
                }
            }
        }
    }

    /**
     * 피스톤이 뻗을 때 밀리는 줄(머리 칸 + 밀리는 블록 {@code count}개 + 그 앞 한 칸)에 발을 둔 엔티티를 한 칸 옮긴다.
     * 위로 미는 피스톤이면 줄 맨 위 블록에 서 있던 엔티티가 함께 올라간다.
     */
    private void pushEntities(int hx, int hy, int hz, int f, int count) {
        for (McvEntity e : world.entityValues()) {
            int ex = (int) Math.floor(e.x()), ey = (int) Math.floor(e.y() + 1e-6), ez = (int) Math.floor(e.z());
            for (int i = 0; i <= count + 1; i++) {
                if (ex == hx + DX[f] * i && ey == hy + DY[f] * i && ez == hz + DZ[f] * i) {
                    world.moveEntity(e.id(), e.x() + DX[f], e.y() + DY[f], e.z() + DZ[f]);
                    break;
                }
            }
        }
    }

    // ---- 스크립트의 "손으로 누르기" ----

    /** 플레이어가 우클릭한 것처럼: 레버 토글, 버튼 누르기, (철이 아닌) 문·다락문·울타리 문 여닫기, 리피터 지연 바꾸기. 한 일이 없으면 false. */
    boolean interact(int x, int y, int z) {
        McvBlock b = at(x, y, z);
        int k = kind(b);
        switch (k) {
            case LEVER -> world.setBlock(x, y, z, b.with("powered", Boolean.toString(!is(b, "powered"))));
            case BUTTON -> {
                if (is(b, "powered")) return false;
                world.setBlock(x, y, z, b.with("powered", "true"));
                scheduled.put(McvWorld.key(x, y, z), now + (b.id().contains("stone") ? 20 : 30));
            }
            case DOOR, TRAPDOOR, GATE -> {
                if (b.id().contains("iron_")) return false;
                String open = Boolean.toString(!is(b, "open"));
                world.setBlock(x, y, z, b.with("open", open));
                if (k == DOOR) {
                    int oy = "upper".equals(b.state().get("half")) ? y - 1 : y + 1;
                    McvBlock other = at(x, oy, z);
                    if (kind(other) == DOOR) world.setBlock(x, oy, z, other.with("open", open));
                }
            }
            case REPEATER -> world.setBlock(x, y, z, b.with("delay", Integer.toString(delay(b) % 4 + 1)));
            case COMPARATOR -> world.setBlock(x, y, z, b.with("mode", "subtract".equals(b.state().get("mode")) ? "compare" : "subtract"));
            default -> {
                return false;
            }
        }
        return true;
    }
}
