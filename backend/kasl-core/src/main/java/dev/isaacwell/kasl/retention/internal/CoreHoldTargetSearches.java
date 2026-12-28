package dev.isaacwell.kasl.retention.internal;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 코어 영역의 보류 대상 찾기.
 */
public final class CoreHoldTargetSearches {

    private CoreHoldTargetSearches() {
    }

    /** 정보주체 요구: 요구한 사람의 이름·연락처, 정보주체 참조로 찾는다. 접수일, 처리했는지와 연락처를 함께 보인다. */
    public static SqlHoldTargetSearch privacyRequests(JdbcClient jdbcClient) {
        return new SqlHoldTargetSearch(jdbcClient, """
                SELECT id, requester_name AS label, received_on AS date,
                       CASE WHEN closed_at IS NULL THEN 'kasl.retention.target.status.OPEN'
                            ELSE 'kasl.retention.target.status.CLOSED' END AS status,
                       requester_contact AS detail
                  FROM kasl.privacy_request
                 WHERE requester_name ILIKE :pattern ESCAPE '\\' OR requester_contact ILIKE :pattern ESCAPE '\\'
                    OR subject_ref ILIKE :pattern ESCAPE '\\' OR id = :id
                """);
    }

    /** 유출 사고: 제목으로 찾는다. 안 날과 처리했는지를 함께 보인다. */
    public static SqlHoldTargetSearch privacyIncidents(JdbcClient jdbcClient) {
        return new SqlHoldTargetSearch(jdbcClient, """
                SELECT id, title AS label, known_at AS date, 'kasl.retention.target.status.' || status AS status
                  FROM kasl.privacy_incident
                 WHERE title ILIKE :pattern ESCAPE '\\' OR id = :id
                """);
    }

    /** 제공 대장: 받는 곳, 요청한 곳, 목적으로 찾는다. 제공일(없으면 요청일), 제공했는지와 목적을 함께 보인다. */
    public static SqlHoldTargetSearch privacyProvisions(JdbcClient jdbcClient) {
        return new SqlHoldTargetSearch(jdbcClient, """
                SELECT id, recipient_org AS label, coalesce(provided_on, requested_on) AS date,
                       'kasl.privacy.provision.status.' || status AS status, purpose AS detail
                  FROM kasl.privacy_provision
                 WHERE recipient_org ILIKE :pattern ESCAPE '\\' OR requester ILIKE :pattern ESCAPE '\\'
                    OR purpose ILIKE :pattern ESCAPE '\\' OR id = :id
                """);
    }

    /** 폼 제출: 입력한 값(이름, 이메일 등)으로 찾는다. 폼 이름, 접수일, 처리 상태와 입력한 값의 앞부분을 보인다. */
    public static SqlHoldTargetSearch formSubmissions(JdbcClient jdbcClient) {
        return new SqlHoldTargetSearch(jdbcClient, """
                SELECT s.id, s.form_key AS label, s.created_at AS date,
                       'kasl.privacy.subjects.status.form-submission.' || s.status AS status,
                       (SELECT string_agg(v.value, ' · ') FROM jsonb_each_text(s.field_values) v) AS detail
                  FROM kasl.form_submission s
                 WHERE s.field_values::text ILIKE :pattern ESCAPE '\\' OR s.id = :id
                """);
    }
}
