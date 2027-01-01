package dev.isaacwell.kasl.commerce.internal.subscription;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 결제 수단의 행.
 *
 * @param orderId
 *            첫 주문
 * @param subscriptionId
 *            정기 결제. 첫 주문을 확인하기 전에는 비어 있다
 * @param enrollRef
 *            등록의 참조 번호
 * @param sealed
 *            암호화한 식별값
 * @param label
 *            표시용 이름
 */
record Credential(long id, String provider, long orderId, @Nullable Long subscriptionId, String enrollRef,
        Status status, @Nullable String sealed, @Nullable String label, Instant createdAt,
        @Nullable Instant revokeRequestedAt) {

    /** 상태. */
    enum Status {
        /** 등록 창으로 이동했거나 이동하는 중. */
        PENDING,
        /** 돌아온 요청 하나가 업체에 식별값의 발급을 요청하는 중. */
        COMPLETING,
        /** 등록됨. */
        ACTIVE,
        /** 등록하지 못함. */
        FAILED,
        /** 폐기함. */
        REVOKED
    }

    /** 결제에 사용할 수 있는지. 폐기를 요청한 뒤에는 사용하지 않는다. */
    boolean usable() {
        return status == Status.ACTIVE && revokeRequestedAt == null;
    }

    /** 암호화한 값도 표시하지 않는다. */
    @Override
    public String toString() {
        return "Credential[" + id + ", " + status + "]";
    }
}
