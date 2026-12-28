package dev.isaacwell.kasl.compliance.internal;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

/**
 * 설정을 기준과 비교한다.
 *
 * <p>
 * 법령이 숫자를 정한 값({@link ComplianceCheck.Level#LEGAL})과 KASL 보안 기준({@link ComplianceCheck.Level#SECURITY_BASELINE})보다 느슨한
 * 설정이 있으면 앱을 시작하지 않는다. 설정 실수 하나로 법 위반이나 약한 보안 상태로 운영되는 일을 막는다. 법령에 숫자가 없는 권장 값
 * ({@link ComplianceCheck.Level#RECOMMENDED})보다 느슨한 설정은 시작을 막지 않고 시작 로그에 경고를 남긴다. 최고관리자의 점검 알림에도 나온다
 * ({@link #looseRecommendations()}). 관리자 화면에서 바꾸는 설정(설정 저장소)도 저장할 때 {@link #violations(List)}로 같은 검사를 한다.
 */
public final class ComplianceValidator implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ComplianceValidator.class);

    private final List<ComplianceCheckProvider> providers;

    /**
     * @param providers
     *            검사를 내놓는 기능들
     */
    public ComplianceValidator(List<ComplianceCheckProvider> providers) {
        this.providers = List.copyOf(providers);
    }

    /**
     * 검사 가운데 시작을 막는 기준(법정 값, 보안 기준)을 어긴 것만 고른다.
     */
    public static List<ComplianceCheck> violations(List<ComplianceCheck> checks) {
        return checks.stream()
                .filter(check -> check.level()
                        .enforced() && !check.satisfied())
                .toList();
    }

    /**
     * 검사 가운데 권장 값보다 느슨한 것만 고른다.
     */
    public static List<ComplianceCheck> looseRecommendations(List<ComplianceCheck> checks) {
        return checks.stream()
                .filter(check -> !check.level()
                        .enforced() && !check.satisfied())
                .toList();
    }

    /**
     * 지금 설정 가운데 권장 값보다 느슨한 것. 점검 알림이 부른다.
     */
    public List<ComplianceCheck> looseRecommendations() {
        return looseRecommendations(checks());
    }

    /**
     * 등록된 모든 검사를 실행한다. 권장 값보다 느슨한 설정은 경고 로그만 남긴다.
     *
     * @throws ComplianceViolationException
     *             법정 값이나 보안 기준을 어긴 설정이 하나라도 있을 때. 어긴 설정을 모두 담는다
     */
    public void validate() {
        List<ComplianceCheck> checks = checks();
        for (ComplianceCheck loose : looseRecommendations(checks)) {
            log.warn("권장 기준보다 느슨한 설정: {}", loose.describe());
        }
        List<ComplianceCheck> violations = violations(checks);
        if (!violations.isEmpty()) {
            throw new ComplianceViolationException(violations);
        }
    }

    /**
     * 컨텍스트가 뜰 때 검사한다. 예외가 나면 앱이 시작하지 않는다.
     */
    @Override
    public void afterPropertiesSet() {
        validate();
    }

    private List<ComplianceCheck> checks() {
        List<ComplianceCheck> checks = new ArrayList<>();
        for (ComplianceCheckProvider provider : providers) {
            checks.addAll(provider.complianceChecks());
        }
        return checks;
    }
}
