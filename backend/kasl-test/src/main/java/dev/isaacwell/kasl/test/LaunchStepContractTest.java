package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;

/**
 * 사이트 공개 준비 단계({@code LaunchStepProvider})의 계약 테스트. 사이트나 모듈의 테스트가 상속하면 그 앱에 등록된 모든 단계를 본다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class SiteLaunchStepContractTest extends LaunchStepContractTest {
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 단계마다 이름·이유 문구가 한국어와 영어로 있고, 법정 단계는 조문 근거 문구가 두 언어로 있다(근거 없는 단계를 미룰 수 없게 두지 않는다), 갈 화면의 키가 비어 있지 않다, 단계 이름이
 * 겹치지 않는다. 갈 화면의 키가 실제 화면으로 풀리는지는 화면의 테스트가 본다.
 */
public abstract class LaunchStepContractTest {

    private static final Pattern HANGUL = Pattern.compile("[가-힣]");

    /** 초안의 본문에 채울 곳으로 남는 표시. 영어 초안에도 같은 글자로 적히므로 영어 문구가 그대로 옮겨 적는다. */
    private static final String FILL_IN_MARK = "[작성 필요]";

    @Autowired
    private LaunchChecklist checklist;

    @Autowired
    private MessageSource messages;

    @Autowired
    private List<LaunchStepProvider> providers;

    @BeforeEach
    void resetDatabase() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private @Nullable String text(String key, Locale locale) {
        return messages.getMessage(key, null, null, locale);
    }

    private void requireBoth(List<String> problems, String code, String key) {
        String korean = text(key, Locale.KOREAN);
        String english = text(key, Locale.ENGLISH);
        if (korean == null || korean.isBlank()) {
            problems.add(code + ": 한국어 문구 없음 " + key);
        }
        if (english == null || english.isBlank() || HANGUL.matcher(english.replace(FILL_IN_MARK, ""))
                .find()) {
            problems.add(code + ": 영어 문구 없음 " + key);
        }
    }

    @Test
    @DisplayName("모든 단계에 이름·이유 문구가 두 언어로 있고, 법정 단계에는 조문 근거가 있다")
    void launchSteps_messagesAndBasis_present() {
        // Given
        List<LaunchStep> steps = checklist.steps();
        List<String> problems = new ArrayList<>();

        // When
        for (LaunchStep step : steps) {
            requireBoth(problems, step.code(), step.labelKey());
            requireBoth(problems, step.code(), step.reasonKey());
            String basis = step.basisKey();
            if (step.duty()
                    .statutory()) {
                if (basis == null) {
                    problems.add(step.code() + ": 법정 단계인데 근거 없음");
                } else {
                    requireBoth(problems, step.code(), basis);
                }
            }
            String link = step.link();
            if (link != null && link.isBlank()) {
                problems.add(step.code() + ": 갈 화면의 키가 비었음");
            }
        }

        // Then
        assertThat(problems).isEmpty();
    }

    @Test
    @DisplayName("단계 이름이 겹치지 않는다")
    void launchSteps_codes_unique() {
        // Given
        List<String> codes = new ArrayList<>();

        // When
        for (LaunchStepProvider provider : providers) {
            for (LaunchStep step : provider.launchSteps()) {
                codes.add(step.code());
            }
        }

        // Then
        assertThat(codes).doesNotHaveDuplicates()
                .isNotEmpty();
    }
}
