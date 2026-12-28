package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 회원 찾기: 결과에서 가리는 이메일을 일부만 넣어 알아낼 수 없다. */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberDataSubjectsTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static int find(AdminBrowser handler, String query) {
        return handler.json(handler.get("/api/admin/data-subjects/search?context=privacy-requests&type=member&q="
                + query))
                .get("items")
                .size();
    }

    @Nested
    @DisplayName("search 테스트")
    class SearchTest {

        @Test
        @DisplayName("닉네임은 일부로 찾고 이메일은 대소문자만 무시하고 전체가 같아야 찾는다")
        void search_nicknamePartlyAndEmailWholly() {
            // Given
            String email = MemberFixtures.email("subject-search");
            MemberFixtures.activeMember(admins, mails, email, "찾을 회원");
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            List<Integer> found = List.of(find(handler, "찾을"), find(handler, email.substring(0, 8)), find(handler,
                    email.toUpperCase(Locale.ROOT)));

            // Then
            assertThat(found).containsExactly(1, 0, 1);
        }
    }
}
