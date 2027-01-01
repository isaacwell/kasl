package org.example.demo;

import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/** 권한 표 자동 검사를 판매하는 사이트로 실행한 앱에서 한다. 상점 견본과 주문·결제 모듈의 관리자 API까지 모두 확인된다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active=selling")
class SellingPermissionTableTest extends AdminPermissionTableTest {
}
