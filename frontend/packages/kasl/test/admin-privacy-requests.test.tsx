// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  PrivacyRequestDetail,
  PrivacyRequestProfile,
  PrivacyRequestProvisions,
  PrivacyRequestSummary,
} from '../src/admin/privacy/requests-api.ts';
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
  actionFinished,
} from './admin-fixtures.tsx';
import { expectCloseGuarded, formLeaveQuestion } from './close-guard.ts';
import { foundPage, openPicker, searchPicker } from './picker-helpers.ts';
import { unmountAll } from './mounted.ts';
import { descriptionOf } from './visible-helpers.ts';
import { chooseOption } from './select-helpers.ts';

const PROFILE = 'GET /api/admin/privacy-requests/profile';
const LIST = 'GET /api/admin/privacy-requests?page=1&size=20';
const REGISTER = 'POST /api/admin/privacy-requests';
const DETAIL = 'GET /api/admin/privacy-requests/5';
const DECIDE = 'POST /api/admin/privacy-requests/5/decision';
const NOTICE = 'POST /api/admin/privacy-requests/5/notice';

const MENU: AdminMe['menus'][number] = {
  key: 'privacy-requests',
  label: '정보주체 요구',
  group: 'PRIVACY',
  zone: 'CORE',
  order: 30,
  personalData: true,
  actions: ['VIEW', 'CREATE', 'UPDATE'],
};

/** 메뉴 권한만 있는 담당자(최고관리자가 아님) */
const staff = (...actions: ('VIEW' | 'CREATE' | 'UPDATE')[]): AdminMe =>
  me({
    superAdmin: false,
    role: { id: 2, name: '개인정보 담당' },
    permissions: actions.map((action) => `privacy-requests:${action}`),
    menus: [MENU],
    superAdminFeatures: [],
  });
/** 최고관리자. 서버는 등록된 모든 메뉴의 모든 동작을 권한 목록에 담아 준다 */
const superAdmin = (): AdminMe =>
  me({
    permissions: ['privacy-requests:VIEW', 'privacy-requests:CREATE', 'privacy-requests:UPDATE'],
    menus: [MENU],
  });

const profile: PrivacyRequestProfile = {
  deadlineDays: 10,
  retentionYears: 3,
  alertDaysBefore: 3,
  today: '2026-12-12',
  refusalBases: [
    { basis: 'A35_4_1', publicOnly: false, kinds: ['ACCESS'] },
    { basis: 'A35_4_2', publicOnly: false, kinds: ['ACCESS'] },
    { basis: 'A35_4_3', publicOnly: true, kinds: ['ACCESS'] },
    { basis: 'A36_1', publicOnly: false, kinds: ['DELETION'] },
    { basis: 'A37_2_1', publicOnly: false, kinds: ['SUSPENSION', 'CONSENT_WITHDRAWAL'] },
    {
      basis: 'OTHER_LAW',
      publicOnly: false,
      kinds: ['ACCESS', 'CORRECTION', 'DELETION', 'SUSPENSION', 'CONSENT_WITHDRAWAL', 'OTHER'],
    },
  ],
  withdrawnContentTypes: [],
  contentLimit: 50,
  verificationRequestsMax: 10,
};

const summary = (overrides: Partial<PrivacyRequestSummary> = {}): PrivacyRequestSummary => ({
  id: 5,
  receivedOn: '2026-12-06',
  channel: 'EMAIL',
  kinds: ['ACCESS'],
  relation: 'SELF',
  dueOn: '2026-12-16',
  state: 'DUE_SOON',
  outcome: null,
  superAdminRequired: false,
  holdId: null,
  onlineUnverified: false,
  ...overrides,
});

const detail = (overrides: Partial<PrivacyRequestDetail> = {}): PrivacyRequestDetail => ({
  id: 5,
  receivedOn: '2026-12-06',
  channel: 'EMAIL',
  kinds: ['ACCESS'],
  relation: 'SELF',
  requestDetail: '문의 내용의 열람',
  identityCheck: null,
  representativeProof: null,
  representativeProofNote: null,
  subject: null,
  subjectRefs: [],
  unlistedChecks: [],
  recipientChecks: [],
  requesterName: '시험 요청인',
  requesterContact: 'requester@example.com',
  dueOn: '2026-12-16',
  state: 'DUE_SOON',
  deferredReason: null,
  deferredNotifiedOn: null,
  outcome: null,
  refusalBasis: null,
  refusalNote: null,
  objectionMethod: null,
  actionNote: null,
  notifiedOn: null,
  noticeMethod: null,
  closedAt: null,
  superAdminRequired: false,
  holdId: null,
  createdByName: '김관리',
  createdAt: '2026-12-06T01:00:00Z',
  updatedByName: null,
  updatedAt: null,
  version: 1,
  withdrawnContent: false,
  withdrawnChoice: null,
  withdrawnReason: null,
  contents: [],
  onlineUnverified: false,
  dismissible: false,
  unverifiedReason: null,
  verificationRequests: [],
  ...overrides,
});

const page = <T,>(items: T[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});

/** 상태 줄이 없는 동작의 실패를 보이는 오류 대화상자 */
const failure = async () =>
  within(await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' }));
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
const DETAIL_HEADING = /12\. 6\.에 받은 요구\(5번\)/;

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

describe('정보주체 요구 목록', () => {
  it('머리 안내, 기한과 남은 날·지난 날, 연기 중을 보이고 접수 권한이 있으면 [요구 접수]를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE')),
      [PROFILE]: () => json(200, profile),
      [LIST]: () =>
        json(
          200,
          page([
            summary(),
            summary({ id: 4, receivedOn: '2026-11-30', dueOn: '2026-12-10', state: 'OVERDUE' }),
            summary({ id: 3, receivedOn: '2026-11-20', dueOn: '2026-11-30', state: 'DEFERRED' }),
          ]),
        ),
    });
    mountApp(backend.client, '/privacy-requests');
    await heading('정보주체 요구');

    expect(
      screen.getByText(/받은 날부터 10일 안에 요구한 사람에게 결과를 알려야 합니다/),
    ).toBeDefined();
    expect(screen.getByText(/스스로 한 탈퇴·철회는 여기에 기록하지 않습니다/)).toBeDefined();
    // 자동 파기까지의 기간은 사이트가 고른 값(서버의 프로필)이다
    expect(
      screen.getByText(/처리를 마친 요구의 기록은 3년이 지나면 자동으로 파기됩니다/),
    ).toBeDefined();
    const table = within(await screen.findByRole('table', { name: /정보주체 요구/ }));
    expect(table.getByText(/^기한 .*16\.\(4일 남음\)$/)).toBeDefined();
    expect(table.getByText(/^기한 .*10\.\(2일 지남\)$/)).toBeDefined();
    expect(table.getByText(/^연기 중: /)).toBeDefined();
    expect(table.getByText('기한 임박')).toBeDefined();
    expect(screen.getByRole('link', { name: '요구 접수' })).toBeDefined();
  });

  it('정보주체의 뜻을 머리 안내에서 풀고, 기록이 하나도 없으면 [요구 접수]로 기록하라고 다음 단계를 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE')),
      [PROFILE]: () => json(200, profile),
      [LIST]: () => json(200, page([])),
    });
    mountApp(backend.client, '/privacy-requests');
    await heading('정보주체 요구');

    expect(screen.getByText(/정보주체\(개인정보의 주인인 회원·방문자 본인\)/)).toBeDefined();
    expect(
      await screen.findByText(
        '아직 기록한 요구가 없습니다. 본인에게서 열람·정정·삭제 등의 요구를 받으면 [요구 접수]로 기록합니다.',
      ),
    ).toBeDefined();
  });

  it('접수 권한이 없으면 [요구 접수]를 그리지 않고, 보류에 이어진 요구는 까닭 없이 "최고관리자 확인 필요"로만 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW')),
      [PROFILE]: () => json(200, profile),
      [LIST]: () => json(200, page([summary({ superAdminRequired: true })])),
    });
    mountApp(backend.client, '/privacy-requests');
    await heading('정보주체 요구');

    expect(await screen.findByText('최고관리자 확인 필요')).toBeDefined();
    expect(screen.queryByRole('link', { name: '요구 접수' })).toBeNull();
    expect(screen.queryByText(/보류/)).toBeNull();
  });
  it('보기를 고르기만 해서는 목록을 다시 받지 않고 [적용]을 눌러야 그 조건으로 받는다', async () => {
    const OPEN = 'GET /api/admin/privacy-requests?page=1&size=20&state=open';
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW')),
      [PROFILE]: () => json(200, profile),
      [LIST]: () => json(200, page([summary()])),
      [OPEN]: () => json(200, page([])),
    });
    mountApp(backend.client, '/privacy-requests');
    await heading('정보주체 요구');
    await screen.findByRole('table', { name: /정보주체 요구/ });

    chooseOption(screen.getByLabelText('보기'), 'open');
    expect(backend.count(OPEN)).toBe(0);
    fireEvent.click(
      within(screen.getByRole('search', { name: '정보주체 요구 검색 조건' })).getByRole('button', {
        name: '적용',
      }),
    );

    await waitFor(() => {
      expect(backend.count(OPEN)).toBe(1);
    });
  });
});

