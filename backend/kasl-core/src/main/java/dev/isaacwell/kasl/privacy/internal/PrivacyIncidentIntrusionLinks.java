package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.intrusion.internal.PrivacyIncidentLinks;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Answer;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 이미 있는 유출 사고를 침해사고 기록에 연결한다. 연결하면 침해사고 신고는 침해사고 기록에서만 관리하므로 유출 사고의 침해사고 신고 값을 비우고, 비운 값을 부른 쪽에 돌려준다.
 */
public class PrivacyIncidentIntrusionLinks implements PrivacyIncidentLinks {

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param auditLog
     *            감사 로그
     */
    public PrivacyIncidentIntrusionLinks(JdbcClient jdbcClient, AuditLog auditLog) {
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
    }

    @Override
    public ClearedReport link(long privacyIncidentId, long version, long intrusionIncidentId, String updatedByName,
            Instant now) {
        Row row = jdbcClient.sql("""
                SELECT status, external_intrusion, intrusion_incident_id, intrusion_report_status,
                       intrusion_reported_at, intrusion_report_note, late_reason, version
                  FROM kasl.privacy_incident
                 WHERE id = :id
                   FOR UPDATE
                """)
                .param("id", privacyIncidentId)
                .query((result, index) -> {
                    String report = result.getString("intrusion_report_status");
                    return new Row(IncidentStatus.valueOf(result.getString("status")), Answer.valueOf(result.getString(
                            "external_intrusion")), PrivacyRows.id(result, "intrusion_incident_id") != null,
                            result.getLong("version"), new ClearedReport(report == null
                                    ? null
                                    : IntrusionReportStatus.valueOf(report),
                                    PrivacyRows.instant(result,
                                            "intrusion_reported_at"),
                                    result.getString("intrusion_report_note"), result.getString("late_reason")));
                })
                .optional()
                .orElseThrow(NotFoundException::new);
        if (row.status() != IncidentStatus.OPEN) {
            throw new ConflictException("kasl.privacy.error.incident-closed");
        }
        if (row.linked()) {
            throw new ConflictException("kasl.privacy.error.intrusion-linked");
        }
        if (row.version() != version) {
            throw new ConflictException();
        }
        if (row.external() == Answer.NO) {
            throw new ConflictException("kasl.privacy.error.intrusion-link-not-external");
        }
        jdbcClient.sql("""
                UPDATE kasl.privacy_incident
                   SET intrusion_incident_id = :intrusion, intrusion_report_status = NULL,
                       intrusion_reported_at = NULL, intrusion_report_note = NULL, updated_by_name = :byName,
                       updated_at = :now, version = version + 1
                 WHERE id = :id
                """)
                .param("intrusion", intrusionIncidentId)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", privacyIncidentId)
                .update();
        ClearedReport report = row.report();
        auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_INTRUSION_LINK)
                .target(PrivacyFeature.INCIDENT_TYPE, privacyIncidentId)
                .detail("intrusion_incident", intrusionIncidentId)
                .detail("cleared_report_status", report.status() == null
                        ? null
                        : report.status()
                                .name())
                .detail("cleared_reported_at", report.reportedAt() == null
                        ? null
                        : report.reportedAt()
                                .toString())
                .build());
        return report;
    }

    private record Row(IncidentStatus status, Answer external, boolean linked, long version, ClearedReport report) {
    }
}
