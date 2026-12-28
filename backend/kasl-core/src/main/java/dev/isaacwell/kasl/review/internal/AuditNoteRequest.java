package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 글 하나만 받는 요청: 사유 확인(소명) 요청의 내용, 요청받은 관리자의 소명.
 *
 * @param note
 *            요청 내용이나 소명
 */
public record AuditNoteRequest(@NotBlank @Size(max = AuditCheckRequest.MAX_NOTE_LENGTH) String note) {
}
