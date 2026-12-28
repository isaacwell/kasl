package dev.isaacwell.kasl.compliance;

import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 기준(법정 값, KASL 보안 기준, 권장 값)이 있는 설정을 가진 기능이 자기 검사를 내놓는 자리.
 *
 * <p>
 * 코어의 각 영역(인증, 점검, 공개 폼 등)과 선택 모듈이 빈으로 등록한다. {@link ComplianceValidator}가 시작할 때 모두 모아 검사하고, 권장 값보다 느슨한 것은 점검 알림에도 나온다.
 */
@FunctionalInterface
@ModuleApi
public interface ComplianceCheckProvider {

    /**
     * 지금 설정으로 만든 검사 목록.
     */
    List<ComplianceCheck> complianceChecks();
}
