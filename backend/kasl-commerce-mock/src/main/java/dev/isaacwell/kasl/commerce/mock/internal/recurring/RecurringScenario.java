package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** 등록 창에서 선택하는 결과. */
public enum RecurringScenario {

    /** 등록하고 회차마다 결제된다. */
    ENROLL,

    /** 등록이 거절된다. */
    DECLINED,

    /** 구매자의 취소. */
    BUYER_CANCELLED,

    /** 등록하고 식별값의 응답을 한 번 보내지 않는다. */
    ENROLL_RESPONSE_LOST,

    /** 결제가 한 번 거절된 뒤 성공한다. */
    DECLINE_ONCE,

    /** 결제가 계속 거절된다. */
    DECLINE_ALWAYS,

    /** 결제하고 응답을 한 번 보내지 않는다. */
    CHARGE_LOST_PAID,

    /** 결제하지 않고 응답을 한 번 보내지 않는다. */
    CHARGE_LOST_UNPAID,

    /** 식별값의 폐기가 한 번 실패한다. */
    REVOKE_FAILS;

    /** 문구 키와 폼의 값. */
    String code() {
        return name().toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    static Optional<RecurringScenario> ofCode(@Nullable String code) {
        return Arrays.stream(values())
                .filter(scenario -> scenario.code()
                        .equals(code))
                .findFirst();
    }
}
