package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 회원 메일의 문구: 소셜 로그인이 없는 사이트의 문구가 빠지지 않는지, 화면의 이름을 그대로 부르는지.
 */
class MemberMailTextsTest {

    private static final String MAIL = "kasl.member.mail.";

    private static final String NO_SOCIAL = ".no-social";

    /** 소셜 계정을 연결하거나 해제했다는 메일. 소셜 로그인을 켠 사이트에서만 나간다. */
    private static final String SOCIAL_NOTICE = MAIL + "security.social-";

    private static final Pattern LOGIN_PAGE_NAME = Pattern.compile("로그인 화면의 \"([^\"]+)\"");

    private static Properties texts(String file) {
        try (InputStream in = MemberMailTextsTest.class.getResourceAsStream("/messages/" + file)) {
            assertThat(in).isNotNull();
            Properties texts = new Properties();
            texts.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return texts;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Nested
    @DisplayName("소셜 로그인이 없는 사이트의 문구 테스트")
    class NoSocialTest {

        @ParameterizedTest
        @CsvSource({"kasl-member.properties, 소셜", "kasl-member_en.properties, social"})
        @DisplayName("소셜 계정을 말하는 메일 문구마다 소셜 계정을 뺀 문구가 있다")
        void texts_mentioningSocial_haveVariantWithoutIt(String file, String word) {
            // Given
            Properties texts = texts(file);

            // When
            List<String> missing = texts.stringPropertyNames()
                    .stream()
                    .filter(key -> key.startsWith(MAIL) && !key.startsWith(SOCIAL_NOTICE) && !key.endsWith(NO_SOCIAL))
                    .filter(key -> texts.getProperty(key)
                            .contains(word))
                    .filter(key -> texts.getProperty(key + NO_SOCIAL, word)
                            .contains(word))
                    .toList();

            // Then
            assertThat(missing).isEmpty();
        }
    }

    @Nested
    @DisplayName("화면 이름 테스트")
    class ScreenNameTest {

        @Test
        @DisplayName("비밀번호를 다시 정하는 곳은 로그인 화면의 링크 이름 그대로 부른다")
        void texts_quotingLoginPage_useLinkName() {
            // Given
            Properties texts = texts("kasl-member.properties");

            // When
            List<String> names = texts.stringPropertyNames()
                    .stream()
                    .flatMap(key -> LOGIN_PAGE_NAME.matcher(texts.getProperty(key))
                            .results()
                            .map(found -> found.group(1)))
                    .distinct()
                    .toList();

            // Then
            assertThat(names).containsExactly("비밀번호 찾기");
        }
    }
}
