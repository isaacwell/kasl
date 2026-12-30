// @vitest-environment jsdom
import { focusManager } from '@tanstack/react-query';
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { AdminMe, SettingItem } from '../src/api/types.ts';
import { createModerationAdmin } from '../src/moderation/admin/index.ts';
import type {
  CopyrightAgentAdminView,
  LegalBasisView,
  LegalFile,
  LegalRequest,
  LegalRequestCreated,
} from '../src/moderation/admin/legal-api.ts';
import {
  ME,
  asksBeforeUnload,
  createBackend,
  heading,
  json,
  me,
  mountApp,
  problem,
  refusedFirst,
  retryInDialog,
  openDialog,
} from './admin-fixtures.tsx';
import { legalEventDetails } from '../src/moderation/admin/legal-events.ts';
import { reportsAdminI18n } from '../src/moderation/admin/messages/index.ts';
import { isoDate } from '../src/i18n/format.ts';
import { chooseOption } from './select-helpers.ts';
import { expectOpensRightAfter } from './more-help.ts';
import { foundPage, pickFrom } from './picker-helpers.ts';
import { unmountAll } from './mounted.ts';

/*
 * 기관 요청 화면: 근거별 게시자 통지(긴급차단의 "알림 권장"은 미리 고르지 않는다), 받은 서류의 보관과 사본 메일,
 * 법적 보류, 처리 기록 내려받기(근거 열). 서버의 검사·감사는 백엔드 테스트가 본다. 여기서는 화면이 보내는 요청과 안내를 본다.
 */

const module = createModerationAdmin();
const LIST = 'GET /api/admin/legal-requests?page=1&size=20&status=OPEN';
const BASES = 'GET /api/admin/legal-requests/bases';
const TYPES = 'GET /api/admin/reports/target-types';
const CREATE = 'POST /api/admin/legal-requests';
const CREATE_WITH_FILES = 'POST /api/admin/legal-requests/with-files';
const DETAIL = 'GET /api/admin/legal-requests/5';
/** 대상 글은 번호를 쓰지 않고 찾아서 고른다 */
const TARGET_SEARCH = 'GET /api/admin/reports/targets/board-post?q=7&page=1&size=20';
const TARGET_FOUND = () =>
  json(
    200,
    foundPage([
      {
        type: 'board-post',
        id: 7,
        label: '문제의 글',
        author: '글쓴이',
        date: '2026-12-01',
        status: '공개',
        detail: null,
        publicPath: null,
      },
    ]),
  );

async function pickTarget() {
  const opener = await screen.findByRole('button', { name: / 찾기$/ });
  await pickFrom(opener.textContent, '7', ['문제의 글 (7번)']);
}
const SUSPEND = 'POST /api/admin/legal-requests/5/suspension';
const COPIES = 'POST /api/admin/legal-requests/5/copies';
const FILE = 'GET /api/admin/legal-requests/5/files/1';
const HOLD = 'POST /api/admin/legal-requests/5/retention-hold';
const RELEASE = 'DELETE /api/admin/legal-requests/5/retention-hold?version=3';
const EXPORT =
  'GET /api/admin/legal-requests/export?from=2026-12-01&to=2026-12-10&reason=court+order';

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-12-10T03:00:00Z'));
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

const admin = (actions: readonly ('VIEW' | 'UPDATE' | 'EXPORT')[]): AdminMe =>
  me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions: actions.map((action) => `reports:${action}` as const),
    menus: [
      {
        key: 'reports',
        label: '신고 처리',
        group: 'CONTENT',
        zone: 'CORE',
        order: 320,
        personalData: true,
        actions: [...actions],
      },
    ],
  });

const BASIS_VIEWS: LegalBasisView[] = [
  {
    basis: 'ELECTION',
    dueRequired: true,
    opinion: false,
    optional: false,
    measures: [
      { measure: 'DELETE', authorNotice: 'ALWAYS', blocks: true, noticeRecommended: false },
      { measure: 'RESTRICT', authorNotice: 'ALWAYS', blocks: true, noticeRecommended: false },
    ],
  },
  {
    basis: 'KCC_ORDER',
    dueRequired: false,
    opinion: true,
    optional: false,
    measures: [
      { measure: 'RESTRICT', authorNotice: 'CHOOSE', blocks: true, noticeRecommended: false },
    ],
  },
  {
    basis: 'COPYRIGHT_EMERGENCY',
    dueRequired: false,
    opinion: false,
    optional: false,
    measures: [
      { measure: 'BLOCK_ACCESS', authorNotice: 'CHOOSE', blocks: true, noticeRecommended: true },
    ],
  },
  {
    basis: 'COPYRIGHT_TAKEDOWN',
    dueRequired: false,
    opinion: false,
    optional: false,
    measures: [{ measure: 'STOP', authorNotice: 'ALWAYS', blocks: true, noticeRecommended: false }],
  },
];

const file = (overrides: Partial<LegalFile> = {}): LegalFile => ({
  id: 1,
  kind: 'REQUEST',
  name: 'request.pdf',
  contentType: 'application/pdf',
  size: 2048,
  createdByName: '김관리',
  createdAt: '2026-12-09T01:00:00Z',
  ...overrides,
});

const request = (overrides: Partial<LegalRequest> = {}): LegalRequest => ({
  id: 5,
  intakeNo: 2,
  basis: 'COPYRIGHT_TAKEDOWN',
  measure: 'STOP',
  requester: '-',
  receivedOn: '2026-12-09',
  dueOn: null,
  documentNo: null,
  detail: null,
  work: '사진 「겨울」',
  comply: null,
  complyReason: null,
  notifyAuthor: null,
  notifyReason: null,
  opinion: null,
  status: 'OPEN',
  stage: 'RESUME_WINDOW',
  stageOn: '2027-01-08',
  blocked: true,
  claimant: true,
  resumeRequester: false,
  candidate: false,
  closedAt: null,
  resultReportedOn: null,
  createdAt: '2026-12-09T01:00:00Z',
  createdByName: '김관리',
  deadlines: [],
  targets: [
    {
      id: 1,
      targetType: 'board-post',
      targetId: 7,
      location: null,
      memberAuthor: false,
      reportId: 11,
      reportStatus: 'BLOCKED',
      title: null,
      titleHidden: null,
    },
  ],
  siblings: [],
  splittable: false,
  events: [],
  actions: ['NOTE', 'COPY_SENT', 'CLOSE'],
  objectionResults: [],
  files: [file()],
  retentionHoldReason: null,
  retentionHoldReviewOn: null,
  version: 3,
  ...overrides,
});

/** 등록한 결과. 게시자가 여럿이면 요청이 나뉜다 */
const registered = (...requests: LegalRequest[]): LegalRequestCreated => ({
  intakeNo: 2,
  requests,
});

const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

/** 처리한 결과는 초점이 간 구역의 제목 바로 아래 상태 줄에 끝난 시각과 함께 보인다(`''`는 줄이 비었는지 본다). 본문 맨 위의 알림 영역에는 또 내지 않는다 */
async function resultIn(region: string, text: string) {
  await waitFor(() => {
    const line = screen.getByRole('region', { name: region }).querySelector('[role="status"]');
    expect(line?.textContent.replace(/ \((오전|오후) \d{1,2}:\d{2}:\d{2}\)$/, ' (시각)')).toBe(
      text === '' ? '' : `${text} (시각)`,
    );
  });
  expect(screen.queryByRole('region', { name: '알림' })).toBeNull();
}

/** 저작권 중단 요청의 필수 칸(저작물, 권리주장자의 성명)을 채운다 */
function fillClaimant() {
  fireEvent.change(screen.getByRole('textbox', { name: /^저작물/ }), {
    target: { value: '사진 "겨울"' },
  });
  fireEvent.change(screen.getByRole('textbox', { name: /^성명\(상호\)/ }), {
    target: { value: '홍길동' },
  });
}

/** 공지한 저작권 수령인(공개 API). `configured`가 거짓이면 경고가 보인다 */
const PUBLIC_AGENT = 'GET /api/public/copyright-agent';
const publicAgent = (configured: boolean) => () =>
  json(200, {
    configured,
    name: null,
    department: null,
    phone: null,
    fax: null,
    faxNoneReason: null,
    email: null,
    address: null,
    resumeRequestDays: 30,
  });

describe('기관 요청 등록', () => {
  it('긴급차단은 "알림 권장"과 이유를 보이되 알림 여부는 미리 고르지 않는다. 다른 근거에는 권장이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
      [TARGET_SEARCH]: TARGET_FOUND,
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');

    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_EMERGENCY');
    fireEvent.click(screen.getByRole('radio', { name: '접속차단' }));

    expect(screen.getByText(/알림을 권장합니다/)).toBeDefined();
    expect(screen.getByText(/게시자는 차단된 날부터 5일 안에/)).toBeDefined();
    const notify = screen.getByRole('radiogroup', { name: /게시자에게 알릴지/ });
    expect(within(notify).queryAllByRole('radio', { checked: true })).toHaveLength(0);

    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'KCC_ORDER');
    fireEvent.click(screen.getByRole('radio', { name: '취급의 거부·정지·제한' }));
    expect(screen.getByRole('radiogroup', { name: /게시자에게 알릴지/ })).toBeDefined();
    expect(screen.queryByText(/알림을 권장합니다/)).toBeNull();
  });

  it('근거를 고르면 요청한 곳을 그 근거의 요청 주체로 채우거나 예를 보이고, 직접 쓴 값은 근거를 바꿔도 그대로 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
      [TARGET_SEARCH]: TARGET_FOUND,
      [CREATE]: () => json(200, registered(request({ basis: 'COPYRIGHT_EMERGENCY' }))),
      [DETAIL]: () => json(200, request({ basis: 'COPYRIGHT_EMERGENCY' })),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');
    const requester = () => screen.getByRole<HTMLInputElement>('textbox', { name: /요청한 곳/ });
    // 설명은 글자 수 한도와 함께 묶이므로 도움말 칸(-help)만 읽는다
    const help = () => document.getElementById(`${requester().id}-help`)?.textContent ?? '';
    expect(requester().value).toBe('');
    expect(help()).not.toContain('선거관리위원회');

    // 요청 주체가 하나인 근거는 채우고, 근거를 바꾸면 고치지 않은 기본값은 새 근거의 것으로 바뀐다
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_EMERGENCY');
    expect(requester().value).toBe('문화체육관광부장관');
    expect(help()).toContain('문화체육관광부장관이 합니다');
    expect(help()).not.toContain('선거관리위원회');
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'KCC_ORDER');
    expect(requester().value).toBe('방송미디어통신위원회');
    expect(help()).toContain('방송미디어통신위원회가 합니다');

    // 지역마다 다른 근거는 비워 두고 그 근거의 예를 보인다
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'ELECTION');
    expect(requester().value).toBe('');
    expect(help()).toContain('○○시 선거관리위원회');

    // 직접 쓴 값은 덮어쓰지 않는다
    fireEvent.change(requester(), { target: { value: '서울특별시 선거관리위원회' } });
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'KCC_ORDER');
    expect(requester().value).toBe('서울특별시 선거관리위원회');

    // 기본값도 고칠 수 있는 칸이다. 고친 값을 보낸다
    fireEvent.change(requester(), { target: { value: '' } });
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_EMERGENCY');
    expect(requester().value).toBe('문화체육관광부장관');
    fireEvent.change(requester(), { target: { value: '문화체육관광부' } });
    fireEvent.click(screen.getByRole('radio', { name: '접속차단' }));
    fireEvent.click(screen.getByRole('radio', { name: '알리지 않음' }));
    fireEvent.change(screen.getByRole('textbox', { name: /그렇게 정한 이유/ }), {
      target: { value: '악의적인 글' },
    });
    chooseOption(screen.getByRole('combobox', { name: /글 종류/ }), 'board-post');
    await pickTarget();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    await waitFor(() => {
      expect(backend.count(CREATE)).toBe(1);
    });
    expect(backend.bodyOf(CREATE)).toMatchObject({
      basis: 'COPYRIGHT_EMERGENCY',
      requester: '문화체육관광부',
    });
  });

  it('받은 요청서를 고르면 서류와 함께 등록하고, 게시중단이면 사본을 메일에 붙인다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
      [TARGET_SEARCH]: TARGET_FOUND,
      [CREATE_WITH_FILES]: () => json(200, registered(request())),
      [DETAIL]: () => json(200, request()),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');

    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_TAKEDOWN');
    fireEvent.click(screen.getByRole('radio', { name: '복제·전송의 중단' }));
    chooseOption(screen.getByRole('combobox', { name: /글 종류/ }), 'board-post');
    await pickTarget();
    const documents = within(screen.getByRole('group', { name: '받은 요청서·명령서' }));
    const copyNotice = documents.getByText(/중단 통보 이메일에 사본을 붙입니다/);
    // (?)의 글은 묶음 이름 바로 다음, 늘 보이는 설명과 파일 칸 앞에 펼쳐진다
    expectOpensRightAfter(documents.getByRole('button', { name: '받은 요청서·명령서 도움말' }), [
      copyNotice,
      documents.getByLabelText('파일 선택', { selector: 'input' }),
    ]);
    fillClaimant();
    const pdf = new File(['%PDF-1.4'], 'request.pdf', { type: 'application/pdf' });
    const input = documents.getByLabelText('파일 선택', { selector: 'input' });
    fireEvent.change(input, { target: { files: [pdf] } });
    expect(documents.getByRole('button', { name: 'request.pdf 제거' })).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    await heading('권리주장자의 복제·전송 중단 요청');
    expect(backend.count(CREATE_WITH_FILES)).toBe(1);
    expect(backend.count(CREATE)).toBe(0);
  });

  it('기관이 보낸 서류에는 요청을 처리하는 데 필요 없는 개인정보를 가려 달라고 적고, 권리주장자와 후보자의 서류에는 적지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () =>
        json(200, [...BASIS_VIEWS, { ...(BASIS_VIEWS[0] as LegalBasisView), basis: 'CANDIDATE' }]),
      [TYPES]: () => json(200, ['board-post']),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');
    const choose = (basis: string) => {
      chooseOption(screen.getByRole('combobox', { name: /근거/ }), basis);
    };
    const mask = () =>
      screen.queryByText(
        /기관이 보낸 요청서·명령서와 붙임 서류는 담당자의 이름과 연락처처럼 .* 가리고 업로드해 주세요/,
      );

    expect(mask()).toBeNull();
    choose('KCC_ORDER');
    const documents = within(screen.getByRole('group', { name: '받은 요청서·명령서' }));
    expect(mask()).not.toBeNull();
    // [파일 선택] 버튼의 설명으로 함께 읽힌다
    const described = documents
      .getByRole('button', { name: /^파일 선택/ })
      .getAttribute('aria-describedby');
    expect(document.getElementById(described ?? '')?.contains(mask())).toBe(true);
    choose('COPYRIGHT_TAKEDOWN');
    expect(mask()).toBeNull();
    choose('CANDIDATE');
    expect(mask()).toBeNull();
  });

  it('서류의 개수와 크기를 미리 확인해 그 칸에 오류를 보이고 초점을 옮기며, 권리주장자 정보가 게시자에게 간다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
      [TARGET_SEARCH]: TARGET_FOUND,
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');

    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_TAKEDOWN');
    fireEvent.click(screen.getByRole('radio', { name: '복제·전송의 중단' }));
    expect(
      screen.getByText(/권리주장자의 성명\(상호\)·전화번호·이메일·주소가 게시자에게/),
    ).toBeDefined();
    // 근거는 경고 문단의 [관련 법령] 버튼이 펼치는 곳에 있다
    const claimantBasis = screen.getByRole('button', { name: '권리주장자의 관련 법령' });
    expect(
      within(document.getElementById(claimantBasis.getAttribute('aria-controls')!)!).getByText(
        '「저작권법 시행령」 제41조 ①',
      ),
    ).toBeDefined();
    chooseOption(screen.getByRole('combobox', { name: /글 종류/ }), 'board-post');
    await pickTarget();
    fillClaimant();

    const big = new File(['%PDF-1.4'], 'big.pdf', { type: 'application/pdf' });
    Object.defineProperty(big, 'size', { value: 8 * 1024 * 1024 });
    const documents = within(screen.getByRole('group', { name: '받은 요청서·명령서' }));
    fireEvent.change(documents.getByLabelText('파일 선택', { selector: 'input' }), {
      target: { files: [big] },
    });
    const many = Array.from(
      { length: 10 },
      (_, index) => new File(['%PDF-1.4'], `memo${String(index)}.pdf`, { type: 'application/pdf' }),
    );
    const attachments = within(screen.getByRole('group', { name: /^붙임 서류/ }));
    fireEvent.change(attachments.getByLabelText('파일 선택', { selector: 'input' }), {
      target: { files: many },
    });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    const sizeError = documents.getByText(/파일 하나와 합계가 7 MB를 넘을 수 없습니다/);
    expect(
      attachments.getByText('서류는 요청 하나에 10개까지 업로드할 수 있습니다.'),
    ).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(sizeError);
    });
    expect(backend.count(CREATE_WITH_FILES)).toBe(0);
  });
});

