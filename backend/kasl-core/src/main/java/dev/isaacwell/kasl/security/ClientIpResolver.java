package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.security.internal.IpRange;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 요청의 방문자 IP를 판정한다 ({@code docs/environment/README.md} "앞단 프록시와 주고받는 헤더").
 *
 * <p>
 * 앱은 앞단 프록시 뒤에 있어서 요청의 원격 주소는 언제나 그 프록시다. 실제 방문자 IP는 앞단이 넣어 넘겨준 헤더({@code kasl.proxy.client-ip-header}, 기본
 * {@value #DEFAULT_CLIENT_IP_HEADER}: 권장 인프라에서는 Cloudflare가 넣고 Caddy가 넘긴다)에 있다. 이 헤더는 누구나 지어 넣을 수 있으므로, <b>원격 주소가 설정한
 * 신뢰 프록시 주소({@code kasl.proxy.trusted-addresses})일 때만</b> 믿는다. 그 밖의 곳에서 온 요청은 헤더를 무시하고 원격 주소를 쓴다. IP 접근 제어, 횟수 제한, 감사
 * 로그가 모두 이 값을 쓰므로 헤더를 위조해 이들을 우회할 수 없어야 한다. 그래서 신뢰 프록시는 방문자가 보낸 같은 이름의 헤더를 지우고 자기 값으로 덮어써야 한다.
 *
 * <p>
 * 운영 환경에서는 신뢰 프록시가 아닌 출발지의 요청을 웹 포트가 아예 받지 않는다({@code TrustedProxyOnlyFilter}).
 *
 * <p>
 * 헤더 값이 IP 주소가 아니거나 여러 개이면 버리고 원격 주소를 쓴다. 판정은 요청마다 한 번만 하고 요청 속성에 둔다.
 *
 * <p>
 * <b>웹 서버가 뜰 때만 있는 빈이다.</b> 서버 명령({@code --kasl.ops=…})을 실행하는 앱에는 요청이 없어 이 빈도 없다. 생성자로 받는 컨트롤러에는
 * {@code @ConditionalOnWebApplication}을 붙인다. 붙이지 않으면 첫 관리자의 설정 링크 발급 같은 서버 명령이 모두 시작하지 못한다(사이트의 시작 계약 테스트가 찾는다).
 */
public final class ClientIpResolver {

    /** 방문자 IP 헤더의 기본값({@code kasl.proxy.client-ip-header}). 권장 인프라의 앞단(Cloudflare)이 넣는 헤더다. */
    public static final String DEFAULT_CLIENT_IP_HEADER = "CF-Connecting-IP";

    private static final String ATTRIBUTE = ClientIpResolver.class.getName() + ".address";

    private static final InetAddress UNKNOWN = InetAddress.ofLiteral("0.0.0.0");

    private final List<IpRange> trustedProxies;

    private final String clientIpHeader;

    /**
     * 기본 헤더({@value #DEFAULT_CLIENT_IP_HEADER})를 보는 판정기.
     *
     * @param trustedProxies
     *            헤더를 믿을 프록시의 주소나 대역. 비어 있으면 어떤 헤더도 믿지 않는다
     */
    public ClientIpResolver(List<IpRange> trustedProxies) {
        this(trustedProxies, DEFAULT_CLIENT_IP_HEADER);
    }

    /**
     * @param trustedProxies
     *            헤더를 믿을 프록시의 주소나 대역. 비어 있으면 어떤 헤더도 믿지 않는다
     * @param clientIpHeader
     *            신뢰 프록시가 방문자 IP를 담아 넘기는 헤더의 이름. 값은 IP 주소 하나여야 한다
     */
    public ClientIpResolver(List<IpRange> trustedProxies, String clientIpHeader) {
        if (clientIpHeader.isBlank()) {
            throw new IllegalArgumentException("방문자 IP 헤더의 이름이 비어 있습니다");
        }
        this.trustedProxies = List.copyOf(trustedProxies);
        this.clientIpHeader = clientIpHeader;
    }

    /** 방문자 IP를 읽는 헤더의 이름. */
    public String clientIpHeader() {
        return clientIpHeader;
    }

    /**
     * 요청의 방문자 주소. 같은 요청에서 여러 번 불러도 한 번만 판정한다.
     */
    public ClientAddress resolve(HttpServletRequest request) {
        Object cached = request.getAttribute(ATTRIBUTE);
        if (cached instanceof ClientAddress address) {
            return address;
        }
        ClientAddress resolved = doResolve(request);
        request.setAttribute(ATTRIBUTE, resolved);
        return resolved;
    }

    private ClientAddress doResolve(HttpServletRequest request) {
        Optional<InetAddress> remote = IpRange.parseAddress(request.getRemoteAddr());
        if (remote.isEmpty()) {
            return new ClientAddress(UNKNOWN);
        }
        if (!isTrustedProxy(remote.get())) {
            return new ClientAddress(remote.get());
        }
        Optional<InetAddress> visitor = IpRange.parseAddress(singleHeader(request, clientIpHeader));
        return new ClientAddress(visitor.orElse(remote.get()));
    }

    /**
     * 요청의 연결이 신뢰 프록시 주소에서 왔는지(헤더는 보지 않는다). 운영 환경의 웹 포트는 이런 연결만 받는다.
     */
    public boolean fromTrustedProxy(HttpServletRequest request) {
        Optional<InetAddress> remote = IpRange.parseAddress(request.getRemoteAddr());
        return remote.isPresent() && isTrustedProxy(remote.get());
    }

    private boolean isTrustedProxy(InetAddress remote) {
        for (IpRange proxy : trustedProxies) {
            if (proxy.contains(remote)) {
                return true;
            }
        }
        return false;
    }

    /** 헤더가 정확히 하나일 때만 그 값을 쓴다. 같은 헤더가 둘이면 어느 것이 프록시가 넣은 값인지 알 수 없다. */
    private static @Nullable String singleHeader(HttpServletRequest request, String name) {
        Enumeration<String> values = request.getHeaders(name);
        if (values == null || !values.hasMoreElements()) {
            return null;
        }
        String first = values.nextElement();
        return values.hasMoreElements() ? null : first;
    }
}
