package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 메일의 사이트 표시가 사이트 설정의 이름을 따르는지: 저장한 값이 다음 메일부터 보이고, 받는 사람의 언어를 쓴다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MailSiteNameTest {

    private static final MailTemplate TEMPLATE = MailTemplate.builder("kasl.mail.auth.passkey-registered.subject")
            .build();

    @Autowired
    private MailComposer composer;

    @Autowired
    private Settings settings;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    @AfterEach
    void resetNames() {
        // 사이트 이름은 한 번 정하면 비울 수 없어 테이블에서 지운다
        TestArticles.db()
                .sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
    }

    private void name(String locale, String value) {
        settings.set(SiteSettings.SITE_NAME, locale, value, SettingChange.withoutReason());
    }

    private MailMessage compose(Locale locale) {
        return composer.compose("reader@example.org", locale, TEMPLATE);
    }

    @Nested
    @DisplayName("compose 테스트")
    class ComposeTest {

        @Test
        @DisplayName("사이트 이름을 저장하면 다음 메일부터 제목과 맺음말에 그 이름이 보인다")
        void compose_afterSavingName_usesName() {
            // Given
            String before = compose(Locale.KOREAN).subject();
            name("ko", "데모재단");

            // When
            MailMessage message = compose(Locale.KOREAN);

            // Then
            assertThat(before).startsWith("[")
                    .doesNotContain("데모재단");
            assertThat(message.subject()).isEqualTo("[데모재단] 패스키가 등록되었습니다");
            assertThat(message.text()).contains("본 이메일은 데모재단(")
                    .contains(")에서 자동으로 보냈습니다. 이 주소로는 회신을 받지 않습니다.");
        }

        @Test
        @DisplayName("영어로 받는 사람에게는 영어 이름을, 영어 이름이 없거나 비었으면 기본 언어의 이름을 쓴다")
        void compose_englishRecipient_usesEnglishName() {
            // Given
            name("ko", "데모재단");
            String withoutEnglish = compose(Locale.ENGLISH).subject();
            name("en", "");
            String blankEnglish = compose(Locale.ENGLISH).subject();
            name("en", "Demo Foundation");

            // When
            MailMessage message = compose(Locale.ENGLISH);

            // Then
            assertThat(withoutEnglish).startsWith("[데모재단] ");
            assertThat(blankEnglish).startsWith("[데모재단] ");
            assertThat(message.subject()).isEqualTo("[Demo Foundation] A passkey was registered");
            assertThat(message.text()).contains("This message was sent automatically by Demo Foundation (");
        }

        @Test
        @DisplayName("이름을 바꾸는 트랜잭션 안에서 만든 메일도 만들어지고 바꾼 이름을 쓴다")
        void compose_insideWritingTransaction_usesNewName() {
            // Given
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);

            // When
            String subject = transaction.execute(status -> {
                name("ko", "예시재단");
                return compose(Locale.KOREAN).subject();
            });

            // Then
            assertThat(subject).startsWith("[예시재단] ");
        }
    }
}
