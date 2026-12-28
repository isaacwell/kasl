package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보 이용·제공 내역 통지 기록 저장 요청 (개인정보 보호법 제20조의2). 회원 메일 경로처럼 KASL이 보낸 통지는 그 경로가 적고, 이 요청은 관리자가 KASL 밖에서 한 통지(서면·문자·폼 제출자에게
 * 직접 보낸 메일 등)를 적는다.
 *
 * @param noticedOn
 *            통지한 날(한국 시간). 없으면 오늘. 오늘보다 뒤일 수 없다
 * @param method
 *            통지 방법(꼭 있다)
 * @param recipientCount
 *            통지한 정보주체의 수
 * @param summary
 *            내용 요약(누구에게 무엇을 알렸는지)
 */
@ModuleApi
public record UsageNoticeRequest(@Nullable LocalDate noticedOn, @Nullable UsageNoticeMethod method,
        @Min(0) @Max(100_000_000) int recipientCount, @NotBlank @Size(max = 4000) String summary) {
}
