package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 권한 표 자동 검사를 테스트용 앱에 돌린다: 코어의 관리자 API(인증, 내 패스키)와 테스트용 API가 모두 로그인 없이 401, 권한 없이 403인지. 사이트가 상속해 쓰는 방식 그대로다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class TestAppPermissionTableTest extends AdminPermissionTableTest {

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }
}
