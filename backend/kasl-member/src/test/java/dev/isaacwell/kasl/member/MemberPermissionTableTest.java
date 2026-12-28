package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/**
 * 권한 표 자동 검사: 회원 모듈을 켠 앱의 모든 관리자 API(코어와 회원 관리, 유출 통지)가 로그인 없이 401, 권한 없는 계정으로 403인지 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberPermissionTableTest extends AdminPermissionTableTest {
}
