package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.CsrfTokenIssuer;
import dev.isaacwell.kasl.security.SameOriginOnly;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CSRF 토큰을 쿠키로 받는 API.
 *
 * <p>
 * 쓰기 요청을 보낼 화면(관리자 화면, 공개 폼)이 먼저 부른다. 응답 본문은 없고 토큰은 쿠키({@code __Host-XSRF-TOKEN})와 응답 헤더({@code X-XSRF-TOKEN})로 간다. 화면은
 * 그 값을 {@code X-XSRF-TOKEN} 헤더로 다시 보낸다. 조회(GET)라서 경로 규칙의 예외가 아니고, 공개 API의 횟수 제한을 받는다. 다른 사이트는 이 응답의 쿠키를 읽을 수 없다(같은 출처의
 * 스크립트만 읽는다).
 */
@RestController
public class CsrfTokenController {

    /** 토큰을 받는 주소. */
    public static final String PATH = "/api/public/csrf-token";

    private final CsrfTokenIssuer issuer;

    /**
     * @param issuer
     *            토큰 발급
     */
    public CsrfTokenController(CsrfTokenIssuer issuer) {
        this.issuer = issuer;
    }

    /**
     * 세션의 토큰을 쿠키로 내려 주고, 같은 값을 응답 헤더 {@code X-XSRF-TOKEN}으로도 싣는다. 세션이 없으면 만든다. 캐시하면 안 된다.
     *
     * <p>
     * 헤더로도 주는 까닭: 화면이 쿠키 저장소에 값이 보일 때까지 기다리지 않고 이 응답에서 바로 읽어 다음 쓰기 요청에 쓸 수 있다. 응답 헤더는 쿠키와 마찬가지로 같은 출처의 스크립트만 읽는다: 다른
     * 출처에 공개 조회를 허용하는 설정({@code kasl.security.cors})에서 이 주소는 언제나 제외한다({@link SameOriginOnly}). 토큰은 세션에 묶여 있어 다른 세션에서는
     * 쓸모가 없다.
     */
    @GetMapping(PATH)
    @SameOriginOnly
    ResponseEntity<Void> issue(HttpServletRequest request, HttpServletResponse response) {
        String token = issuer.issue(request, response);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .header(SessionCsrfTokenRepository.HEADER_NAME, token)
                .build();
    }
}