describe('요구 접수', () => {
  it('라디오는 기본값 없이 시작하고, 빠진 칸은 차례로 오류를 보이며 그 칸으로 초점을 옮긴다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [REGISTER]: () => json(201, detail()),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/privacy-requests/new');
    await heading('요구 접수');

    for (const group of [/받은 경로/, /요구한 사람/]) {
      const radios = within(screen.getByRole('radiogroup', { name: group })).getAllByRole('radio');
      expect(radios.some((radio) => (radio as HTMLInputElement).checked)).toBe(false);
    }
    // 개인정보보호위원회를 거친 요구(제35조 ②)는 공공기관만 받으므로 경로에 없다
    expect(screen.queryByRole('radio', { name: /개인정보보호위원회/ })).toBeNull();
    // 필수 칸마다 왜 묻는지를 보인다
    expect(screen.getByText(/수집한 창구와 같은 방법으로도 요구를 받아야 합니다/)).toBeDefined();
    expect(screen.getByText(/대리인은 위임장이 필요합니다/)).toBeDefined();
    expect(screen.getByText(/10일 기한을 받은 날부터 셉니다/)).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '접수' }));
    expect(
      screen.getByText('받은 날을 입력해 주세요. 오늘이거나 그 전이어야 합니다.'),
    ).toBeDefined();
    expect(document.activeElement).toBe(screen.getByLabelText(/^받은 날/));

    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '2026-12-06' } });
    fireEvent.click(screen.getByRole('button', { name: '접수' }));
    expect(screen.getByText('받은 경로를 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(screen.getByRole('radio', { name: '홈페이지' }));
    expect(backend.count(REGISTER)).toBe(0);

    fireEvent.click(screen.getByRole('radio', { name: '이메일' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.click(screen.getByRole('radio', { name: '본인' }));
    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '문의 내용의 열람' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /^이름/ }), {
      target: { value: '시험 요청인' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /^연락처/ }), {
      target: { value: 'requester@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '접수' }));

    await heading(DETAIL_HEADING);
    expect((await notice()).getByText('요구를 접수했습니다.')).toBeDefined();
    expect(backend.bodyOf(REGISTER)).toEqual({
      receivedOn: '2026-12-06',
      channel: 'EMAIL',
      kinds: ['ACCESS'],
      relation: 'SELF',
      representativeProof: null,
      representativeProofNote: null,
      requestDetail: '문의 내용의 열람',
      identityCheck: null,
      memberId: null,
      subjectRefs: [],
      requesterName: '시험 요청인',
      requesterContact: 'requester@example.com',
      withdrawnContent: false,
      version: 0,
    });
  });
  it('본인이면 확인 서류 칸이 없고, 위임받은 대리인은 위임장으로 정해져 고를 것 없이 기록된다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [REGISTER]: () => json(201, detail({ relation: 'DELEGATE' })),
      [DETAIL]: () => json(200, detail({ relation: 'DELEGATE' })),
    });
    mountApp(backend.client, '/privacy-requests/new');
    await heading('요구 접수');

    fireEvent.click(screen.getByRole('radio', { name: '본인' }));
    expect(screen.queryByText('받은 확인 서류')).toBeNull();

    fireEvent.click(
      screen.getByRole('radio', { name: '위임받은 대리인(「개인정보 보호법」 제38조 제1항)' }),
    );
    expect(screen.getByText('받은 확인 서류')).toBeDefined();
    expect(
      screen.getByText('위임장(「개인정보 처리 방법에 관한 고시」 별지 제11호서식)'),
    ).toBeDefined();
    expect(screen.queryByRole('radiogroup', { name: /받은 확인 서류/ })).toBeNull();

    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '2026-12-06' } });
    fireEvent.click(screen.getByRole('radio', { name: '서면(우편·팩스)' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '문의 내용의 열람' },
    });
    fireEvent.click(screen.getByRole('button', { name: '접수' }));

    await heading(DETAIL_HEADING);
    expect(backend.bodyOf(REGISTER)).toMatchObject({
      relation: 'DELEGATE',
      representativeProof: 'POWER_OF_ATTORNEY',
      representativeProofNote: null,
    });
  });

  it('요구의 정보주체 기록은 번호를 적지 않고 찾아서 여럿 고르며, 회원은 한 명뿐이고 상세에는 이름이 보인다', async () => {
    const candidate = (id: number, label: string) => ({
      ref: `member:${String(id)}`,
      type: 'member',
      id,
      label,
      secondary: 'ki***@example.com',
      date: '2026-11-03',
      status: '활성',
    });
    const kim = candidate(7, '김회원');
    const lee = candidate(8, '김회원둘');
    const saved = detail({ subject: 'member:7', subjectRefs: ['member:7'] });
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [REGISTER]: () => json(201, saved),
      [DETAIL]: () => json(200, saved),
      // 이 자리에는 회원·폼 제출·비회원 댓글을 고른다(100개까지, 회원은 하나)
      'GET /api/admin/data-subjects/kinds?context=privacy-requests': () =>
        json(200, {
          items: [
            { type: 'member', label: '회원', canGroup: false, groupFields: [] },
            { type: 'comment', label: '비회원 댓글', canGroup: false, groupFields: [] },
          ],
        }),
      'GET /api/admin/data-subjects/search?context=privacy-requests&type=member&q=%EA%B9%80%ED%9A%8C%EC%9B%90&page=1&size=20':
        () => json(200, foundPage([kim, lee])),
      'POST /api/admin/data-subjects/describe': () => json(200, { items: [kim], missing: [] }),
    });
    mountApp(backend.client, '/privacy-requests/new');
    await heading('요구 접수');
    const picker = within(screen.getByRole('group', { name: '이 요구의 정보주체 기록' }));
    expect(screen.queryByRole('textbox', { name: /회원 번호/ })).toBeNull();
    const dialog = await openPicker('정보주체 찾기');
    expect(
      dialog.getByText(
        '닉네임은 일부만 입력해도 찾습니다. 이메일과 전화번호, 문의를 보낸 사람의 이름은 전체를 정확히 입력해 주세요.',
      ),
    ).toBeDefined();
    searchPicker(dialog, '김회원');
    fireEvent.click(await dialog.findByLabelText('김회원 선택'));
    // 회원은 한 명만: 두 번째 회원은 더하지 않고 알린다
    fireEvent.click(dialog.getByLabelText('김회원둘 선택'));
    expect(
      dialog.getByText(
        '회원은 1명까지 선택할 수 있습니다. 변경하려면 선택한 사람에서 먼저 제외합니다.',
      ),
    ).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    expect(picker.getByRole('button', { name: '김회원 제거' })).toBeDefined();
    expect(picker.queryByRole('button', { name: '김회원둘 제거' })).toBeNull();

    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '2026-12-06' } });
    fireEvent.click(screen.getByRole('radio', { name: '이메일' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.click(screen.getByRole('radio', { name: '본인' }));
    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '문의 내용의 열람' },
    });
    fireEvent.click(screen.getByRole('button', { name: '접수' }));

    await heading(DETAIL_HEADING);
    expect(backend.bodyOf(REGISTER)).toMatchObject({ memberId: null, subjectRefs: ['member:7'] });
    const row = await screen.findByText('김회원');
    expect(row.closest('[data-kasl-data-subject-name]')).not.toBeNull();
    // 조회 권한만 있는 담당자도 볼 수 있게 이 요구의 번호를 함께 묻는다
    expect(backend.bodyOf('POST /api/admin/data-subjects/describe')).toEqual({
      context: 'privacy-requests',
      requestId: 5,
      refs: ['member:7'],
    });
    // 회원은 그 관리 화면으로 바로 가고, 간 화면 위에 이 요구로 돌아가는 링크가 있다
    const link = screen.getByRole('link', { name: '김회원' });
    expect(link.getAttribute('href')).toBe('/manage-7f3a/members/7?privacyRequest=5');
    fireEvent.click(link);
    const back = await screen.findByRole('link', { name: '정보주체 요구 5번으로 돌아가기' });
    expect(back.getAttribute('href')).toBe('/manage-7f3a/privacy-requests/5');
  });

  it('법정대리인을 고르면 빈틈 안내와 확인 서류 셋이 나타나고(접수 때는 필수 아님), "그 밖"이면 방법이 꼭 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [REGISTER]: () => json(201, detail({ relation: 'OTHER_LEGAL_REPRESENTATIVE' })),
      [DETAIL]: () => json(200, detail({ relation: 'OTHER_LEGAL_REPRESENTATIVE' })),
    });
    mountApp(backend.client, '/privacy-requests/new');
    await heading('요구 접수');

    // 만 14세 미만 아동의 법정대리인과 그 밖의 법정대리인(성년후견인 등)을 나눈다
    expect(
      screen.getByRole('radio', {
        name: '만 14세 미만 아동의 법정대리인(「개인정보 보호법」 제38조 제2항)',
      }),
    ).toBeDefined();
    fireEvent.click(
      screen.getByRole('radio', {
        name: '그 밖의 법정대리인(성년후견인 등, 「개인정보 보호법 시행령」 제45조 제1항 제1호)',
      }),
    );
    expect(screen.getByText('법정대리인의 서류는 사례마다 선택합니다')).toBeDefined();
    expect(screen.getByText(/글자대로 읽으면 법정대리인도 정보주체의 위임장을/)).toBeDefined();
    expect(screen.getByText(/판례나 해석이 없어 미리 정해 두지 않았습니다/)).toBeDefined();
    const proof = screen.getByRole('radiogroup', { name: /받은 확인 서류/ });
    expect(proof.getAttribute('aria-required')).toBeNull();
    expect(
      within(proof)
        .getAllByRole('radio')
        .map((radio) => radio.getAttribute('value')),
    ).toEqual(['', 'POWER_OF_ATTORNEY', 'LEGAL_REPRESENTATION_DOCUMENT', 'OTHER']);
    // 비운 상태도 선택지로 보인다: 라디오는 한 번 고르면 풀 수 없어 되돌릴 길이 된다
    expect(
      within(proof)
        .getAllByRole('radio')
        .filter((radio) => (radio as HTMLInputElement).checked)
        .map((radio) => radio.getAttribute('value')),
    ).toEqual(['']);
    expect(within(proof).getByRole('radio', { name: '아직 확인하지 않음' })).toBeDefined();
    // 원문·번호를 남기지 말라는 안내
    expect(within(proof).getByText(/서류의 원문이나 번호는 입력하지 마세요/)).toBeDefined();
    expect(screen.queryByRole('textbox', { name: /확인한 방법/ })).toBeNull();

    fireEvent.click(within(proof).getByRole('radio', { name: /^그 밖의 방법/ }));
    const note = screen.getByRole('textbox', { name: /확인한 방법/ });
    expect((note as HTMLInputElement).required).toBe(true);
    // 브라우저 maxLength로 자르지 않고 글자 수 한도를 칸의 설명으로 알린다
    expect(note.getAttribute('maxlength')).toBeNull();
    expect(note.getAttribute('aria-describedby')).toContain(`${note.id}-limit`);
    expect(document.getElementById(`${note.id}-limit`)?.textContent).toBe(
      '최대 200자까지 입력할 수 있습니다.',
    );

    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '2026-12-06' } });
    fireEvent.click(screen.getByRole('radio', { name: '방문' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '가입 정보 열람' },
    });
    fireEvent.click(screen.getByRole('button', { name: '접수' }));
    expect(screen.getByText('대리권을 확인한 방법을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(note);
    expect(backend.count(REGISTER)).toBe(0);

    fireEvent.change(note, { target: { value: '후견 개시 심판문을 보고 돌려줌' } });
    fireEvent.click(screen.getByRole('button', { name: '접수' }));

    await heading(DETAIL_HEADING);
    expect(backend.bodyOf(REGISTER)).toMatchObject({
      relation: 'OTHER_LEGAL_REPRESENTATIVE',
      representativeProof: 'OTHER',
      representativeProofNote: '후견 개시 심판문을 보고 돌려줌',
    });
  });
});

