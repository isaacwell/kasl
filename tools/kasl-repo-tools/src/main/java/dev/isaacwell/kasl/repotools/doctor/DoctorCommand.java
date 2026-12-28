package dev.isaacwell.kasl.repotools.doctor;

import java.io.PrintStream;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Host;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code doctor}: 개발 환경 점검. 이 PC가 KASL 저장소의 빌드와 검사를 돌릴 준비가 됐는지 항목마다 보고, 빠진 것은 무엇이 없고 왜 필요한지(어느 검사가 못 도는지)와 이 OS·배포판에서
 * 그대로 실행할 설치 명령을 찍는다. sudo가 필요한 명령은 찍기만 하고 실행하지 않는다.
 *
 * <pre>
 *   ./kasl-repo doctor              모든 항목
 *   ./kasl-repo doctor --browsers   화면 E2E의 브라우저만: 설치된 Playwright의 버전과 브라우저 컨테이너 이미지
 * </pre>
 *
 * <p>
 * 필수 항목:
 * <ul>
 * <li>JDK(버전은 {@code gradle/libs.versions.toml})
 * <li>Node·npm(조건은 {@code frontend/package.json}의 {@code engines}, 권장 버전은 {@code frontend/.nvmrc})
 * <li>루트 없는 Podman
 * <li>통합 테스트의 컨테이너 소켓({@code DOCKER_HOST})
 * <li>화면 E2E의 브라우저: 설치된 Playwright의 버전이 브라우저 이미지와 같은지, 이미지를 받았는지({@link BrowserContainer}). 이미지를 받지 않았으면 처음 돌 때 받으므로
 * "확인 필요"다. 브라우저는 모든 OS에서 컨테이너로 돌아 이 PC에는 필요 없다(설명서 PDF도 같다).
 * </ul>
 *
 * <p>
 * 선택 항목(없으면 {@code check all}이 그 검사를 "건너뛴 검사"로 적는다):
 * <ul>
 * <li>리눅스 검사 컨테이너 이미지. 없으면 {@code check deploy}가 처음 돌 때 빌드한다.
 * <li>uv. squawk와 zizmor를 고정한 버전으로 받아 돌린다.
 * </ul>
 * gitleaks·shellcheck는 검사가 고정 이미지를 스스로 받으므로 설치할 것이 없다.
 *
 * <p>
 * 종료 코드: 0 필수 항목이 모두 갖춰졌다(선택 항목이 없거나 "확인 필요"가 있어도), 1 필수 항목이 빠졌거나 버전이 맞지 않는다, 2 사용법 오류.
 */
public final class DoctorCommand implements Command {

    static final String USAGE = "사용법: ./kasl-repo doctor [--browsers]";

    private static final Pattern SUDO = Pattern.compile("(?:^|[\\s;&|])sudo\\s");

    @Override
    public String name() {
        return "doctor";
    }

    @Override
    public String summary() {
        return "개발 환경(JDK, Node, Podman, 브라우저 컨테이너, 검사 도구)을 점검합니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.REPO;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        boolean browsersOnly = false;
        for (String arg : args) {
            if (arg.equals("--browsers")) {
                browsersOnly = true;
            } else {
                context.err()
                        .println(USAGE);
                return Exit.USAGE;
            }
        }
        Host host = Host.system(context);
        Doctor doctor = new Doctor(host, context.root(), BrowserContainer.image());
        List<Doctor.Finding> findings = browsersOnly ? doctor.browsers() : doctor.all();
        return print(context.out(), host, findings, browsersOnly);
    }

    /** 찍은 조치 가운데 sudo로 실행하는 명령이 있는가. 괄호로 시작하는 줄은 명령이 아니라 안내다. */
    static boolean showsSudoCommand(Doctor.Finding finding) {
        return finding.status() != Doctor.Status.OK && finding.fix()
                .stream()
                .anyMatch(line -> !line.startsWith("(") && SUDO.matcher(line)
                        .find());
    }

    /** 결과를 찍고 종료 코드를 돌려준다. */
    static int print(PrintStream out, Host host, List<Doctor.Finding> findings, boolean browsersOnly) {
        String place = host.os()
                .displayName()
                + (host.release()
                        .prettyName()
                        .isEmpty()
                                ? ""
                                : ", " + host.release()
                                        .prettyName());
        out.println((browsersOnly ? "브라우저 점검" : "KASL 개발 환경 점검") + " (" + place + ")");
        out.println();
        for (Doctor.Finding finding : findings) {
            out.println(GuideText.fold("[" + finding.status()
                    .label() + "] " + finding.title() + (finding.required() ? "" : " (선택)") + ": " + finding.detail()));
            if (finding.status() != Doctor.Status.OK) {
                out.println(GuideText.fold("    왜 필요한가: " + finding.why()));
                if (!finding.fix()
                        .isEmpty()) {
                    out.println("    설치·조치:");
                    for (String line : finding.fix()) {
                        out.println("        " + line);
                    }
                }
            }
        }
        out.println();
        long blocking = findings.stream()
                .filter(Doctor.Finding::blocking)
                .count();
        long required = findings.stream()
                .filter(Doctor.Finding::required)
                .count();
        long optionalMissing = findings.stream()
                .filter(finding -> !finding.required() && finding.status() != Doctor.Status.OK)
                .count();
        long warnings = findings.stream()
                .filter(finding -> finding.required() && finding.status() == Doctor.Status.WARN)
                .count();
        String again = (host.os() == Os.WINDOWS ? "kasl-repo.cmd" : "./kasl-repo") + " doctor"
                + (browsersOnly ? " --browsers" : "");
        if (blocking == 0) {
            StringBuilder line = new StringBuilder("결과: 필수 항목 " + required + "개를 모두 갖췄습니다");
            if (warnings > 0) {
                line.append("(").append(warnings).append("개는 확인 필요)");
            }
            if (optionalMissing > 0) {
                line.append(". 선택 항목 ")
                        .append(optionalMissing)
                        .append("개가 없거나 확인 필요: 해당 검사는 ./kasl-repo check all 요약의 \"건너뛴 검사\"로 적힙니다");
            }
            out.println(GuideText.fold(line.append('.')
                    .toString()));
        } else {
            out.println(new GuideText().line("결과: 필수 항목 " + required + "개 가운데 " + blocking + "개가 갖춰지지 않았습니다.")
                    .text("위의 설치·조치를 한 뒤 다시 점검하세요.")
                    .command(again));
        }
        if (findings.stream()
                .anyMatch(DoctorCommand::showsSudoCommand)) {
            out.println("sudo가 든 명령은 이 도구가 실행하지 않습니다. 직접 실행하세요.");
        }
        out.flush();
        return blocking == 0 ? Exit.OK : Exit.FAIL;
    }
}
