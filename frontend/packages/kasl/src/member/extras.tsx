import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { HelpParagraph } from '../ui/form.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type ReactNode,
  type RefObject,
  useCallback,
  useEffect,
  useLayoutEffect,
  useId,
  useRef,
  useState,
  useSyncExternalStore,
} from 'react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router';
import { hasProblemCode, isApiError, isUnknownCredential } from '../api/errors.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { apiKey } from '../api/query.ts';
import type { PublicKeyOptionsJson } from '../api/types.ts';
import { useHeadingFocus } from '../headless/a11y/focus.tsx';
import { useForm } from '../headless/form.ts';
import { useReportUnsaved } from '../headless/unsaved.tsx';
import { WEBAUTHN_MESSAGE, WebAuthnError, isWebAuthnSupported } from '../site/webauthn.ts';
import { StalePasskeyHelp } from '../site/StalePasskeyHelp.tsx';
import { PRIVACY_REQUEST_PATH } from '../site/PrivacyPolicy.tsx';
import { formatDate, formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useMemberT } from './messages/index.ts';
import { ContinuousLines, memberBasisText } from './provision-parts.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import {
  MEMBER_ACCESS_INFO_URL,
  MEMBER_DEVICES_URL,
  MEMBER_IDENTITY_URL,
  MEMBER_LOGIN_PATH,
  MEMBER_ME_PATH,
  memberMeTabPath,
  MEMBER_ME_URL,
  MEMBER_PASSKEYS_URL,
  MEMBER_SOCIAL_PROVIDERS_URL,
  MEMBER_SOCIAL_URL,
  MEMBER_USAGE_NOTICE_URL,
  type MemberIdentityProof,
  inactiveStatusOf,
  suspendedLoginOf,
  twoStepMethodsOf,
} from './api.ts';
import { Frame, type PageContext, Result, identityLabel, safeNext } from './auth-pages.tsx';
import { setMemberHint } from './MemberSession.tsx';
import {
  InactiveReason,
  SuspendedOpenButton,
  SuspendedSelfService,
} from './SuspendedSelfService.tsx';
import {
  ConfirmStep,
  FailureAlert,
  FormDisclosure,
  type MemberClassNames,
  PasswordRow,
  SectionStatus,
  TextRow,
  describeFailure,
  fieldErrors,
} from './parts.tsx';
import {
  type CodeSent,
  codeSent,
  SecondCheckButtons,
  SecondCheckCode,
  SecondCheckHelp,
  type SecondCheckMethod,
  useResending,
} from './second-check.tsx';
import { TwoStepLogin } from './two-step-login.tsx';
import type { MemberMe, MemberPasskey, MemberStatus } from './types.ts';

type Translate = ReturnType<typeof useMemberT>;

/**
 * 회원 영역(`/api/member/**`)의 응답이 401이면 로그인 화면으로 보낸다: `/member/login?next=<지금 경로>`.
 * 로그인하면 보던 화면으로 돌아온다. 주소의 조각(`#comment-12`)도 함께 넘겨 메일의 링크가 가리키던 댓글로 돌아온다. 회원만 보는 화면(회원 글 등)이 불러오기의 오류를 넘겨 쓴다.
 *
 * @returns 로그인 화면으로 보내는 중이면 true(그동안 화면은 불러오는 중으로 둔다)
 */
export function useMemberLoginRedirect(error: unknown): boolean {
  const navigate = useNavigate();
  const to = useLocalePath();
  const { pathname, search, hash } = useLocation();
  const unauthorized = isApiError(error, 'unauthorized');
  useEffect(() => {
    if (!unauthorized) return;
    setMemberHint(false);
    const next = encodeURIComponent(`${pathname}${search}${hash}`);
    void navigate(`${to(MEMBER_LOGIN_PATH)}?next=${next}`, { replace: true });
  }, [unauthorized, navigate, to, pathname, search, hash]);
  return unauthorized;
}

/* ---------- 소셜 로그인이 제공자에 다녀오는 동안 기억할 것 ---------- */

const SOCIAL_KEY = 'kasl-member-social';

interface SocialPending {
  purpose: 'login' | 'link';
  /** 로그인한 뒤 돌아갈 주소 */
  next: string | null;
}

function rememberSocial(pending: SocialPending): void {
  try {
    window.sessionStorage.setItem(SOCIAL_KEY, JSON.stringify(pending));
  } catch {
    // 저장소를 쓸 수 없으면 로그인으로 보고 내 정보로 돌아온다
  }
}

function recallSocial(): SocialPending {
  try {
    const raw = window.sessionStorage.getItem(SOCIAL_KEY);
    window.sessionStorage.removeItem(SOCIAL_KEY);
    const parsed = JSON.parse(raw ?? '{}') as Partial<SocialPending>;
    return {
      purpose: parsed.purpose === 'link' ? 'link' : 'login',
      next: safeNext(typeof parsed.next === 'string' ? parsed.next : null),
    };
  } catch {
    return { purpose: 'login', next: null };
  }
}

/** 제공자의 인가 화면으로 간다. 돌아오면 `SocialCallbackPage`가 잇는다 */
function goToProvider(authorizationUrl: string, pending: SocialPending): void {
  rememberSocial(pending);
  window.location.assign(authorizationUrl);
}

const noSubscribe = () => () => undefined;

/** 이 브라우저에서 패스키를 쓸 수 있는지. 첫 HTML(프리렌더)에서는 언제나 false다 */
export function usePasskeySupport(): boolean {
  return useSyncExternalStore(noSubscribe, isWebAuthnSupported, () => false);
}

/** 패스키 창의 실패(닫음, 등록한 패스키가 없음 등)나 서버의 실패를 알리는 글 */
function PasskeyFailureAlert({
  failure,
  classNames,
}: {
  failure: string;
  classNames: MemberClassNames;
}) {
  return (
    <p role="alert" className={failure === '' ? undefined : classNames.alert}>
      {failure !== '' ? <ToneIcon tone="danger" /> : null}
      {failure}
    </p>
  );
}

