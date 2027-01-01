package dev.isaacwell.kasl.devtools.site.services;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.WorkTreeId;
import dev.isaacwell.kasl.devtools.site.services.DevDataNames.Choice;

/** 개발용 컨테이너·볼륨의 이름: 작업 트리마다 나누고, 0.1.x에서 만든 데이터는 그것을 만든 작업 트리가 이어 쓴다. */
class DevDataNamesTest {

    private static final String SITE = "church";

    private static final String OLD_VOLUME = "church-dev-db-data";

    /** 이 PC에 있는 볼륨과 컨테이너. */
    private static final class FakeEngine implements DevDataNames.Engine {

        private final Set<String> volumes = new HashSet<>();
        private final Map<String, String> pgpass = new HashMap<>();

        @Override
        public boolean volumeExists(String volume) {
            return volumes.contains(volume);
        }

        @Override
        public String pgpassSource(String dbContainer) {
            return pgpass.getOrDefault(dbContainer, "");
        }
    }

    private final FakeEngine engine = new FakeEngine();

    private final ByteArrayOutputStream printed = new ByteArrayOutputStream();

    @TempDir
    private Path pc;

    private Path first;

    private Path second;

    @BeforeEach
    void createTrees() throws IOException {
        first = Files.createDirectories(pc.resolve("first"));
        second = Files.createDirectories(pc.resolve("second"));
    }

    private static ServicesSettings settings(Path root) {
        return new ServicesSettings(SITE, SITE, null, root.resolve("build/dev-services"), root.resolve("bootstrap.sql"),
                null);
    }

    private DevDataNames names(Path root) {
        return new DevDataNames(root, settings(root), engine, pc.resolve("cache/dev-data"));
    }

    /** 고른 이름으로 띄운다. */
    private boolean start(Path root) {
        DevDataNames names = names(root);
        String chosen = names.choose()
                .names();
        boolean adopted = names.begin(chosen, new PrintStream(printed, true, StandardCharsets.UTF_8));
        engine.volumes.add(chosen + "-dev-db-data");
        engine.pgpass.put(chosen + "-dev-db", settings(root).pgpassFile()
                .toString());
        return adopted;
    }

    /** 0.1.x가 만든 데이터: 옛 이름의 볼륨과 접속 정보. */
    private void createOldData(Path root) throws IOException {
        Files.createDirectories(settings(root).stateDir());
        Files.writeString(settings(root).stateFile(), "KASL_DEV_DB_SUPERUSER_PASSWORD=x\n");
        Files.writeString(settings(root).pgpassFile(), "x");
        engine.volumes.add(OLD_VOLUME);
    }

    private static String own(Path root) {
        return SITE + "-" + WorkTreeId.of(root);
    }

