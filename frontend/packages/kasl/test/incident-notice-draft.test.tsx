// @vitest-environment jsdom
import { tallyOf } from '../styleguide/fake-privacy-incidents.ts';
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  ChannelNoticePreview,
  NoticeDraftView,
  PrivacyIncident,
} from '../src/admin/privacy/incidents-api.ts';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import { FULL_ANSWERS, noticeDrafts } from './incident-notice-fixtures.ts';
import { unmountAll } from './mounted.ts';

/*
 * 유출 통지문 작성 (`/privacy-incidents/:id/notice-draft`): 질문의 답이 글이 되는 흐름, 빠진 항목과 고친 칸의 표시,
 * 미리보기가 늘 지금 입력한 내용인지, 테스트 발송, 다른 곳에서 먼저 고쳤을 때. 메일이 잘못 나가지 않는지는 백엔드 테스트가 본다.
 */

const INCIDENT = 'GET /api/admin/privacy-incidents/7';
const PROFILE = 'GET /api/admin/privacy-incidents/profile';
const LEGAL = 'GET /api/admin/legal-profile/notices';
const PATH = '/privacy-incidents/7/notice-draft';

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

const incident = (overrides: Partial<PrivacyIncident> = {}): PrivacyIncident => ({
  id: 7,
  title: '문의 첨부파일 공개 설정 오류',
  kind: 'BREACH',
  knownAt: '2020-03-01T00:00:00Z',
  breachConfirmedAt: null,
  knownHow: '방문자의 전화',
  occurredNote: null,
  affectedGroups: ['FORM_SUBMITTERS'],
  subjectEstimate: 40,
  sensitiveOrUnique: 'NO',
  externalIntrusion: 'NO',
  reportStatus: 'PENDING',
  reportedAt: null,
  reportNote: null,
  intrusionReportStatus: null,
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
  noticeDeadline: '2020-03-04T00:00:00Z',
  breachNoticeDeadline: null,
  reportDeadline: '2020-03-04T00:00:00Z',
  intrusionReportDeadline: '2020-03-02T00:00:00Z',
  reportRequired: false,
  tally: tallyOf(
    overrides.subjectEstimate === undefined ? 40 : overrides.subjectEstimate,
    overrides.notices ?? [],
  ),
  untoldFailedMails: 0,
  ...overrides,
});

function open(
  path: string,
  current: PrivacyIncident = incident(),
  { admin = me() }: { admin?: ReturnType<typeof me> } = {},
) {
  const drafts = noticeDrafts(() => current);
  return {
    drafts,
    start: (setup?: (given: typeof drafts) => void) => {
      setup?.(drafts);
      const backend = createBackend({
        [ME]: () =>
          json(200, {
            ...admin,
            superAdminFeatures: [{ key: 'privacy-incidents', label: '개인정보 유출 사고' }],
          }),
        [LEGAL]: () =>
          json(200, {
            childProtectionReporter: false,
            provider: true,
            communicationsSecrecyBasis: false,
            sensitive: false,
          }),
        [PROFILE]: () =>
          json(200, {
            noticeDeadlineHours: 72,
            reportDeadlineHours: 72,
            intrusionReportDeadlineHours: 24,
            reportMinSubjects: 1000,
            postingMinDays: 30,
          }),
        [INCIDENT]: () => json(200, current),
        ...drafts.routes,
      });
      mountApp(backend.client, path);
      return backend;
    },
  };
}

/** 폼 제출자에게 이미 보낸 이메일 통지 */
const mailNotice = (
  overrides: Partial<PrivacyIncident['notices'][number]> = {},
): PrivacyIncident['notices'][number] => ({
  id: 1,
  kind: 'BREACH',
  channel: 'form-mail',
  audience: '문의하기',
  recipientCount: 2,
  unknownContactCount: 0,
  people: { firstNoticed: 2, firstBreachNoticed: 2 },
  mail: { pending: 0, sent: 2, failed: 0 },
  purpose: null,
  variant: 'ALL',
  contents: { ko: { subject: '[데모] 안내', text: '안내' } },
  contentHash: '0'.repeat(64),
  manualMethod: null,
  postingLocation: null,
  postingFrom: null,
  postingUntil: null,
  sentAt: '2020-03-02T00:00:00Z',
  createdByName: '김관리',
  ...overrides,
});

