package dev.isaacwell.kasl.compliance.internal;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 법정 값이나 KASL 보안 기준보다 느슨한 설정이 있을 때 던진다. 권장 값보다 느슨한 설정으로는 던지지 않는다.
 */
public class ComplianceViolationException extends RuntimeException {

    private final transient List<ComplianceCheck> violations;

    /**
     * @param violations
     *            기준을 어긴 검사
     */
    public ComplianceViolationException(List<ComplianceCheck> violations) {
        super("법정 값이나 KASL 보안 기준보다 느슨한 설정이 있어 시작하지 않습니다: " + violations.stream()
                .map(ComplianceCheck::describe)
                .collect(Collectors.joining("; ")));
        this.violations = List.copyOf(violations);
    }

    /**
     * 기준을 어긴 검사.
     */
    public List<ComplianceCheck> violations() {
        return violations;
    }
}
