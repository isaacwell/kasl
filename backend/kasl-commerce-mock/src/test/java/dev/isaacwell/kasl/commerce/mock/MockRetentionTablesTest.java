package dev.isaacwell.kasl.commerce.mock;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.mock.testapp.MockTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslRetentionTables;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** 모의 결제의 테이블에 보관 성격이 선언되어 있다. 테스트 앱은 시작할 때 이 검사를 하지 않으므로 여기서 확인한다. */
@KaslIntegrationTest(classes = MockTestApplication.class)
class MockRetentionTablesTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("모의 결제를 사용하는 앱에서 DB의 모든 테이블이 선언과 맞고, 이유 없이 남긴 긴 글 열이 없다")
    void findProblems_mockModule_allTablesDeclared() {
        // When & Then
        assertThat(KaslRetentionTables.findProblems(applicationContext)).isEmpty();
        assertThat(KaslRetentionTables.findTextColumnWarnings(applicationContext)).isEmpty();
    }
}
