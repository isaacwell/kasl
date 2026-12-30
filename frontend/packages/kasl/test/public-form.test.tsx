// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import type { ReactNode } from 'react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { PublicFormView } from '../src/api/index.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import {
  PublicForm,
  newIdempotencyKey,
  publicFormSubmitUrl,
  publicFormUrl,
} from '../src/site/PublicForm.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { useLeaveConfirm } from '../src/site/leave-confirm.ts';
import {
  expireMemberHint,
  setMemberHint,
  setSessionEndWindowOpen,
} from '../src/site/member-hint.ts';
import { changeValue, chooseOption, optionsOf } from './select-helpers.ts';

/*
 * 공개 폼 부품: 서버의 폼 정의로 항목과 개인정보 안내·동의를 그리고, 오류를 칸 옆에 보이며, 제출한다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};

/** 동의를 받는 폼: 항목 종류 여섯 가지 */
const CONSENT_FORM: PublicFormView = {
  key: 'contact',
  label: '문의하기',
  fields: [
    {
      name: 'name',
      type: 'TEXT',
      label: '이름',
      required: true,
      maxLength: 10,
      options: [],
      help: null,
      min: null,
      max: null,
    },
    {
      name: 'email',
      type: 'EMAIL',
      label: '이메일',
      required: true,
      maxLength: 254,
      options: [],
      help: null,
      min: null,
      max: null,
    },
    {
      name: 'phone',
      type: 'PHONE',
      label: '전화번호',
      required: false,
      maxLength: 20,
      options: [],
      help: null,
      min: null,
      max: null,
    },
    {
      name: 'topic',
      type: 'SELECT',
      label: '문의 종류',
      required: true,
      maxLength: 30,
      options: [
        { value: 'program', label: '강좌' },
        { value: 'etc', label: '그 밖' },
      ],
      help: null,
      min: null,
      max: null,
    },
    {
      name: 'message',
      type: 'MULTILINE',
      label: '문의 내용',
      required: true,
      maxLength: 2000,
      options: [],
      help: null,
      min: null,
      max: null,
    },
    {
      name: 'reply',
      type: 'CHECKBOX',
      label: '답변을 이메일로 받겠습니다',
      required: false,
      maxLength: 5,
      options: [],
      help: null,
      min: null,
      max: null,
    },
  ],
  purpose: '문의 확인과 답변',
  retention: '1년',
  personalItems: ['이름', '이메일', '전화번호'],
  collectionConsentRequired: true,
  transfer: {
    consentRequired: true,
    items: [
      {
        recipient: 'Example Inc.',
        contact: 'privacy@example.com',
        country: '미국',
        sentItems: '이 양식에 입력한 내용(이름, 이메일, 전화번호)',
        whenHow: '정기 백업 때 네트워크로 전송',
        purpose: '재해나 사고에 대비한 백업 파일의 보관',
        retention: '백업마다 60일',
      },
    ],
    refusal:
      '개인정보의 국외 이전에 동의하지 않으면 이 양식으로 보낼 수 없습니다. 대신 전화 02-0000-0000',
  },
  policyVersion: '3',
  alternativeContact: '전화 02-0000-0000',
  policyUrl: '/privacy',
  replyable: false,
  privacyPolicyPending: false,
};

const nonNull = <T,>(value: T): NonNullable<T> => {
  if (value === null || value === undefined) throw new Error('값이 없습니다');
  return value;
};

/** 개인정보를 받지 않는 폼 */
const PLAIN_FORM: PublicFormView = {
  key: 'feedback',
  label: '의견',
  fields: [
    {
      name: 'message',
      type: 'MULTILINE',
      label: '의견',
      required: true,
      maxLength: 100,
      options: [],
      help: null,
      min: null,
      max: null,
    },
  ],
  purpose: '홈페이지 개선',
  retention: '6개월',
  personalItems: [],
  collectionConsentRequired: false,
  transfer: null,
  policyVersion: null,
  alternativeContact: null,
  policyUrl: '/privacy',
  replyable: false,
  privacyPolicyPending: false,
};

/** 계약 근거의 폼: 개인정보를 받지만 동의 체크박스 대신 안내만 보인다 */
const CONTRACT_FORM: PublicFormView = {
  ...PLAIN_FORM,
  key: 'order',
  personalItems: ['이름'],
  policyVersion: '3',
  transfer: {
    consentRequired: false,
    items: [
      {
        recipient: 'Example Edge',
        contact: 'privacy@edge.example.com',
        country: '미국과 유럽',
        sentItems: '이 양식에 입력한 내용(이름)',
        whenHow: '사이트에 접속하거나 정보를 보낼 때마다 네트워크로 전송',
        purpose: '접속 중계와 보안(공격 차단)',
        retention: '계약이 끝날 때까지',
      },
    ],
    refusal: '해외로 보내는 것을 원하지 않으면 이 양식으로 보내지 않으시면 됩니다.',
  },
};

let onSubmitted: ReturnType<typeof vi.fn<(receipt: { receivedAt: string }) => void>>;

