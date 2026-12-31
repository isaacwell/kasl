// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import {
  Link,
  Outlet,
  RouterProvider,
  createMemoryRouter,
  parsePath,
  useLocation,
} from 'react-router';
import { afterEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import { apiKey } from '../src/api/query.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import {
  MEMBER_IDLE_TIMEOUT,
  MEMBER_ME_URL,
  createMemberApi,
  inactiveStatusOf,
  memberActivityAt,
} from '../src/member/api.ts';
import {
  InvitePage,
  LoginPage,
  ResetPasswordPage,
  SignupPage,
  joinFieldName,
  pageContext,
  withNext,
} from '../src/member/auth-pages.tsx';
import { safeNext } from '../src/member/safe-next.ts';
import type { MemberExtensionField, MemberExtensionOption } from '../src/member/index.ts';
import { SiteProvider, type SiteContextValue } from '../src/site/context.tsx';
import type { MemberSection } from '../src/site/define.ts';
import { lazyPage } from '../src/site/lazy-page.tsx';
import { expireMemberHint, hasMemberHint, setMemberHint } from '../src/site/member-hint.ts';
import { KaslNotices } from '../src/site-ui/KaslNotices.tsx';
import { normalizeCode } from '../src/site/code-step.tsx';
import { describeFailure } from '../src/member/parts.tsx';
import { memberI18n } from '../src/member/messages/index.ts';
import { UnplacedFieldErrors } from '../src/headless/form.ts';
import { useReportUnsaved } from '../src/headless/index.ts';
import {
  DeviceSection,
  IdentitySection,
  PasskeySection,
  SocialSection,
} from '../src/member/extras.tsx';
import { MePage } from '../src/member/MePage.tsx';
import { MemberSession } from '../src/member/MemberSession.tsx';
import { MemberLink, type MemberSiteOptions, member } from '../src/member/site.tsx';
import { FIRST_LOADS_DEADLINE_MS } from '../src/api/first-loads.ts';
import { UsageNoticeLinkPage } from '../src/member/usage-notice-link.tsx';
import { clearLinkToken } from '../src/site/link-token.ts';
import { expectVisibleText } from './visible-helpers.ts';
import {
  GuardianNotice,
  MEMBER_LOGIN_PATH,
  REPORTS_URL as MEMBER_REPORTS_URL,
  REPORT_FORMAL_URL as MEMBER_REPORT_FORMAL_URL,
  ReportDialog,
  createMemberRoutes,
  passwordProblem,
  useMemberLoginRedirect,
} from '../src/member/index.ts';
import type { MemberSignupOptions, MemberMe } from '../src/member/types.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { type PublicRoute, validateRoutes } from '../src/routing/routes.ts';
import { chooseOption, chosenValue } from './select-helpers.ts';

/*
 * 회원 모듈의 공개 화면. 화면의 흐름(가입에서 탈퇴까지, 메일의 링크, 세션 예고)은 데모 사이트의 E2E
 * (`examples/demo-site/frontend/e2e/public/member.spec.ts`)가 가짜 서버로 본다. 여기서는 규칙과 부품 하나씩을 본다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};

afterEach(() => {
  cleanup();
});

function fakeClient(post: ApiClient['post']): ApiClient {
  const never = () => Promise.reject(new Error('부르지 않는 요청'));
  return {
    request: never,
    get: never,
    post,
    put: never,
    patch: never,
    delete: never,
    download: never,
    use: () => () => undefined,
  };
}

function renderPage(Page: () => React.JSX.Element, entry = '/') {
  const routes: PublicRoute[] = [
    { path: '/', page: Page, render: 'prerender', title: 't', description: 'd' },
  ];
  const router = createMemoryRouter(
    createPublicRoutes(routes, { config, siteName: 'KASL', layout: Outlet, notFound: Page }),
    { initialEntries: [entry] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

describe('비밀번호 규칙', () => {
  it('길이, 출력 가능한 ASCII, 두 종류 이상을 순서대로 본다', () => {
    expect(passwordProblem('', 15, 128)).toBe('required');
    expect(passwordProblem('비밀번호는한글로쓸수없습니다1', 15, 128)).toBe('characters');
    expect(passwordProblem('Short-1', 15, 128)).toBe('tooShort');
    expect(passwordProblem(`A1${'a'.repeat(127)}`, 15, 128)).toBe('tooLong');
    expect(passwordProblem('aaaaaaaaaaaaaaaa', 15, 128)).toBe('kinds');
    expect(passwordProblem('aaaaaaaaaaaaaaa1', 15, 128)).toBeNull();
    // 빈칸도 출력 가능한 글자다(문장형 비밀번호)
    expect(passwordProblem('correct horse battery', 15, 128)).toBeNull();
  });
});

describe('보내기 실패 안내', () => {
  const t = ((key: string, params?: Record<string, string | number>) =>
    (memberI18n.t as (l: string, k: string, p?: object) => string)(
      'ko',
      key,
      params,
    )) as Parameters<typeof describeFailure>[1];

  it('서버 오류는 추적 번호를 함께 보인다', () => {
    const error = new ApiError('server', 500, { traceId: 'abc123' });
    expect(describeFailure(error, t)).toContain('abc123');
    expect(describeFailure(new ApiError('server', 500, {}), t)).toBe(
      memberI18n.t('ko', 'kasl.member.error.unknown'),
    );
  });

  it('화면에 칸이 없는 서버 칸 오류는 그 문구를 보인다', () => {
    expect(describeFailure(new UnplacedFieldErrors(['종류를 고르세요.']), t)).toBe(
      '종류를 고르세요.',
    );
  });
});

describe('회원 API의 도우미', () => {
  it('활성 상태가 아니어서 막힌 로그인의 상태를 읽는다', () => {
    const blocked = new ApiError('forbidden', 403, {
      code: 'member-not-active',
      memberStatus: 'APPROVAL_PENDING',
    });
    expect(inactiveStatusOf(blocked)).toBe('APPROVAL_PENDING');
    expect(
      inactiveStatusOf(new ApiError('unauthorized', 401, { code: 'login-failed' })),
    ).toBeNull();
    expect(inactiveStatusOf(new Error('x'))).toBeNull();
  });

  it('서버의 세션 값을 이 기기의 시계로 옮긴다(기기의 시계가 틀려도 남은 시간은 같다)', () => {
    const clock = {
      now: '2026-11-28T00:00:00Z',
      idleExpiresAt: '2026-11-28T00:10:00Z',
      maxExpiresAt: '2026-11-29T00:00:00Z',
      keepLogin: false,
    };
    const receivedAt = 5_000_000;
    // 만료까지 10분 남았다 = 마지막 활동은 50분 전이다
    expect(memberActivityAt(clock, receivedAt)).toBe(
      receivedAt + 10 * 60_000 - MEMBER_IDLE_TIMEOUT,
    );
  });

  it('인증 코드는 주소가 아니라 요청 본문으로 보낸다(가입과 이메일 변경)', async () => {
    const post = vi.fn(() => Promise.resolve({ email: 'new@example.com' }));
    const api = createMemberApi(fakeClient(post as never));
    await api.verifySignupCode('123456');
    await api.confirmEmailChange('654321');
    expect(post.mock.calls).toEqual([
      ['/api/member/auth/signup/code/verify', { code: '123456' }],
      ['/api/member/me/email/confirm', { code: '654321' }],
    ]);
  });

  it('코드의 기한 연장은 코드를 싣지 않고 각 흐름의 연장 주소로 보낸다', async () => {
    const post = vi.fn(() =>
      Promise.resolve({
        expiresAt: '2026-12-03T00:10:00Z',
        expiresInSeconds: 600,
        extensionsLeft: 9,
      }),
    );
    const api = createMemberApi(fakeClient(post as never));
    await api.extendSignupCode();
    await api.extendEmailChangeCode();
    expect(post.mock.calls).toEqual([
      ['/api/member/auth/signup/code/extend'],
      ['/api/member/me/email/extend'],
    ]);
  });

  it('가입의 확인된 상태 연장은 본문 없이 보낸다', async () => {
    const post = vi.fn(() =>
      Promise.resolve({
        expiresAt: '2026-12-03T00:30:00Z',
        expiresInSeconds: 1800,
        extensionsLeft: 9,
      }),
    );
    const api = createMemberApi(fakeClient(post as never));
    await api.extendSignup();
    expect(post.mock.calls).toEqual([['/api/member/auth/signup/extend']]);
  });

  it('재설정 링크 확인은 토큰을 본문으로 보낸다(주소에 싣지 않는다)', async () => {
    const post = vi.fn(() => Promise.resolve({ expiresAt: '2026-12-03T00:30:00Z' }));
    const api = createMemberApi(fakeClient(post as never));
    await api.checkPasswordReset('token-abc');
    expect(post.mock.calls).toEqual([
      ['/api/member/auth/password-reset/check', { token: 'token-abc' }],
    ]);
  });
});

/** 부가 정보의 칸. 적지 않은 것은 선택으로 받는 한 줄 글의 값이다 */
function extensionField(
  name: string,
  label: string,
  rest: Partial<MemberExtensionField> = {},
): MemberExtensionField {
  return {
    name,
    label,
    sensitive: false,
    required: false,
    requiredToSave: rest.required ?? false,
    type: 'TEXT',
    options: [],
    maxLength: null,
    min: null,
    max: null,
    ...rest,
  };
}

/** 형식이 저마다 다른 부가 정보의 칸 */
const CLUB_FIELDS: MemberExtensionField[] = [
  extensionField('name', '모임 이름', { requiredToSave: true, maxLength: 20 }),
  extensionField('region', '활동 지역', {
    type: 'SELECT',
    options: [
      { value: 'SEOUL', label: '서울' },
      { value: 'BUSAN', label: '부산' },
    ],
  }),
  extensionField('joined', '가입한 날', { type: 'DATE' }),
  extensionField('term', '기수', { type: 'NUMBER', min: 1, max: 99 }),
  extensionField('leader', '운영진', { type: 'CHECKBOX' }),
  extensionField('intro', '소개', { type: 'MULTILINE' }),
];

describe('가입 폼', () => {
  const options: MemberSignupOptions = {
    signupMode: 'OPEN',
    under14: 'BLOCK',
    passwordMinLength: 15,
    passwordMaxLength: 128,
    consents: [
      { item: 'interest', label: '관심 분야', version: '1', provision: null },
      { item: 'sensitive-profile', label: '민감정보', version: '1', provision: null },
    ],
    policyVersion: '1',
    privacyPolicyPending: false,
    keepLoginDays: 30,
    keepLoginEnabled: true,
    loginLockMinutes: 30,
    guardianConsentAvailable: false,
    termsVersion: 1,
    termsEffectiveFrom: '2026-11-30T15:00:00Z',
    termsPending: false,
    guardianStatementVersion: '3',
    guardianProviders: [],
    extensions: [
      {
        key: 'profile',
        requiredAtSignup: false,
        sensitiveConsent: 'sensitive-profile',
        fields: [
          extensionField('affiliation', '소속'),
          extensionField('position', '직분', { sensitive: true }),
        ],
      },
    ],
  };

  it('서버의 칸 이름을 화면의 칸으로 옮긴다', () => {
    expect(joinFieldName('email', options)).toBe('email');
    expect(joinFieldName('extensions.profile.position', options)).toBe('ext:profile:position');
    // 부가 정보 전체의 오류는 그 첫 칸에, 동의의 오류는 민감정보 동의에 보인다
    expect(joinFieldName('extensions.profile', options)).toBe('ext:profile:affiliation');
    expect(joinFieldName('consents', options)).toBe('consent:sensitive-profile');
    expect(joinFieldName('consents', { ...options, extensions: [] })).toBe('consent:interest');
  });
});

/** 이용약관 동의 체크박스의 레이블: 동의하는 버전과 시행일이 들어 있다 */
const TERMS_AGREEMENT = /^이용약관\(버전 \d+, .+ 시행\)에 동의합니다\./;

