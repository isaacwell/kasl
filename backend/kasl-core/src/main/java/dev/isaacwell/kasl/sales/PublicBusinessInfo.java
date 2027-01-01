package dev.isaacwell.kasl.sales;

import org.jspecify.annotations.Nullable;

/**
 * 방문자에게 표시하는 사업자 정보(전자상거래법 제10조 ①, 제13조 ①). 사이트의 코드는 {@link BusinessInfoLookup}으로 조회한다.
 *
 * @param tradeName
 *            상호. 정하지 않았으면(개발 환경) {@code null}
 * @param representative
 *            대표자 성명
 * @param address
 *            영업소 주소
 * @param complaintAddress
 *            불만을 처리하는 곳의 주소. 영업소와 같으면 {@code null}
 * @param phone
 *            전화번호
 * @param email
 *            전자우편주소
 * @param registrationNumber
 *            사업자등록번호({@code 000-00-00000})
 * @param mailOrder
 *            통신판매업 신고. 아직 신고하지 않았으면 {@code null}(표시할 것이 없다)
 * @param hostingProvider
 *            호스팅서비스 제공자의 상호
 * @param purchaseSafety
 *            구매안전서비스. 가입하지 않았으면 {@code null}
 */
public record PublicBusinessInfo(@Nullable String tradeName, String representative, String address,
        @Nullable String complaintAddress, String phone, String email, String registrationNumber,
        @Nullable MailOrder mailOrder, String hostingProvider, @Nullable SafePurchase purchaseSafety) {

    /**
     * 통신판매업 신고의 표시.
     *
     * @param exempt
     *            신고 면제 대상인지
     * @param number
     *            신고번호. 면제 대상이면 {@code null}
     * @param agency
     *            신고를 받은 기관. 면제 대상이면 {@code null}
     */
    public record MailOrder(boolean exempt, @Nullable String number, @Nullable String agency) {
    }

    /**
     * 가입한 구매안전서비스의 표시(구매안전서비스에 대한 통신판매업자의 표시·광고 또는 고지의 방법에 관한 고시 Ⅲ).
     *
     * @param provider
     *            제공 사업자의 이름
     * @param registrationNumber
     *            결제대금예치 제공 사업자의 전자금융업 등록번호. 보험·공제이면 {@code null}
     * @param url
     *            가입 사실을 확인하는 주소
     */
    public record SafePurchase(String provider, @Nullable String registrationNumber, String url) {
    }
}
