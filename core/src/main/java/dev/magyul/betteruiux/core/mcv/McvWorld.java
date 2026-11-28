package dev.magyul.betteruiux.core.mcv;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 가상 마인크래프트 월드의 데이터 모델(순수 Java, 저장하지 않는다).
 * 스크립트 스레드가 쓰고 렌더 스레드가 읽는다. 렌더러는 {@link #blockRevision}(블록·보기 영역·바이옴이 바뀔 때마다 늘어나는 번호)이
 * 달라졌을 때만 그릴 목록을 다시 만든다(변경 저널은 두지 않는다: 아무도 비우지 않으면 메모리만 쌓인다).
 */
public final class McvWorld {
    public static final int MAX_AXIS = 512, MAX_BLOCKS = 1_000_000, MAX_ENTITIES = 1024;
    public static final float MAX_TICK_RATE = 100f;

    /**
     * 블록 이벤트(바닐라의 {@code blockEvent}: 상자 뚜껑 열기처럼 블록 엔티티에게 보내는 정수 두 개짜리 신호). {@code seq} 는 월드 전체에서 늘어나는
     * 번호다. 렌더러가 블록 엔티티를 (다시) 만들 때 이 기록을 순서대로 다시 보내 같은 상태가 되도록, 블록마다 최근 것을 남겨 둔다.
     */
    public static final class BlockEvent {
        /** 이벤트가 만들어진 뒤 이 시간(ns)이 지나면 소리는 더 내지 않는다(그려지지 않던 동안 쌓인 옛 이벤트의 소리가 한꺼번에 나는 것을 막는다). */
        public static final long SOUND_MAX_AGE_NANOS = 2_000_000_000L;

        private final long seq;
        private final int id, param;
        private final long createdNanos = System.nanoTime();
        private final java.util.concurrent.atomic.AtomicBoolean sounded = new java.util.concurrent.atomic.AtomicBoolean();

        BlockEvent(long seq, int id, int param) {
            this.seq = seq;
            this.id = id;
            this.param = param;
        }

        public long seq() { return seq; }

        public int id() { return id; }

        public int param() { return param; }

        /**
         * 이 이벤트의 소리를 낼 권리를 <b>한 번만</b> 준다(렌더러 인스턴스가 여럿이거나 블록 엔티티가 다시 만들어져 같은 이벤트를 다시 받아도
         * 소리는 한 번만 난다). 너무 오래된 이벤트에는 주지 않는다.
         */
        public boolean claimSound() {
            return System.nanoTime() - createdNanos <= SOUND_MAX_AGE_NANOS && sounded.compareAndSet(false, true);
        }

        @Override
        public String toString() { return "BlockEvent[seq=" + seq + ", id=" + id + ", param=" + param + "]"; }
    }

    public static final int MAX_EVENTS_PER_BLOCK = 32;

    private final int sizeX, sizeY, sizeZ;
    private final Map<Long, McvBlock> blocks = new ConcurrentHashMap<>();
    private final Map<Integer, McvEntity> entities = new ConcurrentHashMap<>();
    private final Map<Long, List<BlockEvent>> blockEvents = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong eventSeq = new java.util.concurrent.atomic.AtomicLong();
    private final AtomicInteger nextEntity = new AtomicInteger(1);
    // 변경 기록: 최근 CHANGE_LOG 개의 "바뀐 칸"을 리비전 번호 순서로 남긴다(고정 크기라 아무도 읽지 않아도 쌓이지 않는다).
    private static final int CHANGE_LOG = 4096;
    private static final long CHANGE_ALL = -1L;                       // 칸 하나가 아니라 전체가 달라졌다(보기 영역, 바이옴)
    private final Object changeLock = new Object();
    private final long[] changeLog = new long[CHANGE_LOG];
    private long revision;                                            // changeLock 안에서만 쓴다
    private volatile long publishedRevision;
    private final McvFluids fluids = new McvFluids(this);
    private volatile boolean fluidFlow;
    private final McvContainers containers = new McvContainers(this);
    private final McvRedstone redstoneSim = new McvRedstone(this);
    private final McvBlockTicks blockTickSim = new McvBlockTicks(this);
    private volatile boolean redstone, blockTicks;
    private volatile int randomTickSpeed = 3;
    private final McvCamera camera = new McvCamera();
    private volatile int[] viewArea;               // null 이면 월드 전체
    private volatile float tickRate = 20f;
    private volatile long tickCount;                  // 쓰기는 advance()(synchronized)만 한다

    public McvWorld(int sizeX, int sizeY, int sizeZ) {
        if (sizeX < 1 || sizeY < 1 || sizeZ < 1 || sizeX > MAX_AXIS || sizeY > MAX_AXIS || sizeZ > MAX_AXIS) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.world_size_out_of_range", MAX_AXIS));
        }
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
    }

    public int sizeX() { return sizeX; }

    public int sizeY() { return sizeY; }

    public int sizeZ() { return sizeZ; }

    /**
     * 월드의 <b>기본 카메라</b>. 뷰어가 붙기 전에 {@code world.getCamera()} 로 설정한 값을 담아 두었다가, 뷰어가 이 월드를 처음 보여 줄 때
     * 그 뷰어의 카메라가 이어받는다. 뷰어가 붙은 뒤의 카메라 조작은 뷰어의 카메라({@link McvViewer#camera})로 간다.
     */
    public McvCamera camera() { return camera; }

    public float tickRate() { return tickRate; }

    public long tickCount() { return tickCount; }

    private long lastNanos = -1;
    private double tickFraction;

    /**
     * 시계를 {@code nowNanos} 까지 돌려 지난 만큼 틱을 진행한다(렌더 스레드가 위젯을 그릴 때 부른다). 몇 틱 진행했는지 돌려준다.
     * 틱 속도 0 이면 멈춘다. 한 번에 {@code maxTicks} 를 넘겨 따라잡지 않고, 1초 넘게 안 불렸다면(위젯이 안 보였다면) 그 시간은 건너뛴다.
     */
    public synchronized int advance(long nowNanos, int maxTicks) {
        float rate = tickRate;
        if (rate <= 0f || lastNanos < 0) {
            lastNanos = nowNanos;
            if (rate <= 0f) tickFraction = 0;
            return 0;
        }
        double dt = (nowNanos - lastNanos) / 1e9;
        lastNanos = nowNanos;
        if (dt < 0 || dt > 1.0) dt = 0;
        tickFraction += dt * rate;
        int n = (int) tickFraction;
        tickFraction -= n;
        if (n > maxTicks) n = Math.max(0, maxTicks);
        for (int i = 0; i < n; i++) {
            tickCount++;
            if (!motions.isEmpty()) {                                    // 끝난 이동 애니메이션을 치운다
                long t = tickCount;
                motions.values().removeIf(m -> t - m.startTick() >= m.ticks());
            }
            if (redstone) redstoneSim.tick(tickCount);                   // 레드스톤
            if (blockTicks) blockTickSim.tick(tickCount, randomTickSpeed);   // 떨어지는 블록, 무작위 틱
            if (fluidFlow) fluids.tick(tickCount);                       // 유체 흐름
            aiSearches = 0;
            for (McvEntity e : entities.values()) e.tick(this);          // 이동 모션·물리·AI
            pushApart();
            for (McvEntity e : entities.values()) {                      // 쓰러진 뒤 1초가 지난 엔티티는 사라진다
                if (e.deadFor(tickCount) >= DEATH_TICKS) entities.remove(e.id());
            }
            if (tickCount % 20 == 0) mergeItems();
            collideCarts();
            runSpawnerCarts();
        }
        return n;
    }

    /** 엔티티 위치·회전을 보간할 때 쓰는 비율. 시계가 멈췄으면 마지막 틱의 값 그대로(1) 보여 준다. */
    public synchronized float entityPartial() { return tickRate <= 0f ? 1f : (float) tickFraction; }

    /** 지금 틱이 얼마나 진행됐는지(0 이상 1 미만). 애니메이션 보간에 쓴다. */
    public synchronized float partialTick() { return (float) tickFraction; }

    /** 블록을 하나씩 받는 쪽({@link #forEachBlock}). */
    @FunctionalInterface
    public interface BlockVisitor {
        void visit(int x, int y, int z, McvBlock block);
    }

    /**
     * 모든 블록을 훑는다(순서 없음, 복사하지 않는다). 훑는 동안 다른 스레드가 바꾼 블록은 보일 수도 안 보일 수도 있다:
     * 훑기 전에 {@link #blockRevision} 을 읽어 두면 그 사이의 변경은 번호가 달라져서 다음에 다시 훑게 된다.
     */
    public void forEachBlock(BlockVisitor visitor) {
        for (Map.Entry<Long, McvBlock> e : blocks.entrySet()) {
            long k = e.getKey();
            visitor.visit((int) (k >>> 40) & 0xFFFFF, (int) (k >>> 20) & 0xFFFFF, (int) k & 0xFFFFF, e.getValue());
        }
    }

    /** 그려지는 내용(블록, 보기 영역, 바이옴)이 바뀔 때마다 늘어나는 번호. 렌더러가 캐시를 다시 만들지 정하는 데 쓴다. */
    public long blockRevision() { return publishedRevision; }

    private void recordChange(long key) {
        synchronized (changeLock) {
            changeLog[(int) (revision % CHANGE_LOG)] = key;
            publishedRevision = ++revision;
        }
    }

    /** {@link #changesSince} 결과: 그 시점의 리비전과, 그동안 바뀐 칸의 키({@link #key}, 같은 칸이 여러 번 나올 수 있다). */
    public record Changes(long revision, long[] keys) { }

    /**
     * 리비전 {@code since} 이후에 바뀐 칸들. 렌더러가 그릴 목록을 통째로 다시 만들지 않고 바뀐 칸과 그 이웃만 고치는 데 쓴다.
     * 너무 오래됐거나(기록 {@value #CHANGE_LOG}개를 넘김) 그 사이에 보기 영역·바이옴이 바뀌었으면 null(전체를 다시 만들어야 한다).
     */
    public Changes changesSince(long since) {
        synchronized (changeLock) {
            long n = revision - since;
            if (since < 0 || n < 0 || n > CHANGE_LOG) return null;
            long[] keys = new long[(int) n];
            for (int i = 0; i < n; i++) {
                long k = changeLog[(int) ((since + i) % CHANGE_LOG)];
                if (k == CHANGE_ALL) return null;
                keys[i] = k;
            }
            return new Changes(revision, keys);
        }
    }

    public Collection<McvEntity> entities() { return List.copyOf(entities.values()); }

    /** {minX,minY,minZ,maxX,maxY,maxZ}(둘 다 포함) 또는 null(전체). */
    public int[] viewArea() { return viewArea == null ? null : viewArea.clone(); }

    public boolean inView(double x, double y, double z) {
        int[] a = viewArea;
        return a == null || x >= a[0] && x < a[3] + 1 && y >= a[1] && y < a[4] + 1 && z >= a[2] && z < a[5] + 1;
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0xFFFFF) << 40) | ((long) (y & 0xFFFFF) << 20) | (z & 0xFFFFF);
    }

    public static int[] unkey(long k) {
        return new int[] {(int) (k >>> 40) & 0xFFFFF, (int) (k >>> 20) & 0xFFFFF, (int) k & 0xFFFFF};
    }

    private boolean inBounds(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ;
    }

    public int blockCount() { return blocks.size(); }

    // ---- 블록 ----

    public McvBlock getBlock(int x, int y, int z) {
        McvBlock b = inBounds(x, y, z) ? blocks.get(key(x, y, z)) : null;
        return b == null ? McvBlock.AIR : b;
    }

    /** 범위 밖이면 거부(IllegalArgumentException), 공기는 블록을 지운다. */
    public void setBlock(int x, int y, int z, McvBlock block) {
        if (!inBounds(x, y, z)) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.out_of_world", x, y, z, sizeX, sizeY, sizeZ));
        }
        long k = key(x, y, z);
        boolean rail = McvMinecart.isRail(block);
        if (rail && !block.state().containsKey("shape")) {             // 모양을 안 준 레일: 이웃에 맞춰 정하고, 이웃이 바뀌면 다시 정한다
            autoRails.add(k);
            block = block.with("shape", McvMinecart.autoShape(this, x, y, z, block));
        } else if (!reshaping) {
            autoRails.remove(k);
        }
        if (block.isAir()) {
            if (blocks.remove(k) == null) return;
        } else {
            if (!blocks.containsKey(k) && blocks.size() >= MAX_BLOCKS) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.too_many_blocks", MAX_BLOCKS));
            McvBlock old = blocks.put(k, block);
            if (block.equals(old)) return;
        }
        blockEvents.remove(k);                                         // 다른 블록이 되면 옛 블록의 이벤트 기록은 버린다
        recordChange(k);
        if (fluidFlow) fluids.blockChanged(x, y, z);
        containers.blockChanged(x, y, z);
        if (redstone) redstoneSim.blockChanged(x, y, z);
        if (blockTicks) blockTickSim.blockChanged(x, y, z);
        if (!reshaping && !autoRails.isEmpty()) reshapeRails(x, y, z);
    }

    private final java.util.Set<Long> autoRails = ConcurrentHashMap.newKeySet();   // 모양을 자동으로 정하는 레일 칸
    private boolean reshaping;

    /** (x,y,z) 의 블록이 바뀌었다: 옆(같은 높이와 위아래 한 칸)의 자동 모양 레일을 다시 맞춘다. */
    private void reshapeRails(int x, int y, int z) {
        reshaping = true;
        try {
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] s : sides) {
                for (int dy = -1; dy <= 1; dy++) {
                    int nx = x + s[0], ny = y + dy, nz = z + s[1];
                    if (!inBounds(nx, ny, nz) || !autoRails.contains(key(nx, ny, nz))) continue;
                    McvBlock n = getBlock(nx, ny, nz);
                    if (!McvMinecart.isRail(n)) {
                        autoRails.remove(key(nx, ny, nz));
                        continue;
                    }
                    String shape = McvMinecart.autoShape(this, nx, ny, nz, n);
                    if (!shape.equals(n.state().get("shape"))) setBlock(nx, ny, nz, n.with("shape", shape));
                }
            }
        } finally {
            reshaping = false;
        }
    }

    // ---- 블록 이동 애니메이션(떨어지는 블록, 피스톤이 미는 블록) ----

    /** 블록이 옆 칸에서 옮겨 온 것을 그릴 때 쓰는 기록: 처음에는 (dx,dy,dz) 만큼 떨어진 곳(= 원래 자리)에 그리고 {@code ticks} 틱에 걸쳐 제자리로 온다. */
    public record Motion(int dx, int dy, int dz, long startTick, int ticks) { }

    private final Map<Long, Motion> motions = new ConcurrentHashMap<>();

    /** (x,y,z) 로 옮겨 온 블록이 (fromDx,fromDy,fromDz) 떨어진 원래 자리에서 미끄러져 오는 것처럼 그리게 한다. */
    void animateMove(int x, int y, int z, int fromDx, int fromDy, int fromDz, int ticks) {
        if (motions.size() < 4096) motions.put(key(x, y, z), new Motion(fromDx, fromDy, fromDz, tickCount, Math.max(1, ticks)));
    }

    /** 움직이는 중인 블록이 하나라도 있는지(없으면 렌더러는 칸마다 찾아보지 않는다). */
    public boolean hasMotions() { return !motions.isEmpty(); }

    /** 이 칸의 블록을 지금 그릴 위치의 어긋남 {dx,dy,dz}(제자리에 왔거나 움직이는 중이 아니면 null). {@code partial} = 지금 틱의 진행도. */
    public double[] motionOffset(long key, float partial) {
        Motion m = motions.get(key);
        if (m == null) return null;
        double left = 1.0 - (tickCount - m.startTick() + partial) / m.ticks();
        if (left <= 0) return null;
        if (left > 1) left = 1;
        return new double[] {m.dx() * left, m.dy() * left, m.dz() * left};
    }

    // ---- 그림자 ----

    private volatile boolean shadows;

    /** 태양({@link #setSun})에 가려진 면을 어둡게 그린다(블록 한 면 단위의 그림자). 태양을 정했을 때만 보인다. 기본은 꺼짐. */
    public void setShadows(boolean on) { this.shadows = on; }

    public boolean shadows() { return shadows; }

    // ---- 보관함 ----

    /** 보관함(상자·통·호퍼·드로퍼 ...)의 내용물({@code [아이템 id, 개수]} 묶음들)을 통째로 정한다. 보관함이 아니거나 칸 수를 넘으면 오류. */
    public void setItems(int x, int y, int z, List<Map.Entry<String, Integer>> stacks) {
        List<McvContainers.Stack> list = new ArrayList<>();
        for (Map.Entry<String, Integer> s : stacks) list.add(new McvContainers.Stack(s.getKey(), s.getValue()));
        containers.set(x, y, z, list);
    }

    /** 보관함의 내용물({아이템 id, 개수} 묶음들, 복사본). 비어 있거나 보관함이 아니면 빈 목록. */
    public List<Map.Entry<String, Integer>> itemsAt(int x, int y, int z) {
        List<Map.Entry<String, Integer>> out = new ArrayList<>();
        for (McvContainers.Stack s : containers.get(x, y, z)) out.add(Map.entry(s.id(), s.count()));
        return out;
    }

    /** 보관함에 아이템을 넣고 실제로 들어간 개수를 돌려준다(가득 차면 덜 들어간다). */
    public int addItem(int x, int y, int z, String id, int count) { return containers.add(x, y, z, id, count); }

    /** 비교기가 읽는 보관함의 세기(0~15). 보관함이 아니면 -1. */
    public int containerSignal(int x, int y, int z) { return containers.signal(x, y, z); }

    McvContainers containers() { return containers; }

    /** 보관함의 내용물이 바뀌었다: 그것을 읽는 비교기가 다시 계산하게 한다. */
    void containerChanged(int x, int y, int z) {
        if (redstone) redstoneSim.touch(x, y, z);
    }

    // ---- 레드스톤 · 블록 틱 ----

    public static final int MAX_RANDOM_TICK_SPEED = 4096;

    /**
     * 레드스톤 회로가 동작하게 한다(기본은 꺼짐: 블록은 놓은 상태 그대로다). 켜면 이미 놓인 부품부터 계산하고 월드 시계에 맞춰 진행한다
     * ({@link McvRedstone}). 끄면 그 상태로 멈춘다.
     */
    public void setRedstone(boolean on) {
        redstone = on;
        if (on) redstoneSim.scheduleAll();
        else redstoneSim.clear();
    }

    public boolean redstone() { return redstone; }

    /** 블록 틱(떨어지는 블록, 작물 성장·잔디 번짐 같은 무작위 틱)을 켠다({@link McvBlockTicks}). 기본은 꺼짐. */
    public void setBlockTicks(boolean on) {
        blockTicks = on;
        if (on) blockTickSim.scheduleAll();
        else blockTickSim.clear();
    }

    public boolean blockTicks() { return blockTicks; }

    /** 무작위 틱 속도(바닐라의 randomTickSpeed: 4096칸마다 틱당 몇 칸을 고르는지, 기본 3). 0 이면 성장·번짐이 멈춘다(떨어지는 블록은 그대로). */
    public void setRandomTickSpeed(int speed) {
        if (speed < 0 || speed > MAX_RANDOM_TICK_SPEED) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.random_tick_speed_out_of_range", MAX_RANDOM_TICK_SPEED));
        randomTickSpeed = speed;
    }

    public int randomTickSpeed() { return randomTickSpeed; }

    /** 무작위 틱의 씨앗(같은 씨앗이면 같은 순서로 자란다). */
    public void setSimulationSeed(long seed) {
        blockTickSim.seed(seed);
        simRandom = new java.util.Random(seed);
    }

    /** 이 칸이 이웃에게서 받는 레드스톤 신호(0~15). 레드스톤을 켜지 않아도 지금 블록 상태로 계산한다. */
    public int powerAt(int x, int y, int z) { return inBounds(x, y, z) ? redstoneSim.received(x, y, z) : 0; }

    /** 손으로 누른 것처럼: 레버 토글, 버튼 누르기, 문·다락문·울타리 문 여닫기, 리피터 지연 바꾸기. 한 일이 있으면 true. */
    public boolean interact(int x, int y, int z) { return inBounds(x, y, z) && redstoneSim.interact(x, y, z); }

    /** (x,y,z) 에서 폭발을 일으킨다(세기 1~8, TNT 는 4). 레드스톤을 켜지 않아도 된다. */
    public void explode(int x, int y, int z, double power) {
        if (!inBounds(x, y, z)) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.position_out_of_world"));
        if (!(power >= 1 && power <= 8)) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.explosion_power_out_of_range"));
        redstoneSim.explode(x, y, z, power);
    }

    /** 아직 진행할 레드스톤·블록 틱 예약 수(0 이면 멎었다). */
    public int pendingSimulation() { return redstoneSim.pending() + blockTickSim.pending(); }

    /** 엔티티 목록(복사하지 않는다, 시뮬레이션용). */
    Collection<McvEntity> entityValues() { return entities.values(); }

    // ---- 유체 흐름 ----

    /**
     * 물·용암이 흐르게 한다(기본은 꺼짐: 유체는 놓은 그대로 멈춰 있다). 켜면 이미 있는 유체부터 바닐라 규칙({@link McvFluids})으로 퍼지고,
     * 월드 시계(틱 속도)에 맞춰 진행한다. 끄면 그 상태로 멈춘다.
     */
    public void setFluidFlow(boolean on) {
        fluidFlow = on;
        if (on) fluids.scheduleAll();
        else fluids.clear();
    }

    public boolean fluidFlow() { return fluidFlow; }

    /** 아직 진행할 유체 칸의 수(0 이면 흐름이 멎었다). */
    public int pendingFluidUpdates() { return fluids.pending(); }

    /** 두 모서리(포함)를 같은 블록으로 채운다. 칠한 칸 수를 돌려준다. */
    public int fill(int x1, int y1, int z1, int x2, int y2, int z2, McvBlock block) {
        int minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
        int minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
        if (!inBounds(minX, minY, minZ) || !inBounds(maxX, maxY, maxZ)) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.fill_out_of_world"));
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (!block.isAir() && volume + blocks.size() > MAX_BLOCKS) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.too_many_blocks", MAX_BLOCKS));
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) setBlock(x, y, z, block);
            }
        }
        return (int) volume;
    }

    // ---- 조명(태양) ----

    private volatile double[] sun, fillLight;                         // 길이 1 의 방향(월드 좌표, 빛이 오는 쪽). null = 정하지 않음

    /**
     * 태양의 방향(월드 좌표에서 <b>빛이 오는 쪽</b>, 예: 바로 위 = (0,1,0))을 정한다. 정하면 뷰어의 조명이 카메라가 아니라 월드에 고정되어,
     * 카메라를 돌려도 같은 면이 밝다. 그 방향을 향한 면이 가장 밝고(밝기 = 0.4 + 0.6 × cos), 등진 면은 0.4 다. 길이는 상관없다(0 은 안 된다).
     */
    public void setSun(double x, double y, double z) { this.sun = direction(x, y, z); }

    /** 방위각(도, 0 = +z(남), 90 = −x(동쪽에서 뜨는 해는 −90))과 고도(도, 90 = 바로 위)로 태양 방향을 정한다. 마인크래프트의 yaw 와 같은 방향 규칙이다. */
    public void setSunAngle(double azimuthDeg, double elevationDeg) {
        if (!Double.isFinite(azimuthDeg) || !Double.isFinite(elevationDeg)) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_angle"));
        double az = Math.toRadians(azimuthDeg), el = Math.toRadians(elevationDeg);
        setSun(-Math.sin(az) * Math.cos(el), Math.sin(el), Math.cos(az) * Math.cos(el));
    }

    /** 두 번째 빛(보조광)의 방향. 태양만으로는 등진 면이 모두 같은 밝기라서, 반대편에서 약하게 비추고 싶을 때 쓴다. 태양을 정했을 때만 쓰인다. */
    public void setFillLight(double x, double y, double z) { this.fillLight = direction(x, y, z); }

    public void clearFillLight() { this.fillLight = null; }

    /** 태양·보조광을 없애고 뷰어의 기본 조명({@code light} 속성)으로 돌아간다. */
    public void clearSun() {
        this.sun = null;
        this.fillLight = null;
    }

    /** 태양 방향(길이 1, 복사본). 정하지 않았으면 null. */
    public double[] sun() {
        double[] s = sun;
        return s == null ? null : s.clone();
    }

    public double[] fillLight() {
        double[] s = fillLight;
        return s == null ? null : s.clone();
    }

    static double[] direction(double x, double y, double z) {
        double len = Math.sqrt(x * x + y * y + z * z);
        if (!Double.isFinite(len) || len < 1e-9) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_direction"));
        return new double[] {x / len, y / len, z / len};
    }

    // ---- 소리 ----

    private volatile boolean muted;

    /** 이 월드의 블록 엔티티가 내는 소리(종, 상자 여닫기 ...)를 끈다. 기본은 켜져 있다. */
    public void setMuted(boolean muted) { this.muted = muted; }

    public boolean muted() { return muted; }

    // ---- 바이옴(잔디·잎·물 같은 블록의 색조에 쓰인다) ----

    /** 직육면체 영역(양 끝 포함)의 바이옴. */
    public record BiomeBox(int x1, int y1, int z1, int x2, int y2, int z2, String biome) {
        boolean contains(int x, int y, int z) {
            return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
        }
    }

    public static final int MAX_BIOME_BOXES = 64;
    private static final java.util.regex.Pattern BIOME_ID = java.util.regex.Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private volatile String defaultBiome;                       // null = 바이옴 없음(기본 색)
    private volatile List<BiomeBox> biomeBoxes = List.of();      // 바뀔 때마다 통째로 교체하는 불변 목록(렌더 스레드가 읽는다)

    /** {@code plains} 나 {@code minecraft:plains} 를 {@code minecraft:plains} 로. 올바르지 않으면 {@link IllegalArgumentException}. */
    public static String normalizeBiome(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 128) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.biome_id_missing_or_too_long"));
        String id = raw.trim();
        if (!id.contains(":")) id = "minecraft:" + id;
        if (!BIOME_ID.matcher(id).matches()) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_biome_id", raw));
        return id;
    }

    /** 월드 전체의 바이옴을 정한다(영역으로 따로 정한 곳은 그대로). {@code null} 이면 바이옴 없음(기본 색)으로 되돌린다. */
    public void setBiome(String biome) {
        this.defaultBiome = biome == null ? null : normalizeBiome(biome);
        recordChange(CHANGE_ALL);
    }

    /** 영역(양 끝 포함)의 바이옴을 정한다. 겹치면 나중에 정한 것이 이긴다. 영역은 최대 {@value #MAX_BIOME_BOXES}개. */
    public void fillBiome(int x1, int y1, int z1, int x2, int y2, int z2, String biome) {
        String id = normalizeBiome(biome);
        BiomeBox box = new BiomeBox(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2), Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2), id);
        if (box.x1() < 0 || box.y1() < 0 || box.z1() < 0 || box.x2() >= sizeX || box.y2() >= sizeY || box.z2() >= sizeZ) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.biome_out_of_world"));
        }
        List<BiomeBox> next = new ArrayList<>(biomeBoxes);
        if (next.size() >= MAX_BIOME_BOXES) next.remove(0);        // 가장 오래된 것부터 밀어낸다
        next.add(box);
        this.biomeBoxes = List.copyOf(next);
        recordChange(CHANGE_ALL);
    }

    /** 이 칸의 바이옴 id(영역 > 월드 기본). 정한 적이 없으면 null. */
    public String biomeAt(int x, int y, int z) {
        List<BiomeBox> boxes = biomeBoxes;
        for (int i = boxes.size() - 1; i >= 0; i--) if (boxes.get(i).contains(x, y, z)) return boxes.get(i).biome();
        return defaultBiome;
    }

    /** 바이옴을 하나라도 정했는지(안 정했으면 렌더러는 바이옴 계산 없이 기본 색을 쓴다). */
    public boolean hasBiomes() { return defaultBiome != null || !biomeBoxes.isEmpty(); }

    // ---- 블록 이벤트 ----

    /**
     * 블록에 이벤트를 보낸다(예: 상자 {@code blockEvent(x,y,z, 1, 1)} = 뚜껑 열기, {@code 1, 0} = 닫기). 블록이 있어야 한다.
     * 실제로 받아 처리하는지는 렌더러가 정한다(지원하는 블록 엔티티만 반응하고 나머지는 무시된다).
     */
    public void blockEvent(int x, int y, int z, int id, int param) {
        if (!inBounds(x, y, z) || !blocks.containsKey(key(x, y, z))) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.block_event_no_block", x, y, z));
        }
        if (Math.abs((long) id) > 1_000_000 || Math.abs((long) param) > 1_000_000) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.event_value_too_large"));
        List<BlockEvent> list = blockEvents.computeIfAbsent(key(x, y, z), k -> java.util.Collections.synchronizedList(new ArrayList<>()));
        synchronized (list) {
            list.add(new BlockEvent(eventSeq.incrementAndGet(), id, param));
            while (list.size() > MAX_EVENTS_PER_BLOCK) list.remove(0);
        }
    }

    /** 블록에 보낸 이벤트 기록(오래된 것부터, 복사본). 없으면 빈 목록. */
    public List<BlockEvent> blockEventsAt(int x, int y, int z) {
        List<BlockEvent> list = blockEvents.get(key(x, y, z));
        if (list == null) return List.of();
        synchronized (list) {
            return List.copyOf(list);
        }
    }

    // ---- 엔티티 ----

    public McvEntity spawnEntity(double x, double y, double z, String type) { return spawnEntity(x, y, z, type, null); }

    /**
     * 엔티티를 소환한다. {@code nbt}(SNBT, 예: {@code {Age:-24000,CustomName:"Moo"}})를 주면 소환과 함께 병합 요청으로 걸린다
     * ({@link #mergeEntityNbt} 와 같은 규칙). NBT 가 올바르지 않으면 엔티티를 만들지 않고 거부한다.
     */
    public McvEntity spawnEntity(double x, double y, double z, String type, String nbt) {
        if (entities.size() >= MAX_ENTITIES) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.too_many_entities", MAX_ENTITIES));
        String t = McvEntity.normalizeType(type);
        String checked = nbt == null || nbt.isBlank() ? null : checkNbt(nbt);
        McvEntity e = new McvEntity(nextEntity.getAndIncrement(), t, x, y, z);
        if (checked != null) e.queueNbt(checked);
        entities.put(e.id(), e);
        return e;
    }

    public McvEntity entity(int id) {
        McvEntity e = entities.get(id);
        if (e == null) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.unknown_entity", id));
        return e;
    }

    public void moveEntity(int id, double x, double y, double z) {
        entity(id).setPosition(x, y, z);
    }

    /** 엔티티가 {@code ticks} 틱에 걸쳐 일정한 속도로 목표까지 이동하게 한다(0 이하면 순간이동). 진행은 월드 시계(틱 속도)를 따른다. */
    public void moveEntityTo(int id, double x, double y, double z, int ticks) {
        entity(id).moveTo(x, y, z, ticks);
    }

    /** 초당 {@code blocksPerSecond} 블록 속도로 걷게 한다(현재 틱 속도 기준으로 틱 수를 계산). */
    public void walkEntityTo(int id, double x, double y, double z, double blocksPerSecond) {
        if (!(blocksPerSecond > 0)) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.walk_speed_not_positive"));
        McvEntity e = entity(id);
        double dist = Math.sqrt(Math.pow(x - e.x(), 2) + Math.pow(y - e.y(), 2) + Math.pow(z - e.z(), 2));
        double perTick = blocksPerSecond / Math.max(1f, tickRate);
        e.moveTo(x, y, z, (int) Math.min(McvEntity.MAX_MOVE_TICKS, Math.max(1, Math.ceil(dist / perTick))));
    }

    public void stopEntity(int id) { entity(id).stopMoving(); }

    /** 서로 겹친 물리 엔티티를 살짝 밀어낸다(바닐라 {@code Entity.push} 와 같은 세기). 엔티티가 아주 많으면 건너뛴다. */
    public static final int MAX_PUSH_ENTITIES = 256;

    private void pushApart() {
        List<McvEntity> bodies = null;
        for (McvEntity e : entities.values()) {
            if (!e.solidBody()) continue;
            if (bodies == null) bodies = new ArrayList<>();
            bodies.add(e);
        }
        if (bodies == null || bodies.size() < 2 || bodies.size() > MAX_PUSH_ENTITIES) return;
        for (int i = 0; i < bodies.size(); i++) {
            McvEntity a = bodies.get(i);
            for (int j = i + 1; j < bodies.size(); j++) {
                McvEntity b = bodies.get(j);
                double reach = (a.bodyWidth() + b.bodyWidth()) / 2;
                double dx = b.x() - a.x(), dz = b.z() - a.z();
                if (Math.abs(dx) >= reach || Math.abs(dz) >= reach) continue;
                if (a.y() >= b.y() + b.bodyHeight() || b.y() >= a.y() + a.bodyHeight()) continue;
                double d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d < 0.01) {                                        // 완전히 겹쳤다: id 로 정한 방향으로 벌린다
                    dx = (a.id() % 2 == 0 ? 1 : -1) * 0.1;
                    dz = 0.1;
                    d = 0.1;
                }
                d = Math.sqrt(d);
                double scale = Math.min(1.0, 1.0 / d) * 0.05 / d;
                a.addDrift(-dx * scale, -dz * scale);
                b.addDrift(dx * scale, dz * scale);
            }
        }
    }

    /** id 의 엔티티(없으면 null). */
    McvEntity entityOrNull(int id) { return entities.get(id); }

    /** {@code follower} 가 {@code target} 을 따라다니게(또는 {@code flee} 면 피하게) 한다. {@code target} 이 0 이하면 그만둔다. */
    public void entityFollow(int follower, int target, double blocksPerSecond, double distance, boolean flee) {
        McvEntity e = entity(follower);
        if (target <= 0) {
            e.setFollow(0, 0, 0, false);
            return;
        }
        if (target == follower) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.follow_self"));
        entity(target);
        if (!(blocksPerSecond > 0) || blocksPerSecond > 40) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.walk_speed_out_of_range"));
        if (!(distance > 0) || distance > 64) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.distance_out_of_range"));
        e.setFollow(target, blocksPerSecond, distance, flee);
    }

    /** 엔티티를 때린 것처럼: 10틱 동안 빨갛게 번쩍이고, {@code source} 엔티티가 있으면 그 반대쪽으로 밀려난다(물리를 켠 엔티티만 밀린다). */
    public void hurtEntity(int id, int source) { hurtEntity(id, source, 1); }

    public static final int DEATH_TICKS = 20;

    /**
     * 때린다. 엔티티에 {@code health} 필드(숫자)를 줬다면 {@code damage} 만큼 줄고, 0 이하가 되면 죽는다(쓰러져서 1초 뒤 사라진다).
     * {@code health} 를 주지 않은 엔티티는 번쩍이고 밀려나기만 한다.
     */
    public void hurtEntity(int id, int source, double damage) {
        McvEntity e = entity(id);
        if (e.deadFor(tickCount) >= 0) return;
        e.hurtUntil(tickCount + 10);
        if (e.getField("health") instanceof Number health && damage > 0) {
            double left = health.doubleValue() - damage;
            e.setField("health", Math.max(0, left));
            if (left <= 0) {
                e.die(tickCount);
                return;
            }
        }
        McvEntity from = source > 0 ? entities.get(source) : null;
        if (from == null || !e.solidBody()) return;
        double dx = e.x() - from.x(), dz = e.z() - from.z(), d = Math.max(1e-6, Math.hypot(dx, dz));
        e.addDrift(dx / d * 0.4, dz / d * 0.4);
        e.launch(0.36);
    }

    /** {@code attacker} 가 {@code target} 을 쫓아가 닿으면({@code reach} 블록 안) 1초에 한 번 때리게 한다. */
    public void entityAttack(int attacker, int target, double blocksPerSecond, double reach) {
        entityFollow(attacker, target, blocksPerSecond, reach, false);
        entity(attacker).attack = true;
    }

    /** {@code follower} 가 마네킹 {@code target} 이 주 손에 {@code item} 을 들고 있는 동안만 따라가게 한다(바닐라의 먹이 따라가기). */
    public void entityTempt(int follower, int target, String item, double blocksPerSecond, double distance) {
        String id = McvContainers.normalizeItem(item);
        if (!McvMannequin.TYPE.equals(entity(target).type())) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.tempt_target_not_mannequin"));
        entityFollow(follower, target, blocksPerSecond, distance, false);
        entity(follower).temptItem = id;
    }

    /** {@code rider} 를 {@code vehicle} 에 태운다(탈것을 따라다니고, 플레이어 모양은 앉은 자세가 된다). {@code vehicle} 이 0 이하면 내린다. */
    public void rideEntity(int rider, int vehicle) {
        McvEntity e = entity(rider);
        if (vehicle <= 0) {
            e.setVehicle(0);
            return;
        }
        if (vehicle == rider) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.ride_self"));
        entity(vehicle);
        e.stopMoving();
        e.setVehicle(vehicle);
    }

    /** 화살을 쏜다: (dx, dz) 방향으로 틱당 {@code speed} 블록, 포물선으로 날아가 땅이나 벽에 박히고, 엔티티에 맞으면 때리고 사라진다. */
    public McvEntity shootArrow(double x, double y, double z, double dx, double dz, double speed, int shooter) {
        return shoot("arrow", x, y, z, dx, dz, speed, shooter);
    }

    /** 쏠 수 있는 투사체: 박히는 것(화살·분광 화살·삼지창), 맞으면 사라지는 것(눈덩이·달걀·엔더 진주), 곧게 날아가는 불덩이(작은 화염구·화염구). */
    public static final java.util.Set<String> PROJECTILES = java.util.Set.of("minecraft:arrow", "minecraft:spectral_arrow", "minecraft:trident",
            "minecraft:snowball", "minecraft:egg", "minecraft:ender_pearl", "minecraft:small_fireball", "minecraft:fireball",
            "minecraft:splash_potion", "minecraft:lingering_potion", "minecraft:experience_bottle", "minecraft:wind_charge", "minecraft:firework_rocket");

    /**
     * 투사체를 쏜다: (dx, dz) 방향으로 틱당 {@code speed} 블록. 화살류는 포물선으로 날아가 땅·벽에 박히고, 눈덩이·달걀은 부딪히면 사라지고,
     * 엔더 진주는 쏜 엔티티를 떨어진 곳으로 옮기고, 불덩이는 곧게 날아가 불을 붙이거나(작은 화염구) 터진다(화염구).
     */
    public McvEntity shoot(String type, double x, double y, double z, double dx, double dz, double speed, int shooter) {
        return shoot(type, x, y, z, dx, 0, dz, speed, shooter);
    }

    /** 곧게 날아가는(중력을 받지 않는) 투사체. */
    private static boolean straight(String kind) {
        return kind.endsWith("fireball") || kind.endsWith("wind_charge") || kind.endsWith("firework_rocket");
    }

    /** 위아래 성분({@code dy})까지 준 방향으로 쏜다(폭죽을 위로 쏘거나, 던지는 것을 높이 던질 때). */
    public McvEntity shoot(String type, double x, double y, double z, double dx, double dy, double dz, double speed, int shooter) {
        String kind = McvEntity.normalizeType(type);
        if (!PROJECTILES.contains(kind)) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.unknown_projectile", new java.util.TreeSet<>(PROJECTILES), type));
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean straight = straight(kind);
        if (len < 1e-9 || !(speed > 0) || speed > McvEntity.MAX_VELOCITY || !straight && Math.hypot(dx, dz) < 1e-9) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_projectile_motion"));
        }
        McvEntity e = spawnEntity(x, y, z, kind);
        if (!straight) e.setField("physics", true);
        e.setField("pushable", false);
        e.setField("projectile", kind);
        e.setField("faceMovement", false);
        e.shooterId = shooter;
        e.setVelocity(dx / len * speed, straight ? dy / len * speed : 0, dz / len * speed);
        if (Math.hypot(dx, dz) > 1e-9) e.setRotation((float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
        if (!straight) e.launch(0.12 + Math.max(0, dy / len * speed));
        e.bornTick = tickCount;
        return e;
    }

    /** 투사체의 한 틱: 엔티티에 맞았는지, 막혔는지(땅·벽) 본다. */
    void projectileStep(McvEntity p, double moved) {
        for (McvEntity o : entities.values()) {
            if (o == p || o.id() == p.shooterId || o.deadFor(tickCount) >= 0 || o.getField("projectile") != null
                    || o.type().equals("minecraft:item")) continue;
            double half = o.bodyWidth() / 2 + 0.1;
            // 이번 틱에 지나온 선분을 잘게 나눠 본다: 끝점만 보면 빠른 투사체(틱당 0.9블록)가 좁은 몸(0.6블록)을 건너뛴다
            double fx = p.renderX(0f), fy = p.renderY(0f), fz = p.renderZ(0f), tx = p.x(), ty = p.y(), tz = p.z();
            int steps = Math.max(1, (int) Math.ceil(Math.sqrt((tx - fx) * (tx - fx) + (ty - fy) * (ty - fy) + (tz - fz) * (tz - fz)) / 0.2));
            double hx = 0, hy = 0, hz = 0;
            boolean hit = false;
            for (int i = 1; i <= steps && !hit; i++) {
                double t = (double) i / steps;
                hx = fx + (tx - fx) * t;
                hy = fy + (ty - fy) * t;
                hz = fz + (tz - fz) * t;
                hit = Math.abs(o.x() - hx) <= half && Math.abs(o.z() - hz) <= half && hy >= o.y() - 0.1 && hy <= o.y() + o.bodyHeight() + 0.1;
            }
            if (hit) {
                p.setPosition(hx, hy, hz);                              // 맞은 자리에서 효과가 난다
                String kind = String.valueOf(p.getField("projectile"));
                double damage = kind.endsWith("trident") ? 8 : kind.endsWith("arrow") ? 2 : kind.endsWith("small_fireball") ? 5 : 0;
                hurtEntity(o.id(), p.id(), damage);
                impact(p, kind);
                entities.remove(p.id());
                return;
            }
        }
        String kind = String.valueOf(p.getField("projectile"));
        boolean physics = Boolean.TRUE.equals(p.getField("physics"));
        int bx = (int) Math.floor(p.x()), by = (int) Math.floor(p.y()), bz = (int) Math.floor(p.z());
        McvBlock at = getBlock(bx, by, bz);
        boolean blocked = physics ? moved < 0.02 || p.onGround()
                : !inBounds(bx, by, bz) || !at.isAir() && !McvFluids.isFluid(at)
                        || tickCount - p.bornTick > (kind.endsWith("firework_rocket") ? FIREWORK_TICKS : 200);   // 곧게 나는 것: 블록에 닿거나 수명이 다했다
        if (!blocked) return;
        if (kind.endsWith("arrow") || kind.endsWith("trident")) {       // 박혔다: 그 자리에 남는다
            p.stopMoving();
            p.setField("projectile", null);
            p.setField("physics", null);
            return;
        }
        impact(p, kind);
        entities.remove(p.id());
    }

    /** 투사체가 부딪힌 자리에서 일어나는 일(화염구의 불·폭발, 엔더 진주의 순간이동). */
    private void impact(McvEntity p, String kind) {
        int bx = (int) Math.floor(p.x()), by = (int) Math.floor(p.y()), bz = (int) Math.floor(p.z());
        try {
            if (kind.endsWith("small_fireball")) {
                // 닿은 칸이 비어 있으면 거기에, 벽 속이면 직전 틱에 있던 칸(벽 앞)에, 그것도 아니면 그 위 칸에 불
                int px = (int) Math.floor(p.renderX(0f)), py = (int) Math.floor(p.renderY(0f)), pz = (int) Math.floor(p.renderZ(0f));
                int[][] spots = {{bx, by, bz}, {px, py, pz}, {px, py + 1, pz}, {bx, by + 1, bz}};
                for (int[] c : spots) {
                    if (inBounds(c[0], c[1], c[2]) && getBlock(c[0], c[1], c[2]).isAir()) {
                        setBlock(c[0], c[1], c[2], new McvBlock("minecraft:fire", Map.of(), null));
                        break;
                    }
                }
            } else if (kind.endsWith(":fireball")) {
                if (inBounds(bx, by, bz)) redstoneSim.explode(bx, by, bz, 1);
            } else if (kind.endsWith("wind_charge")) {                  // 돌풍구: 둘레의 엔티티를 바깥·위로 밀어낸다(피해 없음)
                for (McvEntity o : entities.values()) {
                    double ox = o.x() - p.x(), oz = o.z() - p.z(), dist = Math.sqrt(ox * ox + oz * oz + Math.pow(o.y() - p.y(), 2));
                    if (o == p || dist > 2.5 || !o.solidBody()) continue;
                    double flat = Math.max(1e-6, Math.hypot(ox, oz)), force = 1 - dist / 2.5;
                    o.addDrift(ox / flat * force * 0.8, oz / flat * force * 0.8);
                    o.launch(0.3 + force * 0.5);
                }
            } else if (kind.endsWith("ender_pearl")) {
                McvEntity shooter = entities.get(p.shooterId);
                if (shooter != null) shooter.setPosition(p.x(), Math.max(p.y(), by), p.z());
            }
        } catch (IllegalArgumentException ignored) {
            // 블록 수 상한 등: 효과만 건너뛴다
        }
    }

    public static final int FIREWORK_TICKS = 25;

    private java.util.Random simRandom = new java.util.Random();

    /** 스포너 수레: {@code spawns} 필드에 엔티티 종류를 주면 {@code spawnDelay}(기본 200)틱마다 둘레에 하나씩 소환한다(가까이에 같은 종류가 4마리 있으면 쉰다). */
    private void runSpawnerCarts() {
        for (McvEntity cart : entities.values()) {
            if (!cart.type().equals("minecraft:spawner_minecart") || !(cart.getField("spawns") instanceof String kind)) continue;
            double delay = cart.getField("spawnDelay") instanceof Number n ? Math.max(10, n.doubleValue()) : 200;
            if (tickCount - cart.lastSpawnTick < delay) continue;
            cart.lastSpawnTick = tickCount;
            String type;
            try {
                type = McvEntity.normalizeType(kind);
            } catch (IllegalArgumentException e) {
                continue;
            }
            int near = 0;
            for (McvEntity o : entities.values()) {
                if (o.type().equals(type) && Math.abs(o.x() - cart.x()) <= 6 && Math.abs(o.z() - cart.z()) <= 6 && Math.abs(o.y() - cart.y()) <= 4) near++;
            }
            if (near >= 4 || entities.size() >= MAX_ENTITIES) continue;
            for (int tries = 0; tries < 8; tries++) {                  // 둘레 2블록 안의, 바닥이 있고 비어 있는 칸
                int sx = (int) Math.floor(cart.x()) + simRandom.nextInt(5) - 2, sz = (int) Math.floor(cart.z()) + simRandom.nextInt(5) - 2;
                int sy = (int) Math.floor(cart.y() + 0.01);
                if (!inBounds(sx, sy, sz) || !getBlock(sx, sy, sz).isAir() || getBlock(sx, sy - 1, sz).isAir() || McvMinecart.isRail(getBlock(sx, sy - 1, sz))) continue;
                spawnEntity(sx + 0.5, sy, sz + 0.5, type);
                break;
            }
        }
    }

    /** 레일 위에서 맞닿은 수레들의 충돌, 그리고 달리는 수레가 앞을 막은 엔티티를 밀치는 것. */
    private void collideCarts() {
        List<McvEntity> carts = null;
        for (McvEntity e : entities.values()) {
            if (!McvMinecart.isCart(e) || e.cartState() == null || e.cartState().heading < 0) continue;
            if (carts == null) carts = new ArrayList<>();
            carts.add(e);
        }
        if (carts == null) return;
        for (McvEntity cart : carts) {                                  // 달리는 수레에 닿은 엔티티(물리를 켠 것)는 가는 쪽으로 밀려난다
            double speed = cart.railSpeed();
            if (speed < 0.02) continue;
            double[] dir = McvMinecart.direction(cart.cartState());
            for (McvEntity o : entities.values()) {
                if (McvMinecart.isCart(o) || !o.solidBody()) continue;
                if (Math.abs(o.x() - cart.x()) > 0.9 || Math.abs(o.z() - cart.z()) > 0.9 || Math.abs(o.y() - cart.y()) > 1) continue;
                o.addDrift(dir[0] * Math.max(speed, 0.1) * 0.8, dir[1] * Math.max(speed, 0.1) * 0.8);
            }
        }
        if (carts.size() < 2 || carts.size() > 256) return;
        carts.sort(java.util.Comparator.comparingInt(McvEntity::id));
        for (int i = 0; i < carts.size(); i++) for (int j = i + 1; j < carts.size(); j++) McvMinecart.collide(carts.get(i), carts.get(j));
    }

    /** 호퍼 수레: 둘레(1블록)에 떨어진 아이템을 줍고, 바로 위 보관함에서 하나를 꺼내 싣는다. */
    void cartCollect(McvEntity cart, int x, int y, int z) {
        for (McvEntity item : entities.values()) {
            if (!item.type().equals("minecraft:item") || !(item.getField("item") instanceof String id)) continue;
            if (Math.abs(item.x() - cart.x()) > 1 || Math.abs(item.z() - cart.z()) > 1 || Math.abs(item.y() - cart.y()) > 1) continue;
            int have = item.getField("count") instanceof Number n ? n.intValue() : 1, took = cart.addCargo(id, have);
            if (took <= 0) continue;
            if (took >= have) {
                entities.remove(item.id());
            } else {
                item.setField("count", have - took);
                item.queueNbtQuietly("{Item:{id:\"" + id + "\",count:" + (have - took) + "}}");
            }
            return;
        }
        for (int dy = 1; dy <= 2; dy++) {                               // 레일 위쪽의 보관함(레일 칸 바로 위, 또는 그 위)
            if (!inBounds(x, y + dy, z) || !containers.isContainer(x, y + dy, z)) continue;
            List<McvContainers.Stack> above = containers.get(x, y + dy, z);
            if (!above.isEmpty() && cart.addCargo(above.get(0).id(), 1) == 1) containers.takeOne(x, y + dy, z);
            return;
        }
    }

    /** 엔티티(상자 수레·호퍼 수레)의 짐칸에 아이템을 싣고 실린 개수를 돌려준다. */
    public int addEntityItem(int id, String item, int count) {
        if (count < 1 || count > 64 * 27) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_count"));
        return entity(id).addCargo(item, count);
    }

    /** 엔티티의 짐칸 내용물({아이템 id, 개수} 묶음들). */
    public List<Map.Entry<String, Integer>> entityItems(int id) {
        List<Map.Entry<String, Integer>> out = new ArrayList<>();
        for (McvContainers.Stack s : entity(id).cargo()) out.add(Map.entry(s.id(), s.count()));
        return out;
    }

    /** 팔을 휘두르게 한다(팔이 있는 몹과 철 골렘에서 보인다). */
    public void swingEntity(int id, boolean offHand) { entity(id).swing(offHand, tickCount); }

    /** 가까이(0.75블록) 떨어져 있는 같은 아이템을 한 묶음으로 합친다. */
    private void mergeItems() {
        List<McvEntity> items = null;
        for (McvEntity e : entities.values()) {
            if (!e.type().equals("minecraft:item") || !(e.getField("item") instanceof String)) continue;
            if (items == null) items = new ArrayList<>();
            items.add(e);
        }
        if (items == null || items.size() < 2 || items.size() > 256) return;
        items.sort(java.util.Comparator.comparingInt(McvEntity::id));
        for (int i = 0; i < items.size(); i++) {
            McvEntity a = items.get(i);
            if (!entities.containsKey(a.id())) continue;
            for (int j = i + 1; j < items.size(); j++) {
                McvEntity b = items.get(j);
                if (!entities.containsKey(b.id()) || !a.getField("item").equals(b.getField("item"))) continue;
                if (Math.abs(a.x() - b.x()) > 0.75 || Math.abs(a.y() - b.y()) > 0.75 || Math.abs(a.z() - b.z()) > 0.75) continue;
                int ca = a.getField("count") instanceof Number n ? n.intValue() : 1, cb = b.getField("count") instanceof Number n ? n.intValue() : 1;
                if (ca + cb > McvContainers.MAX_STACK) continue;
                a.setField("count", ca + cb);
                a.queueNbtQuietly("{Item:{id:\"" + a.getField("item") + "\",count:" + (ca + cb) + "}}");
                entities.remove(b.id());
            }
        }
    }

    /** 아이템을 떨어뜨린다: 아이템 엔티티가 생겨 바닥으로 떨어지고, 호퍼 위에 있으면 호퍼가 줍는다. */
    public McvEntity dropItem(double x, double y, double z, String item, int count) {
        String id = McvContainers.normalizeItem(item);
        if (count < 1 || count > McvContainers.MAX_STACK) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.count_out_of_range", McvContainers.MAX_STACK));
        McvEntity e = spawnEntity(x, y, z, "minecraft:item", "{Item:{id:\"" + id + "\",count:" + count + "}}");
        e.setField("item", id);
        e.setField("count", count);
        e.setField("physics", true);
        e.setField("pushable", false);
        return e;
    }

    /**
     * 같은 종류의 두 엔티티 사이에 새끼를 소환한다(4블록 안에 있어야 한다). 둘은 서로를 바라보고, 새끼는 {@code {Age:-24000}} 으로 태어난다.
     * 바닐라처럼 먹이를 주는 과정은 없다: 스크립트가 원하는 때에 부른다.
     */
    public McvEntity breedEntities(int a, int b) {
        McvEntity p = entity(a), q = entity(b);
        if (a == b) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.two_entities_required"));
        if (!p.type().equals(q.type())) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.same_type_required", p.type(), q.type()));
        double dist = Math.sqrt(Math.pow(p.x() - q.x(), 2) + Math.pow(p.y() - q.y(), 2) + Math.pow(p.z() - q.z(), 2));
        if (dist > 4) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.too_far"));
        p.lookAt(q.x(), q.y() + q.bodyHeight() * 0.85, q.z(), p.bodyHeight() * 0.85);
        q.lookAt(p.x(), p.y() + p.bodyHeight() * 0.85, p.z(), q.bodyHeight() * 0.85);
        return spawnEntity((p.x() + q.x()) / 2, Math.max(p.y(), q.y()), (p.z() + q.z()) / 2, p.type(), "{Age:-24000}");
    }

    // ---- AI(길찾기) ----

    /** 한 틱에 할 수 있는 길찾기 횟수(엔티티가 많아도 한 틱이 길어지지 않게). 넘으면 다음 틱에 다시 시도한다. */
    public static final int MAX_AI_SEARCHES_PER_TICK = 8;
    private int aiSearches;                                           // advance()(synchronized) 안에서만 만진다

    /** 이번 틱에 길찾기를 한 번 더 해도 되는지(되면 횟수를 센다). */
    boolean claimAiSearch() {
        if (aiSearches >= MAX_AI_SEARCHES_PER_TICK) return false;
        aiSearches++;
        return true;
    }

    /**
     * 엔티티가 (x,y,z) 칸까지 <b>길을 찾아</b> 걸어가게 한다(물리를 켠다). 초당 {@code blocksPerSecond} 블록. 길이 없으면 false 를 돌려주고 움직이지 않는다.
     */
    public boolean pathEntityTo(int id, double x, double y, double z, double blocksPerSecond) {
        if (!(blocksPerSecond > 0) || blocksPerSecond > 40) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.walk_speed_out_of_range"));
        McvEntity e = entity(id);
        return e.pathTo(this, x, y, z, blocksPerSecond / Math.max(1f, tickRate));
    }

    public void jumpEntity(int id) { entity(id).jump(); }

    private volatile McvCollisionShapes collisionShapes;

    /** 물리를 켠 엔티티가 쓰는 블록 충돌 모양(백엔드가 바닐라 모양을 넣는다). null 이면 공기가 아닌 블록은 꽉 찬 큐브. */
    public void setCollisionShapes(McvCollisionShapes shapes) { this.collisionShapes = shapes; }

    McvCollisionShapes collisionShapes() { return collisionShapes; }

    public void setEntityVelocity(int id, double dx, double dy, double dz) { entity(id).setVelocity(dx, dy, dz); }

    /** 엔티티의 머리가 그 지점을 바라보게 한다(눈높이는 충돌 상자 높이의 0.85배로 어림, 아직 크기를 모르면 1.5). */
    public void entityLookAt(int id, double x, double y, double z) {
        McvEntity e = entity(id);
        e.lookAt(x, y, z, e.bbHeight() > 0 ? e.bbHeight() * 0.85 : 1.5);
    }

    public void rotateEntity(int id, float yaw, float pitch) {
        entity(id).setRotation(yaw, pitch);
    }

    public void setEntityField(int id, String name, Object value) {
        McvEntity e = entity(id);
        if (java.util.Set.of("x", "y", "z", "yaw", "pitch", "type").contains(name)) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.field_reserved", name));
        }
        e.setField(name, value);
    }

    /**
     * 엔티티의 NBT 에 {@code snbt}(예: {@code {Invisible:1b,CustomName:"Hi"}})를 <b>병합</b>해 달라고 요청한다(/data merge 와 같다).
     * 실제 적용은 렌더 스레드가 진짜 엔티티에 한다(월드에 접속하지 않았다면 적용되지 않는다). 위치/회전은 setPosition/setRotation 이 매 프레임 이긴다.
     */
    public void mergeEntityNbt(int id, String snbt) {
        entity(id).queueNbt(checkNbt(snbt));
    }

    private static String checkNbt(String snbt) {
        if (snbt == null) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.nbt_string_required"));
        String t = snbt.trim();
        if (t.length() > McvEntity.MAX_NBT) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.nbt_too_long", McvEntity.MAX_NBT));
        if (!t.startsWith("{") || !t.endsWith("}")) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.nbt_format"));
        return t;
    }

    public Object getEntityField(int id, String name) {
        return entity(id).getField(name);
    }

    public void removeEntity(int id) {
        entity(id);
        entities.remove(id);
    }

    // ---- 보기 영역 / 틱 ----

    public void setViewArea(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        int[] a = {Math.min(minX, maxX), Math.min(minY, maxY), Math.min(minZ, maxZ),
                Math.max(minX, maxX), Math.max(minY, maxY), Math.max(minZ, maxZ)};
        this.viewArea = a;
        recordChange(CHANGE_ALL);
    }

    public void clearViewArea() {
        this.viewArea = null;
        recordChange(CHANGE_ALL);
    }

    /** 초당 틱 수. 0 이면 멈춤. */
    public void setTickRate(float ticksPerSecond) {
        if (!(ticksPerSecond >= 0f) || ticksPerSecond > MAX_TICK_RATE) {
            throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.tick_rate_out_of_range", (int) MAX_TICK_RATE));
        }
        this.tickRate = ticksPerSecond;
    }
}
