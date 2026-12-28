package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트용 사이트의 API와, 테스트를 위해 등록한 경로 규칙의 예외.
 *
 * <p>
 * 이 패키지는 {@code dev.isaacwell.kasl} 아래라서 예외를 등록할 수 있다. 실제 사이트 코드는 등록하지 못한다.
 */
@Configuration(proxyBeanMethods = false)
public class TestWebControllers {

    /** 테스트용 로그인 API의 횟수 제한: 1분에 3번. */
    public static final RateLimitPolicy LOGIN_LIMIT = RateLimitPolicy.of("test-login", 3, Duration.ofMinutes(1));

    /** 내부 오류의 예외 메시지에 넣는 표시 값. 응답에 나오면 안 된다. */
    public static final String INTERNAL_MARK = "INTERNAL-DETAIL-jdbc:postgresql://db/secret";

    @Bean
    PublicEndpointProvider testPublicEndpoints() {
        return () -> List.of(PublicEndpoint.of(HttpMethod.POST, "/api/admin/test/login", LOGIN_LIMIT),
                PublicEndpoint.of(HttpMethod.POST, "/api/public/test/forms",
                        RateLimitPolicy.of("test-form", 100, Duration.ofMinutes(1))));
    }

    /**
     * 공개 API.
     */
    @RestController
    public static class PublicApi {

        @GetMapping("/api/public/test/ping")
        Map<String, Object> ping() {
            return Map.of("pong", true, "at", Instant.parse("2026-11-27T06:00:00Z"));
        }

        @GetMapping("/api/public/test/notes")
        PageResponse<String> notes(PageRequestParams page) {
            return PageResponse.of(List.of("page=" + page.page(), "size=" + page.size()), page, 250);
        }

        @GetMapping("/api/public/test/missing")
        String missing() {
            throw new NotFoundException();
        }

        @GetMapping("/api/public/test/conflict")
        String conflict() {
            throw new ConflictException();
        }

        @GetMapping("/api/public/test/stale")
        String stale() {
            throw new ObjectOptimisticLockingFailureException("TestNote", 1L);
        }

        @GetMapping("/api/public/test/boom")
        String boom() {
            throw new IllegalStateException(INTERNAL_MARK);
        }

        @GetMapping("/api/public/test/business-rule")
        String businessRule() {
            throw InvalidInputException.of("endsAt", "kasl.error.bad-request");
        }

        /** 주소의 값을 읽다가 서버가 실패하는 변환(사이트가 더한 DB를 읽는 변환기 등). */
        public record BrokenLookup(String code) {

            public static BrokenLookup valueOf(String code) {
                if (code.equals("broken")) {
                    throw new IllegalStateException("값을 바꾸지 못했습니다");
                }
                return new BrokenLookup(code);
            }
        }

        @GetMapping("/api/public/test/lookup/{code}")
        String lookup(@PathVariable BrokenLookup code) {
            return code.code();
        }

        @GetMapping("/api/public/test/day")
        String day(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate on) {
            return on.toString();
        }

        @GetMapping("/api/public/test/number")
        Map<String, Integer> number(@RequestParam int count) {
            return Map.of("count", count);
        }

        @GetMapping("/api/public/test/limited")
        String limited(@RequestParam @Size(max = 5) String word) {
            return word;
        }

        @PostMapping("/api/public/test/forms")
        Form submit(@Valid @RequestBody Form form) {
            return form;
        }
    }

    /**
     * 관리자 API.
     */
    @RestController
    public static class AdminApi {

        @GetMapping("/api/admin/test/me")
        @AuthenticatedOnly
        Map<String, String> me() {
            return Map.of("name", "admin");
        }

        @PostMapping("/api/admin/test/items")
        @RequiresPermission(menu = "test", action = PermissionAction.CREATE)
        Map<String, String> create() {
            return Map.of("created", "true");
        }

        /** 예외 목록에 등록한, 로그인 없이 부르는 API. */
        @PostMapping("/api/admin/test/login")
        Map<String, String> login() {
            return Map.of("ok", "true");
        }
    }

    /**
     * 테스트용 폼.
     *
     * @param title
     *            제목(필수)
     * @param code
     *            코드(5자 이하)
     * @param nickname
     *            별명(2~10자)
     * @param tags
     *            태그(2개까지)
     * @param email
     *            이메일
     * @param slug
     *            주소 이름(소문자)
     * @param agreed
     *            약관 동의. 문구를 코드가 직접 정한 검증이다
     */
    public record Form(@NotBlank String title, @Size(max = 5) @Nullable String code,
            @Size(min = 2, max = 10) @Nullable String nickname, @Size(max = 2) @Nullable List<String> tags,
            @Email @Nullable String email, @Pattern(regexp = "[a-z]+") @Nullable String slug,
            @AssertTrue(message = "약관에 동의해 주세요.") @Nullable Boolean agreed) {
    }
}