    private String text() {
        return printed.toString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("새로 시작하는 작업 트리 테스트")
    class NewTreeTest {

        @Test
        @DisplayName("작업 트리마다 이름이 다르고 다시 시작해도 같다")
        void choose_twoTrees_differ() {
            // Given
            start(first);
            start(second);

            // When
            String one = names(first).choose()
                    .names();
            String other = names(second).choose()
                    .names();

            // Then
            assertThat(one).isEqualTo(own(first));
            assertThat(other).isEqualTo(own(second))
                    .isNotEqualTo(one);
            assertThat(text()).isEmpty();
        }

        @Test
        @DisplayName("폴더를 옮기면 쓰던 이름을 이어 쓰고, 그 뒤에도 같다")
        void choose_movedFolder_keepsNames() throws IOException {
            // Given
            String before = own(first);
            start(first);
            Path moved = Files.move(first, pc.resolve("moved"));

            // When
            String chosen = names(moved).choose()
                    .names();
            start(moved);

            // Then
            assertThat(chosen).isEqualTo(before);
            assertThat(names(moved).choose()
                    .names()).isEqualTo(before);
        }

        @Test
        @DisplayName("폴더를 복사하면(원래 폴더가 있으면) 새 이름을 쓴다")
        void choose_copiedFolder_usesOwnNames() throws IOException {
            // Given
            start(first);
            Files.createDirectories(settings(second).stateDir());
            Files.copy(settings(first).stateDir()
                    .resolve(".church.names"),
                    settings(second).stateDir()
                            .resolve(".church.names"));

            // When
            String chosen = names(second).choose()
                    .names();

            // Then
            assertThat(chosen).isEqualTo(own(second));
        }
    }

    @Nested
    @DisplayName("0.1.x에서 만든 데이터 테스트")
    class OldDataTest {

        @Test
        @DisplayName("접속 정보가 있는 작업 트리는 옛 이름을 이어 쓰고 처음에만 알린다")
        void begin_ownOldData_isKept() throws IOException {
            // Given
            createOldData(first);

            // When
            boolean adopted = start(first);
            boolean again = start(first);

            // Then
            assertThat(names(first).choose()
                    .names()).isEqualTo(SITE);
            assertThat(adopted).isTrue();
            assertThat(again).isFalse();
            assertThat(text()).containsOnlyOnce("이전 버전에서 만든 개발용 데이터를 그대로 사용합니다")
                    .contains(OLD_VOLUME);
        }

        @Test
        @DisplayName("다른 작업 트리가 만든 옛 컨테이너가 있으면(그쪽이 아직 KASL을 올리지 않았어도) 건드리지 않고 새 이름을 쓴다")
        void choose_otherTreesContainer_usesOwnNames() throws IOException {
            // Given
            createOldData(first);
            createOldData(second);
            engine.pgpass.put("church-dev-db", settings(first).pgpassFile()
                    .toString());

            // When
            Choice choice = names(second).choose();
            start(second);

            // Then
            assertThat(choice.names()).isEqualTo(own(second));
            assertThat(choice.otherTree()).isEqualTo(first.toRealPath());
            assertThat(text()).contains("새 데이터베이스로 시작합니다", first.toRealPath()
                    .toString())
                    .doesNotContain("podman volume rm");
        }

        @Test
        @DisplayName("컨테이너를 멈춘 동안에도 옛 데이터를 이어 쓰기로 한 작업 트리의 것을 가져가지 않는다")
        void choose_claimedByOther_usesOwnNames() throws IOException {
            // Given
            createOldData(first);
            createOldData(second);
            start(first);
            engine.pgpass.clear();

            // When
            Choice choice = names(second).choose();

            // Then
            assertThat(choice).isEqualTo(new Choice(own(second), first.toRealPath()));
        }

        @Test
        @DisplayName("옛 데이터를 쓰던 작업 트리의 폴더가 없어졌으면 접속 정보가 있는 작업 트리가 이어 쓴다")
        void choose_otherTreeRemoved_isKept() throws IOException {
            // Given
            createOldData(first);
            createOldData(second);
            start(first);
            FileOps.deleteRecursively(first);

            // When
            Choice choice = names(second).choose();

            // Then
            assertThat(choice.names()).isEqualTo(SITE);
        }

        @Test
        @DisplayName("접속 정보가 없는 작업 트리는 새 이름으로 시작하고 옛 볼륨이 남아 있다고 알린다")
        void begin_unknownOldData_isLeftWithNotice() {
            // Given
            engine.volumes.add(OLD_VOLUME);

            // When
            start(first);
            start(first);

            // Then
            assertThat(names(first).choose()
                    .names()).isEqualTo(own(first));
            assertThat(text()).containsOnlyOnce("podman volume rm " + OLD_VOLUME);
        }

        @Test
        @DisplayName("데이터를 지운 뒤에는 새 이름으로 시작한다")
        void purged_oldData_usesOwnNames() throws IOException {
            // Given
            createOldData(first);
            start(first);

            // When
            names(first).purged(SITE);
            engine.volumes.clear();
            engine.pgpass.clear();
            Files.delete(settings(first).stateFile());

            // Then
            assertThat(names(first).choose()
                    .names()).isEqualTo(own(first));
        }
    }

    @Test
    @DisplayName("Podman에 묻는 출력 형식은 하위 프로세스의 인자로 쓸 수 있다(큰따옴표가 없다)")
    void pgpassFormat_isPortableArgument() {
        // When, Then
        assertThat(DevDataNames.PGPASS_FORMAT).contains(Services.PGPASS)
                .doesNotContain("\"");
    }

    @Test
    @DisplayName("Windows의 podman machine이 알려 준 경로를 이 PC의 드라이브 경로로 읽는다")
    void hostPath_windowsMachinePath_isDrivePath() {
        // When
        Path path = DevDataNames.hostPath("/mnt/c/work/site/build/dev-services/.church.pgpass", true);

        // Then
        assertThat(path).isEqualTo(Path.of("C:/work/site/build/dev-services/.church.pgpass"));
    }
}
