package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.PersonalDataAccessRecordTest;

/**
 * 주문·결제 메뉴의 개인정보 열람 기록.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class CommercePersonalDataRecordTest extends PersonalDataAccessRecordTest {
}
