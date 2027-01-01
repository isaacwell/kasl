package org.example.demo;

import dev.isaacwell.kasl.test.PersonalDataAccessRecordTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/** 개인정보 열람 기록의 누락 검사를 판매하는 사이트로 실행한 앱에서 한다. 상점 견본과 주문·결제 모듈의 조회 API까지 모두 확인된다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active=selling")
class SellingPersonalDataRecordTest extends PersonalDataAccessRecordTest {
}
