package dev.isaacwell.kasl.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class TypeNamesTest {

    private static StaticMessageSource createMessages() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("site.member-post.name", KaslLocales.ADMIN_LOCALE, "회원 글");
        messages.addMessage("kasl.type.member-post", KaslLocales.ADMIN_LOCALE, "회원 글(사전)");
        messages.addMessage("kasl.type.report", KaslLocales.ADMIN_LOCALE, "신고");
        return messages;
    }

    private static TypeNames createTypeNames(TypeNameSource... sources) {
        return new TypeNames(createMessages(), () -> List.of(sources));
    }

    @Nested
    @DisplayName("name 테스트")
    class NameTest {

        @Test
        @DisplayName("기능이 등록한 이름이 사전의 kasl.type 이름보다 먼저다")
        void name_registeredSource_winsOverMessage() {
            // Given
            TypeNames names = createTypeNames(() -> Map.of("member-post", "site.member-post.name"));

            // When
            String name = names.name("member-post");

            // Then
            assertThat(name).isEqualTo("회원 글");
        }

        @Test
        @DisplayName("등록하지 않은 종류는 사전의 kasl.type.<종류>에서 찾는다")
        void name_unregisteredType_usesMessage() {
            // Given
            TypeNames names = createTypeNames();

            // When
            String name = names.name("report");

            // Then
            assertThat(name).isEqualTo("신고");
        }

        @Test
        @DisplayName("등록한 키의 문구가 없으면 사전의 kasl.type 이름으로 넘어간다")
        void name_registeredKeyWithoutMessage_fallsBackToMessage() {
            // Given
            TypeNames names = createTypeNames(() -> Map.of("member-post", "site.missing.name"));

            // When
            String name = names.name("member-post");

            // Then
            assertThat(name).isEqualTo("회원 글(사전)");
        }

        @Test
        @DisplayName("어디에도 없는 종류는 키 그대로다")
        void name_unknownType_returnsKey() {
            // Given
            TypeNames names = createTypeNames();

            // When
            String name = names.name("example-post");

            // Then
            assertThat(name).isEqualTo("example-post");
        }
    }

    @Nested
    @DisplayName("registered 테스트")
    class RegisteredTest {

        @Test
        @DisplayName("등록된 종류를 등록한 순서로 이름과 함께 주고, 같은 종류는 먼저 등록한 것을 쓴다")
        void registered_sources_keepOrderAndFirstWins() {
            // Given
            TypeNames names = createTypeNames(() -> Map.of("member-post", "site.member-post.name"),
                    () -> Map.of("member-post", "kasl.type.report", "report", "kasl.type.report"));

            // When
            Map<String, String> registered = names.registered();

            // Then
            assertThat(registered).containsExactly(Map.entry("member-post", "회원 글"), Map.entry("report", "신고"));
        }
    }
}
