// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resolveNav } from '../src/admin/index.ts';
import type {
  AdminMenuView,
  FormSubmissionDetail,
  FormSubmissionSummary,
  FormSummary,
} from '../src/api/types.ts';
import {
  ME,
  createBackend,
  empty,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
  refusedFirst,
  retryInDialog,
  actionFinished,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { chooseOption, chosenValue, optionsOf } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

const FORMS = 'GET /api/admin/forms';
const LIST = 'GET /api/admin/forms/contact/submissions?page=1&size=20';
const RECEIVED = 'GET /api/admin/forms/contact/submissions?page=1&size=20&status=RECEIVED';
const DETAIL = 'GET /api/admin/forms/contact/submissions/12';
const STATUS = 'POST /api/admin/forms/contact/submissions/12/status';
const PURGE = 'DELETE /api/admin/forms/contact/submissions/12';
const REPLY = 'PUT /api/admin/forms/contact/submissions/12/reply';
const LIST_TITLE = 'PUT /api/admin/forms/contact/submissions/12/list-title-hidden';

const formMenu = (key: string, actions: AdminMenuView['actions']): AdminMenuView => ({
  key: `form-${key}`,
  label: key === 'contact' ? '문의하기' : '홈페이지 의견',
  group: 'ENGAGEMENT',
  zone: 'SITE',
  order: 900,
  personalData: key === 'contact',
  actions,
});
/** 문의 폼의 조회·수정·삭제 권한을 가진, 최고관리자가 아닌 관리자 */
const handler = (actions: AdminMenuView['actions'] = ['VIEW', 'UPDATE', 'DELETE']) =>
  me({
    id: 5,
    superAdmin: false,
    superAdminFeatures: [],
    permissions: actions.map((action) => `form-contact:${action}`),
    menus: [formMenu('contact', actions)],
  });

const CONTACT: FormSummary = {
  key: 'contact',
  label: '문의하기',
  menu: 'form-contact',
  personalData: true,
  preContract: false,
  retention: '1년',
  received: 3,
  inProgress: 1,
  answered: 0,
  closed: 2,
  replyable: false,
  listColumns: [],
};
const FEEDBACK: FormSummary = {
  ...CONTACT,
  key: 'feedback',
  label: '홈페이지 의견',
  menu: 'form-feedback',
  personalData: false,
  retention: '6개월',
  received: 1,
  inProgress: 0,
  closed: 0,
};

const summary = (overrides: Partial<FormSubmissionSummary> = {}): FormSubmissionSummary => ({
  id: 12,
  status: 'RECEIVED',
  receivedAt: '2026-11-26T15:30:00Z',
  handledAt: null,
  purgeAt: '2027-11-26T15:30:00Z',
  version: 0,
  listValues: [],
  ...overrides,
});
const detail = (overrides: Partial<FormSubmissionDetail> = {}): FormSubmissionDetail => ({
  id: 12,
  formKey: 'contact',
  status: 'RECEIVED',
  locale: 'ko',
  values: [
    { name: 'name', label: '이름', value: '김민지', personalData: true, type: 'TEXT' },
    { name: 'topic', label: '문의 종류', value: '시설 이용', personalData: false, type: 'SELECT' },
    {
      name: 'message',
      label: '문의 내용',
      value: '강좌 일정이 궁금합니다.',
      personalData: false,
      type: 'MULTILINE',
    },
    {
      name: 'reply',
      label: '답변을 이메일로 받겠습니다',
      value: 'true',
      personalData: false,
      type: 'CHECKBOX',
    },
  ],
  consentedAt: '2026-11-26T15:30:00Z',
  consentText: '[수집·이용 동의] 항목: 이름',
  policyVersion: '3',
  receivedAt: '2026-11-26T15:30:00Z',
  handledBy: null,
  handledByName: null,
  handledAt: null,
  purgeAt: '2027-11-26T15:30:00Z',
  version: 0,
  replyable: false,
  memberSubmitted: false,
  reply: null,
  purgeCheck: 'FREE',
  hideableListColumns: [],
  listTitleHidden: false,
  listAutoHidden: false,
  ...overrides,
});
const page = <Item,>(items: Item[], totalPages = 1) => ({
  items,
  page: 1,
  size: 20,
  totalItems: totalPages > 1 ? 20 * totalPages : items.length,
  totalPages,
});
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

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

describe('메뉴', () => {
  it('폼 메뉴를 하나라도 볼 수 있으면 "폼 접수" 한 항목이 그 메뉴의 묶음으로 보인다', () => {
    const resolved = resolveNav(
      me({ menus: [formMenu('contact', ['VIEW']), formMenu('feedback', ['VIEW'])] }),
      [{ to: '/forms', label: '폼 접수', menuPrefix: 'form-' }],
    );

    expect(resolved.map((item) => [item.to, item.label, item.group])).toEqual([
      ['/forms', '폼 접수', 'engagement'],
    ]);
  });

  it('폼 메뉴가 없으면 메뉴에 없고 주소로 들어와도 접근 권한 없음이다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/forms');

    await heading('접근 권한이 없습니다');
    expect(screen.queryByRole('link', { name: '폼 접수' })).toBeNull();
    expect(backend.count(FORMS)).toBe(0);
  });
});

