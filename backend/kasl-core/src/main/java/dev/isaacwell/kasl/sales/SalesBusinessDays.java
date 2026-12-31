package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.compliance.BusinessDays;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 운영 주체의 선택(토요일을 영업일로 계산하는지)을 적용한 영업일 계산. 환급 기한처럼 법령이 "영업일"로 정한 판매의 기한을 화면, 메일, 알림이 같은 날짜로 표시하게 한다.
 *
 * <p>
 * 법령은 판매 기한의 영업일에 토요일이 들어가는지 정하지 않았다. 최고관리자가 사이트 설정에서 이유와 함께 선택하고, 선택하기 전에는 이 빈이 비어 있는 값을 돌려준다: 기본값으로 계산하면 운영 주체가 선택하지
 * 않은 기한이 법정 기한처럼 표시된다.
 *
 * <p>
 * 물건이나 유료 서비스를 파는 사이트에만 있는 빈이다. 조회할 때마다 지금 저장된 선택을 읽는다.
 */
public interface SalesBusinessDays {

    /** 운영 주체가 선택한 토요일의 처리. 아직 선택하지 않았으면 비어 있다. 주문을 받기 전에 선택했는지 확인할 때도 사용한다. */
    Optional<BusinessDays.Saturday> saturday();

    /**
     * 기준일의 다음 날부터 계산해 그 영업일째가 되는 날. 계산하는 방법은 {@link BusinessDays#add}와 같다.
     *
     * @param start
     *            기준이 되는 일이 있었던 날(한국 시간). 이 날은 계산에 넣지 않는다
     * @param days
     *            영업일의 수(1 이상)
     * @return 운영 주체가 토요일의 처리를 아직 선택하지 않았으면 비어 있다
     * @throws IllegalArgumentException
     *             {@link BusinessDays#add}와 같은 경우
     */
    Optional<LocalDate> add(LocalDate start, int days);
}
