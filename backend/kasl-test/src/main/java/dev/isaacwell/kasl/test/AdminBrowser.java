package dev.isaacwell.kasl.test;

import jakarta.servlet.http.Cookie;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 테스트 속의 브라우저 하나: 쿠키(세션, CSRF 토큰)를 이어 가며 {@code MockMvc}로 요청을 보낸다.
 *
 * <p>
 * {@code MockMvc}는 쿠키를 자동으로 잇지 않으므로 응답의 {@code Set-Cookie}를 모아 다음 요청에 싣는다. 쓰기 요청에는 화면이 하듯 CSRF 토큰 쿠키의 값을
 * {@code X-XSRF-TOKEN} 헤더로 보낸다(토큰이 없으면 먼저 {@code GET /api/public/csrf-token}을 부른다). 인증을 우회하지 않는다: 로그인도 실제 API를 실제 패스키
 * 응답으로 부른다.
 *
 * <pre>
 * AdminBrowser browser = admins.loginWith("notice:VIEW", "notice:UPDATE");
 * MockHttpServletResponse response = browser.putJson("/api/admin/notices/1", "{\"title\":\"새 제목\"}");
 * </pre>
 */
public final class AdminBrowser {

    private static final String CSRF_TOKEN_PATH = "/api/public/csrf-token";

    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private static final String CSRF_COOKIE_SUFFIX = "XSRF-TOKEN";

    private static final String SESSION_COOKIE_SUFFIX = "KASL-SESSION";

    private static final String MEMBER_COOKIE_SUFFIX = "KASL-MEMBER";

    /** 회원 모듈의 로그인 유지 쿠키(값이 곧 토큰이다). */
    private static final String MEMBER_KEEP_COOKIE_SUFFIX = "KASL-MEMBER-KEEP";

    private final MockMvc mockMvc;

    private final JsonMapper json = JsonMapper.builder()
            .build();

    private static final String PREVIEW_COOKIE_SUFFIX = "KASL-PREVIEW";

    private final Map<String, Cookie> cookies = new LinkedHashMap<>();

    private String remoteAddress = "127.0.0.1";

    private @Nullable TestAdmin admin;

