package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.ProcResult;

/**
 * ④ Quadlet 생성기 dry-run, ④-2 컨테이너의 읽기 전용 루트, ⑤ systemd-analyze verify. 모두 kasl-render가 채운 파일을 보고 리눅스 검사 컨테이너(Ubuntu
 * LTS)의 도구로 돈다.
 */
final class UnitChecks {

    private static final List<String> OUTS = outs();
    private static final Pattern VERIFY_IGNORED = Pattern
            .compile(SITE + "-(backup|audit-upload)\\.service|clamav-daemon\\.service|^$");

    private final Checker c;
    private final BoxPath work;

    /** Quadlet dry-run에 넣는 결과 폴더: 규모·모듈·외부 DB와 역할별 스위치의 조합(②-4). */
    private static List<String> outs() {
        List<String> outs = new ArrayList<>(List.of("out", "out-large", "out-member", "out-ai",
                RenderChecks.EXTERNAL_OUT, RenderChecks.EXTERNAL_DBA_OUT));
        outs.addAll(RoleChecks.OUTS);
        outs.add(BlueGreenChecks.OUT);
        outs.add(SiteExtensionChecks.OUT);
        return List.copyOf(outs);
    }

    UnitChecks(Checker checker) {
        this.c = checker;
        this.work = checker.work();
    }

    void run() {
        quadlet();
        readonlyTmpfs();
        systemdVerify();
    }

    private void quadlet() {
        c.step("④ Quadlet 생성기 dry-run");
        // 리눅스 검사 컨테이너(Ubuntu LTS)의 Podman이 가진 생성기
        String quadlet = "/usr/libexec/podman/quadlet";
        if (!c.linuxExecutable(quadlet)) {
            quadlet = "/usr/lib/systemd/system-generators/podman-system-generator";
        }
        if (!c.linuxExecutable(quadlet)) {
            c.skip("Quadlet dry-run", "리눅스 검사 컨테이너에 생성기가 없습니다");
            return;
        }
        BoxPath output = work.resolve("quadlet-dryrun.txt");
        BoxPath errors = work.resolve("quadlet-dryrun.err");
        for (String out : OUTS) {
            BoxPath dir = work.resolve(out + "/quadlet");
            ProcResult result = c.linuxProc(BoxIo.NONE.stdoutTo(output)
                    .stderrTo(errors), quadlet, "-dryrun", "-user")
                    .env("QUADLET_UNIT_DIRS", dir.toString())
                    .run();
            if (result.ok()) {
                c.say(out + "/quadlet: 서비스 " + c.count(output, "^---.*\\.service---$") + "개 생성");
            } else {
                c.cat(errors);
                c.fail("quadlet dry-run (" + dir + ")");
            }
            boolean unexpected = c.lines(errors)
                    .stream()
                    .anyMatch(line -> !line.startsWith("quadlet-generator[") && !line.isEmpty());
            if (unexpected) {
                c.cat(errors);
            }
        }
    }

    /**
     * ④-2 모든 컨테이너는 읽기 전용 루트다. Podman이 저절로 더하는 쓰기·실행 가능한 tmpfs({@code /run}·{@code /var/tmp}·{@code /dev/shm})는 DB 밖에서는
     * 모두 끈다({@code ReadOnlyTmpfs=false}). 비상용 Caddy 유닛도 본다.
     */
    private void readonlyTmpfs() {
        c.step("④-2 컨테이너의 읽기 전용 루트");
        // 규칙 검사(Java)는 이 PC에서 한다: 채운 유닛을 내려받아 본다
        Path units = c.hostWork()
                .resolve("rules/quadlet");
        c.download(work.resolve("out/quadlet"), units);
        DeployRules.Result result = DeployRules.readonlyTmpfs(List.of(units));
        report(c, result);
        if (result.code() != 0) {
            c.fail("컨테이너 유닛의 ReadOnly·ReadOnlyTmpfs");
        }
    }

