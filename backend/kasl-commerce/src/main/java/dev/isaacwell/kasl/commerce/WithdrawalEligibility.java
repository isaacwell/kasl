package dev.isaacwell.kasl.commerce;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 지금 청약철회를 할 수 있는지와 기한. 모듈이 만든다. 접근자가 추가될 수 있다.
 *
 * <p>
 * 날짜로 계산한 결과이고 접수를 제한하는 판정이 아니다: 기간의 시작을 늦추는 사정(주소의 변경, 방해 행위)은 모듈이 알 수 없으므로 관리자는 기간과 관계없이 신청을 등록할 수 있다.
 */
public interface WithdrawalEligibility {

    /** 구매자의 화면에 신청을 표시하는지. 확인된 주문이고, 계산한 기간 안이고, 아직 신청하지 않은 상품이 남아 있을 때다. */
    boolean open();

    /** 단순 변심으로 할 수 있는 마지막 날. 계약 내용을 적은 문서를 받지 못했거나 공급을 시작하지 않았으면 기간이 시작하지 않아 비어 있다. */
    Optional<LocalDate> until();

    /** 표시·광고나 계약과 다를 때 할 수 있는 마지막 날(공급받은 날부터 3개월). 그 사실을 안 날부터 30일의 제한은 신청할 때 확인한다. */
    Optional<LocalDate> untilNotAsAgreed();

    /** 신청할 수 있는 상품의 순서와 수량. 주문한 수량에서 이미 수락했거나 처리하는 중인 수량을 뺐고, 남은 수량이 없는 상품은 없다. */
    Map<Integer, Integer> available();

    /** 처리하는 중인 신청. 접수한 순서다. */
    List<? extends WithdrawalView> pending();

    /** 주문할 때 선언하고 표시한 제한이 있는 상품. 표시·광고나 계약과 다른 경우에는 적용되지 않는다. */
    List<? extends OrderLineView> restrictedLines();
}
