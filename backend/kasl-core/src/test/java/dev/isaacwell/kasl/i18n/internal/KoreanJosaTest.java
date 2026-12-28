package dev.isaacwell.kasl.i18n.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 한국어 조사 고르기. 사례 표는 프론트와 함께 쓰는 {@code frontend/packages/kasl/test/fixtures/korean-josa.json}이다: 규칙을 바꾸면 프론트의
 * {@code src/i18n/josa.ts}도 함께 고친다.
 */
class KoreanJosaTest {

    private static KaslMessageSource createMessageSource() {
        KaslMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    /** 사례 표의 줄마다 (설명, MessageFormat 형식 문구, 값, 기대하는 글). 자리 표시 {@code {이름}}을 값의 순서대로 {@code {0}}, {@code {1}}로 바꾼다. */
    static Stream<Arguments> sharedCases() throws IOException {
        Path file = Path.of(System.getProperty("kasl.josa-cases"));
        JsonNode root = JsonMapper.builder()
                .build()
                .readTree(Files.readString(file, StandardCharsets.UTF_8));
        List<Arguments> cases = new ArrayList<>();
        for (JsonNode node : root.get("cases")) {
            String template = node.get("template")
                    .asString();
            List<String> values = new ArrayList<>();
            int index = 0;
            for (Map.Entry<String, JsonNode> value : node.get("values")
                    .properties()) {
                template = template.replace("{" + value.getKey() + "}", "{" + index + "}");
                values.add(value.getValue()
                        .asString());
                index++;
            }
            String expected = node.get("expected")
                    .asString();
            cases.add(Arguments.of(node.get("template")
                    .asString() + " ← " + values, template, values, expected));
        }
        return cases.stream();
    }

    @Nested
    @DisplayName("format 테스트")
    class FormatTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.i18n.internal.KoreanJosaTest#sharedCases")
        @DisplayName("값을 끼워 넣으면 프론트와 같은 사례 표대로 조사를 고른다")
        void format_sharedCase_choosesJosa(String name, String template, List<String> values,
                String expected) {
            // Given
            MessageFormat format = new MessageFormat(template, Locale.KOREAN);

            // When
            String text = KoreanJosa.format(format, values.toArray());

            // Then
            assertThat(text).isEqualTo(expected);
        }

        @Test
        @DisplayName("수 형식으로 넣은 값은 구분 기호를 붙인 글로 판정한다")
        void format_groupedNumber_readsLastUnit() {
            // Given
            MessageFormat format = new MessageFormat("{0}이(가) 남았습니다", Locale.KOREAN);

            // When
            String text = KoreanJosa.format(format, new Object[]{20000});

            // Then
            assertThat(text).isEqualTo("20,000이 남았습니다");
        }
    }

    @Nested
    @DisplayName("hasMarker 테스트")
    class HasMarkerTest {

        @Test
        @DisplayName("자리 표시 바로 뒤에 조사 표기가 있는 문구만 조사를 고른다")
        void hasMarker_markerPosition_detectsOnlyAfterPlaceholder() {
            // Given, When, Then
            assertThat(KoreanJosa.hasMarker("{0}을(를) 지웠습니다")).isTrue();
            assertThat(KoreanJosa.hasMarker("\"{0,number,#}\"(으)로 바꿨습니다")).isTrue();
            assertThat(KoreanJosa.hasMarker("{0} 을(를) 지웠습니다")).isFalse();
            assertThat(KoreanJosa.hasMarker("영희(이)가 {0}")).isFalse();
        }
    }

    @Nested
    @DisplayName("getMessage 테스트")
    class GetMessageTest {

        @Test
        @DisplayName("코어 메일 문구의 따옴표 뒤 조사를 값으로 고른다")
        void getMessage_hostJobFailed_choosesJosaAfterQuote() {
            // Given
            KaslMessageSource messages = createMessageSource();

            // When
            String backup = messages.getMessage("kasl.mail.ops.host-job.failed.body", new Object[]{"백업"},
                    Locale.KOREAN);
            String restore = messages.getMessage("kasl.mail.ops.host-job.failed.body", new Object[]{"복원 연습"},
                    Locale.KOREAN);

            // Then
            assertThat(backup).isEqualTo("서버 작업 \"백업\"이 실패했습니다.");
            assertThat(restore).isEqualTo("서버 작업 \"복원 연습\"이 실패했습니다.");
        }

        @Test
        @DisplayName("문의 답변 메일의 낫표 뒤 (으)로를 값으로 고른다")
        void getMessage_formReply_choosesEuroAfterCornerBracket() {
            // Given
            KaslMessageSource messages = createMessageSource();

            // When
            String visit = messages.getMessage("kasl.forms.mail.reply.body", new Object[]{"견학 신청"}, Locale.KOREAN);
            String contact = messages.getMessage("kasl.forms.mail.reply.body", new Object[]{"문의하기"}, Locale.KOREAN);

            // Then
            assertThat(visit).startsWith("「견학 신청」으로 남기신 문의에");
            assertThat(contact).startsWith("「문의하기」로 남기신 문의에");
        }

        @Test
        @DisplayName("영어 문구는 그대로다")
        void getMessage_english_isUnchanged() {
            // Given
            KaslMessageSource messages = createMessageSource();

            // When
            String text = messages.getMessage("kasl.mail.ops.host-job.failed.body", new Object[]{"backup"},
                    Locale.ENGLISH);

            // Then
            assertThat(text).doesNotContain("(").contains("\"backup\"");
        }

        @Test
        @DisplayName("처리방침 초안의 작성할 자리 뒤 조사는 두 표기를 그대로 둔다")
        void substitute_policyPlaceholder_keepsBothForms() {
            // Given
            KaslMessageSource messages = createMessageSource();
            String placeholder = messages.getMessage("kasl.policy.template.placeholder",
                    new Object[]{"개인정보처리자의 이름(법인·단체 이름)"}, Locale.KOREAN);
            String text = messages.getMessage("kasl.policy.template.child.intro.1", null, Locale.KOREAN);

            // When
            String result = KoreanJosa.substitute(text, "@처리자@", placeholder, placeholder);

            // Then
            assertThat(result).startsWith("[작성 필요: 개인정보처리자의 이름(법인·단체 이름)]은(는) 어린이");
        }

        @Test
        @DisplayName("글 안의 자리 낱말을 모두 바꾸고 조사를 이름에 맞춘다")
        void substitute_name_choosesJosaForEach() {
            // Given
            String text = "@처리자@은(는) 지킵니다. @처리자@이(가) 알립니다. @처리자@의 계획";

            // When
            String result = KoreanJosa.substitute(text, "@처리자@", "사단법인 견본", "사단법인 견본");

            // Then
            assertThat(result).isEqualTo("사단법인 견본은 지킵니다. 사단법인 견본이 알립니다. 사단법인 견본의 계획");
        }

        @Test
        @DisplayName("넣는 값을 이스케이프해도 조사는 원래 이름으로 고른다")
        void substitute_escapedReplacement_usesValueForJosa() {
            // Given
            String text = "@처리자@은(는) 지킵니다.";

            // When
            String result = KoreanJosa.substitute(text, "@처리자@", "A&B 재단", "A&amp;B 재단");

            // Then
            assertThat(result).isEqualTo("A&amp;B 재단은 지킵니다.");
        }
    }
}
