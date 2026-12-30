// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MEMBER_ADMIN_MENU } from '../src/admin/auth/LoginPage.tsx';
import { koAdmin as ko } from '../src/admin/messages/ko.ts';
import { REPORTS_ADMIN_MENU } from '../src/admin/site/site-api.ts';
import type {
  PolicyDocumentDetail,
  PolicyDocumentSummary,
  PolicyEnforcementView,
  PolicyEnforceQuestion,
  PolicyFactView,
} from '../src/api/types.ts';
import {
  ME,
  asksBeforeUnload,
  createBackend,
  heading,
  json,
  leavingIsAsked,
  me,
  mountApp,
  problem,
} from './admin-fixtures.tsx';
import { rendered } from '../styleguide/rendered-html.ts';

const DOCUMENT = 'GET /api/admin/policy-documents/9';
const VIEW = 'GET /api/admin/policy-documents/9/enforcement';
const ENFORCE = 'POST /api/admin/policy-documents/9/enforce';
const listOf = (kind: string) => `GET /api/admin/policy-documents?page=1&size=20&kind=${kind}`;
const PRIVACY_TITLE = '개인정보 처리방침 버전 3 시행';
const READ = /^본문을 읽었고/;

const member = {
  routes: [{ path: '/members', page: () => null, title: '회원', menu: MEMBER_ADMIN_MENU }],
};

/** 오늘부터 며칠 뒤의 한국 날짜 */
const day = (days: number) =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(
    Date.now() + days * 86_400_000,
  );

const question = (
  id: string,
  type: PolicyEnforceQuestion['type'],
  overrides: Partial<PolicyEnforceQuestion> = {},
): PolicyEnforceQuestion => ({
  id,
  type,
  options: ['CONFIRMED'],
  item: null,
  reason: null,
  details: [],
  facts: [],
  ...overrides,
});

const view = (overrides: Partial<PolicyEnforcementView> = {}): PolicyEnforcementView => ({
  id: 9,
  kind: 'PRIVACY_POLICY',
  version: 3,
  lockVersion: 4,
  renderedHtml: rendered('<h2>처리 목적</h2><p>데모재단은 문의에 답합니다.</p>'),
  previousVersion: null,
  replacesCurrent: false,
  termsAudience: null,
  blockers: [],
  items: [
    { id: 'privacy-purpose', result: 'SAME' },
    { id: 'privacy-third-party', result: 'NOT_APPLICABLE' },
  ],
  processorName: { name: '데모재단', inBody: true },
  questions: [],
  overseas: { answered: true, transfers: [], forms: [] },
  reviewToken: 'token-1',
  recommendedEffectiveDate: day(0),
  adverseEarliestEffectiveDate: null,
  majorRecommendedEffectiveDate: null,
  approvalRequired: false,
  noticeRequired: false,
  ...overrides,
});

const summary = (overrides: Partial<PolicyDocumentSummary> = {}): PolicyDocumentSummary => ({
  id: 9,
  kind: 'PRIVACY_POLICY',
  version: 3,
  status: 'CURRENT',
  effectiveFrom: '2026-08-01T15:00:00Z',
  effectiveTo: null,
  majorChange: false,
  reconsentRequired: false,
  approval: null,
  createdAt: '2026-07-20T01:00:00Z',
  updatedAt: '2026-07-25T01:00:00Z',
  lockVersion: 5,
  readiness: null,
  changedSettings: [],
  ...overrides,
});

const document_ = (overrides: Partial<PolicyDocumentDetail> = {}): PolicyDocumentDetail => ({
  ...summary(),
  bodyHtml: '<h2>처리 목적</h2><p>문의</p>',
  renderedHtml: rendered('<h2>처리 목적</h2><p>문의</p>'),
  placeholders: 0,
  facts: [],
  outdated: false,
  previousVersion: null,
  createdBy: 1,
  processorName: '데모재단',
  processorNameMissing: false,
  missingContacts: [],
  currentProcessorName: '데모재단',
  renameFrom: null,
  composed: true,
  enforcement: null,
  termsAudience: null,
  pending: null,
  ...overrides,
});

const page = (items: PolicyDocumentSummary[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});

/** 시행 화면을 연다. 시행하면 목록이 그 버전을 보인다 */
async function open(
  value: PolicyEnforcementView,
  routes: Parameters<typeof createBackend>[0] = {},
  title: string | RegExp = PRIVACY_TITLE,
) {
  const enforced = document_({ kind: value.kind, version: value.version });
  const backend = createBackend({
    [ME]: () => json(200, me()),
    [VIEW]: () => json(200, value),
    [ENFORCE]: () => json(200, enforced),
    [listOf('PRIVACY_POLICY')]: () => json(200, page([summary()])),
    [listOf('INTERNAL_PLAN')]: () => json(200, page([])),
    [listOf('TERMS')]: () => json(200, page([])),
    ...routes,
  });
  const menu = {
    PRIVACY_POLICY: 'policy-documents',
    CHILD_PRIVACY: 'policy-documents',
    INTERNAL_PLAN: 'internal-plan-documents',
    TERMS: 'terms-documents',
  }[value.kind];
  mountApp(backend.client, `/${menu}/9/enforce`, member);
  await heading(title);
  return backend;
}

