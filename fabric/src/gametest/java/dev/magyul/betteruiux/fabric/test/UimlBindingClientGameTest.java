package dev.magyul.betteruiux.fabric.test;

import static com.mojang.blaze3d.platform.InputConstants.KEY_END;
import static com.mojang.blaze3d.platform.InputConstants.KEY_RETURN;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.edit.EditorController;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * UIML 데이터 바인딩(docs/uiml-plan.md)을 실제 게임에서 확인한다: 내장 API 데모의 "데이터 바인딩" 페이지
 * ({@code better_uiux:api_demo/data})를 스크립트(GraalJS)를 켜고 열어 진짜 마우스·키보드로 조작한다.
 * <ul>
 *   <li>{@code data.uijs} 의 {@code document.data} → {@code <for>} 가 줄을 만든다(컴포넌트 {@code <demo-quest>}, 이름 있는 slot).</li>
 *   <li>체크박스(양방향 {@code {=q.done}}) → 목록 안의 값, {@code class.done}, {@code count} 필터 요약.</li>
 *   <li>입력 칸({@code {=draft}}) + Enter(onSubmit) → 줄 추가. 순서 뒤집기 → key 가 같은 줄은 같은 노드. 삭제 버튼의 {@code data-id}.</li>
 *   <li>{@code <if>} 축하 글자, 슬라이더 → {@code style.width}/{@code class.high}.</li>
 *   <li>에디터: {@code <if>} 가 펼친 요소를 고르면 속성 패널에 "반복" 안내가 보인다.</li>
 * </ul>
 * 스크린샷은 {@code screenshots/uiml-*}.
 */
