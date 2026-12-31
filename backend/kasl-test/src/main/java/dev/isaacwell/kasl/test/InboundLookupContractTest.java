package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 서명이 없어 업체의 조회 API로 확인하는 주소({@code InboundScheme.lookup})의 계약 테스트. 선언마다 하나씩 상속하고, 업체의 조회 API는 테스트용으로 대신한다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class DeliveryInboundTest extends InboundLookupContractTest {
 *     // caller(), createRequest(), createMisleadingRequest(), createForgedRequest(),
 *     // setLookupBroken(broken), lookupCount(), handledCount(), handledContent()
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 정상 요청의 처리, 재전송과 동시 요청의 중복 처리 방지, 실패한 뒤의 재처리, 받은 본문이 아니라 조회한 내용으로 처리하는지, 확인되지 않는 요청의 거부, 업체가 응답하지 않을 때의 재시도,
 * 위조한 요청이 업체에 대한 대량 조회로 이어지지 않는지, 로그에 본문이 남지 않는지. 매번 빈 DB에서 시작한다.
 */
public abstract class InboundLookupContractTest extends InboundContract {

    /** 업체가 보내는 것과 같은 정상 요청. 테스트용 조회 API가 이 번호를 확인해 주어야 한다. */
    protected abstract InboundTestRequest createRequest();

    /** {@link #createRequest}와 번호는 같고 나머지 내용(금액, 상태 등)은 조회 결과와 다른 요청. */
    protected abstract InboundTestRequest createMisleadingRequest();

    /** 조회 API가 모르는 번호의 요청. */
    protected abstract InboundTestRequest createForgedRequest();

    /** 테스트용 조회 API를 응답하지 않는 상태로 만들거나({@code true}) 되돌린다({@code false}). */
    protected abstract void setLookupBroken(boolean broken);

    /** 테스트용 조회 API가 호출된 횟수. 앱을 시작한 뒤의 누적이어도 된다. */
    protected abstract long lookupCount();

    /** 처리한 결과로 DB에 남은 내용(예: 저장한 금액과 상태를 이은 글). */
    protected abstract String handledContent();

    @Override
    InboundTestRequest validRequest() {
        setLookupBroken(false);
        return createRequest();
    }

    @Test
    @DisplayName("받은 본문의 내용이 조회한 결과와 달라도 조회한 내용으로 처리한다")
    void receive_misleadingBody_usesConfirmedContent() {
        // Given
        status(validRequest());
        String expected = handledContent();
        resetSharedTestState();

        // When
        int status = status(createMisleadingRequest());

        // Then
        assertThat(List.of(String.valueOf(status), handledContent())).containsExactly("200", expected);
    }

    @Test
    @DisplayName("조회로 확인되지 않는 요청은 401이고 처리하지 않는다")
    void receive_forged_isRejected() {
        // Given
        setLookupBroken(false);

        // When
        int status = status(createForgedRequest());

        // Then
        assertThat(List.of((long) status, handledCount())).containsExactly(401L, 0L);
    }

    @Test
    @DisplayName("업체의 조회 API가 응답하지 않으면 503으로 답하고, 다시 보내면 처리한다")
    void receive_lookupBroken_isHandledOnRetry() {
        // Given
        InboundTestRequest request = validRequest();
        setLookupBroken(true);
        int broken = status(request);
        long afterBroken = handledCount();
        setLookupBroken(false);

        // When
        int retried = status(request);

        // Then
        assertThat(List.of((long) broken, afterBroken, (long) retried, handledCount())).containsExactly(503L, 0L, 200L,
                1L);
    }

    @Test
    @DisplayName("한 곳에서 위조한 요청을 되풀이하면 429로 답하고 더 조회하지 않는다")
    void receive_manyForged_stopsLookingUp() {
        // Given
        setLookupBroken(false);
        long before = lookupCount();
        int limit = SecurityBaseline.INBOUND_FAILURES_PER_MINUTE;

        // When
        int last = 0;
        for (int i = 0; i < limit + 10; i++) {
            last = status(createForgedRequest());
        }

        // Then
        assertThat(last).isEqualTo(429);
        assertThat(lookupCount() - before).isLessThanOrEqualTo(limit);
    }
}
