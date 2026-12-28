package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.TextInputs;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.firewall.FirewalledRequest;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.StrictHttpFirewall;

/**
 * Spring Security의 기본 방화벽에 쿼리 문자열의 U+0000 거부를 더한다.
 *
 * <p>
 * 기본 방화벽은 경로의 {@code %00}, 제어 문자가 든 헤더 이름·값과 매개변수 이름을 이미 거부하지만 <b>매개변수 값</b>은 보지 않는다. U+0000은 PostgreSQL의 {@code text}에
 * 넣을 수 없어, 검색어 같은 쿼리 값이 DB까지 가면 500이 난다. 이 방화벽은 필터 체인에 들어오는 모든 요청(API, 화면, 정적 파일, 미디어)의 쿼리 문자열을 먼저 보고, 인코딩을 풀면 U+0000이
 * 되는 {@code %00}이 있으면 400으로 끝낸다. 처리기가 그 값을 읽는지와 관계없이 같은 답이다. 쿼리 문자열은 한 번만 풀리므로 {@code %2500}(글자 그대로의 {@code %00})은 걸리지
 * 않는다.
 *
 * <p>
 * 본문으로 오는 폼 값과 multipart의 필드·파일 이름은 본문을 읽어야 알 수 있어 여기서 보지 않는다. 인증과 CSRF 검사를 지난 뒤 {@link NulRejectingInterceptor}가 본다.
 * 오류 화면으로 넘겨진 요청은 다시 거부하지 않는다(오류 응답을 쓰는 중이다).
 */
public final class NulRejectingHttpFirewall extends StrictHttpFirewall {

    private static final String ENCODED_NUL = "%00";

    @Override
    public FirewalledRequest getFirewalledRequest(HttpServletRequest request) {
        FirewalledRequest firewalled = super.getFirewalledRequest(request);
        if (request.getDispatcherType() != DispatcherType.ERROR && hasNul(request.getQueryString())) {
            throw new RequestRejectedException("쿼리 문자열에 U+0000이 있습니다");
        }
        return firewalled;
    }

    private static boolean hasNul(@Nullable String queryString) {
        return queryString != null && (queryString.contains(ENCODED_NUL) || TextInputs.containsNul(queryString));
    }
}
