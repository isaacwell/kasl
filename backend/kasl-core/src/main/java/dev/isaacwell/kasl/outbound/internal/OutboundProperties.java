package dev.isaacwell.kasl.outbound.internal;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 바깥 연결의 설정({@code kasl.outbound.*}). 권장 인프라는 {@code kasl-render}가 환경 변수 {@code KASL_OUTBOUND_CONNECTTO}로 채운다.
 *
 * <pre>
 * kasl:
 *   outbound:
 *     # 연결할 주소만 바꾼다. 이름 확인과 TLS 인증서 확인은 원래 주소로 한다.
 *     connect-to:
 *       - email-smtp.ap-northeast-2.amazonaws.com:587:10.90.6.10:587
 * </pre>
 *
 * <p>
 * 적용하는 곳: PostgreSQL 연결({@code spring.datasource.url}이 PostgreSQL일 때, 앱과 {@code migrate} 모드)과 메일(SMTP). 다른 연결(AI 공급자,
 * 클라우드 API)은 443이라 아웃바운드 프록시가 TLS의 서버 이름(SNI)으로 목적지를 알 수 있어 이 설정이 필요 없다.
 *
 * @param connectTo
 *            {@code 원래호스트:원래포트:연결호스트:연결포트}의 목록. 기본은 비어 있다(바꾸지 않는다)
 */
@ConfigurationProperties("kasl.outbound")
public record OutboundProperties(@DefaultValue List<String> connectTo) {

    /**
     * 목록을 고칠 수 없게 복사하고 형식을 검사한다(틀리면 앱이 시작하지 않는다).
     */
    public OutboundProperties {
        connectTo = List.copyOf(connectTo);
        connectTo.forEach(ConnectTo::parse);
    }

    /**
     * 규칙들.
     */
    public List<ConnectTo> rules() {
        return connectTo.stream()
                .map(ConnectTo::parse)
                .toList();
    }

    /**
     * PostgreSQL JDBC 드라이버에 넘길 연결 속성({@code socketFactory}, {@code socketFactoryArg}). 규칙이 없거나 PostgreSQL 주소가 아니면 비어
     * 있다. 드라이버는 원래 호스트 이름으로 TLS 인증서를 확인한다({@code sslmode=verify-full}).
     */
    public Map<String, String> postgresConnectionProperties(@Nullable String jdbcUrl) {
        if (connectTo.isEmpty() || jdbcUrl == null || !jdbcUrl.startsWith("jdbc:postgresql:")) {
            return Map.of();
        }
        return Map.of("socketFactory", ConnectToSocketFactory.class.getName(), "socketFactoryArg",
                String.join(",", connectTo));
    }

    /**
     * 규칙이 있을 때의 소켓 팩토리. 없으면 {@code null}.
     */
    public @Nullable ConnectToSocketFactory socketFactory() {
        return connectTo.isEmpty() ? null : new ConnectToSocketFactory(rules());
    }
}
