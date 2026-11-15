package dev.magyul.betteruiux.core.mcv;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 블록 <b>보관함</b>(상자·통·셜커 상자·호퍼·드로퍼·디스펜서·화로 ...)에 든 아이템의 데이터 모델. 화면에는 보이지 않고,
 * 비교기가 읽는 세기와 호퍼·드로퍼가 옮기는 대상이 된다. 아이템은 (id, 개수) 묶음이고 한 칸에 64개까지다.
 * 칸마다의 목록은 바뀔 때 통째로 새 목록으로 교체한다(다른 스레드가 읽는 중에도 안전하다).
 */
final class McvContainers {
    static final int MAX_STACK = 64;
    private static final Pattern ITEM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /** 아이템 묶음. */
    public record Stack(String id, int count) { }

    private final McvWorld world;
    private final Map<Long, List<Stack>> items = new ConcurrentHashMap<>();

    McvContainers(McvWorld world) { this.world = world; }

    /** 이 블록의 보관 칸 수(보관함이 아니면 0). */
    static int slots(McvBlock b) {
        if (b.isAir()) return 0;
        String n = b.id().substring(b.id().indexOf(':') + 1);
        if (n.equals("chest") || n.equals("trapped_chest") || n.equals("barrel") || n.endsWith("shulker_box")) return 27;
        if (n.equals("hopper") || n.equals("brewing_stand")) return 5;
        if (n.equals("dropper") || n.equals("dispenser")) return 9;
        if (n.equals("furnace") || n.equals("blast_furnace") || n.equals("smoker")) return 3;
        return 0;
    }

    static String normalizeItem(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 128) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.item_id_missing_or_too_long"));
        String id = raw.trim();
        if (!id.contains(":")) id = "minecraft:" + id;
        if (!ITEM.matcher(id).matches()) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_item_id", raw));
        return id;
    }

    private int slotsAt(int x, int y, int z) {
        int s = slots(world.getBlock(x, y, z));
        if (s == 0) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.not_a_container", x, y, z));
        return s;
    }

    boolean isContainer(int x, int y, int z) { return slots(world.getBlock(x, y, z)) > 0; }

    List<Stack> get(int x, int y, int z) {
        List<Stack> l = items.get(McvWorld.key(x, y, z));
        return l == null ? List.of() : l;
    }

    /** 내용물을 통째로 바꾼다. 칸 수를 넘거나 개수가 1~64 를 벗어나면 거부한다. */
    void set(int x, int y, int z, List<Stack> stacks) {
        int slots = slotsAt(x, y, z);
        if (stacks.size() > slots) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.not_enough_slots", slots));
        List<Stack> out = new ArrayList<>();
        for (Stack s : stacks) {
            if (s.count() < 1 || s.count() > MAX_STACK) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.count_out_of_range", MAX_STACK));
            out.add(new Stack(normalizeItem(s.id()), s.count()));
        }
        store(x, y, z, out);
    }

    private void store(int x, int y, int z, List<Stack> next) {
        long k = McvWorld.key(x, y, z);
        if (next.isEmpty()) items.remove(k);
        else items.put(k, List.copyOf(next));
        world.containerChanged(x, y, z);
    }

    /** 아이템을 넣는다(같은 아이템 묶음에 먼저 채우고 남으면 빈 칸에). 실제로 들어간 개수를 돌려준다. */
    int add(int x, int y, int z, String rawId, int count) {
        int slots = slotsAt(x, y, z);
        if (count < 1 || count > 64 * 27) throw new IllegalArgumentException(I18n.tr("better_uiux.mcv.invalid_count"));
        String id = normalizeItem(rawId);
        List<Stack> next = new ArrayList<>(get(x, y, z));
        int left = count;
        for (int i = 0; i < next.size() && left > 0; i++) {
            Stack s = next.get(i);
            if (!s.id().equals(id) || s.count() >= MAX_STACK) continue;
            int put = Math.min(left, MAX_STACK - s.count());
            next.set(i, new Stack(id, s.count() + put));
            left -= put;
        }
        while (left > 0 && next.size() < slots) {
            int put = Math.min(left, MAX_STACK);
            next.add(new Stack(id, put));
            left -= put;
        }
        if (left != count) store(x, y, z, next);
        return count - left;
    }

    /** 묶음 목록에 아이템을 넣는다(같은 아이템 묶음에 먼저, 남으면 빈 칸에). 들어간 개수를 돌려준다. 수레의 짐칸도 이 규칙을 쓴다. */
    static int addTo(List<Stack> list, int slots, String id, int count) {
        int left = count;
        for (int i = 0; i < list.size() && left > 0; i++) {
            Stack s = list.get(i);
            if (!s.id().equals(id) || s.count() >= MAX_STACK) continue;
            int put = Math.min(left, MAX_STACK - s.count());
            list.set(i, new Stack(id, s.count() + put));
            left -= put;
        }
        while (left > 0 && list.size() < slots) {
            int put = Math.min(left, MAX_STACK);
            list.add(new Stack(id, put));
            left -= put;
        }
        return count - left;
    }

    /** 첫 묶음에서 하나를 꺼낸다(비어 있으면 null). */
    String takeOne(int x, int y, int z) {
        List<Stack> cur = get(x, y, z);
        if (cur.isEmpty()) return null;
        List<Stack> next = new ArrayList<>(cur);
        Stack s = next.get(0);
        if (s.count() > 1) next.set(0, new Stack(s.id(), s.count() - 1));
        else next.remove(0);
        store(x, y, z, next);
        return s.id();
    }

    /** 비교기가 읽는 세기(바닐라 식: 비어 있으면 0, 아니면 1 + 채워진 비율 × 14). 보관함이 아니면 -1. */
    int signal(int x, int y, int z) {
        int slots = slots(world.getBlock(x, y, z));
        if (slots == 0) return -1;
        List<Stack> cur = get(x, y, z);
        if (cur.isEmpty()) return 0;
        double filled = 0;
        for (Stack s : cur) filled += s.count() / (double) MAX_STACK;
        return (int) Math.floor(1 + filled / slots * 14);
    }

    /** 블록이 바뀌었다: 더는 보관함이 아니면 내용물을 버린다. */
    void blockChanged(int x, int y, int z) {
        long k = McvWorld.key(x, y, z);
        if (items.containsKey(k) && slots(world.getBlock(x, y, z)) == 0) items.remove(k);
    }
}
