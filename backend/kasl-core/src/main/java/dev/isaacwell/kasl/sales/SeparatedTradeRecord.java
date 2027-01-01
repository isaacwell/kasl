package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.retention.RetainedField;
import java.time.Instant;
import java.time.Period;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 처리 목적을 이룬 거래 기록 하나(탈퇴한 구매자, 가입하지 않은 구매자). 코어가 다른 개인정보와 분리해 보존 스키마에 둔다(전자상거래법 제6조 ②, 시행령 제6조, 개인정보 보호법 제21조 ③).
 *
 * <p>
 * 남길 수 있는 식별 정보는 이름, 전자우편주소, 전화번호, 주소뿐이다(제6조 ②의 "거래의 주체를 식별할 수 있는 정보로 한정"). 생년월일이나 로그인 정보, 선택 항목을 넘길 입력란이 없다.
 *
 * <pre>
 * SeparatedTradeRecord.builder(id, kinds(), orderNumber, completedAt)
 *         .name(buyerName)
 *         .email(buyerEmail)
 *         .fields(List.of(new RetainedField("site.order.product", product)))
 *         .build();
 * </pre>
 *
 * <p>
 * 사이트가 만드는 값이라 생성자를 공개하지 않는다: 항목을 추가해도 사이트의 코드가 그대로 컴파일된다.
 */
public final class SeparatedTradeRecord {

    private final long sourceId;

    private final Set<TradeRecordKind> kinds;

    private final String reference;

    private final Instant completedAt;

    private final @Nullable String name;

    private final @Nullable String email;

    private final @Nullable String phone;

    private final @Nullable String address;

    private final List<RetainedField> fields;

    private SeparatedTradeRecord(Builder builder) {
        this.sourceId = builder.sourceId;
        this.kinds = builder.kinds;
        this.reference = builder.reference;
        this.completedAt = builder.completedAt;
        this.name = builder.name;
        this.email = builder.email;
        this.phone = builder.phone;
        this.address = builder.address;
        this.fields = builder.fields;
    }

    /**
     * 거래 기록을 만들기 시작한다.
     *
     * @param sourceId
     *            원래 표의 기록 번호. 원래 기록에 걸린 법적 보류를 이어서 지키고, 같은 기록을 두 번 옮기지 않게 한다
     * @param kinds
     *            이 기록이 담는 종류. 보존 기간이 같은 것끼리만 묶는다. 기간이 다르면(예: 계약 5년과 불만 처리 3년) 기록을 나눠 넘긴다
     * @param reference
     *            관리자와 구매자가 거래를 가리키는 말(주문 번호 등)
     * @param completedAt
     *            거래가 끝난 때. {@link TradeRecordSource}의 설명을 따른다
     * @throws IllegalArgumentException
     *             종류가 비었거나 보존 기간이 다른 종류를 함께 지정했을 때
     */
    public static Builder builder(long sourceId, Set<TradeRecordKind> kinds, String reference, Instant completedAt) {
        return new Builder(sourceId, kinds, reference, completedAt);
    }

    /** 원래 표의 기록 번호. */
    public long sourceId() {
        return sourceId;
    }

    /** 이 기록이 담는 종류. */
    public Set<TradeRecordKind> kinds() {
        return kinds;
    }

    /** 주문 번호 등 거래를 가리키는 말. */
    public String reference() {
        return reference;
    }

    /** 거래가 끝난 때. */
    public Instant completedAt() {
        return completedAt;
    }

    /** 구매자의 이름. 받지 않았으면 {@code null}. */
    public @Nullable String name() {
        return name;
    }

    /** 구매자의 전자우편주소. 받지 않았으면 {@code null}. */
    public @Nullable String email() {
        return email;
    }

    /** 구매자의 전화번호. 받지 않았으면 {@code null}. */
    public @Nullable String phone() {
        return phone;
    }

    /** 구매자의 주소. 받지 않았으면 {@code null}. */
    public @Nullable String address() {
        return address;
    }

    /** 거래의 내용. */
    public List<RetainedField> fields() {
        return fields;
    }

    /** 보존하는 기간. */
    public Period retention() {
        return kinds.iterator()
                .next()
                .retention();
    }

    /** {@link SeparatedTradeRecord}를 만든다. 지정하지 않은 구매자 정보는 받지 않은 것이다. */
    public static final class Builder {

        private final long sourceId;

        private final Set<TradeRecordKind> kinds;

        private final String reference;

        private final Instant completedAt;

        private @Nullable String name;

        private @Nullable String email;

        private @Nullable String phone;

        private @Nullable String address;

        private List<RetainedField> fields = List.of();

        private Builder(long sourceId, Set<TradeRecordKind> kinds, String reference, Instant completedAt) {
            this.sourceId = sourceId;
            this.kinds = Set.copyOf(kinds);
            this.reference = reference;
            this.completedAt = completedAt;
            Set<Period> periods = this.kinds.stream()
                    .map(TradeRecordKind::retention)
                    .collect(Collectors.toSet());
            if (periods.size() != 1) {
                throw new IllegalArgumentException(
                        "분리 보관하는 거래 기록 하나에는 보존 기간이 같은 종류만 하나 이상 지정할 수 있습니다. 기간이 다르면 기록을 나누세요: " + kinds);
            }
        }

        /** 구매자의 이름. 빈 글은 받지 않은 것으로 본다. */
        public Builder name(@Nullable String name) {
            this.name = name == null || name.isBlank() ? null : name;
            return this;
        }

        /** 구매자의 전자우편주소. */
        public Builder email(@Nullable String email) {
            this.email = email;
            return this;
        }

        /** 구매자의 전화번호. */
        public Builder phone(@Nullable String phone) {
            this.phone = phone;
            return this;
        }

        /** 구매자의 주소. */
        public Builder address(@Nullable String address) {
            this.address = address;
            return this;
        }

        /**
         * 거래의 내용(상품, 수량, 금액, 결제 수단의 종류, 승인번호, 송장번호, 청약철회한 날 등). 항목 이름은 메시지 키이고 화면이 이 순서로 표시한다. 앞서 지정한 내용을 대신한다.
         *
         * @throws IllegalArgumentException
         *             암호화하는 항목이 있을 때. 카드 번호처럼 암호화해야 하는 값은 거래 기록에 넣지 않는다
         */
        public Builder fields(List<RetainedField> fields) {
            if (fields.stream()
                    .anyMatch(RetainedField::secret)) {
                throw new IllegalArgumentException("분리 보관하는 거래 기록에는 암호화해야 하는 값을 저장하지 않습니다. 보존할 필요가 없는 값이면 제외하세요");
            }
            this.fields = List.copyOf(fields);
            return this;
        }

        /** 기록을 만든다. */
        public SeparatedTradeRecord build() {
            return new SeparatedTradeRecord(this);
        }
    }
}
