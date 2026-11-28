package dev.magyul.betteruiux.core.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 바깥 편집기 명령 고르기: auto(VS Code 찾기), system, 템플릿 치환과 따옴표, Windows 배치 파일 안전 장치. */
class ExternalEditorTest {
    private static final Path FILE = Path.of("/ui/my shop.uijs").toAbsolutePath();
    private static final Path DIR = Path.of("/ui").toAbsolutePath();

    private static ExternalEditor.Env env(String os, List<Path> path, List<Path> extra, Set<Path> files) {
        return new ExternalEditor.Env(os, path, extra, files::contains);
    }

    private static List<String> args(String setting, Path file, int line, Path dir, ExternalEditor.Env e) {
        return ExternalEditor.command(setting, file, line, dir, e).args();
    }

    @Test
    void autoUsesVsCodeOnPathWithFolderAndLine() {
        Path bin = Path.of("/opt/code/bin");
        var e = env("linux", List.of(Path.of("/usr/bin"), bin), List.of(), Set.of(bin.resolve("code")));
        assertEquals(List.of(bin.resolve("code").toString(), DIR.toString(), "-g", FILE + ":12"), args("auto", FILE, 12, DIR, e));
    }

    @Test
    void windowsLooksForCmdShimAndInstallFolder() {
        Path install = Path.of("C:/Users/u/AppData/Local/Programs/Microsoft VS Code/bin");
        var e = env("windows 11", List.of(Path.of("C:/Windows")), List.of(install), Set.of(install.resolve("code.cmd")));
        assertEquals(install.resolve("code.cmd").toString(), args("", FILE, 1, null, e).get(0));
        assertEquals(List.of(install.resolve("code.cmd").toString(), "-g", FILE + ":1"), args(null, FILE, 0, null, e),
                "shim 을 읽지 못하면 .cmd 를 그대로 쓴다(그때는 unsafeForBatch 가 막는다)");
    }

    /** VS Code 1.146 의 bin\code.cmd 그대로. */
    private static final String SHIM = "@echo off\r\nsetlocal\r\nset VSCODE_DEV=\r\nset ELECTRON_RUN_AS_NODE=1\r\n"
            + "\"%~dp0..\\Code.exe\" \"%~dp0..\\69047191fc\\resources\\app\\out\\cli.js\" %*\r\n"
            + "IF %ERRORLEVEL% NEQ 0 EXIT /b %ERRORLEVEL%\r\nendlocal\r\n";

    @Test
    void windowsShimIsBypassedSoCmdExeNeverSeesThePath() {
        Path install = Path.of("C:/VS Code");
        Path bin = install.resolve("bin"), exe = install.resolve("Code.exe"), cli = install.resolve("69047191fc/resources/app/out/cli.js");
        Path odd = Path.of("C:/packs/a&b/x.uijs");
        var e = new ExternalEditor.Env("windows 11", List.of(bin), List.of(), Set.of(bin.resolve("code.cmd"), exe, cli)::contains,
                f -> f.equals(bin.resolve("code.cmd")) ? SHIM : null);
        ExternalEditor.Command c = ExternalEditor.command("auto", odd, 4, DIR, e);
        assertEquals(List.of(exe.toString(), cli.toString(), DIR.toString(), "-g", odd + ":4"), c.args());
        assertEquals(Map.of("ELECTRON_RUN_AS_NODE", "1", "VSCODE_DEV", ""), c.env());
        assertNull(ExternalEditor.unsafeForBatch(c.args()), "실행 파일이 .exe 라 cmd.exe 를 거치지 않는다");
    }

    @Test
    void shimWithUnexpectedShapeIsNotImitated() {
        Path bin = Path.of("C:/x/bin");
        Set<Path> all = Set.of(bin.resolve("code.cmd"), Path.of("C:/x/Code.exe"), Path.of("C:/x/cli.js"));
        for (String text : List.of("@echo off\r\n\"%~dp0..\\Code.exe\" \"%~dp0..\\cli.js\" %*\r\n",          // ELECTRON_RUN_AS_NODE 없음
                "set ELECTRON_RUN_AS_NODE=1\r\n\"%~dp0..\\Code.exe\" \"%APPDATA%\\cli.js\" %*\r\n",          // 다른 변수
                "set ELECTRON_RUN_AS_NODE=1\r\n\"%~dp0..\\Code.exe\" \"%~dp0..\\missing.js\" %*\r\n")) {       // 없는 파일
            var e = new ExternalEditor.Env("windows", List.of(bin), List.of(), all::contains, f -> text);
            assertNull(ExternalEditor.viaShim(bin.resolve("code.cmd"), List.of("f"), e), text);
        }
    }

