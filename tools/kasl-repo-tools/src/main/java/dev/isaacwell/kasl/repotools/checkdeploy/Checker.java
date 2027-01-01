package dev.isaacwell.kasl.repotools.checkdeploy;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Launcher;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.repotools.ExecutableBits;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxFs;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;

/**
 * {@code check deploy} 실행 하나의 상태(출력, 실패 표시, 건너뛴 검사, 작업 폴더, 하위 프로세스에 줄 환경 변수)와 검사들이 함께 쓰는 도구.
 *
 * <p>
 * 파일은 두 곳에 있고 타입이 다르다.
 * <ul>
 * <li>{@link BoxPath}: 리눅스 검사 컨테이너의 볼륨에 있는 작업 폴더({@link #work()})와 컨테이너에 넣은 저장소 파일({@link #src}). 읽고 쓰기는 모두 이 클래스의 인스턴스
 * 메소드로 한다.
 * <li>{@link Path}: 이 PC의 파일. 저장소의 파일을 Java로만 읽는 규칙 검사(정적 메소드)와 이 PC의 기록 파일({@link #hostWork()})에만 쓴다.
 * </ul>
 * 이 PC의 경로가 컨테이너의 명령에 들어가면 컴파일에서 드러나고, 문자열로 들어가면 {@link LinuxBox}가 띄우기 전에 멈춘다.
 */
final class Checker {

    /** 견본 사이트 코드. */
    static final String SITE = "demo";

    /**
     * 컨테이너에 넣는 저장소의 폴더·파일(저장소 루트에 대한 상대 경로). {@link #src}는 이 안만 준다. 부트스트랩 SQL은 서버 도구 번들이 아니라 저장소에서 돌린 restore가 찾는 위치다.
     */
    static final List<String> SOURCES = List.of("infra/server",
            "backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql", OperatorChecks.DRIVE);

    private final Context context;
    private final PrintStream out;
    private final Path root;
    private final Path hostWork;
    private final BoxFs fs;
    private final @Nullable LinuxBox box;
    private final String noBoxReason;
    private final List<String> skipped = new ArrayList<>();
    private final Map<String, String> exported = new LinkedHashMap<>();
    /** 이 실행에서 준비해 본 이미지와 그 결과(빈 값이면 준비됨, 아니면 건너뛴 이유). 받기를 이미지마다 한 번만 해 본다. */
    private final Map<String, Optional<String>> images = new LinkedHashMap<>();
    private boolean failed;

    /**
     * @param hostWork
     *            이 PC의 작업 폴더(이 PC에서만 쓰는 기록 파일과 끝난 뒤 내려받은 작업 폴더의 사본)
     * @param fs
     *            작업 폴더가 있는 파일({@code box}가 있으면 그 파일 통로, 없으면 이 PC의 폴더로 흉내 낸 것)
     * @param box
     *            리눅스 검사 컨테이너. 없으면 리눅스 검사를 건너뛴다
     * @param noBoxReason
     *            컨테이너가 없는 이유(건너뛴 검사에 적는다)
     */
    Checker(Context context, Path hostWork, BoxFs fs, @Nullable LinuxBox box, String noBoxReason) {
        this.context = context;
        this.out = context.out();
        this.root = context.root();
        this.hostWork = hostWork;
        this.fs = fs;
        this.box = box;
        this.noBoxReason = noBoxReason;
    }

    Context context() {
        return context;
    }

    PrintStream out() {
        return out;
    }

    /** 이 PC의 저장소(Java로만 읽는다. 컨테이너의 명령에는 {@link #src}). */
    Path root() {
        return root;
    }

    /** 컨테이너 안의 작업 폴더. */
    BoxPath work() {
        return BoxPath.of(LinuxBox.WORK);
    }

    /** 이 PC의 작업 폴더(이 PC에서만 쓰는 기록 파일). 컨테이너의 명령에는 넘기지 않는다. */
    Path hostWork() {
        return hostWork;
    }

