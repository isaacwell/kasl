package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminPermissionTableTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/**
 * 권한 표 자동 검사: 댓글 모듈을 켠 앱의 모든 관리자 API가 로그인 없이 401, 권한 없는 계정으로 403인지 본다. 댓글 API에 권한 선언을 빠뜨리면 실패한다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentPermissionTableTest extends AdminPermissionTableTest {
}