describe('인증 코드 단계', () => {
  const Blank = () => <p>…</p>;

  function renderSignup(
    post: ApiClient['post'],
    extensions: readonly MemberExtensionOption[] = [],
  ) {
    const get = vi.fn(() =>
      Promise.resolve({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: null,
        keepLoginDays: 30,
        keepLoginEnabled: true,
        loginLockMinutes: 30,
        guardianConsentAvailable: false,
        termsVersion: 1,
        termsEffectiveFrom: '2026-11-30T15:00:00Z',
        termsPending: false,
        guardianStatementVersion: '3',
        guardianProviders: [],
        extensions,
      }),
    );
    const client = { ...fakeClient(post), get: get as never };
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <SignupPage {...context} />);
  }

  /** 첫 단계에서 만 14세 이상을 고른다 */
  async function chooseAdult() {
    fireEvent.click(await screen.findByLabelText('만 14세 이상입니다'));
    fireEvent.click(screen.getByRole('button', { name: '다음' }));
  }

  it('붙여 넣은 코드의 공백·붙임표는 지우고 숫자만 여섯 자리까지 남긴다', () => {
    expect(normalizeCode('123 456')).toBe('123456');
    expect(normalizeCode('12-34-56-78')).toBe('123456');
    expect(normalizeCode('코드: 9 8 7')).toBe('987');
  });

  it('나이 → 이메일 → 코드 → 정보의 네 단계로 가고, 코드 칸은 one-time-code 자동 완성과 숫자 자판을 쓴다', async () => {
    const post = vi.fn((url: string) =>
      Promise.resolve(
        url.endsWith('/verify')
          ? {
              email: 'new@example.com',
              expiresAt: '2026-12-03T00:30:00Z',
              expiresInSeconds: 1800,
              extensionsLeft: 10,
            }
          : undefined,
      ),
    );
    renderSignup(post as never);
    await chooseAdult();

    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));

    const code = await screen.findByLabelText(/인증 코드/);
    expect(code.getAttribute('autocomplete')).toBe('one-time-code');
    expect(code.getAttribute('inputmode')).toBe('numeric');
    // 단계가 바뀌면 그 단계의 제목으로 초점이 간다
    expect(document.activeElement?.textContent).toBe('인증 코드 입력');
    expect(screen.getByText('4단계 가운데 3단계')).toBeTruthy();
    fireEvent.change(code, { target: { value: '123 456' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));

    expect(await screen.findByText('인증한 이메일: new@example.com')).toBeTruthy();
    // 끝 시각과 남은 시간, 연장 방법을 처음부터 글로 보인다
    expect(document.querySelector('[data-kasl-signup-time]')?.textContent).toMatch(
      /^.+까지 가입을 마쳐 주세요\(약 30분 남음\)\. .*\(남은 연장 10번\)/,
    );
    expect(screen.getByRole('button', { name: '시간 연장' })).toBeTruthy();
    expect(post).toHaveBeenCalledWith('/api/member/auth/signup/code/verify', { code: '123456' });
  });

  it('가입을 마칠 시간이 지나 이메일 인증으로 돌아갔다 오면 닉네임은 다시 채우고 비밀번호는 비운다', async () => {
    let signups = 0;
    const post = vi.fn((url: string) => {
      if (url.endsWith('/verify')) {
        return Promise.resolve({
          email: 'new@example.com',
          expiresAt: '2026-12-03T00:30:00Z',
          expiresInSeconds: 1800,
          extensionsLeft: 10,
        });
      }
      if (url.endsWith('/signup') && signups++ === 0) {
        return Promise.reject(
          new ApiError('conflict', 409, {
            code: 'verification-required',
            detail: '이메일 인증부터 다시 해 주세요.',
          }),
        );
      }
      return Promise.resolve(url.endsWith('/signup') ? { status: 'ACTIVE' } : undefined);
    });
    renderSignup(post as never);
    await chooseAdult();
    const verify = async () => {
      fireEvent.change(await screen.findByLabelText(/이메일/), {
        target: { value: 'new@example.com' },
      });
      fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
      fireEvent.change(await screen.findByLabelText(/인증 코드/), { target: { value: '123456' } });
      fireEvent.click(screen.getByRole('button', { name: '확인' }));
    };
    await verify();
    fireEvent.change(await screen.findByLabelText(/닉네임/), { target: { value: '느린별' } });
    fireEvent.change(screen.getByLabelText('비밀번호 (필수)'), {
      target: { value: 'correct horse battery staple' },
    });
    fireEvent.change(screen.getByLabelText(/비밀번호 확인/), {
      target: { value: 'correct horse battery staple' },
    });

    fireEvent.click(screen.getByLabelText(TERMS_AGREEMENT));
    fireEvent.click(screen.getByRole('button', { name: '가입하기' }));
    expect(await screen.findByText('이메일 인증부터 다시 해 주세요.')).toBeTruthy();
    await verify();

    expect(await screen.findByLabelText(/닉네임/)).toHaveProperty('value', '느린별');
    expect(screen.getByLabelText('비밀번호 (필수)')).toHaveProperty('value', '');
    expect(document.querySelector('[data-kasl-member-draft-kept]')?.textContent).toContain(
      '비밀번호는 다시 입력해 주세요',
    );
    // 동의도 되살리지 않는다: 이용약관은 그때 보이는 버전에 다시 동의한다
    expect(screen.getByLabelText(TERMS_AGREEMENT)).toHaveProperty('checked', false);
  });

  it('이용약관에 동의하지 않으면 보내지 않고, 동의하는 사이 약관이 바뀌면 새 버전으로 다시 동의를 받는다', async () => {
    let version = 1;
    const get = vi.fn(() =>
      Promise.resolve({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        privacyPolicyPending: false,
        termsVersion: version,
        termsEffectiveFrom: '2026-11-30T15:00:00Z',
        termsPending: false,
        keepLoginDays: 30,
        keepLoginEnabled: true,
        loginLockMinutes: 30,
        guardianConsentAvailable: false,
        guardianStatementVersion: '3',
        guardianProviders: [],
        extensions: [],
      }),
    );
    const post = vi.fn((url: string, body?: unknown) => {
      if (url.endsWith('/verify')) {
        return Promise.resolve({
          email: 'new@example.com',
          expiresAt: '2026-12-03T00:30:00Z',
          expiresInSeconds: 1800,
          extensionsLeft: 10,
        });
      }
      if (!url.endsWith('/signup')) return Promise.resolve(undefined);
      if ((body as { termsVersion: number }).termsVersion === 1) {
        version = 2;
        return Promise.reject(
          new ApiError('conflict', 409, {
            code: 'terms-changed',
            detail: '이용약관이 방금 변경되었습니다. 변경된 약관을 확인하고 다시 동의해 주세요.',
          }),
        );
      }
      return Promise.resolve({ status: 'ACTIVE' });
    });
    const client = { ...fakeClient(post as never), get: get as never };
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <SignupPage {...context} />);
    await chooseAdult();
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    fireEvent.change(await screen.findByLabelText(/인증 코드/), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    fireEvent.change(await screen.findByLabelText(/닉네임/), { target: { value: '느린별' } });
    for (const label of ['비밀번호 (필수)', /비밀번호 확인/]) {
      fireEvent.change(screen.getByLabelText(label), {
        target: { value: 'correct horse battery staple' },
      });
    }
    const submit = () => fireEvent.click(screen.getByRole('button', { name: '가입하기' }));
    const signups = () => post.mock.calls.filter(([url]) => url.endsWith('/auth/signup'));

    // 약관은 새 창으로 연다(같은 탭으로 가면 적은 값이 사라진다)
    expect(screen.getByRole('link', { name: /^이용약관 보기/ }).getAttribute('target')).toBe(
      '_blank',
    );
    expect(screen.getByRole('link', { name: /^개인정보 처리방침/ }).getAttribute('target')).toBe(
      '_blank',
    );
    submit();
    expect(await screen.findByText('이용약관에 동의해야 가입할 수 있습니다.')).toBeTruthy();
    expect(signups()).toHaveLength(0);
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByLabelText(/버전 1/));
    });

    fireEvent.click(screen.getByLabelText(/버전 1/));
    submit();
    const changed = await screen.findByLabelText(/버전 2/);
    expect(await screen.findByText(/이용약관이 방금 변경되었습니다/)).toBeTruthy();
    expect(changed).toHaveProperty('checked', false);
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByLabelText(/버전 2/));
    });
    expect(screen.getByLabelText(/닉네임/)).toHaveProperty('value', '느린별');

    fireEvent.click(screen.getByLabelText(/버전 2/));
    submit();
    expect(await screen.findByText(/가입했습니다/)).toBeTruthy();
    expect(signups().map(([, body]) => (body as { termsVersion: number }).termsVersion)).toEqual([
      1, 2,
    ]);
  });

  it('더 받는 정보는 비울 수 없는 칸만 필수이고, 모두 선택이면 빈 채로도 가입한다', async () => {
    const post = vi.fn((url: string, _body?: unknown) =>
      Promise.resolve(
        url.endsWith('/verify')
          ? {
              email: 'new@example.com',
              expiresAt: '2026-12-03T00:30:00Z',
              expiresInSeconds: 1800,
              extensionsLeft: 10,
            }
          : { status: 'ACTIVE' },
      ),
    );
    renderSignup(post as never, [
      {
        key: 'profile',
        requiredAtSignup: true,
        sensitiveConsent: null,
        fields: [
          extensionField('department', '소속', { required: true }),
          extensionField('phone', '연락처'),
        ],
      },
      {
        key: 'hobby',
        requiredAtSignup: true,
        sensitiveConsent: null,
        fields: [extensionField('name', '취미')],
      },
    ]);
    await chooseAdult();
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    fireEvent.change(await screen.findByLabelText(/인증 코드/), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    fireEvent.change(await screen.findByLabelText(/닉네임/), { target: { value: '느린별' } });
    for (const label of ['비밀번호 (필수)', /비밀번호 확인/]) {
      fireEvent.change(screen.getByLabelText(label), {
        target: { value: 'correct horse battery staple' },
      });
    }
    fireEvent.click(screen.getByLabelText(/버전 1/));
    const submit = () => fireEvent.click(screen.getByRole('button', { name: '가입하기' }));
    const signups = () => post.mock.calls.filter(([url]) => url.endsWith('/auth/signup'));

    submit();
    await waitFor(() => {
      expect(screen.getByLabelText(/소속/).getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getByLabelText(/연락처/).getAttribute('aria-invalid')).not.toBe('true');
    expect(signups()).toHaveLength(0);

    fireEvent.change(screen.getByLabelText(/소속/), { target: { value: '사무국' } });
    submit();
    expect(await screen.findByText(/가입했습니다/)).toBeTruthy();
    expect((signups()[0]?.[1] as { extensions: unknown }).extensions).toEqual({
      profile: { department: '사무국' },
      hobby: {},
    });
  });

  it('형식이 있는 더 받는 정보: 다 입력하지 않은 날짜와 범위 밖의 수는 막고, 고친 값은 형식대로 보낸다', async () => {
    const post = vi.fn((url: string, _body?: unknown) =>
      Promise.resolve(
        url.endsWith('/verify')
          ? {
              email: 'new@example.com',
              expiresAt: '2026-12-03T00:30:00Z',
              expiresInSeconds: 1800,
              extensionsLeft: 10,
            }
          : { status: 'ACTIVE' },
      ),
    );
    renderSignup(post as never, [
      { key: 'club', requiredAtSignup: false, sensitiveConsent: null, fields: CLUB_FIELDS },
    ]);
    await chooseAdult();
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    fireEvent.change(await screen.findByLabelText(/인증 코드/), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    fireEvent.change(await screen.findByLabelText(/닉네임/), { target: { value: '느린별' } });
    for (const label of ['비밀번호 (필수)', /비밀번호 확인/]) {
      fireEvent.change(screen.getByLabelText(label), {
        target: { value: 'correct horse battery staple' },
      });
    }
    fireEvent.click(screen.getByLabelText(/버전 1/));
    const submit = () => fireEvent.click(screen.getByRole('button', { name: '가입하기' }));
    const signups = () => post.mock.calls.filter(([url]) => url.endsWith('/auth/signup'));

    const joined = screen.getByLabelText<HTMLInputElement>('가입한 날 (선택)');
    Object.defineProperty(joined, 'validity', { configurable: true, value: { badInput: true } });
    fireEvent.blur(joined);
    fireEvent.change(screen.getByLabelText('기수 (선택)'), { target: { value: '100' } });
    submit();
    await waitFor(() => {
      expect(joined.getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getByLabelText('기수 (선택)').getAttribute('aria-invalid')).toBe('true');
    // 다른 칸을 적었으므로 저장에 필요한 칸도 채우라고 알린다
    expect(screen.getByText('모임 이름을 입력해 주세요.')).toBeTruthy();
    expect(signups()).toHaveLength(0);

    Object.defineProperty(joined, 'validity', { configurable: true, value: { badInput: false } });
    fireEvent.change(joined, { target: { value: '2020-03-01' } });
    fireEvent.change(screen.getByLabelText('기수 (선택)'), { target: { value: '12' } });
    fireEvent.change(screen.getByLabelText('모임 이름 (선택)'), { target: { value: '독서회' } });
    fireEvent.click(screen.getByLabelText('운영진 (선택)'));
    fireEvent.click(screen.getByRole('combobox', { name: /활동 지역/ }));
    fireEvent.click(await screen.findByRole('option', { name: '부산' }));
    submit();
    expect(await screen.findByText(/가입했습니다/)).toBeTruthy();
    expect((signups()[0]?.[1] as { extensions: unknown }).extensions).toEqual({
      club: { name: '독서회', region: 'BUSAN', joined: '2020-03-01', term: 12, leader: true },
    });
  });

  it('비밀번호 칸: 규칙은 늘 보이고, 한글을 받지 않는 이유는 (?) 버튼 바로 아래, 칸 앞에 펼친다. 법 근거 버튼은 없다', async () => {
    const post = vi.fn((url: string) =>
      Promise.resolve(
        url.endsWith('/verify')
          ? {
              email: 'new@example.com',
              expiresAt: '2026-12-03T00:30:00Z',
              expiresInSeconds: 1800,
              extensionsLeft: 10,
            }
          : undefined,
      ),
    );
    renderSignup(post as never);
    await chooseAdult();
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    fireEvent.change(await screen.findByLabelText(/인증 코드/), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));

    const password = await screen.findByLabelText('비밀번호 (필수)');
    expect(password.getAttribute('aria-describedby')).not.toBeNull();
    const rule = document.getElementById(password.getAttribute('aria-describedby') ?? '');
    expect(rule?.textContent).toContain('한글은 사용할 수 없습니다.');
    const more = screen.getByRole('button', { name: '비밀번호 도움말' });
    expect(more.getAttribute('aria-expanded')).toBe('false');
    const panel = document.getElementById(more.getAttribute('aria-controls') ?? '');
    expect(panel?.hidden).toBe(true);
    expect(panel?.textContent).toContain('입력기에 따라');
    fireEvent.click(more);
    expect(more.getAttribute('aria-expanded')).toBe('true');
    expect(panel?.hidden).toBe(false);
    expect(more.parentElement?.nextElementSibling).toBe(panel);
    expect(
      panel!.compareDocumentPosition(password) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    // 펼친 글은 칸의 설명(aria-describedby)에 넣지 않는다: 칸에 닿을 때마다 읽히지 않게
    expect(password.getAttribute('aria-describedby')?.split(' ')).not.toContain(panel?.id);
    expect(screen.queryByRole('button', { name: /관련 법령/ })).toBeNull();
  });

  it('틀린 코드는 칸 옆에서 서버의 글(남은 입력 수)로 알리고, 여섯 자리가 아니면 보내지 않는다', async () => {
    const post = vi.fn((url: string) =>
      url.endsWith('/verify')
        ? Promise.reject(
            new ApiError('validation', 400, {
              code: 'code-invalid',
              detail: '인증 코드가 맞지 않습니다. 4번 더 입력할 수 있습니다.',
              attemptsLeft: 4,
            }),
          )
        : Promise.resolve(undefined),
    );
    renderSignup(post as never);
    await chooseAdult();
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    const code = await screen.findByLabelText(/인증 코드/);

    fireEvent.change(code, { target: { value: '12' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    expect(await screen.findByText(/인증 코드는 숫자 6자리입니다/)).toBeTruthy();
    expect(post).toHaveBeenCalledTimes(1);

    fireEvent.change(code, { target: { value: '000000' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    expect(
      await screen.findByText('인증 코드가 맞지 않습니다. 4번 더 입력할 수 있습니다.'),
    ).toBeTruthy();
    expect(code.getAttribute('aria-invalid')).toBe('true');
  });

  it('[코드 다시 받기]는 같은 주소로 다시 요청하고 앞 코드를 쓸 수 없다고 알린다', async () => {
    const post = vi.fn((_url: string) => Promise.resolve(undefined));
    renderSignup(post as never);
    await chooseAdult();
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    fireEvent.click(await screen.findByRole('button', { name: '코드 다시 받기' }));

    expect(
      await screen.findByText(
        'new@example.com 주소로 새 코드를 보냈습니다. 앞서 받은 코드는 사용할 수 없습니다.',
      ),
    ).toBeTruthy();
    expect(post.mock.calls.map(([url]) => url)).toEqual([
      '/api/member/auth/signup/code',
      '/api/member/auth/signup/code',
    ]);
  });
});

describe('처리방침이나 이용약관을 시행하기 전의 가입 화면', () => {
  const Blank = () => <p>…</p>;

  it.each([
    ['privacyPolicyPending', { privacyPolicyPending: true }],
    ['termsPending', { termsPending: true, termsVersion: null, termsEffectiveFrom: null }],
  ])(
    '가입 설정의 %s가 참이면 양식 대신 "준비 중" 안내와 로그인 링크만 보이고 아무것도 보내지 않는다',
    async (_name, pending) => {
      const get = vi.fn(() =>
        Promise.resolve({
          signupMode: 'OPEN',
          under14: 'BLOCK',
          passwordMinLength: 15,
          passwordMaxLength: 128,
          consents: [],
          policyVersion: null,
          privacyPolicyPending: false,
          keepLoginDays: 30,
          keepLoginEnabled: true,
          loginLockMinutes: 30,
          guardianConsentAvailable: false,
          termsVersion: 1,
          termsEffectiveFrom: '2026-11-30T15:00:00Z',
          termsPending: false,
          guardianStatementVersion: '3',
          guardianProviders: [],
          extensions: [],
          ...pending,
        }),
      );
      const post = vi.fn(() => Promise.resolve(undefined));
      const client = { ...fakeClient(post as never), get: get as never };
      const context = pageContext({ loading: Blank, failed: Blank, client });
      renderPage(() => <SignupPage {...context} />);

      expect(
        await screen.findByText(
          '가입을 준비하고 있습니다. 이용약관과 개인정보 처리방침을 공개한 뒤에 가입해 주세요.',
        ),
      ).toBeDefined();
      // 링크만 있으면 무엇을 하라는 것인지 알 수 없다: 누구를 위한 링크인지 함께 적는다
      expect(screen.getByRole('link', { name: '로그인' }).parentElement?.textContent).toBe(
        '이미 회원이신가요?로그인',
      );
      expect(screen.queryByLabelText('만 14세 이상입니다')).toBeNull();
      expect(post).not.toHaveBeenCalled();
    },
  );
});

/** 보호자가 가입·되살리기에 동의할 때 따로 체크하는 확인 문구 둘 */
const GUARDIAN_CONTRACT =
  '아동의 법정대리인으로서 아동이 이용약관에 따라 회원으로 가입해 이용하는 것에 동의합니다 (필수)';
const GUARDIAN_PRIVACY = '아동의 법정대리인으로서 아동의 개인정보 처리에 동의합니다 (필수)';
const GUARDIAN_REQUIRED = '보호자께서 확인 문구에 직접 체크해 주세요.';

async function checkGuardianStatements() {
  fireEvent.click(await screen.findByLabelText(GUARDIAN_CONTRACT));
  fireEvent.click(screen.getByLabelText(GUARDIAN_PRIVACY));
}

/** 본인인증 창을 닫거나 취소했을 때의 안내 */
const CANCELLED = '본인인증을 취소했습니다. 다시 하려면 아래 버튼을 눌러 주세요.';

describe('만 14세 미만 가입: 그 자리 보호자 동의', () => {
  const Blank = () => <p>…</p>;
  const notice = { siteName: '데모문화재단', contact: '02-0000-0000' };

  function renderChildSignup(
    post: ApiClient['post'],
    available: boolean,
    verifyIdentity?: (start: { requestId: string }) => Promise<Record<string, string> | null>,
  ) {
    const get = vi.fn(() =>
      Promise.resolve({
        signupMode: 'OPEN',
        under14: 'GUARDIAN_CONSENT',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: null,
        keepLoginDays: 30,
        keepLoginEnabled: true,
        loginLockMinutes: 30,
        guardianConsentAvailable: available,
        termsVersion: 1,
        termsEffectiveFrom: '2026-11-30T15:00:00Z',
        termsPending: false,
        guardianStatementVersion: '3',
        guardianProviders: available ? ['fake-identity'] : [],
        extensions: [],
      }),
    );
    const client = { ...fakeClient(post), get: get as never };
    const context = pageContext({
      loading: Blank,
      failed: Blank,
      client,
      guardianNotice: notice,
      identityLabels: { 'fake-identity': '시험용' },
      ...(verifyIdentity === undefined ? {} : { verifyIdentity }),
    });
    renderPage(() => <SignupPage {...context} />);
  }

  /** 첫 단계: 나이 질문은 두 선택지를 같은 무게로 보이고 어느 쪽도 미리 고르지 않는다 */
  async function chooseChild() {
    const over = await screen.findByLabelText<HTMLInputElement>('만 14세 이상입니다');
    const under = screen.getByLabelText<HTMLInputElement>('만 14세 미만입니다');
    expect([over.checked, under.checked]).toEqual([false, false]);
    fireEvent.click(under);
  }

  it('만 14세 미만을 고르면 아동 안내를 보이고, 보호자가 확인 문구를 체크해야 본인인증을 시작하며, 동의한 뒤에야 이메일을 묻는다', async () => {
    const post = vi.fn((url: string) =>
      Promise.resolve(
        url.endsWith('/guardian/start')
          ? { provider: 'fake-identity', requestId: 'r-1', expiresAt: '', parameters: {} }
          : url.endsWith('/guardian/verify')
            ? { purpose: 'SIGNUP', validUntil: '2026-12-03T00:30:00Z', status: null }
            : url.endsWith('/verify')
              ? {
                  email: 'kid@example.com',
                  expiresAt: '2026-12-03T00:30:00Z',
                  expiresInSeconds: 1800,
                  extensionsLeft: 10,
                }
              : url.endsWith('/signup')
                ? { status: 'ACTIVE' }
                : undefined,
      ),
    );
    const verify = vi.fn(() => Promise.resolve({ token: 'vendor-result' }));
    renderChildSignup(post as never, true, verify);
    await chooseChild();
    expect(screen.getByText(/데모문화재단\(연락처: 02-0000-0000\)/)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: '다음' }));

    // 보호자 단계: 아동의 정보(이메일)를 묻지 않는다
    const consent = await screen.findByRole('button', {
      name: '시험용 휴대폰 본인인증으로 동의하기',
    });
    expect(screen.queryByLabelText(/^이메일/)).toBeNull();
    fireEvent.click(consent);
    expect(await screen.findAllByText(GUARDIAN_REQUIRED)).toHaveLength(2);
    // 오류가 난 첫 체크 칸으로 초점이 간다
    const contract = screen.getByLabelText<HTMLInputElement>(GUARDIAN_CONTRACT);
    const privacy = screen.getByLabelText<HTMLInputElement>(GUARDIAN_PRIVACY);
    await waitFor(() => {
      expect(document.activeElement).toBe(contract);
    });
    expect(post).not.toHaveBeenCalled();

    // 하나만 체크하면 그 칸의 오류만 사라지고, 다시 눌러도 빠진 칸으로 돌아간다
    fireEvent.click(contract);
    expect(screen.getAllByText(GUARDIAN_REQUIRED)).toHaveLength(1);
    expect(contract.getAttribute('aria-invalid')).toBeNull();
    expect(privacy.getAttribute('aria-invalid')).toBe('true');
    fireEvent.click(consent);
    await waitFor(() => {
      expect(document.activeElement).toBe(privacy);
    });
    expect(post).not.toHaveBeenCalled();

    fireEvent.click(privacy);
    expect(screen.queryByText(GUARDIAN_REQUIRED)).toBeNull();
    fireEvent.click(consent);
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'kid@example.com' },
    });
    expect(post.mock.calls.slice(0, 2)).toEqual([
      [
        '/api/member/auth/guardian/start',
        { purpose: 'SIGNUP', provider: 'fake-identity', statementVersion: '3' },
      ],
      [
        '/api/member/auth/guardian/verify',
        { purpose: 'SIGNUP', provider: 'fake-identity', response: { token: 'vendor-result' } },
      ],
    ]);
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    fireEvent.change(await screen.findByLabelText(/인증 코드/), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    // 나이는 이미 물었다: 정보 단계에는 나이 질문이 없다
    fireEvent.change(await screen.findByLabelText(/닉네임/), { target: { value: '꼬마별' } });
    expect(screen.queryByLabelText('만 14세 미만입니다')).toBeNull();
    fireEvent.change(screen.getByLabelText(/^비밀번호 \(/), {
      target: { value: 'Maple-Harbor-Lantern-27' },
    });
    fireEvent.change(screen.getByLabelText(/^비밀번호 확인/), {
      target: { value: 'Maple-Harbor-Lantern-27' },
    });
    fireEvent.click(screen.getByLabelText(TERMS_AGREEMENT));
    fireEvent.click(screen.getByRole('button', { name: '가입하기' }));

    await waitFor(() => {
      expect(post).toHaveBeenCalledWith(
        '/api/member/auth/signup',
        expect.objectContaining({ ageOver14: false, termsVersion: 1 }),
      );
    });
  });

  it('본인인증 결과가 성인이 아니면 서버의 글로 알리고 다음 단계로 가지 않는다', async () => {
    const post = vi.fn((url: string) =>
      url.endsWith('/guardian/verify')
        ? Promise.reject(
            new ApiError('validation', 400, {
              code: 'validation',
              errors: [
                {
                  field: 'response',
                  message: '본인인증 결과 성인이 아니어서 법정대리인으로 동의할 수 없습니다.',
                },
              ],
            }),
          )
        : Promise.resolve({
            provider: 'fake-identity',
            requestId: 'r-1',
            expiresAt: '',
            parameters: {},
          }),
    );
    renderChildSignup(post as never, true, () => Promise.resolve({ token: 'minor' }));
    await chooseChild();
    fireEvent.click(screen.getByRole('button', { name: '다음' }));
    await checkGuardianStatements();
    fireEvent.click(screen.getByRole('button', { name: '시험용 휴대폰 본인인증으로 동의하기' }));

    expect(
      await screen.findByText(/성인이 아니어서 법정대리인으로 동의할 수 없습니다/),
    ).toBeTruthy();
    expect(screen.queryByLabelText(/^이메일/)).toBeNull();
  });

  it('보호자가 인증 창을 닫거나 취소하면(null) 오류가 아니라 취소했다고 알리고, 결과를 서버로 보내지 않는다', async () => {
    const post = vi.fn(() =>
      Promise.resolve({
        provider: 'fake-identity',
        requestId: 'r-1',
        expiresAt: '',
        parameters: {},
      }),
    );
    renderChildSignup(post as never, true, () => Promise.resolve(null));
    await chooseChild();
    fireEvent.click(screen.getByRole('button', { name: '다음' }));
    await checkGuardianStatements();
    fireEvent.click(screen.getByRole('button', { name: '시험용 휴대폰 본인인증으로 동의하기' }));

    const text = await screen.findByText(CANCELLED);
    expect(text.closest('[role="status"]')).not.toBeNull();
    expect(screen.queryByText(/처리하지 못했습니다/)).toBeNull();
    expect(post).toHaveBeenCalledTimes(1);
  });

  it('본인인증 업체가 없으면 만 14세 미만 가입을 받지 않는다고 알리고 다음으로 가지 않는다', async () => {
    const post = vi.fn(() => Promise.resolve(undefined));
    renderChildSignup(post as never, false);
    await chooseChild();
    // 고르면 바로 알리고, 다음을 누르면 칸의 오류로 바꾼다. 같은 글을 두 번 보이지 않는다
    const message = '이 사이트는 만 14세 미만의 가입을 받지 않습니다.';
    expect(screen.getAllByText(message)).toHaveLength(1);

    fireEvent.click(screen.getByRole('button', { name: '다음' }));
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-member-under14]')).toBeNull();
    });
    expect(screen.getAllByText(message)).toHaveLength(1);
    expect(screen.queryByLabelText(/^이메일/)).toBeNull();
    expect(post).not.toHaveBeenCalled();
  });
});

describe('만 14세 미만 확인됨: 로그인 화면의 보호자 동의', () => {
  const Blank = () => <p>…</p>;

  it('표시된 계정으로 로그인하면 기한을 알리고, 보호자가 그 자리에서 동의하면 다시 로그인하라고 알린다', async () => {
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.endsWith('/two-step')
          ? undefined
          : {
              signupMode: 'OPEN',
              under14: 'GUARDIAN_CONSENT',
              passwordMinLength: 15,
              passwordMaxLength: 128,
              consents: [],
              policyVersion: null,
              keepLoginDays: 30,
              keepLoginEnabled: true,
              loginLockMinutes: 30,
              guardianConsentAvailable: true,
              termsVersion: 1,
              termsEffectiveFrom: '2026-11-30T15:00:00Z',
              termsPending: false,
              guardianStatementVersion: '3',
              guardianProviders: ['fake-identity'],
              extensions: [],
            },
      ),
    );
    const post = vi.fn((url: string) =>
      url.endsWith('/login')
        ? Promise.reject(
            new ApiError('forbidden', 403, {
              code: 'member-not-active',
              memberStatus: 'GUARDIAN_REQUIRED',
              guardianConsentAvailable: true,
              guardianDeadline: '2026-12-17T00:00:00Z',
            }),
          )
        : Promise.resolve(
            url.endsWith('/guardian/start')
              ? { provider: 'fake-identity', requestId: 'r-9', expiresAt: '', parameters: {} }
              : { purpose: 'RESTORE', validUntil: null, status: 'ACTIVE' },
          ),
    );
    const context = pageContext({
      loading: Blank,
      failed: Blank,
      client: { ...fakeClient(post as never), get: get as never },
      identityLabels: { 'fake-identity': '시험용' },
      verifyIdentity: () => Promise.resolve({ token: 'vendor-result' }),
    });
    renderPage(() => <LoginPage {...context} />);
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'kid@example.com' },
    });
    fireEvent.change(screen.getByLabelText(/^비밀번호/), { target: { value: 'secret-password' } });
    fireEvent.click(screen.getByRole('button', { name: '로그인' }));

    expect(
      await screen.findByText(/만 14세 미만으로 확인되어 계정 이용이 중지되었습니다/),
    ).toBeTruthy();
    await checkGuardianStatements();
    fireEvent.click(screen.getByRole('button', { name: '시험용 휴대폰 본인인증으로 동의하기' }));

    expect(
      await screen.findByText('보호자의 동의를 받았습니다. 다시 로그인해 주세요.'),
    ).toBeTruthy();
    expect(post).toHaveBeenCalledWith('/api/member/auth/guardian/verify', {
      purpose: 'RESTORE',
      provider: 'fake-identity',
      response: { token: 'vendor-result' },
    });
  });
});