describe('폼 목록', () => {
  it('볼 수 있는 폼과 상태별 접수 수, 보유 기간을 보이고 개인정보를 받는 폼을 글자로 표시한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT, FEEDBACK]),
    });

    mountApp(backend.client, '/forms');
    await heading('폼 접수');

    const table = within(screen.getByRole('table', { name: /공개 폼/ }));
    const row = within(
      table.getByRole('rowheader', { name: /문의하기/ }).closest('tr') as HTMLElement,
    );
    expect(row.getByRole('link', { name: '문의하기' }).getAttribute('href')).toMatch(
      /\/forms\/contact$/,
    );
    expect(row.getByText('개인정보 처리')).toBeDefined();
    expect(row.getAllByRole('cell').map((cell) => cell.textContent)).toEqual([
      '접수3건',
      '처리 중1건',
      '종료2건',
      '보유 기간1년',
    ]);
    expect(
      within(table.getByRole('rowheader', { name: /홈페이지 의견/ })).queryByText('개인정보 처리'),
    ).toBeNull();
  });

  it('볼 수 있는 폼이 없으면 빈 상태와 권한을 받는 방법을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, []),
    });

    mountApp(backend.client, '/forms');
    await heading('폼 접수');

    expect(screen.getByText('볼 수 있는 폼이 없습니다')).toBeDefined();
    expect(screen.getByText(/최고관리자가 역할 편집에서 부여합니다/)).toBeDefined();
  });
});

