package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보취급자 교육 기록 저장 요청. 교육받은 관리자와 관리자 계정이 없는 대상 가운데 하나는 있어야 한다.
 *
 * @param trainedOn
 *            교육한 날짜(한국 시간). 없으면 오늘. 오늘보다 뒤일 수 없다. 계정을 만들기 전의 날짜도 받는다
 * @param accountIds
 *            교육받은 관리자의 계정 id들
 * @param otherAudience
 *            관리자 계정이 없는 대상
 * @param summary
 *            내용 요약
 */
public record PrivacyTrainingRequest(@Nullable LocalDate trainedOn,
        @Nullable @Size(max = 1000) List<@NotNull Long> accountIds,
        @Nullable @Size(max = 500) String otherAudience, @NotBlank @Size(max = 4000) String summary) {
}