describe('요구 상세의 대리인 확인 서류', () => {
  it('법정대리인의 요구는 확인 서류를 고르지 않으면 결정하지 못하고, 고른 서류를 보낸다', async () => {
    const child = {
      relation: 'LEGAL_REPRESENTATIVE' as const,
      identityCheck: '방문해 신분증 확인',
    };
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail(child)),
      [DECIDE]: () =>
        json(
          200,
          detail({
            ...child,
            representativeProof: 'LEGAL_REPRESENTATION_DOCUMENT',
            outcome: 'DONE',
            version: 2,
          }),
        ),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    const proof = screen.getByRole('radiogroup', { name: /받은 확인 서류/ });
    expect(proof.getAttribute('aria-required')).toBe('true');
    expect(screen.getByText('법정대리인의 서류는 사례마다 선택합니다')).toBeDefined();
    fireEvent.click(screen.getByRole('radio', { name: '요구대로 처리함' }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(
      screen.getByText('대리권을 확인한 서류를 선택해 주세요. 결정하기 전에 꼭 선택해야 합니다.'),
    ).toBeDefined();
    expect(proof.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(within(proof).getAllByRole('radio')[0]);
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.click(within(proof).getByRole('radio', { name: /^법정대리인임을 증명하는 서류/ }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    // 결과는 화면 맨 위가 아니라 누른 구역 안에 보인다
    expect(
      (await actionFinished('결정을 기록했습니다.')).closest('section')?.querySelector('h2')
        ?.textContent,
    ).toContain('결정');
    expect(backend.bodyOf(DECIDE)).toMatchObject({
      identityCheck: '방문해 신분증 확인',
      representativeProof: 'LEGAL_REPRESENTATION_DOCUMENT',
      representativeProofNote: null,
      outcome: 'DONE',
    });
    expect(
      await screen.findByText(
        '법정대리인임을 증명하는 서류(가족관계증명서, 후견 등기사항증명서 등)',
      ),
    ).toBeDefined();
  });

  it('본인의 요구에는 확인 서류 칸이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ identityCheck: '확인함' })),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByRole('button', { name: '결정 기록' })).toBeDefined();
    expect(screen.queryByText('받은 확인 서류')).toBeNull();
  });
});

describe('결정 뒤 고치기와 취하함', () => {
  const UPDATE = 'PUT /api/admin/privacy-requests/5';

  it('결과를 정한 요구는 접수 내용을 고칠 때 본인 확인 방법을 비울 수 없고 이유를 보인다', async () => {
    const decided = detail({ identityCheck: '방문해 신분증 확인', outcome: 'DONE' });
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, decided),
      [UPDATE]: () => json(200, decided),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    fireEvent.click(screen.getByRole('link', { name: '접수 내용 수정' }));
    await heading('접수 내용 수정');
    const identity = screen.getByRole('textbox', { name: /본인 확인 방법/ });
    expect((identity as HTMLTextAreaElement).required).toBe(true);
    expect(screen.getByText(/결과를 정한 요구라 비울 수 없습니다/)).toBeDefined();

    fireEvent.change(identity, { target: { value: '  ' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));

    expect(
      screen.getByText(/결과를 정한 요구라 본인\(대리인\) 확인 방법을 비울 수 없습니다/),
    ).toBeDefined();
    expect(document.activeElement).toBe(identity);
    expect(backend.count(UPDATE)).toBe(0);
  });

  it('접수 내용은 별도 화면에서 고치고, 저장하면 상세로 돌아가 결과를 알린다', async () => {
    const decided = detail({ identityCheck: '방문해 신분증 확인', outcome: 'DONE' });
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, decided),
      [UPDATE]: () => json(200, { ...decided, version: decided.version + 1 }),
    });
    mountApp(backend.client, '/privacy-requests/5/edit');
    await heading('접수 내용 수정');
    // 결정·통지 폼을 함께 보이지 않는다
    expect(screen.queryByRole('button', { name: '결정 수정' })).toBeNull();

    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '고친 내용' },
    });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));

    await heading(DETAIL_HEADING);
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      requestDetail: '고친 내용',
      version: decided.version,
    });
    expect((await notice()).getByText('접수 내용을 수정했습니다.')).toBeDefined();
  });

  it('고치는 동안 다른 담당자가 먼저 바꾸면 적은 내용을 두고 알리며, 옛 버전으로 덮어쓰지 않는다', async () => {
    let reads = 0;
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => {
        reads += 1;
        return json(200, detail({ version: reads }));
      },
      [UPDATE]: () => problem(409, 'conflict'),
    });
    mountApp(backend.client, '/privacy-requests/5/edit');
    await heading('접수 내용 수정');
    const wanted = screen.getByRole('textbox', { name: /무엇을 요구했는지/ });
    fireEvent.change(wanted, { target: { value: '고친 내용' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));

    expect(await screen.findByRole('button', { name: '최신 내용 다시 불러오기' })).toBeDefined();
    expect((wanted as HTMLTextAreaElement).value).toBe('고친 내용');
    expect(backend.bodyOf(UPDATE)).toMatchObject({ version: 1 });
  });

  it.each([
    ['처리 권한(UPDATE)이 없으면', staff('VIEW'), detail()],
    ['종결한 요구면', staff('VIEW', 'UPDATE'), detail({ state: 'CLOSED', outcome: 'DONE' })],
  ])('%s 접수 내용 수정의 주소로 와도 상세를 보인다', async (_name, me, data) => {
    const backend = createBackend({
      [ME]: () => json(200, me),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, data),
    });
    mountApp(backend.client, '/privacy-requests/5/edit');
    await heading(DETAIL_HEADING);
    expect(screen.queryByRole('button', { name: '수정 내용 저장' })).toBeNull();
  });

  it('접수 때 확인 서류를 골랐다가 "아직 확인하지 않음"으로 되돌리면 비운 값으로 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [REGISTER]: () => json(201, detail({ relation: 'LEGAL_REPRESENTATIVE' })),
      [DETAIL]: () => json(200, detail({ relation: 'LEGAL_REPRESENTATIVE' })),
    });
    mountApp(backend.client, '/privacy-requests/new');
    await heading('요구 접수');
    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '2026-12-06' } });
    fireEvent.click(screen.getByRole('radio', { name: '방문' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.click(
      screen.getByRole('radio', {
        name: '만 14세 미만 아동의 법정대리인(「개인정보 보호법」 제38조 제2항)',
      }),
    );
    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '가입 정보 열람' },
    });
    const proof = within(screen.getByRole('radiogroup', { name: /받은 확인 서류/ }));
    fireEvent.click(proof.getByRole('radio', { name: /^그 밖의 방법/ }));
    fireEvent.change(screen.getByRole('textbox', { name: /확인한 방법/ }), {
      target: { value: '잘못 고름' },
    });

    fireEvent.click(proof.getByRole('radio', { name: '아직 확인하지 않음' }));
    expect(screen.queryByRole('textbox', { name: /확인한 방법/ })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '접수' }));

    await heading(DETAIL_HEADING);
    expect(backend.bodyOf(REGISTER)).toMatchObject({
      representativeProof: null,
      representativeProofNote: null,
    });
  });

  it('결과가 "취하함"이면 확인 방법과 서류는 선택이고, 취하한 경로와 사유가 꼭 있다', async () => {
    const child = { relation: 'LEGAL_REPRESENTATIVE' as const };
    const withdrawn = detail({
      ...child,
      outcome: 'WITHDRAWN',
      actionNote: '12월 10일 전화로 취하함',
      version: 2,
    });
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail(child)),
      [DECIDE]: () => json(200, withdrawn),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    const identity = screen.getByRole('textbox', { name: /본인 확인 방법/ });
    const proof = screen.getByRole('radiogroup', { name: /받은 확인 서류/ });
    expect((identity as HTMLTextAreaElement).required).toBe(true);
    expect(proof.getAttribute('aria-required')).toBe('true');
    // 서류가 꼭 있어야 하는 때에는 비운 상태를 고를 수 없다
    expect(within(proof).queryByRole('radio', { name: /확인하지 않음/ })).toBeNull();

    fireEvent.click(screen.getByRole('radio', { name: '요구한 사람이 취하함' }));
    fireEvent.click(within(proof).getByRole('radio', { name: /^위임장/ }));
    fireEvent.click(within(proof).getByRole('radio', { name: /^확인하지 않음/ }));
    expect((identity as HTMLTextAreaElement).required).toBe(false);
    expect(proof.getAttribute('aria-required')).toBeNull();
    const note = screen.getByRole('textbox', { name: /취하한 경로와 사유/ });
    expect((note as HTMLTextAreaElement).required).toBe(true);

    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(screen.getByText(/취하한 경로와 사유를 입력해 주세요/)).toBeDefined();
    expect(document.activeElement).toBe(note);
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.change(note, { target: { value: '12월 10일 전화로 취하함' } });
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    expect(await actionFinished('결정을 기록했습니다.')).toBeDefined();
    expect(backend.bodyOf(DECIDE)).toMatchObject({
      identityCheck: null,
      representativeProof: null,
      outcome: 'WITHDRAWN',
      actionNote: '12월 10일 전화로 취하함',
    });
    // 상세에는 확인하기 전에 거둬들였다고 보이고 경로·사유가 그 이름으로 남는다
    expect((await screen.findAllByText('확인하기 전에 취하함')).length).toBeGreaterThan(0);
    expect(screen.getByText('취하한 경로와 사유')).toBeDefined();
  });

  it('위임받은 대리인이 확인 전에 취하했으면 위임장을 받은 것처럼 보이지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () =>
        json(
          200,
          detail({
            relation: 'DELEGATE',
            representativeProof: 'POWER_OF_ATTORNEY',
            outcome: 'WITHDRAWN',
            actionNote: '12월 10일 전화로 취하함',
          }),
        ),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    const decision = within(screen.getByRole('region', { name: '본인 확인과 결정' }));
    expect(decision.getAllByText('확인하기 전에 취하함')).toHaveLength(2);
    expect(decision.queryByText(/^위임장/)).toBeNull();
  });

  it('"처리하는 정보가 없음"을 고르면 자동으로 찾지 못하는 신고·기관 요청의 기록을 확인하게 한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    expect(screen.queryByText(/신고나 기관 요청\(저작권 게시중단 등\)의 기록에/)).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: '처리하는 정보가 없음' }));
    expect(screen.getByText(/신고나 기관 요청\(저작권 게시중단 등\)의 기록에/)).toBeDefined();
  });

  it('다시 결정할 때 조치 내역을 비우면 비운 값을 보낸다', async () => {
    const decided = detail({
      identityCheck: '방문해 신분증 확인',
      outcome: 'DONE',
      actionNote: '사본을 보냄',
    });
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, decided),
      [DECIDE]: () => json(200, { ...decided, actionNote: null, version: 2 }),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    fireEvent.click(screen.getByRole('button', { name: '결정 수정' }));
    const note = screen.getByRole<HTMLTextAreaElement>('textbox', { name: /조치 내역/ });
    expect(note.value).toBe('사본을 보냄');
    fireEvent.change(note, { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    await waitFor(() => {
      expect(backend.bodyOf(DECIDE)).toMatchObject({ outcome: 'DONE', actionNote: null });
    });
  });

  it('결과를 고르면 결과의 오류가 사라지고, 결과를 바꾸면 앞 결과에만 필요하던 칸의 오류도 사라진다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    const submit = () => {
      fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    };
    const outcome = screen.getByRole('radiogroup', { name: /^결과/ });
    const identity = screen.getByRole('textbox', { name: /본인 확인 방법/ });

    submit();
    expect(screen.getByText('결과를 선택해 주세요.')).toBeDefined();
    expect(identity.getAttribute('aria-invalid')).toBe('true');

    fireEvent.click(within(outcome).getByRole('radio', { name: '요구한 사람이 취하함' }));
    expect(screen.queryByText('결과를 선택해 주세요.')).toBeNull();
    expect(outcome.getAttribute('aria-invalid')).not.toBe('true');
    // 취하함이면 본인 확인 방법은 선택이다
    expect(identity.getAttribute('aria-invalid')).not.toBe('true');

    submit();
    expect(screen.getByText(/취하한 경로와 사유를 입력해 주세요/)).toBeDefined();
    fireEvent.click(within(outcome).getByRole('radio', { name: /처리하는 정보가 없음/ }));
    expect(screen.queryByText(/취하한 경로와 사유를 입력해 주세요/)).toBeNull();
    expect(backend.count(DECIDE)).toBe(0);
  });

  it('조치 내역을 다시 적을 때만 앞 글이 남지 않는다고 알린다', async () => {
    const decided = detail({ identityCheck: '방문', outcome: 'DONE', actionNote: '사본을 보냄' });
    const warning = /변경하거나 삭제하기 전의 글은 따로 남지 않으므로/;
    const open = async (row: PrivacyRequestDetail) => {
      const backend = createBackend({
        [ME]: () => json(200, staff('VIEW', 'UPDATE')),
        [PROFILE]: () => json(200, profile),
        [DETAIL]: () => json(200, row),
      });
      mountApp(backend.client, '/privacy-requests/5');
      await heading(DETAIL_HEADING);
    };
    await open(detail());
    expect(screen.queryByText(warning)).toBeNull();
    unmountAll();
    cleanup();

    await open(decided);
    fireEvent.click(screen.getByRole('button', { name: '결정 수정' }));
    expect(screen.getByText(warning)).toBeDefined();
  });

  it('"처리하는 정보가 없음"은 본인 확인 방법이 있어야 결정한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    fireEvent.click(screen.getByRole('radio', { name: /처리하는 정보가 없음/ }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    expect(
      screen.getByText('본인(대리인) 확인 방법을 입력해 주세요. 결정하기 전에 꼭 입력해야 합니다.'),
    ).toBeDefined();
    expect(backend.count(DECIDE)).toBe(0);
  });
});

