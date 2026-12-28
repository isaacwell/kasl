package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.privacy.PrivacyIncident.MailDelivery;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Notice;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 통지한 사람 수를 세는 기준. 1,000명 이상이면 신고 대상이므로(시행령 제40조 ① 1호) 겹친 사람은 한 번만 세고, 겹쳤는지 모르면 적게 세지 않는다. */
class NoticeTallyTest {

    private static Notice createNotice(NoticeKind kind, String channel, @Nullable Integer count, int unknown,
            @Nullable NoticePeople people, @Nullable MailDelivery mail) {
        return new Notice(1, kind, null, channel, null, count, unknown, people, "ALL", Map.of(), "hash", null, null,
                null, null, Instant.EPOCH, "관리자", mail, kind == NoticeKind.BREACH || kind == NoticeKind.FOLLOW_UP,
                0);
    }

    private static Notice createMail(NoticeKind kind, String channel, int count, NoticePeople people) {
        return createNotice(kind, channel, count, 0, people, new MailDelivery(0, count, 0));
    }

    private static Notice createManual(NoticeKind kind, @Nullable Integer count) {
        return createNotice(kind, "MANUAL", count, 0, null, null);
    }

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @Test
        @DisplayName("같은 경로에서 여러 번 받은 사람은 한 번만 세고, 다른 경로와 직접 알림은 겹쳤는지 몰라 최소와 최대로 센다")
        void of_severalChannels_givesRange() {
            // Given
            List<Notice> notices = List.of(
                    createMail(NoticeKind.BREACH, "member-mail", 700, new NoticePeople(700, 700)),
                    createMail(NoticeKind.FOLLOW_UP, "member-mail", 700, new NoticePeople(0, 0)),
                    createMail(NoticeKind.BREACH, "form-mail", 200, new NoticePeople(200, 200)), createManual(
                            NoticeKind.BREACH, 150));

            // When
            NoticeTally tally = NoticeTally.of(null, notices, 0);

            // Then
            assertThat(List.of(tally.leastPeople(), tally.mostPeople(), tally.subjects())).containsExactly(700, 1050,
                    1050);
        }

        @Test
        @DisplayName("관리자가 적은 정보주체 수가 통지한 사람의 가장 적은 수 이상이면 신고 판단에 그 수를 쓴다")
        void of_estimateCoversLeast_usesEstimate() {
            // Given
            List<Notice> notices = List.of(
                    createMail(NoticeKind.BREACH, "member-mail", 700, new NoticePeople(700, 700)),
                    createManual(NoticeKind.BREACH, 400));

            // When
            NoticeTally tally = NoticeTally.of(700, notices, 0);

            // Then
            assertThat(tally.subjects()).isEqualTo(700);
        }

        @Test
        @DisplayName("관리자가 적은 정보주체 수가 통지한 사람보다 적으면 그 수를 믿지 않고 가장 많은 수로 신고 대상을 판단한다")
        void of_estimateBelowLeast_usesMost() {
            // Given
            List<Notice> notices = List.of(
                    createMail(NoticeKind.BREACH, "member-mail", 700, new NoticePeople(700, 700)),
                    createManual(NoticeKind.BREACH, 400));

            // When
            NoticeTally tally = NoticeTally.of(10, notices, 0);

            // Then
            assertThat(tally.subjects()).isEqualTo(1100);
        }

        @Test
        @DisplayName("연락처를 몰라 보내지 못한 수는 추가 통지에서 다시 세지 않고, 신고 판단의 정보주체 수에 넣는다")
        void of_unknownContacts_countsOncePerChannel() {
            // Given
            Notice first = createNotice(NoticeKind.BREACH, "form-mail", 600, 500, new NoticePeople(600, 600),
                    new MailDelivery(0, 600, 0));
            Notice second = createNotice(NoticeKind.FOLLOW_UP, "form-mail", 600, 500, new NoticePeople(0, 0),
                    new MailDelivery(0, 600, 0));

            // When
            NoticeTally tally = NoticeTally.of(null, List.of(first, second), 0);

            // Then
            assertThat(List.of(tally.mostPeople(), tally.subjects())).containsExactly(600, 1100);
        }

        @Test
        @DisplayName("유출 가능성이나 유출되지 않음만 알린 사람은 통지한 사람에는 넣고 신고 판단의 정보주체 수에는 넣지 않는다")
        void of_notLeakedPeople_areNotSubjects() {
            // Given
            List<Notice> notices = List.of(createMail(NoticeKind.POSSIBILITY, "member-mail", 1500, new NoticePeople(
                    1500, 0)), createMail(NoticeKind.BREACH, "member-mail", 300, new NoticePeople(0, 300)),
                    createMail(NoticeKind.NOT_LEAKED, "member-mail", 1200, new NoticePeople(0, 0)), createManual(
                            NoticeKind.NOT_LEAKED, 2000));

            // When
            NoticeTally tally = NoticeTally.of(null, notices, 0);

            // Then
            assertThat(List.of(tally.leastPeople(), tally.mostPeople(), tally.leastSubjects(), tally.subjects()))
                    .containsExactly(2000, 3500, 300, 300);
        }

        @Test
        @DisplayName("유출 통지를 나누어 보냈으면 연락처를 모르는 수를 모두 더해 신고 대상을 놓치지 않는다")
        void of_unknownContactsOfSeveralBreachNotices_areSummed() {
            // Given
            List<Notice> notices = List.of(createNotice(NoticeKind.BREACH, "form-mail", 300, 250, new NoticePeople(300,
                    300), new MailDelivery(0, 300, 0)), createNotice(NoticeKind.BREACH, "form-mail", 300, 200,
                            new NoticePeople(300, 300), new MailDelivery(0, 300, 0)));

            // When
            NoticeTally tally = NoticeTally.of(null, notices, 0);

            // Then
            assertThat(tally.subjects()).isEqualTo(1050);
        }

        @Test
        @DisplayName("유출됐다고 적은 추가 통지로 처음 알린 사람도 신고 판단의 정보주체 수에 넣고, 모르는 연락처가 늘었으면 많은 쪽을 쓴다")
        void of_followUpReachesNewPeople_countsThem() {
            // Given
            List<Notice> notices = List.of(createNotice(NoticeKind.BREACH, "form-mail", 600, 10, new NoticePeople(600,
                    600), new MailDelivery(0, 600, 0)), createNotice(NoticeKind.FOLLOW_UP, "form-mail", 1500, 30,
                            new NoticePeople(900, 900), new MailDelivery(0, 1500, 0)));

            // When
            NoticeTally tally = NoticeTally.of(null, notices, 0);

            // Then
            assertThat(List.of(tally.leastSubjects(), tally.subjects())).containsExactly(1500, 1530);
        }
    }
}
