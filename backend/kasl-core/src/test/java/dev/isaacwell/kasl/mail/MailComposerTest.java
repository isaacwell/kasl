package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/**
 * 메시지 사전의 문구로 메일 한 통을 만든다.
 */
class MailComposerTest {

    /** 사이트 이름을 정하지 않은 사이트. */
    private static MailComposer createComposer() {
        return createComposer(locale -> "");
    }

    private static MailComposer createComposer(Function<Locale, String> siteName) {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("test.subject", Locale.KOREAN, "패스키 등록");
        messages.addMessage("test.subject", Locale.ENGLISH, "Passkey registered");
        messages.addMessage("test.body", Locale.KOREAN, "{0}님의 계정에 패스키가 등록됐습니다.");
        messages.addMessage("test.at", Locale.KOREAN, "시각");
        messages.addMessage("test.link", Locale.KOREAN, "등록하기");
        messages.addMessage("test.subject-value", Locale.KOREAN, "차단: {0}");
        messages.addMessage("kasl.mail.test.marked-subject", Locale.KOREAN, "[테스트 발송] {0}");
        messages.addMessage("kasl.mail.test.banner", Locale.KOREAN, "시험으로 보낸 이메일입니다.");
        messages.addMessage("kasl.mail.common.footer", Locale.KOREAN, "{0}({1})에서 보냈습니다.");
        messages.addMessage("kasl.mail.common.footer", Locale.ENGLISH, "Sent by {0} ({1}).");
        messages.addMessage("kasl.mail.common.footer-host", Locale.KOREAN, "{0}에서 보냈습니다.");
        messages.addMessage("kasl.mail.common.footer-host", Locale.ENGLISH, "Sent by {0}.");
        return new MailComposer(messages, "example.org", siteName);
    }

    @Nested
    @DisplayName("compose 테스트")
    class ComposeTest {

        @Test
        @DisplayName("사이트 이름을 정하지 않았으면 제목 앞에 호스트를 붙인다")
        void compose_subject_hasSiteLabelPrefix() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(message.subject()).isEqualTo("[example.org] 패스키 등록");
        }

