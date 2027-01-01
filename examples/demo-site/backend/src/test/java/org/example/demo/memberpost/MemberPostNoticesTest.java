package org.example.demo.memberpost;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 동호회 게시판의 새 글 알림: 내 정보에서 신청한 회원에게만 보내고, 설정은 본인의 것만 읽고 바꾼다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class MemberPostNoticesTest {

    private static final String NOTICE = MemberPostController.BASE + "/notice";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        admins.enforceRequiredDocuments();
    }

    private AdminBrowser createMember(String name) {
        return MemberPostFixtures.createMember(admins, mails, name);
    }

    private static void turnOn(AdminBrowser member) {
        assertThat(member.putJson(NOTICE, "{\"notice\":true}")
                .getStatus()).as("설정 저장의 상태 코드")
                .isEqualTo(200);
    }

    private static boolean noticeOf(AdminBrowser member) {
        return member.json(member.get(NOTICE))
                .get("notice")
                .asBoolean();
    }

    /** 이 회원이 받은 새 글 알림. */
    private List<MailMessage> noticesTo(String name) {
        outbox.deliverPending();
        return mails.to(MemberPostFixtures.emailOf(name))
                .stream()
                .filter(mail -> mail.subject()
                        .contains("동호회 게시판"))
                .toList();
    }

    @Test
    @DisplayName("설정한 적이 없는 회원은 알림을 받지 않고, 한 회원이 바꾼 설정은 다른 회원의 설정에 닿지 않는다")
    void update_oneMember_changesOnlyOwnSetting() {
        // Given
        AdminBrowser reader = createMember("reader");
        AdminBrowser other = createMember("other");

        // When
        turnOn(reader);

        // Then
        assertThat(List.of(noticeOf(reader), noticeOf(other))).containsExactly(true, false);
    }

    @Test
    @DisplayName("새 글은 신청한 회원에게만 알리고 작성자에게는 알리지 않는다. 메일에 글의 제목과 작성자는 없다")
    void posted_mailsOnlySubscribers() {
        // Given
        AdminBrowser writer = createMember("writer");
        turnOn(writer);
        turnOn(createMember("reader"));
        createMember("other");

        // When
        MemberPostFixtures.createPost(writer, "봄 나들이", "함께 가요");

        // Then
        assertThat(List.of(noticesTo("reader").size(), noticesTo("writer").size(), noticesTo("other").size()))
                .containsExactly(1, 0, 0);
        assertThat(noticesTo("reader").getFirst()
                .text()).contains("/member/me?tab=records")
                .doesNotContain("봄 나들이", "회원 writer");
    }

    @Test
    @DisplayName("한 시간 안에 이어진 글은 다시 알리지 않고, 한 시간이 지나면 알린다")
    void posted_withinAnHour_mailsOnce() {
        // Given
        AdminBrowser writer = createMember("writer");
        turnOn(createMember("reader"));
        MemberPostFixtures.createPost(writer, "첫 글", "본문");
        MemberPostFixtures.createPost(writer, "둘째 글", "본문");
        int within = noticesTo("reader").size();

        // When
        clock.advance(Duration.ofHours(1));
        // 앞의 작성자는 그사이 이용하지 않아 로그아웃되었다
        MemberPostFixtures.createPost(createMember("late"), "셋째 글", "본문");

        // Then
        assertThat(List.of(within, noticesTo("reader").size())).containsExactly(1, 2);
    }

    @Test
    @DisplayName("바뀐 이용약관에 아직 동의하지 않은 회원도 알림을 해제할 수 있다")
    void update_beforeReagreement_isAllowed() {
        // Given
        AdminBrowser reader = createMember("reader");
        turnOn(reader);
        admins.enforceAdverseTerms();

        // When
        int status = reader.putJson(NOTICE, "{\"notice\":false}")
                .getStatus();

        // Then
        assertThat(status).isEqualTo(200);
        assertThat(noticeOf(reader)).isFalse();
    }
}