describe('요구 상세', () => {
  it('본인 확인과 거절 결정(종류에 맞는 근거만), 결과 통지를 차례로 적는다', async () => {
    const decided = detail({
      identityCheck: '회신 메일로 확인',
      outcome: 'REFUSED',
      refusalBasis: 'A35_4_2',
      objectionMethod: '개인정보 보호책임자에게 전자우편',
      version: 2,
    });
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
      [DECIDE]: () => json(200, decided),
      [NOTICE]: () =>
        json(
          200,
          detail({
            ...decided,
            state: 'CLOSED',
            notifiedOn: '2026-12-12',
            noticeMethod: '전자우편',
            closedAt: '2026-12-12T03:00:00Z',
            requesterName: null,
            requesterContact: null,
            version: 3,
          }),
        ),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText(/^기한 .*16\.\(4일 남음\)$/)).toBeDefined();
    expect(
      screen.getByText('결과를 알리면 요구한 사람의 이름·연락처 원문을 삭제합니다.'),
    ).toBeDefined();
    expect(screen.getByText('결과를 정한 뒤에 알린 날을 입력합니다.')).toBeDefined();
    const outcome = within(screen.getByRole('radiogroup', { name: /^결과/ }));
    expect(outcome.getAllByRole('radio').some((radio) => (radio as HTMLInputElement).checked)).toBe(
      false,
    );

    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /본인 확인 방법/ }));
    fireEvent.change(screen.getByRole('textbox', { name: /본인 확인 방법/ }), {
      target: { value: '회신 메일로 확인' },
    });
    fireEvent.click(outcome.getByRole('radio', { name: '거절함' }));

    const basisGroup = screen.getByRole('radiogroup', { name: /거절·일부 제한의 근거/ });
    const basis = within(basisGroup);
    expect(basis.getAllByRole('radio').map((radio) => radio.getAttribute('value'))).toEqual([
      'A35_4_1',
      'A35_4_2',
      'OTHER_LAW',
    ]);
    // 공공기관만 쓰는 근거(제35조 ④ 3호)는 목록에 없고, 이 요구에 해당하는 조문만 이유를 읽어 준다
    expect(descriptionOf(basisGroup)).toBe(
      '요구한 사람에게 사유와 이의제기 방법을 알려야 합니다. 근거의 조문은 「개인정보 보호법」의 조문입니다. 「개인정보 보호법」 제35조 제4항 제3호(공공기관의 업무)는 공공기관에만 적용되어 목록에 없습니다.',
    );
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(screen.getByText('거절하거나 일부를 제한한 근거를 선택해 주세요.')).toBeDefined();
    expect(screen.getByText('이의제기 방법을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(basis.getAllByRole('radio')[0]);
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.click(basis.getByRole('radio', { name: /제35조 제4항 제2호/ }));
    fireEvent.change(screen.getByRole('textbox', { name: /이의제기 방법/ }), {
      target: { value: '개인정보 보호책임자에게 전자우편' },
    });
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    expect(await actionFinished('결정을 기록했습니다.')).toBeDefined();
    expect(backend.bodyOf(DECIDE)).toEqual({
      identityCheck: '회신 메일로 확인',
      representativeProof: null,
      representativeProofNote: null,
      outcome: 'REFUSED',
      refusalBasis: 'A35_4_2',
      refusalNote: null,
      objectionMethod: '개인정보 보호책임자에게 전자우편',
      actionNote: null,
      version: 1,
    });

    // 알린 날은 오늘이 채워져 있다
    const notifiedOn = await screen.findByLabelText<HTMLInputElement>(/^결과를 알린 날/);
    expect(notifiedOn.value).toBe(notifiedOn.max);
    expect(notifiedOn.value).not.toBe('');
    fireEvent.change(notifiedOn, { target: { value: '2026-12-12' } });
    fireEvent.change(screen.getByRole('textbox', { name: /^알린 방법/ }), {
      target: { value: '전자우편' },
    });
    fireEvent.click(screen.getByRole('button', { name: '통지 기록' }));
    const dialog = within(await screen.findByRole('alertdialog'));
    expect(dialog.getByText(/이름·연락처 원문을 삭제합니다. 되돌릴 수 없습니다./)).toBeDefined();
    expect(document.activeElement).toBe(dialog.getByRole('button', { name: '취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '기록하고 종결' }));

    expect(await actionFinished('결과 통지를 기록하고 요구를 종결했습니다.')).toBeDefined();
    expect(backend.bodyOf(NOTICE)).toEqual({
      notifiedOn: '2026-12-12',
      method: '전자우편',
      version: 2,
    });
    expect(await screen.findAllByText('결과를 알려 삭제했습니다')).toHaveLength(2);
    expect(screen.queryByRole('button', { name: '결정 수정' })).toBeNull();
  });

  it('열람 요구에는 제3자 제공 현황과 추가로 이용한 목적을 나눠 보이고, 기록 밖 제공은 원본 명단 확인 없이 결정하지 못한다', async () => {
    const item = (recipient: string, basisItem: number) => ({
      providedOn: '2026-11-20',
      recipient,
      purpose: '확인',
      items: '이름',
      basisArticle: 'A18_2' as const,
      basisItem,
    });
    const provisions: PrivacyRequestProvisions = {
      requestId: 5,
      thirdParty: [item('시험시 복지정책과', 2)],
      additionalUses: [item('시험시 보건소', 10)],
      continuous: [
        {
          recipientId: 2,
          recipient: '시험시 자원봉사센터',
          purpose: '실적 관리',
          items: '봉사 시간',
          basisArticle: 'A17_1_2',
          basisItem: 2,
          recipientRetention: null,
          startedOn: '2026-06-01',
          endedOn: null,
          consentPeriods: [],
        },
      ],
      outsideContinuous: [
        {
          recipientId: 3,
          recipient: '시험 문화재단',
          purpose: '행사 안내',
          items: '이름',
          basisArticle: 'A17_4',
          basisItem: null,
          startedOn: '2026-06-01',
          endedOn: '2026-11-01',
          consentOutsideNote: null,
          check: null,
        },
      ],
      unlisted: [
        {
          provisionId: 9,
          useType: 'THIRD_PARTY' as const,
          provision: item('시험 체육회', 2),
          sources: [{ description: '가을 행사 현장 참가자', sourceLocation: '총무팀 문서함' }],
          check: null,
        },
      ],
    };
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ identityCheck: '회신 메일로 확인' })),
      'GET /api/admin/privacy-requests/5/provisions': () => json(200, provisions),
      [DECIDE]: () => {
        // 결정하면 확인한 사람·시각이 제공 현황에 붙는다
        const [first] = provisions.unlisted;
        if (first === undefined) throw new Error('기록 밖 제공이 없습니다');
        provisions.unlisted[0] = {
          ...first,
          check: {
            provisionId: 9,
            recipientOrg: '시험 체육회',
            included: false,
            checkedByName: '김관리',
            checkedAt: '2026-11-21T01:00:00Z',
          },
        };
        return json(200, detail({ outcome: 'DONE', identityCheck: '회신 메일로 확인' }));
      },
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    const section = within(await screen.findByRole('region', { name: '제3자 제공 현황' }));
    expect(await section.findByText(/시험시 복지정책과에 이름 제공/)).toBeDefined();
    expect(section.getByText(/시험시 보건소가 이름을 확인에 이용/)).toBeDefined();
    expect(
      section.getByText('대상: 가을 행사 현장 참가자. 원본 명단: 총무팀 문서함'),
    ).toBeDefined();
    expect(section.getAllByText('아직 원본 명단에서 확인한 결과가 없습니다.')).toHaveLength(2);
    expect(
      section.getByText(
        /2026\. 6\. 1\.부터 지금까지: 시험시 자원봉사센터에 봉사 시간 제공\(목적: 실적 관리, 「개인정보 보호법」 제17조 제1항 제2호\(제15조 제1항 제2호\)\)/,
      ),
    ).toBeDefined();

    fireEvent.click(screen.getByRole('radio', { name: '요구대로 처리함' }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    const check = screen.getByRole('radiogroup', { name: /시험 체육회에 한 제공/ });
    expect(check.getAttribute('aria-invalid')).toBe('true');
    await waitFor(() => {
      expect(document.activeElement).toBe(within(check).getAllByRole('radio')[0]);
    });
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.click(within(check).getByRole('radio', { name: '원본 명단에 없음' }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    const continuous = screen.getByRole('radiogroup', { name: /시험 문화재단에 계속 제공/ });
    expect(continuous.getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.click(within(continuous).getByRole('radio', { name: '원본 명단에 있음' }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(await actionFinished('결정을 기록했습니다.')).toBeDefined();
    expect(backend.bodyOf(DECIDE)).toMatchObject({
      outcome: 'DONE',
      unlistedChecks: [{ provisionId: 9, included: false }],
      recipientChecks: [{ recipientId: 3, included: true }],
    });
    expect(await section.findByText(/^원본 명단에 없음\(김관리, /)).toBeDefined();
  });

  it('처리 권한(UPDATE)이 없는 담당자에게는 고치기·결정·통지 버튼을 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText('아직 결정하지 않았습니다.')).toBeDefined();
    expect(screen.queryByRole('button', { name: '결정 기록' })).toBeNull();
    expect(screen.queryByRole('link', { name: '접수 내용 수정' })).toBeNull();
    expect(screen.queryByRole('button', { name: '열람 연기' })).toBeNull();
  });

  it('보류에 이어진 요구는 담당자에게 최고관리자의 확인이 필요하다고만 보이고 결정 칸을 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ superAdminRequired: true })),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText('결정 전에 최고관리자의 확인이 필요합니다.')).toBeDefined();
    expect(screen.queryByRole('button', { name: '결정 기록' })).toBeNull();
    expect(screen.queryByRole('button', { name: '열람 연기' })).toBeNull();
    expect(screen.queryByText(/보류/)).toBeNull();
  });

  it('서버가 409로 최고관리자를 요구하면 서버의 까닭 대신 "최고관리자의 확인이 필요합니다"를 보인다', async () => {
    let reads = 0;
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => {
        reads += 1;
        // 화면을 연 뒤에 보류에 이어졌다
        return json(200, detail({ superAdminRequired: reads > 1, identityCheck: '확인함' }));
      },
      [DECIDE]: () => problem(409, 'super-admin-required'),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    fireEvent.click(screen.getByRole('radio', { name: '요구대로 처리함' }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    expect((await failure()).getByText('결정 전에 최고관리자의 확인이 필요합니다.')).toBeDefined();
    expect(screen.queryByText(/detail of super-admin-required/)).toBeNull();
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: '결정 기록' })).toBeNull();
    });
  });

  it('다른 까닭의 409(먼저 수정됨)는 최고관리자 안내 대신 서버의 까닭을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ identityCheck: '확인함' })),
      [DECIDE]: () => problem(409, 'conflict'),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    fireEvent.click(screen.getByRole('radio', { name: '요구대로 처리함' }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));

    expect((await failure()).getByText(/detail of conflict/)).toBeDefined();
    expect(screen.queryByText('결정 전에 최고관리자의 확인이 필요합니다.')).toBeNull();
  });

  it('최고관리자에게는 이어진 보류의 번호와 보류 화면 링크를 보이고 "정보 없음"은 고를 수 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ superAdminRequired: true, holdId: 7 })),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText('법적 보류 7번에 연결된 요구입니다')).toBeDefined();
    expect(screen.getByRole('link', { name: '법적 보류 화면' }).getAttribute('href')).toMatch(
      /\/retention-holds\/7$/,
    );
    const noData = screen.getByRole('radio', { name: '처리하는 정보가 없음' });
    expect(noData.getAttribute('aria-disabled')).toBe('true');
    expect(screen.getByRole('button', { name: '결정 기록' })).toBeDefined();
  });
});

