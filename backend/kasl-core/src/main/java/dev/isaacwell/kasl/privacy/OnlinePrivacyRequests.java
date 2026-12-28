package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 홈페이지로 받고 본인 확인 전인 요구.
 *
 * @param count
 *            수
 * @param earliestDue
 *            가장 이른 기한
 */
@ModuleApi
public record OnlinePrivacyRequests(int count, @Nullable LocalDate earliestDue) {
}
