package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.security.DevelopmentSecrets;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.security.internal.MasterKeyRekeying;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 서버 마스터 키의 자동 구성: 지금 키와 예전 키를 읽어 검사하고, 예전 키로 잠근 값을 다시 잠그는 도구를 만든다. 매시 작업은 {@link KaslSchedulingAutoConfiguration}이
 * 등록한다.
 *
 * <p>
 * DB가 있는 모든 모드에서 켜진다(서버 명령도 잠근 값을 푼다). {@code migrate} 모드는 자동 구성을 쓰지 않으므로 마스터 키 없이 돈다. 이 빈이 있는지로 켜지는 자동 구성(파일의 암호화 보관,
 * 정보주체 요구, 신고, 댓글 등)보다 앞에 온다.
 */
@AutoConfiguration(after = KaslAuditAutoConfiguration.class, before = {KaslMailAutoConfiguration.class,
        KaslAuthAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, JdbcClient.class})
class KaslServerKeysAutoConfiguration {

    /** 마스터 키의 설정 이름. */
    static final String MASTER_KEY_PROPERTY = "kasl.security.master-key";

    /** 예전 마스터 키의 설정 이름. 뒤에 {@code .<라벨>}이 붙는다. */
    static final String PREVIOUS_MASTER_KEYS_PROPERTY = "kasl.security.previous-master-keys";

    /** 개발 환경에서 마스터 키를 적지 않았을 때 쓰는 값. 운영 환경에서는 쓰지 않는다. */
    static final String DEVELOPMENT_MASTER_KEY = "kasl-development-master-key-not-for-production";

    private static final int MIN_MASTER_KEY_LENGTH = 32;

    /**
     * 서버 키. 마스터 키가 없거나 짧거나 개발용 값이거나 겹치면 여기서 시작을 막는다.
     */
    @Bean
    ServerKeys serverKeys(KaslProperties properties) {
        String master = masterKey(properties);
        Map<String, String> previous = properties.security()
                .previousMasterKeys();
        requireUsablePrevious(properties.environment(), master, previous);
        return new ServerKeys(master, previous.values());
    }

    /** 지금 마스터 키. 운영 환경에서 키가 없거나 짧거나 개발용 값이면 시작을 막는다. */
    private static String masterKey(KaslProperties properties) {
        String configured = properties.security()
                .masterKey();
        DevelopmentSecrets.rejectInProduction(properties.environment(), MASTER_KEY_PROPERTY, configured,
                DEVELOPMENT_MASTER_KEY);
        if (properties.environment() == KaslEnvironment.PRODUCTION && (configured == null || configured.isBlank()
                || configured.length() < MIN_MASTER_KEY_LENGTH)) {
            throw new IllegalStateException(MASTER_KEY_PROPERTY + "가 없거나 " + MIN_MASTER_KEY_LENGTH
                    + "자보다 짧습니다. 암호화해 두는 값의 키가 모두 이 값에서 만들어집니다(비밀 값 보관소)");
        }
        return configured == null || configured.isBlank() ? DEVELOPMENT_MASTER_KEY : configured;
    }

    /** 예전 마스터 키가 쓸 수 있는 값인지. 오류 문장에는 설정 이름만 넣는다. */
    private static void requireUsablePrevious(KaslEnvironment environment, String master,
            Map<String, String> previous) {
        Map<String, String> propertyByKeyId = new LinkedHashMap<>();
        propertyByKeyId.put(ServerKeys.keyIdOf(master), MASTER_KEY_PROPERTY);
        previous.forEach((label, value) -> {
            String property = PREVIOUS_MASTER_KEYS_PROPERTY + "." + label;
            DevelopmentSecrets.rejectInProduction(environment, property, value, DEVELOPMENT_MASTER_KEY);
            if (value.isBlank() || (environment == KaslEnvironment.PRODUCTION
                    && value.length() < MIN_MASTER_KEY_LENGTH)) {
                throw new IllegalStateException(property + "가 비었거나 " + MIN_MASTER_KEY_LENGTH
                        + "자보다 짧습니다. 변경하기 전에 " + MASTER_KEY_PROPERTY + "로 사용하던 값을 그대로 지정하세요");
            }
            String same = propertyByKeyId.putIfAbsent(ServerKeys.keyIdOf(value), property);
            if (same != null) {
                throw new IllegalStateException(property + "와 " + same
                        + "에 같은 값이 들어 있습니다. 예전 키에는 변경하기 전의 값을, " + MASTER_KEY_PROPERTY
                        + "에는 새로 만든 값을 지정하세요");
            }
        });
    }

    /**
     * 마스터 키는 운영 환경에서 꼭 있어야 한다({@code docs/environment/README.md}).
     */
    @Bean
    RequiredSecretProvider masterKeyRequiredSecrets() {
        return () -> List.of(new RequiredSecret(MASTER_KEY_PROPERTY, "서버의 마스터 키(암호화해 두는 값의 키가 모두 여기서 만들어집니다)"));
    }

    /**
     * 마스터 키 변경의 뒷일: 필요한 예전 키가 있는지, 다시 잠그기, 예전 키를 지워도 되는 때.
     */
    @Bean
    MasterKeyRekeying masterKeyRekeying(ServerKeys keys, KaslProperties properties,
            ObjectProvider<RekeyTargetProvider> targets, AuditLog auditLog, ObjectProvider<RepeatedOpsAlerts> alerts,
            MessageSource messages, Clock clock) {
        Map<String, String> labels = new LinkedHashMap<>();
        properties.security()
                .previousMasterKeys()
                .forEach((label, value) -> labels.put(ServerKeys.keyIdOf(value), label));
        return new MasterKeyRekeying(keys, labels, properties.security()
                .lostMasterKeyIds(),
                () -> targets.orderedStream()
                        .flatMap(provider -> provider.rekeyTargets()
                                .stream())
                        .toList(),
                auditLog, alerts::getIfAvailable, messages, clock);
    }

    /**
     * {@code Sealer}로 잠근 값을 두는 열 가운데 다시 잠글 대상으로 등록하지 않은 것이 있으면 어느 환경에서나 시작을 막는다: 등록을 잊은 열은 예전 키를 지울 때 조용히 잃으므로 개발 중에
     * 드러나야 한다.
     */
    @Bean
    SmartInitializingSingleton sealerRegistrationCheck(MasterKeyRekeying rekeying) {
        return rekeying::requireRegisteredColumns;
    }

    /**
     * 설정에 없는 마스터 키로 잠근 값이 남아 있으면 운영 환경에서 시작을 막는다. 서버 명령 모드와 조건 보고 모드에서는 보지 않는다: 문제를 살피는 명령까지 막지 않는다.
     */
    @Bean
    @ConditionalOnAppMode
    SmartInitializingSingleton masterKeyStartupCheck(MasterKeyRekeying rekeying, KaslProperties properties) {
        return () -> rekeying.checkAtStart(properties.environment() == KaslEnvironment.PRODUCTION);
    }
}
