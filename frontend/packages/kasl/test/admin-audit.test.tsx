// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  EMPTY_AUDIT_FILTER,
  auditLogsUrl,
  groupAuditRows,
  sealVerifyOutcome,
} from '../src/admin/audit/audit-api.ts';
import { createApiClient, filenameFromDisposition } from '../src/api/index.ts';
import type { AuditLogItem, ExplanationRequestView } from '../src/api/types.ts';
import {
  ME,
  REAUTH_OPTIONS,
  REAUTH_VERIFY,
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
  publicKey,
  session,
  stubPasskey,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';
import { foundPage, openPicker, pickFrom, searchPicker } from './picker-helpers.ts';
import { unmountAll } from './mounted.ts';

const auditor = () => me({ superAdminFeatures: [{ key: 'audit-log', label: '감사 로그' }] });
const LIST = 'GET /api/admin/audit-logs?page=1&size=50';
const SEALS = 'GET /api/admin/audit-logs/seals';

function row(overrides: Partial<AuditLogItem> = {}): AuditLogItem {
  return {
    id: 100,
    occurredAt: '2026-11-26T15:30:00Z',
    actorType: 'ADMIN',
    actorId: 2,
    actorName: '이글쓴',
    actorLabel: '이글쓴',
    channel: 'UI',
    channelLabel: '관리자 화면',
    action: 'auth.login',
    actionLabel: '로그인',
    targetType: null,
    targetTypeName: null,
    targetId: null,
    targetLabel: null,
    targetName: null,
    targetSelf: false,
    subjectRefs: [],
    subjects: [],
    detail: {},
    reasonText: null,
    details: [],
    ip: '198.51.100.24',
    userAgent: 'Sample/1.0',
    check: { verdict: null, results: 0, openRequests: 0 },
    ...overrides,
  };
}
const subject = (ref: string, name: string | null = null) => {
  const [type = '', id = ''] = ref.split(':');
  return { ref, type, typeName: type === 'member' ? '회원' : '양식 제출', id, name };
};
const listView = (id: number, at: string, refs: string[], more: Partial<AuditLogItem> = {}) =>
  row({
    id,
    occurredAt: at,
    action: 'personal-data.list',
    actionLabel: '개인정보 목록 조회',
    targetType: 'form-contact',
    targetTypeName: '문의 받기',
    subjectRefs: refs,
    subjects: refs.map((ref) => subject(ref)),
    ...more,
  });
const page = (items: AuditLogItem[], totalPages = 1) => ({
  items,
  page: 1,
  size: 50,
  totalItems: totalPages > 1 ? 50 * totalPages : items.length,
  totalPages,
});

/** 찾은 대상 하나. 공지 찾기는 작성자·날짜·상태 없이 준다 */
const targetOf = (id: number, label: string) => ({
  type: 'notice',
  id,
  label,
  author: null,
  date: null,
  status: null,
  detail: null,
});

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

describe('groupAuditRows', () => {
  it('같은 사람이 같은 목록을 5분 안에 넘겨 본 기록을 한 줄로 묶고 정보주체 참조를 겹치지 않게 모은다', () => {
    const rows = groupAuditRows([
      listView(13, '2026-11-26T15:13:00Z', ['s:1', 's:2']),
      listView(12, '2026-11-26T15:11:00Z', ['s:2', 's:3']),
      listView(11, '2026-11-26T15:09:00Z', ['s:4']),
    ]);

    expect(rows).toHaveLength(1);
    expect(rows[0]).toMatchObject({
      count: 3,
      firstAt: '2026-11-26T15:09:00Z',
      subjectRefs: ['s:1', 's:2', 's:3', 's:4'],
    });
    expect(rows[0]?.subjects.map((entry) => entry.ref)).toEqual(['s:1', 's:2', 's:3', 's:4']);
    expect(rows[0]?.item.id).toBe(13);
  });

  it('5분을 넘겼거나 사람·대상·IP가 다르거나 다른 작업이 끼면 묶지 않는다', () => {
    const rows = groupAuditRows([
      listView(20, '2026-11-26T15:30:00Z', ['s:1']),
      listView(19, '2026-11-26T15:24:59Z', ['s:2']),
      listView(18, '2026-11-26T15:24:00Z', ['s:3'], { actorId: 3 }),
      listView(17, '2026-11-26T15:23:00Z', ['s:4'], { actorId: 3, targetType: 'form-feedback' }),
      row({ id: 16, occurredAt: '2026-11-26T15:22:00Z' }),
      listView(15, '2026-11-26T15:21:00Z', ['s:5'], { actorId: 3, targetType: 'form-feedback' }),
      listView(14, '2026-11-26T15:20:00Z', ['s:6'], {
        actorId: 3,
        targetType: 'form-feedback',
        ip: '203.0.113.9',
      }),
    ]);

    expect(rows.map((entry) => [entry.item.id, entry.count])).toEqual([
      [20, 1],
      [19, 1],
      [18, 1],
      [17, 1],
      [16, 1],
      [15, 1],
      [14, 1],
    ]);
  });

  it('시스템이 이어서 남긴 같은 자동 작업은 한 줄로 묶고, IP가 다른 것·사람의 작업·다른 작업·봉인 검증은 묶지 않는다', () => {
    const holiday = (id: number, at: string, more: Partial<AuditLogItem> = {}) =>
      row({
        id,
        occurredAt: at,
        action: 'review.holiday.add',
        actionLabel: '근무 시간 외 판정의 휴일 추가',
        actorType: 'SYSTEM',
        actorId: null,
        actorName: 'holidays',
        actorLabel: '공휴일',
        channel: 'SYSTEM',
        channelLabel: '자동 처리·서버 작업',
        targetType: 'holiday',
        targetTypeName: '휴일',
        targetId: String(id),
        ip: null,
        ...more,
      });
    const seal = (id: number) =>
      holiday(id, '2026-11-26T15:00:00Z', {
        action: 'audit.seal.verify',
        actionLabel: '위·변조 검증',
        detail: { result: 'OK' },
      });
    const rows = groupAuditRows([
      holiday(30, '2026-11-26T15:10:02Z'),
      holiday(29, '2026-11-26T15:10:01Z'),
      holiday(28, '2026-11-26T15:10:00Z'),
      holiday(31, '2026-11-26T15:09:30Z', { ip: '198.51.100.77' }),
      holiday(27, '2026-11-26T15:09:00Z', { actorType: 'ADMIN', actorId: 1 }),
      holiday(26, '2026-11-26T15:08:00Z'),
      holiday(25, '2026-11-26T15:07:00Z', { action: 'review.holiday.remove' }),
      seal(24),
      seal(23),
    ]);

    expect(rows.map((entry) => [entry.item.id, entry.count, entry.automatic])).toEqual([
      [30, 3, true],
      [31, 1, false],
      [27, 1, false],
      [26, 1, false],
      [25, 1, false],
      [24, 1, false],
      [23, 1, false],
    ]);
    expect(rows[0]?.firstAt).toBe('2026-11-26T15:10:00Z');
  });

  it('비회원이 화면에서 한 일은 IP를 남기지 않아 서로 다른 사람일 수 있으므로 묶지 않는다', () => {
    const guestReport = (id: number, at: string) =>
      row({
        id,
        occurredAt: at,
        action: 'report.create',
        actionLabel: '신고 접수',
        actorType: 'SYSTEM',
        actorId: null,
        actorName: 'report',
        actorLabel: '신고',
        targetType: 'report',
        targetId: String(id),
        ip: null,
      });
    const rows = groupAuditRows([
      guestReport(2, '2026-11-26T15:10:02Z'),
      guestReport(1, '2026-11-26T15:10:01Z'),
    ]);
    expect(rows.map((entry) => entry.count)).toEqual([1, 1]);
  });
});

describe('auditLogsUrl', () => {
  it('날짜는 한국 시간의 하루로 바꾼다: 시작일 0시부터 끝일 다음 날 0시 앞까지', () => {
    const url = new URL(
      auditLogsUrl(
        { ...EMPTY_AUDIT_FILTER, from: '2026-11-01', to: '2026-11-27', ip: ' 203.0.113.10 ' },
        2,
        50,
      ),
      'http://x',
    );

    expect(url.searchParams.get('from')).toBe('2026-10-31T15:00:00.000Z');
    expect(url.searchParams.get('to')).toBe('2026-11-27T15:00:00.000Z');
    expect(url.searchParams.get('ip')).toBe('203.0.113.10');
    expect(url.searchParams.get('page')).toBe('2');
    expect(url.searchParams.has('actorType')).toBe(false);
  });

  it('근무 시간 외만, 확인 결과 있음·없음, 판단을 그대로 보낸다', () => {
    const url = new URL(
      auditLogsUrl(
        { ...EMPTY_AUDIT_FILTER, offHours: 'true', checked: 'false', verdict: 'INVESTIGATING' },
        1,
        50,
      ),
      'http://x',
    );

    expect(url.searchParams.get('offHours')).toBe('true');
    expect(url.searchParams.get('checked')).toBe('false');
    expect(url.searchParams.get('verdict')).toBe('INVESTIGATING');
  });
});

describe('감사 로그 화면', () => {
  it('기록을 이름으로 보이고 묶인 줄에는 횟수와 기간을 보인다. 사유와 IP 주소는 표에 두지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () =>
        json(
          200,
          page([
            listView(13, '2026-11-26T15:13:00Z', ['form-submission:24']),
            listView(12, '2026-11-26T15:11:00Z', ['form-submission:22']),
            row({
              id: 9,
              action: 'auth.account.role-change',
              actionLabel: '역할 변경',
              actorId: 1,
              actorName: '김관리',
              actorLabel: '김관리',
              targetType: 'admin',
              targetTypeName: '관리자',
              targetId: '2',
              targetLabel: '이글쓴',
              targetName: '이글쓴',
              detail: { reason: '담당 업무 변경' },
              reasonText: '담당 업무 변경',
            }),
            row({
              id: 8,
              action: 'report.handle',
              actionLabel: '신고 처리',
              actorType: 'SYSTEM',
              actorId: null,
              actorName: 'report',
              actorLabel: '신고',
              channel: 'SYSTEM',
              channelLabel: '자동 처리·서버 작업',
              targetType: 'report',
              targetTypeName: '신고',
              targetId: '3',
              subjectRefs: ['member:4', 'member:5'],
              subjects: [subject('member:4', '가람'), subject('member:5', '나래')],
              detail: { reason: 'ILLEGAL_FILMING' },
              reasonText: '불법촬영물 등',
            }),
            row({
              id: 7,
              actorType: 'MEMBER',
              actorId: 4,
              actorName: null,
              actorLabel: '가람',
              targetType: 'member',
              targetTypeName: '회원',
              targetId: '4',
              targetSelf: true,
            }),
          ]),
        ),
    });

    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    const table = within(screen.getByRole('table', { name: /감사 로그 기록/ }));
    expect(table.getAllByRole('rowheader')).toHaveLength(4);
    // 묶어서 행이 기록보다 적으면 그 까닭을 표의 요약에 적는다
    expect(screen.getByText(/이 페이지의 기록 5건은 4행으로 묶였습니다\./)).toBeDefined();
    expect(table.getByRole('columnheader', { name: '일시' })).toBeDefined();
    const groupedRow = table
      .getByRole('rowheader', { name: /개인정보 목록 조회/ })
      .closest('tr') as HTMLElement;
    const grouped = within(groupedRow);
    expect(grouped.getByText('개인정보 목록 조회 (2회)')).toBeDefined();
    // 같은 날이면 날짜를 한 번만 쓰고, 칸마다 KST를 붙이지 않는다
    // 시작 시각과 "~끝 시각"은 각각 줄을 바꾸지 않고 둘 사이에서만 바꿀 수 있다
    const period = groupedRow.querySelector('[data-kasl-audit-period]') as HTMLElement;
    expect(period.textContent).toMatch(/12:11.*12:13/);
    expect(
      [...period.querySelectorAll('.md\\:whitespace-nowrap')].map((part) => part.textContent),
    ).toEqual([expect.stringMatching(/12:11$/), expect.stringMatching(/^~12:13/)]);
    expect(period.querySelector('wbr')).not.toBeNull();
    expect(period.textContent).not.toContain('KST');
    expect(period.textContent.match(/2026/g)).toHaveLength(1);
    expect(grouped.getByText('양식 제출 2건')).toBeDefined();
    expect(grouped.queryByText('personal-data.list')).toBeNull();
    const change = within(
      table.getByRole('rowheader', { name: /역할 변경/ }).closest('tr') as HTMLElement,
    );
    // 사유와 IP 주소는 표에 두지 않고 [자세히]에서 본다
    expect(change.queryByText(/담당 업무 변경/)).toBeNull();
    expect(change.queryByText(/198\.51\.100\.24/)).toBeNull();
    expect(table.queryByRole('columnheader', { name: '사유' })).toBeNull();
    expect(table.queryByRole('columnheader', { name: 'IP 주소' })).toBeNull();
    expect(table.queryByRole('columnheader', { name: '확인 결과' })).toBeNull();
    expect(change.getByText('관리자 · 이글쓴')).toBeDefined();
    expect(change.getByText('김관리 · 관리자')).toBeDefined();
    const handled = within(
      table.getByRole('rowheader', { name: /신고 처리/ }).closest('tr') as HTMLElement,
    );
    expect(handled.getByText('자동 처리(신고)')).toBeDefined();
    expect(handled.getByText('신고 3번')).toBeDefined();
    expect(handled.getByText('회원 2명(가람, 나래)')).toBeDefined();
    expect(handled.queryByText(/불법촬영물 등/)).toBeNull();
    const login = within(
      table.getByRole('rowheader', { name: /로그인/ }).closest('tr') as HTMLElement,
    );
    expect(login.getByText('회원 · 가람')).toBeDefined();
    expect(login.getByText('본인')).toBeDefined();
  });

  it('조건은 [조회]를 눌러야 적용되고 주소에 남는다. 정보주체는 찾아서 고른다', async () => {
    const filtered =
      'GET /api/admin/audit-logs?page=1&size=50&from=2026-10-31T15%3A00%3A00.000Z&actorType=ADMIN&actorId=2&ip=203.0.113.10&subjectRef=member%3A4';
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
      [filtered]: () => json(200, page([])),
      'GET /api/admin/audit-logs/admins': () =>
        json(200, [
          { id: 1, username: 'center-admin', displayName: '김관리' },
          { id: 2, username: 'writer', displayName: '이글쓴' },
        ]),
      'GET /api/admin/data-subjects/kinds?context=audit': () =>
        json(200, {
          items: [
            { type: 'member', label: '회원', canGroup: true, groupFields: [] },
            { type: 'form-submission', label: '폼 제출', canGroup: true, groupFields: [] },
          ],
        }),
      'GET /api/admin/data-subjects/search?context=audit&type=member&q=a%40example.com&page=1&size=20':
        () =>
          json(
            200,
            foundPage([
              {
                ref: 'member:4',
                type: 'member',
                id: 4,
                label: '가람',
                secondary: 'a***@example.com',
                date: '2026-10-01',
                status: '활성',
              },
            ]),
          ),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');
    const form = within(screen.getByRole('search', { name: '조회 조건' }));

    fireEvent.change(form.getByLabelText('시작 날짜'), { target: { value: '2026-11-01' } });
    chooseOption(form.getByRole('combobox', { name: '행위자 종류' }), 'ADMIN');
    fireEvent.change(form.getByRole('textbox', { name: 'IP 주소' }), {
      target: { value: '203.0.113.10' },
    });
    // 관리자는 번호가 아니라 계정 목록에서 고른다. 이름 글 칸은 관리자를 고르면 사라진다
    expect(form.queryByRole('textbox', { name: '행위자 이름' })).toBeNull();
    const adminSelect = form.getByRole('combobox', { name: '관리자' });
    await waitFor(() => {
      expect(optionsOf(adminSelect).map((option) => option.textContent)).toContain(
        '이글쓴 (writer)',
      );
    });
    chooseOption(adminSelect, '2');
    await pickFrom('정보주체 찾기', 'a@example.com', ['가람']);
    expect(form.getByRole('button', { name: '가람 제거' })).toBeDefined();
    expect(backend.count(filtered)).toBe(0);
    fireEvent.click(form.getByRole('button', { name: '적용' }));

    expect(await screen.findByText('조건에 맞는 기록이 없습니다')).toBeDefined();
    expect(backend.count(filtered)).toBe(1);
    expect(new URLSearchParams(window.location.search).get('subjectRef')).toBe('member:4');
    expect(screen.getByRole('link', { name: '조건 초기화' })).toBeDefined();
  });

  it('이름 검색에 맞는 기록이 없으면 회원은 [정보주체 찾기]로 찾는다고 알리고, 다른 조건이면 알리지 않는다', async () => {
    const guide = /이름 검색으로는 회원의 닉네임과 회원이 작성한 글의 제목을 찾을 수 없습니다/;
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [`${LIST}&q=${encodeURIComponent('가람')}`]: () => json(200, page([])),
      [`${LIST}&ip=192.0.2.1`]: () => json(200, page([])),
      'GET /api/admin/audit-logs/filter-options': () => json(200, { actions: [], targetTypes: [] }),
    });
    mountApp(backend.client, `/audit-logs?q=${encodeURIComponent('가람')}`);
    expect(await screen.findByText(guide)).toBeDefined();

    unmountAll();
    mountApp(backend.client, '/audit-logs?ip=192.0.2.1');
    expect(await screen.findByText('조건에 맞는 기록이 없습니다')).toBeDefined();
    expect(screen.queryByText(guide)).toBeNull();
  });

  it('주소로 들어온 회원 행위자와 대상의 번호는 이름을 다시 보이고, 대상은 찾아서 바꿔 고른다', async () => {
    const fromUrl =
      'GET /api/admin/audit-logs?page=1&size=50&actorType=MEMBER&actorId=4&targetType=notice&targetId=7';
    const changed =
      'GET /api/admin/audit-logs?page=1&size=50&actorType=MEMBER&actorId=4&targetType=notice&targetId=9';
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [fromUrl]: () => json(200, page([row()])),
      [changed]: () => json(200, page([])),
      'GET /api/admin/audit-logs/filter-options': () =>
        json(200, { actions: [], targetTypes: [{ code: 'notice', label: '공지' }] }),
      'GET /api/admin/audit-logs/target-search-types': () => json(200, ['notice']),
      'GET /api/admin/audit-logs/targets/notice/7': () => json(200, targetOf(7, '행사 안내')),
      [`GET /api/admin/audit-logs/targets/notice?q=${encodeURIComponent('휴관')}&page=1&size=20`]:
        () => json(200, foundPage([targetOf(9, '휴관 안내')])),
      'GET /api/admin/data-subjects/kinds?context=audit': () =>
        json(200, { items: [{ type: 'member', label: '회원', canGroup: true, groupFields: [] }] }),
      'POST /api/admin/data-subjects/describe': () =>
        json(200, {
          items: [
            {
              ref: 'member:4',
              type: 'member',
              id: 4,
              label: '가람',
              secondary: 'a***@example.com',
              date: null,
              status: null,
            },
          ],
          missing: [],
        }),
    });
    mountApp(backend.client, '/audit-logs?actorType=MEMBER&actorId=4&targetType=notice&targetId=7');
    await heading('감사 로그');
    const form = within(screen.getByRole('search', { name: '조회 조건' }));

    expect(await form.findByText('가람')).toBeDefined();
    expect(await form.findByText('행사 안내 (7번)')).toBeDefined();
    expect(form.queryByRole('textbox', { name: '행위자 이름' })).toBeNull();
    expect(form.queryByRole('textbox', { name: '대상 이름·제목' })).toBeNull();

    await pickFrom('공지 찾기', '휴관', ['휴관 안내 (9번)']);
    fireEvent.click(form.getByRole('button', { name: '적용' }));

    expect(await screen.findByText('조건에 맞는 기록이 없습니다')).toBeDefined();
    expect(backend.count(changed)).toBe(1);
  });

  it('재인증이 필요한 종류는 찾을 때 재인증 창을 띄워 이어 가고, 주소로 들어온 번호 때문에 창이 저절로 뜨지는 않는다', async () => {
    let reauthenticated = false;
    stubPasskey();
    const TARGETS = 'GET /api/admin/audit-logs/targets/privacy-incident';
    const SEARCH = `${TARGETS}?q=${encodeURIComponent('유출')}&page=1&size=20`;
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [`${LIST}&targetType=privacy-incident&targetId=7`]: () => json(200, page([row()])),
      'GET /api/admin/audit-logs/filter-options': () =>
        json(200, {
          actions: [],
          targetTypes: [{ code: 'privacy-incident', label: '유출 사고' }],
        }),
      'GET /api/admin/audit-logs/target-search-types': () => json(200, ['privacy-incident']),
      [`${TARGETS}/7`]: () => problem(403, 'reauth-required'),
      [SEARCH]: () =>
        reauthenticated
          ? json(200, foundPage([targetOf(9, '메일 오발송')]))
          : problem(403, 'reauth-required'),
      [REAUTH_OPTIONS]: () => json(200, { publicKey }),
      [REAUTH_VERIFY]: () => {
        reauthenticated = true;
        return json(200, session());
      },
    });
    mountApp(backend.client, '/audit-logs?targetType=privacy-incident&targetId=7');
    await heading('감사 로그');
    await waitFor(() => {
      expect(backend.count(`${TARGETS}/7`)).toBe(1);
    });
    expect(screen.queryByRole('button', { name: '패스키로 인증' })).toBeNull();
    const form = within(screen.getByRole('search', { name: '조회 조건' }));
    // 이름을 받지 못한 것이지 없는 대상이 아니다
    expect(form.getByRole('button', { name: /7번?.* 제거$/ })).toBeDefined();

    const dialog = await openPicker('유출 사고 찾기');
    searchPicker(dialog, '유출');
    fireEvent.click(await screen.findByRole('button', { name: '패스키로 인증' }));

    expect(await dialog.findByLabelText('메일 오발송 (9번) 선택')).toBeDefined();
    expect(backend.count(SEARCH)).toBe(2);
  });

  it('[조건 지우기]를 누르면 주소와 함께 입력 칸도 비워진다', async () => {
    const filtered = 'GET /api/admin/audit-logs?page=1&size=50&target=%EA%B8%80';
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
      [filtered]: () => json(200, page([])),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');
    const form = within(screen.getByRole('search', { name: '조회 조건' }));
    fireEvent.change(form.getByRole('textbox', { name: '대상 이름·제목' }), {
      target: { value: '글' },
    });
    fireEvent.click(form.getByRole('button', { name: '적용' }));
    expect(await screen.findByText('조건에 맞는 기록이 없습니다')).toBeDefined();

    fireEvent.click(screen.getByRole('link', { name: '조건 초기화' }));
    await waitFor(() => {
      expect(window.location.search).toBe('');
    });
    await waitFor(() => {
      expect(form.getByRole('textbox', { name: '대상 이름·제목' })).toHaveProperty('value', '');
    });
  });

  it('작업 종류와 대상 종류는 지금 기록에 나온 값에서 고른다 (filter-options)', async () => {
    const filtered = 'GET /api/admin/audit-logs?page=1&size=50&action=auth.login&targetType=notice';
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
      'GET /api/admin/audit-logs/filter-options': () =>
        json(200, {
          actions: [
            { code: 'auth.login', label: '로그인' },
            { code: 'personal-data.list', label: '개인정보 목록 조회' },
          ],
          targetTypes: [
            { code: 'admin', label: '관리자' },
            { code: 'notice', label: '공지' },
          ],
        }),
      [filtered]: () => json(200, page([])),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');
    const form = within(screen.getByRole('search', { name: '조회 조건' }));

    // 코드를 적는 칸은 없다
    expect(form.queryByRole('textbox', { name: /작업|대상 종류/ })).toBeNull();
    const action = form.getByRole('combobox', { name: '작업 종류' });
    await waitFor(() => {
      expect(optionsOf(action).map((option) => option.textContent)).toContain('로그인');
    });
    chooseOption(action, 'auth.login');
    const type = form.getByRole('combobox', { name: '대상 종류' });
    expect(optionsOf(type).map((option) => option.textContent)).toContain('공지');
    chooseOption(type, 'notice');
    fireEvent.click(form.getByRole('button', { name: '적용' }));

    expect(await screen.findByText('조건에 맞는 기록이 없습니다')).toBeDefined();
    expect(backend.count(filtered)).toBe(1);
  });

  it('종류 목록을 받지 못해도 코드를 적게 하지 않는다: "전체"만 두고 칸 아래에 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
      'GET /api/admin/audit-logs/filter-options': () => json(500, {}),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');
    const form = within(screen.getByRole('search', { name: '조회 조건' }));

    const action = form.getByRole('combobox', { name: '작업 종류' });
    await waitFor(() => {
      expect(action.getAttribute('aria-describedby')).not.toBeNull();
    });
    expect(form.getAllByText(/종류 목록을 불러오지 못해/).length).toBeGreaterThan(0);
    expect(optionsOf(action).map((option) => option.getAttribute('data-value'))).toEqual(['']);
    expect(form.queryByRole('textbox', { name: /작업|대상 종류/ })).toBeNull();
  });

  it('이름을 찾을 수 없는 종류(옛 기록)와 이름 목록을 받지 못한 것을 나눠 알리고 코드는 숨기지 않는다', async () => {
    const url = 'GET /api/admin/audit-logs?page=1&size=50&targetType=old-post&targetId=7';
    const open = async (options: () => Response) => {
      const backend = createBackend({
        [ME]: () => json(200, auditor()),
        [url]: () => json(200, page([row()])),
        'GET /api/admin/audit-logs/target-search-types': () => json(200, []),
        'GET /api/admin/audit-logs/filter-options': options,
      });
      mountApp(backend.client, '/audit-logs?targetType=old-post&targetId=7');
      await heading('감사 로그');
      const form = within(screen.getByRole('search', { name: '조회 조건' }));
      const types = () =>
        optionsOf(form.getByRole('combobox', { name: '대상 종류' })).map(
          (option) => option.textContent,
        );
      return { form, types };
    };

    // 서버는 이름을 모르는 종류의 이름을 코드 그대로 준다
    const found = await open(() =>
      json(200, {
        actions: [],
        targetTypes: [
          { code: 'notice', label: '공지' },
          { code: 'old-post', label: 'old-post' },
        ],
      }),
    );
    expect(await found.form.findByText(/이름을 찾을 수 없는 항목\(old-post\) 7번/)).toBeDefined();
    expect(found.types()).toEqual(['전체', '공지', '이름을 찾을 수 없는 항목(old-post)']);
    unmountAll();
    cleanup();

    const failed = await open(() => json(500, {}));
    expect(await failed.form.findByText(/이름을 불러오지 못한 항목\(old-post\) 7번/)).toBeDefined();
    expect(failed.types()).toEqual(['전체', '이름을 불러오지 못한 항목(old-post)']);
  });

  it('끝 날짜가 시작 날짜보다 앞이면 조회하지 않고 칸 옆에 알리며 초점을 옮긴다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    fireEvent.change(screen.getByLabelText('시작 날짜'), { target: { value: '2026-11-10' } });
    fireEvent.change(screen.getByLabelText('끝 날짜'), { target: { value: '2026-11-01' } });
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    const to = screen.getByLabelText('끝 날짜');
    expect(to.getAttribute('aria-invalid')).toBe('true');
    expect(screen.getByText(/끝 날짜는 시작 날짜와 같거나 뒤여야 합니다/)).toBeDefined();
    expect(document.activeElement).toBe(to);
    expect(backend.count(LIST)).toBe(1);
  });

  it('[자세히]는 기록의 나머지(경로, 접속 프로그램, 상세 값의 이름표)를 보이고 코드는 옆에 작게 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () =>
        json(
          200,
          page([
            row({
              detail: { reason: 'UNKNOWN_KEY', tries: 3, filters: { q: true } },
              reasonText: '등록되지 않은 패스키',
              details: [
                {
                  key: 'reason',
                  label: '사유',
                  value: 'UNKNOWN_KEY',
                  text: '등록되지 않은 패스키',
                  coded: true,
                  children: [],
                },
                { key: 'tries', label: null, value: 3, text: '3', coded: false, children: [] },
                {
                  key: 'filters',
                  label: '조건',
                  value: { q: true },
                  text: '{q=true}',
                  coded: false,
                  children: [
                    {
                      key: 'q',
                      label: '검색어',
                      value: true,
                      text: '예',
                      coded: false,
                      children: [],
                    },
                  ],
                },
              ],
            }),
          ]),
        ),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    fireEvent.click(screen.getByRole('button', { name: '로그인 #100 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '자세히' }));

    const dialog = within(screen.getByRole('dialog', { name: '기록 자세히 보기' }));
    expect(dialog.getByText('Sample/1.0')).toBeDefined();
    // 표에서 뺀 IP 주소는 여기에 있다
    expect(dialog.getByText('198.51.100.24')).toBeDefined();
    expect(dialog.getByText(/관리자 화면/)).toBeDefined();
    expect(dialog.getByText('(UI)')).toBeDefined();
    expect(dialog.getAllByText(/등록되지 않은 패스키/).length).toBeGreaterThan(0);
    expect(dialog.getByText('(UNKNOWN_KEY)')).toBeDefined();
    expect(dialog.getByText('tries')).toBeDefined();
    // 여러 항목으로 된 값은 JSON이 아니라 항목마다 이름표와 값으로 푼다
    const filters = dialog.getByText('조건').closest('div') as HTMLElement;
    expect(within(filters).getByText('검색어')).toBeDefined();
    expect(within(filters).getByText('예')).toBeDefined();
    expect(dialog.queryByText(/"q"/)).toBeNull();
  });

  it('내가 한 일이고 다른 최고관리자가 없으면 직접 확인한 내용과 사유를 확인 결과에 적으라고 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
      'GET /api/admin/audit-logs/100/checks': () =>
        json(200, {
          auditLogId: 100,
          entries: [
            {
              id: 1,
              kind: 'RESULT',
              verdict: 'INVESTIGATING',
              note: '기록을 확인하는 중',
              followUps: [],
              followUpOther: null,
              recordedAt: '2026-11-27T01:00:00Z',
              recordedByName: '김관리',
              recordedByRole: '최고관리자',
              subjectAdminName: null,
              answeredAt: null,
            },
          ],
          explanationTarget: null,
          explanationUnavailable: 'self-alone',
        }),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    fireEvent.click(screen.getByRole('button', { name: '로그인 #100 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '자세히' }));
    const dialog = within(screen.getByRole('dialog', { name: '기록 자세히 보기' }));

    expect(await dialog.findByText(/본인이 확인한 사유/)).toBeDefined();
    expect(dialog.queryByText(/다른 최고관리자가 확인해야 합니다/)).toBeNull();
    expect(dialog.getByRole('button', { name: '확인 결과 기록' })).toBeDefined();
  });

  it('[자세히]에서 확인 결과를 적으면 판단·내용·후속 조치를 보내고, 고르지 않은 칸은 보내기 전에 알린다', async () => {
    const checks = 'GET /api/admin/audit-logs/100/checks';
    const record = 'POST /api/admin/audit-logs/100/checks';
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () =>
        json(
          200,
          page([row({ check: { verdict: 'INVESTIGATING', results: 1, openRequests: 1 } })]),
        ),
      [checks]: () =>
        json(200, {
          auditLogId: 100,
          entries: [],
          explanationTarget: null,
          explanationUnavailable: 'self',
        }),
      [record]: (body) => json(201, { ...(body as object), id: 1 }),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');
    // 확인 결과는 작업 칸 아래 배지로
    expect(screen.getByText('확인 결과: 확인 중')).toBeDefined();
    expect(screen.getByText('소명 대기 1건')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '로그인 #100 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '자세히' }));
    const dialog = within(screen.getByRole('dialog', { name: '기록 자세히 보기' }));
    await waitFor(() => {
      expect(dialog.getByText('아직 확인 결과가 없습니다.')).toBeDefined();
    });
    fireEvent.click(dialog.getByRole('button', { name: '확인 결과 기록' }));
    expect(backend.count(record)).toBe(0);
    expect(dialog.getByText('판단을 선택해 주세요.')).toBeDefined();

    fireEvent.click(dialog.getByRole('radio', { name: '부당한 열람' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /확인한 내용/ }), {
      target: { value: '담당 팀장에게 전화로 확인함' },
    });
    fireEvent.click(dialog.getByRole('checkbox', { name: '교육' }));
    fireEvent.click(dialog.getByRole('checkbox', { name: '권한 회수' }));
    fireEvent.click(dialog.getByRole('button', { name: '확인 결과 기록' }));

    await waitFor(() => {
      expect(backend.count(record)).toBe(1);
    });
    expect(backend.bodyOf(record)).toEqual({
      verdict: 'IMPROPER',
      note: '담당 팀장에게 전화로 확인함',
      followUps: ['TRAINING', 'REVOKE_PERMISSION'],
    });
    // 저장했으면 묻지 않고 닫힌다
    await waitFor(() => {
      expect(asksBeforeUnload()).toBe(false);
    });
    fireEvent.keyDown(screen.getByRole('dialog', { name: '기록 자세히 보기' }), { key: 'Escape' });
    await waitFor(() => {
      expect(screen.queryByRole('dialog', { name: '기록 자세히 보기' })).toBeNull();
    });
  });

  it.each([
    {
      name: '확인 결과를',
      field: /확인한 내용/,
      target: null,
    },
    {
      name: '소명 요청을',
      field: /요청 내용/,
      target: { id: 2, displayName: '이글쓴' },
    },
  ])('[자세히]에서 $name 입력하다 닫거나 떠나면 묻는다', async ({ field, target }) => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row({})])),
      'GET /api/admin/audit-logs/100/checks': () =>
        json(200, {
          auditLogId: 100,
          entries:
            target === null
              ? []
              : [
                  {
                    id: 1,
                    kind: 'RESULT',
                    verdict: 'INVESTIGATING',
                    note: '본인에게 물어봄',
                    followUps: [],
                    followUpOther: null,
                    recordedAt: '2026-11-27T01:00:00Z',
                    recordedByName: '김관리',
                    recordedByRole: '최고관리자',
                    subjectAdminName: null,
                    answeredAt: null,
                  },
                ],
          explanationTarget: target,
          explanationUnavailable: target === null ? 'self' : null,
        }),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');
    const open = () => {
      fireEvent.click(screen.getByRole('button', { name: '로그인 #100 관리' }));
      fireEvent.click(screen.getByRole('menuitem', { name: '자세히' }));
    };
    open();
    await screen.findByRole('textbox', { name: field });
    fireEvent.keyDown(screen.getByRole('dialog', { name: '기록 자세히 보기' }), { key: 'Escape' });
    await waitFor(() => {
      expect(screen.queryByRole('dialog', { name: '기록 자세히 보기' })).toBeNull();
    });
    await expectCloseGuarded({
      name: '기록 자세히 보기',
      open,
      field: (dialog) => dialog.getByRole('textbox', { name: field }),
      value: '담당 팀장에게 전화로 확인함',
      cancel: '닫기',
    });
    expect(asksBeforeUnload()).toBe(false);
    open();
    fireEvent.change(screen.getByRole('textbox', { name: field }), { target: { value: '확인' } });
    expect(asksBeforeUnload()).toBe(true);
  });

  it('최고관리자가 아니면 주소로 들어와도 접근 권한 없음이고 API를 부르지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
    });

    mountApp(backend.client, '/audit-logs');

    await heading('접근 권한이 없습니다');
    expect(backend.count(LIST)).toBe(0);
  });
});