function renderForm(form: PublicFormView, path = '/') {
  const Page = () => <PublicForm form={form} onSubmitted={onSubmitted} />;
  const router = createMemoryRouter(
    createPublicRoutes(
      [{ path: '/', page: Page, render: 'prerender', title: 't', description: 'd' }],
      {
        config,
        siteName: 'KASL',
        layout: Outlet,
        notFound: Page,
      },
    ),
    { initialEntries: [path] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

const field = (name: string | RegExp) => screen.getByLabelText(name);
const submitButton = (name = '보내기') => screen.getByRole('button', { name });
const descriptionOf = (element: HTMLElement) =>
  (element.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent ?? '')
    .join(' ')
    .trim();

function type(name: string | RegExp, value: string): void {
  changeValue(field(name), value);
}

/** 필수 항목과 동의를 채운다 */
function fillConsentForm(): void {
  type(/^이름/, '김민지');
  type(/^이메일/, 'visitor@example.org');
  type(/^문의 종류/, 'etc');
  type(/^문의 내용/, '문의입니다 (테스트).');
  fireEvent.click(field(/만 14세 이상입니다/));
  fireEvent.click(field(/수집·이용에 동의합니다/));
  fireEvent.click(field(/국외 이전에 동의합니다/));
}

const problem = (status: number, body: object, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify({ status, ...body }), {
    status,
    headers: { 'Content-Type': 'application/problem+json', ...headers },
  });

let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

/** 중복 제출 막기 값의 모양 */
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

const keyOf = (body: unknown): unknown => (body as { idempotencyKey?: unknown }).idempotencyKey;

function sentBody(): unknown {
  const init = fetchMock.mock.calls.at(-1)?.[1];
  return JSON.parse(init?.body as string);
}

beforeEach(() => {
  onSubmitted = vi.fn<(receipt: { receivedAt: string }) => void>();
  fetchMock = vi.fn<typeof fetch>(() =>
    Promise.resolve(Response.json({ receivedAt: '2026-11-27T03:00:00Z' }, { status: 201 })),
  );
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
  // CSRF 쿠키가 이미 있다(없으면 클라이언트가 먼저 토큰을 받는다)
  document.cookie = 'XSRF-TOKEN=test-token';
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  document.cookie = 'XSRF-TOKEN=; Max-Age=0';
  document.body.replaceChildren();
});

describe('주소', () => {
  it('폼 이름으로 정의와 제출의 주소를 만든다', () => {
    expect(publicFormUrl('contact')).toBe('/api/public/forms/contact');
    expect(publicFormSubmitUrl('contact')).toBe('/api/public/forms/contact/submissions');
  });
});

describe('날짜·수 항목', () => {
  const base = { required: false, maxLength: 16, options: [], help: null, min: null, max: null };
  const RANGED_FORM: PublicFormView = {
    ...PLAIN_FORM,
    fields: [
      {
        ...base,
        name: 'visitDate',
        type: 'DATE',
        label: '방문 날짜',
        required: true,
        help: '휴관일은 월요일입니다.',
        min: '2027-03-01',
        max: '2027-03-31',
      },
      { ...base, name: 'people', type: 'NUMBER', label: '인원', min: '1', max: '1200' },
      { ...base, name: 'offset', type: 'NUMBER', label: '조정', min: '-10' },
      { ...base, name: 'birthDate', type: 'DATE', label: '생년월일' },
    ],
  };

  it('도움말과 받는 범위를 함께 칸의 설명으로 읽히고, 범위가 없으면 설명을 붙이지 않는다', () => {
    renderForm(RANGED_FORM);

    const date = field(/^방문 날짜 \(필수\)/);
    expect(date).toHaveProperty('type', 'date');
    expect(date).toHaveProperty('min', '2027-03-01');
    expect(descriptionOf(date)).toBe(
      '휴관일은 월요일입니다. 2027. 3. 1.부터 2027. 3. 31.까지 입력할 수 있습니다.',
    );
    expect(descriptionOf(field(/^인원/))).toBe('1부터 1,200까지 입력할 수 있습니다.');
    expect(field(/^인원/).getAttribute('inputmode')).toBe('numeric');
    expect(field(/^조정/).getAttribute('inputmode')).toBe('text');
    expect(field(/^생년월일/).getAttribute('aria-describedby')).toBeNull();
    expect(field(/^생년월일/).getAttribute('autocomplete')).toBe('bday');
  });

  it('쉼표를 넣어 보이고, 서버에는 쉼표 없는 수와 YYYY-MM-DD를 보낸다', async () => {
    renderForm(RANGED_FORM);
    type(/^방문 날짜/, '2027-03-02');
    type(/^인원/, '1200');
    type(/^조정/, '-3');

    expect(field(/^인원/)).toHaveProperty('value', '1,200');
    fireEvent.click(submitButton());

    await waitFor(() => {
      expect(onSubmitted).toHaveBeenCalled();
    });
    expect(sentBody()).toMatchObject({
      values: { visitDate: '2027-03-02', people: '1200', offset: '-3' },
    });
  });

  it('범위 밖의 값은 보내지 않고 고칠 방법을 칸 옆에 알리며 첫 칸으로 초점을 옮긴다', async () => {
    renderForm(RANGED_FORM);
    type(/^방문 날짜/, '2027-04-01');
    type(/^인원/, '1201');
    fireEvent.click(submitButton());

    const date = field(/^방문 날짜/);
    await waitFor(() => {
      expect(document.activeElement).toBe(date);
    });
    expect(date.getAttribute('aria-invalid')).toBe('true');
    expect(descriptionOf(date)).toContain(
      '2027. 3. 1.부터 2027. 3. 31.까지의 날짜를 입력해 주세요.',
    );
    expect(descriptionOf(field(/^인원/))).toContain('1부터 1,200까지의 수를 입력해 주세요.');
    expect(fetchMock).not.toHaveBeenCalled();
  });
});

describe('항목 그리기', () => {
  it('항목 여섯 종류를 정의의 순서대로 그리고, 입력마다 보이는 레이블이 하나씩 있다', () => {
    renderForm(CONSENT_FORM);

    expect(field(/^이름/)).toHaveProperty('type', 'text');
    expect(field(/^이메일/)).toHaveProperty('type', 'email');
    expect(field(/^전화번호/)).toHaveProperty('type', 'tel');
    // 선택 항목은 고르기만 하는 콤보 상자다. 값은 같은 이름의 숨은 입력으로 실린다
    expect(field(/^문의 종류/).getAttribute('role')).toBe('combobox');
    expect(field(/^문의 종류/).getAttribute('aria-haspopup')).toBe('listbox');
    expect(field(/^문의 내용/).tagName).toBe('TEXTAREA');
    expect(field('답변을 이메일로 받겠습니다')).toHaveProperty('type', 'checkbox');
    const names = [...document.querySelectorAll('form [name]')].map((element) =>
      element.getAttribute('name'),
    );
    expect(names).toEqual([
      'name',
      'email',
      'phone',
      'topic',
      'message',
      'reply',
      'consent.fourteenOrOlder',
      'consent.collection',
      'consent.transfer',
      'website',
    ]);
  });

  it('필수는 글자로 알리고 required 속성을 준다. 필수가 아닌 칸에는 같은 자리에 "(선택)"을 붙인다', () => {
    renderForm(CONSENT_FORM);

    expect(screen.getByText('이름', { selector: 'label' }).textContent).toBe('이름 (필수)');
    expect(field(/^이름/)).toHaveProperty('required', true);
    expect(screen.getByText('전화번호', { selector: 'label' }).textContent).toBe('전화번호 (선택)');
    expect(field(/^전화번호/)).toHaveProperty('required', false);
  });

  it('브라우저가 채워 줄 수 있게 autocomplete를 준다 (KWCAG 7.3.4)', () => {
    renderForm(CONSENT_FORM);

    expect(field(/^이름/).getAttribute('autocomplete')).toBe('name');
    expect(field(/^이메일/).getAttribute('autocomplete')).toBe('email');
    expect(field(/^전화번호/).getAttribute('autocomplete')).toBe('tel');
  });

  it('선택 항목은 값이 없을 때 칸에 안내 글자를 보이고, 레이블은 따로 있다 (7.3.2)', () => {
    renderForm(CONSENT_FORM);

    const topic = field(/^문의 종류/);
    expect(topic.textContent).toBe('선택');
    expect(topic.hasAttribute('data-empty')).toBe(true);
    expect(topic.getAttribute('aria-required')).toBe('true');
    expect(screen.getByText('문의 종류', { selector: 'div' }).textContent).toBe('문의 종류 (필수)');
    // 필수 항목이라 비우는 선택지는 없다
    expect(
      optionsOf(topic).map((option) => [option.getAttribute('data-value'), option.textContent]),
    ).toEqual([
      ['program', '강좌'],
      ['etc', '그 밖'],
    ]);

    chooseOption(topic, 'program');
    expect(topic.textContent).toBe('강좌');
    expect(topic.hasAttribute('data-empty')).toBe(false);
    expect(document.querySelector<HTMLInputElement>('input[name="topic"]')?.value).toBe('program');
  });

  it('필수가 아닌 선택 항목은 첫 선택지 "선택 안 함"으로 고른 것을 비운다', () => {
    renderForm({
      ...CONSENT_FORM,
      fields: CONSENT_FORM.fields.map((item) =>
        item.name === 'topic' ? { ...item, required: false } : item,
      ),
    });

    const topic = field(/^문의 종류/);
    expect(optionsOf(topic).map((option) => option.textContent)).toEqual([
      '선택 안 함',
      '강좌',
      '그 밖',
    ]);
    chooseOption(topic, 'etc');
    expect(topic.textContent).toBe('그 밖');
    chooseOption(topic, '선택 안 함');
    expect(topic.textContent).toBe('선택');
    expect(document.querySelector<HTMLInputElement>('input[name="topic"]')?.value).toBe('');
  });
});

describe('항목 도움말 (withHelp)', () => {
  const HELP_FORM: PublicFormView = {
    ...PLAIN_FORM,
    fields: [
      {
        name: 'title',
        type: 'TEXT',
        label: '제목',
        required: true,
        maxLength: 100,
        options: [],
        help: '이름·연락처 같은 개인정보는 적지 마세요.',
        min: null,
        max: null,
      },
      {
        name: 'topic',
        type: 'SELECT',
        label: '종류',
        required: true,
        maxLength: 30,
        options: [{ value: 'a', label: '가' }],
        help: '가장 가까운 것을 고르세요.',
        min: null,
        max: null,
      },
      {
        name: 'agree',
        type: 'CHECKBOX',
        label: '알림 받기',
        required: false,
        maxLength: 5,
        options: [],
        help: '처리되면 메일로 알려 드립니다.',
        min: null,
        max: null,
      },
      ...PLAIN_FORM.fields,
    ],
  };

  it('도움말은 글자로 레이블 아래, 입력란 위에 보이고 입력란의 aria-describedby가 가리킨다', () => {
    renderForm(HELP_FORM);

    const title = field(/^제목( \(필수\))?$/);
    const help = screen.getByText('이름·연락처 같은 개인정보는 적지 마세요.');
    expect(help.tagName).toBe('P');
    const label = screen.getByText('제목', { selector: 'label' });
    // 문서 순서: 레이블 → 도움말 → 입력란
    expect(label.compareDocumentPosition(help) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(help.compareDocumentPosition(title) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(title.getAttribute('aria-describedby')).toBe(help.id);
    // 칸의 이름에는 섞이지 않는다
    expect(
      screen
        .getByRole('textbox', {
          name: (name) => name.startsWith('제목') && !name.includes('개인정보'),
        })
        .getAttribute('aria-describedby'),
    ).toBe(help.id);
  });

  it('선택 항목과 예/아니요 항목의 도움말도 칸과 이어진다. 선택 항목은 레이블과 칸 사이에 둔다', () => {
    renderForm(HELP_FORM);

    const topic = field(/^종류/);
    const topicHelp = screen.getByText('가장 가까운 것을 고르세요.');
    expect(descriptionOf(topic)).toBe('가장 가까운 것을 고르세요.');
    expect(
      topicHelp.compareDocumentPosition(topic) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(descriptionOf(field('알림 받기'))).toBe('처리되면 메일로 알려 드립니다.');
  });

  it('오류가 나면 aria-describedby가 오류와 도움말을 둘 다 가리킨다', async () => {
    renderForm(HELP_FORM);

    fireEvent.click(submitButton());

    await waitFor(() => {
      expect(field(/^제목( \(필수\))?$/).getAttribute('aria-invalid')).toBe('true');
    });
    expect(descriptionOf(field(/^제목( \(필수\))?$/))).toBe(
      '제목: 내용을 입력해 주세요. 이름·연락처 같은 개인정보는 적지 마세요.',
    );
  });

  it('도움말이 없는 항목은 도움말 요소도 aria-describedby도 없다', () => {
    renderForm(CONSENT_FORM);

    expect(field(/^이름/).getAttribute('aria-describedby')).toBeNull();
  });
});

describe('개인정보 안내와 동의', () => {
  it('동의를 받는 폼: 수집 항목·목적·보유 기간, 국외 이전 안내, 다른 연락 방법, 처리방침 링크, 꺼져 있는 체크박스 둘', () => {
    renderForm(CONSENT_FORM);

    expect(
      screen.getByRole('heading', { level: 2, name: '개인정보 수집·이용 안내' }),
    ).toBeDefined();
    const terms = [...document.querySelectorAll('dl dt')].map((term) => [
      term.textContent,
      term.nextElementSibling?.textContent,
    ]);
    expect(terms).toEqual([
      ['수집 항목', '이름, 이메일, 전화번호'],
      ['수집·이용 목적', '문의 확인과 답변'],
      ['보유 기간', '1년'],
      ['받는 곳(연락처)', 'Example Inc. (privacy@example.com)'],
      ['받는 나라', '미국'],
      ['보내는 정보', '이 양식에 입력한 내용(이름, 이메일, 전화번호)'],
      ['보내는 시기와 방법', '정기 백업 때 네트워크로 전송'],
      ['받는 곳의 이용 목적', '재해나 사고에 대비한 백업 파일의 보관'],
      ['받는 곳의 보유·이용 기간', '백업마다 60일'],
    ]);
    expect(
      screen.getByRole('heading', { level: 2, name: '개인정보의 국외 이전 안내' }),
    ).toBeDefined();
    // 무엇에 동의하는지 체크박스에 닿을 때 함께 읽는다
    expect(descriptionOf(field(/국외 이전에 동의합니다/))).toMatch(
      /Example Inc\..*미국.*대신 전화 02-0000-0000/,
    );
    expect(
      screen.getByText(/동의하지 않으면 이 양식으로는 접수할 수 없으니.*전화 02-0000-0000/),
    ).toBeDefined();
    expect(
      screen.getByRole('link', { name: '개인정보 처리방침 보기 (새 창)' }).getAttribute('href'),
    ).toBe('/privacy');
    // 미리 체크해 두지 않는다
    expect(field(/수집·이용에 동의합니다/)).toHaveProperty('checked', false);
    expect(field(/국외 이전에 동의합니다/)).toHaveProperty('checked', false);
  });

  it('국외 이전이 닿지 않는 폼: 수집·이용 동의만 받고, 국외 이전의 안내도 체크박스도 없으며, 읽은 처리방침의 버전을 함께 보낸다', async () => {
    renderForm({ ...CONSENT_FORM, transfer: null });

    expect(screen.queryByText(/국외/)).toBeNull();
    expect(document.querySelector('[data-kasl-form-transfer]')).toBeNull();
    type(/^이름/, '김민지');
    type(/^이메일/, 'visitor@example.org');
    type(/^문의 종류/, 'etc');
    type(/^문의 내용/, '문의입니다 (테스트).');
    fireEvent.click(field(/만 14세 이상입니다/));
    fireEvent.click(field(/수집·이용에 동의합니다/));
    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    expect(sentBody()).toMatchObject({
      consent: { fourteenOrOlder: true, collection: true, transfer: false, policyVersion: '3' },
    });
  });

  it('영어 화면에는 처리방침의 전문이 한국어라고 알린다', () => {
    renderForm(CONSENT_FORM, '/en');

    expect(screen.getByText(/The full privacy policy is available in Korean\./)).toBeDefined();
    expect(
      screen.getByRole('heading', { name: 'Overseas transfer of your personal information' }),
    ).toBeDefined();
  });

  it('개인정보를 받지 않는 폼: 안내와 동의 체크박스가 없다', () => {
    renderForm(PLAIN_FORM);

    expect(screen.queryByText('개인정보 수집·이용 안내')).toBeNull();
    expect(screen.queryAllByRole('checkbox')).toHaveLength(0);
  });

  it('동의 없이 받는 폼(계약 근거): 안내 문구는 보이고 동의 체크박스는 없다', () => {
    renderForm(CONTRACT_FORM);

    expect(screen.getByText('개인정보 수집·이용 안내')).toBeDefined();
    expect(screen.getByText('Example Edge (privacy@edge.example.com)')).toBeDefined();
    expect(screen.getByText(/이 양식으로 보내지 않으시면 됩니다/)).toBeDefined();
    expect(screen.queryAllByRole('checkbox')).toHaveLength(0);
    expect(screen.queryByText(/동의하지 않을 수 있습니다/)).toBeNull();
  });

  it('제목 단계를 사이트가 정할 수 있고, 처리방침 링크는 새 창으로 연다', () => {
    const Page = () => <PublicForm form={CONSENT_FORM} headingLevel={3} />;
    const router = createMemoryRouter(
      createPublicRoutes(
        [{ path: '/', page: Page, render: 'prerender', title: 't', description: 'd' }],
        { config, siteName: 'KASL', layout: Outlet, notFound: Page },
      ),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );

    expect(
      screen.getByRole('heading', { level: 3, name: '개인정보 수집·이용 안내' }),
    ).toBeDefined();
    const policy = screen.getByRole('link', { name: '개인정보 처리방침 보기 (새 창)' });
    expect(policy.getAttribute('href')).toBe('/privacy');
    expect(policy.getAttribute('target')).toBe('_blank');
    expect(policy.getAttribute('rel')).toBe('noopener noreferrer');
  });
});

describe('처리방침을 시행하기 전', () => {
  it('정의의 privacyPolicyPending이 참이면 양식을 그리지 않고 "준비 중" 안내만 보인다', () => {
    renderForm({ ...CONSENT_FORM, privacyPolicyPending: true });

    expect(
      screen.getByText(
        '개인정보 처리방침을 준비하고 있어 지금은 이 양식을 받지 않습니다. 처리방침을 공개한 뒤에 다시 이용해 주세요.',
      ),
    ).toBeDefined();
    expect(screen.queryByRole('textbox')).toBeNull();
    expect(screen.queryByRole('button', { name: '보내기' })).toBeNull();
  });
});

describe('사람에게 보이지 않는 칸', () => {
  it('화면 낭독기와 Tab 순서에서 빠져 있고 비워서 보낸다', async () => {
    renderForm(PLAIN_FORM);
    const honeypot = document.querySelector<HTMLInputElement>('input[name="website"]');

    expect(honeypot?.tabIndex).toBe(-1);
    expect(honeypot?.closest('[aria-hidden="true"]')).not.toBeNull();
    expect(honeypot?.getAttribute('autocomplete')).toBe('off');

    type(/^의견/, '좋아요');
    fireEvent.click(submitButton());
    await screen.findByRole('heading', { name: '접수했습니다' });
    const { idempotencyKey, ...rest } = sentBody() as Record<string, unknown>;
    expect(rest).toEqual({ values: { message: '좋아요' }, consent: null, website: '' });
    expect(idempotencyKey).toMatch(UUID);
  });

  it('자동으로 채우는 프로그램이 넣은 값은 그대로 보낸다(서버가 받은 척하고 버린다)', async () => {
    renderForm(PLAIN_FORM);
    type(/^의견/, '광고');
    fireEvent.change(document.querySelector('input[name="website"]') as HTMLInputElement, {
      target: { value: 'https://spam.example' },
    });

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    expect(sentBody()).toMatchObject({ website: 'https://spam.example' });
  });
});

describe('보내기 전의 검사 (KWCAG 7.3.1)', () => {
  it('빈 폼: 칸 옆에 원인과 고칠 방법을 보이고, 첫 오류 칸으로 초점을 옮기며, 보내지 않는다', async () => {
    renderForm(CONSENT_FORM);

    fireEvent.click(submitButton());

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^이름/));
    });
    expect(field(/^이름/).getAttribute('aria-invalid')).toBe('true');
    expect(descriptionOf(field(/^이름/))).toBe('이름: 내용을 입력해 주세요.');
    expect(descriptionOf(field(/^문의 종류/))).toBe('문의 종류: 하나를 선택해 주세요.');
    // 선택 항목은 비워도 된다
    expect(field(/^전화번호/).getAttribute('aria-invalid')).toBeNull();
    // 동의하지 않으면 보낼 수 없고 다른 연락 방법을 알려 준다
    expect(descriptionOf(field(/수집·이용에 동의합니다/))).toBe(
      '개인정보 수집·이용에 동의해야 보낼 수 있습니다. 동의하지 않으시면 다음 방법으로 연락해 주세요. 전화 02-0000-0000',
    );
    expect(descriptionOf(field(/국외 이전에 동의합니다/))).toMatch(
      /국외 이전에 동의해야 보낼 수 있습니다.*전화 02-0000-0000/,
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('붙여 넣은 긴 글을 자르지 않고 몇 자를 줄일지 알리며, 줄이기 전에는 보내지 않는다', async () => {
    renderForm(CONSENT_FORM);
    fillConsentForm();
    const message = field(/^문의 내용/);
    expect(message.getAttribute('maxlength')).toBeNull();
    expect(field(/^이름/).getAttribute('maxlength')).toBeNull();
    const long = '가'.repeat(2003);
    type(/^문의 내용/, long);

    expect((message as HTMLTextAreaElement).value).toBe(long);
    expect(screen.getByText('2003/2000')).toBeDefined();
    expect(descriptionOf(message)).toContain('2000자를 3자 넘었습니다. 3자를 줄여 주세요.');
    expect(message.getAttribute('aria-invalid')).toBe('true');
    fireEvent.click(submitButton());
    await waitFor(() => {
      expect(document.activeElement).toBe(message);
    });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('한 줄 칸은 넘쳤을 때만 글자 수를 알린다', () => {
    renderForm(CONSENT_FORM);
    expect(field(/^이름/).getAttribute('aria-describedby')).toBeNull();
    type(/^이름/, '열 글자를 넘는 긴 이름입니다');
    expect(descriptionOf(field(/^이름/))).toBe('10자를 6자 넘었습니다. 6자를 줄여 주세요.');
  });

  it('이메일 모양을 본다', async () => {
    renderForm(CONSENT_FORM);
    fillConsentForm();
    type(/^이메일/, 'visitor');

    fireEvent.click(submitButton());

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^이메일/));
    });
    expect(descriptionOf(field(/^이메일/))).toBe(
      '이메일 주소를 확인해 주세요. 예: name@example.org',
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('값을 고치면 그 칸의 오류만 사라지고 다른 칸의 값과 오류는 남는다', async () => {
    renderForm(CONSENT_FORM);
    type(/^문의 내용/, '적어 둔 내용');
    fireEvent.click(submitButton());
    await waitFor(() => {
      expect(field(/^이름/).getAttribute('aria-invalid')).toBe('true');
    });

    type(/^이름/, '김민지');

    expect(field(/^이름/).getAttribute('aria-invalid')).toBeNull();
    expect(field(/^이메일/).getAttribute('aria-invalid')).toBe('true');
    expect(field(/^문의 내용/)).toHaveProperty('value', '적어 둔 내용');
  });
});

describe('만 14세 이상인지 확인 (개인정보 보호법 제22조의2 ①)', () => {
  it('동의를 받는 폼: 동의보다 앞에 꺼진 필수 체크박스를 두고, 왜 묻는지와 만 14세 미만이면 할 일을 체크박스의 설명으로 읽힌다', () => {
    renderForm(CONSENT_FORM);

    const age = field('만 14세 이상입니다 (필수)');
    expect(age).toHaveProperty('checked', false);
    expect(age).toHaveProperty('required', true);
    expect(descriptionOf(age)).toBe(
      '만 14세 미만의 개인정보를 받으려면 보호자(법정대리인)의 동의가 있어야 합니다. 이 양식으로는 보호자의 동의를 받을 수 없어서 만 14세 이상인지 여쭙니다. 만 14세가 되지 않았으면 이 양식을 보내지 말고 보호자와 함께 다음 방법으로 연락해 주세요. 전화 02-0000-0000',
    );
    expect(
      age.compareDocumentPosition(field(/수집·이용에 동의합니다/)) &
        Node.DOCUMENT_POSITION_FOLLOWING,
    ).not.toBe(0);
  });

  it('체크하지 않으면 보내지 않고, 그 자리에 오류와 할 일을 보인다', async () => {
    renderForm(CONSENT_FORM);
    fillConsentForm();
    fireEvent.click(field(/만 14세 이상입니다/));

    fireEvent.click(submitButton());

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/만 14세 이상입니다/));
    });
    expect(field(/만 14세 이상입니다/).getAttribute('aria-invalid')).toBe('true');
    expect(descriptionOf(field(/만 14세 이상입니다/))).toMatch(
      /^만 14세 이상이면 체크해 주세요\..*전화 02-0000-0000/,
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('동의를 받지 않는 폼에서는 묻지 않는다', () => {
    renderForm(PLAIN_FORM);

    expect(screen.queryByLabelText(/만 14세/)).toBeNull();
  });
});

describe('제출', () => {
  it('값과 동의를 서버의 요청 모양으로 보낸다 (CSRF 토큰 포함)', async () => {
    renderForm(CONSENT_FORM);
    fillConsentForm();
    type(/^전화번호/, ' 010-0000-0000 ');
    fireEvent.click(field('답변을 이메일로 받겠습니다'));

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe('/api/public/forms/contact/submissions');
    expect(init?.method).toBe('POST');
    expect(new Headers(init?.headers).get('X-XSRF-TOKEN')).toBe('test-token');
    const { idempotencyKey, ...rest } = sentBody() as Record<string, unknown>;
    expect(idempotencyKey).toMatch(UUID);
    expect(rest).toEqual({
      values: {
        name: '김민지',
        email: 'visitor@example.org',
        // 앞뒤 빈칸은 떼고 보낸다
        phone: '010-0000-0000',
        topic: 'etc',
        message: '문의입니다 (테스트).',
        reply: true,
      },
      consent: { fourteenOrOlder: true, collection: true, transfer: true, policyVersion: '3' },
      website: '',
    });
  });

  it('비운 선택 항목은 보내지 않고, 예/아니요 항목은 false로 보낸다', async () => {
    renderForm(CONSENT_FORM);
    fillConsentForm();

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    const { values } = sentBody() as { values: Record<string, unknown> };
    expect('phone' in values).toBe(false);
    expect(values['reply']).toBe(false);
  });

  it('필수 항목 안내는 양식과 함께 있고 접수를 마치면 사라진다', async () => {
    renderForm(PLAIN_FORM);
    expect(screen.getByText(/^필수 항목은 이름 옆에/)).toBeDefined();
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    expect(screen.queryByText(/^필수 항목은 이름 옆에/)).toBeNull();
  });

  it('접수되면 폼 대신 완료 안내를 보이고 초점을 그 제목으로 옮긴다', async () => {
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());

    const done = await screen.findByRole('heading', { level: 2, name: '접수했습니다' });
    await waitFor(() => {
      expect(document.activeElement).toBe(done);
    });
    // 받은 시각은 한국 시간으로 보인다
    expect(screen.getByText(/2026\. 11\. 27\..*12:00에 접수했습니다\./)).toBeDefined();
    expect(document.querySelector('form')).toBeNull();
    expect(onSubmitted).toHaveBeenCalledWith({ receivedAt: '2026-11-27T03:00:00Z' });

    // 새로 작성하기: 빈 폼으로 돌아온다
    fireEvent.click(screen.getByRole('button', { name: '새로 작성하기' }));
    expect(field(/^의견/)).toHaveProperty('value', '');
  });

  it('답변하는 양식은 완료 안내에 답변을 알릴 주소를 그대로 보이고, 링크 다시 받기는 맨 아래에 둔다', async () => {
    const replyable: PublicFormView = {
      ...PLAIN_FORM,
      key: 'ask',
      fields: [
        ...PLAIN_FORM.fields,
        {
          name: 'email',
          type: 'EMAIL',
          label: '이메일',
          required: true,
          maxLength: 254,
          options: [],
          help: null,
          min: null,
          max: null,
        },
      ],
      replyable: true,
    };
    renderForm(replyable);
    type(/^의견/, '좋아요');
    type(/^이메일/, ' visitor@example.org ');

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { level: 2, name: '접수했습니다' });
    expect(document.querySelector('[data-kasl-form-reply-to]')?.textContent).toBe(
      '답변이 등록되면 이 주소로 알려 드립니다: visitor@example.org',
    );
    const again = screen.getByRole('button', { name: '새로 작성하기' });
    const link = document.querySelector('[data-kasl-form-reply-link]');
    expect(link?.textContent).toBe('답변 알림 이메일을 분실했다면 답변 보는 링크 다시 받기');
    // [새로 작성하기] 다음에 온다(답이 오기 전에는 쓸 일이 없다)
    expect(
      again.compareDocumentPosition(link as Node) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });

  it('보내는 동안에는 다시 보내지 않는다', async () => {
    let respond: (response: Response) => void = () => undefined;
    fetchMock.mockImplementation(
      () =>
        new Promise<Response>((resolve) => {
          respond = resolve;
        }),
    );
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());
    const sending = await screen.findByRole('button', { name: '보내는 중' });
    expect(sending.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(sending);

    expect(fetchMock).toHaveBeenCalledOnce();
    await act(async () => {
      respond(Response.json({ receivedAt: '2026-11-27T03:00:00Z' }, { status: 201 }));
      await Promise.resolve();
    });
    await screen.findByRole('heading', { name: '접수했습니다' });
  });

  it('영어 화면에서는 제출 주소에 locale을 붙여 오류 문구와 기록의 언어를 맞춘다', async () => {
    renderForm(PLAIN_FORM, '/en');
    fireEvent.change(screen.getByLabelText(/^의견/), { target: { value: 'Nice' } });

    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    await screen.findByRole('heading', { name: 'We received your form' });
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/public/forms/feedback/submissions?locale=en');
  });
});

describe('서버가 거부했을 때', () => {
  it('검증 오류(400)는 values.<항목>·consent.* 그대로 그 칸 옆에 보이고 입력한 값은 남는다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(
        problem(400, {
          code: 'validation',
          errors: [
            { field: 'values.phone', message: '전화번호를 확인해 주세요.' },
            { field: 'consent.transfer', message: '국외 이전에 동의해야 제출할 수 있습니다.' },
          ],
        }),
      ),
    );
    renderForm(CONSENT_FORM);
    fillConsentForm();
    type(/^전화번호/, '전화 주세요');

    fireEvent.click(submitButton());

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^전화번호/));
    });
    expect(descriptionOf(field(/^전화번호/))).toBe('전화번호를 확인해 주세요.');
    // 오류가 먼저, 무엇에 동의하는지 적은 안내가 그 뒤다
    expect(descriptionOf(field(/국외 이전에 동의합니다/))).toMatch(
      /^국외 이전에 동의해야 제출할 수 있습니다\. 이 양식에 입력하신 정보는/,
    );
    expect(field(/^이름/)).toHaveProperty('value', '김민지');
    expect(screen.queryByRole('heading', { name: '접수했습니다' })).toBeNull();
  });

  it('폼 정의가 바뀌었다는 오류(values)는 서버의 이유에 할 일을 붙여 보내기 버튼 옆에 알린다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(
        problem(400, {
          code: 'validation',
          errors: [{ field: 'values', message: '그사이 양식이 변경되었습니다.' }],
        }),
      ),
    );
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());

    expect((await screen.findByRole('alert')).textContent).toBe(
      '그사이 양식이 변경되었습니다. 입력한 내용을 복사해 둔 뒤 화면을 새로 고쳐 다시 보내 주세요.',
    );
  });

  it('횟수 제한(429): 기다릴 시간을 분으로 알리고 값은 그대로 둔다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(problem(429, { code: 'rate-limited' }, { 'Retry-After': '150' })),
    );
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());

    expect((await screen.findByRole('alert')).textContent).toBe(
      '요청이 많아 접수하지 못했습니다. 3분쯤 뒤에 다시 보내 주세요. 입력한 내용은 그대로 있습니다.',
    );
    expect(field(/^의견/)).toHaveProperty('value', '좋아요');
    expect(within(document.body).getByRole('button', { name: '보내기' })).toBeDefined();
  });

  it('처리방침을 시행하기 전이라는 거부(409 privacy-policy-required)는 양식 대신 "준비 중" 안내를 보이고 초점을 옮긴다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(problem(409, { code: 'privacy-policy-required' })),
    );
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());

    const notice = await screen.findByText(
      /개인정보 처리방침을 준비하고 있어 지금은 이 양식을 받지 않습니다/,
    );
    expect(notice.closest('[data-kasl-privacy-pending]')).toBe(document.activeElement);
    expect(screen.queryByRole('button', { name: '보내기' })).toBeNull();
  });

  describe('양식을 연 사이 처리방침이 바뀌었을 때(409 privacy-policy-changed)', () => {
    const CHANGED: PublicFormView = {
      ...CONSENT_FORM,
      policyVersion: '4',
      transfer: {
        ...nonNull(CONSENT_FORM.transfer),
        items: nonNull(CONSENT_FORM.transfer).items.map((item) => ({ ...item, country: '일본' })),
      },
    };

    it('바뀐 안내를 다시 읽어 와 보이고, 입력한 값은 그대로 두고 동의만 풀며, 바뀌었다는 안내로 초점을 옮긴다', async () => {
      fetchMock.mockImplementation((_, init) =>
        Promise.resolve(
          init?.method !== 'POST'
            ? Response.json(CHANGED)
            : (sentBody() as { consent: { policyVersion: string } }).consent.policyVersion === '4'
              ? Response.json({ receivedAt: '2026-11-27T03:00:00Z' }, { status: 201 })
              : problem(409, { code: 'privacy-policy-changed' }),
        ),
      );
      renderForm(CONSENT_FORM);
      fillConsentForm();

      fireEvent.click(submitButton());

      const notice = await screen.findByText(
        /이 양식을 여신 뒤에 개인정보 처리방침이 변경되었습니다/,
      );
      expect(document.activeElement).toBe(notice.closest('[data-kasl-policy-changed]'));
      expect(screen.getByText('일본')).toBeDefined();
      expect(field(/^이름/)).toHaveProperty('value', '김민지');
      expect(field(/^문의 내용/)).toHaveProperty('value', '문의입니다 (테스트).');
      expect(field(/수집·이용에 동의합니다/)).toHaveProperty('checked', false);
      expect(field(/국외 이전에 동의합니다/)).toHaveProperty('checked', false);
      // 나이는 안내가 바뀌어도 그대로라 다시 묻지 않는다
      expect(field(/만 14세 이상입니다/)).toHaveProperty('checked', true);

      fireEvent.click(field(/수집·이용에 동의합니다/));
      fireEvent.click(field(/국외 이전에 동의합니다/));
      fireEvent.click(submitButton());
      await screen.findByRole('heading', { name: '접수했습니다' });
    });

    it('바뀐 안내를 읽지 못하면 입력한 값을 두고 잠시 뒤에 다시 보내 달라고 알린다', async () => {
      fetchMock.mockImplementation((_, init) =>
        Promise.resolve(
          init?.method === 'POST'
            ? problem(409, { code: 'privacy-policy-changed' })
            : problem(500, { code: 'internal' }),
        ),
      );
      renderForm(CONSENT_FORM);
      fillConsentForm();

      fireEvent.click(submitButton());

      expect((await screen.findByRole('alert')).textContent).toMatch(
        /변경된 안내를 불러오지 못했습니다/,
      );
      expect(field(/^이름/)).toHaveProperty('value', '김민지');
    });
  });

  it('그 밖의 실패(5xx, 연결 끊김)는 다시 보내 달라고 알린다', async () => {
    fetchMock.mockImplementation(() => Promise.resolve(problem(503, { code: 'unavailable' })));
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');

    fireEvent.click(submitButton());

    expect((await screen.findByRole('alert')).textContent).toBe(
      '접수됐는지 확인하지 못했습니다. 잠시 뒤에 다시 보내 주세요. 이미 접수됐더라도 두 번 접수되지 않습니다. 입력한 내용은 그대로 있습니다.',
    );
  });
});

