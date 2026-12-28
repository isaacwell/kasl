package dev.isaacwell.kasl.security.internal;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * 요청의 CSRF 토큰을 <b>헤더에서만</b> 읽는다. 기본 처리기는 폼 값({@code _csrf})도 받지만, 이 앱의 쓰기 요청은 모두 화면 스크립트가 헤더를 붙여 보내므로 받는 길을 하나로 줄인다. 다른
 * 사이트의 폼은 헤더를 붙일 수 없다.
 */
public final class HeaderCsrfTokenRequestHandler extends CsrfTokenRequestAttributeHandler {

    @Override
    public @Nullable String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        return request.getHeader(csrfToken.getHeaderName());
    }
}
