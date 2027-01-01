package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.InstalledModules.State;

/** 설치된 {@code node_modules}가 잠금 파일과 맞는지 보는 규칙({@link InstalledModules}). */
class InstalledModulesTest {

    private static final String REACT = "\"node_modules/react\":{\"version\":\"19.0.0\",\"integrity\":\"sha512-a\",\"license\":\"MIT\"}";

    private static final String REACT_NEXT = "\"node_modules/react\":{\"version\":\"19.0.1\",\"integrity\":\"sha512-b\"}";

    private static final String ICONS = "\"node_modules/lucide-react\":{\"version\":\"1.0.0\"}";

    private static final String OTHER_OS = "\"node_modules/@rolldown/binding-win32\":{\"version\":\"1.0.0\",\"optional\":true}";

    @TempDir
    private Path frontend;

    @BeforeEach
    void createModules() throws IOException {
        Files.createDirectories(frontend.resolve("node_modules"));
    }

    private void lock(String... packages) throws IOException {
        Files.writeString(frontend.resolve("package-lock.json"), "{\"packages\":{\"\":{\"name\":\"site\"}" + join(
                packages) + "}}");
    }

    /** npm이 설치를 마치고 쓰는 목록. 프로젝트 자신은 들지 않는다. */
    private void installed(String... packages) throws IOException {
        Files.writeString(frontend.resolve("node_modules/.package-lock.json"), "{\"packages\":{" + join(packages)
                .replaceFirst("^,", "") + "}}");
    }

    private static String join(String... packages) {
        StringBuilder text = new StringBuilder();
        for (String entry : packages) {
            text.append(',')
                    .append(entry);
        }
        return text.toString();
    }

    @Nested
    @DisplayName("표시가 없을 때 테스트")
    class NoMarkerTest {

        @Test
        @DisplayName("사람이 npm으로 설치했고 잠금 파일과 같으면 맞다(이 OS에 없는 선택 의존성은 빠져 있어도 된다)")
        void state_installedByHand_isCurrent() throws IOException {
            // Given
            lock(REACT, OTHER_OS);
            installed(REACT);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.CURRENT);
        }

        @Test
        @DisplayName("잠금 파일에 패키지가 늘었으면 맞지 않는다")
        void state_packageAdded_isStale() throws IOException {
            // Given
            lock(REACT, ICONS);
            installed(REACT);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.STALE);
        }

        @Test
        @DisplayName("버전만 바뀌어도 맞지 않는다(오류 없이 옛 버전으로 빌드되는 경우)")
        void state_versionChanged_isStale() throws IOException {
            // Given
            lock(REACT_NEXT);
            installed(REACT);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.STALE);
        }

        @Test
        @DisplayName("잠금 파일에서 빠진 패키지가 남아 있으면 맞지 않는다")
        void state_packageRemoved_isStale() throws IOException {
            // Given
            lock(REACT);
            installed(REACT, ICONS);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.STALE);
        }

        @Test
        @DisplayName("npm의 설치 목록이 없으면(설치하다 만 폴더 등) 맞지 않는다")
        void state_noNpmList_isStale() throws IOException {
            // Given
            lock(REACT);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.STALE);
        }

        @Test
        @DisplayName("잠금 파일이 없으면 비교하지 않고, 폴더가 없으면 설치하지 않은 것이다")
        void state_noLockOrFolder_missingOnlyWithoutFolder() throws IOException {
            // When
            State noLock = FrontendModules.state(frontend);
            Files.delete(frontend.resolve("node_modules"));
            State noFolder = FrontendModules.state(frontend);

            // Then
            assertThat(noLock).isEqualTo(State.CURRENT);
            assertThat(noFolder).isEqualTo(State.MISSING);
        }
    }

    @Nested
    @DisplayName("설치하고 표시를 남겼을 때 테스트")
    class MarkerTest {

        @Test
        @DisplayName("설치한 뒤 잠금 파일이 그대로면 설치 목록과 비교하지 않고 맞는 것으로 본다(다시 설치를 되풀이하지 않는다)")
        void state_afterInstall_isCurrent() throws IOException {
            // Given: npm이 잠금 파일과 다른 목록을 적는 경우
            lock(REACT, ICONS);
            installed(REACT);
            InstalledModules.afterInstall(frontend);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.CURRENT);
        }

        @Test
        @DisplayName("사람이 npm install로 패키지를 더했으면 표시가 옛것이어도 다시 설치하지 않는다")
        void state_npmInstallAfterwards_isCurrent() throws IOException {
            // Given
            lock(REACT);
            installed(REACT);
            InstalledModules.afterInstall(frontend);
            lock(REACT, ICONS);
            installed(REACT, ICONS);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.CURRENT);
        }

        @Test
        @DisplayName("사람이 다른 버전을 설치한 뒤 잠금 파일만 되돌렸으면 표시를 믿지 않는다")
        void state_lockRestoredOnly_isStale() throws IOException {
            // Given
            lock(REACT);
            installed(REACT);
            InstalledModules.afterInstall(frontend);
            installed(REACT_NEXT);

            // When
            State state = FrontendModules.state(frontend);

            // Then
            assertThat(state).isEqualTo(State.STALE);
        }

        @Test
        @DisplayName("설치를 시작하면 표시를 지워, 도중에 실패한 설치가 맞는 것으로 보이지 않게 한다")
        void beforeInstall_marker_isRemoved() throws IOException {
            // Given
            lock(REACT, ICONS);
            installed(REACT);
            InstalledModules.afterInstall(frontend);

            // When
            InstalledModules.beforeInstall(frontend);

            // Then
            assertThat(FrontendModules.state(frontend)).isEqualTo(State.STALE);
        }
    }
}