describe('기관 요청 등록의 빠진 칸', () => {
  const open = async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');
    return backend;
  };

  it('보이는 필수 칸을 한 번에 모두 표시하고 처음 틀린 칸으로 초점이 간다', async () => {
    const backend = await open();
    fireEvent.change(screen.getByLabelText(/^받은 날/), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    for (const text of [
      '근거를 선택해 주세요.',
      '요청한 곳을 입력해 주세요.',
      '받은 날을 입력해 주세요.',
    ]) {
      expect(screen.getByText(text)).toBeDefined();
    }
    // 아직 보이지 않는 칸은 알리지 않는다
    expect(screen.queryByText('요청 내용을 선택해 주세요.')).toBeNull();

    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_TAKEDOWN');
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    for (const text of [
      '요청 내용을 선택해 주세요.',
      '중단을 요청한 저작물(제호 등)을 입력해 주세요.',
      '권리주장자의 성명(상호)을 입력해 주세요.',
    ]) {
      expect(screen.getByText(text)).toBeDefined();
    }
    expect(screen.queryByText('요청한 곳을 입력해 주세요.')).toBeNull();
    expect((document.activeElement as HTMLInputElement).name).toBe('measure');
    expect(backend.count(CREATE)).toBe(0);
  });

  it('근거마다 달라지는 필수 칸(이행기간, 의견제출, 알릴지와 이유)도 함께 표시한다', async () => {
    const backend = await open();
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'ELECTION');
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    expect(screen.getByText('요청서에 기재된 이행기간·기한을 입력해 주세요.')).toBeDefined();
    // 꼭 적어야 하는 날이면 "없으면 비워 둡니다"라고 하지 않는다
    expect(screen.getByText('요청서·명령서에 기재된 날을 입력합니다.')).toBeDefined();

    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'KCC_ORDER');
    fireEvent.click(screen.getByRole('radio', { name: '취급의 거부·정지·제한' }));
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    for (const text of [
      '의견제출(의견진술) 기회를 받았는지 선택해 주세요.',
      '알릴지 알리지 않을지 선택해 주세요.',
      '그렇게 정한 이유를 입력해 주세요.',
    ]) {
      expect(screen.getByText(text)).toBeDefined();
    }
    expect(backend.count(CREATE)).toBe(0);
  });
});

