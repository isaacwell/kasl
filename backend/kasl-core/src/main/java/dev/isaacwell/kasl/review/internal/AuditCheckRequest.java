package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditCheckFollowUp;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 감사 기록 하나의 확인 결과.
 *
 * @param verdict
 *            판단
 * @param note
 *            확인한 내용: 누구에게 어떻게 확인했는지
 * @param followUps
 *            후속 조치. 판단이 "확인 중"이 아니면 하나 이상 고른다. "없음"은 혼자만 고른다
 * @param followUpOther
 *            "기타"를 골랐을 때 그 내용
 */
public record AuditCheckRequest(@NotNull AuditCheckVerdict verdict,
        @NotBlank @Size(max = AuditCheckRequest.MAX_NOTE_LENGTH) String note,
        @Nullable List<AuditCheckFollowUp> followUps,
        @Nullable @Size(max = AuditCheckRequest.MAX_OTHER_LENGTH) String followUpOther) {

    /** 확인한 내용·요청·소명의 글자 수 상한. */
    public static final int MAX_NOTE_LENGTH = 4000;

    /** "기타" 후속 조치의 글자 수 상한. */
    public static final int MAX_OTHER_LENGTH = 500;
}