    AdminBrowser(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    /**
     * 이 브라우저로 로그인한 계정. 로그인하지 않았으면 예외다.
     */
    public TestAdmin admin() {
        if (admin == null) {
            throw new IllegalStateException("로그인하지 않은 브라우저입니다");
        }
        return admin;
    }

    /**
     * 요청의 원격 주소를 정한다(IP별 횟수 제한과 감사 기록의 IP 테스트).
     */
    public AdminBrowser remoteAddress(String address) {
        this.remoteAddress = address;
        return this;
    }

    /**
     * 세션 쿠키의 값. 없으면 {@code null}.
     */
    public @Nullable String sessionCookie() {
        return cookieValue(SESSION_COOKIE_SUFFIX);
    }

    /**
     * CSRF 토큰 쿠키의 값. 없으면 {@code null}.
     */
    public @Nullable String csrfToken() {
        return cookieValue(CSRF_COOKIE_SUFFIX);
    }

    /**
     * 쿠키를 모두 버린다(브라우저를 닫았다 다시 연 것과 같다).
     */
    public void clearCookies() {
        cookies.clear();
    }

    /**
     * 이름이 정확히 같은 쿠키의 값. 없으면 {@code null}.
     */
    public @Nullable String cookie(String name) {
        Cookie cookie = cookies.get(name);
        return cookie == null ? null : cookie.getValue();
    }

    /**
     * 쿠키 하나를 넣는다(다른 브라우저에서 복사한 쿠키, 브라우저를 닫아도 남는 쿠키를 흉내 낸다).
     */
    public void setCookie(String name, String value) {
        LogLeakMarkers.register(value);
        cookies.put(name, new Cookie(name, value));
    }

    /**
     * 쿠키 하나를 버린다(브라우저를 닫으면 사라지는 세션 쿠키를 흉내 낸다).
     */
    public void removeCookie(String name) {
        cookies.remove(name);
    }

    /**
     * 요청을 보낸다. 쿠키를 싣고, 조회가 아닌 요청에는 CSRF 토큰 헤더를 붙인다. 멀티파트 요청({@code MockMvcRequestBuilders.multipart(…)})도 받는다.
     */
    public MockHttpServletResponse perform(AbstractMockHttpServletRequestBuilder<?> request) {
        return send(request, true);
    }

    /**
     * CSRF 토큰 헤더 없이 요청을 보낸다(CSRF 검사 테스트).
     */
    public MockHttpServletResponse performWithoutCsrf(AbstractMockHttpServletRequestBuilder<?> request) {
        return send(request, false);
    }

    /** GET 요청을 보낸다. */
    public MockHttpServletResponse get(String path) {
        return send(MockMvcRequestBuilders.get(path), false);
    }

    /** 본문 없는 POST 요청을 보낸다. */
    public MockHttpServletResponse post(String path) {
        return perform(MockMvcRequestBuilders.post(path));
    }

    /** JSON 본문의 POST 요청을 보낸다. */
    public MockHttpServletResponse postJson(String path, String body) {
        return perform(withJson(MockMvcRequestBuilders.post(path), body));
    }

    /** JSON 본문의 PUT 요청을 보낸다. */
    public MockHttpServletResponse putJson(String path, String body) {
        return perform(withJson(MockMvcRequestBuilders.put(path), body));
    }

    /** JSON 본문의 PATCH 요청을 보낸다. */
    public MockHttpServletResponse patchJson(String path, String body) {
        return perform(withJson(MockMvcRequestBuilders.patch(path), body));
    }

    /** DELETE 요청을 보낸다. */
    public MockHttpServletResponse delete(String path) {
        return perform(MockMvcRequestBuilders.delete(path));
    }

    /** JSON 본문의 DELETE 요청을 보낸다(이유를 받는 영구 삭제 등). */
    public MockHttpServletResponse deleteJson(String path, String body) {
        return perform(withJson(MockMvcRequestBuilders.delete(path), body));
    }

    /**
     * 응답 본문을 JSON으로 읽는다.
     */
    public JsonNode json(MockHttpServletResponse response) {
        return json.readTree(body(response));
    }

    /**
     * 초대·재설정 링크의 토큰으로 패스키를 등록한다(링크로 설정).
     *
     * @return 등록 응답의 상태 코드(성공하면 200). 옵션 단계에서 거부되면 그 상태 코드
     */
    public int setUp(String token, TestAuthenticator authenticator, String passkeyName) {
        return setUpResponse(token, authenticator, passkeyName).getStatus();
    }

    /**
     * 초대·재설정 링크의 토큰으로 패스키를 등록하고 응답을 돌려준다. 성공한 응답(200)의 본문에 복구 코드({@code recoveryCodes})가 한 번만 실린다.
     *
     * @return 등록 응답. 옵션 단계에서 거부되면 그 응답
     */
    public MockHttpServletResponse setUpResponse(String token, TestAuthenticator authenticator, String passkeyName) {
        MockHttpServletResponse options = postJson("/api/admin/setup/options", json.writeValueAsString(Map.of("token",
                token)));
        if (options.getStatus() != 200) {
            return options;
        }
        String credential = authenticator.create(publicKey(options));
        MockHttpServletResponse response = postJson("/api/admin/setup/register", "{\"token\":"
                + json.writeValueAsString(token) + ",\"name\":" + json.writeValueAsString(passkeyName)
                + ",\"credential\":" + credential + "}");
        // 토큰과 한 번만 보이는 복구 코드는 로그에 나오면 안 된다(로그 전체 누출 검사).
        LogLeakMarkers.register(token);
        if (response.getStatus() == 200) {
            for (JsonNode code : json(response).path("recoveryCodes")) {
                LogLeakMarkers.register(code.asString());
            }
        }
        return response;
    }

    /**
     * 패스키로 로그인한다: 로그인 옵션을 받고, 인증기의 가장 최근 패스키로 서명해 보낸다.
     *
     * @return 로그인 완료 응답. 성공하면 200이고 이 브라우저의 세션 쿠키와 CSRF 토큰이 새 값으로 바뀐다
     */
    public MockHttpServletResponse login(TestAuthenticator authenticator) {
        MockHttpServletResponse options = post("/api/admin/auth/login/options");
        if (options.getStatus() != 200) {
            return options;
        }
        return postJson("/api/admin/auth/login/verify",
                "{\"credential\":" + authenticator.get(publicKey(options)) + "}");
    }

    /**
     * 계정의 인증기로 로그인하고, 성공하면 그 계정을 이 브라우저의 계정으로 기억한다.
     */
    public MockHttpServletResponse login(TestAdmin account) {
        MockHttpServletResponse response = login(account.authenticator());
        if (response.getStatus() == 200) {
            this.admin = account;
        }
        return response;
    }

    /**
     * 로그인한 계정의 패스키로 재인증한다. 그 뒤 5분 동안 {@code @RequiresReauth} API를 부를 수 있다.
     *
     * @throws IllegalStateException
     *             재인증이 거부됐을 때
     */
    public AdminBrowser reauthenticate() {
        MockHttpServletResponse response = reauthenticate(admin().authenticator());
        if (response.getStatus() != 200) {
            throw new IllegalStateException("재인증이 거부됐습니다: " + response.getStatus());
        }
        return this;
    }

    /**
     * 주어진 인증기로 재인증을 시도한다(다른 계정의 패스키로 하는 테스트에 쓴다).
     *
     * @return 재인증 완료 응답
     */
    public MockHttpServletResponse reauthenticate(TestAuthenticator authenticator) {
        MockHttpServletResponse options = post("/api/admin/auth/reauth/options");
        if (options.getStatus() != 200) {
            return options;
        }
        return postJson("/api/admin/auth/reauth/verify",
                "{\"credential\":" + authenticator.get(publicKey(options)) + "}");
    }

    /**
     * 옵션 응답에서 {@code publicKey} 부분의 JSON을 꺼낸다. {@link TestAuthenticator}에 그대로 넘긴다.
     */
    public String publicKey(MockHttpServletResponse optionsResponse) {
        return json(optionsResponse).get("publicKey")
                .toString();
    }

    private MockHttpServletResponse send(AbstractMockHttpServletRequestBuilder<?> request, boolean withCsrf) {
        if (withCsrf && csrfToken() == null) {
            execute(MockMvcRequestBuilders.get(CSRF_TOKEN_PATH));
        }
        String token = csrfToken();
        if (withCsrf && token != null) {
            request.header(CSRF_HEADER, token);
        }
        return execute(request);
    }

    private MockHttpServletResponse execute(AbstractMockHttpServletRequestBuilder<?> request) {
        if (!cookies.isEmpty()) {
            request.cookie(cookies.values()
                    .toArray(Cookie[]::new));
        }
        String address = remoteAddress;
        request.with(servletRequest -> {
            servletRequest.setRemoteAddr(address);
            return servletRequest;
        });
        MockHttpServletResponse response;
        try {
            response = mockMvc.perform(request)
                    .andReturn()
                    .getResponse();
        } catch (Exception e) {
            throw new IllegalStateException("요청을 보내지 못했습니다", e);
        }
        for (Cookie cookie : response.getCookies()) {
            if (cookie.getMaxAge() == 0 || cookie.getValue() == null || cookie.getValue()
                    .isEmpty()) {
                cookies.remove(cookie.getName());
            } else {
                cookies.put(cookie.getName(), new Cookie(cookie.getName(), cookie.getValue()));
                if (cookie.getName()
                        .endsWith(SESSION_COOKIE_SUFFIX)) {
                    registerSessionId(cookie.getValue());
                } else if (cookie.getName()
                        .endsWith(PREVIEW_COOKIE_SUFFIX)) {
                    // 점검 중 확인 쿠키(서명한 값)도 로그에 나오면 안 된다.
                    LogLeakMarkers.register(cookie.getValue());
                } else if (cookie.getName()
                        .endsWith(MEMBER_COOKIE_SUFFIX)
                        || cookie.getName()
                                .endsWith(MEMBER_KEEP_COOKIE_SUFFIX)) {
                    // 회원 모듈의 세션 쿠키(값이 곧 세션 토큰이다)도 로그에 나오면 안 된다.
                    LogLeakMarkers.register(cookie.getValue());
                }
            }
        }
        return response;
    }

    /** 세션 쿠키의 값과 그 안의 세션 id(쿠키에는 Base64로 실린다)는 로그에 나오면 안 된다(로그 전체 누출 검사). */
    private static void registerSessionId(String cookieValue) {
        LogLeakMarkers.register(cookieValue);
        try {
            LogLeakMarkers.register(new String(Base64.getDecoder()
                    .decode(cookieValue), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            // Base64가 아닌 값이면 쿠키 값만 본다.
            return;
        }
    }

    private @Nullable String cookieValue(String nameSuffix) {
        for (Cookie cookie : cookies.values()) {
            if (cookie.getName()
                    .endsWith(nameSuffix)) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static String body(MockHttpServletResponse response) {
        try {
            return response.getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("응답 본문을 읽을 수 없습니다", e);
        }
    }
}
