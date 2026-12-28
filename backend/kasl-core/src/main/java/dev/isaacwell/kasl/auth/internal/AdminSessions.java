package dev.isaacwell.kasl.auth.internal;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 관리자 세션을 강제로 끝내는 도구.
 *
 * <p>
 * 세션은 DB({@code kasl.spring_session})에 있고 Spring Session이 행마다 사용자 이름({@code principal_name})을 색인으로 적어 둔다. 이 색인으로 그 계정의
 * 세션 행을 지운다. 지워진 세션의 다음 요청은 로그인하지 않은 요청이 된다(401). 웹 서버가 없는 서버 명령과 다시 적용 처리기도 써야 하므로 세션 저장소 빈이 아니라 DB를 직접 고친다. 부른 쪽의
 * 트랜잭션에 함께 묶이므로 "역할 변경"과 "세션 종료"가 함께 커밋된다.
 *
 * <p>
 * 특정 패스키로 만든 세션은, 로그인할 때 세션에 넣어 둔 표시 속성({@link #credentialAttribute(long)})의 이름으로 찾는다. 속성 값은 직렬화돼 있어 SQL로 볼 수 없기 때문에
 * 이름에 패스키 id를 담았다.
 *
 * <p>
 * 복구의 제한 세션은 아직 로그인한 세션이 아니라 사용자 이름 색인이 비어 있다. 그래서 같은 방식의 표시 속성({@link #recoveryAttribute(long)})을 두고, 계정의 세션을 모두 끝낼 때
 * 그 속성이 있는 세션도 함께 지운다. 복구를 마칠 때도 이것으로 같은 계정의 다른 제한 세션을 끝낸다.
 */
public class AdminSessions {

    private static final String CREDENTIAL_ATTRIBUTE_PREFIX = "kasl.auth.credential.";

    private static final String RECOVERY_ATTRIBUTE_PREFIX = "kasl.auth.recovery-user.";

    private final AdminSessionRepository repository;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public AdminSessions(JdbcClient jdbcClient) {
        this.repository = new AdminSessionRepository(jdbcClient);
    }

    /**
     * 세션 색인에 쓰는 사용자 이름. 아이디는 바뀔 수 있어 계정 id로 만든다. 회원 세션과 겹치지 않게 접두어를 붙인다.
     */
    public static String principalName(long adminUserId) {
        return "admin:" + adminUserId;
    }

    /**
     * 이 패스키로 로그인한 세션임을 나타내는 세션 속성의 이름.
     */
    public static String credentialAttribute(long credentialId) {
        return CREDENTIAL_ATTRIBUTE_PREFIX + credentialId;
    }

    /**
     * 이 계정을 복구하는 제한 세션임을 나타내는 세션 속성의 이름.
     */
    public static String recoveryAttribute(long adminUserId) {
        return RECOVERY_ATTRIBUTE_PREFIX + adminUserId;
    }

    /**
     * 그 속성 이름이 패스키 표시인지.
     */
    public static boolean isCredentialAttribute(String attributeName) {
        return attributeName.startsWith(CREDENTIAL_ATTRIBUTE_PREFIX);
    }

    /**
     * 계정의 세션을 모두 끝낸다(역할 변경, 중지, 재설정 링크 발급, 복구 완료). 복구의 제한 세션도 끝낸다.
     *
     * @return 끝낸 세션 수
     */
    public int terminateAll(long adminUserId) {
        return repository.deleteByPrincipalOrAttribute(principalName(adminUserId), recoveryAttribute(adminUserId));
    }

    /**
     * 계정의 세션 가운데 지금 세션만 남기고 끝낸다(전체 로그아웃).
     *
     * @param currentSessionId
     *            남길 세션의 id({@code HttpSession#getId()})
     * @return 끝낸 세션 수
     */
    public int terminateOthers(long adminUserId, String currentSessionId) {
        return repository.deleteByPrincipalExcept(principalName(adminUserId), currentSessionId);
    }

    /**
     * 그 패스키로 로그인한 세션을 끝낸다(패스키 삭제, 일시 중지).
     *
     * @return 끝낸 세션 수
     */
    public int terminateByCredential(long adminUserId, long credentialId) {
        return repository.deleteByPrincipalAndAttribute(principalName(adminUserId), credentialAttribute(credentialId));
    }

    /**
     * 그 역할을 가진 모든 계정의 세션을 끝낸다(역할의 권한 변경).
     *
     * @return 끝낸 세션 수
     */
    public int terminateByRole(long roleId) {
        return repository.deleteByRole(roleId);
    }

    /**
     * 계정의 살아 있는 세션 수. 화면의 "로그인 중" 표시에 쓴다.
     */
    public int count(long adminUserId) {
        return repository.countByPrincipal(principalName(adminUserId));
    }
}