    BoxFs fs() {
        return fs;
    }

    /** 컨테이너에 넣은 저장소 파일의 경로({@value LinuxBox#SRC}{@code /<상대 경로>}). {@link #SOURCES} 밖의 파일은 컨테이너에 없으므로 멈춘다. */
    BoxPath src(String relative) {
        boolean inside = SOURCES.stream()
                .anyMatch(source -> relative.equals(source) || relative.startsWith(source + "/"));
        if (!inside) {
            throw new IllegalArgumentException("컨테이너에 넣지 않은 저장소 파일입니다(Checker.SOURCES에 더합니다): " + relative);
        }
        return BoxPath.of(LinuxBox.SRC)
                .resolve(relative);
    }

    /** 서버 bash 스크립트와 리눅스 도구를 돌릴 리눅스 검사 컨테이너가 있는가. */
    boolean linux() {
        return box != null;
    }

    /** 리눅스 검사 이미지의 이름. 검사용 Caddy를 소켓 활성화로 띄우는 컨테이너도 이 이미지로 띄운다. */
    String linuxImage() {
        return box().image();
    }

    private LinuxBox box() {
        if (box == null) {
            throw new IllegalStateException("리눅스 검사 컨테이너가 없습니다: " + noBoxReason);
        }
        return box;
    }

    boolean failed() {
        return failed;
    }

    List<String> skipped() {
        return List.copyOf(skipped);
    }

    /** 단계의 제목을 찍는다. */
    void step(String title) {
        out.print("\n== " + title + "\n");
        out.flush();
    }

    /** 실패를 찍고, 실행 전체를 실패로 표시한다. */
    void fail(String message) {
        out.println("실패: " + message);
        out.flush();
        failed = true;
    }

    void say(String line) {
        out.println(line);
        out.flush();
    }

    /** 건너뛴 검사로 적는다. 끝에 {@code SKIPPED: <검사>: (<이유>)} 줄로 낸다. */
    void skip(String check, String reason) {
        skipped.add(Skips.line(check, "(" + reason + ")"));
    }

    /** 리눅스 검사 컨테이너가 없어 돌리지 못한 검사(이유는 컨테이너가 없는 이유). */
    void skipLinuxOnly(String check) {
        skipped.add(Skips.line(check, "(" + noBoxReason + ")"));
    }

    /**
     * 검사에 쓰는 고정 이미지(버전과 다이제스트)를 이 PC의 Podman에 준비한다. 없으면 받는다. 한 실행에서 이미지마다 한 번만 받아 본다(네트워크가 없을 때 검사마다 기다리지 않게).
     *
     * @return 준비되면 null, 아니면 건너뛴 검사에 적을 이유(Podman이 없음, 또는 받지 못했을 때 Podman이 낸 오류의 마지막 줄)
     */
    @Nullable
    String pullImage(String image) {
        return images.computeIfAbsent(image, this::preparedImage)
                .orElse(null);
    }

    private Optional<String> preparedImage(String image) {
        return Optional.ofNullable(CheckImages.prepare(image, this::say));
    }

    /** 이 뒤에 부르는 하위 프로세스가 모두 받을 환경 변수를 정한다. */
    void export(String name, String value) {
        exported.put(name, value);
    }

    // --- 명령 ---

    /** 리눅스 검사 컨테이너에서 도는, 내보낸 환경 변수를 붙인 하위 프로세스. */
    Proc proc(String... command) {
        return proc(List.of(command));
    }

    Proc proc(List<String> command) {
        return proc(BoxIo.NONE, command);
    }

    /** 컨테이너 안의 작업 폴더·입출력 파일({@link BoxIo})을 정해 도는, 내보낸 환경 변수를 붙인 하위 프로세스. */
    Proc proc(BoxIo io, List<String> command) {
        return Proc.of(command)
                .env(exported)
                .via(box().launcher(io));
    }

