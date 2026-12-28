package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.PersonalDataAccessRecordTest;

/**
 * 개인정보 열람 기록 검사: 회원 관리 메뉴("개인정보 처리" 메뉴)의 조회 API가 정보주체 참조를 내놓고, 목록을 부르면 열람 기록이 남는지 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberPersonalDataRecordTest extends PersonalDataAccessRecordTest {
}