describe('접수 목록', () => {
  it('접수를 최근 것부터 보이고 개인정보 폼이면 열람이 기록된다고 알린다. 제출 내용은 목록에 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [LIST]: () =>
        json(
          200,
          page([
            summary(),
            summary({ id: 11, status: 'CLOSED', handledAt: '2026-11-27T01:00:00Z' }),
          ]),
        ),
    });

    mountApp(backend.client, '/forms/contact');
    await heading('문의하기 접수');

    expect(screen.getByText(/누가 언제 열람했는지 감사 로그에 남습니다/)).toBeDefined();
    const table = within(screen.getByRole('table', { name: /접수 목록/ }));
    expect(table.getAllByRole('columnheader').map((header) => header.textContent)).toEqual([
      '접수',
      '처리 상태',
      '접수 시각',
      '처리 시각',
      '파기 예정일',
    ]);
    expect(table.getByRole('link', { name: '접수 12번' }).getAttribute('href')).toMatch(
      /\/forms\/contact\/12$/,
    );
    const first = within(
      table.getByRole('rowheader', { name: '접수 12번' }).closest('tr') as HTMLElement,
    );
    expect(first.getAllByRole('cell').map((cell) => cell.textContent)[2]).toBe(
      '처리 시각아직 처리하지 않음',
    );
    expect(screen.queryByText('김민지')).toBeNull();
  });

  it('폼 정의가 고른 항목(문의 종류·제목)을 열로 보이고, 가린 값은 까닭을 글로 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () =>
        json(200, [
          {
            ...CONTACT,
            listColumns: [
              { name: 'topic', label: '문의 종류', type: 'SELECT' },
              { name: 'title', label: '제목', type: 'TEXT' },
            ],
          },
        ]),
      [LIST]: () =>
        json(
          200,
          page([
            summary({
              listValues: [
                { name: 'topic', value: '시설 이용', hidden: null },
                { name: 'title', value: '강의실 대여 문의', hidden: null },
              ],
            }),
            summary({
              id: 11,
              listValues: [
                { name: 'topic', value: '강좌·행사', hidden: null },
                { name: 'title', value: null, hidden: 'PERSONAL_DATA' },
              ],
            }),
            summary({
              id: 10,
              listValues: [
                { name: 'topic', value: '그 밖의 문의', hidden: null },
                { name: 'title', value: null, hidden: 'ADMIN' },
              ],
            }),
          ]),
        ),
    });

    mountApp(backend.client, '/forms/contact');
    await heading('문의하기 접수');

    const table = within(screen.getByRole('table', { name: /접수 목록/ }));
    expect(table.getAllByRole('columnheader').map((header) => header.textContent)).toEqual([
      '접수',
      '문의 종류',
      '제목',
      '처리 상태',
      '접수 시각',
      '처리 시각',
      '파기 예정일',
    ]);
    const row = (id: number) =>
      within(table.getByRole('rowheader', { name: `접수 ${id}번` }).closest('tr') as HTMLElement);
    expect(row(12).getByText('시설 이용')).toBeDefined();
    expect(row(12).getByText('강의실 대여 문의')).toBeDefined();
    expect(row(11).getByText('가린 제목 (개인정보로 보이는 내용이 있음)')).toBeDefined();
    expect(row(10).getByText('가린 제목 (관리자가 가림)')).toBeDefined();
    expect(screen.getByText(/목록에는 접수를 구분하는 데 필요한 항목만 표시됩니다/)).toBeDefined();
  });

  it('상태 필터는 고르기만 해서는 바뀌지 않고 [적용]을 눌러야 주소와 목록이 바뀐다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [LIST]: () => json(200, page([summary(), summary({ id: 11, status: 'CLOSED' })])),
      [RECEIVED]: () => json(200, page([summary()])),
    });
    mountApp(backend.client, '/forms/contact');
    await heading('문의하기 접수');

    chooseOption(screen.getByRole('combobox', { name: '처리 상태' }), 'RECEIVED');
    expect(backend.count(RECEIVED)).toBe(0);
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    await waitFor(() => {
      expect(screen.getAllByRole('rowheader')).toHaveLength(1);
    });
    expect(window.location.search).toBe('?status=RECEIVED');
  });

  it('그 폼의 조회 권한이 없으면(403) 접근 권한 없음을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      'GET /api/admin/forms/feedback/submissions?page=1&size=20': () => problem(403, 'forbidden'),
    });

    mountApp(backend.client, '/forms/feedback');

    await heading('접근 권한이 없습니다');
  });

  it('없는 폼이면(404) 안내와 폼 목록으로 가는 링크를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
    });

    mountApp(backend.client, '/forms/nothing');

    await heading('폼을 찾을 수 없습니다');
    expect(screen.getByRole('link', { name: '폼 접수로 돌아가기' })).toBeDefined();
  });
});