const block = (id: string) =>
  within(document.querySelector<HTMLElement>(`[data-kasl-draft-block="${id}"]`)!);
const field = (id: string) => block(id).getByRole<HTMLTextAreaElement>('textbox');
const mailBody = () => document.querySelector('[data-kasl-mail-body]')?.textContent ?? null;
const type = (element: HTMLElement, value: string) => {
  fireEvent.change(element, { target: { value } });
};

describe('통지문의 질문', () => {
  it('아는 것은 보이기만 하고, 답을 기본값 없이 받아 통지문을 만든 뒤 2단계로 간다', async () => {
    const { start, drafts } = open(PATH);
    const backend = start();
    await heading('통지문 작성');

    const known = document.querySelector('[data-kasl-draft-known]');
    expect(known?.textContent).toContain('02-0000-0000');
    expect(screen.queryByLabelText(/^전화번호/)).toBeNull();
    expect(
      screen.queryAllByRole('checkbox', { checked: true }).length +
        screen.queryAllByRole('radio', { checked: true }).length,
    ).toBe(0);

    fireEvent.click(screen.getByRole('radio', { name: '유출' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '이름' }));
    // 비밀번호를 고르면 그 상태를 이어 묻는다
    expect(screen.queryByRole('radiogroup', { name: /비밀번호는 어떤 상태로/ })).toBeNull();
    fireEvent.click(screen.getByRole('checkbox', { name: '비밀번호' }));
    expect(screen.getByRole('radiogroup', { name: /비밀번호는 어떤 상태로/ })).toBeDefined();
    fireEvent.click(screen.getByRole('checkbox', { name: /^유출 경로/ }));
    fireEvent.click(screen.getByRole('button', { name: '다음: 통지문 확인' }));

    const step = await screen.findByRole('heading', { name: '2단계: 통지문 확인·수정' });
    await waitFor(() => {
      expect(document.activeElement).toBe(step);
    });
    expect(backend.bodyOf(drafts.keys.START)).toEqual({ kind: 'BREACH', purpose: null });
    expect(backend.bodyOf(drafts.keys.ANSWERS)).toMatchObject({
      answers: {
        incidentType: 'LEAK',
        leakedItems: { FORM_SUBMITTERS: { items: ['NAME', 'PASSWORD'] } },
        measures: ['BLOCKED'],
      },
      version: 1,
    });
    expect(field('leakedItems').value).toContain('이름, 비밀번호 총 2개 항목');
  });

  it('"아직 확인하지 못함"을 고르면 다른 선택을 해제하고 알린다', async () => {
    const { start } = open(PATH);
    start();
    await heading('통지문 작성');
    const items = within(
      document.querySelector<HTMLElement>('[data-kasl-draft-group="FORM_SUBMITTERS"]')!,
    );
    const name = items.getByRole<HTMLInputElement>('checkbox', { name: '이름' });
    fireEvent.click(name);
    fireEvent.click(items.getByRole('checkbox', { name: '아직 확인하지 못함' }));
    expect(name.checked).toBe(false);
    expect(await screen.findByText('다른 선택을 모두 해제했습니다.')).toBeDefined();
  });
});

describe('사고의 유형과 사고 기록의 글', () => {
  it('어떤 사고인지 선택하지 않으면 저장하지 않고 그 질문으로 초점을 옮긴다', async () => {
    const { start, drafts } = open(PATH);
    const backend = start();
    await heading('통지문 작성');
    const types = within(screen.getByRole('radiogroup', { name: /^개인정보가 어떻게 되었나요/ }));
    expect(types.getAllByRole('radio')).toHaveLength(4);
    fireEvent.click(screen.getByRole('button', { name: '다음: 통지문 확인' }));
    expect(screen.getByText('개인정보가 어떻게 되었는지 선택해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(types.getByRole('radio', { name: '유출' }));
    });
    expect(backend.count(drafts.keys.START)).toBe(0);
  });

  it('사고 기록의 시점과 경위는 미리 채우지 않고, 버튼으로 가져와 이어 붙인다', async () => {
    const note = '서버 담당 김내부가 3월 1일에 설정을 바꿈';
    const { start } = open(PATH, incident({ occurredNote: note }));
    start();
    await heading('통지문 작성');
    const answer = screen.getByRole<HTMLTextAreaElement>('textbox', {
      name: '유출된 시점과 경위',
    });
    expect(answer.value).toBe('');
    const record = within(
      screen.getByRole('region', { name: /사고 기록에 있는 "유출 시점과 경위"/ }),
    );
    expect(record.getByText(note)).toBeDefined();
    expect(record.getByText(/내부에서만 볼 메모나 담당자의 이름/)).toBeDefined();
    const take = record.getByRole('button', { name: '사고 기록에서 가져오기' });

    type(answer, '3월 1일에 유출됐습니다.');
    fireEvent.click(take);
    expect(answer.value).toBe(`3월 1일에 유출됐습니다.\n${note}`);
    // 두 번 눌러도 겹쳐 넣지 않는다
    fireEvent.click(take);
    expect(answer.value).toBe(`3월 1일에 유출됐습니다.\n${note}`);
    expect(record.getByText('사고 기록의 글이 이미 답변에 들어 있습니다.')).toBeDefined();
  });
});

