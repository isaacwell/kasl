// @vitest-environment jsdom
import { tallyOf } from '../styleguide/fake-privacy-incidents.ts';
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  FormChoice,
  IncidentNotice,
  PrivacyIncident,
} from '../src/admin/privacy/incidents-api.ts';
import type { AdminMe } from '../src/api/types.ts';
import {
  ME,
  asksBeforeUnload,
  createBackend,
  heading,
  heldRoute,
  json,
  leavingIsAsked,
  loadingShown,
  me,
  mountApp,
  problem,
} from './admin-fixtures.tsx';
import { expectCloseGuarded, formLeaveQuestion } from './close-guard.ts';
import { noticeDrafts } from './incident-notice-fixtures.ts';
import { unmountAll } from './mounted.ts';

/*
 * 유출 사고 대응 (`/privacy-incidents`, 최고관리자 전용 + 재인증): 사고 열기의 기본값 없는 라디오와 필수 입력,
 * 상세의 기한 시계, 직접 알림·게시 기록, 종결 조건, 폼 제출자 메일 경로의 이메일 항목 고르기와 확인 대화상자.
 * 재인증 창과 키보드·axe는 E2E(`e2e/privacy-incidents.spec.ts`)가 가짜 서버로 본다.
 */

const LIST = 'GET /api/admin/privacy-incidents?page=1&size=20';
const OPEN = 'POST /api/admin/privacy-incidents';
const DETAIL = 'GET /api/admin/privacy-incidents/7';
const UPDATE = 'PUT /api/admin/privacy-incidents/7';
const NOTICES = 'POST /api/admin/privacy-incidents/7/notices';
const CHANNELS = 'GET /api/admin/privacy-incidents/channels';
const LEGAL = 'GET /api/admin/legal-profile/notices';
const FORMS = 'GET /api/admin/privacy-incidents/channels/form-mail/forms';
const FORM_PREVIEW = 'POST /api/admin/privacy-incidents/7/form-notices/preview';
const FORM_SEND = 'POST /api/admin/privacy-incidents/7/form-notices';

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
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

const superAdmin = (): AdminMe =>
  me({
    superAdminFeatures: [{ key: 'privacy-incidents', label: '개인정보 유출 사고' }],
  });

const legal = (
  overrides: { sensitive?: boolean; provider?: boolean; conflict?: 'TELECOM' | 'COMMERCIAL' } = {},
) =>
  json(200, {
    childProtectionReporter: false,
    provider: overrides.provider ?? true,
    providerAnswersConflict: overrides.conflict ?? null,
    communicationsSecrecyBasis: false,
    sensitive: overrides.sensitive ?? false,
  });

const incident = (overrides: Partial<PrivacyIncident> = {}): PrivacyIncident => ({
  id: 7,
  title: '문의 첨부파일 공개 설정 오류',
  kind: 'BREACH',
  // 기한이 늘 지난 때(테스트가 지금 시각에 기대지 않게)
  knownAt: '2020-03-01T00:00:00Z',
  breachConfirmedAt: null,
  knownHow: '방문자의 전화',
  occurredNote: null,
  affectedGroups: ['FORM_SUBMITTERS'],
  subjectEstimate: 40,
  sensitiveOrUnique: 'NO',
  externalIntrusion: 'YES',
  reportStatus: 'PENDING',
  reportedAt: null,
  reportNote: null,
  intrusionReportStatus: 'PENDING',
  intrusionReportedAt: null,
  intrusionReportNote: null,
  intrusionIncidentId: null,
  mitigation: null,
  lateReason: null,
  status: 'OPEN',
  closedAt: null,
  createdByName: '김관리',
  createdAt: '2020-03-01T01:00:00Z',
  updatedByName: null,
  updatedAt: null,
  version: 3,
  notices: [],
  // 서버가 `ComplianceDefaults`로 셈해 넣는 값
  noticeDeadline: '2020-03-04T00:00:00Z',
  breachNoticeDeadline: null,
  reportDeadline: '2020-03-04T00:00:00Z',
  intrusionReportDeadline: '2020-03-02T00:00:00Z',
  reportRequired: true,
  tally: tallyOf(
    overrides.subjectEstimate === undefined ? 40 : overrides.subjectEstimate,
    overrides.notices ?? [],
  ),
  untoldFailedMails: 0,
  ...overrides,
});

/** 입력 확인에 쓰는 법정 값(서버의 `ComplianceDefaults`) */
const PROFILE = 'GET /api/admin/privacy-incidents/profile';
const rules = {
  noticeDeadlineHours: 72,
  reportDeadlineHours: 72,
  intrusionReportDeadlineHours: 24,
  reportMinSubjects: 1000,
  postingMinDays: 30,
};

const notice = (overrides: Partial<IncidentNotice> = {}): IncidentNotice => ({
  id: 1,
  kind: 'BREACH',
  channel: 'form-mail',
  audience: '문의하기',
  recipientCount: 12,
  unknownContactCount: 1,
  people: { firstNoticed: 12, firstBreachNoticed: 12 },
  mail: { pending: 0, sent: 12, failed: 0 },
  purpose: null,
  variant: 'ALL',
  contents: {
    ko: { subject: '[데모] 개인정보 유출 사실을 알려 드립니다', text: '유출된 항목: 이름' },
  },
  contentHash: '0'.repeat(64),
  manualMethod: null,
  postingLocation: null,
  postingFrom: null,
  postingUntil: null,
  sentAt: '2020-03-02T00:00:00Z',
  createdByName: '김관리',
  ...overrides,
});

const channels = [
  {
    key: 'form-mail',
    label: '폼 제출자에게 이메일',
    group: 'FORM_SUBMITTERS',
    path: '/api/admin/privacy-incidents/{id}/form-notices',
  },
  {
    key: 'member-mail',
    label: '회원에게 이메일',
    group: 'MEMBERS',
    path: '/api/admin/privacy-incidents/{id}/member-notices',
  },
];

/** 통지문을 작성한 사고의 주소들. 종결하지 않은 사고 하나를 기준으로 한다 */
const written = (current: () => PrivacyIncident = () => incident()) => {
  const drafts = noticeDrafts(current);
  drafts.write();
  return drafts;
};
const noDraft = (current: () => PrivacyIncident = () => incident()) => noticeDrafts(current).routes;

/** 통지 1번의 이메일을 전송하지 못한 사람 */
const FAILED = 'GET /api/admin/privacy-incidents/7/notices/1/failed-recipients?page=1&size=20';
const failedRecord = (type: string, id: number, label: string, parent: string | null) => ({
  ref: `${type}:${id}`,
  type,
  id,
  label,
  date: '2026-01-02',
  parent,
});

const clock = (id: string) => {
  const element = document.querySelector(`[data-kasl-incident-clock="${id}"]`);
  return element === null ? null : (element as HTMLElement);
};

/** 이름 있는 묶음 안의 날짜 칸과 시각 칸을 채운다 */
function fillDateTime(scope: Pick<typeof screen, 'getByRole'>, name: RegExp, value: string) {
  const group = within(scope.getByRole('group', { name }));
  const [date = '', time = ''] = value.split('T');
  fireEvent.change(group.getByLabelText(/^날짜/), { target: { value: date } });
  fireEvent.change(group.getByLabelText(/^시각/), { target: { value: time } });
}

