package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslRetentionTables;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/**
 * 주문·결제 모듈의 모든 테이블에 자동 삭제 보류의 보관 성격이 선언돼 있는지 확인한다. 테스트 DB에는 코어와 클래스패스의 모듈, 테스트용 사이트의 테이블이 있다: 테스트용 테이블은 테스트 앱이 선언한다.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class CommerceRetentionTablesTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Nested
    @DisplayName("findProblems 테스트")
    class FindProblemsTest {

        @Test
        @DisplayName("주문·결제 모듈이 있는 앱에서 DB의 모든 테이블이 선언과 맞는다")
        void findProblems_commerceModule_allTablesDeclared() {
            // Given
            ApplicationContext context = applicationContext;

            // When
            List<String> problems = KaslRetentionTables.findProblems(context);

            // Then
            assertThat(problems).isEmpty();
        }
    }
}
