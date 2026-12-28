import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type ComponentType,
  type ReactNode,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  useSyncExternalStore,
} from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import type { ApiClient } from '../api/client.ts';
import { ProblemCode, hasProblemCode, isApiError } from '../api/errors.ts';
import { apiKey, isLoadFailed } from '../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { type FormErrors, type FormFieldBinding, useForm } from '../headless/form.ts';
import {
  captureLinkToken,
  forgetLinkOpened,
  leaveReopenNotice,
  subscribeLinkToken,
  wasLinkOpened,
} from '../site/link-token.ts';
import { CodeStep } from '../site/code-step.tsx';
import { useHydrated, useSubmitWhenReady } from '../headless/hydrated.ts';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { useSignupEntry } from '../site/served-name.ts';
import { type LocalizedText, localize } from '../i18n/dictionary.ts';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useMemberT } from './messages/index.ts';
import { PageHeading, useLocalePath } from '../routing/RouterShell.tsx';
import { type SignupClock, SignupDeadline, signupClockOf } from './signup-deadline.tsx';
import { GuardianNotice } from './GuardianNotice.tsx';
import { GuardianConsentStep } from './guardian-step.tsx';
import { LoginExtras } from './extras.tsx';
import {
  InactiveReason,
  SuspendedOpenButton,
  SuspendedSelfService,
} from './SuspendedSelfService.tsx';
import { TermsAgreementField } from './terms-parts.tsx';
import { setMemberHint, useMember } from './MemberSession.tsx';
import { TwoStepLogin, type TwoStepWaiting } from './two-step-login.tsx';
import { ProvisionNoticeList } from './provision-parts.tsx';
import {
  MEMBER_LOGIN_PATH,
  MEMBER_ME_PATH,
  MEMBER_ME_URL,
  MEMBER_RESET_PASSWORD_PATH,
  MEMBER_SIGNUP_OPTIONS_URL,
  MEMBER_SIGNUP_PATH,
  MEMBER_SOCIAL_PROVIDERS_URL,
  type MemberApi,
  type SuspendedLogin,
  createMemberApi,
  guardianRequiredOf,
  inactiveStatusOf,
  suspendedLoginOf,
  twoStepMethodsOf,
} from './api.ts';
import {
  CheckRow,
  ChoiceRow,
  FailureAlert,
  type MemberClassNames,
  PasswordRow,
  TextRow,
  confirmPasswordError,
  describeFailure,
  emailProblem,
  fieldErrors,
  newPasswordError,
} from './parts.tsx';
import type {
  MemberExtensionOption,
  MemberExtensionValue,
  MemberIdentityStart,
  MemberInviteView,
  MemberResetCheck,
  MemberJoinFields,
  MemberMe,
  MemberSignupOptions,
  MemberStatus,
} from './types.ts';

export interface MemberOptions {
  /** 불러오는 동안 제목(`<h1>`) 아래에 그릴 사이트의 화면. 제목을 넣지 않는다 */
  loading: ComponentType;
  /** 불러오지 못했을 때 화면 전체를 대신할 사이트의 화면. 제목(`<h1>`)을 스스로 갖춘다 */
  failed: ComponentType<{ onRetry: () => void }>;
  classNames?: MemberClassNames;
  /** 처리방침 화면의 주소(언어 접두어 제외). 기본 `/privacy` */
  privacyPath?: string;
  /** 로그인한 뒤 갈 주소. 기본은 내 정보 */
  afterLogin?: string;
  /** 로그아웃·탈퇴한 뒤 갈 주소. 기본 `/` */
  afterLogout?: string;
  /** 소셜 제공자의 화면 이름(제공자 빈의 이름 → "카카오" 등). 없으면 이름 그대로 보인다 */
  socialLabels?: Readonly<Record<string, string>>;
  /** 본인인증 업체의 화면 이름(업체 연동 빈의 `provider()` → "○○인증" 등). 언어별 문구를 줄 수 있다. 없으면 이름 그대로 보인다 */
  identityLabels?: Readonly<Record<string, LocalizedText>>;
  /**
   * 본인인증 업체의 인증 창을 열고 업체가 돌려준 값을 그대로 돌려주는 함수(사이트의 업체 연동).
   * 서버가 시작한 요청(`requestId`, 인증 창을 띄울 `parameters`)을 받는다: 결과는 그 요청에 묶여 10분 안에 한 번만 받는다.
   * 방문자가 인증 창을 닫거나 취소하면 `null`을 돌려준다: 화면은 오류가 아니라 취소했다고 알리고 서버로 보내지 않는다. 창을 띄우지
   * 못한 것 같은 실패만 예외로 끝낸다.
   * 없으면 내 정보에 본인인증 상태만 보이고 버튼은 그리지 않는다.
   */
  verifyIdentity?: (start: MemberIdentityStart) => Promise<Record<string, string> | null>;
  /**
   * 만 14세 미만 가입에서 아동의 정보를 받기 전에 아동에게 알릴 사이트의 이름과 연락처(`GuardianNotice`, 법 제22조의2 ③).
   * 서버가 법정대리인 동의를 받을 수 있어도(`guardianConsentAvailable`) 이 값이나 `verifyIdentity`가 없으면 만 14세 미만 가입을 받지 않는다고 안내한다
   */
  guardianNotice?: { siteName: LocalizedText; contact: string; childPrivacyPath?: string };
  client?: ApiClient;
}

export interface PageContext {
  api: MemberApi;
  options: MemberOptions;
  classNames: MemberClassNames;
}

export function pageContext(options: MemberOptions): PageContext {
  return {
    api: createMemberApi(options.client),
    options,
    classNames: options.classNames ?? {},
  };
}

/** 본인인증 업체의 화면 이름(`identityLabels`). 없으면 업체 이름 그대로. */
export function identityLabel(options: MemberOptions, provider: string, locale: string): string {
  const label = options.identityLabels?.[provider];
  return label === undefined ? provider : localize(label, locale);
}

type Translate = ReturnType<typeof useMemberT>;

/**
 * 주소의 `#` 뒤 토큰. 읽자마자 주소에서 지운다(주소 표시줄, 방문 기록, 복사한 주소에 남지 않게).
 * 토큰은 요청 본문으로만 보낸다. 아직 읽지 않았으면(첫 HTML) undefined, 토큰이 없으면 null.
 * 읽은 토큰은 이 화면에 있는 동안만 메모리에 있고 다른 화면으로 가면 버려진다(쓴 뒤에도 서버가 다시 받지 않는다).
 */
export function useLinkToken(): string | null | undefined {
  // 첫 HTML(프리렌더)과 이어 붙일 때는 undefined, 그 뒤에는 브라우저에서 읽은 값이다.
  // 같은 화면이 열린 탭에서 메일의 링크(주소의 `#` 뒤만 다르다)를 열어도 토큰을 읽는다(`hashchange`)
  return useSyncExternalStore(subscribeLinkToken, captureLinkToken, () => undefined);
}

interface FrameProps {
  name: string;
  title: string;
  lead?: ReactNode;
  classNames: MemberClassNames;
  children: ReactNode;
  /** 본문이 다 그려졌는지(`PageHeading`의 `ready`). 기본 참 */
  ready?: boolean;
}

export function Frame({ name, title, lead, classNames, children, ready = true }: FrameProps) {
  return (
    <section className={classNames.root} data-kasl-member={name}>
      <PageHeading
        ready={ready}
        {...(classNames.title === undefined ? {} : { className: classNames.title })}
      >
        {title}
      </PageHeading>
      {lead !== undefined && <p className={classNames.lead}>{lead}</p>}
      {children}
    </section>
  );
}

/**
 * 폼을 대신해 나타나는 결과 안내. 폼이 사라지면 초점이 갈 곳이 없어지므로 이 글로 초점을 옮긴다
 * (화면 낭독기가 결과를 읽고, 키보드 사용자가 문서 맨 위로 떨어지지 않는다, KWCAG 6.1.2·8.2.1).
 */
export function Result({
  classNames,
  children,
  actions,
}: {
  classNames: MemberClassNames;
  children: ReactNode;
  actions?: ReactNode;
}) {
  const ref = useRef<HTMLParagraphElement>(null);
  useLayoutEffect(() => {
    if (ref.current !== null) focusByCode(ref.current);
  }, []);
  return (
    <>
      <p ref={ref} tabIndex={-1} className={classNames.notice} data-kasl-member-result="">
        <ToneIcon tone="info" />
        {children}
      </p>
      {actions !== undefined && <p className={classNames.actions}>{actions}</p>}
    </>
  );
}

export function SubmitButton({
  submitting,
  classNames,
  children,
}: {
  submitting: boolean;
  classNames: MemberClassNames;
  children: ReactNode;
}) {
  const whenReady = useSubmitWhenReady();
  // 보내는 동안 다시 누르지 못하게 하되 초점을 잃지 않게 `disabled` 대신 `aria-disabled`를 쓴다.
  // 미리 만든 HTML에서는 스크립트가 준비될 때까지 `disabled`다: 폼의 기본 버튼이 `disabled`면 브라우저가 Enter로도 폼을 보내지 않는다
  return (
    <button
      type="submit"
      {...whenReady}
      className={classNames.button}
      aria-disabled={submitting ? true : undefined}
      onClick={(event) => {
        if (submitting) event.preventDefault();
      }}
    >
      {children}
    </button>
  );
}

/* ---------- 로그인 ---------- */

