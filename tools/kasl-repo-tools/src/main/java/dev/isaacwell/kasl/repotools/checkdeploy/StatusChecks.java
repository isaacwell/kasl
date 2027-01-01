package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import dev.isaacwell.kasl.devtools.core.Workspace;

/** ⑦ YAML 파싱(SnakeYAML, YAML 1.1 규칙), ⑧ 작업 결과 파일을 만들어 형식 정의로 검증. */
final class StatusChecks {

    /** common.sh의 결과 파일 함수로 여러 결과를 쓰는 스크립트. 서버의 작업 스크립트처럼 {@code set -uo pipefail} 아래에서 돈다. */
    private static final String WRITE_STATUSES = """
            set -uo pipefail
            source "$1"
            site="$2"
            kasl_status_begin "$site" running-job 26h
            kasl_status_begin "$site" backup 26h
            kasl_status_end "$site" backup ok "백업 완료" 26h '{"dump_bytes": 1, "total_bytes": 2}'
            kasl_status_begin "$site" malware-scan 26h
            kasl_status_end "$site" malware-scan ok "탐지 1건" 26h '{"files": 3, "detections": [{"path": "uploads/2026/11/x/file.pdf", "signature": "Eicar-Test-Signature"}]}'
            kasl_status_begin "$site" kr-ip-ranges 8d
            kasl_status_end "$site" kr-ip-ranges rejected "대역 수가 5% 넘게 달라 목록을 변경하지 않았습니다" 8d
            kasl_status_begin "$site" signature-update 26h
            kasl_status_fail_after "$site" signature-update 26h "freshclam 실패"
            kasl_status_begin "$site" clamd-recover
            kasl_status_end "$site" clamd-recover failed "clamd 읽기 실패"
            kasl_status_begin "$site" access-log-export 26h
            kasl_status_fail_after "$site" access-log-export 26h "journald에서 접속기록을 읽지 못했습니다"
            kasl_status_record "$site" server-access-review ok "지난달 서버 접속기록 확인, 이상 없음"
            kasl_status_record "$site" restore-drill failed "스냅샷 latest, 문제 1건"
            if (kasl_status_record "$site" backup ok "손으로 꾸민 백업 결과") 2>/dev/null; then
                echo "kasl_status_record가 정기 작업이 아닌 이름을 받았습니다" >&2
                exit 1
            fi
            """;

    private final Checker c;
    private final Path root;

    StatusChecks(Checker checker) {
        this.c = checker;
        this.root = checker.root();
    }

    void run() {
        yaml();
        c.step("⑧ 작업 결과 파일을 형식 정의로 검증");
        if (c.linux()) {
            statuses();
        }
    }

    private void yaml() {
        c.step("⑦ YAML");
        // 사이트 템플릿의 CI 워크플로(플랫폼마다 폴더가 다르다)
        List<Path> files = new ArrayList<>(yamlFiles(root.resolve(Workspace.SITE_TEMPLATE + "/.forgejo")));
        files.addAll(yamlFiles(root.resolve(Workspace.SITE_TEMPLATE + "/.github")));
        for (Path path : files) {
            try {
                new Yaml(new SafeConstructor(new LoaderOptions())).load(Checker.read(path));
            } catch (YAMLException e) {
                c.context()
                        .err()
                        .println(path + ": " + e.getMessage());
                c.fail("YAML");
                return;
            }
            c.say(root.relativize(path)
                    .toString()
                    .replace('\\', '/') + ": 파싱됨");
        }
    }

    /** {@code start} 아래에서 이름이 {@code *.y*ml}인 파일. 경로를 폴더·파일 이름 단위로 비교해 정렬한다. */
    static List<Path> yamlFiles(Path start) {
        if (!Files.isDirectory(start)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(start)) {
            return walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName()
                            .toString()
                            .matches(".*\\.y.*ml"))
                    .sorted(byParts())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Comparator<Path> byParts() {
        return (a, b) -> {
            int n = Math.min(a.getNameCount(), b.getNameCount());
            for (int i = 0; i < n; i++) {
                int compared = a.getName(i)
                        .toString()
                        .compareTo(b.getName(i)
                                .toString());
                if (compared != 0) {
                    return compared;
                }
            }
            return Integer.compare(a.getNameCount(), b.getNameCount());
        };
    }

    private void statuses() {
        List<String> command = new ArrayList<>(
                List.of("bash", "-c", WRITE_STATUSES, "_", c.src("infra/server/lib/common.sh").toString(), SITE));
        if (!c.runShown(c.proc(command))) {
            c.fail("작업 결과 파일 쓰기");
        }
        // 형식 정의 검증(Java)은 이 PC에서 한다: 컨테이너가 쓴 결과 파일을 내려받아 본다
        Path statuses = c.hostWork()
                .resolve("status");
        c.download(c.work()
                .resolve("srv/" + SITE + "/status"), statuses);
        JobStatusRules.Result result = JobStatusRules.check(
                root.resolve("backend/kasl-core/src/main/resources/kasl/schema/host-job-status.schema.json"), statuses);
        result.lines()
                .forEach(c::say);
        if (result.bad() > 0) {
            c.fail("작업 결과 파일의 형식");
        }
    }
}
