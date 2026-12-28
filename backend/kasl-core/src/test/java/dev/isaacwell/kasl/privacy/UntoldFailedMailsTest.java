package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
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

/** 전송하지 못한 통지 이메일을 직접 알림이 채웠는지. 받지 못한 대상이 남았는데 채운 것으로 세면 알려야 할 사람을 놓친다(제34조 ①). */
class UntoldFailedMailsTest {

    private static final Map<String, Group> CHANNELS = Map.of("member-mail", Group.MEMBERS, "form-mail",
            Group.FORM_SUBMITTERS, "comment-mail", Group.GUEST_COMMENTERS);

    private static final String ALL = IncidentNoticeDraft.ALL;

    private static final String MEMBERS = Group.MEMBERS.name();

    private static final String FORM = Group.FORM_SUBMITTERS.name();

    private static final String COMMENT = Group.GUEST_COMMENTERS.name();

    private static Notice createNotice(String channel, String variant, @Nullable Integer count,
            @Nullable MailDelivery mail, int minute) {
        return new Notice(minute + 1, NoticeKind.BREACH, null, channel, null, count, 0, null, variant, Map.of(),
                "hash", null, null, null, null, Instant.EPOCH.plusSeconds(minute * 60L), "관리자", mail, true, 0);
    }

    /** 열 명에게 보내 {@code failed}명에게 전송하지 못한 이메일. */
    private static Notice createMail(String channel, int failed, int minute) {
        return createNotice(channel, ALL, 10, new MailDelivery(0, 10 - failed, failed), minute);
    }

    private static Notice createManual(String variant, @Nullable Integer count, int minute) {
        return createNotice("MANUAL", variant, count, null, minute);
    }

    private static int count(Notice... notices) {
        return PrivacyIncident.untoldFailedMails(List.of(notices), IncidentStatus.OPEN, CHANNELS);
    }

    @Nested
    @DisplayName("대상이 정해진 직접 알림")
    class GroupVariantTest {

        @Test
        @DisplayName("다른 대상에게 알린 사람 수로 채우지 않아, 회원에게 알릴 때까지 회원에게 보낸 이메일이 남는다")
        void untold_otherGroupsTold_keepsMembers() {
            // Given
            Notice members = createMail("member-mail", 2, 0);
            Notice form = createMail("form-mail", 1, 0);
            Notice comment = createMail("comment-mail", 1, 0);
            Notice toForm = createManual(FORM, 1, 5);
            Notice toComment = createManual(COMMENT, 1, 6);

            // When
            int none = count(members, form, comment);
            int first = count(members, form, comment, toForm);
            int second = count(members, form, comment, toForm, toComment);
            int all = count(members, form, comment, toForm, toComment, createManual(MEMBERS, 2, 7));

            // Then
            assertThat(List.of(none, first, second, all)).containsExactly(4, 3, 2, 0);
        }

        @Test
        @DisplayName("사람 수를 적지 않았으면 그 대상에게만 모두 알린 것으로 본다")
        void untold_countMissing_clearsOnlyThatGroup() {
            // When
            int untold = count(createMail("member-mail", 2, 0), createMail("form-mail", 1, 0), createManual(FORM,
                    null, 5));

            // Then
            assertThat(untold).isEqualTo(2);
        }

        @Test
        @DisplayName("같은 대상에게 보낸 여러 통지가 실패했으면 같은 사람일 수 있어 한 번 알린 것으로 모두 채운다")
        void untold_sameGroupFailedTwice_toldOnce() {
            // When
            int untold = count(createMail("member-mail", 2, 0), createMail("member-mail", 2, 1), createManual(MEMBERS,
                    2, 5));

            // Then
            assertThat(untold).isZero();
        }

        @Test
        @DisplayName("이메일을 보내기 전에 알린 기록은 세지 않고, 같은 분에 알린 기록은 센다")
        void untold_toldBeforeMail_isNotCounted() {
            // When
            int before = count(createManual(MEMBERS, 2, 4), createMail("member-mail", 2, 5));
            int sameMinute = count(createMail("member-mail", 2, 5), createManual(MEMBERS, 2, 5));

            // Then
            assertThat(List.of(before, sameMinute)).containsExactly(2, 0);
        }