/**
 * 주소에 돌아갈 곳(`?next=`)을 붙인다. `next`는 `safeNext`로 거른 값이어야 한다. `null`이면 주소 그대로.
 * 로그인 → 가입 → 가입 완료 → 로그인으로 이어지는 동안 원래 가려던 화면을 잊지 않게 한다
 */
export function withNext(path: string, next: string | null): string {
  return next === null ? path : `${path}?next=${encodeURIComponent(next)}`;
}

/** 주소를 풀어 볼 때 쓰는 출처. 브라우저 밖(첫 HTML을 만들 때)에서는 어느 사이트도 아닌 이름을 쓴다 */
const NEXT_BASE = 'https://kasl.invalid';

/**
 * 로그인한 뒤 돌아갈 주소(`/member/login?next=…`). 회원 전용 화면이 401을 받으면 이 주소로 보낸다.
 * 이 사이트 안의 경로만 받는다: 다른 사이트로 보내는 주소(`//host`, `https:`, 역슬래시)는 버린다.
 * 제어 문자와 공백이 든 값도 버린다: 브라우저는 주소를 풀 때 탭·개행을 지우므로 `/\t/evil`이 `//evil`이 된다.
 * 마지막으로 주소를 실제로 풀어 출처가 그대로인지 본다. 버린 값이면 `null`이고 부른 쪽은 기본 주소로 간다.
 */
export function safeNext(next: string | null): string | null {
  if (next === null || !/^\/(?![/\\])[^\\]*$/.test(next)) return null;
  for (const char of next) {
    const code = char.charCodeAt(0);
    if (code <= 0x20 || code === 0x7f) return null;
  }
  const origin =
    typeof location !== 'undefined' && location.origin.startsWith('http')
      ? location.origin
      : NEXT_BASE;
  try {
    if (new URL(next, origin).origin !== origin) return null;
  } catch {
    return null;
  }
  return next;
}

/** 공개 화면의 로그인 링크(댓글의 로그인 안내)를 눌러 온 이동인지 */
const loginChosen = (state: unknown): boolean =>
  typeof state === 'object' && state !== null && 'kaslLoginChosen' in state;

const subscribeNothing = () => () => undefined;

/** 로그인 유지 기간의 상한(일, 서버의 `MemberProperties.KEEP_LOGIN_VALIDITY_LIMIT`와 같다) */
const KEEP_LOGIN_MAX_DAYS = 30;
/** 내 정보 캐시 항목. 받은 시각은 이벤트 처리 중에 읽는다(렌더 밖의 함수로 두어 React 컴파일러의 순수성 검사와 맞춘다) */
export function meCacheEntry(me: MemberMe | null): {
  me: MemberMe | null;
  receivedAt: number;
} {
  return { me, receivedAt: Date.now() };
}

/** 로그인 잠금 시간의 KASL 보안 기준(최소 30분). 설정을 받기 전에만 쓴다 */
const LOGIN_LOCK_MIN_MINUTES = 30;

/** 이 화면을 열 때 이미 로그인해 있는지. 아직 모르는 동안(첫 HTML 포함)은 아니라고 본다: 양식을 먼저 보인다 */
function useLoggedInMember(api: MemberApi) {
  const member = useMember(api);
  const [justLoggedOut, setJustLoggedOut] = useState(false);
  return {
    loggedIn: member.data !== undefined && member.data.me !== null,
    justLoggedOut,
    loggedOut: () => {
      setJustLoggedOut(true);
    },
  };
}

/** 로그인한 채 로그인·가입 화면을 열었을 때 양식 대신 보이는 안내: 내 정보로 가는 길과 [로그아웃] */
function AlreadyLoggedIn({
  context,
  onLoggedOut,
}: {
  context: PageContext;
  onLoggedOut: () => void;
}) {
  const { api, classNames } = context;
  const t = useMemberT();
  const to = useLocalePath();
  const queryClient = useQueryClient();
  const [error, setError] = useState<unknown>(null);
  return (
    <>
      <p className={classNames.notice} data-kasl-member-already="">
        <ToneIcon tone="info" />
        {t('kasl.member.login.already')}
      </p>
      <FailureAlert error={error} classNames={classNames} />
      <p className={classNames.actions}>
        <Link to={to(MEMBER_ME_PATH)} className={classNames.link}>
          {t('kasl.member.me.title')}
        </Link>
        <button
          type="button"
          className={classNames.secondaryButton}
          onClick={() => {
            setError(null);
            api.logout().then(() => {
              onLoggedOut();
              setMemberHint(false);
              queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(null));
            }, setError);
          }}
        >
          {t('kasl.member.me.logout.action')}
        </button>
      </p>
    </>
  );
}