describe('로그인한 뒤 돌아갈 주소', () => {
  it('이 사이트 안의 경로만 받는다', () => {
    expect(safeNext('/member-posts/3?page=2')).toBe('/member-posts/3?page=2');
    expect(safeNext('/member-posts/3#comment-12')).toBe('/member-posts/3#comment-12');
    expect(safeNext('//evil.example.com#comment-12')).toBeNull();
    expect(safeNext(null)).toBeNull();
    expect(safeNext('//evil.example.com')).toBeNull();
    expect(safeNext('/\\evil.example.com')).toBeNull();
    expect(safeNext('https://evil.example.com')).toBeNull();
    expect(safeNext('member/me')).toBeNull();
  });

  it('제어 문자와 공백이 든 주소는 버린다(브라우저가 탭·개행을 지우면 다른 사이트 주소가 된다)', () => {
    expect(safeNext('/\t/evil.example.com/x')).toBeNull();
    expect(safeNext('/\n/evil.example.com')).toBeNull();
    expect(safeNext('/\r/evil.example.com')).toBeNull();
    expect(safeNext('/\u0000/evil.example.com')).toBeNull();
    expect(safeNext('/ /evil.example.com')).toBeNull();
    expect(safeNext('/member-posts/3\u007f')).toBeNull();
  });

  it('쿼리와 해시가 붙은 이 사이트의 경로는 그대로 돌려준다', () => {
    expect(safeNext('/member/me?tab=posts#recent')).toBe('/member/me?tab=posts#recent');
  });
});

describe('라우트', () => {
  it('메일의 링크가 가리키는 주소를 모두 담고 라우트 목록 검사를 통과한다(가입·이메일 변경은 코드라 따로 여는 주소가 없다)', () => {
    const Blank = () => <p>…</p>;
    const routes = createMemberRoutes({ loading: Blank, failed: Blank });
    expect(routes.map((route) => route.path)).toEqual([
      MEMBER_LOGIN_PATH,
      '/member/signup',
      '/member/reset-password',
      '/member/invite',
      '/member/usage-notice',
      '/member/me',
      '/member/social/callback/:provider',
    ]);
    expect(validateRoutes(routes, config)).toEqual([]);

    // 소셜 제공자가 돌려보내는 주소는 자리 값이 있어 서버가 HTML 템플릿을 내주는 라우트다.
    // 회원 모듈의 백엔드가 이 주소의 제공자를 늘 내놓는다(등록되지 않은 제공자의 이름이면 404)
    expect(routes.at(-1)).toMatchObject({
      path: '/member/social/callback/:provider',
      render: 'server',
    });
  });
});

describe('신고 접수 부품', () => {
  it('사유를 고르지 않으면 보내지 않고 칸 옆에서 알린다', async () => {
    const post = vi.fn(() => Promise.resolve({ receivedAt: '2026-11-28T00:00:00Z' }));
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        client={fakeClient(post as never)}
      />
    ));

    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

    const reason = await screen.findByLabelText(/^신고 사유/);
    await waitFor(() => {
      expect(reason.getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getByText('신고 사유를 선택해 주세요.')).toBeTruthy();
    expect(document.activeElement).toBe(reason);
    expect(post).not.toHaveBeenCalled();
  });

  it('사유와 내용을 보내고 접수 결과로 초점을 옮긴다. 빈 내용은 보내지 않는다', async () => {
    const post = vi.fn(() =>
      Promise.resolve({
        receivedAt: '2026-11-28T00:00:00Z',
        formalToken: null,
        formalExpiresAt: null,
        reviewProvision: false,
      }),
    );
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        client={fakeClient(post as never)}
      />
    ));

    // 불법촬영물 신고는 글을 가려 둘 수 있다는 것과, 성적인 내용이 아닌 사진은 권리 침해로 신고한다는 것을 사유 칸에 이어 알린다
    const reason = screen.getByLabelText(/^신고 사유/);
    const help = document.getElementById(
      (reason.getAttribute('aria-describedby') ?? '').split(' ')[0] ?? '',
    );
    expect(help?.textContent).toContain('해당 글을 숨김 처리해 둘 수 있습니다');
    expect(help?.textContent).toContain('"권리 침해"(초상권·사생활 침해)로 신고해 주세요.');
    chooseOption(reason, 'SPAM');
    fireEvent.change(screen.getByLabelText(/^자세한 내용/), { target: { value: '   ' } });
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

    // 비회원이 연락처 없이 신고했으므로 결과를 따로 알리지 않는다는 것까지 말한다
    const done = await screen.findByText(
      '신고를 접수했습니다. 관리자가 확인합니다. 처리 결과는 따로 알려 드리지 않습니다.',
    );
    expect(post).toHaveBeenCalledWith(MEMBER_REPORTS_URL, {
      targetType: 'member-post',
      targetId: 7,
      reason: 'SPAM',
    });
    await waitFor(() => {
      expect(document.activeElement).toBe(done);
    });
  });

  it('회원의 신고는 처리 결과를 회원 이메일로 알린다고 접수 안내에 적는다', async () => {
    const post = vi.fn(() =>
      Promise.resolve({
        receivedAt: '2026-11-28T00:00:00Z',
        formalToken: null,
        formalExpiresAt: null,
        reviewProvision: false,
      }),
    );
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        signedIn
        client={fakeClient(post as never)}
      />
    ));
    chooseOption(screen.getByLabelText(/^신고 사유/), 'SPAM');
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    expect(
      await screen.findByText(
        '신고를 접수했습니다. 관리자가 확인하고 처리 결과를 회원 정보의 이메일로 알려 드립니다.',
      ),
    ).toBeTruthy();
  });

  it('불법촬영물 신고는 세부 사유를 하나 이상 골라야 보낸다', async () => {
    const post = vi.fn();
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        client={fakeClient(post as never)}
      />
    ));

    chooseOption(screen.getByRole('combobox', { name: /^신고 사유/ }), 'ILLEGAL_FILMING');
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

    expect(await screen.findByText('해당하는 종류를 하나 이상 선택해 주세요.')).toBeTruthy();
    expect(post).not.toHaveBeenCalled();
  });

  it('불법촬영물 신고를 받으면 정식 신고서를 이어서 받고, 동의 없이는 보내지 않는다', async () => {
    const post = vi.fn((url: string) =>
      Promise.resolve(
        url === MEMBER_REPORTS_URL
          ? {
              receivedAt: '2026-11-28T00:00:00Z',
              formalToken: 'tok',
              formalExpiresAt: null,
              reviewProvision: false,
            }
          : { receivedAt: '2026-11-28T00:00:00Z', noticeDueOn: '2026-12-12' },
      ),
    );
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        client={fakeClient(post as never)}
      />
    ));
    chooseOption(screen.getByRole('combobox', { name: /^신고 사유/ }), 'ILLEGAL_FILMING');
    fireEvent.click(screen.getByRole('checkbox', { name: /^아동·청소년성착취물/ }));
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));
    await screen.findByRole('heading', { name: /^정식 신고·삭제요청서/ });
    expect(post).toHaveBeenCalledWith(MEMBER_REPORTS_URL, {
      targetType: 'member-post',
      targetId: 7,
      reason: 'ILLEGAL_FILMING',
      illegalKinds: ['CHILD_SEXUAL_EXPLOITATION'],
    });

    fireEvent.change(screen.getByLabelText(/^성명/), { target: { value: '시험 이름' } });
    fireEvent.change(screen.getByLabelText(/^휴대폰 번호/), { target: { value: '010-0000-0000' } });
    fireEvent.change(screen.getByLabelText(/^이메일/), { target: { value: 'a@example.org' } });
    fireEvent.click(screen.getByRole('button', { name: '정식 신고서 제출' }));
    expect(await screen.findByText(/개인정보 수집·이용에 동의해 주세요/)).toBeTruthy();
    expect(post).toHaveBeenCalledTimes(1);

    // 반드시 체크해야 하는 동의는 레이블에 "(필수)"가 있다
    expect(
      screen.getByRole('checkbox', { name: /^위 개인정보 수집·이용에 동의합니다 ?\(필수\)$/ }),
    ).toHaveProperty('required', true);
    fireEvent.click(screen.getByRole('checkbox', { name: /수집·이용에 동의합니다/ }));
    fireEvent.click(screen.getByRole('button', { name: '정식 신고서 제출' }));
    expect(await screen.findByText(/2026\. 12\. 12\.까지/)).toBeTruthy();
    expect(post).toHaveBeenLastCalledWith(MEMBER_REPORT_FORMAL_URL, {
      token: 'tok',
      name: '시험 이름',
      phone: '010-0000-0000',
      email: 'a@example.org',
      consent: true,
    });
  });

  it('횟수 제한에 걸리고 서버가 기다릴 시간을 알려 주면 몇 분 뒤인지 보인다', async () => {
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        client={fakeClient(
          vi.fn(() =>
            Promise.reject(
              new ApiError('rate-limited', 429, { code: 'too-many-requests' }, { retryAfter: 601 }),
            ),
          ),
        )}
      />
    ));
    chooseOption(screen.getByRole('combobox', { name: /^신고 사유/ }), 'SPAM');
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

    expect(
      await screen.findByText('요청이 너무 잦습니다. 11분 뒤에 다시 시도해 주세요.'),
    ).toBeDefined();
  });

  it('횟수 제한에 걸리면 입력을 그대로 두고 까닭을 알린다', async () => {
    const post = vi.fn(() =>
      Promise.reject(new ApiError('rate-limited', 429, { code: 'too-many-requests' })),
    );
    renderPage(() => (
      <ReportDialog
        open
        title="이 글 신고하기"
        onClose={() => undefined}
        targetType="member-post"
        targetId={7}
        client={fakeClient(post)}
      />
    ));
    chooseOption(screen.getByRole('combobox', { name: /^신고 사유/ }), 'SPAM');
    fireEvent.click(screen.getByRole('button', { name: '신고하기' }));

    const alert = await screen.findByText('요청이 너무 잦습니다. 잠시 뒤에 다시 시도해 주세요.');
    expect(alert.getAttribute('role')).toBe('alert');
    expect(chosenValue(screen.getByRole('combobox', { name: /^신고 사유/ }))).toBe('SPAM');
  });
});

/** 주소별 응답을 가진 가짜 클라이언트. 부른 요청을 `METHOD 주소`로 적어 둔다 */
function stubClient(routes: Record<string, (body: unknown) => unknown>) {
  const calls: { key: string; body: unknown }[] = [];
  const call = (method: string) => (url: string, body?: unknown) => {
    calls.push({ key: `${method} ${url}`, body });
    const route = routes[`${method} ${url}`];
    if (route === undefined) return Promise.reject(new ApiError('not-found', 404, {}));
    // 응답을 만드는 함수가 던지면 거부된 요청이 된다
    return new Promise((resolve) => {
      resolve(route(body));
    });
  };
  const client = {
    request: (method: string, url: string, body?: unknown) => call(method)(url, body),
    get: call('GET'),
    post: call('POST'),
    put: call('PUT'),
    patch: call('PATCH'),
    delete: call('DELETE'),
    download: () => Promise.reject(new Error('부르지 않는 요청')),
    use: () => () => undefined,
  } as unknown as ApiClient;
  return { client, calls };
}

function renderRoutes(routes: PublicRoute[], path: string, state: unknown = null) {
  const NotFound = () => <p>없는 주소</p>;
  const router = createMemoryRouter(
    createPublicRoutes(routes, { config, siteName: 'KASL', layout: Outlet, notFound: NotFound }),
    { initialEntries: [{ ...parsePath(path), state }] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

describe('회원만 보는 화면', () => {
  it('회원 영역의 응답이 401이면 지금 주소를 조각까지 next에 실어 로그인 화면으로 보낸다', async () => {
    const Posts = () => {
      const redirecting = useMemberLoginRedirect(
        new ApiError('unauthorized', 401, { code: 'unauthenticated' }),
      );
      return <p>{redirecting ? '보내는 중' : '글 목록'}</p>;
    };
    const Login = () => <p data-testid="search">{useLocation().search}</p>;
    renderRoutes(
      [
        { path: '/member-posts', page: Posts, render: 'server', title: '회원 글' },
        { path: MEMBER_LOGIN_PATH, page: Login, render: 'prerender', title: 't', description: 'd' },
      ],
      '/member-posts?page=2#comment-12',
    );

    expect((await screen.findByTestId('search')).textContent).toBe(
      '?next=%2Fmember-posts%3Fpage%3D2%23comment-12',
    );
  });

  it('401이 아닌 오류로는 보내지 않는다', () => {
    const Posts = () => {
      const redirecting = useMemberLoginRedirect(new ApiError('server', 500, {}));
      return <p>{redirecting ? '보내는 중' : '불러오지 못함'}</p>;
    };
    renderRoutes(
      [{ path: '/member-posts', page: Posts, render: 'server', title: '회원 글' }],
      '/member-posts',
    );

    expect(screen.getByText('불러오지 못함')).toBeDefined();
  });
});

describe('소셜 로그인에서 돌아오는 화면', () => {
  const Blank = () => <p>…</p>;

  it('연결된 회원이 없으면 계정을 만들지 않고, 먼저 로그인해 연결하라고 알린다', async () => {
    const CALLBACK = 'POST /api/member/auth/social/fake/callback';
    const { client, calls } = stubClient({
      [CALLBACK]: () => {
        throw new ApiError('not-found', 404, { code: 'social-not-linked' });
      },
    });
    renderRoutes(
      createMemberRoutes({ loading: Blank, failed: Blank, client }),
      '/member/social/callback/fake?code=the-code&state=the-state',
    );

    expect(await screen.findByText(/이 소셜 계정에 연결된 회원이 없습니다/)).toBeDefined();
    // code는 한 번만 보낸다
    expect(calls.filter((call) => call.key === CALLBACK)).toEqual([
      { key: CALLBACK, body: { code: 'the-code', state: 'the-state' } },
    ]);
    expect(screen.getByRole('link', { name: '로그인' })).toBeDefined();
  });

  it('code나 state 없이 열면 보내지 않고 다시 시도하라고 알린다', async () => {
    const { client, calls } = stubClient({});
    renderRoutes(
      createMemberRoutes({ loading: Blank, failed: Blank, client }),
      '/member/social/callback/fake',
    );

    expect(await screen.findByText(/소셜 로그인을 끝내지 못했습니다/)).toBeDefined();
    expect(calls).toEqual([]);
  });
});

describe('로그인 수단을 바꾸는 요청', () => {
  it('소셜 계정 연결의 시작은 지금 비밀번호를 함께 보낸다. 로그인의 시작은 로그인 유지 여부만 보낸다', async () => {
    const LINK = 'POST /api/member/me/social/fake/start';
    const LOGIN = 'POST /api/member/auth/social/fake/start';
    const { client, calls } = stubClient({
      [LINK]: () => ({ authorizationUrl: 'https://idp.example.com/a' }),
      [LOGIN]: () => ({ authorizationUrl: 'https://idp.example.com/b' }),
    });
    const api = createMemberApi(client);

    await api.startSocialLink('fake', 'Correct-Horse-Battery-1');
    await api.startSocialLogin('fake');
    await api.startSocialLogin('fake', true);

    expect(calls).toEqual([
      { key: LINK, body: { currentPassword: 'Correct-Horse-Battery-1' } },
      { key: LOGIN, body: { keepLogin: false } },
      { key: LOGIN, body: { keepLogin: true } },
    ]);
  });

  it('내 정보의 소셜 계정 연결은 지금 비밀번호 없이는 시작하지 않고, 틀리면 그 칸에 알린다', async () => {
    const START = 'POST /api/member/me/social/fake/start';
    const { client, calls } = stubClient({
      'GET /api/member/me/social': () => ({ providers: ['fake'], links: [] }),
      [START]: () => {
        throw new ApiError('validation', 400, {
          code: 'validation',
          errors: [{ field: 'currentPassword', message: '현재 비밀번호가 맞지 않습니다.' }],
        });
      },
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <SocialSection {...context} notify={() => undefined} />);

    // 연결 폼은 [다른 계정 연결]을 눌러야 펼친다(현재 비밀번호 칸을 늘 펼쳐 두지 않는다)
    fireEvent.click(await screen.findByRole('button', { name: '다른 계정 연결' }));
    fireEvent.click(await screen.findByRole('button', { name: 'fake 연결하기' }));
    expect(
      await screen.findByText('본인 확인을 위해 현재 비밀번호를 입력해 주세요.'),
    ).toBeDefined();
    expect(calls.filter((call) => call.key === START)).toEqual([]);

    fireEvent.change(screen.getByLabelText(/^현재 비밀번호/), { target: { value: 'wrong-pass' } });
    fireEvent.click(screen.getByRole('button', { name: 'fake 연결하기' }));
    expect(await screen.findByText('현재 비밀번호가 맞지 않습니다.')).toBeDefined();
    expect(calls.filter((call) => call.key === START)).toEqual([
      { key: START, body: { currentPassword: 'wrong-pass' } },
    ]);
  });

  it('소셜 계정 연결 해제는 확인 단계를 거친다: 취소하면 보내지 않고, 처리 중에는 닫히지 않으며, 해제하면 구역 제목으로 초점이 간다 (WCAG 3.3.4)', async () => {
    const UNLINK = 'DELETE /api/member/me/social/fake';
    let finish: () => void = () => undefined;
    const { client, calls } = stubClient({
      'GET /api/member/me/social': () => ({
        providers: ['fake'],
        links: [{ provider: 'fake', linkedAt: '2026-12-01T00:00:00Z' }],
      }),
      [UNLINK]: () =>
        new Promise<void>((resolve) => {
          finish = resolve;
        }),
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    const notes: string[] = [];
    renderPage(() => (
      <SocialSection
        {...context}
        notify={(message) => {
          notes.push(message);
        }}
      />
    ));

    fireEvent.click(await screen.findByRole('button', { name: 'fake 연결 해제' }));
    const dialog = await screen.findByRole('alertdialog', { name: 'fake 연결을 해제할까요?' });
    expect(within(dialog).getByRole('button', { name: '취소' })).toBe(document.activeElement);
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(calls.filter((call) => call.key === UNLINK)).toEqual([]);

    fireEvent.click(screen.getByRole('button', { name: 'fake 연결 해제' }));
    const again = await screen.findByRole('alertdialog', { name: 'fake 연결을 해제할까요?' });
    fireEvent.click(within(again).getByRole('button', { name: 'fake 연결 해제' }));
    // 처리 중: 닫히면 취소한 것처럼 보이지만 요청은 끝까지 간다. [취소]·Esc로 닫히지 않는다
    await waitFor(() => {
      expect(calls.filter((call) => call.key === UNLINK)).toHaveLength(1);
    });
    const cancel = within(again).getByRole('button', { name: '취소' });
    expect(cancel.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(cancel);
    fireEvent.keyDown(again, { key: 'Escape' });
    expect(screen.getByRole('alertdialog', { name: 'fake 연결을 해제할까요?' })).toBe(again);
    await act(async () => {
      finish();
      await Promise.resolve();
    });
    await waitFor(() => {
      expect(notes).toEqual(['fake 연결을 해제했습니다.']);
    });
    expect(calls.filter((call) => call.key === UNLINK)).toHaveLength(1);
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: '소셜 계정 연결' })).toBe(document.activeElement);
    });
  });

  it('내 정보의 본인인증은 누를 때마다 요청을 새로 시작하고, 기한이 지난 요청이면(400 request) 처음부터 다시 하라고 알린다', async () => {
    const START = 'POST /api/member/me/identity/start';
    const VERIFY = 'POST /api/member/me/identity';
    let requests = 0;
    const { client, calls } = stubClient({
      'GET /api/member/me/identity': () => ({ providers: ['fake-identity'], identity: null }),
      [START]: () => {
        requests += 1;
        return {
          provider: 'fake-identity',
          requestId: `r-${requests}`,
          expiresAt: '2026-11-28T00:10:00Z',
          parameters: {},
        };
      },
      [VERIFY]: () => {
        throw new ApiError('validation', 400, {
          code: 'validation',
          errors: [{ field: 'request', message: '다시 시작해 주세요.' }],
        });
      },
    });
    const Blank = () => <p>…</p>;
    // 사이트의 업체 연동: 서버가 시작한 요청을 받아 업체가 돌려준 값을 그대로 돌려준다
    const verifyIdentity = vi.fn((start: { requestId: string }) =>
      Promise.resolve({ result: 'opaque', requestId: start.requestId }),
    );
    const context = pageContext({ loading: Blank, failed: Blank, client, verifyIdentity });
    renderPage(() => <IdentitySection {...context} notify={() => undefined} />);

    const button = await screen.findByRole('button', { name: 'fake-identity로 본인인증하기' });
    fireEvent.click(button);
    expect(await screen.findByText(/본인인증 요청의 기한\(10분\)이 지났거나/)).toBeDefined();
    fireEvent.click(button);

    await waitFor(() => {
      expect(calls.filter((call) => call.key === VERIFY)).toHaveLength(2);
    });
    expect(verifyIdentity.mock.calls.map(([start]) => start.requestId)).toEqual(['r-1', 'r-2']);
    expect(calls.findLast((call) => call.key === VERIFY)?.body).toEqual({
      provider: 'fake-identity',
      response: { result: 'opaque', requestId: 'r-2' },
    });
  });

  it('내 정보의 본인인증 창을 닫거나 취소하면(null) 오류가 아니라 취소했다고 알리고, 다시 누르면 안내가 사라진다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me/identity': () => ({ providers: ['fake-identity'], identity: null }),
      'POST /api/member/me/identity/start': () => ({
        provider: 'fake-identity',
        requestId: 'r-1',
        expiresAt: '2026-11-28T00:10:00Z',
        parameters: {},
      }),
      'POST /api/member/me/identity': () => ({ providers: ['fake-identity'], identity: null }),
    });
    const Blank = () => <p>…</p>;
    const results: (Record<string, string> | null)[] = [null, { result: 'opaque' }];
    const context = pageContext({
      loading: Blank,
      failed: Blank,
      client,
      verifyIdentity: () => Promise.resolve(results.shift() ?? null),
    });
    const notify = vi.fn();
    renderPage(() => <IdentitySection {...context} notify={notify} />);

    const button = await screen.findByRole('button', { name: 'fake-identity로 본인인증하기' });
    fireEvent.click(button);
    const text = await screen.findByText(CANCELLED);
    expect(text.closest('[role="status"]')).not.toBeNull();
    expect(screen.queryByText(/처리하지 못했습니다/)).toBeNull();
    expect(calls.map((call) => call.key)).not.toContain('POST /api/member/me/identity');

    fireEvent.click(button);
    await waitFor(() => {
      expect(notify).toHaveBeenCalledWith('본인인증을 마쳤습니다.');
    });
    expect(screen.queryByText(CANCELLED)).toBeNull();
  });

  it('본인인증은 요청을 먼저 시작하고, 업체의 값은 풀지 않고 그대로 보낸다', async () => {
    const START = 'POST /api/member/me/identity/start';
    const VERIFY = 'POST /api/member/me/identity';
    const { client, calls } = stubClient({
      [START]: () => ({
        provider: 'fake-identity',
        requestId: 'r-1',
        expiresAt: '2026-11-28T00:10:00Z',
        parameters: { requestId: 'r-1' },
      }),
      [VERIFY]: () => ({ providers: ['fake-identity'], identity: null }),
    });
    const api = createMemberApi(client);

    const started = await api.startIdentity('fake-identity');
    await api.verifyIdentity(started.provider, { result: 'opaque', requestId: started.requestId });

    expect(calls).toEqual([
      { key: START, body: { provider: 'fake-identity' } },
      {
        key: VERIFY,
        body: { provider: 'fake-identity', response: { result: 'opaque', requestId: 'r-1' } },
      },
    ]);
  });
});