describe('저작권 수령인을 공지하지 않았을 때의 경고', () => {
  const WARNING = /수령인을 아직 공지하지 않았습니다\(저작권법 제103조 제4항\)/;
  const superAdmin = () => json(200, { ...admin(['VIEW', 'UPDATE']), superAdmin: true });

  it('등록 화면: 게시중단을 고르면 경고와 [수령인 지정하기]를 보이고, 등록은 막지 않는다', async () => {
    const backend = createBackend({
      [ME]: superAdmin,
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
      [TARGET_SEARCH]: TARGET_FOUND,
      [PUBLIC_AGENT]: publicAgent(false),
      [CREATE]: () => json(201, registered(request())),
      [DETAIL]: () => json(200, request()),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'KCC_ORDER');
    await waitFor(() => {
      expect(backend.count(PUBLIC_AGENT)).toBe(1);
    });
    expect(screen.queryByText(WARNING)).toBeNull();
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_TAKEDOWN');
    expect(await screen.findByText(WARNING)).toBeDefined();
    expect(screen.getByRole('link', { name: '수령인 지정하기' }).getAttribute('href')).toContain(
      '/site-settings?tab=copyright',
    );

    fireEvent.click(screen.getByRole('radio', { name: '복제·전송의 중단' }));
    chooseOption(screen.getByRole('combobox', { name: /글 종류/ }), 'board-post');
    await pickTarget();
    fillClaimant();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    await waitFor(() => {
      expect(backend.count(CREATE)).toBe(1);
    });
  });

  it('상세 화면과 재개 요구를 처리하는 폼에 보이고, 재개 요청서 경고보다 위에 있다', async () => {
    const backend = createBackend({
      [ME]: superAdmin,
      [PUBLIC_AGENT]: publicAgent(false),
      [DETAIL]: () =>
        json(200, request({ stage: 'RESUME_DECISION', actions: ['NOTE', 'RESUME_DECISION'] })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    expect(screen.getAllByText(WARNING)).toHaveLength(1);
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_DECISION');
    const form = within(screen.getByRole('dialog', { name: '처리 기록 입력' }));
    fireEvent.click(form.getByRole('radio', { name: '인정함(재개 예정)' }));
    const agent = form.getByText(WARNING);
    const file = form.getByText(/^재개 요청서가 업로드되지 않았습니다/);
    expect(agent.compareDocumentPosition(file) & Node.DOCUMENT_POSITION_FOLLOWING).not.toBe(0);
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'NOTE');
    expect(form.queryByText(WARNING)).toBeNull();
  });

  it('최고관리자가 아니면 들어갈 수 없는 설정의 링크 대신 최고관리자에게 요청하라고 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [PUBLIC_AGENT]: publicAgent(false),
      [DETAIL]: () => json(200, request()),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    expect(screen.getByText(WARNING).textContent).toContain('최고관리자에게 요청해 주세요');
    expect(screen.queryByRole('link', { name: '수령인 지정하기' })).toBeNull();
  });

  it.each([
    { name: '공지했으면', view: request(), agent: publicAgent(true) },
    { name: '끝난 요청이면', view: request({ status: 'CLOSED' }), agent: publicAgent(false) },
    {
      name: '게시중단이 아니면',
      view: request({ basis: 'KCC_ORDER', claimant: false }),
      agent: publicAgent(false),
    },
    { name: '알 수 없으면', view: request(), agent: () => problem(500, 'internal') },
  ])('$name 아무것도 보이지 않는다', async ({ view, agent }) => {
    const backend = createBackend({
      [ME]: superAdmin,
      [PUBLIC_AGENT]: agent,
      [DETAIL]: () => json(200, view),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await screen.findByRole('region', { name: '처리 기록' });
    expect(screen.queryByText(WARNING)).toBeNull();
  });
});

describe('요청서의 내용을 옮기는 입력란', () => {
  const RECOMMENDATION: LegalBasisView = {
    basis: 'COPYRIGHT_RECOMMENDATION',
    dueRequired: false,
    opinion: false,
    optional: true,
    measures: [
      {
        measure: 'SUSPEND_ACCOUNT',
        authorNotice: 'ALWAYS',
        blocks: false,
        noticeRecommended: false,
      },
      { measure: 'WARNING', authorNotice: 'ALWAYS', blocks: false, noticeRecommended: false },
    ],
  };

  it('계정 정지면 회원에게 이메일로 간다고 알리고 "메모"라고 부르지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, [RECOMMENDATION]),
      [TYPES]: () => json(200, ['board-post']),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');
    const helpOf = (field: HTMLElement) =>
      document.getElementById(`${field.id}-help`)?.textContent ?? '';
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_RECOMMENDATION');
    fireEvent.click(screen.getByRole('radio', { name: '복제·전송자에 대한 경고' }));
    expect(helpOf(screen.getByRole('textbox', { name: /요청서 내용 메모/ }))).toContain(
      '이메일로는 보내지 않습니다',
    );

    fireEvent.click(screen.getByRole('radio', { name: '계정 정지' }));
    expect(screen.queryByRole('textbox', { name: /메모/ })).toBeNull();
    expect(helpOf(screen.getByRole('textbox', { name: /명령·권고의 내용/ }))).toContain(
      '계정 정지 통지 이메일에 그대로 들어갑니다',
    );
  });
});

describe('기관 요청 상세', () => {
  it('받은 서류를 재인증 뒤 내려받고, 게시중단 요청서 사본을 메일로 보낸다', async () => {
    const createObjectURL = vi.fn(() => 'blob:sample');
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() }));
    let version = 3;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, request({ version })),
      [FILE]: () =>
        json(200, {
          requestId: 5,
          id: 1,
          name: 'request.pdf',
          contentType: 'application/pdf',
          content: btoa('%PDF-1.4'),
        }),
      [COPIES]: () => {
        version = 4;
        return json(200, request({ version }));
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');

    const files = within(screen.getByRole('region', { name: '받은 서류' }));
    expect(files.getByText(/^요청서·명령서 · .+ · 김관리/)).toBeDefined();
    fireEvent.click(files.getByRole('button', { name: 'request.pdf 열기(재인증)' }));
    await waitFor(() => {
      expect(createObjectURL).toHaveBeenCalledTimes(1);
    });
    expect(backend.count(FILE)).toBe(1);

    // 보낸 이메일은 되돌릴 수 없다: 누구에게 가는지 확인하고 보낸다. 취소하면 보내지 않고 버튼으로 돌아온다
    const send = files.getByRole('button', { name: '요청서 사본을 작성자에게 보내기' });
    send.focus();
    fireEvent.click(send);
    const asked = await screen.findByRole('alertdialog', { name: '요청서 사본 보내기' });
    expect(within(asked).getByText(/보낸 이메일은 취소할 수 없습니다/)).toBeDefined();
    fireEvent.click(within(asked).getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(backend.count(COPIES)).toBe(0);
    await waitFor(() => {
      expect(document.activeElement).toBe(send);
    });

    fireEvent.click(send);
    const dialog = await screen.findByRole('alertdialog', { name: '요청서 사본 보내기' });
    fireEvent.click(within(dialog).getByRole('button', { name: '사본 보내기' }));
    await resultIn('받은 서류', '사본을 이메일로 보냈습니다.');
    expect(backend.bodyOf(COPIES)).toEqual({ kind: 'REQUEST', version: 3 });
    // 상세를 새로 그려 누른 버튼이 사라진다: 초점은 그 구역의 제목으로 간다
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '받은 서류' }));
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('법적 보류를 설정하려면 사유와 다시 확인할 날이 필요하다', async () => {
    let current = request();
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, current),
      [HOLD]: () => {
        current = request({
          retentionHoldReason: '손해배상 소송 중',
          retentionHoldReviewOn: '2027-06-01',
          version: 4,
        });
        return json(200, current);
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');

    const form = openDialog('보류 설정');
    fireEvent.click(form.getByRole('button', { name: '보류 설정' }));
    expect(form.getByText('보류 사유를 입력해 주세요.')).toBeDefined();
    expect(form.getByText('다시 확인할 날을 입력해 주세요.')).toBeDefined();
    expect(backend.count(HOLD)).toBe(0);

    fireEvent.change(form.getByRole('textbox', { name: /보류 사유/ }), {
      target: { value: '손해배상 소송 중' },
    });
    fireEvent.change(form.getByLabelText(/다시 확인할 날/), { target: { value: '2027-06-01' } });
    fireEvent.click(form.getByRole('button', { name: '보류 설정' }));

    await resultIn('법적 보류', '법적 보류를 설정했습니다.');
    expect(backend.bodyOf(HOLD)).toEqual({
      reason: '손해배상 소송 중',
      reviewOn: '2027-06-01',
      version: 3,
    });
    expect(await screen.findByText(/보류 중: 손해배상 소송 중/)).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '법적 보류' }));
    });
  });

  it('보류 중인 요청은 [보류 해제]를 보이고, 확인 단계를 거쳐 해제한다: 처리 중에는 닫히지 않고, 해제한 뒤 초점은 구역 제목으로 (WCAG 3.3.4)', async () => {
    let released = false;
    let finish: () => void = () => undefined;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () =>
        json(
          200,
          released
            ? request({ version: 4 })
            : request({ retentionHoldReason: '소송 중', retentionHoldReviewOn: '2027-06-01' }),
        ),
      [RELEASE]: () =>
        new Promise<Response>((resolve) => {
          finish = () => {
            released = true;
            resolve(json(200, request({ version: 4 })));
          };
        }),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');

    const hold = within(screen.getByRole('region', { name: '법적 보류' }));
    fireEvent.click(hold.getByRole('button', { name: '보류 해제' }));
    // 확인 대화상자에서 취소하면 보내지 않는다
    const dialog = await screen.findByRole('alertdialog', { name: '보류 해제' });
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(backend.count(RELEASE)).toBe(0);
    fireEvent.click(hold.getByRole('button', { name: '보류 해제' }));
    const again = await screen.findByRole('alertdialog', { name: '보류 해제' });
    fireEvent.click(within(again).getByRole('button', { name: '보류 해제' }));
    // 처리 중: [취소]·Esc로 닫히지 않는다(닫히면 취소한 것처럼 보이지만 요청은 끝까지 간다)
    await waitFor(() => {
      expect(backend.count(RELEASE)).toBe(1);
    });
    const cancel = within(again).getByRole('button', { name: '취소' });
    expect(cancel.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(cancel);
    fireEvent.keyDown(again, { key: 'Escape' });
    expect(screen.getByRole('alertdialog', { name: '보류 해제' })).toBe(again);
    finish();
    await resultIn('법적 보류', '법적 보류를 해제했습니다.');
    expect(backend.count(RELEASE)).toBe(1);
    // [보류 해제] 버튼이 사라지므로 초점은 구역 제목으로 간다
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: '법적 보류' })).toBe(document.activeElement);
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('법적 보류 해제가 충돌(409)이면 다시 불러온 화면에서 초점이 구역 제목으로 간다', async () => {
    let version = 3;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () =>
        json(
          200,
          request({ version, retentionHoldReason: '소송 중', retentionHoldReviewOn: '2027-06-01' }),
        ),
      [RELEASE]: () => {
        // 다른 사람이 먼저 고쳤다
        version = 4;
        return problem(409, 'conflict');
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');

    const hold = within(screen.getByRole('region', { name: '법적 보류' }));
    fireEvent.click(hold.getByRole('button', { name: '보류 해제' }));
    const dialog = await screen.findByRole('alertdialog', { name: '보류 해제' });
    fireEvent.click(within(dialog).getByRole('button', { name: '보류 해제' }));
    const refused = await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' });
    expect(within(refused).getByText(/detail of conflict/)).toBeDefined();
    fireEvent.click(within(refused).getByRole('button', { name: '닫기' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: '법적 보류' })).toBe(document.activeElement);
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('법적 보류를 해제한 뒤 다시 불러오기가 실패하면 표시를 지워, 나중에 다른 처리로 새로 그릴 때 초점을 뺏지 않는다', async () => {
    let version = 3;
    let failDetail = false;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () =>
        failDetail
          ? problem(500, 'internal')
          : json(
              200,
              request({
                version,
                retentionHoldReason: version === 5 ? '새 사유' : '소송 중',
                retentionHoldReviewOn: '2027-06-01',
              }),
            ),
      [RELEASE]: () => {
        failDetail = true;
        return json(200, request({ version: 4 }));
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');

    const hold = within(screen.getByRole('region', { name: '법적 보류' }));
    fireEvent.click(hold.getByRole('button', { name: '보류 해제' }));
    const dialog = await screen.findByRole('alertdialog', { name: '보류 해제' });
    fireEvent.click(within(dialog).getByRole('button', { name: '보류 해제' }));
    await resultIn('법적 보류', '법적 보류를 해제했습니다.');

    // 나중에 다시 불러와 다른 버전(다른 사람이 고친 것)으로 새로 그려도 법적 보류 구역의 제목이 초점을 가져가지 않는다
    // (받아 둔 내용이 있으면 다시 받지 못해도 화면을 바꾸지 않는다)
    failDetail = false;
    version = 5;
    act(() => {
      focusManager.setFocused(false);
      focusManager.setFocused(true);
    });
    onTestFinished(() => {
      focusManager.setFocused(undefined);
    });
    await waitFor(() => {
      expect(screen.getByText(/보류 중: 새 사유/)).toBeDefined();
    });
    const section = await screen.findByRole('region', { name: '법적 보류' });
    expect(within(section).getByRole('heading', { name: '법적 보류' })).not.toBe(
      document.activeElement,
    );
  });

  it('보기 권한만 있으면 서류 목록만 보이고 올리기·사본·법적 보류는 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [DETAIL]: () => json(200, request()),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');

    const files = within(screen.getByRole('region', { name: '받은 서류' }));
    expect(files.getByRole('button', { name: 'request.pdf 열기(재인증)' })).toBeDefined();
    expect(files.queryByRole('button', { name: '서류 추가' })).toBeNull();
    expect(files.queryByRole('button', { name: /사본을/ })).toBeNull();
    expect(screen.queryByRole('region', { name: '법적 보류' })).toBeNull();
  });
});

const suspensionRequest = (overrides: Partial<LegalRequest> = {}): LegalRequest =>
  request({
    basis: 'COPYRIGHT_ORDER',
    measure: 'SUSPEND_ACCOUNT',
    requester: '문화체육관광부',
    detail: '경고 3회 뒤에도 전송',
    work: null,
    stage: 'SUSPENSION_PENDING',
    stageOn: null,
    blocked: false,
    claimant: false,
    targets: [
      {
        id: 1,
        targetType: 'board-post',
        targetId: 7,
        location: null,
        memberAuthor: true,
        reportId: null,
        reportStatus: null,
        title: null,
        titleHidden: null,
      },
    ],
    actions: ['NOTE', 'NOT_SUSPENDED'],
    files: [],
    ...overrides,
  });

