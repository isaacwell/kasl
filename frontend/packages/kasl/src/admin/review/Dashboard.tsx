import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { VisuallyHidden } from '../../headless/a11y/VisuallyHidden.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AUDIT_LOGS_PATH } from '../audit/audit-api.ts';
import { ACCOUNT_PATH, useMe } from '../auth/AuthProvider.tsx';
import { ACCOUNT_TAB, AccountReminders, accountReminders } from '../auth/pages.tsx';
import { tabPath } from '../tab-param.ts';
import { Button, TextLink } from '../Button.tsx';
import { dashboardLinkPath, isDueSoon, useDashboardAlertsQuery } from './ReviewAlerts.tsx';
import { openLaunchSteps, useLaunchChecklistQuery } from './LaunchChecklist.tsx';
import { RECENT_ACTIVITY_URL, WEEKLY_COUNTS_URL, useReviewApi } from './review-api.ts';

// 다시 시도는 전역 기본값(연결 문제와 5xx만 한 번 더)을 따른다
const DASHBOARD_QUERY = {
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
} as const;

const CARD = 'border-line rounded-card bg-surface flex flex-col gap-1 border p-4';

/**
 * 대시보드 맨 위의 숫자 카드: 처리할 일, 기한 임박, 이번 주.
 *
 * - 처리할 일·기한 임박은 할 일 목록(점검 알림)과 같은 질의에서 센다. 볼 수 있는 메뉴의 것만 온다. 처리할 일에는 사이트 공개 준비의
 *   할 일(미룬 것 제외)도 더한다: 그 알림을 할 일 목록에서 뺐으므로 첫날 숫자가 줄어 보이지 않게 한다
 * - 이번 주는 `GET /api/admin/dashboard/weekly-counts`가 준다(볼 수 있는 메뉴의 건수만, 개인정보 없음). 숫자마다 그 화면으로 잇는다.
 * - 숫자는 늘 "건"과 이름을 함께 적는다. 색으로만 뜻을 전하지 않는다 (KWCAG 5.4.1).
 */
export function DashboardSummary() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const alertsQuery = useDashboardAlertsQuery();
  const alerts = alertsQuery.data;
  const launch = useLaunchChecklistQuery();
  const weekly = useQuery({
    queryKey: [WEEKLY_COUNTS_URL],
    queryFn: ({ signal }) => api.weeklyCounts(signal),
    ...DASHBOARD_QUERY,
  });
  if (
    alerts === undefined &&
    weekly.data === undefined &&
    !alertsQuery.isError &&
    !weekly.isError
  ) {
    return null;
  }
  // 불러오지 못한 숫자는 "…"로 멈추지 않고 글로 알린다. 할 일 숫자의 [다시 시도]는 아래 할 일 구역에 있다
  // 실패 글은 큰 숫자 글꼴을 물려받지 않게 보통 글자로 되돌린다(큰 글자로는 여러 줄이 된다)
  const failed = (
    <span className="text-danger text-base font-normal" data-kasl-summary-failed="">
      {t('kasl.dashboard.summary.failed')}
    </span>
  );
  const count = (value: number | undefined, isError = alertsQuery.isError) =>
    value === undefined
      ? isError
        ? failed
        : '…'
      : t('kasl.dashboard.summary.count', { count: value });
  const launchSteps = openLaunchSteps(launch.data);
  // 할 일 알림이 없는데 사이트 공개 준비를 아직 모르면 0건이라고 단정하지 않는다: 법정 단계가 남아 있을 수 있다
  const launchUnknown = launch.data === undefined && (launch.isLoading || launch.isError);
  const todo =
    alerts === undefined || (alerts.length === 0 && launchUnknown)
      ? undefined
      : alerts.length + launchSteps;
  const dueSoon = alerts?.filter((alert) => isDueSoon(alert)).length;
  return (
    <section
      aria-labelledby="kasl-dashboard-summary"
      className="mb-8"
      data-kasl-dashboard-summary=""
    >
      <h2 id="kasl-dashboard-summary">
        <VisuallyHidden>{t('kasl.dashboard.summary.title')}</VisuallyHidden>
      </h2>
      <ul className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <li className={CARD} data-kasl-summary="todo">
          <span className="font-medium">{t('kasl.dashboard.summary.todo')}</span>
          <strong className="text-3xl">{count(todo, alertsQuery.isError || launch.isError)}</strong>
          <span className="text-text-muted text-sm">
            {/* 공개 준비의 할 일은 아래 할 일 목록에 없다. 두 수를 나눠 적어 목록과 숫자가 맞는지 알 수 있게 한다.
                할 일이 없으면 목록도 없으므로 목록을 가리키지 않는다. 숫자를 모르는 동안에는 줄의 자리만 둔다 */}
            {alerts === undefined || todo === undefined
              ? '\u00a0'
              : todo === 0
                ? t('kasl.dashboard.summary.todo.none')
                : launchSteps === 0
                  ? t('kasl.dashboard.summary.todo.help')
                  : t('kasl.dashboard.summary.todo.split', {
                      alerts: alerts.length,
                      steps: launchSteps,
                    })}
          </span>
        </li>
        <li className={CARD} data-kasl-summary="due-soon">
          <span className="font-medium">{t('kasl.dashboard.summary.dueSoon')}</span>
          <strong className="text-3xl">{count(dueSoon)}</strong>
          <span className="text-text-muted text-sm">
            {t('kasl.dashboard.summary.dueSoon.help')}
          </span>
        </li>
        <li className={CARD} data-kasl-summary="week">
          <span className="font-medium">{t('kasl.dashboard.summary.week')}</span>
          {weekly.data === undefined ? (
            weekly.isError ? (
              <span className="flex flex-wrap items-center gap-2">
                {failed}
                <Button size="sm" onClick={() => void weekly.refetch()}>
                  {t('kasl.state.retry')}
                </Button>
              </span>
            ) : (
              <strong className="text-3xl">…</strong>
            )
          ) : weekly.data.items.length === 0 ? (
            <span>{t('kasl.dashboard.summary.week.none')}</span>
          ) : (
            <ul className="flex flex-col gap-1">
              {weekly.data.items.map((item) => {
                const path = dashboardLinkPath(item.link);
                const text = `${item.label} ${t('kasl.dashboard.summary.count', { count: item.count })}`;
                return (
                  <li key={item.key}>
                    {path === undefined ? text : <TextLink to={path}>{text}</TextLink>}
                  </li>
                );
              })}
            </ul>
          )}
          {weekly.data !== undefined && (
            <span className="text-text-muted text-sm">
              {t('kasl.dashboard.summary.week.help', {
                since: formatDate(weekly.data.since, locale),
              })}
            </span>
          )}
        </li>
      </ul>
    </section>
  );
}