const press = (name = '시행') => {
  fireEvent.click(screen.getByRole('button', { name }));
};
const box = (id: string) =>
  document.querySelector<HTMLElement>(`[data-kasl-policy-question="${id}"]`)!;
const result = () => document.querySelector('[data-kasl-policy-enforce-result]')?.textContent;

beforeEach(() => {
  vi.stubGlobal('scrollTo', () => undefined);
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('초안을 시행하는 화면', () => {
  it('저장한 본문과 시스템이 확인한 것을 보이고, 물을 것이 없으면 본문 확인 하나만 받아 시행한 뒤 목록의 그 버전으로 간다', async () => {
    const backend = await open(view());
    expect(screen.getByRole('heading', { level: 2, name: '처리 목적' })).toBeDefined();
    expect(
      screen.getByText('시스템이 필수 항목 2개가 본문에 있는지 모두 확인했습니다.'),
    ).toBeDefined();
    expect(screen.getByText('본문에 개인정보처리자 이름 "데모재단"이 있습니다.')).toBeDefined();
    expect(document.querySelector('[data-kasl-policy-questions-to-check]')).toBeNull();
    // 첫 버전은 중대한 변경인지 묻지 않는다
    expect(screen.queryByRole('checkbox', { name: /중대한 변경/ })).toBeNull();
    expect(result()).toBe(
      '[시행]을 누르면 이 버전이 바로 방문자에게 공개됩니다. 시행한 버전은 수정하거나 삭제할 수 없습니다.',
    );

    press();
    expect(asksBeforeUnload()).toBe(false);
    const read = screen.getByRole('checkbox', { name: READ });
    await waitFor(() => {
      expect(document.activeElement).toBe(read);
    });
    expect(read.getAttribute('aria-invalid')).toBe('true');
    expect(screen.getAllByText('본문을 읽고 확인해 주세요.').length).toBeGreaterThan(0);
    expect(backend.count(ENFORCE)).toBe(0);

    fireEvent.click(read);
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    press();
    await heading('개인정보 처리방침');
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(ENFORCE)).toEqual({
      effectiveDate: day(0),
      lockVersion: 4,
      reviewToken: 'token-1',
      bodyConfirmed: true,
      answers: {},
    });
    const link = await screen.findByRole('link', { name: /^홈페이지에 공개된 문서 보기/ });
    expect(link.getAttribute('href')).toBe('/privacy');
    expect(
      screen.getAllByText(/버전 3을 시행했습니다\. 지금부터 이 버전이 방문자에게/).length,
    ).toBeGreaterThan(0);
    await waitFor(() => {
      expect(document.activeElement?.getAttribute('data-kasl-policy-version')).toBe('9');
    });
  });

  it('먼저 채울 것이 있으면 폼 대신 어디를 채울지와 초안의 그 자리로 가는 링크만 보인다', async () => {
    await open(
      view({
        blockers: [
          {
            type: 'PLACEHOLDERS',
            places: [
              { heading: '처리 목적', count: 2, firstIndex: 0 },
              { heading: '파기 절차', count: 1, firstIndex: 2 },
            ],
          },
        ],
      }),
    );
    const blocked = within(screen.getByRole('region', { name: '먼저 채울 것' }));
    expect(blocked.getByText(/^처리 목적: 작성할 곳 2개/)).toBeDefined();
    expect(
      blocked.getByRole('link', { name: '파기 절차: 초안의 이 자리로 이동' }).getAttribute('href'),
    ).toBe('/manage-7f3a/policy-documents/9?fillIn=2');
    expect(screen.queryByRole('button', { name: '시행' })).toBeNull();
    expect(screen.queryByRole('checkbox')).toBeNull();
  });

  it('국외 이전 질문에 답하지 않았으면 폼 대신 그 질문으로 가는 링크만 보인다', async () => {
    await open(
      view({
        blockers: [{ type: 'OVERSEAS_ANSWERS', places: [] }],
        overseas: { answered: false, transfers: [], forms: [] },
      }),
    );
    const blocked = within(screen.getByRole('region', { name: '먼저 채울 것' }));
    expect(
      blocked.getByRole('link', { name: '국외 이전 질문으로 이동' }).getAttribute('href'),
    ).toBe(
      '/manage-7f3a/policy-documents/questions?kind=PRIVACY_POLICY&draft=9&question=overseas-backup',
    );
    expect(screen.queryByRole('button', { name: '시행' })).toBeNull();
    expect(document.querySelector('[data-kasl-policy-overseas-check]')).toBeNull();
  });

  describe('양식이 방문자에게 안내할 국외 이전', () => {
    const TITLE = '양식이 방문자에게 안내할 국외 이전';
    const overseas: PolicyEnforcementView['overseas'] = {
      answered: true,
      transfers: [
        {
          use: 'mail',
          recipient: 'Example Mail Inc.',
          contact: 'privacy@mail.example',
          country: '미국',
          whenHow: '이메일을 보낼 때마다 전송',
          purpose: '이메일 발송',
          retention: '30일',
        },
      ],
      forms: [
        { name: '문의하기', consent: true },
        { name: '수강 신청', consent: false },
      ],
    };

    it('이전이 없으면 안내와 동의가 나오지 않는다고 알리고, 확인을 더 받지 않는다', async () => {
      await open(view());
      const shown = within(screen.getByRole('region', { name: TITLE }));
      expect(shown.getByText(/국외 이전 안내와 동의가 표시되지 않습니다/)).toBeDefined();
      expect(shown.queryByRole('table')).toBeNull();
      expect(shown.queryByRole('checkbox')).toBeNull();
    });

    it('이전이 있으면 표와 양식마다 동의를 받는지를 보이고, 확인을 더 받지 않는다', async () => {
      await open(view({ overseas }));
      const shown = within(screen.getByRole('region', { name: TITLE }));
      expect(shown.getByRole('table').textContent).toContain(
        'Example Mail Inc. (privacy@mail.example)',
      );
      expect(shown.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
        '문의하기: 방문자에게 안내하고 국외 이전 동의를 받습니다.',
        '수강 신청: 방문자에게 안내만 하고 동의는 받지 않습니다(방문자와의 계약에 필요한 처리).',
      ]);
      expect(shown.queryByRole('checkbox')).toBeNull();
    });

    it('본문의 항목을 직접 고쳤으면 표를 그 질문 안에 두고 표의 내용과 같은지 묻는다', async () => {
      await open(view({ overseas, questions: [question('overseas-match', 'OVERSEAS_MATCH')] }));
      const asked = within(box('overseas-match'));
      expect(asked.getByRole('table')).toBeDefined();
      expect(
        asked.getByRole('checkbox', { name: /본문의 국외 이전 항목이 위 표의 내용과 같습니다/ }),
      ).toBeDefined();
      expect(screen.queryByRole('region', { name: TITLE })).toBeNull();
    });

    it('이전이 없다고 답했는데 본문의 항목을 직접 고쳤으면 그 답과 같은지 묻는다', async () => {
      await open(view({ questions: [question('overseas-match', 'OVERSEAS_MATCH')] }));
      const asked = within(box('overseas-match'));
      expect(asked.queryByRole('table')).toBeNull();
      expect(
        asked.getByRole('checkbox', {
          name: /본문의 국외 이전 항목이 위에 기재된 답변과 같습니다/,
        }),
      ).toBeDefined();
    });
  });

  it('찾지 못한 필수 항목은 근거와 함께 묻고, 다른 곳에 적었거나 해당하지 않는다는 답을 받아야 시행한다', async () => {
    const backend = await open(
      view({
        items: [
          { id: 'privacy-purpose', result: 'SAME' },
          { id: 'privacy-third-party', result: 'ASK' },
        ],
        questions: [
          question('item:privacy-third-party', 'ITEM', {
            item: 'privacy-third-party',
            reason: 'MISSING',
            details: ['제3자 제공'],
            options: ['ELSEWHERE', 'NOT_APPLICABLE'],
          }),
        ],
      }),
    );
    expect(
      screen.getByText(
        '시스템이 필수 항목 2개 가운데 1개가 본문에 있는지 확인했습니다. 나머지 1개는 아래에서 직접 확인해 주세요.',
      ),
    ).toBeDefined();
    const asked = within(box('item:privacy-third-party'));
    expect(asked.getByRole('heading', { name: '개인정보의 제3자 제공에 관한 사항' })).toBeDefined();
    expect(asked.getByText(/시스템이 이 제목의 항목을 본문에서 찾지 못했습니다/)).toBeDefined();
    expect(asked.getByRole('link', { name: /초안 수정$/ }).getAttribute('href')).toBe(
      '/manage-7f3a/policy-documents/9',
    );
    const [elsewhere, none] = asked.getAllByRole<HTMLInputElement>('radio');
    expect([elsewhere?.checked, none?.checked]).toEqual([false, false]);

    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press();
    await waitFor(() => {
      expect(document.activeElement).toBe(elsewhere);
    });
    expect(backend.count(ENFORCE)).toBe(0);

    fireEvent.click(asked.getByRole('radio', { name: '이 사이트는 이 항목에 해당하지 않습니다' }));
    press();
    await waitFor(() => {
      expect(backend.bodyOf(ENFORCE)).toMatchObject({
        answers: { 'item:privacy-third-party': 'NOT_APPLICABLE' },
      });
    });
  });

  it('질문마다 까닭과 볼 자료, 고치러 갈 화면을 보이고, 체크를 해제하면 다시 시행을 막는다', async () => {
    const fact: PolicyFactView = {
      key: 'form.contact.retention',
      label: '"문의" 폼의 보관 기간',
      value: 'P1Y',
      valueLabel: '1년',
      currentValue: 'P2Y',
      currentValueLabel: '2년',
      changed: true,
    };
    const questions = [
      question('processor-name', 'PROCESSOR_NAME', { reason: 'OLD_NAME', details: ['예시재단'] }),
      question('facts', 'FACTS', { facts: [fact] }),
      question('stale', 'STALE', { details: ['처리·보유 기간'] }),
      question('section:제2조(정의)', 'SECTION', { reason: 'NEW', details: ['제2조(정의)'] }),
      question('agency-mismatch', 'AGENCY_MISMATCH'),
    ];
    const backend = await open(view({ questions }));
    expect(screen.getByRole('heading', { level: 2, name: '확인할 것 5개' })).toBeDefined();
    expect(box('processor-name').textContent).toContain('이전 이름 "예시재단"이 남아 있습니다');
    expect(box('facts').textContent).toContain(
      '"문의" 폼의 보관 기간: 초안을 만들 때 1년, 지금 2년',
    );
    expect(within(box('stale')).getByRole('listitem').textContent).toBe('처리·보유 기간');
    expect(box('section:제2조(정의)').textContent).toContain('새로 필요해진 항목인데');
    expect(
      within(box('stale'))
        .getByRole('link', { name: /변경되는 항목만 선택해 반영$/ })
        .getAttribute('href'),
    ).toBe('/manage-7f3a/policy-documents/9/sections');
    const agency = within(box('agency-mismatch'));
    expect(
      agency.getByRole('link', { name: '수탁자 질문으로 가기' }).getAttribute('href'),
    ).toContain('/policy-documents/questions?kind=PRIVACY_POLICY&draft=9&question=trustees');
    expect(
      agency.getByRole('link', { name: '운영 위탁 질문으로 가기' }).getAttribute('href'),
    ).toContain('/internal-plan-documents/questions?question=plan-agency');

    for (const { id } of questions) fireEvent.click(within(box(id)).getByRole('checkbox'));
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    const stale = within(box('stale')).getByRole<HTMLInputElement>('checkbox');
    fireEvent.click(stale);
    expect(stale.checked).toBe(false);
    press();
    await waitFor(() => {
      expect(document.activeElement).toBe(stale);
    });
    expect(backend.count(ENFORCE)).toBe(0);
    fireEvent.click(stale);
    press();
    await waitFor(() => {
      expect(backend.bodyOf(ENFORCE)).toMatchObject({
        answers: Object.fromEntries(questions.map(({ id }) => [id, 'CONFIRMED'])),
      });
    });
  });

  it('확인하는 사이에 본문이나 설정이 달라지면(409) 다시 읽어 답과 본문 확인을 지우고, 시행일과 승인 기록은 남긴다', async () => {
    let reads = 0;
    const sent: unknown[] = [];
    await open(view(), {
      [VIEW]: () => {
        reads += 1;
        return json(
          200,
          reads === 1
            ? view()
            : view({
                lockVersion: 8,
                reviewToken: 'token-2',
                questions: [question('stale', 'STALE', { details: ['처리위탁'] })],
              }),
        );
      },
      [ENFORCE]: (body) => {
        sent.push(body);
        return sent.length === 1
          ? problem(409, 'policy-enforce-review-changed', { detail: '달라졌습니다.' })
          : json(200, document_());
      },
    });
    const date = screen.getByLabelText<HTMLInputElement>(/^시행일/);
    fireEvent.change(date, { target: { value: day(5) } });
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    fireEvent.click(screen.getByRole('checkbox', { name: /승인/ }));
    fireEvent.change(screen.getByLabelText(/^승인자 이름/), { target: { value: '김대표' } });
    fireEvent.change(screen.getByLabelText(/^승인자 직위/), { target: { value: '대표' } });
    press('시행 예약');

    const alert = await screen.findByText(/^확인하는 사이에 다른 관리자가 본문을 수정했거나/);
    await waitFor(() => {
      expect(alert.closest('[role="alert"]')).toBe(document.activeElement);
    });
    expect(screen.getByRole<HTMLInputElement>('checkbox', { name: READ }).checked).toBe(false);
    expect(screen.getByLabelText<HTMLInputElement>(/^시행일/).value).toBe(day(5));
    expect(screen.getByLabelText<HTMLInputElement>(/^승인자 이름/).value).toBe('김대표');

    // 시행되지 않았고 입력이 남았으므로 떠나기 전에 묻는다
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(within(box('stale')).getByRole('checkbox'));
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press('시행 예약');
    await waitFor(() => {
      expect(sent[1]).toMatchObject({
        reviewToken: 'token-2',
        lockVersion: 8,
        answers: { stale: 'CONFIRMED' },
        effectiveDate: day(5),
        approval: { name: '김대표', title: '대표' },
      });
    });
  });

  it('다른 관리자가 먼저 시행한 버전이면 알리고 그 버전의 화면으로 바꾼다. 시행한 버전의 주소로 바로 와도 같다', async () => {
    let reads = 0;
    const notDraft = () => problem(409, 'conflict', { detail: '초안이 아닙니다.' });
    await open(view(), {
      [VIEW]: () => {
        reads += 1;
        return reads === 1 ? json(200, view()) : notDraft();
      },
      [ENFORCE]: notDraft,
      [DOCUMENT]: () => json(200, document_()),
    });
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press();
    await heading('개인정보 처리방침 버전 3');
    expect(
      screen.getAllByText('다른 관리자가 이 버전을 먼저 시행했거나 시행을 예약했습니다.').length,
    ).toBeGreaterThan(0);
  });

  it('서버가 칸의 오류를 주면 그 칸에 보이고 초점을 옮긴다', async () => {
    await open(view(), {
      [ENFORCE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'effectiveDate', message: '시행일은 오늘이거나 뒤여야 합니다.' }],
        }),
    });
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press();
    const date = screen.getByLabelText<HTMLInputElement>(/^시행일/);
    await waitFor(() => {
      expect(document.activeElement).toBe(date);
    });
    expect(screen.getAllByText('시행일은 오늘이거나 뒤여야 합니다.').length).toBeGreaterThan(0);
  });

  it('시행 중인 처리방침을 바꾸면 중대한 변경인지 묻고, 표시하면 권장 시행일과 이르게 시행하는 사유의 기준이 30일이 된다', async () => {
    const backend = await open(
      view({
        previousVersion: 2,
        replacesCurrent: true,
        recommendedEffectiveDate: day(7),
        majorRecommendedEffectiveDate: day(30),
      }),
    );
    expect(screen.getByRole('link', { name: '버전 2와 비교' }).getAttribute('href')).toBe(
      '/manage-7f3a/policy-documents/9/comparison',
    );
    const date = screen.getByLabelText<HTMLInputElement>(/^시행일/);
    expect(date.value).toBe(day(7));
    expect(screen.queryByRole('checkbox', { name: /동의를 다시/ })).toBeNull();
    const major = screen.getByRole('checkbox', { name: /^이 버전에는 중대한 변경이 있습니다/ });
    fireEvent.click(major);
    expect(date.value).toBe(day(30));
    fireEvent.click(screen.getByRole('checkbox', { name: /동의를 다시/ }));
    expect(result()).toMatch(/^\[시행 예약\]을 누르면 방문자에게 .+에 시행한다고 미리 알리고/);

    fireEvent.change(date, { target: { value: day(10) } });
    const reason = screen.getByLabelText(/^권장보다 이르게 시행하는 사유/);
    fireEvent.change(reason, { target: { value: '법령 개정' } });
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press('시행 예약');
    await waitFor(() => {
      expect(backend.bodyOf(ENFORCE)).toMatchObject({
        majorChange: true,
        reconsentRequired: true,
        effectiveDate: day(10),
        earlyReason: '법령 개정',
      });
    });
  });

  it('내부 관리계획은 승인 기록을 꼭 받고, 방문자가 아니라 관리자가 읽게 된다고 알린다', async () => {
    const backend = await open(
      view({
        kind: 'INTERNAL_PLAN',
        version: 1,
        items: [{ id: 'plan-1', result: 'SAME' }],
        approvalRequired: true,
      }),
      {},
      '내부 관리계획 버전 1 시행',
    );
    expect(result()).toMatch(
      /모든 관리자가 바로 이 버전을 읽을 수 있습니다\. 방문자에게는 공개하지/,
    );
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press();
    const name = screen.getByLabelText(/^승인자 이름/);
    await waitFor(() => {
      expect(document.activeElement).toBe(name);
    });
    expect(backend.count(ENFORCE)).toBe(0);
  });

  it('아동용 안내에는 법령이 정한 필수 항목이 없다는 것과 처리자 이름만 보인다', async () => {
    await open(
      view({ kind: 'CHILD_PRIVACY', version: 1, items: [] }),
      {},
      '아동용 개인정보 안내 버전 1 시행',
    );
    const checks = within(screen.getByRole('region', { name: '시스템이 확인한 것' }));
    expect(
      checks.getByText(/^아동용 개인정보 안내에는 법령이 정한 필수 항목이 없어/),
    ).toBeDefined();
    expect(checks.getByText(/"데모재단"이 있습니다/)).toBeDefined();
    expect(document.querySelector('[data-kasl-policy-item-results]')).toBeNull();
  });
});

