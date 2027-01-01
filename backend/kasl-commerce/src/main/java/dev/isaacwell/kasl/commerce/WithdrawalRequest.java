package dev.isaacwell.kasl.commerce;

import java.time.LocalDate;
import java.util.Collections;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * 접수할 청약철회. 상세한 이유는 선택이다: 구매자에게 필수로 요구하지 않는다.
 */
public final class WithdrawalRequest {

    private static final int MAX_DETAIL = 2_000;

    private final long orderId;

    private final WithdrawalGround ground;

    private final WithdrawalChannel channel;

    private final @Nullable LocalDate declaredOn;

    private final @Nullable LocalDate knownOn;

    private final @Nullable String detail;

    private final @Nullable String contactName;

    private final @Nullable String contactEmail;

    private final SortedMap<Integer, Integer> items;

    private WithdrawalRequest(Builder builder) {
        this.orderId = builder.orderId;
        this.ground = builder.ground;
        this.channel = builder.channel;
        this.declaredOn = builder.declaredOn;
        this.knownOn = builder.knownOn;
        this.detail = builder.detail;
        this.contactName = builder.contactName;
        this.contactEmail = builder.contactEmail;
        this.items = Collections.unmodifiableSortedMap(new TreeMap<>(builder.items));
    }

    /**
     * 신청을 만들기 시작한다.
     *
     * @param orderId
     *            주문
     * @param ground
     *            이유의 구분
     * @param channel
     *            받은 방법
     */
    public static Builder builder(long orderId, WithdrawalGround ground, WithdrawalChannel channel) {
        return new Builder(orderId, ground, channel);
    }

    /** 주문. */
    public long orderId() {
        return orderId;
    }

    /** 이유의 구분. */
    public WithdrawalGround ground() {
        return ground;
    }

    /** 받은 방법. */
    public WithdrawalChannel channel() {
        return channel;
    }

    /** 청약철회를 한 날. 지정하지 않았으면 {@code null}이고 접수한 날이다. */
    public @Nullable LocalDate declaredOn() {
        return declaredOn;
    }

    /** 표시·광고나 계약과 다르다는 것을 구매자가 안 날. */
    public @Nullable LocalDate knownOn() {
        return knownOn;
    }

    /** 상세한 이유. */
    public @Nullable String detail() {
        return detail;
    }

    /** 처리 결과를 알릴 사람의 이름. */
    public @Nullable String contactName() {
        return contactName;
    }

    /** 처리 결과를 알릴 전자우편주소. */
    public @Nullable String contactEmail() {
        return contactEmail;
    }

    /** 철회할 상품의 순서({@link OrderLineView#seq()})와 수량. 비어 있으면 아직 철회하지 않은 상품 전체다. */
    public SortedMap<Integer, Integer> items() {
        return items;
    }

    /**
     * {@link WithdrawalRequest}를 만든다.
     */
    public static final class Builder {

        private final long orderId;

        private final WithdrawalGround ground;

        private final WithdrawalChannel channel;

        private @Nullable LocalDate declaredOn;

        private @Nullable LocalDate knownOn;

        private @Nullable String detail;

        private @Nullable String contactName;

        private @Nullable String contactEmail;

        private final SortedMap<Integer, Integer> items = new TreeMap<>();

        private Builder(long orderId, WithdrawalGround ground, WithdrawalChannel channel) {
            this.orderId = orderId;
            this.ground = ground;
            this.channel = channel;
        }

        /**
         * 철회할 상품을 추가한다. 하나도 추가하지 않으면 아직 철회하지 않은 상품 전체를 신청한다.
         *
         * @param lineSeq
         *            주문 안의 상품의 순서({@link OrderLineView#seq()})
         * @param quantity
         *            철회할 수량. 1 이상이고, 주문한 수량에서 이미 수락했거나 처리하는 중인 수량을 뺀 만큼까지다
         */
        public Builder item(int lineSeq, int quantity) {
            if (quantity < 1) {
                throw new IllegalArgumentException("철회할 수량은 1 이상이어야 합니다");
            }
            if (items.putIfAbsent(lineSeq, quantity) != null) {
                throw new IllegalArgumentException("같은 상품을 두 번 지정했습니다: " + lineSeq);
            }
            return this;
        }

        /** 청약철회를 한 날(대한민국 시간). 서면이나 전자우편으로 받았으면 구매자가 보낸 날이다(전자상거래법 제17조 제4항). 환급 기한의 기준이다. */
        public Builder declaredOn(LocalDate date) {
            this.declaredOn = date;
            return this;
        }

        /** 표시·광고나 계약과 다르다는 것을 구매자가 안 날. {@link WithdrawalGround#NOT_AS_AGREED}의 기간을 계산할 때 사용한다. */
        public Builder knownOn(LocalDate date) {
            this.knownOn = date;
            return this;
        }

        /** 상세한 이유. */
        public Builder detail(@Nullable String detail) {
            this.detail = InputTexts.optional("청약철회의 상세한 이유", detail, MAX_DETAIL);
            return this;
        }

        /** 처리 결과를 알릴 연락처. 회원이 탈퇴해 거래 기록을 분리 보관한 뒤의 신청에만 필요하다. */
        public Builder contact(@Nullable String name, String email) {
            this.contactName = InputTexts.optional("연락받을 사람의 이름", name, Buyer.MAX_NAME);
            this.contactEmail = InputTexts.required("연락받을 전자우편주소", email, Buyer.MAX_EMAIL);
            return this;
        }

        /** 값을 만든다. */
        public WithdrawalRequest build() {
            return new WithdrawalRequest(this);
        }
    }
}
