package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.publishing.TestArticle;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class KaslContentAutoConfigurationTest {

    private static final Map<String, Set<PermissionAction>> MENUS = Map.of("notice", Set.of(PermissionAction.VIEW),
            "popup-zone", Set.of(PermissionAction.VIEW));

    private static List<ContentType<?>> createTypes(String menu) {
        return List.of(ContentType.of("notice", TestArticle.class, menu, "test.article.label", TestArticle::getTitle)
                .publicContent());
    }

    @Nested
    @DisplayName("requireMenuKeys 테스트")
    class RequireMenuKeysTest {

        @Test
        @DisplayName("콘텐츠 종류와 파일 소유자 종류의 메뉴 키가 등록된 메뉴가 아니면 시작하지 않고, 틀린 곳과 가까운 키를 한 번에 알린다")
        void requireMenuKeys_unknownKeys_throwsWithDeclarations() {
            // Given
            List<FileOwnerType> ownerTypes = List.of(FileOwnerType.of("notice", "notices"));

            // When, Then
            assertThatThrownBy(() -> KaslContentAutoConfiguration.requireMenuKeys(createTypes("notise"), ownerTypes,
                    MENUS)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("콘텐츠 종류(ContentType) notice의 메뉴 키 'notise'")
                    .hasMessageContaining("파일 소유자 종류(FileOwnerType) notice의 메뉴 키 'notices'")
                    .hasMessageContaining("가까운 등록된 키: notice");
        }

        @Test
        @DisplayName("등록된 메뉴이거나, 메뉴 없이 최고관리자만 편집하는 파일 소유자 종류면 통과한다")
        void requireMenuKeys_registeredOrSuperAdminOnly_passes() {
            // Given
            List<FileOwnerType> ownerTypes = List.of(FileOwnerType.of("notice", "notice"), FileOwnerType
                    .superAdminOnly("site-file"));

            // When, Then
            assertThatCode(() -> KaslContentAutoConfiguration.requireMenuKeys(createTypes("notice"), ownerTypes,
                    MENUS)).doesNotThrowAnyException();
        }
    }
}
