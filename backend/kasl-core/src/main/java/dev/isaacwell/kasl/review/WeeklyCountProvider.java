package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.util.List;

/**
 * 대시보드의 "이번 주" 숫자를 내놓는 자리. 코어와 선택 모듈이 빈으로 등록하면 대시보드 요약 API({@code /api/admin/dashboard/weekly-counts})가 모은다.
 *
 * <pre>
 * &#64;Bean
 * WeeklyCountProvider memberWeeklyCounts(Members members) {
 *     return (admin, since) -&gt; admin.has("members", PermissionAction.VIEW)
 *             ? List.of(new WeeklyCount("members-joined", "kasl.member.dashboard.joined", members.joinedSince(since),
 *                     "members"))
 *             : List.of();
 * }
 * </pre>
 *
 * <p>
 * <b>권한을 제공자가 본다</b>: 그 관리자가 볼 수 있는 메뉴의 숫자만 준다(볼 수 없으면 빈 목록). 숫자는 건수 하나뿐이다: 이름·내용 같은 개인정보를 싣지 않는다(그래서 개인정보 열람 기록도 남지
 * 않는다). 대시보드를 열 때마다 불리므로 색인을 타는 세기 한 번으로 끝낸다.
 */
@FunctionalInterface
@ModuleApi
public interface WeeklyCountProvider {

    /**
     * 그 관리자가 볼 수 있는 이번 주 숫자.
     *
     * @param admin
     *            대시보드를 연 관리자
     * @param since
     *            이번 주의 시작(한국 시간 월요일 0시)
     */
    List<WeeklyCount> weeklyCounts(AdminPrincipal admin, Instant since);
}
