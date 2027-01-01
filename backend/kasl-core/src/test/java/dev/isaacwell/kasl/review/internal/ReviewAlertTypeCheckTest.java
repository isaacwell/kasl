package dev.isaacwell.kasl.review.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.ReviewAlertType;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class ReviewAlertTypeCheckTest {

    private static final AdminMenus MENUS = new AdminMenus(
            List.of(AdminMenu.site("counsel", "site.counsel.menu", AdminMenuGroup.ENGAGEMENT,
                    PermissionAction.VIEW)),
            Set.of("withheld-menu"));

    private final StaticMessageSource messages = new StaticMessageSource();

    /** 사이트 기능의 바른 종류. */
    enum CounselAlert implements ReviewAlertType {
        WAITING;

        @Override
        public String code() {
            return "counsel-waiting";
        }

        @Override
        public String messageKey() {
            return "site.counsel.alert";
        }

        @Override
        public @Nullable String link() {
            return null;
        }

        @Override
        public String menu() {
            return "counsel";
        }
    }

    /** 종류 하나를 값으로 만든다. */
    record Type(String code, String messageKey, @Nullable String menu, PermissionAction menuAction)
            implements
                ReviewAlertType {

        Type(String code, @Nullable String menu) {
            this(code, "site.counsel.alert", menu, PermissionAction.VIEW);
        }

        @Override
        public @Nullable String link() {
            return null;
        }
    }

    record Provider(List<ReviewAlertType> types, List<ReviewAlert> reviewAlerts) implements ReviewAlertProvider {

        Provider(ReviewAlertType... types) {
            this(List.of(types), List.of());
        }
    }

    @BeforeEach
    void addLabels() {
        for (CoreReviewAlertType type : CoreReviewAlertType.values()) {
            messages.addMessage(type.messageKey() + ".label", KaslLocales.ADMIN_LOCALE, type.code());
        }
        messages.addMessage("site.counsel.alert.label", KaslLocales.ADMIN_LOCALE, "답변을 기다리는 상담");
    }

    private void verify(ReviewAlertProvider... providers) {
        ReviewAlertTypeCheck.verify(List.of(providers), MENUS, messages);
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("같은 enum을 제공자 여럿이 써도 겹친 것이 아니다")
        void verify_sharedEnum_passes() {
            // Given
            ReviewAlertProvider first = ReviewAlertProvider.of(CounselAlert.class, List::of);
            ReviewAlertProvider second = ReviewAlertProvider.of(CounselAlert.class, List::of);

            // When, Then
            assertThatCode(() -> verify(first, second)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("이름이 다른 종류와 겹치면 거부하고 두 종류와 고칠 곳을 알린다")
        void verify_duplicateCode_throws() {
            // Given
            ReviewAlertProvider site = ReviewAlertProvider.of(CounselAlert.class, List::of);

            // When, Then
            assertThatThrownBy(() -> verify(site, new Provider(new Type("counsel-waiting", null))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("counsel-waiting")
                    .hasMessageContaining(CounselAlert.class.getName() + ".WAITING")
                    .hasMessageContaining(Type.class.getName())
                    .hasMessageContaining("다른 이름을 사용하세요");
        }

        @Test
        @DisplayName("코어가 쓰는 이름은 그 알림의 제공자가 없어도 쓸 수 없다")
        void verify_coreCode_throws() {
            // Given
            Type type = new Type(CoreReviewAlertType.INTERNAL_PLAN_UNREAD.code(), null);

            // When, Then
            assertThatThrownBy(() -> verify(new Provider(type))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("INTERNAL_PLAN_UNREAD");
        }

        @Test
        @DisplayName("이름이 규칙에 맞지 않으면 거부한다")
        void verify_invalidCode_throws() {
            // When, Then
            assertThatThrownBy(() -> verify(new Provider(new Type("Counsel_Waiting", null))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Counsel_Waiting")
                    .hasMessageContaining("붙임표");
        }

        @Test
        @DisplayName("표시 이름의 문구가 없으면 거부하고 없는 키를 알린다")
        void verify_missingLabel_throws() {
            // Given
            Type type = new Type("refund-waiting", "site.refund.alert", null, PermissionAction.VIEW);

            // When, Then
            assertThatThrownBy(() -> verify(new Provider(type))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("refund-waiting")
                    .hasMessageContaining("site.refund.alert.label");
        }

        @Test
        @DisplayName("등록되지 않은 메뉴나 그 메뉴에 없는 동작을 적으면 거부한다")
        void verify_unknownMenuOrAction_throws() {
            // Given
            Type unknown = new Type("counsel-late", "refund");
            Type action = new Type("counsel-late", "site.counsel.alert", "counsel", PermissionAction.DELETE);

            // When, Then
            assertThatThrownBy(() -> verify(new Provider(unknown))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("메뉴 refund");
            assertThatThrownBy(() -> verify(new Provider(action))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("DELETE");
        }

        @Test
        @DisplayName("꺼진 기능이 지금 내놓지 않는 메뉴는 적어도 된다")
        void verify_withheldMenu_passes() {
            // When, Then
            assertThatCode(() -> verify(new Provider(new Type("counsel-late", "withheld-menu"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("제공자가 종류를 하나도 알리지 않으면 거부한다")
        void verify_noTypes_throws() {
            // When, Then
            assertThatThrownBy(() -> verify(new Provider())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("types()");
        }
    }

    @Nested
    @DisplayName("ReviewAlerts.current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("제공자가 알리지 않은 종류의 알림도 빠뜨리지 않고 보인다")
        void current_undeclaredType_isStillShown() {
            // Given
            ReviewAlert alert = ReviewAlert.of(CoreReviewAlertType.UNASSIGNED_MENUS, "found");
            ReviewAlertProvider provider = ReviewAlertProvider.of(CounselAlert.class, () -> List.of(alert));

            // When
            List<ReviewAlert> alerts = new ReviewAlerts(List.of(provider)).current();

            // Then
            assertThat(alerts).containsExactly(alert);
        }
    }
}
