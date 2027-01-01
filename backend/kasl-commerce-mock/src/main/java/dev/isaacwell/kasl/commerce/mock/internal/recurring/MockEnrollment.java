package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import dev.isaacwell.kasl.commerce.CycleUnit;
import java.net.URI;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 모의 결제가 기억하는 결제 수단의 등록.
 *
 * @param id
 *            id
 * @param enrollRef
 *            모듈의 참조 번호
 * @param enrollKey
 *            등록 창에서 돌아가는 요청에 넣는 번호
 * @param windowKey
 *            등록 창 주소의 무작위 값
 * @param credential
 *            식별값
 * @param title
 *            상품 이름
 * @param amountWon
 *            한 회차의 금액
 * @param cycleUnit
 *            주기의 단위
 * @param cycleCount
 *            주기의 개수
 * @param returnUrl
 *            돌아갈 주소
 * @param cancelUrl
 *            취소하고 돌아갈 주소
 * @param status
 *            상태
 * @param scenario
 *            구매자가 선택한 결과
 * @param skipCharges
 *            선택한 결과를 적용하기 전에 정상으로 처리할 결제의 수
 * @param used
 *            한 번만 적용하는 결과를 적용했는지
 */
public record MockEnrollment(long id, String enrollRef, String enrollKey, String windowKey, String credential,
        String title, long amountWon, CycleUnit cycleUnit, int cycleCount, URI returnUrl, URI cancelUrl, Status status,
        @Nullable RecurringScenario scenario, int skipCharges, boolean used) {

    /** 상태. */
    public enum Status {

        /** 등록 창을 열었다. */
        READY,

        /** 구매자가 등록했다. */
        APPROVED,

        /** 등록이 거절되었다. */
        DECLINED,

        /** 식별값을 폐기했다. */
        REVOKED
    }

    /** 구매자와 관리자에게 표시할 이름. 등록마다 달라 결제 수단을 변경한 것을 화면에서 확인할 수 있다. */
    String displayLabel() {
        return "모의카드 " + String.format(Locale.ROOT, "%04d", id % 10_000);
    }

    /** 한 번만 적용하는 이 결과가 남아 있는지. */
    boolean pending(RecurringScenario expected) {
        return scenario == expected && !used;
    }

    /** 식별값과, 토큰이 있는 돌아갈 주소는 표시하지 않는다. */
    @Override
    public String toString() {
        return "MockEnrollment[" + enrollRef + " " + status + "]";
    }
}