export function LoginPage(context: PageContext) {
  const { api, options, classNames } = context;
  const signupEntry = useSignupEntry();
  const t = useMemberT();
  const to = useLocalePath();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [params] = useSearchParams();
  const [inactive, setInactive] = useState<Exclude<MemberStatus, 'ACTIVE'> | null>(null);
  // 정지된 회원: 탈퇴·자기 글 삭제를 할 수 있는지와 그 화면을 열었는지
  const [suspended, setSuspended] = useState<SuspendedLogin | null>(null);
  const [selfService, setSelfService] = useState(false);
  const focusAfterRender = useFocusAfterRender();
  // "만 14세 미만 확인됨" 계정의 보호자 동의 기한(서버가 로그인 실패에 싣는다)과 동의를 마쳤는지
  const [guardianDeadline, setGuardianDeadline] = useState<string | null>(null);
  const [restored, setRestored] = useState(false);
  // 2단계 로그인을 사용하는 회원의 두 번째 확인. 다시 로그인해야 하면 그 까닭을 양식에 보인다
  const [twoStep, setTwoStep] = useState<TwoStepWaiting | null>(null);
  const [twoStepEnded, setTwoStepEnded] = useState<string | null>(null);
  // 새로 고친 화면: 이 브라우저가 두 번째 확인을 기다리는 중이면 이어 간다. 그사이 로그인을 시도했으면 그 결과를 따른다
  const attempted = useRef(false);
  useEffect(() => {
    let left = false;
    api.twoStepStatus().then(
      (status) => {
        if (!left && !attempted.current && status !== undefined) setTwoStep(status);
      },
      () => {
        // 알지 못하면 양식 그대로 둔다: 다시 로그인하면 된다
      },
    );
    return () => {
      left = true;
    };
  }, [api]);
  const locale = useLocale();
  const signupOptions = useSignupOptions(api).data;
  // 로그인 유지의 기간은 사이트 설정(1~30일)이다. 받기 전(첫 HTML 포함)에는 상한인 30일로 안내한다
  const keepLoginDays = signupOptions?.keepLoginDays ?? KEEP_LOGIN_MAX_DAYS;
  // 로그인 유지를 끈 사이트는 선택을 그리지 않는다. 받기 전에는 기본값(켬)대로 그린다: 첫 HTML과 어긋나지 않는다
  const keepLoginEnabled = signupOptions?.keepLoginEnabled ?? true;
  // 실패 안내의 잠금 시간은 사이트 설정(kasl.member.login-lock-duration)이다. 고정 글자로 두면 설정과 어긋난다
  const loginLockMinutes = signupOptions?.loginLockMinutes ?? LOGIN_LOCK_MIN_MINUTES;
  const next = safeNext(params.get('next'));
  const chosen = loginChosen(useLocation().state);
  // 첫 HTML(프리렌더)은 주소의 쿼리를 모른다. 이어 붙인 뒤에만 `next`의 안내를 그려야 첫 HTML과 어긋나지 않는다
  const hydrated = useSyncExternalStore(
    subscribeNothing,
    () => true,
    () => false,
  );
  const session = useLoggedInMember(api);
  // 방금 이 화면에서 로그인했다: 옮겨 가는 동안 "이미 로그인했습니다"가 잠깐 보이지 않게 양식을 그대로 둔다
  const [entering, setEntering] = useState(false);
  /** 로그인에 성공했다: 내 정보를 캐시에 넣고 보던 화면(없으면 내 정보)으로 간다 */
  const loggedIn = async (me: MemberMe) => {
    attempted.current = true;
    setEntering(true);
    setMemberHint(true);
    queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(me));
    // 바뀐 약관에 동의하기 전에는 보던 회원 화면을 쓸 수 없다: 동의할 수 있는 내 정보로 간다
    await navigate(
      me.terms.agreementRequired
        ? to(MEMBER_ME_PATH)
        : (next ?? to(options.afterLogin ?? MEMBER_ME_PATH)),
    );
  };
  /** 로그인할 수 없는 계정의 까닭과 할 수 있는 일을 양식에 보인다 */
  const showInactive = (status: Exclude<MemberStatus, 'ACTIVE'>, error: unknown) => {
    setGuardianDeadline(guardianRequiredOf(error)?.deadline ?? null);
    setSuspended(suspendedLoginOf(error));
    setInactive(status);
  };
  const form = useForm({
    initialValues: { email: '', password: '', keepLogin: false },
    validate: (values) => {
      const errors: Record<string, string> = {};
      const email = emailProblem(values.email, t);
      if (email !== undefined) errors['email'] = email;
      if (values.password === '') errors['password'] = t('kasl.member.error.password.required');
      return errors;
    },
    onSubmit: async (values) => {
      attempted.current = true;
      setInactive(null);
      setRestored(false);
      setTwoStepEnded(null);
      try {
        await loggedIn(
          await api.login(
            values.email.trim(),
            values.password,
            keepLoginEnabled && values.keepLogin,
          ),
        );
      } catch (error) {
        const methods = twoStepMethodsOf(error);
        if (methods !== null) {
          setTwoStep({ firstStep: 'password', methods, emailCode: null });
          return undefined;
        }
        const status = inactiveStatusOf(error);
        if (status === null) throw error;
        showInactive(status, error);
      }
      return undefined;
    },
  });
  // 실패는 사유(없는 계정, 틀린 비밀번호, 잠김)를 가르지 않고 같은 문구로 알린다 (계정 존재 숨김)
  const failed = isApiError(form.submitError, 'unauthorized');
  /** 양식 대신 그린 화면을 닫고 양식으로 돌아온다 */
  const backToForm = () => {
    // 앞서 넣은 비밀번호를 남기지 않는다: 여럿이 쓰는 기기일 수 있다
    form.setValue('password', '');
    focusAfterRender(() => document.querySelector<HTMLElement>('[data-kasl-heading]'));
  };
  if (selfService) {
    return (
      <SuspendedSelfService
        context={context}
        onLogin={() => {
          setSelfService(false);
          setInactive(null);
          setSuspended(null);
          backToForm();
        }}
      />
    );
  }
  if (twoStep !== null) {
    return (
      <TwoStepLogin
        context={context}
        waiting={twoStep}
        onLoggedIn={loggedIn}
        onInactive={(status, error) => {
          setTwoStep(null);
          showInactive(status, error);
          backToForm();
        }}
        onEnded={(reason) => {
          setTwoStep(null);
          setTwoStepEnded(reason);
          backToForm();
        }}
      />
    );
  }
  // 회원 전용 화면에서 온 로그인(`?next=`)은 그대로 둔다: 그 화면이 401을 받았으므로 다시 로그인해야 한다
  if (session.loggedIn && !entering && next === null) {
    return (
      <Frame name="login" title={t('kasl.member.login.title')} classNames={classNames}>
        <AlreadyLoggedIn context={context} onLoggedOut={session.loggedOut} />
      </Frame>
    );
  }
  return (
    <Frame
      name="login"
      title={t('kasl.member.login.title')}
      // 회원만 보는 화면에서 넘어왔으면(`?next=`) 까닭을 알린다. 링크를 눌러 왔으면 돌아간다는 것만 알린다
      lead={
        hydrated && next !== null
          ? t(chosen ? 'kasl.member.login.nextChosen' : 'kasl.member.login.next')
          : undefined
      }
      classNames={classNames}
    >
      {session.justLoggedOut && (
        <Result classNames={classNames}>{t('kasl.member.me.logout.done')}</Result>
      )}
      {/* 처음 온 방문자가 가입 입구를 찾는 곳은 화면 맨 위다. 맨 아래에 두면 패스키 구역 뒤로 밀린다.
          방문자의 가입을 받지 않는 사이트에는 없다 */}
      {signupEntry && (
        <p className={classNames.actions} data-kasl-signup-entry="">
          <span>{t('kasl.member.login.newHere')}</span>
          {/* 회원만 보는 화면에서 왔으면 가입을 거쳐도 그 화면으로 돌아오게 `next`를 넘긴다 */}
          <Link
            to={withNext(to(MEMBER_SIGNUP_PATH), hydrated ? next : null)}
            className={classNames.link}
          >
            {t('kasl.member.signup.title')}
          </Link>
        </p>
      )}
      {/* 미리 만든 HTML에 들어가는 폼이다. 준비되기 전에는 [로그인]이 막지만, 그래도 브라우저가 직접 보내면 비밀번호가 주소에 실리지 않게 POST로 둔다 */}
      <form method="post" noValidate className={classNames.form} onSubmit={form.handleSubmit}>
        <TextRow
          label={t('kasl.member.field.email')}
          type="email"
          autoComplete="username"
          {...form.field('email')}
          classNames={classNames}
        />
        <PasswordRow
          label={t('kasl.member.field.password')}
          autoComplete="current-password"
          {...form.field('password')}
          classNames={classNames}
        />
        {/* 비밀번호를 잊은 사람이 찾는 곳은 비밀번호 칸 바로 아래다 */}
        <p className={classNames.actions}>
          <Link to={to(MEMBER_RESET_PASSWORD_PATH)} className={classNames.link}>
            {t('kasl.member.login.forgot')}
          </Link>
        </p>
        {/* 로그인 유지는 기본 꺼짐이다. 켜면 패스키·소셜 로그인에도 같이 쓴다. 사이트가 끄면 그리지 않는다 */}
        {keepLoginEnabled && (
          <CheckRow
            label={t('kasl.member.login.keepLogin')}
            help={t('kasl.member.login.keepLoginHelp', { count: keepLoginDays })}
            {...form.field('keepLogin')}
            classNames={classNames}
          />
        )}
        {failed ? (
          <p role="alert" className={classNames.alert}>
            <ToneIcon tone="danger" />
            {t('kasl.member.login.failed', { minutes: loginLockMinutes })}
          </p>
        ) : (
          <FailureAlert error={form.submitError} classNames={classNames} />
        )}
        {twoStepEnded !== null && (
          <p role="alert" className={classNames.alert} data-kasl-member-two-step-ended="">
            <ToneIcon tone="danger" />
            {twoStepEnded}
          </p>
        )}
        {inactive !== null && (
          <div role="alert" className={classNames.alert}>
            <ToneIcon tone="danger" />
            <div className={NOTICE_BODY_CLASS}>
              <InactiveReason status={inactive} suspended={suspended} />
              {inactive === 'GUARDIAN_REQUIRED' && (
                <p>
                  {/* 기한은 비밀번호 로그인의 응답에만 있다(패스키·소셜은 메일로 알린 기한을 가리킨다) */}
                  {guardianDeadline === null
                    ? t(
                        guardianReady(context, signupOptions)
                          ? 'kasl.member.login.guardianRequired.howMailed'
                          : 'kasl.member.login.guardianRequired.unavailableMailed',
                      )
                    : t(
                        guardianReady(context, signupOptions)
                          ? 'kasl.member.login.guardianRequired.how'
                          : 'kasl.member.login.guardianRequired.unavailable',
                        { until: formatDateTime(guardianDeadline, locale) },
                      )}
                </p>
              )}
            </div>
          </div>
        )}
        {inactive === 'SUSPENDED' && suspended?.selfService === true && (
          <SuspendedOpenButton
            classNames={classNames}
            onOpen={() => {
              setSelfService(true);
            }}
          />
        )}
        {restored && (
          <p role="status" className={classNames.notice} data-kasl-member-restored="">
            <ToneIcon tone="info" />
            {t('kasl.member.login.guardianRequired.done')}
          </p>
        )}
        <p className={classNames.actions}>
          <SubmitButton submitting={form.submitting} classNames={classNames}>
            {t('kasl.member.login.submit')}
          </SubmitButton>
        </p>
      </form>
      {/* "만 14세 미만 확인됨" 계정: 이 브라우저에서 로그인을 시도한 뒤에만 보호자 동의 화면을 쓸 수 있다 */}
      {inactive === 'GUARDIAN_REQUIRED' &&
        signupOptions !== undefined &&
        guardianReady(context, signupOptions) && (
          <section data-kasl-member-guardian-restore="">
            <StepHeading classNames={classNames}>
              {t('kasl.member.signup.step.guardian')}
            </StepHeading>
            <GuardianConsentStep
              context={context}
              providers={signupOptions.guardianProviders}
              statementVersion={signupOptions.guardianStatementVersion}
              subject={t('kasl.member.guardian.subject.restore')}
              account
              start={(provider, version) => api.startGuardian('RESTORE', provider, version)}
              finish={async (provider, response) => {
                await api.verifyGuardian('RESTORE', provider, response);
                setInactive(null);
                setRestored(true);
              }}
            />
          </section>
        )}
      <LoginExtras
        {...context}
        keepLogin={keepLoginEnabled && form.values.keepLogin}
        onLoggedIn={loggedIn}
        onInactive={(status, error) => {
          setGuardianDeadline(null);
          setSuspended(suspendedLoginOf(error));
          setInactive(status);
        }}
      />
    </Frame>
  );
}

/* ---------- 가입과 초대 가입이 함께 쓰는 폼 ---------- */

type JoinValues = Record<string, string | boolean>;

const consentName = (item: string) => `consent:${item}`;

/**
 * 회원이라는 사실만으로 민감정보가 드러나는 기관의 별도 동의 (서버 `MemberConsents.SENSITIVE_MEMBERSHIP`).
 * 그런 기관이면 가입 옵션에 이 항목이 오고, 가입할 때 꼭 받는다
 */
export const SENSITIVE_MEMBERSHIP = 'sensitive-membership';

/**
 * 만 14세 미만을 어떻게 다룰지. `accept`만 그 자리 보호자 동의를 받는다.
 * `block`: 사이트가 받지 않음, `unavailable`: 법정대리인 동의를 켰지만 본인인증 업체, 업체의 인증 창(`verifyIdentity`)이나
 * 아동 안내(`guardianNotice`)가 없음, `invite`: 초대 가입(보호자 동의를 받지 않는다)
 */
type GuardianMode = 'accept' | 'block' | 'unavailable' | 'invite';

/** 이 화면에서 보호자 동의를 받을 수 있는지: 서버가 받을 수 있고 업체의 인증 창을 열 함수가 있다 */
function guardianReady(context: PageContext, options: MemberSignupOptions | undefined): boolean {
  return (
    options !== undefined &&
    options.guardianConsentAvailable &&
    options.guardianProviders.length > 0 &&
    context.options.verifyIdentity !== undefined
  );
}

