package dev.magyul.betteruiux.core.anim;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.style.Selector;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code transition} / {@code animation} 값의 문법 검사(경고용). 문제가 없으면 null, 있으면 사람이 읽을 사유. */
public final class AnimSyntax {
    private AnimSyntax() {}

    private static final Set<String> DIRECTIONS = Set.of("normal", "reverse", "alternate", "alternate-reverse");
    private static final Set<String> FILLS = Set.of("none", "forwards", "backwards", "both");
    private static final Set<String> STATES = Set.of("running", "paused");

    /** {@code transition: 속성 지속시간 [이징] [지연], ...}. */
    public static String checkTransition(String value) {
        String low = value.trim().toLowerCase(Locale.ROOT);
        if (low.equals("none")) return null;
        for (String part : Selector.splitList(low)) {
            int times = 0, easings = 0;
            String prop = null;
            for (String tok : Timing.tokens(part.trim())) {
                if (Timing.isTime(tok)) times++;
                else if (Easing.isEasingToken(tok)) easings++;
                else if (prop == null) prop = tok;
                else return I18n.tr("better_uiux.anim.transition_unknown_value", tok);
            }
            if (times == 0) return I18n.tr("better_uiux.anim.transition_no_duration");
            if (times > 2) return I18n.tr("better_uiux.anim.too_many_times");
            if (easings > 1) return I18n.tr("better_uiux.anim.one_easing");
            // 사용자 정의 속성(--이름)은 전환할 수 있다: @property 로 등록하면 보간하고, 아니면 중간에서 바뀐다(F10c, TransitionSpec)
            if (prop != null && !prop.equals("all") && !prop.startsWith("--") && !Interpolator.ANIMATABLE.contains(prop) && !Interpolator.LAYOUT.contains(prop)) {
                return I18n.tr("better_uiux.anim.not_transitionable", prop);
            }
        }
        return null;
    }

    /** {@code animation: 이름 지속시간 [이징] [지연] [반복] [방향] [채움] [상태], ...}. */
    public static String checkAnimation(String value) {
        String low = value.trim().toLowerCase(Locale.ROOT);
        if (low.equals("none")) return null;
        for (String part : Selector.splitList(low)) {
            int times = 0, easings = 0;
            String name = null;
            for (String tok : Timing.tokens(part.trim())) {
                if (Timing.isTime(tok)) times++;
                else if (Easing.isEasingToken(tok)) easings++;
                else if (tok.equals("infinite") || Timing.isNumber(tok) || DIRECTIONS.contains(tok) || FILLS.contains(tok) || STATES.contains(tok)) continue;
                else if (name == null) name = tok;
                else return I18n.tr("better_uiux.anim.animation_unknown_value", tok);
            }
            if (name == null) return I18n.tr("better_uiux.anim.no_keyframes_name");
            if (times == 0) return I18n.tr("better_uiux.anim.animation_no_duration");
            if (times > 2) return I18n.tr("better_uiux.anim.too_many_times");
            if (easings > 1) return I18n.tr("better_uiux.anim.one_easing");
        }
        return null;
    }
}
