import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import {
  type ReactNode,
  type SyntheticEvent,
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { ProblemCode, hasProblemCode, isApiError } from '../../api/errors.ts';
import type { RecoveryExtension, RecoverySession } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import {
  DEADLINE_NOTICE_BEFORE_MS,
  deadlineStage,
  useDeadlineNow,
} from '../../headless/deadline.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useKaslT, useLocale } from '../../i18n/react.tsx';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { AdminDialog } from '../AdminDialog.tsx';
import { AdminForm, TextField } from '../AdminForm.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { ErrorIcon } from '../icons.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { ACCOUNT_PATH, LOGIN_PATH, useAuth } from './AuthProvider.tsx';
import { describeAuthError } from './errors.ts';
import {
  captureLinkToken,
  clearLinkToken,
  leaveReopenNotice,
  useLinkTokenGeneration,
  wasLinkOpened,
} from './link-token.ts';
import { CodesSavedGate, RecoveryCodeList } from './RecoveryCodeList.tsx';
import { AccountSummary, NextSteps, PasskeyGuide } from './SetupPage.tsx';
import { isWebAuthnSupported } from './webauthn.ts';

const NAME_MAX = 50;
/** 복구 코드의 글자 수(붙임표 제외). 서버의 형식과 같다 */
const CODE_LENGTH = 12;

/** 입력한 복구 코드에서 붙임표와 공백을 뺀다. 서버도 가리지 않지만 길이를 미리 확인하는 데 쓴다 */
export function normalizeRecoveryCode(input: string): string {
  return input.replace(/[\s-]/g, '').toUpperCase();
}

function Failure({ children }: { children: ReactNode }) {
  return (
    <p role="alert" className="text-danger flex items-start gap-1 font-medium">
      <ErrorIcon className="mt-0.5 size-5 shrink-0" />
      {children}
    </p>
  );
}

/**
 * 결과 화면의 제목. 나타나면 초점을 받아 화면 낭독기가 결과를 읽는다.
 * 단계가 바뀔 때마다 새로 그려지도록 쓰는 쪽에서 `key`를 준다(같은 자리의 제목을 다시 쓰면 초점을 옮기지 않는다).
 */
function ResultHeading({ children }: { children: string }) {
  const ref = useRef<HTMLHeadingElement>(null);
  // 결과를 그리는 커밋 안에서 초점을 옮긴다(useLayoutEffect). useEffect는 화면이 보인 뒤에 돌 수 있어, 그 사이에 사용자가
  // 누른 버튼의 초점 이동(예: CodesSavedGate가 체크 칸으로 옮긴 초점)을 늦게 도는 effect가 제목으로 되돌려 버린다
  useLayoutEffect(() => {
    if (ref.current !== null) focusByCode(ref.current);
  }, []);
  return (
    <h2 ref={ref} tabIndex={-1} className="text-xl font-bold">
      {children}
    </h2>
  );
}

/**
 * 복구 코드로 로그인.
 *
 * 주소에 토큰이 없으면 입력 화면(아이디 + 복구 코드)이고, 메일의 확인 링크(`/recovery#<토큰>`)로 열면
 * 새 패스키를 등록하는 화면이다. 복구 코드로는 새 패스키 등록만 할 수 있고, 등록한 뒤 그 패스키로 다시 로그인한다.
 */
export function RecoveryPage() {
  // 메일을 기다리던 이 화면에 확인 링크를 붙여 넣으면 주소의 `#` 뒤만 바뀐다. 그때도 토큰을 읽어 등록 화면으로 바꾼다
  const generation = useLinkTokenGeneration();
  return <Recovery key={generation} />;
}

function Recovery() {
  // 등록을 마치면 기억한 토큰을 버리므로(clearLinkToken) 처음 읽은 값을 이 화면이 쥐고 있는다
  const [token] = useState(captureLinkToken);
  return token === null ? <RecoveryRequest /> : <RecoveryConfirm token={token} />;
}

/**
 * 입력 화면. 계정이 없거나 코드가 틀려도 같은 "메일을 확인하세요"를 보인다(계정이 있는지 드러내지 않는다).
 * 코드는 붙여 넣을 수 있고 붙임표·공백·대소문자를 가리지 않는다 (KWCAG 7.3.3).
 */
function RecoveryRequest() {
  const t = useKaslAdminT();
  const common = useKaslT();
  // 확인 메일의 링크로 연 화면을 새로 고치면 까닭 없이 이 폼이 나온다: 링크를 다시 누르라고 먼저 알린다
  // 표시는 주소창의 경로로 적혀 있다. 라우터의 `useLocation()`은 관리자 주소를 뗀 경로라 맞지 않는다
  const [reopen, setReopen] = useState(() => wasLinkOpened(window.location.pathname));
  useEffect(() => leaveReopenNotice, []);
  const { authApi } = useAuth();
  const [username, setUsername] = useState('');
  const [code, setCode] = useState('');
  const [errors, setErrors] = useState<{
    username?: string | undefined;
    code?: string | undefined;
  }>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const [sent, setSent] = useState(false);
  const usernameRef = useRef<HTMLInputElement>(null);
  const codeRef = useRef<HTMLInputElement>(null);

  const heading = (
    <PageHeading className="text-2xl font-bold">{t('kasl.recovery.title')}</PageHeading>
  );

  if (sent) {
    return (
      <>
        {heading}
        <ResultHeading key="sent">{t('kasl.recovery.sent.title')}</ResultHeading>
        <p>{t('kasl.recovery.sent.body')}</p>
        <p>{t('kasl.recovery.sent.sameBrowser')}</p>
        <p className="text-text-muted">{t('kasl.recovery.sent.noMail')}</p>
        <div className="flex flex-wrap gap-2">
          <Button
            onClick={() => {
              setSent(false);
              setCode('');
            }}
          >
            {t('kasl.recovery.sent.again')}
          </Button>
          <LinkButton to={LOGIN_PATH}>{t('kasl.session.login')}</LinkButton>
        </div>
      </>
    );
  }

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (pending) return;
    const trimmed = username.trim();
    const next: { username?: string; code?: string } = {};
    if (trimmed === '') next.username = t('kasl.recovery.username.required');
    if (code.trim() === '') next.code = t('kasl.recovery.code.required');
    else if (normalizeRecoveryCode(code).length !== CODE_LENGTH) {
      next.code = t('kasl.recovery.code.format');
    }
    setErrors(next);
    setFailure(null);
    if (next.username !== undefined) {
      if (usernameRef.current !== null) focusByCode(usernameRef.current);
      return;
    }
    if (next.code !== undefined) {
      if (codeRef.current !== null) focusByCode(codeRef.current);
      return;
    }
    setPending(true);
    authApi.recoveryRequest(trimmed, code.trim()).then(
      () => {
        setPending(false);
        // 새 메일을 보냈다: 앞 링크를 다시 누르라는 안내는 거둔다
        setReopen(false);
        setSent(true);
      },
      (cause: unknown) => {
        setPending(false);
        const fieldErrors = fieldErrorsFromApi<{ username: string; code: string }>(cause);
        if (fieldErrors !== undefined && (fieldErrors.username ?? fieldErrors.code) !== undefined) {
          setErrors(fieldErrors);
          return;
        }
        setFailure(
          hasProblemCode(cause, ProblemCode.recoveryMailUnavailable)
            ? t('kasl.recovery.mailUnavailable')
            : describeAuthError(cause, t),
        );
      },
    );
  };

  return (
    <>
      {heading}
      {reopen && (
        <div data-kasl-link-reopen="">
          <Notice tone="info">{common('kasl.link.reopen')}</Notice>
        </div>
      )}
      <p>{t('kasl.recovery.guide')}</p>
      <AdminForm onSubmit={submit}>
        <TextField
          label={t('kasl.account.username')}
          required
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          maxLength={64}
          value={username}
          error={errors.username}
          inputRef={usernameRef}
          onChange={(value) => {
            setUsername(value);
            setErrors((current) => ({ ...current, username: undefined }));
          }}
        />
        <TextField
          label={t('kasl.recovery.code.label')}
          help={t('kasl.recovery.code.help')}
          required
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          maxLength={40}
          characterCount={false}
          className="font-mono"
          value={code}
          error={errors.code}
          inputRef={codeRef}
          onChange={(value) => {
            setCode(value);
            setErrors((current) => ({ ...current, code: undefined }));
          }}
        />
        <div className="flex flex-col items-start gap-3">
          <Button type="submit" variant="primary" aria-disabled={pending ? true : undefined}>
            {t('kasl.recovery.request.action')}
          </Button>
          <p role="status">{pending ? t('kasl.recovery.request.pending') : ''}</p>
          {failure !== null && <Failure>{failure}</Failure>}
        </div>
      </AdminForm>
      <section className="border-line flex flex-col items-start gap-2 border-t pt-4">
        <h2 className="text-lg font-bold">{t('kasl.recovery.noCode.title')}</h2>
        <p>{t('kasl.recovery.noCode.body')}</p>
        <LinkButton to={LOGIN_PATH}>{t('kasl.session.login')}</LinkButton>
      </section>
    </>
  );
}

