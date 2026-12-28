package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AdminLoginIps;
import dev.isaacwell.kasl.auth.internal.AdminMails;
import dev.isaacwell.kasl.auth.internal.AdminRecoveryCodes;
import dev.isaacwell.kasl.auth.internal.AdminRoleRepository;
import dev.isaacwell.kasl.auth.internal.AdminTokens;
import dev.isaacwell.kasl.auth.internal.AdminUserRepository;
import dev.isaacwell.kasl.auth.internal.EmailVerification;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 앞 링크 메일의 발송 결과가 새 링크를 발급한 뒤에 돌아온 경우. 링크 메일은 스레드 둘이 요청 처리 밖에서 보내므로 결과의 순서가 뒤바뀔 수 있다. 여기서는 새 링크를 먼저 보내고 앞 링크를 나중에 보내 같은
 * 순서를 만든다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminLateMailFailureTest {

    private static final String SENDER = "보낸 관리자";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private MailComposer composer;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private AdminUserRepository userRepository;

    @Autowired
    private AdminRoleRepository roleRepository;

    @Autowired
    private AdminRecoveryCodes recoveryCodes;

    @Autowired
    private AdminLoginIps loginIps;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AdminTokens tokens;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    /** 다시 적용 기록을 쓰는 폴더. */
    @TempDir
    private Path replayDir;

    private ReplayLog replayLog;

    /** 다시 적용 기록을 임시 폴더에 쓰는 것 말고는 앱의 것과 같다. */
    private AdminMails adminMails;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
        mails.clear();
        replayLog = new ReplayLog(clock, replayDir, "app-test", null);
        adminMails = new AdminMails(composer, outbox, userRepository, roleRepository, tokens, recoveryCodes, loginIps,
                replayLog, jdbcClient, transactionManager);
    }

    @AfterEach
    void closeReplayLog() {
        replayLog.destroy();
    }

    private void send(AdminLink link, boolean fails) {
        mails.failing(fails);
        adminMails.sendSetupLink(link, SENDER, null, clock.instant());
    }

    private AdminLink invite() {
        return admins.invite(roles.superAdminRole()
                .id());
    }

    private boolean usable(String token, AdminTokenKind kind) {
        return tokens.findUsable(token, Set.of(kind))
                .isPresent();
    }

    private String mailStatus(long id) {
        return String.valueOf(accounts.get(id)
                .linkMailStatus());
    }

    private static int sendFailureAudits() {
        return AuthTestSupport.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'mail.send.failure'")
                .query(Integer.class)
                .single();
    }

    /** 다시 적용할 "링크 모두 취소"를 적은 줄의 수. */
    private long tokenRevokeReplays() {
        replayLog.destroy();
        try (Stream<Path> files = Files.list(replayDir)) {
            long lines = 0;
            for (Path file : files.toList()) {
                lines += Files.readAllLines(file)
                        .stream()
                        .filter(line -> line.contains("admin.token.revoke"))
                        .count();
            }
            return lines;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Nested
    @DisplayName("sendSetupLink 테스트")
    class SendSetupLinkTest {

        @Test
        @DisplayName("앞 초대의 발송 실패가 늦게 돌아와도 새 초대 링크와 그 발송 결과는 그대로다. 실패는 감사 로그에 남는다")
        void sendSetupLink_lateFailure_keepsNewInvite() {
            // Given
            AdminLink first = invite();
            AdminLink second = accounts.reissueInvite(first.adminUserId(), "다시 보냄");
            send(second, false);

            // When
            send(first, true);

            // Then
            assertThat(List.of(usable(second.token(), AdminTokenKind.INVITE), usable(first.token(),
                    AdminTokenKind.INVITE))).containsExactly(true, false);
            assertThat(mailStatus(first.adminUserId()) + " " + tokenRevokeReplays() + " " + sendFailureAudits())
                    .isEqualTo("SENT 0 1");
        }

        @Test
        @DisplayName("앞 초대의 발송 실패가 늦게 돌아와도 새 재설정 링크와 그 발송 결과는 그대로다")
        void sendSetupLink_lateFailure_keepsNewReset() {
            // Given
            AdminLink first = invite();
            AdminLink second = accounts.issueResetLink(first.adminUserId(), "재설정");
            send(second, false);

            // When
            send(first, true);

            // Then
            assertThat(usable(second.token(), AdminTokenKind.RESET) + " " + mailStatus(first.adminUserId()))
                    .isEqualTo("true SENT");
        }

        @Test
        @DisplayName("새 링크를 보내지 못한 뒤에 앞 링크의 발송 성공이 돌아와도 발송 실패로 남는다")
        void sendSetupLink_lateSuccess_keepsNewFailure() {
            // Given
            AdminLink first = invite();
            AdminLink second = accounts.reissueInvite(first.adminUserId(), "다시 보냄");
            send(second, true);

            // When
            send(first, false);

            // Then
            assertThat(usable(second.token(), AdminTokenKind.INVITE) + " " + mailStatus(first.adminUserId()))
                    .isEqualTo("false FAILED");
        }

        @Test
        @DisplayName("가장 최근 링크를 보내지 못하면 그 링크를 버리고 발송 실패와 다시 적용할 기록을 남긴다")
        void sendSetupLink_latestFails_revokesAndRecords() {
            // Given
            AdminLink link = invite();

            // When
            send(link, true);

            // Then
            assertThat(usable(link.token(), AdminTokenKind.INVITE) + " " + mailStatus(link.adminUserId()) + " "
                    + tokenRevokeReplays()).isEqualTo("false FAILED 1");
        }
    }

    @Nested
    @DisplayName("확인 링크 테스트")
    class ConfirmLinkTest {

        @Test
        @DisplayName("앞 이메일 확인 메일의 발송 실패가 늦게 돌아와도 새 확인 링크는 쓸 수 있다")
        void sendEmailVerification_lateFailure_keepsNewLink() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminTokens.Issued first = tokens.issue(admin.id(), AdminTokenKind.EMAIL_VERIFY, Duration.ofHours(1));
            AdminTokens.Issued second = tokens.issue(admin.id(), AdminTokenKind.EMAIL_VERIFY, Duration.ofHours(1));
            mails.failing(true);

            // When
            adminMails.sendEmailVerification(new EmailVerification(admin.username(),
                    "late-0199@example.org", first.token(), "https://example.org/verify", first.expiresAt()), null,
                    clock.instant());

            // Then
            assertThat(List.of(usable(first.token(), AdminTokenKind.EMAIL_VERIFY), usable(second.token(),
                    AdminTokenKind.EMAIL_VERIFY))).containsExactly(false, true);
        }

        @Test
        @DisplayName("앞 복구 확인 메일의 발송 실패가 늦게 돌아와도 새 복구 링크는 쓸 수 있다")
        void sendRecoveryConfirm_lateFailure_keepsNewLink() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminTokens.Issued first = tokens.issue(admin.id(), AdminTokenKind.RECOVERY_CONFIRM, Duration.ofHours(1));
            AdminTokens.Issued second = tokens.issue(admin.id(), AdminTokenKind.RECOVERY_CONFIRM, Duration.ofHours(
                    1));
            mails.failing(true);

            // When
            adminMails.sendRecoveryConfirm(admin.username(), "late-0199@example.org",
                    "https://example.org/recovery", first, null, clock.instant());

            // Then
            assertThat(List.of(usable(first.token(), AdminTokenKind.RECOVERY_CONFIRM), usable(second.token(),
                    AdminTokenKind.RECOVERY_CONFIRM))).containsExactly(false, true);
        }
    }
}
