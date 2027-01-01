package dev.isaacwell.kasl.member;

import org.springframework.util.unit.DataSize;

/**
 * 범위에 올릴 수 있는 회원에게 적용할 집계 대상과 한도({@link MemberUploadQuotas}의 답).
 *
 * @param account
 *            용량을 집계할 범위. 보통 요청의 범위 그대로이고, 하위 모임의 업로드를 상위 단체의 용량으로 집계하려면 다른 범위를 지정한다. 회원 본인은 지정할 수 없다
 * @param quota
 *            그 범위의 총 용량 한도
 */
public record MemberUploadAllowance(MemberUploadScope account, DataSize quota) {

    /**
     * 값을 검증한다.
     */
    public MemberUploadAllowance {
        if (account.isOwn()) {
            throw new IllegalArgumentException("회원 본인의 용량은 kasl.member.upload.quota로 정합니다. 단체의 범위를 지정하세요");
        }
        if (quota.isNegative()) {
            throw new IllegalArgumentException("총 용량 한도는 0 이상이어야 합니다: " + quota);
        }
    }
}