/** 제한 세션의 시계: 끝나는 시각(이 기기의 시계, ms)과 남은 연장 횟수. 서버가 준 남은 초로 잰다 */
export interface RecoveryClock {
  expiresAt: number;
  extensionsLeft: number;
}

export function clockOf(result: RecoverySession | RecoveryExtension): RecoveryClock {
  // 서버의 시각이 아니라 남은 초로 잰다: 이 기기의 시계가 틀려도 남은 시간은 같다
  return {
    expiresAt: Date.now() + result.expiresInSeconds * 1000,
    extensionsLeft: result.extensionsLeft,
  };
}

/**
 * 제한 세션의 남은 시간과 [시간 연장] (KWCAG 6.2.1·WCAG 2.2.1). 인증 코드의 `CodeStep`과 같은 방식이다.
 *
 * - 끝나는 시각과 연장 방법(남은 연장 n번)을 처음부터 글로 보인다. 남은 시간의 글은 알림 영역에 넣지 않는다.
 * - 끝나기 2분 전에 알림 영역으로 예고하고, 1분 전에 경고 대화상자(`alertdialog`)를 띄워 초점을 [시간 연장]으로 옮긴다.
 *   경고는 [닫기]·Esc로 닫을 수 있고 닫아도 연장하지 않는다.
 * - [시간 연장]은 언제든 누를 수 있고 서버가 끝나는 시각을 지금부터 15분으로 늘린다(10번까지, 시작부터 165분까지).
 *   더 누를 수 없으면 없애지 않고 `aria-disabled`로 둔다.
 * - 끝나면 `onExpired`로 알린다(화면이 "복구 시간이 지났습니다"로 바뀐다).
 */