describe('사고 열기', () => {
  it('최고관리자 전용 기능이 없으면 "접근 권한 없음"을 그린다', async () => {
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, me({ superAdminFeatures: [] })),
    });

    mountApp(backend.client, '/privacy-incidents');

    await heading('접근 권한이 없습니다');
    expect(backend.count(LIST)).toBe(0);
  });

  it('예·아니요·모름은 기본값 없이 시작하고, 빠진 필수 칸으로 초점을 옮긴다. 신고는 시작한 뒤에 기록한다', async () => {
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [OPEN]: () => json(201, incident({ id: 7 })),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: () => json(200, channels),
      ...noDraft(),
    });

    mountApp(backend.client, '/privacy-incidents/new');
    await heading('사고 기록 시작');
    expect(screen.getAllByRole('radio').some((radio) => (radio as HTMLInputElement).checked)).toBe(
      false,
    );
    // 필수 칸마다 왜 묻는지를 도움말로 보인다
    expect(screen.getByText(/72시간을 이때부터 셉니다/)).toBeDefined();
    expect(screen.getByText(/실제로 알게 된 일시를 입증해야 할 수 있습니다/)).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '사고 기록 시작' }));
    expect(screen.getByText('사고 이름을 입력해 주세요.')).toBeDefined();
    expect(screen.getByText(/민감정보·고유식별정보가 들어 있는지 선택해 주세요/)).toBeDefined();
    // 시작하기 전에 묻지 않는다: 신고 기록, 유출 시점과 경위, 정보주체 수는 시작한 뒤의 화면에 있다
    expect(screen.queryByRole('radiogroup', { name: /신고/ })).toBeNull();
    expect(screen.queryByLabelText(/^정보주체 수/)).toBeNull();
    expect(screen.queryByLabelText(/^유출 시점과 경위/)).toBeNull();
    expect(document.activeElement).toBe(
      screen.getByLabelText(/^사고 이름/, { selector: 'input, textarea' }),
    );
    expect(backend.count(OPEN)).toBe(0);

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByLabelText(/^사고 이름/, { selector: 'input, textarea' }), {
      target: { value: '첨부파일 공개' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('radio', { name: /^유출 가능성/ }));
    fillDateTime(screen, /^알게 된 일시/, '2020-03-01T09:00');
    fireEvent.change(screen.getByLabelText(/^알게 된 경위/, { selector: 'input, textarea' }), {
      target: { value: '방문자의 전화' },
    });
    fireEvent.click(screen.getByRole('checkbox', { name: '폼 제출자(문의·신청)' }));
    const sensitive = within(
      screen.getByRole('radiogroup', { name: /민감정보·고유식별정보가 들어 있나요/ }),
    );
    fireEvent.click(sensitive.getByRole('radio', { name: /^아니요/ }));
    const intrusion = within(
      screen.getByRole('radiogroup', { name: /외부의 불법 접근으로 생겼나요/ }),
    );
    fireEvent.click(intrusion.getByRole('radio', { name: /^모름/ }));
    fireEvent.click(screen.getByRole('button', { name: '사고 기록 시작' }));

    await heading('문의 첨부파일 공개 설정 오류');
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(OPEN)).toEqual({
      title: '첨부파일 공개',
      kind: 'POSSIBILITY',
      knownAt: '2020-03-01T00:00:00.000Z',
      breachConfirmedAt: null,
      knownHow: '방문자의 전화',
      occurredNote: null,
      affectedGroups: ['FORM_SUBMITTERS'],
      subjectEstimate: null,
      sensitiveOrUnique: 'NO',
      externalIntrusion: 'UNKNOWN',
      reportStatus: 'PENDING',
      reportedAt: null,
      reportNote: null,
      intrusionReportStatus: 'PENDING',
      intrusionReportedAt: null,
      intrusionReportNote: null,
      intrusionIncidentId: null,
      lateReason: null,
      version: 0,
    });
  });
});

