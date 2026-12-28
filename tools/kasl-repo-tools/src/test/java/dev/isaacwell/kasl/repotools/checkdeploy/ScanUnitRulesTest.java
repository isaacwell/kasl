package dev.isaacwell.kasl.repotools.checkdeploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 악성프로그램 검사의 권한 규칙: clamd는 권한이 없고, 전체 검사는 검사 작업이 연 파일을 넘긴다. */
class ScanUnitRulesTest {

    private static final String DAILY = "infra/server/host/systemd/kasl-malware-scan@.service";

    @TempDir
    private Path root;

    /** 저장소의 파일을 그대로 옮겨 두고, 테스트마다 한 줄씩 어긋나게 바꾼다. */
    @BeforeEach
    void copyRepositoryFiles() throws IOException {
        for (String file : new String[]{ScanUnitRules.CLAMD_DROP_IN, ScanUnitRules.SCAN_SCRIPT,
                ScanUnitRules.CLAMD_CONF, DAILY,
                "infra/server/host/systemd/kasl-malware-scan-images@.service"}) {
            Path target = root.resolve(file);
            Files.createDirectories(target.getParent());
            Files.copy(repository().resolve(file), target);
        }
    }

    private static Path repository() {
        return Path.of(System.getProperty("user.dir"))
                .resolve("../..")
                .normalize();
    }

    private void replace(String file, String from, String to) throws IOException {
        Path path = root.resolve(file);
        String text = Files.readString(path);
        assertThat(text).contains(from);
        Files.writeString(path, text.replace(from, to));
    }

    @Test
    @DisplayName("저장소의 유닛과 스크립트는 규칙을 지킨다")
    void problems_repositoryFiles_findsNothing() {
        assertThat(ScanUnitRules.problems(root)).isEmpty();
    }

    @Test
    @DisplayName("clamd에 모든 파일을 읽는 권한을 주면 알린다")
    void problems_clamdCapability_reports() throws IOException {
        replace(ScanUnitRules.CLAMD_DROP_IN, "\nAmbientCapabilities=\n", "\nAmbientCapabilities=CAP_DAC_READ_SEARCH\n");

        assertThat(ScanUnitRules.problems(root)).contains("clamav-daemon.service: AmbientCapabilities= 가 없습니다",
                "clamav-daemon.service: clamd에 capability를 줍니다");
    }

    @Test
    @DisplayName("종료 명령 뒤에 다시 뜨지 않거나 임시 폴더에 쓸 수 없는 clamd를 알린다")
    void problems_clamdStaysDownOrCannotWriteTmp_reports() throws IOException {
        replace(ScanUnitRules.CLAMD_DROP_IN, "\nRestart=always\n", "\nRestart=on-failure\n");
        replace(ScanUnitRules.CLAMD_DROP_IN, "\nPrivateTmp=yes\n", "\n");

        assertThat(ScanUnitRules.problems(root)).containsExactly("clamav-daemon.service: Restart=always 가 없습니다",
                "clamav-daemon.service: PrivateTmp=yes 가 없습니다");
    }

    @Test
    @DisplayName("전체 검사가 서버의 /tmp를 보지 못하거나 clamd 소켓에 연결할 수 없으면 알린다")
    void problems_scanUnitHidesTmpOrLacksGroup_reports() throws IOException {
        replace(DAILY, "\nPrivateTmp=no\n", "\nPrivateTmp=yes\n");
        replace(DAILY, "\nSupplementaryGroups=clamav\n", "\n");

        assertThat(ScanUnitRules.problems(root)).containsExactly(
                "kasl-malware-scan@.service: SupplementaryGroups=clamav 가 없습니다",
                "kasl-malware-scan@.service: PrivateTmp=no 가 없습니다");
    }

    @Test
    @DisplayName("깊은 폴더를 검사에서 빼는 한도를 두면 알린다")
    void problems_directoryDepthLimit_reports() throws IOException {
        replace(ScanUnitRules.CLAMD_CONF, "\nMaxDirectoryRecursion 0\n", "\nMaxDirectoryRecursion 15\n");

        assertThat(ScanUnitRules.problems(root)).containsExactly("clamd.conf: MaxDirectoryRecursion 0 가 없습니다");
    }

    @Test
    @DisplayName("전체 검사가 파일을 넘기지 않고 경로만 넘기면 알린다")
    void problems_scanWithoutFdpass_reports() throws IOException {
        replace(ScanUnitRules.SCAN_SCRIPT, "clamdscan --fdpass ", "clamdscan ");

        assertThat(ScanUnitRules.problems(root)).singleElement()
                .asString()
                .contains("--fdpass");
    }
}
