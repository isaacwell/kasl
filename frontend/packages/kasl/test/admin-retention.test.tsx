// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { notifyManager } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import type {
  AccessResponseNoticeView,
  RetentionHoldTypeView,
  RetentionHoldView,
  RetentionProfileView,
  RetentionSnapshotView,
} from '../src/api/types.ts';
import {
  ME,
  actionDone,
  actionFinished,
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
  refusedFirst,
  retryInDialog,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';
import { foundPage, openPicker, pickFrom, searchPicker } from './picker-helpers.ts';
import { unmountAll } from './mounted.ts';
import { descriptionOf } from './visible-helpers.ts';

const TYPES = 'GET /api/admin/retention-holds/types';
const LIST = 'GET /api/admin/retention-holds?page=1&size=20';
const HOLD = 'GET /api/admin/retention-holds/4';
const LIST_ALL = 'GET /api/admin/retention-holds?page=1&size=20&includeEnded=true';
const ADD = 'POST /api/admin/retention-holds';
const EXTEND = 'POST /api/admin/retention-holds/4/extend';
const RELEASE = 'POST /api/admin/retention-holds/4/release';
const PROFILE = 'GET /api/admin/retention-holds/profile';
const ACCESS_RESPONSE = 'GET /api/admin/retention-holds/access-response-notice';
const PROVISION = 'POST /api/admin/retention-holds/4/provisions';
const PROVISION_PROFILE = 'GET /api/admin/privacy-provisions/profile';
const NOTICE_PREVIEW = 'GET /api/admin/retention-holds/4/notice/preview';
const NOTICE_SEND = 'POST /api/admin/retention-holds/4/notice/send';
const SEARCH_FORM = 'GET /api/admin/retention-holds/targets/form-submission?q=31&page=1&size=20';
const SEARCH_MEMBER = 'GET /api/admin/retention-holds/targets/member?q=41&page=1&size=20';
const TARGET_MEMBER = 'GET /api/admin/retention-holds/targets/member/41';
const candidateOf = (type: string, id: number, label: string, extra: object = {}) => ({
  type,
  id,
  label,
  author: null,
  date: null,
  status: null,
  detail: null,
  ...extra,
});
const PREVIEW = 'POST /api/admin/retention-holds/preview';
const SNAPSHOTS = 'GET /api/admin/retention-holds/4/snapshots';
const SNAPSHOT_1 = 'GET /api/admin/retention-holds/4/snapshots/1';
const SNAPSHOT_2 =
  'GET /api/admin/retention-holds/4/snapshots/2?reason=%EC%88%98%EC%82%AC%EA%B8%B0%EA%B4%80+%EC%A0%9C%EC%B6%9C+%ED%99%95%EC%9D%B8';
const SNAPSHOT_FILE =
  'GET /api/admin/retention-holds/4/snapshots/2/files/5?reason=%EC%88%98%EC%82%AC%EA%B8%B0%EA%B4%80+%EC%A0%9C%EC%B6%9C+%ED%99%95%EC%9D%B8';
const SNAPSHOT_EXPORT =
  'GET /api/admin/retention-holds/4/snapshots/export?reason=%EA%B2%BD%EC%B0%B0%EC%84%9C+%EA%B3%B5%EB%AC%B8';

const types: RetentionHoldTypeView[] = [
  { type: 'form-submission', label: '폼 제출(문의)', memberScope: false },
  { type: 'member', label: '회원', memberScope: true },
];
const hold = (overrides: Partial<RetentionHoldView> = {}): RetentionHoldView => ({
  id: 4,
  targetType: 'form-submission',
  targetTypeLabel: '폼 제출(문의)',
  targetId: 31,
  periodFrom: null,
  periodTo: null,
  basis: 'OTHER',
  basisLabel: '기타',
  reason: '보전 요청 공문',
  reference: '시험-2026-0199',
  expiresOn: '2099-03-31',
  active: true,
  extendable: overrides.active ?? true,
  createdByName: '김관리',
  createdAt: '2026-12-01T01:00:00Z',
  extendedAt: null,
  releasedAt: null,
  releasedByName: null,
  version: 2,
  reasonType: 'INVESTIGATION',
  legalBasis: null,
  issuedOn: null,
  secrecy: null,
  consentItems: [],
  noticeAnswer: null,
  noticePermitted: false,
  noticeRecord: null,
  noticeSentAt: null,
  noticeSentByName: null,
  noticeMissing: false,
  noticeSendable: false,
  accessRequests: [],
  noticeExpectedAfterEnd: false,
  logFrom: null,
  logTo: null,
  logIp: null,
  investigation: {
    scope: null,
    accessHandling: null,
    noticePlan: null,
    releaseContactRequested: false,
    disclosure: null,
    consentNotice: null,
    choiceReason: null,
  },
  provisions: [],
  agencyNotifiedOn: null,
  agencyNoticeNote: null,
  ...overrides,
});
const courtOrderHold = (overrides: Partial<RetentionHoldView> = {}) =>
  hold({
    basis: 'COURT_ORDER',
    basisLabel: '영장·법원 명령',
    reasonType: null,
    secrecy: false,
    noticePermitted: true,
    noticeSendable: true,
    investigation: {
      scope: '2026년 10월의 글',
      accessHandling: '평소대로 처리',
      noticePlan: '기소 뒤',
      releaseContactRequested: true,
      disclosure: null,
      consentNotice: null,
      choiceReason: null,
    },
    ...overrides,
  });
const profile: RetentionProfileView = {
  operatorKind: 'NON_PROFIT',
  preservationRequestWarning: true,
  otherDefaultExpiresOn: '2099-01-30',
  maxExpiresOn: '2099-11-01',
};
const undecided: AccessResponseNoticeView = {
  choice: 'UNDECIDED',
  text: '관련 법률이 공개를 금지하거나 제한하는 정보는 포함되지 않을 수 있습니다.',
  defaultText: '관련 법률이 공개를 금지하거나 제한하는 정보는 포함되지 않을 수 있습니다.',
  customized: false,
};
const page = <T,>(items: T[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});
const routes = () => ({
  [ME]: () => json(200, me()),
  [SEARCH_FORM]: () =>
    json(200, foundPage([candidateOf('form-submission', 31, 'inquiry', { date: '2026-12-01' })])),
  [SEARCH_MEMBER]: () => json(200, foundPage([candidateOf('member', 41, '김회원')])),
  [TARGET_MEMBER]: () => json(200, candidateOf('member', 41, '김회원')),
  [TYPES]: () => json(200, types),
  [LIST]: () => json(200, page([hold()])),
  [HOLD]: () => json(200, hold()),
  [PROFILE]: () => json(200, profile),
  [ACCESS_RESPONSE]: () => json(200, undecided),
  [PROVISION_PROFILE]: () =>
    json(200, {
      today: '2026-12-06',
      consentKinds: [],
      bases: [
        {
          article: 'WARRANT',
          item: null,
          publicOnly: false,
          contract: false,
          selectable: true,
          listOnly: false,
          noteRequired: false,
          judgementFields: [],
        },
        {
          article: 'A17_1_1',
          item: null,
          publicOnly: false,
          contract: false,
          selectable: true,
          listOnly: true,
          noteRequired: false,
          judgementFields: [],
        },
        {
          article: 'A18_2',
          item: 1,
          publicOnly: false,
          contract: false,
          selectable: true,
          listOnly: false,
          noteRequired: false,
          judgementFields: [],
        },
        {
          article: 'A18_2',
          item: 2,
          publicOnly: false,
          contract: false,
          selectable: true,
          listOnly: false,
          noteRequired: true,
          judgementFields: [],
        },
        {
          article: 'A18_2',
          item: 7,
          publicOnly: true,
          contract: false,
          selectable: false,
          listOnly: false,
          noteRequired: false,
          judgementFields: [],
        },
      ],
    }),
});
/** 보류에 이어진 열린 열람 요구 하나 (정보주체 요구 기록) */
const openAccess = {
  id: 70,
  requestedOn: '2026-12-01',
  channel: 'EMAIL' as const,
  deadline: '2026-12-11',
  note: null,
  answeredOn: null,
  closed: false,
  editableHere: true,
};
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
/** 보류 상세(`/retention-holds/4`)를 열고 본문을 돌려준다 */
const openHold = async (client: ApiClient) => {
  mountApp(client, '/retention-holds/4');
  await heading('폼 제출(문의) 31번 보류');
  return within(screen.getByRole('main'));
};
/** 새 보류 등록 화면(`/retention-holds/new`)의 본문 */
const addForm = () => within(screen.getByRole('main'));
/** 번호로 찾아 찾은 대상에서 그 번호를 고른다. 번호를 직접 적는 칸은 없다 */
const pickTarget = async (form: ReturnType<typeof addForm>, id: number) => {
  await waitFor(() => {
    expect(form.getByRole('button', { name: / 찾기$/ })).toBeDefined();
  });
  const button = form.getByRole('button', { name: / 찾기$/ }).textContent;
  await pickFrom(button, String(id), [`${id === 41 ? '김회원' : 'inquiry'} (${id}번)`]);
};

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

describe('법적 보류', () => {
  it('살아 있는 보류의 대상, 만료일과 상태, 사유, 근거 번호를 보인다', async () => {
    const backend = createBackend(routes());

    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    const table = within(await screen.findByRole('table', { name: /법적 보류/ }));
    const row = within(
      table.getByRole('rowheader', { name: '폼 제출(문의) 31번' }).closest('tr') as HTMLElement,
    );
    expect(row.getByText('보류 중')).toBeDefined();
    expect(row.getByText('보전 요청 공문')).toBeDefined();
    expect(row.getByText('시험-2026-0199')).toBeDefined();
    expect(row.getByText('기타')).toBeDefined();
  });

  it('보류 목록이 늦게 와도 표가 늘어 아래를 밀지 않게 다 온 뒤 한 번에 보인다', async () => {
    const list = heldRoute(() => json(200, page([hold()])));
    const backend = createBackend({
      ...routes(),
      [LIST]: list.route,
    });
    mountApp(backend.client, '/retention-holds');
    // 보류 목록은 종류가 온 뒤에 묻는다
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('region', { name: '보류 목록', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('region', { name: '보류 목록' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      list.release();
      await Promise.resolve();
    });
    await heading('법적 보류');
    expect(screen.getByRole('region', { name: '보류 목록' })).toBeDefined();
    expect(screen.getByRole('table', { name: /법적 보류/ })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('끝난 보류도 보기를 켜면 해제된 보류가 작업 없이 상세로 가는 링크로 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      [LIST_ALL]: () =>
        json(
          200,
          page([
            hold({ active: false, releasedAt: '2026-12-03T01:00:00Z', releasedByName: '김관리' }),
          ]),
        ),
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    fireEvent.click(screen.getByRole('checkbox', { name: '해제했거나 만료된 보류도 보기' }));
    // 고르기만 해서는 목록이 바뀌지 않고 [적용]을 눌러야 바뀐다
    expect(screen.queryByText('해제됨')).toBeNull();
    expect(screen.queryByText(/끝난 날부터 7일 뒤에 자동으로 삭제됩니다/)).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    expect(await screen.findByText('해제됨')).toBeDefined();
    // 끝난 보류의 기록이 언제 사라지는지 목록 위에서 알린다
    expect(screen.getByText(/끝난 날부터 7일 뒤에 자동으로 삭제됩니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '폼 제출(문의) 31번 관리' })).toBeNull();
    expect(screen.getByRole('link', { name: '폼 제출(문의) 31번' }).getAttribute('href')).toBe(
      '/manage-7f3a/retention-holds/4',
    );
  });

  it('등록: 만료일이 없으면 보내지 않고, 기간은 회원을 골랐을 때만 받는다', async () => {
    const backend = createBackend({
      ...routes(),
      [ADD]: () => json(201, hold({ id: 9, targetType: 'member', targetTypeLabel: '회원' })),
      [PREVIEW]: () =>
        json(200, {
          snapshots: true,
          counts: [{ type: 'member', label: '회원', count: 1 }],
          files: 0,
          bytes: 0,
        }),
    });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    const form = addForm();

    expect(form.queryByLabelText(/기간 시작/)).toBeNull();
    chooseOption(form.getByRole('combobox', { name: '대상의 종류' }), 'member');
    // 처음에는 "모든 기간"이 골라져 있다. 기간을 정하면 날짜 칸이 나온다
    expect(form.queryByLabelText(/기간 시작/)).toBeNull();
    fireEvent.click(form.getByRole('radio', { name: '기간 정함' }));
    fireEvent.change(form.getByLabelText(/기간 시작/), { target: { value: '2026-10-01' } });
    fireEvent.change(form.getByLabelText(/기간 끝/), { target: { value: '2026-10-31' } });
    const dialog = await openPicker('회원 찾기');
    expect(dialog.getByText(/이메일은 주소 전체를 입력해 주세요/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    await pickTarget(form, 41);
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '보전 요청 공문' },
    });
    fireEvent.click(form.getByRole('radio', { name: /영장·법원 명령/ }));
    fireEvent.change(form.getByRole('textbox', { name: /영장\(명령\) 번호/ }), {
      target: { value: '시험-2026-0301' },
    });
    fireEvent.click(form.getByRole('radio', { name: '있음' }));
    fireEvent.change(form.getByRole('textbox', { name: /보전 범위/ }), {
      target: { value: '2026년 10월의 글' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /열람·탈퇴 요구의 처리/ }), {
      target: { value: '평소대로 처리' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /통지 예정 시기/ }), {
      target: { value: '기소 뒤' },
    });
    fireEvent.click(
      form.getByRole('checkbox', { name: /보전할 필요가 없어지면 우리에게 알려 달라고/ }),
    );
    fireEvent.click(form.getByRole('checkbox', { name: /민감정보 동의/ }));
    // 영장 근거는 등록하는 순간 사본을 뜨므로 먼저 보관할 내용을 확인한다
    fireEvent.click(form.getByRole('button', { name: '보관할 내용 확인' }));

    const expires = form.getByLabelText(/만료일/);
    expect(form.getByText('만료일을 오늘이거나 그 뒤의 날로 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(expires);
    expect(backend.count(PREVIEW)).toBe(0);
    expect(backend.count(ADD)).toBe(0);

    fireEvent.change(expires, { target: { value: '2099-03-31' } });
    fireEvent.click(form.getByRole('button', { name: '보관할 내용 확인' }));
    await form.findByRole('heading', { name: '등록하면 따로 보관할 내용' });
    expect(backend.count(ADD)).toBe(0);
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    // 등록하면 보류 목록으로 돌아가 알린다
    await heading('법적 보류');
    expect((await notice()).getByText('회원 41번에 보류를 등록했습니다.')).toBeDefined();
    expect(backend.bodyOf(ADD)).toEqual({
      targetType: 'member',
      targetId: 41,
      periodFrom: '2026-10-01',
      periodTo: '2026-10-31',
      basis: 'COURT_ORDER',
      reason: '보전 요청 공문',
      reference: '시험-2026-0301',
      secrecy: true,
      scope: '2026년 10월의 글',
      accessHandling: '평소대로 처리',
      noticePlan: '기소 뒤',
      releaseContactRequested: true,
      consentItems: ['SENSITIVE'],
      expiresOn: '2099-03-31',
    });
  });

  it('등록: 대상 상세에서 오면 종류와 번호로 찾아 그 대상을 고른 채로 연다(등록은 직접 누른다)', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds/new?targetType=member&targetId=41');
    await heading('보류 등록');
    const form = addForm();

    // 종류는 회원으로 골라져 있고 번호로 이름을 물었다
    expect(await form.findByRole('button', { name: '김회원 (41번) 제거' })).toBeDefined();
    expect(form.getByRole('list', { name: '선택한 회원' })).toBeDefined();
    expect(backend.count(TARGET_MEMBER)).toBe(1);
    expect(backend.count(ADD)).toBe(0);
  });

  it('등록: 서버가 접속 로그 보전을 받지 않는 구성이면 접속 로그를 남기는 곳에 요청하라고 안내한다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');

    expect(
      addForm().getByText(/여기서 접속 로그를 보존할 수 없습니다\. 접속 로그의 보전이 필요하면/),
    ).toBeDefined();
  });

  it('등록: 접속 로그 종류가 있으면 받지 않는다는 안내를 보이지 않는다', async () => {
    const backend = createBackend({
      ...routes(),
      [TYPES]: () =>
        json(200, [...types, { type: 'access-log', label: '접속 로그', memberScope: false }]),
    });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');

    await waitFor(() => {
      expect(
        optionsOf(addForm().getByRole('combobox', { name: /대상의 종류/ })).map(
          (option) => option.textContent,
        ),
      ).toContain('접속 로그');
    });
    expect(addForm().queryByText(/여기서 접속 로그를 보존할 수 없습니다/)).toBeNull();
  });

  it('등록: 근거를 고르지 않으면 보내지 않고 근거 칸으로 초점을 옮긴다', async () => {
    const backend = createBackend({ ...routes(), [ADD]: () => json(201, hold()) });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    const form = addForm();

    await pickTarget(form, 31);
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '보전 요청 공문' },
    });
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '2099-03-31' } });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    expect(form.getByText('보류의 근거를 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(form.getByRole('radio', { name: /영장·법원 명령/ }));
    expect(backend.count(ADD)).toBe(0);
  });

  it('만료일 변경은 새 만료일과 사유, 읽었을 때의 버전을 보낸다', async () => {
    const backend = createBackend({
      ...routes(),
      [EXTEND]: () => json(200, hold({ expiresOn: '2099-06-30', version: 3 })),
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
    const form = within(
      screen.getByRole('dialog', { name: '폼 제출(문의) 31번 보류의 만료일 변경' }),
    );
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '2099-06-30' } });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '수사가 이어짐' },
    });
    fireEvent.click(form.getByRole('button', { name: '만료일 저장' }));

    expect(await actionFinished('폼 제출(문의) 31번 보류의 만료일을 변경했습니다.')).toBeDefined();
    expect(backend.bodyOf(EXTEND)).toEqual({
      expiresOn: '2099-06-30',
      reason: '수사가 이어짐',
      version: 2,
    });
  });

  it('만료됐어도 서버가 연장할 수 있다고 알린 보류는 만료일만 변경할 수 있고, 아니면 할 일이 없다', async () => {
    // 백업에서 복구한 뒤 며칠: 백업 뒤에 연장한 만료일이 사라져 만료로 돌아온 보류
    const backend = createBackend({
      ...routes(),
      [LIST_ALL]: () =>
        json(
          200,
          page([
            hold({ active: false, extendable: true, expiresOn: '2026-01-31' }),
            hold({
              id: 5,
              targetId: 32,
              active: false,
              extendable: false,
              expiresOn: '2025-12-31',
            }),
          ]),
        ),
    });
    mountApp(backend.client, '/retention-holds?ended=1');
    await heading('법적 보류');

    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    expect(screen.getByRole('menuitem', { name: '만료일 변경' })).toBeDefined();
    expect(screen.queryByRole('menuitem', { name: '보류 해제' })).toBeNull();
    expect(screen.queryByRole('button', { name: '폼 제출(문의) 32번 관리' })).toBeNull();
  });

  it('만료일 변경의 사유를 입력하다 닫으면 묻는다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' });
    await expectCloseGuarded({
      name: '폼 제출(문의) 31번 보류의 만료일 변경',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '폼 제출(문의) 31번 관리' }));
        fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
      },
      field: (dialog) => dialog.getByLabelText(/^사유/),
      value: '수사가 이어짐',
    });
  });

  it('만료일 변경에서 비운 칸은 한 번에 모두 표시한다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
    const form = within(
      screen.getByRole('dialog', { name: '폼 제출(문의) 31번 보류의 만료일 변경' }),
    );
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '' } });
    fireEvent.click(form.getByRole('button', { name: '만료일 저장' }));
    expect(form.getByText('만료일을 오늘이거나 그 뒤의 날로 입력해 주세요.')).toBeDefined();
    expect(form.getByText(/^사유를 입력해 주세요/)).toBeDefined();
    expect(document.activeElement).toBe(form.getByLabelText(/만료일/));
    expect(backend.count(EXTEND)).toBe(0);
  });

  it('처리하는 중임은 누른 버튼 가까이 한 곳에서만 알린다(만료일 변경은 대화상자 안, 보류 해제는 목록 아래)', async () => {
    let answerExtend: (response: Response) => void = () => undefined;
    let answerRelease: (response: Response) => void = () => undefined;
    const backend = createBackend({
      ...routes(),
      // 테스트가 풀 때까지 답하지 않는다
      [EXTEND]: () =>
        new Promise<Response>((resolve) => {
          answerExtend = resolve;
        }),
      [RELEASE]: () =>
        new Promise<Response>((resolve) => {
          answerRelease = resolve;
        }),
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    const working = () =>
      screen.getAllByRole('status').filter((status) => status.textContent === '처리하는 중입니다.');

    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
    const region = screen.getByRole('dialog', { name: '폼 제출(문의) 31번 보류의 만료일 변경' });
    const form = within(region);
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '2099-06-30' } });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '수사가 이어짐' },
    });
    fireEvent.click(form.getByRole('button', { name: '만료일 저장' }));

    // 만료일 변경 중: 대화상자의 상태 줄 하나만 읽는다
    await waitFor(() => {
      expect(working()).toHaveLength(1);
    });
    expect(region.contains(working()[0] ?? null)).toBe(true);

    answerExtend(json(200, hold({ expiresOn: '2099-06-30', version: 3 })));
    expect(await actionFinished('폼 제출(문의) 31번 보류의 만료일을 변경했습니다.')).toBeDefined();
    await waitFor(() => {
      expect(working()).toHaveLength(0);
    });

    // 보류 해제 중: 목록 아래 상태 줄 하나만 읽는다
    fireEvent.click(screen.getByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    const dialog = within(screen.getByRole('dialog', { name: '보류 해제' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '종결 통보' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '보류 해제' }));
    await waitFor(() => {
      expect(working()).toHaveLength(1);
    });
    const list = screen.getByRole('region', { name: '보류 목록' });
    expect(list.contains(working()[0] ?? null)).toBe(true);

    answerRelease(json(200, hold({ active: false, version: 4 })));
    expect(
      await (await notice()).findByText('폼 제출(문의) 31번의 보류를 해제했습니다.'),
    ).toBeDefined();
  });

  it('만료일 변경이 409를 받으면 최신 목록을 다시 불러오는 동안 저장할 수 없고, 그려진 뒤에 알리며 최신 버전으로 다시 보낸다', async () => {
    let reloaded: (response: Response) => void = () => undefined;
    let extendCalls = 0;
    const backend = createBackend({
      ...routes(),
      // 처음은 바로, 409 뒤의 다시 불러오기는 테스트가 풀 때까지 늦춘다. 그사이 다른 사람이 사유를 고쳤다(버전 3)
      [LIST]: () =>
        backend.count(LIST) === 2
          ? new Promise<Response>((resolve) => {
              reloaded = resolve;
            })
          : json(200, page([hold(backend.count(LIST) === 1 ? {} : { version: 4 })])),
      [EXTEND]: () =>
        (extendCalls += 1) === 1
          ? problem(409, 'conflict')
          : json(200, hold({ expiresOn: '2099-06-30', version: 4 })),
    });

    // 바쁜 브라우저처럼 쿼리 결과가 화면에 닿는 차례(`notifyManager`)를 늦춘다: 그사이 다른 그리기가 먼저 끝난다
    notifyManager.setScheduler((callback) => setTimeout(callback, 30));
    onTestFinished(() => {
      notifyManager.setScheduler((callback) => setTimeout(callback, 0));
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
    const form = within(
      screen.getByRole('dialog', { name: '폼 제출(문의) 31번 보류의 만료일 변경' }),
    );
    const save = () => form.getByRole('button', { name: '만료일 저장' });
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '2099-06-30' } });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '수사가 이어짐' },
    });
    fireEvent.click(save());

    await waitFor(() => {
      expect(backend.count(LIST)).toBe(2);
    });
    // 다시 불러오는 중: 저장도 닫기도 행의 작업도 쓸 수 없고 눌러도 보내지 않는다. 아직 알리지 않는다
    expect(save().getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(save());
    expect(backend.count(EXTEND)).toBe(1);
    fireEvent.click(form.getByRole('button', { name: '취소' }));
    expect(
      screen.getByRole('dialog', { name: '폼 제출(문의) 31번 보류의 만료일 변경' }),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    for (const name of ['만료일 변경', '보류 해제']) {
      expect(screen.getByRole('menuitem', { name }).getAttribute('aria-disabled'), name).toBe(
        'true',
      );
    }
    fireEvent.keyDown(screen.getByRole('menuitem', { name: '보류 해제' }), { key: 'Escape' });
    expect(screen.queryByText(/detail of conflict/)).toBeNull();

    reloaded(json(200, page([hold({ reason: '보전 요청 공문(보완)', version: 3 })])));
    // 알림이 보일 때는 이미 최신 목록(버전 3)이 그려져 있다
    // 대화상자 안에 알린다: 대화상자 뒤에 또 다른 창을 띄우지 않는다
    const conflict = await form.findByText(/detail of conflict/);
    expect(conflict.textContent).toContain('최신 내용을 다시 불러왔습니다');
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(form.getByLabelText<HTMLInputElement>(/만료일/).value).toBe('2099-06-30');
    expect(screen.getByText('보전 요청 공문(보완)')).toBeDefined();
    expect(save().getAttribute('aria-disabled')).toBeNull();

    // 적은 칸은 그대로 두고 다시 저장하면 최신 버전으로 보낸다
    fireEvent.click(save());
    expect(await actionFinished('폼 제출(문의) 31번 보류의 만료일을 변경했습니다.')).toBeDefined();
    expect(backend.bodyOf(EXTEND)).toEqual({
      expiresOn: '2099-06-30',
      reason: '수사가 이어짐',
      version: 3,
    });
    expect(backend.count(EXTEND)).toBe(2);
  });

  it('보류 해제는 사유를 받아 버전과 함께 보낸다', async () => {
    const backend = createBackend({
      ...routes(),
      [RELEASE]: refusedFirst(() => json(200, hold({ active: false, version: 3 }))),
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    const dialog = within(screen.getByRole('dialog', { name: '보류 해제' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '종결 통보' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '보류 해제' }));
    await retryInDialog('보류 해제');

    expect((await notice()).getByText('폼 제출(문의) 31번의 보류를 해제했습니다.')).toBeDefined();
    expect(backend.bodyOf(RELEASE)).toEqual({ reason: '종결 통보', version: 2 });
  });

  it('보류를 푼 뒤 목록을 다시 받지 못해도 서버의 답으로 해제됨을 보이고, 다시 받지 못했다고 알린다', async () => {
    const active = courtOrderHold();
    const backend = createBackend({
      ...routes(),
      [LIST]: () =>
        backend.count(LIST) === 1
          ? json(200, page([active]))
          : problem(500, 'internal', { title: '서버 오류' }),
      [SNAPSHOTS]: () => json(200, []),
      [RELEASE]: () =>
        json(200, {
          ...active,
          active: false,
          extendable: false,
          releasedAt: '2026-12-06T01:00:00Z',
          version: 3,
        }),
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    const dialog = within(screen.getByRole('dialog', { name: '보류 해제' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '종결 통보' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '보류 해제' }));

    expect(
      await (await notice()).findByText('폼 제출(문의) 31번의 보류를 해제했습니다.'),
    ).toBeDefined();
    expect(screen.getByText('해제됨')).toBeDefined();
    expect(screen.queryByText('보류 중')).toBeNull();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeDefined();
    // 끝난 보류에는 다시 푸는 작업이 없다
    expect(screen.queryByRole('button', { name: '폼 제출(문의) 31번 관리' })).toBeNull();
  });

  it('409 뒤 최신 목록을 다시 불러오는 동안 행의 작업을 쓸 수 없고, 최신 목록이 그려진 뒤에 알리며 최신 버전으로 보낸다', async () => {
    let reloaded: (response: Response) => void = () => undefined;
    let releases = 0;
    const backend = createBackend({
      ...routes(),
      // 처음은 바로, 409 뒤의 다시 불러오기는 테스트가 풀 때까지 늦춘다. 그사이 다른 사람이 사유를 고쳤다(버전 3)
      [LIST]: () =>
        backend.count(LIST) === 2
          ? new Promise<Response>((resolve) => {
              reloaded = resolve;
            })
          : json(200, page(backend.count(LIST) === 1 ? [hold()] : [])),
      [RELEASE]: () =>
        (releases += 1) === 1
          ? problem(409, 'conflict')
          : json(200, hold({ active: false, version: 4 })),
    });

    // 바쁜 브라우저처럼 쿼리 결과가 화면에 닿는 차례(`notifyManager`)를 늦춘다: 그사이 다른 그리기가 먼저 끝난다
    notifyManager.setScheduler((callback) => setTimeout(callback, 30));
    onTestFinished(() => {
      notifyManager.setScheduler((callback) => setTimeout(callback, 0));
    });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    const actions = () => screen.getByRole('button', { name: '폼 제출(문의) 31번 관리' });
    const releaseWith = (reason: string) => {
      const dialog = within(screen.getByRole('dialog', { name: '보류 해제' }));
      fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
        target: { value: reason },
      });
      fireEvent.click(dialog.getByRole('button', { name: '보류 해제' }));
    };
    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    releaseWith('종결 통보');

    await waitFor(() => {
      expect(backend.count(LIST)).toBe(2);
    });
    // 다시 불러오는 중: 행의 작업은 쓸 수 없고 골라도 대화상자나 만료일 변경 칸이 열리지 않는다. 아직 알리지 않는다
    fireEvent.click(actions());
    for (const name of ['만료일 변경', '보류 해제']) {
      expect(screen.getByRole('menuitem', { name }).getAttribute('aria-disabled'), name).toBe(
        'true',
      );
    }
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByRole('region', { name: /만료일 변경/ })).toBeNull();
    expect(screen.queryByText(/detail of conflict/)).toBeNull();
    fireEvent.keyDown(screen.getByRole('menuitem', { name: '보류 해제' }), { key: 'Escape' });

    reloaded(json(200, page([hold({ reason: '보전 요청 공문(보완)', version: 3 })])));
    // 알림이 보일 때는 이미 최신 목록(버전 3)이 그려져 있다
    const conflict = await screen.findByText(/detail of conflict/);
    expect(conflict.textContent).toContain('최신 내용을 다시 불러왔습니다');
    expect(screen.getByText('보전 요청 공문(보완)')).toBeDefined();

    fireEvent.click(actions());
    await waitFor(() => {
      expect(
        screen.getByRole('menuitem', { name: '보류 해제' }).getAttribute('aria-disabled'),
      ).toBeNull();
    });
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    releaseWith('종결 통보');
    expect(
      await (await notice()).findByText('폼 제출(문의) 31번의 보류를 해제했습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(RELEASE)).toEqual({ reason: '종결 통보', version: 3 });
    expect(backend.count(RELEASE)).toBe(2);
  });

  it('보류 해제는 푼 뒤에 할 일(본인 통지, 답하지 않은 열람 요구)을 대화상자에 보인다', async () => {
    const pending = hold({
      basis: 'COURT_ORDER',
      basisLabel: '영장',
      secrecy: false,
      noticeExpectedAfterEnd: true,
      accessRequests: [openAccess],
    });
    const backend = createBackend({ ...routes(), [LIST]: () => json(200, page([pending])) });
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    fireEvent.click(await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '보류 해제' }));
    const dialog = within(screen.getByRole('dialog', { name: '보류 해제' }));

    expect(dialog.getByText('해제한 뒤에 할 일')).toBeDefined();
    expect(dialog.getByText(/본인에게 알리기로 정한 보류입니다/)).toBeDefined();
    expect(dialog.getByText(/답하지 않은 열람 요구가 있습니다/)).toBeDefined();
  });

  it('상세: 끝난 보류의 열린 열람 요구는 받은 날을 바꾸지 못하고 답한 날을 적어 보낸다', async () => {
    const ACCESS = 'POST /api/admin/retention-holds/4/access-request';
    const ended = hold({
      basis: 'COURT_ORDER',
      basisLabel: '영장',
      secrecy: true,
      active: false,
      releasedAt: '2026-12-03T01:00:00Z',
      accessRequests: [openAccess],
    });
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, ended),
      [ACCESS]: () =>
        json(200, {
          ...ended,
          accessRequests: [{ ...openAccess, answeredOn: '2026-12-02', closed: true }],
        }),
    });
    await openHold(backend.client);
    const section = within(screen.getByRole('region', { name: '본인의 열람 요구' }));
    // 답하지 않은 요구가 있으면 새 요구를 추가하지 않고 그 요구를 고친다
    expect(section.queryByRole('button', { name: '열람 요구 추가' })).toBeNull();
    expect(screen.getByText(/보류가 끝나도 열린 열람 요구에 답할 의무는 남습니다/)).toBeDefined();
    expect(
      screen.getByRole('link', { name: '정보주체 요구에서 보기' }).getAttribute('href'),
    ).toMatch(/\/privacy-requests\/70$/);
    fireEvent.click(section.getByRole('button', { name: /관리$/ }));
    fireEvent.click(screen.getByRole('menuitem', { name: '열람 요구 기록 수정' }));
    const dialog = within(screen.getByRole('dialog', { name: '열람 요구 기록 수정' }));
    expect(dialog.getByLabelText(/^받은 날/).hasAttribute('readonly')).toBe(true);
    expect(dialog.getByRole<HTMLInputElement>('radio', { name: '이메일' }).checked).toBe(true);
    fireEvent.change(dialog.getByLabelText(/^답한 날/), { target: { value: '2026-12-02' } });
    fireEvent.click(dialog.getByRole('button', { name: '열람 요구 기록 저장' }));

    expect(await actionDone('열람 요구 기록을 저장했습니다.')).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(backend.bodyOf(ACCESS)).toEqual({
      requestedOn: '2026-12-01',
      channel: 'EMAIL',
      note: null,
      answeredOn: '2026-12-02',
    });
  });

  it('상세: 그 밖의 사유로 건 보류도 이어진 정보주체 요구가 있으면 보인다', async () => {
    const other = hold({
      basis: 'OTHER',
      basisLabel: '그 밖의 사유',
      accessRequests: [openAccess],
    });
    const backend = createBackend({ ...routes(), [HOLD]: () => json(200, other) });
    await openHold(backend.client);
    expect(
      screen.getByRole('link', { name: '정보주체 요구에서 보기' }).getAttribute('href'),
    ).toMatch(/\/privacy-requests\/70$/);
  });

  it('상세: 끝났고 열린 열람 요구가 없는 보류에는 [열람 요구 추가]가 없다', async () => {
    const ended = hold({
      basis: 'COURT_ORDER',
      basisLabel: '영장',
      secrecy: true,
      active: false,
      releasedAt: '2026-12-03T01:00:00Z',
      accessRequests: [{ ...openAccess, answeredOn: '2026-12-02', closed: true }],
    });
    const backend = createBackend({ ...routes(), [HOLD]: () => json(200, ended) });
    await openHold(backend.client);
    expect(await screen.findByText(/에 받아 .*에 답했습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '열람 요구 추가' })).toBeNull();
    expect(screen.queryByRole('button', { name: /관리$/ })).toBeNull();
  });

  it('상세: 살아 있는 보류의 새 열람 요구는 받은 경로를 기본값 없이 고르게 한다 (시행령 제41조 ②)', async () => {
    const ACCESS = 'POST /api/admin/retention-holds/4/access-request';
    const active = hold({ basis: 'COURT_ORDER', basisLabel: '영장', secrecy: true });
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, active),
      [ACCESS]: () => json(200, { ...active, accessRequests: [openAccess] }),
    });
    await openHold(backend.client);
    const opener = screen.getByRole('button', { name: '열람 요구 추가' });
    opener.focus();
    fireEvent.click(opener);
    const dialog = within(screen.getByRole('dialog', { name: '열람 요구 추가' }));
    await waitFor(() => {
      expect(document.activeElement).toBe(dialog.getByLabelText(/^받은 날/));
    });
    fireEvent.change(dialog.getByLabelText(/^받은 날/), { target: { value: '2026-12-01' } });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(dialog.getByRole('button', { name: '열람 요구 추가' }));
    expect(backend.count(ACCESS)).toBe(0);
    expect(document.activeElement).toBe(dialog.getByRole('radio', { name: '홈페이지' }));

    fireEvent.click(dialog.getByRole('radio', { name: '이메일' }));
    fireEvent.click(dialog.getByRole('button', { name: '열람 요구 추가' }));
    expect(await actionDone('열람 요구 기록을 저장했습니다.')).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(ACCESS)).toEqual({
      requestedOn: '2026-12-01',
      channel: 'EMAIL',
      note: null,
      answeredOn: null,
    });
  });

  it('상세: 법령상 보존 의무의 보류는 보전조치 결과를 수사기관에 통보한 날과 메모를 적어 보낸다 (형사소송법 제215조의2 ⑤)', async () => {
    const AGENCY = 'POST /api/admin/retention-holds/4/agency-notice';
    const statutory = hold({
      basis: 'STATUTORY',
      basisLabel: '법령상 보존 의무',
      reasonType: null,
      investigation: {
        scope: '2026년 10월의 글',
        accessHandling: '평소대로 처리',
        noticePlan: '기소 뒤',
        releaseContactRequested: true,
        disclosure: 'HIDE_WHILE_HELD',
        consentNotice: null,
        choiceReason: '수사기관의 요청',
      },
    });
    let current = statutory;
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, current),
      [AGENCY]: () => {
        current = {
          ...statutory,
          version: 3,
          agencyNotifiedOn: '2026-12-02',
          agencyNoticeNote: '회신 공문으로 요청 부서에 통보',
        };
        return json(200, current);
      },
    });
    await openHold(backend.client);
    const section = within(
      await screen.findByRole('region', { name: '수사기관에 보전조치 결과 통보' }),
    );
    expect(
      section.getByText(
        /요청 시점의 사본을 따로 보관하며, 원본은 작성자가 평소대로 수정·삭제할 수 있습니다/,
      ),
    ).toBeDefined();

    fireEvent.click(section.getByRole('button', { name: '통보 기록 저장' }));
    expect(backend.count(AGENCY)).toBe(0);
    expect(document.activeElement).toBe(section.getByLabelText(/^통보한 날/));

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(section.getByLabelText(/^통보한 날/), { target: { value: '2026-12-02' } });
    fireEvent.change(section.getByLabelText(/^통보 메모/), {
      target: { value: ' 회신 공문으로 요청 부서에 통보 ' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(section.getByRole('button', { name: '통보 기록 저장' }));

    expect(await actionDone('통보 기록을 저장했습니다.')).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    // 저장한 뒤 다시 입력하면 다시 묻는다
    fireEvent.change(section.getByLabelText(/^통보 메모/), { target: { value: '고친 메모' } });
    expect(asksBeforeUnload()).toBe(true);
    expect(backend.bodyOf(AGENCY)).toEqual({
      agencyNotifiedOn: '2026-12-02',
      agencyNote: '회신 공문으로 요청 부서에 통보',
      version: 2,
    });
  });

  it('상세: 영장·법원 명령의 보류에는 보전조치 결과 통보 구역이 없다', async () => {
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, courtOrderHold()),
    });
    await openHold(backend.client);
    expect(await screen.findByRole('heading', { name: '본인 통지' })).toBeDefined();
    expect(screen.queryByRole('heading', { name: '수사기관에 보전조치 결과 통보' })).toBeNull();
  });

  it('등록: 기타는 진행 중인 사유를 골라야 하고 만료일을 90일 뒤로 채워 둔다', async () => {
    const backend = createBackend({
      ...routes(),
      [ADD]: () => json(201, hold()),
      [PREVIEW]: () =>
        json(200, {
          snapshots: true,
          counts: [{ type: 'form-submission', label: '폼 제출(문의)', count: 1 }],
          files: 0,
          bytes: 0,
        }),
    });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    await waitFor(() => {
      expect(backend.count(PROFILE)).toBe(1);
    });
    const form = addForm();

    await pickTarget(form, 31);
    fireEvent.click(form.getByRole('radio', { name: /^기타/ }));
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '분쟁 중' },
    });
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    expect(form.getByLabelText<HTMLInputElement>(/만료일/).value).toBe('2099-01-30');
    expect(form.getByText('진행 중인 사유를 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(form.getByRole('radio', { name: '수사·조사' }));
    expect(backend.count(ADD)).toBe(0);

    fireEvent.click(form.getByRole('radio', { name: '소송' }));
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    await waitFor(() => {
      expect(backend.count(ADD)).toBe(1);
    });
    expect(backend.bodyOf(ADD)).toEqual({
      targetType: 'form-submission',
      targetId: 31,
      basis: 'OTHER',
      reason: '분쟁 중',
      reasonType: 'LITIGATION',
      expiresOn: '2099-01-30',
    });
  });

  it('등록: 찾을 수 있는 종류는 말로 찾아 결과에서 대상을 고르고, 고르지 않으면 보내지 않는다', async () => {
    const SEARCH =
      'GET /api/admin/retention-holds/targets/form-submission?q=visitor&page=1&size=20';
    const backend = createBackend({
      ...routes(),
      [TYPES]: () =>
        json(200, [{ type: 'form-submission', label: '폼 제출(문의)', memberScope: false }]),
      [SEARCH]: () =>
        json(
          200,
          foundPage([
            candidateOf('form-submission', 31, 'inquiry', {
              author: '김가상',
              date: '2026-12-01',
              detail: 'vi***@example.com',
            }),
            candidateOf('form-submission', 12, ''),
          ]),
        ),
      [ADD]: () => json(201, hold()),
    });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    await waitFor(() => {
      expect(backend.count(PROFILE)).toBe(1);
    });
    const form = addForm();

    // 번호를 적는 칸은 없다
    expect(form.queryByRole('textbox', { name: /대상의 번호/ })).toBeNull();
    let dialog = await openPicker('폼 제출(문의) 찾기');
    // 검색어가 없으면 찾지 않는다
    fireEvent.click(dialog.getByRole('button', { name: '검색' }));
    expect(dialog.getByText('검색어를 입력해 주세요.')).toBeDefined();
    // 대화상자 안의 제출은 보류 등록이 아니라 검색이다
    searchPicker(dialog, 'visitor');
    const table = within(await dialog.findByRole('table'));
    const row = table.getByRole('rowheader', { name: /inquiry \(31번\)/ }).closest('tr');
    expect(row?.textContent).toMatch(/김가상.*2026\. 12\. 1\..*vi\*\*\*@example\.com/);
    expect(table.getByRole('radio', { name: '12번 선택' })).toBeDefined();
    // 상태를 주지 않는 결과에는 상태 열이 없다
    expect(table.queryByRole('columnheader', { name: '상태' })).toBeNull();
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    expect(backend.count(ADD)).toBe(0);

    fireEvent.click(form.getByRole('radio', { name: /^기타/ }));
    fireEvent.click(form.getByRole('radio', { name: '소송' }));
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '분쟁 중' },
    });
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));
    expect(form.getAllByText('보류할 대상을 찾아 하나를 선택해 주세요.').length).toBeGreaterThan(0);
    // 오류는 찾기 버튼의 설명이고 초점도 그 버튼이 받는다
    const button = form.getByRole('button', { name: '폼 제출(문의) 찾기' });
    expect(document.activeElement).toBe(button);
    expect(
      (button.getAttribute('aria-describedby') ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent)
        .join(' '),
    ).toContain('보류할 대상을 찾아 하나를 선택해 주세요.');
    expect(backend.count(ADD)).toBe(0);

    dialog = await openPicker('폼 제출(문의) 찾기');
    searchPicker(dialog, 'visitor');
    fireEvent.click(await dialog.findByRole('radio', { name: 'inquiry (31번) 선택' }));
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    await waitFor(() => {
      expect(backend.count(ADD)).toBe(1);
    });
    expect(backend.bodyOf(ADD)).toMatchObject({ targetType: 'form-submission', targetId: 31 });
  });

  it('등록: 법령상 보존 의무는 영리 목적이 아닌 사이트에 알리고, 본인에게 드러낼지를 기본값 없이 골라야 한다', async () => {
    const backend = createBackend({
      ...routes(),
      [ADD]: () => json(201, hold()),
      [PREVIEW]: () =>
        json(200, {
          snapshots: true,
          counts: [{ type: 'form-submission', label: '폼 제출(문의)', count: 1 }],
          files: 0,
          bytes: 0,
        }),
    });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    await waitFor(() => {
      expect(backend.count(PROFILE)).toBe(1);
    });
    const form = addForm();

    await pickTarget(form, 31);
    fireEvent.click(form.getByRole('radio', { name: /법령상 보존 의무/ }));

    expect(form.getByText(/영리 목적이 아닌 곳으로 설정되어/)).toBeDefined();
    const disclosure = form.getAllByRole('radio', { name: /^숨김|^본인에게 알림/ });
    expect(disclosure.map((radio) => (radio as HTMLInputElement).checked)).toEqual([
      false,
      false,
      false,
    ]);

    fireEvent.change(form.getByRole('textbox', { name: /근거 법령/ }), {
      target: { value: '형사소송법 제215조의2' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /보전 범위/ }), {
      target: { value: '접속 기록' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /열람·탈퇴 요구의 처리/ }), {
      target: { value: '평소대로' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /통지 예정 시기/ }), {
      target: { value: '모름' },
    });
    fireEvent.click(
      form.getByRole('checkbox', { name: /보전할 필요가 없어지면 우리에게 알려 달라고/ }),
    );
    fireEvent.change(form.getByRole('textbox', { name: /선택한 사유/ }), {
      target: { value: '수사기관의 요청' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /^사유/ }), {
      target: { value: '보전요청' },
    });
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '2099-03-31' } });
    fireEvent.click(form.getByRole('button', { name: '보관할 내용 확인' }));

    expect(form.getByText('본인에게 드러낼지 선택해 주세요.')).toBeDefined();
    expect(backend.count(PREVIEW)).toBe(0);
    expect(backend.count(ADD)).toBe(0);

    fireEvent.click(form.getByRole('radio', { name: /숨김\(보전 중만\)/ }));
    fireEvent.click(form.getByRole('button', { name: '보관할 내용 확인' }));
    await form.findByRole('heading', { name: '등록하면 따로 보관할 내용' });
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    await waitFor(() => {
      expect(backend.count(ADD)).toBe(1);
    });
    expect(backend.bodyOf(ADD)).toMatchObject({
      basis: 'STATUTORY',
      legalBasis: '형사소송법 제215조의2',
      disclosure: 'HIDE_WHILE_HELD',
      choiceReason: '수사기관의 요청',
    });
  });

  it('목록에서 대상의 이름을 누르면 상세 화면이 열리고, 위의 링크로 목록에 돌아간다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    fireEvent.click(await screen.findByRole('link', { name: '폼 제출(문의) 31번' }));
    await heading('폼 제출(문의) 31번 보류');
    expect(window.location.pathname).toBe('/manage-7f3a/retention-holds/4');
    // 목록의 행에 있던 내용이 상세에도 있다
    const main = within(screen.getByRole('main'));
    expect(main.getByText('보전 요청 공문')).toBeDefined();
    expect(main.getByText('시험-2026-0199')).toBeDefined();
    expect(main.getByText('보류 중')).toBeDefined();

    fireEvent.click(main.getByRole('link', { name: '법적 보류' }));
    await heading('법적 보류');
  });

  it('상세: 없는 보류의 주소이면 없다고 알리고 목록으로 가는 길을 보인다', async () => {
    const backend = createBackend({ ...routes(), [HOLD]: () => problem(404, 'not-found') });
    mountApp(backend.client, '/retention-holds/4');
    await heading('법적 보류 상세');

    expect(screen.getByText(/^없는 보류입니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();
    expect(within(screen.getByRole('main')).getByRole('link', { name: '법적 보류' })).toBeDefined();
  });

  it('제공한 자료 추가: 근거가 기타인 보류의 주소이면 폼 없이 이유를 알린다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds/4/provisions/new');
    await heading('수사기관에 제공한 자료 추가');

    expect(
      screen.getByText('근거가 "기타"인 보류에는 수사기관에 제공한 자료를 추가하지 않습니다.'),
    ).toBeDefined();
    expect(screen.queryByLabelText(/제공한 날/)).toBeNull();
  });

  it('만료일 변경을 취소하면 보내지 않고, 초점이 연 메뉴 버튼으로 돌아온다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    const opener = await screen.findByRole('button', { name: '폼 제출(문의) 31번 관리' });
    opener.focus();
    fireEvent.click(opener);
    fireEvent.click(screen.getByRole('menuitem', { name: '만료일 변경' }));
    const dialog = within(
      screen.getByRole('dialog', { name: '폼 제출(문의) 31번 보류의 만료일 변경' }),
    );
    await waitFor(() => {
      expect(document.activeElement).toBe(dialog.getByLabelText(/만료일/));
    });

    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(opener);
    });
    expect(backend.count(EXTEND)).toBe(0);
  });

  it('이미 보낸 통지를 다시 보내려 하면 언제 보냈는지 알리고, 취소하면 보내지 않으며 초점이 미리 보기 버튼으로 돌아온다', async () => {
    const backend = createBackend({
      ...routes(),
      [HOLD]: () =>
        json(
          200,
          courtOrderHold({ noticeSentAt: '2026-11-01T01:00:00Z', noticeSentByName: '김관리' }),
        ),
      [SNAPSHOTS]: () => json(200, []),
      [NOTICE_PREVIEW]: () =>
        json(200, { to: 'member-31@example.com', subject: '알림', text: '보관하고 있습니다.' }),
    });
    await openHold(backend.client);
    const preview = screen.getByRole('button', { name: '보낼 통지 미리 보기' });
    preview.focus();
    fireEvent.click(preview);

    const dialog = within(await screen.findByRole('alertdialog', { name: '통지 보내기' }));
    expect(dialog.getByText(/이미 보낸 통지입니다/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(preview);
    });
    expect(backend.count(NOTICE_SEND)).toBe(0);
  });

  it('상세: 통지를 미리 본 뒤 보낸다', async () => {
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, courtOrderHold()),
      [SNAPSHOTS]: () => json(200, []),
      [NOTICE_PREVIEW]: () =>
        json(200, { to: 'member-31@example.com', subject: '알림', text: '보관하고 있습니다.' }),
      [NOTICE_SEND]: () => json(200, courtOrderHold({ version: 3 })),
    });
    const detail = await openHold(backend.client);
    expect(detail.getByText('2026년 10월의 글')).toBeDefined();

    fireEvent.click(detail.getByRole('button', { name: '보낼 통지 미리 보기' }));
    // 받는 사람과 보낼 글을 확인 대화상자로 보이고, 거기서 눌러야 보낸다
    const dialog = within(await screen.findByRole('alertdialog', { name: '통지 보내기' }));
    expect(dialog.getByText(/받는 사람\(member-31@example\.com\)에게/)).toBeDefined();
    expect(dialog.getByText('보관하고 있습니다.')).toBeDefined();
    expect(backend.count(NOTICE_SEND)).toBe(0);
    fireEvent.click(dialog.getByRole('button', { name: '통지 보내기' }));
    expect((await notice()).getByText('통지를 보냈습니다.')).toBeDefined();
    expect(backend.bodyOf(NOTICE_SEND)).toEqual({ version: 2 });
  });

  it('수사기관에 제공한 자료 추가는 다른 화면에서 하고, 요청의 종류와 열람에서 보일지를 골라야 저장한다', async () => {
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, courtOrderHold()),
      [SNAPSHOTS]: () => json(200, []),
      [PROVISION]: () => json(201, courtOrderHold({ version: 3 })),
      'GET /api/admin/data-subjects/kinds?context=provisions': () =>
        json(200, {
          items: [
            { type: 'form-submission', label: '폼 제출(문의)', canGroup: false, groupFields: [] },
          ],
        }),
    });
    const holdDetail = await openHold(backend.client);
    // 상세에는 목록과 추가하는 화면으로 가는 링크만 있다
    expect(holdDetail.queryByLabelText(/제공한 날/)).toBeNull();
    fireEvent.click(holdDetail.getByRole('link', { name: '제공한 자료 추가' }));
    await heading('수사기관에 제공한 자료 추가');
    expect(window.location.pathname).toBe('/manage-7f3a/retention-holds/4/provisions/new');
    const detail = within(screen.getByRole('main'));
    expect(
      detail.getByText('영장에 따라 제공한 자료는 수사기관이 본인에게 알립니다.'),
    ).toBeDefined();
    expect(detail.getByText('「형사소송법」 제219조, 제106조 ④')).toBeDefined();

    // 보류 대상이 정보주체 종류의 기록이면 대상 정보주체에 저절로 들어가 구역을 더하지 않아도 된다
    expect(
      await detail.findByText(
        '보류 대상(폼 제출(문의) 31번)은 대상 정보주체에 자동으로 들어갑니다. 함께 넘긴 다른 정보주체가 있으면 대상 정보주체에 추가합니다.',
      ),
    ).toBeDefined();

    fireEvent.change(detail.getByLabelText(/제공한 날/), { target: { value: '2026-11-02' } });
    fireEvent.change(detail.getByRole('textbox', { name: /^받은 곳(?!의)/ }), {
      target: { value: '시험경찰서 수사과' },
    });
    fireEvent.change(detail.getByRole('textbox', { name: /제공 목적/ }), {
      target: { value: '사기 사건 수사' },
    });
    fireEvent.change(detail.getByRole('textbox', { name: /제공한 항목과 범위/ }), {
      target: { value: '글 3건' },
    });
    fireEvent.click(detail.getByRole('radio', { name: /^임의제출/ }));
    // 7호(범죄 수사)는 공공기관만 적용할 수 있어 목록에 없고, 요청서가 7호를 들었을 때 할 일이 읽힌다
    expect(detail.getByRole('radio', { name: /^제2호\(다른 법률/ })).toBeDefined();
    expect(detail.queryByRole('radio', { name: /^제7호\(/ })).toBeNull();
    expect(descriptionOf(detail.getByRole('radiogroup', { name: /^근거\(/ }))).toContain(
      '요청서가 7호를 들었더라도 2호 등 다른 근거가 있어야 합니다.',
    );
    fireEvent.click(detail.getByRole('radio', { name: /^숨김/ }));
    fireEvent.change(detail.getByRole('textbox', { name: /선택한 사유/ }), {
      target: { value: '수사기관의 요청' },
    });
    fireEvent.click(detail.getByRole('button', { name: '제공한 자료 추가' }));

    expect(backend.count(PROVISION)).toBe(0);
    expect(document.activeElement).toBe(detail.getByRole('radio', { name: /^제1호\(별도 동의\)/ }));

    fireEvent.click(detail.getByRole('radio', { name: /^제2호\(다른 법률의 특별한 규정\)/ }));
    fireEvent.change(detail.getByRole('textbox', { name: /근거 조문과 사유/ }), {
      target: { value: '통신비밀보호법 제13조의2' },
    });
    fireEvent.change(detail.getByRole('textbox', { name: /받는 곳에 요청한 제한/ }), {
      target: { value: '수사 목적 외 이용 금지를 문서로 요청(제2026-11호)' },
    });
    fireEvent.change(detail.getByRole('textbox', { name: /숨기는 법적 근거/ }), {
      target: { value: '형사소송법 제215조의2 제8항' },
    });
    fireEvent.click(detail.getByRole('button', { name: '제공한 자료 추가' }));

    // 저장하면 보류 상세로 돌아가 알린다
    await heading('폼 제출(문의) 31번 보류');
    expect(
      await (await notice()).findByText('수사기관에 제공한 자료를 추가했습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(PROVISION)).toEqual({
      providedOn: '2026-11-02',
      recipient: '시험경찰서 수사과',
      purpose: '사기 사건 수사',
      items: '글 3건',
      requestType: 'VOLUNTARY',
      basisItem: 2,
      legalBasisNote: '통신비밀보호법 제13조의2',
      limitationRequest: '수사 목적 외 이용 금지를 문서로 요청(제2026-11호)',
      visibility: 'HIDDEN',
      hiddenBasis: '형사소송법 제215조의2 제8항',
      choiceReason: '수사기관의 요청',
      scopes: [],
    });
  });

  it('보류 목록에는 등록 폼이 없고 [보류 등록]이 다른 화면을 연다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');

    expect(screen.queryByRole('button', { name: '보류 등록' })).toBeNull();
    expect(
      screen.queryByRole('region', { name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구' }),
    ).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: '보류 등록' }));
    await heading('보류 등록');
    expect(window.location.pathname).toBe('/manage-7f3a/retention-holds/new');
    expect(screen.getAllByRole('link', { name: /법적 보류/ }).length).toBeGreaterThan(1);
  });

  it('열람 요구에 답변할 때 넣는 안내 문구를 정하지 않았을 때만 경고와 사이트 설정의 개인정보 처리방침 탭으로 가는 링크를 보인다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/retention-holds');
    await heading('법적 보류');
    expect(
      (
        await screen.findByRole('link', { name: '사이트 설정의 개인정보 처리방침 탭에서 정하기' })
      ).getAttribute('href'),
    ).toBe('/manage-7f3a/site-settings?tab=privacy');
  });

  it('열람 요구에 답변할 때 넣는 안내 문구를 정했으면 보류 화면에 경고가 없다', async () => {
    const decided = createBackend({
      ...routes(),
      [ACCESS_RESPONSE]: () => json(200, { ...undecided, choice: 'OMIT' }),
    });
    mountApp(decided.client, '/retention-holds');
    await heading('법적 보류');
    await waitFor(() => {
      expect(decided.count(ACCESS_RESPONSE)).toBe(1);
    });
    expect(
      screen.queryByRole('link', { name: '사이트 설정의 개인정보 처리방침 탭에서 정하기' }),
    ).toBeNull();
  });

  it('최고관리자가 아니면 화면을 열지 못한다', async () => {
    const backend = createBackend({
      ...routes(),
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [TYPES]: () => problem(403, 'forbidden'),
    });

    mountApp(backend.client, '/retention-holds');

    await waitFor(() => {
      expect(screen.queryByRole('heading', { level: 1 })).not.toBeNull();
    });
    expect(screen.queryByRole('region', { name: '보류 등록' })).toBeNull();
    expect(backend.count(TYPES)).toBe(0);
  });
});

