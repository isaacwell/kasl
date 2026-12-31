package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundVerifier;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 서명이나 비밀 값으로 확인하는 외부 서버의 주소({@code @InboundCall})의 계약 테스트. 선언마다 하나씩 상속해, 업체와 같은 방법으로 서명한 요청을 만드는 메소드를 구현한다. 업체의 조회
 * API로 확인하는 방식은 {@link InboundLookupContractTest}를 상속한다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class, properties = {
 *         "kasl.inbound.callers.partner.secret=test-secret-for-partner-current-value",
 *         "kasl.inbound.callers.partner.previous-secret=test-secret-for-partner-previous-value"})
 * class PartnerVisitInboundTest extends InboundCallContractTest {
 *     // caller(), createRequest(secret, signedAt), handledCount()
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 정상 요청의 처리, 재전송과 동시 요청의 중복 처리 방지, 실패한 뒤의 재처리, 변조한 본문·서명 누락·틀린 비밀 값·허용 시간이 지난 서명의 거부, 교체 중인 이전 비밀 값, 로그에 본문과 비밀
 * 값이 남지 않는지. 검증 구현({@link InboundVerifier})이 언제나 통과를 돌려주는 실수는 앱을 시작할 때 알 수 없고 이 테스트가 찾는다. 매번 빈 DB에서 시작한다.
 */
public abstract class InboundCallContractTest extends InboundContract {

    private static final String WRONG_VALUE = "wrong-".repeat(8);

    /**
     * 업체가 보내는 것과 같은 정상 요청을 만든다. 서명은 사이트의 검증 구현이 아니라 업체의 규격을 보고 테스트에 따로 작성한다: 같은 코드로 만들면 규격을 잘못 이해해도 통과한다.
     *
     * @param secret
     *            서명에 사용할 비밀 값. 비밀 값이 없는 방식이면 빈 글이다
     * @param signedAt
     *            서명 시각. 시각이 없는 방식이면 사용하지 않는다
     */
    protected abstract InboundTestRequest createRequest(String secret, Instant signedAt);

    /**
     * 서명 대상에 본문이 포함되는지. 헤더로 비밀 값만 보내는 업체면 거짓을 돌려준다: 그 방식은 변조한 본문을 구분하지 못한다.
     */
    protected boolean signsBody() {
        return true;
    }

    @Override
    InboundTestRequest validRequest() {
        return createRequest(scheme().hasSharedSecret() ? requiredProperty("secret") : "", clock().instant());
    }

    @Test
    @DisplayName("본문이 한 글자라도 다르면 401이고 처리하지 않는다")
    void receive_tamperedBody_isRejected() {
        // Given
        assumeTrue(signsBody(), "본문을 서명하지 않는 업체입니다");
        InboundTestRequest request = validRequest();
        String body = request.body() + " ";

        // When
        int status = status(new InboundTestRequest(request.contentType(), request.headers(), body));

        // Then
        assertThat(List.of((long) status, handledCount())).containsExactly(401L, 0L);
    }

    @Test
    @DisplayName("서명이 없으면 401이고 처리하지 않는다")
    void receive_withoutHeaders_isRejected() {
        // Given
        InboundTestRequest request = validRequest();

        // When
        int status = status(new InboundTestRequest(request.contentType(), Map.of(), request.body()));

        // Then
        assertThat(List.of((long) status, handledCount())).containsExactly(401L, 0L);
    }

    @Test
    @DisplayName("다른 비밀 값으로 서명하면 401이고 처리하지 않는다")
    void receive_wrongSecret_isRejected() {
        // Given
        assumeTrue(scheme().hasSharedSecret(), "비밀 값이 없는 방식입니다");
        InboundTestRequest request = createRequest(WRONG_VALUE, clock().instant());

        // When
        int status = status(request);

        // Then
        assertThat(List.of((long) status, handledCount())).containsExactly(401L, 0L);
    }

    @Test
    @DisplayName("서명 시각이 허용 시간보다 오래되었거나 앞서 있으면 401이고 처리하지 않는다")
    void receive_outsideTolerance_isRejected() {
        // Given
        assumeTrue(scheme().kind() == InboundScheme.Kind.SIGNED, "서명 시각이 없는 방식입니다");
        String secret = scheme().hasSharedSecret() ? requiredProperty("secret") : "";
        Duration outside = scheme().tolerance()
                .plusMinutes(1);

        // When
        int old = status(createRequest(secret, clock().instant()
                .minus(outside)));
        int future = status(createRequest(secret, clock().instant()
                .plus(outside)));

        // Then
        assertThat(List.of((long) old, (long) future, handledCount())).containsExactly(401L, 401L, 0L);
    }

    @Test
    @DisplayName("비밀 값을 교체하는 동안에는 이전 값으로 서명한 요청도 처리한다")
    void receive_previousSecret_isHandled() {
        // Given
        assumeTrue(scheme().hasSharedSecret(), "비밀 값이 없는 방식입니다");
        InboundTestRequest request = createRequest(requiredProperty("previous-secret"), clock().instant());

        // When
        int status = status(request);

        // Then
        assertThat(List.of((long) status, handledCount())).containsExactly(200L, 1L);
    }
}
