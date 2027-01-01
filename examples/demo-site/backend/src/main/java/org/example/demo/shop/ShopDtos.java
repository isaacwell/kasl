package org.example.demo.shop;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.OrderGuardStage;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.member.MemberFeature;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 상점 API의 요청과 응답.
 */
public final class ShopDtos {

    /** 회원에게 받는 견적의 최대 수량. */
    static final int MAX_QUOTE_QUANTITY = 100;

    /** 확정할 수 있는 견적 금액의 상한(원). */
    static final long MAX_QUOTE_WON = 10_000_000;

    private ShopDtos() {
    }

    /**
     * 상품 정보 한 줄.
     *
     * @param label
     *            항목의 이름
     * @param value
     *            값
     */
    public record ShopProductFact(String label, String value) {
    }

    /**
     * 진열한 상품.
     *
     * @param id
     *            주소에 사용하는 이름
     * @param kind
     *            상품의 종류
     * @param method
     *            판매하는 방법
     * @param name
     *            이름
     * @param summary
     *            한 줄 소개
     * @param priceWon
     *            한 개의 금액(원). 관리자가 확정하는 상품이면 null
     * @param shippingWon
     *            주문마다 한 번 받는 배송비(원)
     * @param cycle
     *            결제하는 주기의 단위. 정기 결제가 아니면 null
     */
    public record ShopProductItem(String id, SalesKind kind, ShopSaleMethod method, String name, String summary,
            @Nullable Long priceWon, long shippingWon, @Nullable CycleUnit cycle) {
    }

    /**
     * 상품 하나.
     *
     * @param item
     *            목록과 같은 값
     * @param description
     *            설명
     * @param supply
     *            공급 방법과 시기
     * @param facts
     *            상품 정보
     * @param withdrawalNotice
     *            청약철회가 제한된다는 안내. 제한하지 않으면 null
     * @param preview
     *            미리 볼 수 있는 내용의 일부. 디지털 콘텐츠가 아니면 null
     * @param maxQuantity
     *            한 번에 주문할 수 있는 수량
     * @param engraved
     *            새길 이름을 입력해야 하는지
     * @param companions
     *            같은 주문에 하나씩 추가할 수 있는 상품
     */
    public record ShopProductDetail(ShopProductItem item, String description, String supply,
            List<ShopProductFact> facts, @Nullable String withdrawalNotice, @Nullable String preview, int maxQuantity,
            boolean engraved, List<ShopProductItem> companions) {
    }

    /**
     * 배송받는 사람.
     *
     * @param name
     *            이름
     * @param phone
     *            전화번호
     * @param address
     *            주소
     */
    public record ShopRecipient(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 30) String phone,
            @NotBlank @Size(max = 500) String address) {

        /** 로그에 개인정보가 남지 않게 한다. */
        @Override
        public String toString() {
            return "ShopRecipient[비공개]";
        }
    }

    /**
     * 주문을 시작한다.
     *
     * @param product
     *            상품
     * @param quantity
     *            수량
     * @param engraving
     *            새길 이름. 이름을 새기는 상품이면 입력해야 한다
     * @param recipient
     *            배송받는 사람. 물건이면 입력해야 한다
     * @param companions
     *            같은 주문에 하나씩 추가하는 상품. 없으면 생략한다
     */
    public record ShopOrderRequest(@NotBlank @Size(max = 50) String product, @Min(1) int quantity,
            @Nullable @Size(max = ShopService.MAX_ENGRAVING) String engraving,
            @Nullable @Valid ShopRecipient recipient,
            @Nullable @Size(max = 5) Set<@NotBlank @Size(max = 50) String> companions) {
    }

    /**
     * 만든 주문.
     *
     * @param confirmationPath
     *            구매자를 이동시킬 주문 확인 화면의 주소
     */
    public record ShopOrderPlaced(String confirmationPath) {
    }

    /**
     * 견적을 요청한다.
     *
     * @param work
     *            의뢰할 작업
     * @param quantity
     *            수량
     */
    public record ShopQuoteRequest(@NotNull ShopQuoteWork work, @Min(1) @Max(MAX_QUOTE_QUANTITY) int quantity) {
    }

    /**
     * 회원의 이용 권한.
     *
     * @param id
     *            번호
     * @param name
     *            상품의 이름
     * @param grantedAt
     *            부여한 때
     * @param openedAt
     *            처음 열람한 때. 열람하지 않았으면 null
     * @param withdrawalNotice
     *            열람을 시작하면 청약철회가 제한된다는 안내. 제한하지 않으면 null
     */
    public record ShopEntitlementItem(long id, String name, Instant grantedAt, @Nullable Instant openedAt,
            @Nullable String withdrawalNotice) {
    }

    /**
     * 열람한 내용.
     *
     * @param name
     *            상품의 이름
     * @param content
     *            내용
     */
    public record ShopContent(String name, String content) {
    }

    /**
     * 견적의 주문 하나. 금액을 변경하면 이전 주문이 무효가 되고 새 주문이 만들어진다.
     *
     * @param orderId
     *            주문의 번호(관리자 주문 화면의 주소)
     * @param orderNumber
     *            구매자에게 표시하는 주문 번호
     * @param totalWon
     *            금액(원)
     * @param status
     *            주문의 상태
     * @param placedAt
     *            만든 때
     * @param voidReason
     *            무효로 한 이유
     */
    public record ShopQuoteOrder(long orderId, String orderNumber, long totalWon, OrderStatus status, Instant placedAt,
            @Nullable String voidReason) {
    }

    /**
     * 관리자가 확인하는 견적 요청. 회원의 정보라 {@link PersonalDataView}다.
     *
     * @param id
     *            번호
     * @param memberId
     *            요청한 회원의 번호
     * @param nickname
     *            요청한 회원의 닉네임. 활성 회원이 아니면 null
     * @param workLabel
     *            의뢰한 작업
     * @param quantity
     *            수량
     * @param requestedAt
     *            요청한 때
     * @param orders
     *            만든 주문(최근 것부터). 금액을 확정하지 않았으면 비어 있다
     */
    public record ShopQuoteView(long id, long memberId, @Nullable String nickname, String workLabel, int quantity,
            Instant requestedAt, List<ShopQuoteOrder> orders) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return MemberFeature.subjectRef(memberId);
        }
    }

    /**
     * 견적 금액을 확정하거나 변경한다.
     *
     * @param totalWon
     *            금액(원)
     * @param reason
     *            변경한 이유. 이미 만든 주문의 금액을 변경할 때 입력해야 한다
     */
    public record ShopQuotePriceRequest(@Min(1) @Max(MAX_QUOTE_WON) long totalWon,
            @Nullable @Size(max = 200) String reason) {
    }

    /**
     * 다음 주문 한 건에 적용할 동작.
     *
     * @param failNextConfirmation
     *            주문을 확정하는 처리가 한 번 실패한다
     * @param refuseNextAt
     *            주문을 거부할 단계. 거부하지 않으면 null
     */
    public record ShopOrderTrial(boolean failNextConfirmation, @Nullable OrderGuardStage refuseNextAt) {
    }
}
