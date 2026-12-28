package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 승인 기록. 실제 결재는 고객사의 내부 절차이고, 여기에는 그 결과만 적는다.
 *
 * @param name
 *            승인자 이름
 * @param title
 *            승인자 직위
 * @param approvedOn
 *            승인일
 * @param reference
 *            결재 문서 번호. 없으면 {@code null}
 */
@ModuleApi
public record PolicyApproval(String name, @Nullable String title, LocalDate approvedOn, @Nullable String reference) {
}