function guardianModeOf(
  context: PageContext,
  options: MemberSignupOptions,
  allowGuardian: boolean,
): GuardianMode {
  if (options.under14 === 'BLOCK') return 'block';
  if (!allowGuardian) return 'invite';
  return guardianReady(context, options) && context.options.guardianNotice !== undefined
    ? 'accept'
    : 'unavailable';
}

const UNDER14_ERROR = {
  block: 'kasl.member.error.under14',
  unavailable: 'kasl.member.error.under14Unavailable',
  invite: 'kasl.member.error.under14Invite',
} as const;
/** 이용약관 동의 체크박스의 이름. 서버의 칸 이름과 같아 서버의 칸 오류가 그대로 이 칸에 보인다 */
const TERMS_FIELD = 'termsVersion';
const extensionName = (key: string, field: string) => `ext:${key}:${field}`;

function joinInitialValues(options: MemberSignupOptions): JoinValues {
  const values: JoinValues = { nickname: '', password: '', passwordConfirm: '', ageOver14: '' };
  values[TERMS_FIELD] = false;
  for (const consent of options.consents) values[consentName(consent.item)] = false;
  for (const extension of options.extensions) {
    for (const field of extension.fields) values[extensionName(extension.key, field.name)] = '';
  }
  return values;
}

const text = (value: string | boolean | undefined) => (typeof value === 'string' ? value : '');

/** 부가 정보에서 적은 칸만 모은다. 하나도 적지 않았으면 null. 가입 때 꼭 보내는 부가 정보는 빈 것도 보낸다(칸이 모두 선택일 수 있다) */
function extensionValue(
  extension: MemberExtensionOption,
  values: JoinValues,
): MemberExtensionValue | null {
  const filled = extension.fields
    .map((field) => [field.name, text(values[extensionName(extension.key, field.name)]).trim()])
    .filter(([, value]) => value !== '');
  return filled.length === 0 && !extension.requiredAtSignup
    ? null
    : (Object.fromEntries(filled) as MemberExtensionValue);
}

function validateJoin(
  options: MemberSignupOptions,
  values: JoinValues,
  t: Translate,
  guardian: GuardianMode,
  fixedAge: boolean | undefined,
): FormErrors<JoinValues> {
  const errors: Record<string, string> = {};
  if (text(values['nickname']).trim() === '') {
    errors['nickname'] = t('kasl.member.error.nicknameRequired');
  }
  const password = newPasswordError(
    text(values['password']),
    { min: options.passwordMinLength, max: options.passwordMaxLength },
    t,
  );
  if (password !== undefined) errors['password'] = password;
  const confirm = confirmPasswordError(
    text(values['password']),
    text(values['passwordConfirm']),
    t,
  );
  if (confirm !== undefined) errors['passwordConfirm'] = confirm;
  if (
    options.consents.some((consent) => consent.item === SENSITIVE_MEMBERSHIP) &&
    values[consentName(SENSITIVE_MEMBERSHIP)] !== true
  ) {
    errors[consentName(SENSITIVE_MEMBERSHIP)] = t('kasl.member.error.sensitiveMembershipConsent');
  }
  if (values[TERMS_FIELD] !== true) {
    errors[TERMS_FIELD] = t('kasl.member.error.termsAgreement');
  }
  // 가입은 나이를 첫 단계에서 이미 물었다. 초대 가입만 이 폼에서 묻는다
  if (fixedAge === undefined) {
    if (values['ageOver14'] === '') errors['ageOver14'] = t('kasl.member.error.ageRequired');
    else if (values['ageOver14'] === 'no' && guardian !== 'accept') {
      // 받지 않는 만 14세 미만 가입은 보내지 않는다(서버도 403으로 거부한다)
      errors['ageOver14'] = t(UNDER14_ERROR[guardian]);
    }
  }
  for (const extension of options.extensions) {
    const value = extensionValue(extension, values);
    for (const field of extension.fields) {
      const name = extensionName(extension.key, field.name);
      if (field.required && text(values[name]).trim() === '') {
        errors[name] = t('kasl.member.error.fieldRequired', { label: field.label });
      }
    }
    // 민감정보 칸은 별도 동의가 있어야 받는다
    const sensitiveFilled = extension.fields.some(
      (field) => field.sensitive && value !== null && field.name in value,
    );
    if (
      extension.sensitiveConsent !== null &&
      sensitiveFilled &&
      values[consentName(extension.sensitiveConsent)] !== true
    ) {
      errors[consentName(extension.sensitiveConsent)] = t('kasl.member.error.sensitiveConsent');
    }
  }
  return errors;
}

function toJoinFields(
  options: MemberSignupOptions,
  values: JoinValues,
  locale: string,
  fixedAge: boolean | undefined,
): MemberJoinFields {
  const extensions: Record<string, MemberExtensionValue> = {};
  for (const extension of options.extensions) {
    const value = extensionValue(extension, values);
    if (value !== null) extensions[extension.key] = value;
  }
  return {
    password: text(values['password']),
    nickname: text(values['nickname']).trim(),
    locale,
    ageOver14: fixedAge ?? values['ageOver14'] === 'yes',
    // 체크박스의 레이블에 보인 버전. 그사이 새 버전이 시행됐으면 서버가 거부한다(409 `terms-changed`)
    termsVersion: options.termsVersion ?? 0,
    consents: options.consents
      .filter((consent) => values[consentName(consent.item)] === true)
      .map((consent) => consent.item),
    ...(Object.keys(extensions).length === 0 ? {} : { extensions }),
  };
}

/** 서버의 칸 이름(`extensions.<key>.<칸>`, `consents` 등)을 화면의 칸 이름으로 옮긴다 */
export function joinFieldName(field: string, options: MemberSignupOptions): string {
  const parts = field.split('.');
  if (parts[0] === 'extensions' && parts[1] !== undefined) {
    const extension = options.extensions.find((item) => item.key === parts[1]);
    const name = parts[2] ?? extension?.fields[0]?.name;
    if (name !== undefined) return extensionName(parts[1], name);
  }
  if (field === 'consents') {
    if (options.consents.some((consent) => consent.item === SENSITIVE_MEMBERSHIP)) {
      return consentName(SENSITIVE_MEMBERSHIP);
    }
    const sensitive = options.extensions.find((item) => item.sensitiveConsent !== null);
    const first = sensitive?.sensitiveConsent ?? options.consents[0]?.item;
    if (first !== undefined) return consentName(first);
  }
  return field;
}

function joinErrorsFromApi(
  error: unknown,
  options: MemberSignupOptions,
): FormErrors<JoinValues> | undefined {
  if (!isApiError(error, 'validation')) return undefined;
  const errors: Record<string, string> = {};
  for (const fieldError of error.fieldErrors) {
    errors[joinFieldName(fieldError.field, options)] ??= fieldError.message;
  }
  return errors;
}

/**
 * 나이 확인: "만 14세 이상 / 미만" 두 선택지를 같은 무게로 보이고 어느 쪽도 미리 고르지 않는다(가이드라인 2022.7의 본인 체크).
 * 생년월일은 받지 않는다
 */
function AgeChoice({
  classNames,
  ...field
}: FormFieldBinding<'yes' | 'no' | ''> & { classNames: MemberClassNames }) {
  const t = useMemberT();
  return (
    <ChoiceRow
      legend={t('kasl.member.signup.age.legend')}
      help={t('kasl.member.signup.age.help')}
      choices={[
        { value: 'yes', label: t('kasl.member.signup.age.over') },
        { value: 'no', label: t('kasl.member.signup.age.under') },
      ]}
      {...field}
      classNames={classNames}
    />
  );
}

interface JoinFormProps {
  context: PageContext;
  signupOptions: MemberSignupOptions;
  /** 가입할 이메일(고칠 수 없다: 초대받은 주소나 코드로 확인한 주소)을 보여 주는 글 */
  emailText: string;
  /** 앞 단계에서 이미 고른 나이(가입). 없으면 이 폼이 묻는다(초대 가입: 만 14세 미만은 받지 않는다) */
  ageOver14?: boolean;
  submitLabel: string;
  onSubmit: (fields: MemberJoinFields) => Promise<void>;
  /** 이용약관이 그사이 바뀌었을 때 가입 설정을 다시 읽는다: 새 버전으로 다시 동의받는다 */
  onTermsChanged: () => Promise<unknown>;
  /** 앞서 적어 둔 값(가입). 시간이 지나 이메일 인증으로 돌아갔다 와도 닉네임과 선택 항목을 다시 채운다 */
  saved?: JoinValues | null;
  /** 적은 값이 바뀔 때마다 받는다(비밀번호 두 칸은 빼고 준다: 화면에 오래 들고 있지 않는다) */
  onDraft?: (values: JoinValues) => void;
  /** 값을 하나라도 적은 채 화면을 떠나려 하면 물을 글(초대 가입). 가입은 화면 전체가 단계를 보고 묻는다 */
  leaveMessage?: string;
}

/** 단계 밖에 들고 있을 값: 비밀번호 두 칸과 이용약관 동의를 뺀다(그사이 약관이 바뀔 수 있으므로 동의는 다시 받는다) */
function draftOf(values: JoinValues): JoinValues {
  const { password: _password, passwordConfirm: _confirm, [TERMS_FIELD]: _terms, ...rest } = values;
  return rest;
}

