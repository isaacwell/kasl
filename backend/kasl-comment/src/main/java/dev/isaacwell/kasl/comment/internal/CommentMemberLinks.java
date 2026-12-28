package dev.isaacwell.kasl.comment.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 댓글과 회원을 잇는 자리. 회원 테이블({@code kasl.member}, {@code kasl.comment_member_author})은 회원 모듈이 있을 때만 있으므로, 회원 연결 구성이 구현을 넣고
 * 없으면 {@link #NONE}을 쓴다(회원 댓글이 없는 사이트).
 */
public interface CommentMemberLinks {

    /** 회원 모듈이 없는 사이트. */
    CommentMemberLinks NONE = new CommentMemberLinks() {

        @Override
        public boolean available() {
            return false;
        }

        @Override
        public void link(long commentId, long memberId) {
            throw new IllegalStateException("회원 모듈이 없는 사이트에는 회원 댓글이 없습니다");
        }

        @Override
        public Map<Long, MemberAuthor> authors(Collection<Long> commentIds) {
            return Map.of();
        }

        @Override
        public Optional<Long> memberOf(long commentId) {
            return Optional.empty();
        }

        @Override
        public List<Long> pendingOf(long threadId, long memberId) {
            return List.of();
        }

        @Override
        public int ownCount(long memberId) {
            return 0;
        }

        @Override
        public List<Long> ownIds(long memberId, long offset, int limit) {
            return List.of();
        }

        @Override
        public List<Long> writtenBy(long memberId, @Nullable Instant from, @Nullable Instant until) {
            return List.of();
        }

        @Override
        public Optional<NoticeRecipient> noticeRecipient(long memberId) {
            return Optional.empty();
        }

        @Override
        public boolean noticeWanted(long memberId) {
            return true;
        }

        @Override
        public void setNoticeWanted(long memberId, boolean wanted) {
            throw new IllegalStateException("회원 모듈이 없는 사이트에는 회원의 알림 설정이 없습니다");
        }
    };

    /** 회원 모듈이 있는지. */
    boolean available();

    /** 회원 댓글의 작성자를 적는다(댓글을 넣은 트랜잭션에서). */
    void link(long commentId, long memberId);

    /** 회원 댓글들의 작성자(지금 닉네임). 탈퇴한 회원의 댓글은 결과에 없다. */
    Map<Long, MemberAuthor> authors(Collection<Long> commentIds);

    /** 회원 댓글의 작성자 id. 회원 댓글이 아니거나 탈퇴했으면 비어 있다. */
    Optional<Long> memberOf(long commentId);

    /** 이 글에서 그 회원이 쓴 승인 대기 댓글의 id(오래된 순). */
    List<Long> pendingOf(long threadId, long memberId);

    /** 그 회원이 쓴 댓글의 수(지운 것 제외). */
    int ownCount(long memberId);

    /** 그 회원이 쓴 댓글의 id(지운 것 제외, 최근 것부터). */
    List<Long> ownIds(long memberId, long offset, int limit);

    /**
     * 그 회원이 그 기간에 쓴 댓글의 id(지운 것으로 표시한 것까지). 회원에 걸린 자동 삭제 보류가 쓴다.
     *
     * @param from
     *            이 시각부터(포함). 없으면 처음부터
     * @param until
     *            이 시각 전까지(제외). 없으면 끝없이
     */
    List<Long> writtenBy(long memberId, @Nullable Instant from, @Nullable Instant until);

    /** 그 회원에게 메일을 보낼 때 볼 것(계정 주소와 언어, 계정 상태, 알림 설정). 탈퇴했으면 비어 있다. */
    Optional<NoticeRecipient> noticeRecipient(long memberId);

    /** 회원의 댓글 알림 설정(내 정보). 설정한 적이 없으면 참이다. */
    boolean noticeWanted(long memberId);

    /** 회원의 댓글 알림 설정을 바꾼다. */
    void setNoticeWanted(long memberId, boolean wanted);

    /**
     * 메일을 받을 회원.
     *
     * @param email
     *            계정 이메일
     * @param locale
     *            회원이 고른 언어
     * @param active
     *            쓸 수 있는 계정인지(정지·승인 대기·보호자 동의 필요가 아님)
     * @param wanted
     *            댓글 알림을 받는지(내 정보의 설정)
     */
    record NoticeRecipient(String email, String locale, boolean active, boolean wanted) {
    }

    /**
     * 회원 댓글의 작성자.
     *
     * @param memberId
     *            회원 id(공개 응답에는 내지 않는다)
     * @param nickname
     *            지금 닉네임
     */
    record MemberAuthor(long memberId, String nickname) {
    }
}
