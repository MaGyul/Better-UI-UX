package dev.magyul.betteruiux.core.mcv;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * <b>마네킹</b>({@code minecraft:mannequin}, 플레이어 모양 엔티티)만의 조작. 스크립트에서는 마네킹으로 소환한 엔티티에만 이 함수들이 보인다.
 *
 * <ul>
 *   <li>엔티티 자체의 설정(스킨, 자세, 주 손, 숨길 옷 겹, 설명 글)은 바닐라 NBT 로 병합한다({@link McvEntity#queueNbt}).</li>
 *   <li>모델의 세부 동작(팔 자세, 앉기, 웅크리기, 걷기 주기, 팔 휘두르기, 머리 방향, 아이템 사용, 헤엄 정도)과 장비는
 *       {@link McvEntity#mannequinState()} 에 값으로 남기고, 백엔드가 그릴 때 플레이어 모델의 렌더 상태에 덮어쓴다.</li>
 * </ul>
 *
 * 바닐라 플레이어 모델은 "애니메이션 상태"(걷기 주기의 위상·세기, 팔 자세의 종류, 휘두르기 진행도 ...)에서 관절 각도를 계산한다.
 * 그 상태를 정할 수도 있고, {@code setLimb} 로 부위의 각도를 직접 정할 수도 있다(백엔드가 마네킹 렌더러의 모델을 바꿔 끼워 계산 뒤에 덮어쓴다).
 */
final class McvMannequin {
    static final String TYPE = "minecraft:mannequin";
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}"), ITEM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Set<String> POSES = Set.of("standing", "crouching", "swimming", "fall_flying", "sleeping");
    private static final Set<String> LAYERS = Set.of("cape", "jacket", "left_sleeve", "right_sleeve", "left_pants_leg", "right_pants_leg", "hat");
    private static final Set<String> SLOTS = Set.of("head", "chest", "legs", "feet", "mainhand", "offhand");
    private static final Set<String> ARM_POSES = Set.of("empty", "item", "block", "bow_and_arrow", "throw_trident", "crossbow_charge", "crossbow_hold",
            "spyglass", "toot_horn", "brush");

    private McvMannequin() { }

    static Object call(McvWorld w, McvEntity e, String op, List<?> a) {
        if (!TYPE.equals(e.type())) throw new IllegalArgumentException("마네킹(mannequin) 엔티티에서만 쓸 수 있습니다: " + e.type());
        Map<String, Object> s = e.mannequinState();
        switch (op) {
            case "setSkin" -> {                                         // 플레이어 이름의 스킨(클라이언트가 내려받는다: 오프라인이면 기본 스킨)
                String name = text(a, 0);
                if (!PLAYER_NAME.matcher(name).matches()) throw new IllegalArgumentException("플레이어 이름이 올바르지 않습니다: " + name);
                e.queueNbt("{profile:{name:\"" + name + "\"}}");
                s.put("skin", name);
            }
            case "setPose" -> {
                String pose = oneOf(text(a, 0), POSES, "자세");
                e.queueNbt("{pose:\"" + pose + "\"}");
                s.put("pose", pose);
            }
            case "setMainHand" -> {
                String hand = hand(a, 0);
                e.queueNbt("{main_hand:\"" + hand + "\"}");
                s.put("mainHand", hand);
            }
            case "setHiddenLayers" -> {
                List<String> layers = new ArrayList<>();
                if (!a.isEmpty() && a.get(0) instanceof List<?> list) {
                    for (Object o : list) layers.add(oneOf(String.valueOf(o), LAYERS, "옷 겹"));
                }
                StringBuilder sb = new StringBuilder("{hidden_layers:[");
                for (int i = 0; i < layers.size(); i++) sb.append(i == 0 ? "" : ",").append('"').append(layers.get(i)).append('"');
                e.queueNbt(sb.append("]}").toString());
                s.put("hiddenLayers", List.copyOf(layers));
            }
            case "setDescription" -> {
                Object v = a.isEmpty() ? null : a.get(0);
                if (v == null) {
                    e.queueNbt("{hide_description:1b}");
                    s.remove("description");
                } else {
                    String t = String.valueOf(v);
                    if (t.length() > 128) throw new IllegalArgumentException("설명이 너무 깁니다(128자)");
                    e.queueNbt("{hide_description:0b,description:\"" + t.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}");
                    s.put("description", t);
                }
            }
            case "setEquipment" -> {
                String slot = oneOf(text(a, 0), SLOTS, "장비 칸");
                Object v = a.size() > 1 ? a.get(1) : null;
                if (v == null) {
                    s.put("equip." + slot, "");
                } else {
                    String id = String.valueOf(v).trim();
                    if (!id.contains(":")) id = "minecraft:" + id;
                    if (id.length() > 128 || !ITEM.matcher(id).matches()) throw new IllegalArgumentException("아이템 id 가 올바르지 않습니다: " + v);
                    s.put("equip." + slot, id);
                }
                s.remove("equipGlint." + slot);
                s.remove("equipColor." + slot);
                if (v != null && a.size() > 2 && a.get(2) instanceof Map<?, ?> options) {    // {enchanted: true, color: 0xRRGGBB}
                    if (Boolean.TRUE.equals(options.get("enchanted"))) s.put("equipGlint." + slot, true);
                    if (options.get("color") instanceof Number color) s.put("equipColor." + slot, (double) (color.intValue() & 0xFFFFFF));
                }
            }
            case "setLimb" -> {                                         // 관절 각도(도): 앞뒤(pitch), 좌우 돌림(yaw), 옆으로 벌림(roll). 각도를 안 주면 그 부위를 푼다
                String part = limb(text(a, 0));
                if (a.size() < 2 || a.get(1) == null) {
                    s.remove("limb." + part);
                } else {
                    s.put("limb." + part, List.of(range(a.get(1), -360, 360), a.size() > 2 && a.get(2) != null ? range(a.get(2), -360, 360) : 0.0,
                            a.size() > 3 && a.get(3) != null ? range(a.get(3), -360, 360) : 0.0));
                }
            }
            case "clearLimbs" -> s.keySet().removeIf(k -> k.startsWith("limb."));
            case "setArmPose" -> {
                String hand = hand(a, 0);
                Object v = a.size() > 1 ? a.get(1) : null;
                if (v == null) s.remove("arm." + hand);
                else s.put("arm." + hand, oneOf(String.valueOf(v), ARM_POSES, "팔 자세"));
            }
            case "setSitting" -> flag(s, "sitting", a);
            case "setCrouching" -> flag(s, "crouching", a);
            case "setSwimAmount" -> number(s, "swim", a, 0, 0, 1);
            case "setUsingItem" -> number(s, "useTicks", a, 0, 0, 72000);
            case "setWalkCycle" -> {                                    // 걷기 주기를 고정한다: 위상(라디안 비슷한 값), 세기(0~1). 인자가 없으면 이동에 따른 자동으로
                if (a.isEmpty() || a.get(0) == null) {
                    s.remove("walkPhase");
                    s.remove("walkAmount");
                } else {
                    s.put("walkPhase", range(a.get(0), -1e6, 1e6));
                    s.put("walkAmount", a.size() > 1 && a.get(1) != null ? range(a.get(1), 0, 1) : 1.0);
                }
            }
            case "setHeadRotation" -> {                                 // 몸을 기준으로 한 머리 방향(도): 좌우 ±90, 위아래 ±90
                if (a.isEmpty() || a.get(0) == null) {
                    s.remove("headYaw");
                    s.remove("headPitch");
                } else {
                    s.put("headYaw", range(a.get(0), -90, 90));
                    s.put("headPitch", a.size() > 1 && a.get(1) != null ? range(a.get(1), -90, 90) : 0.0);
                }
            }
            case "swing" -> {                                           // 팔을 한 번 휘두른다(6틱)
                s.put("swingHand", a.isEmpty() || a.get(0) == null ? "main" : swingHand(a.get(0)));
                s.put("swingStart", (double) w.tickCount());
                s.remove("swingFixed");
            }
            case "setSwing" -> {                                        // 휘두르기를 진행도(0~1)로 고정한다. null 이면 푼다
                if (a.isEmpty() || a.get(0) == null) {
                    s.remove("swingFixed");
                } else {
                    s.put("swingFixed", range(a.get(0), 0, 1));
                    s.put("swingHand", a.size() > 1 && a.get(1) != null ? swingHand(a.get(1)) : "main");
                }
            }
            case "get" -> {
                return new LinkedHashMap<>(new java.util.TreeMap<>(s));
            }
            default -> throw new IllegalArgumentException("알 수 없는 마네킹 연산: " + op);
        }
        return null;
    }

    private static String text(List<?> a, int i) {
        if (a.size() <= i || !(a.get(i) instanceof String s)) throw new IllegalArgumentException("글자 인자가 필요합니다");
        return s.trim();
    }

    private static String oneOf(String v, Set<String> allowed, String what) {
        String k = v.trim().toLowerCase(java.util.Locale.ROOT);
        if (!allowed.contains(k)) throw new IllegalArgumentException(what + "은(는) " + new java.util.TreeSet<>(allowed) + " 중 하나입니다: " + v);
        return k;
    }

    private static final Map<String, String> LIMBS = Map.ofEntries(Map.entry("head", "head"), Map.entry("body", "body"),
            Map.entry("rightarm", "rightArm"), Map.entry("leftarm", "leftArm"), Map.entry("rightleg", "rightLeg"), Map.entry("leftleg", "leftLeg"),
            Map.entry("right_arm", "rightArm"), Map.entry("left_arm", "leftArm"), Map.entry("right_leg", "rightLeg"), Map.entry("left_leg", "leftLeg"));

    private static String limb(String v) {
        String part = LIMBS.get(v.trim().toLowerCase(java.util.Locale.ROOT));
        if (part == null) throw new IllegalArgumentException("부위는 head, body, rightArm, leftArm, rightLeg, leftLeg 중 하나입니다: " + v);
        return part;
    }

    private static String hand(List<?> a, int i) { return oneOf(text(a, i), Set.of("left", "right"), "손"); }

    private static String swingHand(Object v) { return oneOf(String.valueOf(v), Set.of("main", "off"), "휘두르는 손"); }

    private static double range(Object v, double min, double max) {
        if (!(v instanceof Number n) || Double.isNaN(n.doubleValue())) throw new IllegalArgumentException("숫자가 필요합니다");
        return Math.max(min, Math.min(max, n.doubleValue()));
    }

    private static void flag(Map<String, Object> s, String key, List<?> a) {
        if (a.isEmpty() || a.get(0) == null) s.remove(key);
        else s.put(key, Boolean.TRUE.equals(a.get(0)));
    }

    private static void number(Map<String, Object> s, String key, List<?> a, int i, double min, double max) {
        if (a.size() <= i || a.get(i) == null) s.remove(key);
        else s.put(key, range(a.get(i), min, max));
    }
}