/** 다시 채울 값이 있는지(빈 글, 꺼진 체크박스만 있으면 없다) */
function hasDraft(values: JoinValues | null): values is JoinValues {
  return values !== null && Object.values(values).some((value) => value !== '' && value !== false);
}

/** 라우터는 화면마다 떠나기 확인을 하나만 받는다: 묻는 폼에서만 그린다 */
function LeaveConfirm({ active, message }: { active: boolean; message: string }) {
  useLeaveConfirm(active, message);
  return null;
}

function JoinForm({
  context,
  signupOptions,
  emailText,
  ageOver14,
  submitLabel,
  onSubmit,
  onTermsChanged,
  saved = null,
  onDraft,
  leaveMessage,
}: JoinFormProps) {
  const { classNames, options } = context;
  const t = useMemberT();
  const to = useLocalePath();
  const locale = useLocale();
  const guardian = guardianModeOf(context, signupOptions, ageOver14 !== undefined);
  const form = useForm<JoinValues>({
    initialValues: { ...joinInitialValues(signupOptions), ...saved },
    validate: (values) => validateJoin(signupOptions, values, t, guardian, ageOver14),
    onSubmit: async (values) => {
      try {
        await onSubmit(toJoinFields(signupOptions, values, locale, ageOver14));
      } catch (error) {
        if (hasProblemCode(error, ProblemCode.termsChanged)) {
          // 새 버전을 읽어 와 체크를 풀고 그 칸에서 알린다. 다른 칸의 값은 그대로다
          await onTermsChanged();
          form.setValue(TERMS_FIELD, false);
          return { [TERMS_FIELD]: error.detail ?? t('kasl.member.error.termsChanged') };
        }
        const errors = joinErrorsFromApi(error, signupOptions);
        if (errors === undefined) throw error;
        return errors;
      }
      return undefined;
    },
  });
  const textField = (name: string) => form.field(name) as FormFieldBinding<string>;
  const checkField = (name: string) => form.field(name) as FormFieldBinding<boolean>;
  const sensitiveItems = new Set(
    signupOptions.extensions.map((extension) => extension.sensitiveConsent),
  );
  const optionalConsents = signupOptions.consents.filter(
    (consent) => !sensitiveItems.has(consent.item) && consent.item !== SENSITIVE_MEMBERSHIP,
  );
  const membership = signupOptions.consents.find(
    (consent) => consent.item === SENSITIVE_MEMBERSHIP,
  );
  const closed = hasProblemCode(form.submitError, 'signup-closed');
  useEffect(() => {
    onDraft?.(draftOf(form.values));
  });
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      {leaveMessage !== undefined && (
        <LeaveConfirm active={hasDraft(form.values)} message={leaveMessage} />
      )}
      <p className={classNames.lead}>{emailText}</p>
      {saved !== null && (
        <p className={classNames.notice} data-kasl-member-draft-kept="">
          <ToneIcon tone="info" />
          {t('kasl.member.signup.draftKept')}
        </p>
      )}
      <TextRow
        label={t('kasl.member.field.nickname')}
        autoComplete="nickname"
        help={t('kasl.member.signup.nicknameHelp')}
        {...textField('nickname')}
        classNames={classNames}
      />
      <PasswordRow
        label={t('kasl.member.field.password')}
        autoComplete="new-password"
        help={t('kasl.member.password.rule', {
          min: signupOptions.passwordMinLength,
          max: signupOptions.passwordMaxLength,
        })}
        moreHelp={t('kasl.member.password.rule.more')}
        {...textField('password')}
        classNames={classNames}
      />
      <PasswordRow
        label={t('kasl.member.field.passwordConfirm')}
        autoComplete="new-password"
        help={t('kasl.member.password.confirmHelp')}
        {...textField('passwordConfirm')}
        classNames={classNames}
      />
      {ageOver14 === undefined && (
        <AgeChoice
          {...(form.field('ageOver14') as FormFieldBinding<'yes' | 'no' | ''>)}
          classNames={classNames}
        />
      )}
      {/* 사이트가 아예 받지 않는 경우(block)는 보낼 때 칸의 오류로 알린다. 받을 수 있어야 할 경로에서 막힌 까닭은 고를 때 바로 알리고, 같은 글이 칸의 오류로 나오면 거둔다 */}
      {ageOver14 === undefined &&
        form.values['ageOver14'] === 'no' &&
        form.errors['ageOver14'] === undefined &&
        guardian !== 'accept' &&
        guardian !== 'block' && (
          <p className={classNames.notice} data-kasl-member-under14="">
            <ToneIcon tone="info" />
            {t(UNDER14_ERROR[guardian])}
          </p>
        )}
      {signupOptions.extensions.map((extension) => (
        <fieldset key={extension.key} className={classNames.fieldset}>
          <legend className={classNames.legend}>
            {t(
              extension.requiredAtSignup
                ? 'kasl.member.signup.extension.required'
                : 'kasl.member.signup.extension.optional',
            )}
          </legend>
          {extension.fields.map((item) => (
            <TextRow
              key={item.name}
              label={
                item.sensitive
                  ? t('kasl.member.signup.extension.sensitiveField', { label: item.label })
                  : item.label
              }
              autoComplete="off"
              required={item.required}
              {...textField(extensionName(extension.key, item.name))}
              classNames={classNames}
            />
          ))}
          {signupOptions.consents
            .filter((consent) => consent.item === extension.sensitiveConsent)
            .map((consent) => (
              <CheckRow
                key={consent.item}
                label={consent.label}
                optional
                help={t('kasl.member.signup.sensitiveHelp')}
                {...checkField(consentName(consent.item))}
                classNames={classNames}
              />
            ))}
        </fieldset>
      ))}
      {membership !== undefined && (
        <fieldset className={classNames.fieldset} data-kasl-member-sensitive-membership="">
          <legend className={classNames.legend}>
            {t('kasl.member.signup.sensitiveMembership.legend')}
          </legend>
          {/* 개인정보 보호법 제23조 ③: 서비스를 쓰기 전에 민감정보가 공개될 수 있는지와 비공개를 고르는 방법을 알린다 */}
          <p className={classNames.help}>{t('kasl.member.signup.sensitiveMembership.notice')}</p>
          <CheckRow
            label={membership.label}
            required
            {...checkField(consentName(membership.item))}
            classNames={classNames}
          />
        </fieldset>
      )}
      <TermsAgreementField
        options={signupOptions}
        {...checkField(TERMS_FIELD)}
        classNames={classNames}
      />
      {optionalConsents.length > 0 && (
        <fieldset className={classNames.fieldset}>
          <legend className={classNames.legend}>{t('kasl.member.signup.consents.legend')}</legend>
          <p className={classNames.help}>{t('kasl.member.signup.consents.help')}</p>
          {optionalConsents.map((consent) => (
            <div key={consent.item}>
              <CheckRow
                label={consent.label}
                optional
                {...checkField(consentName(consent.item))}
                classNames={classNames}
              />
              {/* 제공받는 자 목록에서 만든 동의 항목: 동의하기 전에 다섯 사항을 알린다(개인정보 보호법 제17조 ②) */}
              {consent.provision !== null && (
                <ProvisionNoticeList provision={consent.provision} classNames={classNames} />
              )}
            </div>
          ))}
        </fieldset>
      )}
      {/* 필수 항목(이메일, 비밀번호, 닉네임)은 계약 이행 근거로 처리하므로 동의 체크박스를 받지 않고 고지한다 */}
      <p className={classNames.help}>
        {t('kasl.member.signup.required.notice')}{' '}
        <NewWindowLink href={to(options.privacyPath ?? '/privacy')} className={classNames.link}>
          {t('kasl.privacy.title')}
        </NewWindowLink>
      </p>
      {closed ? (
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.member.signup.closed')}
        </p>
      ) : (
        <FailureAlert error={form.submitError} classNames={classNames} />
      )}
      <p className={classNames.actions}>
        <SubmitButton submitting={form.submitting} classNames={classNames}>
          {submitLabel}
        </SubmitButton>
      </p>
    </form>
  );
}

/** 처리방침이나 이용약관이 시행 전이라 지금은 가입을 받지 않는지 */
const signupPending = (options: MemberSignupOptions): boolean =>
  options.privacyPolicyPending || options.termsPending;

function useSignupOptions(api: MemberApi) {
  return useQuery({
    queryKey: apiKey(MEMBER_SIGNUP_OPTIONS_URL),
    queryFn: () => api.signupOptions(),
  });
}

/* ---------- 가입 ---------- */

type SignupStep =
  | { kind: 'age' }
  /** `kept`: 뒤 단계에서 적은 값이 있는 채로 돌아왔다(떠나면 지워진다) */
  | { kind: 'guardian'; notice?: string; kept?: boolean }
  | { kind: 'email'; ageOver14: boolean; notice?: string; kept?: boolean }
  | { kind: 'code'; ageOver14: boolean; email: string; sentAt: number }
  | {
      kind: 'details';
      ageOver14: boolean;
      email: string;
      clock: SignupClock;
      /** 앞서 이 단계에서 적어 둔 값(다시 채운다) */
      saved: JoinValues | null;
    }
  | { kind: 'done'; status: MemberStatus };

/** 지금 떠나면 다시 해야 하는 일이 있는지: 보호자 동의나 이메일 인증을 했거나 적은 값이 있다 */
function hasProgress(step: SignupStep): boolean {
  switch (step.kind) {
    case 'code':
    case 'details':
      return true;
    case 'email':
      return !step.ageOver14 || step.kept === true;
    case 'guardian':
      return step.kept === true;
    default:
      return false;
  }
}

