package org.example.demo.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.IdentityVerifier;
import dev.isaacwell.kasl.member.VerifiedIdentity;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * 데모의 테스트용 본인인증 업체 연동이 개발 환경에서만 등록되고, 테스트 전용 구현으로 밝혀 운영 환경에서는 회원 모듈이 받지 않는지.
 */
class DemoMemberFeatureTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(
            DemoMemberFeature.class);

    @Nested
    @DisplayName("devIdentityVerifier 테스트")
    class DevIdentityVerifierTest {

        @Test
        @DisplayName("운영 환경과 환경을 적지 않은 설정(운영으로 본다)에서는 켜는 설정이 있어도 테스트용 업체 연동을 등록하지 않는다")
        void devIdentityVerifier_production_isNotRegistered() {
            // Given
            List<String> settings = List.of("kasl.environment=production", "kasl.environment=PRODUCTION",
                    "unrelated=value");
            String enabled = DemoMemberFeature.TEST_IDENTITY + "=true";

            // When
            List<Boolean> registered = settings.stream()
                    .map(setting -> {
                        boolean[] found = new boolean[1];
                        runner.withPropertyValues(setting, enabled)
                                .run(context -> found[0] = context.getBeansOfType(IdentityVerifier.class)
                                        .size() > 0);
                        return found[0];
                    })
                    .toList();

            // Then
            assertThat(registered).containsExactly(false, false, false);
        }

        @Test
        @DisplayName("개발 환경이라도 켜는 설정이 없거나 꺼져 있으면 등록하지 않는다(평소의 개발 실행)")
        void devIdentityVerifier_developmentWithoutSwitch_isNotRegistered() {
            // Given
            List<List<String>> settings = List.of(List.of("kasl.environment=development"), List.of(
                    "kasl.environment=development", DemoMemberFeature.TEST_IDENTITY + "=false"));

            // When
            List<Boolean> registered = settings.stream()
                    .map(setting -> {
                        boolean[] found = new boolean[1];
                        runner.withPropertyValues(setting.toArray(String[]::new))
                                .run(context -> found[0] = context.getBeansOfType(IdentityVerifier.class)
                                        .size() > 0);
                        return found[0];
                    })
                    .toList();

            // Then
            assertThat(registered).containsExactly(false, false);
        }

        @Test
        @DisplayName("개발 환경에서 켜는 설정이 있으면 등록하고, 테스트 전용 구현이라고 밝힌다(운영 환경이면 회원 모듈이 시작을 거부한다)")
        void devIdentityVerifier_developmentWithSwitch_isRegisteredAsTestOnly() {
            runner.withPropertyValues("kasl.environment=development", DemoMemberFeature.TEST_IDENTITY + "=true")
                    .run(context -> {
                        // When
                        IdentityVerifier verifier = context.getBean(IdentityVerifier.class);

                        // Then
                        assertThat(List.of(verifier.provider(), String.valueOf(verifier.testOnly())))
                                .containsExactly(DevIdentityVerifier.PROVIDER, "true");
                    });
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("요청 번호가 같으면 고른 사람의 성인 여부를 돌려주고, 다르거나 고른 사람이 없으면 빈 값이다")
        void verify_requestIdAndPerson_decideResult() {
            // Given
            DevIdentityVerifier verifier = new DevIdentityVerifier();

            // When
            Optional<VerifiedIdentity> guardian = verifier.verify("req-1", Map.of("requestId", "req-1", "person",
                    "guardian"));
            Optional<VerifiedIdentity> minor = verifier.verify("req-1", Map.of("requestId", "req-1", "person",
                    "minor"));
            Optional<VerifiedIdentity> otherRequest = verifier.verify("req-1", Map.of("requestId", "req-2",
                    "person", "guardian"));
            Optional<VerifiedIdentity> unknown = verifier.verify("req-1", Map.of("requestId", "req-1", "person",
                    "someone"));

            // Then
            assertThat(List.of(guardian.map(VerifiedIdentity::adult)
                    .orElse(null),
                    minor.map(VerifiedIdentity::adult)
                            .orElse(null),
                    otherRequest.isPresent(), unknown.isPresent()))
                    .containsExactly(true, false, false, false);
        }
    }
}
