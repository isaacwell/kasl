package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.member.MemberContentHandler;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class MemberOwnContentsTest {

    private static MemberContentHandler createHandler(String key) {
        MemberContentHandler handler = mock(MemberContentHandler.class);
        when(handler.key()).thenReturn(key);
        return handler;
    }

    @Nested
    @DisplayName("생성 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("기능의 이름이 겹치면 다른 기능의 글을 지울 수 있으므로 만들지 않는다")
        void constructor_duplicateKey_throws() {
            // Given
            List<MemberContentHandler> handlers = List.of(createHandler("comments"), createHandler("comments"));

            // When, Then
            assertThatThrownBy(() -> new MemberOwnContents(handlers, new StaticMessageSource()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("comments");
        }
    }
}