/**
 * 가입의 첫 단계: 나이를 묻는다. 만 14세 미만을 고르면 아동의 정보를 받기 전에 보호자와 함께 하라고 알린다.
 * 받지 않는 사이트면 그 까닭을 알리고 다음으로 가지 않는다
 */
function SignupAgeStep({
  context,
  signupOptions,
  onChosen,
}: {
  context: PageContext;
  signupOptions: MemberSignupOptions;
  onChosen: (ageOver14: boolean) => void;
}) {
  const { classNames, options } = context;
  const t = useMemberT();
  const locale = useLocale();
  const guardian = guardianModeOf(context, signupOptions, true);
  const notice = options.guardianNotice;
  const form = useForm<{ ageOver14: 'yes' | 'no' | '' }>({
    initialValues: { ageOver14: '' },
    validate: (values) => {
      if (values.ageOver14 === '') return { ageOver14: t('kasl.member.error.ageRequired') };
      // 받지 않는 만 14세 미만 가입은 다음으로 가지 않는다(서버도 403으로 거부한다)
      if (values.ageOver14 === 'no' && guardian !== 'accept') {
        return { ageOver14: t(UNDER14_ERROR[guardian]) };
      }
      return {};
    },
    onSubmit: (values) => {
      onChosen(values.ageOver14 === 'yes');
      return undefined;
    },
  });
  const under = form.values.ageOver14 === 'no';
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      <h2 className={classNames.sectionTitle}>{t('kasl.member.signup.step.age')}</h2>
      <AgeChoice {...form.field('ageOver14')} classNames={classNames} />
      {under && guardian === 'accept' && notice !== undefined && (
        // 아동의 정보를 받기 전에, 보호자가 먼저 동의해야 한다는 것을 쉬운 말로 알린다(법 제22조의2 ③)
        <GuardianNotice
          siteName={localize(notice.siteName, locale)}
          contact={notice.contact}
          {...(notice.childPrivacyPath === undefined
            ? {}
            : { childPrivacyPath: notice.childPrivacyPath })}
          classNames={classNames}
        />
      )}
      {/* 받을 수 있어야 할 사이트에서 막힌 까닭은 고를 때 바로 알리고, 다음을 눌러 같은 글이 칸의 오류로 나오면 거둔다. 아예 받지 않는 사이트(block)는 다음을 누를 때 칸의 오류로만 알린다 */}
      {under && guardian === 'unavailable' && form.errors.ageOver14 === undefined && (
        <p className={classNames.notice} data-kasl-member-under14="">
          <ToneIcon tone="info" />
          {t(UNDER14_ERROR[guardian])}
        </p>
      )}
      <p className={classNames.actions}>
        <SubmitButton submitting={form.submitting} classNames={classNames}>
          {t('kasl.member.signup.next')}
        </SubmitButton>
      </p>
    </form>
  );
}

/** 가입의 첫 단계: 이메일을 받아 인증 코드를 보낸다 */
function SignupEmailStep({
  context,
  notice,
  onSent,
}: {
  context: PageContext;
  notice: string | undefined;
  onSent: (email: string) => void;
}) {
  const { api, classNames } = context;
  const t = useMemberT();
  const locale = useLocale();
  const form = useForm({
    initialValues: { email: '' },
    validate: (values) => {
      const email = emailProblem(values.email, t);
      return email === undefined ? {} : { email };
    },
    onSubmit: (values) =>
      fieldErrors(async () => {
        const email = values.email.trim();
        await api.requestSignupCode(email, locale);
        onSent(email);
      }),
  });
  const closed = hasProblemCode(form.submitError, 'signup-closed');
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      <StepHeading classNames={classNames}>{t('kasl.member.signup.step.email')}</StepHeading>
      {notice !== undefined && (
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {notice}
        </p>
      )}
      <TextRow
        label={t('kasl.member.field.email')}
        type="email"
        autoComplete="email"
        help={t('kasl.member.signup.emailHelp')}
        {...form.field('email')}
        classNames={classNames}
      />
      {closed ? (
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.member.signup.closed')}
        </p>
      ) : (
        <FailureAlert error={form.submitError} classNames={classNames} />
      )}
      <p className={classNames.actions}>
        <SubmitButton submitting={form.submitting} classNames={classNames}>
          {t('kasl.member.signup.sendCode')}
        </SubmitButton>
      </p>
    </form>
  );
}

/** 지금 단계의 번호와 단계 수. 만 14세 미만이면 보호자 동의 단계가 하나 더 있다 */
function stepNumber(step: Exclude<SignupStep, { kind: 'done' }>): {
  current: number;
  total: number;
} {
  const child = step.kind === 'guardian' || ('ageOver14' in step && !step.ageOver14);
  const order = ['age', ...(child ? ['guardian'] : []), 'email', 'code', 'details'];
  return { current: order.indexOf(step.kind) + 1, total: order.length };
}

/** 단계가 바뀌면 그 단계의 제목으로 초점을 옮긴다(앞 단계의 폼이 사라져 초점이 갈 곳이 없어지므로, KWCAG 6.1.2) */
function StepHeading({ classNames, children }: { classNames: MemberClassNames; children: string }) {
  const ref = useRef<HTMLHeadingElement>(null);
  useLayoutEffect(() => {
    if (ref.current !== null) focusByCode(ref.current);
  }, []);
  return (
    <h2 ref={ref} tabIndex={-1} className={classNames.sectionTitle}>
      {children}
    </h2>
  );
}

/**
 * 처리방침이나 이용약관을 시행하기 전의 가입 화면: 양식 대신 받지 않는 이유를 알린다. 로그인은 그대로 할 수 있다
 */
function SignupPending({
  name,
  title,
  context,
}: {
  name: string;
  title: string;
  context: PageContext;
}) {
  const t = useMemberT();
  const to = useLocalePath();
  const { classNames } = context;
  return (
    <Frame name={name} title={title} classNames={classNames}>
      <p className={classNames.notice} data-kasl-signup-pending="">
        <ToneIcon tone="info" />
        {t('kasl.member.signup.pending')}
      </p>
      <p className={classNames.actions}>
        <span>{t('kasl.member.signup.alreadyMember')}</span>
        <Link to={to(MEMBER_LOGIN_PATH)} className={classNames.link}>
          {t('kasl.member.login.title')}
        </Link>
      </p>
    </Frame>
  );
}

/**
 * 가입: ① 나이 → (만 14세 미만이면) 그 자리 보호자 동의 ② 이메일 → 6자리 코드를 보낸다 ③ 같은 화면에서 코드를 넣는다
 * ④ 확인되면 비밀번호·닉네임·동의·부가 정보를 받아 계정을 만든다. 보호자가 동의하기 전에는 아동의 정보를 받지 않는다. 메일함의 주인임을
 * 확인하기 전에는 계정을 만들지 않는다(남이 먼저 신청해 둔 비밀번호가 살아나는 일이 없다).
 * 이미 가입된 주소인지는 코드를 보낼 때 알려 주지 않는다(그 주소로 안내 메일만 간다).
 */