export function RecoveryTimer({
  clock,
  onExtend,
  onExtended,
  onExpired,
}: {
  clock: RecoveryClock;
  /** 서버에서 제한 세션을 연장한다 (`POST /api/admin/auth/recovery/extend`) */
  onExtend: () => Promise<RecoveryExtension>;
  onExtended: (clock: RecoveryClock) => void;
  onExpired: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const extendRef = useRef<HTMLButtonElement>(null);
  const [extending, setExtending] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  /** [닫기]로 닫은 경고: 그때의 끝나는 시각. 연장해 시각이 바뀌면 다음 경고는 다시 뜬다 */
  const [dismissedFor, setDismissedFor] = useState<number | null>(null);
  const { expiresAt, extensionsLeft } = clock;
  const [now, refreshNow] = useDeadlineNow(expiresAt);
  const stage = deadlineStage(now, expiresAt);
  const canExtend = stage !== 'expired' && extensionsLeft > 0;
  const warningOpen = stage === 'warning' && dismissedFor !== expiresAt;
  const minutesLeft = Math.max(1, Math.ceil((expiresAt - now) / 60_000));
  const time = formatDateTime(expiresAt, locale);

  useEffect(() => {
    if (stage === 'expired') onExpired();
  }, [stage, onExpired]);
  // 2분 전 예고는 화면을 바꾸지 않고 알림 영역으로만 읽는다(세션 경고와 같다). 끝나는 시각마다 한 번이다
  const noticeText =
    extensionsLeft > 0
      ? t('kasl.recovery.extend.notice', { minutes: DEADLINE_NOTICE_BEFORE_MS / 60_000 })
      : t('kasl.recovery.extend.noticeNone', { minutes: DEADLINE_NOTICE_BEFORE_MS / 60_000 });
  useEffect(() => {
    if (stage === 'notice') announce(noticeText);
  }, [stage, noticeText, expiresAt]);

  const extend = () => {
    if (extending || !canExtend) return;
    setExtending(true);
    setFailure(null);
    onExtend().then(
      (result) => {
        const next = clockOf(result);
        setExtending(false);
        onExtended(next);
        refreshNow();
        announce(t('kasl.recovery.extend.done', { time: formatDateTime(next.expiresAt, locale) }));
      },
      (cause: unknown) => {
        setExtending(false);
        if (hasProblemCode(cause, ProblemCode.recoverySessionExpired)) {
          onExpired();
          return;
        }
        if (hasProblemCode(cause, ProblemCode.recoveryExtensionLimit)) {
          // 더 늘릴 수 없다: [시간 연장]을 쓸 수 없게 한다
          onExtended({ expiresAt, extensionsLeft: 0 });
          setFailure(t('kasl.recovery.extend.limit'));
          return;
        }
        setFailure(describeAuthError(cause, t));
      },
    );
  };
  const extendDisabled = extending || !canExtend ? true : undefined;

  return (
    <>
      <Notice tone="info">
        <span data-kasl-recovery-time="">
          {t('kasl.recovery.register.until', { time, minutes: minutesLeft })}{' '}
          {extensionsLeft > 0
            ? t('kasl.recovery.extend.help', { count: extensionsLeft })
            : t('kasl.recovery.extend.none')}
        </span>
      </Notice>
      <div className="flex flex-col items-start gap-3">
        <Button aria-disabled={extendDisabled} onClick={extend}>
          {t('kasl.recovery.extend.action')}
        </Button>
        {!warningOpen && failure !== null && <Failure>{failure}</Failure>}
      </div>
      <AdminDialog
        open={warningOpen}
        role="alertdialog"
        onClose={() => {
          setDismissedFor(expiresAt);
        }}
        title={t('kasl.recovery.extend.warningTitle')}
        description={
          extensionsLeft > 0
            ? t('kasl.recovery.extend.warningBody', { time, count: extensionsLeft })
            : t('kasl.recovery.extend.warningBodyNone', { time })
        }
        {...(canExtend ? { initialFocus: extendRef } : {})}
        footer={
          <>
            {canExtend && (
              <Button ref={extendRef} aria-disabled={extendDisabled} onClick={extend}>
                {t('kasl.recovery.extend.action')}
              </Button>
            )}
            <Button
              variant={canExtend ? 'secondary' : 'primary'}
              onClick={() => {
                setDismissedFor(expiresAt);
              }}
            >
              {t('kasl.recovery.extend.close')}
            </Button>
          </>
        }
      >
        {failure !== null && <Failure>{failure}</Failure>}
      </AdminDialog>
    </>
  );
}

type ConfirmStep =
  | { kind: 'ready' }
  | { kind: 'session'; session: RecoverySession; clock: RecoveryClock }
  | { kind: 'invalid' }
  | { kind: 'expired' }
  | { kind: 'done'; recoveryCodes: readonly string[] };

/**
 * 확인 링크로 연 화면: 확인 → 패스키 이름 → 등록 → 새 복구 코드와 "새 패스키로 로그인하세요".
 * 등록하면 기존 패스키와 이전 복구 코드가 모두 무효가 되므로 확인 단계에서 미리 알리고, 완료 화면에 새 복구 코드를 한 번만 보인다.
 *
 * 링크를 여는 것만으로 진행하지 않고 [복구 계속]을 눌러야 한다. 누르는 순간 복구 코드가 사용 처리되고
 * **이 브라우저에** 15분짜리 제한 세션이 시작되므로, 패스키를 등록할 기기가 맞는지 먼저 알린다.
 */
function RecoveryConfirm({ token }: { token: string }) {
  const t = useKaslAdminT();
  const { authApi } = useAuth();
  const [supported] = useState(isWebAuthnSupported);
  const [step, setStep] = useState<ConfirmStep>({ kind: 'ready' });
  const [pending, setPending] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const [name, setName] = useState('');
  const [nameError, setNameError] = useState<string | undefined>(undefined);
  const nameRef = useRef<HTMLInputElement>(null);

  const expire = useCallback(() => {
    setStep({ kind: 'expired' });
  }, []);

  const heading = (
    <PageHeading className="text-2xl font-bold">{t('kasl.recovery.title')}</PageHeading>
  );
  const toStart = (
    <div className="flex flex-wrap gap-2">
      <LinkButton to={LOGIN_PATH}>{t('kasl.session.login')}</LinkButton>
    </div>
  );

  if (step.kind === 'invalid') {
    return (
      <>
        {heading}
        <Notice tone="danger" title={t('kasl.setup.invalid.title')}>
          {t('kasl.recovery.invalid.body')}
        </Notice>
        {toStart}
      </>
    );
  }
  if (step.kind === 'expired') {
    return (
      <>
        {heading}
        <Notice tone="danger" title={t('kasl.recovery.expired.title')}>
          {t('kasl.recovery.expired.body')}
        </Notice>
        {toStart}
      </>
    );
  }
  if (step.kind === 'done') {
    return (
      <>
        {heading}
        <ResultHeading key="done">{t('kasl.recovery.done.title')}</ResultHeading>
        <p>{t('kasl.recovery.done.body')}</p>
        <p>{t('kasl.recovery.done.revoked')}</p>
        {step.recoveryCodes.length > 0 && <RecoveryCodeList codes={step.recoveryCodes} />}
        <NextSteps />
        {step.recoveryCodes.length > 0 ? (
          <CodesSavedGate to={LOGIN_PATH} label={t('kasl.session.login')} />
        ) : (
          <div className="print:hidden">
            <LinkButton to={LOGIN_PATH} variant="primary">
              {t('kasl.session.login')}
            </LinkButton>
          </div>
        )}
      </>
    );
  }

  if (step.kind === 'ready') {
    const confirm = () => {
      if (pending) return;
      setPending(true);
      setFailure(null);
      authApi.recoveryConfirm(token).then(
        (session) => {
          clearLinkToken();
          setPending(false);
          setStep({ kind: 'session', session, clock: clockOf(session) });
        },
        (cause: unknown) => {
          setPending(false);
          if (isApiError(cause, 'not-found')) {
            clearLinkToken();
            setStep({ kind: 'invalid' });
            return;
          }
          setFailure(describeAuthError(cause, t));
        },
      );
    };
    return (
      <>
        {heading}
        {!supported && <Notice tone="warning">{t('kasl.passkey.error.unsupported')}</Notice>}
        <p>{t('kasl.recovery.confirm.body')}</p>
        <p>{t('kasl.recovery.confirm.device')}</p>
        <p>{t('kasl.recovery.confirm.revoke')}</p>
        <div className="flex flex-col items-start gap-3">
          <Button variant="primary" aria-disabled={pending ? true : undefined} onClick={confirm}>
            {t('kasl.recovery.confirm.action')}
          </Button>
          <p role="status">{pending ? t('kasl.setup.checking') : ''}</p>
          {failure !== null && <Failure>{failure}</Failure>}
        </div>
      </>
    );
  }

  const { account } = step.session;
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (pending) return;
    const trimmed = name.trim();
    setFailure(null);
    if (trimmed === '' || trimmed.length > NAME_MAX) {
      setNameError(
        trimmed === '' ? t('kasl.passkey.name.required') : t('kasl.passkey.name.tooLong'),
      );
      if (nameRef.current !== null) focusByCode(nameRef.current);
      return;
    }
    setNameError(undefined);
    setPending(true);
    authApi.recoveryRegister(trimmed).then(
      ({ recoveryCodes }) => {
        setPending(false);
        setStep({ kind: 'done', recoveryCodes });
      },
      (cause: unknown) => {
        setPending(false);
        if (hasProblemCode(cause, ProblemCode.recoverySessionExpired)) {
          setStep({ kind: 'expired' });
          return;
        }
        const fieldErrors = fieldErrorsFromApi<{ name: string }>(cause);
        if (fieldErrors?.name !== undefined) {
          setNameError(fieldErrors.name);
          return;
        }
        setFailure(describeAuthError(cause, t));
      },
    );
  };

  return (
    <>
      {heading}
      <ResultHeading key="register">{t('kasl.recovery.register.title')}</ResultHeading>
      <AccountSummary account={account} />
      <p>{t('kasl.setup.guide.recovery')}</p>
      <RecoveryTimer
        clock={step.clock}
        onExtend={authApi.recoveryExtend}
        onExtended={(clock) => {
          setStep((current) => (current.kind === 'session' ? { ...current, clock } : current));
        }}
        onExpired={expire}
      />
      <PasskeyGuide />
      <AdminForm onSubmit={submit}>
        <TextField
          label={t('kasl.passkey.name.label')}
          help={t('kasl.passkey.name.help')}
          required
          autoComplete="off"
          maxLength={NAME_MAX}
          value={name}
          error={nameError}
          inputRef={nameRef}
          onChange={(value) => {
            setName(value);
            setNameError(undefined);
          }}
        />
        <div className="flex flex-col items-start gap-3">
          <Button type="submit" variant="primary" aria-disabled={pending ? true : undefined}>
            {t('kasl.setup.action')}
          </Button>
          <p role="status">{pending ? t('kasl.setup.pending') : ''}</p>
          {failure !== null && <Failure>{failure}</Failure>}
        </div>
      </AdminForm>
    </>
  );
}

