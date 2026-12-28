package dev.isaacwell.kasl.test;

/**
 * 테스트가 만든 관리자 계정과 그 계정의 패스키가 든 인증기.
 *
 * @param id
 *            계정 id
 * @param username
 *            아이디
 * @param roleId
 *            역할 id
 * @param authenticator
 *            이 계정의 패스키를 가진 인증기
 */
public record TestAdmin(long id, String username, long roleId, TestAuthenticator authenticator) {
}