    /**
     * 컨테이너 안의 작업 폴더·입출력 파일을 정하는 {@link Launcher}. {@code c.proc(…).via(c.io(BoxIo.NONE.bothTo(out)))}처럼 만든 하위 프로세스에 다시
     * 준다(준 환경 변수는 그대로다). 이 PC의 {@code Proc.dir}·{@code Sink.file}은 컨테이너의 작업 폴더에 닿지 않는다.
     */
    Launcher io(BoxIo io) {
        return box().launcher(io);
    }

    /** 리눅스 검사 컨테이너에서 도는 하위 프로세스(내보낸 환경 변수 없이). */
    Proc linuxProc(String... command) {
        return linuxProc(BoxIo.NONE, command);
    }

    Proc linuxProc(BoxIo io, String... command) {
        return Proc.of(command)
                .via(box().launcher(io));
    }

    /**
     * 이 PC의 Podman 명령({@code podman <인자…>}, ⑥의 실험 컨테이너). 다음 인자가 있으면 멈춘다.
     * <ul>
     * <li>큰따옴표: Windows의 Java는 인자 안의 큰따옴표를 이스케이프하지 않아 인자가 깨진다. {@code --format}의 Go 템플릿에 문자열을 쓸 때는 {@code `…`}로 감싼다.
     * <li>이 PC의 저장소·작업 폴더 경로: 볼륨은 {@link #mountArgs}로 마운트한다.
     * </ul>
     */
    Proc podman(String... args) {
        return podman(List.of(args));
    }

    Proc podman(List<String> args) {
        requireHostCommand(args, List.of(root.toAbsolutePath()
                .normalize()
                .toString(),
                hostWork.toAbsolutePath()
                        .normalize()
                        .toString()));
        List<String> command = new ArrayList<>();
        command.add("podman");
        command.addAll(args);
        return Proc.of(command);
    }

    /** {@link #podman}이 받지 않는 인자가 있으면 멈춘다: 큰따옴표, 이 PC의 저장소·작업 폴더 경로, Windows 경로. */
    static void requireHostCommand(List<String> args, List<String> hostPaths) {
        for (String arg : args) {
            if (arg.indexOf('"') >= 0) {
                throw new IllegalArgumentException(
                        "Podman 명령의 인자에 큰따옴표가 있습니다(Windows에서 깨집니다. Go 틀의 글자는 `…`로 씁니다): " + arg);
            }
            LinuxBox.requireBoxArgument(arg, hostPaths);
        }
    }

    /** 다른 컨테이너(⑥의 Caddy)에 작업 폴더 안의 폴더를 마운트하는 인자(볼륨의 하위 폴더). 리눅스 검사 컨테이너가 있을 때만 쓴다. */
    List<String> mountArgs(BoxPath folder, String target, boolean readOnly) {
        return box().mountArgs(folder, target, readOnly);
    }

    /** 리눅스 검사 컨테이너에 이 명령이 있는가. */
    boolean linuxHas(String tool) {
        return box().has(tool);
    }

    /** 리눅스 검사 컨테이너 안의 이 경로가 실행할 수 있는 파일인가. */
    boolean linuxExecutable(String path) {
        return box().isExecutable(path);
    }

    /** 리눅스 검사 컨테이너에서 권한 없는 사용자·네트워크 이름공간을 만들 수 있는가. */
    boolean canUnshare() {
        return box().canUnshare();
    }

    /** 리눅스 검사 컨테이너의 PATH 앞에 가짜 명령 폴더를 더한 환경 변수. */
    Map<String, String> pathWith(BoxPath bin) {
        return Map.of("PATH", bin + ":" + LinuxBox.PATH);
    }

    /** 모은 표준 출력과 표준 오류를 그대로 찍는다. */
    void print(ProcResult result) {
        out.print(result.stdout());
        out.flush();
        if (!result.stderr()
                .isEmpty()) {
            context.err()
                    .print(result.stderr());
            context.err()
                    .flush();
        }
    }

    /** 하위 프로세스를 돌리고 출력을 그대로 찍는다. 성공했는가. */
    boolean runShown(Proc proc) {
        ProcResult result = proc.capture()
                .stderr(Sink.capture())
                .run();
        print(result);
        return result.ok();
    }