@SuppressWarnings("UnstableApiUsage")
public class UimlBindingClientGameTest implements FabricClientGameTest {
    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        config(Map.of("scripting.enabled", "true"));
        int oldScale = ctx.computeOnClient(mc -> mc.options.guiScale().get());
        try {
            ctx.runOnClient(mc -> {                                   // 데모 페이지가 스크롤 없이 한 화면에 들어오게
                mc.options.guiScale().set(1);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            ctx.runOnClient(mc -> UiApi.reloadPacks());
            dataPage(ctx);
            editorShowsGeneratedElements(ctx);
        } finally {
            ctx.runOnClient(mc -> {
                mc.gui.setScreen(null);
                mc.options.guiScale().set(oldScale);
                mc.resizeGui();
            });
            config(Map.of("scripting.enabled", "false"));
        }
    }

    // ---- 데이터 바인딩 데모 페이지 ----

    private void dataPage(ClientGameTestContext ctx) {
        open(ctx, "better_uiux:api_demo/data");
        waitUntil(ctx, d -> d.queryAll(".quest").size() == 3, "data.uijs 의 onInit 이 document.data.quests 로 세 줄을 만들어야 한다");
        check(warnings(ctx).isEmpty(), "경고가 없어야 한다: " + warnings(ctx));
        check(ctx.computeOnClient(mc -> doc(mc).queryAll(".quest").get(0).hasClass("done")), "첫 줄(done=true)에 done 클래스");
        check(summary(ctx).contains("1 / 3"), "요약(count 필터): " + summary(ctx));
        ctx.takeScreenshot("uiml-1-initial");

        // 체크박스(양방향 {=q.done})
        click(ctx, d -> d.queryAll(".quest").get(1).query("checkbox"));
        waitUntil(ctx, d -> Boolean.TRUE.equals(d.data("quests.1.done")), "체크박스를 누르면 quests.1.done 이 true 가 되어야 한다");
        waitUntil(ctx, d -> d.queryAll(".quest").get(1).hasClass("done"), "둘째 줄에 done 클래스가 붙어야 한다");
        check(summary(ctx).contains("2 / 3"), "요약이 2 / 3 이어야 한다: " + summary(ctx));
        ctx.takeScreenshot("uiml-2-checked");

        // 입력 칸 {=draft} + Enter → addQuest
        click(ctx, d -> d.query("textfield"));
        ctx.waitTicks(2);
        ctx.getInput().typeChars("Find diamonds");
        waitUntil(ctx, d -> "Find diamonds".equals(d.data("draft")), "입력한 글자가 document.data.draft 로 쓰여야 한다");
        ctx.getInput().pressKey(KEY_RETURN);
        waitUntil(ctx, d -> d.queryAll(".quest").size() == 4, "Enter 로 줄이 하나 늘어야 한다");
        waitUntil(ctx, d -> "".equals(d.query("textfield").attr("value")), "추가한 뒤 입력 칸이 비어야 한다(스크립트가 draft 를 비움)");
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen u
                && u.document().resolveText(u.document().queryAll(".quest-name").get(3).attr("text")).equals("Find diamonds")), "새 줄의 이름");
        ctx.takeScreenshot("uiml-3-added");
        ctx.getInput().typeChars("x");                                  // 포커스가 남은 채 비워진 칸: 옛 글자가 되살아나지 않아야 한다
        waitUntil(ctx, d -> "x".equals(d.data("draft")), "비워진 입력 칸에 이어 친 글자만 남아야 한다");
        click(ctx, d -> d.query("textfield"));
        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE);
        waitUntil(ctx, d -> "".equals(d.data("draft")), "지우면 draft 가 빈 글자");

        // 순서 뒤집기: key(q.id) 가 같은 줄은 같은 노드
        UiNode third = ctx.computeOnClient(mc -> doc(mc).queryAll(".quest").get(2).node());
        click(ctx, d -> button(d, "demo.data.reverse"));
        waitUntil(ctx, d -> d.queryAll(".quest").get(0).node() != third && d.queryAll(".quest").get(1).node() == third,
                "뒤집으면 셋째 줄이 둘째 자리로 옮겨지고 같은 노드여야 한다");
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen u
                && u.document().resolveText(u.document().queryAll(".quest-name").get(0).attr("text")).equals("Find diamonds")), "새 줄이 맨 위로");
        ctx.takeScreenshot("uiml-4-reversed");

        // 맨 위 줄의 삭제 버튼: data-id="{q.id}" 를 스크립트가 그 줄의 값으로 읽는다
        click(ctx, d -> d.queryAll(".quest").get(0).query("button"));
        waitUntil(ctx, d -> d.queryAll(".quest").size() == 3, "삭제 버튼으로 한 줄이 지워져야 한다");
        check(ctx.computeOnClient(mc -> doc(mc).queryAll(".quest-name").stream()
                .noneMatch(l -> doc(mc).resolveText(l.attr("text")).equals("Find diamonds"))), "지운 것은 맨 위(새) 줄이어야 한다");

        // 모두 +20% 를 여러 번 → 전부 완료 → <if> 의 축하 글자
        for (int i = 0; i < 5; i++) {
            click(ctx, d -> button(d, "demo.data.progress"));
            ctx.waitTicks(2);
        }
        waitUntil(ctx, d -> d.query(".result") != null, "모두 끝내면 <if> 가 .result 를 보여야 한다");
        check(summary(ctx).contains("3 / 3"), "요약이 3 / 3: " + summary(ctx));
        ctx.takeScreenshot("uiml-5-all-done");

        // 슬라이더 {=goal} → 막대 style.width, class.high
        check(ctx.computeOnClient(mc -> String.valueOf(doc(mc).query(".goal-fill").attr("style")).contains("width: 50%")), "처음 막대는 50%");
        click(ctx, d -> d.query("slider"));
        ctx.waitTicks(2);
        ctx.getInput().pressKey(KEY_END);
        waitUntil(ctx, d -> Double.valueOf(100).equals(d.data("goal")), "End 키로 goal 이 100 이 되어야 한다");
        waitUntil(ctx, d -> d.query(".goal-fill").hasClass("high") && String.valueOf(d.query(".goal-fill").attr("style")).contains("width: 100%"),
                "막대가 100% 이고 high 클래스여야 한다");
        check(warnings(ctx).isEmpty(), "조작한 뒤에도 경고가 없어야 한다: " + warnings(ctx));
        ctx.waitTicks(10);                                               // 막대의 transition(0.15s/0.2s)이 끝난 모양을 찍는다
        ctx.takeScreenshot("uiml-6-slider");
    }

    // ---- 에디터 ----

    /** {@code <if>} 가 펼친 요소를 에디터에서 고르면 속성 패널에 "반복" 안내 행이 보인다(고치면 틀이 바뀐다). */
    private void editorShowsGeneratedElements(ClientGameTestContext ctx) {
        try {
            Path ui = base.resolve("ui");
            Files.createDirectories(ui);
            Files.writeString(ui.resolve("gt_uiml.uiml"),
                    "<screen><column id=\"c\" anchor=\"center\" width=\"200\"><if test=\"true\"><label id=\"gen\" text=\"generated\"/></if>"
                            + "<label id=\"plain\" text=\"plain\"/></column></screen>");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        config(Map.of("editor.enabled", "true"));                      // 앞의 테스트가 설정 파일을 바꿔 두었을 수 있다
        ctx.runOnClient(mc -> UiOpener.open("gt_uiml", base, true));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_uiml") && s.editor() != null);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            EditorController ed = ((UiScreen) mc.gui.screen()).editor();
            LayoutBox gen = ed.document().findById("gen");
            if (gen == null) throw new AssertionError("<if> 가 펼친 #gen 이 에디터 문서에 있어야 한다");
            if (!gen.node.generated()) throw new AssertionError("#gen 은 펼친 요소로 표시되어야 한다");
            ed.select(gen.node.sourceIndex());
        });
        ctx.waitTicks(2);
        String label = I18n.tr("better_uiux.editor.prop.generated");
        check(panelHas(ctx, label), "속성 패널에 '" + label + "' 행이 보여야 한다");
        ctx.takeScreenshot("uiml-7-editor-generated");
        ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().select(ed(mc).document().findById("plain").node.sourceIndex()));
        ctx.waitTicks(2);
        check(!panelHas(ctx, label), "보통 요소에는 '" + label + "' 행이 없어야 한다");
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(2);
    }

    private static EditorController ed(Minecraft mc) { return ((UiScreen) mc.gui.screen()).editor(); }

    private static boolean panelHas(ClientGameTestContext ctx, String text) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            ed(mc).paint(l);
            return l.commands().stream().anyMatch(c -> c instanceof DrawCommand.DrawText d && d.text().startsWith(text));
        });
    }

    // ---- 도우미 ----

    private static UiDocument doc(Minecraft mc) { return mc.gui.screen() instanceof UiScreen s ? s.document() : null; }

    private static UiElement button(UiDocument d, String key) {
        String want = d.resolveText("{t:" + key + "}");
        for (UiElement b : d.queryAll("button")) if (want.equals(d.resolveText(b.attr("text")))) return b;
        throw new AssertionError("버튼 없음: " + want);
    }

    private static String summary(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            UiDocument d = doc(mc);
            String want = d.resolveText("{t:demo.data.summary}");
            return want;
        });
    }

    private static List<String> warnings(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> doc(mc) == null ? List.<String>of() : new ArrayList<>(doc(mc).warnings()));
    }

    /** 요소의 가운데를 진짜 마우스로 누른다(GUI 좌표 × GUI 배율 = 창 좌표). */
    private static void click(ClientGameTestContext ctx, Function<UiDocument, UiElement> pick) {
        double[] at = ctx.computeOnClient(mc -> {
            UiElement e = pick.apply(doc(mc));
            if (e == null) throw new AssertionError("누를 요소가 없다");
            double gs = mc.getWindow().getGuiScale();
            return new double[] {(e.x() + e.width() / 2.0) * gs, (e.y() + e.height() / 2.0) * gs};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }

    private static void waitUntil(ClientGameTestContext ctx, Predicate<UiDocument> p, String message) {
        for (int t = 0; t < 100; t++) {
            if (ctx.computeOnClient(mc -> {
                UiDocument d = doc(mc);
                try {
                    return d != null && p.test(d);
                } catch (RuntimeException e) {
                    return false;                                      // 아직 줄이 없는 등
                }
            })) return;
            ctx.waitTick();
        }
        throw new AssertionError(message + " (경고: " + warnings(ctx) + ")");
    }

    /** 문서를 열고 스크립트의 onInit 이 "스크립트 꺼짐" 안내를 숨길 때까지 기다린다. */
    private static void open(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiApi.open(id));
        waitUntil(ctx, d -> {
            UiElement n = d.query("#noscript");
            return n != null && String.valueOf(n.attr("style")).contains("display") && !d.scriptBusy();
        }, id + " 이 열리고 스크립트가 돌아야 한다");
        ctx.waitTicks(3);
    }

    private void config(Map<String, String> changes) {
        try {
            UiConfig.update(base.resolve("config.toml"), changes);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
