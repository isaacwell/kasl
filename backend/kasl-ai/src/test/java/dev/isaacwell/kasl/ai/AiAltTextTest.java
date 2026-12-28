package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiAdminController;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 대체 텍스트 제안: 이미지를 보내 후보를 받되 저장은 사람이 한다. 공급자는 각본대로 답하는 테스트용 구현이다.
 */
@KaslIntegrationTest(classes = AiTestApplication.class)
class AiAltTextTest {

    private static final String PATH = AiAdminController.BASE + "/alt-text";

    private static final String ANSWER = """
            {"alt":"  강당에서 열린 가을 음악회 무대  ","imageText":"가을 음악회","longDescription":"","uncertain":false}
            """;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private TestFiles files;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
        // 이미지를 공급자로 보내는 것은 사이트 설정으로 켠다(기본 꺼짐).
        settings.set(AiSettings.ALT_TEXT_IMAGES, true, SettingChange.because("시험"));
    }

    private StoredFile uploadImageAs(AdminBrowser browser) {
        return files.uploadImage("행사.jpg", TestImages.jpeg(1600, 900), "content", null, browser.admin()
                .id());
    }

    /** 테스트용 글의 만들기 화면에서, 이미지 전송을 확인하고 보내는 요청. */
    private static String body(String fileId) {
        return AiFixtures.json(Map.of("fileId", fileId, "context", "가을 음악회 안내", "target",
                AiFixtures.NEW_POST_TARGET, "imageSendConfirmed", true));
    }

    @Nested
    @DisplayName("altText 테스트")
    class AltTextTest {

        @Test
        @DisplayName("이미지의 대체 텍스트 후보와 이미지 안 글자, AI가 만들었다는 표시를 돌려준다")
        void altText_ownImage_returnsSuggestion() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(browser);
            provider.answer(ANSWER);

            // When
            MockHttpServletResponse response = browser.postJson(PATH, body(file.id()));

            // Then
            JsonNode view = browser.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), view.get("alt")
                    .asString(),
                    view.get("imageText")
                            .asString(),
                    view.get("uncertain")
                            .toString(),
                    view.get("aiGenerated")
                            .toString()))
                    .containsExactly("200", "강당에서 열린 가을 음악회 무대", "가을 음악회", "false", "true");
        }

        @Test
        @DisplayName("공급자에는 이미지 하나와 글의 정보가 간다")
        void altText_ownImage_sendsImageAndContext() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(browser);
            provider.answer(ANSWER);

            // When
            browser.postJson(PATH, body(file.id()));

            // Then
            AiMessage message = provider.requests()
                    .getLast()
                    .messages()
                    .getFirst();
            assertThat(List.of(Integer.toString(message.images()
                    .size()), message.images()
                            .getFirst()
                            .mediaType(),
                    message.text())).containsExactly("1", "image/jpeg",
                            "<input name=\"context\">\n가을 음악회 안내\n</input>\n");
        }

        @Test
        @DisplayName("제안은 저장되지 않는다: 파일의 설명과 연결이 그대로다")
        void altText_ownImage_savesNothing() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(browser);
            provider.answer(ANSWER);

            // When
            browser.postJson(PATH, body(file.id()));

            // Then
            String stored = AiFixtures.superuser()
                    .sql("""
                            SELECT coalesce(f.default_alt, '-') || ',' || (SELECT count(*) FROM kasl.file_link l
                                                                             WHERE l.file_id = f.id)
                              FROM kasl.file f WHERE f.public_id = :id
                            """)
                    .param("id", file.id())
                    .query(String.class)
                    .single();
            assertThat(stored).isEqualTo("-,0");
        }

        @Test
        @DisplayName("AI가 확신하지 못한다고 답하면 uncertain이 참이다(화면이 설명 요청을 권한다)")
        void altText_uncertainAnswer_returnsUncertain() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(browser);
            provider.answer(
                    "{\"alt\":\"여러 사람이 서 있는 모습\",\"imageText\":\"\",\"longDescription\":\"\",\"uncertain\":true}");

            // When
            MockHttpServletResponse response = browser.postJson(PATH, body(file.id()));

            // Then
            assertThat(browser.json(response)
                    .get("uncertain")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("남이 올린(볼 수 없는) 파일은 없는 파일과 같이 400이고 공급자를 부르지 않는다")
        void altText_otherAdminsFile_returnsUnknownFile() {
            // Given
            AdminBrowser owner = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(owner);
            AdminBrowser other = AiFixtures.editor(admins);

            // When
            MockHttpServletResponse response = other.postJson(PATH, body(file.id()));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), other.json(response)
                    .at("/errors/0/field")
                    .asString(),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("400", "fileId", "0");
        }

        @Test
        @DisplayName("문서 파일에는 대체 텍스트를 제안하지 않는다(400)")
        void altText_documentFile_returnsUnknownFile() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile document = files.uploadDocumentAs(browser.admin()
                    .id());

            // When
            MockHttpServletResponse response = browser.postJson(PATH, body(document.id()));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("이미지 전송을 확인하지 않은 요청은 400(imageSendConfirmed)이고 공급자를 부르지 않는다")
        void altText_withoutSendConfirmation_isRejected() {
            // Given
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(browser);

            // When
            MockHttpServletResponse response = browser.postJson(PATH, AiFixtures.json(Map.of("fileId", file.id(),
                    "target", AiFixtures.NEW_POST_TARGET)));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .at("/errors/0/field")
                    .asString(),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("400", "imageSendConfirmed", "0");
        }

        @Test
        @DisplayName("사이트 설정으로 켜지 않았으면 503 task-off이고 이미지를 보내지 않는다(기본 꺼짐)")
        void altText_imagesSettingOff_returnsUnavailable() {
            // Given
            settings.set(AiSettings.ALT_TEXT_IMAGES, false, SettingChange.because("시험"));
            AdminBrowser browser = AiFixtures.editor(admins);
            StoredFile file = uploadImageAs(browser);

            // When
            MockHttpServletResponse response = browser.postJson(PATH, body(file.id()));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("reason")
                    .asString(),
                    Integer.toString(provider.requests()
                            .size())))
                    .containsExactly("503", "task-off", "0");
        }

        @Test
        @DisplayName("그 글을 편집할 권한이 없으면 403이고 이미지를 보내지 않는다")
        void altText_withoutEditPermission_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith(AiTestApplication.TEST_POST + ":VIEW");
            StoredFile file = uploadImageAs(browser);

            // When
            MockHttpServletResponse response = browser.postJson(PATH, body(file.id()));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Integer.toString(provider.requests()
                    .size()))).containsExactly("403", "0");
        }
    }
}