export function passkeyFailure(error: unknown, t: Translate): string {
  return error instanceof WebAuthnError
    ? t(WEBAUTHN_MESSAGE[error.reason])
    : describeFailure(error, t);
}

interface LoginExtrasProps extends PageContext {
  /** 로그인 화면의 "로그인 유지"를 골랐는지 */
  keepLogin?: boolean;
  /** 로그인에 성공했을 때: 화면이 내 정보를 캐시에 넣고 돌아갈 주소로 옮긴다 */
  onLoggedIn: (me: MemberMe) => Promise<void>;
  /** 로그인이 막힌 회원일 때. 오류에는 보호자 동의·정지된 회원의 화면을 열 수 있는지가 함께 있다 */
  onInactive: (status: Exclude<MemberStatus, 'ACTIVE'>, error: unknown) => void;
}

/**
 * 로그인 화면의 다른 로그인 수단: 패스키와 소셜 로그인.
 * 패스키 버튼은 브라우저가 패스키를 지원할 때만, 소셜 버튼은 사이트가 제공자를 등록했을 때만 그린다.
 * 실패는 사유를 가르지 않는 문구로 알린다(계정 존재 숨김). 패스키 창이 실패로 끝나면 "취소했거나 고른 패스키에
 * 이 사이트의 계정이 없을 수 있다"로 알린다(브라우저가 둘을 구분해 알려 주지 않는다).
 */
export function LoginExtras({
  api,
  options,
  classNames,
  keepLogin = false,
  onLoggedIn,
  onInactive,
}: LoginExtrasProps) {
  const t = useMemberT();
  const supported = usePasskeySupport();
  const [params] = useSearchParams();
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState('');
  // 고른 패스키가 회원으로 등록되어 있지 않았다(관리자용 패스키, 기기에 남은 예전 패스키): 안내를 함께 보인다
  const [stale, setStale] = useState(false);
  const providers = useQuery({
    queryKey: apiKey(MEMBER_SOCIAL_PROVIDERS_URL),
    queryFn: () => api.socialProviders(),
    staleTime: Infinity,
    retry: false,
  });
  const social = providers.data ?? [];
  if (!supported && social.length === 0) return null;

  const run = (work: () => Promise<void>) => {
    if (busy) return;
    setBusy(true);
    setFailure('');
    setStale(false);
    work()
      .catch((error: unknown) => {
        const status = inactiveStatusOf(error);
        if (status !== null) onInactive(status, error);
        else if (isApiError(error, 'unauthorized')) {
          setFailure(t('kasl.member.login.otherFailed'));
          setStale(isUnknownCredential(error));
        } else setFailure(passkeyFailure(error, t));
      })
      .finally(() => {
        setBusy(false);
      });
  };
  return (
    <div className={classNames.section} data-kasl-member-login-extras="">
      {supported && (
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              run(async () => {
                await onLoggedIn(await api.loginWithPasskey(keepLogin));
              });
            }}
          >
            {t('kasl.member.passkey.login')}
          </button>
        </p>
      )}
      {/* 휴대폰 패스키로 PC에서 로그인하는 방법(블루투스·QR)은 드물게 찾는 설명이라 (?)로 접는다 */}
      {supported && (
        <HelpParagraph
          className={classNames.help}
          subject={t('kasl.member.passkey.loginHelp.subject')}
          moreHelp={t('kasl.member.passkey.loginHelp')}
        >
          {t('kasl.member.passkey.loginHelp.short')}
        </HelpParagraph>
      )}
      {social.length > 0 && (
        <p className={classNames.actions}>
          {social.map((provider) => (
            <button
              key={provider}
              type="button"
              className={classNames.secondaryButton}
              aria-disabled={busy ? true : undefined}
              onClick={() => {
                run(async () => {
                  const { authorizationUrl } = await api.startSocialLogin(provider, keepLogin);
                  goToProvider(authorizationUrl, {
                    purpose: 'login',
                    next: safeNext(params.get('next')),
                  });
                });
              }}
            >
              {t('kasl.member.social.loginWith', {
                provider: options.socialLabels?.[provider] ?? provider,
              })}
            </button>
          ))}
        </p>
      )}
      <p role="alert" className={failure === '' ? undefined : classNames.alert}>
        {failure !== '' ? <ToneIcon tone="danger" /> : null}
        {failure}
      </p>
      {failure !== '' && stale && (
        // 사이트에는 늘 관리자가 있으므로 "관리자용 패스키를 고르셨다면" 문장을 늘 보인다
        <StalePasskeyHelp
          screen="member"
          otherScreen
          classNames={{
            title: classNames.sectionTitle,
            text: classNames.help,
            list: classNames.list,
          }}
        />
      )}
    </div>
  );
}

/**
 * 소셜 제공자가 돌려보내는 화면 (`/member/social/callback/:provider?code&state`).
 * 로그인이면 연결된 회원으로 로그인하고(없으면 계정을 만들지 않고 알린다), 계정 연결이면 로그인한 회원에 연결한다.
 * 어느 쪽이었는지는 떠나기 전에 이 브라우저에 적어 둔 값으로 안다. code는 한 번만 보낸다.
 */
