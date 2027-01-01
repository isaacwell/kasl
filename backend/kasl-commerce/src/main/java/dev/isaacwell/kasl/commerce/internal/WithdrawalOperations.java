package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.WithdrawalRejection;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** 화면이 사용하는 청약철회의 조회와 처리. */
public interface WithdrawalOperations {

    /** 그 주문의 청약철회 안내와 지금까지의 신청. */
    WithdrawalDtos.MyWithdrawalInfo infoOf(StoredOrder order);

    /** 구매자의 신청. 자기 주문이 아니면 404다. */
    WithdrawalDtos.MyWithdrawal requestByBuyer(long memberId, WithdrawalRequest request);

    /** 구매자가 처리 전의 신청을 취소한다. 자기 주문의 신청이 아니면 404다. */
    WithdrawalDtos.MyWithdrawal cancelByBuyer(long memberId, long withdrawalId);

    /** 관리자의 목록. query는 주문 번호의 일부다. */
    PageResponse<WithdrawalDtos.AdminWithdrawalSummary> list(WithdrawalDtos.WithdrawalFilter filter,
            @Nullable String query, PageRequestParams page);

    /** 주문의 모든 신청. */
    List<WithdrawalDtos.AdminWithdrawalSummary> ofOrder(long orderId);

    /** 관리자의 상세. 없으면 404다. */
    WithdrawalDtos.AdminWithdrawalDetail get(long withdrawalId);

    /** 화면 밖에서 받은 신청을 등록한다. */
    WithdrawalDtos.AdminWithdrawalDetail register(WithdrawalRequest request);

    /** 수락한다. */
    WithdrawalDtos.AdminWithdrawalDetail accept(long withdrawalId, WithdrawalAcceptance acceptance);

    /** 신청한 상품을 모두 거절한다. 키는 상품의 순서다. */
    WithdrawalDtos.AdminWithdrawalDetail reject(long withdrawalId, Map<Integer, WithdrawalRejection> rejections);

    /** 돌려받은 날을 기록한다. 환급 기한을 다시 계산한다. */
    WithdrawalDtos.AdminWithdrawalDetail recordReturned(long withdrawalId, LocalDate returnedOn);

    /** 사이트의 처리에 다시 전달한다. */
    WithdrawalDtos.AdminWithdrawalDetail redeliver(long withdrawalId);
}
