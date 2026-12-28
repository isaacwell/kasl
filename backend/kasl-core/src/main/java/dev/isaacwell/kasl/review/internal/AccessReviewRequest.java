package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 접속기록 점검 저장 요청. 이상 징후 건수는 받지 않는다: 서버가 점검 기간으로 다시 계산해 저장한다.
 *
 * @param from
 *            점검 기간의 시작. 없으면 앞서 점검한 기간의 끝(처음이면 첫 관리자 계정을 만든 때)
 * @param to
 *            점검 기간의 끝. 없으면 지금
 * @param opinion
 *            의견(예: "이상 없음")
 * @param serverAccessChecked
 *            서버 접속기록(SSH·sudo)을 운영 보고로 확인했는지. 앱은 서버 접속기록을 읽지 않으므로 표시만 받는다
 */
public record AccessReviewRequest(@Nullable Instant from, @Nullable Instant to,
        @NotBlank @Size(max = AccessReviewRequest.MAX_OPINION_LENGTH) String opinion, boolean serverAccessChecked) {

    /** 의견의 글자 수 상한. */
    public static final int MAX_OPINION_LENGTH = 2000;
}