export function SocialCallbackPage(context: PageContext) {
  const { api, options, classNames } = context;
  const { loading: Loading } = options;
  const t = useMemberT();
  const to = useLocalePath();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const provider = useParams()['provider'] ?? '';
  const [params] = useSearchParams();
  const code = params.get('code');
  const state = params.get('state');
  const [outcome, setOutcome] = useState<
    | { kind: 'working' }
    | { kind: 'linked' }
    | { kind: 'failed'; error: unknown }
    // 2단계 로그인을 사용하는 회원: 두 번째 확인을 기다린다. 끝나 버렸으면(시간이 지남, 잠김) 그 까닭
    | { kind: 'two-step'; methods: string[] }
    | { kind: 'ended'; reason: string }
  >({ kind: 'working' });
  // 정지된 회원의 화면(탈퇴·자기 글 삭제)을 열었는지
  const [selfService, setSelfService] = useState(false);
  const sent = useRef(false);
  // 로그인한 뒤 돌아갈 주소. 두 번째 확인을 거치는 동안에도 잊지 않는다
  const nextRef = useRef<string | null>(null);
  const entered = useCallback(
    async (me: MemberMe) => {
      setMemberHint(true);
      queryClient.setQueryData(apiKey(MEMBER_ME_URL), { me, receivedAt: Date.now() });
      // 바뀐 약관에 동의하기 전에는 보던 회원 화면을 쓸 수 없다: 동의할 수 있는 내 정보로 간다
      await navigate(
        me.terms.agreementRequired
          ? to(MEMBER_ME_PATH)
          : (nextRef.current ?? to(options.afterLogin ?? MEMBER_ME_PATH)),
        { replace: true },
      );
    },
    [navigate, options.afterLogin, queryClient, to],
  );

  useEffect(() => {
    if (sent.current || code === null || state === null) return;
    sent.current = true;
    const pending = recallSocial();
    if (pending.purpose === 'link') {
      api.linkSocial(provider, code, state).then(
        (linked) => {
          queryClient.setQueryData(apiKey(MEMBER_SOCIAL_URL), linked);
          setOutcome({ kind: 'linked' });
        },
        (error: unknown) => {
          setOutcome({ kind: 'failed', error });
        },
      );
      return;
    }
    nextRef.current = pending.next;
    api.socialLogin(provider, code, state).then(
      (me) => {
        void entered(me);
      },
      (error: unknown) => {
        const methods = twoStepMethodsOf(error);
        setOutcome(methods === null ? { kind: 'failed', error } : { kind: 'two-step', methods });
      },
    );
  }, [api, code, state, provider, queryClient, entered]);

  const title = t('kasl.member.socialCallback.title');
  const login = (
    <Link to={to(MEMBER_LOGIN_PATH)} className={classNames.link}>
      {t('kasl.member.login.title')}
    </Link>
  );
  const me = (
    // 연결의 결과와 연결한 계정은 "로그인과 보안" 탭에 있다
    <Link to={to(memberMeTabPath('security'))} className={classNames.link}>
      {t('kasl.member.me.title')}
    </Link>
  );
  let content: ReactNode;
  if (code === null || state === null) {
    content = (
      <>
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.member.socialCallback.invalid')}
        </p>
        <p className={classNames.actions}>{login}</p>
      </>
    );
  } else if (outcome.kind === 'working') {
    content = <Loading />;
  } else if (outcome.kind === 'two-step') {
    return (
      <TwoStepLogin
        context={context}
        waiting={{ firstStep: 'social', methods: outcome.methods, emailCode: null }}
        onLoggedIn={entered}
        onInactive={(_, error) => {
          setOutcome({ kind: 'failed', error });
        }}
        onEnded={(reason) => {
          if (reason === null) void navigate(to(MEMBER_LOGIN_PATH), { replace: true });
          else setOutcome({ kind: 'ended', reason });
        }}
      />
    );
  } else if (outcome.kind === 'ended') {
    content = (
      <>
        <p role="alert" className={classNames.alert} data-kasl-member-result="">
          <ToneIcon tone="danger" />
          {outcome.reason}
        </p>
        <p className={classNames.actions}>{login}</p>
      </>
    );
  } else if (outcome.kind === 'linked') {
    content = (
      <Result classNames={classNames} actions={me}>
        {t('kasl.member.socialCallback.linked')}
      </Result>
    );
  } else {
    const { error } = outcome;
    const inactive = inactiveStatusOf(error);
    const suspended = suspendedLoginOf(error);
    if (selfService) return <SuspendedSelfService context={context} />;
    const message = hasProblemCode(error, 'social-not-linked') ? (
      t('kasl.member.socialCallback.notLinked')
    ) : hasProblemCode(error, 'social-already-linked') ? (
      t('kasl.member.socialCallback.alreadyLinked')
    ) : inactive !== null ? (
      <InactiveReason status={inactive} suspended={suspended} />
    ) : isApiError(error, 'validation') || isApiError(error, 'not-found') ? (
      t('kasl.member.socialCallback.invalid')
    ) : (
      describeFailure(error, t)
    );
    content = (
      <>
        <div role="alert" className={classNames.alert} data-kasl-member-result="">
          <ToneIcon tone="danger" />
          <div className={NOTICE_BODY_CLASS}>{message}</div>
        </div>
        {suspended?.selfService === true && (
          <SuspendedOpenButton
            classNames={classNames}
            onOpen={() => {
              setSelfService(true);
            }}
          />
        )}
        <p className={classNames.actions}>
          {login} {hasProblemCode(error, 'social-already-linked') && me}
        </p>
      </>
    );
  }
  return (
    <Frame name="social-callback" title={title} classNames={classNames}>
      {content}
    </Frame>
  );
}

/* ---------- 내 정보의 구역: 패스키, 소셜 계정 연결, 본인인증 ---------- */

interface SectionProps extends PageContext {
  /** 결과를 알림 영역으로 알리고 이 구역에 보이게 한다(`status`로 돌아온다) */
  notify: (message: string) => void;
  /** 이 구역에서 마지막으로 한 일의 결과 */
  status?: string | undefined;
}

/** 내 정보의 구역 하나. 다른 파일의 구역(2단계 로그인)도 쓴다 */
export function SubSection({
  title,
  classNames,
  headingRef,
  status,
  statusFirst = false,
  children,
}: {
  title: string;
  classNames: MemberClassNames;
  headingRef?: RefObject<HTMLHeadingElement | null>;
  /** 마지막으로 한 일의 결과. 구역의 끝에 보인다 */
  status?: string | undefined;
  /** 결과를 제목 바로 아래에 보인다: 누른 줄이 사라져 초점이 제목으로 옮겨 간 일의 결과다 */
  statusFirst?: boolean;
  children: ReactNode;
}) {
  const id = useId();
  const result =
    status === undefined ? null : <SectionStatus message={status} classNames={classNames} />;
  return (
    <section aria-labelledby={id} className={classNames.section}>
      <h2 ref={headingRef} id={id} className={classNames.sectionTitle}>
        {title}
      </h2>
      {statusFirst && result}
      {children}
      {!statusFirst && result}
    </section>
  );
}

