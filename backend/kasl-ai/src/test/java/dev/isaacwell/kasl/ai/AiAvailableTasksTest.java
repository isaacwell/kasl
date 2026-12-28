package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiFeature;
import dev.isaacwell.kasl.ai.internal.BuiltinTasks;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 사이트 언어에 따라 쓸 수 있는 작업: 언어가 하나뿐인 사이트에는 번역 초안 작업이 없다(번역 용어집 메뉴도 함께 사라진다).
 */
class AiAvailableTasksTest {

    @Nested
    @DisplayName("availableTasks 테스트")
    class AvailableTasksTest {

        @Test
        @DisplayName("사이트 언어가 한국어 하나뿐이면 번역 초안 작업을 뺀다")
        void availableTasks_singleLocale_dropsTranslate() {
            // Given
            KaslLocales locales = new KaslLocales("ko", List.of("ko"));

            // When
            List<AiTask> tasks = KaslAiAutoConfiguration.availableTasks(BuiltinTasks.all(), locales);

            // Then
            assertThat(tasks).extracting(AiTask::key)
                    .doesNotContain(AiFeature.TASK_TRANSLATE)
                    .hasSize(BuiltinTasks.all()
                            .size() - 1);
        }

        @Test
        @DisplayName("사이트 언어가 둘 이상이면 번역 초안 작업이 남는다")
        void availableTasks_twoLocales_keepsTranslate() {
            // Given
            KaslLocales locales = new KaslLocales("ko", List.of("ko", "en"));

            // When
            List<AiTask> tasks = KaslAiAutoConfiguration.availableTasks(BuiltinTasks.all(), locales);

            // Then
            assertThat(tasks).extracting(AiTask::key)
                    .contains(AiFeature.TASK_TRANSLATE);
        }
    }
}