export function SignupPage(context: PageContext) {
  const { api, options, classNames } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const to = useLocalePath();
  const locale = useLocale();
  const signupOptions = useSignupOptions(api);
  const [step, setStep] = useState<SignupStep>({ kind: 'age' });
  /** 정보 입력 단계에서 적은 값(비밀번호 빼고). 시간이 지나 이메일 인증으로 돌아갔다 와도 다시 채운다 */
  const draft = useRef<JoinValues | null>(null);
  // 로그인 화면이 넘긴 돌아갈 곳. 첫 HTML(프리렌더)은 쿼리를 모르므로 이어 붙인 뒤에만 쓴다
  const [params] = useSearchParams();
  const hydrated = useHydrated();
  const next = hydrated ? safeNext(params.get('next')) : null;
  useLeaveConfirm(hasProgress(step), t('kasl.member.signup.leaveConfirm'));
  const session = useLoggedInMember(api);

  // 제목은 내용을 불러오기 전에도 있다: 첫 HTML(프리렌더)에 `<h1>`이 들어가고 이동한 뒤의 초점이 갈 곳이 있다.
  // 불러오지 못했을 때의 화면(`failed`)은 제목을 스스로 갖추므로 감싸지 않는다
  if (signupOptions.isPending) {
    return (
      <Frame name="signup" title={t('kasl.member.signup.title')} classNames={classNames}>
        <Loading />
      </Frame>
    );
  }
  if (isLoadFailed(signupOptions)) return <Failed onRetry={() => void signupOptions.refetch()} />;
  const mode = signupOptions.data.signupMode;
  const login = (
    <Link to={withNext(to(MEMBER_LOGIN_PATH), next)} className={classNames.link}>
      {t('kasl.member.login.title')}
    </Link>
  );
  // 이미 회원인 사람이 잘못 들어왔을 때의 입구. 링크만 두면 가입의 다음 단계로 보여 누구를 위한 것인지 함께 적는다
  const memberLogin = (
    <p className={classNames.actions}>
      <span>{t('kasl.member.signup.alreadyMember')}</span>
      {login}
    </p>
  );
  if (mode === 'CLOSED' || mode === 'INVITE') {
    return (
      <Frame name="signup" title={t('kasl.member.signup.title')} classNames={classNames}>
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {t(mode === 'CLOSED' ? 'kasl.member.signup.closed' : 'kasl.member.signup.inviteOnly')}
        </p>
        {memberLogin}
      </Frame>
    );
  }
  // 이미 로그인했으면 첫 단계의 양식 대신 알린다. 단계를 시작한 뒤와 가입을 마친 화면은 그대로 둔다
  if (step.kind === 'age' && session.loggedIn) {
    return (
      <Frame name="signup" title={t('kasl.member.signup.title')} classNames={classNames}>
        <AlreadyLoggedIn context={context} onLoggedOut={session.loggedOut} />
      </Frame>
    );
  }
  // 처리방침과 이용약관을 시행하기 전에는 가입을 받지 않는다: 양식 대신 안내만 보인다(서버도 거부한다).
  // 가입을 마친 뒤의 완료 안내는 그대로 보인다
  if (signupPending(signupOptions.data) && step.kind !== 'done') {
    return <SignupPending name="signup" title={t('kasl.member.signup.title')} context={context} />;
  }
  if (step.kind === 'done') {
    return (
      <Frame name="signup" title={t('kasl.member.signup.title')} classNames={classNames}>
        <Result classNames={classNames} actions={login}>
          {t(
            step.status === 'APPROVAL_PENDING'
              ? 'kasl.member.signup.doneApproval'
              : next === null
                ? 'kasl.member.signup.done'
                : 'kasl.member.signup.doneNext',
          )}
        </Result>
      </Frame>
    );
  }
  return (
    <Frame
      name="signup"
      title={t('kasl.member.signup.title')}
      lead={mode === 'APPROVAL' ? t('kasl.member.signup.approvalLead') : undefined}
      classNames={classNames}
    >
      {step.kind === 'age' && session.justLoggedOut && (
        <Result classNames={classNames}>{t('kasl.member.me.logout.done')}</Result>
      )}
      {/* 로그인 화면의 가입 입구처럼 맨 위에 둔다. 단계를 시작한 뒤에는 입력하던 내용을 잃지 않게 보이지 않는다 */}
      {step.kind === 'age' && memberLogin}
      <p className={classNames.help} data-kasl-member-steps="">
        {t('kasl.member.signup.steps', stepNumber(step))}
      </p>
      {(step.kind === 'email' || step.kind === 'code' || step.kind === 'details') && (
        <p className={classNames.help} data-kasl-member-keep-open="">
          {t('kasl.member.signup.keepOpen')}
        </p>
      )}
      {step.kind === 'age' && (
        <SignupAgeStep
          context={context}
          signupOptions={signupOptions.data}
          onChosen={(ageOver14) => {
            setStep(ageOver14 ? { kind: 'email', ageOver14 } : { kind: 'guardian' });
          }}
        />
      )}
      {step.kind === 'guardian' && (
        <>
          <StepHeading classNames={classNames}>{t('kasl.member.signup.step.guardian')}</StepHeading>
          {step.notice !== undefined && (
            <p role="alert" className={classNames.alert}>
              <ToneIcon tone="danger" />
              {step.notice}
            </p>
          )}
          <GuardianConsentStep
            context={context}
            providers={signupOptions.data.guardianProviders}
            statementVersion={signupOptions.data.guardianStatementVersion}
            subject={t('kasl.member.guardian.subject.signup')}
            account
            start={(provider, version) => api.startGuardian('SIGNUP', provider, version)}
            finish={async (provider, response) => {
              await api.verifyGuardian('SIGNUP', provider, response);
              setStep({ kind: 'email', ageOver14: false });
            }}
          />
          <p className={classNames.actions}>
            <button
              type="button"
              className={classNames.secondaryButton}
              onClick={() => {
                setStep({ kind: 'age' });
              }}
            >
              {t('kasl.member.signup.backToAge')}
            </button>
          </p>
        </>
      )}
      {step.kind === 'email' && (
        <SignupEmailStep
          context={context}
          notice={step.notice}
          onSent={(email) => {
            setStep({ kind: 'code', ageOver14: step.ageOver14, email, sentAt: Date.now() });
          }}
        />
      )}
      {step.kind === 'code' && (
        <CodeStep
          email={step.email}
          sentAt={step.sentAt}
          classNames={classNames}
          heading={t('kasl.member.signup.step.code')}
          submitLabel={t('kasl.code.submit')}
          note={t('kasl.member.signup.registeredNotice')}
          describeFailure={(error) => describeFailure(error, t)}
          onVerify={async (code) => {
            const verified = await api.verifySignupCode(code);
            setStep({
              kind: 'details',
              ageOver14: step.ageOver14,
              email: verified.email,
              clock: signupClockOf(verified),
              saved: hasDraft(draft.current) ? draft.current : null,
            });
          }}
          onExtend={() => api.extendSignupCode()}
          onResend={async () => {
            await api.requestSignupCode(step.email, locale);
            setStep({ ...step, sentAt: Date.now() });
          }}
          onChangeEmail={() => {
            setStep({
              kind: 'email',
              ageOver14: step.ageOver14,
              kept: hasDraft(draft.current),
            });
          }}
        />
      )}
      {step.kind === 'details' && (
        <>
          <StepHeading classNames={classNames}>{t('kasl.member.signup.step.details')}</StepHeading>
          <SignupDeadline
            clock={step.clock}
            classNames={classNames}
            onExtend={() => api.extendSignup()}
            onExtended={(clock) => {
              setStep({ ...step, clock });
            }}
            onRestart={() => {
              setStep({
                kind: 'email',
                ageOver14: step.ageOver14,
                kept: hasDraft(draft.current),
              });
            }}
          />
          <JoinForm
            context={context}
            signupOptions={signupOptions.data}
            saved={step.saved}
            onDraft={(values) => {
              draft.current = values;
            }}
            emailText={t('kasl.member.signup.verifiedEmail', { email: step.email })}
            ageOver14={step.ageOver14}
            submitLabel={t('kasl.member.signup.submit')}
            onTermsChanged={() => signupOptions.refetch()}
            onSubmit={async (fields) => {
              try {
                const result = await api.signup(fields);
                setStep({ kind: 'done', status: result.status });
              } catch (error) {
                // 확인된 상태의 기한이 지났거나 확인한 브라우저가 아니다: 이메일 단계부터 다시 한다(적은 값은 draft에 남는다)
                if (hasProblemCode(error, 'verification-required')) {
                  setStep({
                    kind: 'email',
                    ageOver14: step.ageOver14,
                    notice: error.detail ?? t('kasl.member.signup.verificationExpired'),
                    kept: true,
                  });
                  return;
                }
                // 보호자 동의가 없거나 30분이 지났다: 보호자 동의부터 다시 한다
                if (hasProblemCode(error, 'guardian-consent-required')) {
                  setStep({
                    kind: 'guardian',
                    notice: error.detail ?? t('kasl.member.signup.guardianExpired'),
                    kept: true,
                  });
                  return;
                }
                throw error;
              }
            }}
          />
        </>
      )}
    </Frame>
  );
}

/* ---------- 메일의 링크로 여는 화면(재설정, 초대) ---------- */

/**
 * 링크로 여는 화면을 토큰 없이 열었다(새로 고침, 주소만 복사). 링크 자체는 아직 쓸 수 있을 수 있으므로 "쓸 수 없는 링크"가 아니라
 * 이메일의 링크를 다시 눌러 달라고 안내한다
 */
export function ReopenLink({ classNames }: { classNames: MemberClassNames }) {
  const t = useMemberT();
  return (
    <p className={classNames.notice} data-kasl-link-reopen="">
      <ToneIcon tone="info" />
      {t('kasl.link.reopen')}
    </p>
  );
}

/** 서버가 쓸 수 없다고 한 링크(없는 토큰, 지난 기한, 이미 쓴 링크) */
export function UnusableLink({
  classNames,
  children,
}: {
  classNames: MemberClassNames;
  children?: ReactNode;
}) {
  const t = useMemberT();
  return (
    <>
      <p role="alert" className={classNames.alert}>
        <ToneIcon tone="danger" />
        {t('kasl.member.link.unusable')}
      </p>
      {children}
    </>
  );
}

/* ---------- 비밀번호 재설정 ---------- */

/**
 * 메일의 링크로 재설정하면 무엇이 해제되는지. 소셜 로그인을 켜지 않은 사이트에서는 등록한 패스키만 말한다: 없는 기능을 말하면
 * 방문자가 찾아 헤맨다. 켰는지는 로그인 화면과 같은 응답으로 알고, 아직 모르거나 받지 못했으면 패스키만 말한다
 */
function useUnlinkNotice(api: PageContext['api']): string {
  const t = useMemberT();
  const social = useQuery({
    queryKey: apiKey(MEMBER_SOCIAL_PROVIDERS_URL),
    queryFn: () => api.socialProviders(),
    staleTime: Infinity,
    retry: false,
  });
  return t(
    (social.data ?? []).length > 0
      ? 'kasl.member.reset.unlinkNotice'
      : 'kasl.member.reset.unlinkNotice.passkeys',
  );
}

