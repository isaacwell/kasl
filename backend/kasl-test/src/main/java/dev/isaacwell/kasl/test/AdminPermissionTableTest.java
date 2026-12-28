package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.security.AdminApiDeclarations;
import dev.isaacwell.kasl.security.AdminApiDeclarations.Declaration;
import dev.isaacwell.kasl.security.AdminApiDeclarations.Kind;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 관리자 API의 권한 표 자동 검사 ({@code docs/recipes/README.md} "테스트").
 *
 * <p>
 * 앱에 등록된 {@code /api/admin/**} 엔드포인트를 모두 찾아, 로그인 없이 부르면 401이고 권한이 없는 계정으로 부르면 403인지 확인한다. 새 API를 추가하면 자동으로 검사 대상에 들어간다.
 * 사이트는 상속만 하면 된다.
 *
 * <pre>
 * &#64;KaslIntegrationTest
 * class PermissionTableTest extends AdminPermissionTableTest {
 * }
 * </pre>
 *
 * <p>
 * 요청은 실제 필터 체인을 거친다. 거부는 핸들러가 실행되기 전에 일어나므로 본문 없이 보내도 되고 데이터가 바뀌지 않는다. 경로 변수는 {@code 1}로 채운다. 다른 값이 필요하면
 * {@link #pathVariables()}를, 검사에서 뺄 엔드포인트가 있으면 {@link #excludedEndpoints()}를 고친다.
 */
public abstract class AdminPermissionTableTest {

    private static final String ADMIN_API = "/api/admin";

    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^}:*]+)(?::[^}]*)?\\}");

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AdminTestClient admins;

    /**
     * 경로 변수에 넣을 값(변수 이름 → 값). 없는 변수는 {@code 1}로 채운다.
     */
    protected Map<String, String> pathVariables() {
        return Map.of();
    }

    /**
     * 검사에서 뺄 엔드포인트({@code "POST /api/admin/things/{id}"}처럼 메소드와 경로 패턴). 빼는 이유를 테스트에 적어 둔다.
     */
    protected Set<String> excludedEndpoints() {
        return Set.of();
    }

    @Test
    @DisplayName("모든 관리자 API는 로그인 없이 부르면 401이다")
    void adminApis_withoutLogin_returnUnauthorized() {
        // Given
        AdminBrowser anonymous = admins.newBrowser();
        List<String> wrong = new ArrayList<>();

        // When
        for (Endpoint endpoint : findEndpoints()) {
            MockHttpServletResponse response = anonymous.perform(endpoint.request());
            if (response.getStatus() != 401) {
                wrong.add(endpoint.describe() + " → " + response.getStatus());
            }
        }

        // Then
        assertThat(wrong).as("로그인 없이 불렀는데 401이 아닌 관리자 API")
                .isEmpty();
    }

    @Test
    @DisplayName("메뉴 권한이나 최고관리자 권한이 필요한 관리자 API는 아무 권한 없는 계정으로 부르면 403이다")
    void adminApis_withoutPermission_returnForbidden() {
        // Given
        AdminBrowser powerless = admins.loginWith();
        List<String> wrong = new ArrayList<>();

        // When
        for (Endpoint endpoint : findEndpoints()) {
            if (endpoint.declaration()
                    .kind() == Kind.AUTHENTICATED) {
                continue;
            }
            MockHttpServletResponse response = powerless.perform(endpoint.request());
            if (response.getStatus() != 403) {
                wrong.add(endpoint.describe() + " → " + response.getStatus());
            }
        }

        // Then
        assertThat(wrong).as("권한 없는 계정으로 불렀는데 403이 아닌 관리자 API")
                .isEmpty();
    }

    /** 권한 선언이 있는 관리자 API 전부. 로그인 없이 부르는 예외 목록의 API는 뺀다. */
    private List<Endpoint> findEndpoints() {
        PublicEndpointRegistry registry = applicationContext.getBean(PublicEndpointRegistry.class);
        Set<String> excluded = excludedEndpoints();
        List<Endpoint> endpoints = new ArrayList<>();
        for (RequestMappingHandlerMapping mapping : applicationContext
                .getBeansOfType(RequestMappingHandlerMapping.class)
                .values()) {
            for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mapping.getHandlerMethods()
                    .entrySet()) {
                Optional<Declaration> declaration = AdminApiDeclarations.resolve(entry.getValue());
                if (declaration.isEmpty()) {
                    continue;
                }
                Set<RequestMethod> methods = entry.getKey()
                        .getMethodsCondition()
                        .getMethods();
                for (String pattern : entry.getKey()
                        .getPatternValues()) {
                    if (!pattern.equals(ADMIN_API) && !pattern.startsWith(ADMIN_API + "/")) {
                        continue;
                    }
                    for (RequestMethod method : methods.isEmpty() ? Set.of(RequestMethod.GET) : methods) {
                        HttpMethod httpMethod = method.asHttpMethod();
                        if (isPublic(registry, httpMethod, pattern)
                                || excluded.contains(httpMethod.name() + " " + pattern)) {
                            continue;
                        }
                        endpoints.add(new Endpoint(httpMethod, pattern, fill(pattern), consumes(entry.getKey()),
                                declaration.get()));
                    }
                }
            }
        }
        if (endpoints.isEmpty()) {
            // 코어의 인증 API만으로도 비어 있을 수 없다. 비었다면 검사가 아무것도 보지 않고 통과하는 것이다.
            throw new IllegalStateException("검사할 관리자 API를 하나도 찾지 못했습니다");
        }
        endpoints.sort(Comparator.comparing(Endpoint::pattern)
                .thenComparing(endpoint -> endpoint.method()
                        .name()));
        return endpoints;
    }

    private static boolean isPublic(PublicEndpointRegistry registry, HttpMethod method, String pattern) {
        for (PublicEndpoint endpoint : registry.endpoints()) {
            if (endpoint.method()
                    .equals(method)
                    && endpoint.pattern()
                            .equals(pattern)) {
                return true;
            }
        }
        return false;
    }

    private String fill(String pattern) {
        Map<String, String> values = pathVariables();
        Matcher matcher = PATH_VARIABLE.matcher(pattern);
        StringBuilder path = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1)
                    .replace("*", "");
            matcher.appendReplacement(path, Matcher.quoteReplacement(values.getOrDefault(name, "1")));
        }
        matcher.appendTail(path);
        return path.toString()
                .replace("**", "x")
                .replace("*", "x");
    }

    /**
     * 받는 형식을 정한 API(멀티파트 등)는 그 형식으로 부른다. 형식이 맞지 않으면 처리기를 찾기 전에 415가 나서 권한 검사까지 가지 못한다.
     */
    private static @Nullable MediaType consumes(RequestMappingInfo info) {
        Set<MediaType> types = info.getConsumesCondition()
                .getConsumableMediaTypes();
        return types.isEmpty()
                ? null
                : types.iterator()
                        .next();
    }

    private record Endpoint(HttpMethod method, String pattern, String path, @Nullable MediaType consumes,
            Declaration declaration) {

        MockHttpServletRequestBuilder request() {
            MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path);
            return consumes == null ? request : request.contentType(consumes);
        }

        String describe() {
            return method.name() + " " + pattern;
        }
    }
}
