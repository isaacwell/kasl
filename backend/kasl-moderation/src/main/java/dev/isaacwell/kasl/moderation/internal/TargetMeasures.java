package dev.isaacwell.kasl.moderation.internal;

import java.util.Map;
import java.time.Clock;
import dev.isaacwell.kasl.moderation.ObjectionStatus;
import dev.isaacwell.kasl.moderation.AuthorDisclosure;
import dev.isaacwell.kasl.moderation.AuthorMeasure;
import dev.isaacwell.kasl.moderation.MeasureGround;
import dev.isaacwell.kasl.moderation.MeasureState;
import dev.isaacwell.kasl.moderation.ReportReason;
import dev.isaacwell.kasl.moderation.TargetMeasure;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 글 하나에 한 조치의 조회. 게시자에게 표시해도 되는 범위를 조회할 때마다 다시 정한다({@link Reports}가 조치할 때 정하는 기준과 같다).
 */
final class TargetMeasures {

    private final JdbcClient jdbcClient;

    private final ReportObjections objections;

    private final Clock clock;

    TargetMeasures(JdbcClient jdbcClient, ReportObjections objections, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.objections = objections;
        this.clock = clock;
    }

    /**
     * 차단했거나 삭제했거나 해제한 신고(최근 것부터). 접수만 했거나 조치하지 않기로 한 신고는 조치가 아니므로 없다.
     */
    List<TargetMeasure> of(String targetType, long targetId) {
        return rows(targetType, targetId).stream()
                .map(Row::measure)
                .toList();
    }

    /**
     * 게시자에게 표시해도 되는 조치(최근 것부터). 사실만 알리는 조치가 진행 중이면 그 사실 하나만 돌려준다: 다른 조치를 나란히 표시하면 신고가 여러 건이라는 것이 드러난다.
     */
    List<AuthorMeasure> forAuthor(String targetType, long targetId) {
        List<Row> rows = rows(targetType, targetId);
        Map<Long, ObjectionStatus> statuses = rows.isEmpty()
                ? Map.of()
                : objections.statuses(targetType, targetId, clock.instant());
        List<TargetMeasure> hidden = rows.stream()
                .map(Row::measure)
                .filter(measure -> measure.endedAt() == null
                        && measure.disclosure() == AuthorDisclosure.HIDDEN_FACT_ONLY)
                .toList();
        if (!hidden.isEmpty()) {
            Instant since = hidden.stream()
                    .map(TargetMeasure::startedAt)
                    .filter(Objects::nonNull)
                    .min(Instant::compareTo)
                    .orElse(null);
            return List.of(new AuthorMeasure(MeasureState.BLOCK, since, null, null, true, true, hiddenObjection(rows,
                    statuses), null));
        }
        return rows.stream()
                .map(row -> authorMeasure(row, statuses.get(row.measure()
                        .reportId())))
                .toList();
    }

    /** 진행 중인 조치를 하나로 표시할 때의 의견 상태: 제출할 수 있으면 그것, 아니면 진행 중인 조치 가운데 가장 최근 의견의 상태다. */
    private static @Nullable ObjectionStatus hiddenObjection(List<Row> rows, Map<Long, ObjectionStatus> statuses) {
        if (statuses.containsValue(ObjectionStatus.AVAILABLE)) {
            return ObjectionStatus.AVAILABLE;
        }
        return rows.stream()
                .filter(row -> row.measure()
                        .endedAt() == null)
                .map(row -> statuses.get(row.measure()
                        .reportId()))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private static AuthorMeasure authorMeasure(Row row, @Nullable ObjectionStatus objection) {
        TargetMeasure measure = row.measure();
        boolean factOnly = measure.disclosure() == AuthorDisclosure.HIDDEN_FACT_ONLY;
        return new AuthorMeasure(measure.state(), measure.startedAt(), measure
                .disclosure() == AuthorDisclosure.DISCLOSED ? measure.until() : null, measure.endedAt(), factOnly,
                measure.disclosure() != AuthorDisclosure.NOT_NOTIFIED, objection, factOnly ? null : row.legalBasis());
    }

    private List<Row> rows(String targetType, long targetId) {
        return jdbcClient.sql("""
                SELECT r.id, r.origin, r.reason, r.illegal, r.status, r.measure_until, r.blocked_at, r.handled_at,
                       r.agency_name, r.personal_channel, r.legal_request_id, r.author_hide_notice, l.basis,
                       l.notify_author,
                       EXISTS (SELECT 1 FROM kasl.report o
                                WHERE o.target_type = r.target_type AND o.target_id = r.target_id
                                  AND o.status IN ('OPEN', 'BLOCKED') AND o.illegal) AS pending_illegal
                  FROM kasl.report r
                  LEFT JOIN kasl.legal_request l ON l.id = r.legal_request_id
                 WHERE r.target_type = :type AND r.target_id = :targetId
                   AND r.status IN ('BLOCKED', 'REMOVED', 'RESTORED')
                 ORDER BY r.id DESC
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query(TargetMeasures::row)
                .list();
    }

    private static Row row(ResultSet result, int rowNumber) throws SQLException {
        boolean illegal = result.getBoolean("illegal");
        String status = String.valueOf(result.getString("status"));
        Instant until = instant(result.getTimestamp("measure_until"));
        Instant blockedAt = instant(result.getTimestamp("blocked_at"));
        Instant handledAt = instant(result.getTimestamp("handled_at"));
        MeasureState state = switch (status) {
            case "REMOVED" -> MeasureState.REMOVED;
            case "RESTORED" -> MeasureState.RELEASED;
            default -> until == null ? MeasureState.BLOCK : MeasureState.TEMPORARY_BLOCK;
        };
        boolean ended = state == MeasureState.REMOVED || state == MeasureState.RELEASED;
        boolean legal = result.getObject("legal_request_id") != null;
        MeasureGround ground = MeasureGround.REPORT;
        if (legal) {
            ground = MeasureGround.LEGAL_REQUEST;
        } else if (Reports.ReportOrigin.OPERATOR.name()
                .equals(result.getString("origin"))) {
            ground = MeasureGround.OPERATOR;
        } else if (result.getString("agency_name") != null || result.getString("personal_channel") != null) {
            ground = MeasureGround.REQUEST;
        }
        AuthorDisclosure disclosure = AuthorDisclosure.DISCLOSED;
        if (illegal || result.getBoolean("pending_illegal")) {
            disclosure = AuthorDisclosure.HIDDEN_FACT_ONLY;
        } else if (legal
                ? Boolean.FALSE.equals(result.getObject("notify_author", Boolean.class))
                : Reports.AuthorMail.NOT_SENT.name()
                        .equals(result.getString("author_hide_notice"))) {
            // 법적 요청이 아닌 신고에서 알리지 않은 것은 알리지 않기로 한 법적 요청을 복원한 뒤 다시 적용하면서 만든 신고뿐이다
            disclosure = AuthorDisclosure.NOT_NOTIFIED;
        }
        TargetMeasure measure = new TargetMeasure(result.getLong("id"), ground, ReportReason.valueOf(result.getString(
                "reason")), illegal, state, blockedAt == null && state == MeasureState.REMOVED ? handledAt : blockedAt,
                until, ended ? handledAt : null, disclosure);
        return new Row(measure, result.getString("basis"));
    }

    private static @Nullable Instant instant(@Nullable Timestamp stored) {
        return stored == null ? null : stored.toInstant();
    }

    private record Row(TargetMeasure measure, @Nullable String legalBasis) {
    }
}
