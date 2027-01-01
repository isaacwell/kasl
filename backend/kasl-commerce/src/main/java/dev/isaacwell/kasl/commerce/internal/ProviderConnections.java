package dev.isaacwell.kasl.commerce.internal;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.ResponseEntity;

/**
 * 결제창이나 결제 수단의 등록 창을 여는 연결 페이지와, 창에서 돌아온 요청의 처리. 세션이 없고 토큰으로만 구분한다. 없는 토큰은 404다.
 */
public interface ProviderConnections {

    /** 결제창의 연결. */
    interface Payments extends ProviderConnections {

        /**
         * 연결 페이지가 사용하는 업체 구현의 스크립트. 없는 이름이면 404다.
         *
         * @param providerKey
         *            업체 구현의 이름
         */
        ResponseEntity<byte[]> script(String providerKey);
    }

    /** 결제 수단의 등록 창의 연결. */
    interface Enrollments extends ProviderConnections {
    }

    /** 결제창으로 이동하는 응답: 업체의 주소로 이동(303)하거나 연결 페이지다. 연결 페이지의 CSP는 요청에 지정한다. */
    ResponseEntity<String> launch(String token, HttpServletRequest request, Locale locale);

    /** 창에서 돌아온 요청을 처리하고 결과 화면으로 이동(303)한다. 값은 주소와 본문의 매개변수다. */
    ResponseEntity<String> returned(String token, Map<String, List<String>> parameters);

    /** 창에서 취소하고 돌아온 요청을 처리하고 주문 확인 화면으로 이동(303)한다. */
    ResponseEntity<String> cancelled(String token, Map<String, List<String>> parameters);
}
