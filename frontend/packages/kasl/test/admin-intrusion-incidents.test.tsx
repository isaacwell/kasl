// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  type IntrusionIncident,
  noticeTargetsOf,
  reliefOverdue,
} from '../src/admin/intrusion/intrusion-api.ts';
import type { PrivacyIncident } from '../src/admin/privacy/incidents-api.ts';
import type { AdminMe } from '../src/api/types.ts';
import { tallyOf } from '../styleguide/fake-privacy-incidents.ts';
import { ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 침해사고 기록 (`/intrusion-incidents`, 최고관리자 전용 + 재인증): 등록의 필수 입력란, 통지 대상과 경고, 기한 카드, 피해구제 사항 제출의
 * 날짜, 종결 조건, 유출 사고와의 연결 세 길. 재인증 창과 키보드·axe는 E2E(`e2e/intrusion-incidents.spec.ts`)가 가짜 서버로 본다.
 */

const LIST = 'GET /api/admin/intrusion-incidents?page=1&size=20';
const LIST_OPEN = 'GET /api/admin/intrusion-incidents?page=1&size=100&status=OPEN';
const OPEN = 'POST /api/admin/intrusion-incidents';
const DETAIL = 'GET /api/admin/intrusion-incidents/3';
const UPDATE = 'PUT /api/admin/intrusion-incidents/3';
const CLOSE = 'POST /api/admin/intrusion-incidents/3/close';
const LINK = 'POST /api/admin/intrusion-incidents/3/privacy-incidents';
const PROFILE = 'GET /api/admin/intrusion-incidents/profile';
const LEGAL = 'GET /api/admin/legal-profile/notices';
const PRIVACY = 'GET /api/admin/privacy-incidents/7';
const PRIVACY_PROFILE = 'GET /api/admin/privacy-incidents/profile';
const PRIVACY_OPEN = 'POST /api/admin/privacy-incidents';
const CHANNELS = 'GET /api/admin/privacy-incidents/channels';

const HOUR = 3_600_000;
const iso = (at: number) => new Date(at).toISOString();
/** 한국 시간의 `YYYY-MM-DDTHH:MM` */
const local = (at: number) => iso(at + 9 * HOUR).slice(0, 16);

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 실행한 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

const superAdmin = (): AdminMe =>
  me({
    superAdminFeatures: [
      { key: 'intrusion-incidents', label: '침해사고 기록' },
      { key: 'privacy-incidents', label: '유출 사고 대응' },
    ],
  });

const rules = {
  reportDeadlineHours: 24,
  noticeMinOutageHours: 2,
  reliefDeadlineDays: 14,
  reliefMaxExtensionDays: 14,
  retentionYears: 3,
};

const legal = (provider = true, conflict: 'TELECOM' | 'COMMERCIAL' | null = null) =>
  json(200, {
    childProtectionReporter: false,
    provider,
    providerAnswersConflict: conflict,
    communicationsSecrecyBasis: false,
    sensitive: false,
  });

const values = (
  overrides: Partial<IntrusionIncident['values']> = {},
): IntrusionIncident['values'] => ({
  title: '메인 화면 변조',
  knownAt: '2020-03-01T00:00:00Z',
  knownHow: '담당자가 발견',
  occurredNote: null,
  cause: null,
  damage: null,
  response: null,
  prevention: null,
  outage: 'NO',
  outageFrom: null,
  outageUntil: null,
  userInfoImpact: 'NONE',
  userInfoNote: null,
  reportStatus: 'PENDING',
  reportedAt: null,
  reportNote: null,
  followUpReportNote: null,
  lateReason: null,
  userNoticeStatus: 'PENDING',
  userNoticedAt: null,
  userNoticeNote: null,
  reliefStatus: null,
  reliefSubmittedOn: null,
  reliefExtendedUntil: null,
  reliefNote: null,
  ...overrides,
});

const intrusion = (
  overrides: Partial<Omit<IntrusionIncident, 'values'>> = {},
  changed: Partial<IntrusionIncident['values']> = {},
): IntrusionIncident => ({
  id: 3,
  values: values(changed),
  status: 'OPEN',
  closedAt: null,
  createdByName: '김관리',
  createdAt: '2020-03-01T01:00:00Z',
  updatedByName: null,
  updatedAt: null,
  version: 2,
  reportDeadline: '2020-03-02T00:00:00Z',
  reliefDeadline: null,
  noticeTargets: [],
  closeBlockers: ['CAUSE', 'REPORT'],
  privacyIncidents: [],
  ...overrides,
});

const privacy = (overrides: Partial<PrivacyIncident> = {}): PrivacyIncident => ({
  id: 7,
  title: '회원 정보 유출',
  kind: 'BREACH',
  knownAt: '2020-03-01T00:00:00Z',
  breachConfirmedAt: null,
  knownHow: '접속 기록 확인',
  occurredNote: null,
  affectedGroups: ['MEMBERS'],
  subjectEstimate: null,
  sensitiveOrUnique: 'NO',
  externalIntrusion: 'YES',
  reportStatus: 'PENDING',
  reportedAt: null,
  reportNote: null,
  intrusionReportStatus: 'REPORTED',
  intrusionReportedAt: '2020-03-01T03:00:00Z',
  intrusionReportNote: '접수 123',
  intrusionIncidentId: null,
  mitigation: null,
  lateReason: null,
  status: 'OPEN',
  closedAt: null,
  createdByName: '김관리',
  createdAt: '2020-03-01T01:00:00Z',
  updatedByName: null,
  updatedAt: null,
  version: 5,
  notices: [],
  noticeDeadline: '2020-03-04T00:00:00Z',
  breachNoticeDeadline: null,
  reportDeadline: '2020-03-04T00:00:00Z',
  intrusionReportDeadline: '2020-03-02T00:00:00Z',
  reportRequired: true,
  tally: tallyOf(null, []),
  untoldFailedMails: 0,
  ...overrides,
});

const base = (provider = true, conflict: 'TELECOM' | 'COMMERCIAL' | null = null) => ({
  [ME]: () => json(200, superAdmin()),
  [PROFILE]: () => json(200, rules),
  [LEGAL]: () => legal(provider, conflict),
});

const privacyScreen = (incident: PrivacyIncident) => ({
  [PRIVACY]: () => json(200, incident),
  [PRIVACY_PROFILE]: () =>
    json(200, {
      noticeDeadlineHours: 72,
      reportDeadlineHours: 72,
      intrusionReportDeadlineHours: 24,
      reportMinSubjects: 1000,
      postingMinDays: 30,
      retentionYears: 3,
    }),
  [CHANNELS]: () => json(200, []),
  'GET /api/admin/privacy-incidents/7/notice-draft': () =>
    json(200, { draft: null, problems: [], sentWithThisDraft: 0, missing: [] }),
});

function fillDateTime(name: RegExp, value: string) {
  const group = within(screen.getByRole('group', { name }));
  const [date = '', time = ''] = value.split('T');
  fireEvent.change(group.getByLabelText(/^날짜/), { target: { value: date } });
  fireEvent.change(group.getByLabelText(/^시각/), { target: { value: time } });
}

const fillText = (name: RegExp, value: string) => {
  fireEvent.change(screen.getByRole('textbox', { name }), { target: { value } });
};

const choose = (group: RegExp, option: RegExp) => {
  fireEvent.click(
    within(screen.getByRole('radiogroup', { name: group })).getByRole('radio', { name: option }),
  );
};

const clock = (id: string) =>
  document.querySelector<HTMLElement>(`[data-kasl-incident-clock="intrusion-${id}"]`);

describe('판단', () => {
  const now = Date.parse('2020-03-01T10:00:00Z');

  it.each([
    { outageFrom: null, outageUntil: null, impact: 'NONE' as const, expected: [] },
    {
      outageFrom: '2020-03-01T05:00:00Z',
      outageUntil: '2020-03-01T06:59:00Z',
      impact: 'NONE' as const,
      expected: [],
    },
    {
      outageFrom: '2020-03-01T05:00:00Z',
      outageUntil: '2020-03-01T07:00:00Z',
      impact: 'NONE' as const,
      expected: ['OUTAGE'],
    },
    {
      outageFrom: '2020-03-01T08:00:00Z',
      outageUntil: null,
      impact: 'UNKNOWN' as const,
      expected: ['OUTAGE', 'USER_INFO'],
    },
  ])('이용자 통지 대상: $outageFrom ~ $outageUntil, $impact', (given) => {
    expect(
      noticeTargetsOf(
        {
          outageFrom: given.outageFrom,
          outageUntil: given.outageUntil,
          userInfoImpact: given.impact,
        },
        rules,
        now,
      ),
    ).toEqual(given.expected);
  });

  it('제출 기한의 마지막 날은 한국 날짜로 그날이 끝날 때까지 지나지 않은 것이다', () => {
    expect(reliefOverdue('2020-03-15', Date.parse('2020-03-15T14:59:00Z'))).toBe(false);
    expect(reliefOverdue('2020-03-15', Date.parse('2020-03-15T15:00:00Z'))).toBe(true);
  });
});

describe('침해사고 목록', () => {
  it('침해사고의 뜻, 유출 사고와의 관계, 신고할 곳, 개인정보를 입력하지 않는 것, 파기를 늘 안내하고 할 일을 글자로 보인다', async () => {
    const backend = createBackend({
      ...base(),
      [LIST]: () =>
        json(200, {
          items: [
            intrusion({ noticeTargets: ['OUTAGE'] }),
            intrusion(
              { id: 4, reliefDeadline: '2020-03-15' },
              {
                title: '서비스 거부 공격',
                reportStatus: 'REPORTED',
                reportedAt: '2020-03-01T01:00:00Z',
                userNoticeStatus: 'NOT_REQUIRED',
                reliefStatus: 'PENDING',
              },
            ),
          ],
          page: 1,
          size: 20,
          totalItems: 2,
          totalPages: 1,
        }),
    });

    mountApp(backend.client, '/intrusion-incidents');
    await heading('침해사고 기록');

    expect(screen.getByText(/공격 때문이 아닌 장애는 기록하지 않습니다/)).toBeDefined();
    expect(screen.getByRole('link', { name: '유출 사고 대응 보기' })).toBeDefined();
    expect(screen.getByRole('link', { name: /보호나라/ })).toBeDefined();
    expect(screen.getByText(/개인정보를 입력하지 않습니다/)).toBeDefined();
    expect(screen.getByText(/3년이 지나면 자동으로 파기됩니다/)).toBeDefined();
    const first = screen.getByRole('row', { name: /메인 화면 변조/ });
    expect(first.textContent).toContain('신고 기한 지남');
    expect(first.textContent).toContain('대상, 아직 안 함');
    const second = screen.getByRole('row', { name: /서비스 거부 공격/ });
    expect(second.textContent).toContain('제출 기한 지남');
    expect(second.textContent).toContain('통지 대상 아님');
  });
});

describe('침해사고 등록', () => {
  it('라디오는 기본값이 없고, 빠진 필수 입력란을 알리고 첫 입력란으로 초점을 옮긴다. 다 채우면 등록한다', async () => {
    const known = Date.now() - 3 * HOUR;
    const backend = createBackend({
      ...base(),
      [OPEN]: () => json(201, intrusion()),
      [DETAIL]: () => json(200, intrusion()),
    });

    mountApp(backend.client, '/intrusion-incidents/new');
    await heading('침해사고 등록');
    expect(screen.getAllByRole('radio').some((radio) => (radio as HTMLInputElement).checked)).toBe(
      false,
    );
    fireEvent.click(screen.getByRole('button', { name: '침해사고 등록' }));
    expect(screen.getByText('서비스 장애나 기능 중단이 있었는지 선택해 주세요.')).toBeDefined();
    expect(screen.getByText('이용자에게 통지했는지 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /^사고 이름/ }));
    expect(backend.count(OPEN)).toBe(0);

    fillText(/^사고 이름/, '메인 화면 변조');
    fillDateTime(/^알게 된 일시/, local(known));
    fillText(/^알게 된 경위/, '담당자가 발견');
    choose(/서비스 장애나 기능 중단이 있었나요/, /^있음/);
    fillDateTime(/^장애가 시작된 일시/, local(known));
    choose(/이용자 정보에 영향이 있나요/, /^없음/);
    choose(/^침해사고 신고/, /^아직 안 함/);
    choose(/^이용자 통지/, /^아직 안 함/);
    // 장애가 이어지는 중이면 지금까지의 시간으로 통지 대상인지 본다
    expect(
      document
        .querySelector('[data-kasl-intrusion-targets]')
        ?.getAttribute('data-kasl-intrusion-targets'),
    ).toBe('OUTAGE');
    expect(screen.getByText(/3시간 \d+분째 이어지고 있습니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '침해사고 등록' }));

    await heading('메인 화면 변조');
    expect(backend.bodyOf(OPEN)).toMatchObject({
      privacyIncident: null,
      values: {
        title: '메인 화면 변조',
        outage: 'YES',
        outageUntil: null,
        userInfoImpact: 'NONE',
        reportStatus: 'PENDING',
        userNoticeStatus: 'PENDING',
        reliefStatus: null,
      },
    });
  });

  it.each([
    { name: '제공자', provider: true, text: /1천만원 이하의 과태료/, absent: null },
    {
      name: '제공자 아님',
      provider: false,
      text: /통지하지 않는 사유를 구체적으로/,
      absent: /1천만원/,
    },
  ])(
    '통지 대상인데 "통지 대상 아님"을 선택하면 제한하지 않고 경고하고 사유를 받는다: $name',
    async ({ provider, text, absent }) => {
      const backend = createBackend(base(provider));

      mountApp(backend.client, '/intrusion-incidents/new');
      await heading('침해사고 등록');
      choose(/서비스 장애나 기능 중단이 있었나요/, /^없음/);
      choose(/이용자 정보에 영향이 있나요/, /^확인 중/);
      choose(/^이용자 통지/, /^통지 대상 아님/);

      const warning = document.querySelector<HTMLElement>('[data-kasl-intrusion-not-required]')!;
      expect(warning.textContent).toMatch(text);
      if (absent !== null) expect(warning.textContent).not.toMatch(absent);
      fireEvent.click(screen.getByRole('button', { name: '침해사고 등록' }));
      expect(screen.getByText('통지 대상이 아니라고 본 사유를 입력해 주세요.')).toBeDefined();
    },
  );

  it('갈음을 선택하면 유출 신고가 따로인 것과 두 통지의 차이를 보인다', async () => {
    const backend = createBackend(base());

    mountApp(backend.client, '/intrusion-incidents/new');
    await heading('침해사고 등록');
    expect(screen.getByText(/개인정보 유출 신고는 침해사고 신고와 따로 해야/)).toBeDefined();
    choose(/^이용자 통지/, /^다른 통지로 갈음함/);

    expect(screen.getByText('개인정보 유출 통지와 다른 점을 확인해 주세요')).toBeDefined();
  });

  it('유출 사고에서 만들면 기록해 둔 신고까지 채우고, 유출 사고의 버전과 함께 보낸다', async () => {
    const backend = createBackend({
      ...base(),
      ...privacyScreen(privacy()),
      [OPEN]: () => json(201, intrusion()),
      [DETAIL]: () => json(200, intrusion()),
    });

    mountApp(backend.client, '/intrusion-incidents/new?privacy=7');
    await heading('침해사고 등록');
    expect(screen.getByText('유출 사고의 내용을 가져왔습니다')).toBeDefined();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: /^사고 이름/ }).value).toBe(
      '회원 정보 유출',
    );
    choose(/서비스 장애나 기능 중단이 있었나요/, /^없음/);
    choose(/^이용자 통지/, /^아직 안 함/);
    fireEvent.click(screen.getByRole('button', { name: '침해사고 등록' }));

    await heading('메인 화면 변조');
    expect(backend.bodyOf(OPEN)).toMatchObject({
      privacyIncident: { id: 7, version: 5 },
      values: {
        title: '회원 정보 유출',
        knownAt: '2020-03-01T00:00:00.000Z',
        userInfoImpact: 'PERSONAL',
        reportStatus: 'REPORTED',
        reportedAt: '2020-03-01T03:00:00.000Z',
        reportNote: '접수 123',
        reliefStatus: 'PENDING',
      },
    });
  });

  it('이미 연결한 유출 사고로는 등록할 수 없다고 알린다', async () => {
    const backend = createBackend({
      ...base(),
      ...privacyScreen(privacy({ intrusionIncidentId: 3 })),
    });

    mountApp(backend.client, '/intrusion-incidents/new?privacy=7');
    await heading('침해사고 등록');

    expect(screen.getByText('이 유출 사고로 침해사고를 등록할 수 없습니다')).toBeDefined();
    expect(screen.queryByRole('button', { name: '침해사고 등록' })).toBeNull();
  });
});

