package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 사이트의 기능이 회원 번호로 메일 주소와 가입 시각을 얻는 자리. 활성 회원만 답하는지 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberLookupTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberLookup members;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private long createMember(String name) {
        String email = MemberFixtures.email(name);
        MemberFixtures.activeMember(admins, mails, email, "회원 " + name);
        return MemberFixtures.memberId(email);
    }

    private static void setLocale(long id, String locale) {
        MemberFixtures.superuser()
                .sql("UPDATE kasl.member SET locale = :locale WHERE id = :id")
                .param("locale", locale)
                .param("id", id)
                .update();
    }

    private static void setStatus(long id, String status) {
        MemberFixtures.superuser()
                .sql("""
                        UPDATE kasl.member
                           SET status = :status, suspended_at = CASE WHEN :status = 'SUSPENDED' THEN status_changed_at END
                         WHERE id = :id
                        """)
                .param("status", status)
                .param("id", id)
                .update();
    }

    @Nested
    @DisplayName("contact 테스트")
    class ContactTest {

        @Test
        @DisplayName("활성 회원이면 계정의 주소와 회원이 고른 언어를 준다")
        void contact_activeMember_returnsAddressAndChosenLocale() {
            // Given
            long id = createMember("contact");
            setLocale(id, "en");

            // When & Then
            assertThat(members.contact(id)).contains(new MemberContact(MemberFixtures.email("contact"),
                    Locale.ENGLISH));
        }

        @Test
        @DisplayName("회원이 고른 언어를 사이트가 더 제공하지 않으면 기본 언어를 준다")
        void contact_localeNoLongerOffered_returnsDefaultLocale() {
            // Given
            long id = createMember("locale");
            setLocale(id, "fr");

            // When & Then
            assertThat(members.contact(id)).map(MemberContact::locale)
                    .contains(Locale.KOREAN);
        }

        @ParameterizedTest
        @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
        @DisplayName("활성이 아닌 회원이면 비어 있다")
        void contact_inactiveMember_isEmpty(String status) {
            // Given
            long id = createMember("inactive");
            setStatus(id, status);

            // When & Then
            assertThat(members.contact(id)).isEmpty();
        }

        @Test
        @DisplayName("없는 회원이면 비어 있다")
        void contact_unknownMember_isEmpty() {
            assertThat(members.contact(Long.MAX_VALUE)).isEmpty();
        }

        @Test
        @DisplayName("글자로 바꾸어도 주소가 드러나지 않는다")
        void contact_toString_hidesAddress() {
            assertThat(new MemberContact(MemberFixtures.email("hidden"), Locale.KOREAN)).hasToString(
                    "MemberContact[locale=ko]");
        }
    }

    @Nested
    @DisplayName("joinedAt 테스트")
    class JoinedAtTest {

        @Test
        @DisplayName("활성 회원이면 가입한 시각을 주고, 그 뒤에 시간이 지나도 바뀌지 않는다")
        void joinedAt_activeMember_returnsSignupTime() {
            // Given
            Instant signedUpAt = clock.instant();
            long id = createMember("joined");

            // When
            clock.advance(Duration.ofDays(3));

            // Then
            assertThat(members.joinedAt(id)).contains(signedUpAt);
        }

        @ParameterizedTest
        @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
        @DisplayName("활성이 아닌 회원이면 비어 있다")
        void joinedAt_inactiveMember_isEmpty(String status) {
            // Given
            long id = createMember("inactive");
            setStatus(id, status);

            // When & Then
            assertThat(members.joinedAt(id)).isEmpty();
        }

        @Test
        @DisplayName("없는 회원이면 비어 있다")
        void joinedAt_unknownMember_isEmpty() {
            assertThat(members.joinedAt(Long.MAX_VALUE)).isEmpty();
        }
    }
}