    /** 규칙 검사의 줄을 찍는다(오류 줄은 표준 오류로). */
    static void report(Checker c, DeployRules.Result result) {
        result.lines()
                .forEach(c::say);
        result.errors()
                .forEach(line -> c.context()
                        .err()
                        .println(line));
    }

    private void systemdVerify() {
        c.step("⑤ systemd-analyze verify (호스트 유닛, 사용자 유닛)");
        if (!c.linuxHas("systemd-analyze")) {
            c.skip("systemd-analyze", "리눅스 검사 컨테이너에 도구가 없습니다");
            return;
        }
        BoxPath verify = work.resolve("systemd-verify");
        c.delete(verify);
        c.mkdirs(verify);
        for (Path unit : Checker.list(c.root()
                .resolve("infra/server/host/systemd"))) {
            String name = unit.getFileName()
                    .toString();
            if (!name.startsWith("kasl-")) {
                continue;
            }
            // 템플릿 유닛은 견본 사이트의 인스턴스로 바꿔 검사한다. 서버 도구는 검사 컨테이너에 없으므로 실행 파일을 /usr/bin/true로 바꾼다
            List<String> lines = new ArrayList<>();
            for (String line : Checker.lines(unit)) {
                lines.add(line.replaceFirst("@FRESHCLAM_MEMORY@", "256M")
                        .replaceFirst("/opt/kasl/host/", "/usr/bin/true "));
            }
            c.write(verify.resolve(name.replaceFirst("@\\.", "@" + SITE + ".")), joinLines(lines));
        }
        List<BoxPath> userUnits = new ArrayList<>(c.list(work.resolve("out/systemd-user")));
        // 무중단 배포에만 있는 유닛
        userUnits.addAll(c.list(work.resolve(BlueGreenChecks.OUT + "/systemd-user"))
                .stream()
                .filter(unit -> unit.name()
                        .equals(SITE + "-app-active.service"))
                .toList());
        for (BoxPath unit : userUnits) {
            List<String> lines = new ArrayList<>();
            for (String line : c.lines(unit)) {
                lines.add(line.replaceFirst("^ExecStart=/opt/kasl/tools/", "ExecStart=/usr/bin/true "));
            }
            c.write(verify.resolve(unit.name()), joinLines(lines));
        }
        // 타이머가 가리키는 Quadlet 서비스는 여기에 없으므로 그 줄의 경고는 뺀다
        List<String> command = new ArrayList<>(List.of("systemd-analyze", "verify", "--recursive-errors=no"));
        for (String suffix : List.of(".service", ".timer", ".path")) {
            command.addAll(glob(verify, suffix));
        }
        ProcResult result = c.linuxProc(BoxIo.NONE.in(verify), command.toArray(String[]::new))
                .capture()
                .mergeStderr()
                .run();
        List<String> output = Texts.lines(result.stdout())
                .stream()
                .filter(line -> !VERIFY_IGNORED.matcher(line)
                        .find())
                .toList();
        if (!output.isEmpty()) {
            output.forEach(c::say);
            c.fail("systemd-analyze verify");
        } else {
            long count = c.walkFiles(verify)
                    .size();
            c.say("유닛 " + count + "개: 문제 없음");
        }
    }

    /**
     * 폴더에서 이름이 {@code suffix}로 끝나는 파일을 {@code ./<이름>}으로. 없으면 {@code ./*<suffix>}를 그대로 넘겨 systemd-analyze가 없는 파일이라고 알리게
     * 한다.
     */
    private List<String> glob(BoxPath directory, String suffix) {
        List<String> found = new ArrayList<>();
        for (BoxPath path : c.list(directory)) {
            String name = path.name();
            if (name.endsWith(suffix) && !name.startsWith(".")) {
                found.add("./" + name);
            }
        }
        return found.isEmpty() ? List.of("./*" + suffix) : found;
    }

    private static String joinLines(List<String> lines) {
        return lines.isEmpty() ? "" : String.join("\n", lines) + "\n";
    }
}
