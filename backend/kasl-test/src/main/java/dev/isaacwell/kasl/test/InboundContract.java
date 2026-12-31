package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundVerifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 외부 서버가 호출하는 주소의 계약 가운데 확인하는 방식과 관계없이 같은 부분.
 */
@ExtendWith(OutputCaptureExtension.class)
abstract class InboundContract {

    private static final int CONCURRENT_REQUESTS = 4;

    /** 요청을 보내는 서버의 IP. 문서용 주소다. */
    static final String ADDRESS = "198.51.100.77";

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private InboundFailures failures;

    /** 호출자의 이름({@link InboundCall#caller}). */
    protected abstract String caller();

    /** 처리한 결과가 DB에 남은 수. 처리 메소드가 한 번 실행되면 1 늘어나는 값(예: 저장한 행의 수)을 센다. */
    protected abstract long handledCount();

    /** 정상 요청 하나. 호출할 때마다 새로 만들어도 되고 같은 이벤트여도 된다. */
    abstract InboundTestRequest validRequest();

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        failures.reset();
    }

    MutableClock clock() {
        return clock;
    }

    InboundScheme scheme() {
        return context.getBean(declaration().call()
                .verifier())
                .scheme();
    }

    @Nullable
    String property(String name) {
        return context.getEnvironment()
                .getProperty("kasl.inbound.callers." + caller() + "." + name);
    }

    String requiredProperty(String name) {
        String value = property(name);
        if (value == null) {
            throw new IllegalStateException("테스트 클래스의 @KaslIntegrationTest(properties = …)에 테스트용 값을 지정하세요: "
                    + "kasl.inbound.callers." + caller() + "." + name);
        }
        return value;
    }

    MockHttpServletResponse send(InboundTestRequest request) {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.post(declaration().path())
                .contentType(request.contentType())
                .content(request.body())
                .with(built -> {
                    built.setRemoteAddr(ADDRESS);
                    return built;
                });
        request.headers()
                .forEach(builder::header);
        try {
            return mockMvc.perform(builder)
                    .andReturn()
                    .getResponse();
        } catch (Exception e) {
            throw new IllegalStateException("요청을 보내지 못했습니다", e);
        }
    }

    int status(InboundTestRequest request) {
        return send(request).getStatus();
    }

    private Declaration declaration() {
        for (Declaration declaration : declarations(context)) {
            if (declaration.call()
                    .caller()
                    .equals(caller())) {
                return declaration;
            }
        }
        throw new IllegalStateException("caller가 '" + caller() + "'인 @InboundCall이 없습니다");
    }

    /** 앱에 있는 선언 전체. */
    static List<Declaration> declarations(ApplicationContext context) {
        List<Declaration> found = new ArrayList<>();
        for (RequestMappingHandlerMapping mapping : context.getBeansOfType(RequestMappingHandlerMapping.class)
                .values()) {
            for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mapping.getHandlerMethods()
                    .entrySet()) {
                InboundCall call = AnnotatedElementUtils.findMergedAnnotation(entry.getValue()
                        .getMethod(), InboundCall.class);
                if (call != null) {
                    found.add(new Declaration(call, entry.getKey()
                            .getPatternValues()
                            .iterator()
                            .next(),
                            entry.getValue()
                                    .getBeanType()));
                }
            }
        }
        return found;
    }

    /** 그 선언이 업체의 조회 API로 확인하는 방식인지. */
    static boolean isLookup(ApplicationContext context, Class<? extends InboundVerifier> verifier) {
        return context.getBean(verifier)
                .scheme()
                .kind() == InboundScheme.Kind.LOOKUP;
    }

    @Test
    @DisplayName("정상 요청은 200이고 한 번 처리하며, 세션 쿠키를 만들지 않는다")
    void receive_valid_isHandledOnce() {
        // Given
        InboundTestRequest request = validRequest();

        // When
        MockHttpServletResponse response = send(request);

        // Then
        assertThat(List.of(response.getStatus(), handledCount(), response.getHeaders("Set-Cookie"))).containsExactly(
                200, 1L, List.of());
    }

    @Test
    @DisplayName("같은 요청을 다시 보내면 200으로 답하지만 다시 처리하지 않는다")
    void receive_sameRequestAgain_isNotHandledAgain() {
        // Given
        InboundTestRequest request = validRequest();
        int first = status(request);

        // When
        int second = status(request);

        // Then
        assertThat(List.of((long) first, (long) second, handledCount())).containsExactly(200L, 200L, 1L);
    }

    @Test
    @DisplayName("처리가 실패하면 500이고 DB 변경이 남지 않으며, 다시 보내면 처리한다")
    void receive_afterFailure_isHandledOnRetry() {
        // Given
        InboundTestRequest request = validRequest();
        failures.failNext();
        int failed = status(request);
        long afterFailure = handledCount();

        // When
        int retried = status(request);

        // Then
        assertThat(List.of((long) failed, afterFailure, (long) retried, handledCount()))
                .as("실패한 응답, 실패한 뒤의 처리 수, 다시 보낸 응답, 처리 수. 실패한 뒤의 처리 수가 0이 아니면 처리 메소드가 다른 트랜잭션에서 저장하고 있습니다")
                .containsExactly(500L, 0L, 200L, 1L);
    }

    @Test
    @DisplayName("같은 요청을 동시에 여러 번 보내도 한 번만 처리한다")
    void receive_concurrently_isHandledOnce() throws Exception {
        // Given
        InboundTestRequest request = validRequest();
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            calls.add(() -> status(request));
        }

        // When
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS)) {
            for (Future<Integer> result : executor.invokeAll(calls)) {
                statuses.add(result.get());
            }
        }

        // Then
        assertThat(statuses).containsOnly(200);
        assertThat(handledCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("처리하거나 실패해도 받은 본문과 비밀 값이 로그에 남지 않는다")
    void receive_anyResult_logsNoBodyOrSecret(CapturedOutput output) {
        // Given
        InboundTestRequest request = validRequest();
        failures.failNext();
        status(request);

        // When
        status(request);
        status(new InboundTestRequest(request.contentType(), Map.of(), request.body()));

        // Then
        assertThat(output.getAll()).doesNotContain(request.body());
        for (String name : List.of("secret", "previous-secret")) {
            String secret = property(name);
            if (secret != null) {
                assertThat(output.getAll()
                        .contains(secret)).as("로그에 비밀 값이 있는지(%s)", name)
                        .isFalse();
            }
        }
    }

    /**
     * 선언 하나.
     *
     * @param call
     *            선언
     * @param path
     *            주소
     * @param controller
     *            처리기의 클래스
     */
    record Declaration(InboundCall call, String path, Class<?> controller) {
    }
}