describe('이용약관을 시행하는 화면', () => {
  const terms = (overrides: Partial<PolicyEnforcementView> = {}) =>
    view({
      kind: 'TERMS',
      version: 2,
      termsAudience: 'MEMBERS',
      previousVersion: 1,
      replacesCurrent: true,
      items: [{ id: 'terms-measures', result: 'KEPT' }],
      recommendedEffectiveDate: day(7),
      adverseEarliestEffectiveDate: day(30),
      ...overrides,
    });
  const TITLE = '이용약관 버전 2 시행';
  const openTerms = async (overrides: Partial<PolicyEnforcementView> = {}) => {
    const backend = await open(terms(overrides), {}, TITLE);
    const asked = screen.getByRole('radiogroup', { name: /불리한 변경이 있습니까/ });
    const date = screen.getByLabelText<HTMLInputElement>(/^시행일/);
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    return { backend, asked, date };
  };

  it('파는 사이트의 약관은 불리하지 않은 변경도 7일보다 이르게 정할 수 없고, 방문자에게 보일 바꾸는 이유를 꼭 받는다', async () => {
    const { backend, asked, date } = await openTerms({ noticeRequired: true });
    fireEvent.click(within(asked).getByRole('radio', { name: /^아니요/ }));
    expect([date.value, date.min]).toEqual([day(7), day(7)]);

    fireEvent.change(date, { target: { value: day(6) } });
    press('시행 예약');
    const reason = screen.getByLabelText(/^약관을 변경하는 이유/);
    await waitFor(() => {
      expect(document.activeElement).toBe(reason);
    });
    expect(screen.getAllByText(/^약관의 변경은 시행일 7일 전부터 .+ 정해 주세요\.$/)).not.toEqual(
      [],
    );
    expect(screen.queryByLabelText(/^권장보다 이르게 시행하는 사유/)).toBeNull();
    expect(backend.count(ENFORCE)).toBe(0);

    fireEvent.change(reason, { target: { value: ' 청약철회 기간을 늘립니다. ' } });
    fireEvent.change(date, { target: { value: day(7) } });
    press('시행 예약');
    await waitFor(() => {
      expect(backend.bodyOf(ENFORCE)).toMatchObject({
        adverseChange: false,
        effectiveDate: day(7),
        changeReason: '청약철회 기간을 늘립니다.',
      });
    });
  });

  it('회원이나 신고 모듈의 화면을 등록한 앱에만 있고, 굵은 표시와 직접 고친 조항을 확인받는다', async () => {
    const backend = await open(
      terms({
        previousVersion: null,
        replacesCurrent: false,
        recommendedEffectiveDate: day(0),
        adverseEarliestEffectiveDate: null,
        items: [
          { id: 'terms-measures', result: 'KEPT' },
          { id: 'terms-important', result: 'ASK' },
          { id: 'terms-no-deemed-consent', result: 'ASK' },
        ],
        questions: [
          question('item:terms-important', 'ITEM', {
            item: 'terms-important',
            reason: 'NOT_EMPHASIZED',
            details: ['제9조(이용 제한)'],
          }),
          question('item:terms-no-deemed-consent', 'ITEM', {
            item: 'terms-no-deemed-consent',
            reason: 'EDITED',
            details: ['제2조(용어)'],
          }),
          question('guest-section', 'GUEST_SECTION', { details: ['제18조(비회원이 쓴 댓글)'] }),
        ],
      }),
      {},
      TITLE,
    );
    const nav = await screen.findByRole('navigation', { name: '관리자 메뉴' });
    expect(within(nav).getByRole('link', { name: '이용약관' }).getAttribute('aria-current')).toBe(
      'page',
    );
    expect(box('item:terms-important').textContent).toContain('제9조(이용 제한)');
    expect(box('item:terms-no-deemed-consent').textContent).toContain('제2조(용어)');
    expect(box('guest-section').textContent).toContain('비회원의 댓글을 받기 시작합니다');
    expect(result()).toMatch(/그때부터 회원으로 가입하는 사람에게 이 약관의 동의를 받습니다/);
    for (const id of ['item:terms-important', 'item:terms-no-deemed-consent', 'guest-section']) {
      fireEvent.click(within(box(id)).getByRole('checkbox'));
    }
    fireEvent.click(screen.getByRole('checkbox', { name: READ }));
    press();
    await waitFor(() => {
      expect(backend.bodyOf(ENFORCE)).toMatchObject({
        answers: {
          'item:terms-important': 'CONFIRMED',
          'item:terms-no-deemed-consent': 'CONFIRMED',
          'guest-section': 'CONFIRMED',
        },
      });
    });

    // 둘 다 없는 앱에는 메뉴도 화면도 없다
    cleanup();
    mountApp(backend.client, '/terms-documents/9/enforce');
    await heading('페이지를 찾을 수 없습니다');
  });

  it('불리한 변경인지 미리 고른 답이 없고, 답하지 않으면 시행하지 않고 그 질문으로 간다', async () => {
    const { backend, asked, date } = await openTerms();
    for (const radio of within(asked).getAllByRole<HTMLInputElement>('radio')) {
      expect(radio.checked).toBe(false);
    }
    expect(date.value).toBe('');
    press();
    expect(
      (await screen.findAllByText('회원에게 불리한 변경이 있는지 선택해 주세요.')).length,
    ).toBeGreaterThan(0);
    expect(asked.contains(document.activeElement)).toBe(true);
    expect(backend.count(ENFORCE)).toBe(0);
  });

  it.each([
    ['예', 30, true],
    ['아니요', 7, false],
  ] as const)(
    '"%s"를 선택하면 %d일 뒤를 시행일로 채우고 답을 함께 보낸다',
    async (answer, days, adverseChange) => {
      const { backend, asked, date } = await openTerms();
      fireEvent.click(within(asked).getByRole('radio', { name: new RegExp(`^${answer}`) }));
      expect(date.value).toBe(day(days));
      press('시행 예약');
      await waitFor(() => {
        expect(backend.bodyOf(ENFORCE)).toMatchObject({
          adverseChange,
          effectiveDate: day(days),
        });
      });
    },
  );

  it('"아니요"면 권장보다 이른 날도 사유를 적고 정할 수 있다', async () => {
    const { asked, date } = await openTerms();
    fireEvent.click(within(asked).getByRole('radio', { name: /^아니요/ }));
    expect(screen.queryByLabelText(/^권장보다 이르게 시행하는 사유/)).toBeNull();
    fireEvent.change(date, { target: { value: day(3) } });
    expect(
      screen.getByText(/^이용약관을 변경할 때는 7일 전에 이용약관 화면에 예고하기를 권장합니다/),
    ).toBeDefined();
    expect(screen.getByLabelText(/^권장보다 이르게 시행하는 사유/)).toBeDefined();
  });

  it('"예"면 가장 이른 날이 30일 뒤이고, 직접 정한 날이 그보다 이르면 사유를 묻지 않고 시행일의 오류로 막는다', async () => {
    const { backend, asked, date } = await openTerms();
    fireEvent.click(within(asked).getByRole('radio', { name: /^아니요/ }));
    fireEvent.change(date, { target: { value: day(29) } });
    fireEvent.click(within(asked).getByRole('radio', { name: /^예/ }));
    expect(date.value).toBe(day(29));
    expect(date.min).toBe(day(30));
    expect(screen.queryByLabelText(/^권장보다 이르게 시행하는 사유/)).toBeNull();
    press('시행 예약');
    await waitFor(() => {
      expect(document.activeElement).toBe(date);
    });
    expect(date.getAttribute('aria-invalid')).toBe('true');
    expect(
      screen.getAllByText(
        /회원에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을/,
      ).length,
    ).toBeGreaterThan(0);
    expect(backend.count(ENFORCE)).toBe(0);
  });

  it('회원이 없는 사이트는 작성자에게 불리한 변경인지 묻고, 다시 동의를 말하지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [VIEW]: () =>
        json(
          200,
          terms({
            termsAudience: 'GUESTS',
            items: [{ id: 'terms-guest-important', result: 'ASK' }],
            questions: [
              question('item:terms-guest-important', 'ITEM', {
                item: 'terms-guest-important',
                reason: 'NOT_EMPHASIZED',
                details: ['제5조'],
              }),
            ],
          }),
        ),
    });
    mountApp(backend.client, '/terms-documents/9/enforce', {
      routes: [{ path: '/reports', page: () => null, title: '신고', menu: REPORTS_ADMIN_MENU }],
    });
    await heading(TITLE);
    const asked = screen.getByRole('radiogroup', { name: /^작성자에게 불리한 변경이 있습니까/ });
    expect(asked.textContent).not.toContain('회원');
    expect(document.body.textContent).not.toContain('다시 동의');
    expect(
      within(box('item:terms-guest-important')).getByRole('checkbox', {
        name: /^글을 작성하는 사람에게 중요한 내용을/,
      }),
    ).toBeDefined();
    fireEvent.click(within(asked).getByRole('radio', { name: /^예/ }));
    expect(screen.getByLabelText<HTMLInputElement>(/^시행일/).value).toBe(day(30));
    expect(result()).toMatch(/그날 0시부터 게시물을 등록하는 방문자에게 적용합니다/);
  });

  it('회원도 게시물도 없이 파는 사이트는 구매자에게 불리한 변경인지 묻고, 신고 모듈이 없어도 이용약관 메뉴가 있다', async () => {
    const backend = createBackend({
      [ME]: () =>
        json(200, me({ superAdminFeatures: [{ key: 'business-info', label: '사업자 정보' }] })),
      [VIEW]: () =>
        json(
          200,
          terms({
            termsAudience: 'BUYERS',
            items: [{ id: 'terms-buyer-important', result: 'ASK' }],
            questions: [
              question('item:terms-buyer-important', 'ITEM', {
                item: 'terms-buyer-important',
                reason: 'NOT_EMPHASIZED',
                details: ['제9조'],
              }),
            ],
          }),
        ),
    });
    mountApp(backend.client, '/terms-documents/9/enforce');
    await heading(TITLE);
    const asked = screen.getByRole('radiogroup', { name: /^구매자에게 불리한 변경이 있습니까/ });
    // 알림 영역에는 앞 테스트가 읽어 준 글이 남아 있어 본문만 본다
    expect(screen.getByRole('main').textContent).not.toMatch(/다시 동의|작성자|회원/);
    expect(
      within(box('item:terms-buyer-important')).getByRole('checkbox', {
        name: /^구매자에게 중요한 내용을/,
      }),
    ).toBeDefined();
    fireEvent.click(within(asked).getByRole('radio', { name: /^예/ }));
    expect(screen.getByLabelText<HTMLInputElement>(/^시행일/).value).toBe(day(30));
    expect(result()).toMatch(/그날 0시부터 상품을 주문하는 구매자에게 적용합니다/);
    const nav = await screen.findByRole('navigation', { name: '관리자 메뉴' });
    expect(within(nav).getByRole('link', { name: '이용약관' })).toBeDefined();
  });
});

