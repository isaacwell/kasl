// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { notifyManager } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type {
  PrivacyTrainingOverview,
  PrivacyTrainingPerson,
  AccessReviewSummary,
  AccountReviewCurrent,
  LaunchChecklistView,
  LaunchStepView,
  PlanCheckLast,
  PlanFollowUp,
  PlanReviewForm,
  ReviewAccount,
  ReviewAlertView,
  UsageNoticeForm,
} from '../src/api/types.ts';
import {
  CATALOG,
  ME,
  REAUTH_OPTIONS,
  REAUTH_VERIFY,
  SYSTEM_ROLE,
  actionDone,
  createBackend,
  credentialJson,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
  publicKey,
  role,
  session,
  stubPasskey,
  refusedFirst,
  retryInDialog,
  actionFinished,
  asksBeforeUnload,
  leavingIsAsked,
} from './admin-fixtures.tsx';
import { expectCloseGuarded, formLeaveQuestion } from './close-guard.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';
import { FIRST_LOADS_DEADLINE_MS } from '../src/api/first-loads.ts';
import { alertPath } from '../src/admin/review/ReviewAlerts.tsx';
import { unmountAll } from './mounted.ts';
import { isoDate } from '../src/i18n/format.ts';
import { planGroups } from '../styleguide/fake-plan-review.ts';

/** 접속기록 점검의 근무 시간 외 기준 요약: 월~금 09:00~18:00, 토·일 쉼, 휴일 쉼 */
const WORK_HOURS_STATUS: AccessReviewSummary['thresholds']['workHours'] = {
  enabled: true,
  reason: null,
  holidaysOff: true,
  days: (['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'] as const).map((day) => ({
    day,
    start: '09:00',
    end: '18:00',
  })),
  disabledInPeriod: false,
  changedInPeriod: false,
  exemptedAccounts: 0,
};

const reviewer = (overrides: Parameters<typeof me>[0] = {}) =>
  me({
    superAdminFeatures: [
      { key: 'roles', label: '역할과 권한' },
      { key: 'reviews', label: '정기 점검' },
    ],
    ...overrides,
  });
const ALERTS = 'GET /api/admin/dashboard/review-alerts';
const MENU_ALERTS = 'GET /api/admin/dashboard/menu-alerts';
const BLOCKED = 'GET /api/admin/dashboard/blocked-schedules';
const SLOTS = 'GET /api/admin/dashboard/image-slot-changes';
const UNASSIGNED = 'GET /api/admin/dashboard/unassigned-menus';
const SUMMARY = 'GET /api/admin/reviews/access/summary';
const ACCESS = 'POST /api/admin/reviews/access';
const ACCESS_RECENT = 'GET /api/admin/reviews/access?page=1&size=5';
const RULES = 'POST /api/admin/access-rules';
const CURRENT = 'GET /api/admin/reviews/accounts/current';
const SCHEDULE = 'GET /api/admin/reviews/accounts/schedule';
const SAVE_SCHEDULE = 'PUT /api/admin/reviews/accounts/schedule';
const ACCOUNT_REVIEW = 'POST /api/admin/reviews/accounts';
const ROLES = 'GET /api/admin/roles';
const ROLE_MENUS = 'GET /api/admin/roles/menus';
const DORMANT = 'GET /api/admin/reviews/dormant-accounts';
const PLAN = 'POST /api/admin/reviews/plan';
const PLAN_RECENT = 'GET /api/admin/reviews/plan?page=1&size=10';
const PLAN_FORM = 'GET /api/admin/reviews/plan/form';
const TRAINING = 'POST /api/admin/reviews/training/records';
const TRAINING_RECENT = 'GET /api/admin/reviews/training/records?page=1&size=10';
const TRAINING_OVERVIEW = 'GET /api/admin/reviews/training';
const TRAINING_SCHEDULE = 'PUT /api/admin/reviews/training/schedule';
const USAGE_NOTICE = 'POST /api/admin/usage-notices';
const USAGE_NOTICE_RECENT = 'GET /api/admin/usage-notices?page=1&size=10';
const USAGE_NOTICE_FORM = 'GET /api/admin/usage-notices/form';
const USAGE_NOTICE_TARGET = 'POST /api/admin/usage-notices/target';
const OPERATOR_TASKS = 'GET /api/admin/dashboard/operator-tasks';
const LAUNCH = 'GET /api/admin/dashboard/launch-checklist';
const OMISSION = 'GET /api/admin/policy-documents/internal-plan/omission';

const launchStep = (overrides: Partial<LaunchStepView> = {}): LaunchStepView => ({
  code: 'site-name',
  order: 200,
  label: '사이트 이름',
  reason: '페이지 제목과 검색 결과에 사용되는 이름입니다.',
  duty: 'RECOMMENDED',
  basis: null,
  state: 'OPEN',
  stateNote: null,
  link: 'site-settings-basic',
  linkId: null,
  deferrable: true,
  deferred: null,
  ...overrides,
});
const launchChecklist = (
  steps: LaunchStepView[],
  next: string | null = null,
): LaunchChecklistView => ({
  total: steps.length,
  done: steps.filter((step) => step.state === 'DONE').length,
  deferred: steps.filter((step) => step.deferred !== null && step.state !== 'DONE').length,
  steps,
  next,
});
/** 모든 단계를 끝낸 공개 준비(구역을 그리지 않는다) */
const LAUNCH_DONE = launchChecklist([launchStep({ state: 'DONE' })]);

const alert = (overrides: Partial<ReviewAlertView> = {}): ReviewAlertView => ({
  kind: 'access-review-due',
  label: '접속기록 점검',
  reason: 'month-unreviewed',
  message: '2026년 10월의 접속기록(관리자가 로그인하고 개인정보를 다룬 기록)을 점검해 주세요.',
  count: null,
  dueOn: '2026-11-30',
  link: 'access-review',
  menu: null,
  ...overrides,
});
const DORMANT_ALERT = alert({
  kind: 'dormant-accounts',
  label: '장기 미사용 계정',
  message: '오래 사용하지 않은 계정이 2개 있습니다.',
  count: 2,
  dueOn: null,
  link: 'dormant-accounts',
});
const POLICY_ALERT = alert({
  kind: 'privacy-policy-missing',
  label: '개인정보 처리방침',
  message: '시행 중인 개인정보 처리방침이 없습니다.',
  dueOn: null,
  link: 'policy-documents',
});

function summary(overrides: Partial<AccessReviewSummary> = {}): AccessReviewSummary {
  return {
    from: '2026-10-27T00:00:00Z',
    to: '2026-11-27T00:00:00Z',
    previousReviewedAt: null,
    anomalies: [
      { kind: 'OFF_HOURS_LOGIN', count: 1 },
      { kind: 'OFF_HOURS_PERSONAL_DATA', count: 0 },
      { kind: 'REPEATED_FAILURE', count: 1 },
      { kind: 'BULK_VIEW', count: 0 },
      { kind: 'NEW_IP', count: 0 },
      { kind: 'FOREIGN_IP', count: 0 },
      { kind: 'PERSONAL_DATA_EXPORT', count: 0 },
      { kind: 'PASSKEY_ANOMALY', count: 0 },
    ],
    thresholds: {
      workHours: WORK_HOURS_STATUS,
      repeatedFailureCount: 5,
      bulkViewSubjects: 300,
    },
    unreviewedMonths: [],
    foreignIpChecked: true,
    offHoursLogins: [
      { occurredAt: '2026-11-26T15:30:00Z', adminId: 2, adminName: '이글쓴', ip: '198.51.100.24' },
    ],
    offHoursPersonalData: [],
    repeatedFailures: [{ date: '2026-11-26', ip: '198.51.100.77', failures: 6 }],
    bulkViews: [],
    newIps: [],
    foreignIps: [],
    passkeyAnomalies: [],
    loginsByIp: [],
    blockedAccessCount: 0,
    blockedAccesses: [],
    exports: [],
    actions: { ipBlocks: 1, roleChanges: 0, suspensions: 2 },
    listLimit: 200,
    ...overrides,
  };
}
const emptyPage = { items: [], page: 1, size: 5, totalItems: 0, totalPages: 1 };

