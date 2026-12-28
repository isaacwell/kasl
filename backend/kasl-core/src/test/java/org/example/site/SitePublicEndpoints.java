package org.example.site;

import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import java.util.List;
import org.springframework.http.HttpMethod;

/**
 * 사이트 코드가 경로 규칙의 예외를 등록하려는 경우를 흉내 낸다. 코어 패키지 밖에 있으므로 등록이 거부돼야 한다.
 */
public class SitePublicEndpoints implements PublicEndpointProvider {

    @Override
    public List<PublicEndpoint> publicEndpoints() {
        return List.of(new PublicEndpoint(HttpMethod.POST, "/api/public/site/open", false, null));
    }
}