describe('입력한 내용을 두고 닫거나 다른 폼으로 바꿀 때', () => {
  const open = async (request: PrivacyRequestDetail, person = staff('VIEW', 'UPDATE')) => {
    const backend = createBackend({
      [ME]: () => json(200, person),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, request),
      [DECIDE]: () => json(200, { ...request, version: 2 }),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    return backend;
  };
  const press = (name: string) => {
    const button = screen.getByRole('button', { name });
    button.focus();
    fireEvent.click(button);
    return button;
  };
  const answer = async (name: '계속 입력' | '저장하지 않고 닫기') => {
    const question = within(await formLeaveQuestion());
    expect(question.getByText('닫으면 이 폼에 입력한 내용이 사라집니다.')).toBeDefined();
    fireEvent.click(question.getByRole('button', { name }));
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
  };

  it('열람 연기의 사유를 입력하다 닫으면 묻는다', async () => {
    await open(detail());
    await expectCloseGuarded({
      name: '열람 연기',
      open: () => {
        press('열람 연기');
      },
      field: (dialog) => dialog.getByRole('textbox', { name: /^연기 사유/ }),
      value: '자료를 찾는 중',
    });
  });

  it('결정을 입력하다 [확인되지 않아 종결]로 바꾸면 묻고, 계속하면 글이 남으며, 나가면 바뀐다', async () => {
    await open(detail());
    const identity = () =>
      screen.getByRole<HTMLTextAreaElement>('textbox', { name: /본인 확인 방법/ });
    // 입력한 것이 없으면 묻지 않고 오간다
    press('확인되지 않아 종결');
    await screen.findByRole('heading', { name: '확인되지 않아 종결' });
    press('취소');
    expect(screen.queryByRole('alertdialog')).toBeNull();

    fireEvent.change(identity(), { target: { value: '방문해 신분증 확인' } });
    const opener = press('확인되지 않아 종결');
    await answer('계속 입력');
    expect(identity().value).toBe('방문해 신분증 확인');
    expect(document.activeElement).toBe(opener);
    // 묻는 창의 Esc도 원래 폼으로 돌아간다
    press('확인되지 않아 종결');
    fireEvent.keyDown(await formLeaveQuestion(), { key: 'Escape' });
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(identity().value).toBe('방문해 신분증 확인');

    press('확인되지 않아 종결');
    await answer('저장하지 않고 닫기');
    expect(await screen.findByRole('heading', { name: '확인되지 않아 종결' })).toBeDefined();
    // 새로 연 폼은 손대지 않았으므로 묻지 않는다
    press('취소');
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(identity().value).toBe('');
  });

  it('[확인되지 않아 종결] 폼의 연락 경로만 선택해도 [취소]가 묻는다', async () => {
    await open(detail());
    press('확인되지 않아 종결');
    const channel = await screen.findByRole('combobox', { name: /확인 요청 1의 연락 경로/ });
    chooseOption(channel, 'PHONE');
    press('취소');
    await answer('계속 입력');
    expect(channel.textContent).toContain('전화');
    press('취소');
    await answer('저장하지 않고 닫기');
    expect(screen.queryByRole('heading', { name: '확인되지 않아 종결' })).toBeNull();
  });

  it('[결정 수정]의 [취소]는 고친 것이 있을 때만 묻고, 저장한 뒤 다시 열면 묻지 않는다', async () => {
    const backend = await open(
      detail({ identityCheck: '방문해 신분증 확인', outcome: 'DONE', actionNote: '사본을 보냄' }),
    );
    const note = () => screen.getByRole<HTMLTextAreaElement>('textbox', { name: /조치 내역/ });
    press('결정 수정');
    press('취소');
    expect(screen.queryByRole('alertdialog')).toBeNull();

    press('결정 수정');
    fireEvent.change(note(), { target: { value: '사본을 다시 보냄' } });
    press('취소');
    await answer('계속 입력');
    expect(note().value).toBe('사본을 다시 보냄');
    press('취소');
    await answer('저장하지 않고 닫기');
    expect(screen.queryByRole('textbox', { name: /조치 내역/ })).toBeNull();

    press('결정 수정');
    expect(note().value).toBe('사본을 보냄');
    fireEvent.change(note(), { target: { value: '사본을 다시 보냄' } });
    press('결정 기록');
    await waitFor(() => {
      expect(backend.count(DECIDE)).toBe(1);
    });
    await screen.findByRole('button', { name: '결정 수정' });
    press('결정 수정');
    press('취소');
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('탈퇴한 회원이 남긴 글의 처리를 정하다 화면을 떠나면 묻고, 저장이 거절되면 계속 묻고, 저장한 뒤에는 묻지 않는다', async () => {
    const request = detail({ kinds: ['DELETION'], withdrawnContent: true });
    const kept = { ...request, version: 2, outcome: 'REFUSED', withdrawnChoice: 'KEEP' } as const;
    let refuse = true;
    let current: PrivacyRequestDetail = request;
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, current),
      [DECIDE]: () => {
        if (refuse) return problem(500, 'internal');
        current = kept;
        return json(200, kept);
      },
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    expect(asksBeforeUnload()).toBe(false);

    const choice = within(screen.getByRole('radiogroup', { name: /^처리/ }));
    fireEvent.click(choice.getByRole('radio', { name: /삭제하지 않습니다/ }));
    expect(asksBeforeUnload()).toBe(true);
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));

    for (const [name, value] of [
      [/본인 확인 방법/, '회신 메일로 확인'],
      [/근거와 사유/, '본인이 쓴 글인지 확인할 수 없음'],
      [/이의제기 방법/, '고객센터로 접수'],
    ] as const) {
      fireEvent.change(screen.getByRole('textbox', { name }), { target: { value } });
    }
    press('결정 기록');
    await waitFor(() => {
      expect(backend.count(DECIDE)).toBe(1);
    });
    // 저장된 것이 없으니 계속 묻는다
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '결정 기록' }).ariaDisabled).not.toBe('true');
    });
    expect(asksBeforeUnload()).toBe(true);

    refuse = false;
    press('결정 기록');
    expect(await actionFinished('결정을 기록했습니다.')).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
  });

  it('탈퇴한 회원이 남긴 글의 처리를 정하다 [확인되지 않아 종결]로 바꾸면 묻는다', async () => {
    await open(detail({ kinds: ['DELETION'], withdrawnContent: true }), superAdmin());
    const choice = within(screen.getByRole('radiogroup', { name: /^처리/ }));
    fireEvent.click(choice.getByRole('radio', { name: /요청자를 알아볼 수 있는 내용/ }));
    const reason = screen.getByRole<HTMLTextAreaElement>('textbox', { name: /근거와 사유/ });
    fireEvent.change(reason, { target: { value: '본문에 실명이 있다' } });
    press('확인되지 않아 종결');
    await answer('계속 입력');
    expect(reason.value).toBe('본문에 실명이 있다');
    press('확인되지 않아 종결');
    await answer('저장하지 않고 닫기');
    expect(await screen.findByRole('heading', { name: '확인되지 않아 종결' })).toBeDefined();
    expect(screen.queryByRole('textbox', { name: /근거와 사유/ })).toBeNull();
  });
});

