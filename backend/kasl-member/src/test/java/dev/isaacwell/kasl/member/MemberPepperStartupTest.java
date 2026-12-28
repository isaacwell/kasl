package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.member.internal.PasswordHasher;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * 예전 페퍼가 빠진 운영 환경의 앱을 실제로 띄워 본다: 앱 모드는 시작을 거부하고, 서버 명령 모드는 돈다.
 *
 * <p>
 * 비밀 값으로 쓰는 글자는 테스트용으로 지어낸 값이다.
 */
class MemberPepperStartupTest {

    private static final String OLD_PEPPER = "test-old-member-pepper-0123456789abcdef-0041";

    private static final String NEW_PEPPER = "test-new-member-pepper-fedcba9876543210-0042";

    private static final String OLD_ID = PasswordHasher.pepperIdOf(OLD_PEPPER);

    @TempDir
    private Path temp;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    /** 예전 페퍼로 저장한 비밀번호를 가진 회원 하나. */
    private static void createOldMember() {
        MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member (email, nickname, nickname_key, locale, status, password_hash, email_verified_at,
                                                 status_changed_at, terms_version, terms_agreed_at, created_at,
                                                 updated_at)
                        VALUES ('pepper-startup@example.com', '옛 페퍼', '옛페퍼', 'ko', 'ACTIVE', :hash, now(), now(), 1, now(), now(),
                                now())
                        """)
                .param("hash", new PasswordHasher(OLD_PEPPER, List.of(), new Argon2Hashing(1)).hash(
                        MemberFixtures.PASSWORD))
                .update();
    }

    /** 지금 페퍼만 넣은 운영 환경의 인자. */
    private String[] createProductionArgs(String... extra) {
        List<String> args = new ArrayList<>(List.of(KaslPostgres.shared()
                .database()
                .commandLineArgs(temp)
                .toArray(String[]::new)));
        // 운영 인자가 다시 주는 값은 뺀다(같은 이름을 두 번 주면 Spring이 값을 쉼표로 잇는다)
        args.removeIf(arg -> arg.startsWith("--kasl.environment=") || arg.startsWith("--kasl.files.dir="));
        String dir = temp.toString();
        args.addAll(List.of("--kasl.environment=production", "--kasl.scheduling.enabled=false",
                "--kasl.replay.dir=" + dir, "--kasl.audit.export-dir=" + dir, "--kasl.status.dir=" + dir,
                "--kasl.access.kr-ip-ranges-file=" + dir + "/kr-ip-ranges",
                "--kasl.proxy.trusted-addresses=10.89.0.2", "--kasl.maintenance.marker=" + dir + "/maint/on",
                "--kasl.legal.records-retention-years=3", "--kasl.legal.records-retention-reason=분쟁에 답하기 위해",
                "--kasl.legal.review-records-retention-years=3",
                "--kasl.legal.review-records-retention-reason=이행을 보이기 위해",
                "--kasl.legal.request-documents-retention-reason=이의에 답하기 위해",
                "--kasl.legal.access-log-keep-days=93", "--kasl.legal.preventive-measure-operator=no",
                "--kasl.legal.backup-retention-days=60", "--kasl.legal.processor-name=데모재단",
                "--spring.mail.username=smtp-user",
                "--spring.mail.password=smtp-password",
                "--kasl.security.master-key=test-master-key-0123456789abcdef-0123",
                "--kasl.member.password-pepper=" + NEW_PEPPER,
                "--kasl.member.identity.di-hmac-key=test-member-di-hmac-key-0123456789abcdef",
                "--kasl.i18n.locales=ko",
                "--kasl.frontend.manifest=classpath:fixtures/kasl-manifest.json", "--kasl.admin.path=/mgr-test01",
                "--kasl.admin.bootstrap-username=site-owner-7", "--kasl.files.dir=" + dir,
                "--kasl.media.base-url=https://media.example.org",
                "--kasl.media.signing-key=test-media-signing-key-0123456789abcdef",
                "--kasl.files.clamd.socket=/run/clamav/clamd.ctl", "--kasl.cache-purge.provider=none",
                "--kasl.imaging.base-url=http://imaging:8080", "--kasl.imaging.source-base-url=http://app:8081",
                "--kasl.imaging.source-port=0"));
        args.addAll(List.of(extra));
        return args.toArray(String[]::new);
    }

    private static void start(String[] args) {
        new SpringApplicationBuilder(MemberTestApplication.class).bannerMode(Banner.Mode.OFF)
                .run(args)
                .close();
    }

    @Nested
    @DisplayName("memberPepperStartupCheck 테스트")
    class MemberPepperStartupCheckTest {

        @Test
        @DisplayName("운영 환경에서 페퍼만 바꾸고 예전 페퍼를 넣지 않으면, 필요한 지문과 회원 수를 알리고 앱이 시작하지 않는다")
        void start_productionWithoutPreviousPepper_fails() {
            // Given
            createOldMember();
            String[] args = createProductionArgs();

            // When & Then
            assertThatThrownBy(() -> start(args)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("지문 " + OLD_ID + "의 예전 페퍼로 저장한 비밀번호를 가진 회원이 1명")
                    .hasMessageNotContaining(OLD_PEPPER)
                    .hasMessageNotContaining(NEW_PEPPER);
        }

        @Test
        @DisplayName("예전 페퍼를 함께 넣으면 시작한다")
        void start_productionWithPreviousPepper_starts() {
            // Given
            createOldMember();
            String[] args = createProductionArgs("--kasl.member.previous-peppers.20261224=" + OLD_PEPPER);

            // When & Then
            assertThatCode(() -> start(args)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("예전 페퍼가 없어 앱이 시작하지 않는 때에도 서버 명령은 돈다: 문제를 살피는 명령까지 막지 않는다")
        void ops_productionWithoutPreviousPepper_runs() {
            // Given
            createOldMember();
            String[] args = createProductionArgs("--kasl.ops=list-commands");

            // When
            int exitCode = KaslApplication.ops(MemberTestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }
    }
}