const reviewAccount = (overrides: Partial<ReviewAccount> = {}): ReviewAccount => ({
  id: 2,
  username: 'writer',
  displayName: '이글쓴',
  roleId: 2,
  roleName: '콘텐츠 담당자',
  superAdmin: false,
  status: 'ACTIVE',
  lastLoginAt: '2026-11-20T01:00:00Z',
  createdAt: '2026-01-05T01:00:00Z',
  expiresOn: null,
  passkeyCount: 2,
  ...overrides,
});
const current = (overrides: Partial<AccountReviewCurrent> = {}): AccountReviewCurrent => ({
  lastReviewedAt: null,
  due: true,
  dueReason: 'DATE_PASSED',
  dueOn: '2026-09-01',
  accounts: [
    reviewAccount({
      id: 1,
      username: 'manager',
      displayName: '김관리',
      roleId: 1,
      roleName: '최고관리자',
      superAdmin: true,
    }),
    reviewAccount(),
    reviewAccount({ id: 4, username: 'former', displayName: '최퇴직', status: 'DISABLED' }),
  ],
  ...overrides,
});
const scheduleView = {
  dates: ['03-01', '09-01'],
  customized: false,
  defaultDates: ['03-01', '09-01'],
  maxInterval: 'P6M',
  version: 3,
};
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
const group = (name: string) => within(screen.getByRole('group', { name: `${name} 계정의 결정` }));

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  sessionStorage.clear();
  localStorage.clear();
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('대시보드의 점검 알림', () => {
  const dashboard = (alerts: ReviewAlertView[]) => ({
    [ME]: () => json(200, reviewer()),
    [ALERTS]: () => json(200, alerts),
    [LAUNCH]: () => json(200, LAUNCH_DONE),
    [BLOCKED]: () => json(200, []),
    [SLOTS]: () => json(200, []),
    [UNASSIGNED]: () => json(200, []),
  });

  it('필요한 점검을 한 구역에 모아 보이고, 알림마다 바로 갈 화면으로 [지금 처리]를 둔다', async () => {
    const backend = createBackend(dashboard([alert(), DORMANT_ALERT, POLICY_ALERT]));

    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(section.getAllByRole('listitem')).toHaveLength(3);
    expect(section.getByText('장기 미사용 계정 (2건)')).toBeDefined();
    expect(section.getByText(/기한: 2026\. 11\. 30\./)).toBeDefined();
    expect(
      section.getByRole('link', { name: '접속기록 점검 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/reviews\/access$/);
    expect(
      section.getByRole('link', { name: '장기 미사용 계정 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/reviews\/dormant-accounts$/);
    // 처리방침·내부 관리계획의 알림은 그 화면으로 간다
    expect(
      section.getByRole('link', { name: '개인정보 처리방침 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/policy-documents$/);
    // 최고관리자는 메뉴 담당자의 알림을 따로 묻지 않는다(점검 알림에 모두 들어 있다)
    expect(backend.count(MENU_ALERTS)).toBe(0);
    // 저절로 뜨는 창이 아니다
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('이미지 설명 요청의 알림은 설명을 기다리는 이미지 목록으로 간다', async () => {
    const backend = createBackend(
      dashboard([
        alert({
          kind: 'image-description-requested',
          label: '설명을 기다리는 이미지',
          message: '공지에 설명을 기다리는 이미지가 있는 글이 2건 있습니다.',
          count: 2,
          dueOn: null,
          link: 'image-descriptions',
          menu: 'notice',
        }),
      ]),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(
      section.getByRole('link', { name: '설명을 기다리는 이미지 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/image-descriptions$/);
  });

  it('사이트 설정으로 가는 알림은 그 설정이 든 탭으로 바로 간다', async () => {
    const backend = createBackend(
      dashboard([
        alert({
          kind: 'ai-crawlers-edge-pending',
          label: 'AI 크롤러 앞단 반영',
          message: '앞단 설정 반영을 기다리는 중입니다.',
          dueOn: null,
          link: 'site-settings',
        }),
        alert({
          kind: 'ai-paused',
          label: 'AI 일시 중지',
          message: 'AI 기능이 일시 중지되어 있습니다.',
          dueOn: null,
          link: 'site-settings',
        }),
      ]),
    );

    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(
      section.getByRole('link', { name: 'AI 크롤러 앞단 반영 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/site-settings\?tab=search$/);
    expect(
      section.getByRole('link', { name: 'AI 일시 중지 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/site-settings\?tab=ai$/);
  });

  it('[나중에]는 그 알림을 이번 로그인 동안만 숨기고 초점을 구역 제목으로 옮긴다. 다시 볼 수 있다', async () => {
    const backend = createBackend(dashboard([alert(), DORMANT_ALERT]));
    mountApp(backend.client, '/');
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '할 일' }));

    fireEvent.click(section.getByRole('button', { name: '접속기록 점검 나중에' }));

    expect(section.getAllByRole('listitem')).toHaveLength(1);
    expect(section.getByText(/나중에 하기로 한 알림이 1개 있습니다/)).toBeDefined();
    expect(document.activeElement).toBe(section.getByRole('heading', { name: '할 일' }));
    expect(sessionStorage.getItem(`kasl-review-alerts-later:${session().loginAt}`)).toBe(
      '["access-review-due"]',
    );
    fireEvent.click(section.getByRole('button', { name: '지금 다시 보기' }));
    expect(section.getAllByRole('listitem')).toHaveLength(2);
  });

  it('다시 로그인하면(세션의 로그인 시각이 바뀌면) 숨긴 알림이 다시 보인다', async () => {
    sessionStorage.setItem(
      'kasl-review-alerts-later:2019-12-31T00:00:00.000Z',
      '["access-review-due"]',
    );
    const backend = createBackend(dashboard([alert()]));

    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(section.getAllByRole('listitem')).toHaveLength(1);
  });

  it('최고관리자가 아니면 점검 알림을 묻지 않고, 예약 공개 실패는 누구에게나 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [MENU_ALERTS]: () => json(200, []),
      [BLOCKED]: () =>
        json(200, [
          {
            type: 'notice',
            typeLabel: '공지',
            menu: 'notice',
            id: 7,
            title: '겨울 행사 안내',
            failedAt: '2026-11-26T15:30:00Z',
            imageCount: 2,
          },
          // 글이 그사이 없어졌으면 제목이 없다
          {
            type: 'notice',
            typeLabel: '공지',
            menu: 'notice',
            id: 8,
            title: null,
            failedAt: '2026-11-26T15:30:00Z',
            imageCount: 1,
          },
        ]),
    });

    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '예약 공개 실패' }));
    expect(
      section.getByText(/공지 "겨울 행사 안내" \(7번\): .*에 공개 실패, 설명이 필요한 이미지 2개/),
    ).toBeDefined();
    expect(section.getByText(/공지 8번: .*에 공개 실패, 설명이 필요한 이미지 1개/)).toBeDefined();
    expect(backend.count(ALERTS)).toBe(0);
    expect(backend.count(SLOTS)).toBe(0);
    expect(screen.queryByRole('region', { name: '할 일' })).toBeNull();
  });

  it('최고관리자가 아니면 자기 메뉴의 알림(신고 처리 기한 등)만 같은 구역에 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [BLOCKED]: () => json(200, []),
      [MENU_ALERTS]: () =>
        json(200, [
          alert({
            kind: 'report-measure-expiring',
            label: '임시조치 만료 예정',
            reason: 'soon',
            message: '3일 안에 임시조치 기간이 끝나는 신고가 1건 있습니다.',
            count: 1,
            link: 'reports',
          }),
        ]),
    });

    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(section.getByText('임시조치 만료 예정 (1건)')).toBeDefined();
    expect(
      section.getByRole('link', { name: '임시조치 만료 예정 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/reports$/);
    expect(backend.count(ALERTS)).toBe(0);
    expect(backend.count(MENU_ALERTS)).toBe(1);
  });

  it('주문·결제의 할 일은 그 화면으로 연결하고, 발송하지 못한 동의 요청은 그 정기 결제만 있는 목록으로 연결한다', () => {
    const path = (kind: string, link: string) => alertPath({ kind, link, menu: link });

    expect(path('commerce-order-followup', 'commerce-orders')).toBe('/commerce-orders');
    // 백업에서 복원한 뒤의 환급 안내도 이 목록의 위쪽에 있다
    expect(path('commerce-payment', 'commerce-refunds')).toBe('/commerce-refunds');
    expect(path('commerce-subscription-followup', 'commerce-subscriptions')).toBe(
      '/commerce-subscriptions',
    );
    expect(path('commerce-subscription-consent-request', 'commerce-subscriptions')).toBe(
      '/commerce-subscriptions?filter=CONSENT_REQUEST_FAILED',
    );
    // 보류의 이유와 확인할 것의 수는 목록의 위쪽에 있다
    expect(path('commerce-restore-hold', 'commerce-subscriptions')).toBe('/commerce-subscriptions');
  });

  it('꺼진 언어의 글 알림은 그 알림의 메뉴를 가진 메뉴 항목(그 종류의 목록)으로 잇는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [BLOCKED]: () => json(200, []),
      [MENU_ALERTS]: () =>
        json(200, [
          alert({
            kind: 'disabled-locale-content',
            label: '사용하지 않는 언어의 글',
            reason: 'found',
            message: '공지에 사이트 언어 목록에서 제외된 언어(일본어)로 작성한 글이 2건 있습니다.',
            count: 2,
            dueOn: null,
            link: 'menu-list',
            menu: 'notice',
          }),
        ]),
    });

    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(section.getByText('사용하지 않는 언어의 글 (2건)')).toBeDefined();
    expect(
      section.getByRole('link', { name: '사용하지 않는 언어의 글 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/notices$/);
  });
});

describe('대시보드의 요약과 구역', () => {
  const WEEKLY = 'GET /api/admin/dashboard/weekly-counts';
  const RECENT = 'GET /api/admin/dashboard/recent-activity';
  const routes = (
    alerts: ReviewAlertView[],
    overrides: Record<string, () => Response | Promise<Response>> = {},
  ) => ({
    [ME]: () => json(200, reviewer()),
    [ALERTS]: () => json(200, alerts),
    [LAUNCH]: () => json(200, LAUNCH_DONE),
    [BLOCKED]: () => json(200, []),
    [SLOTS]: () => json(200, []),
    [UNASSIGNED]: () => json(200, []),
    [WEEKLY]: () =>
      json(200, {
        since: '2026-12-06T15:00:00Z',
        items: [{ key: 'form-submissions', label: '새 폼 접수', count: 3, link: 'forms' }],
      }),
    [RECENT]: () => json(200, []),
    ...overrides,
  });
  const many = (count: number) =>
    Array.from({ length: count }, (_, index) =>
      alert({
        kind: `kind-${index}`,
        label: `할 일 ${index + 1}`,
        message: `할 일 ${index + 1}의 설명`,
        dueOn: null,
      }),
    );

  it('숫자 카드는 처리할 일, 기한 임박(7일 안이거나 지난 것), 이번 주 건수를 이름과 함께 보인다', async () => {
    const backend = createBackend(
      routes([
        alert(),
        DORMANT_ALERT,
        alert({ kind: 'far', label: '먼 기한', dueOn: '2099-01-01' }),
      ]),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const todo = within(cards.getByText('처리할 일').closest('li') as HTMLElement);
    expect(todo.getByText('3건')).toBeDefined();
    const due = within(cards.getByText('기한 임박').closest('li') as HTMLElement);
    // 2026-11-30이 기한인 것만 임박이다(지났다). 기한이 없거나 먼 것은 세지 않는다
    expect(due.getByText('1건')).toBeDefined();
    const link = await cards.findByRole('link', { name: '새 폼 접수 3건' });
    expect(link.getAttribute('href')).toMatch(/\/forms$/);
    // 할 일 목록의 기한 임박 줄에는 글자 표시가 붙는다(색만으로 전하지 않는다)
    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(section.getAllByText('기한 임박')).toHaveLength(1);
  });

  it('"이번 주" 새 댓글은 상태와 상관없이 센 수라 모든 댓글의 목록으로 간다', async () => {
    const backend = createBackend(
      routes([], {
        [WEEKLY]: () =>
          json(200, {
            since: '2026-12-06T15:00:00Z',
            items: [
              { key: 'comments-written', label: '새 댓글', count: 165, link: 'comments-all' },
            ],
          }),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const link = await screen.findByRole('link', { name: '새 댓글 165건' });
    expect(link.getAttribute('href')).toMatch(/\/comments\?status=all$/);
  });

  it('기한이 7일 안인 `legal-request-due` 알림이 기한 임박에 세어진다', async () => {
    const day = (days: number) =>
      new Date(Date.now() + 9 * 3_600_000 + days * 86_400_000).toISOString().slice(0, 10);
    const request = (dueOn: string) =>
      alert({
        kind: 'legal-request-due',
        label: '기관 요청',
        message: '처리 기한이 다가온 기관 요청이 있습니다.',
        count: 1,
        dueOn,
        link: 'legal-requests',
      });
    const backend = createBackend(routes([request(day(3))]));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const due = within(cards.getByText('기한 임박').closest('li') as HTMLElement);
    expect(due.getByText('1건')).toBeDefined();
  });

  it('할 일은 앞의 5건만 보이고 [모두 보기]로 편다', async () => {
    const backend = createBackend(routes(many(7)));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(section.getAllByRole('listitem')).toHaveLength(5);
    const toggle = section.getByRole('button', { name: '모두 보기(7건)' });
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(toggle);
    expect(section.getAllByRole('listitem')).toHaveLength(7);
    expect(
      section.getByRole('button', { name: '앞의 5건만 보기' }).getAttribute('aria-expanded'),
    ).toBe('true');
  });

  it('법정 기한이 있는 할 일은 맨 앞에 기한이 가까운 순으로 두고 접지 않는다', async () => {
    const legal = (kind: string, label: string, dueOn: string | null) =>
      alert({ kind, label, message: `${label}의 설명`, dueOn, link: 'privacy-requests' });
    const backend = createBackend(
      routes([
        ...many(5),
        legal('report-open', '신고 처리', null),
        legal('privacy-request-due', '정보주체 요구의 답할 기한', '2026-12-31'),
        legal('privacy-request-online-new', '홈페이지로 받은 정보주체 요구', '2026-12-30'),
        legal('privacy-incident-notice-due', '유출 통지 기한', '2027-01-02'),
        legal('report-overdue', '처리가 늦어지는 신고', null),
        legal('report-notice-due', '결과 통지 기한', null),
      ]),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    const items = section.getAllByRole('listitem').map((item) => item.textContent);
    // 법정 기한 6건은 앞의 5건을 넘어도 모두 보이고, 다른 할 일은 접힌다
    expect(items).toHaveLength(6);
    expect(items[0]).toContain('홈페이지로 받은 정보주체 요구');
    expect(items[1]).toContain('정보주체 요구의 답할 기한');
    expect(items[2]).toContain('유출 통지 기한');
    expect(items[3]).toContain('신고 처리');
    expect(items[4]).toContain('처리가 늦어지는 신고');
    expect(items[5]).toContain('결과 통지 기한');
    fireEvent.click(section.getByRole('button', { name: '모두 보기(11건)' }));
    expect(section.getAllByRole('listitem')).toHaveLength(11);
    expect(section.getByRole('button', { name: '앞의 6건만 보기' })).toBeDefined();
  });

  it('법정 기한이 있는 할 일이 적으면 다른 할 일과 합쳐 앞의 5건을 채운다', async () => {
    const backend = createBackend(
      routes([
        ...many(6),
        alert({ kind: 'report-open', label: '신고 처리', dueOn: null, link: 'reports' }),
      ]),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    const items = section.getAllByRole('listitem').map((item) => item.textContent);
    expect(items).toHaveLength(5);
    expect(items[0]).toContain('신고 처리');
    expect(items[1]).toContain('할 일 1');
    expect(section.getByRole('button', { name: '모두 보기(7건)' })).toBeDefined();
  });

  it('구역이 따로 늦게 와도 아래의 버튼을 밀지 않게 구역의 첫 응답이 모두 온 뒤 한 번에 보인다', async () => {
    // 이번 주 숫자는 할 일 목록 위의 요약 카드에 붙는다. 주 조회가 없는 화면이라 처음부터 기다린다
    const weekly = heldRoute(() =>
      json(200, {
        since: '2026-12-06T15:00:00Z',
        items: [{ key: 'form-submissions', label: '새 폼 접수', count: 3, link: 'forms' }],
      }),
    );
    const backend = createBackend(routes(many(7), { [WEEKLY]: weekly.route }));
    mountApp(backend.client, '/');
    await heading('대시보드');
    await waitFor(() => {
      expect(backend.count(WEEKLY)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '모두 보기(7건)', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '모두 보기(7건)' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      weekly.release();
      await Promise.resolve();
    });
    // [모두 보기]가 보일 때 위의 이번 주 숫자는 이미 그려져 있다
    expect(await screen.findByRole('button', { name: '모두 보기(7건)' })).toBeDefined();
    const cards = within(screen.getByRole('region', { name: '요약' }));
    expect(cards.getByRole('link', { name: '새 폼 접수 3건' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('이번 로그인에서 본 할 일 가운데 처리한 것을 진행 정도로 보인다', async () => {
    sessionStorage.setItem(
      `kasl-dashboard-start:${session().loginAt}`,
      '["access-review-due","dormant-accounts"]',
    );
    const backend = createBackend(routes([alert()]));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(
      section.getByText('이번 로그인에서 본 할 일 2종류 가운데 1종류가 끝났습니다.'),
    ).toBeDefined();
    const progress = section.getByRole('progressbar', { name: '할 일 처리 정도' });
    expect(progress.getAttribute('value')).toBe('1');
    expect(progress.getAttribute('max')).toBe('2');
  });

  it('그 뒤에 새로 생긴 할 일도 수에 넣어, 할 일이 남았는데 막대가 가득 차지 않는다', async () => {
    const key = `kasl-dashboard-start:${session().loginAt}`;
    sessionStorage.setItem(key, '["other"]');
    const backend = createBackend(routes([DORMANT_ALERT]));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(
      section.getByText('이번 로그인에서 본 할 일 2종류 가운데 1종류가 끝났습니다.'),
    ).toBeDefined();
    const progress = section.getByRole('progressbar');
    expect(progress.getAttribute('value')).toBe('1');
    expect(progress.getAttribute('max')).toBe('2');
    // 새로 생긴 것도 기억해 두어야 처리한 뒤에 끝난 것으로 센다
    await waitFor(() => {
      expect(sessionStorage.getItem(key)).toBe('["other","dormant-accounts"]');
    });
  });

  it('본 할 일을 이번 로그인 동안 기억한다', async () => {
    const backend = createBackend(routes([alert(), DORMANT_ALERT]));
    mountApp(backend.client, '/');
    await heading('대시보드');
    await screen.findByRole('region', { name: '할 일' });

    await waitFor(() => {
      expect(sessionStorage.getItem(`kasl-dashboard-start:${session().loginAt}`)).toBe(
        '["access-review-due","dormant-accounts"]',
      );
    });
  });

  it('최고관리자에게 최근 활동을 보이고 감사 로그로 잇는다. 다른 관리자는 묻지 않는다', async () => {
    const backend = createBackend(
      routes([], {
        [RECENT]: () =>
          json(200, [
            {
              id: 9,
              occurredAt: '2026-12-08T01:00:00Z',
              actorType: 'ADMIN',
              actorLabel: '김관리',
              action: 'setting.change',
              actionLabel: '설정 변경',
              targetTypeName: '설정',
            },
            {
              id: 8,
              occurredAt: '2026-12-08T00:00:00Z',
              actorType: 'SYSTEM',
              actorLabel: null,
              action: 'retention.purge',
              actionLabel: '보관 기간 지난 정보 삭제',
              targetTypeName: null,
            },
          ]),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const recent = within(await screen.findByRole('region', { name: '최근 활동' }));
    expect(recent.getByText('김관리 · 설정 변경')).toBeDefined();
    expect(recent.getByText('시스템 · 보관 기간 지난 정보 삭제')).toBeDefined();
    expect(recent.getByText(/대상: 설정/)).toBeDefined();
    expect(recent.getByRole('link', { name: '감사 로그 전체 보기' }).getAttribute('href')).toMatch(
      /\/audit-logs$/,
    );
    cleanup();

    const other = createBackend(
      routes([], {
        [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
        [MENU_ALERTS]: () => json(200, []),
      }),
    );
    mountApp(other.client, '/');
    await heading('대시보드');
    await screen.findByRole('region', { name: '계정 안전' });
    expect(other.count(RECENT)).toBe(0);
    expect(screen.queryByRole('region', { name: '최근 활동' })).toBeNull();
  });

  it('계정 안전은 패스키 수와 복구용 이메일 상태를 보이고, 패스키가 하나뿐이면 안내한다', async () => {
    const backend = createBackend(
      routes([], { [ME]: () => json(200, reviewer({ passkeyCount: 1 })) }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const account = within(await screen.findByRole('region', { name: '계정 안전' }));
    expect(account.getByText('등록한 패스키: 1개')).toBeDefined();
    expect(account.getByText('복구용 이메일: 확인됨')).toBeDefined();
    expect(account.getByRole('region', { name: '계정 안내' })).toBeDefined();
    expect(account.getByRole('link', { name: '내 계정에서 관리' }).getAttribute('href')).toMatch(
      /\/account\?tab=login$/,
    );
  });
  it('첫 설정에서 넣고 아직 확인하지 않은 주소는 "없음"이 아니라 그 주소와 "확인 전"으로 보인다', async () => {
    const backend = createBackend(
      routes([], {
        [ME]: () =>
          json(
            200,
            reviewer({ email: null, emailVerified: false, pendingEmail: 'owner@example.org' }),
          ),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const account = within(await screen.findByRole('region', { name: '계정 안전' }));
    expect(account.getByText('복구용 이메일: owner@example.org (확인 전)')).toBeDefined();
    expect(account.getByText(/^owner@example.org 주소의 확인을 기다리고 있습니다/)).toBeDefined();
    expect(account.queryByText(/등록된 이메일 주소가 없습니다/)).toBeNull();
  });
});

describe('사이트 공개 준비', () => {
  const routes = (
    checklist: LaunchChecklistView,
    overrides: Record<string, (body: unknown) => Response | Promise<Response>> = {},
  ) => ({
    [ME]: () => json(200, reviewer()),
    [ALERTS]: () => json(200, [alert()]),
    [LAUNCH]: () => json(200, checklist),
    [OMISSION]: () => json(200, { omission: null }),
    [BLOCKED]: () => json(200, []),
    [SLOTS]: () => json(200, []),
    [UNASSIGNED]: () => json(200, []),
    ...overrides,
  });
  const STEPS = [
    launchStep({
      code: 'mail-check',
      order: 100,
      label: '확인 이메일 열기',
      state: 'DONE',
      link: 'account',
    }),
    launchStep(),
    launchStep({
      code: 'policy-contacts',
      order: 400,
      label: '개인정보 처리방침에 기재하는 정보',
      duty: 'REQUIRED',
      basis: '개인정보 보호법 제30조 ① 제6호',
      link: 'policy-contacts',
      deferrable: false,
    }),
    launchStep({
      code: 'privacy-policy-effect',
      order: 600,
      label: '개인정보 처리방침 시행',
      duty: 'REQUIRED',
      basis: '개인정보 보호법 제30조 ①·②',
      state: 'WAITING',
      stateNote: '2026. 12. 30. 시행 예정',
      link: 'policy-documents',
      linkId: 7,
      deferrable: false,
    }),
  ];

  it('초안이 있는 시행 단계는 초안을 고치는 화면이 아니라 시행 화면으로 간다', async () => {
    const effect = STEPS.map((step) =>
      step.code === 'privacy-policy-effect'
        ? { ...step, state: 'OPEN' as const, stateNote: null }
        : step,
    );
    const backend = createBackend(routes(launchChecklist(effect, 'privacy-policy-effect')));
    mountApp(backend.client, '/');
    await heading('대시보드');
    const link = await screen.findByRole('link', { name: '개인정보 처리방침 시행 하러 가기' });
    expect(link.getAttribute('href')).toMatch(/\/policy-documents\/7\/enforce$/);
  });

  it('단계를 차례대로 번호 목록에 보이고, 진행·상태·구분을 글로 적고 다음 할 일을 표시한다', async () => {
    const backend = createBackend(routes(launchChecklist(STEPS, 'site-name')));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    expect(section.getByText('4단계 가운데 1단계 완료')).toBeDefined();
    // 연기한 일이 없으면 있지도 않은 목록을 말하지 않는다
    expect(section.queryByText(/연기한 일/)).toBeNull();
    const list = section.getByRole('list');
    expect(list.tagName).toBe('OL');
    const items = within(list).getAllByRole('listitem');
    expect(items).toHaveLength(4);
    expect(items[0]?.textContent).toContain('완료');
    expect(items[1]?.getAttribute('aria-current')).toBe('step');
    expect(items[1]?.textContent).toContain('다음 할 일');
    expect(items[1]?.textContent).toContain('권장');
    expect(items[2]?.textContent).toContain('법정 의무');
    expect(items[2]?.textContent).toContain('근거: 개인정보 보호법 제30조 ① 제6호');
    expect(items[2]?.textContent).toContain('법이 정한 일이라 연기할 수 없습니다.');
    expect(
      within(items[2] as HTMLElement).queryByRole('button', { name: /나중에 하기/ }),
    ).toBeNull();
    expect(items[3]?.textContent).toContain('기다림');
    expect(items[3]?.textContent).toContain('2026. 12. 30. 시행 예정');
    expect(
      section.getByRole('link', { name: '사이트 이름 하러 가기' }).getAttribute('href'),
    ).toMatch(/\/site-settings\?tab=basic$/);
    // 대상 문서가 있으면 그 문서로 간다
    expect(
      section.getByRole('link', { name: '개인정보 처리방침 시행 하러 가기' }).getAttribute('href'),
    ).toMatch(/\/policy-documents\/7$/);
    // 숫자 카드의 처리할 일은 할 일 알림 1건과 공개 준비의 할 일 2건(기다림·완료는 세지 않는다)
    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const todo = within(cards.getByText('처리할 일').closest('li') as HTMLElement);
    expect(todo.getByText('3건')).toBeDefined();
    // 아래 할 일 목록의 수와 다르므로 나눠 적는다
    expect(todo.getByText('할 일 1건 + 사이트 공개 준비 2건')).toBeDefined();
  });

  it('[나중에 하기]는 사유 없이 미루고 그 단계를 "연기한 일"로 옮기며 초점을 구역 제목으로 옮긴다', async () => {
    const deferredSteps = STEPS.map((step) =>
      step.code === 'site-name'
        ? { ...step, deferred: { at: '2026-12-21T01:00:00Z', by: '김관리' } }
        : step,
    );
    const backend = createBackend(
      routes(launchChecklist(STEPS, 'site-name'), {
        'POST /api/admin/launch-checklist/steps/site-name/deferral': () =>
          json(200, launchChecklist(deferredSteps, null)),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const region = await screen.findByRole('region', { name: '사이트 공개 준비' });
    fireEvent.click(within(region).getByRole('button', { name: '사이트 이름 나중에 하기' }));

    await within(region).findByRole('heading', { name: '연기한 일' });
    expect(
      backend.bodyOf('POST /api/admin/launch-checklist/steps/site-name/deferral'),
    ).toBeUndefined();
    expect(within(region).getByText('2026. 12. 21. 김관리 님이 연기함')).toBeDefined();
    expect(within(region).getByRole('button', { name: '사이트 이름 다시 할 일로' })).toBeDefined();
    expect(document.activeElement?.textContent).toBe('사이트 공개 준비');
  });

  it('미루거나 다시 할 일로 옮기면 최근 활동에 그 기록이 바로 보인다', async () => {
    const open = launchChecklist(
      [launchStep(), launchStep({ code: 'other', label: '다른 단계' })],
      'site-name',
    );
    const deferred = launchChecklist([
      launchStep({ deferred: { at: '2026-12-21T01:00:00Z', by: '김관리' } }),
      launchStep({ code: 'other', label: '다른 단계' }),
    ]);
    const activity = (id: number, actionLabel: string) => ({
      id,
      occurredAt: '2026-12-21T01:00:00Z',
      actorType: 'ADMIN',
      actorLabel: '김관리',
      action: 'launch-step',
      actionLabel,
      targetTypeName: null,
    });
    const recorded: unknown[] = [];
    const backend = createBackend(
      routes(open, {
        'GET /api/admin/dashboard/recent-activity': () => json(200, [...recorded]),
        'POST /api/admin/launch-checklist/steps/site-name/deferral': () => {
          recorded.unshift(activity(1, '공개 준비 단계 연기함'));
          return json(200, deferred);
        },
        'DELETE /api/admin/launch-checklist/steps/site-name/deferral': () => {
          recorded.unshift(activity(2, '공개 준비 단계 다시 시작'));
          return json(200, open);
        },
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');
    const recent = within(await screen.findByRole('region', { name: '최근 활동' }));

    fireEvent.click(await screen.findByRole('button', { name: '사이트 이름 나중에 하기' }));
    expect(await recent.findByText('김관리 · 공개 준비 단계 연기함')).toBeDefined();

    fireEvent.click(await screen.findByRole('button', { name: '사이트 이름 다시 할 일로' }));
    expect(await recent.findByText('김관리 · 공개 준비 단계 다시 시작')).toBeDefined();
  });

  it('공개 준비 목록이 다시 맡아 사라진 할 일은 끝난 것으로 세지 않는다', async () => {
    const training = alert({ kind: 'privacy-training-due', label: '개인정보취급자 교육' });
    const open = launchChecklist([launchStep()], 'site-name');
    const collapsed = launchChecklist([
      launchStep({ deferred: { at: '2026-12-21T01:00:00Z', by: '김관리' } }),
    ]);
    let deferred = true;
    const backend = createBackend(
      routes(collapsed, {
        [ALERTS]: () => json(200, deferred ? [training, alert()] : [alert()]),
        'DELETE /api/admin/launch-checklist/steps/site-name/deferral': () => {
          deferred = false;
          return json(200, open);
        },
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');
    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(await section.findByText('개인정보취급자 교육')).toBeDefined();

    const launch = await screen.findByRole('region', { name: /사이트 공개 준비: 연기한 일/ });
    fireEvent.click(within(launch).getByRole('button'));
    fireEvent.click(await screen.findByRole('button', { name: '사이트 이름 다시 할 일로' }));

    await waitFor(() => {
      expect(section.queryByText('개인정보취급자 교육')).toBeNull();
    });
    expect(await screen.findByRole('button', { name: '사이트 이름 나중에 하기' })).toBeDefined();
    expect(section.queryByRole('progressbar')).toBeNull();
  });

  it('마지막 할 일을 미뤄 목록이 접히면 서버가 돌려준 할 일 알림도 함께 보이고, 끝났다고 하지 않는다', async () => {
    const training = alert({ kind: 'privacy-training-due', label: '개인정보취급자 교육' });
    const open = launchChecklist([launchStep()], 'site-name');
    const collapsed = launchChecklist([
      launchStep({ deferred: { at: '2026-12-21T01:00:00Z', by: '김관리' } }),
    ]);
    let deferred = false;
    const backend = createBackend(
      routes(open, {
        // 이번 로그인에서 처음 본 할 일은 끝났고, 교육 알림은 목록이 펴진 동안 목록이 맡는다
        [ALERTS]: () => json(200, deferred ? [training] : []),
        'POST /api/admin/launch-checklist/steps/site-name/deferral': () => {
          deferred = true;
          return json(200, collapsed);
        },
        'DELETE /api/admin/launch-checklist/steps/site-name/deferral': () => {
          deferred = false;
          return json(200, open);
        },
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');
    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const todo = within(cards.getByText('처리할 일').closest('li') as HTMLElement);
    expect(await todo.findByText('할 일 0건 + 사이트 공개 준비 1건')).toBeDefined();

    fireEvent.click(await screen.findByRole('button', { name: '사이트 이름 나중에 하기' }));

    await screen.findByRole('region', { name: '사이트 공개 준비: 연기한 일 1건' });
    // 목록이 접힌 바로 그때 이미 새 알림이 있다
    expect(todo.getByText('1건')).toBeDefined();
    expect(todo.getByText('아래 할 일 목록의 건수')).toBeDefined();
    expect(screen.getByRole('region', { name: '할 일' }).textContent).toContain(
      '개인정보취급자 교육',
    );

    fireEvent.click(screen.getByRole('button', { name: '펴기' }));
    fireEvent.click(await screen.findByRole('button', { name: '사이트 이름 다시 할 일로' }));
    expect(await todo.findByText('할 일 0건 + 사이트 공개 준비 1건')).toBeDefined();
    expect(screen.queryByRole('region', { name: '할 일' })).toBeNull();
  });

  it('할 일도 공개 준비의 할 일도 없으면 카드는 없는 목록을 가리키지 않는다', async () => {
    const backend = createBackend(routes(LAUNCH_DONE, { [ALERTS]: () => json(200, []) }));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const todo = within(cards.getByText('처리할 일').closest('li') as HTMLElement);
    expect(await todo.findByText('처리할 일이 없습니다')).toBeDefined();
    expect(todo.getByText('0건')).toBeDefined();
    expect(todo.queryByText(/목록/)).toBeNull();
    expect(screen.queryByRole('region', { name: '할 일' })).toBeNull();
  });

  it.each([
    ['할 일 알림', ALERTS],
    ['사이트 공개 준비', LAUNCH],
  ])('%s을(를) 불러오지 못하면 카드는 0건이나 목록을 말하지 않는다', async (_name, failing) => {
    const backend = createBackend(
      routes(LAUNCH_DONE, {
        [ALERTS]: () => json(200, []),
        [failing]: () => json(500, { status: 500 }),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const todo = within(cards.getByText('처리할 일').closest('li') as HTMLElement);
    expect(
      await todo.findByText('불러오지 못했습니다', undefined, { timeout: 5000 }),
    ).toBeDefined();
    expect(todo.queryByText('0건')).toBeNull();
    expect(todo.queryByText(/목록|처리할 일이 없습니다/)).toBeNull();
  });

  it('최고관리자가 아니면 사이트 공개 준비를 묻지 않고, 할 일이 없으면 0건이라고 적는다', async () => {
    const backend = createBackend(
      routes(LAUNCH_DONE, {
        [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
        [MENU_ALERTS]: () => json(200, []),
        // 서버는 최고관리자에게만 준다
        [LAUNCH]: () => json(403, { status: 403 }),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const cards = within(await screen.findByRole('region', { name: '요약' }));
    const todo = within(cards.getByText('처리할 일').closest('li') as HTMLElement);
    expect(await todo.findByText('0건')).toBeDefined();
    expect(todo.getByText('처리할 일이 없습니다')).toBeDefined();
    expect(todo.queryByText('불러오지 못했습니다')).toBeNull();
    expect(backend.count(LAUNCH)).toBe(0);
  });

  it('남은 것이 연기한 일뿐이면 한 줄과 [펴기]만 보이고, 모두 끝내면 구역을 그리지 않는다', async () => {
    const onlyDeferred = launchChecklist([
      launchStep({ code: 'mail-check', state: 'DONE' }),
      launchStep({ deferred: { at: '2026-12-21T01:00:00Z', by: '김관리' } }),
    ]);
    const backend = createBackend(routes(onlyDeferred));
    mountApp(backend.client, '/');
    await heading('대시보드');

    const region = within(
      await screen.findByRole('region', { name: '사이트 공개 준비: 연기한 일 1건' }),
    );
    const expand = region.getByRole('button', { name: '펴기' });
    expect(expand.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(expand);
    const open = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    expect(open.getByRole('heading', { name: '연기한 일' })).toBeDefined();
    cleanup();
    unmountAll();

    const done = createBackend(routes(LAUNCH_DONE));
    mountApp(done.client, '/');
    await heading('대시보드');
    await screen.findByRole('region', { name: '할 일' });
    expect(screen.queryByRole('region', { name: /사이트 공개 준비/ })).toBeNull();
  });

  it('내부 관리계획 단계에서 생략함을 고르면 두 조건을 모두 받아 보내고, 빠지면 칸 옆에 알린다', async () => {
    const plan = launchStep({
      code: 'internal-plan',
      order: 900,
      label: '내부 관리계획',
      duty: 'REQUIRED_UNLESS_EXEMPT',
      basis: '개인정보 보호법 제29조, 개인정보의 안전성 확보조치 기준 제4조 ①',
      link: 'policy-documents',
    });
    const backend = createBackend(
      routes(launchChecklist([plan], 'internal-plan'), {
        'PUT /api/admin/policy-documents/internal-plan/omission': () =>
          json(200, {
            omission: {
              entity: 'ORGANIZATION',
              recordedAt: '2026-12-21T01:00:00Z',
              recordedByName: '김관리',
            },
          }),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const region = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(region.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '내부 관리계획을 생략함으로 기록' }),
    );
    expect(dialog.getByText(/안전조치\(접근 권한 관리/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '생략함으로 기록' }));
    expect(
      await dialog.findByText('소상공인, 개인, 단체 가운데 하나를 선택해 주세요.'),
    ).toBeDefined();
    expect(
      dialog.getByText('처리하는 정보주체가 1만 명 미만일 때만 생략할 수 있습니다.'),
    ).toBeDefined();
    expect(backend.count('PUT /api/admin/policy-documents/internal-plan/omission')).toBe(0);

    fireEvent.click(dialog.getByRole('radio', { name: '단체' }));
    fireEvent.click(dialog.getByRole('checkbox', { name: /1만 명 미만입니다/ }));
    fireEvent.click(dialog.getByRole('button', { name: '생략함으로 기록' }));
    await waitFor(() => {
      expect(backend.bodyOf('PUT /api/admin/policy-documents/internal-plan/omission')).toEqual({
        entity: 'ORGANIZATION',
        underTenThousand: true,
      });
    });
  });

  it('생략 기록의 구분을 선택하다 닫으면 묻는다', async () => {
    const plan = launchStep({
      code: 'internal-plan',
      order: 900,
      label: '내부 관리계획',
      duty: 'REQUIRED_UNLESS_EXEMPT',
      basis: '개인정보 보호법 제29조, 개인정보의 안전성 확보조치 기준 제4조 ①',
      link: 'policy-documents',
    });
    const backend = createBackend(routes(launchChecklist([plan], 'internal-plan')));
    mountApp(backend.client, '/');
    await heading('대시보드');
    const region = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    await expectCloseGuarded({
      name: '내부 관리계획을 생략함으로 기록',
      open: () => {
        fireEvent.click(region.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }));
      },
      field: (dialog) => dialog.getByRole('radio', { name: '단체' }),
    });
  });

  it('생략 기록 폼은 구분마다 뜻을 늘 보이고, 비영리가 소상공인을 고르면 막지 않고 안내한다', async () => {
    const plan = launchStep({
      code: 'internal-plan',
      order: 900,
      label: '내부 관리계획',
      duty: 'REQUIRED_UNLESS_EXEMPT',
      basis: '개인정보 보호법 제29조, 개인정보의 안전성 확보조치 기준 제4조 ①',
      link: 'policy-documents',
    });
    const backend = createBackend(
      routes(launchChecklist([plan], 'internal-plan'), {
        [OMISSION]: () => json(200, { omission: null, organizationType: 'NONPROFIT' }),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const region = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(region.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '내부 관리계획을 생략함으로 기록' }),
    );
    // 소상공인이 아닌 기업은 수와 관계없이 세워야 한다는 것을 늘 보인다(안내서 143쪽)
    expect(
      dialog.getByText(/소상공인이 아닌 기업\(중소기업·중견기업·대기업\)은 정보주체 수와/),
    ).toBeDefined();
    // 선택지의 뜻은 펼치지 않아도 보이고 그 라디오의 설명으로 읽힌다
    const small = dialog.getByRole('radio', { name: '소상공인' });
    const describedBy = small.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(describedBy)?.textContent).toMatch(
      /^「소상공인기본법」 제2조 ①의 소상공인입니다\. .*5명 미만\(광업·제조업·건설업·운수업은 10명 미만\)/,
    );
    const status = document.querySelector('[data-kasl-plan-omission-notice]') as HTMLElement;
    expect(status.getAttribute('role')).toBe('status');
    expect(status.textContent).toBe('');
    fireEvent.click(small);
    expect(status.textContent).toMatch(
      /그 밖의 비영리 법인·단체는 근로자가 적어도 소상공인이 아닙니다/,
    );
    fireEvent.click(dialog.getByRole('radio', { name: '단체' }));
    expect(status.textContent).toBe('');
  });

  it('영리가 개인이나 단체를 고르면 소상공인이 아닌 기업은 생략할 수 없다고 안내한다', async () => {
    const plan = launchStep({
      code: 'internal-plan',
      order: 900,
      label: '내부 관리계획',
      duty: 'REQUIRED_UNLESS_EXEMPT',
      basis: '개인정보 보호법 제29조, 개인정보의 안전성 확보조치 기준 제4조 ①',
      link: 'policy-documents',
    });
    const backend = createBackend(
      routes(launchChecklist([plan], 'internal-plan'), {
        [OMISSION]: () => json(200, { omission: null, organizationType: 'COMMERCIAL' }),
      }),
    );
    mountApp(backend.client, '/');
    await heading('대시보드');

    const region = within(await screen.findByRole('region', { name: '사이트 공개 준비' }));
    fireEvent.click(region.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '내부 관리계획을 생략함으로 기록' }),
    );
    fireEvent.click(dialog.getByRole('radio', { name: '개인' }));
    expect(
      dialog.getByText(/소상공인이 아닌 기업은 생략할 수 없습니다\(안내서 143페이지\)/),
    ).toBeDefined();
  });
});

describe('접속기록 점검', () => {
  const routes = () => ({
    [ME]: () => json(200, reviewer()),
    [SUMMARY]: () => json(200, summary()),
    [ACCESS_RECENT]: () => json(200, emptyPage),
  });

  it('점검하지 않은 달을 적고, 기간을 직접 고른 화면에서는 점검하지 않은 첫 달부터 보게 한다', async () => {
    const backend = createBackend({
      ...routes(),
      [SUMMARY]: () => json(200, summary({ unreviewedMonths: ['2026-09', '2026-11'] })),
      [`${SUMMARY}?from=2026-09-30T15%3A00%3A00.000Z&to=2026-10-31T15%3A00%3A00.000Z`]: () =>
        json(200, summary({ unreviewedMonths: ['2026-09', '2026-11'] })),
    });

    mountApp(backend.client, '/reviews/access?from=2026-10-01&to=2026-10-31');
    await heading('접속기록 점검');

    expect(
      screen.getByText('접속기록을 아직 점검하지 않은 달: 2026년 9월, 2026년 11월'),
    ).toBeDefined();
    const from = () => screen.getByLabelText<HTMLInputElement>(/^시작 날짜/).value;
    expect(from()).toBe('2026-10-01');
    fireEvent.click(screen.getByRole('link', { name: '점검하지 않은 첫 달부터 보기' }));
    await waitFor(() => {
      expect(from()).toBe('2026-10-27');
    });
    expect(screen.queryByRole('link', { name: '점검하지 않은 첫 달부터 보기' })).toBeNull();
  });

  it('요약(종류별 건수, 목록, 조치 건수)을 보이고 해당 기록이 없는 종류는 글로 알린다', async () => {
    const backend = createBackend(routes());

    mountApp(backend.client, '/reviews/access');
    await heading('접속기록 점검');

    const counts = within(screen.getByRole('table', { name: /이상 징후 종류별 건수/ }));
    expect(
      within(
        counts.getByRole('rowheader', { name: '반복 실패' }).closest('tr') as HTMLElement,
      ).getByRole('cell').textContent,
    ).toBe('건수1건');
    expect(counts.getByText(/근무 시간: 월~금 09:00~18:00, 토·일 쉼, 휴일 쉼\./)).toBeDefined();
    // 탭의 이름에 이상 징후의 건수가 있어 열지 않아도 볼 것이 있는지 안다
    const tabs = within(screen.getByRole('tablist'));
    expect(tabs.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
      '요약과 점검 저장',
      '로그인 이상 징후, 2건',
      '개인정보 처리 이상 징후',
      'IP별 로그인과 접속 차단',
      '지난 점검',
    ]);
    // 의견은 첫 탭에서 바로 입력한다
    expect(screen.getByRole('textbox', { name: /^의견/ })).toBeDefined();
    expect(
      screen.getByText('이 기간의 조치: IP 차단 1건, 권한 변경 0건, 계정 정지 2건'),
    ).toBeDefined();

    fireEvent.click(tabs.getByRole('tab', { name: /^로그인 이상 징후/ }));
    expect(
      within(screen.getByRole('table', { name: '반복 실패' })).getByText('198.51.100.77'),
    ).toBeDefined();
    fireEvent.click(tabs.getByRole('tab', { name: /^개인정보 처리 이상 징후/ }));
    // 기록이 없는 목록은 목록마다 한 줄이 아니라 이름을 모아 한 줄로 보인다
    expect(screen.queryByRole('region', { name: '대량 조회' })).toBeNull();
    expect(
      within(screen.getByRole('region', { name: '해당하는 기록이 없는 목록' })).getByText(
        /대량 조회/,
      ),
    ).toBeDefined();
    fireEvent.click(tabs.getByRole('tab', { name: '지난 점검' }));
    expect(screen.getByText(/아직 점검한 적이 없습니다/)).toBeDefined();
  });

  it('쓰던 의견이나 차단 사유가 있으면 떠나기 전에 묻고, 되돌리거나 저장한 뒤에는 묻지 않는다', async () => {
    const SAVE = 'POST /api/admin/reviews/access';
    const backend = createBackend({ ...routes(), [SAVE]: () => json(201, { id: 1 }) });
    mountApp(backend.client, '/reviews/access');
    await heading('접속기록 점검');
    const opinion = () => screen.getByRole<HTMLTextAreaElement>('textbox', { name: /^의견/ });

    fireEvent.change(opinion(), { target: { value: '이상 없음' } });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(screen.getByRole('tab', { name: '지난 점검' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    fireEvent.click(screen.getByRole('tab', { name: '요약과 점검 저장' }));
    expect(opinion().value).toBe('이상 없음');
    fireEvent.change(opinion(), { target: { value: '' } });
    expect(asksBeforeUnload()).toBe(false);

    fireEvent.change(opinion(), { target: { value: '이상 없음' } });
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));
    await waitFor(() => {
      expect(opinion().value).toBe('');
    });
    expect(backend.count(SAVE)).toBe(1);
    expect(asksBeforeUnload()).toBe(false);

    // 차단 대화상자에 쓰던 사유도 같다. 대화상자를 닫으면 그친다
    fireEvent.click(screen.getByRole('tab', { name: /^로그인 이상 징후/ }));
    fireEvent.click(screen.getByRole('button', { name: /차단: 198\.51\.100\.77/ }));
    const dialog = within(await screen.findByRole('dialog'));
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), { target: { value: '공격' } });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(asksBeforeUnload()).toBe(false);
  });

  it('근무 시간 외 개인정보 열람의 메뉴는 키가 아니라 메뉴 이름으로 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      [SUMMARY]: () =>
        json(
          200,
          summary({
            offHoursPersonalData: [
              {
                occurredAt: '2026-11-26T15:30:00Z',
                adminId: 2,
                adminName: '이글쓴',
                action: 'personal-data.list',
                menu: 'accounts',
                subjects: 1,
                ip: '198.51.100.24',
                auditLogId: 7,
              },
            ],
          }),
        ),
      'GET /api/admin/type-names': () => json(200, { accounts: '계정 관리' }),
    });

    mountApp(backend.client, '/reviews/access?tab=personal-data');
    await heading('접속기록 점검');

    const table = within(
      screen.getByRole('table', { name: '근무 시간 외 개인정보 열람·다운로드' }),
    );
    expect(await table.findByText('계정 관리')).toBeDefined();
    expect(table.queryByText('accounts')).toBeNull();
  });

  it('대량 조회는 사람 수가 아니라 열람 건수로, 차단은 한 시간에 한 건만 남긴 기록으로 적는다', async () => {
    const backend = createBackend({
      ...routes(),
      [SUMMARY]: () =>
        json(
          200,
          summary({
            bulkViews: [
              { date: '2026-11-26', adminId: 2, adminName: '이글쓴', subjects: 320, requests: 40 },
            ],
            blockedAccessCount: 3,
            blockedAccesses: [
              {
                adminArea: true,
                ip: '203.0.113.7',
                occurredAt: '2026-11-26T03:00:00Z',
                ruleId: null,
                verdict: 'BLOCKED',
              },
            ],
          }),
        ),
    });
    mountApp(backend.client, '/reviews/access?tab=personal-data');
    await heading('접속기록 점검');
    const bulk = within(await screen.findByRole('table', { name: '대량 조회' }));
    expect(
      bulk.getByRole('columnheader', { name: '열람 건수(같은 사람을 다시 본 것 포함)' }),
    ).toBeDefined();
    expect(bulk.getByText('320건')).toBeDefined();
    expect(bulk.queryByText('320명')).toBeNull();

    fireEvent.click(screen.getByRole('tab', { name: /^IP별 로그인/ }));
    const blocked = await screen.findByRole('region', { name: 'IP 접근 제어의 차단 기록 (3건)' });
    expect(blocked.textContent).toContain('한 시간에 한 건만 남깁니다');
  });

  it('근무 시간 외 판정을 끄거나 계정을 제외했으면 그 사유·개수와 다른 이상 징후는 그대로 본다는 것을 알린다', async () => {
    const backend = createBackend({
      ...routes(),
      [SUMMARY]: () =>
        json(
          200,
          summary({
            thresholds: {
              workHours: {
                ...WORK_HOURS_STATUS,
                enabled: false,
                reason: '24시간 상담 운영',
                disabledInPeriod: true,
                exemptedAccounts: 2,
              },
              repeatedFailureCount: 5,
              bulkViewSubjects: 300,
            },
          }),
        ),
    });

    mountApp(backend.client, '/reviews/access');
    await heading('접속기록 점검');

    expect(screen.getByText(/근무 시간 외 판정에서 제외한 계정이 2개 있습니다/)).toBeDefined();
    expect(
      screen.getAllByText(
        /모든 계정의 근무 시간 외 판정이 비활성화되어 있습니다\(사유: 24시간 상담 운영\)/,
      ).length,
    ).toBeGreaterThan(0);
    expect(screen.getByText(/반복 실패, 대량 조회, 새 IP.*그대로 봅니다/)).toBeDefined();
    expect(screen.getByRole('link', { name: '근무 시간 기준' })).toBeDefined();
  });

  it('목록 표는 표마다 20행씩 쪽을 나눈다', async () => {
    const logins = Array.from({ length: 25 }, (_, index) => ({
      occurredAt: `2026-11-${String(1 + index).padStart(2, '0')}T15:30:00Z`,
      adminId: 2,
      adminName: `관리자${index + 1}`,
      ip: '198.51.100.24',
    }));
    const backend = createBackend({
      ...routes(),
      [SUMMARY]: () => json(200, summary({ offHoursLogins: logins })),
    });
    mountApp(backend.client, '/reviews/access?tab=logins');
    await heading('접속기록 점검');

    const table = () => within(screen.getByRole('table', { name: '근무 시간 외 로그인' }));
    expect(table().getByText('관리자20')).toBeDefined();
    expect(table().queryByText('관리자21')).toBeNull();
    const region = within(screen.getByRole('region', { name: '근무 시간 외 로그인' }));
    fireEvent.click(region.getByRole('button', { name: '2페이지' }));
    await waitFor(() => {
      expect(table().getByText('관리자21')).toBeDefined();
    });
    expect(table().queryByText('관리자1')).toBeNull();
  });

  it('의견이 비면 저장하지 않고 칸 옆에 알리며 초점을 옮긴다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/reviews/access');
    await heading('접속기록 점검');

    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    const opinion = screen.getByRole('textbox', { name: /의견/ });
    expect(opinion.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(opinion);
    expect(backend.count(ACCESS)).toBe(0);
  });

  it('의견과 서버 접속기록 확인 여부만 보낸다(건수는 서버가 다시 센다). 저장하면 알리고 칸을 비운다', async () => {
    const backend = createBackend({
      ...routes(),
      [ACCESS]: () => json(201, { id: 1 }),
    });
    mountApp(backend.client, '/reviews/access');
    await heading('접속기록 점검');

    fireEvent.change(screen.getByRole('textbox', { name: /의견/ }), {
      target: { value: ' 이상 없음 ' },
    });
    fireEvent.click(
      screen.getByRole('checkbox', { name: /서버 접속기록을 운영 보고로 확인했습니다/ }),
    );
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    expect(await actionFinished('접속기록 점검을 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(ACCESS)).toEqual({ opinion: '이상 없음', serverAccessChecked: true });
    expect(screen.getByRole<HTMLTextAreaElement>('textbox', { name: /의견/ }).value).toBe('');
    // 요약과 기록을 다시 불러온다
    await waitFor(() => {
      expect(backend.count(SUMMARY)).toBe(2);
    });
  });

  it('끝난 달을 모두 점검했으면 저장 폼 대신 다음에 점검할 날과 지난 점검을 보이고, 기간을 적용하면 그 기간을 점검한다', async () => {
    let reviewed = false;
    const PICKED = 'GET /api/admin/reviews/access/summary?';
    const done = () => summary({ previousReviewedAt: '2026-11-27T00:00:00Z' });
    const backend = createBackend({
      ...routes(),
      [SUMMARY]: () => json(200, reviewed ? done() : summary()),
      [ACCESS]: () => {
        reviewed = true;
        return json(201, { id: 1 });
      },
    });
    const original = backend.client.get.bind(backend.client);
    vi.spyOn(backend.client, 'get').mockImplementation((url, ...rest) => {
      // 고른 기간의 요약: 주소에 화면의 날짜가 들어간다
      if (url.startsWith(PICKED.slice(4))) backend.routes[`GET ${url}`] ??= () => json(200, done());
      return original(url, ...rest);
    });
    mountApp(backend.client, '/reviews/access');
    await heading('접속기록 점검');
    fireEvent.change(screen.getByRole('textbox', { name: /의견/ }), {
      target: { value: '이상 없음' },
    });
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    const title = await screen.findByRole('heading', { name: '지금 점검할 접속기록이 없습니다' });
    expect(await actionFinished('접속기록 점검을 저장했습니다.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    expect(screen.getByText(/이번 달의 접속기록은 \d{4}\. \d+\. 1\.부터 점검합니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '점검 저장' })).toBeNull();
    expect(screen.queryByRole('tablist')).toBeNull();
    expect(screen.queryByText(/^점검 기간: /)).toBeNull();
    expect(screen.getByText('최근 접속기록 점검')).toBeDefined();

    // 고치지 않고 [적용]을 눌러도 보이는 기간을 점검한다
    fireEvent.click(screen.getByRole('button', { name: '적용' }));
    expect(await screen.findByRole('button', { name: '점검 저장' })).toBeDefined();
    expect(window.location.search).toMatch(/from=.*&to=/);
  });

  it('[이 IP 차단]은 사유를 받아 차단 규칙을 넣는다. 만료일은 한국 시간으로 그날 끝까지다', async () => {
    const backend = createBackend({
      ...routes(),
      [RULES]: () => json(201, { id: 9 }),
    });
    mountApp(backend.client, '/reviews/access?tab=logins');
    await heading('접속기록 점검');

    fireEvent.click(screen.getByRole('button', { name: '이 IP 차단: 198.51.100.77' }));
    const dialog = within(screen.getByRole('dialog', { name: 'IP 차단' }));
    // 만료일을 정한다고 고르고 비워 두면 사유와 만료일을 한 번에 알리고 초점은 첫 칸으로 간다
    fireEvent.click(dialog.getByRole('radio', { name: '만료일 정함' }));
    fireEvent.click(dialog.getByRole('button', { name: '이 IP 차단' }));
    expect(dialog.getByText(/사유를 입력해 주세요/)).toBeDefined();
    const until = dialog.getByLabelText(/^만료일(?! 정함)/);
    expect(until.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(dialog.getByRole('textbox', { name: /사유/ }));
    expect(backend.count(RULES)).toBe(0);
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '로그인 시도 반복' },
    });
    fireEvent.click(dialog.getByRole('radio', { name: '만료일 정함' }));
    fireEvent.change(dialog.getByLabelText(/^만료일(?! 정함)/), {
      target: { value: '2026-12-05' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '이 IP 차단' }));

    expect((await notice()).getByText('198.51.100.77을 차단했습니다.')).toBeDefined();
    expect(backend.bodyOf(RULES)).toEqual({
      kind: 'BLOCK',
      range: '198.51.100.77',
      scope: 'ADMIN',
      expiresAt: '2026-12-05T15:00:00.000Z',
      reason: '로그인 시도 반복',
    });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('IP 차단의 사유를 입력하다 닫으면 묻는다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/reviews/access?tab=logins');
    await heading('접속기록 점검');
    await expectCloseGuarded({
      name: 'IP 차단',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '이 IP 차단: 198.51.100.77' }));
      },
      field: (dialog) => dialog.getByRole('textbox', { name: /사유/ }),
      value: '로그인 시도 반복',
    });
  });

  it('지금 접속한 IP가 막히는 차단이면(409) 대화상자와 입력을 그대로 두고 서버의 글을 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      [RULES]: () => problem(409, 'ip-self-lockout'),
    });
    mountApp(backend.client, '/reviews/access?tab=logins');
    await heading('접속기록 점검');

    fireEvent.click(screen.getByRole('button', { name: '이 IP 차단: 198.51.100.77' }));
    const dialog = within(screen.getByRole('dialog', { name: 'IP 차단' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), { target: { value: '시험' } });
    fireEvent.click(dialog.getByRole('button', { name: '이 IP 차단' }));

    expect((await dialog.findByRole('alert')).textContent).toBe('detail of ip-self-lockout');
    expect(dialog.getByRole<HTMLTextAreaElement>('textbox', { name: /사유/ }).value).toBe('시험');
  });
});

describe('정기 권한 점검', () => {
  const routes = () => ({
    [ME]: () => json(200, reviewer()),
    [CURRENT]: () => json(200, current()),
    [SCHEDULE]: () => json(200, scheduleView),
    [ROLES]: () => json(200, [SYSTEM_ROLE, role(), role({ id: 3, name: '행사 담당' })]),
  });

  it('중지되지 않은 계정만 결정 대상이고, 자기 계정은 권한 변경과 중지를 고를 수 없다', async () => {
    const backend = createBackend(routes());

    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');

    expect(screen.getByText(/정기 권한 점검일\(2026\. 9\. 1\.\)이 되었습니다/)).toBeDefined();
    expect(screen.getAllByRole('group')).toHaveLength(2);
    expect(screen.getByText(/이미 정지된 계정 1개는 대상이 아닙니다/)).toBeDefined();
    expect(group('김관리').getByRole<HTMLInputElement>('radio', { name: '정지' }).disabled).toBe(
      true,
    );
    expect(
      group('김관리').getByRole<HTMLInputElement>('radio', { name: '권한 변경' }).disabled,
    ).toBe(true);
    expect(group('이글쓴').getByRole<HTMLInputElement>('radio', { name: '정지' }).disabled).toBe(
      false,
    );
    expect(screen.getByText(/해마다 3월 1일, 9월 1일에 점검 알림이 표시됩니다/)).toBeDefined();
  });

  it('대상 계정이 가진 역할마다 메뉴×동작 표를 읽기 전용으로 보인다. 최고관리자는 표 대신 글로 적는다', async () => {
    const backend = createBackend({
      ...routes(),
      [ROLE_MENUS]: () => json(200, CATALOG),
      [ROLES]: () =>
        json(200, [
          SYSTEM_ROLE,
          role({ permissions: ['notice:VIEW', 'notice:UPDATE'] }),
          role({ id: 3, name: '행사 담당' }),
        ]),
    });

    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');
    const section = within(await screen.findByRole('region', { name: '역할별 권한' }));

    // 계정이 없는 역할("행사 담당")은 나오지 않는다
    expect(section.queryByText(/행사 담당/)).toBeNull();
    expect(section.getByText('모든 메뉴의 모든 권한을 가집니다.')).toBeDefined();
    const table = within(section.getByRole('table', { hidden: true }));
    const row = within(table.getByRole('row', { name: /공지 관리/, hidden: true }));
    expect(row.getAllByRole('cell', { hidden: true }).map((cell) => cell.textContent)).toEqual([
      '허용',
      '없음',
      '허용',
      '없음',
      '사용 안 함',
    ]);
    // 보기만 하는 표라 체크박스가 없다
    expect(table.queryAllByRole('checkbox', { hidden: true })).toEqual([]);
  });

  it('역할·권한 표·점검 날짜가 늦게 와도 결정 라디오를 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    // 역할은 점검 대상이 온 뒤에 묻고, 오면 그 위에 "역할별 권한" 구역이 생긴다. 점검 날짜 구역도 위에 있다
    const roles = heldRoute(() =>
      json(200, [SYSTEM_ROLE, role({ permissions: ['notice:VIEW'] }), role({ id: 3 })]),
    );
    const schedule = heldRoute(() => json(200, scheduleView));
    const backend = createBackend({
      ...routes(),
      [ROLE_MENUS]: () => json(200, CATALOG),
      [ROLES]: roles.route,
      [SCHEDULE]: schedule.route,
    });
    mountApp(backend.client, '/reviews/accounts');
    await waitFor(() => {
      expect(backend.count(ROLES)).toBe(1);
    });
    await waitFor(() => {
      expect(backend.count(ROLE_MENUS)).toBe(1);
    });
    // 점검 대상은 왔지만 늦은 응답이 남아 있는 동안은 불러오는 중만 보인다
    expect(loadingShown()).toBe(true);
    expect(screen.queryByRole('heading', { level: 1 })).toBeNull();
    expect(screen.queryAllByRole('radio')).toEqual([]);

    await act(async () => {
      schedule.release();
      await Promise.resolve();
    });
    expect(screen.queryAllByRole('radio')).toEqual([]);
    await act(async () => {
      roles.release();
      await Promise.resolve();
    });

    await heading('정기 권한 점검');
    // 라디오가 보일 때 위의 구역은 이미 다 그려져 있다
    expect(screen.getByRole('region', { name: '역할별 권한' })).toBeDefined();
    expect(screen.getByText(/해마다 3월 1일, 9월 1일에 점검 알림이 표시됩니다/)).toBeDefined();
    expect(group('이글쓴').getByRole('radio', { name: '유지' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('늦은 구역의 조회가 실패(500)하면 기한을 기다리지 않고 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      [ROLE_MENUS]: () => problem(500, 'internal'),
      [ROLES]: () => problem(500, 'internal'),
    });
    mountApp(backend.client, '/reviews/accounts');
    // 첫 시도가 실패한 조회는 다시 시도하는 동안에도 기다리지 않는다: 기한(4초)보다 훨씬 먼저 보인다
    const started = Date.now();
    await heading('정기 권한 점검');
    expect(Date.now() - started).toBeLessThan(FIRST_LOADS_DEADLINE_MS);
    expect(group('이글쓴').getByRole('radio', { name: '유지' })).toBeDefined();
  });

  it('뒤로 가기의 스크롤은 늦은 응답까지 와서 화면이 보인 뒤에 복원한다', async () => {
    // 첫 화면도 방문 기록의 이동(POP)이다: 저장해 둔 위치가 있으면 본문 <h1>이 알린 뒤 복원한다
    sessionStorage.setItem('kasl-scroll', JSON.stringify({ 'default /reviews/accounts': 1234 }));
    const restored: boolean[] = [];
    const scrollTo = vi.fn((_x: number, y: number) => {
      if (y === 1234) restored.push(screen.queryAllByRole('radio').length > 0);
    });
    vi.stubGlobal('scrollTo', scrollTo);
    const roles = heldRoute(() => json(200, [SYSTEM_ROLE, role(), role({ id: 3 })]));
    const backend = createBackend({ ...routes(), [ROLES]: roles.route });
    mountApp(backend.client, '/reviews/accounts');
    await waitFor(() => {
      expect(backend.count(ROLES)).toBe(1);
    });
    // 감춘 짧은 문서에 복원하면 위치가 잘린다: 아직 복원하지 않는다
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getAllByRole('radio', { hidden: true }).length).toBeGreaterThan(0);
    });
    expect(screen.queryAllByRole('radio')).toEqual([]);
    expect(scrollTo).not.toHaveBeenCalledWith(0, 1234);

    await act(async () => {
      roles.release();
      await Promise.resolve();
    });
    await heading('정기 권한 점검');
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 1234);
    });
    expect(restored).toEqual([true]);
  });

  /** 저장해 둔 위치(1234)로 첫 화면을 열고, 늦은 응답을 붙잡아 본문을 감춰 둔 채 `during`을 부른 뒤 풀어 본문을 보인다 */
  async function revealAfter(during: () => void) {
    sessionStorage.setItem('kasl-scroll', JSON.stringify({ 'default /reviews/accounts': 1234 }));
    const scrollTo = vi.fn();
    vi.stubGlobal('scrollTo', scrollTo);
    const roles = heldRoute(() => json(200, [SYSTEM_ROLE, role(), role({ id: 3 })]));
    const backend = createBackend({ ...routes(), [ROLES]: roles.route });
    mountApp(backend.client, '/reviews/accounts');
    await waitFor(() => {
      expect(screen.getAllByRole('radio', { hidden: true }).length).toBeGreaterThan(0);
    });
    expect(screen.queryAllByRole('radio')).toEqual([]);
    during();
    await act(async () => {
      roles.release();
      await Promise.resolve();
    });
    await heading('정기 권한 점검');
    // 본문이 보이고(복원은 이 커밋의 효과에서 한다) 효과가 모두 돈 뒤에 본다
    await waitFor(() => {
      expect(screen.getAllByRole('radio').length).toBeGreaterThan(0);
    });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
    return scrollTo;
  }

  it('화면이 보이기 전에 사용자가 먼저 누르거나 키를 누르거나 세로로 스크롤하면 미뤄 둔 스크롤 복원을 버린다', async () => {
    // 새로 고침 뒤 불러오는 동안 메뉴를 눌렀는데 화면이 보이며 복원하면, 누르던 링크가 포인터 밑에서 밀려 이동이 일어나지 않는다
    for (const during of [
      () => fireEvent.pointerDown(document.body),
      () => fireEvent.keyDown(document.body, { key: 'Tab' }),
      () => fireEvent.wheel(document.body, { deltaY: 100 }),
    ]) {
      const scrollTo = await revealAfter(during);
      expect(scrollTo).not.toHaveBeenCalledWith(0, 1234);
      vi.unstubAllGlobals();
    }
  });

  it('수식키만 누르거나 가로로만 휠을 굴린 것은 복원을 버리지 않는다', async () => {
    // 단축키를 누르는 중이거나 트랙패드의 뒤로 가기 스와이프가 남긴 관성이다
    const scrollTo = await revealAfter(() => {
      fireEvent.keyDown(document.body, { key: 'Alt' });
      fireEvent.keyDown(document.body, { key: 'Shift' });
      fireEvent.wheel(document.body, { deltaX: 80, deltaY: 0 });
    });
    expect(scrollTo).toHaveBeenCalledWith(0, 1234);
  });

  it('키를 누른 뒤 뒤로 가기를 하면 그 이동의 복원은 그대로 한다', async () => {
    sessionStorage.setItem('kasl-scroll', JSON.stringify({ 'default /reviews/accounts': 1234 }));
    const scrollTo = vi.fn();
    vi.stubGlobal('scrollTo', scrollTo);
    const backend = createBackend(routes());
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 1234);
    });
    scrollTo.mockClear();

    fireEvent.click(
      within(screen.getByRole('navigation', { name: '관리자 메뉴' })).getByRole('link', {
        name: '대시보드',
      }),
    );
    await heading('대시보드');
    // 뒤로 가기 단축키(Alt+←)의 keydown은 이동보다 먼저 온다: 앞 화면의 복원만 버리고 뒤로 간 화면의 복원은 한다
    fireEvent.keyDown(document.body, { key: 'ArrowLeft', altKey: true });
    act(() => {
      window.history.back();
    });
    await heading('정기 권한 점검');
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 1234);
    });
  });

  it('결정이나 사유가 빠진 계정이 있으면 저장하지 않고 그 계정의 칸 옆에 알리며 첫 오류로 초점을 옮긴다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');

    fireEvent.click(group('김관리').getByRole('radio', { name: '유지' }));
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    expect(group('김관리').getByText(/사유를 입력해 주세요/)).toBeDefined();
    expect(
      group('이글쓴').getByText('유지, 권한 변경, 정지 가운데 하나를 선택해 주세요.'),
    ).toBeDefined();
    // 결정하지 않은 계정도 사유 칸이 보이므로 함께 알린다
    expect(group('이글쓴').getByText(/사유를 입력해 주세요/)).toBeDefined();
    expect(document.activeElement).toBe(group('김관리').getByRole('textbox', { name: /사유/ }));
    expect(backend.count(ACCOUNT_REVIEW)).toBe(0);
  });

  it('계정마다의 결정과 사유를 보내고(권한 변경은 역할과 함께) 저장한 결과를 표로 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      [ACCOUNT_REVIEW]: () =>
        json(201, {
          id: 1,
          reviewedAt: '2026-11-27T01:00:00Z',
          reviewerId: 1,
          reviewerName: '김관리',
          reviewerRole: '최고관리자',
          opinion: null,
          keptCount: 1,
          changedCount: 1,
          suspendedCount: 0,
          items: [
            {
              accountId: 1,
              username: 'manager',
              displayName: '김관리',
              roleName: '최고관리자',
              decision: 'KEEP',
              newRoleName: null,
              reason: '담당자',
            },
            {
              accountId: 2,
              username: 'writer',
              displayName: '이글쓴',
              roleName: '콘텐츠 담당자',
              decision: 'CHANGE_ROLE',
              newRoleName: '행사 담당',
              reason: '업무 변경',
            },
          ],
        }),
    });
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');
    await waitFor(() => {
      expect(backend.count(ROLES)).toBe(1);
    });

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.click(group('김관리').getByRole('radio', { name: '유지' }));
    fireEvent.change(group('김관리').getByRole('textbox', { name: /사유/ }), {
      target: { value: '담당자' },
    });
    fireEvent.click(group('이글쓴').getByRole('radio', { name: '권한 변경' }));
    // 지금 역할은 바꿀 역할의 선택지에 없다
    const select = group('이글쓴').getByRole('combobox', { name: /변경할 역할/ });
    expect(optionsOf(select).map((option) => option.textContent)).not.toContain('콘텐츠 담당자');
    chooseOption(select, '3');
    fireEvent.change(group('이글쓴').getByRole('textbox', { name: /사유/ }), {
      target: { value: '업무 변경' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    expect(
      (await notice()).getByText(
        '정기 권한 점검을 저장했습니다. 유지 1개, 권한 변경 1개, 정지 0개.',
      ),
    ).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(ACCOUNT_REVIEW)).toEqual({
      decisions: [
        { accountId: 1, decision: 'KEEP', reason: '담당자' },
        { accountId: 2, decision: 'CHANGE_ROLE', roleId: 3, reason: '업무 변경' },
      ],
    });
    const done = within(screen.getByRole('table', { name: /저장한 계정별 결정/ }));
    expect(done.getByText('권한 변경 → 행사 담당')).toBeDefined();

    // 안내는 방금 저장한 시각을 마지막 점검으로 보인다. 점검 대상을 다시 받으면 결과 표가 사라지므로 떠날 때 받는다
    expect(screen.getByText(/마지막 점검: 2026\. 11\. 27\. 오전 10:00/)).toBeDefined();
    expect(screen.queryByText(/아직 점검한 적이 없습니다/)).toBeNull();
    expect(backend.count(CURRENT)).toBe(1);
  });

  it('서버가 거부하면(마지막 최고관리자 409) 아무것도 저장되지 않았다고 알리고 입력을 그대로 둔다', async () => {
    const backend = createBackend({
      ...routes(),
      [CURRENT]: () => json(200, current({ accounts: [reviewAccount()] })),
      [ACCOUNT_REVIEW]: () => problem(409, 'conflict'),
    });
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');

    fireEvent.click(group('이글쓴').getByRole('radio', { name: '정지' }));
    fireEvent.change(group('이글쓴').getByRole('textbox', { name: /사유/ }), {
      target: { value: '퇴직' },
    });
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    expect(await screen.findByText(/저장하지 않았습니다\. detail of conflict/)).toBeDefined();
    expect(asksBeforeUnload()).toBe(true);
    expect(group('이글쓴').getByRole<HTMLInputElement>('textbox', { name: /사유/ }).value).toBe(
      '퇴직',
    );
  });

  it('서버의 계정별 오류(decisions[n].reason)는 그 계정의 칸 옆에 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      [CURRENT]: () => json(200, current({ accounts: [reviewAccount()] })),
      [ACCOUNT_REVIEW]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'decisions[0].reason', message: '500자 이하로 입력해 주세요.' }],
        }),
    });
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');

    fireEvent.click(group('이글쓴').getByRole('radio', { name: '유지' }));
    fireEvent.change(group('이글쓴').getByRole('textbox', { name: /사유/ }), {
      target: { value: '길다' },
    });
    fireEvent.click(screen.getByRole('button', { name: '점검 저장' }));

    expect(await group('이글쓴').findByText('500자 이하로 입력해 주세요.')).toBeDefined();
  });

  it('조회에 재인증이 필요하면 재인증한 뒤 다시 불러온다', async () => {
    let reauthenticated = false;
    stubPasskey();
    const backend = createBackend({
      ...routes(),
      [CURRENT]: () => (reauthenticated ? json(200, current()) : problem(403, 'reauth-required')),
      [REAUTH_OPTIONS]: () => json(200, { publicKey }),
      [REAUTH_VERIFY]: () => {
        reauthenticated = true;
        return json(200, session());
      },
    });

    mountApp(backend.client, '/reviews/accounts');
    fireEvent.click(await screen.findByRole('button', { name: '패스키로 인증' }));

    await heading('정기 권한 점검');
    expect(backend.bodyOf(REAUTH_VERIFY)).toEqual({ credential: credentialJson });
  });

  it('점검 날짜를 변경하다 [취소]하면 묻고, 고치지 않았으면 바로 닫는다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');
    const open = () => {
      fireEvent.click(screen.getByRole('button', { name: '점검 날짜 변경' }));
      return within(screen.getByRole('form', { name: '점검 날짜 변경' }));
    };
    const shown = () => screen.queryByRole('form', { name: '점검 날짜 변경' });
    const month = (form: ReturnType<typeof open>) =>
      within(form.getByRole('group', { name: '날짜 1' })).getByRole('combobox', { name: '월' });

    fireEvent.click(open().getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(shown()).toBeNull();

    const form = open();
    const before = month(form).textContent;
    chooseOption(month(form), '4월');
    fireEvent.click(form.getByRole('button', { name: '취소' }));
    fireEvent.click(within(await formLeaveQuestion()).getByRole('button', { name: '계속 입력' }));
    expect(month(form).textContent).toContain('4월');
    fireEvent.click(form.getByRole('button', { name: '취소' }));
    fireEvent.click(
      within(await formLeaveQuestion()).getByRole('button', { name: '저장하지 않고 닫기' }),
    );
    await waitFor(() => {
      expect(shown()).toBeNull();
    });
    expect(month(open()).textContent).toBe(before);
  });

  it('점검 날짜: 날짜마다 [월][일]을 고른다(2월은 28일까지). 저장하면 읽은 버전과 사유를 함께 보낸다', async () => {
    const backend = createBackend({
      ...routes(),
      [SAVE_SCHEDULE]: () =>
        json(200, { ...scheduleView, dates: ['04-01', '10-01'], customized: true, version: 4 }),
    });
    mountApp(backend.client, '/reviews/accounts');
    await heading('정기 권한 점검');

    fireEvent.click(screen.getByRole('button', { name: '점검 날짜 변경' }));
    const form = within(screen.getByRole('form', { name: '점검 날짜 변경' }));
    // 날짜를 글로 적는 칸은 없다
    expect(form.queryByRole('textbox', { name: /점검 날짜/ })).toBeNull();
    const first = within(form.getByRole('group', { name: '날짜 1' }));
    const second = within(form.getByRole('group', { name: '날짜 2' }));
    // 폼을 열면 첫 날짜의 월 칸으로 초점이 간다
    await waitFor(() => {
      expect(document.activeElement).toBe(first.getByRole('combobox', { name: '월' }));
    });
    chooseOption(first.getByRole('combobox', { name: '월' }), '2월');
    expect(optionsOf(first.getByRole('combobox', { name: '일' }))).toHaveLength(28);
    chooseOption(first.getByRole('combobox', { name: '월' }), '4월');
    chooseOption(second.getByRole('combobox', { name: '월' }), '10월');
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '회계 연도에 맞춤' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(form.getByRole('button', { name: '날짜 저장' }));

    expect(await actionFinished('점검 날짜를 저장했습니다.')).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(SAVE_SCHEDULE)).toEqual({
      dates: ['04-01', '10-01'],
      reason: '회계 연도에 맞춤',
      version: 3,
    });
    expect(
      await screen.findByText(/해마다 4월 1일, 10월 1일에 점검 알림이 표시됩니다/),
    ).toBeDefined();
  });
});

describe('장기 미사용 계정', () => {
  const item = {
    id: 5,
    username: 'temp',
    displayName: '정임시',
    roleName: '콘텐츠 담당자',
    superAdmin: false,
    status: 'ACTIVE',
    kind: 'DORMANT',
    lastLoginAt: '2026-07-01T00:00:00Z',
    since: '2026-07-01T00:00:00Z',
    version: 6,
  };

  it('유지는 사유를 받아 기록하고, 다음 안내 때를 알린 뒤 목록을 다시 불러온다', async () => {
    let kept = false;
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [DORMANT]: () =>
        json(200, { dormantDays: 90, autoSuspend: false, items: kept ? [] : [item] }),
      'POST /api/admin/reviews/dormant-accounts/5/keep': refusedFirst(() => {
        kept = true;
        return json(201, { id: 1, nextNoticeAt: '2027-02-25T00:00:00Z' });
      }),
    });
    mountApp(backend.client, '/reviews/dormant-accounts');
    await heading('장기 미사용 계정');

    fireEvent.click(screen.getByRole('button', { name: '정임시 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '유지' }));
    const dialog = within(screen.getByRole('dialog', { name: '유지' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '휴직 중' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '유지' }));
    await retryInDialog('유지');

    expect((await notice()).getByText(/정임시 계정을 유지합니다\. 2027\. 2\. 25\./)).toBeDefined();
    expect(backend.bodyOf('POST /api/admin/reviews/dormant-accounts/5/keep')).toEqual({
      reason: '휴직 중',
    });
    expect(await screen.findByText('안내할 계정이 없습니다')).toBeDefined();
  });

  it('중지는 계정 API를 목록의 버전과 사유로 부른다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [DORMANT]: () => json(200, { dormantDays: 90, autoSuspend: true, items: [item] }),
      'POST /api/admin/accounts/5/suspend': () => json(200, {}),
    });
    mountApp(backend.client, '/reviews/dormant-accounts');
    await heading('장기 미사용 계정');

    expect(screen.getByText(/자동 정지가 활성화되어 있습니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '정임시 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '계정 정지' }));
    const dialog = within(screen.getByRole('dialog', { name: '계정 정지' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), { target: { value: '퇴직' } });
    fireEvent.click(dialog.getByRole('button', { name: '계정 정지' }));

    await waitFor(() => {
      expect(backend.bodyOf('POST /api/admin/accounts/5/suspend')).toEqual({
        reason: '퇴직',
        version: 6,
      });
    });
  });

  it('409 뒤 최신 목록을 다시 불러오는 동안 행의 작업을 쓸 수 없고, 최신 목록이 그려진 뒤에 알리며 최신 버전으로 보낸다', async () => {
    const SUSPEND = 'POST /api/admin/accounts/5/suspend';
    let reloaded: (response: Response) => void = () => undefined;
    let suspensions = 0;
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      // 처음은 바로, 409 뒤의 다시 불러오기는 테스트가 풀 때까지 늦춘다. 그사이 다른 사람이 이름을 바꿨다(버전 7)
      [DORMANT]: () =>
        backend.count(DORMANT) === 2
          ? new Promise<Response>((resolve) => {
              reloaded = resolve;
            })
          : json(200, {
              dormantDays: 90,
              autoSuspend: false,
              items: backend.count(DORMANT) === 1 ? [item] : [],
            }),
      [SUSPEND]: () => ((suspensions += 1) === 1 ? problem(409, 'conflict') : json(200, {})),
    });

    // 바쁜 브라우저처럼 쿼리 결과가 화면에 닿는 차례(`notifyManager`)를 늦춘다: 그사이 다른 그리기가 먼저 끝난다
    notifyManager.setScheduler((callback) => setTimeout(callback, 30));
    onTestFinished(() => {
      notifyManager.setScheduler((callback) => setTimeout(callback, 0));
    });
    mountApp(backend.client, '/reviews/dormant-accounts');
    await heading('장기 미사용 계정');
    const suspendWith = (reason: string) => {
      const dialog = within(screen.getByRole('dialog', { name: '계정 정지' }));
      fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
        target: { value: reason },
      });
      fireEvent.click(dialog.getByRole('button', { name: '계정 정지' }));
    };
    fireEvent.click(screen.getByRole('button', { name: '정임시 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '계정 정지' }));
    suspendWith('퇴직');

    await waitFor(() => {
      expect(backend.count(DORMANT)).toBe(2);
    });
    // 다시 불러오는 중: 행의 작업은 쓸 수 없고 골라도 대화상자가 열리지 않는다. 아직 알리지 않는다
    fireEvent.click(screen.getByRole('button', { name: '정임시 관리' }));
    for (const name of ['유지', '계정 정지']) {
      expect(screen.getByRole('menuitem', { name }).getAttribute('aria-disabled'), name).toBe(
        'true',
      );
    }
    fireEvent.click(screen.getByRole('menuitem', { name: '계정 정지' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '유지' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByText(/detail of conflict/)).toBeNull();
    fireEvent.keyDown(screen.getByRole('menuitem', { name: '유지' }), { key: 'Escape' });

    reloaded(
      json(200, {
        dormantDays: 90,
        autoSuspend: false,
        items: [{ ...item, displayName: '정임시2', version: 7 }],
      }),
    );
    // 알림이 보일 때는 이미 최신 목록(버전 7)이 그려져 있다
    const conflict = await screen.findByText(/detail of conflict/);
    expect(conflict.textContent).toContain('최신 내용을 다시 불러왔습니다');
    expect(screen.getByRole('rowheader', { name: '정임시2 (temp)' })).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '정임시2 관리' }));
    await waitFor(() => {
      expect(
        screen.getByRole('menuitem', { name: '계정 정지' }).getAttribute('aria-disabled'),
      ).toBeNull();
    });
    fireEvent.click(screen.getByRole('menuitem', { name: '계정 정지' }));
    suspendWith('퇴직');
    expect(await (await notice()).findByText('정임시2 계정을 정지했습니다.')).toBeDefined();
    expect(backend.bodyOf(SUSPEND)).toEqual({ reason: '퇴직', version: 7 });
    expect(backend.count(SUSPEND)).toBe(2);
  });
});

const PLAN_READY: PlanReviewForm = {
  state: 'READY',
  omission: null,
  checklist: {
    revision: '2026-9',
    planVersion: 2,
    checkedText: 'checked-1',
    groups: planGroups(),
    accounts: [
      {
        name: '김관리',
        roleName: '최고관리자',
        personalData: true,
        lastLoginAt: null,
        createdAt: '2026-01-05T01:00:00Z',
      },
    ],
  },
  lastReview: { id: 3, reviewedOn: '2025-11-20', checklistRevision: '2026-9' },
  followUps: [],
  actionDueLimitYears: 1,
};
const PLAN_GROUP_TITLES = planGroups().map((item) => item.title);
const planGroup = (title: string) => screen.getByRole('group', { name: title });
/** 다섯 묶음을 모두 "모두 그렇습니다"로 답한다 */
const answerAllTrue = () => {
  for (const title of PLAN_GROUP_TITLES) {
    fireEvent.click(within(planGroup(title)).getByRole('radio', { name: '모두 그렇습니다' }));
  }
};
const PLAN_RECORD = {
  id: 1,
  reviewedAt: '2026-11-20T01:00:00Z',
  reviewedOn: '2026-11-20',
  reviewerId: 1,
  reviewerName: '김점검',
  reviewerRole: '최고관리자',
  planVersion: 2,
  checklistRevision: '2026-9',
  summary: '보호책임자와 담당자 2명이 점검',
  counts: { compliant: 17, insufficient: 1, notApplicable: 0 },
  followUpCounts: { done: 0, inProgress: 1, overdue: 0, carried: 0 },
};
/** 묶음마다의 답만 보낸 요청의 묶음 */
const ALL_TRUE_GROUPS = planGroups().map((item) => ({
  key: item.key,
  answer: 'ALL_TRUE',
  checks: [],
}));

describe('이행 점검', () => {
  const mountPlan = (
    form: () => Response,
    extra: Parameters<typeof createBackend>[0] = {},
    path = '/reviews/plan',
  ) => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PLAN_RECENT]: () => json(200, { ...emptyPage, size: 10 }),
      [PLAN_FORM]: form,
      [PLAN]: () => json(201, { id: 1 }),
      ...extra,
    });
    mountApp(backend.client, path);
    return backend;
  };
  /** 점검하는 화면(폼) */
  const mountForm = (form: () => Response, extra: Parameters<typeof createBackend>[0] = {}) =>
    mountPlan(form, extra, '/reviews/plan/new');
  /** 저장하면 첫 화면으로 돌아가 결과를 알린다 */
  const savedAndBack = async () => {
    await heading('내부 관리계획 이행 점검');
    expect(
      (await screen.findAllByText('내부 관리계획 이행 점검을 저장했습니다.')).length,
    ).toBeGreaterThan(0);
    expect(screen.queryByRole('button', { name: '이행 점검 답변 저장' })).toBeNull();
  };

  it('첫 화면은 마지막 점검일과 지난 점검 목록을 보이고, 점검은 [이행 점검 시작]으로 여는 화면에서 한다', async () => {
    mountPlan(() => json(200, PLAN_READY), {
      [PLAN_RECENT]: () =>
        json(200, { ...emptyPage, size: 10, totalItems: 1, items: [PLAN_RECORD] }),
    });
    await heading('내부 관리계획 이행 점검');
    expect(screen.getByText(/마지막 점검일은 2025\. 11\. 20\.입니다/)).toBeDefined();
    expect(screen.getByRole('table', { name: /지난 이행 점검/ })).toBeDefined();
    expect(document.querySelector('[data-kasl-plan-group]')).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: '이행 점검 시작' }));
    await heading('내부 관리계획 이행 점검하기');
    expect(document.querySelectorAll('[data-kasl-plan-group]')).toHaveLength(5);
  });

  it('답하다가 나가면 확인하고, 답하지 않았으면 묻지 않는다', async () => {
    mountForm(() => json(200, PLAN_READY));
    await heading('내부 관리계획 이행 점검하기');
    const back = () => screen.getByRole('link', { name: '내부 관리계획 이행 점검으로 돌아가기' });
    fireEvent.click(
      within(planGroup('사람과 권한')).getByRole('radio', { name: '모두 그렇습니다' }),
    );
    fireEvent.click(back());
    const dialog = within(await screen.findByRole('alertdialog'));
    fireEvent.click(dialog.getByRole('button', { name: '계속 편집' }));
    expect(
      within(planGroup('사람과 권한')).getByRole('radio', { name: '모두 그렇습니다' }),
    ).toHaveProperty('checked', true);

    fireEvent.click(within(planGroup('사람과 권한')).getByRole('button', { name: /답변 삭제$/ }));
    fireEvent.click(back());
    await heading('내부 관리계획 이행 점검');
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('다섯 묶음마다 지금 값과 확인할 것을 보이고, 답은 기본값 없이 라디오 둘이다', async () => {
    mountForm(() => json(200, PLAN_READY));
    await heading('내부 관리계획 이행 점검하기');
    expect(
      [...document.querySelectorAll('[data-kasl-plan-group] > legend')].map(
        (legend) => legend.textContent,
      ),
    ).toEqual(PLAN_GROUP_TITLES);
    for (const radio of [
      ...document.querySelectorAll<HTMLInputElement>('[data-kasl-plan-group] input[type="radio"]'),
    ]) {
      expect(radio.checked).toBe(false);
    }
    expect(document.querySelectorAll('[data-kasl-plan-group] input[type="radio"]')).toHaveLength(
      10,
    );

    const people = within(planGroup('사람과 권한'));
    expect(people.getByText('김보호 (사무국장)', { exact: false })).toBeDefined();
    // 값을 고치는 화면은 답하던 것을 잃지 않게 새 창으로 연다
    const link = people.getByRole('link', { name: '계정 관리 열기 (새 창)' });
    expect(link.getAttribute('href')).toMatch(/\/accounts$/);
    expect(link.getAttribute('target')).toBe('_blank');
    expect(people.getByRole('table', { name: /관리자 계정을 가진 사람/ })).toBeDefined();
    expect(people.getByText('로그인한 적 없음')).toBeDefined();
    // 답과 어긋나 보이는 사실은 글로 알린다
    expect(people.getByText(/지난 1년 안의 개인정보 보호 교육 기록이 없습니다/)).toBeDefined();
    // 계획에 적은 글은 접어 두고, 문장이 "내부 관리계획 6번에 적은 대로"인 것은 바로 보인다
    expect(
      people.getByText('사무국장을 개인정보 보호책임자로 지정합니다.').closest('details')?.open,
    ).toBe(false);
    expect(
      within(planGroup('관리자 화면 접속과 접속기록'))
        .getByText('회사가 지급한 PC로만 접속하고 화면 잠금을 설정합니다.')
        .closest('details'),
    ).toBeNull();
  });

  it('답하지 않은 묶음을 한 번에 모아 알리고 첫 묶음으로 초점을 옮긴다', async () => {
    const backend = mountForm(() => json(200, PLAN_READY));
    await heading('내부 관리계획 이행 점검하기');
    fireEvent.click(
      within(planGroup('사람과 권한')).getByRole('radio', { name: '모두 그렇습니다' }),
    );
    fireEvent.click(screen.getByRole('button', { name: '이행 점검 답변 저장' }));
    const errors = within(document.querySelector('[data-kasl-plan-errors]') as HTMLElement);
    expect(errors.getAllByRole('link')).toHaveLength(4);
    const first = within(planGroup('관리자 화면 접속과 접속기록')).getAllByRole('radio')[0];
    expect(document.activeElement).toBe(first);
    fireEvent.click(errors.getByRole('link', { name: /^서버와 PC의 보안:/ }));
    expect(document.activeElement).toBe(
      within(planGroup('서버와 PC의 보안')).getAllByRole('radio')[0],
    );
    expect(backend.count(PLAN)).toBe(0);
  });

  it('모두 그렇다고 답하면 묶음마다의 답과 확인한 문장의 표시를 보낸다', async () => {
    const backend = mountForm(() => json(200, PLAN_READY));
    await heading('내부 관리계획 이행 점검하기');
    fireEvent.change(screen.getByLabelText('점검일'), { target: { value: '2026-11-20' } });
    answerAllTrue();
    fireEvent.click(screen.getByRole('button', { name: '이행 점검 답변 저장' }));
    await savedAndBack();
    expect(backend.bodyOf(PLAN)).toEqual({
      reviewedOn: '2026-11-20',
      checklistRevision: '2026-9',
      checkedText: 'checked-1',
      groups: ALL_TRUE_GROUPS,
    });
  });

  it('그렇지 않은 것이 있으면 어느 것인지 고르고, 고른 것마다 다른 점·고칠 방법·기한을 적어야 저장한다', async () => {
    const backend = mountForm(() => json(200, PLAN_READY));
    await heading('내부 관리계획 이행 점검하기');
    fireEvent.change(screen.getByLabelText('점검일'), { target: { value: '2026-11-20' } });
    answerAllTrue();
    const files = () => within(planGroup('다운로드한 파일, 백업, 종이 문서'));
    fireEvent.click(files().getByRole('radio', { name: '그렇지 않은 것이 있습니다' }));
    const save = () => {
      fireEvent.click(screen.getByRole('button', { name: '이행 점검 답변 저장' }));
    };
    save();
    const paper = () => files().getByRole('checkbox', { name: '11·13호 서류와 저장매체' });
    expect(files().getByText('그렇지 않은 것을 하나 이상 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(files().getAllByRole('checkbox')[0]);

    fireEvent.click(paper());
    expect(screen.getByText('조치할 것이 있습니다')).toBeDefined();
    const due = () => files().getByLabelText(/언제까지 조치할까요/);
    expect(due().getAttribute('min')).toBe('2026-11-20');
    expect(due().getAttribute('max')).toBe('2027-11-20');
    save();
    const memo = files().getByRole('textbox', { name: /무엇이 다른가요/ });
    expect(document.activeElement).toBe(memo);
    expect(
      within(document.querySelector('[data-kasl-plan-errors]') as HTMLElement).getAllByRole('link'),
    ).toHaveLength(3);
    expect(backend.count(PLAN)).toBe(0);

    fireEvent.change(memo, { target: { value: '서류함에 잠금장치가 없음' } });
    fireEvent.change(files().getByRole('textbox', { name: /어떻게 조치할까요/ }), {
      target: { value: '총무팀이 잠기는 서류함을 산다' },
    });
    fireEvent.change(due(), { target: { value: '2027-11-21' } });
    save();
    expect(due().getAttribute('aria-invalid')).toBe('true');
    fireEvent.change(due(), { target: { value: '2027-03-31' } });
    save();
    await savedAndBack();
    const sent = backend.bodyOf(PLAN) as { groups: { key: string }[] };
    expect(sent.groups.find((item) => item.key === 'files')).toEqual({
      key: 'files',
      answer: 'SOME_NOT',
      checks: [
        {
          key: 'paper',
          notTrue: true,
          memo: '서류함에 잠금장치가 없음',
          action: '총무팀이 잠기는 서류함을 산다',
          actionDueOn: '2027-03-31',
        },
      ],
    });
  });

  it('[답변 삭제]는 묶음의 답과 적은 것을 지우고 다시 답할 칸으로 초점을 옮긴다', async () => {
    mountForm(() => json(200, PLAN_READY));
    await heading('내부 관리계획 이행 점검하기');
    const files = () => within(planGroup('다운로드한 파일, 백업, 종이 문서'));
    fireEvent.click(files().getByRole('radio', { name: '그렇지 않은 것이 있습니다' }));
    fireEvent.click(files().getByRole('checkbox', { name: /서류와 저장매체/ }));
    fireEvent.click(files().getByRole('button', { name: /답변 삭제$/ }));
    expect(files().queryByRole('checkbox')).toBeNull();
    expect(files().queryByRole('button', { name: /답변 삭제$/ })).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(files().getAllByRole('radio')[0]);
    });
    fireEvent.click(files().getByRole('radio', { name: '그렇지 않은 것이 있습니다' }));
    expect(files().getByRole('checkbox', { name: /서류와 저장매체/ })).toHaveProperty(
      'checked',
      false,
    );
  });

  it('[값 다시 불러오기]는 새 값을 보이고 고른 답은 그대로 둔다', async () => {
    let officer = '김보호 (사무국장)';
    mountForm(() =>
      json(200, {
        ...PLAN_READY,
        checklist: {
          ...PLAN_READY.checklist,
          groups: planGroups().map((item) => ({
            ...item,
            values: item.values.map((value) =>
              value.key === 'officer' ? { ...value, text: officer } : value,
            ),
          })),
        },
      }),
    );
    await heading('내부 관리계획 이행 점검하기');
    const people = () => within(planGroup('사람과 권한'));
    fireEvent.click(people().getByRole('radio', { name: '모두 그렇습니다' }));
    officer = '이새로 (사무국장)';
    fireEvent.click(screen.getByRole('button', { name: '값 다시 불러오기' }));
    expect(await people().findByText('이새로 (사무국장)', { exact: false })).toBeDefined();
    expect(await screen.findByText(/에 값을 다시 불러왔습니다/)).toBeDefined();
    expect(people().getByRole('radio', { name: '모두 그렇습니다' })).toHaveProperty(
      'checked',
      true,
    );
  });

  it('답하는 사이에 확인할 문장이 바뀌었으면(409) 이유를 알리고 새 문장을 받되 답은 그대로 둔다', async () => {
    const backend = mountForm(() => json(200, PLAN_READY), {
      [PLAN]: () =>
        json(409, { code: 'conflict', detail: '답하는 사이에 확인할 것의 문장이 바뀌었습니다.' }),
    });
    await heading('내부 관리계획 이행 점검하기');
    answerAllTrue();
    fireEvent.click(screen.getByRole('button', { name: '이행 점검 답변 저장' }));
    await waitFor(() => {
      expect(backend.count(PLAN_FORM)).toBe(2);
    });
    expect(
      (await screen.findAllByText(/답하는 사이에 확인할 것의 문장이 바뀌었습니다/)).length,
    ).toBeGreaterThan(0);
    expect(
      within(planGroup('사람과 권한')).getByRole('radio', { name: '모두 그렇습니다' }),
    ).toHaveProperty('checked', true);
  });

  it('내부 관리계획을 생략했으면 묻지 않고 그래도 해야 하는 일을 안내한다', async () => {
    mountPlan(() =>
      json(200, {
        ...PLAN_READY,
        state: 'OMITTED',
        checklist: null,
        lastReview: null,
        omission: { recordedOn: '2026-11-01', recordedByName: '김관리' },
      }),
    );
    await heading('내부 관리계획 이행 점검');
    expect(
      screen.getByText('내부 관리계획을 생략해 이행 점검은 하지 않습니다', { exact: false }),
    ).toBeDefined();
    expect(screen.getByText(/김관리가 내부 관리계획을 생략한다고 기록했습니다/)).toBeDefined();
    expect(
      screen.getByRole('link', { name: /^접속기록 점검: 달마다/ }).getAttribute('href'),
    ).toMatch(/\/reviews\/access$/);
    expect(screen.queryByRole('link', { name: '이행 점검 시작' })).toBeNull();
    expect(
      screen.getByRole('link', { name: /^개인정보취급자 교육: 정기적으로/ }).getAttribute('href'),
    ).toMatch(/\/reviews\/training$/);
  });

  it('시행 중인 내부 관리계획이 없으면 묻지 않고 만들거나 생략을 기록하라고 안내한다', async () => {
    mountPlan(() => json(200, { ...PLAN_READY, state: 'NO_PLAN', checklist: null }));
    await heading('내부 관리계획 이행 점검');
    expect(screen.getByText('시행 중인 내부 관리계획이 없습니다', { exact: false })).toBeDefined();
    expect(screen.getByRole('link', { name: '내부 관리계획으로' }).getAttribute('href')).toMatch(
      /\/internal-plan-documents$/,
    );
    expect(screen.queryByRole('link', { name: '이행 점검 시작' })).toBeNull();
  });

  it('지난 점검 표의 [자세히]로 상세에 가면 호마다 확인한 문장과 바로 앞 점검과 달라진 것을 글로 보인다', async () => {
    const followUp = {
      state: 'IN_PROGRESS',
      dueOn: '2027-04-30',
      originalDueOn: '2027-03-31',
      doneOn: null,
      overdueDays: null,
      canRecord: true,
      records: [
        {
          id: 1,
          kind: 'DUE_CHANGED',
          recordedAt: '2026-12-01T01:00:00Z',
          recordedByName: '김점검',
          recordedByRole: '최고관리자',
          doneOn: null,
          doneBy: null,
          note: '담당자 휴직',
          evidence: null,
          newDueOn: '2027-04-30',
        },
      ],
    };
    const item = (overrides: Record<string, unknown>) => ({
      basis: '개인정보의 안전성 확보조치 기준 제4조 제1항',
      status: 'INSUFFICIENT',
      memo: '서류함에 잠금장치가 없음',
      action: '서류함을 산다',
      actionDueOn: '2027-03-31',
      previousStatus: 'COMPLIANT',
      followUp,
      checkKey: 'paper',
      checkText: '서류는 잠기는 곳에 보관합니다.',
      ...overrides,
    });
    mountPlan(() => json(200, PLAN_READY), {
      [PLAN_RECENT]: () =>
        json(200, { ...emptyPage, size: 10, totalItems: 1, items: [PLAN_RECORD] }),
      'GET /api/admin/reviews/plan/1': () =>
        json(200, {
          review: PLAN_RECORD,
          previousReviewedOn: '2025-11-20',
          items: [
            item({
              id: 10,
              key: 'access-rights',
              number: 5,
              title: '접근 권한 관리',
              status: 'COMPLIANT',
              memo: '퇴직자 계정을 정지함',
              action: null,
              actionDueOn: null,
              previousStatus: 'INSUFFICIENT',
              followUp: null,
              checkKey: 'rights',
              checkText: '계정을 함께 사용하지 않습니다.',
            }),
            item({ id: 11, key: 'physical', number: 11, title: '물리적 안전조치' }),
            item({ id: 12, key: 'destruction', number: 13, title: '파기' }),
          ],
        }),
    });
    await heading('내부 관리계획 이행 점검');
    const table = screen.getByRole('table', { name: /지난 이행 점검/ });
    expect(within(table).getByText('지키고 있음 17 · 미흡 1 · 해당 없음 0')).toBeDefined();
    expect(within(table).getByRole('columnheader', { name: '조치하기로 한 것' })).toBeDefined();
    expect(within(table).getByText('조치 중 1')).toBeDefined();
    fireEvent.click(within(table).getByRole('link', { name: /이행 점검 자세히$/ }));

    await heading(/이행 점검 기록/);
    expect(
      screen.getByText(
        new RegExp(`점검한 내부 관리계획 버전 ${String(PLAN_RECORD.planVersion)} · `, 'u'),
      ),
    ).toBeDefined();
    const items = screen.getByRole('table', { name: /항목별 결과/ });
    expect(within(items).getByText('계정을 함께 사용하지 않습니다.')).toBeDefined();
    expect(within(items).getByText('지난 점검: 미흡 → 이번: 지키고 있음')).toBeDefined();
    expect(screen.getByText('보호책임자와 담당자 2명이 점검')).toBeDefined();
    // 한 가지로 물은 호 둘은 조치 기록도 하나라 한 번만 보인다
    const history = screen.getByRole('heading', {
      name: '11. 물리적 안전조치 · 13. 파기',
      level: 3,
    });
    const entry = within(history.closest('section') as HTMLElement);
    expect(entry.getByText('기한 변경')).toBeDefined();
    expect(entry.getByText('사유: 담당자 휴직')).toBeDefined();
    expect(screen.getAllByText('사유: 담당자 휴직')).toHaveLength(1);
  });

  describe('지난 점검에서 조치하기로 한 것의 조치', () => {
    const DAY_MS = 24 * 60 * 60 * 1000;
    const day = (offset: number) =>
      new Date(Date.now() + offset * DAY_MS + 9 * 60 * 60 * 1000).toISOString().slice(0, 10);
    const ACTIONS = 'POST /api/admin/reviews/plan/items/33/actions';
    const followUpForm = (followUp: Partial<PlanFollowUp>): PlanReviewForm => {
      const last: PlanCheckLast = {
        itemId: 33,
        key: 'paper',
        title: '서류와 저장매체',
        numbers: [11, 13],
        reviewedOn: day(-30),
        memo: '서류함 잠금장치 없음',
        action: '잠금장치 설치',
        actionDueOn: day(-2),
        followUp: {
          state: 'OVERDUE',
          dueOn: day(-2),
          originalDueOn: day(-2),
          doneOn: null,
          overdueDays: 2,
          canRecord: true,
          records: [],
          ...followUp,
        },
      };
      return {
        ...PLAN_READY,
        checklist: {
          ...(PLAN_READY.checklist as NonNullable<PlanReviewForm['checklist']>),
          groups: planGroups((key) => (key === 'paper' ? last : null)),
        },
        followUps: [last],
        lastReview: { id: 3, reviewedOn: day(-30), checklistRevision: '2026-9' },
      };
    };
    const mount = (form: PlanReviewForm) =>
      mountPlan(() => json(200, form), { [ACTIONS]: () => json(201, {}) });
    const section = async () =>
      within(
        (
          await screen.findByRole('heading', { name: '지난 이행 점검에서 조치하기로 한 것' })
        ).closest('section') as HTMLElement,
      );

    it('기한이 지난 것을 상태 글과 함께 보이고, [조치 완료 기록]은 한 일을 받아야 보내며 저장 뒤 구역 제목으로 초점을 옮긴다', async () => {
      const backend = mount(followUpForm({}));
      const area = await section();
      expect(area.getByText(/기한 지남\(기한 .+, 2일 지남\)/)).toBeDefined();
      fireEvent.click(
        area.getByRole('button', { name: '11·13호 서류와 저장매체: 조치 완료 기록' }),
      );
      const dialog = within(await screen.findByRole('dialog', { name: '조치 완료 기록' }));
      expect(dialog.getByText('서류함 잠금장치 없음')).toBeDefined();
      expect(document.activeElement).toBe(dialog.getByLabelText(/완료일/));
      fireEvent.click(dialog.getByRole('button', { name: '조치 완료 기록' }));
      expect(dialog.getByRole('textbox', { name: /한 일/ }).getAttribute('aria-invalid')).toBe(
        'true',
      );
      expect(backend.count(ACTIONS)).toBe(0);

      fireEvent.change(dialog.getByRole('textbox', { name: /한 일/ }), {
        target: { value: '잠금장치 설치' },
      });
      fireEvent.change(dialog.getByRole('textbox', { name: /증빙이 있는 곳/ }), {
        target: { value: '총무팀 문서함' },
      });
      fireEvent.click(dialog.getByRole('button', { name: '조치 완료 기록' }));
      expect(
        await actionFinished('11·13호 서류와 저장매체의 조치 완료를 기록했습니다.'),
      ).toBeDefined();
      expect(backend.bodyOf(ACTIONS)).toEqual({
        kind: 'DONE',
        note: '잠금장치 설치',
        doneOn: day(0),
        evidence: '총무팀 문서함',
      });
      await waitFor(() => {
        expect(document.activeElement?.id).toBe('kasl-plan-follow-up');
      });
    });

    it('조치 기한 변경의 사유를 입력하다 닫으면 묻는다', async () => {
      mount(followUpForm({}));
      const area = await section();
      await expectCloseGuarded({
        name: '조치 기한 변경',
        open: () => {
          fireEvent.click(area.getByRole('button', { name: '11·13호 서류와 저장매체: 기한 변경' }));
        },
        field: (dialog) => dialog.getByRole('textbox', { name: /사유/ }),
        value: '업체 일정',
      });
    });

    it('[기한 변경]은 새 기한과 사유를 보내고, 지금 기한과 같은 날짜는 막는다', async () => {
      const backend = mount(followUpForm({}));
      const area = await section();
      fireEvent.click(area.getByRole('button', { name: '11·13호 서류와 저장매체: 기한 변경' }));
      const dialog = within(await screen.findByRole('dialog', { name: '조치 기한 변경' }));
      const due = dialog.getByLabelText(/새 기한/);
      fireEvent.change(due, { target: { value: day(-2) } });
      fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
        target: { value: '업체 일정' },
      });
      fireEvent.click(dialog.getByRole('button', { name: '기한 변경 기록' }));
      expect(due.getAttribute('aria-invalid')).toBe('true');
      expect(backend.count(ACTIONS)).toBe(0);

      fireEvent.change(due, { target: { value: day(30) } });
      fireEvent.click(dialog.getByRole('button', { name: '기한 변경 기록' }));
      expect(
        await actionFinished('11·13호 서류와 저장매체의 조치 기한을 변경했습니다.'),
      ).toBeDefined();
      expect(backend.bodyOf(ACTIONS)).toEqual({
        kind: 'DUE_CHANGED',
        note: '업체 일정',
        newDueOn: day(30),
      });
    });

    it('조치 완료면 [완료 취소]만 두고, 다음 점검에서 다시 판단한 것은 버튼 없이 상태만 보인다', async () => {
      mount(followUpForm({ state: 'DONE', doneOn: day(-1), overdueDays: null }));
      let area = await section();
      expect(area.getByText(/조치 완료\(/)).toBeDefined();
      expect(area.queryByRole('button', { name: /조치 완료 기록/ })).toBeNull();
      fireEvent.click(area.getByRole('button', { name: '11·13호 서류와 저장매체: 완료 취소' }));
      const dialog = within(await screen.findByRole('dialog', { name: '조치 완료 취소' }));
      expect(document.activeElement).toBe(dialog.getByRole('textbox', { name: /사유/ }));
      // 실행 버튼이 "완료 취소"라 그만두는 버튼은 "닫기"다
      expect(dialog.queryByRole('button', { name: '취소' })).toBeNull();
      fireEvent.click(dialog.getByText('닫기', { selector: 'button' }));
      cleanup();
      unmountAll();

      mount(followUpForm({ state: 'CARRIED', overdueDays: null, canRecord: false }));
      area = await section();
      expect(area.getByText('다음 점검에서 다시 판단함')).toBeDefined();
      expect(area.queryAllByRole('button')).toHaveLength(0);
    });

    it('고치기로 하고 조치 완료를 기록하지 않은 것을 그렇다고 답하면 어떻게 고쳤는지를 필수로 받는다', async () => {
      const backend = mountForm(() => json(200, followUpForm({})));
      await heading('내부 관리계획 이행 점검하기');
      const files = () => within(planGroup('다운로드한 파일, 백업, 종이 문서'));
      expect(files().getByText(/에서 조치하기로 한 것: 잠금장치 설치/)).toBeDefined();
      answerAllTrue();
      const memo = () => files().getByRole('textbox', { name: /어떻게 조치했나요/ });
      fireEvent.click(screen.getByRole('button', { name: '이행 점검 답변 저장' }));
      expect(document.activeElement).toBe(memo());
      expect(memo().getAttribute('aria-invalid')).toBe('true');
      expect(backend.count(PLAN)).toBe(0);

      fireEvent.change(memo(), { target: { value: '잠금장치 설치함' } });
      fireEvent.click(screen.getByRole('button', { name: '이행 점검 답변 저장' }));
      await savedAndBack();
      const sent = backend.bodyOf(PLAN) as { groups: { key: string }[] };
      expect(sent.groups.find((item) => item.key === 'files')).toEqual({
        key: 'files',
        answer: 'ALL_TRUE',
        checks: [{ key: 'paper', notTrue: false, memo: '잠금장치 설치함' }],
      });
    });
  });

  it('점검 항목(폼)을 받기 전에는 저장 버튼 없이 불러오는 중이고, 못 받으면 오류와 다시 시도를 보인다', async () => {
    let fail = true;
    const backend = mountForm(() => (fail ? json(404, {}) : json(200, PLAN_READY)));
    await heading('내부 관리계획 이행 점검하기');
    expect(screen.queryByRole('button', { name: '이행 점검 답변 저장' })).toBeNull();

    const alert = await screen.findByText(/점검 항목을 불러오지 못해/);
    expect(alert.closest('[role="alert"]')).not.toBeNull();
    expect(screen.queryByRole('button', { name: '이행 점검 답변 저장' })).toBeNull();
    expect(backend.count(PLAN)).toBe(0);

    fail = false;
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(await screen.findByRole('button', { name: '이행 점검 답변 저장' })).toBeDefined();
  });

  it('지난 점검 기록이 늦게 와도 화면을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const recent = heldRoute(() =>
      json(200, { ...emptyPage, size: 10, totalItems: 1, items: [PLAN_RECORD] }),
    );
    const backend = mountPlan(() => json(200, PLAN_READY), { [PLAN_RECENT]: recent.route });
    await waitFor(() => {
      expect(backend.count(PLAN_RECENT)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('link', { name: '이행 점검 시작', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('link', { name: '이행 점검 시작' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      recent.release();
      await Promise.resolve();
    });
    await heading('내부 관리계획 이행 점검');
    expect(screen.getByRole('table', { name: /지난 이행 점검/ })).toBeDefined();
    expect(screen.getByRole('link', { name: '이행 점검 시작' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });
});

describe('개인정보 이용·제공 내역 통지', () => {
  const YEAR = Number(isoDate(Date.now()).slice(0, 4));
  const form = (overrides: Partial<UsageNoticeForm> = {}): UsageNoticeForm => ({
    year: YEAR,
    currentTarget: 'TARGET',
    lastTarget: 'TARGET',
    answers: [
      {
        id: 1,
        recordedAt: '2026-01-05T01:00:00Z',
        forYear: YEAR,
        target: 'TARGET',
        countedTotal: 61558,
        recordedByName: '김관리',
        recordedByRole: '최고관리자',
      },
    ],
    counts: [
      { type: 'member', label: '회원', unit: 'PEOPLE', count: 61240 },
      { type: 'form-submission', label: '문의·신청 제출', unit: 'RECORDS', count: 318 },
    ],
    countedTotal: 61558,
    channels: [{ key: 'member-mail', label: '회원에게 이메일', path: 'member-mail' }],
    internalPlanOmitted: false,
    ...overrides,
  });
  const mountNotice = (data: UsageNoticeForm, extra: Parameters<typeof createBackend>[0] = {}) => {
    const backend = createBackend({
      [ME]: () =>
        json(
          200,
          reviewer({
            superAdminFeatures: [{ key: 'usage-notices', label: '개인정보 이용·제공 내역 통지' }],
          }),
        ),
      [USAGE_NOTICE_FORM]: () => json(200, data),
      [USAGE_NOTICE_RECENT]: () => json(200, { ...emptyPage, size: 10 }),
      [USAGE_NOTICE]: () => json(201, { id: 1 }),
      [USAGE_NOTICE_TARGET]: () => json(201, { id: 2 }),
      ...extra,
    });
    mountApp(backend.client, '/privacy/usage-notices');
    return backend;
  };

  it('올해 알릴 의무가 있는지 기본값 없이 묻고, 이 사이트가 개인정보를 보관하는 사람의 수를 함께 보인다', async () => {
    const backend = mountNotice(form({ currentTarget: null, lastTarget: null, answers: [] }));
    await heading('개인정보 이용·제공 내역 통지');
    const counts = screen.getByRole('table', { name: /이 사이트가 개인정보를 보관하는/ });
    expect(within(counts).getByText('61,240명')).toBeDefined();
    expect(within(counts).getByText('318건')).toBeDefined();
    expect(within(counts).getByText(/61,558명/)).toBeDefined();
    const question = screen.getByRole('radiogroup', {
      name: new RegExp(`${String(YEAR - 1)}년`),
    });
    for (const radio of within(question).getAllByRole('radio')) {
      expect(radio).toHaveProperty('checked', false);
    }
    const save = screen.getByRole('button', { name: new RegExp(`${String(YEAR)}년.*저장`) });
    fireEvent.click(save);
    expect(document.activeElement).toBe(within(question).getAllByRole('radio')[0]);
    expect(backend.count(USAGE_NOTICE_TARGET)).toBe(0);
    fireEvent.click(within(question).getAllByRole('radio')[0] as HTMLElement);
    fireEvent.click(save);
    await waitFor(() => {
      expect(backend.bodyOf(USAGE_NOTICE_TARGET)).toEqual({ forYear: YEAR, target: 'NOT_TARGET' });
    });
  });

  it('직접 한 통지를 기록하다 닫으면 묻는다', async () => {
    mountNotice(form());
    await heading('개인정보 이용·제공 내역 통지');
    await expectCloseGuarded({
      name: '직접 한 통지 기록 추가',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '통지 기록 추가' }));
      },
      field: (dialog) => dialog.getByRole('textbox', { name: /내용 요약/ }),
      value: '행사 신청자에게 문자로 안내',
    });
  });

  it('의무가 있다고 답했으면 회원 이메일 경로를 보이고, [통지 기록 추가]의 대화상자로 직접 한 통지를 기록한다', async () => {
    const backend = mountNotice(form());
    await heading('개인정보 이용·제공 내역 통지');
    const section = within(screen.getByRole('region', { name: '정보주체에게 알리기' }));
    expect(section.getByText(/연락처를 받지 않은 정보주체/)).toBeDefined();
    // 통지할 것·방법 안내는 접혀 있다
    expect(document.querySelector<HTMLDetailsElement>('[data-kasl-usage-notice-guide]')?.open).toBe(
      false,
    );
    expect(
      section.getByRole('link', { name: '회원에게 이메일로 통지 보내기' }).getAttribute('href'),
    ).toMatch(/\/privacy\/usage-notices\/member-mail$/);

    expect(screen.queryByRole('textbox', { name: /알린 사람 수/ })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '통지 기록 추가' }));
    const dialog = within(await screen.findByRole('dialog', { name: '직접 한 통지 기록 추가' }));
    expect(document.activeElement).toBe(dialog.getByLabelText(/통지한 날/));
    fireEvent.click(dialog.getByRole('button', { name: '이용·제공 내역 통지 기록 저장' }));
    const methods = dialog.getByRole('radiogroup', { name: /통지 방법/ });
    expect(document.activeElement).toBe(within(methods).getAllByRole('radio')[0]);
    // 지금 보이는 필수 칸을 한 번에 모두 알린다
    for (const name of [/알린 사람 수/, /내용 요약/]) {
      expect(dialog.getByRole('textbox', { name }).getAttribute('aria-invalid')).toBe('true');
    }
    expect(backend.count(USAGE_NOTICE)).toBe(0);

    fireEvent.change(dialog.getByLabelText(/통지한 날/), { target: { value: '2026-11-20' } });
    fireEvent.click(within(methods).getByRole('radio', { name: '문자' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /알린 사람 수/ }), {
      target: { value: '120' },
    });
    fireEvent.change(dialog.getByRole('textbox', { name: /내용 요약/ }), {
      target: { value: '행사 신청자에게 문자로 이용 내역 확인 방법 안내' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '이용·제공 내역 통지 기록 저장' }));

    expect(await actionDone('개인정보 이용·제공 내역 통지 기록을 저장했습니다.')).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '지난 통지 기록' }));
    });
    expect(backend.bodyOf(USAGE_NOTICE)).toEqual({
      noticedOn: '2026-11-20',
      method: 'SMS',
      recipientCount: 120,
      summary: '행사 신청자에게 문자로 이용 내역 확인 방법 안내',
    });
  });

  it('사이트가 이메일로 보낸 통지는 전송 중·전송됨·전송 실패의 수를 함께 보이고, 직접 적은 통지는 사람 수만 보인다', async () => {
    const record = {
      id: 1,
      recordedAt: '2026-12-10T00:00:00Z',
      noticedOn: '2026-12-10',
      method: 'EMAIL',
      channel: 'member-mail',
      recipientCount: 1200,
      mail: { pending: 1000, sent: 198, failed: 2 },
      summary: '회원 이메일로 1200명에게 보냄',
      recordedById: 1,
      recordedByName: '김관리',
      recordedByRole: '최고관리자',
    };
    const items = [record, { ...record, id: 2, channel: null, recipientCount: 120, mail: null }];
    mountNotice(form(), {
      [USAGE_NOTICE_RECENT]: () => json(200, { ...emptyPage, size: 10, totalItems: 2, items }),
    });
    expect(
      await screen.findByText(
        '1,200명 · 이메일 전송 중 1,000통 · 이메일 전송됨 198통 · 이메일 전송 실패 2통',
      ),
    ).toBeDefined();
    expect(screen.getByText('120명')).toBeDefined();
    expect(screen.getByRole('columnheader', { name: '통지 대상 수' })).toBeDefined();
  });

  it('통지 이메일이 전송 중이면 결과를 새로 고칠 수 있고, 가장 최근 통지의 전송 실패만 알린다', async () => {
    const record = (id: number, mail: { pending: number; sent: number; failed: number }) => ({
      id,
      recordedAt: '2026-12-10T00:00:00Z',
      noticedOn: '2026-12-10',
      method: 'EMAIL',
      channel: 'member-mail',
      recipientCount: 10,
      mail,
      summary: '회원 이메일로 10명에게 보냄',
      recordedById: 1,
      recordedByName: '김관리',
      recordedByRole: '최고관리자',
    });
    const old = record(1, { pending: 0, sent: 3, failed: 7 });
    let latest = record(2, { pending: 4, sent: 6, failed: 0 });
    mountNotice(form(), {
      [USAGE_NOTICE_RECENT]: () =>
        json(200, { ...emptyPage, size: 10, totalItems: 2, items: [latest, old] }),
    });
    expect(await screen.findByText(/아직 전송 중인 것이 4통 있습니다/)).toBeDefined();
    expect(screen.queryByText(/끝내 전송하지 못했습니다/)).toBeNull();

    // 결과가 그대로여도 새로 고쳤다고 알리고 초점은 버튼에 남는다
    const refresh = screen.getByRole('button', { name: '전송 결과 새로 고침' });
    refresh.focus();
    fireEvent.click(refresh);
    expect(
      (
        await screen.findByText(/에 전송 결과를 확인했습니다\. .*4통이 아직 전송 중입니다/)
      ).getAttribute('role'),
    ).toBe('status');
    expect(document.activeElement).toBe(refresh);

    latest = record(2, { pending: 0, sent: 8, failed: 2 });
    fireEvent.click(screen.getByRole('button', { name: '전송 결과 새로 고침' }));
    // 버튼이 사라지면 초점이 결과 글로 온다
    await waitFor(() => {
      expect(document.activeElement?.textContent).toMatch(
        /전송이 끝났지만 정보주체에게 전송하지 못한 이메일이 2통 있습니다/,
      );
    });
    expect(
      (await screen.findByText(/2통을 정보주체에게 끝내 전송하지 못했습니다/)).textContent,
    ).toMatch(/이미 전송된 사람에게도 한 번 더 전송됩니다/);
    expect(screen.queryByRole('button', { name: '전송 결과 새로 고침' })).toBeNull();
  });

  it('의무가 있다고 답하지 않았으면 알리기 구역을 접어 두고 보내기 경로를 보이지 않는다', async () => {
    mountNotice(form({ currentTarget: null, lastTarget: 'NOT_TARGET', answers: [] }));
    await heading('개인정보 이용·제공 내역 통지');
    const section = document.querySelector('[data-kasl-usage-notice]') as HTMLElement;
    expect(section.querySelector('details')?.open).toBe(false);
    expect(within(section).queryByRole('link', { name: /통지 보내기/, hidden: true })).toBeNull();
  });
});

describe('개인정보취급자 교육', () => {
  const person = (overrides: Partial<PrivacyTrainingPerson> = {}): PrivacyTrainingPerson => ({
    accountId: 1,
    displayName: '김점검',
    username: 'kim.review',
    roleName: '최고관리자',
    handlesPersonalData: true,
    lastTrainedOn: '2026-10-20',
    dueOn: '2027-10-20',
    state: 'DONE',
    ...overrides,
  });
  const overview = (overrides: Partial<PrivacyTrainingOverview> = {}): PrivacyTrainingOverview => ({
    schedule: { interval: 'YEARLY', firstTraining: 'BEFORE_ACCESS', methods: ['ONLINE'] },
    duty: 'REQUIRED',
    people: [
      person({
        accountId: 2,
        displayName: '이새봄',
        username: 'lee.new',
        roleName: '행사 담당',
        lastTrainedOn: null,
        dueOn: null,
        state: 'FIRST_NEEDED',
      }),
      person(),
      person({
        accountId: 3,
        displayName: '박글쓴',
        username: 'park.writer',
        roleName: '콘텐츠 담당자',
        handlesPersonalData: false,
        lastTrainedOn: null,
        dueOn: null,
        state: null,
      }),
    ],
    ...overrides,
  });
  const open = async (routes: Parameters<typeof createBackend>[0] = {}, path: '' | '/new' = '') => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [TRAINING_OVERVIEW]: () => json(200, overview()),
      [TRAINING_RECENT]: () => json(200, { ...emptyPage, size: 10 }),
      [TRAINING]: () => json(201, { id: 1 }),
      ...routes,
    });
    mountApp(backend.client, `/reviews/training${path}`);
    await heading(path === '' ? '개인정보취급자 교육' : '교육 기록 추가');
    return backend;
  };

  it('의무인지, 할 일의 순서, 관리자마다 상태와 기한을 글자로 보이고 교육 대상이 아닌 관리자는 표에서 뺀다', async () => {
    await open();
    expect(screen.getByText('법이 정한 의무입니다')).toBeDefined();
    const how = within(screen.getByRole('region', { name: '진행 순서' }));
    expect(how.getAllByRole('listitem')).toHaveLength(3);
    expect(how.getByRole('link', { name: /개인정보배움터/ }).getAttribute('href')).toBe(
      'https://edu.privacy.go.kr',
    );
    const table = within(screen.getByRole('table', { name: '관리자별 교육 현황' }));
    const untrained = within(table.getByRole('row', { name: /이새봄/ }));
    expect(untrained.getByText('첫 교육 필요')).toBeDefined();
    expect(untrained.getByText('개인정보를 다루기 전')).toBeDefined();
    expect(untrained.getByText('기록 없음')).toBeDefined();
    const trained = within(table.getByRole('row', { name: /김점검/ }));
    expect(trained.getByText('교육받음')).toBeDefined();
    expect(trained.getByText(/2027\. 10\. 20\./)).toBeDefined();
    expect(table.queryByRole('row', { name: /박글쓴/ })).toBeNull();
    expect(screen.getByText(/개인정보를 다루는 권한이 없는 관리자 1명은/)).toBeDefined();
  });

  it('교육 기록이 파기되었을 수 있는 관리자에게는 첫 교육이라고 하지 않고 보관 중인 기록이 없다고 알린다', async () => {
    await open({
      [TRAINING_OVERVIEW]: () =>
        json(
          200,
          overview({ people: [person({ lastTrainedOn: null, dueOn: null, state: 'NO_RECORD' })] }),
        ),
    });
    const table = within(screen.getByRole('table', { name: '관리자별 교육 현황' }));
    const row = within(table.getByRole('row', { name: /김점검/ }));
    expect(row.getByText('보관 중인 교육 기록 없음')).toBeDefined();
    expect(row.getByText('바로 교육 필요')).toBeDefined();
    expect(row.queryByText(/첫 교육|개인정보를 다루기 전/)).toBeNull();
  });

  it.each([
    ['DEPENDS', '직원이나 함께 운영하는 사람이 있으면 법이 정한 의무입니다'],
    ['RECOMMENDED', '대표자 혼자 운영하면 의무는 아니지만 권장합니다'],
  ] as const)('%s이면 의무라고 잘라 말하지 않는다', async (duty, title) => {
    await open({ [TRAINING_OVERVIEW]: () => json(200, overview({ duty })) });
    expect(screen.getByText(title)).toBeDefined();
    expect(screen.queryByText('법이 정한 의무입니다')).toBeNull();
  });

  it('현황 화면에는 등록 폼이 없고 [교육 기록 추가]가 그 화면으로 가며, 등록 화면은 교육받아야 하는 관리자를 먼저 알린다', async () => {
    await open();
    expect(screen.queryByRole('button', { name: '교육 기록 저장' })).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: '교육 기록 추가' }));
    await heading('교육 기록 추가');
    expect(screen.getByText('교육을 받아야 하는 관리자가 1명 있습니다')).toBeDefined();
    expect(screen.getByText(/^이새봄 \(lee\.new\)\. 아직 교육을 받지 않았으면/)).toBeDefined();
    expect(screen.getByRole('link', { name: '취소' }).getAttribute('href')).toMatch(
      /\/reviews\/training$/,
    );
  });

  it('교육받은 사람과 내용이 비면 저장하지 않고 첫 오류 칸으로 가며, 채우면 날짜·계정·대상·내용을 보낸다', async () => {
    const backend = await open({}, '/new');
    const form = within(screen.getByRole('main'));
    const save = form.getByRole('button', { name: '교육 기록 저장' });
    const other = form.getByRole('textbox', { name: /관리자 계정이 없는 대상/ });
    const summary = form.getByRole('textbox', { name: /교육 내용/ });

    fireEvent.click(save);
    expect(form.getByText(/^교육받은 관리자를 선택하거나/)).toBeDefined();
    expect(document.activeElement).toBe(form.getByRole('checkbox', { name: /이새봄/ }));
    expect(summary.getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(TRAINING)).toBe(0);

    // 계정이 없는 대상만 입력해도 풀리는 오류다
    fireEvent.change(other, { target: { value: '행사 접수 자원봉사자 3명' } });
    expect(form.queryByText(/^교육받은 관리자를 선택하거나/)).toBeNull();

    fireEvent.click(form.getByRole('checkbox', { name: /이새봄/ }));
    // 개인정보를 다루지 않는 관리자도 함께 교육받을 수 있다
    fireEvent.click(form.getByRole('checkbox', { name: /박글쓴/ }));
    fireEvent.change(form.getByLabelText(/교육한 날짜/), { target: { value: '2026-11-20' } });
    fireEvent.change(summary, { target: { value: '개인정보취급자 과정, 온라인 강의' } });
    fireEvent.click(save);

    // 저장하면 현황이 있는 화면으로 돌아가 결과를 알린다
    await heading('개인정보취급자 교육');
    expect(screen.getAllByText('교육 기록을 저장했습니다.').length).toBeGreaterThan(0);
    expect(backend.bodyOf(TRAINING)).toEqual({
      trainedOn: '2026-11-20',
      accountIds: [2, 3],
      otherAudience: '행사 접수 자원봉사자 3명',
      summary: '개인정보취급자 과정, 온라인 강의',
    });
    // 관리자별 현황을 다시 불러온다
    expect(backend.count(TRAINING_OVERVIEW)).toBeGreaterThan(1);
  });

  it('오늘보다 뒤의 날짜는 저장하지 않는다', async () => {
    const backend = await open({}, '/new');
    const form = within(screen.getByRole('main'));
    const date = form.getByLabelText(/교육한 날짜/);
    fireEvent.change(date, { target: { value: '2999-01-01' } });
    fireEvent.click(form.getByRole('button', { name: '교육 기록 저장' }));
    expect(document.activeElement).toBe(date);
    expect(form.getByText(/교육한 날짜는 오늘이거나 그 앞이어야 합니다/)).toBeDefined();
    expect(backend.count(TRAINING)).toBe(0);
  });

  it('[교육 대상 관리자 모두 선택]은 개인정보를 다루는 관리자만 선택한다', async () => {
    await open({}, '/new');
    const form = within(screen.getByRole('main'));
    fireEvent.click(form.getByRole('button', { name: '교육 대상 관리자 모두 선택' }));
    const checked = (name: RegExp) =>
      form.getByRole<HTMLInputElement>('checkbox', { name }).checked;
    expect([checked(/이새봄/), checked(/김점검/), checked(/박글쓴/)]).toEqual([true, true, false]);
  });

  it('교육 일정은 지금 값이 선택되어 있고, 방법을 모두 해제하면 저장하지 않으며, 바꾼 값을 보낸다', async () => {
    const backend = await open({
      [TRAINING_SCHEDULE]: () =>
        json(200, {
          interval: 'HALF_YEARLY',
          firstTraining: 'WITHIN_7_DAYS',
          methods: ['HANDOUT'],
        }),
    });
    const section = within(screen.getByRole('region', { name: '교육 일정' }));
    // 정한 값을 보이고, 버튼을 눌러야 대화상자가 열린다
    expect(section.getByText('1년마다(기본)')).toBeDefined();
    expect(section.queryByRole('radio')).toBeNull();
    fireEvent.click(section.getByRole('button', { name: '교육 일정 변경' }));
    const form = within(screen.getByRole('dialog', { name: '교육 일정 변경' }));
    const radio = (name: RegExp) => form.getByRole<HTMLInputElement>('radio', { name });
    const box = (name: RegExp) => form.getByRole<HTMLInputElement>('checkbox', { name });
    expect(radio(/^1년마다/).checked).toBe(true);
    expect(document.activeElement).toBe(radio(/^1년마다/));
    expect(radio(/^개인정보를 다루기 전/).checked).toBe(true);
    expect(box(/온라인 강의/).checked).toBe(true);

    fireEvent.click(box(/온라인 강의/));
    fireEvent.click(form.getByRole('button', { name: '교육 일정 저장' }));
    expect(form.getByText('교육 방법을 하나 이상 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(box(/온라인 강의/));
    expect(backend.count(TRAINING_SCHEDULE)).toBe(0);

    fireEvent.click(radio(/^6개월마다/));
    fireEvent.click(radio(/7일 안/));
    fireEvent.click(box(/자료 회람/));
    fireEvent.click(form.getByRole('button', { name: '교육 일정 저장' }));
    expect(await actionDone('교육 일정을 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(TRAINING_SCHEDULE)).toEqual({
      interval: 'HALF_YEARLY',
      firstTraining: 'WITHIN_7_DAYS',
      methods: ['HANDOUT'],
    });
  });
});

describe('운영 담당자 정기 작업', () => {
  it('최고관리자 대시보드에 마지막 실시일과 다음 기한, 밀린 것의 문제를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [ALERTS]: () => json(200, []),
      [BLOCKED]: () => json(200, []),
      [SLOTS]: () => json(200, []),
      [UNASSIGNED]: () => json(200, []),
      [OPERATOR_TASKS]: () =>
        json(200, [
          {
            job: 'server-access-review',
            label: '서버 접속기록 점검(매월)',
            lastDoneAt: '2026-10-05T01:00:00Z',
            result: 'OK',
            message: '9월분 확인, 이상 없음',
            dueBy: '2026-11-30T15:00:00Z',
            problem: 'OVERDUE',
            problemLabel: '다음 기한이 지남',
          },
          {
            job: 'restore-drill',
            label: '복원 연습(매년)',
            lastDoneAt: null,
            result: null,
            message: null,
            dueBy: '2027-03-01T00:00:00Z',
            problem: null,
            problemLabel: null,
          },
        ]),
    });
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '운영 담당자 정기 작업' }));
    const review = within(section.getByRole('row', { name: /서버 접속기록 점검/ }));
    expect(review.getByText('이상 없음')).toBeDefined();
    expect(review.getByText(/2026\. 11\. 30\./)).toBeDefined();
    expect(review.getByText('다음 기한이 지남')).toBeDefined();
    expect(review.queryByText(/첫 기한/)).toBeNull();
    const drill = within(section.getByRole('row', { name: /복원 연습/ }));
    expect(drill.getAllByText('기록 없음')).toHaveLength(2);
    // 기록이 없으면 다음 기한이 첫 기한임을 밝힌다
    expect(drill.getByText(/2027\. 3\. 1\.\(첫 기한\)/)).toBeDefined();
    expect(section.getByText(/기록이 없음을 처음 확인한 날부터 한 주기 뒤/)).toBeDefined();
    // 표 제목은 바로 위의 h2와 같아 화면에서는 숨긴다(화면낭독기는 읽는다)
    expect(section.getByRole('table', { name: '운영 담당자 정기 작업' })).toBeDefined();
    expect(section.getByText('운영 담당자 정기 작업', { selector: 'caption' }).className).toBe(
      'sr-only',
    );
  });

  it('목록이 비면(결과 파일 폴더가 없는 구성) 구역을 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [ALERTS]: () => json(200, []),
      [BLOCKED]: () => json(200, []),
      [SLOTS]: () => json(200, []),
      [UNASSIGNED]: () => json(200, []),
      [OPERATOR_TASKS]: () => json(200, []),
    });
    mountApp(backend.client, '/');
    await heading('대시보드');
    await waitFor(() => {
      expect(backend.count(OPERATOR_TASKS)).toBe(1);
    });

    expect(screen.queryByRole('region', { name: '운영 담당자 정기 작업' })).toBeNull();
  });
});

