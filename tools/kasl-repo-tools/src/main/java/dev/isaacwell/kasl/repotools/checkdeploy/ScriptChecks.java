package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;

/**
 * ③ 셸 스크립트: 문법(bash -n, sh -n)과 shellcheck, 서버 접속기록의 실행자 판정, sudo 규칙, 예상 밖의 비밀번호 없는 sudo 찾기, 호스트 알림 메일의 이스케이프.
 */
final class ScriptChecks {

    /** 서버를 만들 때 넣는 시작 스크립트. 본문을 here 문서에 담아 bash로 실행한다. */
    static final String USER_DATA = "infra/server/server/user-data.sh";
    static final String USER_DATA_MARK = "KASL_USER_DATA";

    /** 검사 도구 이미지 목록(저장소 루트에서). shellcheck의 버전과 다이제스트를 여기서 고정한다. */
    static final String CHECK_IMAGES = CheckImages.FILE;
    private static final Pattern SUDO_ENV = Pattern.compile("sudo[^|#]*\\senv\\s|\\$\\{KASL_INVOKER:-");
    /** {@code KASL_이름=}·{@code KASL_이름+=}·{@code KASL_이름[…]=}. 앞에 낱말이나 달러 기호·여는 중괄호가 붙으면 정하는 것이 아니다. */
    private static final Pattern KASL_ASSIGNMENT = Pattern
            .compile("(?<![\\w${])(KASL_[A-Z0-9_]+)(?:\\[[^\\]]*])?\\+?=");
    /** 대비 없이 쓰는 {@code $KASL_이름}(1)과 {@code ${KASL_이름…}}(2). {@code ${이름:-…}}·{@code ${이름:?}}·{@code ${이름+…}}는 뺀다. */
    private static final Pattern KASL_USE = Pattern
            .compile("\\$(?:(KASL_[A-Z0-9_]+)|\\{[#!]?(KASL_[A-Z0-9_]+)(?![A-Z0-9_])(?:\\[[^\\]]*])?+(?!:?[-+=?]))");
    private static final Pattern PIPE_QUIET_GREP = Pattern
            .compile("(?<!\\|)\\|(?!\\|)\\s*grep\\s+(?:-[A-Za-z]*[qm]|--quiet|--silent|--max-count)");
    /** sudo-rs와 함께 깔린 원조 sudo의 visudo(Ubuntu의 대안 이름). */
    private static final String OLD_VISUDO = "/usr/sbin/visudo.ws";
    private static final Pattern SHEBANG = Pattern.compile("^#!.*\\b(ba)?sh\\b");

    private final Checker c;
    private final Path root;

    ScriptChecks(Checker checker) {
        this.c = checker;
        this.root = checker.root();
    }

    void run() {
        c.step("③ 셸 스크립트");
        List<String> scripts = shellScripts(root);
        if (c.linux()) {
            // 서버 번들 밖의 파일(scripts, 실행 스크립트)도 있어 내용을 컨테이너의 작업 폴더에 같은 상대 경로로 넣고 본다(오류에 상대 경로가 찍힌다)
            BoxPath syntax = c.work()
                    .resolve("syntax");
            c.delete(syntax);
            for (String script : scripts) {
                List<String> lines = Checker.lines(root.resolve(script));
                String first = lines.isEmpty() ? "" : lines.getFirst();
                String shell = first.contains("bash") ? "bash" : "sh";
                c.writeBytes(syntax.resolve(script), readBytes(root.resolve(script)));
                if (!c.runShown(c.linuxProc(BoxIo.NONE.in(syntax), shell, "-n", script))) {
                    c.fail(shell + " -n " + script);
                }
            }
            BoxPath body = syntax.resolve("user-data-body.sh");
            c.write(body, userDataBody(Checker.lines(root.resolve(USER_DATA))));
            if (!c.runShown(c.linuxProc(BoxIo.NONE.in(syntax), "bash", "-n", "user-data-body.sh"))) {
                c.fail("bash -n " + USER_DATA + "의 본문");
            }
            c.say("문법 확인: " + scripts.size() + "개와 시작 스크립트의 본문");
            c.delete(syntax);
        } else {
            c.skipLinuxOnly("셸 문법(bash -n, sh -n)");
        }
        shellcheck(scripts);
        pipeIntoQuietGrep(scripts);
        undefinedVariables(scripts);
        lineEndings(scripts);
        if (c.linux()) {
            invoker();
        }
        sudoEnv();
        sudoers();
        if (c.linux()) {
            nopasswd();
            alertMail();
        } else {
            c.skipLinuxOnly("서버 스크립트를 돌려 보는 검사(③의 실행자 판정·알림 메일, ⑧, ⑨-2, ⑩)");
        }
    }