        @Test
        @DisplayName("경로가 알리는 대상을 모르면(모듈을 뺌) 대상이 정해진 직접 알림으로 채우지 않는다")
        void untold_unknownChannel_staysUntold() {
            // When
            int untold = count(createMail("gone-mail", 1, 0), createManual(MEMBERS, 1, 5));

            // Then
            assertThat(untold).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("대상을 가릴 수 없는 직접 알림")
    class SharedVariantTest {

        @Test
        @DisplayName("여러 대상의 부족한 수를 합한 것과 비교해 한 번만 쓴다")
        void untold_toldAnyone_isSpentOnce() {
            // Given
            Notice members = createMail("member-mail", 2, 0);
            Notice form = createMail("form-mail", 1, 0);

            // When
            int two = count(members, form, createManual(ALL, 2, 5));
            int three = count(members, form, createManual(ALL, 2, 5), createManual(IncidentNoticeDraft.OTHER_TEXT, 1,
                    6));

            // Then
            assertThat(List.of(two, three)).containsExactly(3, 0);
        }

        @Test
        @DisplayName("대상이 정해진 직접 알림으로 채우고 남은 수만 채우면 된다")
        void untold_groupToldFirst_needsOnlyTheRest() {
            // When
            int untold = count(createMail("member-mail", 2, 0), createMail("form-mail", 1, 0), createManual(FORM, 1,
                    5), createManual(ALL, 2, 6));

            // Then
            assertThat(untold).isZero();
        }

        @Test
        @DisplayName("한 대상의 여러 통지는 가장 많이 부족한 것 하나만 합한다")
        void untold_sameGroupFailedTwice_isSummedOnce() {
            // When
            int untold = count(createMail("member-mail", 2, 0), createMail("member-mail", 1, 1), createMail(
                    "form-mail", 1, 1), createManual(ALL, 3, 5));

            // Then
            assertThat(untold).isZero();
        }

        @Test
        @DisplayName("알린 뒤에 실패한 다른 대상의 이메일은 앞서 채운 이메일을 되살리지 않는다")
        void untold_laterMailFails_keepsEarlierCleared() {
            // When
            int untold = count(createMail("member-mail", 2, 0), createManual(ALL, 2, 5), createMail("form-mail", 4,
                    6));

            // Then
            assertThat(untold).isEqualTo(4);
        }

        @Test
        @DisplayName("나중에 보낸 이메일부터 채우고 남은 사람이 모자라면 앞서 보낸 이메일이 남는다")
        void untold_laterMailUsesShared_leavesEarlier() {
            // When
            int untold = count(createMail("member-mail", 2, 0), createMail("form-mail", 2, 5), createManual(ALL, 1, 3),
                    createManual(ALL, 2, 6));

            // Then
            assertThat(untold).isEqualTo(2);
        }

        @Test
        @DisplayName("사람 수를 적지 않았거나 홈페이지에 게시했으면 그 전에 보낸 모든 대상에게 알린 것으로 본다")
        void untold_countMissingOrPosted_clearsEveryGroup() {
            // Given
            Notice members = createMail("member-mail", 2, 0);
            Notice form = createMail("form-mail", 1, 0);
            Notice late = createMail("comment-mail", 1, 9);

            // When
            int manual = count(members, form, createManual(ALL, null, 5), late);
            int posted = count(members, form, createNotice("POSTING", IncidentNoticeDraft.POSTING, null, null, 5),
                    late);

            // Then
            assertThat(List.of(manual, posted)).containsExactly(1, 1);
        }
    }

    @Test
    @DisplayName("종결한 사고에서는 직접 알림을 보지 않는다")
    void untold_closed_ignoresManual() {
        // When
        int untold = PrivacyIncident.untoldFailedMails(List.of(createMail("member-mail", 2, 0), createManual(MEMBERS,
                2, 5)), IncidentStatus.CLOSED, CHANNELS);

        // Then
        assertThat(untold).isEqualTo(2);
    }
}
