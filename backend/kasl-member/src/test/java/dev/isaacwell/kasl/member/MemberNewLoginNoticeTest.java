package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 새 기기 로그인 알림: 그 회원에게 처음 보는 IP에서 로그인하면 본인에게 알림 메일이 간다. IP는 문서용 대역의 지어낸 주소다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberNewLoginNoticeTest {

    private static final String LOGIN = "/api/member/auth/login";

    private static final String NOTICE_SUBJECT = "새 기기에서 로그인";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MemberJobs jobs;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private int loginFrom(String email, String ip) {
        return admins.newBrowser()
                .remoteAddress(ip)
                .postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                .getStatus();
    }

    private long noticesTo(String email) {
        outbox.deliverPending();
        return mails.to(email)
                .stream()
                .filter(mail -> mail.subject()
                        .contains(NOTICE_SUBJECT))
                .count();
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("가입 뒤의 첫 로그인은 알리지 않는다")
        void login_firstEver_sendsNoNotice() {
            // Given
            String email = MemberFixtures.email("newip-first");

            // When
            MemberFixtures.activeMember(admins, mails, email, "첫 로그인");

            // Then
            assertThat(noticesTo(email)).isZero();
        }

        @Test
        @DisplayName("전에 쓰지 않던 IP에서 로그인하면 본인에게 알림 메일이 간다")
        void login_fromUnseenIp_sendsNotice() {
            // Given
            String email = MemberFixtures.email("newip-unseen");
            MemberFixtures.activeMember(admins, mails, email, "새 기기");

            // When
            int status = loginFrom(email, "203.0.113.24");

            // Then
            assertThat(status + " " + noticesTo(email)).isEqualTo("200 1");
        }

        @Test
        @DisplayName("로그인한 IP의 해시는 키 없는 SHA-256이 아니다(회원 id와 주소를 넣어 보아 되짚을 수 없다)")
        void login_fromUnseenIp_storesKeyedHash() throws NoSuchAlgorithmException {
            // Given
            String email = MemberFixtures.email("newip-keyed");
            MemberFixtures.activeMember(admins, mails, email, "해시 확인");
            String plain = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest((MemberFixtures.memberId(email) + ":203.0.113.29").getBytes(
                                    StandardCharsets.UTF_8)));

            // When
            loginFrom(email, "203.0.113.29");

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT ip_hash FROM kasl.member_login_ip")
                    .query(String.class)
                    .list()).hasSize(2)
                    .allMatch(hash -> hash.matches("[0-9a-f]{64}"))
                    .doesNotContain(plain);
        }

        @Test
        @DisplayName("알림 메일에는 로그인한 IP가 있고 링크는 없다")
        void login_fromUnseenIp_noticeHasIpAndNoLink() {
            // Given
            String email = MemberFixtures.email("newip-body");
            MemberFixtures.activeMember(admins, mails, email, "메일 내용");
            mails.clear();

            // When
            loginFrom(email, "203.0.113.25");
            outbox.deliverPending();

            // Then
            MailMessage notice = mails.lastTo(email);
            assertThat(List.of(notice.text()
                    .contains("203.0.113.25"),
                    notice.text()
                            .contains("http")))
                    .containsExactly(true, false);
        }

        @Test
        @DisplayName("같은 IP에서 다시 로그인하면 또 알리지 않는다")
        void login_fromSameIpAgain_sendsNoSecondNotice() {
            // Given
            String email = MemberFixtures.email("newip-again");
            MemberFixtures.activeMember(admins, mails, email, "같은 기기");
            loginFrom(email, "203.0.113.26");

            // When
            loginFrom(email, "203.0.113.26");

            // Then
            assertThat(noticesTo(email)).isEqualTo(1);
        }

        @Test
        @DisplayName("IPv6는 같은 /64 안의 다른 주소를 같은 곳으로 본다")
        void login_fromSameIpv6Prefix_sendsNoSecondNotice() {
            // Given
            String email = MemberFixtures.email("newip-v6");
            MemberFixtures.activeMember(admins, mails, email, "IPv6 회원");
            loginFrom(email, "2001:db8:12:34::1");

            // When
            loginFrom(email, "2001:db8:12:34:aaaa:bbbb:cccc:dddd");

            // Then
            assertThat(noticesTo(email)).isEqualTo(1);
        }

        @Test
        @DisplayName("로그인에 실패한 시도는 알리지 않고 그 IP를 아는 곳으로 적지도 않는다")
        void login_failedFromUnseenIp_recordsNothing() {
            // Given
            String email = MemberFixtures.email("newip-fail");
            MemberFixtures.activeMember(admins, mails, email, "실패한 시도");
            admins.newBrowser()
                    .remoteAddress("203.0.113.27")
                    .postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.OTHER_PASSWORD));

            // When
            loginFrom(email, "203.0.113.27");

            // Then
            assertThat(noticesTo(email)).isEqualTo(1);
        }

        @Test
        @DisplayName("DB에는 IP 원문을 두지 않는다")
        void login_fromUnseenIp_storesNoRawAddress() {
            // Given
            String email = MemberFixtures.email("newip-hash");
            MemberFixtures.activeMember(admins, mails, email, "해시 저장");

            // When
            loginFrom(email, "203.0.113.28");

            // Then
            List<String> stored = MemberFixtures.superuser()
                    .sql("SELECT ip_hash FROM kasl.member_login_ip")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();
            assertThat(stored).hasSize(2)
                    .noneMatch(value -> value.contains("203.0.113"));
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeTest {

        @Test
        @DisplayName("180일 동안 쓰지 않은 IP 기록은 지우고, 그 뒤 그 IP의 로그인은 다시 알린다")
        void purgeExpired_ipUnusedFor180Days_isForgotten() {
            // Given
            String email = MemberFixtures.email("newip-purge");
            MemberFixtures.activeMember(admins, mails, email, "오랜만의 기기");
            loginFrom(email, "203.0.113.29");
            clock.advance(Duration.ofDays(100));
            loginFrom(email, "127.0.0.1");
            clock.advance(Duration.ofDays(100));
            jobs.purgeExpired();

            // When
            loginFrom(email, "203.0.113.29");

            // Then
            assertThat(noticesTo(email)).isEqualTo(2);
        }
    }
}
