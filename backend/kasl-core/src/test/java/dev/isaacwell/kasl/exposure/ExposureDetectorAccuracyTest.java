package dev.isaacwell.kasl.exposure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 노출 검사기의 종류별 오탐·미탐을 잰다. 테스트 자료는 {@code src/test/resources/exposure/accuracy-cases.tsv}이고 결과는 테스트 출력에 한 줄씩 남긴다(값은 남기지
 * 않고 건수만).
 *
 * <p>
 * 기준은 미탐 0, 오탐 0이다. 규칙을 바꿔 미탐이나 오탐이 생기면 자료와 기준을 함께 다시 본다.
 */
class ExposureDetectorAccuracyTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC);

    private record Case(Set<ExposureKind> expected, String text) {
    }

    private record Measure(Map<ExposureKind, Integer> missed, Map<ExposureKind, Integer> falseFound,
            Map<ExposureKind, Integer> positives, int negatives) {
    }

    private static List<Case> createCases() throws IOException {
        List<Case> cases = new ArrayList<>();
        try (InputStream input = Objects.requireNonNull(
                ExposureDetectorAccuracyTest.class.getResourceAsStream("/exposure/accuracy-cases.tsv"))) {
            for (String line : new String(input.readAllBytes(), StandardCharsets.UTF_8).split("\n", -1)) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                int tab = line.indexOf('\t');
                String label = line.substring(0, tab);
                Set<ExposureKind> expected = label.equals("NONE")
                        ? EnumSet.noneOf(ExposureKind.class)
                        : EnumSet.of(ExposureKind.valueOf(label));
                cases.add(new Case(expected, line.substring(tab + 1)));
            }
        }
        return cases;
    }

    private static Measure measure(List<Case> cases) {
        ExposureDetector detector = new ExposureDetector(CLOCK);
        Map<ExposureKind, Integer> missed = new EnumMap<>(ExposureKind.class);
        Map<ExposureKind, Integer> falseFound = new EnumMap<>(ExposureKind.class);
        Map<ExposureKind, Integer> positives = new EnumMap<>(ExposureKind.class);
        int negatives = 0;
        for (Case item : cases) {
            Set<ExposureKind> found = EnumSet.noneOf(ExposureKind.class);
            for (ExposureFinding finding : detector.detect("body", item.text(), Set.of())) {
                found.add(finding.kind());
            }
            if (item.expected()
                    .isEmpty()) {
                negatives++;
            }
            for (ExposureKind kind : item.expected()) {
                positives.merge(kind, 1, Integer::sum);
                if (!found.contains(kind)) {
                    missed.merge(kind, 1, Integer::sum);
                }
            }
            for (ExposureKind kind : found) {
                if (!item.expected()
                        .contains(kind)) {
                    falseFound.merge(kind, 1, Integer::sum);
                }
            }
        }
        return new Measure(missed, falseFound, positives, negatives);
    }

    @Nested
    @DisplayName("detect 테스트")
    class DetectTest {

        @Test
        @DisplayName("테스트 자료에서 종류별 미탐이 없다")
        void detect_accuracyCases_missesNothing() throws IOException {
            // Given
            List<Case> cases = createCases();

            // When
            Measure measure = measure(cases);

            // Then
            System.out.println("노출 검사 정확도: 양성 " + measure.positives() + ", 음성 " + measure.negatives() + "줄, 미탐 "
                    + measure.missed() + ", 오탐 " + measure.falseFound());
            assertThat(measure.missed()).isEmpty();
        }

        @Test
        @DisplayName("테스트 자료에서 종류별 오탐이 없다(실제 공지 문장의 날짜·번호·안내를 올리지 않는다)")
        void detect_accuracyCases_noFalsePositives() throws IOException {
            // Given
            List<Case> cases = createCases();

            // When
            Measure measure = measure(cases);

            // Then
            assertThat(measure.falseFound()).isEmpty();
        }
    }
}