describe('접수 상세', () => {
  it('폼의 이름이 올 때까지 불러오는 중을 보이고, 제목에 내부 키를 보이지 않는다', async () => {
    const held = heldRoute(() => json(200, [CONTACT]));
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: held.route,
      [DETAIL]: () => json(200, detail()),
    });

    mountApp(backend.client, '/forms/contact/12');
    await waitFor(() => {
      expect(backend.count(DETAIL)).toBe(1);
      expect(backend.count(FORMS)).toBe(1);
    });
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)));
    expect(loadingShown()).toBe(true);
    expect(screen.queryByText(/contact/)).toBeNull();

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    await heading('문의하기 접수 12번');
  });

  it('폼의 이름을 받지 못해도 접수는 열리고, 이름 자리에 불러오지 못했다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => problem(500, 'internal'),
      [DETAIL]: () => json(200, detail()),
    });

    mountApp(backend.client, '/forms/contact/12');
    // 5xx는 한 번 더 시도한 뒤 실패로 본다
    expect(
      await screen.findByRole(
        'heading',
        { level: 1, name: '이름을 불러오지 못한 항목(contact) 접수 12번' },
        { timeout: 5000 },
      ),
    ).toBeDefined();
  });

  it('제출 내용과 동의 기록을 보이고, 예/아니요 값은 글로 바꾸고, 열람이 기록된다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail()),
    });

    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    expect(screen.getByText(/누가 언제 열람했는지 감사 로그에 남습니다/)).toBeDefined();
    const values = within(screen.getByRole('region', { name: '제출 내용' }));
    expect(values.getByText('김민지')).toBeDefined();
    expect(values.getByText('예')).toBeDefined();
    expect(values.getAllByText('개인정보')).toHaveLength(1);
    // 선택 항목은 서버가 준 선택지의 글 그대로다(목록과 같다)
    expect(values.getByText('시설 이용')).toBeDefined();
    const record = within(screen.getByRole('region', { name: '접수 기록' }));
    expect(record.getByText('3')).toBeDefined();
    // 동의 당시의 문구 전체는 접혀 있다가 펼친다(답변이 그 아래로 밀리지 않게)
    const consent = record.getByText('[수집·이용 동의] 항목: 이름').closest('details');
    expect(consent?.open).toBe(false);
    expect(within(consent as HTMLElement).getByText('동의 문구 보기')).toBeDefined();
    expect(record.getByText('아직 처리하지 않음')).toBeDefined();
  });

  it('예/아니요로 읽는 것은 예/아니요 항목뿐이다: 한 줄 글에 적은 true는 글 그대로다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () =>
        json(
          200,
          detail({
            values: [
              { name: 'title', label: '제목', value: 'true', personalData: false, type: 'TEXT' },
              // 폼 정의에서 빠진 옛 항목(종류 없음)도 글 그대로다
              { name: 'old', label: 'old', value: 'false', personalData: true, type: null },
              {
                name: 'reply',
                label: '답변을 이메일로 받겠습니다',
                value: 'false',
                personalData: false,
                type: 'CHECKBOX',
              },
              {
                name: 'visitDate',
                label: '방문 날짜',
                value: '2027-03-02',
                personalData: false,
                type: 'DATE',
              },
              { name: 'people', label: '인원', value: '1200', personalData: false, type: 'NUMBER' },
              // 글 항목이던 때에 받은 값은 그대로다
              {
                name: 'budget',
                label: '예산',
                value: '약 100만',
                personalData: false,
                type: 'NUMBER',
              },
            ],
          }),
        ),
    });

    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    const values = within(screen.getByRole('region', { name: '제출 내용' }));
    expect(values.getByText('true')).toBeDefined();
    expect(values.getByText('false')).toBeDefined();
    expect(values.getByText('2027. 3. 2.')).toBeDefined();
    expect(values.getByText('1,200')).toBeDefined();
    expect(values.getByText('약 100만')).toBeDefined();
    expect(values.getByText('아니요')).toBeDefined();
    expect(values.queryByText('예')).toBeNull();
  });

  it('상태를 바꾸면 읽은 버전과 함께 보내고 결과를 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail({ version: 4 })),
      [STATUS]: () =>
        json(
          200,
          detail({
            status: 'IN_PROGRESS',
            version: 5,
            handledBy: 5,
            handledAt: '2026-11-27T02:00:00Z',
          }),
        ),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    // 같은 상태면 보내지 않는다
    fireEvent.click(screen.getByRole('button', { name: '상태 변경' }));
    expect(backend.count(STATUS)).toBe(0);
    chooseOption(screen.getByRole('combobox', { name: '처리 상태' }), 'IN_PROGRESS');
    fireEvent.click(screen.getByRole('button', { name: '상태 변경' }));

    expect(
      await actionFinished('접수 12번의 처리 상태를 "처리 중"으로 변경했습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'IN_PROGRESS', version: 4 });
    expect(
      within(screen.getByRole('region', { name: '접수 기록' })).getByText(/김관리 \(나\)/),
    ).toBeDefined();
  });

  it('다른 사람이 먼저 바꿨으면(409) 쓰던 답변과 고른 상태를 남기고 알린다. [최신 내용 다시 불러오기]를 누를 때만 다시 채운다', async () => {
    let version = 0;
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail({ version, status: version === 0 ? 'RECEIVED' : 'CLOSED' })),
      [STATUS]: () => {
        version = 1;
        return problem(409, 'conflict');
      },
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    chooseOption(screen.getByRole('combobox', { name: '처리 상태' }), 'IN_PROGRESS');
    fireEvent.click(screen.getByRole('button', { name: '상태 변경' }));

    expect(
      await screen.findByText(
        /^처리하지 못했습니다: detail of conflict .*최신 내용 다시 불러오기/,
        { selector: '[data-kasl-action-status="failed"] *' },
      ),
    ).toBeDefined();
    // 누른 버튼 아래의 상태 줄이 알린다: 오류 대화상자를 띄우지 않는다
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(chosenValue(screen.getByRole('combobox', { name: '처리 상태' }))).toBe('IN_PROGRESS');
    expect(backend.count(DETAIL)).toBe(2);

    // 뒤에서 받은 새 버전으로 보내지 않는다: 다시 눌러도 고치기 시작한 때의 버전이다
    fireEvent.click(screen.getByRole('button', { name: '상태 변경' }));
    await waitFor(() => {
      expect(backend.count(STATUS)).toBe(2);
    });
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'IN_PROGRESS', version: 0 });
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-action-status="failed"]')).not.toBeNull();
    });

    fireEvent.click(screen.getByRole('button', { name: '최신 내용 다시 불러오기' }));
    await waitFor(() => {
      expect(chosenValue(screen.getByRole('combobox', { name: '처리 상태' }))).toBe('CLOSED');
    });
    expect(screen.queryByRole('button', { name: '최신 내용 다시 불러오기' })).toBeNull();
  });

  it('파기는 까닭의 종류를 골라야 보내고, 감사 로그와 파기 기록에 남는다고 알린다. 끝나면 목록으로 돌아간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail()),
      [PURGE]: () => empty(),
      [LIST]: () => json(200, page([])),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    fireEvent.click(screen.getByRole('button', { name: '파기' }));
    const dialog = within(screen.getByRole('dialog', { name: '파기' }));
    expect(dialog.getByText(/바로 삭제되며 되돌릴 수 없습니다/)).toBeDefined();
    expect(dialog.getByText(/관리자가 직접 파기/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '파기' }));
    expect(dialog.getByText('파기 사유를 선택해 주세요.')).toBeDefined();
    expect(backend.count(PURGE)).toBe(0);
    fireEvent.click(dialog.getByRole('radio', { name: /^처리 목적 달성/ }));
    fireEvent.click(dialog.getByRole('button', { name: '파기' }));

    await heading('문의하기 접수');
    expect((await notice()).getByText('접수 12번을 파기했습니다.')).toBeDefined();
    expect(backend.bodyOf(PURGE)).toEqual({ cause: 'PURPOSE_ACHIEVED' });
  });

  it('파기 사유를 선택하다 닫으면 묻는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail({ purgeCheck: 'REASON_REQUIRED' })),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');
    await expectCloseGuarded({
      name: '파기',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '파기' }));
      },
      field: (dialog) => dialog.getByRole('textbox', { name: /사유/ }),
      value: '분쟁이 끝남',
    });
  });

  it('근거가 "기타"인 보류가 걸린 접수는 까닭을 받아 파기한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail({ purgeCheck: 'REASON_REQUIRED' })),
      [PURGE]: refusedFirst(() => empty()),
      [LIST]: () => json(200, page([])),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    fireEvent.click(screen.getByRole('button', { name: '파기' }));
    const dialog = within(screen.getByRole('dialog', { name: '파기' }));
    // 비운 채로 누르면 필수 칸 둘을 한 번에 알리고 초점은 첫 칸으로 간다
    fireEvent.click(dialog.getByRole('button', { name: '파기' }));
    expect(dialog.getByText('파기 사유를 선택해 주세요.')).toBeDefined();
    expect(dialog.getByText('사유를 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(dialog.getAllByRole('radio')[0]);
    expect(backend.count(PURGE)).toBe(0);
    fireEvent.click(dialog.getByRole('radio', { name: /^정보주체의 삭제 요구/ }));
    fireEvent.click(dialog.getByRole('button', { name: '파기' }));
    expect(dialog.getByText('사유를 입력해 주세요.')).toBeDefined();
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '본인의 삭제 요구' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '파기' }));
    await retryInDialog('파기');

    await heading('문의하기 접수');
    expect(backend.bodyOf(PURGE)).toEqual({
      cause: 'DATA_SUBJECT_REQUEST',
      reason: '본인의 삭제 요구',
    });
  });

  it('답변하는 폼이면 답변을 쓰고, 처음 등록하면 읽은 버전과 함께 보내고 결과를 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [{ ...CONTACT, replyable: true }]),
      [DETAIL]: () => json(200, detail({ replyable: true, version: 2 })),
      [REPLY]: () =>
        json(
          200,
          detail({
            replyable: true,
            status: 'ANSWERED',
            version: 3,
            reply: {
              body: '다음 주 화요일입니다.',
              repliedBy: 5,
              repliedByName: '김관리',
              repliedAt: '2026-11-27T02:00:00Z',
              updatedBy: null,
              updatedByName: null,
              updatedAt: null,
            },
          }),
        ),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    const reply = within(screen.getByRole('region', { name: '답변' }));
    expect(reply.getByText(/7일 동안 열 수 있는 링크만/)).toBeDefined();
    // 처음에는 "다시 알리기"가 없다(처음 등록은 늘 알린다)
    expect(reply.queryByRole('checkbox', { name: '문의자에게 다시 알리기' })).toBeNull();
    fireEvent.click(reply.getByRole('button', { name: '답변 등록' }));
    expect(reply.getByText('답변 내용을 입력해 주세요.')).toBeDefined();
    expect(backend.count(REPLY)).toBe(0);

    fireEvent.change(reply.getByRole('textbox', { name: /답변 내용/ }), {
      target: { value: '  다음 주 화요일입니다.  ' },
    });
    fireEvent.click(reply.getByRole('button', { name: '답변 등록' }));

    expect(
      await actionFinished('접수 12번에 답변을 등록하고 문의자에게 알렸습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(REPLY)).toEqual({
      body: '다음 주 화요일입니다.',
      version: 2,
      notifyAgain: false,
    });
    expect(
      within(screen.getByRole('region', { name: '답변' })).getByRole('checkbox', {
        name: '문의자에게 다시 알리기',
      }),
    ).toBeDefined();
  });

  it('답변이 없으면 상태 변경에서 "답변 완료"를 고를 수 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [{ ...CONTACT, replyable: true }]),
      [DETAIL]: () => json(200, detail({ replyable: true })),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    const select = screen.getByRole('combobox', { name: '처리 상태' });
    expect(optionsOf(select).map((option) => option.textContent)).not.toContain('답변 완료');
  });

  it('답변하지 않는 폼에는 답변 영역이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    expect(screen.queryByRole('region', { name: '답변' })).toBeNull();
  });

  it('목록에서 제목을 가리면 요청을 보내고 결과를 알린다. 원문은 상세에 남는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail({ hideableListColumns: ['제목'] })),
      [LIST_TITLE]: () =>
        json(200, detail({ hideableListColumns: ['제목'], listTitleHidden: true })),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    const section = within(screen.getByRole('region', { name: '목록에서 가리기' }));
    expect(section.getByText('지금 접수 목록에 제목이 표시됩니다.')).toBeDefined();
    expect(section.getByText(/목록에서만 가립니다/)).toBeDefined();
    fireEvent.click(section.getByRole('button', { name: '목록에서 제목 가리기' }));

    expect(await actionFinished('접수 12번의 제목을 목록에서 가렸습니다.')).toBeDefined();
    expect(backend.bodyOf(LIST_TITLE)).toEqual({ hidden: true });
    expect(section.getByText('지금 접수 목록에서 제목을 가리고 있습니다.')).toBeDefined();
    expect(section.getByRole('button', { name: '목록에 제목 다시 표시' })).toBeDefined();
    expect(
      within(screen.getByRole('region', { name: '제출 내용' })).getByText('김민지'),
    ).toBeDefined();
  });

  it('제목에 개인정보로 보이는 내용이 있으면 자동으로 가린다고 알린다. 조회 권한만 있으면 버튼이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler(['VIEW'])),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail({ hideableListColumns: ['제목'], listAutoHidden: true })),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    const section = within(screen.getByRole('region', { name: '목록에서 가리기' }));
    expect(
      section.getByText('제목에 개인정보로 보이는 내용이 있어 접수 목록에서 자동으로 가립니다.'),
    ).toBeDefined();
    expect(section.queryByRole('button')).toBeNull();
  });

  it('목록에 제목을 보이지 않는 폼에는 목록에서 가리기가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail()),
    });
    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    expect(screen.queryByRole('region', { name: '목록에서 가리기' })).toBeNull();
  });

  it('수정·삭제 권한이 없으면 상태 변경과 파기를 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler(['VIEW'])),
      [FORMS]: () => json(200, [CONTACT]),
      [DETAIL]: () => json(200, detail()),
    });

    mountApp(backend.client, '/forms/contact/12');
    await heading('문의하기 접수 12번');

    expect(screen.queryByRole('button', { name: '상태 변경' })).toBeNull();
    expect(screen.queryByRole('button', { name: '파기' })).toBeNull();
  });

  it('이미 파기된 접수면(404) 안내와 목록으로 가는 링크를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, handler()),
      [FORMS]: () => json(200, [CONTACT]),
    });

    mountApp(backend.client, '/forms/contact/12');

    await heading('접수를 찾을 수 없습니다');
    expect(screen.getByRole('link', { name: '문의하기 접수로 돌아가기' })).toBeDefined();
  });
});
