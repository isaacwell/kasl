package dev.isaacwell.kasl.commerce.payment;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 결제 수단을 등록한 결과.
 */
public final class EnrollmentReport {

    private static final int MAX_LABEL = 100;

    private final String enrollRef;

    private final @Nullable StoredCredential credential;

    private final @Nullable String displayLabel;

    private final @Nullable PaymentFailure failure;

    private EnrollmentReport(String enrollRef, @Nullable StoredCredential credential, @Nullable String displayLabel,
            @Nullable PaymentFailure failure) {
        this.enrollRef = enrollRef;
        this.credential = credential;
        this.displayLabel = displayLabel;
        this.failure = failure;
    }

    /**
     * 등록했다.
     *
     * @param enrollRef
     *            업체가 응답에 돌려준 등록의 참조 번호. 요청한 값을 그대로 넣지 않는다: 다른 구매자가 등록한 결과인지 대조하는 값이다
     * @param credential
     *            식별값
     * @param displayLabel
     *            구매자와 관리자에게 표시할 이름(카드사와 끝 네 자리처럼 업체가 준 값)
     */
    public static EnrollmentReport enrolled(String enrollRef, StoredCredential credential, String displayLabel) {
        if (displayLabel.isBlank() || displayLabel.length() > MAX_LABEL) {
            throw new IllegalArgumentException("결제 수단의 표시용 이름은 1자부터 " + MAX_LABEL + "자까지여야 합니다");
        }
        return new EnrollmentReport(enrollRef, credential, displayLabel, null);
    }

    /**
     * 등록하지 못했다.
     *
     * @param enrollRef
     *            등록의 참조 번호. 업체가 거절한 응답에 참조 번호가 없으면 요청한 값이다
     * @param failure
     *            이유
     */
    public static EnrollmentReport failed(String enrollRef, PaymentFailure failure) {
        return new EnrollmentReport(enrollRef, null, null, failure);
    }

    /** 등록의 참조 번호. */
    public String enrollRef() {
        return enrollRef;
    }

    /** 식별값. 등록하지 못했으면 비어 있다. */
    public Optional<StoredCredential> credential() {
        return Optional.ofNullable(credential);
    }

    /** 표시용 이름. */
    public Optional<String> displayLabel() {
        return Optional.ofNullable(displayLabel);
    }

    /** 등록하지 못한 이유. */
    public Optional<PaymentFailure> failure() {
        return Optional.ofNullable(failure);
    }
}
