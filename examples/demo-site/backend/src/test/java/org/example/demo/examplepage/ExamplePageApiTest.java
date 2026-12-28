package org.example.demo.examplepage;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.test.ContentSample;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.SinglePageContractTest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.example.demo.DemoApplication;

/**
 * 견본 페이지의 API 테스트. 표준 동작(저장 즉시 공개, 동시 수정, 감사 기록, 언어판, 권한)은 계약 테스트가 검사한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ExamplePageApiTest extends SinglePageContractTest {

    @Override
    protected String contentType() {
        return ExamplePageFeature.TYPE;
    }

    @Override
    protected String adminPath() {
        return ExamplePageAdminController.BASE;
    }

    @Override
    protected String pagePath() {
        return ExamplePagePublicPages.PATH;
    }

    @Override
    protected String publicPath() {
        return ExamplePagePublicController.BASE;
    }

    @Override
    protected Map<String, Object> request(ContentSample sample) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", sample.title());
        request.put("body", sample.body());
        request.put("locale", sample.locale());
        return request;
    }

    @Override
    protected AuditActionType updateAction() {
        return ExamplePageAction.UPDATE;
    }
}