/**
 * 패스키 이름의 기본값: 이 기기의 운영체제와 브라우저 이름(예: "Windows Chrome"). 입력란에 미리 채워 두고 회원이 알아보기
 * 쉬운 이름으로 바꿀 수 있다. 알 수 없으면 "내 기기" 같은 일반 이름이다.
 */
export function defaultPasskeyName(userAgent: string, fallback: string): string {
  const os = /iPhone/.test(userAgent)
    ? 'iPhone'
    : /iPad/.test(userAgent)
      ? 'iPad'
      : /Android/.test(userAgent)
        ? 'Android'
        : /Windows/.test(userAgent)
          ? 'Windows'
          : /Mac OS X|Macintosh/.test(userAgent)
            ? 'Mac'
            : /CrOS/.test(userAgent)
              ? 'ChromeOS'
              : /Linux/.test(userAgent)
                ? 'Linux'
                : '';
  const browser = /Edg\//.test(userAgent)
    ? 'Edge'
    : /SamsungBrowser/.test(userAgent)
      ? 'Samsung Internet'
      : /Whale\//.test(userAgent)
        ? 'Whale'
        : /Firefox\//.test(userAgent)
          ? 'Firefox'
          : /Chrome\//.test(userAgent)
            ? 'Chrome'
            : /Safari\//.test(userAgent)
              ? 'Safari'
              : '';
  const name = [os, browser].filter((part) => part !== '').join(' ');
  return name === '' ? fallback : name;
}

/**
 * 패스키 (선택): 등록하면 비밀번호 없이 로그인한다. 등록은 지금 비밀번호를 다시 받고, 회원마다 5개까지다.
 * 지워도 비밀번호 로그인은 그대로다.
 */
