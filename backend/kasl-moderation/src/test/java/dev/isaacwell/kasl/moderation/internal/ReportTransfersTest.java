package dev.isaacwell.kasl.moderation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.forms.FormViews.PublicFormTransfer;
import dev.isaacwell.kasl.forms.FormViews.PublicFormTransferItem;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import dev.isaacwell.kasl.forms.OverseasTransfer.Purpose;
import dev.isaacwell.kasl.forms.OverseasTransfer.Scope;
import dev.isaacwell.kasl.moderation.internal.ReportTransfers.ReportTransfersView;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.ResourceBundleMessageSource;

/** 연락처를 받는 신고 화면의 국외 이전 안내: 시행 중인 처리방침에 신고한 사람의 정보에 닿는 이전이 있을 때만 있다. */
class ReportTransfersTest {

    private static ReportTransfers createTransfers(@Nullable EnforcedPrivacyPolicy policy) {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames("messages/kasl-moderation", "messages/kasl/forms");
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        return new ReportTransfers(() -> policy, messages);
    }

    private static OverseasTransfer createTransfer(Purpose purpose, @Nullable Scope scope, @Nullable String refusal) {
        return new OverseasTransfer(purpose, scope, "Example Inc.", "privacy@example.com", "us", null, "60일", null,
                null, null, refusal, null);
    }

    private static EnforcedPrivacyPolicy createPolicy(OverseasTransfer... transfers) {
        return () -> new EnforcedPrivacyPolicy.Current("3", List.of(transfers));
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        static Stream<Arguments> policiesWithoutReach() {
            return Stream.of(Arguments.of("처리방침 기능이 없음", null),
                    Arguments.of("시행 중인 처리방침이 없음", (EnforcedPrivacyPolicy) () -> null),
                    Arguments.of("국외 이전이 없음", createPolicy()),
                    Arguments.of("접속기록만", createPolicy(createTransfer(Purpose.RECORDS, null, null))),
                    Arguments.of("그 밖: 회원 정보만", createPolicy(createTransfer(Purpose.OTHER, Scope.MEMBERS, null))));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("policiesWithoutReach")
        @DisplayName("신고한 사람의 정보에 닿는 이전이 없으면 안내하지 않는다")
        void view_notReached_isEmpty(String name, @Nullable EnforcedPrivacyPolicy policy) {
            // When
            ReportTransfersView view = createTransfers(policy).view(Locale.KOREAN);

            // Then
            assertThat(view).isEqualTo(new ReportTransfersView(null, null));
        }

        @Test
        @DisplayName("서버와 이메일이 해외이면 받는 곳마다 그 화면의 항목을 적고 동의를 요구하지 않는다")
        void view_hostingAndMail_describesEachStep() {
            // Given
            EnforcedPrivacyPolicy policy = createPolicy(createTransfer(Purpose.HOSTING, null, null), createTransfer(
                    Purpose.MAIL, null, "처리방침에 적은 방법."));

            // When
            ReportTransfersView view = createTransfers(policy).view(Locale.KOREAN);

            // Then
            PublicFormTransfer rights = Objects.requireNonNull(view.rights());
            PublicFormTransfer formal = Objects.requireNonNull(view.formal());
            assertThat(rights.consentRequired()).isFalse();
            assertThat(rights.items()).first()
                    .isEqualTo(new PublicFormTransferItem("Example Inc.", "privacy@example.com", "미국",
                            "신고 사유와 자세한 내용, 처리 결과를 받을 이메일 주소", "정보를 입력하거나 생성될 때 네트워크로 전송",
                            "사이트 운영에 필요한 서버와 데이터베이스의 제공(저장)", "60일"));
            assertThat(formal.items()).extracting(PublicFormTransferItem::sentItems)
                    .containsExactly("이 신고서에 입력한 성명, 휴대폰 번호, 이메일 주소, 생년월일", "처리 결과를 알리는 이메일을 받는 주소와 이메일 내용");
            assertThat(rights.refusal()).startsWith("이메일 주소를 해외로 보내는 것을 원하지 않으면")
                    .endsWith("처리방침에 적은 방법.");
            assertThat(formal.refusal()).contains("앞서 하신 신고는 그대로 접수되어 있습니다");
        }

        @Test
        @DisplayName("영어 화면에는 영어로 안내한다")
        void view_english_isLocalized() {
            // Given
            EnforcedPrivacyPolicy policy = createPolicy(createTransfer(Purpose.BACKUP, null, null));

            // When
            ReportTransfersView view = createTransfers(policy).view(Locale.ENGLISH);

            // Then
            assertThat(Objects.requireNonNull(view.rights())
                    .refusal()).startsWith("If you do not want your email address to be sent overseas");
        }
    }
}
