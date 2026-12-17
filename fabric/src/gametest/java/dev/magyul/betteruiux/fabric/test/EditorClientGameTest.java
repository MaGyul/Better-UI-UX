package dev.magyul.betteruiux.fabric.test;

import dev.magyul.betteruiux.api.DrawCommand;
import dev.magyul.betteruiux.api.DrawList;
import dev.magyul.betteruiux.core.edit.EditorController;
import dev.magyul.betteruiux.mc26.UiOpener;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 실제 게임 창/월드/입력(마우스·키보드)으로 인게임 에디터의 새 기능을 확인한다.
 * 실행: {@code ./gradlew :fabric:runClientGameTest} — 스크린샷은 {@code fabric/build/run/clientGameTest/screenshots}.
 */
@SuppressWarnings("UnstableApiUsage")
public class EditorClientGameTest implements FabricClientGameTest {
    // 26.x 는 SDL 키 번호(GLFW 와 다르다): 상수를 그대로 쓴다.
    private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE,
            KEY_Z = com.mojang.blaze3d.platform.InputConstants.KEY_Z,
            KEY_Y = com.mojang.blaze3d.platform.InputConstants.KEY_Y,
            KEY_S = com.mojang.blaze3d.platform.InputConstants.KEY_S,
            KEY_E = com.mojang.blaze3d.platform.InputConstants.KEY_E;

    private Path base;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        base = FabricLoader.getInstance().getConfigDir().resolve("better-uiux");
        writeFixtures();
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            ctx.runOnClient(mc -> {                                     // 속성 패널이 길어서 GUI 배율을 1 로: 한 화면에 모든 행이 들어온다
                mc.options.guiScale().set(1);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            externalStylesheet(ctx);
            keyframes(ctx);
            fileMenuSwitchesScreens(ctx);
            sizePreview(ctx);
            blankEditorAndLazyNewFile(ctx);
            autosaveRecovery(ctx);
            autosavePerScreen(ctx);
            externalEditor(ctx);
            scriptTypes(ctx);
            codeEditor(ctx);
            editorBridge(ctx);
            bridgeOffRefusesCommand(ctx);
            bridgeFollowsConfigChanges(ctx);
            linkTimeoutReturnsToThePreviousScreen(ctx);
        }
    }

    // ---- 시나리오 ----