describe('계정 정지 통지', () => {
  const openForm = async () => {
    await screen.findByRole('region', { name: '계정 정지 통지와 예약' });
    return openDialog('계정 정지 통지와 예약');
  };
  /** 확인하는 동안에는 폼의 대화상자가 거둬지므로 다시 찾는다 */
  const formAgain = async () =>
    within(await screen.findByRole('dialog', { name: '계정 정지 통지와 예약' }));
  const openPreview = async () => {
    fireEvent.click(await screen.findByRole('button', { name: '통지 내용 미리 보기' }));
    return screen.findByRole('alertdialog', { name: '통지하고 정지 예약' });
  };

  it('확인 대화상자에서 통지할 내용(대상, 시작·끝 날, 문안)을 본 뒤 통지하고 예약한다. 메일 주소가 없으면 대화상자를 닫고 통지 방법과 날 칸을 보인다', async () => {
    let calls = 0;
    let version = 3;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, suspensionRequest({ version })),
      [SUSPEND]: () => {
        calls += 1;
        if (calls === 1) {
          return problem(400, 'validation', {
            errors: [{ field: 'channel', message: '회원의 메일 주소가 없습니다.' }],
          });
        }
        version = 4;
        return json(200, suspensionRequest({ version }));
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    let form = await openForm();

    // 빈 칸이 있으면 대화상자를 열지 않는다
    fireEvent.click(form.getByRole('button', { name: '통지 내용 미리 보기' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    fireEvent.click(form.getByRole('radio', { name: /7번/ }));
    fireEvent.change(form.getByRole('textbox', { name: /정지 기간/ }), { target: { value: '30' } });

    const opened = await openPreview();
    const preview = within(opened);
    expect(preview.getByText(/회원의 계정 이메일로 아래 내용을 보내고/)).toBeDefined();
    expect(preview.getByText(/7번/)).toBeDefined();
    expect(preview.getByText(/2026.+12.+18/)).toBeDefined();
    expect(preview.getByText(/2027.+1.+17/)).toBeDefined();
    expect(preview.getByText('회원의 계정 이메일')).toBeDefined();
    expect(preview.getByText(/경고를 3회 이상 받았고/)).toBeDefined();
    expect(preview.getByText('경고 3회 뒤에도 전송')).toBeDefined();
    // 취소하면 보내지 않고 입력은 그대로다
    fireEvent.click(preview.getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(backend.count(SUSPEND)).toBe(0);
    form = await formAgain();
    expect(form.getByRole<HTMLInputElement>('textbox', { name: /정지 기간/ }).value).toBe('30');

    const again = within(await openPreview());
    fireEvent.click(again.getByRole('button', { name: '통지하고 정지 예약' }));
    form = await formAgain();
    expect(form.getByText('회원의 메일 주소가 없습니다.')).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(form.getByRole('group', { name: '이메일 대신 통지한 방법' })).toBeDefined();
    const method = form.getByRole('textbox', { name: /^방법/ });
    await waitFor(() => {
      expect(document.activeElement).toBe(method);
    });
    fireEvent.change(method, { target: { value: '등기우편' } });
    fireEvent.change(form.getByLabelText(/^통지한 날/), { target: { value: '2026-12-09' } });
    const manual = within(await openPreview());
    expect(manual.getByText('등기우편')).toBeDefined();
    expect(manual.getByText(/2026.+12.+17/)).toBeDefined();
    expect(manual.getByText(/2026.+12.+9/)).toBeDefined();
    expect(manual.queryByText(/이메일로 아래 내용을 보내고/)).toBeNull();
    fireEvent.click(manual.getByRole('button', { name: '통지하고 정지 예약' }));

    expect(await (await notice()).findByText('정지를 알리고 예약했습니다.')).toBeDefined();
    expect(backend.bodyOf(SUSPEND)).toEqual({
      targetId: 1,
      days: 30,
      channel: '등기우편',
      noticedOn: '2026-12-09',
      version: 3,
    });
    // 새로 그린 상세의 처리 기록으로 초점이 간다
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 기록' }));
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('명령의 내용을 적지 않았으면 문안이 "아래 명령의 내용"을 가리키지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, suspensionRequest({ detail: null })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const form = await openForm();
    fireEvent.click(form.getByRole('radio', { name: /7번/ }));
    fireEvent.change(form.getByRole('textbox', { name: /정지 기간/ }), { target: { value: '10' } });
    const preview = within(await openPreview());
    expect(preview.getByText(/경고를 3회 이상 받았고/)).toBeDefined();
    expect(preview.queryByText(/아래.*내용을 보세요/)).toBeNull();
  });

  it('시정권고면 법에 통지 규정이 없지만 7일 전에 알린다는 문안을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, suspensionRequest({ basis: 'COPYRIGHT_RECOMMENDATION' })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const form = await openForm();
    fireEvent.click(form.getByRole('radio', { name: /7번/ }));
    fireEvent.change(form.getByRole('textbox', { name: /정지 기간/ }), { target: { value: '10' } });
    const preview = within(await openPreview());
    expect(preview.getByText(/반복적으로 불법복제물등을 전송했다고/)).toBeDefined();
    expect(preview.queryByText(/경고를 3회 이상/)).toBeNull();
  });

  it('회원이 쓴 글이 없으면 정지할 계정이 없다고 안내하고, 처리 기록에서 "정지할 수 없음"을 고르게 한다', async () => {
    const guest = suspensionRequest().targets.map((target) => ({ ...target, memberAuthor: false }));
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, suspensionRequest({ targets: guest })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const form = within(await screen.findByRole('region', { name: '계정 정지 통지와 예약' }));
    expect(form.getByText(/정지할 계정이 없습니다/)).toBeDefined();
    expect(form.queryByRole('button')).toBeNull();

    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'NOT_SUSPENDED');
    expect(screen.getByText(/정지할 계정이 없을 때 선택합니다/)).toBeDefined();
    expect(
      screen.getByRole('textbox', { name: /메모/ }).getAttribute('aria-required') ??
        screen.getByRole('textbox', { name: /메모/ }).getAttribute('required'),
    ).not.toBeNull();
  });
});

type LegalEvent = LegalRequest['events'][number];

const event = (
  id: number,
  kind: LegalEvent['kind'],
  overrides: Partial<LegalEvent> = {},
): LegalEvent => ({
  id,
  kind,
  occurredOn: '2026-12-09',
  channel: null,
  result: null,
  note: null,
  createdByName: '김관리',
  createdAt: '2026-12-09T01:00:00Z',
  ...overrides,
});

const TAKEDOWN_DUE: LegalRequest['deadlines'][number] = {
  kind: 'TAKEDOWN_NOTICE',
  recommended: '2026-12-11',
  statutory: '2026-12-14',
  done: false,
  immediate: false,
};
const ACTIONS = 'POST /api/admin/legal-requests/5/actions';

describe('중단 통보 확인 전의 안내', () => {
  const pending = (overrides: Partial<LegalRequest> = {}) =>
    request({
      stage: 'NOTICE_PENDING',
      stageOn: '2026-12-11',
      actions: ['NOTE', 'CLAIMANT_NOTIFIED', 'COPY_SENT', 'NOTICE_DONE'],
      deadlines: [TAKEDOWN_DUE],
      events: [
        event(1, 'CLAIMANT_NOTIFIED', { channel: 'MAIL', result: 'stopped' }),
        event(2, 'AUTHOR_NOTIFIED', { channel: 'MAIL', result: '1' }),
        event(3, 'COPY_SENT', { channel: 'MAIL', result: 'request' }),
      ],
      ...overrides,
    });
  const guide = async () =>
    within(await screen.findByRole('region', { name: '중단 통보를 마쳤는지 확인해 주세요' }));

  it('저절로 나간 통보와 남은 일·기한을 보이고, 버튼을 누르면 할 일이 골라진 채 날짜 칸으로 간다. 날짜는 게시자에게 알린 날이다', async () => {
    let current = pending();
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, current),
      [ACTIONS]: () => {
        current = pending({
          stage: 'RESUME_WINDOW',
          actions: ['NOTE', 'RESUME_REQUESTED'],
          version: 4,
        });
        return json(200, current);
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const shown = await guide();
    expect(shown.getByText('권리주장자에게 통보 이메일을 보냈습니다.')).toBeDefined();
    expect(shown.getByText('게시자 1명에게 통보 이메일과 요청서 사본을 보냈습니다.')).toBeDefined();
    // 기한은 말일이 휴일이면 늘어나는 법정 기한이다
    expect(shown.getByText(/3일 안\(2026.+12.+14.*까지\)에 마쳐야 합니다/)).toBeDefined();

    fireEvent.click(shown.getByRole('button', { name: '중단 통보 마침 기록' }));
    const on = await screen.findByLabelText<HTMLInputElement>(/^게시자가 통보를 받은 날/);
    await waitFor(() => {
      expect(document.activeElement).toBe(on);
    });
    expect(on.value).toBe('2026-12-09');

    // 비우면 보내지 않는다(서버가 오늘로 적지 않게)
    fireEvent.change(on, { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    expect(await screen.findByText('날짜를 입력해 주세요.')).toBeDefined();
    expect(backend.count(ACTIONS)).toBe(0);

    fireEvent.change(on, { target: { value: '2026-12-10' } });
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(ACTIONS)).toMatchObject({ action: 'NOTICE_DONE', on: '2026-12-10' });
    });
    // 통보를 마치면 안내가 사라지고 초점은 처리 기록으로 간다
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 기록' }));
    });
    expect(screen.queryByRole('region', { name: '중단 통보를 마쳤는지 확인해 주세요' })).toBeNull();
    await resultIn('처리 기록', '기록했습니다.');
    // 다음 입력을 시작하면 앞의 결과를 지운다
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'NOTE');
    fireEvent.change(screen.getByRole('textbox', { name: /^메모/ }), { target: { value: '확인' } });
    await resultIn('처리 기록', '');
  });

  it('이메일이 없는 사람과 보내지 않은 사본을 알리고, 게시자에게 알린 기록이 없으면 날짜를 비워 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () =>
        json(200, pending({ events: [event(2, 'AUTHOR_NOT_REACHED', { result: '2' })] })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const shown = await guide();
    expect(shown.getByText(/권리주장자의 이메일이 없어 통보하지 못했습니다/)).toBeDefined();
    expect(shown.getByText(/연락처가 없는 게시자가 2명 있습니다/)).toBeDefined();
    fireEvent.click(shown.getByRole('button', { name: '중단 통보 마침 기록' }));
    expect((await screen.findByLabelText<HTMLInputElement>(/^게시자가 통보를 받은 날/)).value).toBe(
      '',
    );
  });

  it.each([
    {
      name: '요청서 사본을 보내지 않았으면 그렇다고 알린다',
      events: [event(1, 'AUTHOR_NOTIFIED', { channel: 'MAIL', result: '3' })],
      shown: /게시자 3명에게 통보 이메일을 보냈습니다. 요청서 사본은 아직 보내지 않았습니다/,
    },
    {
      name: '다른 방법으로 알린 기록이 있으면 연락처 없음 대신 그 기록을 보인다',
      events: [
        event(1, 'AUTHOR_NOT_REACHED', { result: '1' }),
        event(2, 'AUTHOR_NOTIFIED', { channel: '등기우편' }),
      ],
      shown: /게시자에게 이메일 대신 다른 방법으로 알린 것을 기록했습니다/,
    },
  ])('$name', async ({ events, shown }) => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, pending({ events })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const region = await guide();
    expect(region.getByText(shown)).toBeDefined();
    expect(region.queryByText(/연락처가 없는 게시자/)).toBeNull();
  });

  it('보기 권한만 있으면 버튼이 없고, 다른 단계에는 안내가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [DETAIL]: () => json(200, pending()),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    expect((await guide()).queryByRole('button', { name: '중단 통보 마침 기록' })).toBeNull();
    unmountAll();
    const later = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, request()),
    });
    mountApp(later.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    expect(screen.queryByRole('region', { name: '중단 통보를 마쳤는지 확인해 주세요' })).toBeNull();
  });
});

