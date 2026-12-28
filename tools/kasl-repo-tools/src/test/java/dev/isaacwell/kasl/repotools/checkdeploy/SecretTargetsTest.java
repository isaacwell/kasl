package dev.isaacwell.kasl.repotools.checkdeploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 비밀 값의 연결 자리가 {@code /run/secrets} 밖인지 본다. Podman은 비밀 값이 있으면 자기 폴더를 {@code /run/secrets}에 읽기 전용으로 붙인다. crun 1.31부터는 그
 * 안에 연결 자리({@code /run/secrets/kasl}, {@code /run/secrets/<이름>})를 만들지 못해 읽기 전용 루트의 컨테이너가 시작하지 않는다.
 *
 * <p>
 * 유닛, 서버 명령, 컨테이너 스크립트, 코어의 기본값, 문서의 명령 예에 그 아래 경로가 들어오지 않게 저장소 전체를 본다.
 */
class SecretTargetsTest {

    /** 들어오면 안 되는 말: {@code /run/secrets} 아래의 경로와 그 폴더를 기본값으로 쓰는 셸 변수. */
    static final List<String> FORBIDDEN = List.of("/run/secrets/", ":-/run/secrets}");

    /** 보지 않는 파일(저장소 루트에 대해): 막는 경로를 글로 적은 기록과 이 테스트. */
    static final Set<String> SKIPPED_FILES = Set.of("internal-docs/design/decisions.md",
            "tools/kasl-repo-tools/src/test/java/dev/isaacwell/kasl/repotools/checkdeploy/SecretTargetsTest.java");

    /** 내려가지 않는 폴더의 이름: AI 도구의 설정·작업 트리({@code .claude})와 git에서 제외한 자료 폴더. */
    static final Set<String> SKIPPED_DIRS = Set.of(".claude", "spikes", "legal-sources");

    /** 비밀 값을 연결하는 줄(Quadlet의 {@code Secret=}, podman의 {@code --secret})에서 {@code type=mount}인 것. */
    static final Pattern MOUNT_SECRET_LINE = Pattern.compile("(Secret=|--secret).*type=mount");

    /** 연결 자리. 값은 쉼표, 따옴표, 공백, 줄 끝에서 끝난다. */
    static final Pattern TARGET = Pattern.compile("target=([^,\"'\\s]*)");

    /** 비밀 값의 연결 자리가 시작해야 하는 폴더. */
    static final String SECRETS_DIR = "/run/kasl/secrets/";

    /** {@link #SECRETS_DIR} 밖이어도 되는 연결 자리: 앱이 설정 값으로 읽지 않는 DB CA 인증서({@code /run/secrets} 밖). */
    static final Set<String> OTHER_TARGETS = Set.of("/run/kasl/db-ca.crt", "$KASL_DB_CA_PATH");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @Test
    @DisplayName("저장소의 유닛·서버 명령·스크립트·기본값·문서 어디에도 /run/secrets 아래의 비밀 값 연결 자리가 없다")
    void repoFiles_secretTargets_outsideRunSecrets() throws IOException {
        // Given
        Path root = repoRoot();

        // When
        List<String> violations = new ArrayList<>();
        List<String> scanned = new ArrayList<>();
        for (Path file : RepoTree.files(root, SKIPPED_DIRS)) {
            String path = root.relativize(file)
                    .toString()
                    .replace('\\', '/');
            if (SKIPPED_FILES.contains(path)) {
                continue;
            }
            byte[] content = RepoTree.readUnlessVanished(file);
            if (content == null) {
                continue;
            }
            scanned.add(path);
            String text = new String(content, StandardCharsets.ISO_8859_1);
            for (String term : FORBIDDEN) {
                if (text.contains(term)) {
                    violations.add(path + ": " + term);
                }
            }
        }

        // Then
        assertThat(violations).as("비밀 값의 연결 자리는 /run/kasl/secrets/<이름>에 둡니다")
                .isEmpty();
        // 자기 검사: 실제로 저장소를 봤는지(운영 유닛과 서버 명령을 봤고, 유닛이 새 자리를 쓴다)
        assertThat(scanned).contains("infra/server/deploy/quadlet/app.container.in", "infra/server/restore",
                "backend/kasl-core/src/main/java/dev/isaacwell/kasl/autoconfigure/KaslProperties.java");
        assertThat(Files.readString(root.resolve("infra/server/deploy/quadlet/app.container.in")))
                .contains("target=/run/kasl/secrets/spring.datasource.password");
    }

    @Test
    @DisplayName("유닛·스크립트의 type=mount 비밀 값 줄은 모두 /run/kasl/secrets/ 아래의 target을 가진다(target 없음·상대 경로도 실패)")
    void repoFiles_mountSecretLines_targetUnderKaslSecrets() throws IOException {
        // Given
        Path root = repoRoot();

        // When
        List<String> violations = new ArrayList<>();
        List<String> checked = new ArrayList<>();
        for (Path file : RepoTree.files(root, SKIPPED_DIRS)) {
            String path = root.relativize(file)
                    .toString()
                    .replace('\\', '/');
            if (SKIPPED_FILES.contains(path)) {
                continue;
            }
            byte[] content = RepoTree.readUnlessVanished(file);
            if (content == null) {
                continue;
            }
            String text = new String(content, StandardCharsets.ISO_8859_1);
            String[] lines = text.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                Matcher secret = MOUNT_SECRET_LINE.matcher(line);
                if (!secret.find()) {
                    continue;
                }
                checked.add(path);
                Matcher target = TARGET.matcher(line.substring(secret.start()));
                String value = target.find() ? target.group(1) : null;
                if (value == null || !(value.startsWith(SECRETS_DIR) || OTHER_TARGETS.contains(value))) {
                    violations.add(path + ":" + (i + 1) + ": target=" + value);
                }
            }
        }

        // Then
        assertThat(violations).as(
                "type=mount 비밀 값은 target=/run/kasl/secrets/<이름>으로 붙입니다(target이 없거나 상대 경로면 Podman이 /run/secrets 아래에 붙입니다)")
                .isEmpty();
        // 자기 검사: 유닛과 서버 명령의 비밀 값 줄을 실제로 봤는지
        assertThat(checked).contains("infra/server/deploy/quadlet/app.container.in",
                "infra/server/deploy/quadlet/db.container.in",
                "infra/server/restore", "infra/server/tools/kasl-install-site", "infra/server/tools/kasl-db-check",
                "infra/server/tools/kasl-render");
    }
}
