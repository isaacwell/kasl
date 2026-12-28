package dev.isaacwell.kasl.repotools.checkdeploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.repotools.RepoTree;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 서버에서 DB 이미지(IMAGE_DB)로 띄우는 컨테이너는 모두 postgres(999)로 시작한다. pgaudit DB 이미지에는 사용자를 바꾸는 도구(gosu)가 없어 root로 띄우면 entrypoint가
 * 멈춘다. 유닛과 서버 명령의 {@code podman run}을 파일로만 본다.
 */
class DbImageUserTest {

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 줄 끝의 {@code \}로 이어진 줄을 한 명령으로 합친다. 줄 번호는 명령의 첫 줄이다. */
    private static List<String> commands(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<String> commands = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int start = 0;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (current.isEmpty()) {
                start = i + 1;
            }
            boolean continued = line.endsWith("\\");
            current.append(continued ? line.substring(0, line.length() - 1) : line)
                    .append(' ');
            if (!continued) {
                commands.add(start + ": " + current);
                current.setLength(0);
            }
        }
        if (!current.isEmpty()) {
            commands.add(start + ": " + current);
        }
        return commands;
    }

    private static List<Path> files(Path directory) throws IOException {
        return RepoTree.files(directory);
    }

    @Test
    @DisplayName("서버 명령이 DB 이미지로 띄우는 podman run은 모두 --user 999:999다")
    void serverScripts_dbImageRuns_runAs999() throws IOException {
        // Given
        Path server = repoRoot().resolve("infra/server");
        List<Path> scripts = new ArrayList<>();
        scripts.add(server.resolve("restore"));
        scripts.addAll(files(server.resolve("tools")));
        scripts.addAll(files(server.resolve("host")));
        scripts.addAll(files(server.resolve("lib")));

        // When
        List<String> runs = new ArrayList<>();
        List<String> violations = new ArrayList<>();
        for (Path script : scripts) {
            for (String command : commands(script)) {
                if (command.contains("podman run ") && command.contains("images[IMAGE_DB]")) {
                    String where = server.relativize(script).toString().replace('\\', '/') + ":"
                            + command.substring(0, command.indexOf(':'));
                    runs.add(where);
                    if (!command.contains(" --user 999:999 ")) {
                        violations.add(where);
                    }
                }
            }
        }

        // Then
        assertThat(violations).as("DB 이미지는 --user 999:999로 띄웁니다(root로 띄우면 pgaudit DB 이미지의 entrypoint가 멈춥니다)")
                .isEmpty();
        // 자기 검사: 복원 확인의 임시 DB와 비밀번호 맞추기, 설치와 외부 DB 점검의 컨테이너를 실제로 봤는지
        assertThat(runs).hasSizeGreaterThanOrEqualTo(4)
                .anyMatch(where -> where.startsWith("restore:"))
                .anyMatch(where -> where.startsWith("tools/kasl-install-site:"))
                .anyMatch(where -> where.startsWith("tools/kasl-db-check:"));
        assertThat(runs.stream()
                .filter(where -> where.startsWith("restore:"))).hasSize(2);
    }

    @Test
    @DisplayName("복원 확인의 임시 DB는 서버의 DB 유닛처럼 이 PC의 사용자를 999로 맞추고 권한을 모두 버린다")
    void restore_verifyDb_matchesDbUnit() throws IOException {
        // Given
        Path restore = repoRoot().resolve("infra/server/restore");

        // When
        List<String> verifyDb = commands(restore).stream()
                .filter(command -> command.contains("podman run --detach --name \"$db_container\""))
                .toList();

        // Then
        assertThat(verifyDb).singleElement()
                .asString()
                .contains(" --userns keep-id:uid=999,gid=999 ", " --user 999:999 ", " --cap-drop all ",
                        " --security-opt no-new-privileges ");
    }

    @Test
    @DisplayName("DB 이미지를 쓰는 Quadlet 유닛은 모두 User=999:999와 UserNS=keep-id:uid=999,gid=999다")
    void quadletUnits_dbImage_runAs999() throws IOException {
        // Given
        Path deploy = repoRoot().resolve("infra/server/deploy");

        // When
        List<String> units = new ArrayList<>();
        List<String> violations = new ArrayList<>();
        for (Path unit : files(deploy)) {
            List<String> lines = Files.readAllLines(unit, StandardCharsets.UTF_8);
            if (!lines.contains("Image=@IMAGE_DB@")) {
                continue;
            }
            String name = deploy.relativize(unit)
                    .toString()
                    .replace('\\', '/');
            units.add(name);
            if (!lines.contains("User=999:999") || !lines.contains("UserNS=keep-id:uid=999,gid=999")) {
                violations.add(name);
            }
        }

        // Then
        assertThat(violations).as("DB 이미지의 유닛은 postgres(999)로 띄웁니다").isEmpty();
        assertThat(units).contains("quadlet/db.container.in", "quadlet/backup-dump.container.in",
                "quadlet/predeploy-dump.container.in");
    }
}
