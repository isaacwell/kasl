package org.example.demo;

import dev.isaacwell.kasl.test.SiteOpenApiExportTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;

/** API 명세를 판매하는 사이트로 실행한 앱에서 내보낸다. 상점 견본의 API는 그때만 등록되고, 나머지 API는 두 구성에서 같다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active=selling")
class SellingOpenApiExportTest extends SiteOpenApiExportTest {
}