describe('로그인 화면의 시간 제한 안내', () => {
  it('자동 로그아웃 시간은 로그인 화면이 아니라 로그인 뒤 머리글에 보인다', async () => {
    const { client } = stubClient({ 'GET /api/member/auth/social/providers': () => [] });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <LoginPage {...context} />);

    await screen.findByLabelText('로그인 유지');
    expect(screen.queryByText(/자동으로 로그아웃/)).toBeNull();
  });
});

describe('패스키 로그인의 등록되지 않은 패스키 안내', () => {
  const OPTIONS = 'POST /api/member/auth/passkey/options';
  const VERIFY = 'POST /api/member/auth/passkey/verify';

  function stubPasskeyBrowser() {
    vi.stubGlobal('PublicKeyCredential', vi.fn());
    const credential = {
      toJSON: () => ({ id: 'old-passkey', rawId: 'old-passkey', type: 'public-key', response: {} }),
    } as unknown as Credential;
    Object.defineProperty(navigator, 'credentials', {
      configurable: true,
      value: { get: vi.fn(() => Promise.resolve(credential)) },
    });
  }

  afterEach(() => {
    vi.unstubAllGlobals();
    Reflect.deleteProperty(navigator, 'credentials');
  });

  function renderLogin(failure: ApiError) {
    const { client } = stubClient({
      'GET /api/member/auth/social/providers': () => [],
      [OPTIONS]: () => ({ publicKey: { challenge: 'AQID', rpId: 'example.org' } }),
      [VERIFY]: () => {
        throw failure;
      },
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <LoginPage {...context} />);
  }

  it('등록되지 않은 패스키면 관리자용 패스키를 고른 것인지 묻고 지우는 법을 펼침으로 보인다', async () => {
    stubPasskeyBrowser();
    renderLogin(
      new ApiError('unauthorized', 401, { code: 'login-failed', unknownCredential: true }),
    );

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    const help = await screen.findByRole('region', {
      name: '이 화면에 등록되지 않은 패스키입니다',
    });
    expect(
      within(help).getByText(
        '관리자용 패스키를 선택하셨다면 선택 창에서 회원용 패스키를 선택해 다시 시도해 주세요.',
      ),
    ).toBeDefined();
    expect(within(help).getByText('삭제하는 법 보기').tagName).toBe('SUMMARY');
    expect(within(help).getAllByRole('listitem', { hidden: true })).toHaveLength(5);
    expect(help.textContent).not.toMatch(/알렸습니다/);
  });

  it('등록된 패스키의 실패(표시 없음)에는 안내를 보이지 않는다', async () => {
    stubPasskeyBrowser();
    renderLogin(new ApiError('unauthorized', 401, { code: 'login-failed' }));

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    await screen.findByText(
      (_, element) => element?.getAttribute('role') === 'alert' && element.textContent !== '',
    );
    expect(screen.queryByRole('region', { name: /등록되지 않은 패스키/ })).toBeNull();
  });
});

describe('로그인 유지', () => {
  it('로그인 화면의 "로그인 유지"는 기본 꺼짐이고, 켜면 로그인 요청에 실린다', async () => {
    const LOGIN = 'POST /api/member/auth/login';
    const { client, calls } = stubClient({
      'GET /api/member/auth/social/providers': () => [],
      [LOGIN]: () => {
        throw new ApiError('unauthorized', 401, { code: 'login-failed' });
      },
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <LoginPage {...context} />);

    const keep = await screen.findByLabelText<HTMLInputElement>('로그인 유지');
    expect(keep.checked).toBe(false);
    fireEvent.change(screen.getByLabelText(/^이메일/), { target: { value: 'a@example.com' } });
    fireEvent.change(screen.getByLabelText(/^비밀번호/), { target: { value: 'some-password' } });
    fireEvent.click(keep);
    fireEvent.click(screen.getByRole('button', { name: '로그인' }));

    await waitFor(() => {
      expect(calls.filter((call) => call.key === LOGIN)).toEqual([
        {
          key: LOGIN,
          body: { email: 'a@example.com', password: 'some-password', keepLogin: true },
        },
      ]);
    });
  });

  it('사이트가 로그인 유지를 끄면 로그인 화면에 선택이 없고 요청에도 싣지 않는다', async () => {
    const LOGIN = 'POST /api/member/auth/login';
    const { client, calls } = stubClient({
      'GET /api/member/auth/social/providers': () => [],
      'GET /api/member/auth/signup-options': () => ({
        keepLoginDays: 30,
        keepLoginEnabled: false,
        loginLockMinutes: 45,
      }),
      [LOGIN]: () => {
        throw new ApiError('unauthorized', 401, { code: 'login-failed' });
      },
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <LoginPage {...context} />);

    await waitFor(() => {
      expect(screen.queryByLabelText('로그인 유지')).toBeNull();
    });
    fireEvent.change(screen.getByLabelText(/^이메일/), { target: { value: 'a@example.com' } });
    fireEvent.change(screen.getByLabelText(/^비밀번호/), { target: { value: 'some-password' } });
    fireEvent.click(screen.getByRole('button', { name: '로그인' }));

    await waitFor(() => {
      expect(calls.filter((call) => call.key === LOGIN)).toEqual([
        {
          key: LOGIN,
          body: { email: 'a@example.com', password: 'some-password', keepLogin: false },
        },
      ]);
    });
    // 실패 안내의 잠금 시간은 사이트 설정값이다(고정 글자 "30분"이 아니다)
    expect(await screen.findByText(/45분 동안 비밀번호로 로그인할 수 없습니다/)).toBeDefined();
  });

  it('내 정보는 사이트가 로그인 유지를 켰을 때만 기기 목록을 그리고 부른다', async () => {
    const me = {
      id: 1,
      email: 'a@example.com',
      nickname: '회원',
      locale: 'ko',
      status: 'ACTIVE',
      createdAt: '2026-11-28T00:00:00Z',
      lastLoginAt: '2026-11-28T00:00:00Z',
      consents: [],
      terms: {
        currentVersion: 1,
        currentEffectiveFrom: '2026-01-01T00:00:00Z',
        agreedVersion: 1,
        agreedAt: '2026-12-01T00:00:00Z',
        agreementRequired: false,
        previousAgreements: [],
        upcomingAdverse: null,
      },
      twoStep: { enabled: false, enabledAt: null },
      policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
      session: {
        now: '2026-11-28T00:00:00Z',
        idleExpiresAt: '2026-11-28T01:00:00Z',
        maxExpiresAt: '2026-11-29T00:00:00Z',
        keepLogin: false,
      },
      extensions: {},
      unreadableExtensions: [],
      child: null,
    };
    const renderMe = (keepLoginEnabled: boolean) => {
      const stub = stubClient({
        'GET /api/member/me': () => me,
        'GET /api/member/auth/signup-options': () => ({
          signupMode: 'OPEN',
          under14: 'BLOCK',
          passwordMinLength: 15,
          passwordMaxLength: 128,
          consents: [],
          policyVersion: '1',
          keepLoginDays: 30,
          keepLoginEnabled,
          extensions: [],
        }),
        'GET /api/member/me/devices': () => [],
      });
      const Blank = () => <p>…</p>;
      const context = pageContext({ loading: Blank, failed: Blank, client: stub.client });
      renderPage(() => <MePage {...context} />, '/?tab=security');
      return stub.calls;
    };

    const off = renderMe(false);
    await screen.findByRole('heading', { name: '비밀번호 변경' });
    await waitFor(() => {
      expect(off.map((call) => call.key)).toContain('GET /api/member/auth/signup-options');
    });
    expect(screen.queryByRole('heading', { name: '로그인 유지 중인 기기' })).toBeNull();
    expect(off.map((call) => call.key)).not.toContain('GET /api/member/me/devices');
    cleanup();

    const on = renderMe(true);
    await screen.findByRole('heading', { name: '로그인 유지 중인 기기' });
    expect(on.map((call) => call.key)).toContain('GET /api/member/me/devices');
  });

  it('아동 가입 회원은 내 정보에 표시가 있고, 만 14세 전의 동의는 보호자 본인인증으로, "만 14세가 되었습니다"는 한 번 더 확인한 뒤 보낸다', async () => {
    const child = (turned14At: string | null) => ({
      id: 7,
      email: 'kid@example.com',
      nickname: '꼬마별',
      locale: 'ko',
      status: 'ACTIVE',
      createdAt: '2026-11-28T00:00:00Z',
      lastLoginAt: '2026-11-28T00:00:00Z',
      consents: [
        {
          item: 'interest',
          name: '관심 분야',
          label: '관심 분야',
          version: '1',
          agreed: false,
          agreedAt: null,
          agreedVersion: null,
          reconsentRequired: false,
          provision: null,
        },
      ],
      terms: {
        currentVersion: 1,
        currentEffectiveFrom: '2026-01-01T00:00:00Z',
        agreedVersion: 1,
        agreedAt: '2026-12-01T00:00:00Z',
        agreementRequired: false,
        previousAgreements: [],
        upcomingAdverse: null,
      },
      twoStep: { enabled: false, enabledAt: null },
      policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
      session: {
        now: '2026-11-28T00:00:00Z',
        idleExpiresAt: '2026-11-28T01:00:00Z',
        maxExpiresAt: '2026-11-29T00:00:00Z',
        keepLogin: false,
      },
      extensions: {},
      unreadableExtensions: [],
      child: { consentedAt: '2026-11-28T00:00:00Z', turned14At },
    });
    let turnedAttempts = 0;
    const { client, calls } = stubClient({
      'GET /api/member/me': () => child(null),
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'GUARDIAN_CONSENT',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        loginLockMinutes: 30,
        guardianConsentAvailable: true,
        termsVersion: 1,
        termsEffectiveFrom: '2026-11-30T15:00:00Z',
        termsPending: false,
        guardianStatementVersion: '3',
        guardianProviders: ['fake-identity'],
        extensions: [],
      }),
      'POST /api/member/me/guardian/start': () => ({
        provider: 'fake-identity',
        requestId: 'r-3',
        expiresAt: '',
        parameters: {},
      }),
      'POST /api/member/me/guardian/consent': () => child(null),
      'POST /api/member/me/turned-14': () => {
        turnedAttempts += 1;
        if (turnedAttempts === 1) throw new ApiError('server', 500, {});
        return child('2026-12-03T00:00:00Z');
      },
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({
      loading: Blank,
      failed: Blank,
      client,
      identityLabels: { 'fake-identity': '시험용' },
      verifyIdentity: () => Promise.resolve({ token: 'vendor-result' }),
    });
    renderPage(() => <MePage {...context} />);

    expect(
      await screen.findByText(/아동 가입: .*보호자\(법정대리인\)가 동의했습니다/),
    ).toBeTruthy();
    // 혼자서는 동의하지 않는다: [동의]를 누르면 보호자 동의 단계가 열린다.
    // 구역은 첫 응답이 모두 올 때까지 hidden이다. findByText는 감춘 글도 찾아 먼저 끝날 수 있으므로,
    // 버튼은 보일 때까지 findByRole로 기다린다
    const agree = await screen.findByRole('button', { name: /관심 분야/ });
    fireEvent.click(agree);
    // 보호자 구역은 목록 아래에 열린다: 제목으로 초점이 가고, 취소하면 누른 [동의]로 돌아온다
    expect(document.activeElement?.tagName).toBe('H3');
    expect(document.activeElement?.textContent).toContain('관심 분야');
    fireEvent.click(screen.getByRole('button', { name: '보호자 동의 취소' }));
    expect(document.activeElement).toBe(agree);
    fireEvent.click(agree);
    fireEvent.click(await screen.findByLabelText('아동의 법정대리인으로서 동의합니다 (필수)'));
    fireEvent.click(screen.getByRole('button', { name: '시험용 휴대폰 본인인증으로 동의하기' }));
    await waitFor(() => {
      expect(calls.map((call) => call.key)).toContain('POST /api/member/me/guardian/consent');
    });
    expect(calls.map((call) => call.key)).not.toContain('PUT /api/member/me/consents/interest');
    expect(calls.find((call) => call.key === 'POST /api/member/me/guardian/start')?.body).toEqual({
      item: 'interest',
      provider: 'fake-identity',
      statementVersion: '3',
    });
    // 동의가 끝나 구역이 사라져도 초점은 누른 [동의]에 남는다
    await waitFor(() => {
      expect(document.activeElement).toBe(agree);
    });

    const turned = screen.getByRole('button', { name: '만 14세가 되었습니다' });
    const turnedCalls = () =>
      calls.filter((call) => call.key === 'POST /api/member/me/turned-14').length;
    turned.focus();
    fireEvent.click(turned);
    const dialog = await screen.findByRole('alertdialog', { name: '만 14세가 되었나요?' });
    expect(dialog.textContent).toContain('변경하면 되돌릴 수 없고, 변경한 시각이 기록됩니다.');
    expect(document.activeElement?.textContent).toBe('취소');
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(turned);
    expect(turnedCalls()).toBe(0);

    // 처음에는 서버가 실패한다: 열어 둔 채 이유를 안에 보인다. 두 번 눌러도 요청은 한 번이다
    fireEvent.click(turned);
    const again = await screen.findByRole('alertdialog');
    const yes = within(again).getByRole('button', { name: '네, 만 14세가 되었습니다' });
    fireEvent.click(yes);
    fireEvent.click(yes);
    expect(turnedCalls()).toBe(1);
    await waitFor(() => {
      expect(within(again).getByRole('alert').textContent).not.toBe('');
    });
    fireEvent.click(yes);
    const done = await screen.findByText(/에 만 14세가 되었다고 알렸습니다/);
    expect(turnedCalls()).toBe(2);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    // 연 버튼이 사라졌으므로 그 자리의 안내 문단으로 초점이 간다
    expect(document.activeElement).toBe(done);
  });

  it('문구가 바뀐 항목에 보호자와 다시 동의하면 [동의]가 사라지므로 그 항목의 [철회]로, [철회]가 없는 항목이면 항목 줄로 초점이 간다', async () => {
    const renderChild = (item: string) => {
      let reconsentRequired = true;
      const me = () => ({
        id: 7,
        email: 'kid@example.com',
        nickname: '꼬마별',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: '2026-11-28T00:00:00Z',
        consents: [
          {
            item,
            name: '관심 분야',
            label: '관심 분야',
            version: '2',
            agreed: true,
            agreedAt: '2026-11-28T00:00:00Z',
            agreedVersion: '1',
            reconsentRequired,
            provision: null,
          },
        ],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: false, enabledAt: null },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: { consentedAt: '2026-11-28T00:00:00Z', turned14At: null },
      });
      const { client } = stubClient({
        'GET /api/member/me': me,
        'GET /api/member/auth/signup-options': () => ({
          signupMode: 'OPEN',
          under14: 'GUARDIAN_CONSENT',
          passwordMinLength: 15,
          passwordMaxLength: 128,
          consents: [],
          policyVersion: '1',
          keepLoginDays: 30,
          keepLoginEnabled: false,
          loginLockMinutes: 30,
          guardianConsentAvailable: true,
          termsVersion: 1,
          termsEffectiveFrom: '2026-11-30T15:00:00Z',
          termsPending: false,
          guardianStatementVersion: '3',
          guardianProviders: ['fake-identity'],
          extensions: [],
        }),
        'POST /api/member/me/guardian/start': () => ({
          provider: 'fake-identity',
          requestId: 'r-4',
          expiresAt: '',
          parameters: {},
        }),
        'POST /api/member/me/guardian/consent': () => {
          reconsentRequired = false;
          return me();
        },
      });
      const Blank = () => <p>…</p>;
      const context = pageContext({
        loading: Blank,
        failed: Blank,
        client,
        identityLabels: { 'fake-identity': '시험용' },
        verifyIdentity: () => Promise.resolve({ token: 'vendor-result' }),
      });
      renderPage(() => <MePage {...context} />);
    };
    const reconsent = async () => {
      fireEvent.click(await screen.findByRole('button', { name: '관심 분야 동의' }));
      fireEvent.click(await screen.findByLabelText('아동의 법정대리인으로서 동의합니다 (필수)'));
      fireEvent.click(screen.getByRole('button', { name: '시험용 휴대폰 본인인증으로 동의하기' }));
      await waitFor(() => {
        expect(screen.queryByRole('button', { name: '관심 분야 동의' })).toBeNull();
      });
    };

    renderChild('interest');
    await reconsent();
    expect(document.activeElement).toBe(screen.getByRole('button', { name: /관심 분야.*철회/ }));
    cleanup();

    renderChild('sensitive-membership');
    await reconsent();
    expect(document.activeElement?.tagName).toBe('LI');
    expect(document.activeElement?.textContent).toContain('관심 분야');
  });

  const consentState = (overrides: Record<string, unknown>) => ({
    item: 'interest',
    name: '관심 분야',
    label: '관심 분야',
    version: '2',
    agreed: true,
    agreedAt: '2026-11-28T00:00:00Z',
    agreedVersion: '1',
    reconsentRequired: false,
    provision: null,
    ...overrides,
  });
  const adultMe = (consents: unknown[]) => ({
    id: 9,
    email: 'adult@example.com',
    nickname: '어른',
    locale: 'ko',
    status: 'ACTIVE',
    createdAt: '2026-11-28T00:00:00Z',
    lastLoginAt: '2026-11-28T00:00:00Z',
    consents,
    terms: {
      currentVersion: 1,
      currentEffectiveFrom: '2026-01-01T00:00:00Z',
      agreedVersion: 1,
      agreedAt: '2026-12-01T00:00:00Z',
      agreementRequired: false,
      previousAgreements: [],
      upcomingAdverse: null,
    },
    twoStep: { enabled: false, enabledAt: null },
    policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
    session: {
      now: '2026-11-28T00:00:00Z',
      idleExpiresAt: '2026-11-28T01:00:00Z',
      maxExpiresAt: '2026-11-29T00:00:00Z',
      keepLogin: false,
    },
    extensions: {},
    unreadableExtensions: [],
    child: null,
  });
  const adultOptions = () => ({
    signupMode: 'OPEN',
    under14: 'BLOCK',
    passwordMinLength: 15,
    passwordMaxLength: 128,
    consents: [],
    policyVersion: '1',
    keepLoginDays: 30,
    keepLoginEnabled: false,
    loginLockMinutes: 30,
    guardianConsentAvailable: false,
    termsVersion: 1,
    termsEffectiveFrom: '2026-11-30T15:00:00Z',
    termsPending: false,
    guardianStatementVersion: '3',
    guardianProviders: [],
    extensions: [],
  });

  it('성인 회원도 다시 동의한 버튼이 사라지면 그 항목의 [철회]로, [철회]가 없는 항목이면 항목 줄로 초점이 간다', async () => {
    const renderAdult = (item: string, agreed: boolean) => {
      let done = false;
      const me = () =>
        adultMe([
          consentState({
            item,
            agreed: agreed || done,
            reconsentRequired: agreed && !done,
          }),
        ]);
      const { client } = stubClient({
        'GET /api/member/me': me,
        'GET /api/member/auth/signup-options': adultOptions,
        [`PUT /api/member/me/consents/${item}`]: () => {
          done = true;
          return me();
        },
      });
      const Blank = () => <p>…</p>;
      const context = pageContext({ loading: Blank, failed: Blank, client });
      renderPage(() => <MePage {...context} />);
    };
    const agree = async () => {
      const button = await screen.findByRole('button', { name: '관심 분야 동의' });
      button.focus();
      fireEvent.click(button);
      await waitFor(() => {
        expect(screen.queryByRole('button', { name: '관심 분야 동의' })).toBeNull();
      });
    };

    renderAdult('interest', true);
    await agree();
    expect(document.activeElement).toBe(screen.getByRole('button', { name: /관심 분야.*철회/ }));
    cleanup();

    renderAdult('sensitive-membership', true);
    await agree();
    expect(document.activeElement?.tagName).toBe('LI');
    cleanup();

    // 처음 동의한 필수 항목도 버튼이 안내 글로 바뀐다
    renderAdult('sensitive-membership', false);
    await agree();
    expect(document.activeElement?.tagName).toBe('LI');
  });

  it('동의 항목은 짧은 이름으로 상태와 버튼을 적고, 동의하는 내용은 버튼 앞에 따로 보인다', async () => {
    const sentence =
      '개인정보 제3자 제공 동의: 가상 협력기관에 아래와 같이 개인정보를 제공하는 데 동의합니다.';
    const { client } = stubClient({
      'GET /api/member/me': () =>
        adultMe([
          consentState({
            item: 'provision-1',
            name: '개인정보 제3자 제공(가상 협력기관)',
            label: sentence,
            agreed: false,
            agreedAt: null,
            agreedVersion: null,
          }),
        ]),
      'GET /api/member/auth/signup-options': adultOptions,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <MePage {...context} />);

    const button = await screen.findByRole('button', {
      name: '개인정보 제3자 제공(가상 협력기관) 동의',
    });
    const row = button.closest('li');
    expect(row?.querySelector('span')?.textContent).toBe(
      '개인정보 제3자 제공(가상 협력기관): 동의하지 않음',
    );
    const text = within(row as HTMLElement).getByText(sentence);
    expect(text.compareDocumentPosition(button) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('"민감정보 동의를 철회하면…" 안내는 민감정보 동의 항목이 있을 때만 보인다', async () => {
    const consent = (item: string, label: string) => ({
      item,
      name: label,
      label,
      version: '1',
      agreed: true,
      agreedAt: '2026-11-28T00:00:00Z',
      agreedVersion: '1',
      reconsentRequired: false,
      provision: null,
    });
    const renderMe = (sensitive: boolean) => {
      const { client } = stubClient({
        'GET /api/member/me': () => ({
          id: 8,
          email: 'member@example.com',
          nickname: '회원',
          locale: 'ko',
          status: 'ACTIVE',
          createdAt: '2026-11-28T00:00:00Z',
          lastLoginAt: '2026-11-28T00:00:00Z',
          consents: [
            consent('survey', '설문 메일'),
            ...(sensitive ? [consent('sensitive-profile', '민감정보')] : []),
          ],
          terms: {
            currentVersion: 1,
            currentEffectiveFrom: '2026-01-01T00:00:00Z',
            agreedVersion: 1,
            agreedAt: '2026-12-01T00:00:00Z',
            agreementRequired: false,
            previousAgreements: [],
            upcomingAdverse: null,
          },
          twoStep: { enabled: false, enabledAt: null },
          policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
          session: {
            now: '2026-11-28T00:00:00Z',
            idleExpiresAt: '2026-11-28T01:00:00Z',
            maxExpiresAt: '2026-11-29T00:00:00Z',
            keepLogin: false,
          },
          extensions: {},
          unreadableExtensions: [],
          child: null,
        }),
        'GET /api/member/auth/signup-options': () => ({
          signupMode: 'OPEN',
          under14: 'BLOCK',
          // 기본값(15)과 다르게 주어 선택 사항을 받아 그린 뒤를 기다린다
          passwordMinLength: 16,
          passwordMaxLength: 128,
          consents: [],
          policyVersion: '1',
          keepLoginDays: 30,
          keepLoginEnabled: false,
          loginLockMinutes: 30,
          guardianConsentAvailable: false,
          termsVersion: 1,
          termsEffectiveFrom: '2026-11-30T15:00:00Z',
          termsPending: false,
          guardianStatementVersion: '3',
          guardianProviders: [],
          extensions: sensitive
            ? [
                {
                  key: 'profile',
                  requiredAtSignup: false,
                  sensitiveConsent: 'sensitive-profile',
                  fields: [extensionField('position', '직분', { sensitive: true })],
                },
              ]
            : [],
        }),
      });
      const Blank = () => <p>…</p>;
      const context = pageContext({ loading: Blank, failed: Blank, client });
      renderPage(() => <MePage {...context} />);
    };
    const notice = '민감정보 동의를 철회하면 입력해 둔 민감정보가 바로 삭제됩니다.';

    renderMe(false);
    await screen.findByRole('button', { name: /설문 메일/ });
    expect(screen.queryByText(notice)).toBeNull();
    fireEvent.click(screen.getByRole('tab', { name: '로그인과 보안' }));
    expect((await screen.findAllByText(/^16~128자\./)).length).toBeGreaterThan(0);
    // 탈퇴에서 글을 남기는 선택은 고르는 자리에서 뒤따를 일을 알린다
    fireEvent.click(screen.getByRole('tab', { name: '회원 탈퇴' }));
    const keep = await screen.findByRole('radio', { name: /^남깁니다/ });
    const keepNotice = document.getElementById(keep.getAttribute('aria-describedby') ?? '');
    expect(keepNotice?.textContent).toMatch(
      /^남긴 글과 댓글은 .*본인이 작성한 것인지 확인할 수 없습니다/,
    );
    expect(
      screen.getByRole('radio', { name: '모두 삭제합니다' }).getAttribute('checked'),
    ).toBeNull();
    cleanup();

    renderMe(true);
    expect(await screen.findByText(notice)).toBeDefined();
  });

  it('기기 목록은 이름과 "이 기기" 표시를 보이고, [〈기기 이름〉 로그아웃]은 그 기기만 끊는다', async () => {
    const device = (id: number, label: string | null, current: boolean) => ({
      id,
      label,
      createdAt: '2026-11-28T00:00:00Z',
      lastUsedAt: '2026-11-29T00:00:00Z',
      expiresAt: '2026-12-28T00:00:00Z',
      current,
    });
    const { client, calls } = stubClient({
      'GET /api/member/me/devices': () => [
        device(1, 'Chrome · Windows', true),
        device(2, null, false),
      ],
      'DELETE /api/member/me/devices/2': () => undefined,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    const notify = vi.fn();
    renderPage(() => <DeviceSection {...context} notify={notify} />);

    expect(await screen.findByText(/Chrome · Windows .*- 이 기기/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '알 수 없는 기기 로그아웃' }));

    await waitFor(() => {
      expect(notify).toHaveBeenCalledWith('알 수 없는 기기의 로그인 유지를 해제했습니다.');
    });
    expect(calls.map((call) => call.key)).toContain('DELETE /api/member/me/devices/2');
    expect(screen.queryByRole('button', { name: '알 수 없는 기기 로그아웃' })).toBeNull();
    // 누른 버튼의 줄이 사라졌으므로 구역 제목으로 초점이 간다
    expect(document.activeElement).toBe(
      screen.getByRole('heading', { name: '로그인 유지 중인 기기' }),
    );
  });

  it('[모두 로그아웃]은 모든 기기를 한 번에 끊는다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me/devices': () => [
        {
          id: 3,
          label: 'Firefox · Linux',
          createdAt: '2026-11-28T00:00:00Z',
          lastUsedAt: '2026-11-29T00:00:00Z',
          expiresAt: '2026-12-28T00:00:00Z',
          current: false,
        },
      ],
      'DELETE /api/member/me/devices': () => undefined,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <DeviceSection {...context} notify={() => undefined} />);

    fireEvent.click(await screen.findByRole('button', { name: '모두 로그아웃' }));

    expect(await screen.findByText('로그인 유지를 사용하는 기기가 없습니다.')).toBeDefined();
    expect(calls.map((call) => call.key)).toContain('DELETE /api/member/me/devices');
    expect(document.activeElement).toBe(
      screen.getByRole('heading', { name: '로그인 유지 중인 기기' }),
    );
  });
});

describe('본인 확인 한도로 끝난 세션', () => {
  it('지금 비밀번호를 한도만큼 틀려 서버가 세션을 끝내면(401 self-check-limit) 내 정보는 로그아웃된 화면으로 바뀌고 까닭과 로그인 링크를 보인다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me': () => ({
        id: 1,
        email: 'a@example.com',
        nickname: '회원',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: '2026-11-28T00:00:00Z',
        consents: [],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: false, enabledAt: null },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: null,
      }),
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        extensions: [],
      }),
      'POST /api/member/me/password': () => {
        throw new ApiError('unauthorized', 401, {
          code: 'self-check-limit',
          detail: '지금 비밀번호를 5번 틀려 이 기기에서 로그아웃되었습니다. 다시 로그인해 주세요.',
        });
      },
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <MePage {...context} />, '/?tab=security');

    const section = within(await screen.findByRole('region', { name: '비밀번호 변경' }));
    fireEvent.click(section.getByRole('button', { name: '새 비밀번호로 변경' }));
    fireEvent.change(section.getByLabelText(/^현재 비밀번호/), {
      target: { value: 'Wrong-Password-Lantern-4' },
    });
    fireEvent.change(section.getByLabelText(/^새 비밀번호 \(/), {
      target: { value: 'Cedar-Window-Pebble-63' },
    });
    fireEvent.change(section.getByLabelText(/^새 비밀번호 확인/), {
      target: { value: 'Cedar-Window-Pebble-63' },
    });
    fireEvent.click(section.getByRole('button', { name: '비밀번호 변경' }));

    // 서버가 풀어낸 글을 그대로 보인다(알림 역할이라 화면 낭독기에도 바로 읽힌다)
    const alert = await screen.findByText(
      '지금 비밀번호를 5번 틀려 이 기기에서 로그아웃되었습니다. 다시 로그인해 주세요.',
    );
    expect(alert.getAttribute('role')).toBe('alert');
    expect(screen.queryByRole('region', { name: '비밀번호 변경' })).toBeNull();
    expect(screen.getByRole('link', { name: '로그인' }).getAttribute('href')).toBe(
      MEMBER_LOGIN_PATH,
    );
    expect(calls.map((call) => call.key)).toContain('POST /api/member/me/password');
  });

  it('새 비밀번호와 확인 칸이 다르면 확인 칸 옆에 알리고 보내지 않는다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me': () => ({
        id: 1,
        email: 'a@example.com',
        nickname: '회원',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: '2026-11-28T00:00:00Z',
        consents: [],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: false, enabledAt: null },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: null,
      }),
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        extensions: [],
      }),
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <MePage {...context} />, '/?tab=security');

    const section = within(await screen.findByRole('region', { name: '비밀번호 변경' }));
    fireEvent.click(section.getByRole('button', { name: '새 비밀번호로 변경' }));
    fireEvent.change(section.getByLabelText(/^현재 비밀번호/), {
      target: { value: 'Maple-Harbor-Lantern-27' },
    });
    fireEvent.change(section.getByLabelText(/^새 비밀번호 \(/), {
      target: { value: 'Cedar-Window-Pebble-63' },
    });
    const confirm = section.getByLabelText(/^새 비밀번호 확인/);
    expect(confirm.getAttribute('autocomplete')).toBe('new-password');
    fireEvent.change(confirm, { target: { value: 'Cedar-Window-Pebble-64' } });
    fireEvent.click(section.getByRole('button', { name: '비밀번호 변경' }));

    await waitFor(() => {
      expect(confirm.getAttribute('aria-invalid')).toBe('true');
    });
    expect(
      section.getByText('위에 입력한 비밀번호와 다릅니다. 같은 비밀번호를 입력해 주세요.'),
    ).toBeTruthy();
    expect(calls.map((call) => call.key)).not.toContain('POST /api/member/me/password');
  });

  it('구역을 탭 넷으로 나누고 로그아웃은 탭 밖에 있으며, 현재 비밀번호 칸은 탈퇴 하나만 늘 보인다', async () => {
    const { client } = stubClient({
      'GET /api/member/me': () => ({
        id: 1,
        email: 'a@example.com',
        nickname: '회원',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: '2026-11-28T00:00:00Z',
        consents: [],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: false, enabledAt: null },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: null,
      }),
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        extensions: [],
      }),
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <MePage {...context} />);

    const list = await screen.findByRole('tablist', { name: '내 정보' });
    expect(
      within(list)
        .getAllByRole('tab')
        .map((tab) => tab.textContent),
    ).toEqual(['기본 정보와 동의', '문의와 기록', '로그인과 보안', '회원 탈퇴']);
    // 로그아웃은 어느 탭에서나 보인다
    const logout = screen.getByRole('button', { name: '로그아웃' });
    expect(logout.closest('[role="tabpanel"]')).toBeNull();

    const visiblePasswords = () =>
      screen
        .queryAllByLabelText(/^현재 비밀번호/)
        .filter((input) => input.closest('[hidden]') === null);
    expect(visiblePasswords()).toHaveLength(0);
    fireEvent.click(within(list).getByRole('tab', { name: '회원 탈퇴' }));
    const withdraw = await screen.findByRole('region', { name: '회원 탈퇴' });
    expect(visiblePasswords()).toEqual([within(withdraw).getByLabelText(/^현재 비밀번호/)]);

    fireEvent.click(within(list).getByRole('tab', { name: '로그인과 보안' }));
    await screen.findByRole('region', { name: '비밀번호 변경' });
    expect(visiblePasswords()).toHaveLength(0);

    // 버튼을 누르면 그 폼만 펼친다(aria-expanded)
    const open = screen.getByRole('button', { name: '새 비밀번호로 변경' });
    expect(open.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(open);
    expect(open.getAttribute('aria-expanded')).toBe('true');
    expect(visiblePasswords()).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: '새 이메일 주소로 변경' }));
    expect(visiblePasswords()).toHaveLength(2);
  });
});