export function PasskeySection({
  api,
  classNames,
  me,
  notify,
  status,
}: SectionProps & { me: MemberMe }) {
  const t = useMemberT();
  const locale = useLocale();
  const supported = usePasskeySupport();
  const queryClient = useQueryClient();
  const passkeys = useQuery({
    queryKey: apiKey(MEMBER_PASSKEYS_URL),
    queryFn: () => api.passkeys(),
  });
  const [error, setError] = useState<unknown>(null);
  // 지울 패스키: 확인 단계를 거친다 (WCAG 3.3.4). 지운 패스키는 되살릴 수 없다
  const [removing, setRemoving] = useState<{ id: number; name: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const [headingRef, focusHeading] = useHeadingFocus();
  // 마지막 결과가 삭제면 초점이 제목에 있어 결과도 그 아래에, 등록이면 누른 버튼이 있는 구역의 끝에 보인다
  const [deleted, setDeleted] = useState(false);
  const [failure, setFailure] = useState('');
  const [initialName] = useState(() =>
    defaultPasskeyName(
      typeof navigator === 'undefined' ? '' : navigator.userAgent,
      t('kasl.member.passkey.name.fallback'),
    ),
  );
  // 2단계 로그인을 켠 회원은 지금 이메일의 코드나 이미 등록한 패스키로 한 번 더 확인한 뒤에 등록한다
  const secondCheck = me.twoStep.enabled;
  const checkByPasskey = secondCheck && supported && (passkeys.data?.length ?? 0) > 0;
  const method = useRef<SecondCheckMethod>('email-code');
  const { resending, setResending, focusOnResend } = useResending();
  const [checking, setChecking] = useState<(CodeSent & { name: string }) | null>(null);
  // 확인을 마치고 받은 등록 옵션. 새 패스키를 만드는 창은 버튼을 한 번 더 눌러 연다: 코드 확인이나 앞의 패스키 창에 이어 바로
  // 열면 막는 브라우저가 있고, 창을 닫았을 때 확인부터 다시 하지 않아도 된다
  const [ready, setReady] = useState<{ name: string; publicKey: PublicKeyOptionsJson } | null>(
    null,
  );
  const readyHeading = useRef<HTMLHeadingElement>(null);
  useLayoutEffect(() => {
    if (ready !== null) readyHeading.current?.focus();
  }, [ready]);
  const prepare = async (identity: MemberIdentityProof, name: string) => {
    const publicKey = await api.passkeyRegistration(identity);
    setChecking(null);
    setReady({ name, publicKey });
  };
  const registered = (updated: MemberPasskey[]) => {
    queryClient.setQueryData(apiKey(MEMBER_PASSKEYS_URL), updated);
    form.reset();
    setDeleted(false);
    notify(t('kasl.member.passkey.registered'));
  };
  const form = useForm({
    initialValues: { currentPassword: '', name: initialName },
    confirmOnly: ['currentPassword'],
    validate: (values) =>
      values.name.trim() === ''
        ? { name: t('kasl.member.passkey.name.required') }
        : values.currentPassword === ''
          ? { currentPassword: t('kasl.member.error.currentPasswordRequired') }
          : {},
    onSubmit: async (values) => {
      setFailure('');
      const { currentPassword } = values;
      const name = values.name.trim();
      try {
        if (!secondCheck) {
          registered(
            await api.createPasskey(await api.passkeyRegistration({ currentPassword }), name),
          );
        } else if (checkByPasskey && method.current === 'passkey') {
          await prepare(await api.signSecondCheck(currentPassword, 'PASSKEY_REGISTER'), name);
          form.reset({ currentPassword: '', name });
        } else {
          await api.requestSecondCheck(currentPassword, 'PASSKEY_REGISTER');
          setChecking({ name, ...codeSent(resending) });
          setResending(false);
          form.reset({ currentPassword: '', name });
        }
      } catch (reason) {
        // 비밀번호와 이름은 칸에, 칸이 없는 것(패스키 자체의 검증)은 폼 끝에 보인다
        const errors = fieldErrorsFromApi<{ currentPassword: string; name: string }>(reason);
        if (errors !== undefined) return errors;
        // 패스키 창을 닫았거나 검증에 실패했다: 입력은 그대로 두고 까닭을 알린다
        setFailure(passkeyFailure(reason, t));
      }
      return undefined;
    },
  });
  const cancelRegistration = () => {
    setChecking(null);
    setReady(null);
    setFailure('');
    setDeleted(true);
    notify(t('kasl.member.passkey.cancelled'));
    focusHeading();
  };
  const createReady = () => {
    if (ready === null || busy) return;
    setBusy(true);
    setFailure('');
    api.createPasskey(ready.publicKey, ready.name).then(
      (updated) => {
        setBusy(false);
        setReady(null);
        registered(updated);
        setDeleted(true);
        focusHeading();
      },
      (reason: unknown) => {
        setBusy(false);
        setFailure(passkeyFailure(reason, t));
        // 창을 닫은 것이면 같은 옵션으로 다시 할 수 있다. 서버가 거절했으면 확인부터 다시 한다
        if (!(reason instanceof WebAuthnError)) setReady(null);
      },
    );
  };
  const password = form.field('currentPassword');
  // 확인을 마쳤거나 코드를 받아 놓고 떠나면 처음부터 다시 해야 한다
  useReportUnsaved(form.changed || checking !== null || ready !== null);
  const list = passkeys.data ?? [];
  return (
    <SubSection
      title={t('kasl.member.passkey.title')}
      classNames={classNames}
      headingRef={headingRef}
      status={status}
      statusFirst={deleted}
    >
      <HelpParagraph
        className={classNames.help}
        subject={t('kasl.member.passkey.title')}
        moreHelp={t('kasl.member.passkey.bluetooth')}
      >
        {t('kasl.member.passkey.lead')}
      </HelpParagraph>
      {passkeys.data !== undefined && list.length === 0 && <p>{t('kasl.member.passkey.none')}</p>}
      {list.length > 0 && (
        <ul className={classNames.list}>
          {list.map((passkey) => (
            <li key={passkey.id}>
              <span>
                {t('kasl.member.passkey.item', {
                  name: passkey.name,
                  date: formatDate(passkey.createdAt, locale),
                })}
              </span>{' '}
              <button
                type="button"
                className={classNames.secondaryButton}
                onClick={() => {
                  setError(null);
                  setRemoving({ id: passkey.id, name: passkey.name });
                }}
              >
                {t('kasl.member.passkey.delete', { name: passkey.name })}
              </button>
            </li>
          ))}
        </ul>
      )}
      <FailureAlert error={removing === null ? error : null} classNames={classNames} />
      <ConfirmStep
        open={removing !== null}
        title={t('kasl.member.passkey.deleteConfirm.title', { name: removing?.name ?? '' })}
        body={t('kasl.member.passkey.deleteConfirm.body')}
        confirmLabel={t('kasl.member.passkey.delete', { name: removing?.name ?? '' })}
        danger
        busy={busy}
        error={removing === null ? null : error}
        onConfirm={() => {
          if (removing === null) return;
          const target = removing;
          setBusy(true);
          api.deletePasskey(target.id).then(
            () => {
              setBusy(false);
              setRemoving(null);
              queryClient.setQueryData(
                apiKey(MEMBER_PASSKEYS_URL),
                list.filter((item) => item.id !== target.id),
              );
              setDeleted(true);
              notify(t('kasl.member.passkey.deleted', { name: target.name }));
              // 연 버튼(지운 패스키의 줄)이 사라졌으므로 초점을 이 구역의 제목으로 옮긴다
              focusHeading();
            },
            (failure: unknown) => {
              setBusy(false);
              setError(failure);
            },
          );
        }}
        onCancel={() => {
          setError(null);
          setRemoving(null);
        }}
        classNames={classNames}
      />
      {supported && checking !== null ? (
        <SecondCheckCode
          api={api}
          action="PASSKEY_REGISTER"
          email={me.email}
          sent={checking}
          classNames={classNames}
          heading={t('kasl.member.passkey.checkStep')}
          submitLabel={t('kasl.member.passkey.checkSubmit')}
          onVerify={(code) => prepare({ code }, checking.name)}
          onRestart={() => {
            setResending(true);
            setChecking(null);
          }}
          onCancel={cancelRegistration}
        />
      ) : supported && ready !== null ? (
        <>
          <h3 ref={readyHeading} tabIndex={-1}>
            {t('kasl.member.passkey.readyStep')}
          </h3>
          <p>{t('kasl.member.passkey.readyLead', { name: ready.name })}</p>
          <PasskeyFailureAlert failure={failure} classNames={classNames} />
          <p className={classNames.actions}>
            <button
              type="button"
              className={classNames.button}
              aria-disabled={busy ? true : undefined}
              onClick={createReady}
            >
              {t('kasl.member.passkey.register')}
            </button>{' '}
            <button
              type="button"
              className={classNames.secondaryButton}
              onClick={cancelRegistration}
            >
              {t('kasl.member.twoStep.cancel')}
            </button>
          </p>
        </>
      ) : supported ? (
        <>
          {secondCheck && (
            <SecondCheckHelp email={me.email} subject={t('kasl.member.secondCheck.passkey')} />
          )}
          <FormDisclosure
            label={t('kasl.member.passkey.open')}
            classNames={classNames}
            open={resending}
          >
            <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
              <TextRow
                label={t('kasl.member.passkey.name')}
                help={t('kasl.member.passkey.name.help')}
                autoComplete="off"
                maxLength={50}
                {...form.field('name')}
                classNames={classNames}
              />
              <PasswordRow
                label={t('kasl.member.field.currentPassword')}
                autoComplete="current-password"
                {...password}
                inputRef={focusOnResend(password.inputRef)}
                help={
                  secondCheck
                    ? t(
                        checkByPasskey
                          ? 'kasl.member.secondCheck.passwordHelp'
                          : 'kasl.member.twoStep.passwordHelp',
                        { email: me.email },
                      )
                    : undefined
                }
                classNames={classNames}
              />
              <FailureAlert error={form.submitError} classNames={classNames} />
              {secondCheck ? (
                <SecondCheckButtons
                  passkey={checkByPasskey}
                  resending={resending}
                  method={method}
                  classNames={classNames}
                />
              ) : (
                <p className={classNames.actions}>
                  <button type="submit" className={classNames.secondaryButton}>
                    {t('kasl.member.passkey.register')}
                  </button>
                </p>
              )}
            </form>
          </FormDisclosure>
          <PasskeyFailureAlert failure={failure} classNames={classNames} />
        </>
      ) : (
        <p className={classNames.help}>{t('kasl.member.passkey.unsupported')}</p>
      )}
    </SubSection>
  );
}

/**
 * 내 개인정보의 제3자 제공 현황과 추가로 이용한 목적 (개인정보 보호법 제35조, 시행령 제41조 ①). 제공 기록·대장에 적은
 * 것 가운데 운영자가 본인에게 보이기로 고른 것만 서버가 준다(숨긴 것은 건수도 오지 않는다). 제3자 제공은 "제3자 제공 현황"(4호)에,
 * 목적 외 이용은 "수집·이용의 목적"(2호)의 "추가로 이용한 목적"에 나눠 보인다. 사이트가 열람 안내 문구를 누구에게나 보이기로 골랐으면 함께 보인다.
 */
export function AccessInfoSection({ api, classNames }: PageContext) {
  const t = useMemberT();
  const locale = useLocale();
  const to = useLocalePath();
  const info = useQuery({
    queryKey: apiKey(MEMBER_ACCESS_INFO_URL),
    queryFn: () => api.accessInfo(),
  });
  const notice = info.data?.accessResponseNotice ?? null;
  const provisions = info.data?.provisions ?? [];
  const additionalUses = info.data?.additionalUses ?? [];
  const day = (value: string | null) =>
    value === null ? t('kasl.member.accessInfo.dateUnknown') : formatDate(value, locale);
  return (
    <SubSection title={t('kasl.member.accessInfo.title')} classNames={classNames}>
      <p className={classNames.help}>{t('kasl.member.accessInfo.lead')}</p>
      <p>
        <Link to={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
          {t('kasl.member.accessInfo.requestLink')}
        </Link>
      </p>
      {info.isError && <FailureAlert error={info.error} classNames={classNames} />}
      {info.data !== undefined && (
        <>
          <h3 className={classNames.label}>{t('kasl.member.accessInfo.thirdParty')}</h3>
          {provisions.length === 0 ? (
            <p>{t('kasl.member.accessInfo.none')}</p>
          ) : (
            <ul className={classNames.list} data-kasl-member-provisions="">
              {provisions.map((provision, index) => (
                <li key={`${provision.providedOn ?? ''}-${String(index)}`}>
                  {t('kasl.member.accessInfo.item', {
                    on: day(provision.providedOn),
                    recipient: provision.recipient,
                    items: provision.items,
                    purpose: provision.purpose,
                    basis: memberBasisText(t, provision.basisArticle, provision.basisItem),
                  })}
                </li>
              ))}
            </ul>
          )}
          <ContinuousLines lines={info.data.continuous} classNames={classNames} locale={locale} />
          <h3 className={classNames.label}>{t('kasl.member.accessInfo.additionalUses')}</h3>
          <p className={classNames.help}>{t('kasl.member.accessInfo.additionalUses.lead')}</p>
          {additionalUses.length === 0 ? (
            <p>{t('kasl.member.accessInfo.additionalUses.none')}</p>
          ) : (
            <ul className={classNames.list} data-kasl-member-additional-uses="">
              {additionalUses.map((use, index) => (
                <li key={`${use.providedOn ?? ''}-${String(index)}`}>
                  {t('kasl.member.accessInfo.additionalUse', {
                    on: day(use.providedOn),
                    recipient: use.recipient,
                    items: use.items,
                    purpose: use.purpose,
                    basis: memberBasisText(t, use.basisArticle, use.basisItem),
                  })}
                </li>
              ))}
            </ul>
          )}
        </>
      )}
      {notice !== null && (
        <p className={classNames.help} data-kasl-member-access-notice="">
          {notice}
        </p>
      )}
    </SubSection>
  );
}

/**
 * 개인정보 이용·제공 내역 통지 (개인정보 보호법 제20조의2, 시행령 제15조의3 제2항 제1호). 기관이 관리자 화면에서
 * 알릴 의무가 있다고 답했을 때만 보인다. 회원은 해마다 받는 통지를 받지 않겠다고 밝히거나 다시 받겠다고 할 수 있고, 밝힌 시각이 남는다.
 */
export function UsageNoticeSection({ api, classNames, notify, status }: SectionProps) {
  const t = useMemberT();
  const locale = useLocale();
  const queryClient = useQueryClient();
  const state = useQuery({
    queryKey: apiKey(MEMBER_USAGE_NOTICE_URL),
    queryFn: () => api.usageNotice(),
  });
  const [error, setError] = useState<unknown>(null);
  if (state.data?.applies !== true) return null;
  const refusedAt = state.data.refusedAt ?? null;
  return (
    <SubSection title={t('kasl.member.usageNotice.title')} classNames={classNames} status={status}>
      <p className={classNames.help}>{t('kasl.member.usageNotice.lead')}</p>
      <p data-kasl-member-usage-notice="">
        {refusedAt === null
          ? t('kasl.member.usageNotice.receiving')
          : t('kasl.member.usageNotice.refused', { at: formatDateTime(refusedAt, locale) })}
      </p>
      <FailureAlert error={error} classNames={classNames} />
      <p className={classNames.actions}>
        <button
          type="button"
          className={classNames.secondaryButton}
          onClick={() => {
            setError(null);
            api.chooseUsageNotice(refusedAt === null).then((next) => {
              queryClient.setQueryData(apiKey(MEMBER_USAGE_NOTICE_URL), next);
              notify(
                t(
                  next.refusedAt === null
                    ? 'kasl.member.usageNotice.accepted'
                    : 'kasl.member.usageNotice.refusedDone',
                ),
              );
            }, setError);
          }}
        >
          {t(
            refusedAt === null
              ? 'kasl.member.usageNotice.refuse'
              : 'kasl.member.usageNotice.accept',
          )}
        </button>
      </p>
    </SubSection>
  );
}

/**
 * "로그인 유지"를 켠 기기: 브라우저·운영체제의 이름, 켠 시각, 마지막으로 쓴 시각. IP는 보이지 않는다.
 * 기기마다 [로그아웃], 모두를 한 번에 [모두 로그아웃]. 로그아웃한 기기는 로그인도 끝나고 다음에 다시 로그인해야 한다.
 * 이 브라우저의 것을 로그아웃해도 지금 로그인은 남는다(창을 닫으면 끝난다).
 */
export function DeviceSection({ api, classNames, notify, status }: SectionProps) {
  const t = useMemberT();
  const locale = useLocale();
  const queryClient = useQueryClient();
  const devices = useQuery({
    queryKey: apiKey(MEMBER_DEVICES_URL),
    queryFn: () => api.devices(),
  });
  const [error, setError] = useState<unknown>(null);
  // 로그아웃하면 누른 버튼의 줄이 사라지므로 초점을 이 구역의 제목으로 옮긴다
  const [headingRef, focusHeading] = useHeadingFocus();
  const list = devices.data ?? [];
  // 이 기기의 로그인 유지가 끊기면 세션의 값(`keepLogin`)도 바뀐다: 만료 경고가 다시 켜지게 내 정보를 다시 읽는다
  const refreshMe = () => queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_ME_URL) });
  return (
    <SubSection
      title={t('kasl.member.devices.title')}
      classNames={classNames}
      headingRef={headingRef}
      status={status}
      statusFirst
    >
      <p className={classNames.help}>{t('kasl.member.devices.lead')}</p>
      {devices.data !== undefined && list.length === 0 && <p>{t('kasl.member.devices.none')}</p>}
      {list.length > 0 && (
        <ul className={classNames.list} data-kasl-member-devices="">
          {list.map((device) => {
            const name = device.label ?? t('kasl.member.devices.unknown');
            return (
              <li key={device.id}>
                <span>
                  {t('kasl.member.devices.item', {
                    name,
                    created: formatDateTime(device.createdAt, locale),
                    used: formatDateTime(device.lastUsedAt, locale),
                  })}
                  {device.current && ` ${t('kasl.member.devices.current')}`}
                </span>{' '}
                <button
                  type="button"
                  className={classNames.secondaryButton}
                  onClick={() => {
                    setError(null);
                    api.endDevice(device.id).then(() => {
                      queryClient.setQueryData(
                        apiKey(MEMBER_DEVICES_URL),
                        list.filter((item) => item.id !== device.id),
                      );
                      notify(t('kasl.member.devices.ended', { name }));
                      focusHeading();
                      if (device.current) void refreshMe();
                    }, setError);
                  }}
                >
                  {t('kasl.member.devices.end', { name })}
                </button>
              </li>
            );
          })}
        </ul>
      )}
      <FailureAlert error={error} classNames={classNames} />
      {list.length > 0 && (
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            onClick={() => {
              setError(null);
              api.endAllDevices().then(() => {
                queryClient.setQueryData(apiKey(MEMBER_DEVICES_URL), []);
                notify(t('kasl.member.devices.endedAll'));
                focusHeading();
                void refreshMe();
              }, setError);
            }}
          >
            {t('kasl.member.devices.endAll')}
          </button>
        </p>
      )}
    </SubSection>
  );
}