describe('중복 제출 막기', () => {
  it('실패한 뒤 다시 보내면 같은 값을 보내 서버가 한 번만 받게 한다', async () => {
    fetchMock.mockImplementationOnce(() => Promise.reject(new TypeError('network')));
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');
    fireEvent.click(submitButton());
    await screen.findByRole('alert');
    const first = keyOf(sentBody());

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(keyOf(sentBody())).toBe(first);
  });

  it('[새로 작성하기]로 쓴 다음 양식은 새 값을 보낸다', async () => {
    renderForm(PLAIN_FORM);
    type(/^의견/, '좋아요');
    fireEvent.click(submitButton());
    await screen.findByRole('heading', { name: '접수했습니다' });
    const first = keyOf(sentBody());
    fireEvent.click(screen.getByRole('button', { name: '새로 작성하기' }));
    type(/^의견/, '또 좋아요');

    fireEvent.click(submitButton());

    await screen.findByRole('heading', { name: '접수했습니다' });
    expect(keyOf(sentBody())).toMatch(UUID);
    expect(keyOf(sentBody())).not.toBe(first);
  });

  it('보안 연결이 아니어서 crypto.randomUUID가 없어도 UUID 모양의 값을 만든다', () => {
    const original = crypto.randomUUID.bind(crypto);
    Object.defineProperty(crypto, 'randomUUID', { value: undefined, configurable: true });
    try {
      expect(newIdempotencyKey()).toMatch(UUID);
    } finally {
      Object.defineProperty(crypto, 'randomUUID', { value: original, configurable: true });
    }
  });
});

