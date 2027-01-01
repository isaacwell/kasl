package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesBuyers;
import dev.isaacwell.kasl.legal.SalesLookup;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 판매의 선언, 결제대행 업체의 설정, 등록된 구현이 맞는지 검사한다. 맞지 않으면 앱이 시작하지 않는다: 구매자가 결제하는 때에 알게 되면 이미 늦다.
 */
public final class CommerceStartupCheck {

    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9-]{0,29}");

    /** 구현의 이름으로 사용할 수 없는 값: 결제를 연결하지 않음, 업체를 거치지 않은 환급. */
    private static final Set<String> RESERVED = Set.of(CommerceFeature.NO_PROVIDER, "manual");

    private CommerceStartupCheck() {
    }

    /**
     * 맞지 않는 것을 설명하는 문장들. 없으면 비어 있다.
     *
     * @param sales
     *            판매의 선언
     * @param provider
     *            {@code kasl.commerce.payment.provider}의 값
     * @param providers
     *            등록된 결제대행 업체의 구현
     * @param endsSubscriptions
     *            청약철회를 수락할 때 정기 결제를 끝내는 처리({@code SubscriptionLink})가 등록되어 있는지
     */
    public static List<String> problems(SalesLookup sales, @Nullable String provider, List<PaymentProvider> providers,
            boolean endsSubscriptions) {
        List<String> problems = new ArrayList<>();
        if (!sales.sells()) {
            problems.add("kasl.legal.sales.kinds가 [none](판매하지 않음)인데 주문·결제 모듈(kasl-commerce)이 있습니다. 판매하는 상품의 종류를 지정하거나, "
                    + "판매하지 않으면 의존성에서 kasl-commerce를 삭제하세요");
            return problems;
        }
        if (sales.buyers()
                .orElse(SalesBuyers.ANYONE) != SalesBuyers.MEMBERS) {
            problems.add(
                    "주문·결제 모듈(kasl-commerce)은 회원의 주문만 지원합니다. kasl.legal.sales.buyers에 members를 지정하세요. 가입하지 않은 사람의 주문을 "
                            + "받으려면 이 모듈 대신 사이트가 주문 기능을 직접 구현하세요");
        }
        addProviderProblems(providers, problems);
        addSelectionProblems(sales, provider, providers, problems);
        if (sales.recurring() != RecurringPayment.NONE && !endsSubscriptions) {
            problems.add("kasl.legal.sales.recurring이 " + sales.recurring()
                    .code() + "인데 청약철회를 수락할 때 정기 결제를 끝내는 처리(SubscriptionLink)가 등록되지 않았습니다. 이대로 실행하면 청약철회한 "
                    + "구매자에게 다음 회차의 대금이 청구됩니다. 정기 결제를 제공하지 않으면 none을 지정하세요");
        }
        return problems;
    }

    private static void addProviderProblems(List<PaymentProvider> providers, List<String> problems) {
        Set<String> seen = new HashSet<>();
        for (PaymentProvider provider : providers) {
            String key = provider.key();
            String name = provider.getClass()
                    .getName();
            if (!KEY.matcher(key)
                    .matches() || RESERVED.contains(key)) {
                problems.add(
                        "결제대행 업체 구현의 이름(PaymentProvider.key())은 소문자로 시작하고 소문자, 숫자, 하이픈만 30자까지 사용할 수 있고 none과 manual은 "
                                + "사용할 수 없습니다: \"" + key + "\"(" + name + ")");
            }
            if (!seen.add(key)) {
                problems.add(
                        "같은 이름의 결제대행 업체 구현이 둘 이상입니다: \"" + key + "\"(" + name + "). 저장된 결제가 어느 구현의 것인지 구분할 수 없습니다");
            }
            if (provider.settlementWindow()
                    .isNegative()
                    || provider.settlementWindow()
                            .isZero()) {
                problems.add("결제대행 업체 구현 \"" + key + "\"의 settlementWindow()는 0보다 길어야 합니다. 결제창을 연 뒤 대금이 확정될 수 있는 가장 긴 "
                        + "시간을 지정하세요");
            }
            Duration timeout = provider.callTimeout();
            if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(PaymentProvider.MAX_CALL_TIMEOUT) > 0) {
                problems.add("결제대행 업체 구현 \"" + key + "\"의 callTimeout()은 0보다 길고 " + PaymentProvider.MAX_CALL_TIMEOUT
                        .toSeconds() + "초 이하여야 합니다. 이보다 오래 걸리면 같은 환급을 동시에 두 번 요청할 수 있습니다. 연결과 응답의 제한 시간을 줄이세요");
            }
            if (provider.minimumAmountWon() < 1) {
                problems.add("결제대행 업체 구현 \"" + key + "\"의 minimumAmountWon()은 1 이상이어야 합니다");
            }
            if (supports(provider, PaymentCapability.CAPTURED_BEFORE_RETURN) && !supports(provider,
                    PaymentCapability.INQUIRE_BY_ATTEMPT_REF)) {
                problems.add(
                        "결제대행 업체 구현 \"" + key + "\"은(는) 구매자가 돌아오기 전에 대금이 확정된다고 선언했지만(CAPTURED_BEFORE_RETURN) 참조 번호로 "
                                + "조회할 수 없습니다(INQUIRE_BY_ATTEMPT_REF). 구매자가 돌아오지 않은 결제를 확인할 방법이 없습니다");
            }
        }
    }

    private static void addSelectionProblems(SalesLookup sales, @Nullable String selected,
            List<PaymentProvider> providers, List<String> problems) {
        String registered = providers.isEmpty()
                ? "등록된 구현이 없습니다"
                : "등록된 구현: " + providers.stream()
                        .map(PaymentProvider::key)
                        .collect(Collectors.joining(", "));
        if (selected == null) {
            problems.add("kasl.commerce.payment.provider가 없습니다. 결제대행 업체 구현의 이름을 지정하세요(" + registered
                    + "). 아직 연결하지 않으면 none을 지정하세요: 0원 주문만 확정할 수 있습니다");
            return;
        }
        if (selected.equals(CommerceFeature.NO_PROVIDER)) {
            return;
        }
        PaymentProvider provider = providers.stream()
                .filter(candidate -> candidate.key()
                        .equals(selected))
                .findFirst()
                .orElse(null);
        if (provider == null) {
            problems.add("kasl.commerce.payment.provider가 가리키는 결제대행 업체의 구현이 없습니다: \"" + selected + "\"(" + registered
                    + "). 구현의 의존성을 추가하거나 이름을 수정하세요");
            return;
        }
        if (sales.recurring() == RecurringPayment.NONE) {
            return;
        }
        if (!(provider instanceof RecurringPaymentProvider)) {
            problems.add("kasl.legal.sales.recurring이 " + sales.recurring()
                    .code() + "인데 결제대행 업체 구현 \"" + selected
                    + "\"이(가) 정기 결제를 지원하지 않습니다(RecurringPaymentProvider). 정기 결제를 지원하는 구현을 선택하거나, 정기 결제를 제공하지 않으면 none을 "
                    + "지정하세요");
        } else if (!supports(provider, PaymentCapability.INQUIRE_BY_ATTEMPT_REF)) {
            problems.add("정기 결제를 지원하는 결제대행 업체의 구현은 참조 번호로 결제를 조회할 수 있어야 합니다(INQUIRE_BY_ATTEMPT_REF): \"" + selected
                    + "\". 회차의 결제에는 구매자가 돌아오는 단계가 없어 다른 확인 방법이 없습니다");
        }
    }

    private static boolean supports(PaymentProvider provider, PaymentCapability capability) {
        return provider.capabilities()
                .contains(capability);
    }
}