/** 봉인 검증 기록: 실행 기록은 대상 번호가 비고 상세에 범위·결과가 있다 */
const sealVerify = (id: number, detail: Record<string, unknown>, targetId: string | null = null) =>
  row({
    id,
    occurredAt: '2026-11-26T15:10:09Z',
    actorType: 'SYSTEM',
    actorId: null,
    actorName: 'audit-seal-check',
    actorLabel: '감사 로그 위·변조 매일 검증',
    channel: 'SYSTEM',
    channelLabel: '자동 처리·서버 작업',
    action: 'audit.seal.verify',
    actionLabel: '감사 로그 위·변조 검증',
    targetType: 'audit-seal',
    targetTypeName: '감사 로그 일일 기록',
    targetId,
    ip: null,
    userAgent: null,
    detail,
  });
const runDetail = (mismatched: number[]) => ({
  run: 'daily',
  fromSeq: 1,
  toSeq: 3,
  verified: 3,
  results: mismatched.length === 0 ? { OK: 3 } : { OK: 3 - mismatched.length, MISMATCH: 1 },
  mismatched,
});

describe('받은 소명 요청', () => {
  const EXPLANATIONS = 'GET /api/admin/audit-explanations';
  const EXPLAIN = 'POST /api/admin/audit-explanations/5';
  const request = (overrides: Partial<ExplanationRequestView> = {}): ExplanationRequestView => ({
    requestId: 5,
    auditLogId: 100,
    requestedAt: '2026-11-27T01:00:00Z',
    requestedByName: '김관리',
    request: '이 시간에 로그인한 까닭을 기재해 주세요.',
    occurredAt: '2026-11-26T15:30:00Z',
    actionLabel: '로그인',
    targetName: null,
    explanation: null,
    answeredAt: null,
    ...overrides,
  });

  it('소명을 입력하고 떠나려 하면 묻고, 저장하지 못하면 계속 묻고, 저장한 뒤에는 묻지 않는다', async () => {
    let answered = false;
    let attempts = 0;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [EXPLANATIONS]: () =>
        json(200, [
          request(answered ? { explanation: '당직 근무', answeredAt: '2026-11-27T02:00:00Z' } : {}),
        ]),
      [EXPLAIN]: () => {
        attempts += 1;
        if (attempts === 1) return problem(500, 'server-error');
        answered = true;
        return json(201, {});
      },
    });
    mountApp(backend.client, '/audit-explanations');
    await heading('소명 요청');
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByRole('textbox', { name: /^소명/ }), {
      target: { value: '당직 근무' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));

    fireEvent.click(screen.getByRole('button', { name: '소명 저장' }));
    const failed = await screen.findByRole('alertdialog');
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.keyDown(failed, { key: 'Escape' });
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });

    fireEvent.click(screen.getByRole('button', { name: '소명 저장' }));
    await waitFor(() => {
      expect(screen.queryByRole('textbox', { name: /^소명/ })).toBeNull();
    });
    expect(asksBeforeUnload()).toBe(false);
  });
});

