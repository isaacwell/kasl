package org.example.demo.exampleordered;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.OrderedContractTest;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 견본 정렬 항목의 API 테스트. 표준 동작(순서, 동시 수정, 감사 기록, 휴지통, 권한)은 계약 테스트가 검사한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ExampleOrderedApiTest extends OrderedContractTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestFiles testFiles;

    @Override
    protected String contentType() {
        return ExampleOrderedFeature.TYPE;
    }

    @Override
    protected String adminPath() {
        return ExampleOrderedAdminController.BASE;
    }

    @Override
    protected String pagePath() {
        return ExampleOrderedPublicPages.PATH;
    }

    @Override
    protected String publicPath() {
        return ExampleOrderedPublicController.BASE;
    }

    @Override
    protected Map<String, Object> request(String name) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("name", name);
        request.put("description", name + " 설명");
        return request;
    }

    @Override
    protected AuditActionType createAction() {
        return ExampleOrderedAction.CREATE;
    }

    @Test
    @DisplayName("다른 관리자가 이미지 설명만 고친 항목을 그 전에 읽은 버전으로 저장하면 409다")
    void update_imageAltChangedByOther_isConflict() {
        // Given
        AdminBrowser editor = admins.loginWith(ExampleOrderedFeature.TYPE + ":VIEW",
                ExampleOrderedFeature.TYPE + ":CREATE", ExampleOrderedFeature.TYPE + ":UPDATE");
        StoredFile file = testFiles.uploadImage("인물.jpg", TestImages.jpeg(1200, 800), "content", null, editor.admin()
                .id());
        Map<String, Object> request = request("처음 이름");
        request.put("image", Map.of("fileId", file.id(), "altState", "DESCRIBED", "alt", "정문 앞"));
        JsonNode created = editor
                .json(editor.postJson(ExampleOrderedAdminController.BASE, JSON.writeValueAsString(request)));
        String path = ExampleOrderedAdminController.BASE + "/" + created.get("id")
                .asLong();
        request.put("version", created.get("version")
                .asLong());
        Map<String, Object> changed = new LinkedHashMap<>(request);
        changed.put("image", Map.of("fileId", file.id(), "altState", "DESCRIBED", "alt", "정문 앞에 선 모습"));
        int first = editor.putJson(path, JSON.writeValueAsString(changed))
                .getStatus();
        request.put("name", "늦게 고친 이름");

        // When
        int second = editor.putJson(path, JSON.writeValueAsString(request))
                .getStatus();

        // Then
        assertThat(List.of(first, second)).containsExactly(200, 409);
    }
}
