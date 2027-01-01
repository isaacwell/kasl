package dev.isaacwell.kasl.commerce.mock.internal;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** 모의 결제창에서 선택하는 결과. */
public enum MockScenario {

    /** 돌아온 뒤 확정한다. */
    APPROVE,

    /** 돌아오기 전에 대금이 확정된다. */
    CAPTURED_FIRST,

    /** 잔액 부족. */
    DECLINED_BALANCE,

    /** 한도 초과. */
    DECLINED_LIMIT,

    /** 카드사의 거절. */
    DECLINED_ISSUER,

    /** 구매자의 취소. */
    BUYER_CANCELLED,

    /** 확정하고 응답을 보내지 않는다. 통지도 보내지 않는다. */
    RESPONSE_LOST,

    /** 결제창에서 확정되고 구매자가 돌아가지 않는다. 통지도 보내지 않는다. */
    NOT_RETURNED,

    /** 통지가 늦게 도착한다. */
    NOTICE_DELAYED,

    /** 통지가 세 번 도착한다. */
    NOTICE_DUPLICATED,

    /** 결제창에서 확정되고 통지가 먼저 도착한 뒤 구매자가 돌아간다. */
    NOTICE_FIRST,

    /** 승인된 금액이 주문과 다르다. */
    AMOUNT_MISMATCH,

    /** 사이트의 주문 처리가 한 번 실패한다. 통지를 보내지 않는다: 통지를 받은 사이트가 바로 다시 처리하면 실패한 상태를 확인할 수 없다. */
    SITE_FAILURE;

    /** 거절의 이유의 문구 키와 복귀 요청에 넣는 값. 거절이 아니면 {@code null}이다. */
    @Nullable
    String declineReason() {
        return switch (this) {
            case DECLINED_BALANCE -> "balance";
            case DECLINED_LIMIT -> "limit";
            case DECLINED_ISSUER -> "issuer";
            default -> null;
        };
    }

    /** 결제창에서 바로 확정되는지. */
    boolean capturedInWindow() {
        return this == CAPTURED_FIRST || this == NOT_RETURNED || this == NOTICE_FIRST;
    }

    /** 확정한 뒤 통지를 보내는지. */
    boolean notifies() {
        return this != RESPONSE_LOST && this != NOT_RETURNED && this != SITE_FAILURE;
    }

    /** 문구 키와 폼의 값. */
    String code() {
        return name().toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    static Optional<MockScenario> ofCode(@Nullable String code) {
        return Arrays.stream(values())
                .filter(scenario -> scenario.code()
                        .equals(code))
                .findFirst();
    }
}