describe('탈퇴한 회원이 남긴 글의 삭제 요구', () => {
  const withdrawnProfile: PrivacyRequestProfile = {
    ...profile,
    withdrawnContentTypes: [{ type: 'comment', label: '댓글' }],
  };
  const ADDRESS = 'http://localhost/notices/3#comment-45';
  const FIND = `GET /api/admin/privacy-requests/withdrawn-content?${new URLSearchParams({ address: ADDRESS }).toString()}`;
  const found = {
    type: 'comment',
    label: '댓글',
    id: 45,
    title: '남겨 둔 댓글의 앞부분',
    publicPath: '/notices/3#comment-45',
    writtenAt: '2026-11-01T01:00:00Z',
    erased: false,
    retention: 'FREE' as const,
    erasable: true,
  };

  it('접수에서 고르면 종류에 "삭제"가 있어야 하고 요구한 회원을 고르지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, withdrawnProfile),
      [REGISTER]: () => json(201, detail({ kinds: ['DELETION'], withdrawnContent: true })),
      [DETAIL]: () => json(200, detail({ kinds: ['DELETION'], withdrawnContent: true })),
    });
    mountApp(backend.client, '/privacy-requests/new');
    await heading('요구 접수');

    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '2026-12-06' } });
    fireEvent.click(screen.getByRole('radio', { name: '이메일' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.click(screen.getByRole('radio', { name: '본인' }));
    fireEvent.change(screen.getByRole('textbox', { name: /무엇을 요구했는지/ }), {
      target: { value: '남긴 댓글을 지워 달라' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /^이름/ }), {
      target: { value: '시험 요청인' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /^연락처/ }), {
      target: { value: 'requester@example.com' },
    });
    expect(screen.getByText(/본인이 작성한 글인지 기록으로 확인할 수 없습니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('checkbox', { name: /탈퇴한 회원이 남긴 글의 삭제 요구/ }));
    fireEvent.click(screen.getByRole('button', { name: '접수' }));
    expect(
      screen.getByText(
        '탈퇴한 회원이 남긴 글의 요구는 종류에 "삭제"가 있어야 하고 요구한 회원을 선택하지 않습니다.',
      ),
    ).toBeDefined();
    expect(backend.count(REGISTER)).toBe(0);

    fireEvent.click(screen.getByRole('checkbox', { name: '열람(제35조)' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '삭제(제36조)' }));
    fireEvent.click(screen.getByRole('button', { name: '접수' }));

    await heading(DETAIL_HEADING);
    expect(backend.bodyOf(REGISTER)).toMatchObject({
      kinds: ['DELETION'],
      memberId: null,
      withdrawnContent: true,
    });
  });

  it('처리는 기본값 없이 고르고, 주소로 찾은 글을 지정해 확인을 거쳐 지운다', async () => {
    const decided = detail({
      kinds: ['DELETION'],
      withdrawnContent: true,
      identityCheck: '회신 메일로 확인',
      outcome: 'DONE',
      withdrawnChoice: 'IDENTIFIABLE',
      withdrawnReason: '본문에 요청자의 실명이 있다',
      contents: [{ type: 'comment', label: '댓글', contentId: 45, result: 'ERASED' }],
      version: 2,
    });
    let refusals = 0;
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [PROFILE]: () => json(200, withdrawnProfile),
      [DETAIL]: () => json(200, detail({ kinds: ['DELETION'], withdrawnContent: true })),
      [FIND]: () => json(200, found),
      // 처음에는 확인 방법에 번호가 있다고 거절한다
      [DECIDE]: () =>
        refusals++ === 0
          ? problem(400, 'invalid-input', {
              errors: [
                { field: 'identityCheck', message: '번호를 삭제하고 방법만 입력해 주세요.' },
              ],
            })
          : json(200, decided),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(
      screen.getByText(/요구한 사람이 작성한 글인지 기록으로 확인할 수 없습니다/),
    ).toBeDefined();
    const choice = within(screen.getByRole('radiogroup', { name: /^처리/ }));
    expect(choice.getAllByRole('radio').some((radio) => (radio as HTMLInputElement).checked)).toBe(
      false,
    );
    expect(screen.getByText(/제36조 제4항과 같은 법 시행령 제43조 제3항/)).toBeDefined();

    fireEvent.change(screen.getByRole('textbox', { name: /본인 확인 방법/ }), {
      target: { value: '회신 메일로 확인' },
    });
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(screen.getByText('처리를 선택해 주세요.')).toBeDefined();
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.click(choice.getByRole('radio', { name: /요청자를 알아볼 수 있는 내용/ }));
    fireEvent.change(screen.getByRole('textbox', { name: /근거와 사유/ }), {
      target: { value: '본문에 요청자의 실명이 있다' },
    });
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(screen.getByText('삭제할 글을 하나 이상 지정해 주세요.')).toBeDefined();

    const find = () => {
      fireEvent.change(screen.getByRole('textbox', { name: /글의 주소/ }), {
        target: { value: ADDRESS },
      });
      fireEvent.click(screen.getByRole('button', { name: '찾기' }));
    };
    find();
    // 잘못 찾은 글을 빼면 누른 버튼도 사라진다: 남은 글이 없으므로 초점은 주소 칸으로 간다
    const remove = await screen.findByRole('button', { name: '남겨 둔 댓글의 앞부분 제거' });
    remove.focus();
    fireEvent.click(remove);
    expect(screen.queryByRole('list', { name: '지정한 글' })).toBeNull();
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /글의 주소/ }));

    find();
    const list = within(await screen.findByRole('list', { name: '지정한 글' }));
    expect(list.getByText('남겨 둔 댓글의 앞부분')).toBeDefined();
    expect(list.getByText('삭제 가능')).toBeDefined();

    const record = screen.getByRole('button', { name: '결정 기록' });
    record.focus();
    fireEvent.click(record);
    const dialog = within(await screen.findByRole('alertdialog'));
    expect(dialog.getByText(/지정한 글 1개를 삭제합니다/)).toBeDefined();
    expect(backend.count(DECIDE)).toBe(0);
    fireEvent.click(dialog.getByRole('button', { name: '삭제하고 기록' }));

    // 대화상자가 닫히며 초점을 연 버튼으로 되돌린 뒤에도 오류가 난 칸에 초점이 있다
    expect(await screen.findByText('번호를 삭제하고 방법만 입력해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /본인 확인 방법/ }));
    });
    fireEvent.click(record);
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: '삭제하고 기록' }),
    );

    expect(await actionFinished('결정을 기록했습니다.')).toBeDefined();
    expect(backend.bodyOf(DECIDE)).toEqual({
      identityCheck: '회신 메일로 확인',
      representativeProof: null,
      representativeProofNote: null,
      outcome: null,
      refusalBasis: null,
      refusalNote: null,
      objectionMethod: null,
      actionNote: null,
      withdrawnChoice: 'IDENTIFIABLE',
      withdrawnReason: '본문에 요청자의 실명이 있다',
      contents: [{ type: 'comment', id: 45 }],
      holdReason: null,
      version: 1,
    });
    expect(await screen.findByText('댓글 #45: 삭제함')).toBeDefined();
    // 처리는 한 번만 정한다
    expect(screen.queryByRole('button', { name: '결정 수정' })).toBeNull();
  });

  it('지정한 글과 결과에 종류 키 대신 읽기 쉬운 종류 이름을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [PROFILE]: () => json(200, withdrawnProfile),
      'GET /api/admin/type-names': () => json(200, { 'member-post': '회원 글' }),
      [DETAIL]: () =>
        json(
          200,
          detail({
            kinds: ['DELETION'],
            withdrawnContent: true,
            identityCheck: '확인',
            outcome: 'DONE',
            withdrawnChoice: 'IDENTIFIABLE',
            withdrawnReason: '까닭',
            contents: [
              { type: 'member-post', label: 'member-post', contentId: 5, result: 'ERASED' },
            ],
          }),
        ),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(await screen.findByText('회원 글 #5: 삭제함')).toBeDefined();
    expect(screen.queryByText(/member-post/)).toBeNull();
  });

  it('지우지 않으면 이의제기 방법을 받고, 지울 수 없는 글이 있으면 지우는 처리를 막는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, superAdmin()),
      [PROFILE]: () => json(200, withdrawnProfile),
      [DETAIL]: () =>
        json(200, detail({ kinds: ['DELETION'], withdrawnContent: true, identityCheck: '확인' })),
      [FIND]: () => json(200, { ...found, erasable: false }),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    const choice = within(screen.getByRole('radiogroup', { name: /^처리/ }));
    fireEvent.click(choice.getByRole('radio', { name: /본인임을 확인할 수 없지만 삭제합니다/ }));
    fireEvent.change(screen.getByRole('textbox', { name: /근거와 사유/ }), {
      target: { value: '판단 까닭' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /글의 주소/ }), {
      target: { value: ADDRESS },
    });
    fireEvent.click(screen.getByRole('button', { name: '찾기' }));
    expect(await screen.findByText(/삭제 권한이 없어 삭제할 수 없습니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(screen.getByText(/삭제할 수 없는 글이 있습니다/)).toBeDefined();

    fireEvent.click(choice.getByRole('radio', { name: /^삭제하지 않습니다/ }));
    fireEvent.click(screen.getByRole('button', { name: '결정 기록' }));
    expect(screen.getByText('이의제기 방법을 입력해 주세요.')).toBeDefined();
    expect(backend.count(DECIDE)).toBe(0);
  });
});

