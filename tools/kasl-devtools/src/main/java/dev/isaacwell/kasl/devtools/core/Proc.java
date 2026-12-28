package dev.isaacwell.kasl.devtools.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * 하위 프로세스를 띄운다. 명령을 부르는 곳은 모두 이것을 쓴다.
 *
 * <pre>{@code
 * // podman port db 5432/tcp | head -n 1
 * String line = Proc.of("podman", "port", db, "5432/tcp")
 *         .capture()
 *         .run()
 *         .firstLine();
 *
 * // ./gradlew build >"$log" 2>&1 || die …
 * Proc.of(Tools.gradlew(root).toString(), "build")
 *         .dir(root)
 *         .stdout(Sink.file(log))
 *         .mergeStderr()
 *         .run()
 *         .orThrow();
 *
 * // app & ; trap 'kill …' EXIT
 * RunningProc app = Proc.of("java", "-jar", jar.toString())
 *         .stdout(Sink.file(appLog))
 *         .mergeStderr()
 *         .start();
 * }</pre>
 *
 * <ul>
 * <li>표준 입력은 기본으로 비어 있다({@code </dev/null}). 사람이 입력해야 하면 {@link #stdinInherit()}.<li>출력은 기본으로 그대로(화면)다.
 * {@link #stdout(Sink)}, {@link #stderr(Sink)}, {@link #mergeStderr()}({@code 2>&1}).
 * <li>Windows에서는 첫 낱말이 경로가 아니면 {@code PATH}와 {@code PATHEXT}로 찾는다({@code npm} → {@code npm.cmd}).
 * <li>실행 중인 프로세스는 {@link Cleanups}에 올라가 Ctrl+C·TERM이면 하위 프로세스까지 꺼진다.
 * <li>{@link #timeout(Duration)}을 넘기면 하위 프로세스까지 끄고 종료 코드 {@link Exit#TIMEOUT}을 돌려준다.
 * </ul>
 */
public final class Proc {

    /**
     * 하위 JVM의 표준 출력·오류를 UTF-8로 쓰게 하는 옵션. Java는 출력이 콘솔이 아니면(파이프, 파일) OS의 기본 문자셋으로 쓴다: 한국어 Windows에서는 MS949라 podman·node가
     * UTF-8로 쓴 줄과 한 기록에 섞이고, 그 기록을 화면에 그대로 옮기면(tee) 깨진다. 리눅스·macOS의 기본 문자셋은 UTF-8이라 옵션이 있어도 같다.
     */
    public static final List<String> UTF8_OUTPUT = List.of("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8");

    /**
     * 개발 명령의 시작 스크립트({@code kasl-dev}, Windows는 {@code kasl-dev.bat}. 저장소의 {@code kasl-repo}·사이트의 {@code kasl}이 부른다)가
     * JVM 옵션으로 읽는 환경 변수.
     */
    static final String LAUNCHER_OPTS = "KASL_DEV_OPTS";

    private final List<String> command;
    private @Nullable Path dir;
    private final Map<String, @Nullable String> envChanges = new LinkedHashMap<>();
    private @Nullable String stdinText;
    private @Nullable Path stdinFile;
    private boolean stdinInherit;
    private Sink stdout = Sink.inherit();
    private Sink stderr = Sink.inherit();
    private boolean mergeStderr;
    private @Nullable Duration timeout;
    private @Nullable String label;
    private boolean newSession;
    private Cleanups cleanups = Cleanups.global();
    private @Nullable Duration stopGrace;
    private @Nullable Launcher launcher;

    private Proc(List<String> command) {
        if (command.isEmpty()) {
            throw new IllegalArgumentException("명령이 비어 있습니다");
        }
        this.command = List.copyOf(command);
    }

    public static Proc of(String... command) {
        return new Proc(Arrays.asList(command));
    }

    public static Proc of(List<String> command) {
        return new Proc(command);
    }

    /**
     * 이 도구와 같은 JDK·클래스패스로 다른 진입점을 띄운다. 실행 스크립트를 거치지 않아 OS와 상관없이 같다. 클래스패스는 명령줄 대신 환경 변수 {@code CLASSPATH}로 넘긴다(Windows의
     * 명령줄 길이 한도).
     *
     * @param mainClass
     *            진입점 클래스의 이름(예: {@code dev.isaacwell.kasl.devtools.KaslDevtools})
     */
    public static Proc java(String mainClass, List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable().toString());
        command.addAll(UTF8_OUTPUT);
        command.add(mainClass);
        command.addAll(args);
        return new Proc(command).env("CLASSPATH", System.getProperty("java.class.path", ""));
    }

    /**
     * 이 JDK로 실행 jar를 띄운다({@code java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar <jar> <인자…>}). 하위 JVM을 띄우는 곳은
     * 모두 이것이나 {@link #java(String, List)}를 쓴다({@link #UTF8_OUTPUT}).
     */
    public static Proc javaJar(Path jar, List<String> args) {
        return new Proc(javaJarCommand(jar, args));
    }

    /** {@link #javaJar(Path, List)}의 명령줄. 명령줄을 받는 곳(개발 실행의 프로세스 관리)에 준다. */
    public static List<String> javaJarCommand(Path jar, List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable().toString());
        command.addAll(UTF8_OUTPUT);
        command.add("-jar");
        command.add(jar.toString());
        command.addAll(args);
        return command;
    }

    /** 이 JVM의 {@code java} 실행 파일({@code java.home}/bin/java, Windows는 {@code java.exe}). */
    public static Path javaExecutable() {
        return Path.of(System.getProperty("java.home", ""), "bin", Os.isWindows() ? "java.exe" : "java");
    }

    /** 작업 폴더. 기본은 이 프로세스의 작업 폴더. */
    public Proc dir(Path directory) {
        this.dir = directory;
        return this;
    }

    /** 환경 변수를 더하거나 바꾼다. 나머지는 물려받는다. */
    public Proc env(String name, String value) {
        envChanges.put(name, value);
        return this;
    }

    public Proc env(Map<String, String> values) {
        envChanges.putAll(values);
        return this;
    }

    /** 물려받은 환경 변수를 지운다({@code env -u}). */
    public Proc envRemove(String name) {
        envChanges.put(name, null);
        return this;
    }

    /** 표준 입력으로 줄 글(UTF-8). bash의 {@code <<EOF}. 비밀 값을 명령줄 대신 넘길 때 쓴다. */
    public Proc stdin(String text) {
        this.stdinText = text;
        return this;
    }

    /** 표준 입력으로 줄 파일. bash의 {@code <"$file"}. */
    public Proc stdinFile(Path file) {
        this.stdinFile = file;
        return this;
    }

    /** 이 프로세스의 표준 입력을 그대로 넘긴다(사람이 입력하는 명령). */
    public Proc stdinInherit() {
        this.stdinInherit = true;
        return this;
    }

    public Proc stdout(Sink sink) {
        this.stdout = sink;
        return this;
    }

    public Proc stderr(Sink sink) {
        this.stderr = sink;
        return this;
    }

    /** 표준 오류를 표준 출력과 같은 곳으로 보낸다({@code 2>&1}). */
    public Proc mergeStderr() {
        this.mergeStderr = true;
        return this;
    }

    /** 표준 출력을 모은다. {@code $(…)}. 표준 오류는 그대로 둔다. 모은 바이트는 {@link ChildOutput}으로 읽는다(Windows의 MS949 출력). */
    public Proc capture() {
        return stdout(Sink.capture());
    }

    /** 표준 출력과 표준 오류를 모두 버린다({@code >/dev/null 2>&1}). */
    public Proc quiet() {
        return stdout(Sink.discard())
                .stderr(Sink.discard());
    }

    /** 시간 제한. 넘기면 하위 프로세스까지 끈다. */
    public Proc timeout(Duration limit) {
        this.timeout = limit;
        return this;
    }

    /** 알림에 쓸 명령의 표시. 인자에 비밀 값이 있거나 너무 길 때 준다. */
    public Proc label(String text) {
        this.label = text;
        return this;
    }

    /**
     * 새 세션(프로세스 그룹)에서 띄운다({@code setsid}). 터미널의 Ctrl+C가 이 프로세스에 바로 닿지 않고, 부른 쪽이 언제 어떻게 끌지 정한다(예: {@code check all}이
     * 단계마다 TERM을 보내고 정리를 기다린다). 리눅스에서 {@code setsid} 명령이 있을 때만 된다({@link #canStartNewSession()}). 그 밖에서는 그냥 띄운다. 프로세스
     * 번호는 같다({@code setsid}는 그룹을 이끄는 프로세스가 아니면 새로 띄우지 않고 그대로 실행한다).
     */
    public Proc newSession() {
        this.newSession = true;
        return this;
    }

    /** {@link #newSession()}이 되는가(리눅스이고 {@code setsid}가 있다). */
    public static boolean canStartNewSession() {
        return Os.isLinux() && Tools.has("setsid");
    }

    /** 실행 중 프로세스를 올릴 정리 목록. 기본은 {@link Cleanups#global()}. */
    public Proc cleanups(Cleanups target) {
        this.cleanups = target;
        return this;
    }

    /** 정리 목록이 이 프로세스를 끌 때 TERM 뒤 KILL까지 기다리는 시간. 주지 않으면 {@link Cleanups#processGrace()}. */
    public Proc stopGrace(Duration grace) {
        this.stopGrace = grace;
        return this;
    }

    /**
     * 이 명령을 다른 곳(예: 리눅스 검사 컨테이너)에서 돌린다. 띄울 때 명령·작업 폴더·바꾼 환경 변수를 {@link Launcher}가 그곳의 명령으로 바꾼다(작업 폴더와 환경 변수는 이 프로세스에 주지
     * 않는다). 출력·입력·시간 제한은 그대로다.
     */
    public Proc via(Launcher target) {
        this.launcher = target;
        return this;
    }

    /** 띄우고 끝날 때까지 기다린다. 실패해도 예외를 던지지 않는다(종료 코드를 본다). */
    public ProcResult run() {
        return start().waitFor();
    }

    /** 띄우고 기다린 뒤 실패면 {@link DevToolException}을 던진다({@code set -e}). */
    public ProcResult check() {
        return run().orThrow();
    }

    /** 띄우고 바로 돌아온다({@code cmd &}). 끝날 때 {@link Cleanups}가 끈다. */
    public RunningProc start() {
        List<String> wrapped = command;
        @Nullable
        Path workDir = dir;
        Map<String, @Nullable String> changes = envChanges;
        if (launcher != null) {
            Map<String, String> given = new LinkedHashMap<>();
            envChanges.forEach((name, value) -> {
                if (value != null) {
                    given.put(name, value);
                }
            });
            wrapped = launcher.wrap(command, dir, given);
            workDir = null;
            changes = Map.of();
        }
        List<String> resolved = Tools.resolveCommand(wrapped);
        if (newSession && canStartNewSession()) {
            List<String> detached = new ArrayList<>();
            detached.add("setsid");
            detached.addAll(resolved);
            resolved = detached;
        }
        WindowsCommandLine.requirePortable(resolved);
        ProcessBuilder builder = new ProcessBuilder(resolved);
        if (workDir != null) {
            builder.directory(workDir.toFile());
        }
        Map<String, String> environment = builder.environment();
        changes.forEach((name, value) -> {
            if (value == null) {
                environment.remove(name);
            } else {
                environment.put(name, value);
            }
        });
        String launcherOpts = launcherOpts(redirected(), environment.get(LAUNCHER_OPTS));
        if (launcherOpts != null) {
            environment.put(LAUNCHER_OPTS, launcherOpts);
        }
        if (stdinInherit) {
            builder.redirectInput(ProcessBuilder.Redirect.INHERIT);
        } else if (stdinFile != null) {
            builder.redirectInput(stdinFile.toFile());
        }
        builder.redirectOutput(redirectFor(stdout));
        if (mergeStderr) {
            builder.redirectErrorStream(true);
        } else {
            builder.redirectError(redirectFor(stderr));
        }
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new DevToolException(127, "명령을 실행하지 못했습니다: " + display() + " (" + e.getMessage() + ")");
        }
        Cleanups.Registration registration = cleanups.track(process.toHandle(), stopGrace);
        try {
            feedStdin(process);
        } catch (UncheckedIOException e) {
            // 프로세스가 입력을 다 읽지 않고 끝난 경우. 종료 코드로 판단한다
        }
        Pump out = Pump.start(process.getInputStream(), stdout, System.out);
        Pump err = mergeStderr ? Pump.none() : Pump.start(process.getErrorStream(), stderr, System.err);
        return new RunningProc(process, display(), out, err, timeout, registration, cleanups);
    }

    /** 출력이 이 프로세스의 출력이 아닌 곳(파일, 파이프)으로 가는가. */
    private boolean redirected() {
        return !(stdout instanceof Sink.Inherit) || (!mergeStderr && !(stderr instanceof Sink.Inherit));
    }

    /**
     * 하위 명령의 {@link #LAUNCHER_OPTS}. 출력을 이 도구가 받으면(파일, 파이프) 개발 명령의 JVM도 UTF-8로 쓰게 {@link #UTF8_OUTPUT}을 더한다. 개발 명령을 실행
     * 스크립트로 다시 부르는 곳(check all의 단계, 새 사이트 검사의 {@code ./kasl} 등)이 따로 챙기지 않아도 되게 여기서 한 번에 한다. 화면에 그대로 잇는 명령은 콘솔의 문자셋을
     * Java가 고르므로 건드리지 않는다.
     *
     * @param redirected
     *            출력이 파일·파이프로 가는가
     * @param current
     *            하위 명령이 받을 값(물려받았거나 명령에 준 것)
     * @return 하위 명령에 줄 값. 바꾸지 않으면 null
     */
    static @Nullable String launcherOpts(boolean redirected, @Nullable String current) {
        if (!redirected) {
            return null;
        }
        String base = current == null ? "" : current.strip();
        List<String> missing = new ArrayList<>();
        for (String option : UTF8_OUTPUT) {
            String name = option.substring(0, option.indexOf('=') + 1);
            if (!base.contains(name)) {
                missing.add(option);
            }
        }
        if (missing.isEmpty()) {
            return null;
        }
        return (base + " " + String.join(" ", missing)).strip();
    }

    String display() {
        return label != null ? label : String.join(" ", command);
    }

    private void feedStdin(Process process) {
        if (stdinInherit || stdinFile != null) {
            return;
        }
        try (OutputStream in = process.getOutputStream()) {
            if (stdinText != null) {
                in.write(stdinText.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ProcessBuilder.Redirect redirectFor(Sink sink) {
        return switch (sink) {
            case Sink.Inherit inherit -> ProcessBuilder.Redirect.INHERIT;
            case Sink.Discard discard -> ProcessBuilder.Redirect.DISCARD;
            case Sink.ToFile file -> {
                createParent(file.path());
                yield file.append()
                        ? ProcessBuilder.Redirect.appendTo(file.path()
                                .toFile())
                        : ProcessBuilder.Redirect.to(file.path()
                                .toFile());
            }
            case Sink.Capture capture -> ProcessBuilder.Redirect.PIPE;
            case Sink.Tee tee -> ProcessBuilder.Redirect.PIPE;
        };
    }

    private static void createParent(Path file) {
        Path parent = file.toAbsolutePath()
                .getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** 파이프로 받은 출력을 모으거나(capture) 화면과 파일에 함께 쓴다(tee). */
    static final class Pump {

        private final @Nullable Thread thread;
        private final ByteArrayOutputStream collected;

        private Pump(@Nullable Thread thread, ByteArrayOutputStream collected) {
            this.thread = thread;
            this.collected = collected;
        }

        static Pump none() {
            return new Pump(null, new ByteArrayOutputStream());
        }

        static Pump start(InputStream source, Sink sink, PrintStream console) {
            ByteArrayOutputStream collected = new ByteArrayOutputStream();
            return switch (sink) {
                case Sink.Capture capture -> new Pump(Thread.ofVirtual()
                        .start(() -> copy(source, collected, null)), collected);
                case Sink.Tee tee -> {
                    createParent(tee.path());
                    OutputStream file = openTee(tee);
                    yield new Pump(Thread.ofVirtual()
                            .start(() -> {
                                try (file) {
                                    copy(source, file, console);
                                } catch (IOException e) {
                                    // 파일 닫기 실패는 출력 손실뿐이라 넘어간다
                                }
                            }), collected);
                }
                default -> new Pump(null, collected);
            };
        }

        private static OutputStream openTee(Sink.Tee tee) {
            try {
                return tee.append()
                        ? Files.newOutputStream(tee.path(), StandardOpenOption.CREATE, StandardOpenOption.APPEND)
                        : Files.newOutputStream(tee.path());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static void copy(InputStream source, OutputStream target, @Nullable PrintStream console) {
            byte[] buffer = new byte[8192];
            try (source) {
                int read;
                while ((read = source.read(buffer)) >= 0) {
                    target.write(buffer, 0, read);
                    if (console != null) {
                        console.write(buffer, 0, read);
                        console.flush();
                    }
                }
            } catch (IOException e) {
                // 프로세스를 끄면 파이프가 닫힌다. 그때까지 받은 것만 남긴다
            }
        }

        String text() throws InterruptedException {
            if (thread != null) {
                thread.join();
            }
            return ChildOutput.decode(collected.toByteArray());
        }
    }
}
