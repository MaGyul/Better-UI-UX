package dev.magyul.betteruiux.core.mcv;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <b>블록 틱</b>(옵트인: {@link McvWorld#setBlockTicks}): 레드스톤이 아닌 블록들의 스스로 변하는 동작.
 *
 * <ul>
 *   <li><b>떨어지는 블록</b>(모래·붉은 모래·자갈·콘크리트 가루·모루·용의 알): 아래가 비면 2틱에 한 칸씩 내려간다. 콘크리트 가루는 물에 닿으면 콘크리트가 된다.</li>
 *   <li><b>무작위 틱</b>(바닐라의 randomTickSpeed, 기본 3 = 4096칸마다 틱당 3칸): 작물(밀·당근·감자·비트)이 자라고, 사탕수수·선인장이 3칸까지 자라고,
 *       잔디가 옆의 흙으로 번지고 위가 막힌 잔디는 흙이 된다. 묘목은 나무로 자라고, 통나무에서 6칸 넘게 떨어진 잎({@code persistent=true} 가 아닌 것)은 썩어 없어진다.</li>
 * </ul>
 *
 * 떨어지는 블록은 엔티티가 되지 않고 칸 단위로 움직인다. 밝기·수분은 보지 않는다(작물은 무작위 틱마다 1/5 확률로 자란다).
 */
final class McvBlockTicks {
    static final int MAX_PENDING = 100_000, MAX_RANDOM_TICKS = 4096, FALL_DELAY = 2;
    private static final String[] FALLING = {"sand", "red_sand", "gravel", "anvil", "chipped_anvil", "damaged_anvil", "dragon_egg"};
    private static final Map<String, Integer> CROPS = Map.of("minecraft:wheat", 7, "minecraft:carrots", 7, "minecraft:potatoes", 7, "minecraft:beetroots", 3);
    private static final McvBlock DIRT = new McvBlock("minecraft:dirt", Map.of(), null), GRASS = new McvBlock("minecraft:grass_block", Map.of(), null);

    private final McvWorld world;
    private final Map<Long, Long> scheduled = new ConcurrentHashMap<>();
    private volatile long now;
    private Random random = new Random();

    McvBlockTicks(McvWorld world) { this.world = world; }

    void seed(long seed) { random = new Random(seed); }

    private static String name(McvBlock b) { return b.id().substring(b.id().indexOf(':') + 1); }

    static boolean falls(McvBlock b) {
        if (b.isAir()) return false;
        String n = name(b);
        if (n.endsWith("_concrete_powder")) return true;
        for (String f : FALLING) if (n.equals(f)) return true;
        return false;
    }

    private boolean inBounds(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < world.sizeX() && y < world.sizeY() && z < world.sizeZ();
    }

    /** 떨어지는 블록이 들어갈 수 있는 칸(공기, 유체, 충돌 상자가 없는 블록). 월드 아래는 바닥이다. */
    private boolean open(int x, int y, int z) {
        if (!inBounds(x, y, z)) return false;
        McvBlock b = world.getBlock(x, y, z);
        if (b.isAir() || McvFluids.isFluid(b)) return true;
        if (b.nbt() != null) return false;
        McvCollisionShapes shapes = world.collisionShapes();
        return shapes != null && shapes.boxes(b).length == 0;
    }

    private void consider(int x, int y, int z) {
        if (!inBounds(x, y, z)) return;
        McvBlock b = world.getBlock(x, y, z);
        if (!falls(b)) return;
        if (solidify(x, y, z, b)) return;
        if (open(x, y - 1, z) && scheduled.size() < MAX_PENDING) scheduled.putIfAbsent(McvWorld.key(x, y, z), now + FALL_DELAY);
    }

    /** 콘크리트 가루가 물에 닿았으면 콘크리트로 굳힌다. */
    private boolean solidify(int x, int y, int z, McvBlock b) {
        if (!b.id().endsWith("_concrete_powder")) return false;
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};
        for (int[] o : around) {
            McvBlock n = world.getBlock(x + o[0], y + o[1], z + o[2]);
            if (n.id().equals("minecraft:water") || McvFluids.waterlogged(n)) {
                world.setBlock(x, y, z, new McvBlock(b.id().substring(0, b.id().length() - "_powder".length()), Map.of(), null));
                return true;
            }
        }
        return false;
    }

    /** 블록이 바뀌었다: 그 칸과 위 칸(받침이 사라졌을 수 있다), 옆 칸(물이 닿았을 수 있다)을 본다. */
    void blockChanged(int x, int y, int z) {
        consider(x, y, z);
        consider(x, y + 1, z);
        consider(x + 1, y, z);
        consider(x - 1, y, z);
        consider(x, y, z + 1);
        consider(x, y, z - 1);
    }

    void scheduleAll() {
        world.forEachBlock((x, y, z, b) -> {
            if (falls(b)) consider(x, y, z);
        });
    }

    void clear() { scheduled.clear(); }

    int pending() { return scheduled.size(); }

    void tick(long tick, int randomTickSpeed) {
        now = tick;
        try {
            if (!scheduled.isEmpty()) {
                List<Long> due = new ArrayList<>();
                for (Map.Entry<Long, Long> e : scheduled.entrySet()) if (e.getValue() <= tick) due.add(e.getKey());
                due.sort(null);                                         // 아래 칸부터(키는 y 가 x 다음 자리라 같은 기둥에서는 낮은 y 가 먼저다)
                for (Long k : due) scheduled.remove(k);
                for (Long k : due) {
                    int[] p = McvWorld.unkey(k);
                    fall(p[0], p[1], p[2]);
                }
            }
            if (randomTickSpeed > 0) randomTicks(randomTickSpeed);
        } catch (IllegalArgumentException e) {
            clear();
        }
    }

    private void fall(int x, int y, int z) {
        McvBlock b = world.getBlock(x, y, z);
        if (!falls(b) || !open(x, y - 1, z)) return;
        world.setBlock(x, y - 1, z, b);                                 // 아래로 한 칸(거기 있던 유체·풀은 사라진다). 이어지는 낙하는 blockChanged 가 예약한다
        world.setBlock(x, y, z, McvBlock.AIR);
    }

    // ---- 무작위 틱 ----

    private void randomTicks(int speed) {
        long volume = (long) world.sizeX() * world.sizeY() * world.sizeZ();
        double expected = speed * volume / 4096.0;
        int count = (int) Math.min(MAX_RANDOM_TICKS, Math.floor(expected) + (random.nextDouble() < expected - Math.floor(expected) ? 1 : 0));
        for (int i = 0; i < count; i++) {
            int x = random.nextInt(world.sizeX()), y = random.nextInt(world.sizeY()), z = random.nextInt(world.sizeZ());
            McvBlock b = world.getBlock(x, y, z);
            if (!b.isAir()) randomTick(x, y, z, b);
        }
    }

    private static int age(McvBlock b) {
        try {
            return Integer.parseInt(b.state().getOrDefault("age", "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void randomTick(int x, int y, int z, McvBlock b) {
        Integer maxAge = CROPS.get(b.id());
        if (maxAge != null) {
            int age = age(b);
            if (age < maxAge && random.nextInt(5) == 0) world.setBlock(x, y, z, b.with("age", Integer.toString(age + 1)));
            return;
        }
        switch (b.id()) {
            case "minecraft:sugar_cane", "minecraft:cactus" -> {
                if (!world.getBlock(x, y + 1, z).isAir() || !inBounds(x, y + 1, z)) return;
                int height = 1;
                while (world.getBlock(x, y - height, z).id().equals(b.id())) height++;
                if (height >= 3) return;
                int age = age(b);
                if (age < 15) {
                    world.setBlock(x, y, z, b.with("age", Integer.toString(age + 1)));
                } else {
                    world.setBlock(x, y + 1, z, new McvBlock(b.id(), Map.of(), null));
                    world.setBlock(x, y, z, b.with("age", "0"));
                }
            }
            case "minecraft:grass_block" -> {
                if (covered(x, y + 1, z)) {
                    world.setBlock(x, y, z, DIRT);
                    return;
                }
                for (int i = 0; i < 4; i++) {                            // 바닐라처럼 옆 ±1, 아래 3 ~ 위 1 에서 네 번 고른다
                    int tx = x + random.nextInt(3) - 1, ty = y + random.nextInt(5) - 3, tz = z + random.nextInt(3) - 1;
                    if (world.getBlock(tx, ty, tz).id().equals("minecraft:dirt") && !covered(tx, ty + 1, tz)) world.setBlock(tx, ty, tz, GRASS);
                }
            }
            default -> {
                if (b.id().endsWith("_sapling")) growTree(x, y, z, b);
                else if (b.id().endsWith("_leaves") && !"true".equals(b.state().get("persistent")) && !nearLog(x, y, z)) world.setBlock(x, y, z, McvBlock.AIR);
            }
        }
    }

    /** 묘목: 무작위 틱의 1/7 확률로 한 단계 자라고(stage 0 → 1), 그다음에 나무가 된다(줄기 4~6칸 + 잎). 자리가 모자라면 그대로 둔다. */
    private void growTree(int x, int y, int z, McvBlock sapling) {
        if (random.nextInt(7) != 0) return;
        if (!"1".equals(sapling.state().get("stage"))) {
            world.setBlock(x, y, z, sapling.with("stage", "1"));
            return;
        }
        String wood = sapling.id().substring(0, sapling.id().length() - "_sapling".length());
        int height = 4 + random.nextInt(3);
        if (y + height + 1 >= world.sizeY()) return;
        for (int i = 1; i <= height; i++) {
            McvBlock above = world.getBlock(x, y + i, z);
            if (!above.isAir() && !above.id().endsWith("_leaves")) return;
        }
        McvBlock log = new McvBlock(wood + "_log", Map.of("axis", "y"), null), leaves = new McvBlock(wood + "_leaves", Map.of(), null);
        for (int ly = y + height - 2; ly <= y + height + 1; ly++) {
            int radius = ly >= y + height ? 1 : 2;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    boolean corner = Math.abs(dx) == radius && Math.abs(dz) == radius;
                    if (corner && (ly >= y + height || random.nextBoolean())) continue;   // 모서리는 둥글게
                    int tx = x + dx, tz = z + dz;
                    if (inBounds(tx, ly, tz) && world.getBlock(tx, ly, tz).isAir()) world.setBlock(tx, ly, tz, leaves);
                }
            }
        }
        for (int i = 0; i < height; i++) world.setBlock(x, y + i, z, log);
    }

    /** 이 잎이 잎을 따라 6칸 안에서 통나무에 닿는지(바닐라의 잎 거리 규칙). */
    private boolean nearLog(int x, int y, int z) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(new int[] {x, y, z, 0});
        seen.add(McvWorld.key(x, y, z));
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int[] o : around) {
                int nx = p[0] + o[0], ny = p[1] + o[1], nz = p[2] + o[2];
                if (!inBounds(nx, ny, nz)) continue;
                McvBlock n = world.getBlock(nx, ny, nz);
                if (n.id().endsWith("_log") || n.id().endsWith("_wood")) return true;
                if (p[3] < 5 && n.id().endsWith("_leaves") && seen.add(McvWorld.key(nx, ny, nz))) queue.add(new int[] {nx, ny, nz, p[3] + 1});
            }
        }
        return false;
    }

    /** 잔디 위를 덮는 칸인지(단단한 블록이나 유체). */
    private boolean covered(int x, int y, int z) {
        McvBlock b = world.getBlock(x, y, z);
        if (b.isAir()) return false;
        if (McvFluids.isFluid(b)) return true;
        McvCollisionShapes shapes = world.collisionShapes();
        return shapes == null ? McvRedstone.kind(b) == 0 && !CROPS.containsKey(b.id()) && solidName(b) : shapes.conductor(b);
    }

    private static boolean solidName(McvBlock b) {
        String n = name(b);
        return !(n.contains("glass") || n.contains("leaves") || n.contains("slab") || n.contains("fence") || n.contains("torch") || n.contains("sapling")
                || n.equals("short_grass") || n.equals("sugar_cane") || n.contains("flower") || n.equals("poppy") || n.equals("dandelion"));
    }
}
