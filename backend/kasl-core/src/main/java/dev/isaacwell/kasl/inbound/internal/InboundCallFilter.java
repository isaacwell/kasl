package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.inbound.InboundCheck;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.inbound.InboundRequest;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundSecrets;
import dev.isaacwell.kasl.inbound.internal.InboundAdmission.Outcome;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints.Endpoint;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * 외부 서버가 호출하는 주소의 요청을 확인하고, 통과한 것만 처리기로 보낸다.
 *
 * <p>
 * 순서는 실패한 횟수 → 길이와 형식 → 본문 읽기 → 확인({@link dev.isaacwell.kasl.inbound.InboundVerifier}) → 서명 시각 → 호출자의 한도다. 서명이 있는 방식은
 * 확인한 뒤에 호출자의 한도를 집계한다: 위조한 요청이 업체의 한도를 소진하지 못한다. 업체의 조회 API로 확인하는 방식은 조회하기 전에 집계한다: 위조한 요청이 업체에 대한 대량 조회로 이어지지 않아야 하고,
 * 조회하기 전에는 위조인지 알 수 없다. 이 방식에서는 이미 처리한 이벤트의 요청도 IP의 실패로 집계한다: 자기 거래의 번호를 아는 사람이 같은 번호로 조회를 되풀이시키지 못한다.
 *
 * <p>
 * 경로 규칙과 IP 접근 제어의 뒤, 세션과 로그인을 읽는 필터의 앞에 둔다. 로그에는 호출자의 이름과 이유만 남기고 본문, 헤더의 값, 검증 구현이 던진 예외의 메시지는 남기지 않는다.
 */
