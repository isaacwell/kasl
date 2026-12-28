package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.LocalDate;
import java.time.Period;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보·기록 내려받기의 기간. 첫날과 끝날(한국 시간, 둘 다 포함)이 꼭 있고, 한 번에 {@link #MAX_LENGTH}(1년)까지다.
 *
 * <p>
 * 기간이 없으면 쌓인 기록 전체가 한 파일에 담겨, 한 번의 내려받기로 나가는 개인정보가 늘고 서버가 큰 파일을 메모리에 만든다. 더 긴 기간이 필요하면 1년씩 나눠 받는다(나눠 받은 것도 내려받을 때마다 사유와
 * 함께 감사 로그에 남는다). 화면은 기본 기간을 미리 채워 두고 같은 한도를 안내한다.
 *
 * <pre>
 * ExportPeriod period = ExportPeriod.of(from, to);
 * </pre>
 *
 * @param from
 *            첫날(포함)
 * @param to
 *            끝날(포함)
 */
@ModuleApi
public record ExportPeriod(LocalDate from, LocalDate to) {

    /** 한 번에 내려받을 수 있는 가장 긴 기간. 첫날부터 1년 뒤의 전날까지다(예: 2026-01-01 ~ 2026-12-31). */
    public static final Period MAX_LENGTH = Period.ofYears(1);

    /**
     * 받은 날짜를 검사해 기간을 만든다.
     *
     * @throws InvalidInputException
     *             첫날이나 끝날이 없거나(필드 {@code from}·{@code to}), 첫날이 끝날보다 뒤이거나, 1년보다 길 때(필드 {@code to})
     */
    public static ExportPeriod of(@Nullable LocalDate from, @Nullable LocalDate to) {
        if (from == null) {
            throw InvalidInputException.of("from", "kasl.audit.export.error.from-required");
        }
        if (to == null) {
            throw InvalidInputException.of("to", "kasl.audit.export.error.to-required");
        }
        if (from.isAfter(to)) {
            throw InvalidInputException.of("to", "kasl.audit.export.error.period-order");
        }
        if (!to.isBefore(from.plus(MAX_LENGTH))) {
            throw InvalidInputException.of("to", "kasl.audit.export.error.period-too-long", from.plus(MAX_LENGTH)
                    .minusDays(1));
        }
        return new ExportPeriod(from, to);
    }
}
