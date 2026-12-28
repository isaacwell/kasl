package dev.isaacwell.kasl.auth.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * 패스키로 로그인한 관리자의 인증 정보. 세션에 저장된다.
 *
 * <p>
 * 계정 id와 로그인 시점의 이름만 담는다. 역할과 권한은 담지 않고 요청마다 DB에서 읽는다. 이름({@link #getName()})은 Spring Session이 세션 행의 색인으로 쓰는 값이라 바뀌지 않는
 * 계정 id로 만든다.
 */
public final class AdminAuthentication extends AbstractAuthenticationToken {

    private static final long serialVersionUID = 1L;

    private final long adminUserId;

    private final String username;

    /**
     * @param adminUserId
     *            계정 id
     * @param username
     *            로그인 시점의 아이디(감사 기록의 표시 이름)
     */
    public AdminAuthentication(long adminUserId, String username) {
        super(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        this.adminUserId = adminUserId;
        this.username = username;
        setAuthenticated(true);
    }

    /**
     * 계정 id.
     */
    public long adminUserId() {
        return adminUserId;
    }

    /**
     * 로그인 시점의 아이디.
     */
    public String username() {
        return username;
    }

    @Override
    public String getName() {
        return AdminSessions.principalName(adminUserId);
    }

    @Override
    public Object getPrincipal() {
        return adminUserId;
    }

    @Override
    public Object getCredentials() {
        return "";
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof AdminAuthentication that && that.adminUserId == adminUserId
                && that.username.equals(username);
    }

    @Override
    public int hashCode() {
        return Long.hashCode(adminUserId) * 31 + username.hashCode();
    }
}
