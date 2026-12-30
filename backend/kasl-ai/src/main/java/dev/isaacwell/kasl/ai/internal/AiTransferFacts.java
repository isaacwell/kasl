package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.ai.AiProviderFactory;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.policy.PolicyFact;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 처리방침의 AI 공급자 위탁·국외 이전 사실 ({@code kasl.ai.transfer.*}).
 *
 * <p>
 * 공급자는 사이트가 고르고(공급자 모듈) 국가·보유 기간·학습 사용은 사이트와 공급자의 계약에 달려 있다. KASL은 칸만 두고 사이트가 설정으로 채운다. 채운 값은 처리방침 사실
 * {@code ai.transfer.*}로 나가 초안의 위탁·국외 이전 항목과 생성형 AI 부록을 채운다. AI를 켰는데 꼭 있어야 하는 칸이 비면 운영 환경에서는 앱이 시작하지 않고, 개발 환경에서는 경고만
 * 남긴다.
 */
public final class AiTransferFacts {

    /** 사실 이름의 앞부분. */
    public static final String FACT_PREFIX = "ai.transfer.";

    /** 설정 이름의 앞부분. */
    public static final String PROPERTY_PREFIX = "kasl.ai.transfer.";

    private static final Logger LOG = LoggerFactory.getLogger(AiTransferFacts.class);

    private AiTransferFacts() {
    }

    /**
     * 이전받는 자의 이름: 사이트가 적은 값, 없으면 설정의 공급자와 같은 공급자 모듈의 기본값.
     *
     * @param factories
     *            들어 있는 공급자 모듈
     * @return 이름. 둘 다 없으면 {@code null}
     */
    public static @Nullable String recipient(AiProperties properties, List<AiProviderFactory> factories) {
        String configured = blankToNull(properties.transfer()
                .recipient());
        if (configured != null) {
            return configured;
        }
        String provider = properties.provider();
        for (AiProviderFactory factory : factories) {
            if (factory.key()
                    .equals(provider)) {
                return blankToNull(factory.defaultRecipient());
            }
        }
        return null;
    }

    /**
     * 처리방침 사실. 적은 칸만 낸다(비어 있는 칸은 초안에 작성할 자리로 남는다).
     *
     * @param recipient
     *            {@link #recipient}의 값
     */
    public static List<PolicyFact> facts(AiProperties properties, @Nullable String recipient) {
        AiProperties.Transfer transfer = properties.transfer();
        List<PolicyFact> facts = new ArrayList<>();
        add(facts, "recipient", recipient);
        add(facts, "contact", transfer.contact());
        add(facts, "country", transfer.country());
        add(facts, "items", transfer.items());
        add(facts, "method", transfer.method());
        add(facts, "retention", transfer.retention());
        AiProperties.Training training = transfer.training();
        if (training != null) {
            add(facts, "training", trainingValue(training));
        }
        add(facts, "training-note", transfer.trainingNote());
        add(facts, "basis", transfer.basis());
        return facts;
    }

    /**
     * AI를 켠 사이트에서 비어 있는 필수 칸의 설정 이름. 이전받는 자, 국가, 보유·이용 기간, 학습 사용, 학습에 쓰면 그 설명이다.
     *
     * @param recipient
     *            {@link #recipient}의 값
     */
    public static List<String> missing(AiProperties properties, @Nullable String recipient) {
        AiProperties.Transfer transfer = properties.transfer();
        List<String> missing = new ArrayList<>();
        if (recipient == null) {
            missing.add(PROPERTY_PREFIX + "recipient");
        }
        if (blankToNull(transfer.country()) == null) {
            missing.add(PROPERTY_PREFIX + "country");
        }
        if (blankToNull(transfer.retention()) == null) {
            missing.add(PROPERTY_PREFIX + "retention");
        }
        if (transfer.training() == null) {
            missing.add(PROPERTY_PREFIX + "training");
        } else if (transfer.training() == AiProperties.Training.USED && blankToNull(transfer.trainingNote()) == null) {
            missing.add(PROPERTY_PREFIX + "training-note");
        }
        return missing;
    }

    /**
     * AI를 켠 사이트의 필수 칸을 검사한다. 운영 환경에서 비어 있으면 예외(앱이 시작하지 않는다), 개발 환경이면 경고를 남긴다. AI를 끈 사이트는 보지 않는다.
     *
     * @param factories
     *            들어 있는 공급자 모듈
     * @throws IllegalStateException
     *             운영 환경에서 필수 칸이 비어 있을 때
     */
    public static void check(AiProperties properties, KaslEnvironment environment,
            List<AiProviderFactory> factories) {
        if (!properties.enabled()) {
            return;
        }
        List<String> missing = missing(properties, recipient(properties, factories));
        if (missing.isEmpty()) {
            return;
        }
        String message = "AI를 활성화했는데 처리방침에 기재할 AI 공급자의 위탁·국외 이전 사실이 비어 있습니다: " + String.join(", ", missing)
                + ". 공급자와 맺은 계약(약관의 계약 당사자, 데이터 처리 조건, 데이터 보존 안내, 하위 처리자 목록)을 보고 사이트 설정에 기재하세요."
                + " 국가·보유 기간·학습 사용은 계약에 달려 있어 KASL이 기본값을 두지 않습니다"
                + " (docs/recipes/modules.md \"AI\")";
        if (environment == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException(message);
        }
        LOG.warn("{}. 개발 환경이라 앱을 시작합니다(운영 환경에서는 시작하지 않습니다)", message);
    }

    /** 학습 사용 값의 사실 표현({@code not-used}, {@code used}). */
    static String trainingValue(AiProperties.Training training) {
        return training.name()
                .toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    private static void add(List<PolicyFact> facts, String name, @Nullable String value) {
        String text = blankToNull(value);
        if (text != null) {
            facts.add(PolicyFact.of(FACT_PREFIX + name, text));
        }
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }
}