describe('쓰던 폼을 두고 떠날 때', () => {
  const MESSAGE = '아직 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 삭제됩니다.';
  const accepted = (): Promise<unknown> => Promise.resolve({ receivedAt: '2026-12-27T00:00:00Z' });

  /** 앞 화면(`/before`)에서 폼(`/`)으로 들어온 상태로 그린다 */
  function renderAt(
    form: PublicFormView,
    {
      post = accepted,
      also = () => null,
    }: { post?: () => Promise<unknown>; also?: () => null } = {},
  ) {
    const Also = also;
    const Page = () => (
      <>
        <PublicForm form={form} client={{ post } as never} onSubmitted={onSubmitted} />
        <Also />
      </>
    );
    const Other = () => <p>다른 화면</p>;
    const route = (path: string, page: () => ReactNode) =>
      ({ path, page, render: 'prerender', title: 't', description: 'd' }) as const;
    const router = createMemoryRouter(
      createPublicRoutes([route('/', Page), route('/before', Other), route('/privacy', Other)], {
        config,
        siteName: 'KASL',
        layout: Outlet,
        notFound: Other,
      }),
      { initialEntries: ['/before', '/'], initialIndex: 1 },
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    return router;
  }

  const back = async (router: ReturnType<typeof renderAt>) => {
    await act(() => router.navigate(-1));
  };
  const closing = () => {
    const event = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(event);
    return event.defaultPrevented;
  };
  const leaving = () => screen.queryByRole('alertdialog');
  const answer = (name: string) => {
    fireEvent.click(within(nonNull(leaving())).getByRole('button', { name }));
  };
  const write = (value: string) => {
    fireEvent.change(field(/^(의견|문의 내용)/), { target: { value } });
  };

  it('적은 것이 없거나 처음 값으로 되돌렸으면 묻지 않는다', async () => {
    const router = renderAt(PLAIN_FORM);
    expect(closing()).toBe(false);
    write('좋습니다');
    write('');
    expect(closing()).toBe(false);

    await back(router);

    expect(leaving()).toBeNull();
    expect(screen.getByText('다른 화면')).toBeDefined();
  });

  it('동의만 눌렀으면 묻지 않는다', async () => {
    const router = renderAt(CONSENT_FORM);
    fireEvent.click(field(/개인정보 수집·이용에 동의합니다/));
    expect(closing()).toBe(false);

    await back(router);

    expect(screen.getByText('다른 화면')).toBeDefined();
  });

  it('적은 내용이 있으면 묻는다. [계속 작성]이면 쓰던 칸으로 돌아오고 내용이 남으며, [나가기]면 떠난다', async () => {
    const router = renderAt(PLAIN_FORM);
    field(/^의견/).focus();
    write('좋습니다');
    expect(closing()).toBe(true);

    await back(router);
    expect(leaving()?.textContent).toContain(MESSAGE);
    answer('계속 작성');
    expect(leaving()).toBeNull();
    expect(document.activeElement).toBe(field(/^의견/));
    expect((field(/^의견/) as HTMLTextAreaElement).value).toBe('좋습니다');

    await back(router);
    answer('나가기');
    expect(await screen.findByText('다른 화면')).toBeDefined();
    expect(leaving()).toBeNull();
    expect(closing()).toBe(false);
  });

  it('폼 안의 처리방침 링크는 새 창으로 열어, 묻지 않고 적은 내용도 그대로 둔다', () => {
    const router = renderAt(CONSENT_FORM);
    write('궁금합니다');

    fireEvent.click(screen.getByRole('link', { name: '개인정보 처리방침 보기 (새 창)' }));

    expect(leaving()).toBeNull();
    expect(router.state.navigation.state).toBe('idle');
    expect(router.state.location.pathname).toBe('/');
    expect(screen.getByDisplayValue('궁금합니다')).toBeDefined();
  });

  it('접수되면 묻지 않는다. 접수하자마자 사이트가 다른 화면으로 옮겨도 막지 않는다', async () => {
    const router = renderAt(PLAIN_FORM);
    onSubmitted.mockImplementation(() => void router.navigate('/before'));
    write('좋습니다');

    fireEvent.click(submitButton());

    expect(await screen.findByText('다른 화면')).toBeDefined();
    expect(leaving()).toBeNull();
  });

  it('접수 완료 안내에서 떠날 때는 묻지 않고, 새로 작성하면 다시 묻는다', async () => {
    const router = renderAt(PLAIN_FORM);
    write('좋습니다');
    fireEvent.click(submitButton());
    await screen.findByRole('heading', { name: '접수했습니다' });
    expect(closing()).toBe(false);
    fireEvent.click(screen.getByRole('button', { name: '새로 작성하기' }));
    expect(closing()).toBe(false);
    write('하나 더');

    await back(router);

    expect(leaving()?.textContent).toContain(MESSAGE);
  });

  it('보내지 못했으면 계속 묻는다', async () => {
    const router = renderAt(PLAIN_FORM, { post: () => Promise.reject(new Error('끊김')) });
    write('좋습니다');
    fireEvent.click(submitButton());
    await waitFor(() => {
      expect(screen.getByRole('alert').textContent).not.toBe('');
    });
    expect(closing()).toBe(true);

    await back(router);

    expect(leaving()).not.toBeNull();
  });

  it('회원 세션이 끝났다는 창에서 로그인하러 갈 때는 묻지 않는다', async () => {
    setMemberHint(true);
    const router = renderAt(PLAIN_FORM);
    write('좋습니다');
    act(() => {
      expireMemberHint();
      setSessionEndWindowOpen(true);
    });
    onTestFinished(() => {
      setSessionEndWindowOpen(false);
      setMemberHint(false);
    });

    await back(router);

    expect(screen.getByText('다른 화면')).toBeDefined();
  });

  it('창 없이 로그인만 끝났으면(다른 탭의 로그아웃) 떠날 때 묻는다: 비회원으로도 보낼 수 있는 글이다', async () => {
    setMemberHint(true);
    const router = renderAt(PLAIN_FORM);
    write('좋습니다');
    act(() => {
      setMemberHint(false);
    });

    await back(router);

    expect(leaving()?.textContent).toContain(MESSAGE);
  });

  it('한 화면에 쓰던 폼이 둘이면 대화상자 하나로 둘 다 알리고, 라우터의 경고가 없다', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const router = renderAt(PLAIN_FORM, {
      also: function Draft() {
        useLeaveConfirm(true, '쓰던 댓글이 지워집니다.');
        return null;
      },
    });
    write('좋습니다');

    await back(router);

    expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
    expect(leaving()?.textContent).toContain('쓰던 댓글이 지워집니다.');
    expect(leaving()?.textContent).toContain(MESSAGE);
    answer('나가기');
    expect(await screen.findByText('다른 화면')).toBeDefined();
    expect(warn).not.toHaveBeenCalled();
    warn.mockRestore();
  });
});
