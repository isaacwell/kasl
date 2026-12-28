import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { hasFeature } from '../auth/permissions.ts';
import { TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { PageHeader, WhenSettled } from '../parts.tsx';
import { AccountSafety, DashboardSummary, RecentActivityPanel } from '../review/Dashboard.tsx';
import { LaunchChecklist } from '../review/LaunchChecklist.tsx';
import {
  BlockedSchedules,
  ImageSlotChanges,
  OperatorTasks,
  ReviewAlerts,
} from '../review/ReviewAlerts.tsx';
import { useManageApi } from './manage-api.ts';
import { ROLES_PATH } from './RoleListPage.tsx';

/**
 * 최고관리자에게 "역할에 배정되지 않은 메뉴"를 알린다.
 * 새 메뉴는 어느 역할에도 저절로 붙지 않으므로, 최고관리자가 역할 편집에서 직접 줘야 한다.
 *
 * 대시보드용 API(`/api/admin/dashboard/unassigned-menus`)는 재인증을 요구하지 않으므로 대시보드를 열 때 바로 보인다.
 */
export function UnassignedMenusReminder() {
  const t = useKaslAdminT();
  const { me } = useAuth();
  const api = useManageApi();
  const allowed = hasFeature(me, 'roles');
  const unassigned = useQuery({
    queryKey: ['kasl', 'admin', 'dashboard', 'unassigned-menus'],
    queryFn: ({ signal }) => api.unassignedMenus(signal),
    enabled: allowed,
    retry: false,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });
  if (!allowed || unassigned.data === undefined || unassigned.data.length === 0) return null;
  const names = unassigned.data.map((menu) => menu.label);
  return (
    <section aria-label={t('kasl.roles.unassigned.title')} className="mb-6">
      <Notice tone="warning" title={t('kasl.roles.unassigned.title')}>
        {t('kasl.roles.unassigned.body', { menus: names.join(', ') })}{' '}
        <TextLink to={ROLES_PATH}>{t('kasl.roles.title')}</TextLink>
      </Notice>
    </section>
  );
}

/**
 * 대시보드의 내용. 사이트의 대시보드도 맨 위에 이것을 둔다. 위에서부터:
 *
 * 1. 숫자 카드: 처리할 일, 기한 임박, 이번 주(볼 수 있는 메뉴의 새 접수·가입·신고·댓글)
 * 1-1. 사이트 공개 준비(최고관리자): 공개 전에 끝낼 일을 서버가 정한 차례대로. 모두 끝내면 그리지 않는다
 * 2. 할 일: 점검 알림과 처리 기한을 한 목록에(앞의 몇 건, 나머지는 [모두 보기]), 이번 로그인의 진행 정도
 * 3. 할 일에 딸린 안내: 역할에 배정되지 않은 메뉴(최고관리자), 예약 공개 실패, 바뀐 이미지 슬롯(최고관리자)
 * 4. 최근 활동(최고관리자, 감사 로그로 잇는다). 바로 가기 구역은 두지 않는다(메뉴와 겹친다)
 * 5. 계정 안전: 패스키 수와 복구용 이메일
 * 6. 운영자 정기 작업(최고관리자): 한 줄 상태와 접힌 표
 *
 * 처음부터 배치 안에 있는 자리이고 저절로 뜨는 띠가 아니다. 권한에 따라 볼 수 없는 구역은 그리지 않는다.
 *
 * 구역마다 따로 불러오고 받기 전에는 그리지 않으므로, 늦게 온 구역이 아래의 [지금 처리]·[나중에]·링크를 민다. 주 조회가
 * 없는 화면이라 마운트 때부터 구역의 첫 응답이 모두 올 때까지 불러오는 중을 보이고 한 번에 보인다
 */
export function DashboardOverview() {
  const settled = useFirstLoadsSettled(true);
  return (
    <WhenSettled settled={settled}>
      <DashboardSummary />
      <LaunchChecklist />
      <ReviewAlerts />
      <UnassignedMenusReminder />
      <BlockedSchedules />
      <ImageSlotChanges />
      <div className="mb-8">
        <RecentActivityPanel />
      </div>
      <AccountSafety />
      <OperatorTasks />
    </WhenSettled>
  );
}

/**
 * 기본 대시보드: 제목과 대시보드의 내용(`DashboardOverview`)만 있다. 사이트가 자기 대시보드를 주지 않았을 때 쓴다.
 */
export function DefaultDashboard() {
  const t = useKaslAdminT();
  return (
    <>
      <PageHeader
        title={t('kasl.admin.dashboard.title')}
        description={t('kasl.admin.dashboard.description')}
      />
      <DashboardOverview />
    </>
  );
}
