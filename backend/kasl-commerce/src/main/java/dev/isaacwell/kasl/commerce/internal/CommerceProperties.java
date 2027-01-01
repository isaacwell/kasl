package dev.isaacwell.kasl.commerce.internal;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 주문·결제 모듈의 설정({@code kasl.commerce}).
 *
 * @param payment
 *            결제
 */
@ConfigurationProperties("kasl.commerce")
public record CommerceProperties(@Nullable Payment payment) {

    /**
     * 결제의 설정({@code kasl.commerce.payment}).
     *
     * @param provider
     *            새 결제에 사용하는 구현의 이름({@code PaymentProvider.key()}). 결제대행 업체를 연결하지 않으면 {@code none}. 기본값이 없다: 지정하지 않은 것과
     *            연결하지 않기로 한 것을 구분한다
     */
    public record Payment(@Nullable String provider) {
    }

    /** 지정한 구현의 이름. 지정하지 않았으면 {@code null}. */
    public @Nullable String provider() {
        String value = payment == null ? null : payment.provider();
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** 결제대행 업체를 연결했는지. */
    public boolean connected() {
        String value = provider();
        return value != null && !value.equals(CommerceFeature.NO_PROVIDER);
    }
}
