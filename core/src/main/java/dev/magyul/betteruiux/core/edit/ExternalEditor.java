package dev.magyul.betteruiux.core.edit;

import dev.magyul.betteruiux.core.i18n.I18n;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * UI 파일을 바깥 편집기(VS Code 등)로 연다. 설정 {@code [editor] externalEditor}:
 * <ul>
 *   <li>{@code "auto"}(기본): PATH(와 흔한 설치 위치)의 {@code code} → {@code codium}, 없으면 OS 기본 연결</li>
 *   <li>{@code "system"}: OS 기본 연결(Windows {@code explorer}, macOS {@code open -t}, 그 밖 {@code xdg-open})</li>
 *   <li>명령 템플릿: 예 {@code code -g {file}:{line}}. {@code {file}} {@code {line}} {@code {dir}} 을 바꿔 넣는다.
 *       {@code {file}} 이 없으면 맨 뒤에 파일을 붙인다. 공백이 든 경로는 큰따옴표로 묶는다.</li>
 * </ul>
 *
 * <p>안전: 셸을 거치지 않고({@link ProcessBuilder}) 낱말 단위로 실행한다. Windows 의 {@code code.cmd} 는 cmd.exe 를 거치지 않도록
 * 그 안의 실행 파일을 직접 부르고({@link #viaShim}), 다른 {@code .cmd/.bat} 에는 cmd.exe 가 해석하는 글자가 든 경로를 넘기지 않는다
 * ({@link #unsafeForBatch}). UI 글 파일({@link #EXTENSIONS})만 연다(OS 기본 연결로 실행 파일을 "열면" 실행된다).
 * AWT {@code Desktop} 은 쓰지 않는다(게임은 headless, macOS 는 메인 스레드 충돌).
 */
public final class ExternalEditor {
    private ExternalEditor() { }

    /** 바깥 편집기로 열 수 있는 파일의 확장자(UI 글 파일만). */
    public static final Set<String> EXTENSIONS = Set.of(".uiml", ".uicss", ".uijs", ".js", ".cjs", ".mjs", ".json", ".xml", ".css", ".txt", ".md",
            ".fsh", ".glsl");

    /** 실행할 명령: 낱말들과 바꿀 환경 변수(값이 빈 문자열이면 지운다). */
    public record Command(List<String> args, Map<String, String> env) {
        public Command {
            args = List.copyOf(args);
            env = Map.copyOf(env);
        }

        static Command of(List<String> args) { return new Command(args, Map.of()); }
    }

    /** 명령을 실행하는 곳(테스트·GameTest 는 가짜로 바꾼다). */
    @FunctionalInterface
    public interface Launcher {
        void start(Command command) throws IOException;
    }

    /** 실제 프로세스를 띄운다. 기다리지 않고, 출력은 버린다. */
    public static final Launcher PROCESS = command -> {
        ProcessBuilder pb = new ProcessBuilder(command.args()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        command.env().forEach((k, v) -> {
            if (v.isEmpty()) pb.environment().remove(k);
            else pb.environment().put(k, v);
        });
        pb.start();
    };

    private static volatile Launcher launcher = PROCESS;

    public static Launcher launcher() { return launcher; }

    /** GameTest 용: 실제 편집기 대신 불린 명령을 기록한다. null 이면 원래대로. */
    public static void setLauncherForTests(Launcher l) { launcher = l == null ? PROCESS : l; }

    /** 명령을 고르는 데 필요한 바깥 환경(테스트에서 바꾼다). {@code read} 는 작은 글 파일 읽기(못 읽으면 null). */
    public record Env(String os, List<Path> path, List<Path> extraDirs, Predicate<Path> isFile, Function<Path, String> read) {
        public Env(String os, List<Path> path, List<Path> extraDirs, Predicate<Path> isFile) { this(os, path, extraDirs, isFile, f -> null); }

        public static Env current() {
            List<Path> path = new ArrayList<>();
            String p = System.getenv("PATH");
            if (p != null) {
                for (String s : p.split(java.io.File.pathSeparator)) {
                    if (s.isBlank()) continue;
                    try {
                        path.add(Path.of(s.trim().replace("\"", "")));
                    } catch (RuntimeException ignored) {
                        // 잘못된 PATH 항목은 건너뛴다
                    }
                }
            }
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            List<Path> extra = new ArrayList<>();
            String local = System.getenv("LOCALAPPDATA"), home = System.getProperty("user.home", "");
            if (os.contains("win")) {
                if (local != null) {
                    extra.add(Path.of(local, "Programs", "Microsoft VS Code", "bin"));
                    extra.add(Path.of(local, "Programs", "VSCodium", "bin"));
                }
                String pf = System.getenv("ProgramFiles");
                if (pf != null) {
                    extra.add(Path.of(pf, "Microsoft VS Code", "bin"));
                    extra.add(Path.of(pf, "VSCodium", "bin"));
                }
            } else if (os.contains("mac")) {
                // 런처에서 띄운 게임은 셸의 PATH 를 받지 못하는 일이 많다
                extra.add(Path.of("/Applications/Visual Studio Code.app/Contents/Resources/app/bin"));
                extra.add(Path.of("/Applications/VSCodium.app/Contents/Resources/app/bin"));
                if (!home.isEmpty()) extra.add(Path.of(home, "Applications/Visual Studio Code.app/Contents/Resources/app/bin"));
                extra.add(Path.of("/opt/homebrew/bin"));
                extra.add(Path.of("/usr/local/bin"));
            } else {
                extra.add(Path.of("/usr/bin"));
                extra.add(Path.of("/usr/local/bin"));
                extra.add(Path.of("/snap/bin"));
            }
            return new Env(os, List.copyOf(path), List.copyOf(extra), Files::isRegularFile, f -> {
                try {
                    return Files.size(f) < 16_384 ? Files.readString(f, StandardCharsets.ISO_8859_1) : null;
                } catch (IOException | RuntimeException e) {
                    return null;
                }
            });
        }

        boolean windows() { return os.contains("win"); }

        boolean mac() { return os.contains("mac") || os.contains("darwin"); }
    }

    /**
     * 실행할 명령.
     *
     * @param setting 설정 값(null/빈 값은 auto)
     * @param file    열 파일(절대 경로)
     * @param line    줄(1부터, 1 보다 작으면 1)
     * @param dir     함께 열 폴더(VS Code 계열이면 작업 폴더로 열어 jsconfig.json 이 잡히게 한다). null 이면 열지 않는다
     */
    public static Command command(String setting, Path file, int line, Path dir, Env env) {
        String s = setting == null ? "" : setting.trim();
        int ln = Math.max(1, line);
        if (s.isEmpty() || s.equalsIgnoreCase("auto")) {
            Path code = findCode(env);
            if (code != null) {
                List<String> rest = new ArrayList<>();
                if (dir != null) rest.add(dir.toString());
                rest.add("-g");
                rest.add(file + ":" + ln);
                Command direct = env.windows() ? viaShim(code, rest, env) : null;
                if (direct != null) return direct;
                List<String> cmd = new ArrayList<>();
                cmd.add(code.toString());
                cmd.addAll(rest);
                return Command.of(cmd);
            }
            return Command.of(system(file, env));
        }
        if (s.equalsIgnoreCase("system")) return Command.of(system(file, env));
        List<String> words = split(s);
        if (words.isEmpty()) return Command.of(system(file, env));
        List<String> cmd = new ArrayList<>();
        boolean hadFile = false;
        String dirText = dir != null ? dir.toString() : file.getParent() != null ? file.getParent().toString() : "";
        for (String w : words) {
            if (w.contains("{file}")) hadFile = true;
            cmd.add(w.replace("{file}", file.toString()).replace("{line}", Integer.toString(ln)).replace("{dir}", dirText));
        }
        if (!hadFile) cmd.add(file.toString());
        return Command.of(cmd);
    }

    /**
     * {@link #command} 로 고른 명령을 {@link #launcher()} 로 실행하고, 그 명령을 돌려준다.
     *
     * @throws IOException UI 글 파일이 아니거나, cmd.exe 가 해석할 글자가 든 인자를 배치 파일에 넘겨야 하거나, 실행하지 못했을 때
     */
    public static Command open(String setting, Path file, int line, Path dir) throws IOException {
        if (!openable(file)) throw new IOException(I18n.tr("better_uiux.editor.error.external_type", String.valueOf(file.getFileName())));
        Env env = Env.current();
        Command cmd = command(setting, file, line, dir, env);
        String bad = env.windows() ? unsafeForBatch(cmd.args()) : null;
        if (bad != null) throw new IOException(I18n.tr("better_uiux.editor.error.external_batch_chars", bad));
        launcher.start(cmd);
        return cmd;
    }

    /** 바깥 편집기로 열 수 있는 확장자인가({@link #EXTENSIONS}). */
    public static boolean openable(Path file) {
        String n = file.getFileName() == null ? "" : file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot >= 0 && EXTENSIONS.contains(n.substring(dot));
    }

    /** {@code "%~dp0..\Code.exe" "%~dp0..\<버전>\resources\app\out\cli.js" %*} 줄의 따옴표 안 글. */
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"");

    /**
     * VS Code/VSCodium 의 Windows 명령줄 도구({@code bin\code.cmd})는 {@code ELECTRON_RUN_AS_NODE=1} 로
     * {@code "%~dp0..\Code.exe" "%~dp0..\<버전>\resources\app\out\cli.js" %*} 를 실행한다. 이 줄을 읽어 cmd.exe 없이 같은 것을 부른다
     * (cmd.exe 는 따옴표 없는 {@code &} 같은 글자를 명령으로 해석한다). 모양이 다르면 null.
     */
    static Command viaShim(Path cmdFile, List<String> rest, Env env) {
        String text = env.read().apply(cmdFile);
        Path bin = cmdFile.getParent();
        if (text == null || bin == null || !text.contains("ELECTRON_RUN_AS_NODE=1")) return null;
        for (String raw : text.split("\r?\n")) {
            String l = raw.trim();
            if (!l.startsWith("\"%~dp0") || !l.endsWith("%*")) continue;
            Matcher m = QUOTED.matcher(l);
            List<Path> parts = new ArrayList<>();
            while (m.find()) {
                String q = m.group(1);
                if (!q.startsWith("%~dp0") || q.indexOf('%', 1) >= 0) return null;   // 다른 변수가 끼어 있으면 흉내 내지 않는다
                parts.add(bin.resolve(q.substring("%~dp0".length()).replace('\\', '/')).normalize());
            }
            if (parts.size() != 2 || !env.isFile().test(parts.get(0)) || !env.isFile().test(parts.get(1))) return null;
            List<String> cmd = new ArrayList<>(List.of(parts.get(0).toString(), parts.get(1).toString()));
            cmd.addAll(rest);
            return new Command(cmd, Map.of("ELECTRON_RUN_AS_NODE", "1", "VSCODE_DEV", ""));
        }
        return null;
    }

    /** cmd.exe 가 따옴표 밖(또는 {@code %}, {@code !} 는 안에서도) 해석하는 글자. */
    private static final String BATCH_SPECIAL = "&|<>^%!\"\r\n";

    /**
     * 실행 파일이 {@code .cmd/.bat} 인데 인자에 cmd.exe 가 해석할 수 있는 글자가 있으면 그 인자를 돌려준다(없으면 null).
     * 자바는 공백이 있을 때만 따옴표로 묶어서, {@code a&b} 같은 경로는 cmd.exe 가 명령 두 개로 나눈다.
     */
    static String unsafeForBatch(List<String> args) {
        if (args.isEmpty()) return null;
        String exe = args.get(0).toLowerCase(Locale.ROOT);
        if (!exe.endsWith(".cmd") && !exe.endsWith(".bat")) return null;
        for (int i = 1; i < args.size(); i++) {
            String a = args.get(i);
            for (int k = 0; k < a.length(); k++) {
                if (BATCH_SPECIAL.indexOf(a.charAt(k)) >= 0) return a;
            }
        }
        return null;
    }

    /** OS 기본 연결. */
    static List<String> system(Path file, Env env) {
        if (env.windows()) return List.of("explorer.exe", file.toString());
        if (env.mac()) return List.of("open", "-t", file.toString());
        return List.of("xdg-open", file.toString());
    }

    /** VS Code(없으면 VSCodium) 명령줄 도구. Windows 는 {@code bin\code.cmd}. */
    static Path findCode(Env env) {
        String[] names = env.windows() ? new String[] {"code.cmd", "codium.cmd"} : new String[] {"code", "codium"};
        for (String n : names) {
            for (Path d : env.path()) {
                Path f = d.resolve(n);
                if (env.isFile().test(f)) return f;
            }
            for (Path d : env.extraDirs()) {
                Path f = d.resolve(n);
                if (env.isFile().test(f)) return f;
            }
        }
        return null;
    }

    /** 공백으로 낱말을 나눈다. 큰따옴표 안의 공백은 낱말에 남고 따옴표는 지운다. */
    static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false, any = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                quoted = !quoted;
                any = true;
            } else if (Character.isWhitespace(c) && !quoted) {
                if (any) out.add(cur.toString());
                cur.setLength(0);
                any = false;
            } else {
                cur.append(c);
                any = true;
            }
        }
        if (any) out.add(cur.toString());
        return out;
    }
}
