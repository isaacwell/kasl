package dev.isaacwell.kasl.commerce.payment;

import java.net.URI;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 구매자를 결제창이나 결제 수단의 등록 창으로 이동시키는 방법.
 */
public final class PaymentLaunch {

    private final @Nullable URI redirect;

    private final Map<String, String> data;

    private PaymentLaunch(@Nullable URI redirect, Map<String, String> data) {
        this.redirect = redirect;
        this.data = Map.copyOf(data);
    }

    /** 업체의 주소로 바로 이동한다. {@code https} 주소여야 한다(개발 환경의 자기 컴퓨터 주소는 {@code http}도 된다). */
    public static PaymentLaunch redirect(URI uri) {
        if (!uri.isAbsolute() || uri.getHost() == null || !("https".equals(uri.getScheme()) || ("http".equals(uri
                .getScheme()) && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()))))) {
            throw new IllegalArgumentException("결제창의 주소는 https로 시작하는 전체 주소여야 합니다");
        }
        return new PaymentLaunch(uri, Map.of());
    }

    /**
     * 모듈의 연결 페이지를 거친다. 값은 페이지의 {@code data-} 속성으로 전달되고 {@link PaymentBridge}의 스크립트가 읽는다. 구매자의 브라우저에 전달되므로 비밀 값을 넣지 않는다.
     *
     * @param data
     *            스크립트에 전달할 값. 이름은 소문자, 숫자, 하이픈이다
     */
    public static PaymentLaunch bridge(Map<String, String> data) {
        for (String name : data.keySet()) {
            if (!name.matches("[a-z][a-z0-9-]{0,49}")) {
                throw new IllegalArgumentException("연결 페이지에 전달하는 값의 이름은 소문자로 시작하고 소문자, 숫자, 하이픈만 사용할 수 있습니다: " + name);
            }
        }
        return new PaymentLaunch(null, data);
    }

    /** 바로 이동할 주소. 연결 페이지를 거치면 {@code null}. */
    public @Nullable URI redirect() {
        return redirect;
    }

    /** 연결 페이지의 스크립트에 전달할 값. */
    public Map<String, String> data() {
        return data;
    }
}