describe('저작권 게시중단: 게시자마다 나눈 요청', () => {
  const target = (id: number, location: string): LegalRequest['targets'][number] => ({
    id,
    targetType: 'board-post',
    targetId: id * 10,
    location,
    memberAuthor: true,
    reportId: id + 100,
    reportStatus: 'BLOCKED' as const,
    title: null,
    titleHidden: null,
  });
  const sibling = (
    id: number,
    overrides: Partial<LegalRequest['siblings'][number]> = {},
  ): LegalRequest['siblings'][number] => ({
    id,
    targets: [],
    status: 'OPEN',
    stage: 'NOTICE_PENDING',
    stageOn: null,
    ...overrides,
  });
  const twoTargets = [target(1, '/posts/a'), target(2, '/posts/b')];
  const SPLIT = 'POST /api/admin/legal-requests/5/split';
  const open = async (
    view: () => LegalRequest,
    extra: Parameters<typeof createBackend>[0] = {},
  ) => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, view()),
      ...extra,
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    return backend;
  };

  it('게시중단을 고르면 게시자마다 따로 등록한다고 알리고, 나뉘면 몇 건인지 알리며 첫 요청으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [BASES]: () => json(200, BASIS_VIEWS),
      [TYPES]: () => json(200, ['board-post']),
      [TARGET_SEARCH]: TARGET_FOUND,
      [CREATE]: () => json(201, registered(request(), request({ id: 6 }))),
      [DETAIL]: () => json(200, request({ siblings: [sibling(6)] })),
    });
    mountApp(backend.client, '/legal-requests/new', module);
    await heading('기관 요청 등록');
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'KCC_ORDER');
    expect(screen.queryByText(/게시자마다 요청을 따로 등록합니다/)).toBeNull();
    chooseOption(screen.getByRole('combobox', { name: /근거/ }), 'COPYRIGHT_TAKEDOWN');
    expect(screen.getByText(/게시자마다 요청을 따로 등록합니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('radio', { name: '복제·전송의 중단' }));
    chooseOption(screen.getByRole('combobox', { name: /글 종류/ }), 'board-post');
    await pickTarget();
    fillClaimant();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    await heading('권리주장자의 복제·전송 중단 요청');
    expect(
      (await notice()).getByText(/요청 2건으로 나누어 등록하고 글을 모두 숨김 처리했습니다/),
    ).toBeDefined();
    expect(backend.count(DETAIL)).toBeGreaterThan(0);
  });

  it('목록은 접수 번호와 대상 글을 보여 같은 접수의 요청을 가려 볼 수 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [LIST]: () =>
        json(200, {
          items: [
            request({ targets: twoTargets }),
            request({ id: 6, targets: [target(3, '/posts/c')] }),
          ],
          page: 1,
          size: 20,
          totalItems: 2,
          totalPages: 1,
        }),
      'GET /api/admin/legal-requests/retention': () =>
        json(200, { recordsYears: 3, documentsMonths: 6, basis: '근거' }),
    });
    mountApp(backend.client, '/legal-requests', module);
    const table = within(await screen.findByRole('table', { name: /기관 요청 목록/ }));
    expect(table.getByText('/posts/a 외 1건')).toBeDefined();
    expect(table.getByText('/posts/c')).toBeDefined();
    expect(table.getByRole('columnheader', { name: '접수 번호' })).toBeDefined();
    // 나뉜 요청은 접수 번호가 같아 요청 번호로 가려 본다
    expect(table.getByText('2 (요청 번호 5)')).toBeDefined();
    expect(table.getByText('2 (요청 번호 6)')).toBeDefined();
    // 상태 옆에 그 단계의 기한이 이름과 함께 보인다
    expect(table.getAllByText(/^\(재개 요청 기한 2027.+1.+8.*\)$/)).toHaveLength(2);
    expect(screen.getByText(/상태 옆의 날짜는 그 단계의 기한입니다/)).toBeDefined();
  });

  it('함께 접수된 요청을 단계와 함께 보이고 그 요청으로 가는 링크를 둔다. 없으면 구역도 없다', async () => {
    await open(() =>
      request({
        siblings: [
          sibling(6, {
            targets: [target(3, '/posts/c')],
            stage: 'RESUME_WINDOW',
            stageOn: '2027-01-10',
          }),
          sibling(7, { status: 'CLOSED', stage: null }),
        ],
      }),
    );
    const region = within(screen.getByRole('region', { name: '함께 접수된 요청' }));
    expect(region.getByRole('link', { name: '요청 6' }).getAttribute('href')).toContain(
      '/legal-requests/6',
    );
    expect(region.getByText(/\/posts\/c/)).toBeDefined();
    expect(region.getByText('재개 요청 기간')).toBeDefined();
    expect(region.getByText(/^\(재개 요청 기한 2027.+1.+10.*\)$/)).toBeDefined();
    expect(region.getByText('끝남')).toBeDefined();
    unmountAll();
    await open(() => request());
    expect(screen.queryByRole('region', { name: '함께 접수된 요청' })).toBeNull();
  });

  it('글이 둘 이상이면 재개를 요구한 글을 미리 고르지 않고 묻고, 고르지 않으면 보내지 않으며 오류로 초점이 간다', async () => {
    const backend = await open(
      () => request({ targets: twoTargets, actions: ['NOTE', 'RESUME_REQUESTED'] }),
      { [ACTIONS]: () => json(200, request({ version: 4 })) },
    );
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_REQUESTED');
    const group = within(screen.getByRole('group', { name: /재개를 요구한 글/ }));
    const boxes = group.getAllByRole<HTMLInputElement>('checkbox');
    expect(boxes.map((box) => box.checked)).toEqual([false, false]);
    fireEvent.change(screen.getByRole('textbox', { name: /^성명/ }), {
      target: { value: '홍길동' },
    });
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    expect(group.getByText('재개를 요구한 글을 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(boxes[0]);
    expect(backend.count(ACTIONS)).toBe(0);

    fireEvent.click(group.getByRole('checkbox', { name: /\/posts\/b/ }));
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(ACTIONS)).toMatchObject({
        action: 'RESUME_REQUESTED',
        targetIds: [2],
        party: { name: '홍길동' },
      });
    });
  });

  it('글이 하나면 재개를 요구한 글을 묻지 않고, 글 나누기도 보이지 않는다', async () => {
    await open(() => request({ actions: ['NOTE', 'RESUME_REQUESTED'] }));
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_REQUESTED');
    expect(screen.queryByRole('group', { name: /재개를 요구한 글/ })).toBeNull();
    expect(screen.queryByRole('region', { name: '글 나누기' })).toBeNull();
  });

  it('글 나누기는 하나도 고르지 않거나 모두 고르면 막고, 확인을 거쳐 보낸 뒤 초점이 처리 기록으로 간다', async () => {
    let current = request({ targets: twoTargets, splittable: true });
    const backend = await open(() => current, {
      [SPLIT]: () => {
        current = request({
          siblings: [sibling(6)],
          version: 4,
          events: [event(1, 'SPLIT', { result: '6' })],
        });
        return json(200, current);
      },
    });
    const region = openDialog('글 나누기');
    const submit = region.getByRole('button', { name: '글 나누기' });
    const [first, second] = region.getAllByRole('checkbox');
    fireEvent.click(submit);
    expect(region.getByText(/이동할 글을 하나 이상 선택하고/)).toBeDefined();
    expect(document.activeElement).toBe(first);
    fireEvent.click(first!);
    fireEvent.click(second!);
    fireEvent.click(submit);
    expect(screen.queryByRole('alertdialog')).toBeNull();

    fireEvent.click(first!);
    fireEvent.click(submit);
    expect(screen.queryByRole('dialog')).toBeNull();
    const dialog = within(await screen.findByRole('alertdialog', { name: '글 나누기' }));
    expect(
      dialog.getByText(/글 1건을 새 요청으로 이동하고 이 요청에는 1건을 남깁니다/),
    ).toBeDefined();
    expect(backend.count(SPLIT)).toBe(0);
    fireEvent.click(dialog.getByRole('button', { name: '글 나누기' }));
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 기록' }));
    });
    expect(backend.bodyOf(SPLIT)).toEqual({ targetIds: [2], version: 3 });
    expect(screen.getByRole('region', { name: '함께 접수된 요청' })).toBeDefined();
    // 결과는 초점이 간 처리 기록 제목 아래에 새 요청으로 가는 링크와 함께 보이고, 화면 맨 위에는 보이지 않는다
    const events = within(screen.getByRole('region', { name: '처리 기록' }));
    expect(events.getByText(/이동한 글은 새 요청 6에 있습니다/)).toBeDefined();
    const linked = events.getAllByRole('link').map((link) => link.getAttribute('href'));
    expect(events.getByRole('link', { name: '요청 6 보기' })).toBeDefined();
    expect(events.getByRole('link', { name: '요청 6' })).toBeDefined();
    expect(linked).toEqual([
      expect.stringMatching(/\/legal-requests\/6$/),
      expect.stringMatching(/\/legal-requests\/6$/),
    ]);
    expect(document.querySelector('[data-kasl-notice-area]')).toBeNull();
  });

  it('권리주장자에게 알린 일은 중단 통보를 기다리는 다른 요청이 있을 때만 함께 적을지 묻는다', async () => {
    const backend = await open(
      () =>
        request({
          stage: 'NOTICE_PENDING',
          actions: ['NOTE', 'CLAIMANT_NOTIFIED'],
          siblings: [sibling(6), sibling(7, { stage: 'RESUME_WINDOW' })],
        }),
      { [ACTIONS]: () => json(200, request({ version: 4 })) },
    );
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'CLAIMANT_NOTIFIED');
    const also = screen.getByRole<HTMLInputElement>('checkbox', {
      name: '함께 접수된 다른 요청 1건에도 기록',
    });
    expect(also.checked).toBe(false);
    fireEvent.click(also);
    fireEvent.change(screen.getByRole('textbox', { name: /알린 방법|방법/ }), {
      target: { value: '전화' },
    });
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(ACTIONS)).toMatchObject({ channel: '전화', alsoSiblings: true });
    });
    unmountAll();
    await open(() =>
      request({
        stage: 'NOTICE_PENDING',
        actions: ['NOTE', 'CLAIMANT_NOTIFIED'],
        siblings: [sibling(7, { stage: 'RESUME_WINDOW' })],
      }),
    );
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'CLAIMANT_NOTIFIED');
    expect(screen.queryByRole('checkbox', { name: /함께 접수된/ })).toBeNull();
  });

  it.each([
    { stage: 'NOTICE_PENDING', shown: /^\(권장 처리일 2027.+1.+8.*\)$/ },
    { stage: 'RESUME_WINDOW', shown: /^\(재개 요청 기한 2027.+1.+8.*\)$/ },
    { stage: 'RESUME_DECISION', shown: /^\(권장 처리일 2027.+1.+8.*\)$/ },
    { stage: 'RESUME_SCHEDULED', shown: /^\(재개예정일 2027.+1.+8.*\)$/ },
    { stage: 'WAITING_OBJECTION', shown: /^\(이의신청 기한 2027.+1.+8.*\)$/ },
    { stage: 'KEPT', shown: /^\(다시 확인할 날 2027.+1.+8.*\)$/ },
  ] as const)('$stage 단계의 날짜가 무슨 날인지 이름을 붙인다', async ({ stage, shown }) => {
    await open(() => request({ stage }));
    const summary = within(screen.getByRole('region', { name: '요청 내용' }));
    expect(summary.getByText(shown)).toBeDefined();
  });

  it.each([
    { stage: 'RESUME_SCHEDULED', tone: 'warning' },
    { stage: 'KEPT', tone: 'warning' },
    { stage: 'RESUME_DECISION', tone: 'danger' },
    { stage: 'NOTICE_PENDING', tone: 'danger' },
  ] as const)(
    '글이 가려져 있어도 기다리기만 하는 단계는 급한 색으로 보이지 않는다: $stage은 $tone',
    async ({ stage, tone }) => {
      await open(() => request({ stage }));
      const summary = within(screen.getByRole('region', { name: '요청 내용' }));
      const name = reportsAdminI18n.t('ko', `kasl.legalRequests.stage.${stage}`);
      // 색조의 바탕·글자·테두리 묶음은 상태 표시의 상자가 가진다
      expect(summary.getByText(name).closest(`.border-${tone}`)).not.toBeNull();
    },
  );

  it('재개예정일로 고를 수 있는 날은 기한이 아니라 처음과 끝 날로 보인다', async () => {
    await open(() =>
      request({
        deadlines: [
          { ...TAKEDOWN_DUE, kind: 'RESUME_DATE_RANGE' },
          { ...TAKEDOWN_DUE, kind: 'RESUME_DECISION' },
        ],
      }),
    );
    const deadlines = within(screen.getByRole('region', { name: '기한' }));
    const [range, decision] = deadlines.getAllByRole('listitem');
    expect(range?.textContent).toMatch(/2026.+12.+11.*부터 2026.+12.+14.*까지$/);
    expect(range?.textContent).not.toContain('권장 처리일');
    expect(decision?.textContent).toMatch(/권장 처리일 .+ · 법정 기한 .+/);
  });

  it('법이 정한 기간에 고를 날이 없으면 그 기간과, 끝이 없는 재개예정일의 첫날을 보인다', async () => {
    await open(() =>
      request({
        deadlines: [
          { ...TAKEDOWN_DUE, kind: 'RESUME_DATE_PASSED' },
          {
            ...TAKEDOWN_DUE,
            kind: 'RESUME_DATE_FROM',
            recommended: '2026-12-20',
            statutory: '2026-12-20',
          },
        ],
      }),
    );
    const deadlines = within(screen.getByRole('region', { name: '기한' }));
    const [passed, from] = deadlines.getAllByRole('listitem');
    expect(passed?.textContent).toMatch(
      /^법이 정한 재개예정일의 기간2026.+12.+11.*부터 2026.+12.+14.*까지$/,
    );
    expect(from?.textContent).toMatch(
      /^재개예정일로 선택할 수 있는 날2026.+12.+20.*부터\(끝나는 날의 제한 없음\)$/,
    );
  });

  it('인정하지 않았지만 재개 요청 기간이 남았으면 그 날짜와 삭제하지 않는 이유를 알린다', async () => {
    await open(() => request({ events: [event(1, 'RESUME_REJECTED', { channel: 'notify' })] }));
    expect(screen.getByText(/재개 요청 기간이 2027.+1.+8.*까지 남아 있습니다/)).toBeDefined();
    unmountAll();
    await open(() => request());
    expect(screen.queryByText(/까지 남아 있습니다/)).toBeNull();
  });
});

describe('기관 요청의 일부 글만 다시 공개하기', () => {
  const post = (id: number, title: string | null, hidden = false) => ({
    id,
    targetType: 'board-post',
    targetId: id * 10,
    location: null,
    memberAuthor: true,
    reportId: id + 100,
    reportStatus: 'BLOCKED' as const,
    title,
    titleHidden: hidden ? ('BLOCKED' as const) : null,
  });
  const agency = (overrides: Partial<LegalRequest> = {}) =>
    request({
      basis: 'KCSC_CORRECTION',
      measure: 'DELETE_OR_BLOCK',
      requester: '방송미디어통신심의위원회',
      stage: null,
      stageOn: null,
      deadlines: [],
      claimant: false,
      blocked: true,
      splittable: true,
      targets: [post(1, '봄 소식'), post(2, '여름 소식')],
      actions: ['NOTE', 'WITHDRAWN', 'OBJECTION_RESULT', 'RESULT_REPORTED'],
      objectionResults: ['ACCEPTED', 'DISMISSED'],
      ...overrides,
    });
  const open = async (view: LegalRequest) => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, view),
      [ACTIONS]: () => json(200, view),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await screen.findByRole('button', { name: '처리 기록 입력' });
    return backend;
  };
  const items = (dialog: Pick<typeof screen, 'getByRole'>, name: string | RegExp) =>
    within(dialog.getByRole('list', { name }))
      .getAllByRole('listitem')
      .map((item) => item.textContent);

  it('철회를 고르면 다시 공개되는 글과 다른 요청에서 계속 가려지는 글을 제목으로 알리고, [글 나누기]로 바로 간다', async () => {
    await open(
      agency({
        siblings: [
          {
            id: 6,
            targets: [post(3, '가을 소식')],
            status: 'OPEN',
            stage: null,
            stageOn: null,
          },
        ],
      }),
    );
    const dialog = openDialog('처리 기록 입력');
    chooseOption(dialog.getByRole('combobox', { name: /할 일/ }), 'WITHDRAWN');
    expect(items(dialog, '기록하면 다시 공개되는 글')).toEqual([
      expect.stringContaining('봄 소식'),
      expect.stringContaining('여름 소식'),
    ]);
    expect(items(dialog, /^계속 숨김 처리되는 글/)).toEqual([expect.stringContaining('가을 소식')]);
    fireEvent.click(dialog.getByRole('button', { name: '글 나누기' }));
    const split = within(await screen.findByRole('dialog', { name: '글 나누기' }));
    fireEvent.click(split.getByRole('checkbox', { name: /여름 소식/ }));
    fireEvent.click(split.getByRole('button', { name: '글 나누기' }));
    const confirm = within(await screen.findByRole('alertdialog', { name: '글 나누기' }));
    expect(items(confirm, '새 요청으로 이동하는 글')).toEqual([
      expect.stringContaining('여름 소식'),
    ]);
    expect(items(confirm, '이 요청에 남는 글')).toEqual([expect.stringContaining('봄 소식')]);
  });

  it('저작권 게시중단의 철회는 권리주장자가 사이트에 알린 때라고 안내하고, 알려 온 방법을 메모로, 문서는 끝나기 전에 남기게 한다', async () => {
    const backend = await open(
      request({
        blocked: true,
        targets: [post(1, '봄 소식')],
        actions: ['NOTE', 'WITHDRAWN', 'RESUME_REQUESTED'],
      }),
    );
    const dialog = openDialog('처리 기록 입력');
    chooseOption(dialog.getByRole('combobox', { name: /할 일/ }), 'WITHDRAWN');
    expect(
      dialog.getByText(/권리주장자나 그 대리인이 .*철회한다고 사이트에 알려 왔을 때/),
    ).toBeDefined();
    expect(dialog.queryByText(/요청한 곳이 요청을 철회하면/)).toBeNull();
    expect(items(dialog, '기록하면 다시 공개되는 글')).toEqual([
      expect.stringContaining('봄 소식'),
    ]);
    const note = dialog.getByRole('textbox', { name: /^메모/ });
    const help = (note.getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent ?? '')
      .join(' ');
    expect(help).toContain('누가 언제 어떤 방법으로 알려 왔는지');
    expect(help).toContain('기록하기 전에 [서류 추가]');
    fireEvent.change(note, { target: { value: '이메일로 철회함' } });
    fireEvent.click(dialog.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(ACTIONS)).toMatchObject({
        action: 'WITHDRAWN',
        note: '이메일로 철회함',
      });
    });
  });

  it('기관 요청을 나눈 결과는 어느 요청에 철회를 기록해야 하는지까지 처리 기록 아래에 알린다', async () => {
    let current = agency();
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, current),
      'POST /api/admin/legal-requests/5/split': () => {
        current = agency({
          version: 4,
          splittable: false,
          targets: [post(1, '봄 소식')],
          events: [event(1, 'SPLIT', { result: '4' }), event(9, 'SPLIT', { result: '6' })],
        });
        return json(200, current);
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await screen.findByRole('button', { name: '처리 기록 입력' });
    const split = openDialog('글 나누기');
    fireEvent.click(split.getByRole('checkbox', { name: /여름 소식/ }));
    fireEvent.click(split.getByRole('button', { name: '글 나누기' }));
    const confirm = within(await screen.findByRole('alertdialog', { name: '글 나누기' }));
    fireEvent.click(confirm.getByRole('button', { name: '글 나누기' }));
    // 앞서 나눈 요청(4)이 아니라 방금 만든 요청(6)을 가리킨다
    const link = await screen.findByRole('link', { name: '요청 6 보기' });
    expect(link.getAttribute('href')).toMatch(/\/legal-requests\/6$/);
    expect(screen.getByText(/요청 6에 철회나 결과를 기록해 주세요/)).toBeDefined();
  });

  it('결과를 통보할 의무가 없는 근거에는 함께 접수된 요청에서 결과 통보를 말하지 않는다', async () => {
    const siblings: LegalRequest['siblings'] = [
      { id: 6, targets: [], status: 'OPEN', stage: null, stageOn: null },
    ];
    const deadline = (kind: LegalRequest['deadlines'][number]['kind']) => ({
      kind,
      recommended: '2026-12-01',
      statutory: '2026-12-01',
      done: true,
      immediate: false,
    });
    await open(agency({ siblings, basis: 'ELECTION', deadlines: [deadline('SITE_OBJECTION')] }));
    const region = () => screen.getByRole('region', { name: '함께 접수된 요청' });
    expect(region().textContent).toContain('요청마다 따로 기록');
    expect(region().textContent).not.toContain('조치 결과');
    unmountAll();

    await open(agency({ siblings, deadlines: [deadline('RESULT_REPORT')] }));
    expect(region().textContent).toContain('조치 결과는 문서마다 한 번 통보');
  });

  it('이의신청 결과는 고른 결과에 따라 다시 공개되거나 계속 가려지는 글을 알린다', async () => {
    await open(agency());
    const dialog = openDialog('처리 기록 입력');
    chooseOption(dialog.getByRole('combobox', { name: /할 일/ }), 'OBJECTION_RESULT');
    expect(dialog.queryByRole('list', { name: /글$/ })).toBeNull();
    fireEvent.click(dialog.getByRole('radio', { name: /인용/ }));
    expect(items(dialog, '기록하면 다시 공개되는 글')).toHaveLength(2);
    fireEvent.click(dialog.getByRole('radio', { name: /기각/ }));
    expect(items(dialog, '계속 숨김 처리되는 글')).toHaveLength(2);
  });

  it('제목을 숨긴 글은 종류와 번호로 적고 숨긴 까닭을 한 번만 알린다', async () => {
    await open(agency({ targets: [post(1, null, true), post(2, null, true)] }));
    const region = within(screen.getByRole('region', { name: '대상 글' }));
    expect(region.getAllByText(/^제목 숨김/)).toHaveLength(1);
  });

  it('결과 통보는 다른 요청에도 함께 기록된다고 알리고, 정보 제공서는 함께 제출했는지 고르게 한다', async () => {
    const siblings: LegalRequest['siblings'] = [
      { id: 6, targets: [], status: 'OPEN', stage: null, stageOn: null },
    ];
    await open(agency({ siblings }));
    let dialog = openDialog('처리 기록 입력');
    chooseOption(dialog.getByRole('combobox', { name: /할 일/ }), 'RESULT_REPORTED');
    expect(dialog.getByText(/다른 요청에도 같은 날이 기록됩니다/)).toBeDefined();
    expect(dialog.queryByRole('checkbox')).toBeNull();
    unmountAll();

    const backend = await open(
      agency({ siblings, basis: 'COPYRIGHT_INFO_ORDER', measure: 'PROVIDE_INFO', blocked: false }),
    );
    dialog = openDialog('처리 기록 입력');
    chooseOption(dialog.getByRole('combobox', { name: /할 일/ }), 'RESULT_REPORTED');
    fireEvent.click(dialog.getByRole('checkbox', { name: /같은 정보 제공서/ }));
    fireEvent.click(dialog.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(ACTIONS)).toMatchObject({
        action: 'RESULT_REPORTED',
        alsoSiblings: true,
      });
    });
  });
});