        @Test
        @DisplayName("받는 사람의 언어로 된 문구를 쓴다")
        void compose_englishLocale_usesEnglishText() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.ENGLISH, template);

            // Then
            assertThat(message.subject()).isEqualTo("[example.org] Passkey registered");
        }

        @Test
        @DisplayName("일반 텍스트 본문에 문단, 이름과 값, 링크, 맺음말을 순서대로 넣는다")
        void compose_parts_buildsPlainText() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .paragraph("test.body", "홍길동")
                    .fact("test.at", "2026-01-01 09:00")
                    .link("test.link", "https://example.org/mgr/setup#token")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(message.text()).isEqualTo("""
                    홍길동님의 계정에 패스키가 등록됐습니다.

                    시각: 2026-01-01 09:00

                    등록하기:
                    https://example.org/mgr/setup#token

                    --
                    example.org에서 보냈습니다.
                    """);
        }

        @Test
        @DisplayName("HTML 본문에 넣는 값은 태그로 해석되지 않게 바꾼다")
        void compose_valueWithMarkup_isEscapedInHtml() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .paragraph("test.body", "<script>alert(1)</script>")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(message.html()).contains("&lt;script&gt;alert(1)&lt;/script&gt;")
                    .doesNotContain("<script>");
        }

        @Test
        @DisplayName("HTML 본문은 긴 주소를 끊고 한글은 낱말 사이에서만 줄을 바꾸며, 표의 이름은 한 글자 폭으로 눌리지 않는다")
        void compose_longValues_wrapInHtml() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .fact("test.at", "2026-01-01 09:00")
                    .link("test.link", "https://example.org/mgr/setup#token")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(message.html()).contains("<body style=\"word-break:keep-all;overflow-wrap:anywhere\">",
                    "<table style=\"max-width:100%\">",
                    "<th align=\"left\" style=\"overflow-wrap:normal\">시각</th><td>2026-01-01 09:00</td>",
                    "<p style=\"word-break:break-all\">https://example.org/mgr/setup#token</p>");
        }

        @Test
        @DisplayName("값이 없는 이름과 값 줄은 넣지 않는다")
        void compose_factWithoutValue_isOmitted() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .fact("test.at", null)
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(message.text()).doesNotContain("시각");
        }
    }

    @Nested
    @DisplayName("줄바꿈과 테스트 발송 테스트")
    class LinesAndTestCopyTest {

        /** HTML 본문에서 태그를 뺀 줄. */
        private static List<String> htmlLines(MailMessage message) {
            return message.html()
                    .replaceAll("<br>|<hr>", "\n")
                    .replaceAll("<[^>]+>", "")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&amp;", "&")
                    .lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty())
                    .toList();
        }

        @Test
        @DisplayName("여러 줄로 쓴 값은 HTML 본문에서도 줄이 나뉘고, HTML의 글은 일반 텍스트 본문과 같다")
        void compose_multiLineValue_keepsLinesInHtml() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject")
                    .paragraph("test.body", "첫 줄\n- 둘째 <줄>\n- 셋째 줄")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(htmlLines(message)).isEqualTo(message.text()
                    .lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !"--".equals(line))
                    .toList())
                    .contains("첫 줄", "- 둘째 <줄>");
        }

        @Test
        @DisplayName("테스트 발송 사본은 제목과 본문의 맨 앞에 표시를 더할 뿐 원래 글을 바꾸지 않는다")
        void testCopy_message_onlyAddsBanner() {
            // Given
            MailComposer composer = createComposer();
            MailMessage message = composer.compose("a@example.org", Locale.KOREAN, MailTemplate.builder("test.subject")
                    .paragraph("test.body", "홍길동")
                    .build());

            // When
            MailMessage copy = composer.testCopy(message);

            // Then
            assertThat(List.of(copy.to(), copy.subject(), copy.text())).containsExactly("a@example.org",
                    "[테스트 발송] [example.org] 패스키 등록", "시험으로 보낸 이메일입니다.\n\n" + message.text());
            assertThat(htmlLines(copy)).startsWith("시험으로 보낸 이메일입니다.");
        }
    }

    @Nested
    @DisplayName("사이트 이름 테스트")
    class SiteNameTest {

        private static final MailTemplate TEMPLATE = MailTemplate.builder("test.subject")
                .build();

        @Test
        @DisplayName("사이트 이름이 있으면 제목은 이름으로, 맺음말은 이름과 호스트로 쓴다")
        void compose_withSiteName_usesNameAndHost() {
            // Given
            MailComposer composer = createComposer(locale -> "데모재단");

            // When
            MailMessage message = composer.compose("a@example.org", Locale.KOREAN, TEMPLATE);

            // Then
            assertThat(message.subject()).isEqualTo("[데모재단] 패스키 등록");
            assertThat(message.text()).endsWith("--\n데모재단(example.org)에서 보냈습니다.\n");
            assertThat(message.html()).contains("<small>데모재단(example.org)에서 보냈습니다.</small>");
            assertThat(composer.siteHost()).isEqualTo("example.org");
        }

        @Test
        @DisplayName("받는 사람의 언어로 된 사이트 이름을 쓴다")
        void compose_englishLocale_usesEnglishName() {
            // Given
            MailComposer composer = createComposer(locale -> Locale.ENGLISH.equals(locale) ? "Sky" : "하늘");

            // When
            MailMessage message = composer.compose("a@example.org", Locale.ENGLISH, TEMPLATE);

            // Then
            assertThat(message.subject()).isEqualTo("[Sky] Passkey registered");
            assertThat(message.text()).endsWith("Sent by Sky (example.org).\n");
        }

        @Test
        @DisplayName("이름의 줄바꿈과 이어진 공백은 한 칸이 되고 제어 문자는 빠져 메일 헤더를 더하지 못한다")
        void siteLabel_nameWithLineBreaks_isSingleLine() {
            // Given
            MailComposer composer = createComposer(locale -> " 하늘\r\nBcc: x@example.net\u2028\t 재\u0000단 \u0007");

            // When
            String label = composer.siteLabel(Locale.KOREAN);
            MailMessage message = composer.compose("a@example.org", Locale.KOREAN, TEMPLATE);

            // Then
            assertThat(label).isEqualTo("하늘 Bcc: x@example.net 재단");
            assertThat(message.subject()).isEqualTo("[하늘 Bcc: x@example.net 재단] 패스키 등록");
        }

        @Test
        @DisplayName("제목 문구의 인자에 줄바꿈이 있어도 제목은 한 줄이다")
        void compose_subjectArgumentWithLineBreak_isSingleLine() {
            // Given
            MailTemplate template = MailTemplate.builder("test.subject-value", "a\r\nBcc: x@example.net")
                    .build();

            // When
            MailMessage message = createComposer().compose("a@example.org", Locale.KOREAN, template);

            // Then
            assertThat(message.subject()).isEqualTo("[example.org] 차단: a Bcc: x@example.net");
        }

        @Test
        @DisplayName("공백과 제어 문자뿐인 이름은 정하지 않은 것으로 본다")
        void siteLabel_blankName_isHost() {
            // Given
            MailComposer composer = createComposer(locale -> " \r\n\u0000 ");

            // When
            String label = composer.siteLabel(Locale.KOREAN);

            // Then
            assertThat(label).isEqualTo("example.org");
        }

        @Test
        @DisplayName("이름에 든 태그는 HTML 본문에서 글자로 보인다")
        void compose_nameWithMarkup_isEscapedInHtml() {
            // Given
            MailComposer composer = createComposer(locale -> "<b>하늘</b> & {0}");

            // When
            MailMessage message = composer.compose("a@example.org", Locale.KOREAN, TEMPLATE);

            // Then
            assertThat(message.html()).contains("&lt;b&gt;하늘&lt;/b&gt; &amp; {0}(example.org)")
                    .doesNotContain("<b>");
        }

        @Test
        @DisplayName("사이트 이름을 읽지 못해도 호스트로 메일을 만든다")
        void compose_nameUnreadable_usesHost() {
            // Given
            MailComposer composer = createComposer(locale -> {
                throw new IllegalStateException("설정을 읽지 못함");
            });

            // When
            MailMessage message = composer.compose("a@example.org", Locale.KOREAN, TEMPLATE);

            // Then
            assertThat(message.subject()).isEqualTo("[example.org] 패스키 등록");
            assertThat(message.text()).endsWith("--\nexample.org에서 보냈습니다.\n");
        }
    }

    @Nested
    @DisplayName("toString 테스트")
    class ToStringTest {

        @Test
        @DisplayName("메일을 글자로 바꿔도 본문과 받는 사람이 드러나지 않는다(로그 누출 방지)")
        void toString_message_masksBodyAndRecipient() {
            // Given
            MailMessage message = new MailMessage("a@example.org", Locale.KOREAN, "제목", "비밀 링크", "<p>비밀 링크</p>");

            // When
            String text = message.toString();

            // Then
            assertThat(text).doesNotContain("비밀 링크", "a@example.org");
        }
    }
}