    @Test
    void batchGuardRejectsCmdSpecialCharacters() {
        assertEquals("C:/a&b/x.uijs:1", ExternalEditor.unsafeForBatch(List.of("C:/bin/code.cmd", "-g", "C:/a&b/x.uijs:1")));
        assertEquals("C:/100%/x", ExternalEditor.unsafeForBatch(List.of("ed.BAT", "C:/100%/x")));
        assertNull(ExternalEditor.unsafeForBatch(List.of("C:/bin/code.cmd", "C:/my ui/q(1)/한글.uijs:3")));
        assertNull(ExternalEditor.unsafeForBatch(List.of("C:/bin/code.exe", "C:/a&b/x.uijs")), ".exe 는 cmd.exe 를 거치지 않는다");
    }

    @Test
    void onlyUiTextFilesAreOpenable() {
        assertTrue(ExternalEditor.openable(Path.of("a/shop.UIJS")));
        assertTrue(ExternalEditor.openable(Path.of("theme.uicss")));
        assertFalse(ExternalEditor.openable(Path.of("evil.bat")), "OS 기본 연결로 열면 실행된다");
        assertFalse(ExternalEditor.openable(Path.of("x.exe")));
        assertFalse(ExternalEditor.openable(Path.of("noext")));
    }

    @Test
    void codiumWhenNoVsCode() {
        Path bin = Path.of("/usr/local/bin");
        var e = env("mac os x", List.of(bin), List.of(), Set.of(bin.resolve("codium")));
        assertEquals(bin.resolve("codium").toString(), args("auto", FILE, 3, DIR, e).get(0));
    }

    @Test
    void autoFallsBackToSystemOpener() {
        assertEquals(List.of("explorer.exe", FILE.toString()), args("auto", FILE, 3, DIR, env("windows 10", List.of(), List.of(), Set.of())));
        assertEquals(List.of("open", "-t", FILE.toString()), args("auto", FILE, 3, DIR, env("mac os x", List.of(), List.of(), Set.of())));
        assertEquals(List.of("xdg-open", FILE.toString()), args("system", FILE, 3, DIR, env("linux", List.of(), List.of(), Set.of())));
    }

    @Test
    void templateSubstitutesAndKeepsPathsWhole() {
        var e = env("linux", List.of(), List.of(), Set.of());
        assertEquals(List.of("C:/Program Files/Sub/subl.exe", FILE + ":7"), args("\"C:/Program Files/Sub/subl.exe\" {file}:{line}", FILE, 7, DIR, e));
        assertEquals(List.of("idea", "--line", "7", FILE.toString()), args("idea --line {line}", FILE, 7, DIR, e), "{file} 이 없으면 맨 뒤에 붙인다");
        assertEquals(List.of("code", DIR.toString(), "-g", FILE + ":2"), args("code {dir} -g {file}:{line}", FILE, 2, DIR, e));
        assertEquals(List.of("ed", FILE.getParent().toString(), FILE.toString()), args("ed {dir}", FILE, 1, null, e), "작업 폴더가 없으면 파일의 폴더");
    }

    @Test
    void fileNameWithShellCharactersStaysOneArgument() {
        Path odd = Path.of("/ui/a&b;rm -rf x.uicss").toAbsolutePath();
        assertEquals(List.of("vim", odd.toString()), args("vim {file}", odd, 1, null, env("linux", List.of(), List.of(), Set.of())));
    }

    @Test
    void splitHandlesQuotesAndBlanks() {
        assertEquals(List.of("a", "b c", "", "d"), ExternalEditor.split("  a \"b c\" \"\"  d "));
        assertEquals(List.of(), ExternalEditor.split("   "));
    }
}
