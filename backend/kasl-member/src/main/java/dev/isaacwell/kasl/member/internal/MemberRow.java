package dev.isaacwell.kasl.member.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * {@code kasl.member}의 한 행.
 *
 * @param id
 *            회원 id
 * @param email
 *            로그인 아이디(소문자)
 * @param nickname
 *            화면에 보이는 이름
 * @param locale
 *            메일의 언어(BCP 47)
 * @param status
 *            상태
 * @param passwordHash
 *            비밀번호 해시. 복원 뒤 다시 적용이 지웠으면 {@code null}이고, 재설정해야 비밀번호로 로그인할 수 있다
 * @param failedLoginCount
 *            이어진 로그인 실패 횟수
 * @param lockedUntil
 *            잠금이 풀리는 시각. 잠기지 않았으면 {@code null}이고, 지난 시각이면 풀린 것이다
 * @param twoStepLockedUntil
 *            2단계 로그인의 두 번째 확인이 풀리는 시각. 인증 코드를 한도만큼 틀렸을 때만 채운다. 잠기지 않았으면 {@code null}이고, 지난 시각이면 풀린 것이다
 * @param lastLoginAt
 *            마지막 로그인
 * @param emailVerifiedAt
 *            이메일을 확인한 시각
 * @param statusChangedAt
 *            상태가 바뀐 시각
 * @param suspendedAt
 *            정지한 시각. 정지 중이 아니면 {@code null}
 * @param identityCheck
 *            복원 뒤 이메일 주소가 이전 값으로 돌아가 본인 확인이 필요한 정지인지. 이 정지에는 로그인 화면의 탈퇴·삭제를 열지 않는다
 * @param twoStepEnabledAt
 *            회원이 2단계 로그인을 켠 시각. 사용하지 않으면 {@code null}
 * @param policyVersion
 *            가입하거나 다시 확인한 처리방침의 버전 번호
 * @param termsVersion
 *            동의한 이용약관의 버전 번호
 * @param termsAgreedAt
 *            이용약관에 동의한 시각
 * @param dormantNoticeAt
 *            장기 미이용 파기를 미리 알린 시각
 * @param createdAt
 *            가입 신청 시각
 * @param version
 *            낙관적 잠금 버전
 */
public record MemberRow(long id, String email, String nickname, String locale, MemberStatus status,
        @Nullable String passwordHash, int failedLoginCount, @Nullable Instant lockedUntil,
        @Nullable Instant twoStepLockedUntil,
        @Nullable Instant lastLoginAt, Instant emailVerifiedAt, Instant statusChangedAt,
        @Nullable Instant suspendedAt, boolean identityCheck, @Nullable Instant twoStepEnabledAt,
        @Nullable String policyVersion, int termsVersion,
        Instant termsAgreedAt,
        @Nullable Instant dormantNoticeAt,
        Instant createdAt, long version) {

    /**
     * 비밀번호 로그인이 지금 잠겨 있는지. 주소만 알면 남이 걸 수 있는 잠금이라 비밀번호를 받는 첫 확인만 막는다.
     */
    public boolean lockedAt(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /**
     * 2단계 로그인의 두 번째 확인이 지금 잠겨 있는지. 첫 확인을 통과한 사람이 인증 코드를 한도만큼 틀렸을 때만 걸린다.
     */
    public boolean twoStepLockedAt(Instant now) {
        return twoStepLockedUntil != null && twoStepLockedUntil.isAfter(now);
    }

    /**
     * 비밀번호나 소셜 계정으로 로그인한 뒤 한 번 더 확인해야 하는지(2단계 로그인).
     */
    public boolean twoStep() {
        return twoStepEnabledAt != null;
    }

    /**
     * 이메일과 해시가 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "MemberRow[id=" + id + ", status=" + status + "]";
    }
}