public final class InboundCallFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(InboundCallFilter.class);

    private static final Duration LOG_INTERVAL = Duration.ofHours(1);

    private final InboundEndpoints endpoints;

    private final @Nullable RateLimiter rateLimiter;

    private final ClientIpResolver clientIpResolver;

    private final ProblemResponseWriter problems;

    private final JsonMapper json;

    private final @Nullable Validator validator;

    private final Clock clock;

    /** 로그를 마지막으로 남긴 시각. 위조한 요청을 되풀이해 로그를 채우지 못하게 간격을 둔다. */
    private final Map<String, Instant> loggedAt = new HashMap<>();

    /**
     * @param endpoints
     *            외부 서버가 호출하는 주소
     * @param rateLimiter
     *            횟수 제한기. 개발 환경에서 횟수 제한을 비활성화했으면 {@code null}
     * @param clientIpResolver
     *            요청한 IP의 판정
     * @param problems
     *            오류 응답을 작성하는 곳
     * @param json
     *            JSON을 읽는 도구
     * @param validator
     *            값의 제약을 검사하는 도구
     * @param clock
     *            현재 시각의 출처
     */
    public InboundCallFilter(InboundEndpoints endpoints, @Nullable RateLimiter rateLimiter,
            ClientIpResolver clientIpResolver, ProblemResponseWriter problems, JsonMapper json,
            @Nullable Validator validator, Clock clock) {
        this.endpoints = endpoints;
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
        this.problems = problems;
        this.json = json;
        this.validator = validator;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Endpoint endpoint = endpoints.find(request);
        if (endpoint == null) {
            chain.doFilter(request, response);
            return;
        }
        // 뒤의 필터가 세션의 로그인 정보를 읽지 않게 빈 상태로 둔다. 요청이 끝나면 앞의 필터가 정리한다
        SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext());
        PublicExposure.enter();
        try {
            receive(endpoint, new IsolatedRequest(request), request, response, chain);
        } finally {
            PublicExposure.exit();
        }
    }

    private void receive(Endpoint endpoint, IsolatedRequest isolated, HttpServletRequest request,
            HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        long started = System.nanoTime();
        String ip = clientIpResolver.resolve(request)
                .rateLimitKey();
        if (rateLimiter != null) {
            RateLimitResult failed = rateLimiter.peek(endpoint.failedByIp(), ip);
            if (!failed.allowed()) {
                tooMany(isolated, response, failed.retryAfterSeconds());
                return;
            }
        }
        if (endpoint.secretMissing()) {
            warn(endpoint, "secret", "비밀 값이 없어 요청을 확인할 수 없습니다");
            problems.write(isolated, response, HttpStatus.SERVICE_UNAVAILABLE);
            return;
        }
        HttpStatus refused = refuse(request, endpoint);
        byte[] body = new byte[0];
        if (refused == null) {
            // 밝힌 길이와 관계없이 한도까지만 읽는다
            body = request.getInputStream()
                    .readNBytes((int) endpoint.maxBodyBytes() + 1);
            refused = body.length > endpoint.maxBodyBytes() ? HttpStatus.CONTENT_TOO_LARGE : null;
        }
        if (refused != null) {
            warn(endpoint, "form", "요청의 길이나 형식을 받을 수 없습니다(" + refused.value() + ")");
            problems.write(isolated, response, refused);
            return;
        }
        InboundCheck check = check(endpoint, ip, request, isolated, response, body);
        if (check == null) {
            return;
        }
        InboundAdmission admission = admit(endpoint, check, body);
        admission.attachTo(isolated);
        try {
            chain.doFilter(isolated, response);
        } finally {
            finish(endpoint, ip, admission, body.length, Duration.ofNanos(System.nanoTime() - started));
        }
        answer(endpoint, admission, isolated, response);
    }

    /** 본문을 읽기 전에 알 수 있는, 받지 않는 요청. */
    private static @Nullable HttpStatus refuse(HttpServletRequest request, Endpoint endpoint) {
        if (request.getQueryString() != null) {
            // 쿼리는 앞단의 접속 기록에 남을 수 있다. 비밀 값을 주소로 보내는 방식을 받지 않는다
            return HttpStatus.BAD_REQUEST;
        }
        if (request.getHeader(HttpHeaders.CONTENT_ENCODING) != null) {
            // 압축을 풀면 크기의 한도가 의미를 잃는다
            return HttpStatus.UNSUPPORTED_MEDIA_TYPE;
        }
        String type = request.getContentType();
        if (type != null && type.toLowerCase(Locale.ROOT)
                .startsWith("multipart/")) {
            return HttpStatus.UNSUPPORTED_MEDIA_TYPE;
        }
        long length = request.getContentLengthLong();
        if (length < 0) {
            return HttpStatus.LENGTH_REQUIRED;
        }
        return length > endpoint.maxBodyBytes() ? HttpStatus.CONTENT_TOO_LARGE : null;
    }

    /** 요청을 확인한다. 통과하지 못했으면 응답을 작성하고 {@code null}을 돌려준다. */
    private @Nullable InboundCheck check(Endpoint endpoint, String ip, HttpServletRequest request,
            IsolatedRequest isolated, HttpServletResponse response, byte[] body) throws IOException {
        if (endpoint.lookup() && overLimit(endpoint, isolated, response)) {
            return null;
        }
        if (endpoint.lookup() && !endpoint.lookups()
                .tryAcquire()) {
            warn(endpoint, "busy", "업체에 동시에 조회하는 수를 넘었습니다. 위조한 요청이 많거나 업체의 응답이 느린지 확인하세요");
            tooMany(isolated, response, 1);
            return null;
        }
        InboundSecrets secrets = endpoint.secrets();
        InboundRequest received = InboundRequest.of(RequestPaths.of(request), headers(request), body, json);
        InboundCheck check;
        String failure = null;
        try {
            check = endpoint.lookup()
                    ? lookup(endpoint, received, secrets)
                    : endpoint.verifier()
                            .verify(received, secrets);
        } catch (RuntimeException e) {
            // 메시지에는 받은 값이나 비밀 값이 있을 수 있어 종류만 남긴다
            failure = "검증 구현에서 예외가 발생했습니다: " + e.getClass()
                    .getName();
            check = endpoint.lookup() ? InboundCheck.unavailable() : InboundCheck.rejected();
        }
        if (check.kind() == InboundCheck.Kind.UNAVAILABLE) {
            warn(endpoint, "unavailable", failure == null ? check.reason() : failure);
            if (failure != null) {
                countFailure(endpoint, ip);
            }
            problems.write(isolated, response, HttpStatus.SERVICE_UNAVAILABLE);
            return null;
        }
        if (check.kind() == InboundCheck.Kind.REJECTED) {
            reject(endpoint, ip, failure == null ? check.reason() : failure, isolated, response);
            return null;
        }
        if (!matchesScheme(endpoint.scheme(), check)) {
            log.error("{}: 검증 구현이 선언한 방식({})과 다른 결과({})를 돌려주어 처리하지 않았습니다", endpoint.caller(), endpoint.scheme()
                    .kind(), check.kind());
            countFailure(endpoint, ip);
            problems.write(isolated, response, HttpStatus.INTERNAL_SERVER_ERROR);
            return null;
        }
        Instant signedAt = check.signedAt();
        if (signedAt != null && Duration.between(signedAt, clock.instant())
                .abs()
                .compareTo(endpoint.scheme()
                        .tolerance()) > 0) {
            reject(endpoint, ip, "서명 시각이 허용 시간을 벗어났습니다. 재전송한 요청이거나 두 서버의 시각이 다릅니다", isolated, response);
            return null;
        }
        if (secrets.previousUsed() && shouldLog(endpoint.caller() + " previous")) {
            log.info("{}.{}: 호출하는 서버가 아직 이전 비밀 값을 사용합니다", InboundEndpoints.PROPERTY, endpoint.caller());
        }
        return !endpoint.lookup() && overLimit(endpoint, isolated, response) ? null : check;
    }

    /**
     * 업체에 조회한다. 제한 시간이 지나면 중단시키고 기다리지 않는다. 중단되지 않는 조회가 계속 실행되어도 동시에 조회하는 수에서 제외하지 않도록, 자리는 조회가 실제로 끝날 때 돌려준다.
     */
    private static InboundCheck lookup(Endpoint endpoint, InboundRequest received, InboundSecrets secrets) {
        FutureTask<InboundCheck> task = new FutureTask<>(() -> endpoint.verifier()
                .verify(received, secrets));
        Runnable scoped = PublicExposure.propagate(task);
        Thread worker = Thread.ofVirtual()
                .name("kasl-inbound-" + endpoint.caller())
                .unstarted(() -> {
                    try {
                        scoped.run();
                    } finally {
                        endpoint.lookups()
                                .release();
                    }
                });
        worker.start();
        try {
            return task.get(SecurityBaseline.INBOUND_LOOKUP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            worker.interrupt();
            throw new LookupTimeoutException();
        } catch (InterruptedException e) {
            worker.interrupt();
            Thread.currentThread()
                    .interrupt();
            throw new LookupTimeoutException();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException failure) {
                throw failure;
            }
            throw new IllegalStateException("업체에 조회하지 못했습니다");
        }
    }

    /** 제한 시간 안에 조회하지 못했다. */
    private static final class LookupTimeoutException extends RuntimeException {

        private static final long serialVersionUID = 1L;
    }

    private static boolean matchesScheme(InboundScheme scheme, InboundCheck check) {
        return switch (scheme.kind()) {
            case SIGNED -> check.kind() == InboundCheck.Kind.ACCEPTED;
            case SIGNED_WITHOUT_TIMESTAMP -> check.kind() == InboundCheck.Kind.ACCEPTED_WITHOUT_TIMESTAMP;
            case LOOKUP -> check.kind() == InboundCheck.Kind.CONFIRMED;
        };
    }

    private InboundAdmission admit(Endpoint endpoint, InboundCheck check, byte[] body) {
        String eventId = check.eventId();
        if (eventId == null) {
            throw new IllegalStateException("확인한 요청에는 이벤트 번호가 있어야 합니다");
        }
        byte[] confirmed = check.content();
        return new InboundAdmission(InboundMessage.of(endpoint.caller(), eventId, clock.instant(),
                confirmed == null ? body : confirmed, json, validator));
    }

    private void finish(Endpoint endpoint, String ip, InboundAdmission admission, int bodyBytes, Duration took) {
        Outcome outcome = admission.outcome();
        String eventId = admission.message()
                .eventId();
        if (outcome == Outcome.PROCESSED) {
            log.info("외부 서버의 이벤트를 처리했습니다: 호출자 {}, 이벤트 {}, 본문 {}바이트, {}ms", endpoint.caller(), eventId, bodyBytes, took
                    .toMillis());
        } else if (outcome == Outcome.DUPLICATE) {
            log.info("이미 처리한 외부 서버의 이벤트입니다: 호출자 {}, 이벤트 {}", endpoint.caller(), eventId);
            if (endpoint.lookup() && rateLimiter != null) {
                rateLimiter.hit(endpoint.failedByIp(), ip);
            }
        } else {
            if (outcome == Outcome.CONFLICT) {
                log.warn("외부 서버의 이벤트 번호가 처리한 것과 같은데 내용이 달라 처리하지 않았습니다: 호출자 {}, 이벤트 {}. 이벤트마다 번호가 다른지 업체의 규격을 확인하세요",
                        endpoint.caller(), eventId);
            } else {
                log.warn("외부 서버의 이벤트를 처리하지 못했습니다: 호출자 {}, 이벤트 {}", endpoint.caller(), eventId);
            }
            if (rateLimiter != null) {
                // 확인한 요청이므로 IP의 실패로는 집계하지 않는다
                rateLimiter.hit(endpoint.failedByDay(), InboundFailureAlerts.KEY);
            }
        }
    }

    private void answer(Endpoint endpoint, InboundAdmission admission, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        Outcome outcome = admission.outcome();
        if (outcome == Outcome.CONFLICT) {
            problems.write(request, response, HttpStatus.CONFLICT);
        } else if (outcome == null) {
            if (response.getStatus() < HttpStatus.BAD_REQUEST.value()) {
                problems.write(request, response, HttpStatus.INTERNAL_SERVER_ERROR);
            }
        } else if (!response.isCommitted()) {
            response.setStatus(HttpStatus.OK.value());
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            byte[] body = endpoint.scheme()
                    .successBody()
                    .getBytes(StandardCharsets.UTF_8);
            if (body.length > 0) {
                response.setContentType(endpoint.scheme()
                        .successType()
                        .toString());
                response.setContentLength(body.length);
                response.getOutputStream()
                        .write(body);
            }
        }
    }

    private void reject(Endpoint endpoint, String ip, String reason, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        if (shouldLog(endpoint.caller() + " rejected")) {
            log.warn("외부 서버의 요청을 거부했습니다: 호출자 {}, IP {}, {}", endpoint.caller(), ip, reason);
        }
        countFailure(endpoint, ip);
        problems.write(request, response, HttpStatus.UNAUTHORIZED);
    }

    private void countFailure(Endpoint endpoint, String ip) {
        if (rateLimiter != null) {
            rateLimiter.hit(endpoint.failedByIp(), ip);
            rateLimiter.hit(endpoint.failedByDay(), InboundFailureAlerts.KEY);
        }
    }

    /** 호출자의 한도에 한 번을 집계하고, 넘었으면 429를 작성한다. */
    private boolean overLimit(Endpoint endpoint, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (rateLimiter == null) {
            return false;
        }
        RateLimitPolicy policy = endpoint.limit();
        RateLimitResult result = rateLimiter.hit(policy, endpoint.caller());
        if (result.allowed()) {
            return false;
        }
        warn(endpoint, "limit", "한도(" + policy.window()
                .toMinutes() + "분 " + policy.limit() + "회)를 넘었습니다");
        tooMany(request, response, result.retryAfterSeconds());
        return true;
    }

    private void tooMany(HttpServletRequest request, HttpServletResponse response, long retryAfterSeconds)
            throws IOException {
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds));
        problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS);
    }

    private void warn(Endpoint endpoint, String kind, String message) {
        if (shouldLog(endpoint.caller() + " " + kind)) {
            log.warn("외부 서버의 요청을 받지 않았습니다: 호출자 {}, {}", endpoint.caller(), message);
        }
    }

    private synchronized boolean shouldLog(String subject) {
        Instant now = clock.instant();
        Instant last = loggedAt.get(subject);
        if (last != null && now.isBefore(last.plus(LOG_INTERVAL))) {
            return false;
        }
        loggedAt.put(subject, now);
        return true;
    }

    private static Map<String, List<String>> headers(HttpServletRequest request) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        for (String name : Collections.list(request.getHeaderNames())) {
            headers.put(name, Collections.list(request.getHeaders(name)));
        }
        return headers;
    }
}