describe('점검 기록 내보내기', () => {
  it('사유를 받은 뒤 고른 기간·종류와 사유를 쿼리로 보내 파일을 받아 저장으로 넘긴다', async () => {
    const createObjectURL = vi.fn(() => 'blob:sample');
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() }));
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);
    const exportKey =
      'GET /api/admin/reviews/export?from=2026-01-01&to=2026-06-30&kinds=ACCESS_REVIEW&kinds=PLAN_REVIEW&reason=%EC%9B%94%EA%B0%84+%EB%B3%B4%EA%B3%A0';
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [exportKey]: refusedFirst(
        () =>
          new Response('zip', {
            status: 200,
            headers: {
              'Content-Type': 'application/zip',
              'Content-Disposition':
                'attachment; filename="review-records-2026-01-01_2026-06-30.zip"',
            },
          }),
      ),
    });
    mountApp(backend.client, '/reviews/records');
    await heading('점검 기록 내보내기');

    fireEvent.change(screen.getByLabelText(/시작 날짜/), { target: { value: '2026-01-01' } });
    fireEvent.change(screen.getByLabelText(/끝 날짜/), { target: { value: '2026-06-30' } });
    for (const name of [
      '정기 권한 점검',
      '개인정보취급자 교육 기록',
      '개인정보 이용·제공 내역 통지 기록',
      '손해배상책임 보장·정보보호 최고책임자 이행 기록',
      '장기 미사용 계정의 유지 사유',
      '악성프로그램 검사 요약',
      '파기 기록',
      '감사 기록의 확인 결과',
    ]) {
      fireEvent.click(screen.getByRole('checkbox', { name }));
    }
    fireEvent.click(screen.getByRole('button', { name: '다운로드' }));
    expect(backend.count(exportKey)).toBe(0);
    const dialog = within(screen.getByRole('dialog', { name: '다운로드' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '월간 보고' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '다운로드' }));
    await retryInDialog('다운로드');

    expect(
      (await notice()).getByText(
        'review-records-2026-01-01_2026-06-30.zip 파일을 다운로드했습니다.',
      ),
    ).toBeDefined();
    expect(backend.count(exportKey)).toBe(2);
    expect(createObjectURL).toHaveBeenCalledTimes(1);
    expect(click).toHaveBeenCalledTimes(1);
  });

  it('종류를 하나도 고르지 않으면 사유를 묻지 않고 알린다', async () => {
    const backend = createBackend({ [ME]: () => json(200, reviewer()) });
    mountApp(backend.client, '/reviews/records');
    await heading('점검 기록 내보내기');

    for (const box of screen.getAllByRole('checkbox')) fireEvent.click(box);
    fireEvent.click(screen.getByRole('button', { name: '다운로드' }));

    expect(screen.getByText('다운로드할 기록을 하나 이상 선택해 주세요.')).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('"하나 이상 선택" 오류는 묶음의 마지막 항목 뒤에 놓이고, 첫 항목이 그 오류를 가리킨다', async () => {
    const backend = createBackend({ [ME]: () => json(200, reviewer()) });
    mountApp(backend.client, '/reviews/records');
    await heading('점검 기록 내보내기');

    const boxes = screen.getAllByRole('checkbox');
    for (const box of boxes) fireEvent.click(box);
    fireEvent.click(screen.getByRole('button', { name: '다운로드' }));

    const error = screen.getByText('다운로드할 기록을 하나 이상 선택해 주세요.');
    const fieldset = error.closest('fieldset') as HTMLElement;
    expect(fieldset.lastElementChild).toBe(error.closest('p'));
    const first = boxes[0] as HTMLElement;
    expect(first.getAttribute('aria-invalid')).toBe('true');
    expect(first.getAttribute('aria-describedby')).toContain(error.closest('p')?.id);

    // 날짜도 비어 있으면 셋을 한 번에 알리고 초점은 첫 칸으로 간다
    const from = screen.getByLabelText(/시작 날짜/);
    const to = screen.getByLabelText(/끝 날짜/);
    fireEvent.change(from, { target: { value: '' } });
    fireEvent.change(to, { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: '다운로드' }));
    expect(from.getAttribute('aria-invalid')).toBe('true');
    expect(to.getAttribute('aria-invalid')).toBe('true');
    expect(screen.getByText('다운로드할 기록을 하나 이상 선택해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(from);
    });
  });
});

