package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditLogQuery;
import java.util.Collection;
import java.util.Map;

/**
 * 감사 로그 조회가 점검 영역에서 받는 것: 근무 시간 외의 기준과 기록마다의 확인 상태. 점검 영역({@code review})이 빈으로 내놓는다. 감사 영역이 점검 영역에 의존하지 않게 이 인터페이스를 둔다.
 */
public interface AuditCheckSupport {

    /**
     * 지금의 근무 시간 외 기준(근무 시간, 주말, 공휴일과 사이트가 더한 휴무일).
     */
    AuditLogQuery.OffHours offHours();

    /**
     * 기록마다의 확인 상태. 확인 결과도 요청도 없는 기록은 결과에 없다.
     */
    Map<Long, AuditCheckSummary> summaries(Collection<Long> auditLogIds);
}