describe('sealVerifyOutcome', () => {
  it('행마다의 [검증]은 결과를, 실행 기록은 범위·검증한 수·기록이 변경된 봉인을 읽고, 다른 기록은 null이다', () => {
    expect(sealVerifyOutcome(sealVerify(1, { result: 'MISMATCH' }, '2'))).toEqual({
      kind: 'row',
      result: 'MISMATCH',
    });
    expect(sealVerifyOutcome(sealVerify(2, runDetail([2])))).toEqual({
      kind: 'run',
      fromSeq: 1,
      toSeq: 3,
      checked: 3,
      mismatched: [2],
    });
    expect(
      sealVerifyOutcome(sealVerify(3, { run: 'daily', verified: 0, results: {}, mismatched: [] })),
    ).toEqual({
      kind: 'run',
      fromSeq: null,
      toSeq: null,
      checked: 0,
      mismatched: [],
    });
    expect(sealVerifyOutcome(row())).toBeNull();
  });
});

describe('봉인 검증 기록', () => {
  it('실행 기록은 대상 칸에 범위를, 작업 칸에 결과 배지(모두 이상 없음, 기록이 변경된 봉인)를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () =>
        json(
          200,
          page([
            sealVerify(30, runDetail([])),
            sealVerify(20, runDetail([2])),
            sealVerify(10, { result: 'OK' }, '2'),
          ]),
        ),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    const table = within(screen.getByRole('table', { name: /감사 로그 기록/ }));
    const rows = table.getAllByRole('rowheader').map((cell) => cell.closest('tr') as HTMLElement);
    expect(rows).toHaveLength(3);
    const [ok, mismatch, single] = rows.map((element) => within(element));
    expect(ok?.getByText('3개 모두 이상 없음')).toBeDefined();
    expect(ok?.getByText('감사 로그 일일 기록 1 ~ 3번')).toBeDefined();
    expect(mismatch?.getByText('일일 기록 1개가 변경됨(2번)')).toBeDefined();
    expect(mismatch?.queryByText(/모두 이상 없음/)).toBeNull();
    // 행마다의 [검증]은 그 봉인과 결과를 보인다
    expect(single?.getByText('이상 없음')).toBeDefined();
    expect(single?.getByText('감사 로그 일일 기록 2번')).toBeDefined();
  });

  it('[자세히]는 실행 기록의 결과 배지와 상세 값(범위·결과별 수·기록이 변경된 봉인 번호)을 보인다', async () => {
    const item = {
      ...sealVerify(20, runDetail([2])),
      details: [
        {
          key: 'fromSeq',
          label: '처음 일일 기록 번호',
          value: 1,
          text: '1',
          coded: false,
          children: [],
        },
        {
          key: 'toSeq',
          label: '마지막 일일 기록 번호',
          value: 3,
          text: '3',
          coded: false,
          children: [],
        },
        {
          key: 'results',
          label: '결과별 일일 기록 수',
          value: { OK: 2, MISMATCH: 1 },
          text: '이상 없음 2, 기록이 변경됨 1',
          coded: true,
          children: [],
        },
        {
          key: 'mismatched',
          label: '내용이 변경된 일일 기록 번호',
          value: [2],
          text: '2',
          coded: false,
          children: [],
        },
      ],
    };
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([item])),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    fireEvent.click(screen.getByRole('button', { name: '감사 로그 위·변조 검증 #20 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '자세히' }));

    const dialog = within(screen.getByRole('dialog', { name: '기록 자세히 보기' }));
    expect(dialog.getByText('검증 결과')).toBeDefined();
    expect(dialog.getByText('일일 기록 1개가 변경됨(2번)')).toBeDefined();
    expect(dialog.getByText('이상 없음 2, 기록이 변경됨 1')).toBeDefined();
    expect(dialog.getByText('내용이 변경된 일일 기록 번호')).toBeDefined();
  });
});

describe('봉인', () => {
  const VERIFY_ALL = 'GET /api/admin/audit-logs/seals/verify-all';
  const IDLE = { running: false, done: null, total: null };
  const seal = (
    seq: number,
    lastResult: 'OK' | 'MISMATCH' | null,
    lastCheckedAt: string | null,
  ) => ({
    seq,
    fromId: (seq - 1) * 150 + 1,
    toId: seq * 150,
    rowCount: 150 - seq,
    sealedAt: `2026-11-2${String(4 + seq)}T15:10:00Z`,
    purgedAt: null,
    lastResult,
    lastCheckedAt,
  });

  it('저장된 마지막 검증의 결과와 날짜를 보이고, 결과가 다른 봉인은 날짜와 함께 경고한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [VERIFY_ALL]: () => json(200, IDLE),
      [SEALS]: () =>
        json(200, {
          retention: 'P3Y',
          items: [
            seal(3, null, null),
            seal(2, 'MISMATCH', '2026-11-27T15:12:00Z'),
            seal(1, 'OK', '2026-11-27T15:12:00Z'),
          ],
        }),
    });
    mountApp(backend.client, '/audit-logs/seals');
    await heading('감사 로그 위·변조 검증');

    expect(screen.getByText(/3년 동안 보관한 뒤/)).toBeDefined();
    const rowOf = (seq: number) =>
      within(
        screen
          .getByRole('rowheader', { name: `일일 기록 ${String(seq)}번` })
          .closest('tr') as HTMLElement,
      );
    expect(rowOf(3).getByText('아직 검증하지 않음')).toBeDefined();
    expect(rowOf(2).getByText('기록이 변경됨')).toBeDefined();
    expect(rowOf(2).getByText(/2026.*검증$/)).toBeDefined();
    expect(rowOf(1).getByText('이상 없음')).toBeDefined();
    const alert = within(document.querySelector('[data-kasl-audit-seal-mismatch]') as HTMLElement);
    expect(alert.getByText('감사 로그의 위·변조가 의심됩니다')).toBeDefined();
    expect(alert.getByText(/일일 기록 2번의 내용이 저장할 때와 다릅니다/)).toBeDefined();
    expect(alert.getByText(/일일 기록 2번: .*2026.*에 검증/)).toBeDefined();
  });

  it('행의 [검증] 결과는 서버 기록을 다시 읽어 보인다', async () => {
    let checked = false;
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [VERIFY_ALL]: () => json(200, IDLE),
      [SEALS]: () =>
        json(200, {
          retention: 'P3Y',
          items: [seal(2, checked ? 'MISMATCH' : null, checked ? '2026-11-27T15:12:00Z' : null)],
        }),
      'POST /api/admin/audit-logs/seals/2/verify': () => {
        checked = true;
        return json(200, { seq: 2, result: 'MISMATCH' });
      },
    });
    mountApp(backend.client, '/audit-logs/seals');
    await heading('감사 로그 위·변조 검증');
    expect(document.querySelector('[data-kasl-audit-seal-mismatch]')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '일일 기록 2번 검증' }));

    const notice = within(await screen.findByRole('region', { name: '알림' }));
    expect(
      await notice.findByText('일일 기록 2번을 검증했습니다. 결과: 기록이 변경됨'),
    ).toBeDefined();
    expect(await screen.findByText(/일일 기록 2번의 내용이 저장할 때와 다릅니다/)).toBeDefined();
    expect(backend.count(SEALS)).toBeGreaterThanOrEqual(2);
  });

  it('전체 검증이 진행 중이면 진행(검증한 수/전체)을 보이고, 다시 시작할 수 없는 이유를 버튼에 잇는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [VERIFY_ALL]: () => json(200, { running: true, done: 1, total: 3 }),
      [SEALS]: () =>
        json(200, { retention: 'P3Y', items: [seal(3, null, null), seal(2, null, null)] }),
    });
    mountApp(backend.client, '/audit-logs/seals');
    await heading('감사 로그 위·변조 검증');

    expect(await screen.findByText('일일 기록 3개 가운데 1개를 검증했습니다.')).toBeDefined();
    const bar = screen.getByRole('progressbar', { name: '전체 검증 진행' });
    expect(bar.getAttribute('value')).toBe('1');
    expect(bar.getAttribute('max')).toBe('3');
    const button = screen.getByRole('button', { name: '전체 검증' });
    expect(button.getAttribute('aria-disabled')).toBe('true');
    expect(button.getAttribute('aria-describedby')).toContain(
      screen.getByText(/진행 중인 검증이 끝나면 다시 시작할 수 있습니다/).id,
    );
  });

  it('다른 곳에서 돌고 있어 수를 모르면 진행 중이라고만 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [VERIFY_ALL]: () => json(200, { running: true, done: null, total: null }),
      [SEALS]: () => json(200, { retention: 'P3Y', items: [seal(1, null, null)] }),
    });
    mountApp(backend.client, '/audit-logs/seals');
    await heading('감사 로그 위·변조 검증');

    expect(await screen.findByText(/전체 검증이 진행 중입니다/)).toBeDefined();
    expect(screen.queryByRole('progressbar')).toBeNull();
  });

  it('진행 상태가 늦게 와 검증 중이어도 진행 표시가 행의 [검증]을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const status = heldRoute(() => json(200, { running: true, done: 1, total: 3 }));
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [VERIFY_ALL]: status.route,
      [SEALS]: () => json(200, { retention: 'P3Y', items: [seal(2, null, null)] }),
    });
    mountApp(backend.client, '/audit-logs/seals');
    await waitFor(() => {
      expect(backend.count(SEALS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(
        screen.getByRole('button', { name: '일일 기록 2번 검증', hidden: true }),
      ).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '일일 기록 2번 검증' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      status.release();
      await Promise.resolve();
    });
    await heading('감사 로그 위·변조 검증');
    expect(screen.getByRole('button', { name: '일일 기록 2번 검증' })).toBeDefined();
    expect(screen.getByText('일일 기록 3개 가운데 1개를 검증했습니다.')).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('[전체 봉인 검증]은 서버에 시작을 보내고 진행을 받아 보인다', async () => {
    let started = false;
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [VERIFY_ALL]: () => json(200, started ? { running: true, done: 0, total: 2 } : IDLE),
      'POST /api/admin/audit-logs/seals/verify-all': () => {
        started = true;
        return json(200, { running: true, done: 0, total: 2 });
      },
      [SEALS]: () =>
        json(200, { retention: 'P3Y', items: [seal(2, null, null), seal(1, null, null)] }),
    });
    mountApp(backend.client, '/audit-logs/seals');
    await heading('감사 로그 위·변조 검증');

    fireEvent.click(screen.getByRole('button', { name: '전체 검증' }));

    const notice = within(await screen.findByRole('region', { name: '알림' }));
    expect(
      await notice.findByText('전체 검증을 시작했습니다. 일일 기록 2개를 차례로 검증합니다.'),
    ).toBeDefined();
    expect(await screen.findByText('일일 기록 2개 가운데 0개를 검증했습니다.')).toBeDefined();
  });
});