describe('담당부서와 연락처', () => {
  it('저장된 이메일은 보이고, 저장되어 있지 않은 것의 이름을 적은 뒤 통지문에 필요한 담당부서만 묻는다', async () => {
    const { start, drafts } = open(PATH);
    const backend = start();
    const answer = backend.routes[drafts.keys.VIEW]!;
    backend.routes[drafts.keys.VIEW] = async (body) => {
      const view = (await (await answer(body)).json()) as NoticeDraftView;
      const officer = {
        ...view.known.officer,
        department: null,
        noDepartment: false,
        phone: null,
        email: 'privacy@example.org',
      };
      return json(200, { ...view, known: { ...view.known, contactKnown: false, officer } });
    };
    await heading('통지문 작성');
    const known = document.querySelector('[data-kasl-draft-known]')?.textContent;
    expect(known).toContain('privacy@example.org');
    expect(known).toContain('저장되어 있지 않은 것: 담당부서, 전화번호');
    expect(screen.getByRole('textbox', { name: /^담당부서/ })).toBeDefined();
    expect(screen.queryByRole('textbox', { name: /^전화번호/ })).toBeNull();
  });
});

describe('통지의 종류를 다시 고르기', () => {
  it('보낸 적 없는 통지문은 종류를 다시 고를 수 있고, 없어지는 것을 알린 뒤 새로 시작한다', async () => {
    const current = incident({ kind: 'POSSIBILITY' });
    const { start, drafts } = open(PATH, current);
    const backend = start((given) => {
      given.write();
      current.notices = [mailNotice({ kind: 'POSSIBILITY' })];
      given.change('start', { kind: 'NOT_LEAKED', purpose: null });
    });
    await heading('통지문 작성');
    expect(
      screen.queryByText(/직접 수정한 문장과 만들어 둔 홈페이지 게시문은 없어집니다/),
    ).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: /^추가 통지\(더 확인된 내용\)/ }));
    expect(
      screen.getByText(/직접 수정한 문장과 만들어 둔 홈페이지 게시문은 없어집니다/),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '다음: 통지문 확인' }));
    await waitFor(() => {
      expect(backend.bodyOf(drafts.keys.START)).toMatchObject({
        kind: 'FOLLOW_UP',
        purpose: 'UPDATE',
        version: 3,
      });
    });
  });
});

describe('다음 통지문', () => {
  it('아직 이메일로 알리지 않은 유출 대상이 있으면 새로 시작하기 전에 확인받는다', async () => {
    const current = incident({ affectedGroups: ['FORM_SUBMITTERS', 'MEMBERS'] });
    const { start, drafts } = open(`${PATH}?next=1`, current);
    const backend = start((given) => {
      given.write();
      current.notices = [mailNotice()];
    });
    await heading('통지문 작성');
    const warning = document.querySelector('[data-kasl-draft-left-behind]');
    expect(warning?.textContent).toContain(
      '이메일로 통지한 기록이 없는 유출 대상이 있습니다: 회원',
    );
    fireEvent.click(screen.getByRole('radio', { name: /^추가 통지\(더 확인된 내용\)/ }));
    fireEvent.click(screen.getByRole('button', { name: '다음: 통지문 확인' }));
    let asking = within(await screen.findByRole('alertdialog'));
    fireEvent.click(asking.getByRole('button', { name: '취소' }));
    expect(backend.count(drafts.keys.START)).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: '다음: 통지문 확인' }));
    asking = within(await screen.findByRole('alertdialog'));
    fireEvent.click(asking.getByRole('button', { name: '새 통지문 시작' }));
    await screen.findByRole('heading', { name: '2단계: 통지문 확인·수정' });
    expect(backend.bodyOf(drafts.keys.START)).toMatchObject({
      kind: 'FOLLOW_UP',
      purpose: 'UPDATE',
    });
  });
});

