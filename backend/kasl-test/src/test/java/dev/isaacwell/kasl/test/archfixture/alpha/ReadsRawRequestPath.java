package dev.isaacwell.kasl.test.archfixture.alpha;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 규칙 위반 견본: 요청 경로를 풀기 전의 글자로 읽어 영역을 가른다.
 */
public class ReadsRawRequestPath {

    /** 인코딩한 경로({@code /%61pi/admin})를 놓친다. */
    public boolean isAdminApi(HttpServletRequest request) {
        return request.getRequestURI()
                .startsWith("/api/admin");
    }
}
