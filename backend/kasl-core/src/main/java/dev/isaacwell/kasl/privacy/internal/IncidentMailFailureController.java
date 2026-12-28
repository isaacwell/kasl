package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.PersonalDataAuditAction;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.internal.IncidentMailFailures.FailedRecipients;
import dev.isaacwell.kasl.privacy.internal.IncidentMailFailures.FailedRecord;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 유출 통지의 이메일을 전송하지 못한 사람을 보는 API. 유출 사고와 같이 최고관리자 전용이고 재인증이 필요하다. 보인 사람은 개인정보 접속기록에 남긴다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class IncidentMailFailureController {

    /** 접속기록의 대상: 유출 사고 화면. */
    private static final String TARGET = "privacy-incidents";

    private final Supplier<@Nullable IncidentMailFailures> failures;

    private final AuditLog auditLog;

    /**
     * @param failures
     *            전송하지 못한 사람 찾기. 메일 발송이 없는 구성이면 {@code null}을 준다
     * @param auditLog
     *            감사 로그
     */
    public IncidentMailFailureController(Supplier<@Nullable IncidentMailFailures> failures, AuditLog auditLog) {
        this.failures = failures;
        this.auditLog = auditLog;
    }

    /** 그 통지의 이메일을 끝내 전송하지 못한 사람. 종결한 사고에서도 본다. */
    @GetMapping(PrivacyIncidentController.BASE + "/{id}/notices/{noticeId}/failed-recipients")
    FailedRecipients failedRecipients(@PathVariable long id, @PathVariable long noticeId, PageRequestParams page,
            HttpServletRequest request) {
        IncidentMailFailures found = failures.get();
        if (found == null) {
            throw new NotFoundException();
        }
        FailedRecipients recipients = found.find(id, noticeId, page);
        recordShown(recipients, request);
        return recipients;
    }

    /** 응답보다 먼저 적는다. 기록하지 못하면 응답도 실패한다. */
    private void recordShown(FailedRecipients recipients, HttpServletRequest request) {
        List<String> refs = recipients.people()
                .items()
                .stream()
                .flatMap(person -> person.records()
                        .stream())
                .map(FailedRecord::ref)
                .toList();
        for (int start = 0; start < refs.size(); start += PrivacyFeature.SUBJECTS_PER_RECORD) {
            List<String> chunk = refs.subList(start, Math.min(start + PrivacyFeature.SUBJECTS_PER_RECORD, refs
                    .size()));
            auditLog.recordInNewTransaction(AuditEntry.builder(PersonalDataAuditAction.LIST)
                    .target(TARGET, null)
                    .subjectRef(String.join(",", chunk))
                    .detail("path", RequestPaths.of(request))
                    .detail("page", recipients.people()
                            .page())
                    .detail("totalItems", recipients.people()
                            .totalItems())
                    .detail("count", chunk.size())
                    .build());
        }
    }
}
