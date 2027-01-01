package dev.isaacwell.kasl.commerce.payment;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 업체의 브라우저 스크립트를 불러와야 결제창이 열리는 구현이 선언하는 연결 페이지의 내용. 선언한 출처는 연결 페이지의 응답에만 허용되고 사이트의 다른 화면에는 영향이 없다.
 *
 * <p>
 * 허용하는 출처를 최소로 유지한다: 결제창을 페이지 안에 표시하지 않고 현재 창을 이동시키는 방식을 우선 사용한다. {@code 'self'}, {@code 'unsafe-inline'},
 * {@code 'unsafe-eval'}, 와일드카드는 선언할 수 없다: 업체의 스크립트가 구매자의 로그인으로 사이트의 API를 호출하지 못하게 한다.
 */
public final class PaymentBridge {

    /** 출처를 추가할 수 있는 지시어. */
    public static final Set<String> DIRECTIVES = Set.of("script-src", "frame-src", "connect-src", "form-action",
            "style-src", "img-src", "font-src");

    private static final Pattern ORIGIN = Pattern.compile(
            "https://[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+(?::[0-9]{1,5})?");

    private final List<URI> scripts;

    private final String localScript;

    private final Map<String, List<String>> sources;

    private PaymentBridge(Builder builder, String localScript) {
        this.scripts = List.copyOf(builder.scripts);
        this.localScript = localScript;
        Map<String, List<String>> copy = new LinkedHashMap<>();
        builder.sources.forEach((directive, origins) -> copy.put(directive, List.copyOf(origins)));
        this.sources = Map.copyOf(copy);
    }

    /** 만들기 시작한다. */
    public static Builder builder() {
        return new Builder();
    }

    /** 불러올 업체의 스크립트. */
    public List<URI> scripts() {
        return scripts;
    }

    /** 결제창을 여는 스크립트의 클래스패스 위치. 모듈이 같은 출처에서 제공한다. */
    public String localScript() {
        return localScript;
    }

    /** 지시어마다 연결 페이지에 추가로 허용하는 출처. */
    public Map<String, List<String>> sources() {
        return sources;
    }

    /**
     * {@link PaymentBridge}를 만든다.
     */
    public static final class Builder {

        private final List<URI> scripts = new ArrayList<>();

        private @Nullable String localScript;

        private final Map<String, List<String>> sources = new LinkedHashMap<>();

        private Builder() {
        }

        /** 불러올 업체의 스크립트. 그 출처는 {@code script-src}에 자동으로 추가된다. */
        public Builder script(URI uri) {
            String origin = uri.getScheme() + "://" + uri.getRawAuthority();
            allow("script-src", origin);
            scripts.add(uri);
            return this;
        }

        /** 결제창을 여는 스크립트. 구현의 jar에 있는 {@code .js} 파일의 클래스패스 위치다. 필수다. */
        public Builder localScript(String classpathLocation) {
            if (!classpathLocation.matches("[A-Za-z0-9][A-Za-z0-9/_-]*(\\.[A-Za-z0-9_-]+)*\\.js")) {
                throw new IllegalArgumentException("연결 스크립트의 위치가 클래스패스의 .js 파일이 아닙니다: " + classpathLocation);
            }
            this.localScript = classpathLocation;
            return this;
        }

        /**
         * 연결 페이지에 허용하는 출처를 추가한다.
         *
         * @param directive
         *            {@link PaymentBridge#DIRECTIVES} 가운데 하나
         * @param origin
         *            {@code https://}로 시작하는 호스트(예: {@code https://pay.example.com}). 경로와 와일드카드는 사용할 수 없다
         */
        public Builder allow(String directive, String origin) {
            if (!DIRECTIVES.contains(directive)) {
                throw new IllegalArgumentException("연결 페이지에 선언할 수 없는 CSP 지시어입니다: " + directive);
            }
            if (!ORIGIN.matcher(origin)
                    .matches()) {
                throw new IllegalArgumentException("연결 페이지의 CSP 출처는 https로 시작하는 호스트만 사용할 수 있습니다: " + origin);
            }
            List<String> origins = sources.computeIfAbsent(directive, key -> new ArrayList<>());
            if (!origins.contains(origin)) {
                origins.add(origin);
            }
            return this;
        }

        /** 값을 만든다. */
        public PaymentBridge build() {
            if (localScript == null) {
                throw new IllegalArgumentException("연결 페이지에서 결제창을 여는 스크립트(localScript)를 지정해야 합니다");
            }
            return new PaymentBridge(this, localScript);
        }
    }
}