describe('문서 목록의 초안', () => {
  const list = async (draft: Partial<PolicyDocumentSummary>) => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [listOf('PRIVACY_POLICY')]: () =>
        json(200, page([summary({ status: 'DRAFT', effectiveFrom: null, ...draft })])),
      [listOf('INTERNAL_PLAN')]: () => json(200, page([])),
    });
    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    await screen.findByText('버전 3의 초안이 있습니다.', { exact: false });
    return within(document.querySelector<HTMLElement>('[data-kasl-policy-draft-actions]')!);
  };

  it('채울 곳이 남았으면 몇 곳인지 알리고, 채웠으면 시행할 수 있다고 알린다. [수정]과 [시행]은 늘 있다', async () => {
    const waiting = await list({ readiness: { blockers: ['PLACEHOLDERS'], placeholders: 4 } });
    expect(waiting.getByText('작성할 곳 4개 남음')).toBeDefined();
    expect(
      waiting
        .getByRole('link', { name: '개인정보 처리방침 버전 3 초안 수정' })
        .getAttribute('href'),
    ).toBe('/manage-7f3a/policy-documents/9');
    expect(
      waiting.getByRole('link', { name: '개인정보 처리방침 버전 3 시행' }).getAttribute('href'),
    ).toBe('/manage-7f3a/policy-documents/9/enforce');

    cleanup();
    const ready = await list({ readiness: { blockers: [], placeholders: 0 } });
    expect(ready.getByText('시행할 수 있음')).toBeDefined();
  });
});