describe('사고 상세', () => {
  it.each([
    { name: '제공자', legal: {}, duty: /^해킹 등 침해사고는/, conflict: null },
    {
      name: '제공자 아님',
      legal: { provider: false },
      duty: /^침해사고 신고는 이 사이트 운영 주체의 법적 의무가 아닐 수 있지만/,
      conflict: null,
    },
    {
      name: '영리인데 제공자가 아니라고 답함',
      legal: { conflict: 'COMMERCIAL' as const },
      duty: /^해킹 등 침해사고는/,
      conflict: /제공자가 아님을 확인했으면 "해당 없음"을 선택/,
    },
    {
      name: '부가통신사업자인데 제공자가 아니라고 답함',
      legal: { conflict: 'TELECOM' as const },
      duty: /^해킹 등 침해사고는/,
      conflict: /사이트 개발자에게 설정 확인을 요청/,
    },
  ])(
    '침해사고 신고 칸은 제공자인지에 따라 의무나 자율로 안내하고 어긋난 답을 알린다: $name',
    async ({ legal: overrides, duty, conflict }) => {
      const backend = createBackend({
        [PROFILE]: () => json(200, rules),
        [ME]: () => json(200, superAdmin()),
        [LEGAL]: () => legal(overrides),
        [DETAIL]: () => json(200, incident()),
        [CHANNELS]: () => json(200, channels),
        ...noDraft(),
      });

      mountApp(backend.client, '/privacy-incidents/7');
      await heading('문의 첨부파일 공개 설정 오류');
      fireEvent.click(screen.getByRole('button', { name: '신고 기록 수정' }));

      const fields = document.querySelector<HTMLElement>('[data-kasl-incident-intrusion]')!;
      expect(within(fields).getByText(duty)).toBeDefined();
      const relief = fields.querySelector('[data-kasl-incident-relief]')?.textContent;
      expect(relief).toContain('침해사고를 신고한 날부터 14일 안에');
      const notice = fields.querySelector('[data-kasl-provider-conflict]');
      if (conflict === null) {
        expect(notice).toBeNull();
      } else {
        expect(notice?.textContent).toMatch(conflict);
        expect(
          within(fields)
            .getByRole('link', { name: '운영 주체의 법적 성격 보기' })
            .getAttribute('href'),
        ).toMatch(/\/legal-profile$/);
      }
    },
  );

  it('기한 시계 셋을 보이고, 정보통신서비스 제공자가 아니면 침해사고 신고가 의무가 아닐 수 있다고 알린다', async () => {
    const drafts = written();
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal({ provider: false }),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: () => json(200, channels),
      ...drafts.routes,
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');

    expect(clock('notice')?.dataset['state']).toBe('overdue');
    expect(clock('report')?.dataset['state']).toBe('overdue');
    expect(clock('intrusion')?.dataset['state']).toBe('overdue');
    // 조문은 문장이 아니라 [관련 법령] 버튼이 펼치는 곳에 있다
    expect(within(clock('notice')!).getByRole('button', { name: /의 관련 법령$/ })).toBeDefined();
    expect(
      within(clock('notice')!).getByText('「개인정보 보호법 시행령」 제39조 ①·③'),
    ).toBeDefined();
    expect(
      within(clock('intrusion')!).getByText(
        '「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제48조의3 ①',
      ),
    ).toBeDefined();
    expect(
      within(clock('intrusion')!).getByText(
        '이 사이트의 운영 주체에게는 법적 의무가 아닐 수 있지만 같은 절차를 따릅니다.',
      ),
    ).toBeDefined();
    // 메일 경로마다 링크가 있고, 유출 대상에게 보내는 경로에 표시를 붙인다
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-incident-channels]')).not.toBeNull();
    });
    const links = within(document.querySelector('[data-kasl-incident-channels]') as HTMLElement);
    expect(links.getByRole('link', { name: '폼 제출자에게 이메일' }).getAttribute('href')).toMatch(
      /\/privacy-incidents\/7\/form-notices$/,
    );
    expect(links.getByRole('link', { name: '회원에게 이메일' }).getAttribute('href')).toMatch(
      /\/privacy-incidents\/7\/member-notices$/,
    );
    expect(links.getAllByText('유출 대상')).toHaveLength(1);
    // 통지가 없고 신고가 남아 종결할 수 없는 까닭을 보인다
    const blockers = within(
      document.querySelector('[data-kasl-incident-close-blockers]') as HTMLElement,
    );
    expect(blockers.getAllByRole('listitem')).toHaveLength(3);
    expect(screen.queryByRole('button', { name: '사고 종결' })).toBeNull();
  });

  it('외부 접근이 아니면 침해사고 시계가 없고, 기한 안에 한 통지와 신고는 끝난 것으로 보인다', async () => {
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () =>
        json(
          200,
          incident({
            externalIntrusion: 'NO',
            intrusionReportStatus: null,
            reportStatus: 'REPORTED',
            reportedAt: '2020-03-02T00:00:00Z',
            notices: [notice({ unknownContactCount: 0 })],
          }),
        ),
      [CHANNELS]: () => json(200, channels),
      ...noDraft(),
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(clock('notice')?.dataset['state']).toBe('done');
    expect(clock('report')?.dataset['state']).toBe('done');
    expect(clock('intrusion')).toBeNull();
    expect(screen.getByRole('button', { name: '사고 종결' })).toBeDefined();
  });

  /** 신고를 모두 마친 사고. 남은 것은 통지뿐이다 */
  const reported = (overrides: Partial<PrivacyIncident> = {}) =>
    incident({
      affectedGroups: ['MEMBERS', 'FORM_SUBMITTERS'],
      externalIntrusion: 'NO',
      intrusionReportStatus: null,
      reportStatus: 'REPORTED',
      reportedAt: '2020-03-02T00:00:00Z',
      notices: [notice({ unknownContactCount: 0 })],
      ...overrides,
    });
  const CLOSE = 'POST /api/admin/privacy-incidents/7/close';
  const REOPEN = 'POST /api/admin/privacy-incidents/7/reopen';
  const detailRoutes = (current: () => PrivacyIncident) => ({
    [PROFILE]: () => json(200, rules),
    [ME]: () => json(200, superAdmin()),
    [LEGAL]: () => legal(),
    [DETAIL]: () => json(200, current()),
    [CHANNELS]: () => json(200, channels),
    ...noDraft(current),
  });
  const blockers = () =>
    [...document.querySelectorAll<HTMLElement>('[data-kasl-incident-close-blockers] li')].map(
      (each) => each.textContent,
    );

  it('유출 대상 가운데 통지 기록이 없는 대상이 있으면 이름을 알리고 종결하지 못하게 한다', async () => {
    const backend = createBackend(detailRoutes(() => reported()));
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');

    const warning = await screen.findByText('아직 통지 기록이 없는 유출 대상이 있습니다');
    expect(warning.parentElement?.textContent).toMatch(
      /회원.*에게 보낸 이메일 통지 기록이 없습니다/,
    );
    expect(clock('notice')?.textContent).toMatch(/통지 기록이 없는 유출 대상: 회원/);
    expect(blockers()).toEqual([expect.stringMatching(/^회원.*에게 알린 기록이 없습니다/)]);
    expect(screen.queryByRole('button', { name: '사고 종결' })).toBeNull();
  });

  it('메일을 보내지 못한 사람이 있는데 직접 알림이나 게시 기록이 없으면 종결하지 못하게 한다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['FORM_SUBMITTERS'],
          notices: [notice({ unknownContactCount: 2 })],
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');

    expect(screen.getByText(/통지하지 못한 사람이 2명 있습니다/)).toBeDefined();
    expect(blockers()).toEqual([expect.stringMatching(/^이메일 주소가 없어/)]);
  });

  it('직접 알림이 있으면 메일 통지가 없는 대상에게도 알렸는지 확인해야 종결한다. 서버가 요구한 지연 사유는 숨은 칸이라도 보인다', async () => {
    let current = reported({
      knownAt: '2020-03-02T00:00:00Z',
      notices: [
        notice({ unknownContactCount: 0 }),
        notice({ id: 2, channel: 'MANUAL', recipientCount: null, unknownContactCount: null }),
      ],
    });
    const answers = [
      () =>
        problem(400, 'validation', {
          errors: [{ field: 'lateReason', message: '늦어진 사유를 입력해 주세요(서버).' }],
        }),
      () => {
        current = { ...current, status: 'CLOSED', closedAt: '2020-03-05T00:00:00Z', version: 4 };
        return json(200, current);
      },
    ];
    const backend = createBackend({
      ...detailRoutes(() => current),
      [CLOSE]: () => (answers.shift() ?? answers[0])!(),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.queryByText('아직 통지 기록이 없는 유출 대상이 있습니다')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '사고 종결' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '사고 종결' }));
    // [취소]가 먼저, 확인이 끝이다
    expect(
      dialog
        .getAllByRole('button')
        .map((button) => button.textContent)
        .filter((text) => text === '취소' || text === '종결'),
    ).toEqual(['취소', '종결']);
    expect(dialog.queryByRole('textbox', { name: /^기한을 넘긴 사유/ })).toBeNull();
    fireEvent.change(dialog.getByLabelText(/^피해.*조치/, { selector: 'textarea' }), {
      target: { value: '첨부파일을 비공개로 바꿈' },
    });
    const close = dialog.getByRole('button', { name: '종결' });
    fireEvent.click(close);
    const covered = dialog.getByRole('checkbox', {
      name: /직접 알림이나 홈페이지 게시로 알렸습니다/,
    });
    expect(
      dialog.getByText('이메일 통지 기록이 없는 유출 대상에게 알렸는지 확인해 주세요.'),
    ).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(covered);
    });
    expect(backend.count(CLOSE)).toBe(0);

    fireEvent.click(covered);
    fireEvent.click(close);
    const message = await dialog.findByText('늦어진 사유를 입력해 주세요(서버).');
    await waitFor(() => {
      expect(document.activeElement?.getAttribute('aria-describedby')).toContain(
        message.closest('[id]')?.id,
      );
    });
    fireEvent.change(document.activeElement as HTMLTextAreaElement, {
      target: { value: '연락처 확인에 시간이 걸림' },
    });
    fireEvent.click(close);
    await waitFor(() => {
      expect(backend.count(CLOSE)).toBe(2);
    });
    expect(backend.bodyOf(CLOSE)).toEqual({
      mitigation: '첨부파일을 비공개로 바꿈',
      lateReason: '연락처 확인에 시간이 걸림',
      failedMailCount: 0,
      noticeCoverageConfirmed: true,
      version: 3,
    });
    expect(await screen.findByRole('button', { name: '사고 종결 취소' })).toBeDefined();
  });

  it('유출 가능성 사고를 유출로 바꾸면 확인한 일시를 받고, 유출되지 않은 것을 확인했을 때의 통지도 안내한다', async () => {
    const current = incident({ kind: 'POSSIBILITY', externalIntrusion: 'NO' });
    const backend = createBackend({
      ...detailRoutes(() => current),
      [UPDATE]: () => json(200, { ...current, kind: 'BREACH', version: 4 }),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(
      screen.getByText(/유출 가능성을 알린 정보주체에게 그 사실을 바로 알립니다/),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '사고 정보 수정' }));
    expect(screen.queryByRole('group', { name: /^유출을 확인한 일시/ })).toBeNull();
    fireEvent.click(
      within(screen.getByRole('radiogroup', { name: /^사고의 종류/ })).getByRole('radio', {
        name: '유출',
      }),
    );
    fireEvent.click(screen.getByRole('button', { name: '사고 정보 저장' }));
    const confirmed = within(screen.getByRole('group', { name: /^유출을 확인한 일시/ }));
    expect(confirmed.getByText('날짜를 입력해 주세요.')).toBeDefined();
    expect(backend.count(UPDATE)).toBe(0);
    fillDateTime(screen, /^유출을 확인한 일시/, '2020-03-02T12:00');
    fireEvent.click(screen.getByRole('button', { name: '사고 정보 저장' }));
    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      kind: 'BREACH',
      breachConfirmedAt: '2020-03-02T03:00:00.000Z',
    });
  });

  it('유출 가능성을 알린 뒤 유출을 확인했으면 그때부터의 기한을 따로 보이고, 유출 통지 전에는 종결하지 못한다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['FORM_SUBMITTERS'],
          notices: [notice({ kind: 'POSSIBILITY', unknownContactCount: 0 })],
          breachConfirmedAt: '2020-03-03T00:00:00Z',
          breachNoticeDeadline: '2020-03-06T00:00:00Z',
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(clock('notice')?.dataset['state']).toBe('done');
    expect(clock('breach')?.dataset['state']).toBe('overdue');
    expect(clock('breach')?.textContent).toContain('유출을 확인한 때부터 72시간');
    expect(blockers()).toEqual([expect.stringMatching(/유출 통지를 해야 합니다/)]);
  });

  it('이메일이 한 통도 전송되지 않은 통지는 알린 것으로 세지 않는다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['FORM_SUBMITTERS'],
          notices: [notice({ unknownContactCount: 0, mail: { pending: 0, sent: 0, failed: 12 } })],
          untoldFailedMails: 12,
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    // 통지 표에 기록이 있으므로 기록이 없다고 하지 않는다
    expect(
      screen.getByText(/^폼 제출자.*에게 이메일을 보냈지만 한 통도 전송되지 않았으므로/),
    ).toBeDefined();
    expect(screen.queryByText(/이메일 통지 기록이 없습니다/)).toBeNull();
    expect(clock('notice')?.dataset['state']).toBe('overdue');
    expect(screen.getByText('전송 실패 12통', { exact: false })).toBeDefined();
    expect(screen.getByText(/이메일 12통을 끝내 전송하지 못했습니다/).textContent).toMatch(
      /이미 전송된 사람에게도 한 번 더 전송됩니다\.$/,
    );
    expect(blockers()).toEqual([expect.stringMatching(/한 통도 전송되지 않았습니다/)]);
  });

  it('유출되지 않음 통지가 실패했으면 다시 보낼 때 이미 전송된 사람을 제외한다고 알린다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['FORM_SUBMITTERS'],
          notices: [
            notice({
              kind: 'NOT_LEAKED',
              unknownContactCount: 0,
              mail: { pending: 0, sent: 9, failed: 2 },
            }),
          ],
          untoldFailedMails: 2,
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    const text = screen.getByText(/이메일 2통을 끝내 전송하지 못했습니다/).textContent;
    expect(text).toContain('이미 전송된 사람은 제외하고 전송합니다');
    expect(text).not.toContain('한 번 더 전송됩니다');
  });

  const directly = (id: number, variant: string, audience: string) =>
    notice({
      id,
      channel: 'MANUAL',
      manualMethod: '전화',
      audience,
      variant,
      recipientCount: 1,
      unknownContactCount: null,
      mail: null,
    });
  /** 회원 2통과 폼 제출자 1통이 실패했고 회원 한 명에게만 직접 알린 사고 */
  const partlyTold = () =>
    reported({
      affectedGroups: ['MEMBERS', 'FORM_SUBMITTERS', 'ADMINS'],
      notices: [
        notice({
          channel: 'member-mail',
          audience: '모든 회원',
          mail: { pending: 0, sent: 1, failed: 2 },
        }),
        notice({ id: 2, mail: { pending: 0, sent: 0, failed: 1 } }),
        directly(3, 'MEMBERS', '회원'),
      ],
      untoldFailedMails: 3,
    });

  it('이메일이 모두 실패한 대상과 통지 기록이 없는 대상을 나누어 적는다', async () => {
    const backend = createBackend(detailRoutes(partlyTold));
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.getByText(/이메일 3통을 끝내 전송하지 못했습니다/).textContent).toContain(
      '그 이메일을 받을 정보주체 모두에게 다른 방법으로 알린 기록이 아직 없습니다',
    );
    expect(
      screen.getByText(/^폼 제출자.*에게 이메일을 보냈지만 한 통도 전송되지 않았습니다/)
        .textContent,
    ).not.toContain('관리자');
    expect(screen.getByText(/^관리자에게 보낸 이메일 통지 기록이 없습니다/)).toBeDefined();
  });

  /** 직접 알린 기록이 있는 사고의 종결 창을 열고 확인하지 않은 채 종결을 누른다 */
  const closeUnconfirmed = async (current: PrivacyIncident) => {
    const backend = createBackend({
      ...detailRoutes(() => current),
      [CLOSE]: () => json(200, { ...current, status: 'CLOSED', version: 4 }),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '사고 종결' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '사고 종결' }));
    fireEvent.change(dialog.getByLabelText(/^피해.*조치/, { selector: 'textarea' }), {
      target: { value: '첨부파일을 비공개로 바꿈' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '종결' }));
    expect(backend.count(CLOSE)).toBe(0);
    return { backend, dialog };
  };

  it('종결 창도 이메일이 모두 실패한 대상과 통지 기록이 없는 대상을 나누어 적고, 확인란은 둘을 모두 가리킨다', async () => {
    const { backend, dialog } = await closeUnconfirmed(partlyTold());
    expect(dialog.getByText(/^관리자에게 보낸 이메일 통지 기록이 없습니다/)).toBeDefined();
    expect(
      dialog.getByText(/^폼 제출자.*에게 이메일을 보냈지만 한 통도 전송되지 않았습니다/)
        .textContent,
    ).not.toContain('관리자');
    expect(
      dialog.getByText(
        '이메일 통지 기록이 없는 유출 대상과 이메일 전송에 실패한 사람에게 알렸는지 확인해 주세요.',
      ),
    ).toBeDefined();
    fireEvent.click(
      dialog.getByRole('checkbox', {
        name: /^이메일 통지 기록이 없는 유출 대상과 이메일 전송에 실패한 사람에게도/,
      }),
    );
    fireEvent.click(dialog.getByRole('button', { name: '종결' }));
    await waitFor(() => {
      expect(backend.count(CLOSE)).toBe(1);
    });
    expect(backend.bodyOf(CLOSE)).toMatchObject({
      noticeCoverageConfirmed: true,
      failedMailCount: 3,
    });
  });

  it('이메일이 모두 실패한 대상만 남았으면 종결 창이 통지 기록이 없다고 하지 않고 확인은 그대로 받는다', async () => {
    const { dialog } = await closeUnconfirmed({
      ...partlyTold(),
      affectedGroups: ['MEMBERS', 'FORM_SUBMITTERS'],
    });
    expect(dialog.queryByText(/통지 기록이 없/)).toBeNull();
    expect(dialog.getByText('이메일 전송에 실패한 사람에게 알렸는지 확인해 주세요.')).toBeDefined();
    expect(
      dialog.getByRole('checkbox', { name: /^이메일 전송에 실패한 사람에게도 다른 방법으로/ }),
    ).toBeDefined();
  });

  it('받지 못한 사람에게 직접 알린 기록이 다 있으면 전송하지 못한 수는 표에 남기고 직접 알리라는 안내는 거둔다', async () => {
    const before = partlyTold();
    const backend = createBackend(
      detailRoutes(() => ({
        ...before,
        notices: [
          ...before.notices,
          directly(4, 'MEMBERS', '회원'),
          directly(5, 'FORM_SUBMITTERS', '폼 제출자'),
        ],
        untoldFailedMails: 0,
      })),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.getByText(/전송하지 못한 이메일이 3통 있습니다/)).toBeDefined();
    expect(screen.queryByText(/끝내 전송하지 못했습니다/)).toBeNull();
    expect(screen.queryByText(/한 통도 전송되지 않았습니다/)).toBeNull();
    expect(screen.getByText(/^관리자에게 보낸 이메일 통지 기록이 없습니다/)).toBeDefined();
  });

  it('첫 통지 기한은 통지 기록이 없는 대상과 이메일이 한 통도 전송되지 않은 대상을 나누어 보인다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['MEMBERS', 'FORM_SUBMITTERS', 'ADMINS'],
          notices: [
            notice({ channel: 'member-mail', audience: '모든 회원', unknownContactCount: 0 }),
            notice({ id: 2, unknownContactCount: 0, mail: { pending: 0, sent: 0, failed: 1 } }),
          ],
          untoldFailedMails: 1,
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    await waitFor(() => {
      expect(clock('notice')?.textContent).toMatch(
        /통지 기록이 없는 유출 대상: 관리자 · 보낸 이메일이 한 통도 전송되지 않은 유출 대상: 폼 제출자/,
      );
    });
  });

  it('일부가 전송되지 않았으면 그 사람에게도 알렸다고 확인해야 종결한다', async () => {
    const current = reported({
      affectedGroups: ['FORM_SUBMITTERS'],
      notices: [notice({ unknownContactCount: 0, mail: { pending: 1, sent: 9, failed: 2 } })],
    });
    const backend = createBackend({
      ...detailRoutes(() => current),
      [CLOSE]: () => json(200, { ...current, status: 'CLOSED', version: 4 }),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.getByText(/전송 중 1통 · 전송됨 9통 · 전송 실패 2통/)).toBeDefined();
    expect(screen.getByRole('button', { name: '전송 결과 새로 고침' })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '사고 종결' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '사고 종결' }));
    fireEvent.change(dialog.getByLabelText(/^피해.*조치/, { selector: 'textarea' }), {
      target: { value: '첨부파일을 비공개로 바꿈' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '종결' }));
    expect(dialog.getByText('이메일 전송에 실패한 사람에게 알렸는지 확인해 주세요.')).toBeDefined();
    expect(
      dialog.getByText(/전송 중인 것이 1통 있습니다\. 종결해도 전송은 계속되고/),
    ).toBeDefined();
    expect(backend.count(CLOSE)).toBe(0);
    fireEvent.click(
      dialog.getByRole('checkbox', { name: /^이메일 전송에 실패한 사람에게도 다른 방법으로/ }),
    );
    fireEvent.click(dialog.getByRole('button', { name: '종결' }));
    await waitFor(() => {
      expect(backend.count(CLOSE)).toBe(1);
    });
    expect(backend.bodyOf(CLOSE)).toMatchObject({
      noticeCoverageConfirmed: true,
      failedMailCount: 2,
    });
  });

  it('종결한 뒤에 이메일이 전송에 실패했으면 종결을 취소하고 직접 알리라고 알리고, 확인을 마친 실패만 있으면 알리지 않는다', async () => {
    let untoldFailedMails = 2;
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          status: 'CLOSED',
          closedAt: '2020-03-05T00:00:00Z',
          affectedGroups: ['FORM_SUBMITTERS'],
          notices: [notice({ unknownContactCount: 0, mail: { pending: 0, sent: 10, failed: 2 } })],
          untoldFailedMails,
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(
      screen.getByText(/종결할 때 전송 중이던 이메일 2통을 끝내 전송하지 못했습니다/).textContent,
    ).toMatch(/그 정보주체에게 문자·전화·서면으로 직접 알리고/);

    untoldFailedMails = 0;
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.queryByText(/종결할 때 전송 중이던 이메일/)).toBeNull();
  });

  it('전송에 실패한 통지에서 전송하지 못한 사람의 이메일과 기록을 보이고, 회원과 제출의 상세 화면으로 잇는다', async () => {
    const backend = createBackend({
      ...detailRoutes(() =>
        reported({
          notices: [notice({ unknownContactCount: 0, mail: { pending: 0, sent: 9, failed: 3 } })],
        }),
      ),
      [ME]: () =>
        json(200, {
          ...superAdmin(),
          permissions: ['members:VIEW'],
        }),
      [FAILED]: () =>
        json(200, {
          forgotten: false,
          unmatched: 1,
          people: {
            items: [
              {
                email: 'first-0199@example.com',
                addressChanged: false,
                recordCount: 22,
                records: [failedRecord('form-submission', 31, '문의하기', 'contact')],
              },
              {
                email: 'moved-0199@example.com',
                addressChanged: true,
                recordCount: 1,
                records: [failedRecord('comment', 5, '손님', null)],
              },
              {
                email: 'member-0199@example.com',
                addressChanged: false,
                recordCount: 1,
                records: [failedRecord('member', 9, '가상회원', null)],
              },
            ],
            page: 1,
            size: 20,
            totalItems: 3,
            totalPages: 1,
          },
        }),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    // 대상의 수를 전송된 수로 읽지 않게 실패한 수를 함께 보인다
    expect(
      screen.getByText(/통지 대상은 12명이고, 그 가운데 .*전송하지 못한 이메일이 3통/),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /^전송하지 못한 사람 보기/ }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '통지 이메일을 전송하지 못한 사람' }),
    );
    expect(await dialog.findByText('first-0199@example.com')).toBeDefined();
    expect(
      dialog.getByText(/이 가운데 다른 방법으로도 알리지 않은 정보주체에게는 통지한 것이 아니므로/),
    ).toBeDefined();
    expect(
      dialog.getByRole('link', { name: '문의하기 제출 31번(2026. 1. 2.)' }).getAttribute('href'),
    ).toMatch(/\/forms\/contact\/31$/);
    expect(dialog.getByText('그 밖에 21건')).toBeDefined();
    expect(
      dialog.getByRole('link', { name: '회원 가상회원(회원 번호 9)' }).getAttribute('href'),
    ).toMatch(/\/members\/9$/);
    expect(dialog.getByText('비회원 댓글 5번, 작성자 손님(2026. 1. 2.)')).toBeDefined();
    expect(dialog.getByText('통지 뒤에 이메일 변경됨')).toBeDefined();
    expect(dialog.getByText(/1통은 받을 사람을 확정할 수 없습니다/).textContent).toMatch(
      /그 사람에게 전송됐는지는 알 수 없으므로 함께 알려 주세요\.$/,
    );
    expect(dialog.queryByText(/종결한 사고에는 기록할 수 없습니다/)).toBeNull();
  });

  it('같은 때 여러 대상에게 보낸 통지의 버튼은 받는 대상으로 구분된다', async () => {
    const mail = { pending: 0, sent: 9, failed: 1 };
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          notices: [
            notice({ id: 1, channel: 'form-mail', audience: '문의하기', mail }),
            notice({ id: 2, channel: 'comment-mail', audience: '비회원 댓글', mail }),
          ],
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    const buttons = screen.getAllByRole('button', { name: /^전송하지 못한 사람 보기/ });
    const names = buttons.map((button) => button.textContent.replace(/\s+/g, ' '));
    expect(new Set(names).size).toBe(2);
    expect(names[0]).toMatch(/문의하기\)$/);
    expect(names[1]).toMatch(/비회원 댓글\)$/);
    const contents = [...document.querySelectorAll('summary')]
      .map((summary) => summary.textContent)
      .filter((text) => text.startsWith('알린 글 보기'));
    expect(new Set(contents).size).toBe(2);
    expect(contents[0]).toMatch(/^알린 글 보기 \(.+, 폼 제출자에게 이메일, 문의하기\)$/);
  });

  it('본인 확인을 취소하면 권한이 없다고 하지 않고 다시 시도하게 한다', async () => {
    let verified = false;
    const backend = createBackend({
      ...detailRoutes(() =>
        reported({ notices: [notice({ mail: { pending: 0, sent: 9, failed: 1 } })] }),
      ),
      [FAILED]: () =>
        verified
          ? json(200, {
              forgotten: false,
              unmatched: 0,
              people: {
                items: [
                  {
                    email: 'first-0199@example.com',
                    addressChanged: false,
                    recordCount: 1,
                    records: [failedRecord('comment', 5, '손님', null)],
                  },
                ],
                page: 1,
                size: 20,
                totalItems: 1,
                totalPages: 1,
              },
            })
          : problem(403, 'reauth-required'),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: /^전송하지 못한 사람 보기/ }));
    const reauth = await screen.findByRole('dialog', { name: /본인 확인/ });
    fireEvent.click(within(reauth).getByRole('button', { name: '취소' }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '통지 이메일을 전송하지 못한 사람' }),
    );
    expect(await dialog.findByText(/본인 확인을 해야 볼 수 있습니다/)).toBeDefined();
    expect(dialog.queryByText(/권한이 없습니다/)).toBeNull();
    verified = true;
    const retry = dialog.getByRole('button', { name: '다시 시도' });
    retry.focus();
    fireEvent.click(retry);
    expect(await dialog.findByText('first-0199@example.com')).toBeDefined();
    // [다시 시도]가 사라져도 초점이 대화상자에 남아 Esc로 닫힌다
    const box = screen.getByRole('dialog', { name: '통지 이메일을 전송하지 못한 사람' });
    expect(document.activeElement).toBe(box);
    fireEvent.keyDown(box, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('전송 결과를 새로 고치면 결과를 알리고, 전송이 끝나 버튼이 사라지면 초점이 결과로 온다', async () => {
    let mail = { pending: 4, sent: 8, failed: 0 };
    const backend = createBackend(
      detailRoutes(() => reported({ notices: [notice({ unknownContactCount: 0, mail })] })),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    const refresh = screen.getByRole('button', { name: '전송 결과 새로 고침' });
    refresh.focus();
    fireEvent.click(refresh);
    expect(await screen.findByText(/이메일 4통이 아직 전송 중입니다/)).toBeDefined();
    expect(document.activeElement).toBe(refresh);

    mail = { pending: 0, sent: 12, failed: 0 };
    fireEvent.click(refresh);
    await waitFor(() => {
      expect(document.activeElement?.textContent).toMatch(/이메일의 전송이 모두 끝났습니다/);
    });
    expect(screen.queryByRole('button', { name: '전송 결과 새로 고침' })).toBeNull();
  });

  it('이메일을 보낸 지 30일이 지났으면 누구인지 알 수 없다고 알리고 할 수 있는 일을 적는다', async () => {
    const backend = createBackend({
      ...detailRoutes(() =>
        reported({
          status: 'CLOSED',
          closedAt: '2020-03-05T00:00:00Z',
          notices: [notice({ mail: { pending: 0, sent: 9, failed: 3 } })],
        }),
      ),
      [FAILED]: () =>
        json(200, {
          forgotten: true,
          unmatched: 0,
          people: { items: [], page: 1, size: 20, totalItems: 0, totalPages: 0 },
        }),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: /^전송하지 못한 사람 보기/ }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '통지 이메일을 전송하지 못한 사람' }),
    );
    expect(
      (await dialog.findByText(/30일이 지나 누구에게 전송하지 못했는지 이제 알 수 없습니다/))
        .textContent,
    ).toMatch(/홈페이지에 30일 이상 게시해 알려 주세요\. 이메일을 같은 대상에게 다시 보내도/);
    expect(dialog.getByText(/먼저 종결을 취소한 뒤 기록하고/)).toBeDefined();
    expect(dialog.queryByRole('table')).toBeNull();
  });

  it('종결한 사고의 이메일이 전송 중이면 종결을 취소한 뒤 기록하라고 알린다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          status: 'CLOSED',
          closedAt: '2020-03-05T00:00:00Z',
          notices: [notice({ mail: { pending: 4, sent: 8, failed: 0 } })],
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.getByText(/아직 전송 중인 것이 4통 있습니다/).textContent).toMatch(
      /종결을 취소한 뒤, 아직 받지 못한 정보주체에게 문자·전화·서면으로 직접 알리고/,
    );
  });

  it('사고 목록에 이메일 전송에 실패한 사고와 전송 중인 사고를 글자로 표시한다', async () => {
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LIST]: () =>
        json(200, {
          items: [
            incident({ id: 7, title: '실패한 사고', notices: [notice()], untoldFailedMails: 2 }),
            incident({
              id: 8,
              title: '전송 중인 사고',
              notices: [notice({ mail: { pending: 3, sent: 9, failed: 0 } })],
            }),
            incident({ id: 9, title: '모두 전송된 사고', notices: [notice()] }),
          ],
          page: 1,
          size: 20,
          totalItems: 3,
          totalPages: 1,
        }),
    });
    mountApp(backend.client, '/privacy-incidents');
    const row = async (name: RegExp) => (await screen.findByRole('row', { name })).textContent;
    expect(await row(/실패한 사고/)).toContain('이메일 전송 실패 2통');
    expect(await row(/전송 중인 사고/)).toContain('이메일 전송 중 3통');
    expect(await row(/모두 전송된 사고/)).not.toContain('이메일 전송');
  });

  it('유출 가능성을 알린 사람 가운데 결과를 받지 못한 사람이 있으면 완료로 보이지 않고, 몇 명인지 알리며 종결할 때 확인받는다', async () => {
    const current = reported({
      affectedGroups: ['FORM_SUBMITTERS'],
      breachConfirmedAt: '2020-03-03T00:00:00Z',
      breachNoticeDeadline: '2020-03-06T00:00:00Z',
      notices: [
        notice({
          kind: 'POSSIBILITY',
          unknownContactCount: 0,
          people: { firstNoticed: 12, firstBreachNoticed: 0 },
        }),
        notice({
          id: 2,
          unknownContactCount: 0,
          recipientCount: 5,
          people: { firstNoticed: 0, firstBreachNoticed: 5 },
        }),
      ],
    });
    const backend = createBackend({
      ...detailRoutes(() => current),
      [CLOSE]: () => json(200, { ...current, status: 'CLOSED', version: 4 }),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(clock('breach')?.dataset['state']).not.toBe('done');
    expect(screen.getByText(/가운데 7명에게 아직 결과를 알리지 않았습니다/)).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '사고 종결' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '사고 종결' }));
    fireEvent.change(dialog.getByLabelText(/^피해.*조치/, { selector: 'textarea' }), {
      target: { value: '첨부파일을 비공개로 바꿈' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '종결' }));
    expect(backend.count(CLOSE)).toBe(0);
    fireEvent.click(dialog.getByRole('checkbox', { name: /모두에게 결과\(유출 통지나/ }));
    fireEvent.click(dialog.getByRole('button', { name: '종결' }));
    await waitFor(() => {
      expect(backend.bodyOf(CLOSE)).toMatchObject({ possibilityResultConfirmed: true });
    });
  });

  it('결과를 홈페이지 게시로 알렸으면 이메일로 받지 못한 사람 수를 그대로 보이되 완료나 기한 지남으로 단정하지 않는다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['FORM_SUBMITTERS'],
          breachConfirmedAt: '2020-03-03T00:00:00Z',
          breachNoticeDeadline: '2020-03-06T00:00:00Z',
          notices: [
            notice({
              kind: 'POSSIBILITY',
              unknownContactCount: 0,
              people: { firstNoticed: 12, firstBreachNoticed: 0 },
            }),
            notice({
              id: 2,
              channel: 'POSTING',
              unknownContactCount: null,
              recipientCount: null,
              people: null,
              mail: null,
            }),
          ],
        }),
      ),
    );

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');

    expect(clock('breach')?.dataset['state']).toBe('recorded');
    expect(clock('breach')?.textContent).toMatch(/12명에게는 이메일로 결과를 알린 기록이 없습니다/);
    expect(screen.getByText(/이미 알렸으면 따로 할 일은 없습니다/)).toBeDefined();
  });

  it('"신고 대상 아님"으로 기록한 뒤 신고 대상이 되면 이유와 할 일을 알리고, 신고하기 전에는 종결하지 못한다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          affectedGroups: ['FORM_SUBMITTERS'],
          reportStatus: 'NOT_REQUIRED',
          reportedAt: null,
          reportNote: '40명이라 대상이 아님',
          reportRequired: true,
          notices: [
            notice({
              unknownContactCount: 0,
              recipientCount: 1500,
              people: { firstNoticed: 1500, firstBreachNoticed: 1500 },
            }),
          ],
        }),
      ),
    );

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');

    expect(clock('report')?.dataset['state']).toBe('overdue');
    expect(clock('report')?.textContent).toMatch(/지금은 신고 대상입니다/);
    expect(clock('report')?.querySelector('a')).not.toBeNull();
    expect(screen.getByText('신고 대상이 되었습니다')).toBeDefined();
    expect(
      screen.getByText(/신고해야 하는데 "신고 대상 아님"으로 기록되어 있습니다/),
    ).toBeDefined();
  });

  it('유출 가능성만 있는 동안에는 신고하지 않아도 종결할 수 있고, 유출을 확인하면 그때부터 72시간 안에 신고한다고 알린다', async () => {
    const backend = createBackend(
      detailRoutes(() =>
        reported({
          kind: 'POSSIBILITY',
          affectedGroups: ['FORM_SUBMITTERS'],
          reportStatus: 'PENDING',
          reportedAt: null,
          reportDeadline: null,
          reportRequired: false,
          notices: [notice({ kind: 'POSSIBILITY', unknownContactCount: 0 })],
        }),
      ),
    );
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(clock('report')?.textContent).toMatch(/신고 의무가 없습니다.*확인한 때부터 72시간 안에/);
    expect(clock('report')?.dataset['state']).not.toBe('overdue');
    expect(screen.getByRole('button', { name: '사고 종결' })).toBeDefined();
  });

  it('사고 종결의 조치 내역을 입력하다 닫으면 묻는다', async () => {
    const closable = reported({
      notices: [
        notice({ unknownContactCount: 0 }),
        notice({ id: 2, channel: 'MANUAL', recipientCount: null, unknownContactCount: null }),
      ],
    });
    const backend = createBackend(detailRoutes(() => closable));
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    await expectCloseGuarded({
      name: '사고 종결',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '사고 종결' }));
      },
      field: (dialog) => dialog.getByLabelText(/^피해.*조치/, { selector: 'textarea' }),
      value: '첨부파일을 비공개로 바꿈',
    });
  });

  it('입력한 내용을 두고 닫을지 묻는 동안에는 Enter로 기록되지 않고, Esc는 계속 입력이다', async () => {
    const RECORD = 'POST /api/admin/privacy-incidents/7/notices';
    const backend = createBackend(detailRoutes(() => reported()));
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '직접 알림 기록' }));
    const element = await screen.findByRole('dialog', { name: '직접 알림 기록' });
    const dialog = within(element);
    const method = dialog.getByRole('textbox', { name: /^알린 방법/ });
    fireEvent.change(method, { target: { value: '전화' } });
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    const keep = await dialog.findByRole('button', { name: '계속 입력' });
    fireEvent.submit(element.querySelector('form')!);
    expect(dialog.queryByText('날짜를 입력해 주세요.')).toBeNull();
    expect(backend.count(RECORD)).toBe(0);
    fireEvent.keyDown(keep, { key: 'Escape' });
    expect(await dialog.findByRole('button', { name: '취소' })).toBeDefined();
    expect((method as HTMLInputElement).value).toBe('전화');
  });

  it.each([
    { edit: '사고 정보 수정', save: '사고 정보 저장', role: 'textbox', name: /^사고 이름/ },
    { edit: '신고 기록 수정', save: '신고 기록 저장', role: 'radio', name: /^신고함/ },
  ])(
    '[$edit]의 [취소]는 입력한 내용이 있을 때만 묻고, 닫으면 연 버튼으로 초점이 돌아간다',
    async (part) => {
      const backend = createBackend(detailRoutes(() => incident()));
      mountApp(backend.client, '/privacy-incidents/7');
      await heading('문의 첨부파일 공개 설정 오류');
      const opener = () => screen.getByRole('button', { name: part.edit });
      // 신고 기록에는 같은 이름의 선택지가 신고처마다 있다: 첫 칸이면 된다
      const input = () =>
        screen.getAllByRole<HTMLInputElement>(part.role, {
          name: part.name,
        })[0] as HTMLInputElement;
      const content = () => (part.role === 'radio' ? String(input().checked) : input().value);
      const enter = () => {
        if (part.role === 'radio') fireEvent.click(input());
        else fireEvent.change(input(), { target: { value: '입력하던 내용' } });
      };
      const press = (name: string) => {
        const button = screen.getByRole('button', { name });
        button.focus();
        fireEvent.click(button);
      };
      const answer = async (name: '계속 입력' | '저장하지 않고 닫기') => {
        fireEvent.click(within(await formLeaveQuestion()).getByRole('button', { name }));
        await waitFor(() => {
          expect(screen.queryByRole('alertdialog')).toBeNull();
        });
      };
      const closed = async () => {
        expect(screen.queryByRole('button', { name: part.save })).toBeNull();
        await waitFor(() => {
          expect(document.activeElement).toBe(opener());
        });
      };

      press(part.edit);
      const initial = content();
      press('취소');
      expect(screen.queryByRole('alertdialog')).toBeNull();
      await closed();

      press(part.edit);
      enter();
      const entered = content();
      expect(entered).not.toBe(initial);
      press('취소');
      await answer('계속 입력');
      expect(content()).toBe(entered);
      press('취소');
      await answer('저장하지 않고 닫기');
      await closed();

      // 다시 연 폼은 손대지 않은 처음 상태다
      press(part.edit);
      expect(content()).toBe(initial);
      press('취소');
      expect(screen.queryByRole('alertdialog')).toBeNull();
      expect(backend.count(UPDATE)).toBe(0);
    },
  );

  it('종결한 사고는 확인을 거쳐 다시 열고, 열면 통지를 다시 더할 수 있다', async () => {
    let current = reported({ status: 'CLOSED', closedAt: '2020-03-05T00:00:00Z', version: 5 });
    const backend = createBackend({
      ...detailRoutes(() => current),
      [REOPEN]: () => {
        current = { ...current, status: 'OPEN', closedAt: null, version: 6 };
        return json(200, current);
      },
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    expect(screen.queryByRole('button', { name: '직접 알림 기록' })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '사고 종결 취소' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '사고 종결 취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '종결 취소' }));
    expect(await screen.findByText('사고의 종결을 취소했습니다.')).toBeDefined();
    expect(backend.bodyOf(REOPEN)).toEqual({ version: 5 });
    expect(screen.getByRole('button', { name: '직접 알림 기록' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '사고 종결 취소' })).toBeNull();
  });

  it('사고 정보를 저장하지 못하면 떠나기 전에 계속 묻는다', async () => {
    const backend = createBackend({
      ...detailRoutes(() => incident()),
      [UPDATE]: () => problem(409, 'conflict'),
    });
    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '사고 정보 수정' }));
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByRole('textbox', { name: /^사고 이름/ }), {
      target: { value: '고친 이름' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(screen.getByRole('button', { name: '사고 정보 저장' }));
    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    await screen.findByText(/detail of conflict/);
    expect(asksBeforeUnload()).toBe(true);
  });

  it('신고 기록을 고치면 사고의 다른 값과 버전을 함께 보낸다', async () => {
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: () => json(200, channels),
      ...noDraft(),
      [UPDATE]: () => json(200, incident({ reportStatus: 'REPORTED', version: 4 })),
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '신고 기록 수정' }));
    // 외부 접근이면 "신고 대상 아님"은 고를 수 없고 침해사고 신고를 묻는다
    expect(
      screen
        .getByRole<HTMLInputElement>('radio', { name: /^신고 대상 아님/ })
        .getAttribute('aria-disabled'),
    ).toBe('true');
    expect(screen.getByRole('radiogroup', { name: /^침해사고 신고/ })).toBeDefined();
    // 신고와 따로 이용자에게도 알린다는 것을 그 자리에서 근거와 함께 안내한다 (정보통신망법 제48조의3 ④, 시행령 제58조의9)
    const userNotice = document.querySelector('[data-kasl-incident-user-notice]');
    expect(userNotice?.textContent).toMatch(/지체 없이 이용자에게도 알립니다/);
    expect(userNotice?.textContent).toContain('홈페이지에 30일 이상 게시');
    expect(
      screen.getByRole('button', { name: '침해사고의 이용자 통지의 관련 법령' }),
    ).toBeDefined();
    expect(screen.getByRole('button', { name: '침해사고의 이용자 통지 도움말' })).toBeDefined();
    // 신고할 사이트를 새 창 링크로 안내한다(기한 옆에도 같은 링크가 있다)
    for (const [name, href] of [
      ['개인정보 포털(privacy.go.kr) (새 창)', 'https://www.privacy.go.kr'],
      ['보호나라(boho.or.kr) (새 창)', 'https://www.boho.or.kr'],
    ] as const) {
      const links = screen.getAllByRole('link', { name });
      expect(links).toHaveLength(2);
      for (const link of links) {
        expect(link.getAttribute('href')).toBe(href);
        expect(link.getAttribute('target')).toBe('_blank');
      }
    }
    expect(
      screen.getByRole('button', { name: '개인정보 유출을 신고할 사이트 도움말' }),
    ).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    const report = within(screen.getByRole('radiogroup', { name: /^개인정보보호위원회 신고/ }));
    fireEvent.click(report.getByRole('radio', { name: /^신고함/ }));
    fillDateTime(screen, /^신고 일시/, '2020-03-01T12:00');
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '신고 기록 저장' }));

    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      title: '문의 첨부파일 공개 설정 오류',
      reportStatus: 'REPORTED',
      reportedAt: '2020-03-01T03:00:00.000Z',
      intrusionReportStatus: 'PENDING',
      version: 3,
    });
    await waitFor(() => {
      expect(asksBeforeUnload()).toBe(false);
    });
  });

  it('홈페이지 게시는 30일 이상이어야 기록하고, 통지문의 게시문을 그 버전으로 함께 남긴다 (시행령 제39조 ③)', async () => {
    const drafts = written();
    drafts.change('posting');
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: () => json(200, channels),
      ...drafts.routes,
      [NOTICES]: () => json(200, incident({ notices: [notice({ channel: 'POSTING' })] })),
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '홈페이지 게시 기록' }));
    const dialog = within(await screen.findByRole('dialog'));
    // 기본값 없이 고른다
    expect(dialog.queryAllByRole('radio', { checked: true })).toHaveLength(0);
    fireEvent.click(dialog.getByRole('radio', { name: /^이 화면의 홈페이지 게시문을 게시함/ }));
    fireEvent.change(dialog.getByLabelText(/^게시한 곳/, { selector: 'input, textarea' }), {
      target: { value: 'https://example.org/notice/1' },
    });
    fillDateTime(dialog, /^게시 시작 일시/, '2020-03-02T09:00');
    fireEvent.change(dialog.getByLabelText(/^게시 끝 날짜/, { selector: 'input, textarea' }), {
      target: { value: '2020-03-20' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '홈페이지 게시 기록' }));
    expect(dialog.getByText(/30일 이상 게시해야 합니다/)).toBeDefined();
    expect(backend.count(NOTICES)).toBe(0);

    fireEvent.change(dialog.getByLabelText(/^게시 끝 날짜/, { selector: 'input, textarea' }), {
      target: { value: '2020-04-01' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '홈페이지 게시 기록' }));
    await waitFor(() => {
      expect(backend.count(NOTICES)).toBe(1);
    });
    expect(backend.bodyOf(NOTICES)).toMatchObject({
      source: 'DRAFT',
      draftVersion: drafts.version(),
      channel: 'POSTING',
      postingLocation: 'https://example.org/notice/1',
      noticedAt: '2020-03-02T00:00:00.000Z',
      postingUntil: '2020-04-01',
    });
  });

  it('직접 알림은 실제로 알린 때를 받고, 안 때보다 앞이거나 지금보다 뒤면 기록하지 않는다', async () => {
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: () => json(200, channels),
      ...noDraft(),
      [NOTICES]: () => json(200, incident({ notices: [notice({ channel: 'MANUAL' })] })),
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '직접 알림 기록' }));
    const dialog = within(await screen.findByRole('dialog'));
    // 메일을 보내지 않는 기록이라 이메일의 제목 이야기가 없다
    expect(dialog.queryByText(/이메일의 제목과 머리말/)).toBeNull();
    expect(dialog.queryByText(/쓴 글이 그대로 통지에 들어갑니다/)).toBeNull();
    const fill = (name: RegExp, value: string) => {
      fireEvent.change(dialog.getByLabelText(name, { selector: 'input, textarea' }), {
        target: { value },
      });
    };
    const noticedAt = within(
      dialog.getByRole('group', { name: '통지 일시' }),
    ).getByLabelText<HTMLInputElement>(/^날짜/);
    // 기록하는 지금을 채워 두지 않는다: 그대로 두면 기한을 넘긴 것으로 남는다
    expect(noticedAt.value).toBe('');
    expect(noticedAt.required).toBe(true);
    // 통지문이 없으면 다른 글로 알렸다고만 기록할 수 있고, 그 글의 종류와 전체를 받는다
    expect(
      dialog
        .getByRole('radio', { name: /^이 화면의 통지문으로 알림/ })
        .getAttribute('aria-disabled'),
    ).toBe('true');
    fireEvent.click(dialog.getByRole('radio', { name: /^다른 글로 알림/ }));
    fireEvent.click(dialog.getByRole('radio', { name: /^유출 통지/ }));
    fill(/^알린 방법/, '전화');
    fill(/^알린 글 전체/, '이름이 유출되었습니다.');
    const save = () => {
      fireEvent.click(dialog.getByRole('button', { name: '직접 알림 기록' }));
    };
    const error = '통지 일시는 유출을 알게 된 일시와 지금 사이의 시각으로 입력해 주세요.';
    save();
    expect(dialog.getByText('날짜를 입력해 주세요.')).toBeDefined();
    expect(dialog.getByText('시각을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(noticedAt);

    // 안 때는 한국 시간으로 3월 1일 9시다
    for (const value of ['2020-03-01T08:59', '2999-01-01T00:00']) {
      fillDateTime(dialog, /^통지 일시/, value);
      expect(dialog.queryByText(error)).toBeNull();
      save();
      expect(dialog.getByText(error)).toBeDefined();
    }
    expect(backend.count(NOTICES)).toBe(0);

    fillDateTime(dialog, /^통지 일시/, '2020-03-01T09:00');
    save();
    await waitFor(() => {
      expect(backend.count(NOTICES)).toBe(1);
    });
    expect(backend.bodyOf(NOTICES)).toMatchObject({
      channel: 'MANUAL',
      noticedAt: '2020-03-01T00:00:00.000Z',
      manualMethod: '전화',
      source: 'OTHER',
      kind: 'BREACH',
      text: '이름이 유출되었습니다.',
      version: incident().version,
    });
  });

  it('그사이 사고가 바뀌었으면(409) 입력한 기록을 남긴 채 알리고, 다시 누르면 새 버전으로 기록한다', async () => {
    let current = incident();
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () => json(200, current),
      [CHANNELS]: () => json(200, channels),
      ...noDraft(),
      [NOTICES]: () => {
        current = incident({ version: incident().version + 1, notices: [notice()] });
        return problem(409, 'conflict', { detail: '다른 사람이 먼저 수정했습니다.' });
      },
    });

    mountApp(backend.client, '/privacy-incidents/7');
    await heading('문의 첨부파일 공개 설정 오류');
    fireEvent.click(screen.getByRole('button', { name: '직접 알림 기록' }));
    const dialog = within(await screen.findByRole('dialog'));
    const fill = (name: RegExp, value: string) => {
      fireEvent.change(dialog.getByLabelText(name, { selector: 'input, textarea' }), {
        target: { value },
      });
    };
    fireEvent.click(dialog.getByRole('radio', { name: /^다른 글로 알림/ }));
    fireEvent.click(dialog.getByRole('radio', { name: /^유출 통지/ }));
    fillDateTime(dialog, /^통지 일시/, '2020-03-01T09:00');
    fill(/^알린 방법/, '전화');
    fill(/^알린 글 전체/, '이름이 유출되었습니다.');
    fireEvent.click(dialog.getByRole('button', { name: '직접 알림 기록' }));

    expect(
      await dialog.findByText(
        '다른 사람이 먼저 수정했습니다. 최신 내용을 다시 불러왔습니다. 확인한 뒤 다시 시도해 주세요.',
      ),
    ).toBeDefined();
    expect(
      dialog.getByLabelText<HTMLInputElement>(/^알린 방법/, { selector: 'input, textarea' }).value,
    ).toBe('전화');
    fireEvent.click(dialog.getByRole('button', { name: '직접 알림 기록' }));
    await waitFor(() => {
      expect(backend.count(NOTICES)).toBe(2);
    });
    expect(backend.bodyOf(NOTICES)).toMatchObject({ version: incident().version + 1 });
  });
});