describe('정기 점검 첫 화면', () => {
  it('점검마다 마지막 점검일과 지금 할 일(건수·가장 이른 기한)을 글자로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [ALERTS]: () =>
        json(200, [
          alert({ dueOn: '2026-12-31' }),
          alert({
            kind: 'plan-review-action-due',
            label: '이행 점검 조치',
            link: 'plan-review',
            dueOn: '2027-01-15',
          }),
          // 이행 점검을 하라는 알림은 점검하는 화면으로 보내지만 같은 카드에 센다
          alert({
            kind: 'plan-review-due',
            label: '내부 관리계획 이행 점검',
            link: 'plan-review-form',
            dueOn: null,
          }),
        ]),
      'GET /api/admin/reviews/access?page=1&size=1': () => json(200, emptyPage),
      [PLAN_FORM]: () => json(200, PLAN_READY),
    });
    mountApp(backend.client, '/reviews');
    await heading('정기 점검');

    const card = (link: string) =>
      document.querySelector(`[data-kasl-review-card="${link}"]`)?.textContent ?? '';
    await waitFor(() => {
      expect(card('access-review')).toContain('마지막 점검: 아직 없음');
    });
    expect(card('access-review')).toMatch(/할 일 1건 · 기한 2026\. 12\. 31\./);
    // 정기 권한 점검의 기록은 다시 인증해야 읽으므로 들머리에서 읽지 않는다(본인 확인 창이 뜨지 않게)
    expect(card('account-review')).not.toContain('마지막 점검');
    expect(backend.calls.some((call) => call.key.includes('/reviews/accounts'))).toBe(false);
    expect(card('account-review')).toContain('지금 할 일 없음');
    expect(card('dormant-accounts')).toContain('지금 할 일 없음');
    expect(card('plan-review')).toMatch(/할 일 2건 · 기한 2027\. 1\. 15\./);
    expect(card('plan-review')).toContain('마지막 점검: 2025. 11. 20.');
    expect(card('records')).not.toContain('할 일');
  });

  it.each([
    ['OMITTED', /내부 관리계획을 생략해 이행 점검은 하지 않습니다/],
    ['NO_PLAN', /시행 중인 내부 관리계획이 없습니다/],
  ])(
    '이행 점검을 할 수 없으면(%s) 그 이유를 보이고 마지막 점검을 보이지 않는다',
    async (state, text) => {
      const backend = createBackend({
        [ME]: () => json(200, reviewer()),
        [ALERTS]: () => json(200, []),
        [PLAN_FORM]: () => json(200, { ...PLAN_READY, state, checklist: null }),
      });
      mountApp(backend.client, '/reviews');
      await heading('정기 점검');
      const card = () =>
        document.querySelector('[data-kasl-review-card="plan-review"]')?.textContent ?? '';
      await waitFor(() => {
        expect(card()).toMatch(text);
      });
      expect(card()).not.toContain('마지막 점검');
    },
  );
});