/**
 * 소셜 계정 연결. 소셜 로그인을 켠 사이트에서만 보인다. 연결은 로그인한 회원이 직접 한다
 * (같은 이메일이어도 저절로 잇지 않는다). **연결을 시작하려면 지금 비밀번호를 다시 넣는다**: 켜 둔 세션만으로
 * 남의 소셜 계정을 붙이지 못하게 한다. 연결·해제는 서버가 본인에게 메일로 알린다.
 */
export function SocialSection({ api, options, classNames, notify, status }: SectionProps) {
  const t = useMemberT();
  const locale = useLocale();
  const queryClient = useQueryClient();
  const { pathname } = useLocation();
  const social = useQuery({
    queryKey: apiKey(MEMBER_SOCIAL_URL),
    queryFn: () => api.social(),
  });
  const [error, setError] = useState<unknown>(null);
  // 연결을 끊을 공급자: 확인 단계를 거친다 (WCAG 3.3.4). 끊은 뒤에 그 계정으로 로그인하려면 다시 연결해야 한다
  const [unlinking, setUnlinking] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [headingRef, focusHeading] = useHeadingFocus();
  /** 누른 [연결하기]의 제공자. 폼을 보낼 때 읽는다 */
  const chosen = useRef('');
  const form = useForm({
    initialValues: { currentPassword: '' },
    validate: (values) =>
      values.currentPassword === ''
        ? { currentPassword: t('kasl.member.error.currentPasswordRequired') }
        : {},
    onSubmit: (values) =>
      fieldErrors(async () => {
        const { authorizationUrl } = await api.startSocialLink(
          chosen.current,
          values.currentPassword,
        );
        goToProvider(authorizationUrl, { purpose: 'link', next: pathname });
      }),
  });
  if (social.data === undefined || social.data.providers.length === 0) return null;
  const { providers, links } = social.data;
  const label = (provider: string) => options.socialLabels?.[provider] ?? provider;
  const unlinked = providers.filter(
    (provider) => !links.some((item) => item.provider === provider),
  );
  return (
    <SubSection
      title={t('kasl.member.social.title')}
      classNames={classNames}
      headingRef={headingRef}
      status={status}
      statusFirst
    >
      <p className={classNames.help}>{t('kasl.member.social.lead')}</p>
      <ul className={classNames.list}>
        {providers.map((provider) => {
          const link = links.find((item) => item.provider === provider);
          return (
            <li key={provider}>
              <span>
                {link === undefined
                  ? t('kasl.member.social.notLinked', { provider: label(provider) })
                  : t('kasl.member.social.linked', {
                      provider: label(provider),
                      date: formatDate(link.linkedAt, locale),
                    })}
              </span>{' '}
              {link !== undefined && (
                <button
                  type="button"
                  className={classNames.secondaryButton}
                  onClick={() => {
                    setError(null);
                    setUnlinking(provider);
                  }}
                >
                  {t('kasl.member.social.unlink', { provider: label(provider) })}
                </button>
              )}
            </li>
          );
        })}
      </ul>
      <FailureAlert error={unlinking === null ? error : null} classNames={classNames} />
      <ConfirmStep
        open={unlinking !== null}
        title={t('kasl.member.social.unlinkConfirm.title', { provider: label(unlinking ?? '') })}
        body={t('kasl.member.social.unlinkConfirm.body', { provider: label(unlinking ?? '') })}
        confirmLabel={t('kasl.member.social.unlink', { provider: label(unlinking ?? '') })}
        busy={busy}
        error={unlinking === null ? null : error}
        onConfirm={() => {
          if (unlinking === null) return;
          const provider = unlinking;
          setBusy(true);
          api.unlinkSocial(provider).then(
            () => {
              setBusy(false);
              setUnlinking(null);
              queryClient.setQueryData(apiKey(MEMBER_SOCIAL_URL), {
                providers,
                links: links.filter((item) => item.provider !== provider),
              });
              notify(t('kasl.member.social.unlinked', { provider: label(provider) }));
              focusHeading();
            },
            (failure: unknown) => {
              setBusy(false);
              setError(failure);
            },
          );
        }}
        onCancel={() => {
          setError(null);
          setUnlinking(null);
        }}
        classNames={classNames}
      />
      {unlinked.length > 0 && (
        <FormDisclosure label={t('kasl.member.social.open')} classNames={classNames}>
          <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
            <PasswordRow
              label={t('kasl.member.field.currentPassword')}
              help={t('kasl.member.social.passwordHelp')}
              autoComplete="current-password"
              {...form.field('currentPassword')}
              classNames={classNames}
            />
            <FailureAlert error={form.submitError} classNames={classNames} />
            <p className={classNames.actions}>
              {unlinked.map((provider) => (
                <button
                  key={provider}
                  type="submit"
                  className={classNames.secondaryButton}
                  onClick={() => {
                    chosen.current = provider;
                  }}
                >
                  {t('kasl.member.social.link', { provider: label(provider) })}
                </button>
              ))}
            </p>
          </form>
        </FormDisclosure>
      )}
    </SubSection>
  );
}

