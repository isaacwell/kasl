package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/**
 * 권한 표 자동 검사: 주문·결제 모듈이 있는 앱의 모든 관리자 API가 로그인 없이 401, 권한 없는 계정으로 403인지 확인한다.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class CommercePermissionTableTest extends AdminPermissionTableTest {
}
