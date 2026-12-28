package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/**
 * 자동 삭제 보류 ({@code docs/recipes/modules.md} "법적 보류와 사이트의 자동 삭제 작업"). 기한으로 지우는 작업이나 관리자의 직접 삭제를 만드는 기능이 지우기 전에 묻는다. 보류의
 * 등록·연장·해제와 사본의 열람은 코어의 "법적 보류" 화면이 한다.
 *
 * <p>
 * <b>자동 삭제 작업을 만드는 쪽</b>은 지우는 코드를 {@link #autoDelete}에 넘긴다. 보류가 걸린 대상은 그 안에서만 알 수 있다.
 *
 * <ul>
 * <li>지울 목록에서 {@link Held#heldIds(String)}의 id를 뺀다. 회원이 쓴 것이면 쓴 회원에 걸린 보류({@link Held#memberScopes()})의 기간에 쓴 것도 뺀다.
 * <li>백업에서 복원한 뒤 며칠은 코어가 그 코드를 부르지 않는다: 백업 뒤에 등록한 보류가 사라졌으므로 최고관리자가 다시 등록할 시간을 둔다.
 * <li>코어의 영구 삭제 확인({@code ContentPurges.hold})을 거치는 글은 묻지 않아도 된다: 코어가 보류를 확인 장치로 등록해 둔다. 본인의 삭제이면 까닭을
 * {@link ContentPurgeCause#AUTHOR}로 밝힌다.
 * </ul>
 *
 * 그리고 그 종류를 대상 찾기와 함께 {@link RetentionHoldType} 빈으로 등록한다(등록하지 않은 종류에는 보류를 걸 수 없다).
 *
 * <p>
 * <b>본인의 수정·삭제·탈퇴</b>: 보류를 보지 않는다. 기능은 본인의 요청을 평소대로 처리하고, 법적 근거의 보류가 덮는 내용은 걸 때 뜬 사본으로 남는다. 본인의 응답과 화면이 보류가 없을 때와 같으므로
 * 보류가 드러나지 않는다. 근거가 "기타"인 보류도 본인의 삭제를 막지 않는다: 자동 삭제만 멈춘다(코어의 영구 삭제 확인을 거치는 글도 같다).
 *
 * <p>
 * <b>관리자의 삭제</b>: 막지 않는다. 화면이 누르기 전에 {@link #adminDeletionCheck}로 까닭이 필요한지 보이고, 지우기 전에 {@link #confirmAdminDeletion}을
 * 부른다. 근거가 "기타"인 보류가 덮으면 까닭을 받아 감사 로그에 남긴다.
 */
public interface RetentionHolds {

    /**
     * 기한이 지난 것을 지우는 작업을 돌린다. 백업에서 복원한 뒤 앱이 다시 열린 날과 그 뒤 3일 동안은 {@code deletion}을 부르지 않는다: 그 뒤의 실행이 밀린 것을 지운다. 트랜잭션은 부르는
     * 쪽이 연다.
     *
     * <p>
     * 기간이 지나 저절로 지우는 것에만 쓴다. 본인이 요구한 삭제와 관리자가 직접 하는 삭제는 여기를 거치지 않는다.
     *
     * @param deletion
     *            보류가 걸린 대상을 빼고 지운 뒤 지운 수를 돌려주는 코드
     * @return 지운 수. 쉬는 동안에는 0
     */
    int autoDelete(ToIntFunction<Held> deletion);

    /**
     * 쓴 회원을 모르는 대상(관리자가 쓴 글, 휴지통의 콘텐츠)의 {@link #adminDeletionCheck(String, long, Long, Instant)}.
     */
    AdminPurgeCheck adminDeletionCheck(String targetType, long targetId);

    /**
     * 관리자가 그 대상을 직접 영구 삭제하려 할 때의 답: 그 대상을 덮는 살아 있는 보류(직접 걸린 것과, 쓴 회원에 걸려 쓴 날을 덮는 것. 자동 삭제와 같은 정의) 가운데 근거가 "기타"인 것이 있으면
     * 까닭을 받는다. 근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 막지 않는다: 걸 때 사본을 떠 두었고, 사본은 보류 상세의 "보관한 사본"에 남는다. 관리 화면은 버튼을 누르기 전에 이 답을
     * 본다.
     *
     * @param authorMemberId
     *            회원이 쓴 것이면 쓴 회원의 id. 모르면 {@code null}
     * @param writtenAt
     *            쓴 시각. 회원이 쓴 것이 아니면 {@code null}
     */
    AdminPurgeCheck adminDeletionCheck(String targetType, long targetId, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt);