describe('봉인 상자', () => {
  it('마지막 검증 결과가 다른 봉인이 있으면 위험 경고가 되고, 마지막 검증 날짜를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([])),
      [SEALS]: () =>
        json(200, {
          retention: 'P3Y',
          items: [
            {
              seq: 2,
              fromId: 151,
              toId: 300,
              rowCount: 148,
              sealedAt: '2026-11-26T15:10:00Z',
              purgedAt: null,
              lastResult: 'MISMATCH',
              lastCheckedAt: '2026-11-27T15:12:00Z',
            },
          ],
        }),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    const box = await waitFor(() => {
      const found = document.querySelector('[data-kasl-audit-seal-box]');
      expect(found?.getAttribute('role')).toBe('alert');
      return within(found as HTMLElement);
    });
    expect(box.getByText(/일일 기록 2번의 내용이 저장할 때와 다릅니다/)).toBeDefined();
    expect(box.getByText(/^마지막 검증: .*2026/)).toBeDefined();
  });

  it('일일 기록 목록이 늦게 와도 상자가 늘어 필터 폼을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const seals = heldRoute(() =>
      json(200, {
        retention: 'P3Y',
        items: [
          {
            seq: 2,
            fromId: 151,
            toId: 300,
            rowCount: 148,
            sealedAt: '2026-11-26T15:10:00Z',
            purgedAt: null,
            lastResult: 'MISMATCH',
            lastCheckedAt: '2026-11-27T15:12:00Z',
          },
        ],
      }),
    );
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([row()])),
      [SEALS]: seals.route,
    });
    mountApp(backend.client, '/audit-logs');
    // 봉인 상자는 기록이 온 뒤 마운트되어 일일 기록 목록을 묻는다
    await waitFor(() => {
      expect(backend.count(SEALS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '적용', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '적용' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      seals.release();
      await Promise.resolve();
    });
    await heading('감사 로그');
    expect(screen.getByRole('button', { name: '적용' })).toBeDefined();
    const box = document.querySelector('[data-kasl-audit-seal-box]') as HTMLElement;
    expect(within(box).getByText(/일일 기록 2번의 내용이 저장할 때와 다릅니다/)).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('검증 결과가 모두 이상 없으면 경고하지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, auditor()),
      [LIST]: () => json(200, page([])),
      [SEALS]: () =>
        json(200, {
          retention: 'P3Y',
          items: [
            {
              seq: 1,
              fromId: 1,
              toId: 150,
              rowCount: 150,
              sealedAt: '2026-11-26T15:10:00Z',
              purgedAt: null,
              lastResult: 'OK',
              lastCheckedAt: '2026-11-27T15:12:00Z',
            },
          ],
        }),
    });
    mountApp(backend.client, '/audit-logs');
    await heading('감사 로그');

    expect(await screen.findByText(/^마지막 검증: /)).toBeDefined();
    expect(document.querySelector('[data-kasl-audit-seal-box]')?.getAttribute('role')).toBeNull();
  });
});

