package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 등록 화면에서 신고를 신고 내용·위치·요청 기관으로 찾는다. 신고된 위치(주소), 접수일, 처리 상태와 신고 내용 앞부분을 보인다. 신고인의 연락처는 암호문이라 찾지 않는다.
 */
public final class ReportHoldTargetSearch {

    private ReportHoldTargetSearch() {
    }

    /** 신고를 찾는 방법. */
    public static RetentionHoldTargetSearch create(JdbcClient jdbcClient) {
        return RetentionHoldTargetSearch.sql(jdbcClient,
                """
                        SELECT id, location AS label, created_at AS date, 'kasl.report.export.status.' || status AS status, detail
                          FROM kasl.report
                         WHERE detail ILIKE :pattern ESCAPE '\\' OR location ILIKE :pattern ESCAPE '\\'
                            OR agency_name ILIKE :pattern ESCAPE '\\' OR id = :id
                        """);
    }
}
