package org.example.demo.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실행 jar에 들어가는 서버의 오픈소스 고지. 데모는 AI 공급자를 뺀 모든 모듈을 쓰므로 사이트가 배포하는 구성 요소가 거의 다 있다.
 */
class ThirdPartyNoticesTest {

    /** 코드 없이 버전 목록만 있는 POM(BOM)이다. 배포물에 들어가는 파일이 없어 실을 고지도 없다. */
    private static final List<String> WITHOUT_FILES = List.of("dev.isaacwell.kasl:kasl-bom",
            "org.hibernate.orm:hibernate-platform", "org.springframework.boot:spring-boot-dependencies",
            "tools.jackson:jackson-bom");

    @Test
    @DisplayName("배포하는 모든 구성 요소에 라이선스 원문이 있다. 없으면 플러그인의 kasl/license-texts/index.tsv에 그 버전의 원문을 더한다")
    void notices_everyShippedComponent_hasLicenseText() throws IOException {
        // Given
        JsonNode notices;
        try (InputStream input = Objects.requireNonNull(getClass().getResourceAsStream(
                "/META-INF/kasl/third-party-notices.json"))) {
            notices = JsonMapper.shared()
                    .readTree(input);
        }

        // When
        List<String> missing = new ArrayList<>();
        for (JsonNode component : notices.get("components")) {
            if (component.get("texts")
                    .isEmpty()) {
                missing.add(component.get("name")
                        .asString());
            }
        }

        // Then
        assertThat(missing).containsExactlyInAnyOrderElementsOf(WITHOUT_FILES);
    }
}