    /**
     * 셸 스크립트의 줄 끝이 LF인지. CR이 남으면 서버(와 리눅스 검사 컨테이너)의 bash가 {@code $'\r': command not found}로 멈춘다. 저장소는
     * {@code .gitattributes}의 {@code eol=lf}로 받지만, Windows에서 git 설정이나 편집기가 CRLF로 바꿔 둔 사본을 먼저 알린다.
     */
    private void lineEndings(List<String> scripts) {
        List<String> crlf = crlfFiles(root, scripts);
        if (crlf.isEmpty()) {
            return;
        }
        crlf.forEach(c::say);
        c.fail("셸 스크립트의 줄 끝에 CR이 있습니다(서버의 bash가 멈춥니다): git add --renormalize . 로 .gitattributes의 eol=lf를 다시 적용하세요");
    }

    /** 줄 끝에 CR이 든 파일(저장소 루트에 대한 상대 경로). */
    static List<String> crlfFiles(Path root, List<String> files) {
        List<String> found = new ArrayList<>();
        for (String file : files) {
            Path path = root.resolve(file);
            try {
                if (Files.isRegularFile(path) && new String(Files.readAllBytes(path), StandardCharsets.ISO_8859_1)
                        .contains("\r\n")) {
                    found.add(file);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return found;
    }

    /**
     * 검사할 셸 스크립트(저장소 루트에 대한 상대 경로, {@code /}로 나눔, 정렬). {@code scripts}·{@code infra/server} 아래에서 셸 shebang 줄이 있는 파일, 두
     * 폴더 밖의 실행 스크립트({@link #LAUNCHERS}. 있고 셸 shebang이 있을 때), 서버 도구가 읽는 파일({@link #LIBRARIES})이다.
     */
    static List<String> shellScripts(Path root) {
        List<String> found = new ArrayList<>();
        for (String top : List.of("scripts", "infra/server")) {
            Path start = root.resolve(top);
            if (!Files.isDirectory(start)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(start)) {
                for (Path path : walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .toList()) {
                    if (hasShebangLine(path)) {
                        found.add(root.relativize(path)
                                .toString()
                                .replace('\\', '/'));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        for (String launcher : LAUNCHERS) {
            Path path = root.resolve(launcher);
            if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && hasShebangLine(path)) {
                found.add(launcher);
            }
        }
        found.sort(null);
        found.addAll(LIBRARIES);
        return found;
    }

    /** 서버 도구가 읽는 셸 파일(shebang이 없다). */
    static final List<String> LIBRARIES = List.of("infra/server/lib/common.sh",
            "infra/server/lib/deploy-blue-green.sh");

    /** 폴더 밖에 따로 있는 셸 실행 스크립트. */
    static final List<String> LAUNCHERS = List.of("kasl-repo", "gradlew", Workspace.SITE_TEMPLATE + "/kasl",
            Workspace.SITE_TEMPLATE + "/gradlew");

    private static byte[] readBytes(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean hasShebangLine(Path path) {
        try {
            String text = new String(Files.readAllBytes(path), StandardCharsets.ISO_8859_1);
            for (String line : Texts.lines(text)) {
                if (SHEBANG.matcher(line)
                        .find()) {
                    return true;
                }
            }
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * shellcheck는 고정한 이미지({@link #CHECK_IMAGES})로만 돌린다. 이 PC에 깔린 shellcheck는 쓰지 않는다: 버전이 다르면 경고가 달라 OS·PC마다 결과가 다르다.
     * 이미지가 없으면 받고, 받지 못했을 때만 건너뛴 검사로 적는다.
     */
    private void shellcheck(List<String> scripts) {
        String image = shellcheckImage(root.resolve(CHECK_IMAGES));
        String missing = c.pullImage(image);
        if (missing != null) {
            c.skip("shellcheck", missing);
            return;
        }
        // Checker.podman을 거치지 않는 허용된 예외(CheckDeployRulesTest의 ALLOWED): 저장소를 읽기 전용으로 붙여 읽기만 한다(권한을 보지 않는다)
        List<String> command = new ArrayList<>(List.of("podman", "run", "--rm", "--name",
                "kasl-dev-shellcheck-" + RunId.current(), "--network", "none", "--security-opt", "label=disable",
                "--volume", root + ":/mnt:ro", "--workdir", "/mnt", image));
        command.addAll(List.of("--format=gcc", "--external-sources", "--source-path=SCRIPTDIR"));
        command.addAll(scripts);
        if (!c.runShown(Proc.of(command))) {
            c.fail("shellcheck");
        }
        // 시작 스크립트의 본문은 here 문서 안에 있어 위의 검사가 글자로만 본다. 꺼내서 표준 입력으로 준다
        List<String> body = List.of("podman", "run", "--rm", "--interactive", "--name",
                "kasl-dev-shellcheck-" + RunId.current(), "--network", "none", image, "--format=gcc", "--shell=bash",
                "-");
        if (!c.runShown(Proc.of(body)
                .stdin(userDataBody(Checker.lines(root.resolve(USER_DATA)))))) {
            c.fail("shellcheck: " + USER_DATA + "의 본문(줄 번호는 본문의 첫 줄부터)");
        }
    }

    /** 시작 스크립트의 here 문서({@value #USER_DATA_MARK})에 든 본문. 없으면 멈춘다. */
    static String userDataBody(List<String> lines) {
        int start = lines.indexOf("cat >\"$kasl_script\" <<'" + USER_DATA_MARK + "'");
        int end = lines.indexOf(USER_DATA_MARK);
        if (start < 0 || end <= start) {
            throw DevToolException.fail("오류: " + USER_DATA + "에서 본문(" + USER_DATA_MARK + ")을 찾지 못했습니다");
        }
        return String.join("\n", lines.subList(start + 1, end)) + "\n";
    }

    /** 검사 도구 이미지 목록의 shellcheck 이미지를 다이제스트로({@code docker.io/koalaman/shellcheck@sha256:…}). 없거나 고정되지 않았으면 멈춘다. */
    static String shellcheckImage(Path checkImages) {
        return CheckImages.image(checkImages, "IMAGE_SHELLCHECK");
    }

    /** 서버 접속기록의 실행자: sudo가 넣은 SUDO_USER만 믿고, 호출자가 준 KASL_INVOKER는 읽지 않는다. */
    private void invoker() {
        String me = c.linuxProc("id", "-un")
                .capture()
                .run()
                .out();
        check(invoker(Map.of()).equals(me), "kasl_invoker: sudo 없이 부르면 지금 사용자여야 합니다");
        check(invoker(Map.of("KASL_INVOKER", "alice")).equals(me), "kasl_invoker: 호출자가 준 KASL_INVOKER를 믿었습니다");
        check(invoker(Map.of("SUDO_USER", "root", "SUDO_UID", "0")).equals("root"),
                "kasl_invoker: sudo가 넣은 SUDO_USER를 쓰지 않았습니다");
        check(invoker(ordered("SUDO_USER", "root", "SUDO_UID", "0", "KASL_INVOKER", "alice")).equals("root"),
                "kasl_invoker: KASL_INVOKER가 SUDO_USER를 덮었습니다");
        check(invoker(Map.of("SUDO_USER", "root", "SUDO_UID", "54321")).equals(me),
                "kasl_invoker: SUDO_UID가 그 계정의 것이 아닌데 믿었습니다");
        check(invoker(Map.of("SUDO_USER", "root")).equals(me), "kasl_invoker: SUDO_UID 없이 SUDO_USER를 믿었습니다");
        check(invoker(Map.of("SUDO_USER", "root action=forged", "SUDO_UID", "0")).equals(me),
                "kasl_invoker: 이름의 모양이 아닌 값을 믿었습니다");
        check(invoker(Map.of("SUDO_USER", "root\nsite=x user=forged", "SUDO_UID", "0")).equals(me),
                "kasl_invoker: 줄바꿈이 든 값을 믿었습니다");
        c.say("실행자 판정(kasl_invoker): 8가지 경우 확인");
    }

    /**
     * 파이프 끝의 {@code grep -q}·{@code grep -m}을 막는다. grep이 먼저 끝나면 앞 명령이 남은 줄을 쓰다 SIGPIPE(141)로 죽고,
     * {@code set -o pipefail} 아래에서는 찾은 것을 "없다"고 판정한다. 부하가 있을 때만 드물게 드러나므로 글자로 막는다. 목록은 {@code kasl_in_list}, 명령의 출력은
     * {@code grep -q … < <(명령)}으로 받는다.
     */
    private void pipeIntoQuietGrep(List<String> scripts) {
        List<String> found = pipeIntoQuietGrep(root, scripts);
        if (found.isEmpty()) {
            c.say("파이프 끝의 grep -q·-m: 없음");
        } else {
            found.forEach(c::say);
            c.fail("파이프 끝에 grep -q·-m이 있습니다(pipefail 아래 SIGPIPE 경쟁. kasl_in_list 또는 grep -q … < <(명령)으로 바꾸세요)");
        }
    }

    /**
     * {@link #pipeIntoQuietGrep(List)}의 판정: {@code pipefail}을 쓰는 스크립트와 그것들이 읽는 common.sh에서, 주석이 아닌 줄의 파이프 뒤
     * {@code grep -q}·{@code -m}을 {@code 경로:줄:내용}으로 모은다({@code ||}는 파이프가 아니다).
     */
    static List<String> pipeIntoQuietGrep(Path root, List<String> scripts) {
        List<String> found = new ArrayList<>();
        for (String script : scripts) {
            List<String> lines = Checker.lines(root.resolve(script));
            if (!LIBRARIES.contains(script) && lines.stream()
                    .noneMatch(line -> line.contains("pipefail"))) {
                continue;
            }
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (!line.strip()
                        .startsWith("#")
                        && PIPE_QUIET_GREP.matcher(line)
                                .find()) {
                    found.add(script + ":" + (i + 1) + ":" + line);
                }
            }
        }
        return found;
    }

    /**
     * 정해지지 않은 {@code KASL_*} 변수를 막는다. {@code set -u} 아래에서 그 줄에 닿으면 스크립트가 멈추는데, 드문 분기에 있으면 실제로 닿을 때까지 드러나지 않는다.
     * shellcheck는 대문자 변수를 환경 변수로 보아 알리지 않는다(SC2154는 소문자 변수만 본다).
     */
    private void undefinedVariables(List<String> scripts) {
        List<String> found = undefinedVariables(root, scripts);
        if (found.isEmpty()) {
            c.say("정해지지 않은 KASL_* 변수: 없음");
        } else {
            found.forEach(c::say);
            c.fail("그 스크립트에도 common.sh에도 정하지 않은 KASL_* 변수를 씁니다(set -u로 멈춥니다. 환경에서 받는 값이면 ${이름:?}나 ${이름:-기본값}으로 쓰세요)");
        }
    }

    /**
     * {@link #undefinedVariables(List)}의 판정: {@code infra/server}의 스크립트에서, 그 스크립트에도 common.sh에도 {@code 이름=}이 없는데
     * {@code ${이름:-…}}·{@code ${이름:?}} 같은 대비 없이 쓰는 {@code KASL_*}를 {@code 경로:줄:이름}으로 모은다. 주석 줄은 보지 않는다.
     */
    static List<String> undefinedVariables(Path root, List<String> scripts) {
        String common = "infra/server/lib/common.sh";
        Set<String> shared = assignedVariables(Checker.lines(root.resolve(common)));
        List<String> found = new ArrayList<>();
        for (String script : scripts) {
            if (!script.startsWith("infra/server/")) {
                continue;
            }
            List<String> lines = Checker.lines(root.resolve(script));
            Set<String> known = assignedVariables(lines);
            if (LIBRARIES.contains(script) || lines.stream()
                    .anyMatch(line -> line.contains("source ") && line.contains("common.sh"))) {
                known.addAll(shared);
            }
            for (int i = 0; i < lines.size(); i++) {
                if (isComment(lines.get(i))) {
                    continue;
                }
                Matcher use = KASL_USE.matcher(lines.get(i));
                while (use.find()) {
                    String name = use.group(1) == null ? use.group(2) : use.group(1);
                    if (!known.contains(name)) {
                        found.add(script + ":" + (i + 1) + ":" + name);
                    }
                }
            }
        }
        return found;
    }

    private static Set<String> assignedVariables(List<String> lines) {
        Set<String> names = new HashSet<>();
        for (String line : lines) {
            Matcher assignment = KASL_ASSIGNMENT.matcher(line);
            while (!isComment(line) && assignment.find()) {
                names.add(assignment.group(1));
            }
        }
        return names;
    }

    private static boolean isComment(String line) {
        return line.strip()
                .startsWith("#");
    }

    private void sudoEnv() {
        // sudo 규칙은 도구 경로만 허락한다: env를 끼워 다시 부르거나 호출자의 KASL_INVOKER를 읽는 곳이 없어야 한다
        // (운영자가 부르는 도구만 본다. root로 도는 server-check의 sudo는 이 규칙과 관계없다)
        List<String> found = grepTree(root,
                List.of("infra/server/lib", "infra/server/tools", "infra/server/restore"),
                SUDO_ENV);
        if (!found.isEmpty()) {
            found.forEach(c::say);
            c.fail("sudo로 env를 끼워 부르거나 호출자의 KASL_INVOKER를 읽는 곳이 있습니다");
        }
    }

    private static Map<String, String> ordered(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private void check(boolean ok, String message) {
        if (!ok) {
            c.fail(message);
        }
    }

    /**
     * 주어진 환경 변수만으로 {@code kasl_invoker}(common.sh)를 돌려 실행자로 판정한 이름을 받는다. 물려받은
     * {@code SUDO_USER}·{@code SUDO_UID}·{@code KASL_INVOKER}는 지운다.
     */
    private String invoker(Map<String, String> values) {
        Proc proc = c
                .proc("bash", "-c", "source \"$1\" && kasl_invoker", "_", c.src("infra/server/lib/common.sh")
                        .toString())
                .envRemove("SUDO_USER")
                .envRemove("SUDO_UID")
                .envRemove("KASL_INVOKER")
                .env(values);
        return proc.capture()
                .run()
                .out();
    }

    /** 정규식에 맞는 줄을 {@code 경로:줄:내용}으로 모은다. 경로는 저장소 루트에 대한 상대 경로고, 폴더면 그 아래를 모두, 파일이면 그 파일만 본다. 없는 경로는 건너뛴다. */
    static List<String> grepTree(Path root, List<String> tops, Pattern pattern) {
        List<String> found = new ArrayList<>();
        for (String top : tops) {
            Path start = root.resolve(top);
            if (!Files.exists(start)) {
                continue;
            }
            List<Path> files;
            try (Stream<Path> walk = Files.walk(start)) {
                files = walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .sorted()
                        .toList();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            for (Path file : files) {
                List<String> lines = Checker.lines(file);
                for (int i = 0; i < lines.size(); i++) {
                    if (pattern.matcher(lines.get(i))
                            .find()) {
                        found.add(root.relativize(file)
                                .toString()
                                .replace('\\', '/') + ":" + (i + 1) + ":" + lines.get(i));
                    }
                }
            }
        }
        return found;
    }

    /** sudoers는 마지막에 맞는 규칙을 쓴다: 운영자의 NOPASSWD 규칙이 root 작업 운영자의 일반 규칙보다 뒤에 있어야 한다. */
    private void sudoers() {
        Path sudoers = root.resolve("infra/server/host/etc/sudoers-kasl");
        List<Integer> general = new ArrayList<>();
        List<Integer> nopasswd = new ArrayList<>();
        List<String> lines = Checker.lines(sudoers);
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i)
                    .equals("%kasl-admin ALL=(ALL) ALL")) {
                general.add(i + 1);
            }
            if (lines.get(i)
                    .startsWith("%kasl-operator ALL=(kasl) NOPASSWD:")) {
                nopasswd.add(i + 1);
            }
        }
        if (general.size() == 1 && nopasswd.size() == 1 && nopasswd.getFirst() > general.getFirst()) {
            c.say("sudoers: NOPASSWD 규칙이 일반 규칙 뒤에 있습니다");
        } else {
            c.fail("sudoers-kasl: NOPASSWD 규칙이 kasl-admin의 일반 규칙보다 뒤에 있어야 적용됩니다");
        }
        if (!c.linux()) {
            c.skipLinuxOnly("visudo --check");
            return;
        }
        BoxPath boxSudoers = c.src("infra/server/host/etc/sudoers-kasl");
        // Ubuntu 26.04 서버의 sudo는 sudo-rs다. 원조 sudo가 받는 설정(Defaults logfile 등)을 sudo-rs의 visudo --check는 실패로
        // 보고 server-setup이 멈추므로 둘 다로 본다. 둘이 함께 깔린 컨테이너에서 visudo는 sudo-rs의 것이라 이름으로 부른다
        if (c.linuxHas("visudo-rs")) {
            if (c.runShown(c.linuxProc("visudo-rs", "--check", "--file", boxSudoers.toString()))) {
                c.say("sudoers: sudo-rs의 visudo --check 통과");
            } else {
                c.fail("visudo --check sudoers-kasl (sudo-rs, 서버의 sudo)");
            }
        } else {
            c.fail("리눅스 검사 컨테이너에 sudo-rs(visudo-rs)가 없습니다: 서버와 같은 sudo로 sudoers를 볼 수 없습니다");
        }
        if (c.linuxExecutable(OLD_VISUDO)) {
            if (c.runShown(c.linuxProc(OLD_VISUDO, "--check", "--quiet", "--file", boxSudoers.toString()))) {
                c.say("sudoers: 옛 sudo의 visudo --check 통과");
            } else {
                c.fail("visudo --check sudoers-kasl (옛 sudo)");
            }
        } else {
            c.skip("visudo --check (옛 sudo)", "리눅스 검사 컨테이너에 " + OLD_VISUDO + "가 없습니다");
        }
    }

    /**
     * 예상 밖의 비밀번호 없는 sudo 찾기({@code kasl_nopasswd_findings}). sudoers 폴더는 지어낸 것으로, {@code sudo -l -U}와
     * {@code getent passwd}는 정해 둔 출력을 내는 가짜로 바꿔 함수를 그대로 돌린다. 기준대로인 서버에서는 아무것도 찍지 않아야 한다. 클라우드가 넣는 규칙(ubuntu, ssm-user)과
     * 운영자의 도구 규칙 밖의 것은 모두 찍어야 한다.
     */
    private void nopasswd() {
        BoxPath work = c.work()
                .resolve("nopasswd");
        c.delete(work);
        BoxPath dir = work.resolve("sudoers.d");
        BoxPath listings = work.resolve("sudo-l");
        c.mkdirs(work.resolve("bin"), dir, listings);
        Path shipped = root.resolve("infra/server/host/etc/sudoers-kasl");
        BoxPath main = work.resolve("sudoers");
        c.writeScript(work.resolve("bin/sudo"),
                "#!/bin/sh\n[ \"$1 $2\" = \"-l -U\" ] || exit 2\ncat \"" + listings + "/$3\" 2>/dev/null\n");
        c.writeScript(work.resolve("bin/getent"),
                "#!/bin/sh\n[ \"$1\" = passwd ] && exec cat \"" + work.resolve("passwd")
                        + "\"\n[ \"$2\" = kasl-operator ] && echo 'kasl-operator:x:1010:kim,lee'\n");
        c.write(work.resolve("passwd"), """
                root:x:0:0:root:/root:/bin/bash
                ubuntu:x:1000:1000::/home/ubuntu:/bin/bash
                kim:x:20000:20000::/home/kim:/bin/bash
                lee:x:20001:20001::/home/lee:/bin/bash
                kasl:x:1002:1002::/home/kasl:/usr/sbin/nologin
                rescue:x:1003:1003::/home/rescue:/bin/bash
                ssm-user:x:1004:1004::/home/ssm-user:/bin/sh
                """);
        // 기준대로인 서버: 주석 속의 NOPASSWD, 규칙을 비운 SSM 파일, 서버 도구 번들과 같은 kasl 규칙
        c.write(main, "# 예: user ALL=(ALL) NOPASSWD: ALL\n%sudo ALL=(ALL:ALL) ALL\n@includedir /etc/sudoers.d\n");
        c.copy(c.src("infra/server/host/etc/sudoers-kasl"), dir.resolve("kasl"));
        c.write(dir.resolve("ssm-agent-users"), "#User rules for ssm-user\n");
        List<String> shippedTools = nopasswdTools(shipped);
        List<String> listedTools = operatorNopasswdTools();
        if (shippedTools.isEmpty() || !shippedTools.equals(listedTools) || shippedTools.contains("kasl-shell")
                || shippedTools.contains("kasl-db")) {
            c.fail("sudoers-kasl의 NOPASSWD 도구 " + shippedTools + "와 common.sh의 KASL_OPERATOR_NOPASSWD_TOOLS "
                    + listedTools
                    + "가 다르거나 kasl-shell·kasl-db가 들어 있습니다");
        } else {
            c.say("비밀번호 없는 도구: sudoers-kasl과 server-check의 허용 목록이 같습니다(" + shippedTools.size()
                    + "개, kasl-shell·kasl-db 없음)");
        }
        // sudo -l이 보여 주는 형식: 번들의 도구를 모두 한 줄에
        String operatorTools = "    (kasl) NOPASSWD: " + String.join(", ", shippedTools.stream()
                .map(tool -> "/opt/kasl/tools/" + tool)
                .toList()) + "\n";
        c.write(listings.resolve("root"),
                "User root may run the following commands on host:\n    (ALL) NOPASSWD: ALL\n");
        // kim은 root 작업까지, lee는 서비스 작업만
        c.write(listings.resolve("kim"),
                "User kim may run the following commands on host:\n    (ALL) ALL\n" + operatorTools);
        c.write(listings.resolve("lee"), "User lee may run the following commands on host:\n" + operatorTools);
        c.write(listings.resolve("rescue"),
                "User rescue may run the following commands on host:\n    (ALL) ALL\n");
        c.write(listings.resolve("kasl"), "User kasl is not allowed to run sudo on host.\n");
        String clean = nopasswdFindings(work, main, dir);
        if (!clean.isEmpty()) {
            c.fail("kasl_nopasswd_findings: 기준대로인 서버에서 문제를 찍었습니다: " + clean);
        }
        // 클라우드가 넣은 규칙과 운영자의 도구 규칙 밖의 것
        c.write(dir.resolve("90-cloud-init-users"), "# cloud-init\nubuntu ALL=(ALL) NOPASSWD:ALL\n");
        c.write(dir.resolve("ssm-agent-users"), "# User rules for ssm-user\nssm-user ALL=(ALL) NOPASSWD:ALL\n");
        c.append(main, "#1004 ALL=(ALL) NOPASSWD: ALL\n");
        c.append(dir.resolve("kasl"), "kim ALL=(ALL) NOPASSWD: /usr/bin/apt-get\n");
        c.write(listings.resolve("ubuntu"),
                "User ubuntu may run the following commands on host:\n    (ALL) NOPASSWD: ALL\n");
        c.write(listings.resolve("ssm-user"),
                "User ssm-user may run the following commands on host:\n    (ALL) NOPASSWD: ALL\n");
        c.write(listings.resolve("kim"), "User kim may run the following commands on host:\n    (ALL) ALL\n"
                + operatorTools
                + "    (root) NOPASSWD: /usr/bin/apt-get\n    (kasl) NOPASSWD: /opt/kasl/tools/kasl-cmd, /bin/sh\n"
                + "    (kasl) NOPASSWD: /opt/kasl/tools/kasl-shell\n");
        List<String> expected = new ArrayList<>();
        expected.add(main + ": #1004 ALL=(ALL) NOPASSWD: ALL");
        expected.add(dir.resolve("90-cloud-init-users") + ": ubuntu ALL=(ALL) NOPASSWD:ALL");
        for (String line : Checker.matching(shipped, "^[^#]*NOPASSWD")) {
            expected.add(dir.resolve("kasl") + ": " + line);
        }
        expected.add(dir.resolve("kasl") + ": kim ALL=(ALL) NOPASSWD: /usr/bin/apt-get");
        expected.add(dir.resolve("ssm-agent-users") + ": ssm-user ALL=(ALL) NOPASSWD:ALL");
        expected.add("sudo -l -U ubuntu:     (ALL) NOPASSWD: ALL");
        expected.add("sudo -l -U kim:     (root) NOPASSWD: /usr/bin/apt-get");
        expected.add("sudo -l -U kim:     (kasl) NOPASSWD: /opt/kasl/tools/kasl-cmd, /bin/sh");
        expected.add("sudo -l -U kim:     (kasl) NOPASSWD: /opt/kasl/tools/kasl-shell");
        expected.add("sudo -l -U ssm-user:     (ALL) NOPASSWD: ALL");
        String dirty = nopasswdFindings(work, main, dir);
        if (dirty.equals(String.join("\n", expected))) {
            c.say("비밀번호 없는 sudo 찾기: 기준대로면 없음, 클라우드 규칙(ubuntu, ssm-user)과 도구 규칙 밖의 것(kasl-shell 포함)은 모두 찾음");
        } else {
            c.fail("kasl_nopasswd_findings: 찾은 것이 예상과 다릅니다:\n" + dirty);
        }
        c.delete(work);
    }

    /** sudoers 파일의 {@code %kasl-operator ALL=(kasl) NOPASSWD:} 규칙(줄 끝의 역슬래시로 이어진 줄까지)에 적힌 도구 이름(/opt/kasl/tools/ 뒤). */
    static List<String> nopasswdTools(Path sudoers) {
        StringBuilder rule = new StringBuilder();
        boolean inRule = false;
        for (String line : Checker.lines(sudoers)) {
            if (line.startsWith("%kasl-operator ALL=(kasl) NOPASSWD:")) {
                inRule = true;
            }
            if (!inRule) {
                continue;
            }
            boolean more = line.endsWith("\\");
            rule.append(more ? line.substring(0, line.length() - 1) : line)
                    .append(' ');
            if (!more) {
                break;
            }
        }
        List<String> tools = new ArrayList<>();
        String body = rule.toString()
                .replaceFirst("^%kasl-operator ALL=\\(kasl\\) NOPASSWD:", "");
        for (String item : body.split(",", -1)) {
            String path = item.strip();
            if (!path.isEmpty()) {
                tools.add(path.startsWith("/opt/kasl/tools/") ? path.substring("/opt/kasl/tools/".length()) : path);
            }
        }
        return tools;
    }

    /** common.sh의 {@code KASL_OPERATOR_NOPASSWD_TOOLS}(server-check가 허용하는 도구). */
    private List<String> operatorNopasswdTools() {
        String out = c
                .proc("bash", "-c", "source \"$1\" && printf '%s\\n' \"${KASL_OPERATOR_NOPASSWD_TOOLS[@]}\"", "_", c
                        .src("infra/server/lib/common.sh")
                        .toString())
                .capture()
                .run()
                .out()
                .strip();
        return out.isEmpty() ? List.of() : Texts.lines(out);
    }

    private String nopasswdFindings(BoxPath work, BoxPath main, BoxPath dir) {
        return c
                .proc("bash", "-c", "source \"$1\" && kasl_nopasswd_findings \"$2\" \"$3\" \"$4\"", "_", c
                        .src("infra/server/lib/common.sh")
                        .toString(),
                        c.src("infra/server/host/etc/sudoers-kasl")
                                .toString(),
                        main.toString(), dir.toString())
                .env(c.pathWith(work.resolve("bin")))
                .capture()
                .run()
                .out()
                .strip();
    }

    /**
     * 호스트 알림 메일: curl 설정 파일에 넣는 SMTP 사용자·비밀번호의 \ 와 " 를 이스케이프하는지. curl을 설정 파일을 그대로 두고 끝나는 가짜로 바꿔 스크립트를 돌린다(메일을 보내지 않는다).
     * 값은 지어낸 것이다.
     */
    private void alertMail() {
        BoxPath alert = c.work()
                .resolve("alert-mail");
        c.delete(alert);
        c.mkdirs(alert.resolve("bin"), alert.resolve("secrets"), alert.resolve("tmp"));
        c.writeScript(alert.resolve("bin/curl"), "#!/bin/sh\nexit 0\n");
        c.write(alert.resolve("secrets/smtp-username"), "AKIAFAKEUSER\n");
        // 값 안의 \ 와 " 는 일부러 넣은 글자다
        c.write(alert.resolve("secrets/smtp-password"), "pa\"ss\\word\\\\end\"\n");
        if (!runAlert(alert)) {
            c.fail("alert-mail.sh 실행");
        }
        BoxPath conf = alert.resolve("tmp/curl.conf");
        String expectedUser = "user = \"AKIAFAKEUSER:pa\\\"ss\\\\word\\\\\\\\end\\\"\"";
        List<String> users = c.matching(conf, "^user = ");
        if (!String.join("\n", users)
                .equals(expectedUser)) {
            c.fail("alert-mail.sh: user 줄의 이스케이프가 틀렸습니다");
        }
        if (c.count(conf, "^mail-rcpt = ") != 2) {
            c.fail("alert-mail.sh: 받는 사람 줄 수");
        }
        if (!"600".equals(c.mode(conf))) {
            c.fail("alert-mail.sh: 설정 파일을 다른 사용자가 읽을 수 있습니다");
        }
        if (c.linuxHas("curl")) {
            // 진짜 curl이 그 설정 파일을 읽어 원래 값으로 푸는지: 닫힌 로컬 포트로만 붙어 보고(바로 거절된다) 읽은 옵션을 내보낸다
            c.runQuiet(c.linuxProc("curl", "--config", conf.toString(), "--max-time", "5", "--libcurl", alert
                    .resolve("tmp/parsed.c")
                    .toString()));
            if (!c.contains(alert.resolve("tmp/parsed.c"),
                    "CURLOPT_USERPWD, \"AKIAFAKEUSER:pa\\\"ss\\\\word\\\\\\\\end\\\"\"")) {
                c.fail("alert-mail.sh: curl이 자격 증명을 원래 값으로 읽지 못했습니다");
            }
            c.say("알림 이메일: curl이 이스케이프한 자격 증명을 원래 값으로 읽음");
        } else {
            c.skip("alert-mail.sh의 curl 읽기 확인", "curl 없음");
        }
        // 줄바꿈이 든 값은 설정 파일에 다른 옵션을 끼워 넣을 수 있으므로 보내지 않고 실패해야 한다
        c.write(alert.resolve("secrets/smtp-password"), "line1\noutput = \"/tmp/x\"\n");
        if (runAlertQuiet(alert)) {
            c.fail("alert-mail.sh: 줄바꿈이 든 비밀번호를 받았습니다");
        }
        c.say("알림 이메일: 이스케이프와 줄바꿈 거부 확인");
        c.delete(alert);
    }

    private Proc alertProc(BoxPath alert) {
        return c.proc("sh", c.src("infra/server/container/alert-mail.sh")
                .toString())
                .env(c.pathWith(alert.resolve("bin")))
                .env("KASL_ALERT_SECRETS_DIR", alert.resolve("secrets")
                        .toString())
                .env("KASL_ALERT_WORK_DIR", alert.resolve("tmp")
                        .toString())
                .env("KASL_SITE", SITE)
                .env("KASL_ALERT_KIND", "test")
                .env("KASL_ALERT_SMTP_HOST", "127.0.0.1")
                .env("KASL_ALERT_SMTP_PORT", "9")
                .env("KASL_ALERT_FROM", "no-reply@example.org")
                .env("KASL_ALERT_RECIPIENTS", "a@example.org,b@example.org");
    }

    private boolean runAlert(BoxPath alert) {
        ProcResult result = alertProc(alert).stdout(Sink.discard())
                .run();
        return result.ok();
    }

    private boolean runAlertQuiet(BoxPath alert) {
        return c.runQuiet(alertProc(alert));
    }
}
