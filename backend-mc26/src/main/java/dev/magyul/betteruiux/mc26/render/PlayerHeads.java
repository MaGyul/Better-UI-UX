package dev.magyul.betteruiux.mc26.render;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * 이미지 주소 {@code head:self} / {@code head:<이름>} / {@code head:self:nohat}: 플레이어의 얼굴(모자 층 포함)을 그린다.
 * 게임의 채팅이 쓰는 객체 글자({@code Component.object(new PlayerSprite(...))}, /fetchprofile 의 머리)로 그리므로 글자색의 알파가 그대로 먹어
 * 아이템 머리(반투명으로 그릴 수 없다)와 달리 페이드인·아웃이 된다. 스킨은 게임이 비동기로 받아 오고, 받기 전에는 기본 스킨이다.
 */
public final class PlayerHeads {
    private PlayerHeads() {}

    /** 얼굴 글자 한 칸의 크기(px). 상자 크기에 맞춰 키운다. */
    static final int GLYPH = 8;
    /** 객체 글자는 글줄 기준선 때문에 한 칸 위에 그려진다: 상자 가운데에 오게 한 칸 내린다(GameTest 스크린샷으로 맞춤). */
    private static final int GLYPH_DROP = 1;

    private static final Map<String, Component> CACHE = new ConcurrentHashMap<>();

    public static boolean handles(String src) { return src != null && src.startsWith("head:"); }

    /** 원래 크기(이미지 상자 크기를 안 줬을 때). */
    public static int[] size() { return new int[] {GLYPH, GLYPH}; }

    /** 상자 (x, y, w, h) 에 얼굴을 그린다. 색은 틴트·불투명도(알파)로 쓴다. */
    static void draw(GuiGraphicsExtractor g, Font font, String src, int x, int y, int w, int h, int argb) {
        Component face = component(src);
        if (face == null || w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        float s = Math.min(w, h) / (float) GLYPH;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x + (w - GLYPH * s) / 2f, y + (h - GLYPH * s) / 2f);
        pose.scale(s, s);
        try {
            g.text(font, face, 0, GLYPH_DROP, argb, false);
        } finally {
            pose.popMatrix();
        }
    }

    private static Component component(String src) {
        String spec = src.substring("head:".length()).trim();
        boolean hat = true;
        if (spec.endsWith(":nohat")) {
            hat = false;
            spec = spec.substring(0, spec.length() - ":nohat".length());
        }
        boolean self = spec.isEmpty() || spec.equalsIgnoreCase("self");
        Minecraft mc = Minecraft.getInstance();
        if (self) {
            // 자기 얼굴은 플레이어 객체의 프로필(스킨 속성 포함)로: 월드 밖이면 계정 이름으로 찾는다
            if (mc.player != null) return Component.object(new PlayerSprite(ResolvableProfile.createResolved(mc.player.getGameProfile()), hat));
            spec = mc.getUser().getName();
        }
        if (!spec.matches("[A-Za-z0-9_]{1,16}")) return null;          // 마인크래프트 이름만(글자 주소를 함부로 프로필 조회로 보내지 않는다)
        String key = spec.toLowerCase(java.util.Locale.ROOT) + (hat ? "" : ":nohat");
        boolean withHat = hat;
        String name = spec;
        return CACHE.computeIfAbsent(key, k -> Component.object(new PlayerSprite(ResolvableProfile.createUnresolved(name), withHat)));
    }
}