/**
 * 이메일 확인 링크로 연 화면 (`<관리자 주소>/verify-email#<토큰>`).
 * 토큰을 보내 확인하고 결과를 알린다. 로그인하지 않아도 된다(메일을 다른 기기에서 열 수 있다).
 */
export function VerifyEmailPage() {
  // 열려 있는 화면에 다른 확인 링크가 들어오면 처음부터 다시 한다
  const generation = useLinkTokenGeneration();
  return <VerifyEmail key={generation} generation={generation} />;
}

function VerifyEmail({ generation }: { generation: number }) {
  const t = useKaslAdminT();
  const auth = useAuth();
  const { authApi, refresh } = auth;
  const [token] = useState(captureLinkToken);

  const verification = useQuery({
    // 토큰은 키에 넣지 않는다(캐시 키는 개발 도구에 보인다). 몇 번째로 읽은 링크인지만 넣는다
    queryKey: ['kasl', 'admin', 'link', 'verify-email', generation],
    queryFn: async () => {
      await authApi.verifyEmail(token ?? '');
      clearLinkToken();
      // 로그인한 화면이면 "이메일 미확인" 안내가 바로 사라지게 한다. 로그인해 있는 다른 탭에도 알린다
      await refresh();
      return true;
    },
    enabled: token !== null,
    retry: false,
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });

  const heading = (
    <PageHeading className="text-2xl font-bold">{t('kasl.verifyEmail.title')}</PageHeading>
  );
  const next =
    auth.status === 'authenticated' ? (
      <LinkButton to={ACCOUNT_PATH}>{t('kasl.account.title')}</LinkButton>
    ) : (
      <LinkButton to={LOGIN_PATH}>{t('kasl.session.login')}</LinkButton>
    );

  if (token === null || isApiError(verification.error, 'not-found')) {
    return (
      <>
        {heading}
        <Notice tone="danger" title={t('kasl.setup.invalid.title')}>
          {t('kasl.verifyEmail.invalid')}
        </Notice>
        <div>{next}</div>
      </>
    );
  }
  if (verification.isPending) return <LoadingState label={t('kasl.setup.checking')} />;
  if (verification.isError) {
    return (
      <>
        {heading}
        <ErrorState
          title={t('kasl.setup.failed.title')}
          description={describeAuthError(verification.error, t)}
          onRetry={() => {
            void verification.refetch();
          }}
        />
      </>
    );
  }
  return (
    <>
      {heading}
      <ResultHeading key="verified">{t('kasl.verifyEmail.done.title')}</ResultHeading>
      <p>{t('kasl.verifyEmail.done.body')}</p>
      <div>{next}</div>
    </>
  );
}
