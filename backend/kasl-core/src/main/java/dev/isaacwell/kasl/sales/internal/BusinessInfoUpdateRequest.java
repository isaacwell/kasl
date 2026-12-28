package dev.isaacwell.kasl.sales.internal;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * 사업자 정보를 저장하는 요청. 칸의 뜻은 {@link BusinessInfoView}와 같다. 길이와 모양은 {@link BusinessInfo}가 검사한다. 선택에 딸리지 않는 칸(예: 신고 면제인데 보낸
 * 신고번호)의 값은 버린다.
 *
 * @param representative
 *            대표자 성명
 * @param address
 *            영업소 주소
 * @param complaintAddress
 *            소비자의 불만을 처리하는 곳의 주소. 비워도 된다
 * @param phone
 *            전화번호
 * @param email
 *            전자우편주소
 * @param registrationNumber
 *            사업자등록번호. 붙임표는 있어도 없어도 된다
 * @param mailOrderReport
 *            통신판매업 신고
 * @param mailOrderNumber
 *            신고번호
 * @param mailOrderAgency
 *            신고를 받은 기관
 * @param hostingProvider
 *            호스팅서비스 제공자의 상호
 * @param purchaseSafety
 *            구매안전서비스의 가입 상태. 배송하는 물건을 팔지 않으면 보지 않는다
 * @param purchaseSafetyProvider
 *            제공 사업자의 이름
 * @param purchaseSafetyRegistration
 *            전자금융업 등록번호
 * @param purchaseSafetyUrl
 *            가입 사실을 확인하는 주소
 * @param version
 *            화면이 읽은 값의 표시
 */
public record BusinessInfoUpdateRequest(@Nullable String representative, @Nullable String address,
        @Nullable String complaintAddress, @Nullable String phone, @Nullable String email,
        @Nullable String registrationNumber, @Nullable MailOrderReport mailOrderReport,
        @Nullable String mailOrderNumber, @Nullable String mailOrderAgency, @Nullable String hostingProvider,
        @Nullable PurchaseSafety purchaseSafety, @Nullable String purchaseSafetyProvider,
        @Nullable String purchaseSafetyRegistration, @Nullable String purchaseSafetyUrl, @NotNull String version) {
}