describe('제3자 제공 현황이 비어 있을 때', () => {
  const empty = {
    requestId: 5,
    thirdParty: [],
    additionalUses: [],
    continuous: [],
    outsideContinuous: [],
    unlisted: [],
  } satisfies PrivacyRequestProvisions;
  const open = (person: AdminMe, request: PrivacyRequestDetail) => {
    const backend = createBackend({
      [ME]: () => json(200, person),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, request),
      'GET /api/admin/privacy-requests/5/provisions': () => json(200, empty),
    });
    mountApp(backend.client, '/privacy-requests/5');
  };

  it('이어진 정보주체 기록이 없으면 그 때문에 찾지 못했다고 알리고, 대장을 쓸 수 없는 담당자에게는 링크가 없다', async () => {
    open(staff('VIEW', 'UPDATE'), detail());
    expect(await screen.findByText(/정보주체 기록이 연결되어 있지 않아/)).toBeDefined();
    expect(screen.getByText(/이 화면에서는 입력하지 않습니다/)).toBeDefined();
    expect(screen.queryByRole('link', { name: '제공 기록·대장으로 이동' })).toBeNull();
  });

  it('이어진 기록이 있는데 제공이 없으면 대장에 기록해야 한다고 알리고, 최고관리자는 대장으로 이동한다', async () => {
    open(
      {
        ...superAdmin(),
        superAdminFeatures: [{ key: 'privacy-provisions', label: '제공 기록·대장' }],
      },
      detail({ subjectRefs: ['member:7'] }),
    );
    expect(await screen.findByText(/제공했다고 알릴 기록이 없습니다/)).toBeDefined();
    expect(screen.queryByText(/정보주체 기록이 연결되어 있지 않아/)).toBeNull();
    expect(
      screen.getByRole('link', { name: '제공 기록·대장으로 이동' }).getAttribute('href'),
    ).toMatch(/\/privacy-provisions$/);
  });
});

describe('늦은 응답이 아래 칸을 밀지 않는다', () => {
  it('열람 요구의 제공 현황이 늦게 와도 결정 라디오는 그 구역과 함께 보인다', async () => {
    const PROVISIONS = 'GET /api/admin/privacy-requests/5/provisions';
    const provisions = heldRoute(() =>
      json(200, {
        requestId: 5,
        thirdParty: [],
        additionalUses: [],
        continuous: [],
        outsideContinuous: [],
        unlisted: [],
      } satisfies PrivacyRequestProvisions),
    );
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
      [PROVISIONS]: provisions.route,
    });
    mountApp(backend.client, '/privacy-requests/5');
    await waitFor(() => {
      expect(backend.count(PROVISIONS)).toBeGreaterThan(0);
    });
    // 요구는 왔지만 제공 현황(결정 폼 위의 구역)을 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    await expect(
      screen.findByRole('radio', { name: '거절함' }, { timeout: 300 }),
    ).rejects.toThrow();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      provisions.release();
      await Promise.resolve();
    });
    await heading(DETAIL_HEADING);
    expect(screen.getByRole('radio', { name: '거절함' })).toBeDefined();
    expect(document.querySelector('[data-kasl-privacy-request-provisions]')).not.toBeNull();
    expect(loadingShown()).toBe(false);
  });

  it('접수 폼은 정보주체 기록의 종류가 온 뒤에 보인다: 종류 칸이 늦게 생겨 [접수]를 밀지 않는다', async () => {
    const KINDS = 'GET /api/admin/data-subjects/kinds?context=privacy-requests';
    const kinds = heldRoute(() =>
      json(200, {
        items: [
          { type: 'member', label: '회원', canGroup: false, groupFields: [] },
          { type: 'comment', label: '비회원 댓글', canGroup: false, groupFields: [] },
        ],
      }),
    );
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'CREATE', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [KINDS]: kinds.route,
    });
    mountApp(backend.client, '/privacy-requests/new');
    await waitFor(() => {
      expect(backend.count(KINDS)).toBe(1);
    });
    await expect(screen.findByRole('button', { name: '접수' }, { timeout: 300 })).rejects.toThrow();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      kinds.release();
      await Promise.resolve();
    });
    await heading('요구 접수');
    expect(screen.getByRole('button', { name: '접수' })).toBeDefined();
    // 종류를 이미 받아 찾기 버튼이 바로 열린다
    const dialog = await openPicker('정보주체 찾기');
    expect(dialog.getByRole('combobox', { name: '찾을 종류' })).toBeDefined();
  });
});

describe('홈페이지 접수와 "요구가 아님"', () => {
  const DISMISS = 'POST /api/admin/privacy-requests/5/dismiss';
  const online = (overrides: Partial<PrivacyRequestDetail> = {}) =>
    detail({
      channel: 'ONLINE',
      kinds: ['DELETION'],
      createdByName: '홈페이지 접수',
      onlineUnverified: true,
      dismissible: true,
      ...overrides,
    });

  it('목록에 "홈페이지 접수, 본인 확인 전"을 글자 배지로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW')),
      [PROFILE]: () => json(200, profile),
      [LIST]: () => json(200, page([summary({ channel: 'ONLINE', onlineUnverified: true })])),
    });
    mountApp(backend.client, '/privacy-requests');
    await heading('정보주체 요구');

    const table = within(await screen.findByRole('table', { name: /정보주체 요구/ }));
    expect(table.getByText('홈페이지 접수, 본인 확인 전')).toBeDefined();
  });

  it('사유 없이 지우려 하면 칸 옆에 알리고 초점을 칸으로 옮기며, 사유를 적으면 지우고 목록으로 돌아간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, online()),
      [DISMISS]: () => new Response(null, { status: 204 }),
      [LIST]: () => json(200, page([])),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    expect(screen.getByText(/방문자가 홈페이지의 요구 화면에서 제출한 요구입니다/)).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '요구가 아님' }));
    const dialog = within(await screen.findByRole('dialog', { name: '요구가 아님' }));
    expect(dialog.getByText(/본인 확인이 안 되는 요구는 여기서 삭제하지 말고/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '삭제' }));
    const reason = dialog.getByRole('textbox', { name: /요구가 아니라고 판단한 사유/ });
    expect(document.activeElement).toBe(reason);
    expect(
      dialog.getByText('요구가 아니라고 판단한 사유를 500자 안으로 입력해 주세요.'),
    ).toBeDefined();
    expect(backend.count(DISMISS)).toBe(0);

    fireEvent.change(reason, { target: { value: '상품 광고 글' } });
    fireEvent.click(dialog.getByRole('button', { name: '삭제' }));

    await heading('정보주체 요구');
    expect(backend.bodyOf(DISMISS)).toEqual({ reason: '상품 광고 글', version: 1 });
    expect((await notice()).getByText('요구가 아닌 제출을 삭제했습니다.')).toBeDefined();
  });

  it('요구가 아니라고 판단한 사유를 입력하다 닫으면 묻는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, online()),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    await expectCloseGuarded({
      name: '요구가 아님',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '요구가 아님' }));
      },
      field: (dialog) => dialog.getByRole('textbox', { name: /요구가 아니라고 판단한 사유/ }),
      value: '상품 광고 글',
    });
  });

  it('정보주체 기록이 비어 있으면 접수 내용 수정의 대상 찾기로 바로 잇는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, online()),
      'GET /api/admin/data-subjects/kinds?context=privacy-requests': () =>
        json(200, {
          items: [
            { type: 'member', label: '회원', canGroup: false, groupFields: [] },
            { type: 'form-submission', label: '폼 제출', canGroup: false, groupFields: [] },
          ],
        }),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText(/회원 계정이나 폼 제출, 비회원 댓글을 찾아 이어 두면/)).toBeDefined();
    fireEvent.click(screen.getByRole('link', { name: '회원·폼 제출·댓글에서 찾기' }));
    expect(await screen.findByRole('button', { name: '정보주체 찾기' })).toBeDefined();
  });

  it('본인 확인을 적은 요구에는 [요구가 아님]을 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () =>
        json(
          200,
          online({ identityCheck: '전화로 확인', onlineUnverified: false, dismissible: false }),
        ),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.queryByRole('button', { name: '요구가 아님' })).toBeNull();
  });
});

