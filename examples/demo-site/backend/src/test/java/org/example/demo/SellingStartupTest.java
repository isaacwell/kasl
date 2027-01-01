package org.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.KaslContractCoverage;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslOpsModeStartup;
import dev.isaacwell.kasl.test.KaslRetentionTables;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/**
 * 판매하는 사이트로 실행한 앱도 시작하는지 확인한다. {@code SiteStartupTest}를 상속하면 플러그인이 기본 구성의 시작 테스트를 만들지 않으므로, 구성에 따라 결과가 달라지는 검사만 직접
 * 호출한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active=selling")
class SellingStartupTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("모든 테이블에 자동 삭제 보류의 보관 성격이 선언되어 있다")
    void selling_allTables_retentionDeclared() {
        // Given
        ApplicationContext context = applicationContext;

        // When
        List<String> problems = KaslRetentionTables.findProblems(context);

        // Then
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("판매하는 사이트에만 등록된 보류 종류, 거래 기록, 외부 서버가 호출하는 주소에도 계약 테스트가 있다")
    void selling_siteExtensions_haveContractTests() {
        // Given
        ApplicationContext context = applicationContext;

        // When
        List<String> problems = KaslContractCoverage.findProblems(context);

        // Then
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("서버 명령 모드(--kasl.ops)로도 앱이 시작한다")
    void selling_opsMode_contextStarts() {
        // Given
        ApplicationContext context = applicationContext;

        // When
        List<String> problems = KaslOpsModeStartup.findProblems(context);

        // Then
        assertThat(problems).isEmpty();
    }
}
