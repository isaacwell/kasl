package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/**
 * 권한 표 자동 검사: AI 모듈을 켠 앱의 모든 관리자 API(코어와 AI)가 로그인 없이 401, 권한 없는 계정으로 403인지 본다.
 */
@KaslIntegrationTest(classes = AiTestApplication.class)
class AiPermissionTableTest extends AdminPermissionTableTest {
}