describe('일을 마치고 옮겨 간 화면의 결과 안내', () => {
  const me = {
    id: 1,
    email: 'a@example.com',
    nickname: '회원',
    locale: 'ko',
    status: 'ACTIVE',
    createdAt: '2026-11-28T00:00:00Z',
    lastLoginAt: '2026-11-28T00:00:00Z',
    consents: [],
    terms: {
      currentVersion: 1,
      currentEffectiveFrom: '2026-01-01T00:00:00Z',
      agreedVersion: 1,
      agreedAt: '2026-12-01T00:00:00Z',
      agreementRequired: false,
      previousAgreements: [],
      upcomingAdverse: null,
    },
    twoStep: { enabled: false, enabledAt: null },
    policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
    session: {
      now: '2026-11-28T00:00:00Z',
      idleExpiresAt: '2026-11-28T01:00:00Z',
      maxExpiresAt: '2026-11-29T00:00:00Z',
      keepLogin: false,
    },
    extensions: {},
    unreadableExtensions: [],
    child: null,
  };
  const signupOptions = {
    signupMode: 'OPEN',
    under14: 'BLOCK',
    passwordMinLength: 15,
    passwordMaxLength: 128,
    consents: [],
    policyVersion: '1',
    keepLoginDays: 30,
    keepLoginEnabled: false,
    extensions: [],
  };

  /** 공개 배치처럼 안내 자리(`KaslNotices`)를 본문 위에 둔다 */
  function Layout() {
    return (
      <>
        <KaslNotices />
        <main>
          <Outlet />
        </main>
      </>
    );
  }

  it('회원의 로그인 시간이 끝나면 다시 로그인하라는 창이 뜨고, 그동안 뒤 화면을 숨긴다', async () => {
    setMemberHint(true);
    onTestFinished(() => {
      setMemberHint(false);
    });
    const { client } = stubClient({
      'GET /api/member/me': () => ({
        ...me,
        session: { ...me.session, idleExpiresAt: me.session.now },
      }),
    });
    renderPage(() => <MemberSession client={client} />);

    const dialog = await screen.findByRole('alertdialog', { name: '로그아웃되었습니다' });
    // 뒤 화면을 숨기는 규칙(styles/base.css)이 이 표시에 걸린다
    expect(dialog.closest('[data-kasl-hides-page]')).not.toBeNull();
  });

  describe('시계가 끝나기 전에 로그인이 끝나면', () => {
    const live = (id: number) => {
      const now = Date.now();
      const at = (minutes: number) => new Date(now + minutes * 60_000).toISOString();
      return {
        ...me,
        id,
        session: { now: at(0), idleExpiresAt: at(60), maxExpiresAt: at(1440), keepLogin: false },
      };
    };
    const countdown = () => document.querySelector('[data-site-member-countdown]');
    const memberLink = () => document.querySelector('[data-site-member-link]')?.textContent;

    /** 머리글의 회원 링크와 시계. `use`에 건 처리기를 돌려주어 다른 API의 401을 흉내 낸다 */
    async function show() {
      setMemberHint(true);
      onTestFinished(() => {
        setMemberHint(false);
      });
      const { client } = stubClient({ 'GET /api/member/me': () => live(1) });
      const use = vi.fn<typeof client.use>(() => () => undefined);
      renderPage(() => (
        <>
          <MemberLink />
          <MemberSession client={{ ...client, use }} />
        </>
      ));
      await waitFor(() => {
        expect(countdown()).not.toBeNull();
      });
      expect(memberLink()).toBe('내 정보');
      return () => use.mock.calls[0]?.[0].onUnauthorized?.(new ApiError('unauthorized', 401, {}));
    }

    const expectSignedOut = () => {
      expect(memberLink()).toBe('로그인');
      expect(countdown()).toBeNull();
      expect(screen.queryByRole('alertdialog')).toBeNull();
    };

    it('다른 탭의 로그아웃: 머리글이 로그인하지 않은 상태가 되고 자동 로그아웃 시계를 끈다', async () => {
      await show();
      act(() => {
        setMemberHint(false);
      });
      expectSignedOut();
      act(() => {
        setMemberHint(true);
      });
      await waitFor(() => {
        expect(countdown()).not.toBeNull();
      });
    });

    it('회원 API의 401(쿠키 만료): 머리글도 로그인하지 않은 상태가 된다', async () => {
      const unauthorized = await show();
      act(() => {
        unauthorized();
      });
      expect(hasMemberHint()).toBe(false);
      expectSignedOut();
    });

    it('다른 탭의 시계가 다 된 것이면 이 탭의 시계는 그대로 두어 끝날 때 화면을 감춘다', async () => {
      await show();
      act(() => {
        expireMemberHint();
      });
      expect(memberLink()).toBe('로그인');
      expect(countdown()).not.toBeNull();
    });
  });

  describe('내 정보에 저장하지 않은 입력이 있을 때', () => {
    const asksBeforeUnload = () => {
      const event = new Event('beforeunload', { cancelable: true });
      window.dispatchEvent(event);
      return event.defaultPrevented;
    };
    const mountMe = async (more: Parameters<typeof stubClient>[0] = {}) => {
      const { client, calls } = stubClient({
        ...more,
        'GET /api/member/me': () => me,
        'GET /api/member/auth/signup-options': () => signupOptions,
        'PUT /api/member/me': () => ({ ...me, nickname: '새이름', version: 2 }),
        'POST /api/member/me/password': () => undefined,
        'POST /api/member/auth/logout': () => undefined,
      });
      const Blank = () => <p>…</p>;
      const context = pageContext({ loading: Blank, failed: Blank, client });
      const Home = () => <h1>홈</h1>;
      const router = renderRoutes(
        [
          { path: '/', page: Home, render: 'prerender', title: 't', description: 'd' },
          {
            path: '/member/me',
            page: () => <MePage {...context} />,
            render: 'prerender',
            title: 't',
            description: 'd',
          },
        ],
        '/',
      );
      await act(() => router.navigate('/member/me'));
      await screen.findByRole('tablist', { name: '내 정보' });
      return { router, calls };
    };
    const nickname = () => screen.getByLabelText<HTMLInputElement>(/^닉네임/);
    const leaving = () => screen.queryByRole('alertdialog');
    const answer = (name: string) => {
      fireEvent.click(within(leaving() as HTMLElement).getByRole('button', { name }));
    };

    it('뒤로 가기 전에 묻고, 취소하면 입력이 남는다. 탭을 옮기거나 되돌리면 묻지 않는다', async () => {
      const { router } = await mountMe();
      expect(asksBeforeUnload()).toBe(false);
      fireEvent.change(nickname(), { target: { value: '새이름' } });
      expect(asksBeforeUnload()).toBe(true);

      fireEvent.click(screen.getByRole('tab', { name: '로그인과 보안' }));
      fireEvent.click(screen.getByRole('tab', { name: '기본 정보와 동의' }));
      expect(leaving()).toBeNull();

      nickname().focus();
      await act(() => router.navigate(-1));
      await waitFor(() => {
        expect(leaving()?.textContent).toContain('입력한 내용이 삭제됩니다');
      });
      // 처음 초점은 남는 쪽이고, Esc도 남는 쪽이다. 초점은 원래 자리로 돌아간다
      const stay = within(leaving() as HTMLElement).getByRole('button', { name: '계속 작성' });
      expect(document.activeElement).toBe(stay);
      fireEvent.keyDown(stay, { key: 'Escape' });
      expect(leaving()).toBeNull();
      expect(document.activeElement).toBe(nickname());
      expect(router.state.location.pathname).toBe('/member/me');
      expect(nickname().value).toBe('새이름');

      fireEvent.change(nickname(), { target: { value: '회원' } });
      expect(asksBeforeUnload()).toBe(false);
      await act(() => router.navigate(-1));
      expect(await screen.findByRole('heading', { name: '홈' })).toBeDefined();
      expect(leaving()).toBeNull();
    });

    it('저장한 뒤에는 묻지 않는다', async () => {
      const { router } = await mountMe();
      fireEvent.change(nickname(), { target: { value: '새이름' } });
      fireEvent.submit(nickname().closest('form') as HTMLFormElement);
      await waitFor(() => {
        expect(asksBeforeUnload()).toBe(false);
      });
      await act(() => router.navigate(-1));
      expect(await screen.findByRole('heading', { name: '홈' })).toBeDefined();
      expect(leaving()).toBeNull();
    });

    it('확인용 현재 비밀번호만 있으면 묻지 않고, 새 비밀번호가 있으면 묻는다. 바꾼 뒤에는 묻지 않는다', async () => {
      const { calls } = await mountMe();
      fireEvent.click(screen.getByRole('tab', { name: '로그인과 보안' }));
      const section = within(await screen.findByRole('region', { name: '비밀번호 변경' }));
      fireEvent.click(section.getByRole('button', { name: '새 비밀번호로 변경' }));
      const fill = (label: RegExp, value: string) => {
        fireEvent.change(section.getByLabelText(label), { target: { value } });
      };
      // 브라우저가 저장된 비밀번호를 저절로 채워도 묻지 않아야 한다
      fill(/^현재 비밀번호/, 'Maple-Harbor-Lantern-27');
      expect(asksBeforeUnload()).toBe(false);

      fill(/^새 비밀번호 \(/, 'Cedar-Window-Pebble-63');
      expect(asksBeforeUnload()).toBe(true);
      fill(/^새 비밀번호 확인/, 'Cedar-Window-Pebble-63');
      fireEvent.click(section.getByRole('button', { name: '비밀번호 변경' }));
      await waitFor(() => {
        expect(calls.map((call) => call.key)).toContain('POST /api/member/me/password');
        expect(asksBeforeUnload()).toBe(false);
      });
    });

    it('로그아웃은 보내기 전에 한 번만 묻는다', async () => {
      const { router, calls } = await mountMe();
      fireEvent.change(nickname(), { target: { value: '새이름' } });
      fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));
      answer('계속 작성');
      expect(calls.map((call) => call.key)).not.toContain('POST /api/member/auth/logout');

      fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));
      answer('나가기');
      expect(await screen.findByRole('heading', { name: '홈' })).toBeDefined();
      expect(router.state.location.pathname).toBe('/');
      expect(leaving()).toBeNull();
    });
  });

  it('로그아웃하면 홈 화면의 안내 자리에 결과가 보이고 낭독기에도 읽힌다', async () => {
    const { client } = stubClient({
      'GET /api/member/me': () => me,
      'GET /api/member/auth/signup-options': () => signupOptions,
      'POST /api/member/auth/logout': () => undefined,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    const Home = () => <h1>홈</h1>;
    const routes: PublicRoute[] = [
      { path: '/', page: Home, render: 'prerender', title: 't', description: 'd' },
      {
        path: '/member/me',
        page: () => <MePage {...context} />,
        render: 'prerender',
        title: 't',
        description: 'd',
      },
    ];
    const router = createMemoryRouter(
      createPublicRoutes(routes, { config, siteName: 'KASL', layout: Layout, notFound: Home }),
      { initialEntries: ['/member/me'] },
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );

    fireEvent.click(await screen.findByRole('button', { name: '로그아웃' }));
    await screen.findByRole('heading', { name: '홈' });
    const notice = document.querySelector('[data-kasl-navigation-notice]');
    expect(notice?.textContent).toBe('로그아웃했습니다.');
    // 본문 밖(머리글 아래)의 안내 자리다
    expect(screen.getByRole('main').contains(notice)).toBe(false);
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-live]')?.textContent).toContain(
        '로그아웃했습니다.',
      );
    });
  });

  it('머리글의 "회원 가입"은 기본으로 보이고, 끄면 "로그인"만 남는다', () => {
    const header = (options?: MemberSiteOptions) => {
      const Header = member(options).layout?.headerEnd;
      if (Header === undefined) throw new Error('머리글의 회원 링크가 없습니다');
      renderPage(() => <Header />);
      const names = screen.getAllByRole('link').map((link) => link.textContent);
      cleanup();
      return names;
    };
    expect(header()).toEqual(['로그인', '회원 가입']);
    expect(header({ headerSignup: false })).toEqual(['로그인']);
  });

  it('회원 전용 화면에서 온 로그인의 [회원 가입]은 돌아갈 곳을 넘기고, 가입 화면의 [로그인]도 그곳을 넘긴다', async () => {
    const { client } = stubClient({
      'GET /api/member/auth/signup-options': () => signupOptions,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderRoutes(
      [
        {
          path: '/member/login',
          page: () => <LoginPage {...context} />,
          render: 'prerender',
          title: 't',
          description: 'd',
        },
        {
          path: '/member/signup',
          page: () => <SignupPage {...context} />,
          render: 'prerender',
          title: 't',
          description: 'd',
        },
      ],
      '/member/login?next=%2Fmember-posts%3Fpage%3D2',
    );
    const signup = await screen.findByRole('link', { name: '회원 가입' });
    expect(signup.getAttribute('href')).toBe('/member/signup?next=%2Fmember-posts%3Fpage%3D2');
    fireEvent.click(signup);
    await screen.findByRole('heading', { level: 1, name: '회원 가입' });
    // 다른 사이트로 보내는 값은 넘기지 않는다(safeNext)
    expect(withNext('/member/login', safeNext('//evil.example.com'))).toBe('/member/login');
    expect(withNext('/member/login', safeNext('/member-posts'))).toBe(
      '/member/login?next=%2Fmember-posts',
    );
  });
});