function ResetRequestForm({ api, classNames }: PageContext) {
  const t = useMemberT();
  const unlinkNotice = useUnlinkNotice(api);
  // 메일의 링크로 연 새 비밀번호 화면을 새로 고치면 까닭 없이 이 폼이 나온다: 링크를 다시 열라고 알린다
  const { pathname } = useLocation();
  const [reopen] = useState(() => wasLinkOpened(pathname));
  useEffect(() => leaveReopenNotice, []);
  const [sent, setSent] = useState(false);
  const form = useForm({
    initialValues: { email: '' },
    validate: (values) => {
      const email = emailProblem(values.email, t);
      return email === undefined ? {} : { email };
    },
    onSubmit: (values) =>
      fieldErrors(async () => {
        await api.requestPasswordReset(values.email.trim());
        setSent(true);
      }),
  });
  // 가입된 주소인지 알려 주지 않는다: 어느 주소를 넣어도 같은 안내다
  if (sent) return <Result classNames={classNames}>{t('kasl.member.reset.sent')}</Result>;
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      {reopen && <ReopenLink classNames={classNames} />}
      <p className={classNames.lead}>{t('kasl.member.reset.requestLead')}</p>
      <p className={classNames.help}>{unlinkNotice}</p>
      <TextRow
        label={t('kasl.member.field.email')}
        type="email"
        autoComplete="email"
        {...form.field('email')}
        classNames={classNames}
      />
      <FailureAlert error={form.submitError} classNames={classNames} />
      <p className={classNames.actions}>
        <SubmitButton submitting={form.submitting} classNames={classNames}>
          {t('kasl.member.reset.requestSubmit')}
        </SubmitButton>
      </p>
    </form>
  );
}

/**
 * 메일의 링크로 연 새 비밀번호 폼. 열 때 링크를 쓸 수 있는지 먼저 묻는다(토큰을 쓰지 않는다): 기한이 지났거나 이미 쓴
 * 링크면 두 비밀번호를 쓰기 전에 알리고 재설정 이메일을 다시 받게 한다(KWCAG 6.2.1).
 * 쓸 수 있으면 언제까지 쓸 수 있는지 함께 보인다
 */
function ResetConfirmForm({ context, token }: { context: PageContext; token: string }) {
  const { api, classNames, options } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const to = useLocalePath();
  const locale = useLocale();
  const signupOptions = useSignupOptions(api);
  const unlinkNotice = useUnlinkNotice(api);
  const [done, setDone] = useState(false);
  const [checked, setChecked] = useState<MemberResetCheck | null>(null);
  const [checkError, setCheckError] = useState<unknown>(null);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let alive = true;
    api.checkPasswordReset(token).then(
      (result) => {
        if (alive) setChecked(result);
      },
      (error: unknown) => {
        // 쓸 수 없는 링크다: 새로 고쳐도 다시 열라고 안내하지 않는다
        if (isApiError(error, 'not-found')) forgetLinkOpened();
        if (alive) setCheckError(error);
      },
    );
    return () => {
      alive = false;
    };
  }, [api, token, attempt]);
  // 규칙의 길이는 서버 설정에서 온다. 받지 못했으면 서버의 기본값(15~128자)으로 안내하고 서버의 검사에 맡긴다
  const rule = {
    min: signupOptions.data?.passwordMinLength ?? 15,
    max: signupOptions.data?.passwordMaxLength ?? 128,
  };
  const form = useForm({
    initialValues: { password: '', passwordConfirm: '' },
    validate: (values) => {
      const errors: Record<string, string> = {};
      const password = newPasswordError(values.password, rule, t);
      if (password !== undefined) errors['password'] = password;
      const confirm = confirmPasswordError(values.password, values.passwordConfirm, t);
      if (confirm !== undefined) errors['passwordConfirm'] = confirm;
      return errors;
    },
    onSubmit: async (values) => {
      try {
        await api.confirmPasswordReset(token, values.password);
      } catch (error) {
        // 규칙을 어긴 비밀번호는 같은 링크로 다시 보낼 수 있다
        if (isApiError(error, 'validation')) {
          return { password: error.fieldErrors[0]?.message ?? t('kasl.member.error.unknown') };
        }
        if (isApiError(error, 'not-found')) forgetLinkOpened();
        throw error;
      }
      forgetLinkOpened();
      setDone(true);
      return undefined;
    },
  });
  const login = (
    <Link to={to(MEMBER_LOGIN_PATH)} className={classNames.link}>
      {t('kasl.member.login.title')}
    </Link>
  );
  if (done) {
    return (
      <Result classNames={classNames} actions={login}>
        {t('kasl.member.reset.done')}
      </Result>
    );
  }
  if (isApiError(checkError, 'not-found') || isApiError(form.submitError, 'not-found')) {
    return (
      <UnusableLink classNames={classNames}>
        <p className={classNames.actions}>
          <Link to={to(MEMBER_RESET_PASSWORD_PATH)} className={classNames.link} reloadDocument>
            {t('kasl.member.reset.again')}
          </Link>
        </p>
      </UnusableLink>
    );
  }
  if (checkError !== null) {
    return (
      <Failed
        onRetry={() => {
          setCheckError(null);
          setAttempt((value) => value + 1);
        }}
      />
    );
  }
  if (checked === null) return <Loading />;
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      <p className={classNames.lead}>{t('kasl.member.reset.confirmLead')}</p>
      <p className={classNames.help} data-kasl-member-reset-until="">
        {t('kasl.member.reset.linkUntil', { time: formatDateTime(checked.expiresAt, locale) })}
      </p>
      {/* 메일 링크로 하는 재설정은 계정을 되찾는 절차다: 붙어 있던 로그인 수단을 모두 뗀다 */}
      <p className={classNames.help} data-kasl-member-reset-notice="">
        {unlinkNotice}
      </p>
      <PasswordRow
        label={t('kasl.member.field.newPassword')}
        autoComplete="new-password"
        help={t('kasl.member.password.rule', rule)}
        moreHelp={t('kasl.member.password.rule.more')}
        {...form.field('password')}
        classNames={classNames}
      />
      <PasswordRow
        label={t('kasl.member.field.newPasswordConfirm')}
        autoComplete="new-password"
        help={t('kasl.member.password.confirmHelp')}
        {...form.field('passwordConfirm')}
        classNames={classNames}
      />
      <FailureAlert error={form.submitError} classNames={classNames} />
      <p className={classNames.actions}>
        <SubmitButton submitting={form.submitting} classNames={classNames}>
          {t('kasl.member.reset.confirmSubmit')}
        </SubmitButton>
      </p>
    </form>
  );
}

/** `/member/reset-password`: 토큰 없이 열면 재설정 메일을 청하는 폼, 메일의 링크(`#토큰`)로 열면 새 비밀번호 폼 */
export function ResetPasswordPage(context: PageContext) {
  const { classNames, options } = context;
  const { loading: Loading } = options;
  const t = useMemberT();
  const token = useLinkToken();
  return (
    <Frame name="reset-password" title={t('kasl.member.reset.title')} classNames={classNames}>
      {token === undefined ? (
        <Loading />
      ) : token === null ? (
        <ResetRequestForm {...context} />
      ) : (
        <ResetConfirmForm context={context} token={token} />
      )}
    </Frame>
  );
}

/* ---------- 초대 가입 ---------- */

export function InvitePage(context: PageContext) {
  const { api, classNames, options } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const to = useLocalePath();
  const locale = useLocale();
  const token = useLinkToken();
  const signupOptions = useSignupOptions(api);
  const [invite, setInvite] = useState<MemberInviteView | null>(null);
  const [checkError, setCheckError] = useState<unknown>(null);
  const [done, setDone] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (typeof token !== 'string') return undefined;
    let alive = true;
    // 초대 확인은 토큰을 쓰지 않는다(읽기만 한다). 그래서 화면을 열 때 바로 묻는다
    api.checkInvite(token).then(
      (view) => {
        if (alive) setInvite(view);
      },
      (error: unknown) => {
        if (alive) setCheckError(error);
      },
    );
    return () => {
      alive = false;
    };
  }, [api, token, attempt]);

  const title = t('kasl.member.invite.title');
  const login = (
    <Link to={to(MEMBER_LOGIN_PATH)} className={classNames.link}>
      {t('kasl.member.login.title')}
    </Link>
  );
  const waiting = (
    <Frame name="invite" title={title} classNames={classNames}>
      <Loading />
    </Frame>
  );
  if (token === undefined || signupOptions.isPending) return waiting;
  if (done) {
    return (
      <Frame name="invite" title={title} classNames={classNames}>
        <Result classNames={classNames} actions={login}>
          {t('kasl.member.invite.done')}
        </Result>
      </Frame>
    );
  }
  if (token === null) {
    return (
      <Frame name="invite" title={title} classNames={classNames}>
        <ReopenLink classNames={classNames} />
      </Frame>
    );
  }
  if (isApiError(checkError, 'not-found')) {
    return (
      <Frame name="invite" title={title} classNames={classNames}>
        <UnusableLink classNames={classNames} />
      </Frame>
    );
  }
  if (isLoadFailed(signupOptions) || checkError !== null) {
    return (
      <Failed
        onRetry={() => {
          setCheckError(null);
          setAttempt((value) => value + 1);
          void signupOptions.refetch();
        }}
      />
    );
  }
  if (invite === null) return waiting;
  if (signupPending(signupOptions.data)) {
    return <SignupPending name="invite" title={title} context={context} />;
  }
  return (
    <Frame
      name="invite"
      title={title}
      lead={t('kasl.member.invite.lead', { until: formatDateTime(invite.expiresAt, locale) })}
      classNames={classNames}
    >
      <JoinForm
        context={context}
        signupOptions={signupOptions.data}
        emailText={t('kasl.member.invite.email', { email: invite.email })}
        submitLabel={t('kasl.member.invite.submit')}
        onTermsChanged={() => signupOptions.refetch()}
        leaveMessage={t('kasl.member.invite.leaveConfirm')}
        onSubmit={async (fields) => {
          await api.acceptInvite({ ...fields, token });
          setDone(true);
        }}
      />
    </Frame>
  );
}
