package dev.isaacwell.kasl.sales.internal;

import org.jspecify.annotations.Nullable;

/**
 * 관리자 화면이 쓰는 사업자 정보의 지금 값. 적지 않은 글 칸은 빈 글이고, 선택하지 않은 것은 {@code null}이다.
 *
 * @param tradeName
 *            상호. 처리방침의 개인정보처리자 이름을 그대로 쓴다. 정하지 않았으면(개발 환경) {@code null}
 * @param representative
 *            대표자 성명
 * @param address
 *            영업소 주소
 * @param complaintAddress
 *            소비자의 불만을 처리하는 곳의 주소. 비었으면 영업소와 같다
 * @param phone
 *            전화번호
 * @param email
 *            전자우편주소
 * @param registrationNumber
 *            사업자등록번호({@code 000-00-00000})
 * @param mailOrderReport
 *            통신판매업 신고
 * @param mailOrderNumber
 *            신고번호
 * @param mailOrderAgency
 *            신고를 받은 기관
 * @param hostingProvider
 *            호스팅서비스 제공자의 상호. 관리자가 저장한 값이 없으면 설정 파일의 처음 값이다
 * @param sellsGoods
 *            배송하는 물건을 파는지. 참일 때만 구매안전서비스를 묻는다
 * @param purchaseSafety
 *            구매안전서비스의 가입 상태
 * @param purchaseSafetyProvider
 *            제공 사업자의 이름
 * @param purchaseSafetyRegistration
 *            결제대금예치 제공 사업자의 전자금융업 등록번호
 * @param purchaseSafetyUrl
 *            가입 사실을 확인하는 주소
 * @param changeReportDays
 *            통신판매업 신고 내용이 바뀌었을 때의 변경 신고 기한(날)
 * @param state
 *            얼마나 채웠는지
 * @param version
 *            화면이 읽은 값의 표시. 저장할 때 그대로 돌려보낸다
 */
public record BusinessInfoView(@Nullable String tradeName, String representative, String address,
        String complaintAddress, String phone, String email, String registrationNumber,
        @Nullable MailOrderReport mailOrderReport, String mailOrderNumber, String mailOrderAgency,
        String hostingProvider, boolean sellsGoods, @Nullable PurchaseSafety purchaseSafety,
        String purchaseSafetyProvider, String purchaseSafetyRegistration, String purchaseSafetyUrl,
        int changeReportDays, BusinessInfoState state, String version) {
}