describe('내 정보의 열람 안내', () => {
  it('운영자가 보이기로 고른 제3자 제공 기록과 열람 요구에 답변할 때 넣는 안내 문구를 보인다', async () => {
    const stub = stubClient({
      'GET /api/member/me': () => ({
        id: 1,
        email: 'a@example.com',
        nickname: '회원',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: null,
        consents: [],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: false, enabledAt: null },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: null,
      }),
      'GET /api/member/me/access-info': () => ({
        provisions: [
          {
            providedOn: '2026-11-20',
            recipient: '가상경찰서',
            items: '가입 이메일과 접속 기록',
            purpose: '사기 사건 수사',
            basisArticle: 'WARRANT',
            basisItem: null,
          },
        ],
        additionalUses: [
          {
            providedOn: '2026-11-21',
            recipient: '민원팀',
            items: '연락처',
            purpose: '재난 안내 문자 발송',
            basisArticle: 'A18_2',
            basisItem: 10,
          },
        ],
        continuous: [],
        accessResponseNotice:
          '법령에 따라 알려 드릴 수 없는 정보는 이 응답에 들어 있지 않을 수 있습니다.',
      }),
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client: stub.client });

    renderPage(() => <MePage {...context} />, '/?tab=records');

    const section = within(
      (
        await screen.findByRole('heading', {
          name: '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록',
        })
      ).parentElement as HTMLElement,
    );
    expect(
      await section.findByText(
        /가상경찰서에 가입 이메일과 접속 기록 제공\(목적: 사기 사건 수사, 영장에 따라\)/,
      ),
    ).toBeDefined();
    expect(section.getByText(/알려 드릴 수 없는 정보는/)).toBeDefined();
    // 목적 외 이용은 제3자 제공과 나누어 보인다
    expect(section.getByRole('heading', { name: '제3자 제공 현황' })).toBeDefined();
    expect(
      section.getByRole('heading', { name: '처음 알린 목적 외로 추가 이용한 내역' }),
    ).toBeDefined();
    expect(
      section.getByText(
        /민원팀이 연락처를 재난 안내 문자 발송에 이용\(공중위생 등 공공의 안전을 위해\)/,
      ),
    ).toBeDefined();
  });
});

describe('내 정보는 연 탭의 첫 응답이 모두 온 뒤 한 번에 보인다', () => {
  const meResponse = {
    id: 1,
    email: 'a@example.com',
    nickname: '회원',
    locale: 'ko',
    status: 'ACTIVE',
    createdAt: '2026-11-28T00:00:00Z',
    lastLoginAt: null,
    consents: [],
    terms: {
      currentVersion: 1,
      currentEffectiveFrom: '2026-01-01T00:00:00Z',
      agreedVersion: 1,
      agreedAt: '2026-12-01T00:00:00Z',
      agreementRequired: false,
      previousAgreements: [],
      upcomingAdverse: null,
    },
    twoStep: { enabled: false, enabledAt: null },
    policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
    session: {
      now: '2026-11-28T00:00:00Z',
      idleExpiresAt: '2026-11-28T01:00:00Z',
      maxExpiresAt: '2026-11-29T00:00:00Z',
      keepLogin: false,
    },
    extensions: {},
    unreadableExtensions: [],
    child: null,
  };

  /** `me` 밖의 GET을 모두 붙잡아 두는 가짜 서버. 붙잡은 요청은 들어온 차례로 쌓이고 하나씩 푼다(없는 주소는 404로 푼다) */
  function heldClient(answers: Record<string, () => unknown>) {
    const held: { key: string; release: () => void }[] = [];
    const get = (url: string) => {
      if (url === '/api/member/me') return Promise.resolve(meResponse);
      const key = `GET ${url}`;
      return new Promise((resolve, reject) => {
        held.push({
          key,
          release: () => {
            const answer = answers[key];
            if (answer === undefined) reject(new ApiError('not-found', 404, {}));
            else resolve(answer());
          },
        });
      });
    };
    const never = () => Promise.reject(new Error('부르지 않는 요청'));
    const client = {
      request: (method: string, url: string) => (method === 'GET' ? get(url) : never()),
      get,
      post: never,
      put: never,
      patch: never,
      delete: never,
      download: never,
      use: () => () => undefined,
    } as unknown as ApiClient;
    return { client, held };
  }

  it('늦게 온 응답(기기 목록의 "없습니다" 한 줄)이 그 아래의 [본인인증]을 밀지 않는다', async () => {
    const { client, held } = heldClient({
      'GET /api/member/auth/signup-options': () => ({
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: true,
        extensions: [],
      }),
      'GET /api/member/me/devices': () => [],
      'GET /api/member/me/identity': () => ({ providers: ['test'], identity: null }),
    });
    const Loading = () => <p>불러오는 중</p>;
    const context = {
      ...pageContext({ loading: Loading, failed: Loading, client }),
    };
    renderPage(() => <MePage {...context} />, '/?tab=security');

    const below = () => screen.queryByRole('region', { name: '본인인증' });
    await screen.findByRole('heading', { name: '내 정보', level: 1 });
    const released = new Set<string>();
    // 붙잡은 요청을 하나씩 푼다. 기기 목록은 설정(signup-options)이 온 뒤에야 묻는다: 뒤늦게 붙는 구역도 기다리는지 본다
    for (let round = 0; round < 50; round += 1) {
      await waitFor(() => {
        expect(held.length).toBeGreaterThan(released.size);
      });
      // 아직 풀지 않은 요청이 있는 동안 아래 구역은 보이지 않는다
      expect(below()).toBeNull();
      const next = held.find((request) => !released.has(request.key));
      if (next === undefined) break;
      released.add(next.key);
      await act(async () => {
        next.release();
        await Promise.resolve();
      });
      if (held.every((request) => released.has(request.key))) {
        // 마지막 요청을 푼 뒤 새 요청이 생기지 않으면 끝
        await new Promise((resolve) => setTimeout(resolve, 0));
        if (held.every((request) => released.has(request.key))) break;
      }
    }
    expect(released).toContain('GET /api/member/me/devices');

    await screen.findByRole('region', { name: '본인인증' });
    // 보일 때 위의 기기 구역은 이미 다 그려져 있다
    expect(screen.getByText('로그인 유지를 사용하는 기기가 없습니다.')).toBeDefined();
    // 열지 않은 탭의 것은 묻지도 기다리지도 않는다
    expect(released).not.toContain('GET /api/member/me/inquiries');
  });

  it('나중에 연 탭도 그 구역들의 첫 응답이 모두 온 뒤 보이고, 그동안 탭 줄은 그대로다', async () => {
    const { client, held } = heldClient({
      'GET /api/member/me/inquiries': () => [],
    });
    const Loading = () => <p>불러오는 중</p>;
    const context = pageContext({ loading: Loading, failed: Loading, client });
    renderPage(() => <MePage {...context} />);
    await screen.findByRole('heading', { name: '내 정보', level: 1 });
    const release = async () => {
      const pending = held.splice(0);
      await act(async () => {
        for (const request of pending) request.release();
        await new Promise((resolve) => setTimeout(resolve, 0));
      });
    };
    await waitFor(() => {
      expect(held.map((request) => request.key)).toEqual(['GET /api/member/auth/signup-options']);
    });
    await release();

    const records = await screen.findByRole('tab', { name: '문의와 기록' });
    expect(screen.queryByText('불러오는 중')).toBeNull();
    fireEvent.click(records);
    await waitFor(() => {
      expect(held.map((request) => request.key)).toContain('GET /api/member/me/inquiries');
    });
    expect(records.getAttribute('aria-selected')).toBe('true');
    expect(screen.queryByRole('region', { name: '내 문의' })).toBeNull();
    expect(
      screen.getAllByText('불러오는 중').some((node) => node.closest('[hidden]') === null),
    ).toBe(true);
    for (let round = 0; round < 50 && held.length > 0; round += 1) await release();
    expect(await screen.findByRole('region', { name: '내 문의' })).toBeDefined();
  });

  it('회원 정보가 캐시에 있어도 뒤로 가기의 스크롤은 구역이 보인 뒤에 복원한다', async () => {
    // 첫 화면도 방문 기록의 이동(POP)이다: 저장해 둔 위치가 있으면 감싸개가 본문 <h1>이 알린 뒤 복원한다
    sessionStorage.setItem('kasl-scroll', JSON.stringify({ 'default /': 1234 }));
    const restored: boolean[] = [];
    const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => {
      restored.push(screen.queryByRole('button', { name: '닉네임 저장' }) !== null);
    });
    try {
      const { client, held } = heldClient({});
      const Loading = () => <p>불러오는 중</p>;
      const context = pageContext({ loading: Loading, failed: Loading, client });
      const queryClient = new QueryClient();
      queryClient.setQueryData(apiKey(MEMBER_ME_URL), { me: meResponse, receivedAt: Date.now() });
      const Page = () => <MePage {...context} />;
      const router = createMemoryRouter(
        createPublicRoutes(
          [{ path: '/', page: Page, render: 'prerender', title: 't', description: 'd' }],
          { config, siteName: 'KASL', layout: Outlet, notFound: Page },
        ),
        { initialEntries: ['/'] },
      );
      render(
        <QueryClientProvider client={queryClient}>
          <RouterProvider router={router} />
        </QueryClientProvider>,
      );
      await screen.findByRole('heading', { name: '내 정보', level: 1 });
      await waitFor(() => {
        expect(held.length).toBeGreaterThan(0);
      });
      // 구역이 감춰진 짧은 문서에 복원하면 잘린다: 아직 복원하지 않는다
      expect(scrollTo).not.toHaveBeenCalledWith(0, 1234);
      for (let round = 0; round < 50 && held.length > 0; round += 1) {
        const pending = held.splice(0);
        await act(async () => {
          for (const request of pending) request.release();
          await new Promise((resolve) => setTimeout(resolve, 0));
        });
      }
      await screen.findByRole('button', { name: '닉네임 저장' });
      await waitFor(() => {
        expect(scrollTo).toHaveBeenCalledWith(0, 1234);
      });
      expect(restored).toEqual([true]);
    } finally {
      scrollTo.mockRestore();
      sessionStorage.removeItem('kasl-scroll');
    }
  });

  it('구역의 응답이 오지 않아도 기한이 지나면 온 것까지로 보인다', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const { client } = heldClient({});
      const Loading = () => <p>불러오는 중</p>;
      const context = pageContext({ loading: Loading, failed: Loading, client });
      renderPage(() => <MePage {...context} />);
      await screen.findByRole('heading', { name: '내 정보', level: 1 });
      await waitFor(() => {
        expect(screen.getAllByText('불러오는 중').length).toBeGreaterThan(0);
      });
      expect(screen.queryByRole('button', { name: '닉네임 저장' })).toBeNull();
      await act(async () => {
        await vi.advanceTimersByTimeAsync(FIRST_LOADS_DEADLINE_MS);
      });
      expect(await screen.findByRole('button', { name: '닉네임 저장' })).toBeDefined();
    } finally {
      vi.useRealTimers();
    }
  });
});

describe('만 14세 미만 아동 안내', () => {
  it('아동의 정보를 받기 전의 안내는 아동용 개인정보 안내(/privacy/children)로 연결한다', () => {
    renderPage(() => <GuardianNotice siteName="데모문화재단" contact="02-000-0000" />);

    expect(screen.getByText(/데모문화재단\(연락처: 02-000-0000\)/)).toBeTruthy();
    // 가입 화면에서 이미 고른 값이 사라지지 않게 새 창으로 연다
    const guide = screen.getByRole('link', {
      name: '내 정보를 어떻게 쓰고 지키는지 쉬운 말로 읽어 보기 (새 창)',
    });
    expect(guide.getAttribute('href')).toBe('/privacy/children');
    expect(guide.getAttribute('target')).toBe('_blank');
  });
});

describe('통지 메일의 받지 않기 링크', () => {
  const CHECK = 'POST /api/member/auth/usage-notice/check';
  const CHOOSE = 'POST /api/member/auth/usage-notice/choose';

  function openLink(stub: ReturnType<typeof stubClient>, token: string | null) {
    window.history.replaceState(null, '', token === null ? '/' : `/#${token}`);
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client: stub.client });
    renderPage(() => <UsageNoticeLinkPage {...context} />);
  }

  it('링크를 열면 상태만 묻고 바꾸지 않으며, 버튼을 눌러야 거부를 보낸다', async () => {
    const stub = stubClient({
      [CHECK]: () => ({ refused: false }),
      [CHOOSE]: () => ({ refused: true }),
    });

    openLink(stub, '7-1800000000-abc');

    expect(await screen.findByText('지금 이 이메일 주소로 통지를 받고 있습니다.')).toBeDefined();
    expect(stub.calls.map((call) => call.key)).toEqual([CHECK]);
    // 토큰은 주소에서 지워지고 본문으로만 간다
    expect(window.location.hash).toBe('');
    expect(stub.calls[0]?.body).toEqual({ token: '7-1800000000-abc' });

    fireEvent.click(screen.getByRole('button', { name: '받지 않기' }));

    expect(
      await screen.findByText('앞으로 개인정보 이용·제공 내역 통지를 보내지 않습니다.'),
    ).toBeDefined();
    expect(stub.calls.at(-1)).toEqual({
      key: CHOOSE,
      body: { token: '7-1800000000-abc', refuse: true },
    });
    expect(screen.getByRole('button', { name: '다시 받기' })).toBeDefined();
  });

  it('사용할 수 없는 링크(404)면 내 정보에서 고르는 길을 알리고 버튼을 그리지 않는다', async () => {
    const stub = stubClient({});

    openLink(stub, 'forged');

    expect(
      (
        await screen.findByText(/^사용할 수 없는 링크입니다\. 기한이 지났거나 링크가 잘렸을/)
      ).getAttribute('role'),
    ).toBe('alert');
    // 통지를 받을지 정하는 구역이 있는 탭으로 간다
    expect(screen.getByRole('link', { name: '내 정보로 가기' }).getAttribute('href')).toBe(
      '/member/me?tab=records',
    );
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('사이트가 통지 대상이 아니면(409) 그렇다고 알린다', async () => {
    const stub = stubClient({
      [CHECK]: () => {
        throw new ApiError('conflict', 409, {});
      },
    });

    openLink(stub, '7-1800000000-abc');

    expect(
      await screen.findByText('이 사이트는 지금 개인정보 이용·제공 내역 통지를 보내지 않습니다.'),
    ).toBeDefined();
    expect(screen.queryByRole('button')).toBeNull();
  });
});

describe('내 정보: 이메일 변경의 코드 다시 받기', () => {
  it('비밀번호를 다시 넣어 새 코드를 받아 오면 코드 단계에 "새 코드를 보냈다"가 보인다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me': () => ({
        id: 1,
        email: 'a@example.com',
        nickname: '회원',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: '2026-11-28T00:00:00Z',
        consents: [],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: false, enabledAt: null },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: null,
      }),
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        extensions: [],
      }),
      'POST /api/member/me/email': () => undefined,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <MePage {...context} />, '/?tab=security');
    const resent =
      'new@example.com 주소로 새 코드를 보냈습니다. 앞서 받은 코드는 사용할 수 없습니다.';

    fireEvent.click(await screen.findByRole('button', { name: '새 이메일 주소로 변경' }));
    const section = () => within(screen.getByRole('region', { name: '이메일 변경' }));
    fireEvent.change(section().getByLabelText(/^새 이메일/), {
      target: { value: 'new@example.com' },
    });
    fireEvent.change(section().getByLabelText(/^현재 비밀번호/), {
      target: { value: 'current-password-1' },
    });
    fireEvent.click(section().getByRole('button', { name: '인증 코드 받기' }));
    // 처음 받은 코드에는 "새 코드" 글이 없다
    await screen.findByRole('heading', { name: '새 이메일의 인증 코드 입력' });
    expect(screen.queryByText(resent)).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '코드 다시 받기' }));
    fireEvent.change(await section().findByLabelText(/^현재 비밀번호/), {
      target: { value: 'current-password-1' },
    });
    fireEvent.click(section().getByRole('button', { name: '코드 다시 받기' }));

    await screen.findByRole('heading', { name: '새 이메일의 인증 코드 입력' });
    expectVisibleText(resent);
    expect(calls.filter((call) => call.key === 'POST /api/member/me/email')).toHaveLength(2);
  });

  it('2단계 로그인을 켠 회원은 지금 이메일의 코드를 확인한 뒤에 새 주소로 코드를 받고, 비밀번호를 다시 보내지 않는다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me': () => ({
        id: 1,
        email: 'a@example.com',
        nickname: '회원',
        locale: 'ko',
        status: 'ACTIVE',
        createdAt: '2026-11-28T00:00:00Z',
        lastLoginAt: '2026-11-28T00:00:00Z',
        consents: [],
        terms: {
          currentVersion: 1,
          currentEffectiveFrom: '2026-01-01T00:00:00Z',
          agreedVersion: 1,
          agreedAt: '2026-12-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [],
          upcomingAdverse: null,
        },
        twoStep: { enabled: true, enabledAt: '2026-12-20T03:00:00Z' },
        policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
        session: {
          now: '2026-11-28T00:00:00Z',
          idleExpiresAt: '2026-11-28T01:00:00Z',
          maxExpiresAt: '2026-11-29T00:00:00Z',
          keepLogin: false,
        },
        extensions: {},
        unreadableExtensions: [],
        child: null,
      }),
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        extensions: [],
      }),
      'POST /api/member/me/two-step/code': () => undefined,
      'POST /api/member/me/email': () => undefined,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    renderPage(() => <MePage {...context} />, '/?tab=security');
    fireEvent.click(await screen.findByRole('button', { name: '새 이메일 주소로 변경' }));
    const section = () => within(screen.getByRole('region', { name: '이메일 변경' }));
    expect(section().getByText(/등록한 패스키도 없으면 사이트 운영자에게 문의해/)).toBeDefined();
    const fill = (label: RegExp, value: string) => {
      fireEvent.change(section().getByLabelText(label), { target: { value } });
    };
    // 지금 주소를 적으면 코드를 보내기 전에 알린다
    fill(/^새 이메일/, 'A@example.com');
    fill(/^현재 비밀번호/, 'current-password-1');
    fireEvent.click(section().getByRole('button', { name: '인증 코드 받기' }));
    await section().findByText(/^지금 사용하는 이메일과 같습니다/);
    fill(/^새 이메일/, 'new@example.com');
    fireEvent.click(section().getByRole('button', { name: '인증 코드 받기' }));
    await screen.findByRole('heading', { name: '지금 이메일의 인증 코드 입력' });
    fill(/^인증 코드/, '123456');
    fireEvent.click(section().getByRole('button', { name: '확인하고 새 이메일로 코드 받기' }));
    await screen.findByRole('heading', { name: '새 이메일의 인증 코드 입력' });

    expect(calls.filter((call) => call.key.startsWith('POST /api/member/me/'))).toEqual([
      {
        key: 'POST /api/member/me/two-step/code',
        body: { currentPassword: 'current-password-1', action: 'EMAIL_CHANGE' },
      },
      {
        key: 'POST /api/member/me/email',
        body: { code: '123456', newEmail: 'new@example.com' },
      },
    ]);
  });
});