describe('처리 기록의 방법·결과', () => {
  const t: Parameters<typeof legalEventDetails>[1] = (key, ...args) =>
    reportsAdminI18n.t('ko', key, ...args);
  // 서버가 적는 값과 관리자가 적는 글을 종류마다 하나씩: 새 종류가 생기면 여기에서 타입 오류가 난다
  const CASES: Record<
    LegalEvent['kind'],
    { channel?: string; result?: string; shown: RegExp[] }[]
  > = {
    AUTHOR_NOTIFIED: [
      { channel: 'MAIL', result: '2', shown: [/^이메일$/, /^2명에게 보냄$/] },
      { channel: '등기우편', shown: [/^등기우편$/] },
    ],
    AUTHOR_NOT_REACHED: [{ result: '1', shown: [/^연락처 없음 1명$/] }],
    AUTHOR_REOPEN_NOTIFIED: [
      { channel: 'MAIL', result: '2', shown: [/^이메일$/, /^2명에게 보냄$/] },
    ],
    AUTHOR_REOPEN_NOT_REACHED: [{ result: '1', shown: [/^연락처 없음 1명$/] }],
    WARNING_DELIVERED: [{ channel: 'MAIL', result: '1', shown: [/^이메일$/, /^1명에게 보냄$/] }],
    SITE_OBJECTION: [{ shown: [] }],
    AUTHOR_OBJECTION: [{ channel: '전화', shown: [/^전화$/] }],
    OBJECTION_RESULT: [
      { result: 'WITHDRAWN', shown: [/./] },
      { result: 'DISMISSED', shown: [/^기각$/] },
      { result: 'REJECTED', shown: [/./] },
      { result: 'ACCEPTED', shown: [/./] },
    ],
    WITHDRAWN: [{ shown: [] }],
    RELEASE_ORDER: [{ shown: [] }],
    CONFIRMED: [{ shown: [] }],
    REMOVED: [{ shown: [] }],
    RESTORED: [{ shown: [] }],
    RESULT_REPORTED: [{ shown: [] }],
    BOARD_NOTICE_POSTED: [{ shown: [] }],
    CLAIMANT_NOTIFIED: [
      { channel: 'MAIL', result: 'stopped', shown: [/^이메일$/, /^중단 사실 통보$/] },
      { channel: 'MAIL', result: 'resume', shown: [/^이메일$/, /^재개 예정 통보$/] },
    ],
    COPY_SENT: [
      { channel: 'MAIL', result: 'request', shown: [/^이메일$/, /^중단 요청서 사본$/] },
      { channel: 'MAIL', result: 'resume', shown: [/^이메일$/, /^재개 요청서 사본$/] },
    ],
    NOTICE_DONE: [{ shown: [] }],
    RESUME_REQUESTED: [{ shown: [] }],
    RESUME_ACCEPTED: [{ result: '2026-12-20', shown: [/^재개 예정일 2026.+12.+20/] }],
    RESUME_REJECTED: [
      { channel: 'notify', shown: [/^재개 요청자에게 알리기로 함$/] },
      { channel: 'no-notify', shown: [/^재개 요청자에게 알리지 않기로 함$/] },
    ],
    SUIT_FILED: [
      {
        channel: '서울중앙지방법원',
        result: '2026가합1',
        shown: [/^법원 서울중앙지방법원$/, /^사건 번호 2026가합1$/],
      },
    ],
    RESUMED: [{ shown: [] }],
    WINDOW_ENDED: [{ shown: [] }],
    KEPT: [{ result: '2027-01-02', shown: [/^다시 확인할 날 2027.+1.+2/] }],
    AUTO_REMOVED: [{ shown: [] }],
    WAIT_RESTARTED: [{ shown: [] }],
    SUSPENSION_SCHEDULED: [
      {
        channel: 'MAIL',
        result: '2026-12-18~2027-01-17',
        shown: [/^이메일$/, /^2026.+12.+18.*부터 2027.+1.+17.* 0시까지 정지$/],
      },
    ],
    NOT_SUSPENDED: [{ shown: [] }],
    CLOSED: [{ shown: [] }],
    NOTE: [{ shown: [] }],
    RETENTION_HELD: [{ result: '2027-06-01', shown: [/^다시 확인할 날 2027.+6.+1/] }],
    RETENTION_RELEASED: [{ shown: [] }],
    SUSPENSION_ELSEWHERE: [{ result: '6', shown: [/^요청 6$/] }],
    SPLIT: [{ result: '6', shown: [/^요청 6$/] }],
  };

  it.each(
    Object.entries(CASES).flatMap(([kind, cases]) =>
      cases.map((each) => ({ kind: kind as LegalEvent['kind'], ...each })),
    ),
  )('$kind $channel $result: 코드 값이 아니라 글로 푼다', ({ kind, channel, result, shown }) => {
    const details = legalEventDetails(
      event(1, kind, { channel: channel ?? null, result: result ?? null }),
      t,
      'ko',
    );
    expect(details).toHaveLength(shown.length);
    shown.forEach((pattern, index) => {
      expect(details[index]).toMatch(pattern);
    });
    expect(details.join(' ')).not.toMatch(
      /MAIL|stopped|resume|request|notify|[A-Z]{4,}|\d{4}-\d{2}-\d{2}/,
    );
  });

  it('상세의 처리 기록에 푼 글이 이어져 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [DETAIL]: () =>
        json(
          200,
          request({
            events: [event(1, 'CLAIMANT_NOTIFIED', { channel: 'MAIL', result: 'stopped' })],
          }),
        ),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const events = within(await screen.findByRole('region', { name: '처리 기록' }));
    expect(events.getByRole('listitem').textContent).toMatch(
      /^권리주장자에게 알림 .+ · 이메일 · 중단 사실 통보 \(김관리\)$/,
    );
  });
});

describe('대상 글 삭제의 확인', () => {
  it('취소하면 보내지 않고 입력이 남으며, 확인하면 지우고 초점이 처리 기록으로 간다. 삭제하는 동안 두 번 보내지 않는다', async () => {
    let current = request({ stage: 'KEPT', actions: ['NOTE', 'REMOVE'] });
    let finish: () => void = () => undefined;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, current),
      [ACTIONS]: () =>
        new Promise<Response>((resolve) => {
          finish = () => {
            current = request({ status: 'CLOSED', stage: null, actions: [], version: 4 });
            resolve(json(200, current));
          };
        }),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'REMOVE');
    const memo = () => screen.getByRole<HTMLInputElement>('textbox', { name: /메모/ });
    fireEvent.change(memo(), { target: { value: '권리침해가 맞음' } });
    const submit = () => screen.getByRole('button', { name: '기록' });
    fireEvent.click(submit());
    const asked = await screen.findByRole('alertdialog', { name: '게시물 삭제' });
    expect(within(asked).getByText(/삭제한 게시물은 되돌릴 수 없습니다/)).toBeDefined();
    fireEvent.click(within(asked).getByRole('button', { name: '취소' }));
    expect(backend.count(ACTIONS)).toBe(0);
    // 확인을 취소하면 입력한 그대로 폼으로 돌아온다
    expect(memo().value).toBe('권리침해가 맞음');
    expect(document.activeElement).toBe(submit());

    fireEvent.click(submit());
    const dialog = await screen.findByRole('alertdialog', { name: '게시물 삭제' });
    const confirm = within(dialog).getByRole('button', { name: '게시물 삭제' });
    fireEvent.click(confirm);
    await waitFor(() => {
      expect(backend.count(ACTIONS)).toBe(1);
    });
    fireEvent.click(confirm);
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(screen.getByRole('alertdialog', { name: '게시물 삭제' })).toBe(dialog);
    finish();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 기록' }));
    });
    expect(backend.count(ACTIONS)).toBe(1);
    expect(backend.bodyOf(ACTIONS)).toMatchObject({
      action: 'REMOVE',
      note: '권리침해가 맞음',
      version: 3,
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('쓰는 동안 다른 관리자가 먼저 처리했으면(409) 글을 남긴 채 대화상자 안에 알리고, [최신 내용 다시 불러오기]를 누르면 새 폼으로 바꾼다', async () => {
    let version = 3;
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, request({ version })),
      [ACTIONS]: () => {
        if (version === 3) {
          version = 4;
          return problem(409, 'conflict');
        }
        return json(200, request({ version: 5 }));
      },
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    const dialog = openDialog('처리 기록 입력');
    expect(asksBeforeUnload()).toBe(false);
    chooseOption(dialog.getByRole('combobox', { name: /할 일/ }), 'NOTE');
    const memo = () => screen.getByRole<HTMLInputElement>('textbox', { name: /메모/ });
    fireEvent.change(memo(), { target: { value: '통화함' } });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(dialog.getByRole('button', { name: '기록' }));
    const reload = await dialog.findByRole('button', { name: '최신 내용 다시 불러오기' });
    expect(memo().value).toBe('통화함');
    expect(await dialog.findByText(/detail of conflict/)).toBeDefined();

    fireEvent.click(reload);
    await waitFor(() => {
      expect(screen.queryByRole('textbox', { name: /메모/ })).toBeNull();
    });
    expect(document.activeElement).toBe(screen.getByRole('combobox', { name: /할 일/ }));
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'NOTE');
    fireEvent.change(memo(), { target: { value: '다시 통화함' } });
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(ACTIONS)).toMatchObject({ note: '다시 통화함', version: 4 });
    });
    expect(asksBeforeUnload()).toBe(false);
  });

  it('다른 일(메모)은 확인을 거치지 않고 바로 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, request()),
      [ACTIONS]: () => json(200, request({ version: 4 })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'NOTE');
    fireEvent.change(screen.getByRole('textbox', { name: /메모/ }), {
      target: { value: '통화함' },
    });
    fireEvent.click(screen.getByRole('button', { name: '기록' }));
    await waitFor(() => {
      expect(backend.count(ACTIONS)).toBe(1);
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});

describe('연락처를 보인 뒤의 초점', () => {
  it('누른 버튼이 사라지므로 구역 제목으로 초점을 옮긴다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [DETAIL]: () => json(200, request()),
      'GET /api/admin/legal-requests/5/contacts': () => json(200, []),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    const section = screen.getByRole('region', { name: /연락처/ });
    fireEvent.click(within(section).getByRole('button'));
    await waitFor(() => {
      expect(document.activeElement).toBe(within(section).getByRole('heading'));
    });
  });
});