describe('보류 사본', () => {
  const snapshot = (overrides: Partial<RetentionSnapshotView> = {}): RetentionSnapshotView => ({
    id: 1,
    targetType: 'member',
    targetTypeLabel: '회원',
    targetId: 41,
    via: 'DIRECT',
    memberId: 41,
    writtenAt: null,
    capturedAt: '2026-12-01T01:00:00Z',
    fieldCount: 2,
    fileCount: 0,
    fileBytes: 0,
    restricted: false,
    ...overrides,
  });
  const restrictedSnapshot = snapshot({
    id: 2,
    targetType: 'comment',
    targetTypeLabel: '댓글',
    targetId: 7,
    via: 'MEMBER',
    fieldCount: 1,
    fileCount: 1,
    fileBytes: 70,
    restricted: true,
  });
  const openCopies = async (client: ApiClient) => {
    await openHold(client);
    return within(screen.getByRole('region', { name: '보관한 사본' }));
  };

  it('등록: 회원 보류의 기간은 오늘 뒤로 정할 수 없고, 날짜 칸의 상한이 오늘이다', async () => {
    const backend = createBackend({ ...routes() });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    const form = addForm();

    chooseOption(form.getByRole('combobox', { name: '대상의 종류' }), 'member');
    fireEvent.click(form.getByRole('radio', { name: '기간 정함' }));
    const from = form.getByLabelText<HTMLInputElement>(/기간 시작/);
    const to = form.getByLabelText<HTMLInputElement>(/기간 끝/);
    expect(from.max).not.toBe('');
    expect(to.max).toBe(from.max);
    fireEvent.change(from, { target: { value: '2026-10-01' } });
    fireEvent.change(to, { target: { value: '2099-12-31' } });
    await pickTarget(form, 41);
    fireEvent.click(form.getByRole('radio', { name: /^기타/ }));
    fireEvent.click(form.getByRole('radio', { name: '소송' }));
    fireEvent.change(form.getByRole('textbox', { name: /^사유/ }), {
      target: { value: '분쟁' },
    });
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    expect(
      form.getByText(
        '기간의 끝은 오늘이거나 그 전이어야 합니다. 오늘 뒤에 생길 자료가 필요하면 그때 새 보류를 등록해 주세요.',
      ),
    ).toBeDefined();
    expect(backend.count(ADD)).toBe(0);
  });

  it('등록: 근거가 기타이면 보관할 내용을 묻지 않고 바로 등록한다', async () => {
    const backend = createBackend({ ...routes(), [ADD]: () => json(201, hold()) });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    const form = addForm();

    await pickTarget(form, 31);
    fireEvent.click(form.getByRole('radio', { name: /^기타/ }));
    expect(form.queryByRole('button', { name: '보관할 내용 확인' })).toBeNull();
    fireEvent.click(form.getByRole('radio', { name: '소송' }));
    fireEvent.change(form.getByRole('textbox', { name: /^사유/ }), {
      target: { value: '분쟁' },
    });
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    await heading('법적 보류');
    expect(backend.count(PREVIEW)).toBe(0);
    expect(backend.count(ADD)).toBe(1);
  });

  it('등록: 영장 근거는 보관할 건수·파일과 묻는 이유를 보여 주고 초점을 옮기며, 입력을 바꾸면 다시 확인한다', async () => {
    const backend = createBackend({
      ...routes(),
      [ADD]: () => json(201, hold({ id: 9, targetType: 'member', targetTypeLabel: '회원' })),
      [PREVIEW]: () =>
        json(200, {
          snapshots: true,
          counts: [
            { type: 'member', label: '회원', count: 1 },
            { type: 'comment', label: '댓글', count: 3 },
          ],
          files: 2,
          bytes: 2048,
        }),
    });
    mountApp(backend.client, '/retention-holds/new');
    await heading('보류 등록');
    const form = addForm();

    chooseOption(form.getByRole('combobox', { name: '대상의 종류' }), 'member');
    await pickTarget(form, 41);
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), {
      target: { value: '보전 요청 공문' },
    });
    fireEvent.click(form.getByRole('radio', { name: /영장·법원 명령/ }));
    fireEvent.change(form.getByRole('textbox', { name: /영장\(명령\) 번호/ }), {
      target: { value: '시험-2026-0301' },
    });
    fireEvent.click(form.getByRole('radio', { name: '있음' }));
    fireEvent.change(form.getByRole('textbox', { name: /보전 범위/ }), {
      target: { value: '회원 정보' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /열람·탈퇴 요구의 처리/ }), {
      target: { value: '평소대로 처리' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /통지 예정 시기/ }), {
      target: { value: '기소 뒤' },
    });
    fireEvent.click(
      form.getByRole('checkbox', { name: /보전할 필요가 없어지면 우리에게 알려 달라고/ }),
    );
    fireEvent.change(form.getByLabelText(/만료일/), { target: { value: '2099-03-31' } });
    fireEvent.click(form.getByRole('button', { name: '보관할 내용 확인' }));

    const title = await form.findByRole('heading', { name: '등록하면 따로 보관할 내용' });
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    const preview = within(form.getByRole('region', { name: '등록하면 따로 보관할 내용' }));
    expect(preview.getByText('회원 1건')).toBeDefined();
    expect(preview.getByText('댓글 3건')).toBeDefined();
    expect(preview.getByText('함께 보관할 파일 2개(2 KB)')).toBeDefined();
    expect(
      preview.getByText(/등록한 뒤에 수정하거나 새로 작성한 것은 보관하지 않으니/),
    ).toBeDefined();
    expect(backend.bodyOf(PREVIEW)).toMatchObject({ targetType: 'member', targetId: 41 });
    expect(backend.count(ADD)).toBe(0);

    // 입력을 바꾸면 미리 보기를 지우고 다시 확인하게 한다
    fireEvent.change(form.getByRole('textbox', { name: /보전 범위/ }), {
      target: { value: '회원 정보와 댓글' },
    });
    expect(form.queryByRole('heading', { name: '등록하면 따로 보관할 내용' })).toBeNull();
    fireEvent.click(form.getByRole('button', { name: '보관할 내용 확인' }));
    await form.findByRole('heading', { name: '등록하면 따로 보관할 내용' });
    expect(backend.count(PREVIEW)).toBe(2);
    fireEvent.click(form.getByRole('button', { name: '보류 등록' }));

    await heading('법적 보류');
    expect(backend.bodyOf(ADD)).toMatchObject({ basis: 'COURT_ORDER', scope: '회원 정보와 댓글' });
  });

  it('상세: 기타 근거의 보류에는 보관한 사본이 없다', async () => {
    const backend = createBackend({ ...routes() });
    await openHold(backend.client);

    expect(screen.queryByRole('region', { name: '보관한 사본' })).toBeNull();
    expect(backend.count(SNAPSHOTS)).toBe(0);
  });

  it('상세: 사본 목록은 내용 없이 보이고, 열람 제한은 색이 아니라 글로 알리며, 제한 없는 사본은 사유 없이 연다', async () => {
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, courtOrderHold()),
      [SNAPSHOTS]: () => json(200, [snapshot(), restrictedSnapshot]),
      [SNAPSHOT_1]: () =>
        json(200, {
          snapshot: snapshot(),
          fields: [
            { label: '이름', value: '최지영' },
            { label: '이메일', value: 'jiyoung@example.com' },
            { label: '가입한 때', value: '2026-12-24T16:41:47.507857Z' },
            { label: '회원 기록', value: '{"status":"ACTIVE"}' },
          ],
          files: [],
        }),
    });
    const part = await openCopies(backend.client);

    const table = within(await part.findByRole('table', { name: /^보관한 사본/ }));
    expect(table.getByRole('rowheader', { name: '회원 41번' })).toBeDefined();
    expect(table.getByText('보류한 회원이 작성한 것')).toBeDefined();
    expect(table.getByText('열람 제한: 사유 필요')).toBeDefined();
    expect(table.getByText('사유 없이 열람')).toBeDefined();
    expect(part.getByText(/가지고 있거나 보는 것만으로도 죄가 될 수 있습니다/)).toBeDefined();
    expect(part.queryByText('최지영')).toBeNull();

    fireEvent.click(table.getByRole('button', { name: '회원 41번의 보관한 내용 열기' }));

    const opened = await part.findByRole('heading', { name: '회원 41번의 보관한 내용' });
    await waitFor(() => {
      expect(document.activeElement).toBe(opened);
    });
    expect(part.getByText('jiyoung@example.com')).toBeDefined();
    // 시각과 기록은 저장된 형식이 아니라 읽을 수 있게 보인다
    expect(part.queryByText(/T16:41/)).toBeNull();
    expect(part.getByText(/2026.+12.+25.+1:41/)).toBeDefined();
    expect(part.getByText(/"status": "ACTIVE"/)).toBeDefined();
    expect(backend.count(SNAPSHOT_1)).toBe(1);
  });

  it('상세: 열람 제한 사본은 사유를 받아야 열리고, 그 사유로 연 그림은 먼저 흐리게 보인다', async () => {
    vi.stubGlobal(
      'createImageBitmap',
      vi.fn(() => Promise.resolve({ width: 1, height: 1, close: vi.fn() })),
    );
    const getContext = vi
      .spyOn(HTMLCanvasElement.prototype, 'getContext')
      .mockImplementation(() => ({ drawImage: vi.fn() }) as unknown as CanvasRenderingContext2D);
    onTestFinished(() => {
      getContext.mockRestore();
    });
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, courtOrderHold()),
      [SNAPSHOTS]: () => json(200, [restrictedSnapshot]),
      [SNAPSHOT_2]: refusedFirst(() =>
        json(200, {
          snapshot: restrictedSnapshot,
          fields: [{ label: '내용', value: '행사 사진' }],
          files: [
            { id: 5, name: 'photo.png', contentType: 'image/png', sizeBytes: 70, sha256: 'ab12' },
          ],
        }),
      ),
      [SNAPSHOT_FILE]: () =>
        json(200, {
          targetType: 'comment',
          targetId: 7,
          id: 5,
          name: 'photo.png',
          contentType: 'image/png',
          blurFirst: true,
          content: btoa('png'),
        }),
    });
    const part = await openCopies(backend.client);

    fireEvent.click(await part.findByRole('button', { name: '댓글 7번의 보관한 내용 열기' }));
    const dialog = within(screen.getByRole('dialog', { name: '열기' }));
    expect(dialog.getByText(/여는 사유를 입력해 주세요/)).toBeDefined();
    expect(backend.calls.some((call) => call.key.includes('/snapshots/2'))).toBe(false);
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '수사기관 제출 확인' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '열기' }));
    await retryInDialog('열기');

    await part.findByRole('heading', { name: '댓글 7번의 보관한 내용' });
    expect(backend.count(SNAPSHOT_2)).toBe(2);
    fireEvent.click(part.getByRole('button', { name: 'photo.png 파일 열기' }));

    const image = await part.findByRole('img', { name: '보관한 파일 photo.png' });
    expect(backend.count(SNAPSHOT_FILE)).toBe(1);
    expect(image.getAttribute('data-blurred')).toBe('true');
    expect(part.getByText(/흐리게 표시하고 있습니다/)).toBeDefined();
    fireEvent.click(part.getByRole('button', { name: '원본 보기' }));
    expect(image.getAttribute('data-blurred')).toBeNull();
  });

  it('상세: 수사기관 제출용 내보내기는 사유를 받아 ZIP을 받아 저장으로 넘긴다', async () => {
    const createObjectURL = vi.fn(() => 'blob:sample');
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() }));
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);
    onTestFinished(() => {
      click.mockRestore();
    });
    const backend = createBackend({
      ...routes(),
      [HOLD]: () => json(200, courtOrderHold()),
      [SNAPSHOTS]: () => json(200, [snapshot(), restrictedSnapshot]),
      [SNAPSHOT_EXPORT]: refusedFirst(
        () =>
          new Response('zip', {
            status: 200,
            headers: {
              'Content-Type': 'application/zip',
              'Content-Disposition': 'attachment; filename="hold-4-snapshots.zip"',
            },
          }),
      ),
    });
    const part = await openCopies(backend.client);

    fireEvent.click(await part.findByRole('button', { name: 'ZIP 다운로드' }));
    expect(backend.count(SNAPSHOT_EXPORT)).toBe(0);
    const dialog = within(screen.getByRole('dialog', { name: 'ZIP 다운로드' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '경찰서 공문' },
    });
    fireEvent.click(dialog.getByRole('button', { name: 'ZIP 다운로드' }));
    await retryInDialog('ZIP 다운로드');

    expect(
      await (await notice()).findByText(/^hold-4-snapshots\.zip\S* 다운로드했습니다\.$/),
    ).toBeDefined();
    expect(backend.count(SNAPSHOT_EXPORT)).toBe(2);
    expect(createObjectURL).toHaveBeenCalledTimes(1);
    expect(click).toHaveBeenCalledTimes(1);
  });

  it('상세: 끝난 보류는 사본을 파기했다고 알린다', async () => {
    const backend = createBackend({
      ...routes(),
      [HOLD]: () =>
        json(
          200,
          courtOrderHold({
            active: false,
            releasedAt: '2026-12-10T01:00:00Z',
            releasedByName: '김관리',
          }),
        ),
      [SNAPSHOTS]: () => json(200, []),
    });
    const part = await openCopies(backend.client);

    expect(await part.findByText('보류가 끝나 보관한 사본을 파기했습니다.')).toBeDefined();
    expect(part.queryByRole('button', { name: 'ZIP 다운로드' })).toBeNull();
  });
});
