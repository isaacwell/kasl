package dev.isaacwell.kasl.inbound.internal;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpSession;
import java.io.BufferedReader;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/**
 * 쿠키와 세션이 없는 것으로 보이는 요청. 외부 서버가 호출하는 주소는 CSRF를 검사하지 않으므로, 브라우저가 보낸 쿠키로 로그인한 상태가 되면 안 된다. 본문은 필터가 이미 읽었으므로 다시 읽지 못한다.
 */
final class IsolatedRequest extends HttpServletRequestWrapper {

    IsolatedRequest(HttpServletRequest request) {
        super(request);
    }

    @Override
    public Cookie @Nullable [] getCookies() {
        return null;
    }

    @Override
    public @Nullable String getHeader(String name) {
        return HttpHeaders.COOKIE.equalsIgnoreCase(name) ? null : super.getHeader(name);
    }

    @Override
    public Enumeration<String> getHeaders(String name) {
        return HttpHeaders.COOKIE.equalsIgnoreCase(name) ? Collections.emptyEnumeration() : super.getHeaders(name);
    }

    @Override
    public @Nullable HttpSession getSession(boolean create) {
        if (create) {
            throw new IllegalStateException("외부 서버가 호출하는 주소에서는 세션을 만들지 않습니다");
        }
        return null;
    }

    @Override
    public @Nullable HttpSession getSession() {
        return getSession(true);
    }

    @Override
    public @Nullable String getRequestedSessionId() {
        return null;
    }

    @Override
    public boolean isRequestedSessionIdValid() {
        return false;
    }

    @Override
    public ServletInputStream getInputStream() {
        throw alreadyRead();
    }

    @Override
    public BufferedReader getReader() {
        throw alreadyRead();
    }

    @Override
    public Map<String, String[]> getParameterMap() {
        return Map.of();
    }

    @Override
    public @Nullable String getParameter(String name) {
        return null;
    }

    @Override
    public String @Nullable [] getParameterValues(String name) {
        return null;
    }

    @Override
    public Enumeration<String> getParameterNames() {
        return Collections.emptyEnumeration();
    }

    private static IllegalStateException alreadyRead() {
        return new IllegalStateException("본문은 InboundMessage로 읽습니다");
    }
}
