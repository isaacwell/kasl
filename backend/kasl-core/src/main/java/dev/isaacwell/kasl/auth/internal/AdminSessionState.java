package dev.isaacwell.kasl.auth.internal;

import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.util.Collections;
import org.jspecify.annotations.Nullable;

/**
 * 로그인한 세션에 두는 값: 로그인 시각, 마지막 활동 시각, 재인증 시각, 로그인에 쓴 패스키.
 *
 * <p>
 * 시각은 세션 저장소의 시계가 아니라 앱의 {@code Clock}으로 넣는다. 세션 저장소는 모든 요청에 마지막 접근 시각을 갱신하므로 비활동 판정에 쓸 수 없다.
 */
public final class AdminSessionState {

    static final String LOGIN_AT = "kasl.auth.loginAt";

    static final String LAST_ACTIVITY_AT = "kasl.auth.lastActivityAt";

    static final String REAUTH_AT = "kasl.auth.reauthAt";

    static final String CREDENTIAL_ID = "kasl.auth.credentialId";

    private AdminSessionState() {
    }

    /**
     * 로그인 직후의 값으로 채운다. 앞서 다른 패스키로 로그인한 흔적과 재인증 시각은 지운다.
     */
    public static void establish(HttpSession session, long credentialId, Instant now) {
        for (String name : Collections.list(session.getAttributeNames())) {
            if (AdminSessions.isCredentialAttribute(name)) {
                session.removeAttribute(name);
            }
        }
        session.removeAttribute(REAUTH_AT);
        session.setAttribute(LOGIN_AT, now.toEpochMilli());
        session.setAttribute(LAST_ACTIVITY_AT, now.toEpochMilli());
        session.setAttribute(CREDENTIAL_ID, credentialId);
        session.setAttribute(AdminSessions.credentialAttribute(credentialId), true);
    }

    /**
     * 로그인한 시각.
     */
    public static @Nullable Instant loginAt(HttpSession session) {
        return instant(session, LOGIN_AT);
    }

    /**
     * 마지막 활동 시각.
     */
    public static @Nullable Instant lastActivityAt(HttpSession session) {
        return instant(session, LAST_ACTIVITY_AT);
    }

    /**
     * 마지막으로 재인증한 시각.
     */
    public static @Nullable Instant reauthAt(HttpSession session) {
        return instant(session, REAUTH_AT);
    }

    /**
     * 로그인에 쓴 패스키의 id.
     */
    public static @Nullable Long credentialId(HttpSession session) {
        return session.getAttribute(CREDENTIAL_ID) instanceof Long id ? id : null;
    }

    /**
     * 활동이 있었음을 적는다.
     */
    public static void touch(HttpSession session, Instant now) {
        session.setAttribute(LAST_ACTIVITY_AT, now.toEpochMilli());
    }

    /**
     * 재인증했음을 적는다.
     */
    public static void reauthenticated(HttpSession session, Instant now) {
        session.setAttribute(REAUTH_AT, now.toEpochMilli());
    }

    private static @Nullable Instant instant(HttpSession session, String name) {
        return session.getAttribute(name) instanceof Long millis ? Instant.ofEpochMilli(millis) : null;
    }
}