describe('설명을 기다리는 이미지', () => {
  const REQUESTED = 'GET /api/admin/image-descriptions/requested';
  const translations = [
    { type: 'notice', label: '공지', editPath: (id: number) => `/notices/${String(id)}` },
  ];

  it('글마다 종류와 이미지 수를 보이고, 편집 화면을 아는 종류는 제목이 그 글로 이어진다', async () => {
    const backend = createBackend({
      // 최고관리자가 아니어도 볼 수 있다. 어느 글을 줄지는 서버가 권한으로 정한다
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [REQUESTED]: () =>
        json(200, [
          { type: 'notice', typeName: '공지', id: 7, title: '겨울 행사', imageCount: 2 },
          { type: 'popup', typeName: '팝업존', id: 3, title: '', imageCount: 1 },
        ]),
    });
    mountApp(backend.client, '/image-descriptions', { translations });
    await heading('설명을 기다리는 이미지');

    const [, first, second] = within(
      await screen.findByRole('table', { name: /^설명을 기다리는 이미지/ }),
    ).getAllByRole('row');
    expect(
      within(first as HTMLElement)
        .getByRole('link', { name: '겨울 행사' })
        .getAttribute('href'),
    ).toMatch(/\/notices\/7$/);
    expect(first?.textContent).toContain('공지');
    expect(first?.textContent).toContain('2개');
    // 편집 화면의 주소를 모르는 종류는 제목만, 제목이 없는 글은 종류와 번호로
    expect(within(second as HTMLElement).queryByRole('link')).toBeNull();
    expect(second?.textContent).toContain('팝업존 3번');
  });

  it('기다리는 이미지가 없으면 빈 상태를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [REQUESTED]: () => json(200, []),
    });
    mountApp(backend.client, '/image-descriptions', { translations });
    await heading('설명을 기다리는 이미지');
    expect(await screen.findByText('설명을 기다리는 이미지가 없습니다.')).toBeDefined();
    expect(screen.queryByRole('table')).toBeNull();
  });
});

