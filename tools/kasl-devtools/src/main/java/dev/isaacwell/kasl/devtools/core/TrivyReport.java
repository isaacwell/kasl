package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * trivy의 JSON 결과({@code --format json}) 읽기: 알아본 패키지의 수, 배포판의 지원이 끝났는지, 찾은 취약점.
 *
 * @param languagePackages
 *            trivy가 알아본 언어 패키지(npm, Maven 등)의 수. 0이면 그 종류는 검사하지 않은 것이다
 * @param osPackages
 *            trivy가 알아본 운영체제 패키지의 수. 0이면 그 종류는 검사하지 않은 것이다
 * @param osEnded
 *            배포판의 지원이 끝났는지. 끝난 배포판은 새 취약점 정보가 없어 취약해도 나오지 않는다
 * @param findings
 *            찾은 취약점(패키지, 버전, 번호 차례)
 */
public record TrivyReport(int languagePackages, int osPackages, boolean osEnded, List<Finding> findings) {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    /**
     * 찾은 취약점 하나.
     *
     * @param id
     *            취약점 번호
     * @param severity
     *            심각도
     * @param name
     *            패키지
     * @param installed
     *            들어 있는 버전
     * @param fixed
     *            고친 버전(여럿이면 trivy가 쉼표로 잇는다)
     * @param url
     *            설명 주소. 없으면 빈 글자
     */
    public record Finding(String id, String severity, String name, String installed, String fixed, String url) {
    }

    /**
     * 결과 파일을 읽는다.
     *
     * @throws DevToolException
     *             JSON이 아닐 때(1)
     */
    public static TrivyReport read(Path file) {
        JsonNode root;
        try {
            root = JSON.readTree(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (JacksonException e) {
            throw DevToolException.fail("오류: trivy의 결과를 읽지 못했습니다(JSON이 아닙니다)");
        }
        int languagePackages = 0;
        int osPackages = 0;
        List<Finding> findings = new ArrayList<>();
        for (JsonNode result : root.path("Results")) {
            int size = result.path("Packages")
                    .size();
            switch (text(result, "Class")) {
                case "lang-pkgs" -> languagePackages += size;
                case "os-pkgs" -> osPackages += size;
                default -> {
                    // 패키지가 아닌 결과
                }
            }
            for (JsonNode found : result.path("Vulnerabilities")) {
                Finding finding = new Finding(text(found, "VulnerabilityID"), text(found, "Severity"),
                        text(found, "PkgName"), text(found, "InstalledVersion"), text(found, "FixedVersion"),
                        text(found, "PrimaryURL"));
                if (!findings.contains(finding)) {
                    findings.add(finding);
                }
            }
        }
        findings.sort(Comparator.comparing(Finding::name)
                .thenComparing(Finding::installed)
                .thenComparing(Finding::id));
        return new TrivyReport(languagePackages, osPackages, root.path("Metadata")
                .path("OS")
                .path("EOSL")
                .asBoolean(false), List.copyOf(findings));
    }

    private static String text(JsonNode node, String name) {
        return node.path(name)
                .asString("");
    }
}