describe('누락된 법정 항목의 이름', () => {
  it('영어 통지문에 빠진 항목도 관리자 화면의 언어로, 어느 언어의 통지문인지 함께 적는다', async () => {
    const { start, drafts } = open('/privacy-incidents/7');
    const backend = start((given) => {
      given.write();
    });
    const answer = backend.routes[drafts.keys.VIEW]!;
    backend.routes[drafts.keys.VIEW] = async (body) => {
      const view = (await (await answer(body)).json()) as NoticeDraftView;
      return json(200, {
        ...view,
        draft: { ...view.draft, languages: { en: 'WRITE' } },
        headings: { ko: { response: '■ 대응조치' }, en: { response: '■ Our response' } },
        missing: [{ variant: 'ALL', locale: 'en', blocks: ['response'] }],
      });
    };
    expect(await screen.findByText(/대응조치\(영어 통지문\)/)).toBeDefined();
    expect(screen.queryByText(/Our response/)).toBeNull();
  });
});

describe('홈페이지 게시문', () => {
  it('유출된 사람이 있는 사고에서 유출되지 않음 통지문이면 게시문을 만들 수 없는 이유를 보인다', async () => {
    const current = incident();
    const { start } = open(`${PATH}?step=text`, current);
    start((given) => {
      given.write();
      current.notices = [
        mailNotice({ kind: 'POSSIBILITY' }),
        mailNotice({ id: 2, kind: 'BREACH' }),
      ];
      given.change('start', { kind: 'NOT_LEAKED', purpose: null });
    });
    await heading('통지문 작성');
    fireEvent.click(screen.getByRole('tab', { name: /홈페이지 게시문/ }));
    expect(screen.getByText(/^홈페이지 게시문을 만들 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: /게시문 만들기/ })).toBeNull();
  });
});

