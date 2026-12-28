package dev.isaacwell.kasl.repotools.checkpins;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.release.Trivy;

/** 고정한 이미지의 취약점 검사(고칠 수 있는 HIGH 이상). 검사하지 못하면 {@link Http.Unreachable}. 테스트는 가짜를 넣는다. */
@FunctionalInterface
public interface ImageScan {

    /**
     * 찾은 취약점 하나.
     *
     * @param id
     *            취약점 번호
     * @param severity
     *            심각도
     * @param pkg
     *            패키지
     * @param installed
     *            들어 있는 버전
     * @param fixed
     *            고친 버전
     * @param target
     *            그 패키지가 있는 위치(trivy의 {@code Results[].Target}: OS 패키지면 이미지 이름과 배포판, 실행 파일이면 그 경로)
     */
    record Finding(String id, String severity, String pkg, String installed, String fixed, String target) {
    }

    /**
     * 이미지 하나를 검사한다.
     *
     * @param reference
     *            이미지({@code <저장소>@sha256:<다이제스트>})
     * @return 고칠 수 있는 HIGH 이상 취약점. 없으면 빈 목록
     */
    List<Finding> scan(String reference);

    /** 고정 버전의 trivy 컨테이너로 레지스트리의 이미지를 바로 읽는다({@link Trivy#remoteScanArgs}). */
    static ImageScan trivy() {
        return reference -> {
            if (!Tools.has("podman")) {
                throw new Http.Unreachable("podman이 없어 이미지 취약점을 검사하지 못했습니다");
            }
            List<String> command = new ArrayList<>(List.of("podman"));
            command.addAll(Trivy.remoteScanArgs(reference));
            ProcResult result = Proc.of(command)
                    .capture()
                    .run();
            if (!result.ok()) {
                String[] lines = result.stderr()
                        .strip()
                        .split("\n", -1);
                throw new Http.Unreachable("trivy가 실패했습니다(종료 코드 " + result.exitCode() + "): " + lines[lines.length
                        - 1]);
            }
            return parse(result.stdout());
        };
    }

    /** trivy JSON 결과의 취약점. 번호·패키지·위치 순서로 정렬하고, 같은 위치의 같은 취약점은 한 번만 넣는다. */
    static List<Finding> parse(String json) {
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(json);
        } catch (JacksonException e) {
            throw new Http.Unreachable("trivy의 결과가 JSON이 아닙니다");
        }
        TreeSet<String> seen = new TreeSet<>();
        List<Finding> findings = new ArrayList<>();
        for (JsonNode result : root.path("Results")) {
            String target = result.path("Target")
                    .asString("");
            for (JsonNode vulnerability : result.path("Vulnerabilities")) {
                Finding finding = new Finding(vulnerability.path("VulnerabilityID")
                        .asString(""),
                        vulnerability.path("Severity")
                                .asString(""),
                        vulnerability.path("PkgName")
                                .asString(""),
                        vulnerability.path("InstalledVersion")
                                .asString(""),
                        vulnerability.path("FixedVersion")
                                .asString(""),
                        target);
                if (seen.add(finding.id() + " " + finding.pkg() + " " + finding.installed() + " " + target)) {
                    findings.add(finding);
                }
            }
        }
        findings.sort((a, b) -> (a.id() + " " + a.pkg() + " " + a.target()).compareTo(b.id() + " " + b.pkg() + " "
                + b.target()));
        return findings;
    }
}