describe('내 정보: 다른 곳에서 먼저 바꾼 값 (409 conflict)', () => {
  const member = (nickname: string, version: number, city = '서울') => ({
    id: 1,
    email: 'a@example.com',
    nickname,
    version,
    locale: 'ko',
    status: 'ACTIVE',
    createdAt: '2026-11-28T00:00:00Z',
    lastLoginAt: '2026-11-28T00:00:00Z',
    consents: [],
    terms: {
      currentVersion: 1,
      currentEffectiveFrom: '2026-01-01T00:00:00Z',
      agreedVersion: 1,
      agreedAt: '2026-12-01T00:00:00Z',
      agreementRequired: false,
      previousAgreements: [],
      upcomingAdverse: null,
    },
    twoStep: { enabled: false, enabledAt: null },
    policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
    session: {
      now: '2026-11-28T00:00:00Z',
      idleExpiresAt: '2026-11-28T01:00:00Z',
      maxExpiresAt: '2026-11-29T00:00:00Z',
      keepLogin: false,
    },
    extensions: { address: { city } },
    unreadableExtensions: [],
    child: null,
  });
  const RELOAD = '최신 내용 다시 불러오기';

  function renderMe(put: ApiClient['put']) {
    const server = { me: member('처음 이름', 3) };
    const { client } = stubClient({
      'GET /api/member/me': () => server.me,
      'GET /api/member/auth/signup-options': () => ({
        signupMode: 'OPEN',
        under14: 'BLOCK',
        passwordMinLength: 15,
        passwordMaxLength: 128,
        consents: [],
        policyVersion: '1',
        keepLoginDays: 30,
        keepLoginEnabled: false,
        extensions: [
          {
            key: 'address',
            label: '주소',
            sensitiveConsent: null,
            requiredAtSignup: false,
            fields: [extensionField('city', '도시', { maxLength: 50 })],
          },
        ],
      }),
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client: { ...client, put } });
    renderPage(() => <MePage {...context} />);
    return server;
  }
  const conflict = () =>
    Promise.reject(
      new ApiError('conflict', 409, {
        code: 'conflict',
        detail: '다른 곳에서 먼저 수정했습니다.',
      }),
    );

  it.each([
    {
      name: '프로필',
      field: /^닉네임/,
      url: '/api/member/me',
      sent: { nickname: '이 탭 값', version: 3 },
      resent: '/api/member/me',
    },
    {
      name: '부가 정보',
      field: /^도시/,
      url: '/api/member/me/extensions/address?version=3',
      sent: { city: '이 탭 값' },
      resent: '/api/member/me/extensions/address?version=5',
    },
  ])(
    '$name: 입력한 값을 남기고 알리며, 다시 불러오면 지금 값과 새 버전으로 이어 고친다',
    async ({ field, url, sent, resent }) => {
      const put = vi.fn<(url: string, body?: unknown) => Promise<unknown>>(conflict);
      const server = renderMe(put as unknown as ApiClient['put']);
      const input = await screen.findByLabelText<HTMLInputElement>(field);
      const form = input.closest('form') as HTMLFormElement;
      server.me = member('다른 탭 값', 5, '다른 탭 값');
      fireEvent.change(input, { target: { value: '이 탭 값' } });
      fireEvent.submit(form);

      const reload = await within(form).findByRole('button', { name: RELOAD });
      expect(put).toHaveBeenLastCalledWith(url, sent);
      expect(input.value).toBe('이 탭 값');
      expect(within(form).getByRole('alert').textContent).toContain('저장되지 않았고');

      fireEvent.click(reload);
      await waitFor(() => {
        expect(within(form).getByLabelText<HTMLInputElement>(field).value).toBe('다른 탭 값');
      });
      expect(document.activeElement).toBe(within(form).getByLabelText(field));
      expect(within(form).queryByRole('button', { name: RELOAD })).toBeNull();

      fireEvent.submit(form);
      await waitFor(() => {
        expect(put.mock.lastCall?.[0]).toBe(resent);
      });
      if (resent === '/api/member/me') {
        expect(put.mock.lastCall?.[1]).toEqual({ nickname: '다른 탭 값', version: 5 });
      }
    },
  );
});

describe('내 정보의 부가 정보: 이미 저장된 값', () => {
  function renderClub(stored: Record<string, unknown> | null, unreadable: string[] = []) {
    const put = vi.fn<(url: string, body?: unknown) => Promise<unknown>>(() =>
      Promise.resolve({ ...ME, version: 2 }),
    );
    const { client } = stubClient({
      'GET /api/member/me': () => ({
        ...ME,
        version: 1,
        extensions: { club: stored },
        unreadableExtensions: unreadable,
      }),
      'GET /api/member/auth/signup-options': () => ({
        ...SIGNUP_OPTIONS,
        extensions: [
          { key: 'club', requiredAtSignup: false, sensitiveConsent: null, fields: CLUB_FIELDS },
        ],
      }),
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({
      loading: Blank,
      failed: Blank,
      client: { ...client, put: put as unknown as ApiClient['put'] },
    });
    renderPage(() => <MePage {...context} />);
    return put;
  }
  const save = () => fireEvent.click(screen.getByRole('button', { name: '추가 정보 저장' }));

  it('한 칸만 고치면 다른 칸은 저장된 값 그대로 보낸다', async () => {
    const stored = {
      name: '독서회',
      region: 'SEOUL',
      joined: '2020-03-01',
      term: 7,
      leader: true,
      intro: '첫 줄\n둘째 줄',
    };
    const put = renderClub(stored);
    fireEvent.change(await screen.findByLabelText('모임 이름 (필수)'), {
      target: { value: '산책 모임' },
    });
    save();
    await waitFor(() => {
      expect(put).toHaveBeenCalledWith('/api/member/me/extensions/club?version=1', {
        ...stored,
        name: '산책 모임',
      });
    });
  });

  it('답한 적이 없는 체크 칸과 비어 있던 칸은 답하지 않은 채로 남긴다', async () => {
    const stored = {
      name: '독서회',
      region: null,
      joined: null,
      term: null,
      leader: null,
      intro: null,
    };
    const put = renderClub(stored);
    await screen.findByLabelText('모임 이름 (필수)');
    save();
    await waitFor(() => {
      expect(put.mock.lastCall?.[1]).toEqual(stored);
    });
  });

  it('지금 선택지에 없는 값과 범위 밖의 값은 그대로 보이고, 범위 밖의 값은 그 칸의 오류로 알린다', async () => {
    const put = renderClub({ name: '독서회', region: 'DAEGU', joined: null, term: 150 });
    const region = await screen.findByRole('combobox', { name: /활동 지역/ });
    expect(region.textContent).toContain('DAEGU (지금은 선택할 수 없는 항목)');
    const term = screen.getByLabelText<HTMLInputElement>('기수 (선택)');
    expect(term.value).toBe('150');
    save();
    await waitFor(() => {
      expect(term.getAttribute('aria-invalid')).toBe('true');
    });
    expect(put).not.toHaveBeenCalled();

    fireEvent.change(term, { target: { value: '15' } });
    save();
    await waitFor(() => {
      expect(put.mock.lastCall?.[1]).toMatchObject({ region: 'DAEGU', term: 15 });
    });
  });

  it('한 줄 칸에 줄바꿈이 있는 값이 저장돼 있으면 지우지 않고 여러 줄로 보인다', async () => {
    renderClub({ name: '독서회\n2기' });
    const name = await screen.findByLabelText<HTMLTextAreaElement>('모임 이름 (필수)');
    expect(name.value).toBe('독서회\n2기');
  });

  it('저장된 값을 읽지 못했으면 빈 양식 대신 까닭을 알린다', async () => {
    renderClub(null, ['club']);
    expect(await screen.findByText(/저장된 내용은 삭제되지 않았습니다/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: '추가 정보 저장' })).toBeNull();
  });
});

const ME = {
  id: 1,
  email: 'a@example.com',
  nickname: '회원',
  locale: 'ko',
  status: 'ACTIVE',
  createdAt: '2026-11-28T00:00:00Z',
  lastLoginAt: '2026-11-28T00:00:00Z',
  consents: [],
  terms: {
    currentVersion: 1,
    currentEffectiveFrom: '2026-01-01T00:00:00Z',
    agreedVersion: 1,
    agreedAt: '2026-12-01T00:00:00Z',
    agreementRequired: false,
    previousAgreements: [],
    upcomingAdverse: null,
  },
  twoStep: { enabled: false, enabledAt: null },
  policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
  session: {
    now: '2026-11-28T00:00:00Z',
    idleExpiresAt: '2026-11-28T01:00:00Z',
    maxExpiresAt: '2026-11-29T00:00:00Z',
    keepLogin: false,
  },
  extensions: {},
  unreadableExtensions: [],
  child: null,
};

const SIGNUP_OPTIONS = {
  signupMode: 'OPEN',
  under14: 'BLOCK',
  passwordMinLength: 15,
  passwordMaxLength: 128,
  consents: [],
  policyVersion: '1',
  keepLoginDays: 30,
  keepLoginEnabled: false,
  loginLockMinutes: 30,
  guardianConsentAvailable: false,
  termsVersion: 1,
  termsEffectiveFrom: '2026-11-30T15:00:00Z',
  termsPending: false,
  guardianStatementVersion: '3',
  guardianProviders: [],
  extensions: [],
};

function contextOf(stub: ReturnType<typeof stubClient>) {
  const Blank = () => <p>…</p>;
  return pageContext({ loading: Blank, failed: Blank, client: stub.client });
}

const invalid = (field: string, message: string) =>
  new ApiError('validation', 400, { errors: [{ field, message }] });

describe('서버의 칸 오류는 그 칸이나 폼 끝에 보인다', () => {
  it('탈퇴: 현재 비밀번호가 틀리면 확인 창을 닫고 비밀번호 칸에 보이며 초점을 옮긴다', async () => {
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/me/withdrawal': () => {
        throw invalid('currentPassword', '현재 비밀번호가 맞지 않습니다.');
      },
    });
    const context = contextOf(stub);
    renderPage(() => <MePage {...context} />, '/?tab=withdraw');

    const section = within(await screen.findByRole('region', { name: '회원 탈퇴' }));
    fireEvent.click(section.getAllByRole('radio')[1]!);
    const password = section.getByLabelText(/^현재 비밀번호/);
    fireEvent.change(password, { target: { value: 'Wrong-Password-Lantern-4' } });
    fireEvent.click(section.getByRole('button', { name: '탈퇴하기' }));
    const dialog = await screen.findByRole('alertdialog');
    fireEvent.click(within(dialog).getByRole('button', { name: '탈퇴하기' }));

    await waitFor(() => {
      expect(password.getAttribute('aria-invalid')).toBe('true');
    });
    expect(section.getByText('현재 비밀번호가 맞지 않습니다.')).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(password);
    });
    expect(stub.calls.at(-1)).toEqual({
      key: 'POST /api/member/me/withdrawal',
      body: { currentPassword: 'Wrong-Password-Lantern-4', contentChoice: 'DELETE' },
    });
  });

  it('탈퇴: 선택과 관계없이 남는 것이 있으면 선택 항목과 확인 창에 이유를 알리고, 모두 삭제한다고 하지 않는다', async () => {
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'GET /api/member/me/withdrawal-notices': () => [
        {
          handler: 'club-notice',
          name: '동호회 공지',
          text: '동호회 이름으로 게시한 공지입니다.',
          kept: true,
          count: 3,
        },
      ],
    });
    const context = contextOf(stub);
    renderPage(() => <MePage {...context} />, '/?tab=withdraw');

    const section = within(await screen.findByRole('region', { name: '회원 탈퇴' }));
    const kept = await section.findByRole('listitem');
    expect(kept.textContent).toContain('동호회 공지');
    expect(kept.textContent).toContain('3');
    expect(kept.textContent).toContain('동호회 이름으로 게시한 공지입니다.');
    fireEvent.click(section.getByRole('radio', { name: /제외하고 모두 삭제/ }));
    fireEvent.change(section.getByLabelText(/^현재 비밀번호/), {
      target: { value: 'Correct-Horse-Battery-1' },
    });
    fireEvent.click(section.getByRole('button', { name: '탈퇴하기' }));

    const dialog = await screen.findByRole('alertdialog');
    expect(dialog.textContent).toContain('동호회 이름으로 게시한 공지입니다.');
    expect(dialog.textContent).toMatch(/제외하고/);
  });

  it('탈퇴: 남는 것을 확인하지 못해도 탈퇴할 수 있고, 확인하지 못했다고 알리며 다시 확인할 수 있다', async () => {
    let failing = true;
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'GET /api/member/me/withdrawal-notices': () => {
        if (failing) throw new ApiError('server', 500, {});
        return [];
      },
    });
    const context = contextOf(stub);
    renderPage(() => <MePage {...context} />, '/?tab=withdraw');

    const section = within(await screen.findByRole('region', { name: '회원 탈퇴' }));
    const retry = await section.findByRole('button', { name: '남는 내용 다시 확인' });
    expect(section.getByRole('button', { name: '탈퇴하기' })).toBeDefined();
    failing = false;
    fireEvent.click(retry);

    await waitFor(() => {
      expect(section.queryByRole('button', { name: '남는 내용 다시 확인' })).toBeNull();
    });
  });

  it('2단계 로그인을 켠 회원의 탈퇴: 확인 창 뒤에 이메일로 받은 코드를 입력해야 탈퇴되고, 비밀번호는 다시 보내지 않는다', async () => {
    const stub = stubClient({
      'GET /api/member/me': () => ({
        ...ME,
        twoStep: { enabled: true, enabledAt: '2026-12-01T00:00:00Z' },
      }),
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/me/two-step/code': () => undefined,
      'POST /api/member/me/withdrawal': () => undefined,
    });
    const context = contextOf(stub);
    renderPage(() => <MePage {...context} />, '/?tab=withdraw');

    const section = within(await screen.findByRole('region', { name: '회원 탈퇴' }));
    expect(section.getByText(/2단계 로그인을 사용 중이므로 탈퇴하려면/)).toBeDefined();
    fireEvent.click(section.getAllByRole('radio')[1]!);
    fireEvent.change(section.getByLabelText(/^현재 비밀번호/), {
      target: { value: 'Correct-Horse-Battery-1' },
    });
    fireEvent.click(section.getByRole('button', { name: '인증 코드 받기' }));
    const dialog = within(await screen.findByRole('alertdialog'));
    expect(dialog.getByText(/내가 작성한 글과 댓글도 모두 삭제합니다/)).toBeDefined();
    expect(stub.calls.some((call) => call.key === 'POST /api/member/me/two-step/code')).toBe(false);
    fireEvent.click(dialog.getByRole('button', { name: '인증 코드 받기' }));

    fireEvent.change(await section.findByLabelText(/^인증 코드/), { target: { value: '123456' } });
    expect(section.getByText(/내가 작성한 글과 댓글도 모두 삭제합니다/)).toBeDefined();
    fireEvent.click(section.getByRole('button', { name: '탈퇴하기' }));

    await waitFor(() => {
      expect(stub.calls.filter((call) => call.key.startsWith('POST'))).toEqual([
        {
          key: 'POST /api/member/me/two-step/code',
          body: { currentPassword: 'Correct-Horse-Battery-1', action: 'WITHDRAW' },
        },
        {
          key: 'POST /api/member/me/withdrawal',
          body: { code: '123456', contentChoice: 'DELETE' },
        },
      ]);
    });
  });

  it('비밀번호 변경: 새 비밀번호가 지금과 같다는 오류는 새 비밀번호 칸에 보이며 초점을 옮긴다', async () => {
    const message = '지금 사용하는 비밀번호와 같습니다. 다른 비밀번호를 입력해 주세요.';
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/me/password': () => {
        throw invalid('newPassword', message);
      },
    });
    const context = contextOf(stub);
    renderPage(() => <MePage {...context} />, '/?tab=security');

    const section = within(await screen.findByRole('region', { name: '비밀번호 변경' }));
    fireEvent.click(section.getByRole('button', { name: '새 비밀번호로 변경' }));
    const same = 'Correct-Horse-Battery-1';
    fireEvent.change(section.getByLabelText(/^현재 비밀번호/), { target: { value: same } });
    const password = section.getByLabelText(/^새 비밀번호 \(/);
    fireEvent.change(password, { target: { value: same } });
    fireEvent.change(section.getByLabelText(/^새 비밀번호 확인/), { target: { value: same } });
    fireEvent.click(section.getByRole('button', { name: '비밀번호 변경' }));

    expect(await section.findByText(message)).toBeDefined();
    expect(password.getAttribute('aria-invalid')).toBe('true');
    await waitFor(() => {
      expect(document.activeElement).toBe(password);
    });
    // 바뀌지 않았으므로 결과 안내는 없다
    expect(section.queryByText(/비밀번호를 변경했습니다/)).toBeNull();
  });

  it('비밀번호 재설정 요청: 서버가 거부한 이메일은 이메일 칸에 보인다', async () => {
    const stub = stubClient({
      'POST /api/member/auth/password-reset/request': () => {
        throw invalid('email', '이메일 주소의 형식이 맞지 않습니다.');
      },
    });
    clearLinkToken();
    const context = contextOf(stub);
    renderPage(() => <ResetPasswordPage {...context} />);

    const email = await screen.findByLabelText(/이메일/);
    fireEvent.change(email, { target: { value: 'a@example.com' } });
    fireEvent.click(within(email.closest('form')!).getByRole('button'));

    await waitFor(() => {
      expect(email.getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getByText('이메일 주소의 형식이 맞지 않습니다.')).toBeDefined();
  });

  const PASSKEY_MEMBER = {
    email: 'a@example.com',
    twoStep: { enabled: false, enabledAt: null },
  } as unknown as MemberMe;

  it.each([
    ['name', '이름이 너무 깁니다.', true],
    ['credential', '패스키를 확인하지 못했습니다.', false],
  ])('패스키 등록: 서버의 %s 오류 문구를 보인다', async (field, message, placed) => {
    vi.stubGlobal('PublicKeyCredential', function PublicKeyCredential() {});
    vi.stubGlobal('navigator', { userAgent: '', credentials: { create: vi.fn(), get: vi.fn() } });
    const logged = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    try {
      const context = contextOf(stubClient({ 'GET /api/member/me/passkeys': () => [] }));
      const api = {
        ...context.api,
        passkeyRegistration: () => Promise.reject(invalid(field, message)),
      };
      renderPage(() => (
        <PasskeySection {...context} api={api} me={PASSKEY_MEMBER} notify={vi.fn()} />
      ));

      fireEvent.click(await screen.findByRole('button', { name: '패스키 추가' }));
      const password = screen.getByLabelText(/^현재 비밀번호/);
      fireEvent.change(password, { target: { value: 'Maple-Harbor-Lantern-27' } });
      fireEvent.submit(password.closest('form')!);

      expect(await screen.findByText(message)).toBeDefined();
      expect(screen.getByLabelText(/이름/).getAttribute('aria-invalid')).toBe(
        placed ? 'true' : null,
      );
    } finally {
      logged.mockRestore();
      vi.unstubAllGlobals();
    }
  });
});

