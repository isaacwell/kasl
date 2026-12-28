package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiAssistance;
import dev.isaacwell.kasl.ai.internal.DefaultAiAssistance;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 글마다 AI 도움 여부의 기록.
 */
@KaslIntegrationTest(classes = AiTestApplication.class)
class AiAssistanceTest {

    private static final Owner POST = Owner.of("notice", 7);

    @Autowired
    private AiAssistance assistance;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
    }

    @Nested
    @DisplayName("mark 테스트")
    class MarkTest {

        @Test
        @DisplayName("기록하지 않은 글은 AI 도움 없음이다")
        void find_unmarkedOwner_returnsEmpty() {
            // Given, When
            Optional<AiAssistKind> kind = assistance.find(POST);

            // Then
            assertThat(kind).isEmpty();
        }

        @Test
        @DisplayName("작성 보조를 쓴 글로 기록하면 그 값이 읽힌다")
        void mark_writing_isFound() {
            // Given
            assistance.mark(POST, AiAssistKind.WRITING);

            // When
            Optional<AiAssistKind> kind = assistance.find(POST);

            // Then
            assertThat(kind).contains(AiAssistKind.WRITING);
        }

        @Test
        @DisplayName("AI 번역으로 기록된 글은 작성 보조로 낮아지지 않는다(공개 표시가 사라지지 않는다)")
        void mark_writingAfterTranslation_keepsTranslation() {
            // Given
            assistance.mark(POST, AiAssistKind.TRANSLATION);

            // When
            assistance.mark(POST, AiAssistKind.WRITING);

            // Then
            assertThat(assistance.find(POST)).contains(AiAssistKind.TRANSLATION);
        }

        @Test
        @DisplayName("작성 보조로 기록된 글을 AI 번역으로 올릴 수 있다")
        void mark_translationAfterWriting_becomesTranslation() {
            // Given
            assistance.mark(POST, AiAssistKind.WRITING);

            // When
            assistance.mark(POST, AiAssistKind.TRANSLATION);

            // Then
            assertThat(assistance.find(POST)).contains(AiAssistKind.TRANSLATION);
        }
    }

    @Nested
    @DisplayName("clear 테스트")
    class ClearTest {

        @Test
        @DisplayName("기록을 지우면 AI 도움 없음으로 돌아간다")
        void clear_markedOwner_removesRecord() {
            // Given
            assistance.mark(POST, AiAssistKind.TRANSLATION);

            // When
            assistance.clear(POST);

            // Then
            assertThat(assistance.find(POST)).isEmpty();
        }
    }

    @Nested
    @DisplayName("publicLabel 테스트")
    class PublicLabelTest {

        private static final Owner TRANSLATED = Owner.of("notice", 8);

        @Test
        @DisplayName("기본 설정에서는 AI 번역 글도 작성 보조 글도 공개 화면에 표시하지 않는다")
        void publicLabel_defaultSettings_hidesBoth() {
            // Given
            assistance.mark(POST, AiAssistKind.WRITING);
            assistance.mark(TRANSLATED, AiAssistKind.TRANSLATION);

            // When
            List<Optional<AiAssistKind>> labels = List.of(assistance.publicLabel(POST),
                    assistance.publicLabel(TRANSLATED));

            // Then
            assertThat(labels).containsExactly(Optional.empty(), Optional.empty());
        }

        @Test
        @DisplayName("AI 번역 표시를 켠 사이트는 AI 번역 글만 표시한다")
        void publicLabel_discloseTranslation_showsTranslationOnly() {
            // Given
            DefaultAiAssistance disclosing = new DefaultAiAssistance(jdbcClient, clock, false, true);
            disclosing.mark(POST, AiAssistKind.WRITING);
            disclosing.mark(TRANSLATED, AiAssistKind.TRANSLATION);

            // When
            List<Optional<AiAssistKind>> labels = List.of(disclosing.publicLabel(POST),
                    disclosing.publicLabel(TRANSLATED));

            // Then
            assertThat(labels).containsExactly(Optional.empty(), Optional.of(AiAssistKind.TRANSLATION));
        }

        @Test
        @DisplayName("작성 보조 표시를 켠 사이트는 작성 보조 글만 표시한다")
        void publicLabel_discloseWriting_showsWritingOnly() {
            // Given
            DefaultAiAssistance disclosing = new DefaultAiAssistance(jdbcClient, clock, true, false);
            disclosing.mark(POST, AiAssistKind.WRITING);
            disclosing.mark(TRANSLATED, AiAssistKind.TRANSLATION);

            // When
            List<Optional<AiAssistKind>> labels = List.of(disclosing.publicLabel(POST),
                    disclosing.publicLabel(TRANSLATED));

            // Then
            assertThat(labels).containsExactly(Optional.of(AiAssistKind.WRITING), Optional.empty());
        }
    }
}
