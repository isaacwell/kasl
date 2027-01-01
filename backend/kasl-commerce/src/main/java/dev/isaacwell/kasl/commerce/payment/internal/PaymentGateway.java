package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.ProviderFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 등록된 업체 구현의 선택과 조회. 업체는 트랜잭션 밖에서만 호출한다: 응답을 기다리는 동안 DB 연결과 행의 잠금을 유지하지 않는다.
 */
public class PaymentGateway {

    private final Supplier<List<PaymentProvider>> providers;

    private final @Nullable String selected;

    /**
     * @param providers
     *            등록된 구현
     * @param selected
     *            새 결제에 사용하는 구현의 이름. 연결하지 않았으면 {@code null}이다
     */
    public PaymentGateway(Supplier<List<PaymentProvider>> providers, @Nullable String selected) {
        this.providers = providers;
        this.selected = selected;
    }

    /** 새 결제에 사용하는 구현. */
    public Optional<PaymentProvider> current() {
        return selected == null ? Optional.empty() : find(selected);
    }

    /** 결제 기록에 저장된 이름으로 찾는다. */
    public Optional<PaymentProvider> find(String key) {
        return providers.get()
                .stream()
                .filter(provider -> provider.key()
                        .equals(key))
                .findFirst();
    }

    /** 결제 기록에 저장된 이름으로 찾는다. 없으면 조회와 환급을 할 수 없다. */
    public PaymentProvider require(String key) {
        return find(key).orElseThrow(() -> new IllegalStateException("이 결제를 처리한 결제대행 업체의 구현이 없습니다: \"" + key
                + "\". 기록이 남아 있는 동안 구현의 의존성을 유지하세요"));
    }

    /** 업체에 조회할 수 있는 시도인지. 참조 번호로 조회하지 못하는 구현은 업체의 결제 번호가 있어야 한다. */
    public boolean canInquire(Attempt attempt) {
        return attempt.providerPaymentId() != null || supports(require(attempt.provider()),
                PaymentCapability.INQUIRE_BY_ATTEMPT_REF);
    }

    /** 업체의 현재 상태를 조회한다. */
    public PaymentReport inquire(Attempt attempt) {
        requireOutsideTransaction();
        PaymentProvider provider = require(attempt.provider());
        return ProviderFailure.guard(() -> provider.inquire(PaymentValues.inquiry(attempt)));
    }

    /**
     * 정기 결제의 회차에 사용하는 참조 번호를 업체에 조회한다. 이 DB에 그 번호의 결제 시도가 없어도 된다.
     *
     * @param provider
     *            업체 구현의 이름
     * @param reference
     *            참조 번호
     */
    public PaymentReport inquireCycle(String provider, String reference) {
        requireOutsideTransaction();
        PaymentProvider found = require(provider);
        PaymentReport report = ProviderFailure.guard(() -> found.inquire(PaymentValues.cycleInquiry(reference)));
        if (!report.attemptRef()
                .equals(reference)) {
            throw new IllegalStateException("결제대행 업체가 조회한 참조 번호와 다른 결제로 답했습니다");
        }
        return report;
    }

    /** 기능을 제공하는지. */
    public static boolean supports(PaymentProvider provider, PaymentCapability capability) {
        return provider.capabilities()
                .contains(capability);
    }

    /** 트랜잭션 안에서 업체를 호출하려고 하면 거부한다. */
    public static void requireOutsideTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("결제대행 업체는 트랜잭션 밖에서 호출합니다");
        }
    }
}
