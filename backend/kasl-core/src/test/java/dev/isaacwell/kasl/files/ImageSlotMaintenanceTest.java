package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties.ImageSlotSettings;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.files.internal.ImageSlotState;
import dev.isaacwell.kasl.files.internal.ImageSlotState.ChangedSlot;
import dev.isaacwell.kasl.files.internal.ImageVariantRegenerator;
import dev.isaacwell.kasl.files.internal.ImageVariantRegenerator.Progress;
import dev.isaacwell.kasl.files.internal.ImagingGate;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 이미지 슬롯 설정의 변경 알림, 사본 다시 만들기(서버 명령 {@code regenerate-images}), 인스턴스 사이의 imaging 직렬화.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ImageSlotMaintenanceTest {

    /** 앱을 직접 띄우는 서버 명령의 업로드 폴더와 내장 Tomcat 작업 폴더(KaslTestDatabase.commandLineArgs에 넘긴다). 끝나면 JUnit이 지운다. */
    @TempDir
    static Path opsTempDir;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ImageSlots slots;

    @Autowired
    private ImageVariantRegenerator regenerator;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private FileStore store;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        imaging.reset();
    }

    private ImageSlotState createState(ImageSlots configured) {
        return new ImageSlotState(jdbcClient, transactionManager, configured, clock);
    }

    private static ImageSlots createSlotsWithHeroWidth(int displayWidth) {
        return ImageSlots.resolve(
                Map.of("hero", new ImageSlotSettings(null, displayWidth, null, null, null, null, null)));
    }

    private List<String> variantNames(StoredFile file) {
        return files.variants(file.id())
                .stream()
                .map(FileVariant::name)
                .toList();
    }

    private static void deleteVariantRow(StoredFile file, String name) {
        FileTestSupport.db()
                .sql("""
                        DELETE FROM kasl.file_variant
                         WHERE name = :name AND file_id = (SELECT id FROM kasl.file WHERE public_id = :id)
                        """)
                .param("name", name)
                .param("id", file.id())
                .update();
    }

    private static int runCommand(String... commandArgs) {
        List<String> args = new ArrayList<>();
        args.add("--kasl.ops=regenerate-images");
        args.addAll(KaslPostgres.shared()
                .database().commandLineArgs(opsTempDir));
        args.addAll(List.of(commandArgs));
        return KaslApplication.ops(TestApplication.class, args.toArray(String[]::new));
    }

    @Nested
    @DisplayName("ImageSlotState.sync 테스트")
    class SyncTest {

        @Test
        @DisplayName("처음 실행에서는 달라진 슬롯이 없다")
        void sync_firstRun_reportsNothing() {
            // Given
            ImageSlotState state = createState(slots);

            // When
            List<String> changed = state.sync();

            // Then
            assertThat(changed).isEmpty();
        }

        @Test
        @DisplayName("설정이 같으면 다음 실행에서도 달라진 슬롯이 없다")
        void sync_sameSettings_reportsNothing() {
            // Given
            createState(slots).sync();

            // When
            List<String> changed = createState(slots).sync();

            // Then
            assertThat(changed).isEmpty();
        }

        @Test
        @DisplayName("보관 크기가 달라진 슬롯을 알린다")
        void sync_storeSizeChanged_reportsSlot() {
            // Given
            createState(slots).sync();

            // When
            List<String> changed = createState(createSlotsWithHeroWidth(960)).sync();

            // Then
            assertThat(changed).containsExactly("hero");
        }

        @Test
        @DisplayName("달라진 슬롯은 대시보드가 물어볼 수 있게 알아챈 시각과 함께 남는다")
        void sync_storeSizeChanged_isListedAsChanged() {
            // Given
            createState(slots).sync();
            ImageSlotState state = createState(createSlotsWithHeroWidth(960));

            // When
            state.sync();

            // Then
            assertThat(state.changed()).containsExactly(new ChangedSlot("hero", MutableClock.INITIAL));
        }

        @Test
        @DisplayName("저장 결과에 영향이 없는 변경(보관 폭이 상한에 걸린 채 표시 폭만 바뀜)은 알리지 않는다")
        void sync_displayWidthOnlyChange_reportsNothing() {
            // Given
            createState(slots).sync();

            // When
            List<String> changed = createState(createSlotsWithHeroWidth(1440)).sync();

            // Then
            assertThat(changed).isEmpty();
        }

        @Test
        @DisplayName("사본 다시 만들기가 끝난 슬롯은 알림에서 빠진다")
        void resolve_changedSlot_clearsNotice() {
            // Given
            createState(slots).sync();
            ImageSlotState state = createState(createSlotsWithHeroWidth(960));
            state.sync();

            // When
            state.resolve("hero");

            // Then
            assertThat(state.changed()).isEmpty();
        }
    }

    @Nested
    @DisplayName("ImageVariantRegenerator.regenerate 테스트")
    class RegenerateTest {

        @Test
        @DisplayName("없는 사본을 보관본에서 다시 만든다")
        void regenerate_missingVariant_recreatesIt() {
            // Given
            StoredFile file = testFiles.uploadImage("a.jpg", TestImages.jpeg(3000, 2000), "content", null, null);
            deleteVariantRow(file, "960");

            // When
            regenerator.regenerate(slots.require("content"), progress -> {
            });

            // Then
            assertThat(variantNames(file)).containsExactly("480", "960", "1440");
        }

        @Test
        @DisplayName("다시 만든 사본의 내용이 저장소에 있다")
        void regenerate_missingVariant_storesObject() {
            // Given
            StoredFile file = testFiles.uploadImage("a.jpg", TestImages.jpeg(3000, 2000), "content", null, null);
            String key = files.variants(file.id())
                    .get(1)
                    .storageKey();
            deleteVariantRow(file, "960");

            // When
            regenerator.regenerate(slots.require("content"), progress -> {
            });

            // Then
            assertThat(store.exists(key)).isTrue();
        }

        @Test
        @DisplayName("슬롯 설정에서 빠진 사본은 지운다")
        void regenerate_variantNoLongerWanted_removesIt() {
            // Given
            StoredFile file = testFiles.uploadImage("a.jpg", TestImages.jpeg(3000, 2000), "content", null, null);
            ImageSlot narrowed = ImageSlot.ofMaxHeight("content", 760, 4096, ImageFormat.JPEG, List.of(480, 960));

            // When
            regenerator.regenerate(narrowed, progress -> {
            });

            // Then
            assertThat(variantNames(file)).containsExactly("480", "960");
        }

        @Test
        @DisplayName("이미 맞는 이미지는 건드리지 않는다")
        void regenerate_upToDate_changesNothing() {
            // Given
            testFiles.uploadImage("a.jpg", TestImages.jpeg(3000, 2000), "content", null, null);

            // When
            Progress result = regenerator.regenerate(slots.require("content"), progress -> {
            });

            // Then
            assertThat(result).isEqualTo(new Progress(1, 1, 0, 0));
        }

        @Test
        @DisplayName("다른 슬롯으로 올린 이미지는 대상이 아니다")
        void regenerate_otherSlot_isNotProcessed() {
            // Given
            testFiles.uploadImage("a.jpg", TestImages.jpeg(3000, 2000), "gallery", null, null);

            // When
            Progress result = regenerator.regenerate(slots.require("content"), progress -> {
            });

            // Then
            assertThat(result.total()).isZero();
        }

        @Test
        @DisplayName("한 장이 실패해도 끝까지 돌고 실패 수를 센다")
        void regenerate_imagingFails_countsFailure() {
            // Given
            StoredFile file = testFiles.uploadImage("a.jpg", TestImages.jpeg(3000, 2000), "content", null, null);
            deleteVariantRow(file, "960");
            imaging.failWith(ImageProcessingException.Reason.FAILED);

            // When
            Progress result = regenerator.regenerate(slots.require("content"), progress -> {
            });

            // Then
            assertThat(result).isEqualTo(new Progress(1, 1, 0, 1));
        }
    }

    @Nested
    @DisplayName("regenerate-images 명령 테스트")
    class CommandTest {

        @Test
        @DisplayName("없는 슬롯이면 사용법 오류(2)로 끝난다")
        void run_unknownSlot_returnsUsage() {
            // Given
            String slot = "no-such-slot";

            // When
            int exitCode = runCommand("--slot=" + slot, "--reason=슬롯 변경");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("사유 없이 실행하면 사용법 오류(2)로 끝난다")
        void run_withoutReason_returnsUsage() {
            // Given
            String slot = "hero";

            // When
            int exitCode = runCommand("--slot=" + slot);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("imaging 설정이 없으면 실패(1)로 끝난다")
        void run_withoutImaging_fails() {
            // Given
            String slot = "hero";

            // When
            int exitCode = runCommand("--slot=" + slot, "--reason=슬롯 변경");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
        }
    }

    @Nested
    @DisplayName("ImagingGate.run 테스트 (인스턴스 사이)")
    class GateTest {

        @Test
        @DisplayName("다른 인스턴스가 imaging을 쓰는 동안에는 한도까지 기다리다 바쁨으로 끝낸다")
        void run_lockedByAnotherInstance_isBusy() {
            // Given
            DataSource dataSource = KaslPostgres.shared()
                    .database()
                    .appDataSource();
            ImagingGate other = new ImagingGate(dataSource, Duration.ofSeconds(5));
            ImagingGate gate = new ImagingGate(dataSource, Duration.ofMillis(200));

            // When & Then
            other.run(() -> {
                assertThatThrownBy(() -> gate.run(() -> "second"))
                        .isInstanceOfSatisfying(ImageProcessingException.class,
                                e -> assertThat(e.reason()).isEqualTo(ImageProcessingException.Reason.BUSY));
                return "first";
            });
        }

        @Test
        @DisplayName("앞의 인스턴스가 끝나면 잠금이 풀려 다음 인스턴스가 들어간다")
        void run_afterAnotherInstanceFinished_runs() {
            // Given
            DataSource dataSource = KaslPostgres.shared()
                    .database()
                    .appDataSource();
            new ImagingGate(dataSource, Duration.ofSeconds(5)).run(() -> "first");

            // When
            String result = new ImagingGate(dataSource, Duration.ofMillis(200)).run(() -> "second");

            // Then
            assertThat(result).isEqualTo("second");
        }

        @Test
        @DisplayName("작업이 끝나면 권고 잠금을 남기지 않는다")
        void run_done_leavesNoAdvisoryLock() {
            // Given
            DataSource dataSource = KaslPostgres.shared()
                    .database()
                    .appDataSource();

            // When
            new ImagingGate(dataSource, Duration.ofSeconds(5)).run(() -> "done");

            // Then
            assertThat(FileTestSupport.db()
                    .sql("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory'")
                    .query(Integer.class)
                    .single()).isZero();
        }
    }
}