describe('후보자의 요청', () => {
  const candidate = (overrides: Partial<LegalRequest> = {}) =>
    request({
      basis: 'CANDIDATE',
      measure: 'DELETE',
      requester: '-',
      work: null,
      stage: null,
      stageOn: null,
      claimant: false,
      candidate: true,
      ...overrides,
    });

  it('요청한 곳은 "후보자"로만 보이고, 이름은 재인증하고 감사 로그에 남는 [이름 보기]로 본다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [DETAIL]: () => json(200, candidate()),
      'GET /api/admin/legal-requests/5/contacts': () =>
        json(200, [
          {
            kind: 'CANDIDATE',
            name: '시장 후보자 홍길동',
            phone: null,
            email: null,
            address: null,
          },
        ]),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    const section = await screen.findByRole('region', { name: '요청한 후보자의 이름' });
    expect(screen.getAllByText('후보자').length).toBeGreaterThan(0);
    expect(screen.queryByText(/홍길동/)).toBeNull();
    fireEvent.click(within(section).getByRole('button', { name: '이름 보기(재인증)' }));
    expect(await within(section).findByText('시장 후보자 홍길동')).toBeDefined();
  });

  it('이름을 파기한 뒤에는 이름 구역이 없고 요청한 곳은 그대로 "후보자"다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [DETAIL]: () => json(200, candidate({ status: 'CLOSED', candidate: false })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    expect(await screen.findByText('후보자')).toBeDefined();
    expect(screen.queryByRole('region', { name: '요청한 후보자의 이름' })).toBeNull();
  });
});

describe('이의신청 결과', () => {
  const ACT = 'POST /api/admin/legal-requests/5/actions';

  it.each([
    { basis: 'ELECTION', results: ['WITHDRAWN', 'DISMISSED', 'REJECTED'] },
    { basis: 'KCSC_CORRECTION', results: ['ACCEPTED', 'DISMISSED'] },
  ] as const)(
    '$basis: 서버가 받는 결과만 보이고 고른 결과를 보낸다',
    async ({ basis, results }) => {
      const objected = request({
        basis,
        stage: 'OBJECTED',
        actions: ['NOTE', 'OBJECTION_RESULT'],
        objectionResults: [...results],
      });
      const backend = createBackend({
        [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
        [DETAIL]: () => json(200, objected),
        [ACT]: () => json(200, { ...objected, version: 4 }),
      });
      mountApp(backend.client, '/legal-requests/5', module);
      await screen.findByRole('heading', { name: '처리 기록' });
      openDialog('처리 기록 입력');
      chooseOption(await screen.findByRole('combobox', { name: /할 일/ }), 'OBJECTION_RESULT');

      const radios = within(
        screen.getByRole('radiogroup', { name: /이의신청의 결과/ }),
      ).getAllByRole<HTMLInputElement>('radio');
      expect(radios.map((radio) => radio.value)).toEqual(results);

      fireEvent.click(screen.getByRole('radio', { name: '기각' }));
      fireEvent.click(screen.getByRole('button', { name: '기록' }));
      await waitFor(() => {
        expect(backend.bodyOf(ACT)).toMatchObject({
          action: 'OBJECTION_RESULT',
          objectionResult: 'DISMISSED',
        });
      });
    },
  );
});

describe('재개 판단', () => {
  it('재개 요청자의 성명·전화가 권리주장자에게 간다고 근거와 함께 미리 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () =>
        json(200, request({ stage: 'RESUME_DECISION', actions: ['NOTE', 'RESUME_DECISION'] })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_DECISION');
    expect(screen.getByText(/재개 요청자의 성명\(상호\)·전화번호가 권리주장자에게/)).toBeDefined();
    expect(screen.getByText('「저작권법 시행령」 제43조 ①')).toBeDefined();
  });

  const deciding = (overrides: Partial<LegalRequest> = {}) =>
    request({ stage: 'RESUME_DECISION', actions: ['NOTE', 'RESUME_DECISION'], ...overrides });
  const openDetail = async (view: LegalRequest) => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () => json(200, view),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    return backend;
  };
  const RESUME_FILE = file({
    id: 2,
    kind: 'RESUME_REQUEST',
    name: 'resume.pdf',
    createdAt: '2026-12-09T05:00:00Z',
  });
  const MISSING = /^재개 요청서가 업로드되지 않았습니다/;

  it.each([
    { name: '재개 요청서가 없으면 경고한다', overrides: {}, warned: true },
    {
      name: '재개 요청서가 있으면 경고하지 않는다',
      overrides: { files: [file(), RESUME_FILE] },
      warned: false,
    },
    {
      name: '인정하지 않은 앞의 요청에 받은 재개 요청서만 있으면 경고한다',
      overrides: {
        files: [file(), RESUME_FILE],
        events: [event(3, 'RESUME_REJECTED', { createdAt: '2026-12-09T06:00:00Z' })],
      },
      warned: true,
    },
  ])('인정하려고 할 때 $name', async ({ overrides, warned }) => {
    await openDetail(deciding(overrides));
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_DECISION');
    // 인정하지 않으면 통보서를 보내지 않으므로 알리지 않는다
    expect(screen.queryByText(MISSING)).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: '인정하지 않음' }));
    expect(screen.queryByText(MISSING)).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: '인정함(재개 예정)' }));
    expect(screen.queryAllByText(MISSING)).toHaveLength(warned ? 1 : 0);
    if (warned) expect(screen.getByText('「저작권법 시행규칙」 제16조')).toBeDefined();
  });

  it.each([
    { name: '보낸 사본이 없으면 알린다', events: [], shown: true },
    {
      name: '서버가 재개 요청서 사본을 함께 보냈으면 알리지 않는다',
      events: [event(3, 'COPY_SENT', { channel: 'MAIL', result: 'resume' })],
      shown: false,
    },
    {
      name: '중단 요청서 사본만 보냈으면 알린다',
      events: [event(3, 'COPY_SENT', { channel: 'MAIL', result: 'request' })],
      shown: true,
    },
    {
      name: '인정한 뒤 다른 방법으로 보냈다고 적었으면 알리지 않는다',
      events: [event(9, 'COPY_SENT', { channel: '등기우편' })],
      shown: false,
    },
  ])('재개를 인정한 뒤 $name', async ({ events, shown }) => {
    await openDetail(
      request({
        stage: 'RESUME_SCHEDULED',
        events: [
          event(2, 'RESUME_REQUESTED'),
          event(4, 'RESUME_ACCEPTED', { result: '2026-12-20' }),
          ...events,
        ].sort((a, b) => a.id - b.id),
      }),
    );
    expect(
      screen.queryAllByText(/권리주장자에게 재개 요청서 사본을 아직 보내지 않았습니다/),
    ).toHaveLength(shown ? 1 : 0);
  });

  describe('재개예정일', () => {
    const due = (kind: LegalRequest['deadlines'][number]['kind'], from: string, to: string) => ({
      kind,
      recommended: from,
      statutory: to,
      done: false,
      immediate: false,
    });
    // 법이 정한 기간이 오래전에 지난 요청. 가장 이른 날은 서버가 준 값을 그대로 쓴다
    const LATE = [
      due('RESUME_DATE_PASSED', '2026-01-08', '2026-01-15'),
      due('RESUME_DATE_FROM', '2026-02-02', '2026-02-02'),
    ];
    const PASSED = '법이 정한 재개예정일의 기간이 이미 지났습니다';
    const LATER = /^선택한 날이 가장 이른 날보다/;
    const accepting = async (view: LegalRequest) => {
      const backend = createBackend({
        [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
        [DETAIL]: () => json(200, view),
        [ACTIONS]: () => json(200, view),
      });
      mountApp(backend.client, '/legal-requests/5', module);
      await heading('권리주장자의 복제·전송 중단 요청');
      openDialog('처리 기록 입력');
      chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_DECISION');
      expect(screen.queryByText(PASSED)).toBeNull();
      fireEvent.click(screen.getByRole('radio', { name: '인정함(재개 예정)' }));
      return backend;
    };
    const dateField = () =>
      screen.getByLabelText<HTMLInputElement>(/^재개예정일/, { selector: 'input' });

    it('법이 정한 기간이 지났으면 가장 이른 날을 채우고 저장하기 전에 경고하며, 화면 낭독기로도 읽힌다', async () => {
      await accepting(deciding({ deadlines: LATE }));
      expect(dateField().value).toBe('2026-02-02');
      const box = screen.getByText(PASSED).closest('[data-kasl-alert]');
      expect(box?.textContent).toMatch(/^주의: /);
      expect(box?.textContent).toMatch(/2026.+1.+8.*부터 2026.+1.+15.*까지입니다/);
      expect(box?.textContent).toContain('가능한 한 이른 날을 선택해 주세요');
      expect(box?.textContent).toContain('방문자에게 자동으로 다시 공개합니다');
      await waitFor(() => {
        expect(document.querySelector('[data-kasl-live] [role="status"]')?.textContent).toContain(
          PASSED,
        );
      });
      expect(screen.queryByText(LATER)).toBeNull();
    });

    it('기간의 끝 날이 오늘이면 지났다고 하지 않고 오늘 끝난다고 적는다', async () => {
      const today = isoDate(Date.now());
      await accepting(
        deciding({
          deadlines: [
            due('RESUME_DATE_PASSED', '2026-01-08', today),
            due('RESUME_DATE_FROM', '2099-01-01', '2099-01-01'),
          ],
        }),
      );
      expect(screen.getByText('법이 정한 재개예정일의 기간이 오늘 끝납니다')).toBeDefined();
      expect(screen.queryByText(PASSED)).toBeNull();
    });

    it('더 늦은 날을 고르면 며칠 늦는지 경고하고 날짜 칸의 설명으로 잇되, 저장은 막지 않는다', async () => {
      const backend = await accepting(deciding({ deadlines: LATE }));
      fireEvent.change(dateField(), { target: { value: '2027-02-02' } });
      const later = screen.getByText('선택한 날이 가장 이른 날보다 365일 늦습니다');
      const box = later.closest('[id]');
      expect(box?.textContent).toMatch(/2027.+2.+2.*에 다시 공개될 때까지/);
      expect(dateField().getAttribute('aria-describedby')?.split(' ')).toContain(box?.id);

      fireEvent.click(screen.getByRole('button', { name: '기록' }));
      await waitFor(() => {
        expect(backend.count(ACTIONS)).toBe(1);
      });
      expect(backend.bodyOf(ACTIONS)).toMatchObject({ accept: true, resumeOn: '2027-02-02' });
    });

    it('기간 안에 고를 날이 남았으면 날짜를 채우지 않고 경고하지 않는다', async () => {
      await accepting(
        deciding({ deadlines: [due('RESUME_DATE_RANGE', '2026-01-08', '2026-01-15')] }),
      );
      expect(dateField().value).toBe('');
      expect(screen.queryByText(PASSED)).toBeNull();
      fireEvent.change(dateField(), { target: { value: '2026-01-14' } });
      expect(screen.queryByText(LATER)).toBeNull();
    });
  });

  it('서류 추가 대화상자는 고른 종류의 서류가 어디에 붙는지 알리고, 사본 보내기의 설명을 되풀이하지 않는다', async () => {
    await openDetail(deciding());
    const files = openDialog('서류 추가');
    const picker = within(files.getByRole('group', { name: '파일 선택' }));
    expect(
      picker.getByText(/게시자에게 보내는 중단 통보 이메일에 사본으로 붙습니다/),
    ).toBeDefined();
    expect(picker.queryByText(/요청서 사본 보냄/)).toBeNull();
    chooseOption(files.getByRole('combobox', { name: /서류 종류/ }), 'RESUME_REQUEST');
    expect(picker.getByText(/재개를 인정할 때 권리주장자에게/)).toBeDefined();
    expect(picker.queryByText(/요청서 사본 보냄/)).toBeNull();
  });

  it('빈 필수 칸을 한 번에 모두 표시하고 처음 틀린 칸으로 초점이 간다', async () => {
    const backend = await openDetail(
      deciding({ actions: ['NOTE', 'RESUME_DECISION', 'SUIT_FILED', 'KEEP'] }),
    );
    openDialog('처리 기록 입력');
    const errors = (...expected: string[]) => {
      fireEvent.click(screen.getByRole('button', { name: '기록' }));
      for (const text of expected) expect(screen.getByText(text)).toBeDefined();
    };
    const choose = (action: string) => {
      chooseOption(screen.getByRole('combobox', { name: /할 일/ }), action);
    };
    choose('SUIT_FILED');
    errors('법원을 입력해 주세요.', '사건 번호를 입력해 주세요.');
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /^법원/ }));
    choose('KEEP');
    errors(
      '유지하는 이유(진행 중인 분쟁·소송)를 입력해 주세요.',
      '다시 확인할 날을 입력해 주세요.',
    );
    choose('RESUME_DECISION');
    fireEvent.click(screen.getByRole('radio', { name: '인정하지 않음' }));
    errors('알릴지 알리지 않을지 선택해 주세요.', '인정하지 않는 이유를 입력해 주세요.');
    expect(backend.count(ACTIONS)).toBe(0);
  });

  it('인정하지 않으면 처리 기록에 남는 "이유"만 받고, 저장되지 않는 메모 입력란은 보이지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [DETAIL]: () =>
        json(200, request({ stage: 'RESUME_DECISION', actions: ['NOTE', 'RESUME_DECISION'] })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'RESUME_DECISION');

    fireEvent.click(screen.getByRole('radio', { name: '인정하지 않음' }));
    const reason = screen.getByRole('textbox', { name: /인정하지 않는 이유/ });
    expect(document.getElementById(`${reason.id}-help`)?.textContent).toContain(
      '재개 요청자에게 이메일로 그대로 보냅니다',
    );
    expect(screen.queryByRole('textbox', { name: /메모/ })).toBeNull();

    // 인정하면 메모가 저장되므로 그대로 받는다
    fireEvent.click(screen.getByRole('radio', { name: '인정함(재개 예정)' }));
    expect(screen.getByRole('textbox', { name: /메모/ })).toBeDefined();
  });
});

