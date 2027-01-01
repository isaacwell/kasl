package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** 화면이 사용하는 정기 결제의 조회와 처리. 구매자의 메소드는 자기 정기 결제가 아니면 404다. */
public interface SubscriptionOperations {

    /** 구매자의 정기 결제. 최근 것이 먼저다. */
    List<SubscriptionDtos.MySubscriptionSummary> mine(long memberId);

    /** 구매자의 상세. */
    SubscriptionDtos.MySubscriptionDetail myDetail(long memberId, long subscriptionId, Locale locale);

    /** 지금 해지하면 방법마다 언제 끝나고 얼마를 환급하는지. */
    SubscriptionDtos.CancellationPage cancellation(long memberId, long subscriptionId);

    /** 구매자의 해지. 해지 예약을 바로 종료로 변경할 때도 호출한다. */
    SubscriptionDtos.MySubscriptionDetail cancel(long memberId, long subscriptionId,
            SubscriptionDtos.SubscriptionCancelRequest request, Locale locale);

    /** 해지 예약을 취소한다. */
    SubscriptionDtos.MySubscriptionDetail undoCancel(long memberId, long subscriptionId, Locale locale);

    /** 결제 수단의 다시 등록을 시작하고 이동할 주소를 돌려준다. 트랜잭션 밖에서 호출한다. */
    String changePaymentMethod(long memberId, long subscriptionId, Locale locale);

    /** 응답을 기다리는 금액 변경. 없으면 404다. */
    SubscriptionDtos.MyPriceChange priceChange(long memberId, long subscriptionId, Locale locale);

    /** 금액 변경에 동의한다. 트랜잭션 밖에서 호출한다. */
    SubscriptionDtos.PriceConsentResult consent(long memberId, long subscriptionId, String textHash, Locale locale);

    /** 금액 변경에 동의하지 않는다. */
    SubscriptionDtos.PriceConsentResult decline(long memberId, long subscriptionId, String textHash, Locale locale);

    /** 관리자의 목록. query는 첫 주문의 번호의 일부다. */
    PageResponse<SubscriptionDtos.AdminSubscriptionSummary> list(SubscriptionDtos.SubscriptionFilter filter,
            @Nullable String query, PageRequestParams page);

    /** 관리자의 상세. 없으면 404다. */
    SubscriptionDtos.AdminSubscriptionDetail get(long subscriptionId);

    /** 판매자가 해지한다. */
    SubscriptionDtos.AdminSubscriptionDetail cancelBySeller(long subscriptionId,
            SubscriptionDtos.SellerCancelRequest request);

    /** 복원 뒤의 자동 결제 보류. */
    SubscriptionDtos.RestoreHold restoreHold();

    /** 자동 결제의 보류를 해제한다. */
    SubscriptionDtos.RestoreHold releaseRestoreHold(SubscriptionDtos.RestoreReleaseRequest request);

    /** 복원 뒤의 확인 필요를 닫는다. 업체에 조회하므로 트랜잭션 밖에서 호출한다. */
    SubscriptionDtos.AdminSubscriptionDetail clearRestoreReview(long subscriptionId);

    /** 다시 적용으로 종료한 정기 결제의 환급을 확인한다. */
    SubscriptionDtos.AdminSubscriptionDetail checkRefund(long subscriptionId,
            SubscriptionDtos.RefundCheckRequest request);

    /** 금액 변경의 예고. 최근 것이 먼저다. */
    PageResponse<SubscriptionDtos.AdminPriceChange> priceChanges(PageRequestParams page);

    /** 금액 변경을 예고하면 적용되는 대상. 아무것도 저장하거나 발송하지 않는다. */
    SubscriptionDtos.PriceChangePreview previewPriceChange(SubscriptionDtos.PriceChangePreviewRequest request);

    /** 금액 변경을 예고한다. */
    SubscriptionDtos.AdminPriceChange announce(SubscriptionDtos.PriceChangeCreateRequest request);

    /** 이 조건으로 오늘 결제하면 정해지는 2회차의 결제일. */
    LocalDate nextChargeIfStartedToday(RecurringTerms terms);

    /** 이 조건으로 오늘 결제하면 정해지는, 정상 금액을 처음 결제하는 날. 처음 회차의 할인·무료가 없으면 {@code null}이다. */
    @Nullable
    LocalDate regularChargeIfStartedToday(RecurringTerms terms);

    /** 구매자가 해지하는 방법. */
    List<CancellationChoice> cancellationChoices();

    /** 다음 회차의 결제와 통지를 지금 실행하거나 날짜를 앞당길 수 있는 환경인지. 상세의 표시와 API의 거부가 함께 사용한다. */
    boolean developmentActions();

    /** 개발 환경에서만: 다음 회차를 지금 결제한다. 운영 환경이면 404다. */
    SubscriptionDtos.AdminSubscriptionDetail chargeNow(long subscriptionId);

    /** 개발 환경에서만: 금액 변경의 동의 요청, 결제 전 알림, 종료일 통지를 지금 보낸다. 운영 환경이면 404다. */
    SubscriptionDtos.AdminSubscriptionDetail sendNoticesNow(long subscriptionId);

    /** 개발 환경에서만: 정기 결제의 날짜를 앞당겨 그만큼 일찍 시작한 것과 같은 상태로 만든다. 운영 환경이면 404다. */
    SubscriptionDtos.AdminSubscriptionDetail advanceDates(long subscriptionId,
            SubscriptionDtos.DateAdvanceRequest request);
}
