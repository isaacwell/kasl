package dev.isaacwell.kasl.comment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentVisibility.MemberAccess;
import jakarta.persistence.Table;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글 대상의 시작 검사와 공개 범위: 회원 모듈이 없는데 회원 댓글을 받는 기본값이나 회원만 보는 콘텐츠, 비회원 댓글을 받는 회원 전용 대상. 공개 범위는 콘텐츠 종류에서 읽는다.
 */
class CommentSettingsTest {

    /** 콘텐츠 종류가 읽는 테이블 이름만 있는 테스트용 글. */
    @Table(name = "test_note")
    static final class Note {
    }

    private static CommentTarget createTarget(String type, CommentAudience audience) {
        return CommentTarget.of(ContentType.of(type, Note.class, "notice", "test.label", note -> "")
                .publicContent())
                .lookup(id -> Optional.empty())
                .defaults(audience, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                .build();
    }

    private static CommentTarget createMembersOnlyTarget(String type, CommentAudience audience, MemberAccess access) {
        return CommentTarget.of(ContentType.of(type, Note.class, "notice", "test.label", note -> "")
                .membersOnly(access))
                .lookup(id -> Optional.empty())
                .defaults(audience, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                .build();
    }

    private static CommentSettings createSettings(CommentTarget target, boolean members) {
        return new CommentSettings(List.of(target), members, mock(JdbcClient.class), mock(AuditLog.class),
                mock(TransactionTemplate.class), Clock.systemUTC());
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("회원 모듈이 없는데 기본값이 회원 댓글을 받으면 앱이 시작하지 않는다")
        void constructor_membersDefaultWithoutMemberModule_fails() {
            // Given
            CommentTarget target = createTarget("notice", CommentAudience.BOTH);

            // When, Then
            assertThatThrownBy(() -> createSettings(target, false)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("회원 모듈");
        }

        @Test
        @DisplayName("회원 모듈이 있으면 회원만 보는 대상이 시작한다")
        void constructor_membersOnlyWithMemberModule_passes() {
            // Given
            CommentTarget target = createMembersOnlyTarget("club-post", CommentAudience.MEMBERS,
                    (id, memberId) -> true);

            // When, Then
            assertThatCode(() -> createSettings(target, true)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("회원 모듈이 없는데 회원만 보는 대상이 있으면 아무도 쓸 수 없음(OFF)이어도 앱이 시작하지 않는다")
        void constructor_membersOnlyWithoutMemberModule_fails() {
            // Given
            CommentTarget target = createMembersOnlyTarget("club-post", CommentAudience.OFF, (id, memberId) -> true);

            // When, Then
            assertThatThrownBy(() -> createSettings(target, false)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("club-post");
        }
    }

    @Nested
    @DisplayName("build 테스트")
    class BuildTest {

        @Test
        @DisplayName("회원만 보는 대상의 기본값이 비회원 댓글을 받으면 등록되지 않는다")
        void build_membersOnlyWithGuestAudience_fails() {
            // Given, When, Then
            assertThatThrownBy(() -> createMembersOnlyTarget("club-post", CommentAudience.BOTH,
                    (id, memberId) -> true)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("club-post");
        }
    }

    @Nested
    @DisplayName("viewableBy 테스트")
    class ViewableByTest {

        @Test
        @DisplayName("회원만 보는 콘텐츠 종류의 댓글은 비회원에게도 권한 없는 회원에게도 보이지 않고, 공개 종류의 댓글은 누구에게나 보인다")
        void viewableBy_membersOnlyContentType_requiresPermittedMember() {
            // Given
            CommentTarget restricted = createMembersOnlyTarget("club-post", CommentAudience.MEMBERS,
                    (id, memberId) -> memberId == 7L);
            CommentTarget open = createTarget("notice", CommentAudience.GUESTS);

            // When
            String result = restricted.viewableBy(1, null) + " " + restricted.viewableBy(1, 8L) + " " + restricted
                    .viewableBy(1, 7L) + " " + open.viewableBy(1, null);

            // Then
            assertThat(result).isEqualTo("false false true true");
        }

        @Test
        @DisplayName("댓글 대상의 공개 범위는 콘텐츠 종류의 것을 그대로 쓴다")
        void visibility_fromContentType_isMembersOnly() {
            // Given
            CommentTarget target = createMembersOnlyTarget("club-post", CommentAudience.MEMBERS,
                    (id, memberId) -> true);

            // When
            boolean membersOnly = target.membersOnly();

            // Then
            assertThat(membersOnly).isTrue();
        }
    }
}