describe('개인정보 이용·제공 내역 통지', () => {
  it('올해의 답을 저장해도 고른 답이 선택된 채로 남고, 다시 열어도 선택되어 있다', async () => {
    const FORM = 'GET /api/admin/usage-notices/form';
    const SAVE = 'POST /api/admin/usage-notices/target';
    let currentTarget: string | null = null;
    const backend = createBackend({
      [ME]: () =>
        json(
          200,
          reviewer({ superAdminFeatures: [{ key: 'usage-notices', label: '이용내역 통지' }] }),
        ),
      [FORM]: () =>
        json(200, {
          answers: [],
          channels: [],
          countedTotal: 0,
          counts: [],
          currentTarget,
          internalPlanOmitted: false,
          lastTarget: null,
          year: 2026,
        }),
      'GET /api/admin/usage-notices?page=1&size=10': () =>
        json(200, { items: [], page: 1, size: 10, totalItems: 0, totalPages: 0 }),
      [SAVE]: () => {
        currentTarget = 'NOT_TARGET';
        return json(200, {
          countedTotal: 0,
          forYear: 2026,
          id: 1,
          recordedAt: '2026-12-01T00:00:00Z',
          target: 'NOT_TARGET',
        });
      },
    });
    mountApp(backend.client, '/privacy/usage-notices');
    await heading('개인정보 이용·제공 내역 통지');
    const answer = () => screen.getByRole<HTMLInputElement>('radio', { name: '아닙니다' });
    expect(answer().checked).toBe(false);

    fireEvent.click(answer());
    fireEvent.click(screen.getByRole('button', { name: '2026년의 답변 저장' }));

    await waitFor(() => {
      expect(document.querySelector('[data-kasl-usage-notice-current]')).not.toBeNull();
    });
    expect(answer().checked).toBe(true);

    unmountAll();
    cleanup();
    mountApp(backend.client, '/privacy/usage-notices');
    await heading('개인정보 이용·제공 내역 통지');
    expect(answer().checked).toBe(true);
  });
});