    /** 하위 프로세스를 돌리고 출력을 버린다. 성공했는가. */
    boolean runQuiet(Proc proc) {
        return proc.quiet()
                .run()
                .ok();
    }

    // --- 컨테이너 안의 파일 ---

    String read(BoxPath file) {
        return new String(fs.readBytes(file), StandardCharsets.UTF_8);
    }

    byte[] readBytes(BoxPath file) {
        return fs.readBytes(file);
    }

    /** 파일의 줄들. 없거나 읽지 못하면 빈 목록. */
    List<String> lines(BoxPath file) {
        if (!isFile(file)) {
            return List.of();
        }
        try {
            return Texts.lines(read(file));
        } catch (UncheckedIOException e) {
            return List.of();
        }
    }

    /** 줄 전체가 {@code line}과 같은 줄이 있는가. */
    boolean hasLine(BoxPath file, String line) {
        return lines(file).contains(line);
    }

    /** 줄 전체가 {@code line}과 같은 줄의 수. */
    long countLine(BoxPath file, String line) {
        return lines(file).stream()
                .filter(line::equals)
                .count();
    }

    /** 정규식에 맞는 줄이 있는가. */
    boolean grep(BoxPath file, String regex) {
        return !matching(file, regex).isEmpty();
    }

    /** 정규식에 맞는 줄의 수. */
    int count(BoxPath file, String regex) {
        return matching(file, regex).size();
    }

    /** 정규식에 맞는 줄들. */
    List<String> matching(BoxPath file, String regex) {
        return matchingLines(lines(file), regex);
    }

    /** 이 글자가 든 줄이 있는가. */
    boolean contains(BoxPath file, String text) {
        return lines(file).stream()
                .anyMatch(line -> line.contains(text));
    }

    /** 검사 실패 메시지에 붙일 파일 내용: 없으면 "(파일 없음)", 있으면 줄을 {@code |}로 이은 것. */
    String describe(BoxPath file) {
        if (!isFile(file)) {
            return "(파일 없음: " + file.name() + ")";
        }
        return "[" + String.join(" | ", lines(file)) + "]";
    }

    /** 파일을 그대로 찍는다. 없으면 아무것도 하지 않는다. */
    void cat(BoxPath file) {
        if (isFile(file)) {
            out.print(read(file));
            out.flush();
        }
    }

    /** 있는가(링크는 따라간다). */
    boolean exists(BoxPath path) {
        return fs.kind(path, true) != BoxFs.Kind.NONE;
    }

    /** 보통 파일인가(링크는 따라간다). */
    boolean isFile(BoxPath path) {
        return fs.kind(path, true) == BoxFs.Kind.FILE;
    }

    /** 폴더인가(링크는 따라간다). */
    boolean isDirectory(BoxPath path) {
        return fs.kind(path, true) == BoxFs.Kind.DIRECTORY;
    }

    /** 폴더 안의 항목(정렬, 하위 폴더는 보지 않는다). 없으면 빈 목록. */
    List<BoxPath> list(BoxPath directory) {
        return fs.list(directory)
                .stream()
                .map(directory::resolve)
                .toList();
    }

    /** 폴더 아래의 보통 파일(링크는 따라가지 않는다, 정렬). */
    List<BoxPath> walkFiles(BoxPath directory) {
        return fs.walk(directory)
                .stream()
                .map(directory::resolve)
                .toList();
    }

    /** 파일을 쓴다(위 폴더가 없으면 만들고, 있으면 내용을 바꾼다). */
    void write(BoxPath file, String text) {
        fs.writeBytes(file, text.getBytes(StandardCharsets.UTF_8), false);
    }

    void writeBytes(BoxPath file, byte[] bytes) {
        fs.writeBytes(file, bytes, false);
    }