describe('폼 제출자에게 이메일 통지', () => {
  const forms: FormChoice[] = [
    {
      key: 'contact',
      label: '문의하기',
      emailFields: [{ name: 'email', label: '답변 받을 이메일' }],
      fixedField: 'email',
    },
    {
      key: 'recommend',
      label: '추천 신청',
      emailFields: [
        { name: 'applicantEmail', label: '신청인 이메일' },
        { name: 'refereeEmail', label: '추천인 이메일' },
      ],
      fixedField: null,
    },
  ];

  it('이메일 항목이 여럿인 폼은 기본값 없이 고르게 하고, 확인 대화상자에 나갈 이메일을 보인 뒤 보내고 사고로 돌아간다', async () => {
    const drafts = written();
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: () => json(200, channels),
      [FORMS]: () => json(200, forms),
      [FORM_PREVIEW]: () =>
        json(200, {
          submissionCount: 9,
          mailCount: 7,
          unknownContactCount: 1,
          postingMinimumDays: 30,
          notice: drafts.channel('FORM_SUBMITTERS', 7),
        }),
      ...drafts.routes,
      [FORM_SEND]: () => json(200, incident({ notices: [notice()] })),
    });

    mountApp(backend.client, '/privacy-incidents/7/form-notices');
    await heading('폼 제출자에게 이메일 통지');

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.click(screen.getByRole('checkbox', { name: '문의하기' }));
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    expect(
      screen.getByText(/답변을 받을 이메일 항목\(답변 받을 이메일\)으로 보냅니다/),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('checkbox', { name: '추천 신청' }));
    const field = screen.getByRole('radiogroup', {
      name: /추천 신청: 어느 항목이 제출한 본인의 주소인가요/,
    });
    expect(
      within(field)
        .getAllByRole('radio')
        .some((radio) => (radio as HTMLInputElement).checked),
    ).toBe(false);
    expect(
      screen.getByText(/본인이 아닌 주소\(추천인 등\)로 보내면 통지가 아닙니다/),
    ).toBeDefined();
    fireEvent.change(screen.getByLabelText(/^시작 날짜/, { selector: 'input, textarea' }), {
      target: { value: '2020-02-01' },
    });
    fireEvent.change(screen.getByLabelText(/^끝 날짜/, { selector: 'input, textarea' }), {
      target: { value: '2020-02-29' },
    });
    fireEvent.click(screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' }));
    expect(screen.getByText('이 폼에서 통지를 보낼 이메일 항목을 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(within(field).getAllByRole('radio')[0]);
    expect(backend.count(FORM_PREVIEW)).toBe(0);

    fireEvent.click(within(field).getByRole('radio', { name: '신청인 이메일' }));
    fireEvent.click(screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' }));
    const shown = within(await screen.findByRole('group', { name: '받는 사람 수' }));
    expect(
      await shown.findByText(
        '받는 사람은 7명입니다. 같은 이메일 주소로 여러 번 제출한 경우에도 한 통만 전송됩니다.',
      ),
    ).toBeDefined();
    expect(
      shown.getByText(/이메일 주소가 없어 이메일로 알릴 수 없는 사람이 1명 있습니다/),
    ).toBeDefined();
    expect(backend.bodyOf(FORM_PREVIEW)).toEqual({
      forms: [
        { formKey: 'contact', emailField: 'email' },
        { formKey: 'recommend', emailField: 'applicantEmail' },
      ],
      from: '2020-01-31T15:00:00.000Z',
      until: '2020-02-29T15:00:00.000Z',
    });

    // 대상 수와 함께 실제로 나갈 이메일을 보인다. 글은 이 화면에서 고치지 않는다
    const mail = drafts.channel('FORM_SUBMITTERS', 7)?.mail[0]?.preview;
    const panel = document.querySelector('[data-kasl-mail-preview="ready"]');
    expect(panel?.querySelector('[data-kasl-mail-subject]')?.textContent).toBe(mail?.subject);
    expect(panel?.querySelector('[data-kasl-mail-body]')?.textContent).toBe(mail?.text);
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));

    const confirm = await screen.findByRole('alertdialog');
    // 되돌릴 수 없는 일: 처음 초점은 [취소]다
    expect(document.activeElement).toBe(within(confirm).getByRole('button', { name: '취소' }));
    expect(
      within(confirm).getByText('폼 제출자 7명에게 유출 통지의 이메일을 전송합니다.'),
    ).toBeDefined();
    // 확인 대화상자의 글은 미리보기와 같은 값이다
    expect(confirm.querySelector('[data-kasl-mail-body]')?.textContent).toBe(mail?.text);
    fireEvent.click(within(confirm).getByRole('button', { name: '7명에게 전송' }));
    expect(backend.count(FORM_SEND)).toBe(0);
    fireEvent.click(within(confirm).getByRole('checkbox'));
    fireEvent.click(within(confirm).getByRole('button', { name: '7명에게 전송' }));

    await heading('문의 첨부파일 공개 설정 오류');
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(FORM_SEND)).toMatchObject({
      target: { forms: [{ formKey: 'contact' }, { formKey: 'recommend' }] },
      draftVersion: drafts.version(),
      previewHash: drafts.channel('FORM_SUBMITTERS', 7)?.previewHash,
      expectedCounts: [{ locale: 'ko', count: 7 }],
      version: incident().version,
    });
  });
});

