package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.review.internal.LaunchStepDeferralRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 사이트 공개 준비의 단계 정의와 모으기: 법정 단계의 근거, 차례, 판정 오류, 다음 할 일 고르기.
 */
class LaunchChecklistTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    private static LaunchStep createStep(String code, int order, LaunchStepDuty duty, @Nullable String link,
            LaunchStepCheck check) {
        return new LaunchStep(code, order, duty, "test.launch." + code, duty.statutory() ? "test.basis" : null, link,
                List.of(), check);
    }

    private static LaunchChecklist createChecklist(LaunchStepDeferralRepository deferrals,
            LaunchStepProvider... providers) {
        return new LaunchChecklist(List.of(providers), deferrals, mock(AuditLog.class), CLOCK);
    }

    @Nested
    @DisplayName("LaunchStep 테스트")
    class LaunchStepTest {

        @Test
        @DisplayName("법정 의무인 단계는 조문 근거가 없으면 만들 수 없다")
        void launchStep_requiredWithoutBasis_throws() {
            // Given
            LaunchStepCheck check = LaunchStepStatus::open;

            // When / Then
            assertThatThrownBy(() -> new LaunchStep("contacts", 100, LaunchStepDuty.REQUIRED, "test.launch.contacts",
                    null, "policy-contacts", List.of(), check)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("생략할 수 있는 법정 의무도 조문 근거가 있어야 한다")
        void launchStep_exemptWithoutBasis_throws() {
            // Given
            LaunchStepCheck check = LaunchStepStatus::open;

            // When / Then
            assertThatThrownBy(() -> new LaunchStep("plan", 100, LaunchStepDuty.REQUIRED_UNLESS_EXEMPT,
                    "test.launch.plan", " ", null, List.of(), check)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("미룰 수 없는 것은 생략 단서가 없는 법정 의무뿐이다")
        void deferrable_byDuty_onlyRequiredIsFixed() {
            // Given
            LaunchStepCheck check = LaunchStepStatus::open;

            // When
            List<Boolean> deferrable = List.of(createStep("a", 1, LaunchStepDuty.REQUIRED, null, check)
                    .deferrable(),
                    createStep("b", 2, LaunchStepDuty.REQUIRED_UNLESS_EXEMPT, null, check).deferrable(),
                    createStep("c", 3, LaunchStepDuty.RECOMMENDED, null, check).deferrable());

            // Then
            assertThat(deferrable).containsExactly(false, true, true);
        }

        @Test
        @DisplayName("단계 이름의 모양이 틀리면 만들 수 없다")
        void launchStep_badCode_throws() {
            // Given
            LaunchStepCheck check = LaunchStepStatus::open;

            // When / Then
            assertThatThrownBy(() -> createStep("Bad Code", 1, LaunchStepDuty.RECOMMENDED, null, check))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("LaunchStepStatus 테스트")
    class LaunchStepStatusTest {

        @Test
        @DisplayName("waiting은 상태 글이 없는 기다림이다")
        void waiting_hasNoNote() {
            // When
            LaunchStepStatus status = LaunchStepStatus.waiting();

            // Then
            assertThat(status.state()).isEqualTo(LaunchStepState.WAITING);
            assertThat(status.noteKey()).isNull();
            assertThat(status.noteArguments()).isEmpty();
            assertThat(status.linkId()).isNull();
        }
    }

    @Nested
    @DisplayName("current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("여러 제공자의 단계를 차례 값으로 섞어 보이고, 판정이 실패한 단계는 완료가 아니라 확인하지 못함이다")
        void current_failingCheck_isUnknownAndOrdered() {
            // Given
            LaunchStepDeferralRepository deferrals = mock(LaunchStepDeferralRepository.class);
            when(deferrals.all()).thenReturn(Map.of());
            LaunchStepProvider later = () -> List.of(createStep("later", 300, LaunchStepDuty.REQUIRED, "x", () -> {
                throw new IllegalStateException("판정 실패");
            }));
            LaunchStepProvider earlier = () -> List.of(createStep("first", 100, LaunchStepDuty.RECOMMENDED, "x",
                    LaunchStepStatus::done),
                    createStep("middle", 200, LaunchStepDuty.RECOMMENDED, "x",
                            LaunchStepStatus::open));
            LaunchChecklist checklist = createChecklist(deferrals, later, earlier);

            // When
            List<LaunchChecklist.Evaluated> evaluated = checklist.current();

            // Then
            assertThat(evaluated.stream()
                    .map(item -> item.step()
                            .code() + ":"
                            + item.status()
                                    .state())
                    .toList()).containsExactly("first:DONE", "middle:OPEN", "later:UNKNOWN");
        }

        @Test
        @DisplayName("제공자 하나가 실패해도 다른 제공자의 단계는 보인다")
        void current_failingProvider_keepsOthers() {
            // Given
            LaunchStepDeferralRepository deferrals = mock(LaunchStepDeferralRepository.class);
            when(deferrals.all()).thenReturn(Map.of());
            LaunchStepProvider broken = () -> {
                throw new IllegalStateException("제공자 실패");
            };
            LaunchStepProvider working = () -> List.of(createStep("ok", 100, LaunchStepDuty.RECOMMENDED, "x",
                    LaunchStepStatus::open));
            LaunchChecklist checklist = createChecklist(deferrals, broken, working);

            // When
            List<LaunchChecklist.Evaluated> evaluated = checklist.current();

            // Then
            assertThat(evaluated).hasSize(1);
        }

        @Test
        @DisplayName("끝낸 단계의 미룬 기록은 보이지 않는다")
        void current_doneDeferred_hidesDeferral() {
            // Given
            LaunchStepDeferralRepository deferrals = mock(LaunchStepDeferralRepository.class);
            when(deferrals.all()).thenReturn(Map.of("done", new LaunchStepDeferral(CLOCK.instant(), "관리자")));
            LaunchChecklist checklist = createChecklist(deferrals, () -> List.of(createStep("done", 100,
                    LaunchStepDuty.RECOMMENDED, "x", LaunchStepStatus::done)));

            // When
            LaunchChecklist.Evaluated evaluated = checklist.current()
                    .get(0);

            // Then
            assertThat(evaluated.deferral()).isNull();
        }
    }

    @Nested
    @DisplayName("next 테스트")
    class NextTest {

        @Test
        @DisplayName("다음 할 일은 할 일이고 미루지 않았고 갈 화면이 있는 첫 단계다(기다림·미룸·화면 없음은 건너뛴다)")
        void next_skipsWaitingDeferredAndLinkless() {
            // Given
            LaunchStepDeferralRepository deferrals = mock(LaunchStepDeferralRepository.class);
            when(deferrals.all()).thenReturn(Map.of("deferred", new LaunchStepDeferral(CLOCK.instant(), "관리자")));
            LaunchChecklist checklist = createChecklist(deferrals, () -> List.of(
                    createStep("waiting", 100, LaunchStepDuty.RECOMMENDED, "x", () -> LaunchStepStatus.of(
                            LaunchStepState.WAITING, "test.note")),
                    createStep("deferred", 200, LaunchStepDuty.RECOMMENDED, "x", LaunchStepStatus::open),
                    createStep("linkless", 300, LaunchStepDuty.RECOMMENDED, null, LaunchStepStatus::open),
                    createStep("target", 400, LaunchStepDuty.REQUIRED, "x", LaunchStepStatus::open)));

            // When
            LaunchChecklist.Evaluated next = LaunchChecklist.next(checklist.current());

            // Then
            assertThat(next == null
                    ? null
                    : next.step()
                            .code())
                    .isEqualTo("target");
        }
    }

    @Nested
    @DisplayName("coveredAlertKinds 테스트")
    class CoveredAlertKindsTest {

        private static Set<String> covered(LaunchStepStatus training, LaunchStepStatus other, String... deferredCodes) {
            LaunchStepDeferralRepository deferrals = mock(LaunchStepDeferralRepository.class);
            Map<String, LaunchStepDeferral> deferred = new HashMap<>();
            for (String code : deferredCodes) {
                deferred.put(code, new LaunchStepDeferral(CLOCK.instant(), "김하늘"));
            }
            when(deferrals.all()).thenReturn(deferred);
            return createChecklist(deferrals, () -> List.of(new LaunchStep("plan", 100, LaunchStepDuty.RECOMMENDED,
                    "test.launch.plan", null, "x", List.of(CoreReviewAlertType.INTERNAL_PLAN_MISSING), () -> other),
                    new LaunchStep("training", 200, LaunchStepDuty.RECOMMENDED, "test.launch.training", null, "x",
                            List.of(CoreReviewAlertType.PRIVACY_TRAINING_DUE), () -> training)
                            .withAlertsOutsideList()))
                    .coveredAlertKinds();
        }

        @Test
        @DisplayName("목록 밖에서 알리는 단계는 할 일로 보이는 동안만 알림을 대신한다: 끝냈거나 목록이 접히면 알림이 나온다")
        void coveredAlertKinds_alertsOutsideList_onlyWhileListed() {
            // When
            List<Boolean> covers = List.of(
                    covered(LaunchStepStatus.open(), LaunchStepStatus.open()).contains("privacy-training-due"),
                    covered(LaunchStepStatus.open(), LaunchStepStatus.open(), "training").contains(
                            "privacy-training-due"),
                    covered(LaunchStepStatus.open(), LaunchStepStatus.done(), "training").contains(
                            "privacy-training-due"),
                    covered(LaunchStepStatus.open(), LaunchStepStatus.open(), "training", "plan").contains(
                            "privacy-training-due"),
                    covered(LaunchStepStatus.done(), LaunchStepStatus.open()).contains("privacy-training-due"));

            // Then
            assertThat(covers).containsExactly(true, true, false, false, false);
        }

        @Test
        @DisplayName("다른 단계는 끝냈거나 미뤄도 알림을 대신한다")
        void coveredAlertKinds_otherSteps_always() {
            // When
            List<Boolean> covers = List.of(
                    covered(LaunchStepStatus.open(), LaunchStepStatus.open(), "training", "plan").contains(
                            "internal-plan-missing"),
                    covered(LaunchStepStatus.open(), LaunchStepStatus.done()).contains("internal-plan-missing"));

            // Then
            assertThat(covers).containsExactly(true, true);
        }
    }
}
