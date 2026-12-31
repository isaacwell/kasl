package dev.isaacwell.kasl.sales;

import java.util.Optional;

/**
 * 관리자 화면 "사업자 정보"에 저장한 값을 사이트의 코드가 조회하는 자리. 계약 내용을 적은 문서(전자상거래법 제13조 ②)나 주문 확인 메일에 판매자의 상호, 주소, 연락처를 적을 때 쓴다. 읽기만 한다:
 * 값은 최고관리자가 관리자 화면에서만 변경한다.
 *
 * <p>
 * 물건이나 유료 서비스를 파는 사이트에만 있는 빈이다. 조회할 때마다 지금 저장된 값을 읽는다.
 */
public interface BusinessInfoLookup {

    /**
     * 모든 공개 화면의 푸터에 표시하는 것과 같은 사업자 정보. 관리자가 한 번도 저장하지 않았으면 비어 있다.
     *
     * <p>
     * 값이 있어도 {@link #complete()}가 거짓일 수 있다: 통신판매업 신고를 아직 하지 않았거나({@link PublicBusinessInfo#mailOrder()}가 {@code null}),
     * 저장한 뒤 배송하는 물건을 추가로 팔아 구매안전서비스를 선택해야 할 때다.
     */
    Optional<PublicBusinessInfo> find();

    /** 표시해야 하는 정보를 모두 입력했고 통신판매업 신고도 마쳤는지(또는 신고 면제 대상인지). 사이트 공개 준비의 "사업자 정보" 단계가 끝나는 조건과 같다. */
    boolean complete();
}