describe('사고 목록', () => {
  it('"신고 대상 아님"으로 기록한 뒤 신고 대상이 된 진행 중인 사고는 신고 열에 "신고 대상이 됨"이라고 적는다', async () => {
    const items = [
      incident({ id: 7, title: '바뀐 사고', reportStatus: 'NOT_REQUIRED', reportRequired: true }),
      incident({ id: 8, title: '대상 아님', reportStatus: 'NOT_REQUIRED', reportRequired: false }),
      incident({ id: 9, title: '아직 안 한 사고' }),
    ];
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [LIST]: () => json(200, { items, page: 1, size: 20, totalItems: 3, totalPages: 1 }),
      [PROFILE]: () => json(200, { ...rules, retentionYears: 5 }),
    });
    mountApp(backend.client, '/privacy-incidents');
    const row = async (title: string) =>
      (await screen.findByRole('link', { name: title })).closest('tr')?.textContent;
    expect(await row('바뀐 사고')).toContain('신고 대상이 됨');
    expect(await row('바뀐 사고')).not.toContain('신고 대상 아님');
    expect(await row('대상 아님')).toContain('개인정보보호위원회 신고신고 대상 아님');
    expect(await row('아직 안 한 사고')).toContain('아직 안 함');
  });
});

describe('늦은 응답이 아래 칸을 밀지 않는다', () => {
  it('보관 햇수가 늦게 와도 설명이 늘어 목록을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const profile = heldRoute(() => json(200, { ...rules, retentionYears: 5 }));
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [LIST]: () =>
        json(200, { items: [incident()], page: 1, size: 20, totalItems: 1, totalPages: 1 }),
      [PROFILE]: profile.route,
    });
    mountApp(backend.client, '/privacy-incidents');
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(1);
    });
    await waitFor(() => {
      expect(backend.count(PROFILE)).toBe(1);
    });
    // 목록은 왔지만 보관 햇수를 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(
        screen.getByRole('link', { name: '문의 첨부파일 공개 설정 오류', hidden: true }),
      ).toBeDefined();
    });
    expect(screen.queryByRole('link', { name: '문의 첨부파일 공개 설정 오류' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      profile.release();
      await Promise.resolve();
    });
    await heading('유출 사고 대응');
    // 행 링크가 보일 때 위의 보관 안내는 이미 그려져 있다
    expect(screen.getByRole('link', { name: '문의 첨부파일 공개 설정 오류' })).toBeDefined();
    expect(screen.getByText(/5년이 지나면 자동으로 파기됩니다/)).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('통지 채널이 늦게 와도 채널 목록이 늘어 통지 기록 버튼을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const drafts = written();
    const held = heldRoute(() => json(200, channels));
    const backend = createBackend({
      [PROFILE]: () => json(200, rules),
      [ME]: () => json(200, superAdmin()),
      [LEGAL]: () => legal(),
      [DETAIL]: () => json(200, incident()),
      [CHANNELS]: held.route,
      ...drafts.routes,
    });
    mountApp(backend.client, '/privacy-incidents/7');
    // 채널은 사고가 온 뒤에 묻는다
    await waitFor(() => {
      expect(backend.count(CHANNELS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '직접 알림 기록', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '직접 알림 기록' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    await heading('문의 첨부파일 공개 설정 오류');
    // 버튼이 보일 때 위의 채널 목록은 이미 그려져 있다
    expect(screen.getByRole('button', { name: '직접 알림 기록' })).toBeDefined();
    const links = within(document.querySelector('[data-kasl-incident-channels]') as HTMLElement);
    expect(links.getByRole('link', { name: '폼 제출자에게 이메일' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });
});