    /** 외부 .uicss 규칙을 패널에서 고치면 파일이 바뀌고, Ctrl+Z / Ctrl+Y 로 파일이 되돌아간다. */
    private void externalStylesheet(ClientGameTestContext ctx) {
        openEditor(ctx, "gt_ext");
        selectById(ctx, "box");
        ctx.waitTicks(2);
        ctx.takeScreenshot("1-external-style-panel");
        check(find(ctx, "- 스타일시트: gt_ext.uicss") != null, "외부 스타일시트 구역이 보여야 한다");

        int[] value = find(ctx, "8");                                   // padding 의 값 칸
        check(value != null, "padding 값(8) 칸을 찾지 못했다");
        click(ctx, value[0] + 1, value[1] + 1);
        ctx.takeScreenshot("1b-after-value-click");
        String dbg = ctx.computeOnClient(mc -> {
            var ed = ((UiScreen) mc.gui.screen()).editor();
            return "click=(" + (value[0] + 1) + "," + (value[1] + 1) + ") editing=" + ed.isEditingField() + " status='" + ed.status() + "' sel=" + ed.selectedIndex()
                    + " cursor=" + mc.mouseHandler.xpos() + "," + mc.mouseHandler.ypos() + " scale=" + mc.getWindow().getGuiScale() + " win=" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight();
        });
        check(editor(ctx, ed -> ed.isEditingField()), "값 칸을 누르면 편집 상태가 된다: " + dbg);
        ctx.getInput().typeChars("16");
        ctx.getInput().pressKey(KEY_ENTER);
        ctx.waitTicks(2);
        ctx.takeScreenshot("2-external-style-edited");
        check(read("ui/gt_ext.uicss").contains(".card { padding: 16;"), "파일에 16 이 저장돼야 한다: " + read("ui/gt_ext.uicss"));
        check(!editor(ctx, EditorController::isDirty), "외부 파일 편집은 문서를 더럽히지 않는다");

        ctrl(ctx, KEY_Z);
        String st = ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().status());
        check(read("ui/gt_ext.uicss").contains(".card { padding: 8;"), "Ctrl+Z 로 파일이 8 로 돌아와야 한다: " + read("ui/gt_ext.uicss") + " / status='" + st + "'");
        ctrl(ctx, KEY_Y);
        check(read("ui/gt_ext.uicss").contains(".card { padding: 16;"), "Ctrl+Y 로 다시 16 이어야 한다");
        ctrl(ctx, KEY_Z);                                                  // 다음 시나리오를 위해 원래대로
        ctx.takeScreenshot("3-external-style-undone");
    }

    /** 요소가 쓰는 @keyframes 가 패널에 나오고, 지점의 값을 고치면 문서에 반영되며 Ctrl+Z 로 되돌아간다. */
    private void keyframes(ClientGameTestContext ctx) {
        openEditor(ctx, "gt_kf");
        selectById(ctx, "box");
        ctx.waitTicks(2);
        ctx.takeScreenshot("3b-keyframes-panel");
        check(find(ctx, "- 키프레임: pulse") != null, "키프레임 구역이 보여야 한다");
        int[] value = find(ctx, "1");                                   // 마지막 지점(to) 의 opacity 값
        check(value != null, "to 지점의 opacity 값을 찾지 못했다");
        click(ctx, value[0] + 1, value[1] + 1);
        check(editor(ctx, ed -> ed.isEditingField()), "값 칸을 누르면 편집 상태가 된다");
        ctx.getInput().typeChars("0.5");
        ctx.getInput().pressKey(KEY_ENTER);
        ctx.waitTicks(2);
        ctx.takeScreenshot("3c-keyframes-edited");
        check(editor(ctx, ed -> ed.text().contains("to { opacity: 0.5; }")), "지점 값이 문서에 반영돼야 한다");
        ctrl(ctx, KEY_Z);
        check(editor(ctx, ed -> ed.text().contains("to { opacity: 1; }")), "Ctrl+Z 로 되돌아가야 한다");
    }

    /** File 메뉴에서 다른 화면을 열 수 있다. */
    private void fileMenuSwitchesScreens(ClientGameTestContext ctx) {
        openEditor(ctx, "gt_ext");
        int[] file = find(ctx, "File");
        check(file != null, "툴바의 File 버튼이 보여야 한다");
        click(ctx, file[0] + 2, file[1] + 2);
        ctx.waitTicks(2);
        ctx.takeScreenshot("4-file-menu");
        int[] item = find(ctx, "열기: gt_other");
        check(item != null, "File 메뉴에 '열기: gt_other' 가 있어야 한다");
        click(ctx, item[0] + 2, item[1] + 2);
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_other") && s.editor() != null);
        ctx.takeScreenshot("5-switched-to-other");
    }

    /** 보기 > 크기 미리보기: 480x270 으로 배치하고 크기 라벨이 그려진다. */
    private void sizePreview(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().setPreviewSize(480, 270));
        ctx.waitTicks(2);
        ctx.takeScreenshot("6-size-preview-480x270");
        check(find(ctx, "480x270") != null, "미리보기 크기 라벨이 보여야 한다");
        ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().setPreviewSize(0, 0));
    }

    /**
     * /uiux editor: 열린 화면 없는 빈 에디터가 뜨고 화면 목록이 보인다. 거기서 새 화면을 만들어도 저장하기 전에는 파일이 없고,
     * 변경 없이 닫으면 아무 파일도 남지 않는다. 고친 뒤 Ctrl+S 를 하면 그때 파일이 생긴다.
     */
    private void blankEditorAndLazyNewFile(ClientGameTestContext ctx) {
        Path newFile = base.resolve("ui/new_1.uiml");
        check(!Files.exists(newFile), "시작할 때 new_1.uiml 이 없어야 한다");

        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.editor());
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen sc && sc.uiId().isEmpty() && sc.editor() != null);
        ctx.waitTicks(3);
        ctx.takeScreenshot("6b-blank-editor");
        check(find(ctx, "편집할 화면 선택") != null, "빈 에디터의 안내가 보여야 한다");
        check(find(ctx, "열기: gt_ext") != null && find(ctx, "열기: gt_kf") != null, "화면 목록이 보여야 한다");
        check(find(ctx, "Save") == null, "빈 에디터에는 Save 가 없다");

        // 1) 새 화면을 만들어도 변경이 없으면 파일이 생기지 않는다
        int[] fresh = find(ctx, "새 화면: 빈 화면");
        click(ctx, fresh[0] + 2, fresh[1] + 2);
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen sc && sc.uiId().equals("new_1") && sc.editor() != null);
        ctx.waitTicks(3);
        ctx.takeScreenshot("6c-new-unsaved");
        check(!Files.exists(newFile), "새 화면은 저장하기 전에는 파일이 없어야 한다");
        check(find(ctx, "new_1.uiml (새 파일 - 저장 안 됨)") != null, "제목에 저장 전 표시가 있어야 한다");
        check(!editor(ctx, EditorController::isDirty), "고치지 않았으면 변경 없음");
        ctx.getInput().pressKey(KEY_ESCAPE);                                   // 변경 없이 닫기: 묻지 않고 닫힌다
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
        check(!Files.exists(newFile), "변경 없이 닫으면 아무 파일도 남지 않아야 한다");

        // 2) 새로 만들어 고친 뒤 Ctrl+S 를 하면 그때 파일이 생긴다
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.editor());
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen sc && sc.uiId().isEmpty() && sc.editor() != null);
        ctx.waitTicks(3);
        int[] dialog = find(ctx, "새 화면: 대화 상자");
        click(ctx, dialog[0] + 2, dialog[1] + 2);
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen sc && sc.uiId().equals("new_1") && sc.editor() != null);
        ctx.waitTicks(3);
        check(!Files.exists(newFile), "아직 저장 전이다");
        ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().add("label"));
        check(editor(ctx, EditorController::isDirty), "요소를 더하면 변경이 생긴다");
        check(!Files.exists(newFile), "고쳤어도 저장 전에는 파일이 없다");
        ctrl(ctx, KEY_S);
        ctx.waitTicks(3);
        ctx.takeScreenshot("6d-new-saved");
        check(Files.exists(newFile), "Ctrl+S 를 하면 파일이 생겨야 한다");
        check(read("ui/new_1.uiml").contains("<label"), "저장된 파일에 추가한 요소가 있어야 한다: " + read("ui/new_1.uiml"));
        check(find(ctx, "new_1.uiml (새 파일 - 저장 안 됨)") == null && find(ctx, "new_1.uiml") != null, "저장 뒤에는 저장 전 표시가 사라진다");
        for (int i = 0; i < 3 && ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen); i++) {   // 선택이 있으면 첫 Esc 는 선택만 푼다
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitTicks(3);
        }
        check(!ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen), "저장한 뒤에는 묻지 않고 닫혀야 한다");
        try {
            Files.deleteIfExists(newFile);                                    // 다음 시나리오에 영향이 없게
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** 저장 안 하고 끝난 편집이 남아 있으면 열 때 복구 대화상자가 뜨고, Enter 로 복구된다. */
    private void autosaveRecovery(ClientGameTestContext ctx) {
        openEditor(ctx, "gt_auto");
        ctx.waitTicks(2);
        ctx.takeScreenshot("7-autosave-dialog");
        check(find(ctx, "복구") != null && find(ctx, "버리기") != null, "복구 대화상자의 버튼이 보여야 한다");
        ctx.getInput().pressKey(KEY_ENTER);
        ctx.waitTicks(2);
        check(editor(ctx, ed -> ed.text().contains("recovered")), "Enter 로 자동 저장본이 복구돼야 한다");
        check(editor(ctx, EditorController::isDirty), "복구하면 저장 전 상태(더러움)여야 한다");
        ctx.takeScreenshot("8-autosave-recovered");
        ctx.getInput().pressKey(KEY_ESCAPE);                              // 저장 안 한 채 닫기 요청 → 확인 대화상자
        ctx.waitTicks(2);
        ctx.takeScreenshot("9-exit-confirm");
    }

    /**
     * 화면마다 임시 저장 파일이 따로다(code-issues 8.6-5). 예전 이름은 {@code packs:p/sub/x} 와 {@code packs:p/sub_x} 가 한 파일이라,
     * 둘째 화면을 열면 첫 화면의 글을 복구하라고 물었다.
     */
    private void autosavePerScreen(ClientGameTestContext ctx) {
        String a = "packs:gt_autoname/sub/x", b = "packs:gt_autoname/sub_x";
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.reloadPacks());
        openEditor(ctx, a);
        check(find(ctx, "복구") == null, "남은 임시 저장본이 없어야 한다");
        long[] now = {0};
        ctx.runOnClient(mc -> {
            EditorController ed = ((UiScreen) mc.gui.screen()).editor();
            ed.setClockForTests(() -> now[0]);
            ed.add("label");
            now[0] = 10_000_000_000L;                                     // 자동 저장 간격(5초)을 넘긴다
        });
        ctx.waitTicks(3);
        Path autoA = base.resolve("autosave").resolve(dev.magyul.betteruiux.core.edit.EditorHost.autosaveName(a));
        check(Files.exists(autoA), "첫 화면의 임시 저장본이 생겨야 한다: " + autoA);

        openEditor(ctx, b);                                               // 저장하지 않은 채 다른 화면으로(임시 저장본은 남는다)
        ctx.takeScreenshot("9b-autosave-other-screen");
        check(find(ctx, "복구") == null, "다른 화면을 열 때 첫 화면의 임시 저장본을 복구하라고 묻지 않아야 한다");
        check(editor(ctx, ed -> ed.text().contains("second") && !ed.isDirty()), "둘째 화면은 자기 글 그대로여야 한다");
        check(Files.exists(autoA), "첫 화면의 임시 저장본은 그대로 남아야 한다");

        openEditor(ctx, a);                                               // 첫 화면은 자기 임시 저장본을 묻는다
        int[] discard = find(ctx, "버리기");
        check(find(ctx, "복구") != null && discard != null, "첫 화면을 다시 열면 복구 대화상자가 떠야 한다");
        click(ctx, discard[0] + 2, discard[1] + 2);
        ctx.waitTicks(2);
        check(!Files.exists(autoA), "버리면 임시 저장본이 지워져야 한다");
        check(editor(ctx, ed -> ed.text().contains("first")), "버리면 저장된 글 그대로다");

        // 예전 이름의 파일은 읽지 않는다: GtAutoCase 가 남긴 GtAutoCase.uiml 을 대소문자를 가리지 않는 파일 시스템에서 gtautocase 의 것으로 읽지 않게
        Path oldCase = base.resolve("autosave/GtAutoCase.uiml");
        openEditor(ctx, "gtautocase");
        ctx.takeScreenshot("9c-autosave-old-other-case");
        check(find(ctx, "복구") == null, "대소문자만 다른 id 가 예전 이름으로 남긴 임시 저장본을 복구하라고 묻지 않아야 한다");
        check(editor(ctx, ed -> ed.text().contains("own case") && !ed.isDirty()), "자기 글 그대로여야 한다");
        check(Files.exists(oldCase), "예전 파일은 건드리지 않는다");

        // 실행 폴더에 시험 팩을 남기지 않는다(code-issues 8.13-6: 브리지 팩 목록에 보였다)
        Path pack = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/gt_autoname");
        try (var files = Files.walk(pack)) {
            for (Path p : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (java.io.IOException e) {
            throw new AssertionError("시험 팩을 지우지 못함: " + e);
        }
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.reloadPacks());
    }

    /**
     * 외부 편집기: Ctrl+E(문서) / Ctrl+Shift+E(스크립트) / File 메뉴 / script: 칸이 가짜 실행기에 올바른 파일·줄을 넘기고,
     * 밖에서 저장한 문서는 실제 파일 감시로 에디터에 들어오며, 기본 제공 스크립트는 사용자 폴더에 복사된 뒤 열린다.
     */
    private void externalEditor(ClientGameTestContext ctx) {
        java.util.List<java.util.List<String>> launched = new java.util.concurrent.CopyOnWriteArrayList<>();
        dev.magyul.betteruiux.core.edit.ExternalEditor.setLauncherForTests(c -> launched.add(c.args()));
        try {
            openEditor(ctx, "gt_code");
            ctrl(ctx, KEY_E);
            check(!launched.isEmpty() && String.join(" ", last(launched)).contains("gt_code.uiml"), "Ctrl+E 는 문서를 연다: " + launched);
            key(ctx, KEY_E, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL | com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT);
            check(String.join(" ", last(launched)).contains("gt_code.uijs"), "Ctrl+Shift+E 는 스크립트를 연다: " + last(launched));

            int[] file = find(ctx, "File");
            click(ctx, file[0] + 2, file[1] + 2);
            ctx.waitTicks(2);
            ctx.takeScreenshot("10-file-menu-external");
            int[] item = find(ctx, "외부 편집기에서 열기: gt_ext.uicss");
            check(item != null, "File 메뉴에 '외부 편집기에서 열기: gt_ext.uicss' 가 있어야 한다");
            click(ctx, item[0] + 2, item[1] + 2);
            ctx.waitTicks(2);
            check(String.join(" ", last(launched)).contains("gt_ext.uicss"), "메뉴 항목은 스타일시트를 연다: " + last(launched));

            ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().openFunction("buy"));
            check(String.join(" ", last(launched)).contains("gt_code.uijs") && launched.size() >= 4, "script:buy 는 스크립트를 연다");
            if (String.join(" ", last(launched)).contains("-g")) {
                check(last(launched).get(last(launched).size() - 1).endsWith("gt_code.uijs:3"), "VS Code 면 함수 줄(3)로 연다: " + last(launched));
            }

            // 밖에서 저장(외부 편집기 흉내): 저장하지 않은 변경이 없으니 에디터가 받아들인다
            try {
                Files.writeString(base.resolve("ui/gt_code.uiml"), read("ui/gt_code.uiml").replace("Buy", "Bought outside"));
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            ctx.waitFor(mc -> ((UiScreen) mc.gui.screen()).editor().text().contains("Bought outside"), 200);
            check(editor(ctx, ed -> !ed.isDirty()), "받아들인 내용은 저장된 상태");
            selectById(ctx, "box");
            ctx.runOnClient(mc -> {                                     // 버튼(패널의 자식)을 골라 script: 칸과 스타일시트 머리말의 » 를 보인다
                EditorController ed = ((UiScreen) mc.gui.screen()).editor();
                ed.select(ed.selectedIndex() + 1);
            });
            ctx.waitTicks(2);
            check(find(ctx, EditorController.EXTERNAL_MARK) != null, "» 단추가 그려져야 한다");
            ctx.takeScreenshot("11-external-change-adopted");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));

            // 기본 제공 화면의 스크립트: 사용자 폴더에 복사한 뒤 연다
            Path copy = base.resolve("ui/scripting.uijs");
            try {
                Files.deleteIfExists(copy);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            openEditor(ctx, "scripting");
            key(ctx, KEY_E, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL | com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT);
            check(Files.isRegularFile(copy), "기본 제공 스크립트가 사용자 폴더에 복사돼야 한다");
            check(String.join(" ", last(launched)).contains("scripting.uijs"), "복사본을 연다: " + last(launched));
            check(editor(ctx, ed -> ed.status().contains("scripting.uijs")), "복사했다고 알린다");
            ctx.takeScreenshot("12-builtin-script-copied");
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.getInput().pressKey(KEY_ESCAPE);
            ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
            try {
                Files.deleteIfExists(copy);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        } finally {
            dev.magyul.betteruiux.core.edit.ExternalEditor.setLauncherForTests(null);
        }
    }

    /**
     * 인게임 코드 편집기(B): File 메뉴로 스타일시트를 열어 실제 키 입력(한글 포함)으로 고치고 Ctrl+S 로 저장하면 파일과 화면이 바뀐다.
     * 문서(XML)와 스크립트(JS)도 열어 구문 강조를 스크린샷으로 남긴다.
     */
    private void codeEditor(ClientGameTestContext ctx) {
        openEditor(ctx, "gt_code");
        int[] file = find(ctx, "File");
        click(ctx, file[0] + 2, file[1] + 2);
        ctx.waitTicks(2);
        int[] item = find(ctx, "게임 안에서 편집: gt_ext.uicss");
        check(item != null, "File 메뉴에 '게임 안에서 편집: gt_ext.uicss' 가 있어야 한다");
        click(ctx, item[0] + 2, item[1] + 2);
        ctx.waitTicks(2);
        check(editor(ctx, EditorController::isCodeOpen), "코드 편집기가 열려야 한다");

        ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_END);
        ctx.getInput().pressKey(KEY_ENTER);
        ctx.getInput().typeChars("/* 한글 주석 */");
        ctx.waitTicks(2);
        ctx.takeScreenshot("13-code-editor-css");
        check(editor(ctx, ed -> ed.codeText().contains("/* 한글 주석 */")), "입력이 들어가야 한다: " + ctx.computeOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().codeText()));
        ctrl(ctx, KEY_S);
        check(read("ui/gt_ext.uicss").contains("/* 한글 주석 */"), "Ctrl+S 로 파일에 저장: " + read("ui/gt_ext.uicss"));
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(2);
        check(editor(ctx, ed -> !ed.isCodeOpen()), "저장했으니 Esc 한 번에 닫힌다");

        ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().openCode(null, 3));
        ctx.waitTicks(2);
        ctx.takeScreenshot("14-code-editor-xml");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.runOnClient(mc -> ((UiScreen) mc.gui.screen()).editor().openCode("gt_code.uijs", 3));
        ctx.waitTicks(2);
        ctx.takeScreenshot("15-code-editor-js");
        codeEditorMouse(ctx);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(2);
        if (editor(ctx, EditorController::isCodeOpen)) ctx.getInput().pressKey(KEY_ESCAPE);   // 고친 채 닫을 때 한 번 더 묻는다
        ctx.waitTicks(2);
        check(editor(ctx, ed -> !ed.isCodeOpen()), "닫혀야 한다");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
    }

    /** code-issues 1.3: {@code [editor] bridge = "off"} 면 {@code /uiux bridge} 로도 켜지 않는다. 끝에 원래대로 다시 연다. */
    private void bridgeOffRefusesCommand(ClientGameTestContext ctx) {
        try {
            dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), java.util.Map.of("editor.bridge", "\"off\""));
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.stop());
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.bridgeCommand());
            ctx.waitTicks(40);                                                  // 자동 시작(1초마다)도 꺼져 있어야 한다
            check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() == null), "bridge = off 면 명령으로도 켜지 않는다");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        } finally {
            try {
                dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), java.util.Map.of("editor.bridge", "\"auto\""));
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.start());
        }
        ctx.waitFor(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() != null, 200);
    }

    /**
     * code-issues {@code 5-link-timeout}: 폴더 연결 확인 창에 답하지 않고 시간이 지나면, 전에는 게임으로 닫았다(setScreen(null)). 이제 확인 창을 띄우기 전 화면
     * (탐침이 연 gt_other)으로 돌아가고 연결하지 않는다. 대기 시간은 시험에서 3초로 줄인다.
     */
    private void linkTimeoutReturnsToThePreviousScreen(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() != null, 200);
        Path probe = null;
        for (Path q = Path.of("").toAbsolutePath(); q != null; q = q.getParent()) {
            if (Files.isRegularFile(q.resolve("vscode/test/bridgeProbe.js"))) {
                probe = q.resolve("vscode/test/bridgeProbe.js");
                break;
            }
        }
        Path discovery = dev.magyul.betteruiux.mc26.bridge.GameBridge.discoveryFile();
        if (probe == null || discovery == null) {
            System.out.println("[EditorClientGameTest] link timeout: no probe/discovery, skipped");
            return;
        }
        Path linkDir = base.getParent().resolve("gt-unanswered-pack");
        try {
            Files.createDirectories(linkDir);
            Files.writeString(linkDir.resolve("manifest.json"), "{\"format\": 1, \"name\": \"Unanswered\"}");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.setLinkTimeoutForTest(3));
        try {
            Process p = new ProcessBuilder("node", probe.toString(), discovery.getParent().toString(), "gt_other", linkDir.toString())
                    .redirectErrorStream(true).start();
            boolean sawConfirm = false;
            for (int waited = 0; p.isAlive() && waited < 1200; waited++) {           // 답하지 않는다: 3초 뒤 시간이 다 된다
                ctx.waitTick();
                if (!sawConfirm) sawConfirm = ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmScreen);
            }
            if (p.isAlive()) p.destroyForcibly();
            String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
            System.out.println("[EditorClientGameTest] link timeout probe: " + out);
            ctx.waitTicks(3);
            check(sawConfirm, "확인 창이 떠야 한다");
            check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_other")),
                    "시간이 지나면 확인 창 전의 화면(gt_other)으로 돌아가야 한다: " + ctx.computeOnClient(mc -> String.valueOf(mc.gui.screen())));
            check(dev.magyul.betteruiux.core.doc.source.UiPacks.get("packs:gt-unanswered-pack") == null, "답하지 않은 폴더는 연결하지 않는다");
        } catch (IOException e) {
            throw new AssertionError("탐침을 실행하지 못했다: " + e, e);
        } finally {
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.setLinkTimeoutForTest(120));
        }
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitTicks(2);
    }

    /**
     * code-issues {@code 4-apply-timing}(D14): {@code [editor] bridge} 는 시작할 때 한 번만 읽었다. 이제 설정 저장·{@code /uiux packs reload}
     * ({@code UiApi.configChanged}) 에서 다시 평가한다: off 로 바꾸면 닫히고, 되돌리면 다시 열린다. 다시 재시작할 필요가 없다.
     */
    private void bridgeFollowsConfigChanges(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() != null, 200);
        try {
            dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), java.util.Map.of("editor.bridge", "\"off\""));
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.configChanged());
            check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() == null), "설정을 off 로 바꾸면 브리지가 바로 닫혀야 한다");
            dev.magyul.betteruiux.core.doc.UiConfig.update(base.resolve("config.toml"), java.util.Map.of("editor.bridge", "\"auto\""));
            ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.configChanged());
            check(ctx.computeOnClient(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() != null), "되돌리면 다시 열려야 한다(hotReload 가 켜져 있으면 auto 는 켜짐)");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * 편집기 브리지(C3a): 게임이 브리지를 열고 찾기 파일을 쓰면, VS Code 확장과 같은 Node 클라이언트(vscode/test/bridgeProbe.js)가 붙어
     * hello/토큰 → 상태·번역 표·화면 열기·다시 읽기 요청을 주고받는다. node 가 없으면 건너뛴다.
     * 클라이언트 GameTest 는 시험 스레드와 게임이 함께 걷는다: 탐침이 도는 동안 틱을 계속 넘겨야 게임 스레드의 답이 나간다.
     */
    private void editorBridge(ClientGameTestContext ctx) {
        ctx.waitFor(mc -> dev.magyul.betteruiux.mc26.bridge.GameBridge.server() != null, 200);
        Path discovery = dev.magyul.betteruiux.mc26.bridge.GameBridge.discoveryFile();
        check(discovery != null && Files.isRegularFile(discovery), "찾기 파일이 있어야 한다: " + discovery);
        Path probe = null;
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            if (Files.isRegularFile(p.resolve("vscode/test/bridgeProbe.js"))) {
                probe = p.resolve("vscode/test/bridgeProbe.js");
                break;
            }
        }
        if (probe == null || !hasNode()) {
            System.out.println("[EditorClientGameTest] node 또는 탐침이 없어 브리지 끝에서 끝 확인을 건너뜀");
            return;
        }
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.open("gt_code"));            // 스크립트가 있는 화면(eval)
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_code"));
        ctx.waitTicks(10);
        Path linkDir = base.getParent().resolve("gt-linked-pack");                          // 게임 밖 폴더(D2 link)
        try {
            Files.createDirectories(linkDir);
            Files.writeString(linkDir.resolve("manifest.json"), "{\"format\": 1, \"name\": \"Linked\"}");
            Files.writeString(linkDir.resolve("index.uiml"), "<screen>\n  <label text=\"linked\"/>\n</screen>\n");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        String out;
        try {
            Process p = new ProcessBuilder("node", probe.toString(), discovery.getParent().toString(), "gt_other", linkDir.toString())
                    .redirectErrorStream(true).start();
            int waited = 0;
            boolean confirmed = false;
            while (p.isAlive() && waited < 2400) {                    // 최대 약 2분: 그동안 게임이 요청에 답하도록 틱을 넘긴다
                ctx.waitTick();
                waited++;
                if (!confirmed && ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmScreen)) {
                    ctx.takeScreenshot("16-bridge-link-confirm");
                    ctx.clickScreenButton("gui.yes");                    // 게임 화면에서 사람이 허락한다
                    confirmed = true;
                }
            }
            boolean killed = p.isAlive();
            if (killed) p.destroyForcibly();
            System.out.println("[EditorClientGameTest] probe waited " + waited + " tick(s), confirmed=" + confirmed + ", killed=" + killed
                    + (killed ? "" : ", exit=" + p.exitValue()));
            out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new AssertionError("탐침을 실행하지 못했다: " + e, e);
        }
        System.out.println("[EditorClientGameTest] bridge probe: " + out);
        String last = out.contains("\n") ? out.substring(out.lastIndexOf('\n') + 1) : out;
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> r = (java.util.Map<String, Object>) dev.magyul.betteruiux.core.script.Json.parse(last);
        check(Boolean.TRUE.equals(r.get("ok")), "탐침 실패: " + out);
        check(Double.valueOf(1).equals(r.get("format")), "형식 1");
        check(String.valueOf(r.get("packs")).contains("legacy:ui"), "팩 목록에 기존 UI 폴더: " + r.get("packs"));
        check(java.util.List.of("world", "paused").contains(r.get("state")), "월드 안: " + r.get("state"));
        check("gt_code".equals(r.get("screen")), "열린 화면 id: " + r.get("screen"));
        check("gt_code".equals(r.get("domScreen")) && ((Double) r.get("domNodes")) >= 3 && String.valueOf(r.get("domFile")).endsWith("gt_code.uiml"),
                "요소 트리(화면·파일): " + r.get("domScreen") + " " + r.get("domNodes") + " " + r.get("domFile"));
        check(((Double) r.get("highlighted")) >= 0, "요소 강조 요청");
        check(String.valueOf(r.get("evalResult")).contains("\u21D0 3"), "eval 1+2 → console ⇐ 3: " + r.get("evalResult"));
        check(Boolean.TRUE.equals(r.get("linked")) && "packs:gt-linked-pack".equals(r.get("linkedId")), "게임 화면에서 허락한 폴더 연결: " + r.get("linked") + " " + r.get("linkedId"));
        var linkedPack = dev.magyul.betteruiux.core.doc.source.UiPacks.get("packs:gt-linked-pack");
        check(linkedPack != null && linkedPack.root().toAbsolutePath().normalize().equals(linkDir.toAbsolutePath().normalize()), "연결한 폴더가 팩으로 등록: " + linkedPack);
        check(read("config.toml").contains("linkedPacks") && read("config.toml").contains("gt-linked-pack"), "config 에 연결 기억: " + read("config.toml"));
        check(((Double) r.get("langSize")) > 1000 && Boolean.TRUE.equals(r.get("hasSingleplayer")), "번역 표(바닐라 키 포함): " + r.get("langSize"));
        check(Boolean.TRUE.equals(r.get("opened")), "화면 열기 요청");
        check(String.valueOf(r.get("unknownRequest")).contains("unknown request"), "모르는 요청은 오류로 답한다: " + r.get("unknownRequest"));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("gt_other"), 100);
        ctx.runOnClient(mc -> dev.magyul.betteruiux.mc26.UiApi.open("packs:gt-linked-pack/index"));   // 연결한 팩의 화면이 열린다
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals("packs:gt-linked-pack/index"), 100);
        ctx.takeScreenshot("17-bridge-linked-pack-screen");
        ctx.getInput().pressKey(KEY_ESCAPE);
        ctx.waitFor(mc -> !(mc.gui.screen() instanceof UiScreen));
    }

    private static boolean hasNode() {
        try {
            Process p = new ProcessBuilder("node", "--version").redirectErrorStream(true).start();
            return p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (IOException | InterruptedException e) {
            return false;
        }
    }

    /** 로딩 뒤 게임이 스크립트 타입 정의(내장 모듈 + 실제 레지스트리 id)와 UI 폴더의 jsconfig.json 을 쓴다(C1). */
    private void scriptTypes(ClientGameTestContext ctx) {
        Path types = base.resolve("types");
        ctx.waitFor(mc -> Files.isRegularFile(types.resolve("uiux-registry.d.ts")) && Files.isRegularFile(base.resolve("ui/jsconfig.json")), 400);
        String modules = read("types/uiux-modules.d.ts"), registry = read("types/uiux-registry.d.ts"), jsconfig = read("ui/jsconfig.json");
        for (String m : new String[] {"player", "screen", "sound", "item", "chat"}) {
            check(modules.contains("declare module \"uiux:" + m + "\""), "uiux:" + m + " 모듈 선언이 있어야 한다");
        }
        check(modules.contains("PlayerInfo") && modules.contains("export { _delete as delete }"),
                "내장 모듈은 손으로 쓴 타입(모드 리소스 assets/better_uiux/types/modules)을 써야 한다");
        check(registry.contains("\"minecraft:stone\"") && registry.contains("\"minecraft:ui.button.click\""), "실제 레지스트리 id 가 들어가야 한다");
        check(jsconfig.contains("@uiux-generated") && jsconfig.contains("../types/*.d.ts"), "UI 폴더에 jsconfig.json: " + jsconfig);
        check(read("types/uiux-dom.d.ts").startsWith("// @uiux-types") && read("types/uiux-dom.d.ts").contains("interface Element"), "DOM 타입");
        String lang = read("types/uiux-lang.json");
        check(lang.contains("\"menu.singleplayer\"") && lang.contains("\"better_uiux.editor.file.external\""), "번역 스냅샷에 바닐라와 모드 키가 있어야 한다");
    }

    private static java.util.List<String> last(java.util.List<java.util.List<String>> l) {
        check(!l.isEmpty(), "실행된 명령이 없다");
        return l.get(l.size() - 1);
    }

    /** 수정키가 붙은 키 이벤트를 화면에 직접 보낸다({@link #ctrl} 와 같은 이유). */
    private void key(ClientGameTestContext ctx, int key, int mods) {
        ctx.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(key, 0, mods)));
        ctx.waitTicks(2);
    }


    // ---- 준비 ----

    private void writeFixtures() {
        try {
            Files.createDirectories(base.resolve("ui"));
            Files.createDirectories(base.resolve("autosave"));
            // bridgeEval/scripting: 브리지 끝에서 끝 시험이 스크립트 화면(gt_code)에서 eval 을 확인한다
            Files.writeString(base.resolve("config.toml"), "[editor]\nenabled = true\nbridgeEval = true\n\n[scripting]\nenabled = true\n");
            Files.writeString(base.resolve("ui/gt_ext.uiml"),
                    "<screen>\n  <link rel=\"style\" href=\"gt_ext.uicss\"/>\n  <panel id=\"box\" class=\"card\" anchor=\"center\" width=\"160\" height=\"70\">\n"
                            + "    <label text=\"external style\"/>\n  </panel>\n</screen>\n");
            Files.writeString(base.resolve("ui/gt_ext.uicss"), ".card { padding: 8; background: #181A24E0; }\n");
            Files.writeString(base.resolve("ui/gt_kf.uiml"),
                    "<screen>\n  <style>\n    .p { animation: pulse 1s infinite; }\n    @keyframes pulse {\n      from { opacity: 0; }\n      to { opacity: 1; }\n    }\n  </style>\n"
                            + "  <panel id=\"box\" class=\"p\" anchor=\"center\" width=\"120\" height=\"50\" background=\"#181A24E0\"/>\n</screen>\n");
            Files.writeString(base.resolve("ui/gt_other.uiml"), "<screen>\n  <label text=\"other\"/>\n</screen>\n");
            Files.writeString(base.resolve("ui/gt_auto.uiml"), "<screen>\n  <label text=\"saved\"/>\n</screen>\n");
            Files.writeString(base.resolve("ui/gt_code.uiml"),
                    "<screen>\n  <link rel=\"style\" href=\"gt_ext.uicss\"/>\n  <script src=\"gt_code.uijs\"/>\n"
                            + "  <panel id=\"box\" class=\"card\" anchor=\"center\" width=\"160\" height=\"70\">\n"
                            + "    <button id=\"buy\" text=\"Buy\" onClick=\"script:buy\"/>\n  </panel>\n</screen>\n");
            Files.writeString(base.resolve("ui/gt_code.uijs"), "// gt\n\nfunction buy(e) { }\n");
            Files.writeString(base.resolve("autosave").resolve(dev.magyul.betteruiux.core.edit.EditorHost.autosaveName("gt_auto")),
                    "<screen>\n  <label text=\"recovered\"/>\n</screen>\n");
            // autosavePerScreen: 예전 이름이 겹치던 두 팩 화면
            Path pack = FabricLoader.getInstance().getGameDir().resolve("uiuxpacks/gt_autoname");
            Files.createDirectories(pack.resolve("sub"));
            Files.writeString(pack.resolve("manifest.json"), "{\"format\": 1}");
            Files.writeString(pack.resolve("sub/x.uiml"), "<screen>\n  <label text=\"first\"/>\n</screen>\n");
            Files.writeString(pack.resolve("sub_x.uiml"), "<screen>\n  <label text=\"second\"/>\n</screen>\n");
            for (String id : new String[] {"packs:gt_autoname/sub/x", "packs:gt_autoname/sub_x"}) {
                Files.deleteIfExists(base.resolve("autosave").resolve(dev.magyul.betteruiux.core.edit.EditorHost.autosaveName(id)));
            }
            Files.deleteIfExists(base.resolve("autosave/packs_gt_autoname_sub_x.uiml"));   // 예전 이름(이전 실행이 남긴 것)
            // autosavePerScreen: 대소문자만 다른 id(GtAutoCase)가 예전 이름으로 남긴 파일
            Files.writeString(base.resolve("ui/gtautocase.uiml"), "<screen>\n  <label text=\"own case\"/>\n</screen>\n");
            Files.deleteIfExists(base.resolve("autosave").resolve(dev.magyul.betteruiux.core.edit.EditorHost.autosaveName("gtautocase")));
            Files.writeString(base.resolve("autosave/GtAutoCase.uiml"), "<screen>\n  <label text=\"other case\"/>\n</screen>\n");
        } catch (IOException e) {
            throw new AssertionError("테스트 파일을 만들지 못했다: " + e, e);
        }
    }

    private String read(String rel) {
        try {
            return Files.readString(base.resolve(rel));
        } catch (IOException e) {
            throw new AssertionError(rel + " 를 읽지 못했다: " + e, e);
        }
    }

    // ---- 도우미 ----

    private void openEditor(ClientGameTestContext ctx, String id) {
        ctx.runOnClient(mc -> UiOpener.open(id, base, true));
        ctx.waitFor(mc -> mc.gui.screen() instanceof UiScreen s && s.uiId().equals(id) && s.editor() != null);
        ctx.waitTicks(3);
    }

    private void selectById(ClientGameTestContext ctx, String elementId) {
        ctx.runOnClient(mc -> {
            EditorController ed = ((UiScreen) mc.gui.screen()).editor();
            int idx = ed.document().layout().children.stream().filter(b -> elementId.equals(b.id())).findFirst()
                    .orElseThrow(() -> new AssertionError("요소 #" + elementId + " 없음")).node.sourceIndex();
            ed.select(idx);
        });
    }

    /**
     * F11d: 코드 편집기를 실제 마우스로 다룬다(gt_code.uijs). 클릭 → 커서, 더블 클릭 → 낱말, 끌기 → 선택, 휠 → 굴리기.
     * 지금 GUI 배율(1)과 배율 2·3 에서 모두 확인한다.
     */
    private void codeEditorMouse(ClientGameTestContext ctx) {
        int startScale = ctx.computeOnClient(mc -> mc.options.guiScale().get());
        try {
            for (int scale : new int[] {1, 2, 3}) {
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(scale);
                    mc.resizeGui();
                });
                ctx.waitTicks(3);
                String text = editorGet(ctx, EditorController::codeText);
                int buy = text.indexOf("buy");
                check(buy > 0, "gt_code.uijs 에 buy 가 있어야 한다: " + text);
                int fn = text.indexOf("function");

                int[] p = editorGet(ctx, ed -> ed.codePointOf(buy + 1));
                click(ctx, p[0] + 1, p[1]);
                int[] sel = editorGet(ctx, EditorController::codeSelection);
                check(sel[0] == buy + 1 && sel[1] == buy + 1, "배율 " + scale + ": 클릭한 자리에 커서: " + java.util.Arrays.toString(sel) + " 기대 " + (buy + 1));

                doubleClick(ctx, p[0] + 1, p[1]);                           // 350ms 안의 두 번째: 낱말(두 번을 한 틱에: 느린 프레임이 사이를 벌리지 않게)
                sel = editorGet(ctx, EditorController::codeSelection);
                check(sel[0] == buy && sel[1] == buy + 3, "배율 " + scale + ": 더블 클릭은 낱말 선택: " + java.util.Arrays.toString(sel));
                ctx.waitTicks(8);

                int[] a = editorGet(ctx, ed -> ed.codePointOf(fn));
                int[] b = editorGet(ctx, ed -> ed.codePointOf(buy + 3));
                double gs = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
                TestInput in = ctx.getInput();
                in.setCursorPos((a[0] + 0.5) * gs, a[1] * gs);
                ctx.waitTick();
                in.holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTick();
                in.setCursorPos((a[0] + b[0]) / 2.0 * gs, a[1] * gs);
                ctx.waitTick();
                in.setCursorPos((b[0] + 0.5) * gs, b[1] * gs);
                ctx.waitTick();
                in.releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(8);
                sel = editorGet(ctx, EditorController::codeSelection);
                check(sel[0] == fn && sel[1] == buy + 3, "배율 " + scale + ": 끌기로 선택: " + java.util.Arrays.toString(sel) + " 기대 [" + fn + ", " + (buy + 3) + "]");
            }
            ctx.takeScreenshot("15b-code-editor-mouse");

            // 휠: 줄이 화면보다 많을 때 굴린다(위에 빈 줄 80 개를 넣으면 커서를 따라 아래로 굴러 있다)
            int[] start = editorGet(ctx, ed -> ed.codePointOf(0));
            click(ctx, start[0] + 1, start[1]);
            ctx.waitTicks(8);
            for (int i = 0; i < 80; i++) ctx.getInput().pressKey(KEY_ENTER);
            ctx.waitTicks(2);
            int topBefore = editorGet(ctx, EditorController::codeTopLine);
            double gs = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
            int[] somewhere = editorGet(ctx, ed -> ed.codePointOf(ed.codeSelection()[0]));
            ctx.getInput().setCursorPos((somewhere[0] + 20) * gs, somewhere[1] * gs);
            ctx.waitTick();
            ctx.getInput().scroll(1);
            ctx.waitTicks(2);
            int topAfter = editorGet(ctx, EditorController::codeTopLine);
            check(topBefore > 0 && topAfter < topBefore, "휠을 올리면 위로 굴러야 한다: " + topBefore + " → " + topAfter);
        } finally {
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(startScale);
                mc.resizeGui();
            });
            ctx.waitTicks(2);
        }
    }

    private <T> T editorGet(ClientGameTestContext ctx, java.util.function.Function<EditorController, T> f) {
        return ctx.computeOnClient(mc -> f.apply(((UiScreen) mc.gui.screen()).editor()));
    }

    private boolean editor(ClientGameTestContext ctx, java.util.function.Predicate<EditorController> p) {
        return ctx.computeOnClient(mc -> p.test(((UiScreen) mc.gui.screen()).editor()));
    }

    /** 지금 에디터가 그리는 글자 중 {@code text} 와 같은 마지막 것의 GUI 좌표(없으면 null). */
    private int[] find(ClientGameTestContext ctx, String text) {
        return ctx.computeOnClient(mc -> {
            DrawList l = new DrawList();
            ((UiScreen) mc.gui.screen()).editor().paint(l);
            return l.commands().stream().filter(c -> c instanceof DrawCommand.DrawText d && d.text().equals(text))
                    .map(c -> (DrawCommand.DrawText) c).reduce((a, b) -> b).map(d -> new int[] {d.x(), d.y()}).orElse(null);
        });
    }

    /** GUI 좌표 (x,y) 를 실제 마우스로 누른다(창 픽셀 = GUI 좌표 × GUI 배율). */
    private void click(ClientGameTestContext ctx, int x, int y) {
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        TestInput in = ctx.getInput();
        in.setCursorPos(x * scale, y * scale);
        ctx.waitTick();
        in.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);   // 26.x(SDL) 는 좌클릭이 1
        ctx.waitTick();
    }

    /**
     * 같은 자리를 한 틱 안에 두 번 누른다(더블 클릭은 350ms 안: 틱 사이 기다림이 길어지는 느린 실행에서도 더블 클릭으로 잡히게).
     * 먼저 400ms 를 기다려 바로 앞의 클릭과 이어지지 않게 한다(빠른 실행에서는 세 번 클릭이 되어 줄을 고른다).
     */
    private void doubleClick(ClientGameTestContext ctx, int x, int y) {
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        TestInput in = ctx.getInput();
        in.setCursorPos(x * scale, y * scale);
        long end = System.nanoTime() + 400_000_000L;                        // 앞의 클릭과 이어지지 않게(이어지면 세 번 클릭 = 줄 선택)
        while (System.nanoTime() < end) ctx.waitTick();
        in.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        in.pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTick();
    }

    /** Ctrl+키: Fabric 의 holdControl 은 GLFW 키 번호라 SDL 기반 26.x 에서 Ctrl 로 인식되지 않아, 화면에 Ctrl 수정키가 붙은 키 이벤트를 직접 보낸다. */
    private void ctrl(ClientGameTestContext ctx, int key) {
        ctx.runOnClient(mc -> mc.gui.screen().keyPressed(
                new net.minecraft.client.input.KeyEvent(key, 0, com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL)));
        ctx.waitTicks(2);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
