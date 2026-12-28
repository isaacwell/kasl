package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 신고 기능이 회원을 아는 자리. 회원 모듈({@code kasl-member})이 빈으로 등록한다. 빈이 없으면(회원 모듈이 없는 사이트) 모든 신고인이 비회원이고 게시자에게는 기능이 받아 둔 통지
 * 주소({@link ReportTarget#authorNoticeContact})로만 알린다.
 *
 * <p>
 * 신고 행의 {@code reporter_member_id}는 회원 모듈이 있을 때만 값이 생기고, 회원 모듈의 스키마 변경이 {@code kasl.member}를 가리키는 외래 키({@code ON DELETE
 * SET NULL})를 건다: 회원을 파기하면 신고는 비회원 신고처럼 남는다.
 */
@ModuleApi
public interface ReportParticipants {

    /**
     * 이 요청을 보낸 브라우저에 로그인한 회원의 id. 로그인하지 않았으면 {@code null}.
     */
    @Nullable
    Long currentMemberId(HttpServletRequest request);

    /**
     * 알림 메일을 보낼 회원의 주소와 언어. 지금 쓰는 계정이 아니면 비어 있다.
     */
    Optional<ReportTarget.NoticeContact> contact(long memberId);

    /**
     * 신고 기록 내려받기에 적을 회원의 정보주체 참조(예: {@code member:42}).
     */
    String subjectRef(long memberId);

    /**
     * 계정 정지를 예약할 수 있는지 (저작권법 제133조의2 ②·③). 회원 모듈이 예약 정지를 지원하면 참이다.
     */
    default boolean supportsScheduledSuspension() {
        return false;
    }

    /**
     * 회원 계정의 기간 정지를 예약한다. 시작 시각에 정지하고 끝 시각에 저절로 푼다. 부른 쪽의 트랜잭션 안에서 쓴다.
     *
     * @param source
     *            정지의 근거(감사 로그의 {@code source}, 예: {@code legal-request})
     * @param requestId
     *            정지를 정한 기관 등의 요청 번호
     * @return 예약했으면 참. 없는 회원이거나 예약을 지원하지 않으면 거짓
     */
    default boolean scheduleSuspension(long memberId, Instant startsAt, Instant endsAt, String source,
            long requestId) {
        return false;
    }

    /**
     * 요청이 철회되어 그 요청으로 예약한 정지를 거둔다. 아직 시작하지 않았으면 걸지 않고, 이미 정지했으면 푼다(같은 회원의 다른 예약이나 다른 까닭의 정지는 그대로 둔다). 부른 쪽의 트랜잭션 안에서
     * 쓴다.
     *
     * @return 거둔 예약의 수
     */
    default int cancelScheduledSuspension(String source, long requestId) {
        return 0;
    }

    /**
     * 요청의 글이 두 요청으로 나뉘어, 옮긴 글을 쓴 회원의 예약 정지를 새 요청에 잇는다. 그 뒤에는 새 요청이 철회될 때 거둔다. 부른 쪽의 트랜잭션 안에서 쓴다.
     *
     * @param source
     *            정지의 근거
     * @param fromRequestId
     *            원래 요청의 번호
     * @param toRequestId
     *            새 요청의 번호
     * @param memberIds
     *            옮긴 글을 쓴 회원(하나 이상)
     * @return 옮긴 예약의 수
     */
    default int moveScheduledSuspension(String source, long fromRequestId, long toRequestId, Set<Long> memberIds) {
        return 0;
    }

    /**
     * 저작권법 제103조의3 정보 제공 명령에 낼 수 있는 회원의 정보 (시행령 제44조의2: 성명, 주소, 연락처) 가운데 사이트가 가진 것. 없는 회원이면 비어 있다.
     */
    default Optional<AuthorInfo> authorInfo(long memberId) {
        return contact(memberId).map(found -> new AuthorInfo(null, null, found.email()));
    }

    /**
     * 정보 제공 명령에 낼 수 있는 작성자의 정보. 사이트가 갖지 않은 항목은 {@code null}이다.
     *
     * @param name
     *            성명
     * @param address
     *            주소
     * @param contact
     *            연락처(이메일 등)
     */
    record AuthorInfo(@Nullable String name, @Nullable String address, @Nullable String contact) {
    }
}