    /** 파일 끝에 덧붙인다. */
    void append(BoxPath file, String text) {
        fs.writeBytes(file, text.getBytes(StandardCharsets.UTF_8), true);
    }

    /** 실행할 수 있는 스크립트를 쓴다(권한 755). */
    void writeScript(BoxPath file, String text) {
        write(file, text);
        fs.chmod(file, "755");
    }

    /** 사이트 설정에서 {@code <이름>=}으로 시작하는 줄의 값을 바꾼다. */
    void setConfValue(BoxPath file, String name, String value) {
        List<String> lines = new ArrayList<>();
        for (String line : lines(file)) {
            lines.add(line.startsWith(name + "=") ? name + "=" + value : line);
        }
        write(file, String.join("\n", lines) + "\n");
    }

    void mkdirs(BoxPath... directories) {
        for (BoxPath directory : directories) {
            fs.mkdirs(directory);
        }
    }

    /** 파일이나 폴더를 통째로 지운다. 읽을 수 없게 권한을 잠근 폴더가 남았으면 먼저 푼다. */
    void delete(BoxPath path) {
        fs.delete(path);
    }

    /** 파일이 없으면 빈 파일을 만든다({@code touch}). */
    void touch(BoxPath file) {
        fs.touch(file);
    }

    /** 권한을 바꾼다. {@code mode}는 8진수다(예: {@code 000}, {@code 750}). */
    void chmod(BoxPath path, String mode) {
        fs.chmod(path, mode);
    }

    /** 파일의 권한(8진수). 없으면 빈 문자열. */
    String mode(BoxPath path) {
        return fs.mode(path);
    }

    /** 파일의 크기. 보통 파일이 아니면 0. */
    long size(BoxPath file) {
        return Math.max(0, fs.size(file));
    }

    /** 둘 다 보통 파일이고 내용이 같은가. */
    boolean sameContent(BoxPath a, BoxPath b) {
        return isFile(a) && isFile(b) && Arrays.equals(readBytes(a), readBytes(b));
    }

    /** 파일을 복사한다. */
    void copy(BoxPath source, BoxPath target) {
        fs.copy(source, target, false);
    }

    /** 폴더를 통째로 복사한다(권한을 그대로). */
    void copyTree(BoxPath source, BoxPath target) {
        fs.copyTree(source, target);
    }

    /** 옮긴다. 있으면 덮어쓰고, 대상의 폴더가 없으면 만든다. */
    void move(BoxPath from, BoxPath to) {
        fs.move(from, to);
    }

    /** {@code target}을 가리키는 심볼릭 링크를 만든다. */
    void symlink(BoxPath link, String target) {
        fs.symlink(link, target);
    }

