package dev.isaacwell.kasl.security;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;

/**
 * 요청 경로를 읽는 한 곳.
 *
 * <p>
 * Spring MVC의 매핑과 Spring Security의 경로 매처는 요청 경로를 <b>세그먼트마다 퍼센트 인코딩을 풀고 경로 매개변수({@code ;x=y})를 뗀 값</b>으로 맞춘다. 그래서
 * {@code /%61pi/admin/…}은 {@code /api/admin/**}에 걸린다. 필터나 처리기가 {@code request.getRequestURI()}(풀기 전의 글자)에
 * {@code startsWith("/api/admin")}을 하면 같은 요청을 "관리자 영역이 아니다"로 보게 되어, IP 접근 제어 같은 검사를 건너뛴 요청이 컨트롤러에 닿는다. 영역을 가르는 모든 코드는
 * {@link #of(HttpServletRequest)}로 MVC·Security와 같은 값을 본다. {@code HttpServletRequest}의 경로 메소드를 직접 부르는 것은 아키텍처 규칙이 막는다.
 */
public final class RequestPaths {

    /** API 영역. */
    public static final String API = "/api";

    /** 관리자 API 영역. */
    public static final String ADMIN_API = "/api/admin";

    /** 공개 API 영역. */
    public static final String PUBLIC_API = "/api/public";

    /** 회원 API 영역. */
    public static final String MEMBER_API = "/api/member";

    /** 외부 서버가 호출하는 API 영역. */
    public static final String INBOUND_API = "/api/inbound";

    private static final String ATTRIBUTE = RequestPaths.class.getName() + ".resolved";

    private RequestPaths() {
    }

    /**
     * 컨텍스트 경로를 뺀 요청 경로를 MVC·Security가 맞추는 모양(세그먼트마다 인코딩을 풀고 경로 매개변수를 뗀 값)으로 돌려준다. 영역을 가르는 판단은 이 값으로만 한다.
     *
     * @return {@code /}로 시작하는 경로. 빈 경로는 {@code /}
     */
    public static String of(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (request.getAttribute(ATTRIBUTE) instanceof Resolved resolved && resolved.uri()
                .equals(uri)) {
            return resolved.path();
        }
        String path = decode(uri, request.getContextPath());
        request.setAttribute(ATTRIBUTE, new Resolved(uri, path));
        return path;
    }

    /**
     * 컨텍스트 경로를 뺀 <b>풀기 전</b>의 요청 경로. 경로 전체를 글자 그대로 비교하고 인코딩은 스스로 푸는 처리기(화면 라우트, 저장 경로)만 쓴다. 영역을 가르는 데 쓰지 않는다: 그 판단은
     * {@link #of(HttpServletRequest)}로 한다.
     */
    public static String raw(HttpServletRequest request) {
        return stripContext(request.getRequestURI(), request.getContextPath());
    }

    /**
     * 요청 URI 글자(쿼리 없음)를 {@link #of(HttpServletRequest)}와 같은 모양으로 푼다. 오류 처리로 넘겨받은 원래 주소처럼 요청 객체가 아닌 값에 쓴다.
     *
     * @param uri
     *            풀기 전의 요청 URI
     * @param contextPath
     *            컨텍스트 경로. 없으면 빈 글자
     */
    public static String decode(String uri, @Nullable String contextPath) {
        String within = stripContext(uri, contextPath);
        PathContainer container;
        try {
            container = RequestPath.parse(within, null)
                    .pathWithinApplication();
        } catch (IllegalArgumentException e) {
            // 풀 수 없는 인코딩: MVC도 이 요청을 어느 매핑에도 맞추지 못한다. 글자 그대로 둔다.
            return within.isEmpty() ? "/" : within;
        }
        StringBuilder path = new StringBuilder(within.length());
        for (PathContainer.Element element : container.elements()) {
            if (element instanceof PathContainer.PathSegment segment) {
                path.append(segment.valueToMatch());
            } else {
                path.append('/');
            }
        }
        return path.isEmpty() ? "/" : path.toString();
    }

    /**
     * 경로가 그 영역에 드는지({@code /api/admin} 자체와 그 아래).
     */
    public static boolean isUnder(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    /**
     * 요청이 그 영역에 드는지. {@link #of(HttpServletRequest)}의 값으로 본다.
     */
    public static boolean isUnder(HttpServletRequest request, String prefix) {
        return isUnder(of(request), prefix);
    }

    /**
     * 풀기 전의 경로에 <b>인코딩할 까닭이 없는 글자</b>(영문, 숫자, {@code - . _ ~})가 퍼센트 인코딩돼 있는지. 정상 클라이언트는 이런 경로를 보내지 않는다(RFC 3986 2.3).
     * 한글 같은 글자의 인코딩은 여기에 걸리지 않는다. API 영역은 이런 요청을 400으로 거부한다(깊이 있는 방어).
     */
    public static boolean hasEncodedPlainCharacter(HttpServletRequest request) {
        String raw = request.getRequestURI();
        for (int index = raw.indexOf('%'); index >= 0; index = raw.indexOf('%', index + 1)) {
            if (index + 2 >= raw.length()) {
                return false;
            }
            int high = Character.digit(raw.charAt(index + 1), 16);
            int low = Character.digit(raw.charAt(index + 2), 16);
            if (high < 0 || low < 0) {
                continue;
            }
            int value = high * 16 + low;
            boolean plain = (value >= 'a' && value <= 'z') || (value >= 'A' && value <= 'Z')
                    || (value >= '0' && value <= '9') || value == '-' || value == '.' || value == '_' || value == '~';
            if (plain) {
                return true;
            }
        }
        return false;
    }

    private static String stripContext(String uri, @Nullable String contextPath) {
        if (contextPath == null || contextPath.isEmpty() || !uri.startsWith(contextPath)) {
            return uri;
        }
        return uri.substring(contextPath.length());
    }

    private record Resolved(String uri, String path) {
    }
}