describe('처리 기록의 날짜', () => {
  it('메모처럼 게시자가 받은 날을 묻지 않는 일은 오늘이 채워져 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [PUBLIC_AGENT]: publicAgent(true),
      [DETAIL]: () => json(200, request({ actions: ['NOTE'] })),
    });
    mountApp(backend.client, '/legal-requests/5', module);
    await heading('권리주장자의 복제·전송 중단 요청');
    openDialog('처리 기록 입력');
    chooseOption(screen.getByRole('combobox', { name: /할 일/ }), 'NOTE');
    expect(screen.getByLabelText<HTMLInputElement>(/^있었던 날/).value).toBe(
      new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date()),
    );
  });
});

describe('처리 기록 다운로드', () => {
  it('내려받기 권한이 있으면 기간과 사유를 받아 CSV를 내려받는다', async () => {
    const createObjectURL = vi.fn(() => 'blob:sample');
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() }));
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'EXPORT'])),
      [LIST]: () => json(200, { items: [], page: 1, size: 20, totalItems: 0, totalPages: 0 }),
      [EXPORT]: refusedFirst(
        () =>
          new Response('\uFEFF근거\n', {
            status: 200,
            headers: {
              'Content-Type': 'text/csv;charset=UTF-8',
              'Content-Disposition': 'attachment; filename="legal-requests.csv"',
            },
          }),
      ),
    });
    mountApp(backend.client, '/legal-requests', module);
    await heading('기관 요청');

    fireEvent.click(screen.getByRole('button', { name: '처리 기록 다운로드' }));
    const dialog = within(await screen.findByRole('dialog', { name: '처리 기록 다운로드' }));
    expect(dialog.getByText(/연락처는 담지 않습니다/)).toBeDefined();
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: 'court order' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '처리 기록 다운로드' }));
    await retryInDialog('처리 기록 다운로드');

    expect(await (await notice()).findByText(/legal-requests\.csv/)).toBeDefined();
    expect(backend.count(EXPORT)).toBe(2);
    expect(createObjectURL).toHaveBeenCalledTimes(1);
  });

  it('기간의 두 칸이 모두 비었으면 함께 표시한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'EXPORT'])),
      [LIST]: () => json(200, { items: [], page: 1, size: 20, totalItems: 0, totalPages: 0 }),
    });
    mountApp(backend.client, '/legal-requests', module);
    await heading('기관 요청');
    fireEvent.click(screen.getByRole('button', { name: '처리 기록 다운로드' }));
    const dialog = within(await screen.findByRole('dialog', { name: '처리 기록 다운로드' }));
    for (const field of dialog.getAllByLabelText(/날짜/)) {
      fireEvent.change(field, { target: { value: '' } });
    }
    fireEvent.click(dialog.getByRole('button', { name: '처리 기록 다운로드' }));
    expect(dialog.getAllByText(/시작 날짜와 끝 날짜를 입력해 주세요/)).toHaveLength(2);
    // 사유도 같은 화면에서 함께 묻고, 처음 틀린 칸으로 간다
    expect(dialog.getByText(/^사유를/)).toBeDefined();
    expect(document.activeElement).toBe(dialog.getAllByLabelText(/날짜/)[0]);
  });

  it('내려받기 권한이 없으면 내려받기를 보이지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      [LIST]: () => json(200, { items: [], page: 1, size: 20, totalItems: 0, totalPages: 0 }),
    });
    mountApp(backend.client, '/legal-requests', module);
    await heading('기관 요청');
    expect(screen.queryByRole('button', { name: '처리 기록 다운로드' })).toBeNull();
  });
});

describe('저작권 수령인 (사이트 설정 "저작권" 탭)', () => {
  const AGENT = 'GET /api/admin/copyright-agent';
  const SAVE_AGENT = 'PUT /api/admin/copyright-agent';
  const SETTINGS = 'GET /api/admin/settings';
  const setting = (key: string, label: string, extra: Partial<SettingItem> = {}): SettingItem => ({
    key,
    label,
    help: null,
    moreHelp: null,
    basis: null,
    group: { id: 'copyright', title: '저작권', order: 350 },
    format: 'string',
    options: [],
    optionLabels: {},
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: false,
    readOnly: true,
    required: false,
    defaultValue: '',
    min: null,
    max: null,
    unit: null,
    screen: null,
    form: null,
    values: [
      { locale: null, value: '', stored: false, version: 0, updatedAt: null, summary: null },
    ],
    ...extra,
  });
  const ITEMS = [
    setting('kasl.copyright.agent.name', '저작권 수령인 성명'),
    setting('kasl.copyright.agent.department', '저작권 수령인 소속 부서'),
    setting('kasl.copyright.agent.no-department', '부서 없음(대표가 직접 받음)', {
      format: 'boolean',
      defaultValue: false,
    }),
    setting('kasl.copyright.agent.phone', '저작권 수령인 전화번호'),
    setting('kasl.copyright.agent.fax-status', '저작권 수령인 팩스', {
      format: 'enum',
      options: ['UNSET', 'NUMBER', 'NONE'],
      optionLabels: { UNSET: '아직 선택하지 않음', NUMBER: '팩스 번호 있음', NONE: '팩스 없음' },
    }),
    setting('kasl.copyright.agent.fax', '저작권 수령인 팩스 번호'),
    setting('kasl.copyright.agent.fax-none-reason', '팩스가 없는 사유'),
    setting('kasl.copyright.agent.email', '저작권 수령인 이메일'),
    setting('kasl.copyright.agent.address', '우편물을 받을 주소'),
  ];
  const view = (overrides: Partial<CopyrightAgentAdminView> = {}): CopyrightAgentAdminView => ({
    name: '김수령',
    department: '',
    phone: '02-000-0000',
    faxStatus: 'UNSET',
    fax: '',
    faxNoneReason: '',
    email: '',
    address: '',
    noDepartment: false,
    complete: false,
    publicPath: '/copyright',
    version: '0.0.0.0.0.0.0.0',
    ...overrides,
  });

  it('남은 칸을 세고, 팩스 없음을 고르면 이유가 필수이며, 일곱 칸을 한 번에 저장한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [SETTINGS]: () => json(200, ITEMS),
      [AGENT]: () => json(200, view()),
      [SAVE_AGENT]: (body) => json(200, view({ ...(body as object), complete: true })),
    });

    mountApp(backend.client, '/site-settings', module);
    await heading('사이트 설정');
    const section = within(await screen.findByRole('region', { name: '저작권 수령인' }));
    // 수령인 키는 일반 카드로 그리지 않는다
    expect(screen.queryByRole('region', { name: '저작권 수령인 성명' })).toBeNull();
    expect(section.getByText('입력할 항목 4개 남음')).toBeDefined();
    expect(
      section
        .getByRole('link', { name: /공개 페이지 "저작권 보호 안내" 보기/ })
        .getAttribute('href'),
    ).toBe('/copyright');
    const nameField = section.getByRole('textbox', { name: /^저작권 수령인 성명/ });
    expect(document.querySelector(`label[for="${nameField.id}"]`)?.textContent).toBe(
      '저작권 수령인 성명 (필수)',
    );

    fireEvent.click(section.getByRole('radio', { name: '팩스 없음' }));
    // 고르기 전에도, 고른 뒤 이유가 비어도 팩스는 한 칸이다: 아직 보이지 않는 칸은 세지 않는다
    expect(section.getByText('입력할 항목 4개 남음')).toBeDefined();
    fireEvent.click(section.getByRole('button', { name: '저작권 수령인 저장' }));
    expect(
      (await section.findAllByText('"팩스 없음"을 선택했다면 팩스가 없는 사유를 입력해 주세요.'))
        .length,
    ).toBeGreaterThan(0);
    expect(backend.count(SAVE_AGENT)).toBe(0);

    fireEvent.change(section.getByRole('textbox', { name: /^팩스가 없는 사유/ }), {
      target: { value: '팩스가 없어 이메일로 받음' },
    });
    for (const [name, value] of [
      ['저작권 수령인 소속 부서', '운영팀'],
      ['저작권 수령인 이메일', 'copyright@example.org'],
      ['우편물을 받을 주소', '서울시 시험구 1'],
    ] as const) {
      fireEvent.change(section.getByRole('textbox', { name: new RegExp(`^${name}`) }), {
        target: { value },
      });
    }
    expect(section.getByText('다 입력함')).toBeDefined();
    fireEvent.click(section.getByRole('button', { name: '저작권 수령인 저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE_AGENT)).toBe(1);
    });
    expect(backend.bodyOf(SAVE_AGENT)).toEqual({
      name: '김수령',
      department: '운영팀',
      phone: '02-000-0000',
      faxStatus: 'NONE',
      fax: '',
      faxNoneReason: '팩스가 없어 이메일로 받음',
      email: 'copyright@example.org',
      address: '서울시 시험구 1',
      noDepartment: false,
      version: '0.0.0.0.0.0.0.0',
    });
    expect(await section.findByText(/공개 페이지에 바로 표시됩니다/)).toBeDefined();
  });

  it('부서 없음을 고르면 소속 부서 칸 대신 "대표"로 채운다는 글을 보이고, 칸이 찬 것으로 세며 그 선택을 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [SETTINGS]: () => json(200, ITEMS),
      [AGENT]: () => json(200, view()),
      [SAVE_AGENT]: (body) =>
        json(200, view({ ...(body as object), department: '대표', noDepartment: true })),
    });

    mountApp(backend.client, '/site-settings', module);
    await heading('사이트 설정');
    const section = within(await screen.findByRole('region', { name: '저작권 수령인' }));
    expect(section.getByText('입력할 항목 4개 남음')).toBeDefined();

    fireEvent.click(section.getByRole('checkbox', { name: /^부서 없음\(대표가 직접 받음\)/ }));
    expect(section.queryByRole('textbox', { name: /^저작권 수령인 소속 부서/ })).toBeNull();
    expect(section.getByText(/"부서 없음"을 선택해 "대표"로 채웁니다/)).toBeDefined();
    expect(section.getByText('입력할 항목 3개 남음')).toBeDefined();

    fireEvent.click(section.getByRole('button', { name: '저작권 수령인 저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE_AGENT)).toBe(1);
    });
    expect(backend.bodyOf(SAVE_AGENT)).toMatchObject({ noDepartment: true });
    // 칸이 남았으면 공개 페이지에 보인다고 하지 않는다
    expect(
      await section.findByText(
        /입력하지 않은 항목이 있어 공개 페이지에는 아직 "준비하고 있습니다"로 표시됩니다/,
      ),
    ).toBeDefined();
    expect(section.queryByText(/공개 페이지에 바로 표시됩니다/)).toBeNull();
  });
});
