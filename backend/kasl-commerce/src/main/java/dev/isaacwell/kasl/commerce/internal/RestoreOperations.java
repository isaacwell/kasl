package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.RefundDtos.RestoreNotice;
import java.time.Instant;

/** 환급 화면에서 확인하는 복원의 안내. */
public interface RestoreOperations {

    /** 지금의 안내. */
    RestoreNotice notice();

    /**
     * 확인을 끝낸다. 정기 결제를 제공하는 사이트이면 거부한다: 정기 결제 화면에서 해지 신청을 확인한 뒤 해제해야 한다.
     *
     * @param detectedAt
     *            화면에 표시한 복원의 시각. 그 사이에 다시 복원했으면 거부한다
     */
    RestoreNotice release(Instant detectedAt);

    /**
     * 적용하지 못한 직접 환급을 확인했음을 기록하고 목록에서 제외한다.
     *
     * @param id
     *            적용하지 못한 직접 환급
     */
    RestoreNotice confirmUnapplied(long id);
}