/**
 * 최근 활동. 최고관리자에게만 보인다(감사 로그를 볼 수 있는 사람). 감사 로그의 최근 기록 몇 건을 행위자·행위·대상 종류만
 * 보이고(대상의 이름·IP·상세는 싣지 않는다) 감사 로그로 잇는다.
 */
export function RecentActivityPanel() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const api = useReviewApi();
  const recent = useQuery({
    queryKey: [RECENT_ACTIVITY_URL],
    queryFn: ({ signal }) => api.recentActivity(signal),
    enabled: me.superAdmin,
    ...DASHBOARD_QUERY,
  });
  if (!me.superAdmin || recent.data === undefined) return null;
  return (
    <section aria-labelledby="kasl-dashboard-recent" className="flex flex-col gap-3">
      <h2 id="kasl-dashboard-recent" className="text-xl font-bold">
        {t('kasl.dashboard.recent.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.dashboard.recent.help')}</p>
      {recent.data.length === 0 ? (
        <p>{t('kasl.dashboard.recent.empty')}</p>
      ) : (
        <ul className="border-line rounded-card divide-line flex flex-col divide-y border">
          {recent.data.map((item) => (
            <li key={item.id} className="flex flex-col gap-0.5 px-4 py-3">
              <span>
                {t('kasl.dashboard.recent.item', {
                  actor: item.actorLabel ?? t('kasl.dashboard.recent.system'),
                  action: item.actionLabel,
                })}
              </span>
              <span className="text-text-muted text-sm">
                {formatDateTime(item.occurredAt, locale)}
                {item.targetTypeName !== null &&
                  ` · ${t('kasl.dashboard.recent.target', { target: item.targetTypeName })}`}
              </span>
            </li>
          ))}
        </ul>
      )}
      <p>
        <TextLink to={AUDIT_LOGS_PATH}>{t('kasl.dashboard.recent.all')}</TextLink>
      </p>
    </section>
  );
}

/**
 * 계정 안전: 내 패스키 수와 복구용 이메일의 상태. 패스키가 1개뿐이거나 이메일을 확인하지 않았으면 그 안내를 함께 보인다.
 */
export function AccountSafety() {
  const t = useKaslAdminT();
  const me = useMe();
  const email = me.email ?? null;
  const pending = me.pendingEmail ?? null;
  // 확인 전의 주소는 "없음"이 아니다: 첫 설정에서 넣은 주소가 사라진 것으로 읽히지 않게
  const state =
    email === null
      ? pending === null
        ? t('kasl.dashboard.account.email.none')
        : t('kasl.dashboard.account.email.pending', { email: pending })
      : me.emailVerified
        ? t('kasl.dashboard.account.email.verified')
        : t('kasl.dashboard.account.email.unverified');
  const { passkeyToAdd, emailToCheck } = accountReminders(me);
  const ok = !passkeyToAdd && !emailToCheck;
  return (
    <section aria-labelledby="kasl-dashboard-account" className="mb-8 flex flex-col gap-3">
      <h2 id="kasl-dashboard-account" className="text-xl font-bold">
        {t('kasl.dashboard.account.title')}
      </h2>
      <ul className="flex flex-col gap-1">
        <li>{t('kasl.dashboard.account.passkeys', { count: me.passkeyCount })}</li>
        <li>{t('kasl.dashboard.account.email', { state })}</li>
      </ul>
      {ok ? (
        <p>{t('kasl.dashboard.account.ok')}</p>
      ) : (
        <AccountReminders linkToAccount={false} className="" />
      )}
      <p>
        <TextLink to={tabPath(ACCOUNT_PATH, passkeyToAdd ? ACCOUNT_TAB.login : ACCOUNT_TAB.info)}>
          {t('kasl.dashboard.account.manage')}
        </TextLink>
      </p>
    </section>
  );
}