    /** 이 PC의 파일이나 폴더(Java가 만든 것)를 컨테이너 안에 넣는다(권한은 리눅스·macOS는 그대로, Windows는 644). */
    void upload(Path host, BoxPath target) {
        try (Stream<Path> walk = Files.walk(host)) {
            for (Path path : walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .sorted()
                    .toList()) {
                String relative = LinuxBox.slashed(host.relativize(path));
                fs.put(target.resolve(relative), Files.readAllBytes(path), hostMode(path));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 넣는 파일의 권한: 리눅스·macOS는 이 PC의 실행 권한, Windows는 내용으로 정한다({@link ExecutableBits#byContent}). */
    private String hostMode(Path file) {
        boolean executable = Os.isPosix() ? Files.isExecutable(file) : ExecutableBits.byContent(root, file);
        return executable ? "755" : "644";
    }

    /** 컨테이너 안의 폴더를 이 PC의 폴더로 내려받는다(보통 파일만, 실패 내용을 이 PC에서 볼 수 있게). 있던 폴더는 지운다. */
    void download(BoxPath directory, Path host) {
        for (String note : download(fs, directory, host, Os.isWindows())) {
            out.println("참고: " + note);
        }
    }

    /** Windows의 파일 이름에 쓸 수 없는 글자. */
    private static final Pattern WINDOWS_RESERVED = Pattern.compile("[\\\\:*?\"<>|]");

    /**
     * {@link #download(BoxPath, Path)}의 본문. 파일마다 따로 받아, 한 파일이 실패해도 나머지를 받는다. Windows에서 쓸 수 없는 글자({@code \}, {@code :}
     * 등. 예: systemd의 {@code \x2d})가 든 이름은 그 글자를 {@code %XX}로 바꿔 쓴다. 바꾼 이름과 받지 못한 파일은 알림으로 돌려준다.
     */
    static List<String> download(BoxFs fs, BoxPath directory, Path host, boolean windows) {
        FileOps.deleteRecursively(host);
        List<String> notes = new ArrayList<>();
        for (String relative : fs.walk(directory)) {
            String local = windows ? windowsName(relative) : relative;
            try {
                Path target = host;
                for (String part : local.split("/", -1)) {
                    target = target.resolve(part);
                }
                byte[] bytes = fs.readBytes(directory.resolve(relative));
                Files.createDirectories(target.getParent());
                Files.write(target, bytes);
                if (!local.equals(relative)) {
                    notes.add("이 PC에서 쓸 수 없는 글자가 든 이름을 바꿔 받았습니다: " + relative + " → " + local);
                }
            } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
                // 읽을 수 없게 잠근 파일(chmod 000)과 이 PC에서 쓸 수 없는 이름(InvalidPathException)은 건너뛰고 나머지를 받는다
                notes.add("받지 못한 파일: " + relative + " (" + e.getClass()
                        .getSimpleName() + ")");
            }
        }
        return notes;
    }

    /** 경로의 각 이름에서 Windows가 받지 않는 글자를 {@code %XX}로. */
    static String windowsName(String relative) {
        Matcher matcher = WINDOWS_RESERVED.matcher(relative);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(out, String.format(Locale.ROOT, "%%%02X", (int) matcher.group()
                    .charAt(0)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    // --- 이 PC의 파일(저장소를 Java로 읽는 규칙 검사, 이 PC의 기록 파일) ---

    static String read(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 파일의 줄들. 없거나 읽지 못하면 빈 목록. */
    static List<String> lines(Path file) {
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            return Texts.lines(read(file));
        } catch (UncheckedIOException e) {
            return List.of();
        }
    }

    /** 줄 전체가 {@code line}과 같은 줄이 있는가. */
    static boolean hasLine(Path file, String line) {
        return lines(file).contains(line);
    }

    /** 정규식에 맞는 줄이 있는가. */
    static boolean grep(Path file, String regex) {
        return !matchingLines(lines(file), regex)
                .isEmpty();
    }

    /** 정규식에 맞는 줄들. */
    static List<String> matching(Path file, String regex) {
        return matchingLines(lines(file), regex);
    }

    /** 이 글자가 든 줄이 있는가. */
    static boolean contains(Path file, String text) {
        return lines(file).stream()
                .anyMatch(line -> line.contains(text));
    }

    /** 폴더 안의 항목(정렬, 하위 폴더는 보지 않는다). 없으면 빈 목록. */
    static List<Path> list(Path directory) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 이 PC의 기록 파일을 그대로 찍는다. 없으면 아무것도 하지 않는다. */
    void catLocal(Path file) {
        if (Files.isRegularFile(file)) {
            out.print(read(file));
            out.flush();
        }
    }

    /** 이 PC의 기록 파일을 쓴다(있으면 내용을 바꾼다). */
    static void writeLocal(Path file, String text) {
        try {
            Path parent = file.toAbsolutePath()
                    .getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void mkdirs(Path... directories) {
        try {
            for (Path directory : directories) {
                Files.createDirectories(directory);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void delete(Path path) {
        FileOps.deleteRecursively(path);
    }

    /** 정규식에 맞는 줄. */
    static List<String> matchingLines(List<String> lines, String regex) {
        Pattern pattern = Pattern.compile(regex);
        return lines.stream()
                .filter(line -> pattern.matcher(line)
                        .find())
                .toList();
    }
}