describe('통지문의 글', () => {
  it('누락된 법정 항목의 이름을 누르면 그 칸으로 간다. 채우면 저장하기 전에도 알려 준다', async () => {
    const { start } = open(`${PATH}?step=text`);
    start((drafts) => {
      drafts.write({ incidentType: 'LEAK', leakedItems: {}, measures: [] });
    });
    await heading('통지문 작성');
    const missing = document.querySelector<HTMLElement>('[data-kasl-draft-missing]')!;
    fireEvent.click(within(missing).getByText(/대응조치/));
    expect(document.activeElement).toBe(field('response'));
    type(field('response'), '공개 설정을 고쳤습니다.');
    expect(within(missing).getByText(/입력했습니다. 저장하면 반영됩니다/)).toBeDefined();
  });

  it('고친 칸을 저장하면 직접 수정한 칸으로 표시하고, 답변에 맞춰 다시 작성하기 전에 확인한다', async () => {
    const { start, drafts } = open(`${PATH}?step=text`);
    const backend = start((given) => {
      given.write();
    });
    await heading('통지문 작성');
    const before = field('closing').value;
    type(field('closing'), '거듭 사과드립니다.');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(await screen.findByText('통지문을 저장했습니다.')).toBeDefined();
    expect(block('closing').getByText(/직접 수정한 항목입니다/)).toBeDefined();
    // 고친 칸만 보낸다
    expect(backend.bodyOf(drafts.keys.TEXTS)).toMatchObject({
      blocks: { closing: '거듭 사과드립니다.' },
      version: 2,
    });

    fireEvent.click(block('closing').getByRole('button', { name: /답변에 맞춰 다시 작성$/ }));
    const confirm = within(await screen.findByRole('alertdialog'));
    expect(backend.count(drafts.keys.REGENERATE)).toBe(0);
    fireEvent.click(confirm.getByRole('button', { name: '답변에 맞춰 다시 작성' }));
    await waitFor(() => {
      expect(field('closing').value).toBe(before);
    });
  });

  it('입력하면 앞의 미리보기를 바로 지우고, 늦게 온 옛 응답은 버린다', async () => {
    const { start, drafts } = open(`${PATH}?step=text`);
    const backend = start((given) => {
      given.write();
    });
    await heading('통지문 작성');
    await waitFor(() => {
      expect(mailBody()).toContain('사과드립니다');
    });

    // 첫 수정의 응답을 붙잡아 두고 두 번째 수정의 응답을 먼저 받는다
    const answer = backend.routes[drafts.keys.PREVIEW]!;
    const held: (() => void)[] = [];
    backend.routes[drafts.keys.PREVIEW] = (body) =>
      new Promise<Response>((resolve) => {
        held.push(() => {
          void Promise.resolve(answer(body)).then(resolve);
        });
      });
    type(field('closing'), '첫 번째 수정');
    expect(mailBody()).toBeNull();
    await waitFor(() => {
      expect(held).toHaveLength(1);
    });
    type(field('closing'), '두 번째 수정');
    await waitFor(() => {
      expect(held).toHaveLength(2);
    });
    held[1]?.();
    await waitFor(() => {
      expect(mailBody()).toContain('두 번째 수정');
    });
    held[0]?.();
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(mailBody()).toContain('두 번째 수정');
    expect(mailBody()).not.toContain('첫 번째 수정');
  });

  it('저장하지 않은 수정이 있으면 테스트 발송을 막고 이유를 버튼에 잇는다', async () => {
    const { start, drafts } = open(`${PATH}?step=text`);
    const backend = start((given) => {
      given.write();
    });
    await heading('통지문 작성');
    const test = await screen.findByRole('button', { name: '나에게 테스트 발송' });
    const reason = () =>
      document.getElementById(test.getAttribute('aria-describedby') ?? '')?.textContent;
    type(field('closing'), '수정');
    expect(test.getAttribute('aria-disabled')).toBe('true');
    expect(reason()).toBe('수정한 내용을 저장한 뒤에 테스트 발송을 할 수 있습니다.');
    fireEvent.click(test);
    expect(backend.count(drafts.keys.TEST_SEND)).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(test.getAttribute('aria-disabled')).toBeNull();
    });
    expect(reason()).toContain('manager@example.org');
    fireEvent.click(test);
    expect(await screen.findByText(/테스트 이메일을 보냈습니다/)).toBeDefined();
    expect(backend.bodyOf(drafts.keys.TEST_SEND)).toEqual({
      variant: 'ALL',
      locale: 'ko',
      version: 3,
    });
  });

  it('확인된 이메일이 없는 관리자는 테스트 발송을 할 수 없고 내 계정으로 안내받는다', async () => {
    const { start } = open(`${PATH}?step=text`, incident(), {
      admin: me({ emailVerified: false }),
    });
    start((drafts) => {
      drafts.write();
    });
    await heading('통지문 작성');
    const test = await screen.findByRole('button', { name: '나에게 테스트 발송' });
    expect(test.getAttribute('aria-disabled')).toBe('true');
    expect(screen.getByRole('link', { name: '내 계정으로 이동' })).toBeDefined();
  });

  it('다른 곳에서 먼저 고쳤으면(409) 입력한 글을 남긴 채 알리고, 최신 통지문을 불러온 뒤 저장한다', async () => {
    const { start, drafts } = open(`${PATH}?step=text`);
    const backend = start((given) => {
      given.write();
    });
    await heading('통지문 작성');
    type(field('closing'), '내가 쓴 맺음말');
    drafts.change('texts', {
      variant: 'ALL',
      locale: 'ko',
      blocks: { intro: '다른 관리자의 머리말' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(
      await screen.findByText(/다른 창이나 다른 관리자가 통지문을 수정했습니다/),
    ).toBeDefined();
    expect(field('closing').value).toBe('내가 쓴 맺음말');

    fireEvent.click(screen.getByRole('button', { name: '최신 통지문 불러오기' }));
    await waitFor(() => {
      expect(field('intro').value).toBe('다른 관리자의 머리말');
    });
    expect(field('closing').value).toBe('내가 쓴 맺음말');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(drafts.keys.TEXTS)).toBe(2);
    });
    expect(await screen.findByText('통지문을 저장했습니다.')).toBeDefined();
  });

  it('서버가 칸에 단 오류를 그 칸에 보이고 초점을 옮긴다', async () => {
    const { start } = open(`${PATH}?step=text`);
    start((drafts) => {
      drafts.write();
    });
    await heading('통지문 작성');
    type(field('closing'), '자세한 내용: https://example.org');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(await block('closing').findByText(/링크를 넣을 수 없습니다/)).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(field('closing'));
    });
  });

  it('홈페이지 게시문은 만들기 전에는 없고, 만들면 따로 고친다. 이메일 통지문이 바뀌면 알린다', async () => {
    const { start, drafts } = open(`${PATH}?step=text&tab=POSTING`);
    const backend = start((given) => {
      given.write();
    });
    await heading('통지문 작성');
    fireEvent.click(await screen.findByRole('button', { name: '홈페이지 게시문 만들기' }));
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-draft-variant="POSTING"]')).not.toBeNull();
      expect(document.querySelector('[data-kasl-draft-block="leakedItems"]')).not.toBeNull();
    });
    expect(backend.count(drafts.keys.POSTING)).toBe(1);
    // 게시문은 메일로 나가지 않는다: 테스트 발송이 없고 복사가 있다
    expect(screen.queryByRole('button', { name: /테스트 발송/ })).toBeNull();
    expect(screen.getByRole('button', { name: '게시문 복사' })).toBeDefined();
  });
});