describe('확인되지 않아 종결', () => {
  const CLOSE = 'POST /api/admin/privacy-requests/5/close-unverified';
  const closed = (overrides: Partial<PrivacyRequestDetail> = {}) =>
    detail({
      state: 'CLOSED',
      outcome: 'UNVERIFIED',
      unverifiedReason: 'NO_RESPONSE',
      verificationRequests: [
        { requestedOn: '2026-12-07', channel: 'EMAIL', method: '가입 이메일로 회신 요청' },
        { requestedOn: '2026-12-09', channel: 'PHONE', method: '문의 때 적은 번호로 내용 확인' },
      ],
      objectionMethod: '개인정보 보호책임자에게 이메일로 이의제기',
      actionNote: '두 번의 요청에 응답 없음',
      notifiedOn: '2026-12-12',
      noticeMethod: '이메일',
      closedAt: '2026-12-12T03:00:00Z',
      requesterName: null,
      requesterContact: null,
      version: 2,
      ...overrides,
    });

  it('안내 확인과 확인 요청 기록이 없으면 닫지 않고, 채우면 통지문을 만들어 보이고 확인을 거쳐 닫는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail()),
      [CLOSE]: () => json(200, closed()),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText('본인(대리인) 확인이 끝내 되지 않나요?')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '확인되지 않아 종결' }));
    const form = within(
      (await screen.findByRole('heading', { name: '확인되지 않아 종결' })).closest(
        'form',
      ) as HTMLElement,
    );
    // 거절이 아니므로 거절 근거 목록이 없고 근거는 정해져 있다
    expect(form.queryByRole('radiogroup', { name: /근거/ })).toBeNull();
    expect(form.getByText('개인정보 보호법 시행령 제46조 제1항')).toBeDefined();
    expect(
      form.getByText(
        /수집할 때 받지 않은 서류\(신분증 사본 등\)를 요구했다가 제출하지 않았다는 이유로는 종결할 수 없습니다/,
      ),
    ).toBeDefined();
    // 법정 기한과 열람 연기로 가는 길을 보이고 기다리는 기간은 정하지 않는다
    expect(form.getByText(/법정 기한: 받은 날부터 10일, .*16\.\(4일 남음\)/)).toBeDefined();
    expect(form.getByText(/법에 정해져 있지 않습니다/)).toBeDefined();
    expect(form.getByRole('button', { name: '열람 연기' })).toBeDefined();

    fireEvent.click(form.getByRole('button', { name: '확인되지 않아 종결' }));
    const acknowledged = form.getByRole('checkbox', { name: /위 안내를 읽었습니다/ });
    expect(document.activeElement).toBe(acknowledged);
    expect(form.getByText('안내를 읽고 확인란을 선택해 주세요.')).toBeDefined();
    expect(backend.count(CLOSE)).toBe(0);

    fireEvent.click(acknowledged);
    fireEvent.change(form.getByLabelText(/확인 요청 1의 요청한 날/), {
      target: { value: '2026-12-09' },
    });
    chooseOption(form.getByRole('combobox', { name: /확인 요청 1의 연락 경로/ }), 'PHONE');
    fireEvent.change(form.getByRole('textbox', { name: /확인 요청 1의 요청한 확인 방법/ }), {
      target: { value: '문의 때 적은 번호로 내용 확인' },
    });
    fireEvent.click(form.getByRole('button', { name: '확인 요청 기록 추가' }));
    fireEvent.change(form.getByLabelText(/확인 요청 2의 요청한 날/), {
      target: { value: '2026-12-07' },
    });
    chooseOption(form.getByRole('combobox', { name: /확인 요청 2의 연락 경로/ }), 'EMAIL');
    fireEvent.change(form.getByRole('textbox', { name: /확인 요청 2의 요청한 확인 방법/ }), {
      target: { value: '가입 이메일로 회신 요청' },
    });
    expect(
      form.getByText('첫 확인 요청부터 5일, 마지막 확인 요청부터 3일 지났습니다.'),
    ).toBeDefined();
    fireEvent.click(form.getByRole('radio', { name: /응답 없음/ }));
    fireEvent.change(form.getByRole('textbox', { name: /이의제기 방법/ }), {
      target: { value: '개인정보 보호책임자에게 이메일로 이의제기' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /지금 종결하는 사유/ }), {
      target: { value: '두 번의 요청에 응답 없음' },
    });

    // 통지문: 사유, 요청한 날·경로·방법(날짜 순), 다시 요구할 수 있음, 이의제기 방법, 근거. 개인정보와 정보 유무는 없다
    const text = form.getByRole<HTMLTextAreaElement>('textbox', { name: /^통지문/ }).value;
    expect(text).toContain('처리 결과: 본인(대리인) 확인이 되지 않아 처리하지 못함');
    expect(text).toContain('요구 내용: 개인정보 열람 요구');
    expect(text.indexOf('가입 이메일로 회신 요청')).toBeLessThan(
      text.indexOf('문의 때 적은 번호로 내용 확인'),
    );
    expect(text).toContain('언제든 다시 요구하실 수 있습니다');
    expect(text).toContain('이의제기 방법: 개인정보 보호책임자에게 이메일로 이의제기');
    expect(text).toContain('근거: 개인정보 보호법 시행령 제46조 제1항');
    expect(text).not.toContain('시험 요청인');
    expect(text).not.toContain('requester@example.com');
    expect(text).not.toContain('응답 없음');
    expect(form.getByText('보낼 연락처: requester@example.com')).toBeDefined();

    fireEvent.change(form.getByLabelText(/^결과를 알린 날/), { target: { value: '2026-12-12' } });
    fireEvent.change(form.getByRole('textbox', { name: /^알린 방법/ }), {
      target: { value: '이메일' },
    });
    fireEvent.click(form.getByRole('button', { name: '확인되지 않아 종결' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '확인되지 않아 종결' }));
    expect(dialog.getByText(/이름과 연락처를 삭제합니다/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '기록하고 종결' }));

    expect(
      await actionFinished('확인되지 않아 처리하지 못한 것으로 기록하고 요구를 종결했습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(CLOSE)).toEqual({
      verificationRequests: [
        { requestedOn: '2026-12-09', channel: 'PHONE', method: '문의 때 적은 번호로 내용 확인' },
        { requestedOn: '2026-12-07', channel: 'EMAIL', method: '가입 이메일로 회신 요청' },
      ],
      reason: 'NO_RESPONSE',
      objectionMethod: '개인정보 보호책임자에게 이메일로 이의제기',
      closingNote: '두 번의 요청에 응답 없음',
      acknowledged: true,
      notifiedOn: '2026-12-12',
      noticeMethod: '이메일',
      version: 1,
    });
  });

  it('닫은 요구는 거절이 아닌 결과, 정해진 근거, 확인 요청 기록과 사유, 지금 닫은 사유를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, closed({ relation: 'DELEGATE' })),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.getByText('본인(대리인) 확인이 되지 않아 처리하지 못함')).toBeDefined();
    expect(screen.getByText('개인정보 보호법 시행령 제46조 제1항, 제45조 제2항')).toBeDefined();
    expect(screen.getByText(/이메일: 가입 이메일로 회신 요청/)).toBeDefined();
    expect(screen.getByText('응답 없음')).toBeDefined();
    expect(screen.getByText('지금 종결하는 사유')).toBeDefined();
    expect(screen.queryByText('거절함')).toBeNull();
    expect(screen.queryByRole('button', { name: '확인되지 않아 종결' })).toBeNull();
  });

  it('본인 확인 방법을 적은 본인의 요구에는 [확인되지 않아 닫기]를 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ identityCheck: '가입 이메일로 확인' })),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);

    expect(screen.queryByRole('button', { name: '확인되지 않아 종결' })).toBeNull();
  });

  it('서버가 확인 요청 기록의 칸을 거부하면 그 칸에 알리고 초점을 옮긴다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, staff('VIEW', 'UPDATE')),
      [PROFILE]: () => json(200, profile),
      [DETAIL]: () => json(200, detail({ kinds: ['DELETION'] })),
      [CLOSE]: () =>
        problem(400, 'invalid-input', {
          errors: [
            {
              field: 'verificationRequests[0].requestedOn',
              message: '확인을 요청한 날을 입력해 주세요. 요구를 받은 날과 오늘 사이여야 합니다.',
            },
          ],
        }),
    });
    mountApp(backend.client, '/privacy-requests/5');
    await heading(DETAIL_HEADING);
    fireEvent.click(screen.getByRole('button', { name: '확인되지 않아 종결' }));
    const form = within(
      (await screen.findByRole('heading', { name: '확인되지 않아 종결' })).closest(
        'form',
      ) as HTMLElement,
    );
    // 열람 요구가 아니면 열람 연기로 잇지 않는다
    expect(form.queryByRole('button', { name: '열람 연기' })).toBeNull();
    fireEvent.click(form.getByRole('checkbox', { name: /위 안내를 읽었습니다/ }));
    const date = form.getByLabelText(/확인 요청 1의 요청한 날/);
    fireEvent.change(date, { target: { value: '2026-12-08' } });
    chooseOption(form.getByRole('combobox', { name: /확인 요청 1의 연락 경로/ }), 'EMAIL');
    fireEvent.change(form.getByRole('textbox', { name: /확인 요청 1의 요청한 확인 방법/ }), {
      target: { value: '회신 요청' },
    });
    fireEvent.click(form.getByRole('radio', { name: /불일치/ }));
    fireEvent.change(form.getByRole('textbox', { name: /이의제기 방법/ }), {
      target: { value: '이메일' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /지금 종결하는 사유/ }), {
      target: { value: '맞지 않음' },
    });
    fireEvent.change(form.getByLabelText(/^결과를 알린 날/), { target: { value: '2026-12-12' } });
    fireEvent.change(form.getByRole('textbox', { name: /^알린 방법/ }), {
      target: { value: '이메일' },
    });
    fireEvent.click(form.getByRole('button', { name: '확인되지 않아 종결' }));
    const dialog = within(await screen.findByRole('alertdialog', { name: '확인되지 않아 종결' }));
    fireEvent.click(dialog.getByRole('button', { name: '기록하고 종결' }));

    await waitFor(() => {
      expect(document.activeElement).toBe(date);
    });
    expect(
      form.getByText('확인을 요청한 날을 입력해 주세요. 요구를 받은 날과 오늘 사이여야 합니다.'),
    ).toBeDefined();
  });
});