/**
 * 본인인증. 업체를 등록한 사이트에서만 보인다. 업체의 인증 창을 여는 일은 사이트의 몫이라
 * (`MemberOptions.verifyIdentity`) 그 함수가 없으면 상태만 보인다. 업체가 돌려준 값은 풀지 않고 서버로 보낸다.
 *
 * 누를 때마다 서버에 **요청을 새로 시작한다**(`identity/start`): 결과는 그 요청에 묶여 10분 안에 한 번만 받는다.
 * 기한이 지났거나(400 `request`) 검증에 실패하면(400 `response`) 다시 누르는 것이 곧 시작부터 다시 하는 것이다.
 */
export function IdentitySection({ api, options, classNames, notify, status }: SectionProps) {
  const t = useMemberT();
  const locale = useLocale();
  const queryClient = useQueryClient();
  const identity = useQuery({
    queryKey: apiKey(MEMBER_IDENTITY_URL),
    queryFn: () => api.identity(),
  });
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState('');
  // 인증 창을 닫거나 취소했는지. 오류가 아니므로 상태 글로 알린다
  const [cancelled, setCancelled] = useState(false);
  if (identity.data === undefined || identity.data.providers.length === 0) return null;
  const { providers, identity: verified } = identity.data;
  const start = options.verifyIdentity;
  const verify = (provider: string) => {
    if (busy || start === undefined) return;
    setBusy(true);
    setFailure('');
    setCancelled(false);
    api
      .startIdentity(provider)
      .then((started) => start(started))
      .then((response) => (response === null ? null : api.verifyIdentity(provider, response)))
      .then(
        (next) => {
          if (next === null) {
            setCancelled(true);
            return;
          }
          queryClient.setQueryData(apiKey(MEMBER_IDENTITY_URL), next);
          notify(t('kasl.member.identity.done'));
        },
        (error: unknown) => {
          setFailure(
            hasProblemCode(error, 'identity-duplicate')
              ? t('kasl.member.identity.duplicate')
              : isApiError(error, 'validation')
                ? t(
                    error.fieldErrors[0]?.field === 'request'
                      ? 'kasl.member.identity.expired'
                      : 'kasl.member.identity.failed',
                  )
                : describeFailure(error, t),
          );
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };
  return (
    <SubSection title={t('kasl.member.identity.title')} classNames={classNames} status={status}>
      <p data-kasl-member-identity="">
        {verified === null
          ? t('kasl.member.identity.none')
          : [
              t('kasl.member.identity.verified', { date: formatDate(verified.verifiedAt, locale) }),
              ...(verified.adult ? [t('kasl.member.identity.adult')] : []),
              ...(verified.name === null
                ? []
                : [t('kasl.member.identity.name', { name: verified.name })]),
            ].join(' ')}
      </p>
      <p role="alert" className={failure === '' ? undefined : classNames.alert}>
        {failure !== '' ? <ToneIcon tone="danger" /> : null}
        {failure}
      </p>
      <p role="status" className={cancelled ? classNames.help : undefined}>
        {cancelled ? t('kasl.member.identity.cancelled') : ''}
      </p>
      {start !== undefined && (
        <p className={classNames.actions}>
          {providers.map((provider) => (
            <button
              key={provider}
              type="button"
              className={classNames.secondaryButton}
              aria-disabled={busy ? true : undefined}
              onClick={() => {
                verify(provider);
              }}
            >
              {t(verified === null ? 'kasl.member.identity.verify' : 'kasl.member.identity.again', {
                provider: identityLabel(options, provider, locale),
              })}
            </button>
          ))}
        </p>
      )}
    </SubSection>
  );
}
