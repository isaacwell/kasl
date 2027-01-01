package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 사이트의 기능이 회원 번호로 메일 주소와 가입 시각, 지금 닉네임을 얻는 자리. 주소와 가입 시각은 활성 회원만, 닉네임은 탈퇴하지 않은 회원을 모두 답하는지 본다.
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

    @Nested
    @DisplayName("nicknames 테스트")
    class NicknamesTest {

        @Test
        @DisplayName("여러 회원의 지금 닉네임을 한 번에 주고, 닉네임을 바꾸면 바꾼 것을 준다")
        void nicknames_afterRename_returnsCurrentNicknames() {
            // Given
            long renamed = createMember("renamed");
            long other = createMember("other");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET nickname = '바꾼이름' WHERE id = :id")
                    .param("id", renamed)
                    .update();

            // When
            Map<Long, String> nicknames = members.nicknames(List.of(renamed, other, renamed));

            // Then
            assertThat(nicknames).containsOnly(Map.entry(renamed, "바꾼이름"), Map.entry(other, "회원 other"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"SUSPENDED", "APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
        @DisplayName("활성이 아니어도 탈퇴하지 않은 회원이면 닉네임을 준다")
        void nicknames_inactiveMember_isIncluded(String status) {
            // Given
            long id = createMember("inactive");
            setStatus(id, status);

            // When & Then
            assertThat(members.nicknames(List.of(id))).containsOnly(Map.entry(id, "회원 inactive"));
        }

        @Test
        @DisplayName("없는 회원은 결과에 없고, 아무도 묻지 않으면 비어 있다")
        void nicknames_unknownOrNone_isEmpty() {
            assertThat(members.nicknames(List.of(Long.MAX_VALUE))).isEmpty();
            assertThat(members.nicknames(List.of())).isEmpty();
        }
    }
}
