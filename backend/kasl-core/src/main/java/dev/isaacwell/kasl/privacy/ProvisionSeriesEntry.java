package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 정기 제공의 회차 하나.
 *
 * @param id
 *            대장 행 id
 * @param providedOn
 *            제공한 날
 */
@ModuleApi
public record ProvisionSeriesEntry(long id, @Nullable LocalDate providedOn) {
}
