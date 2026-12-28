package dev.isaacwell.kasl.comment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 댓글 대상의 메뉴 키 시작 검사. */
class CommentTargetMenuKeyTest {

    private static final Map<String, Set<PermissionAction>> MENUS = Map.of("notice", Set.of(PermissionAction.VIEW),
            CommentFeature.MENU, Set.of(PermissionAction.VIEW));

    /** 콘텐츠 종류가 읽는 테이블 이름만 있는 테스트용 글. */
    @Table(name = "test_note")
    static final class Note {
    }

    private static List<CommentTarget> createTargets(String menu) {
        return List.of(CommentTarget.of(ContentType.of("note", Note.class, menu, "test.label", note -> "")
                .publicContent())
                .lookup(id -> Optional.empty())
                .build());
    }

    @Nested
    @DisplayName("requireMenuKeys 테스트")
    class RequireMenuKeysTest {

        @Test
        @DisplayName("댓글 대상의 메뉴 키가 등록된 메뉴가 아니면 시작하지 않고 가까운 키를 알린다")
        void requireMenuKeys_unknownKey_throws() {
            // Given
            List<CommentTarget> targets = createTargets("notise");

            // When, Then
            assertThatThrownBy(() -> KaslCommentAutoConfiguration.requireMenuKeys(targets, MENUS)).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("댓글 대상(CommentTarget) note의 메뉴 키 'notise'")
                    .hasMessageContaining("가까운 등록된 키: notice");
        }

        @Test
        @DisplayName("등록된 메뉴면 통과한다")
        void requireMenuKeys_registeredKey_passes() {
            // Given
            List<CommentTarget> targets = createTargets("notice");

            // When, Then
            assertThatCode(() -> KaslCommentAutoConfiguration.requireMenuKeys(targets, MENUS))
                    .doesNotThrowAnyException();
        }
    }
}