describe('메일의 링크로 연 화면을 새로 고쳤을 때', () => {
  const REOPEN = /^이메일의 링크로 여는 화면입니다\. 화면을 새로 고쳤거나/;
  const UNUSABLE = memberI18n.t('ko', 'kasl.member.link.unusable');

  /** 새로 고침: 메모리의 토큰은 없어지고 탭 저장소의 경로만 남는다 */
  function reload(pathname: string) {
    cleanup();
    const opened = window.sessionStorage.getItem('kasl.link-opened');
    clearLinkToken();
    if (opened !== null) window.sessionStorage.setItem('kasl.link-opened', opened);
    window.history.replaceState(null, '', pathname);
  }

  afterEach(() => {
    clearLinkToken();
    window.history.replaceState(null, '', '/');
  });

  it('초대: 토큰 없이 열리면 링크를 다시 눌러 달라고 하고, 서버가 404로 답하면 쓸 수 없는 링크라고 한다', async () => {
    const context = contextOf(
      stubClient({ 'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS }),
    );
    clearLinkToken();
    renderPage(() => <InvitePage {...context} />);
    expect(await screen.findByText(REOPEN)).toBeDefined();
    expect(screen.queryByText(UNUSABLE)).toBeNull();
    cleanup();

    window.history.replaceState(null, '', '/#forged');
    renderPage(() => <InvitePage {...context} />);
    expect((await screen.findByText(UNUSABLE)).getAttribute('role')).toBe('alert');
    expect(screen.queryByText(REOPEN)).toBeNull();
  });

  it('비밀번호 재설정: 요청 폼과 함께 까닭을 알리고, 링크 없이 처음 열면 폼만 보인다', async () => {
    const context = contextOf(
      stubClient({
        'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
        'POST /api/member/auth/password-reset/check': () => ({
          expiresAt: '2026-12-03T00:30:00Z',
        }),
      }),
    );
    clearLinkToken();
    renderPage(() => <ResetPasswordPage {...context} />);
    await screen.findByLabelText(/이메일/);
    expect(screen.queryByText(REOPEN)).toBeNull();
    cleanup();

    window.history.replaceState(null, '', '/#token-abc');
    renderPage(() => <ResetPasswordPage {...context} />);
    await screen.findByLabelText(/^새 비밀번호 \(/);
    // 저장소에는 경로만 남기고 토큰은 넣지 않는다
    const stored = Array.from({ length: window.sessionStorage.length }, (_, index) =>
      window.sessionStorage.getItem(window.sessionStorage.key(index) ?? ''),
    );
    expect(stored).toContain('/');
    expect(stored.join()).not.toContain('token-abc');

    reload('/');
    renderPage(() => <ResetPasswordPage {...context} />);
    expect(await screen.findByText(REOPEN)).toBeDefined();
    expect(screen.getByLabelText(/이메일/)).toBeDefined();
  });

  it('비밀번호 재설정: 소셜 로그인을 켠 사이트에서만 소셜 계정이 해제된다고 알린다', async () => {
    const show = async (providers: string[]) => {
      const context = contextOf(
        stubClient({ 'GET /api/member/auth/social/providers': () => providers }),
      );
      clearLinkToken();
      renderPage(() => <ResetPasswordPage {...context} />);
      const notice = await screen.findByText(
        providers.length > 0 ? /소셜 계정과 등록한 패스키가 모두/ : /등록한 패스키가 모두/,
      );
      const text = notice.textContent;
      cleanup();
      return text;
    };

    expect(await show([])).toBe(
      '이메일의 링크로 비밀번호를 재설정하면 이 계정에 등록한 패스키가 모두 해제됩니다. 다시 사용하려면 로그인한 뒤 내 정보에서 새로 등록해 주세요.',
    );
    expect(await show(['google'])).toContain('이 계정에 연결한 소셜 계정과 등록한 패스키가');
  });

  it('비밀번호 재설정: 쓸 수 없는 링크였으면 새로 고쳐도 다시 열라고 하지 않는다', async () => {
    const context = contextOf(stubClient({}));
    window.history.replaceState(null, '', '/#used');
    renderPage(() => <ResetPasswordPage {...context} />);
    await screen.findByText(UNUSABLE);

    reload('/');
    renderPage(() => <ResetPasswordPage {...context} />);
    await screen.findByLabelText(/이메일/);
    expect(screen.queryByText(REOPEN)).toBeNull();
  });

  it('통지 거부: 토큰 없이 열리면 링크를 다시 눌러 달라고 하고 내 정보로 가는 길을 둔다', async () => {
    const context = contextOf(stubClient({}));
    clearLinkToken();
    renderPage(() => <UsageNoticeLinkPage {...context} />);
    expect(await screen.findByText(REOPEN)).toBeDefined();
    // 통지를 받을지 정하는 구역이 있는 탭으로 간다
    expect(screen.getByRole('link', { name: '내 정보로 가기' }).getAttribute('href')).toBe(
      '/member/me?tab=records',
    );
  });
});

describe('내 정보의 결과는 누른 구역에 보인다', () => {
  const consent = (item: string, agreed: boolean) => ({
    item,
    name: item,
    label: item,
    agreed,
    agreedAt: agreed ? '2026-11-28T00:00:00Z' : null,
    reconsentRequired: false,
    provision: null,
  });

  it('동의는 누른 항목 안에, 닉네임 저장은 기본 정보 구역 안에 보이고 결과는 하나만 남는다', async () => {
    const consents = [consent('소식지', false), consent('설문', true)];
    const stub = stubClient({
      'GET /api/member/me': () => ({ ...ME, consents }),
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      [`PUT /api/member/me/consents/${encodeURIComponent('소식지')}`]: () => ({
        ...ME,
        consents: [consent('소식지', true), consent('설문', true)],
      }),
      'PUT /api/member/me': () => ({ ...ME, nickname: '새이름', version: 2 }),
    });
    const context = contextOf(stub);
    renderPage(() => <MePage {...context} />);
    const status = () => document.querySelectorAll('[data-kasl-member-status]');

    const consentSection = await screen.findByRole('region', { name: '동의 관리' });
    expect(status()).toHaveLength(0);
    fireEvent.click(
      within(consentSection).getByRole('button', { name: /소식지.*동의|동의.*소식지/ }),
    );
    await waitFor(() => {
      expect(status()).toHaveLength(1);
    });
    expect(status()[0]?.closest('li')?.textContent).toContain('소식지');

    const profile = screen.getByRole('region', { name: '기본 정보' });
    fireEvent.change(within(profile).getByLabelText(/^닉네임/), { target: { value: '새이름' } });
    fireEvent.submit(
      within(profile)
        .getByLabelText(/^닉네임/)
        .closest('form')!,
    );
    await waitFor(() => {
      expect(profile.querySelector('[data-kasl-member-status]')).not.toBeNull();
    });
    expect(status()).toHaveLength(1);
  });
});

describe('내 정보의 탭', () => {
  const selected = () => screen.getByRole('tab', { selected: true }).textContent;
  const openTab = (name: string) => {
    fireEvent.click(screen.getByRole('tab', { name }));
  };

  function openMe(entry: string, answers: Record<string, () => unknown> = {}) {
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      ...answers,
    });
    const context = contextOf(stub);
    return renderPage(() => <MePage {...context} />, entry);
  }

  it('주소의 탭을 열고, 모르는 이름이면 첫 탭을 연다', async () => {
    openMe('/?tab=security');
    await screen.findByRole('region', { name: '비밀번호 변경' });
    expect(selected()).toBe('로그인과 보안');
    expect(screen.queryByRole('region', { name: '기본 정보' })).toBeNull();
    cleanup();

    openMe('/?tab=no-such-tab');
    await screen.findByRole('region', { name: '기본 정보' });
    expect(selected()).toBe('기본 정보와 동의');
  });

  it('탭을 옮기면 주소에 남고, 다른 탭에 다녀와도 입력하던 내용은 그대로다', async () => {
    const router = openMe('/');
    fireEvent.change(await screen.findByLabelText(/^닉네임/), { target: { value: '쓰던 이름' } });
    openTab('회원 탈퇴');
    await screen.findByRole('region', { name: '회원 탈퇴' });
    expect(router.state.location.search).toBe('?tab=withdraw');
    fireEvent.click(screen.getByRole('radio', { name: '모두 삭제합니다' }));

    openTab('기본 정보와 동의');
    expect(screen.getByLabelText<HTMLInputElement>(/^닉네임/).value).toBe('쓰던 이름');
    openTab('회원 탈퇴');
    expect(screen.getByRole<HTMLInputElement>('radio', { name: '모두 삭제합니다' }).checked).toBe(
      true,
    );
  });

  it('탭은 이동 기록을 쌓지 않는다: 뒤로 가면 앞의 화면이고, 다른 화면에서 뒤로 오면 보던 탭이 열린다', async () => {
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    const context = contextOf(stub);
    const meta = { render: 'prerender', title: 't', description: 'd' } as const;
    const router = renderRoutes(
      [
        { path: '/news', page: () => <p>소식 화면</p>, ...meta },
        { path: '/member/me', page: () => <MePage {...context} />, ...meta },
      ],
      '/news',
    );
    await screen.findByText('소식 화면');
    await act(() => router.navigate('/member/me'));
    await screen.findByRole('region', { name: '기본 정보' });
    openTab('로그인과 보안');
    openTab('회원 탈퇴');
    await screen.findByRole('region', { name: '회원 탈퇴' });

    await act(() => router.navigate('/news'));
    await screen.findByText('소식 화면');
    await act(() => router.navigate(-1));
    await screen.findByRole('region', { name: '회원 탈퇴' });
    expect(selected()).toBe('회원 탈퇴');

    await act(() => router.navigate(-1));
    expect(await screen.findByText('소식 화면')).toBeDefined();
  });

  it('답이 오기 전에 다른 탭으로 옮기면 결과를 탭 위에 보인다', async () => {
    let answer: (value: unknown) => void = () => undefined;
    openMe('/', {
      'PUT /api/member/me': () =>
        new Promise((resolve) => {
          answer = resolve;
        }),
    });
    const input = await screen.findByLabelText(/^닉네임/);
    fireEvent.change(input, { target: { value: '새이름' } });
    fireEvent.submit(input.closest('form')!);
    openTab('회원 탈퇴');
    await screen.findByRole('region', { name: '회원 탈퇴' });
    await act(async () => {
      answer({ ...ME, nickname: '새이름', version: 2 });
      await Promise.resolve();
    });

    const status = await waitFor(() => {
      const found = document.querySelectorAll('[data-kasl-member-status]');
      expect(found).toHaveLength(1);
      return found[0];
    });
    expect(status?.textContent).toContain('저장했습니다.');
    expect(status?.closest('[role="tabpanel"]')).toBeNull();
    expect(selected()).toBe('회원 탈퇴');
  });
});

describe('이미 로그인한 채 연 로그인·가입 화면', () => {
  afterEach(() => {
    setMemberHint(false);
  });

  const page = (
    Page: typeof LoginPage,
    stub: ReturnType<typeof stubClient>,
    path: string,
    state: unknown = null,
  ) => {
    const context = contextOf(stub);
    renderRoutes(
      [
        {
          path: '/member/login',
          page: () => <Page {...context} />,
          render: 'prerender',
          title: 't',
          description: 'd',
        },
      ],
      path,
      state,
    );
  };

  it.each([
    ['로그인', LoginPage],
    ['가입', SignupPage],
  ])('%s 화면은 양식 대신 알리고, [로그아웃]하면 양식으로 돌아온다', async (_name, Page) => {
    setMemberHint(true);
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/auth/logout': () => undefined,
    });
    page(Page, stub, '/member/login');

    expect(await screen.findByText('이미 로그인했습니다.')).toBeDefined();
    expect(document.querySelector('form')).toBeNull();
    expect(screen.getByRole('link', { name: '내 정보' }).getAttribute('href')).toBe('/member/me');

    fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));
    const done = await screen.findByText('로그아웃했습니다.');
    expect(document.activeElement).toBe(done);
    expect(document.querySelector('form')).not.toBeNull();
  });

  it('공개 화면의 링크를 눌러 온 로그인은 돌아간다는 것만 알리고, 막혀서 온 로그인은 까닭을 알린다', async () => {
    const NEXT = '/member/login?next=%2Fexample-posts%2F1%23comment-3';
    const stub = stubClient({
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    page(LoginPage, stub, NEXT, { kaslLoginChosen: true });
    expect(await screen.findByText('로그인하면 보던 화면으로 돌아갑니다.')).toBeDefined();
    cleanup();

    page(LoginPage, stub, NEXT);
    expect(
      await screen.findByText('로그인이 필요한 화면입니다. 로그인하면 보던 화면으로 돌아갑니다.'),
    ).toBeDefined();
  });

  it('회원 전용 화면에서 온 로그인(?next=)은 양식을 그대로 보인다', async () => {
    setMemberHint(true);
    const stub = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    page(LoginPage, stub, '/member/login?next=%2Fmember-posts');
    await waitFor(() => {
      expect(stub.calls.map((call) => call.key)).toContain('GET /api/member/me');
    });
    expect(await screen.findByLabelText(/^이메일/)).toBeDefined();
    expect(screen.queryByText('이미 로그인했습니다.')).toBeNull();
  });
});

describe('가입 도중에 떠나기', () => {
  /** 새로 고침이나 창 닫기를 흉내 낸다. 참이면 브라우저가 확인 창을 띄운다 */
  const asksBeforeUnload = () => {
    const event = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(event);
    return event.defaultPrevented;
  };
  const signupStub = () =>
    stubClient({
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/auth/signup/code': () => undefined,
    });

  it('나이 단계에서는 묻지 않고, 코드를 받은 뒤에는 새로 고침과 화면 이동을 모두 묻는다', async () => {
    const context = contextOf(signupStub());
    renderRoutes(
      [
        {
          path: '/member/signup',
          page: () => (
            <>
              <SignupPage {...context} />
              <Link to="/member/login">머리글의 로그인</Link>
            </>
          ),
          render: 'prerender',
          title: 't',
          description: 'd',
        },
        {
          path: '/member/login',
          page: () => <h1>로그인 화면</h1>,
          render: 'prerender',
          title: 't',
          description: 'd',
        },
      ],
      '/member/signup',
    );
    fireEvent.click(await screen.findByLabelText('만 14세 이상입니다'));
    // 이미 회원인 사람의 입구는 첫 단계의 맨 위에만 있다
    expect(screen.getByText('이미 회원이신가요?').parentElement?.textContent).toBe(
      '이미 회원이신가요?로그인',
    );
    expect(asksBeforeUnload()).toBe(false);
    expect(screen.queryByText(/^가입을 마칠 때까지 이 화면을 닫거나/)).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '다음' }));
    fireEvent.change(await screen.findByLabelText(/이메일/), {
      target: { value: 'new@example.com' },
    });
    expect(asksBeforeUnload()).toBe(false);
    expect(screen.getByText(/^가입을 마칠 때까지 이 화면을 닫거나/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    await screen.findByLabelText(/인증 코드/);
    // 확인을 붙이고 떼는 일은 화면을 그린 바로 뒤(effect)에 일어난다
    await waitFor(() => {
      expect(asksBeforeUnload()).toBe(true);
    });

    expect(screen.queryByText('이미 회원이신가요?')).toBeNull();
    // 취소하면 그대로 있고, 확인하면 옮겨 간다
    fireEvent.click(screen.getByRole('link', { name: '머리글의 로그인' }));
    const leaving = within(await screen.findByRole('alertdialog'));
    expect(leaving.getByText(/이메일 인증부터 다시 해야 합니다/)).toBeDefined();
    fireEvent.click(leaving.getByRole('button', { name: '계속 작성' }));
    expect(screen.getByLabelText(/인증 코드/)).toBeDefined();
    fireEvent.click(screen.getByRole('link', { name: '머리글의 로그인' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: '나가기' }),
    );
    expect(await screen.findByRole('heading', { name: '로그인 화면' })).toBeDefined();
    await waitFor(() => {
      expect(asksBeforeUnload()).toBe(false);
    });
  });

  it('초대 가입은 값을 하나라도 적은 뒤에만 묻는다', async () => {
    const context = contextOf(
      stubClient({
        'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
        'POST /api/member/auth/invite/check': () => ({
          email: 'invited@example.com',
          expiresAt: '2026-12-03T00:30:00Z',
        }),
      }),
    );
    window.history.replaceState(null, '', '/#invite-token');
    renderPage(() => <InvitePage {...context} />);
    const nickname = await screen.findByLabelText(/^닉네임/);
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(nickname, { target: { value: '초대회원' } });
    expect(asksBeforeUnload()).toBe(true);
    clearLinkToken();
  });
});

describe('내 정보의 사이트 구역 (`memberSections`)', () => {
  const section = (over: Partial<MemberSection> = {}): MemberSection => ({
    id: 'question-notice',
    tab: 'records',
    title: '답변 알림',
    component: () => <p>안쪽</p>,
    ...over,
  });
  function renderSections(memberSections: MemberSection[], entry = '/?tab=records') {
    const { client } = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    const site: SiteContextValue = {
      config,
      name: '데모',
      menu: [],
      footer: { lines: [], links: [] },
      moduleParts: [],
      memberSections,
    };
    renderPage(
      () => (
        <SiteProvider value={site}>
          <MePage {...context} />
        </SiteProvider>
      ),
      entry,
    );
  }

  it('선언한 탭에만 그리고, 제목은 다른 구역과 같은 수준이며 구역의 이름이 된다', async () => {
    renderSections([section(), section({ id: 'club', tab: 'profile', title: '동호회' })]);
    const region = await screen.findByRole('region', { name: '답변 알림' });
    expect(within(region).getByRole('heading', { level: 2, name: '답변 알림' })).toBeTruthy();
    expect(within(region).getByText('안쪽')).toBeTruthy();
    // 열지 않은 탭의 구역은 아직 없다
    expect(screen.queryByText('동호회')).toBeNull();
    fireEvent.click(screen.getByRole('tab', { name: '기본 정보와 동의' }));
    expect(await screen.findByRole('region', { name: '동호회' })).toBeTruthy();
  });

  it('닉네임과 사이트 구역을 함께 고치고 떠나면 한 번만 묻고, 한쪽만 되돌리면 여전히 묻는다', async () => {
    const { client } = stubClient({
      'GET /api/member/me': () => ME,
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    const site: SiteContextValue = {
      config,
      name: '데모',
      menu: [],
      footer: { lines: [], links: [] },
      moduleParts: [],
      memberSections: [
        section({
          tab: 'profile',
          title: '동호회',
          component: function Club() {
            const [term, setTerm] = useState('');
            useReportUnsaved(term !== '');
            return (
              <label>
                기수
                <input
                  value={term}
                  onChange={(event) => {
                    setTerm(event.target.value);
                  }}
                />
              </label>
            );
          },
        }),
      ],
    };
    const router = renderRoutes(
      [
        { path: '/', page: () => <h1>홈</h1>, render: 'prerender', title: 't', description: 'd' },
        {
          path: '/member/me',
          page: () => (
            <SiteProvider value={site}>
              <MePage {...context} />
            </SiteProvider>
          ),
          render: 'prerender',
          title: 't',
          description: 'd',
        },
      ],
      '/',
    );
    await act(() => router.navigate('/member/me'));
    const term = await screen.findByLabelText<HTMLInputElement>('기수');
    const nickname = screen.getByLabelText<HTMLInputElement>(/^닉네임/);
    fireEvent.change(nickname, { target: { value: '새이름' } });
    fireEvent.change(term, { target: { value: '7' } });

    await act(() => router.navigate(-1));
    const dialog = await screen.findByRole('alertdialog');
    expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
    fireEvent.click(within(dialog).getByRole('button', { name: '계속 작성' }));
    expect(term.value).toBe('7');

    // 닉네임만 되돌려도 구역의 입력이 남아 있다
    fireEvent.change(nickname, { target: { value: ME.nickname } });
    await act(() => router.navigate(-1));
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: '나가기' }),
    );
    expect(await screen.findByRole('heading', { name: '홈' })).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('저장한 결과는 그 구역 안에 글로 남는다', async () => {
    renderSections([
      section({
        component: ({ notify }) => (
          <button
            type="button"
            onClick={() => {
              notify('알림을 저장했습니다.');
            }}
          >
            저장
          </button>
        ),
      }),
    ]);
    const region = await screen.findByRole('region', { name: '답변 알림' });
    const button = within(region).getByRole('button', { name: '저장' });
    button.focus();
    fireEvent.click(button);
    expect(within(region).getByText('알림을 저장했습니다.')).toBeTruthy();
    // 누른 버튼이 남아 있으면 초점도 그대로다
    expect(document.activeElement).toBe(button);
  });

  it('누른 버튼이 결과와 함께 사라지면 초점은 구역의 제목으로 간다', async () => {
    renderSections([
      section({
        component: function Once({ notify }) {
          const [done, setDone] = useState(false);
          return done ? (
            <p>신청했습니다</p>
          ) : (
            <button
              type="button"
              onClick={() => {
                setDone(true);
                notify('신청했습니다.');
              }}
            >
              신청
            </button>
          );
        },
      }),
    ]);
    const button = await screen.findByRole('button', { name: '신청' });
    button.focus();
    fireEvent.click(button);
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: '답변 알림' }));
  });

  it('구역 하나가 오류를 내거나 코드를 받지 못해도 내 정보의 나머지는 그대로다', async () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    renderSections([
      section({
        component: () => {
          throw new Error('사이트 구역의 오류');
        },
      }),
      section({
        id: 'late',
        title: '늦은 구역',
        component: lazyPage(() => Promise.reject(new Error('받지 못함'))),
      }),
      section({ id: 'fine', title: '멀쩡한 구역' }),
    ]);
    const broken = await screen.findByRole('region', { name: '답변 알림' });
    expect(within(broken).getByRole('alert').textContent).toContain('표시하지 못했습니다');
    const late = screen.getByRole('region', { name: '늦은 구역' });
    expect((await within(late).findByRole('alert')).textContent).toContain('표시하지 못했습니다');
    expect(screen.getByRole('region', { name: '멀쩡한 구역' })).toBeTruthy();
    expect(screen.getByRole('tab', { name: '회원 탈퇴' })).toBeTruthy();
    error.mockRestore();
  });

  it('구역의 코드를 다 받은 뒤에 내용을 보인다', async () => {
    let arrive: () => void = () => undefined;
    const code = new Promise<void>((resolve) => {
      arrive = resolve;
    });
    renderSections([
      section({
        component: lazyPage(async () => {
          await code;
          return () => <p>늦게 온 안쪽</p>;
        }),
      }),
    ]);
    await screen.findByText('답변 알림');
    expect(screen.queryByRole('region', { name: '답변 알림' })).toBeNull();
    arrive();
    const region = await screen.findByRole('region', { name: '답변 알림' });
    expect(within(region).getByText('늦게 온 안쪽')).toBeTruthy();
  });
});
