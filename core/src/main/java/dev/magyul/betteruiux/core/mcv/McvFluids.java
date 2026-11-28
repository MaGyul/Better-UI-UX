package dev.magyul.betteruiux.core.mcv;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 물·용암의 <b>흐름</b>(옵트인: {@link McvWorld#setFluidFlow}). 바닐라 {@code FlowingFluid} 의 규칙을 데이터 모델 위에서 그대로 따른다:
 *
 * <ul>
 *   <li>블록 상태 {@code level}: 0 = 원천, 1~7 = 흐르는 물(클수록 얕다, 양 = 8 − level), 8 이상 = 떨어지는 물.</li>
 *   <li>흐르는 칸은 이웃에서 새 수위를 다시 계산한다(가장 높은 이웃 − 감소량, 위에 같은 유체가 있으면 떨어지는 물, 없어지면 공기).
 *       물은 가로 이웃에 원천이 둘 이상이고 아래가 막혀 있거나 원천이면 원천이 된다(무한 물).</li>
 *   <li>퍼지기: 아래로 갈 수 있으면 아래로, 아니면(또는 원천이면) 옆으로. 옆으로는 가까운 "구멍"(아래가 비어 있는 칸) 쪽으로만 흐른다.</li>
 *   <li>물 5틱, 용암 30틱마다 진행. 감소량 물 1 / 용암 2, 구멍 탐색 거리 물 4 / 용암 2.</li>
 *   <li>용암이 물과 닿으면 원천은 흑요석, 흐르는 용암은 조약돌, 물 위로 떨어진 용암은 돌이 된다.</li>
 * </ul>
 *
 * 유체가 밀어낼 수 있는 칸은 공기와 "충돌 상자가 없는 블록"(꽃·횃불 등, NBT 가 없는 것)이다. 월드 밖은 벽으로 본다(유체는 월드 안에 머문다).
 * 물에 잠긴({@code waterlogged=true}) 블록은 <b>물 원천</b>으로 친다: 그 칸 자체는 바뀌지 않지만 이웃으로 물이 흘러나온다. 변경은 월드의 {@code setBlock} 을 거치므로 렌더·이웃 예약이 따라온다.
 */
final class McvFluids {
    static final int MAX_SCHEDULED = 200_000, MAX_UPDATES_PER_TICK = 4096;
    private static final int WATER = 1, LAVA = 2;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private static final String[] HOLDS_BACK = {"sign", "_door", "ladder", "sugar_cane", "banner", "portal"};
    private static final McvBlock[] WATER_LEVELS = levels("minecraft:water"), LAVA_LEVELS = levels("minecraft:lava");
    private static final McvBlock OBSIDIAN = new McvBlock("minecraft:obsidian", Map.of(), null);
    private static final McvBlock COBBLESTONE = new McvBlock("minecraft:cobblestone", Map.of(), null);
    private static final McvBlock STONE = new McvBlock("minecraft:stone", Map.of(), null);

    private static McvBlock[] levels(String id) {
        McvBlock[] out = new McvBlock[16];
        for (int i = 0; i < 16; i++) out[i] = new McvBlock(id, i == 0 ? Map.of() : Map.of("level", Integer.toString(i)), null);
        return out;
    }

    private final McvWorld world;
    /** 칸 → 처리할 틱(예약). 스크립트 스레드(setBlock)와 렌더 스레드(tick)가 함께 쓴다. */
    private final Map<Long, Long> scheduled = new ConcurrentHashMap<>();
    private volatile long now;

    McvFluids(McvWorld world) { this.world = world; }

    // ---- 블록 읽기 ----

    /** 유체 종류(0 = 유체 아님). */
    static int kind(McvBlock b) {
        return switch (b.id()) {
            case "minecraft:water" -> WATER;
            case "minecraft:lava" -> LAVA;
            default -> 0;
        };
    }

    static boolean isFluid(McvBlock b) { return kind(b) != 0; }

    /** 물에 잠긴 블록(이웃에게는 물 원천처럼 보인다). */
    static boolean waterlogged(McvBlock b) { return "true".equals(b.state().get("waterlogged")); }

    /** 이웃이 보기에 이 칸에 든 유체의 종류: 유체 블록이면 그 종류, 물에 잠긴 블록이면 물. */
    private static int holds(McvBlock b) {
        int k = kind(b);
        return k != 0 ? k : waterlogged(b) ? WATER : 0;
    }

    /** 이웃이 보기에 원천인지(유체 원천 또는 물에 잠긴 블록). */
    private static boolean source(McvBlock b) { return kind(b) == 0 || level(b) == 0; }

    /**
     * 이 칸에서 유체가 흐르는 가로 방향 {x, z}(길이 1). 흐름이 없거나 유체가 아니면 null. 이웃과의 수위 차이로 정한다
     * (낮은 쪽으로, 비어 있는 옆 칸의 아래로 떨어지는 쪽으로).
     */
    static double[] flow(McvWorld w, int x, int y, int z) {
        McvBlock b = w.getBlock(x, y, z);
        int k = kind(b);
        if (k == 0) return null;
        int own = amount(b);
        double fx = 0, fz = 0;
        for (int[] s : SIDES) {
            McvBlock n = w.getBlock(x + s[0], y, z + s[1]);
            int diff = 0;
            if (kind(n) == k) diff = own - amount(n);
            else if (n.isAir() && kind(w.getBlock(x + s[0], y - 1, z + s[1])) == k) diff = own;   // 옆이 비었고 그 아래로 떨어진다
            fx += s[0] * diff;
            fz += s[1] * diff;
        }
        double len = Math.hypot(fx, fz);
        return len < 1e-9 ? null : new double[] {fx / len, fz / len};
    }

    static int level(McvBlock b) {
        String v = b.state().get("level");
        if (v == null) return 0;
        try {
            int l = Integer.parseInt(v);
            return l < 0 ? 0 : Math.min(l, 15);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 유체의 양(1~8). 원천과 떨어지는 유체는 8. */
    private static int amount(McvBlock b) {
        int l = level(b);
        return l == 0 || l >= 8 ? 8 : 8 - l;
    }

    /** 칸에서 유체 표면의 높이(0~1). 위에 같은 유체가 있으면 꽉 찬 1. 유체가 아니면 0. */
    static double surface(McvWorld w, int x, int y, int z) {
        McvBlock b = w.getBlock(x, y, z);
        int k = kind(b);
        if (k == 0) return 0;
        if (kind(w.getBlock(x, y + 1, z)) == k) return 1.0;
        return amount(b) / 9.0;
    }

    private static McvBlock fluid(int kind, int level) { return (kind == WATER ? WATER_LEVELS : LAVA_LEVELS)[level]; }

    private boolean inBounds(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < world.sizeX() && y < world.sizeY() && z < world.sizeZ();
    }

    /** 유체가 들어갈 수 있는(밀어낼 수 있는) 유체 아닌 칸인지. */
    private boolean replaceable(int x, int y, int z) {
        if (!inBounds(x, y, z)) return false;
        McvBlock b = world.getBlock(x, y, z);
        if (b.isAir()) return true;
        if (isFluid(b) || waterlogged(b) || b.nbt() != null) return false;
        for (String s : HOLDS_BACK) if (b.id().contains(s)) return false;   // 충돌 상자는 없어도 바닐라에서 유체를 막는 블록
        McvCollisionShapes shapes = world.collisionShapes();
        return shapes != null && shapes.boxes(b).length == 0;
    }

    /** 유체를 받치는 단단한 칸인지(월드 밖 포함). */
    private boolean solid(int x, int y, int z) {
        if (!inBounds(x, y, z)) return true;
        return !isFluid(world.getBlock(x, y, z)) && !replaceable(x, y, z);
    }

    // ---- 예약 ----

    private static int delay(int kind) { return kind == WATER ? 5 : 30; }

    private void schedule(int x, int y, int z) {
        if (!inBounds(x, y, z)) return;
        int k = holds(world.getBlock(x, y, z));
        if (k == 0 || scheduled.size() >= MAX_SCHEDULED) return;
        scheduled.putIfAbsent(McvWorld.key(x, y, z), now + delay(k));
    }

    /** 블록이 바뀌었다: 그 칸과 여섯 이웃의 유체를 다시 계산하도록 예약하고, 물과 닿은 용암을 굳힌다. */
    void blockChanged(int x, int y, int z) {
        schedule(x, y, z);
        schedule(x + 1, y, z);
        schedule(x - 1, y, z);
        schedule(x, y + 1, z);
        schedule(x, y - 1, z);
        schedule(x, y, z + 1);
        schedule(x, y, z - 1);
        if (kind(world.getBlock(x, y, z)) == WATER) {
            harden(x + 1, y, z);
            harden(x - 1, y, z);
            harden(x, y, z + 1);
            harden(x, y, z - 1);
            harden(x, y - 1, z);
        } else {
            harden(x, y, z);
        }
    }

    /** 흐름을 켤 때: 이미 있는 유체를 모두 예약한다. */
    void scheduleAll() {
        world.forEachBlock((x, y, z, b) -> {
            if (holds(b) != 0) schedule(x, y, z);
        });
    }

    void clear() { scheduled.clear(); }

    int pending() { return scheduled.size(); }

    /** 용암 칸의 위나 옆에 물이 있으면 굳힌다(원천 → 흑요석, 흐르는 용암 → 조약돌). */
    private boolean harden(int x, int y, int z) {
        if (!inBounds(x, y, z)) return false;
        McvBlock b = world.getBlock(x, y, z);
        if (kind(b) != LAVA) return false;
        boolean wet = kind(world.getBlock(x, y + 1, z)) == WATER;
        for (int[] s : SIDES) wet |= kind(world.getBlock(x + s[0], y, z + s[1])) == WATER;
        if (!wet) return false;
        world.setBlock(x, y, z, level(b) == 0 ? OBSIDIAN : COBBLESTONE);
        return true;
    }

    // ---- 틱 ----

    /** 월드 틱 하나. 처리할 때가 된 칸을 진행한다(한 틱에 {@value #MAX_UPDATES_PER_TICK}칸까지, 남은 것은 다음 틱). */
    void tick(long tick) {
        now = tick;
        if (scheduled.isEmpty()) return;
        List<Long> due = new ArrayList<>();
        for (Map.Entry<Long, Long> e : scheduled.entrySet()) {
            if (e.getValue() <= tick) {
                due.add(e.getKey());
                if (due.size() >= MAX_UPDATES_PER_TICK) break;
            }
        }
        due.sort(null);                                                 // 해시 순서에 기대지 않게(같은 입력이면 늘 같은 결과)
        for (Long k : due) scheduled.remove(k);
        try {
            for (Long k : due) {
                int[] p = McvWorld.unkey(k);
                update(p[0], p[1], p[2]);
            }
        } catch (IllegalArgumentException e) {
            scheduled.clear();                                          // 블록 수 상한에 닿았다: 더 퍼지지 않고 멈춘다
        }
    }

    private void update(int x, int y, int z) {
        McvBlock b = world.getBlock(x, y, z);
        int k = kind(b);
        if (k == 0) {
            if (waterlogged(b)) {                                       // 물에 잠긴 블록: 자신은 그대로, 물만 흘려보낸다(모양이 막은 쪽으로는 새지 않는다)
                leaking = b;
                try {
                    spread(x, y, z, WATER, 0);
                } finally {
                    leaking = null;
                }
            }
            return;
        }
        if (harden(x, y, z)) return;
        int lvl = level(b);
        if (lvl != 0) {                                                 // 흐르는 칸은 이웃에서 다시 계산한다
            int next = newLevel(x, y, z, k);
            if (next != lvl) {
                world.setBlock(x, y, z, next < 0 ? McvBlock.AIR : fluid(k, next));   // 이웃 예약은 setBlock 이 한다
                if (next < 0) return;
                lvl = next;
            }
        }
        spread(x, y, z, k, lvl);
    }

    /** 이 칸이 되어야 할 수위. -1 = 없어진다, 0 = 원천. */
    private int newLevel(int x, int y, int z, int k) {
        int highest = 0, sources = 0;
        for (int[] s : SIDES) {
            McvBlock n = world.getBlock(x + s[0], y, z + s[1]);
            if (holds(n) != k) continue;
            if (source(n)) sources++;
            highest = Math.max(highest, kind(n) == 0 ? 8 : amount(n));
        }
        if (k == WATER && sources >= 2) {
            McvBlock below = world.getBlock(x, y - 1, z);
            if (solid(x, y - 1, z) || kind(below) == k && level(below) == 0) return 0;
        }
        if (holds(world.getBlock(x, y + 1, z)) == k) return 8;
        int amount = highest - (k == WATER ? 1 : 2);
        return amount <= 0 ? -1 : 8 - amount;
    }

    private McvBlock leaking;                                          // 지금 물을 흘려보내는 "물에 잠긴 블록"(그 모양이 새는 방향을 막는다)

    /**
     * 블록의 한 면이 뚫려 있는지(그 면을 통째로 덮는 충돌 상자가 없다). 바닐라는 물에 잠긴 블록에서 물이 나갈 때 이 면을 본다:
     * 아래 반블록은 아래로 새지 않고 옆으로만 샌다. {@code axis} 0=x 1=y 2=z.
     */
    private boolean faceOpen(McvBlock b, int axis, boolean positive) {
        McvCollisionShapes shapes = world.collisionShapes();
        if (shapes == null) return true;
        for (double[] s : shapes.boxes(b)) {
            boolean touches = positive ? s[3 + axis] >= 1 - 1e-6 : s[axis] <= 1e-6;
            if (!touches) continue;
            boolean covers = true;
            for (int o = 0; o < 3; o++) if (o != axis && (s[o] > 1e-6 || s[3 + o] < 1 - 1e-6)) covers = false;
            if (covers) return false;
        }
        return true;
    }

    private void spread(int x, int y, int z, int k, int lvl) {
        if (leaking != null && !faceOpen(leaking, 1, false)) {          // 아랫면이 막힌 물에 잠긴 블록: 옆으로만
            spreadSides(x, y, z, k, lvl);
            return;
        }
        if (replaceable(x, y - 1, z)) {
            world.setBlock(x, y - 1, z, fluid(k, 8));
            if (sourceNeighbors(x, y, z, k) >= 3) spreadSides(x, y, z, k, lvl);
        } else if (k == LAVA && kind(world.getBlock(x, y - 1, z)) == WATER) {
            world.setBlock(x, y - 1, z, STONE);
        } else if (lvl == 0 || !hole(x, y, z, k)) {
            spreadSides(x, y, z, k, lvl);
        }
    }

    private int sourceNeighbors(int x, int y, int z, int k) {
        int n = 0;
        for (int[] s : SIDES) {
            McvBlock b = world.getBlock(x + s[0], y, z + s[1]);
            if (holds(b) == k && source(b)) n++;
        }
        return n;
    }

    /** 이 칸의 아래로 유체가 내려갈 수 있는지(아래가 같은 유체이거나 비어 있다). */
    private boolean hole(int x, int y, int z, int k) {
        return kind(world.getBlock(x, y - 1, z)) == k || replaceable(x, y - 1, z);
    }

    private void spreadSides(int x, int y, int z, int k, int lvl) {
        int amount = lvl >= 8 ? 7 : (lvl == 0 ? 8 : 8 - lvl) - (k == WATER ? 1 : 2);
        if (amount <= 0) return;
        int reach = k == WATER ? 4 : 2;
        int[] dist = new int[4];
        int best = 1000;
        for (int i = 0; i < 4; i++) {
            int nx = x + SIDES[i][0], nz = z + SIDES[i][1];
            dist[i] = Integer.MAX_VALUE;
            if (leaking != null && !faceOpen(leaking, SIDES[i][0] != 0 ? 0 : 2, SIDES[i][0] + SIDES[i][1] > 0)) continue;
            if (!passable(nx, y, nz, k)) continue;
            dist[i] = hole(nx, y, nz, k) ? 0 : slope(nx, y, nz, 1, i ^ 1, k, reach);
            best = Math.min(best, dist[i]);
        }
        for (int i = 0; i < 4; i++) {
            int nx = x + SIDES[i][0], nz = z + SIDES[i][1];
            if (dist[i] == Integer.MAX_VALUE || dist[i] != best || !replaceable(nx, y, nz)) continue;   // MAX_VALUE = 그쪽으로는 못 간다
            world.setBlock(nx, y, nz, fluid(k, 8 - amount));
        }
    }

    /** 유체가 지나갈 수 있는 칸(비어 있거나, 같은 유체의 원천이 아닌 칸). */
    private boolean passable(int x, int y, int z, int k) {
        if (!inBounds(x, y, z)) return false;
        McvBlock b = world.getBlock(x, y, z);
        if (kind(b) == k) return level(b) != 0;
        return replaceable(x, y, z);
    }

    /** 가장 가까운 구멍까지의 거리(못 찾으면 1000). {@code from} = 온 방향(되돌아가지 않는다). */
    private int slope(int x, int y, int z, int depth, int from, int k, int reach) {
        int best = 1000;
        for (int i = 0; i < 4; i++) {
            if (i == from) continue;
            int nx = x + SIDES[i][0], nz = z + SIDES[i][1];
            if (!passable(nx, y, nz, k)) continue;
            if (hole(nx, y, nz, k)) return depth;
            if (depth < reach) best = Math.min(best, slope(nx, y, nz, depth + 1, i ^ 1, k, reach));
        }
        return best;
    }
}