describe('초안을 고치는 화면', () => {
  it('시행하는 칸이 없고, 저장한 초안이면 아직 공개되지 않은 것과 목록에서 시행하는 것을 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [DOCUMENT]: () =>
        json(200, document_({ status: 'DRAFT', effectiveFrom: null, placeholders: 2 })),
    });
    mountApp(backend.client, '/policy-documents/9');
    await heading('개인정보 처리방침 버전 3');
    const saved = document.querySelector<HTMLElement>('[data-kasl-policy-saved]')!;
    expect(saved.textContent).toContain(
      '아직 방문자에게 공개되지 않았습니다. "[작성 필요]" 2곳을 채운 뒤 문서 목록에서 [시행]을 눌러 주세요.',
    );
    expect(within(saved).getByRole('link', { name: '문서 목록으로' }).getAttribute('href')).toBe(
      '/manage-7f3a/policy-documents',
    );
    expect(screen.getByRole('button', { name: '저장' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '시행' })).toBeNull();
    expect(screen.queryByLabelText(/^시행일/)).toBeNull();
    expect(screen.queryByText(/중대한 변경/)).toBeNull();
  });
});

describe('이용약관의 문서 목록', () => {
  it('처리자 이름이나 사이트 이름이 비었으면 도우미를 열기 전에 그 설정부터 채우라고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [listOf('TERMS')]: () => json(200, page([])),
      'GET /api/admin/policy-questions/missing?kind=TERMS': () =>
        json(200, { questions: [], settings: ['PROCESSOR_NAME'] }),
    });
    mountApp(backend.client, '/terms-documents', member);
    await heading('이용약관');
    const first = await waitFor(() => {
      const found = document.querySelector('[data-kasl-terms-settings-first]');
      expect(found).not.toBeNull();
      return found!;
    });
    expect(first.textContent).toMatch(/^초안을 만들기 전에 사이트 설정에서 .+ 먼저 입력해 주세요/);
  });
});