describe('사고와 어긋난 통지문', () => {
  it('종결한 사고의 통지문은 고칠 수 없다고 알린다', async () => {
    const { start } = open(PATH, incident({ status: 'CLOSED' }));
    start();
    await heading('통지문 작성');
    expect(screen.getByText(/종결한 사고의 통지문은 수정할 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '다음: 통지문 확인' })).toBeNull();
  });

  it('통지문이 없으면 메일 경로는 보내기 대신 통지문 작성으로 안내한다', async () => {
    const current = incident();
    const drafts = noticeDrafts(() => current);
    const backend = createBackend({
      [ME]: () =>
        json(200, me({ superAdminFeatures: [{ key: 'privacy-incidents', label: '유출 사고' }] })),
      [INCIDENT]: () => json(200, current),
      'GET /api/admin/privacy-incidents/channels/form-mail/forms': () => json(200, []),
      ...drafts.routes,
    });
    mountApp(backend.client, '/privacy-incidents/7/form-notices');
    await heading('폼 제출자에게 이메일 통지');
    expect(await screen.findByRole('link', { name: '통지문 작성' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '통지 보내기' })).toBeNull();
  });

  const SEND = 'POST /api/admin/privacy-incidents/7/form-notices';
  /** 폼 제출자에게 보내는 화면을 열어 대상을 고른다. `count`는 부를 때마다 지금 받는 사람의 수다 */
  const withSkipped = (
    notice: ChannelNoticePreview | null,
    withoutPreviousCount: number,
    alreadyNoticedCount: number,
    forgottenFailureCount: number,
  ) =>
    notice === null
      ? null
      : { ...notice, withoutPreviousCount, alreadyNoticedCount, forgottenFailureCount };

  async function openForm(
    current: PrivacyIncident,
    drafts: ReturnType<typeof noticeDrafts>,
    send: () => Response,
    count: () => number = () => 2,
    withoutPreviousCount = 0,
    alreadyNoticedCount = 0,
    forgottenFailureCount = 0,
  ) {
    const backend = createBackend({
      [ME]: () =>
        json(200, me({ superAdminFeatures: [{ key: 'privacy-incidents', label: '유출 사고' }] })),
      [INCIDENT]: () => json(200, current),
      'GET /api/admin/privacy-incidents/channels/form-mail/forms': () =>
        json(200, [
          {
            key: 'contact',
            label: '문의하기',
            emailFields: [{ name: 'email', label: '이메일' }],
            fixedField: 'email',
          },
        ]),
      [`${SEND}/preview`]: () =>
        json(200, {
          submissionCount: count(),
          mailCount: count(),
          unknownContactCount: 0,
          postingMinimumDays: 30,
          notice: withSkipped(
            drafts.channel('FORM_SUBMITTERS', count()),
            withoutPreviousCount,
            alreadyNoticedCount,
            forgottenFailureCount,
          ),
        }),
      ...drafts.routes,
      [SEND]: send,
    });
    mountApp(backend.client, '/privacy-incidents/7/form-notices');
    await heading('폼 제출자에게 이메일 통지');
    fireEvent.click(await screen.findByRole('checkbox', { name: '문의하기' }));
    type(screen.getByLabelText(/^시작 날짜/, { selector: 'input' }), '2020-02-01');
    type(screen.getByLabelText(/^끝 날짜/, { selector: 'input' }), '2020-02-29');
    return backend;
  }

  it('확인하는 사이에 통지문이 바뀌면(409) 보내지 않았다고 알리고 미리보기를 새로 받는다', async () => {
    const current = incident();
    const drafts = noticeDrafts(() => current);
    drafts.write();
    const backend = await openForm(current, drafts, () => problem(409, 'preview-stale'));
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    drafts.change('texts', { variant: 'ALL', locale: 'ko', blocks: { closing: '바뀐 맺음말' } });
    fireEvent.click(confirm.getByRole('checkbox'));
    fireEvent.click(confirm.getByRole('button', { name: '2명에게 전송' }));

    expect(await screen.findByText(/이메일이 전송되지 않았습니다/)).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(mailBody()).toContain('바뀐 맺음말');
    expect(backend.count(SEND)).toBe(1);
  });

  it('확인하는 사이에 받는 사람이 늘면(409) 보내지 않았다고 알리고 새 수로 다시 확인받는다', async () => {
    const current = incident();
    const drafts = noticeDrafts(() => current);
    drafts.write();
    let people = 2;
    const backend = await openForm(
      current,
      drafts,
      () =>
        people === 2
          ? problem(500, 'server-error')
          : backend.count(SEND) === 1
            ? problem(409, 'recipients-changed')
            : json(200, incident({ notices: [mailNotice({ recipientCount: 3 })] })),
      () => people,
    );
    const confirmed = async (count: number) => {
      fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
      const confirm = within(await screen.findByRole('alertdialog'));
      people = 3;
      fireEvent.click(confirm.getByRole('checkbox'));
      fireEvent.click(confirm.getByRole('button', { name: `${String(count)}명에게 전송` }));
    };
    await confirmed(2);
    expect(
      await screen.findByText(/받는 사람의 수가 변경되어 이메일이 전송되지 않았습니다/),
    ).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(screen.getByText(/^받는 사람은 3명입니다/)).toBeDefined();
    expect(backend.bodyOf(SEND)).toMatchObject({ expectedCounts: [{ locale: 'ko', count: 2 }] });

    await confirmed(3);
    // 성공 알림의 수는 화면이 센 것이 아니라 기록된 통지의 수다
    expect(await screen.findByText(/^3명에게 보낼 이메일의 전송을 시작했습니다/)).toBeDefined();
    expect(backend.bodyOf(SEND)).toMatchObject({ expectedCounts: [{ locale: 'ko', count: 3 }] });
  });

  it('사고의 종류가 바뀐 통지문은 보낼 수 없고, 지금 사고에 맞는 통지문 작성으로 안내한다', async () => {
    const current = incident({ kind: 'POSSIBILITY' });
    const drafts = noticeDrafts(() => current);
    drafts.write();
    current.kind = 'BREACH';
    const backend = await openForm(current, drafts, () => problem(500, 'server-error'));
    const send = screen.getByRole('button', { name: '통지 보내기' });
    expect(send.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(send);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(backend.count(SEND)).toBe(0);
    expect(
      screen.getByRole('link', { name: '지금 사고에 맞는 통지문 작성' }).getAttribute('href'),
    ).toContain('/privacy-incidents/7/notice-draft?next=1');
  });

  it('앞선 통지에 이어지는 통지는 기본으로 그 통지의 대상이었던 사람에게만 보내고, 바꾸면 미리보기를 다시 받게 한다', async () => {
    const current = incident({ kind: 'POSSIBILITY' });
    const drafts = noticeDrafts(() => current);
    drafts.write();
    current.notices = [mailNotice({ kind: 'POSSIBILITY' })];
    drafts.change('start', { kind: 'NOT_LEAKED', purpose: null });
    const backend = await openForm(current, drafts, () => problem(500, 'server-error'));
    const only = await screen.findByRole<HTMLInputElement>('checkbox', {
      name: /^앞선 이메일 통지의 대상이었던 사람에게만 보내기/,
    });
    expect(only.checked).toBe(true);
    const preview = screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' });
    fireEvent.click(preview);
    expect(await screen.findByText(/^받는 사람은 2명입니다/)).toBeDefined();
    expect(backend.bodyOf(`${SEND}/preview`)).toMatchObject({ previousNoticeOnly: true });

    fireEvent.click(only);
    expect(screen.queryByText(/^받는 사람은 2명입니다/)).toBeNull();
    fireEvent.click(preview);
    expect(await screen.findByText(/^받는 사람은 2명입니다/)).toBeDefined();
    expect(backend.bodyOf(`${SEND}/preview`)).toMatchObject({ previousNoticeOnly: false });
  });

  it('앞선 통지의 대상이었던 사람에게만 보내서 빠진 사람이 있으면 몇 명이 왜 빠졌고 무엇을 하는지 미리보기와 확인 창에서 알린다', async () => {
    const current = incident({ kind: 'POSSIBILITY' });
    const drafts = noticeDrafts(() => current);
    drafts.write();
    current.notices = [mailNotice({ kind: 'POSSIBILITY' })];
    current.kind = 'BREACH';
    drafts.change('start', { kind: 'BREACH', purpose: null });
    drafts.change('answers', { answers: FULL_ANSWERS });
    await openForm(
      current,
      drafts,
      () => problem(500, 'server-error'),
      () => 2,
      1,
    );
    fireEvent.click(await screen.findByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    const said =
      /^유출 가능성 통지의 이메일이 전송되지 않은 1명은 받는 사람에서 제외했습니다\. "앞선 이메일 통지의 대상이었던 사람에게만 보내기"를 선택했기 때문입니다\. 이 가운데 개인정보가 유출된 사람이 있으면 선택을 해제하고/;
    expect(confirm.getByText(said)).toBeDefined();
    expect(screen.getAllByText(said)).toHaveLength(2);
  });

  it('유출되지 않음 통지를 이미 받아 빠진 사람이 있으면 몇 명이 왜 빠졌는지 미리보기와 확인 창에서 알린다', async () => {
    const current = incident({ kind: 'POSSIBILITY' });
    const drafts = noticeDrafts(() => current);
    drafts.write();
    current.notices = [mailNotice({ kind: 'POSSIBILITY' })];
    drafts.change('start', { kind: 'NOT_LEAKED', purpose: null });
    await openForm(
      current,
      drafts,
      () => problem(500, 'server-error'),
      () => 2,
      0,
      3,
    );
    fireEvent.click(await screen.findByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    const said =
      /^유출되지 않음 통지의 이메일을 이미 전송했거나 전송 중인 3명은 받는 사람에서 제외했습니다\. 같은 결과를 두 번 알리지 않기 위해서입니다\. .*"유출 통지"나 "추가 통지\(앞선 통지의 정정\)"를 보내/;
    expect(confirm.getByText(said)).toBeDefined();
    expect(screen.getAllByText(said)).toHaveLength(2);
  });

  it('앞서 보낸 이메일이 실패했는데 누구인지 알 수 없으면 이미 받았다고 하지 않고 직접 알리게 한다', async () => {
    const current = incident({ kind: 'POSSIBILITY' });
    const drafts = noticeDrafts(() => current);
    drafts.write();
    current.notices = [mailNotice({ kind: 'POSSIBILITY' })];
    drafts.change('start', { kind: 'NOT_LEAKED', purpose: null });
    await openForm(
      current,
      drafts,
      () => problem(500, 'server-error'),
      () => 2,
      0,
      3,
      1,
    );
    fireEvent.click(await screen.findByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    expect(
      confirm.getByText(
        /이미 보낸 3명은 받는 사람에서 제외했습니다\. 앞서 보낸 이메일 가운데 1통은 전송하지 못했지만/,
      ),
    ).toBeDefined();
    expect(screen.queryByText(/이미 전송했거나 전송 중인 3명은/)).toBeNull();
  });

  it('사고 기록이 바뀌어 새 초안과 다른 칸이 있으면 막지 않고 미리보기와 확인 창에서 알린다', async () => {
    const current = incident();
    const drafts = noticeDrafts(() => current);
    drafts.write();
    current.knownAt = '2020-03-02T00:00:00Z';
    await openForm(current, drafts, () => problem(500, 'server-error'));
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    expect(
      confirm.getByText(/새 초안과 내용이 다른 항목이 있습니다: 유출된 시점과 경위\./),
    ).toBeDefined();
    expect(confirm.getByRole('button', { name: '2명에게 전송' })).toBeDefined();
  });
});
