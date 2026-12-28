package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/** AI 작업과 도구에 적은 문구 키와 메뉴 키의 시작 검사. */
class AiDeclarationCheckTest {

    private static final Map<String, Set<PermissionAction>> MENUS = Map.of("notice", Set.of(PermissionAction.VIEW));

    private static StaticMessageSource createMessages() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("site.ai.label", KaslLocales.ADMIN_LOCALE, "이름");
        return messages;
    }

    private static AiTool createTool(String labelKey, AiTaskPermission permission) {
        return AiTools.read("notice_count", AiToolAudience.ADMIN, "설명", "{\"type\":\"object\"}", labelKey, permission,
                (context, arguments) -> "");
    }

    private static AiTask createTask(String labelKey, AiTaskPermission permission) {
        return AiTask.builder("notice-summary", "1", labelKey)
                .system("요약한다.")
                .inputs("text")
                .permission(permission)
                .build();
    }

    @Nested
    @DisplayName("requireDeclarations 테스트")
    class RequireDeclarationsTest {

        @Test
        @DisplayName("문구 키나 메뉴 키가 없으면 시작하지 않고 작업과 도구의 틀린 것을 한 번에 알린다")
        void requireDeclarations_unknownKeys_throwsWithAllProblems() {
            // Given
            List<AiTask> tasks = List.of(createTask("site.ai.lable", AiTaskPermission.of("notise",
                    PermissionAction.VIEW)));
            List<AiTool> tools = List.of(createTool("site.ai.lebel", AiTaskPermission.of("notice",
                    PermissionAction.DELETE)));

            // When, Then
            assertThatThrownBy(() -> KaslAiAutoConfiguration.requireDeclarations(tasks, tools, MENUS,
                    createMessages())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("AI 작업(AiTask) notice-summary의 표시 이름 'site.ai.lable'")
                    .hasMessageContaining("AI 작업(AiTask) notice-summary의 메뉴 키 'notise'")
                    .hasMessageContaining("AI 도구(AiTool) notice_count의 표시 이름 'site.ai.lebel'")
                    .hasMessageContaining("AI 도구(AiTool) notice_count의 메뉴 'notice'는 동작 DELETE");
        }

        @Test
        @DisplayName("문구와 메뉴가 있거나 메뉴를 적지 않은 권한이면 통과한다")
        void requireDeclarations_registeredKeys_passes() {
            // Given
            List<AiTask> tasks = List.of(createTask("site.ai.label", AiTaskPermission.editing()));
            List<AiTool> tools = List.of(createTool("site.ai.label", AiTaskPermission.of("notice",
                    PermissionAction.VIEW)));

            // When, Then
            assertThatCode(() -> KaslAiAutoConfiguration.requireDeclarations(tasks, tools, MENUS, createMessages()))
                    .doesNotThrowAnyException();
        }
    }
}