    /**
     * 관리자의 직접 영구 삭제 요청을 확인한다. 관리자가 지우는 모든 경로(휴지통의 영구 삭제, 폼 제출 파기, 회원 강제 탈퇴)가 지우기 전에 부른다.
     *
     * <ul>
     * <li>근거가 "기타"인 보류가 걸려 있으면 까닭을 꼭 받고(없으면 400), 그 보류마다 감사 로그 {@code retention.hold.admin-delete}에 까닭을 남긴다. 지우는 것은 막지
     * 않는다("기타"는 법이 보존을 요구하는 근거가 아니다).
     * <li>근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 막지도 까닭을 받지도 않는다: 걸 때 뜬 사본이 보존 스키마에 남는다.
     * </ul>
     *
     * @param reason
     *            관리자가 적은 까닭. 없으면 {@code null}
     * @throws InvalidInputException
     *             "기타" 보류가 걸려 있는데 까닭이 없을 때(400)
     */
    void confirmAdminDeletion(String targetType, long targetId, @Nullable String reason);

    /**
     * 회원이 쓴 것의 {@link #confirmAdminDeletion(String, long, String)}: 쓴 회원에 걸린 보류가 쓴 날을 덮어도 같다.
     *
     * @param authorMemberId
     *            쓴 회원의 id. 모르면 {@code null}
     * @param writtenAt
     *            쓴 시각. 모르면 {@code null}
     */
    void confirmAdminDeletion(String targetType, long targetId, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt, @Nullable String reason);

    /**
     * 대상 하나를 둘로 나눌 때, 원래 대상에 직접 걸린 살아 있는 보류를 새 대상에도 이어 건다. 나누는 쪽의 트랜잭션에서, 원래 대상을 잠그고 내용을 다 옮긴 뒤에 부른다. 그 종류는
     * {@link RetentionHoldType#lockedBy}로 같은 잠금을 등록해 두어야 나누는 중에 등록된 보류를 놓치지 않는다.
     *
     * <p>
     * 새로 판단해 거는 보류가 아니라 이미 있는 보류가 덮던 것을 계속 덮는 것이다. 그래서 등록한 사람과 시각, 만료일, 본인 통지의 기록을 그대로 이어받고(이미 알린 보류를 다시 알리라고 하지 않는다),
     * 살아 있는 보류의 상한에 걸리지 않는다. 근거가 영장·법원 명령이나 법령상 보존 의무이면 새 대상의 사본도 뜬다. 감사 기록 {@code retention.hold.register}에 원래 보류의 대상을
     * {@code carried_from}으로 남긴다.
     *
     * @return 새 보류의 번호
     */
    List<Long> carryOver(String targetType, long from, long to);

    /** 자동 삭제가 건너뛸 대상. {@link #autoDelete}가 지우는 코드에 넘긴다. */
    interface Held {

        /**
         * 그 종류에서 자동 삭제를 건너뛸 대상의 id: 근거가 "기타"인 살아 있는 보류가 걸린 것. 자동 삭제 작업이 지울 목록에서 뺀다.
         */
        Set<Long> heldIds(String targetType);

        /**
         * 자동 삭제를 건너뛰게 하는 살아 있는 회원 보류(근거가 "기타"인 것). 회원이 쓴 것을 SQL로 한 번에 거르는 작업이 쓴다(회원과 기간으로 자기 테이블을 조회한다).
         */
        List<MemberScope> memberScopes();
    }

    /**
     * 살아 있는 회원 보류 하나의 범위.
     *
     * @param memberId
     *            회원의 id
     * @param from
     *            이 시각부터 쓴 것(포함). 없으면 처음부터
     * @param until
     *            이 시각 전에 쓴 것(제외). 없으면 끝없이
     */
    record MemberScope(long memberId, @Nullable Instant from, @Nullable Instant until) {

        /**
         * 그 시각에 쓴 것이 범위 안인지.
         */
        public boolean covers(Instant createdAt) {
            return (from == null || !createdAt.isBefore(from)) && (until == null || createdAt.isBefore(until));
        }
    }
}