describe('ApiClient.download', () => {
  it('첨부 파일을 받아 이름과 함께 돌려주고, 재인증이 필요하면 재인증한 뒤 다시 받는다', async () => {
    let allowed = false;
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        allowed
          ? new Response('zip-bytes', {
              status: 200,
              headers: {
                'Content-Type': 'application/zip',
                'Content-Disposition': 'attachment; filename="review-records.zip"',
              },
            })
          : problem(403, 'reauth-required'),
      ),
    );
    const client = createApiClient({ fetch: fetchMock });
    const reauth = vi.fn(() => {
      allowed = true;
      return Promise.resolve(true);
    });
    client.use({ reauth });

    const file = await client.download('/api/admin/reviews/export?reason=x');

    expect(reauth).toHaveBeenCalledTimes(1);
    expect(file.filename).toBe('review-records.zip');
    expect(await file.blob.text()).toBe('zip-bytes');
    const headers = new Headers(fetchMock.mock.calls[0]?.[1]?.headers);
    expect(headers.get('Accept')).toContain('*/*');
  });

  it('실패는 problem 본문을 읽어 ApiError로 던진다', async () => {
    const client = createApiClient({
      fetch: () =>
        Promise.resolve(
          problem(400, 'validation', {
            errors: [{ field: 'reason', message: '사유를 입력해야 합니다.' }],
          }),
        ),
    });

    await expect(client.download('/api/admin/reviews/export')).rejects.toMatchObject({
      kind: 'validation',
      fieldErrors: [{ field: 'reason', message: '사유를 입력해야 합니다.' }],
    });
  });

  it('Content-Disposition의 파일 이름을 읽는다(filename*가 먼저, 없으면 null)', () => {
    expect(filenameFromDisposition('attachment; filename="a b.zip"')).toBe('a b.zip');
    expect(
      filenameFromDisposition(
        "attachment; filename=x.zip; filename*=UTF-8''%EC%A0%90%EA%B2%80.zip",
      ),
    ).toBe('점검.zip');
    expect(filenameFromDisposition('attachment')).toBeNull();
    expect(filenameFromDisposition(null)).toBeNull();
  });
});
