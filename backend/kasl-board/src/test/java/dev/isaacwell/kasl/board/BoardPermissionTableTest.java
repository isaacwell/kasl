package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/**
 * 권한 표 자동 검사: 게시판을 켠 앱의 모든 관리자 API(코어와 게시판)가 로그인 없이 401, 권한 없는 계정으로 403인지 본다. 게시판 API에 권한 선언을 빠뜨리면 실패한다.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class)
class BoardPermissionTableTest extends AdminPermissionTableTest {
}