describe('침해사고 상세', () => {
  it('기한과 상태를 글자로 보이고, 통지에는 기한 수치 대신 경과 시간을 보인다', async () => {
    const backend = createBackend({
      ...base(),
      [DETAIL]: () => json(200, intrusion({ noticeTargets: ['USER_INFO'] })),
    });

    mountApp(backend.client, '/intrusion-incidents/3');
    await heading('메인 화면 변조');

    expect(clock('report')?.dataset['state']).toBe('overdue');
    expect(clock('report')?.textContent).toContain('신고 기한이 지났습니다');
    expect(clock('notice')?.textContent).toContain('아직 이용자에게 알리지 않았습니다');
    expect(clock('notice')?.textContent).toMatch(/알게 된 때부터 [\d,]+시간이 지났습니다/);
    expect(clock('notice')?.textContent).not.toContain('기한:');
    expect(clock('relief')?.textContent).toContain('14일 안에 제출합니다');
    // 종결하지 못하는 이유를 서버가 준 차례대로 보인다
    const blockers = document.querySelector<HTMLElement>('[data-kasl-intrusion-close-blockers]')!;
    expect(within(blockers).getAllByRole('listitem')).toHaveLength(2);
    expect(screen.queryByRole('button', { name: '침해사고 종결' })).toBeNull();
  });

  it('다른 신고로 갈음했으면 제출 기한을 만들지 않고 안전하게 보는 방법을 표시한다', async () => {
    const backend = createBackend({
      ...base(),
      [DETAIL]: () =>
        json(
          200,
          intrusion(
            {},
            { reportStatus: 'COVERED', reportNote: '다른 신고', reliefStatus: 'PENDING' },
          ),
        ),
    });

    mountApp(backend.client, '/intrusion-incidents/3');
    await heading('메인 화면 변조');

    expect(clock('relief')?.dataset['state']).toBe('pending');
    expect(clock('relief')?.textContent).toContain('기한을 표시하지 않습니다');
    expect(clock('relief')?.textContent).not.toContain('제출 기한:');
  });

  it('수정에서 신고 다음 날부터 14일째를 보이고, 연장은 그 뒤 14일 안의 날짜만 받는다', async () => {
    const backend = createBackend({
      ...base(),
      [DETAIL]: () =>
        json(
          200,
          intrusion(
            { reliefDeadline: '2020-03-15' },
            {
              reportStatus: 'REPORTED',
              reportedAt: '2020-03-01T01:00:00Z',
              reliefStatus: 'PENDING',
            },
          ),
        ),
      [UPDATE]: () => json(200, intrusion({ version: 3 })),
    });

    mountApp(backend.client, '/intrusion-incidents/3');
    await heading('메인 화면 변조');
    fireEvent.click(screen.getByRole('button', { name: '기록 수정' }));
    expect(screen.getByText(/제출 기한은 2020.*3.*15/)).toBeDefined();
    choose(/^피해구제 사항 제출/, /^제출하지 않음/);
    expect(screen.getByText(/하지 않아도 되는 경우는 법에 정해져 있지 않습니다/)).toBeDefined();
    fillText(/^제출하지 않는 사유/, '사유');
    choose(/^제출 기한 연장/, /^연장받음/);
    fireEvent.change(screen.getByLabelText(/^연장받은 제출 기한/), {
      target: { value: '2020-03-30' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(screen.getByText(/연장받은 제출 기한을 입력해 주세요/)).toBeDefined();
    expect(backend.count(UPDATE)).toBe(0);
    fireEvent.change(screen.getByLabelText(/^연장받은 제출 기한/), {
      target: { value: '2020-03-29' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      version: 2,
      values: {
        reliefStatus: 'NOT_SUBMITTED',
        reliefExtendedUntil: '2020-03-29',
        reliefNote: '사유',
      },
    });
  });

  it('남은 일이 없으면 확인받고 종결한다', async () => {
    let closed = false;
    const now = () =>
      closed
        ? intrusion({ status: 'CLOSED', closedAt: '2020-03-20T00:00:00Z', closeBlockers: [] })
        : intrusion({ closeBlockers: [] });
    const backend = createBackend({
      ...base(),
      [DETAIL]: () => json(200, now()),
      [CLOSE]: () => {
        closed = true;
        return json(200, now());
      },
    });

    mountApp(backend.client, '/intrusion-incidents/3');
    await heading('메인 화면 변조');
    fireEvent.click(screen.getByRole('button', { name: '침해사고 종결' }));
    const dialog = await screen.findByRole('alertdialog', { name: '침해사고 종결' });
    expect(dialog.textContent).toContain('3년이 지나면');
    fireEvent.click(within(dialog).getByRole('button', { name: '종결' }));

    expect(await screen.findByRole('button', { name: '종결 취소' })).toBeDefined();
    expect(backend.bodyOf(CLOSE)).toEqual({ version: 2 });
  });
});

describe('유출 사고 화면의 연결', () => {
  it('이었으면 침해사고 신고의 기한과 종결 조건이 빠지고 침해사고 기록으로 가는 링크를 보인다', async () => {
    const backend = createBackend({
      ...base(),
      ...privacyScreen(
        privacy({
          intrusionIncidentId: 3,
          intrusionReportStatus: null,
          intrusionReportedAt: null,
          intrusionReportNote: null,
          intrusionReportDeadline: null,
        }),
      ),
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('회원 정보 유출');

    expect(document.querySelector('[data-kasl-incident-clock="intrusion"]')).toBeNull();
    expect(screen.queryByText(/침해사고 신고를 "아직 안 함"/)).toBeNull();
    expect(screen.getByRole('link', { name: '침해사고 기록 보기' }).getAttribute('href')).toContain(
      '/intrusion-incidents/3',
    );
    expect(screen.queryByRole('link', { name: '침해사고 기록 만들기' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '신고 기록 수정' }));
    expect(document.querySelector('[data-kasl-incident-intrusion]')).toBeNull();
  });

  it('이미 있는 침해사고 기록과 연결할 때 옮겨지는 것과 남지 않는 것을 선택하는 대로 알린다', async () => {
    let linked = false;
    const incident = () =>
      linked
        ? privacy({
            intrusionIncidentId: 3,
            intrusionReportStatus: null,
            intrusionReportedAt: null,
            intrusionReportNote: null,
            intrusionReportDeadline: null,
            version: 6,
          })
        : privacy();
    const backend = createBackend({
      ...base(),
      ...privacyScreen(privacy()),
      [PRIVACY]: () => json(200, incident()),
      [LIST_OPEN]: () =>
        json(200, {
          items: [
            intrusion(),
            intrusion(
              { id: 4 },
              {
                title: '서비스 거부 공격',
                reportStatus: 'REPORTED',
                reportedAt: '2020-03-01T01:00:00Z',
              },
            ),
          ],
          page: 1,
          size: 100,
          totalItems: 2,
          totalPages: 1,
        }),
      [LINK]: () => {
        linked = true;
        return json(200, intrusion());
      },
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('회원 정보 유출');
    expect(
      screen.getByRole('link', { name: '침해사고 기록 만들기' }).getAttribute('href'),
    ).toContain('/intrusion-incidents/new?privacy=7');
    fireEvent.click(screen.getByRole('button', { name: '이미 있는 침해사고 기록과 연결' }));
    const dialog = await screen.findByRole('dialog', { name: '이미 있는 침해사고 기록과 연결' });
    await within(dialog).findByRole('radio', { name: /메인 화면 변조/ });
    fireEvent.click(within(dialog).getByRole('button', { name: '연결' }));
    expect(within(dialog).getByText('연결할 침해사고 기록을 선택해 주세요.')).toBeDefined();
    fireEvent.click(within(dialog).getByRole('radio', { name: /서비스 거부 공격/ }));
    expect(within(dialog).getByText(/감사 로그에만 남습니다/)).toBeDefined();
    fireEvent.click(within(dialog).getByRole('radio', { name: /메인 화면 변조/ }));
    expect(within(dialog).getByText(/침해사고 기록으로 이동합니다/)).toBeDefined();
    fireEvent.click(within(dialog).getByRole('button', { name: '연결' }));

    await waitFor(() => {
      expect(backend.count(LINK)).toBe(1);
    });
    const link = await screen.findByRole('link', { name: '침해사고 기록 보기' });
    expect(backend.bodyOf(LINK)).toEqual({ privacyIncident: { id: 7, version: 5 }, version: 2 });
    await waitFor(() => {
      expect(document.activeElement).toBe(link);
    });
  });

  it('침해사고 기록에서 이어서 기록하면 이름과 경위를 채우고 연결할 기록을 함께 보낸다', async () => {
    const backend = createBackend({
      ...base(),
      ...privacyScreen(privacy()),
      [DETAIL]: () => json(200, intrusion()),
      [PRIVACY_OPEN]: () => json(201, privacy({ intrusionIncidentId: 3 })),
    });

    mountApp(backend.client, '/privacy-incidents/new?intrusion=3');
    await heading('사고 기록 시작');
    expect(screen.getByText('침해사고 기록에 이어서 기록합니다')).toBeDefined();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: /^사고 이름/ }).value).toBe(
      '메인 화면 변조',
    );
    fireEvent.click(screen.getByRole('radio', { name: '유출' }));
    fillDateTime(/^알게 된 일시/, '2020-03-01T09:00');
    fireEvent.click(screen.getByRole('checkbox', { name: '회원' }));
    choose(/민감정보·고유식별정보가 들어 있나요/, /^아니요/);
    fireEvent.click(screen.getByRole('button', { name: '사고 기록 시작' }));

    await waitFor(() => {
      expect(backend.count(PRIVACY_OPEN)).toBe(1);
    });
    expect(backend.bodyOf(PRIVACY_OPEN)).toMatchObject({
      externalIntrusion: 'YES',
      intrusionIncidentId: 3,
      intrusionReportStatus: null,
    });
  });
});
