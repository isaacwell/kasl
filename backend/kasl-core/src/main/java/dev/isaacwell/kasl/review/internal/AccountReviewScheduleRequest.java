package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 정기 권한 점검 날짜의 변경 요청.
 *
 * @param dates
 *            날짜들({@code MM-dd}, 한국 시간). 2월 29일은 쓸 수 없다. 비우면 yaml의 기본값으로 돌아간다
 * @param reason
 *            바꾸는 사유(선택). 감사 로그에 남는다
 * @param version
 *            화면이 읽은 버전. 그 사이에 다른 사람이 바꿨으면 409다. 확인하지 않으려면 보내지 않는다
 */
public record AccountReviewScheduleRequest(@NotNull List<@NotNull String> dates,
        @Size(max = 500) @Nullable String reason, @Nullable Long version) {
}