describe('필수 항목의 문구', () => {
  /** 서버가 해당하지 않는다고 판정하지 않는 조건부 항목(`PolicyTemplates.applicability`): 가명정보는 모르고, 자동 수집 장치는 늘 해당한다 */
  const NEVER_EXCLUDED = new Set(['privacy-pseudonymized', 'privacy-auto-collection']);

  it('서버가 판정하는 항목마다 이름·조문·요구하는 것이 있고, 조건부 항목에는 해당하지 않는 근거가 있다', () => {
    const source = readFileSync(
      path.resolve(
        import.meta.dirname,
        '../../../../backend/kasl-core/src/main/java/dev/isaacwell/kasl/policy/internal/PolicyChecklist.java',
      ),
      'utf8',
    );
    const constants = new Map(
      [...source.matchAll(/String (\w+) = "([a-z-]+)"/gu)].map((found) => [found[1], found[2]]),
    );
    const items = [...source.matchAll(/new Item\((?:"([a-z-]+)"|Item\.(\w+)), (true|false)/gu)].map(
      (found) => ({
        id: found[1] ?? constants.get(found[2]) ?? '',
        conditional: found[3] === 'true',
      }),
    );
    for (let number = 1; number <= 18; number += 1) {
      items.push({ id: `plan-${String(number)}`, conditional: false });
    }
    expect(items.length).toBeGreaterThan(36);
    const missing = items.flatMap(({ id, conditional }) =>
      [
        `kasl.policy.checklist.item.${id}`,
        `kasl.policy.checklist.item.${id}.article`,
        `kasl.policy.checklist.item.${id}.summary`,
        ...(conditional && !NEVER_EXCLUDED.has(id) ? [`kasl.policy.enforce.na.${id}`] : []),
      ].filter((key) => !(key in ko)),
    );
    expect(missing).toEqual([]);
  });
});
